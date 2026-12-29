package com.school.doceval.user;

import com.school.doceval.campus.Campus;
import com.school.doceval.department.Department;
import com.school.doceval.role.Role;
import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "last_name", nullable = false, length = 100)
    private String lastName;

    @Column(name = "given_name", nullable = false, length = 200)
    private String givenName;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Column(name = "gender", length = 20)
    private String gender;

    @Column(name = "position_title", length = 200)
    private String positionTitle;

    @Column(name = "job_position", length = 200)
    private String jobPosition;

    @Column(name = "position_group", length = 200)
    private String positionGroup;

    @Column(name = "contract_type", length = 200)
    private String contractType;

    @Column(name = "teaching_subject", length = 200)
    private String teachingSubject;

    @Column(name = "moet_id", length = 50)
    private String moetId;

    @Column(name = "account_type", nullable = false, length = 50)
    private String accountType = "Tài khoản thường";

    @Column(name = "password_changed_at")
    private Instant passwordChangedAt;

    @Column(name = "password_expires_at")
    private Instant passwordExpiresAt;

    @Column(name = "password_changed", nullable = false)
    private boolean passwordChanged = false;

    @Column(nullable = false, unique = true, length = 320)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 500)
    private String passwordHash;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id")
    private Department department;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "campus_id")
    private Campus campus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private UserStatus status = UserStatus.PENDING_EMAIL;

    @Column(name = "lock_reason", length = 1000)
    private String lockReason;

    @Column(name = "locked_at")
    private Instant lockedAt;

    @Column(name = "token_version", nullable = false)
    private int tokenVersion = 0;

    @Column(name = "failed_login_count", nullable = false)
    private int failedLoginCount = 0;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "user_roles",
        joinColumns = @JoinColumn(name = "user_id"),
        inverseJoinColumns = @JoinColumn(name = "role_id")
    )
    private Set<Role> roles = new HashSet<>();

    public User() {}

    // === Getters and Setters ===

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }

    public String getGivenName() { return givenName; }
    public void setGivenName(String givenName) { this.givenName = givenName; }

    public String getFullName() {
        String l = lastName == null ? "" : lastName.trim();
        String g = givenName == null ? "" : givenName.trim();
        if (l.isEmpty()) return g;
        if (g.isEmpty()) return l;
        return l + " " + g;
    }

    public LocalDate getDateOfBirth() { return dateOfBirth; }
    public void setDateOfBirth(LocalDate dateOfBirth) { this.dateOfBirth = dateOfBirth; }

    public String getGender() { return gender; }
    public void setGender(String gender) { this.gender = gender; }

    public String getPositionTitle() { return positionTitle; }
    public void setPositionTitle(String positionTitle) { this.positionTitle = positionTitle; }

    public String getJobPosition() { return jobPosition; }
    public void setJobPosition(String jobPosition) { this.jobPosition = jobPosition; }

    public String getPositionGroup() { return positionGroup; }
    public void setPositionGroup(String positionGroup) { this.positionGroup = positionGroup; }

    public String getContractType() { return contractType; }
    public void setContractType(String contractType) { this.contractType = contractType; }

    public String getTeachingSubject() { return teachingSubject; }
    public void setTeachingSubject(String teachingSubject) { this.teachingSubject = teachingSubject; }

    public String getMoetId() { return moetId; }
    public void setMoetId(String moetId) { this.moetId = moetId; }

    public String getAccountType() { return accountType; }
    public void setAccountType(String accountType) { this.accountType = accountType; }

    public Instant getPasswordChangedAt() { return passwordChangedAt; }
    public void setPasswordChangedAt(Instant passwordChangedAt) { this.passwordChangedAt = passwordChangedAt; }

    public Instant getPasswordExpiresAt() { return passwordExpiresAt; }
    public void setPasswordExpiresAt(Instant passwordExpiresAt) { this.passwordExpiresAt = passwordExpiresAt; }

    public boolean isPasswordChanged() { return passwordChanged; }
    public void setPasswordChanged(boolean passwordChanged) { this.passwordChanged = passwordChanged; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }

    public Department getDepartment() { return department; }
    public void setDepartment(Department department) { this.department = department; }

    public Campus getCampus() { return campus; }
    public void setCampus(Campus campus) { this.campus = campus; }

    public UserStatus getStatus() { return status; }
    public void setStatus(UserStatus status) { this.status = status; }

    public String getLockReason() { return lockReason; }
    public void setLockReason(String lockReason) { this.lockReason = lockReason; }

    public Instant getLockedAt() { return lockedAt; }
    public void setLockedAt(Instant lockedAt) { this.lockedAt = lockedAt; }

    public int getTokenVersion() { return tokenVersion; }
    public void setTokenVersion(int tokenVersion) { this.tokenVersion = tokenVersion; }
    public void incrementTokenVersion() { this.tokenVersion++; }

    public int getFailedLoginCount() { return failedLoginCount; }
    public void setFailedLoginCount(int failedLoginCount) { this.failedLoginCount = failedLoginCount; }

    public Instant getLockedUntil() { return lockedUntil; }
    public void setLockedUntil(Instant lockedUntil) { this.lockedUntil = lockedUntil; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    public Set<Role> getRoles() { return roles; }
    public void setRoles(Set<Role> roles) { this.roles = roles; }

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = Instant.now();
    }

    /**
     * Kiểm tra tạm khoá do sai mật khẩu nhiều lần
     */
    public boolean isTemporarilyLocked() {
        return lockedUntil != null && Instant.now().isBefore(lockedUntil);
    }

    /**
     * Xác định người dùng thuộc diện Hợp đồng lao động hay Viên chức dựa trên contractType
     */
    public boolean isContractLabor() {
        if (contractType == null || contractType.isBlank()) {
            return false;
        }
        String lower = contractType.trim().toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("viên chức")) {
            return false;
        }
        return lower.contains("hợp đồng");
    }

    /**
     * Kiểm tra người dùng có thông tin Nhóm chức vụ là Tổ trưởng hoặc Tổ phó chuyên môn không
     */
    public boolean isDepartmentHeadByPositionGroup() {
        if (positionGroup == null || positionGroup.isBlank()) {
            return false;
        }
        String lower = positionGroup.trim().toLowerCase(java.util.Locale.ROOT);
        return lower.contains("tổ trưởng") || lower.contains("tổ phó");
    }

    /**
     * Kiểm tra người dùng thuộc Ban Giám Hiệu theo Nhóm chức vụ (Hiệu trưởng, Phó hiệu trưởng).
     */
    public boolean isBghByPositionGroup() {
        if (positionGroup == null || positionGroup.isBlank()) {
            return false;
        }
        return positionGroup.trim().toLowerCase(java.util.Locale.ROOT).contains("hiệu trưởng");
    }

    /**
     * Kiểm tra người dùng giữ chức vụ quản lý nộp thẳng lên Hiệu trưởng:
     * Phó hiệu trưởng, Tổ trưởng chuyên môn, Tổ phó chuyên môn.
     */
    public boolean isManagementPositionByPositionGroup() {
        if (positionGroup == null || positionGroup.isBlank()) {
            return false;
        }
        String lower = positionGroup.trim().toLowerCase(java.util.Locale.ROOT);
        return lower.contains("phó hiệu trưởng")
                || lower.contains("tổ trưởng")
                || lower.contains("tổ phó");
    }

    /**
     * Kiểm tra người dùng có Nhóm chức vụ là Hiệu trưởng (loại trừ Phó hiệu trưởng).
     */
    public boolean isPrincipalByPositionGroup() {
        if (positionGroup == null || positionGroup.isBlank()) {
            return false;
        }
        String lower = positionGroup.trim().toLowerCase(java.util.Locale.ROOT);
        return lower.contains("hiệu trưởng") && !lower.contains("phó hiệu trưởng");
    }

    /**
     * Kiểm tra người dùng có Nhóm chức vụ là Phó hiệu trưởng không.
     */
    public boolean isVicePrincipalByPositionGroup() {
        if (positionGroup == null || positionGroup.isBlank()) {
            return false;
        }
        return positionGroup.trim().toLowerCase(java.util.Locale.ROOT).contains("phó hiệu trưởng");
    }

    /**
     * Xác định nội dung hiển thị cho mục "Chức vụ, chức danh" từ dữ liệu hồ sơ thật:
     * - Vị trí việc làm là Nhân viên hoặc Cán bộ quản lý -> hiển thị Nhóm chức vụ.
     * - Vị trí việc làm là Giáo viên -> hiển thị "Giáo viên " + Môn dạy (nếu có).
     */
    public String resolveDisplayPositionTitle() {
        String jp = jobPosition != null ? jobPosition.trim().toLowerCase(java.util.Locale.ROOT) : "";
        String pg = positionGroup != null ? positionGroup.trim() : "";
        String ts = teachingSubject != null ? teachingSubject.trim() : "";
        String pt = positionTitle != null ? positionTitle.trim() : "";

        if (jp.contains("nhân viên") || jp.contains("quản lý")) {
            if (!pg.isEmpty()) return pg;
            if (!pt.isEmpty()) return pt;
            return jobPosition.trim();
        }
        if (jp.contains("giáo viên")) {
            if (!ts.isEmpty()) {
                return ts.toLowerCase(java.util.Locale.ROOT).startsWith("giáo viên")
                        ? ts
                        : "Giáo viên " + ts;
            }
            return !pt.isEmpty() ? pt : "Giáo viên";
        }
        if (!pg.isEmpty()) return pg;
        if (!pt.isEmpty()) return pt;
        return (jobPosition != null && !jobPosition.isBlank()) ? jobPosition.trim() : "Giáo viên/ Nhân viên";
    }
}
