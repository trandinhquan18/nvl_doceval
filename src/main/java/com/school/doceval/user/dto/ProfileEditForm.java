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

    @Size(max = 20, message = "Giới tính không quá 20 ký tự.", groups = FormatGroup.class)
    private String gender;

    @Size(max = 200, message = "Chức vụ / Chức danh không quá 200 ký tự.", groups = FormatGroup.class)
    private String positionTitle;

    @Size(max = 200, message = "Vị trí việc làm không quá 200 ký tự.", groups = FormatGroup.class)
    private String jobPosition;

    @Size(max = 200, message = "Nhóm chức vụ không quá 200 ký tự.", groups = FormatGroup.class)
    private String positionGroup;

    @Size(max = 200, message = "Hình thức hợp đồng không quá 200 ký tự.", groups = FormatGroup.class)
    private String contractType;

    @Size(max = 200, message = "Môn dạy không quá 200 ký tự.", groups = FormatGroup.class)
    private String teachingSubject;

    @NotNull(message = "Vui lòng chọn tổ chuyên môn.")
    private Long departmentId;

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

    public String getGender() {
        return gender;
    }

    public void setGender(String gender) {
        this.gender = gender == null ? null : gender.trim();
    }

    public String getPositionTitle() {
        return positionTitle;
    }

    public void setPositionTitle(String positionTitle) {
        this.positionTitle = positionTitle == null ? null : positionTitle.trim();
    }

    public String getJobPosition() {
        return jobPosition;
    }

    public void setJobPosition(String jobPosition) {
        this.jobPosition = jobPosition == null ? null : jobPosition.trim();
    }

    public String getPositionGroup() {
        return positionGroup;
    }

    public void setPositionGroup(String positionGroup) {
        this.positionGroup = positionGroup == null ? null : positionGroup.trim();
    }

    public String getContractType() {
        return contractType;
    }

    public void setContractType(String contractType) {
        this.contractType = contractType == null ? null : contractType.trim();
    }

    public String getTeachingSubject() {
        return teachingSubject;
    }

    public void setTeachingSubject(String teachingSubject) {
        this.teachingSubject = teachingSubject == null ? null : teachingSubject.trim();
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
