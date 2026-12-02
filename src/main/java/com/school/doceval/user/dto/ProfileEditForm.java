package com.school.doceval.user.dto;

import com.school.doceval.common.validation.FormatGroup;
import jakarta.validation.GroupSequence;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@GroupSequence({ProfileEditForm.class, FormatGroup.class})
public class ProfileEditForm {

    public static final String NAME_REGEX = "^[\\p{L}][\\p{L} .'’-]*$";

    @NotBlank(message = "Vui lòng nhập họ và tên.")
    @Size(max = 200, message = "Họ và tên không quá 200 ký tự.", groups = FormatGroup.class)
    @Pattern(regexp = NAME_REGEX, message = "Họ và tên chỉ gồm chữ cái và khoảng trắng.", groups = FormatGroup.class)
    private String fullName;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate dateOfBirth;

    @Size(max = 200, message = "Chức vụ / Chức danh không quá 200 ký tự.", groups = FormatGroup.class)
    private String positionTitle;

    @NotNull(message = "Vui lòng chọn tổ chuyên môn.")
    private Long departmentId;

    @NotNull(message = "Vui lòng chọn điểm trường / phân hiệu.")
    private Long campusId;

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName == null ? null : fullName.trim().replaceAll("\\s+", " ");
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public void setDateOfBirth(LocalDate dateOfBirth) {
        this.dateOfBirth = dateOfBirth;
    }

    public String getPositionTitle() {
        return positionTitle;
    }

    public void setPositionTitle(String positionTitle) {
        this.positionTitle = positionTitle == null ? null : positionTitle.trim();
    }

    public Long getDepartmentId() {
        return departmentId;
    }

    public void setDepartmentId(Long departmentId) {
        this.departmentId = departmentId;
    }

    public Long getCampusId() {
        return campusId;
    }

    public void setCampusId(Long campusId) {
        this.campusId = campusId;
    }
}
