package com.school.doceval.user;

import com.school.doceval.audit.AuditService;
import com.school.doceval.campus.Campus;
import com.school.doceval.campus.CampusRepository;
import com.school.doceval.common.exception.BusinessException;
import com.school.doceval.department.Department;
import com.school.doceval.department.DepartmentRepository;
import com.school.doceval.mail.EmailService;
import com.school.doceval.role.Role;
import com.school.doceval.role.RoleRepository;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class AdminAccountService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghijkmnpqrstuvwxyz";
    private static final String DIGITS = "23456789";
    private static final int PASSWORD_EXPIRY_DAYS = 180;

    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final CampusRepository campusRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final AuditService auditService;

    @Value("${app.base-url:http://localhost:8080}")
    private String appBaseUrl;

    public AdminAccountService(UserRepository userRepository,
                               DepartmentRepository departmentRepository,
                               CampusRepository campusRepository,
                               RoleRepository roleRepository,
                               PasswordEncoder passwordEncoder,
                               EmailService emailService,
                               AuditService auditService) {
        this.userRepository = userRepository;
        this.departmentRepository = departmentRepository;
        this.campusRepository = campusRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.auditService = auditService;
    }

    public static class BulkImportResult {
        private int totalRows;
        private int createdCount;
        private int skippedCount;
        private final List<String> errors = new ArrayList<>();

        public int getTotalRows() { return totalRows; }
        public void setTotalRows(int totalRows) { this.totalRows = totalRows; }
        public int getCreatedCount() { return createdCount; }
        public void incrementCreated() { this.createdCount++; }
        public int getSkippedCount() { return skippedCount; }
        public void incrementSkipped() { this.skippedCount++; }
        public List<String> getErrors() { return errors; }
        public void addError(String err) { this.errors.add(err); }
    }

    @Transactional
    public User updateAccountInfo(Long userId,
                                  String fullName,
                                  LocalDate dateOfBirth,
                                  String gender,
                                  String positionTitle,
                                  String jobPosition,
                                  String positionGroup,
                                  String contractType,
                                  String teachingSubject,
                                  String moetId,
                                  Long departmentId,
                                  Long campusId,
                                  List<Long> roleIds,
                                  String accountType,
                                  UserStatus status) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException("Không tìm thấy tài khoản."));

        if (fullName == null || fullName.isBlank()) {
            throw new BusinessException("Họ và tên không được để trống.");
        }
        splitAndSetName(user, fullName);

        user.setDateOfBirth(dateOfBirth);
        user.setGender(trimToNull(gender));
        user.setPositionTitle(trimToNull(positionTitle));
        user.setJobPosition(trimToNull(jobPosition));
        user.setPositionGroup(trimToNull(positionGroup));
        user.setContractType(trimToNull(contractType));
        user.setTeachingSubject(trimToNull(teachingSubject));
        user.setMoetId(trimToNull(moetId));

        if (departmentId != null) {
            Department dept = departmentRepository.findById(departmentId)
                    .orElseThrow(() -> new BusinessException("Tổ chuyên môn không tồn tại."));
            user.setDepartment(dept);
        }
        if (campusId != null) {
            Campus campus = campusRepository.findById(campusId)
                    .orElseThrow(() -> new BusinessException("Phân hiệu không tồn tại."));
            user.setCampus(campus);
        }

        if (accountType != null && !accountType.isBlank()) {
            user.setAccountType(accountType.trim());
        }

        if (status != null) {
            user.setStatus(status);
        }

        if (roleIds != null && !roleIds.isEmpty()) {
            Set<Role> newRoles = new HashSet<>(roleRepository.findAllById(roleIds));
            boolean wasAdmin = user.getRoles().stream().anyMatch(r -> "ADMIN".equals(r.getCode()));
            boolean willBeAdmin = newRoles.stream().anyMatch(r -> "ADMIN".equals(r.getCode()));
            if (wasAdmin && !willBeAdmin && userRepository.countAdmins() <= 1) {
                throw new BusinessException("Không thể gỡ vai trò Ban Giám Hiệu của tài khoản ADMIN cuối cùng.");
            }
            user.setRoles(newRoles);
            user.incrementTokenVersion();
        }

        user.setUpdatedAt(Instant.now());
        User saved = userRepository.save(user);
        auditService.log("ADMIN_ACCOUNT_UPDATE", "USER", saved.getId(),
                "BGH cập nhật tài khoản: " + saved.getEmail());
        return saved;
    }

    @Transactional
    public String resetPassword(Long userId, String newPassword, boolean sendEmail) {
        return resetPassword(userId, newPassword, sendEmail, false);
    }

    @Transactional
    public String resetPassword(Long userId, String newPassword, boolean sendEmail, boolean skipForceChange) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException("Không tìm thấy tài khoản."));

        String rawPassword = (newPassword != null && !newPassword.isBlank())
                ? newPassword.trim()
                : generateDefaultPassword();

        if (rawPassword.length() < 8 || !rawPassword.matches(".*[a-zA-Z].*") || !rawPassword.matches(".*\\d.*")) {
            throw new BusinessException("Mật khẩu phải tối thiểu 8 ký tự, gồm cả chữ cái và chữ số.");
        }

        Instant now = Instant.now();
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setPasswordChanged(skipForceChange);
        user.setPasswordChangedAt(now);
        user.setPasswordExpiresAt(now.plus(PASSWORD_EXPIRY_DAYS, ChronoUnit.DAYS));
        user.incrementTokenVersion();
        userRepository.save(user);

        if (sendEmail) {
            String loginUrl = (appBaseUrl != null ? appBaseUrl.replaceAll("/+$", "") : "") + "/login";
            emailService.sendAccountWithDefaultPassword(user.getEmail(), user.getFullName(), rawPassword, loginUrl);
        }

        auditService.log("ADMIN_ACCOUNT_RESET_PW", "USER", user.getId(),
                "BGH cấp lại mật khẩu cho tài khoản: " + user.getEmail() + (sendEmail ? " (đã gửi email)" : ""));
        return rawPassword;
    }

    public byte[] generateImportTemplate() throws IOException {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Danh_sach_tai_khoan");

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.PALE_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            String[] headers = {
                "Họ và Tên",
                "Email",
                "Ngày sinh",
                "Giới tính",
                "Điểm trường/Phân hiệu",
                "Vị trí việc làm",
                "Nhóm chức vụ",
                "Hình thức hợp đồng",
                "Môn dạy"
            };

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
                sheet.setColumnWidth(i, Math.max(sheet.getColumnWidth(i) + 512, 4200));
            }

            workbook.write(out);
            return out.toByteArray();
        }
    }

    @Transactional
    public BulkImportResult importFromExcel(MultipartFile file) {
        return importFromExcel(file, false);
    }

    @Transactional
    public BulkImportResult importFromExcel(MultipartFile file, boolean sendEmail) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("Vui lòng chọn tệp Excel (.xlsx) để nhập.");
        }
        String filename = file.getOriginalFilename();
        if (filename == null || !filename.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw new BusinessException("Chỉ hỗ trợ tệp Excel định dạng .xlsx.");
        }

        List<Department> allDepartments = departmentRepository.findAll();
        List<Campus> allCampuses = campusRepository.findAll();
        Campus defaultCampus = allCampuses.stream()
                .filter(Campus::isDefault)
                .findFirst()
                .orElse(allCampuses.isEmpty() ? null : allCampuses.get(0));

        Role teacherRole = roleRepository.findByCode("TEACHER")
                .orElseThrow(() -> new BusinessException("Không tìm thấy vai trò TEACHER."));
        Role deptLeaderRole = roleRepository.findByCode("DEPT_LEADER").orElse(teacherRole);
        Role adminRole = roleRepository.findByCode("ADMIN").orElse(teacherRole);
        Role bghRole = roleRepository.findByCode("BGH").orElse(adminRole);

        BulkImportResult result = new BulkImportResult();
        String loginUrl = (appBaseUrl != null ? appBaseUrl.replaceAll("/+$", "") : "") + "/login";

        try (InputStream is = file.getInputStream(); Workbook workbook = new XSSFWorkbook(is)) {
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter();

            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null || isRowBlank(row, formatter)) {
                    continue;
                }
                result.setTotalRows(result.getTotalRows() + 1);
                int rowNum = r + 1;

                String fullName = getCellText(row.getCell(0), formatter);
                String emailRaw = getCellText(row.getCell(1), formatter);
                LocalDate dob = parseDateCell(row.getCell(2), formatter);
                String genderRaw = getCellText(row.getCell(3), formatter);
                String campusName = getCellText(row.getCell(4), formatter);
                String jobPosition = getCellText(row.getCell(5), formatter);
                String positionGroup = getCellText(row.getCell(6), formatter);
                String contractType = getCellText(row.getCell(7), formatter);
                String teachingSubject = getCellText(row.getCell(8), formatter);

                if (fullName == null || fullName.isBlank()) {
                    result.incrementSkipped();
                    result.addError("Dòng " + rowNum + ": Thiếu Họ và Tên.");
                    continue;
                }
                if (emailRaw == null || emailRaw.isBlank()) {
                    result.incrementSkipped();
                    result.addError("Dòng " + rowNum + " (" + fullName + "): Thiếu Email.");
                    continue;
                }

                String email = emailRaw.trim().toLowerCase(Locale.ROOT);
                if (!email.matches("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")) {
                    result.incrementSkipped();
                    result.addError("Dòng " + rowNum + " (" + email + "): Email không hợp lệ.");
                    continue;
                }
                if (userRepository.existsByEmail(email)) {
                    result.incrementSkipped();
                    result.addError("Dòng " + rowNum + " (" + email + "): Email đã tồn tại trong hệ thống.");
                    continue;
                }

                Department matchedDept = resolveDepartmentBySubjectOrRole(
                        teachingSubject, null, jobPosition, positionGroup, allDepartments);

                Campus matchedCampus = matchCampus(campusName, allCampuses);
                if (matchedCampus == null) {
                    matchedCampus = defaultCampus;
                }

                String defaultPassword = generateDefaultPassword();
                Instant now = Instant.now();

                User user = new User();
                splitAndSetName(user, fullName);
                user.setEmail(email);
                user.setDateOfBirth(dob);
                user.setGender(normalizeGender(genderRaw));
                user.setPositionTitle(resolveImportedPositionTitle(jobPosition, positionGroup, teachingSubject));
                user.setJobPosition(trimToNull(jobPosition));
                user.setPositionGroup(trimToNull(positionGroup));
                user.setContractType(trimToNull(contractType));
                user.setTeachingSubject(trimToNull(teachingSubject));
                user.setDepartment(matchedDept);
                user.setCampus(matchedCampus);
                user.setPasswordHash(passwordEncoder.encode(defaultPassword));
                user.setStatus(UserStatus.ACTIVE);
                user.setAccountType("Tài khoản thường");
                user.setPasswordChanged(false);
                user.setPasswordChangedAt(now);
                user.setPasswordExpiresAt(now.plus(PASSWORD_EXPIRY_DAYS, ChronoUnit.DAYS));

                Set<Role> roles = new HashSet<>();
                String roleHint = positionGroup != null && !positionGroup.isBlank()
                        ? positionGroup
                        : (jobPosition != null ? jobPosition : "");
                String posLower = roleHint.toLowerCase(Locale.ROOT);
                if (posLower.contains("hiệu trưởng") || posLower.contains("hiệu phó") || posLower.contains("ban giám hiệu")) {
                    roles.add(bghRole);
                } else if (posLower.contains("tổ trưởng") || posLower.contains("tổ phó")) {
                    roles.add(deptLeaderRole);
                } else {
                    roles.add(teacherRole);
                }
                user.setRoles(roles);

                userRepository.save(user);
                if (sendEmail) {
                    emailService.sendAccountWithDefaultPassword(email, user.getFullName(), defaultPassword, loginUrl);
                }
                result.incrementCreated();
            }
        } catch (IOException e) {
            throw new BusinessException("Không thể đọc tệp Excel: " + e.getMessage());
        }

        auditService.log("ADMIN_ACCOUNT_BULK_IMPORT", "USER", null,
                "Nhập Excel tạo hàng loạt: thành công " + result.getCreatedCount() + "/" + result.getTotalRows()
                        + " tài khoản (" + (sendEmail ? "có gửi email" : "chưa gửi email") + ")");

        return result;
    }

    @Transactional
    public int sendCredentialsBatch(List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            throw new BusinessException("Vui lòng chọn ít nhất một tài khoản để gửi email.");
        }
        String loginUrl = appBaseUrl + "/login";
        int sentCount = 0;
        List<String> sentEmails = new ArrayList<>();
        Instant now = Instant.now();

        for (Long uid : userIds) {
            if (uid == null) continue;
            User user = userRepository.findById(uid).orElse(null);
            if (user == null || user.getEmail() == null || user.getEmail().isBlank()) continue;
            if (user.getStatus() == UserStatus.LOCKED) continue;

            String rawPassword = generateDefaultPassword();
            user.setPasswordHash(passwordEncoder.encode(rawPassword));
            user.setPasswordChanged(false);
            user.setPasswordChangedAt(now);
            user.setPasswordExpiresAt(now.plus(PASSWORD_EXPIRY_DAYS, ChronoUnit.DAYS));
            userRepository.save(user);

            emailService.sendAccountWithDefaultPassword(user.getEmail(), user.getFullName(), rawPassword, loginUrl);
            sentEmails.add(user.getEmail());
            sentCount++;
        }

        if (sentCount > 0) {
            auditService.log("ADMIN_ACCOUNT_BATCH_SEND_EMAIL", "USER", null,
                    "Gửi email tài khoản & mật khẩu theo đợt cho " + sentCount + " người dùng: "
                            + String.join(", ", sentEmails));
        }
        return sentCount;
    }

    private void splitAndSetName(User user, String fullName) {
        String normalized = fullName.trim().replaceAll("\\s+", " ");
        int firstSpace = normalized.indexOf(' ');
        if (firstSpace > 0) {
            user.setLastName(normalized.substring(0, firstSpace));
            user.setGivenName(normalized.substring(firstSpace + 1));
        } else {
            user.setLastName("");
            user.setGivenName(normalized);
        }
    }

    private String generateDefaultPassword() {
        StringBuilder sb = new StringBuilder(10);
        sb.append(UPPER.charAt(RANDOM.nextInt(UPPER.length())));
        sb.append(LOWER.charAt(RANDOM.nextInt(LOWER.length())));
        sb.append(DIGITS.charAt(RANDOM.nextInt(DIGITS.length())));
        String all = UPPER + LOWER + DIGITS;
        for (int i = 3; i < 10; i++) {
            sb.append(all.charAt(RANDOM.nextInt(all.length())));
        }
        return sb.toString();
    }

    private Department resolveDepartmentBySubjectOrRole(String teachingSubject, String positionTitle,
                                                        String jobPosition, String positionGroup,
                                                        List<Department> departments) {
        String targetDeptName = "Tổ Văn Phòng";
        if (teachingSubject != null && !teachingSubject.isBlank()) {
            String s = teachingSubject.trim().toLowerCase(Locale.ROOT);
            if (s.contains("tiếng anh") || s.contains("anh văn") || s.contains("ngoại ngữ")) {
                targetDeptName = "Tổ Tiếng Anh";
            } else if (s.contains("toán") || s.contains("tin học") || s.matches(".*\\btin\\b.*")) {
                targetDeptName = "Tổ Toán-Tin";
            } else if (s.contains("ngữ văn") || s.contains("gdcd") || s.contains("giáo dục công dân")
                    || s.contains("công dân") || (s.matches(".*\\bvăn\\b.*") && !s.contains("văn phòng") && !s.contains("văn thư"))) {
                targetDeptName = "Tổ Ngữ Văn-GDCD";
            } else if (s.contains("khtn") || s.contains("khoa học tự nhiên") || s.contains("công nghệ")
                    || s.contains("vật l") || s.contains("hóa") || s.contains("hoá") || s.contains("sinh")) {
                targetDeptName = "Tổ KHTN-Công Nghệ";
            } else if (s.contains("lịch sử") || s.contains("địa l") || s.contains("gdđp")
                    || s.contains("giáo dục địa phương") || s.matches(".*\\bsử\\b.*") || s.matches(".*\\bđịa\\b.*")) {
                targetDeptName = "Tổ Lịch Sử-Địa Lí";
            } else if (s.contains("nghệ thuật") || s.contains("gdtc") || s.contains("thể dục")
                    || s.contains("giáo dục thể chất") || s.contains("âm nhạc") || s.contains("mỹ thuật")
                    || s.contains("mĩ thuật") || s.contains("hđtn") || s.contains("trải nghiệm")) {
                targetDeptName = "Tổ Nghệ Thuật-GDTC";
            }
        }
        Department matched = matchDepartment(targetDeptName, departments);
        if (matched != null) {
            return matched;
        }
        return departments.isEmpty() ? null : departments.get(0);
    }

    private Department matchDepartment(String input, List<Department> departments) {
        if (input == null || input.isBlank()) return null;
        String clean = input.trim().toLowerCase(Locale.ROOT);
        for (Department d : departments) {
            if (d.getName().trim().toLowerCase(Locale.ROOT).equals(clean)) {
                return d;
            }
        }
        for (Department d : departments) {
            String dn = d.getName().trim().toLowerCase(Locale.ROOT);
            if (dn.contains(clean) || clean.contains(dn.replace("tổ ", ""))) {
                return d;
            }
        }
        return null;
    }

    private Campus matchCampus(String input, List<Campus> campuses) {
        if (input == null || input.isBlank()) return null;
        String clean = input.trim().toLowerCase(Locale.ROOT);
        for (Campus c : campuses) {
            if (c.getName().trim().toLowerCase(Locale.ROOT).equals(clean)) {
                return c;
            }
        }
        for (Campus c : campuses) {
            String cn = c.getName().trim().toLowerCase(Locale.ROOT);
            if (clean.contains(cn) || cn.contains(clean)) {
                return c;
            }
        }
        return null;
    }

    private LocalDate parseDateCell(Cell cell, DataFormatter formatter) {
        if (cell == null) return null;
        if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            Date date = cell.getDateCellValue();
            return date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
        }
        String text = getCellText(cell, formatter);
        if (text == null || text.isBlank()) return null;
        List<DateTimeFormatter> formatters = List.of(
                DateTimeFormatter.ofPattern("d/M/yyyy"),
                DateTimeFormatter.ofPattern("dd/MM/yyyy"),
                DateTimeFormatter.ofPattern("yyyy-MM-dd"),
                DateTimeFormatter.ofPattern("d-M-yyyy")
        );
        for (DateTimeFormatter fmt : formatters) {
            try {
                return LocalDate.parse(text.trim(), fmt);
            } catch (Exception ignored) {}
        }
        return null;
    }

    private String getCellText(Cell cell, DataFormatter formatter) {
        if (cell == null) return null;
        String val = formatter.formatCellValue(cell);
        return val == null ? null : val.trim();
    }

    private boolean isRowBlank(Row row, DataFormatter formatter) {
        for (int i = 0; i < 6; i++) {
            String val = getCellText(row.getCell(i), formatter);
            if (val != null && !val.isBlank()) return false;
        }
        return true;
    }

    private String normalizeGender(String raw) {
        String val = trimToNull(raw);
        if (val == null) return null;
        String lower = val.toLowerCase(Locale.ROOT);
        if ("nam".equals(lower) || "male".equals(lower) || "m".equals(lower)) return "Nam";
        if ("nữ".equals(lower) || "nu".equals(lower) || "female".equals(lower) || "f".equals(lower)) return "Nữ";
        if ("khác".equals(lower) || "khac".equals(lower) || "other".equals(lower)) return "Khác";
        return val;
    }

    private String trimToNull(String val) {
        if (val == null || val.isBlank()) return null;
        return val.trim();
    }

    /**
     * Tự động xác định Chức vụ / Chức danh từ dữ liệu nhập hàng loạt:
     * - Nhóm chức vụ là Hiệu trưởng, Phó hiệu trưởng, Tổ trưởng/Tổ phó chuyên môn hoặc Nhân viên * -> giữ nguyên Nhóm chức vụ.
     * - Các trường hợp khác (giáo viên...) -> ghép Vị trí việc làm + Môn dạy.
     */
    private String resolveImportedPositionTitle(String jobPosition, String positionGroup, String teachingSubject) {
        String pg = trimToNull(positionGroup);
        String jp = trimToNull(jobPosition);
        String ts = trimToNull(teachingSubject);

        if (pg != null) {
            String pgLower = pg.toLowerCase(Locale.ROOT);
            if (pgLower.contains("hiệu trưởng")
                    || pgLower.contains("phó hiệu trưởng")
                    || pgLower.contains("tổ trưởng")
                    || pgLower.contains("tổ phó")
                    || pgLower.startsWith("nhân viên")
                    || pgLower.contains("nhân viên")) {
                return pg;
            }
        }

        if (jp != null && ts != null) {
            if (ts.toLowerCase(Locale.ROOT).startsWith(jp.toLowerCase(Locale.ROOT))) {
                return ts;
            }
            return jp + " " + ts;
        }
        if (jp != null) return jp;
        if (ts != null) return ts;
        return pg;
    }
}
