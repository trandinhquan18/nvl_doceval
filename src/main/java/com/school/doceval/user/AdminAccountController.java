package com.school.doceval.user;

import com.school.doceval.campus.CampusRepository;
import com.school.doceval.common.exception.BusinessException;
import com.school.doceval.department.DepartmentRepository;
import com.school.doceval.role.RoleRepository;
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

    public AdminAccountController(UserRepository userRepository,
                                  DepartmentRepository departmentRepository,
                                  CampusRepository campusRepository,
                                  RoleRepository roleRepository,
                                  AdminAccountService adminAccountService) {
        this.userRepository = userRepository;
        this.departmentRepository = departmentRepository;
        this.campusRepository = campusRepository;
        this.roleRepository = roleRepository;
        this.adminAccountService = adminAccountService;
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

        String cleanSearch = (search != null && !search.isBlank()) ? search.trim().toLowerCase(Locale.ROOT) : null;

        Specification<User> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (cleanSearch != null) {
                String pattern = "%" + cleanSearch + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("email")), pattern),
                        cb.like(cb.lower(root.get("lastName")), pattern),
                        cb.like(cb.lower(root.get("givenName")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("moetId"), "")), pattern)
                ));
            }
            if (departmentId != null) {
                predicates.add(cb.equal(root.get("department").get("id"), departmentId));
            }
            if (campusId != null) {
                predicates.add(cb.equal(root.get("campus").get("id"), campusId));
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
        model.addAttribute("search", search);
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
            @RequestParam(name = "moetId", required = false) String moetId,
            @RequestParam(name = "departmentId", required = false) Long departmentId,
            @RequestParam(name = "campusId", required = false) Long campusId,
            @RequestParam(name = "roleIds", required = false) List<Long> roleIds,
            @RequestParam(name = "accountType", required = false) String accountType,
            @RequestParam(name = "status", required = false) UserStatus status,
            RedirectAttributes redirectAttributes) {
        try {
            adminAccountService.updateAccountInfo(
                    id, fullName, dateOfBirth, positionTitle, moetId,
                    departmentId, campusId, roleIds, accountType, status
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
}
