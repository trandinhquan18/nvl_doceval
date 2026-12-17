package com.school.doceval.user;

import com.school.doceval.campus.CampusRepository;
import com.school.doceval.common.exception.BusinessException;
import com.school.doceval.department.DepartmentRepository;
import com.school.doceval.role.RoleRepository;
import com.school.doceval.security.CurrentUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Controller
@RequestMapping("/admin/accounts")
@PreAuthorize("hasRole('ADMIN')")
public class AdminAccountController {

    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final CampusRepository campusRepository;
    private final RoleRepository roleRepository;
    private final AdminAccountService adminAccountService;
    private final UserService userService;

    public AdminAccountController(UserRepository userRepository,
                                  DepartmentRepository departmentRepository,
                                  CampusRepository campusRepository,
                                  RoleRepository roleRepository,
                                  AdminAccountService adminAccountService,
                                  UserService userService) {
        this.userRepository = userRepository;
        this.departmentRepository = departmentRepository;
        this.campusRepository = campusRepository;
        this.roleRepository = roleRepository;
        this.adminAccountService = adminAccountService;
        this.userService = userService;
    }

    @GetMapping
    public String listAccounts(
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "departmentId", required = false) Long departmentId,
            @RequestParam(name = "campusId", required = false) Long campusId,
            @RequestParam(name = "status", required = false) UserStatus status,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "30") int size,
            Model model) {

        String cleanSearch = (search != null && !search.isBlank())
                ? search.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT)
                : null;

        Specification<User> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (cleanSearch != null) {
                String pattern = "%" + escapeLike(cleanSearch) + "%";
                Expression<String> emailExpr = cb.lower(cb.coalesce(root.get("email"), ""));
                Expression<String> lastNameExpr = cb.lower(cb.coalesce(root.get("lastName"), ""));
                Expression<String> givenNameExpr = cb.lower(cb.coalesce(root.get("givenName"), ""));
                Expression<String> fullNameExpr = cb.trim(cb.concat(cb.concat(lastNameExpr, " "), givenNameExpr));
                Expression<String> reversedNameExpr = cb.trim(cb.concat(cb.concat(givenNameExpr, " "), lastNameExpr));
                Expression<String> moetIdExpr = cb.lower(cb.coalesce(root.get("moetId"), ""));

                List<Predicate> searchOr = new ArrayList<>();
                searchOr.add(cb.like(emailExpr, pattern, '\\'));
                searchOr.add(cb.like(lastNameExpr, pattern, '\\'));
                searchOr.add(cb.like(givenNameExpr, pattern, '\\'));
                searchOr.add(cb.like(fullNameExpr, pattern, '\\'));
                searchOr.add(cb.like(reversedNameExpr, pattern, '\\'));
                searchOr.add(cb.like(moetIdExpr, pattern, '\\'));

                String[] tokens = cleanSearch.split(" ");
                if (tokens.length > 1) {
                    List<Predicate> tokenAnd = new ArrayList<>();
                    for (String token : tokens) {
                        if (!token.isEmpty()) {
                            tokenAnd.add(cb.like(fullNameExpr, "%" + escapeLike(token) + "%", '\\'));
                        }
                    }
                    if (!tokenAnd.isEmpty()) {
                        searchOr.add(cb.and(tokenAnd.toArray(new Predicate[0])));
                    }
                }

                predicates.add(cb.or(searchOr.toArray(new Predicate[0])));
            }
            if (departmentId != null) {
                predicates.add(cb.equal(root.join("department", JoinType.LEFT).get("id"), departmentId));
            }
            if (campusId != null) {
                predicates.add(cb.equal(root.join("campus", JoinType.LEFT).get("id"), campusId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<User> accountsPage = userRepository.findAll(
                spec,
                PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100), Sort.by(Sort.Direction.ASC, "id"))
        );

        model.addAttribute("pageTitle", "Quản lý tài khoản người dùng");
        model.addAttribute("accountsPage", accountsPage);
        model.addAttribute("search", search != null ? search.trim() : null);
        model.addAttribute("departmentId", departmentId);
        model.addAttribute("campusId", campusId);
        model.addAttribute("status", status);
        model.addAttribute("departments", departmentRepository.findAll());
        model.addAttribute("campuses", campusRepository.findAll());
        model.addAttribute("allRoles", roleRepository.findAll());
        model.addAttribute("statuses", UserStatus.values());

        return "admin/users/account-manager";
    }

    @PostMapping("/{id}/update")
    public String updateAccount(
            @PathVariable("id") Long id,
            @RequestParam("fullName") String fullName,
            @RequestParam(name = "dateOfBirth", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateOfBirth,
            @RequestParam(name = "positionTitle", required = false) String positionTitle,
            @RequestParam(name = "jobPosition", required = false) String jobPosition,
            @RequestParam(name = "positionGroup", required = false) String positionGroup,
            @RequestParam(name = "contractType", required = false) String contractType,
            @RequestParam(name = "teachingSubject", required = false) String teachingSubject,
            @RequestParam(name = "moetId", required = false) String moetId,
            @RequestParam(name = "departmentId", required = false) Long departmentId,
            @RequestParam(name = "campusId", required = false) Long campusId,
            @RequestParam(name = "roleIds", required = false) List<Long> roleIds,
            @RequestParam(name = "accountType", required = false) String accountType,
            @RequestParam(name = "status", required = false) UserStatus status,
            RedirectAttributes redirectAttributes) {
        try {
            adminAccountService.updateAccountInfo(
                    id, fullName, dateOfBirth, positionTitle,
                    jobPosition, positionGroup, contractType, teachingSubject,
                    moetId, departmentId, campusId, roleIds, accountType, status
            );
            redirectAttributes.addFlashAttribute("successMessage", "Cập nhật thông tin tài khoản thành công!");
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/accounts";
    }

    @PostMapping("/{id}/change-password")
    public String changeAccountPassword(
            @PathVariable("id") Long id,
            @RequestParam(name = "newPassword", required = false) String newPassword,
            @RequestParam(name = "sendEmail", defaultValue = "false") boolean sendEmail,
            RedirectAttributes redirectAttributes) {
        try {
            String rawPassword = adminAccountService.resetPassword(id, newPassword, sendEmail);
            String msg = "Đã đặt lại mật khẩu thành công (Mật khẩu mới: " + rawPassword + ")";
            if (sendEmail) {
                msg += " và đã gửi thông báo qua email.";
            }
            redirectAttributes.addFlashAttribute("successMessage", msg);
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/accounts";
    }

    @PostMapping("/{id}/lock")
    public String lockAccount(
            @PathVariable("id") Long id,
            @RequestParam(name = "lockReason", required = false) String lockReason,
            RedirectAttributes redirectAttributes) {
        try {
            if (lockReason == null || lockReason.trim().length() < 5) {
                throw new BusinessException("Vui lòng nhập lý do khoá tài khoản tối thiểu 5 ký tự.");
            }
            userService.lockUser(id, lockReason);
            redirectAttributes.addFlashAttribute("successMessage", "Đã khoá tài khoản thành công!");
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/accounts";
    }

    @PostMapping("/{id}/unlock")
    public String unlockAccount(
            @PathVariable("id") Long id,
            RedirectAttributes redirectAttributes) {
        try {
            userService.unlockUser(id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã mở khoá tài khoản thành công!");
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/accounts";
    }

    @PostMapping("/{id}/delete")
    public String deleteAccount(
            @PathVariable("id") Long id,
            @RequestParam(name = "confirmEmail", required = false) String confirmEmail,
            @AuthenticationPrincipal CurrentUser currentUser,
            RedirectAttributes redirectAttributes) {
        try {
            userService.deleteUser(id, confirmEmail, currentUser);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã xoá tài khoản thành công. Toàn bộ hồ sơ đánh giá NQ52, NQ109 của người dùng vẫn được bảo toàn lưu trữ.");
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/accounts";
    }

    @GetMapping("/import-template")
    public ResponseEntity<byte[]> downloadImportTemplate() throws IOException {
        byte[] bytes = adminAccountService.generateImportTemplate();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=Mau_Nhap_Tai_Khoan_NVL.xlsx")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    @PostMapping("/import")
    public String importExcel(
            @RequestParam("file") MultipartFile file,
            RedirectAttributes redirectAttributes) {
        try {
            AdminAccountService.BulkImportResult result = adminAccountService.importFromExcel(file);
            redirectAttributes.addFlashAttribute("importResult", result);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Nhập Excel hoàn tất: Tạo thành công " + result.getCreatedCount()
                            + "/" + result.getTotalRows() + " tài khoản (đã xếp hàng gửi email mật khẩu mặc định).");
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/accounts";
    }

    private static String escapeLike(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
