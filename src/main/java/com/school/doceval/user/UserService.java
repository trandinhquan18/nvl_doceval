package com.school.doceval.user;

import com.school.doceval.audit.AuditService;
import com.school.doceval.auth.EmailVerificationCodeRepository;
import com.school.doceval.auth.PasswordResetTokenRepository;
import com.school.doceval.auth.RefreshTokenRepository;
import com.school.doceval.campus.Campus;
import com.school.doceval.campus.CampusRepository;
import com.school.doceval.common.exception.BusinessException;
import com.school.doceval.common.exception.FieldValidationException;
import com.school.doceval.common.exception.ResourceNotFoundException;
import com.school.doceval.department.Department;
import com.school.doceval.department.DepartmentRepository;
import com.school.doceval.mail.EmailOutboxRepository;
import com.school.doceval.mail.EmailService;
import com.school.doceval.notification.NotificationRepository;
import com.school.doceval.role.Role;
import com.school.doceval.role.RoleRepository;
import com.school.doceval.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final DepartmentRepository departmentRepository;
    private final CampusRepository campusRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final EmailVerificationCodeRepository otpRepository;
    private final PasswordResetTokenRepository resetTokenRepository;
    private final NotificationRepository notificationRepository;
    private final EmailOutboxRepository emailOutboxRepository;
    private final EmailService emailService;
    private final AuditService auditService;
    private final PasswordEncoder passwordEncoder;

    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entityManager;

    @org.springframework.beans.factory.annotation.Value("${app.base-url:http://localhost:8080}")
    private String appBaseUrl;

    public UserService(UserRepository userRepository,
                       RoleRepository roleRepository,
                       DepartmentRepository departmentRepository,
                       CampusRepository campusRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       EmailVerificationCodeRepository otpRepository,
                       PasswordResetTokenRepository resetTokenRepository,
                       NotificationRepository notificationRepository,
                       EmailOutboxRepository emailOutboxRepository,
                       EmailService emailService,
                       AuditService auditService,
                       PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.departmentRepository = departmentRepository;
        this.campusRepository = campusRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.otpRepository = otpRepository;
        this.resetTokenRepository = resetTokenRepository;
        this.notificationRepository = notificationRepository;
        this.emailOutboxRepository = emailOutboxRepository;
        this.emailService = emailService;
        this.auditService = auditService;
        this.passwordEncoder = passwordEncoder;
    }

    public record CampusStaffSummary(Long campusId, String campusName, long count) {}
    public record StaffDirectoryStats(long totalStaff, List<CampusStaffSummary> campusCounts) {}

    @Transactional(readOnly = true)
    public StaffDirectoryStats getNonAdminStaffDirectoryStats() {
        List<Object[]> rows = userRepository.countNonAdminUsersByCampusId();
        Map<Long, Long> countByCampusId = new HashMap<>();
        long total = 0L;
        long unassigned = 0L;
        for (Object[] row : rows) {
            Long cId = (Long) row[0];
            long cnt = ((Number) row[1]).longValue();
            total += cnt;
            if (cId == null) {
                unassigned += cnt;
            } else {
                countByCampusId.put(cId, cnt);
            }
        }
        List<CampusStaffSummary> campusCounts = new java.util.ArrayList<>();
        for (Campus c : campusRepository.findAll()) {
            campusCounts.add(new CampusStaffSummary(c.getId(), c.getName(), countByCampusId.getOrDefault(c.getId(), 0L)));
        }
        if (unassigned > 0) {
            campusCounts.add(new CampusStaffSummary(null, "Chưa phân điểm trường", unassigned));
        }
        return new StaffDirectoryStats(total, campusCounts);
    }

    public Page<User> searchUsers(String search, UserStatus status, Long departmentId, Long campusId, Pageable pageable) {
        String cleanSearch = (search != null && !search.trim().isEmpty()) ? search.trim() : null;
        return userRepository.searchUsers(cleanSearch, status, departmentId, campusId, pageable);
    }

    public User getById(Long id) {
        return userRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng."));
    }

    @Transactional
    public User createUser(String lastName, String givenName, String email, String password,
                           java.time.LocalDate dateOfBirth, String positionTitle,
                           String jobPosition, String positionGroup, String contractType, String teachingSubject,
                           Long departmentId, Long campusId, List<Long> roleIds) {
        String normalizedEmail = email.trim().toLowerCase();
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new FieldValidationException("email", "Duplicate", "Email này đã được sử dụng.");
        }

        Department department = departmentRepository.findById(departmentId)
            .orElseThrow(() -> new BusinessException("Bộ môn không tồn tại."));
        Campus campus = campusRepository.findById(campusId)
            .orElseThrow(() -> new BusinessException("Phân hiệu không tồn tại."));

        User user = new User();
        user.setLastName(lastName.trim());
        user.setGivenName(givenName.trim());
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setDateOfBirth(dateOfBirth);
        user.setPositionTitle(trimToNull(positionTitle));
        user.setJobPosition(trimToNull(jobPosition));
        user.setPositionGroup(trimToNull(positionGroup));
        user.setContractType(trimToNull(contractType));
        user.setTeachingSubject(trimToNull(teachingSubject));
        user.setDepartment(department);
        user.setCampus(campus);
        user.setStatus(UserStatus.ACTIVE); // Tạo trực tiếp bởi BGH thì ACTIVE luôn

        if (roleIds != null && !roleIds.isEmpty()) {
            Set<Role> selectedRoles = new HashSet<>(roleRepository.findAllById(roleIds));
            boolean assignsAdmin = selectedRoles.stream().anyMatch(r -> "ADMIN".equalsIgnoreCase(r.getCode()));
            if (assignsAdmin && !currentUserHasAdminRole()) {
                throw new BusinessException("Chỉ tài khoản có vai trò ADMIN mới được phép gán quyền ADMIN.");
            }
            user.setRoles(selectedRoles);
        } else {
            Role teacherRole = roleRepository.findByCode("TEACHER")
                .orElseThrow(() -> new BusinessException("Vai trò TEACHER không tồn tại."));
            user.getRoles().add(teacherRole);
        }

        user = userRepository.save(user);
        String loginUrl = appBaseUrl.replaceAll("/+$", "") + "/login";
        emailService.sendAccountWithDefaultPassword(normalizedEmail, user.getFullName(), password, loginUrl);
        auditService.log("USER_CREATE", "USER", user.getId(), "Tạo tài khoản: " + user.getEmail());
        return user;
    }

    @Transactional
    public User updateUser(Long id, String lastName, String givenName,
                           java.time.LocalDate dateOfBirth, String positionTitle,
                           String jobPosition, String positionGroup,
                           String contractType, String teachingSubject,
                           Long departmentId, Long campusId, List<Long> roleIds) {
        User user = getById(id);

        Department department = departmentRepository.findById(departmentId)
            .orElseThrow(() -> new BusinessException("Bộ môn không tồn tại."));
        Campus campus = campusRepository.findById(campusId)
            .orElseThrow(() -> new BusinessException("Phân hiệu không tồn tại."));

        user.setLastName(lastName.trim());
        user.setGivenName(givenName.trim());
        user.setDateOfBirth(dateOfBirth);
        if (currentUserHasAdminRole()) {
            user.setPositionTitle(trimToNull(positionTitle));
            user.setJobPosition(trimToNull(jobPosition));
            user.setPositionGroup(trimToNull(positionGroup));
        }
        user.setContractType(trimToNull(contractType));
        user.setTeachingSubject(trimToNull(teachingSubject));
        user.setDepartment(department);
        user.setCampus(campus);

        if (roleIds != null) {
            Set<Role> roles = new HashSet<>(roleRepository.findAllById(roleIds));
            // Kiểm tra không gỡ bỏ ADMIN cuối cùng
            boolean wasAdmin = user.getRoles().stream().anyMatch(r -> "ADMIN".equals(r.getCode()));
            boolean willBeAdmin = roles.stream().anyMatch(r -> "ADMIN".equals(r.getCode()));
            if ((wasAdmin || willBeAdmin) && !currentUserHasAdminRole()) {
                throw new BusinessException("Chỉ tài khoản có vai trò ADMIN mới được phép chỉnh sửa hoặc gán quyền ADMIN.");
            }
            if (wasAdmin && !willBeAdmin && userRepository.countAdmins() <= 1) {
                throw new BusinessException("Không thể gỡ vai trò ADMIN của tài khoản Ban Giám Hiệu cuối cùng.");
            }
            user.setRoles(roles);
            user.incrementTokenVersion(); // Đổi vai trò -> vô hiệu hoá token ngay
        }

        user.setUpdatedAt(Instant.now());
        user = userRepository.save(user);
        auditService.log("USER_UPDATE", "USER", user.getId(), "Cập nhật tài khoản: " + user.getEmail());
        return user;
    }

    @Transactional
    public void approveUser(Long id) {
        User user = getById(id);
        if (user.getStatus() != UserStatus.PENDING_APPROVAL) {
            throw new BusinessException("Chỉ có thể phê duyệt tài khoản ở trạng thái chờ duyệt.");
        }

        user.setStatus(UserStatus.ACTIVE);
        userRepository.save(user);

        // Gửi email thông báo phê duyệt
        Map<String, Object> payload = new HashMap<>();
        payload.put("name", user.getFullName());
        emailService.queueEmail(user.getEmail(), "Tài khoản của bạn đã được kích hoạt", "mail/mail-account-approved", payload);

        auditService.log("USER_APPROVE", "USER", user.getId(), "Phê duyệt tài khoản: " + user.getEmail());
    }

    @Transactional
    public void lockUser(Long id, String reason) {
        User user = getById(id);
        if (reason == null || reason.trim().isEmpty()) {
            throw new BusinessException("Lý do khoá tài khoản không được để trống.");
        }

        // Không khoá chính mình hoặc khoá admin cuối cùng
        boolean isAdmin = user.getRoles().stream().anyMatch(r -> "ADMIN".equals(r.getCode()));
        if (isAdmin && userRepository.countAdmins() <= 1) {
            throw new BusinessException("Không thể khoá tài khoản Ban Giám Hiệu cuối cùng.");
        }

        user.setStatus(UserStatus.LOCKED);
        user.setLockReason(reason.trim());
        user.setLockedAt(Instant.now());
        user.incrementTokenVersion(); // Mất hiệu lực ngay lập tức!
        userRepository.save(user);

        auditService.log("USER_LOCK", "USER", user.getId(), "Khoá tài khoản: " + user.getEmail() + ", lý do: " + reason);
    }

    @Transactional
    public void unlockUser(Long id) {
        User user = getById(id);
        if (user.getStatus() != UserStatus.LOCKED) {
            throw new BusinessException("Tài khoản không ở trạng thái bị khoá.");
        }

        user.setStatus(UserStatus.ACTIVE);
        user.setLockReason(null);
        user.setLockedAt(null);
        user.setFailedLoginCount(0);
        user.setLockedUntil(null);
        userRepository.save(user);

        auditService.log("USER_UNLOCK", "USER", user.getId(), "Mở khoá tài khoản: " + user.getEmail());
    }

    /**
     * Xoá giáo viên tuân thủ nghiêm ngặt Quy tắc 4.5a:
     * - Giữ nguyên giáo án (cả file lẫn version).
     * - Ghi snapshot vào mọi giáo án: owner_snapshot_name, owner_snapshot_email,
     *   owner_snapshot_department, owner_snapshot_campus.
     * - lesson_plans.owner_id = NULL.
     * - evaluation_replies.author_id = NULL (giữ author_name_snapshot).
     * - lesson_plan_shares: xoá dòng shared_with_user_id = user.id; giữ nguyên share user đã cấp (granted_by = NULL).
     * - Xoá tokens, OTP, notifications, outbox pending.
     * - Ghi audit_logs (snapshot actor).
     * - Không cho xoá chính mình, không cho xoá ADMIN cuối cùng.
     */
    @Transactional
    public void deleteUser(Long id, String confirmEmail, CurrentUser actor) {
        deleteUser(id, confirmEmail, false, actor);
    }

    @Transactional
    public void deleteUser(Long id, String confirmEmail, boolean deleteAllData, CurrentUser actor) {
        User user = getById(id);

        if (confirmEmail == null || !confirmEmail.trim().equalsIgnoreCase(user.getEmail())) {
            throw new FieldValidationException("confirmEmail", "Mismatch", "Email xác nhận không khớp.");
        }

        if (actor != null && actor.getId().equals(id)) {
            throw new BusinessException("Bạn không thể tự xoá chính mình.");
        }

        boolean isAdmin = user.getRoles().stream().anyMatch(r -> "ADMIN".equals(r.getCode()));
        if (isAdmin && userRepository.countAdmins() <= 1) {
            throw new BusinessException("Không thể xoá tài khoản Ban Giám Hiệu cuối cùng trong hệ thống.");
        }

        String userEmail = user.getEmail();
        String userFullName = user.getFullName();

        if (deleteAllData) {
            // Xoá toàn bộ dữ liệu NQ52 của người dùng: chữ ký số trên phiếu của họ, phiếu Mẫu 03, Mẫu 01TKNV, miễn đánh giá
            entityManager.createNativeQuery(
                    "DELETE FROM nq52_digital_signatures WHERE signer_id = :uid " +
                            "OR (document_type = 'EVALUATION' AND document_id IN (SELECT id FROM nq52_evaluations WHERE user_id = :uid)) " +
                            "OR (document_type = 'WORK_RESULT' AND document_id IN (SELECT id FROM nq52_work_results WHERE user_id = :uid))")
                    .setParameter("uid", id)
                    .executeUpdate();

            // Gỡ tham chiếu duyệt trên phiếu của người khác (nếu tài khoản này từng duyệt cho người khác)
            entityManager.createNativeQuery("UPDATE nq52_evaluations SET reviewer_id = NULL WHERE reviewer_id = :uid")
                    .setParameter("uid", id)
                    .executeUpdate();
            entityManager.createNativeQuery("UPDATE nq52_evaluations SET bgh_reviewer_id = NULL WHERE bgh_reviewer_id = :uid")
                    .setParameter("uid", id)
                    .executeUpdate();
            entityManager.createNativeQuery("UPDATE nq52_work_results SET reviewer_id = NULL WHERE reviewer_id = :uid")
                    .setParameter("uid", id)
                    .executeUpdate();
            entityManager.createNativeQuery("UPDATE nq52_work_results SET bgh_reviewer_id = NULL WHERE bgh_reviewer_id = :uid")
                    .setParameter("uid", id)
                    .executeUpdate();

            // Xoá toàn bộ phiếu đánh giá Mẫu 03, bảng tự đánh giá Mẫu 01TKNV và miễn đánh giá của chính người dùng này
            entityManager.createNativeQuery("DELETE FROM nq52_evaluations WHERE user_id = :uid")
                    .setParameter("uid", id)
                    .executeUpdate();
            entityManager.createNativeQuery("DELETE FROM nq52_work_results WHERE user_id = :uid")
                    .setParameter("uid", id)
                    .executeUpdate();
            entityManager.createNativeQuery("DELETE FROM nq52_exemptions WHERE user_id = :uid")
                    .setParameter("uid", id)
                    .executeUpdate();
        } else {
            // 1. Bảo toàn toàn bộ phiếu đánh giá NQ52 (Mẫu 03): giữ snapshot và ngắt liên kết user_id / reviewer_id
            entityManager.createNativeQuery(
                    "UPDATE nq52_evaluations SET " +
                            "teacher_name_snapshot = COALESCE(NULLIF(teacher_name_snapshot, ''), :fullName), " +
                            "user_id = NULL WHERE user_id = :uid")
                    .setParameter("fullName", userFullName)
                    .setParameter("uid", id)
                    .executeUpdate();
            entityManager.createNativeQuery(
                    "UPDATE nq52_evaluations SET " +
                            "reviewer_name_snapshot = COALESCE(NULLIF(reviewer_name_snapshot, ''), :fullName), " +
                            "reviewer_id = NULL WHERE reviewer_id = :uid")
                    .setParameter("fullName", userFullName)
                    .setParameter("uid", id)
                    .executeUpdate();
            entityManager.createNativeQuery(
                    "UPDATE nq52_evaluations SET " +
                            "bgh_reviewer_name_snapshot = COALESCE(NULLIF(bgh_reviewer_name_snapshot, ''), :fullName), " +
                            "bgh_reviewer_id = NULL WHERE bgh_reviewer_id = :uid")
                    .setParameter("fullName", userFullName)
                    .setParameter("uid", id)
                    .executeUpdate();

            // 2. Bảo toàn toàn bộ bảng tự đánh giá kết quả (Mẫu 01TKNV): giữ snapshot và ngắt liên kết user_id / reviewer_id
            entityManager.createNativeQuery(
                    "UPDATE nq52_work_results SET " +
                            "teacher_name_snapshot = COALESCE(NULLIF(teacher_name_snapshot, ''), :fullName), " +
                            "user_id = NULL WHERE user_id = :uid")
                    .setParameter("fullName", userFullName)
                    .setParameter("uid", id)
                    .executeUpdate();
            entityManager.createNativeQuery(
                    "UPDATE nq52_work_results SET " +
                            "reviewer_name_snapshot = COALESCE(NULLIF(reviewer_name_snapshot, ''), :fullName), " +
                            "reviewer_id = NULL WHERE reviewer_id = :uid")
                    .setParameter("fullName", userFullName)
                    .setParameter("uid", id)
                    .executeUpdate();
            entityManager.createNativeQuery(
                    "UPDATE nq52_work_results SET " +
                            "bgh_reviewer_name_snapshot = COALESCE(NULLIF(bgh_reviewer_name_snapshot, ''), :fullName), " +
                            "bgh_reviewer_id = NULL WHERE bgh_reviewer_id = :uid")
                    .setParameter("fullName", userFullName)
                    .setParameter("uid", id)
                    .executeUpdate();

            // 3. Bảo toàn bản ghi chữ ký số điện tử: giữ signer_name_snapshot và ngắt signer_id
            entityManager.createNativeQuery(
                    "UPDATE nq52_digital_signatures SET " +
                            "signer_name_snapshot = COALESCE(NULLIF(signer_name_snapshot, ''), :fullName), " +
                            "signer_id = NULL WHERE signer_id = :uid")
                    .setParameter("fullName", userFullName)
                    .setParameter("uid", id)
                    .executeUpdate();
        }

        // 4. Xoá refresh_tokens, email_verification_codes, password_reset_tokens, notifications, outbox
        refreshTokenRepository.deleteByUserId(id);
        otpRepository.deleteByUserId(id);
        resetTokenRepository.deleteByUserId(id);
        notificationRepository.deleteByUserId(id);
        emailOutboxRepository.deletePendingByEmail(userEmail);

        // 5. Ghi audit log
        auditService.log("USER_DELETE", "USER", id,
                (deleteAllData ? "Xoá người dùng và toàn bộ dữ liệu NQ52: " : "Xoá người dùng: ") + userEmail);

        // 6. Xoá user entity
        userRepository.delete(user);
        log.info("Deleted user {}", userEmail);
    }

    @Transactional
    public void updateProfile(Long userId, String fullName, java.time.LocalDate dateOfBirth,
                              String gender,
                              String positionTitle, String jobPosition, String positionGroup,
                              String contractType, String teachingSubject,
                              Long departmentId, Long campusId) {
        User user = getById(userId);
        Department department = departmentRepository.findById(departmentId)
            .orElseThrow(() -> new BusinessException("Bộ môn không tồn tại."));

        String normalized = fullName == null ? "" : fullName.trim().replaceAll("\\s+", " ");
        int firstSpace = normalized.indexOf(' ');
        if (firstSpace > 0) {
            user.setLastName(normalized.substring(0, firstSpace));
            user.setGivenName(normalized.substring(firstSpace + 1));
        } else {
            user.setLastName("");
            user.setGivenName(normalized);
        }
        user.setDateOfBirth(dateOfBirth);
        user.setGender(gender == null || gender.isBlank() ? null : gender.trim());
        user.setPositionTitle(positionTitle == null || positionTitle.isBlank() ? null : positionTitle.trim());
        if (currentUserHasAdminRole()) {
            user.setJobPosition(jobPosition == null || jobPosition.isBlank() ? null : jobPosition.trim());
            user.setPositionGroup(positionGroup == null || positionGroup.isBlank() ? null : positionGroup.trim());
        }
        user.setContractType(contractType == null || contractType.isBlank() ? null : contractType.trim());
        user.setTeachingSubject(teachingSubject == null || teachingSubject.isBlank() ? null : teachingSubject.trim());
        user.setDepartment(department);
        if (currentUserHasAdminRole()) {
            if (campusId == null) {
                throw new FieldValidationException("campusId", "NotNull", "Vui lòng chọn điểm trường / phân hiệu.");
            }
            Campus campus = campusRepository.findById(campusId)
                    .orElseThrow(() -> new BusinessException("Phân hiệu không tồn tại."));
            user.setCampus(campus);
        }
        user.setUpdatedAt(Instant.now());
        userRepository.save(user);

        auditService.log("USER_UPDATE_PROFILE", "USER", user.getId(), "Cập nhật hồ sơ cá nhân");
    }

    private boolean currentUserHasAdminRole() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getAuthorities() == null) {
            return false;
        }
        return auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    private String trimToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
