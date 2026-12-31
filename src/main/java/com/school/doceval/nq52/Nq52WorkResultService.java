package com.school.doceval.nq52;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.school.doceval.config.AppProperties;
import com.school.doceval.department.Department;
import com.school.doceval.nq52.dto.Nq52WorkResultForm;
import com.school.doceval.nq52.dto.Nq52WorkResultTaskItem;
import com.school.doceval.user.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Service
@Transactional
public class Nq52WorkResultService {

    private static final Logger log = LoggerFactory.getLogger(Nq52WorkResultService.class);

    public static final String DIR_EXCEL = "nq52/nq52_tudanhgiaketqua";

    private final Nq52WorkResultRepository workResultRepository;
    private final ObjectMapper objectMapper;
    private final Nq52ExcelExportService excelExportService;
    private final AppProperties appProperties;
    private final com.school.doceval.nq52.signature.Nq52DigitalSignatureRepository signatureRepository;
    private final com.school.doceval.notification.NotificationRepository notificationRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.school.doceval.nq52.signature.Nq52OoxmlSigningService ooxmlSigningService;

    public Nq52WorkResultService(Nq52WorkResultRepository workResultRepository,
                                 ObjectMapper objectMapper,
                                 Nq52ExcelExportService excelExportService,
                                 AppProperties appProperties,
                                 com.school.doceval.nq52.signature.Nq52DigitalSignatureRepository signatureRepository,
                                 com.school.doceval.notification.NotificationRepository notificationRepository) {
        this.workResultRepository = workResultRepository;
        this.objectMapper = objectMapper;
        this.excelExportService = excelExportService;
        this.appProperties = appProperties;
        this.signatureRepository = signatureRepository;
        this.notificationRepository = notificationRepository;
        initStorageDirectory();
    }

    private void initStorageDirectory() {
        if (appProperties != null && appProperties.getStorage() != null && appProperties.getStorage().getRoot() != null) {
            try {
                Path rootPath = Paths.get(appProperties.getStorage().getRoot()).toAbsolutePath().normalize();
                Files.createDirectories(rootPath.resolve(DIR_EXCEL));
            } catch (Exception e) {
                log.warn("Không thể tạo thư mục lưu trữ Excel kết quả NQ52: {}", e.getMessage());
            }
        }
    }

    @Transactional
    public List<Nq52WorkResult> getMyWorkResults(Long userId, Integer month, Integer year) {
        List<Nq52WorkResult> list = workResultRepository.findMyWorkResultsFiltered(userId, month, year);
        for (Nq52WorkResult wr : list) {
            ensureDefaultTasksIfEmpty(wr);
        }
        return list;
    }

    @Transactional
    public List<Nq52WorkResult> getDepartmentWorkResults(User reviewer, Long filterCampusId, Long filterDepartmentId,
                                                         Nq52Status filterStatus, Integer filterMonth, Integer filterYear) {
        if (!isReviewer(reviewer)) {
            return Collections.emptyList();
        }

        boolean isSysAdmin = isSystemAdmin(reviewer);
        boolean isPrincipal = isPrincipal(reviewer);
        boolean isVicePrincipalOrBgh = isVicePrincipalOrBgh(reviewer);

        Long deptId = filterDepartmentId;
        Long campusId = filterCampusId;

        if (!isSysAdmin && !isPrincipal && !isVicePrincipalOrBgh) {
            // Tổ trưởng / Tổ phó chuyên môn chỉ xem và duyệt đúng Tổ chuyên môn và đúng Điểm trường / Phân hiệu
            if (reviewer.getDepartment() == null || reviewer.getCampus() == null) {
                return Collections.emptyList();
            }
            deptId = reviewer.getDepartment().getId();
            campusId = reviewer.getCampus().getId();
        } else if (isVicePrincipalOrBgh) {
            // Phó hiệu trưởng chỉ duyệt hồ sơ không giữ chức vụ quản lý ở đúng Điểm trường / Phân hiệu mình phụ trách
            if (reviewer.getCampus() == null) {
                return Collections.emptyList();
            }
            campusId = reviewer.getCampus().getId();
        }

        List<Nq52WorkResult> list = workResultRepository.findDepartmentWorkResultsFiltered(campusId, deptId, filterStatus, filterMonth, filterYear)
                .stream()
                .filter(wr -> !isPrincipalTarget(wr))
                .toList();

        if (!isSysAdmin) {
            if (isPrincipal) {
                // Hiệu trưởng duyệt hồ sơ của các chức vụ quản lý (Phó hiệu trưởng, Tổ trưởng, Tổ phó) toàn trường
                list = list.stream().filter(this::isManagementTarget).toList();
            } else if (isVicePrincipalOrBgh) {
                // Phó hiệu trưởng duyệt cấp 1 cho Tổ trưởng/Tổ phó và duyệt cấp 2 cho GV/NV thuộc điểm trường mình phụ trách
                list = list.stream().filter(wr -> !isManagementTarget(wr) || isDeptHeadTarget(wr)).toList();
            } else {
                // Tổ trưởng / Tổ phó không duyệt hồ sơ của nhóm chức vụ quản lý
                list = list.stream().filter(wr -> !isManagementTarget(wr)).toList();
            }
        }

        for (Nq52WorkResult wr : list) {
            ensureDefaultTasksIfEmpty(wr);
        }
        return list;
    }

    public void ensureDefaultTasksIfEmpty(Nq52WorkResult wr) {
        if (wr == null) return;
        List<Nq52WorkResultTaskItem> tasks = parseTasksJson(wr.getTasksDataJson());
        if (tasks.isEmpty()) {
            tasks = createBlankTasks();
            try {
                wr.setTasksDataJson(objectMapper.writeValueAsString(tasks));
            } catch (Exception ignored) {}
            recalculateSummary(wr, tasks);
            workResultRepository.save(wr);
        }
    }

    @Transactional
    public Nq52WorkResult getWorkResultForView(Long id, User currentUser) {
        Nq52WorkResult wr = workResultRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy bảng tự đánh giá kết quả ID: " + id));

        if (!canView(currentUser, wr)) {
            log.warn("User {} cố gắng truy cập trái phép bảng kết quả ID {}", currentUser.getEmail(), id);
            throw new AccessDeniedException("Bạn không có quyền truy cập bảng kết quả này.");
        }

        ensureDefaultTasksIfEmpty(wr);
        return wr;
    }

    public Nq52WorkResult getOrCreateWorkResult(User user, int month, int year) {
        return getOrCreateWorkResult(user, month, year, false);
    }

    public Nq52WorkResult getOrCreateWorkResult(User user, int month, int year, boolean fresh) {
        var existing = workResultRepository.findByUserIdAndEvaluationMonthAndEvaluationYear(user.getId(), month, year);
        if (existing.isPresent()) {
            Nq52WorkResult wr = existing.get();
            if (fresh) {
                // Người dùng yêu cầu làm mới mẫu trắng để tự nhập công việc từ đầu
                wr.setStatus(Nq52Status.DRAFT);
                wr.setSubmittedAt(null);
                wr.setReviewedAt(null);
                wr.setReviewer(null);
                wr.setReviewerNotes(null);
                wr.setExportedFileName(null);
                wr.setExportedFileData(null);
                wr.setExportedFilePath(null);
                wr.setSummaryNotes("");

                List<Nq52WorkResultTaskItem> blankTasks = createBlankTasks();
                try {
                    wr.setTasksDataJson(objectMapper.writeValueAsString(blankTasks));
                } catch (Exception e) {
                    wr.setTasksDataJson("[]");
                }
                recalculateSummary(wr, blankTasks);
                log.info("Đã làm mới mẫu tự đánh giá kết quả Tháng {}/{} cho giáo viên {}", month, year, user.getEmail());
                return workResultRepository.save(wr);
            }
            if (wr.getStatus() == Nq52Status.DRAFT) {
                syncWorkResultSnapshotFromUser(wr, user);
                return workResultRepository.save(wr);
            }
            return wr;
        }

        Nq52WorkResult wr = new Nq52WorkResult();
        wr.setUser(user);
        wr.setDepartment(user.getDepartment());
        wr.setEvaluationMonth(month);
        wr.setEvaluationYear(year);
        wr.setStatus(Nq52Status.DRAFT);
        syncWorkResultSnapshotFromUser(wr, user);
        java.time.LocalDate todayVn = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        wr.setEvaluationDateStr("Cẩm Lệ, ngày " + String.format("%02d", todayVn.getDayOfMonth())
                + " tháng " + String.format("%02d", todayVn.getMonthValue()) + " năm " + todayVn.getYear());

        // Tạo sẵn mẫu trắng với 4 nhóm công việc để giáo viên tự nhập
        List<Nq52WorkResultTaskItem> blankTasks = createBlankTasks();
        try {
            wr.setTasksDataJson(objectMapper.writeValueAsString(blankTasks));
        } catch (Exception e) {
            wr.setTasksDataJson("[]");
        }
        recalculateSummary(wr, blankTasks);

        return workResultRepository.save(wr);
    }

    private void syncWorkResultSnapshotFromUser(Nq52WorkResult wr, User user) {
        if (wr == null || user == null) return;
        wr.setTeacherNameSnapshot(user.getFullName());
        if (user.getPositionTitle() != null && !user.getPositionTitle().isBlank()) {
            wr.setPositionTitle(user.getPositionTitle().trim());
        } else if (wr.getPositionTitle() == null || wr.getPositionTitle().isBlank()) {
            wr.setPositionTitle("Giáo viên/ Nhân viên");
        }
        wr.setWorkUnit("Trường THCS Nguyễn Văn Linh");
        if (user.getDepartment() != null) {
            wr.setDepartment(user.getDepartment());
            wr.setDepartmentNameSnapshot(user.getDepartment().getName());
        }
        if (user.getCampus() != null) {
            wr.setCampusNameSnapshot(user.getCampus().getName());
        }
    }

    public Nq52WorkResult saveWorkResult(Long id, Nq52WorkResultForm form, User currentUser, boolean isSubmit) {
        Nq52WorkResult wr = workResultRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy bảng kết quả ID: " + id));

        if (wr.getUser() == null || !wr.getUser().getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("Bạn chỉ được chỉnh sửa bảng tự đánh giá kết quả của chính mình.");
        }

        if (wr.getStatus() != Nq52Status.DRAFT) {
            throw new IllegalStateException("Bảng tự đánh giá đã được nộp hoặc đã được đánh giá, không thể chỉnh sửa.");
        }

        if (form.getPositionTitle() != null && !form.getPositionTitle().isBlank()) {
            wr.setPositionTitle(form.getPositionTitle().trim());
        }
        if (form.getEvaluationDateStr() != null && !form.getEvaluationDateStr().isBlank()) {
            wr.setEvaluationDateStr(form.getEvaluationDateStr().trim());
        }
        wr.setSummaryNotes(form.getSummaryNotes());

        List<Nq52WorkResultTaskItem> tasks = null;
        if (form.getTasksJson() != null && !form.getTasksJson().isBlank()) {
            tasks = parseTasksJson(form.getTasksJson());
        }
        if (tasks == null || tasks.isEmpty()) {
            tasks = form.getTasks() != null ? form.getTasks() : new ArrayList<>();
        }
        List<Nq52WorkResultTaskItem> validTasks = new ArrayList<>();
        for (Nq52WorkResultTaskItem t : tasks) {
            if (t.getContent() != null && !t.getContent().trim().isBlank()) {
                t.setContent(t.getContent().trim());
                if (t.getTimeRequired() != null) t.setTimeRequired(t.getTimeRequired().trim());
                if (t.getSuggestions() != null) t.setSuggestions(t.getSuggestions().trim());
                if (t.getExplanation() != null) t.setExplanation(t.getExplanation().trim());
                validTasks.add(t);
            }
        }

        // Nếu người dùng đã nhập ít nhất 1 nhiệm vụ, lưu danh sách nhiệm vụ đã nhập
        // Nếu tất cả đều rỗng (lưu nháp mẫu trắng), lưu mẫu trắng 4 phần để không bị mất hàng khi tải lại
        List<Nq52WorkResultTaskItem> tasksToSave = validTasks.isEmpty() ? createBlankTasks() : validTasks;

        try {
            wr.setTasksDataJson(objectMapper.writeValueAsString(tasksToSave));
        } catch (Exception e) {
            log.error("Lỗi parse JSON tasks", e);
        }

        recalculateSummary(wr, validTasks);

        if (isSubmit) {
            Instant now = Instant.now();
            wr.setSubmittedAt(now);
            if (wr.getReviewerNotes() != null && wr.getReviewerNotes().startsWith("Cần chỉnh sửa lại")) {
                wr.setReviewerNotes(null);
            }
            if (wr.getBghNotes() != null && wr.getBghNotes().startsWith("Cần chỉnh sửa lại")) {
                wr.setBghNotes(null);
            }
            if (isPrincipalTarget(wr) || isPrincipal(currentUser)) {
                User principalSigner = wr.getUser() != null ? wr.getUser() : currentUser;
                wr.setStatus(Nq52Status.COUNCIL_REVIEWED);
                wr.setBghReviewer(principalSigner);
                wr.setBghReviewerNameSnapshot(principalSigner.getFullName());
                wr.setBghReviewedAt(now);
                log.info("Hiệu trưởng {} đã tự đánh giá và lưu hoàn tất bảng kết quả Tháng {}/{}",
                        currentUser.getEmail(), wr.getEvaluationMonth(), wr.getEvaluationYear());
                Nq52WorkResult saved = workResultRepository.save(wr);
                try {
                    exportAndSaveExcel(saved.getId(), currentUser);
                } catch (Exception e) {
                    log.warn("Không thể tự động xuất lưu Excel sau khi Hiệu trưởng tự đánh giá: {}", e.getMessage());
                }
                return saved;
            }
            wr.setStatus(Nq52Status.SUBMITTED);
            log.info("Giáo viên {} đã nộp bảng tự đánh giá kết quả Tháng {}/{}",
                    currentUser.getEmail(), wr.getEvaluationMonth(), wr.getEvaluationYear());
        }

        return workResultRepository.save(wr);
    }

    public Nq52WorkResult reviewWorkResult(Long id, String notes, User reviewer) {
        Nq52WorkResult wr = workResultRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy bảng kết quả ID: " + id));

        if (isPrincipalTarget(wr)) {
            throw new IllegalStateException("Bảng tự đánh giá kết quả của Hiệu trưởng được tự hoàn tất trực tiếp, không qua duyệt các cấp.");
        }

        if (!canReview(reviewer, wr) && !canBghReview(reviewer, wr)) {
            throw new AccessDeniedException("Bạn không có quyền thẩm định bảng kết quả của giáo viên này.");
        }

        boolean directPrincipalOrSysAdmin = isSystemAdmin(reviewer) || (isManagementTarget(wr) && isPrincipal(reviewer));
        if (directPrincipalOrSysAdmin) {
            if (wr.getStatus() == Nq52Status.DRAFT) {
                throw new IllegalStateException("Người dùng chưa nộp bảng tự đánh giá kết quả.");
            }
            if (!isSystemAdmin(reviewer) && isDeptHeadTarget(wr) && wr.getStatus() == Nq52Status.SUBMITTED) {
                throw new IllegalStateException("Hồ sơ Tổ trưởng / Tổ phó cần được Phó hiệu trưởng phụ trách điểm trường duyệt cấp 1 trước khi Hiệu trưởng kết luận.");
            }
            wr.setBghReviewer(reviewer);
            wr.setBghReviewerNameSnapshot(reviewer.getFullName());
            if (notes != null && !notes.isBlank()) {
                wr.setBghNotes(notes.trim());
            }
            wr.setStatus(Nq52Status.COUNCIL_REVIEWED);
            wr.setBghReviewedAt(Instant.now());
        } else if (isVicePrincipalOrBgh(reviewer)) {
            if (!sameCampus(reviewer, wr)) {
                throw new AccessDeniedException("Phó hiệu trưởng chỉ duyệt hồ sơ thuộc điểm trường mình phụ trách.");
            }
            if (isDeptHeadTarget(wr)) {
                if (wr.getStatus() == Nq52Status.DRAFT) {
                    throw new IllegalStateException("Người dùng chưa nộp bảng tự đánh giá kết quả.");
                }
                wr.setReviewer(reviewer);
                wr.setReviewerNameSnapshot(reviewer.getFullName());
                if (notes != null && !notes.isBlank()) {
                    wr.setReviewerNotes(notes.trim());
                }
                wr.setStatus(Nq52Status.REVIEWED);
                wr.setReviewedAt(Instant.now());
            } else {
                if (isManagementTarget(wr)) {
                    throw new AccessDeniedException("Phó hiệu trưởng không duyệt hồ sơ của Phó hiệu trưởng khác.");
                }
                if (wr.getStatus() == Nq52Status.DRAFT || wr.getStatus() == Nq52Status.SUBMITTED) {
                    throw new IllegalStateException("Hồ sơ chưa được Tổ trưởng chuyên môn thẩm định, Ban Giám Hiệu duyệt cuối cùng sau khi Tổ trưởng hoàn tất.");
                }
                wr.setBghReviewer(reviewer);
                wr.setBghReviewerNameSnapshot(reviewer.getFullName());
                if (notes != null && !notes.isBlank()) {
                    wr.setBghNotes(notes.trim());
                }
                wr.setStatus(Nq52Status.COUNCIL_REVIEWED);
                wr.setBghReviewedAt(Instant.now());
            }
        } else {
            if (!isDeptLeaderOf(reviewer, wr)) {
                throw new AccessDeniedException("Bạn không có quyền thẩm định bảng kết quả của giáo viên này.");
            }
            if (wr.getStatus() == Nq52Status.DRAFT) {
                throw new IllegalStateException("Giáo viên chưa nộp bảng tự đánh giá kết quả, Tổ trưởng chưa thể ký duyệt.");
            }
            wr.setReviewer(reviewer);
            wr.setReviewerNameSnapshot(reviewer.getFullName());
            if (notes != null && !notes.isBlank()) {
                wr.setReviewerNotes(notes.trim());
            }
            wr.setStatus(Nq52Status.REVIEWED);
            wr.setReviewedAt(Instant.now());
        }

        Nq52WorkResult saved = workResultRepository.save(wr);

        // Tự động xuất và lưu file Excel mới nhất kèm chữ ký người duyệt vào thư mục lưu trữ
        try {
            exportAndSaveExcel(saved.getId(), reviewer);
        } catch (Exception e) {
            log.warn("Không thể tự động xuất lưu file Excel sau khi ký duyệt: {}", e.getMessage());
        }
        return saved;
    }

    public Nq52WorkResult saveReviewNotes(Long id, String notes, User reviewer) {
        Nq52WorkResult wr = workResultRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy bảng kết quả ID: " + id));

        if (!canReview(reviewer, wr) && !canBghReview(reviewer, wr)) {
            throw new AccessDeniedException("Bạn không có quyền đánh giá bảng kết quả của giáo viên này.");
        }

        if (isSystemAdmin(reviewer) || isPrincipal(reviewer) || isVicePrincipalOrBgh(reviewer)) {
            wr.setBghNotes(notes != null ? notes.trim() : null);
        } else {
            wr.setReviewerNotes(notes != null ? notes.trim() : null);
        }
        return workResultRepository.save(wr);
    }

    public Nq52WorkResult rejectWorkResult(Long id, String reason, User reviewer) {
        Nq52WorkResult wr = workResultRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy bảng kết quả ID: " + id));

        if (isPrincipalTarget(wr)) {
            throw new IllegalStateException("Bảng tự đánh giá kết quả của Hiệu trưởng không thuộc luồng duyệt các cấp.");
        }

        if (!canReview(reviewer, wr) && !canBghReview(reviewer, wr)) {
            throw new AccessDeniedException("Bạn không có quyền thao tác trên bảng kết quả này.");
        }

        wr.setStatus(Nq52Status.DRAFT);
        String reviewerName = reviewer.getFullName() != null && !reviewer.getFullName().isBlank()
                ? reviewer.getFullName() : reviewer.getEmail();
        String timeStr = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
                .withZone(java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
                .format(Instant.now());
        String revisionMsg = "Cần chỉnh sửa lại theo yêu cầu của " + reviewerName + " (lúc " + timeStr + ")"
                + (reason != null && !reason.isBlank() ? ": " + reason : ".");
        if (isSystemAdmin(reviewer) || isPrincipal(reviewer) || isVicePrincipalOrBgh(reviewer)) {
            wr.setBghNotes(revisionMsg);
        } else {
            wr.setReviewerNotes(revisionMsg);
        }
        wr.setSubmittedAt(null);
        Nq52WorkResult saved = workResultRepository.save(wr);

        if (saved.getUser() != null) {
            com.school.doceval.notification.Notification noti = new com.school.doceval.notification.Notification();
            noti.setUser(saved.getUser());
            noti.setType("WORK_RESULT_REVISION");
            noti.setTitle("Bảng tự đánh giá kết quả Tháng " + saved.getEvaluationMonth() + "/"
                    + saved.getEvaluationYear() + " được " + reviewerName + " yêu cầu chỉnh sửa lại.");
            noti.setLink("/nq52/work-results/" + saved.getId());
            notificationRepository.save(noti);
        }
        return saved;
    }

    public Nq52WorkResult exportAndSaveExcel(Long id, User currentUser) {
        Nq52WorkResult wr = getWorkResultForView(id, currentUser);
        // Nếu bảng kết quả đã có file Excel nhúng chữ ký số mật mã thật (XMLDSig) -> giữ nguyên, không ghi đè mất chữ ký!
        if (wr.getExportedFileData() != null
                && ooxmlSigningService != null
                && ooxmlSigningService.hasXmlSignatures(wr.getExportedFileData())) {
            return wr;
        }
        ensureDefaultTasksIfEmpty(wr);
        Nq52WorkResultForm form = populateForm(wr);

        List<com.school.doceval.nq52.signature.Nq52DigitalSignature> signatures =
                signatureRepository.findByDocumentTypeAndDocumentIdOrderBySignedAtAsc("WORK_RESULT", id);
        byte[] excelBytes = excelExportService.generateWorkResultExcel(wr, form, signatures);
        return persistExcelBytes(wr, excelBytes);
    }

    /**
     * Lưu trực tiếp file Excel (.xlsx) đã được nhúng chữ ký số mật mã thật (XMLDSig từ Viettel/VNPT)
     */
    public Nq52WorkResult saveSignedExcelBytes(Long id, byte[] signedExcelBytes, User currentUser) {
        Nq52WorkResult wr = workResultRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy bảng kết quả ID: " + id));
        return persistExcelBytes(wr, signedExcelBytes);
    }

    private Nq52WorkResult persistExcelBytes(Nq52WorkResult wr, byte[] excelBytes) {
        String cleanName = removeAccents(wr.getTeacherNameSnapshot()).replaceAll("[^a-zA-Z0-9_]", "_");
        String filename = "Bang_Tu_Danh_Gia_Ket_Qua_Thang_" + wr.getEvaluationMonth() + "_" + wr.getEvaluationYear() + "_" + cleanName + ".xlsx";

        wr.setExportedFileName(filename);
        wr.setExportedFileSize((long) excelBytes.length);
        wr.setExportedFileType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        wr.setExportedAt(Instant.now());
        wr.setExportedFileData(excelBytes);

        try {
            if (appProperties != null && appProperties.getStorage() != null && appProperties.getStorage().getRoot() != null) {
                Path rootPath = Paths.get(appProperties.getStorage().getRoot()).toAbsolutePath().normalize();
                Path targetDir = rootPath.resolve(DIR_EXCEL);
                Files.createDirectories(targetDir);

                String storedFilename = UUID.randomUUID().toString() + ".xlsx";
                Path targetPath = targetDir.resolve(storedFilename);
                Files.write(targetPath, excelBytes);

                wr.setExportedFilePath(DIR_EXCEL + "/" + storedFilename);
                log.info("Đã lưu file Excel kết quả NQ52 vào: {}/{}", DIR_EXCEL, storedFilename);
            }
        } catch (Exception e) {
            log.warn("Không thể lưu file Excel lên đĩa (đã lưu an toàn trong database): {}", e.getMessage());
        }

        return workResultRepository.save(wr);
    }

    public byte[] getExportedFileData(Long id, User currentUser) {
        Nq52WorkResult wr = getWorkResultForView(id, currentUser);
        if (wr.getExportedFileData() != null
                && ooxmlSigningService != null
                && ooxmlSigningService.hasXmlSignatures(wr.getExportedFileData())) {
            return wr.getExportedFileData();
        }
        wr = exportAndSaveExcel(id, currentUser);
        return wr.getExportedFileData();
    }

    public Nq52WorkResultForm populateForm(Nq52WorkResult wr) {
        Nq52WorkResultForm form = new Nq52WorkResultForm();
        form.setId(wr.getId());
        form.setMonth(wr.getEvaluationMonth());
        form.setYear(wr.getEvaluationYear());
        form.setPositionTitle(wr.getPositionTitle());
        form.setWorkUnit(wr.getWorkUnit());
        form.setEvaluationDateStr(wr.getEvaluationDateStr());
        form.setSummaryNotes(wr.getSummaryNotes());
        form.setReviewerNotes(wr.getReviewerNotes());
        form.setBghNotes(wr.getBghNotes());

        List<Nq52WorkResultTaskItem> tasks = parseTasksJson(wr.getTasksDataJson());
        if (tasks.isEmpty()) {
            tasks = createBlankTasks();
        }
        form.setTasks(tasks);

        // Luôn tính toán lại số liệu thống kê chuẩn xác từ danh sách nhiệm vụ
        recalculateSummary(wr, tasks);

        form.setTotalAssigned(wr.getTotalAssigned());
        form.setTotalCompleted(wr.getTotalCompleted());
        form.setTotalUncompleted(wr.getTotalUncompleted());
        form.setCompletionRate(wr.getCompletionRate() != null ? wr.getCompletionRate().doubleValue() : 0.0);

        form.setProgressEarly(wr.getProgressEarly());
        form.setProgressOnTime(wr.getProgressOnTime());
        form.setProgressLate(wr.getProgressLate());
        form.setOnTimeRate(wr.getOnTimeRate() != null ? wr.getOnTimeRate().doubleValue() : 0.0);

        form.setQualityStandard(wr.getQualityStandard());
        form.setQualityExceeded(wr.getQualityExceeded());
        form.setQualitySubstandard(wr.getQualitySubstandard());
        form.setQualityRate(wr.getQualityRate() != null ? wr.getQualityRate().doubleValue() : 0.0);

        return form;
    }

    public void recalculateSummary(Nq52WorkResult wr, List<Nq52WorkResultTaskItem> tasks) {
        if (tasks == null || tasks.isEmpty()) {
            wr.setTotalAssigned(0);
            wr.setTotalCompleted(0);
            wr.setTotalUncompleted(0);
            wr.setCompletionRate(BigDecimal.ZERO);
            wr.setProgressEarly(0);
            wr.setProgressOnTime(0);
            wr.setProgressLate(0);
            wr.setOnTimeRate(BigDecimal.ZERO);
            wr.setQualityStandard(0);
            wr.setQualityExceeded(0);
            wr.setQualitySubstandard(0);
            wr.setQualityRate(BigDecimal.ZERO);
            return;
        }

        // Chỉ tính các công việc có nội dung (không tính dòng trắng đang chờ người dùng nhập)
        List<Nq52WorkResultTaskItem> validTasks = tasks.stream()
                .filter(t -> t.getContent() != null && !t.getContent().isBlank())
                .toList();

        if (validTasks.isEmpty()) {
            wr.setTotalAssigned(0);
            wr.setTotalCompleted(0);
            wr.setTotalUncompleted(0);
            wr.setCompletionRate(BigDecimal.ZERO);
            wr.setProgressEarly(0);
            wr.setProgressOnTime(0);
            wr.setProgressLate(0);
            wr.setOnTimeRate(BigDecimal.ZERO);
            wr.setQualityStandard(0);
            wr.setQualityExceeded(0);
            wr.setQualitySubstandard(0);
            wr.setQualityRate(BigDecimal.ZERO);
            return;
        }

        int total = validTasks.size();
        int completed = 0;
        int uncompleted = 0;
        int early = 0;
        int onTime = 0;
        int late = 0;
        int standard = 0;
        int exceeded = 0;
        int substandard = 0;

        for (Nq52WorkResultTaskItem t : validTasks) {
            if ("COMPLETED".equalsIgnoreCase(t.getStatus())) {
                completed++;
            } else {
                uncompleted++;
            }

            if ("EARLY".equalsIgnoreCase(t.getTimeProgress())) early++;
            else if ("ON_TIME".equalsIgnoreCase(t.getTimeProgress())) onTime++;
            else if ("LATE".equalsIgnoreCase(t.getTimeProgress())) late++;

            if ("EXCEEDED".equalsIgnoreCase(t.getQuality())) exceeded++;
            else if ("STANDARD".equalsIgnoreCase(t.getQuality())) standard++;
            else if ("SUBSTANDARD".equalsIgnoreCase(t.getQuality())) substandard++;
        }

        wr.setTotalAssigned(total);
        wr.setTotalCompleted(completed);
        wr.setTotalUncompleted(uncompleted);

        double compRate = total > 0 ? (double) completed / total * 100.0 : 0.0;
        wr.setCompletionRate(BigDecimal.valueOf(compRate).setScale(2, RoundingMode.HALF_UP));

        wr.setProgressEarly(early);
        wr.setProgressOnTime(onTime);
        wr.setProgressLate(late);

        double onTimeR = total > 0 ? (double) (early + onTime) / total * 100.0 : 0.0;
        wr.setOnTimeRate(BigDecimal.valueOf(onTimeR).setScale(2, RoundingMode.HALF_UP));

        wr.setQualityStandard(standard);
        wr.setQualityExceeded(exceeded);
        wr.setQualitySubstandard(substandard);

        double qualR = total > 0 ? (double) (standard + exceeded) / total * 100.0 : 0.0;
        wr.setQualityRate(BigDecimal.valueOf(qualR).setScale(2, RoundingMode.HALF_UP));
    }

    public List<Nq52WorkResultTaskItem> parseTasksJson(String json) {
        if (json == null || json.isBlank()) return new ArrayList<>();
        try {
            return objectMapper.readValue(json, new TypeReference<List<Nq52WorkResultTaskItem>>() {});
        } catch (Exception e) {
            log.error("Lỗi khi đọc JSON nhiệm vụ: {}", e.getMessage());
            return new ArrayList<>();
        }
    }

    public boolean canView(User user, Nq52WorkResult wr) {
        if (user == null || wr == null) return false;
        if (wr.getUser() != null && wr.getUser().getId().equals(user.getId())) return true;
        if (hasPermission(user, com.school.doceval.role.Permission.NQ52_USER_FORMS_VIEW)) return true;
        if (!hasPermission(user, PERM_NQ52_REVIEW)) return false;
        if (isSystemAdmin(user)) return true;
        if (isPrincipal(user)) return isManagementTarget(wr);
        if (isVicePrincipalOrBgh(user)) return (!isManagementTarget(wr) || isDeptHeadTarget(wr)) && sameCampus(user, wr);
        return isDeptLeaderOf(user, wr);
    }

    public boolean canReview(User user, Nq52WorkResult wr) {
        if (user == null || wr == null) return false;
        if (isPrincipalTarget(wr)) return false;
        if (!hasPermission(user, PERM_NQ52_REVIEW)) return false;
        if (isSystemAdmin(user)) return wr.getStatus() != Nq52Status.DRAFT;
        if (isDeptHeadTarget(wr)) {
            return isVicePrincipalOrBgh(user) && sameCampus(user, wr) && wr.getStatus() != Nq52Status.DRAFT;
        }
        if (isManagementTarget(wr)) {
            return isPrincipal(user) && wr.getStatus() != Nq52Status.DRAFT;
        }
        return canDeptReview(user, wr);
    }

    public boolean canDeptReview(User user, Nq52WorkResult wr) {
        if (user == null || wr == null) return false;
        if (isPrincipalTarget(wr)) return false;
        if (!hasPermission(user, PERM_NQ52_REVIEW)) return false;
        if (isDeptHeadTarget(wr)) {
            return isVicePrincipalOrBgh(user) && sameCampus(user, wr)
                    && (wr.getStatus() == Nq52Status.SUBMITTED || wr.getStatus() == Nq52Status.REVIEWED);
        }
        return isDeptLeaderOf(user, wr) && (wr.getStatus() == Nq52Status.SUBMITTED || wr.getStatus() == Nq52Status.REVIEWED);
    }

    public boolean canBghReview(User user, Nq52WorkResult wr) {
        if (user == null || wr == null) return false;
        if (isPrincipalTarget(wr)) return false;
        if (!hasPermission(user, PERM_NQ52_REVIEW)) return false;
        if (isSystemAdmin(user)) {
            return wr.getStatus() != Nq52Status.DRAFT;
        }
        if (isDeptHeadTarget(wr)) {
            return isPrincipal(user) && (wr.getStatus() == Nq52Status.REVIEWED || wr.getStatus() == Nq52Status.COUNCIL_REVIEWED);
        }
        if (isManagementTarget(wr)) {
            return isPrincipal(user) && wr.getStatus() != Nq52Status.DRAFT;
        }
        return isVicePrincipalOrBgh(user)
                && sameCampus(user, wr)
                && (wr.getStatus() == Nq52Status.REVIEWED || wr.getStatus() == Nq52Status.COUNCIL_REVIEWED);
    }

    private static final String PERM_NQ52_REVIEW = "NQ52_REVIEW";

    public boolean isSystemAdmin(User user) {
        return hasRole(user, "ADMIN");
    }

    public boolean isPrincipal(User user) {
        return user != null && user.isPrincipalByPositionGroup();
    }

    public boolean isPrincipalTarget(Nq52WorkResult wr) {
        return wr != null && isPrincipal(wr.getUser());
    }

    public boolean isVicePrincipalOrBgh(User user) {
        if (user == null || isPrincipal(user)) return false;
        return user.isVicePrincipalByPositionGroup() || hasRole(user, "BGH");
    }

    public boolean isDeptHeadUser(User u) {
        if (u == null) return false;
        if (isSystemAdmin(u) || u.isBghByPositionGroup() || hasRole(u, "BGH")) return false;
        return u.isDepartmentHeadByPositionGroup() || hasRole(u, "DEPT_LEADER");
    }

    public boolean isDeptHeadTarget(Nq52WorkResult wr) {
        return wr != null && isDeptHeadUser(wr.getUser());
    }

    public boolean isManagementTarget(Nq52WorkResult wr) {
        return wr != null && wr.getUser() != null
                && (wr.getUser().isManagementPositionByPositionGroup() || isDeptHeadUser(wr.getUser()));
    }

    public boolean isDeptLeaderOf(User user, Nq52WorkResult wr) {
        if (user == null || wr == null || user.getDepartment() == null || user.getCampus() == null) return false;
        if (wr.getUser() != null && user.getId() != null && user.getId().equals(wr.getUser().getId())) return false;
        if (isManagementTarget(wr)) return false;
        boolean isLeader = hasRole(user, "DEPT_LEADER")
                || hasPermission(user, PERM_NQ52_REVIEW)
                || user.isDepartmentHeadByPositionGroup();
        if (!isLeader) return false;

        return sameCampus(user, wr)
                && wr.getDepartment() != null
                && user.getDepartment().getId().equals(wr.getDepartment().getId());
    }

    private boolean sameCampus(User user, Nq52WorkResult wr) {
        return user != null && wr != null
                && user.getCampus() != null
                && wr.getUser() != null && wr.getUser().getCampus() != null
                && user.getCampus().getId().equals(wr.getUser().getCampus().getId());
    }

    public boolean isAdmin(User user) {
        if (user == null) return false;
        return isSystemAdmin(user) || hasRole(user, "BGH") || user.isBghByPositionGroup();
    }

    public boolean isReviewer(User user) {
        if (user == null) return false;
        return hasPermission(user, PERM_NQ52_REVIEW);
    }

    private boolean hasRole(User user, String roleCode) {
        if (user == null || user.getRoles() == null) return false;
        return user.getRoles().stream().anyMatch(r -> roleCode.equalsIgnoreCase(r.getCode()));
    }

    private boolean hasPermission(User user, String permCode) {
        if (user == null || user.getRoles() == null) return false;
        return user.getRoles().stream()
                .filter(r -> r.getPermissions() != null)
                .flatMap(r -> r.getPermissions().stream())
                .anyMatch(p -> permCode.equalsIgnoreCase(p.getCode()));
    }

    public List<Nq52WorkResultTaskItem> createBlankTasks() {
        List<Nq52WorkResultTaskItem> list = new ArrayList<>();
        list.add(createTask("task_1", "I", 1, "", "NORMAL", "LEAD", "COMPLETED", "", "ON_TIME", "STANDARD"));
        list.add(createTask("task_2", "II", 1, "", "NORMAL", "LEAD", "COMPLETED", "", "ON_TIME", "STANDARD"));
        list.add(createTask("task_3", "III", 1, "", "NORMAL", "LEAD", "COMPLETED", "", "ON_TIME", "STANDARD"));
        list.add(createTask("task_4", "IV", 1, "", "NORMAL", "LEAD", "COMPLETED", "", "ON_TIME", "STANDARD"));
        return list;
    }

    private Nq52WorkResultTaskItem createTask(String id, String cat, int order, String content, String nature, String role, String status, String timeReq, String timeProg, String quality) {
        Nq52WorkResultTaskItem item = new Nq52WorkResultTaskItem(id, cat, order, content);
        item.setNature(nature);
        item.setRole(role);
        item.setStatus(status);
        item.setTimeRequired(timeReq);
        item.setTimeProgress(timeProg);
        item.setQuality(quality);
        return item;
    }

    private String removeAccents(String text) {
        if (text == null) return "Giao_Vien";
        String normalized = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD);
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
        return pattern.matcher(normalized).replaceAll("").replace("đ", "d").replace("Đ", "D");
    }
}

