package com.school.doceval.nq52;

import com.school.doceval.audit.AuditService;
import com.school.doceval.campus.CampusRepository;
import com.school.doceval.department.DepartmentRepository;
import com.school.doceval.security.CurrentUser;
import com.school.doceval.user.User;
import com.school.doceval.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.util.*;

@Controller
@RequestMapping("/nq52/exemptions")
@PreAuthorize("hasAuthority('NQ52_EXEMPTION')")
public class Nq52ExemptionController {

    private final Nq52ExemptionService exemptionService;
    private final CampusRepository campusRepository;
    private final DepartmentRepository departmentRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public Nq52ExemptionController(Nq52ExemptionService exemptionService,
                                   CampusRepository campusRepository,
                                   DepartmentRepository departmentRepository,
                                   UserRepository userRepository,
                                   AuditService auditService) {
        this.exemptionService = exemptionService;
        this.campusRepository = campusRepository;
        this.departmentRepository = departmentRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    @GetMapping
    public String viewExemptions(
            @RequestParam(name = "month", required = false) Integer month,
            @RequestParam(name = "year", required = false) Integer year,
            @RequestParam(name = "campusId", required = false) Long campusId,
            @RequestParam(name = "departmentId", required = false) Long departmentId,
            @RequestParam(name = "search", required = false) String search,
            Model model) {

        LocalDate now = LocalDate.now();
        int targetMonth = (month != null && month >= 1 && month <= 12) ? month : now.getMonthValue();
        int targetYear = (year != null && year >= 2020) ? year : now.getYear();

        List<Nq52ExemptionService.ExemptionUserRow> rows =
                exemptionService.getUsersWithExemptionStatus(targetMonth, targetYear, campusId, departmentId, search);
        long exemptCount = rows.stream().filter(Nq52ExemptionService.ExemptionUserRow::isExempt).count();

        model.addAttribute("pageTitle", "Nhân sự không đánh giá NQ52, NQ109 - Tháng " + targetMonth + "/" + targetYear);
        model.addAttribute("rows", rows);
        model.addAttribute("exemptCount", exemptCount);
        model.addAttribute("totalCount", rows.size());
        model.addAttribute("selectedMonth", targetMonth);
        model.addAttribute("selectedYear", targetYear);
        model.addAttribute("selectedCampusId", campusId);
        model.addAttribute("selectedDepartmentId", departmentId);
        model.addAttribute("search", search != null ? search : "");
        model.addAttribute("campuses", campusRepository.findAll());
        model.addAttribute("departments", departmentRepository.findAll());
        model.addAttribute("years", List.of(2024, 2025, 2026, 2027, 2028));
        return "nq52/exemptions";
    }

    @PostMapping("/save")
    public String saveExemptions(
            @RequestParam("month") int month,
            @RequestParam("year") int year,
            @RequestParam(name = "campusId", required = false) Long campusId,
            @RequestParam(name = "departmentId", required = false) Long departmentId,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "visibleUserIds", required = false) List<Long> visibleUserIds,
            @RequestParam(name = "selectedUserIds", required = false) List<Long> selectedUserIds,
            @RequestParam Map<String, String> allParams,
            @AuthenticationPrincipal CurrentUser currentUser,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {

        User actor = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new IllegalStateException("Không tìm thấy tài khoản."));

        Set<Long> selectedSet = selectedUserIds != null ? new HashSet<>(selectedUserIds) : Set.of();
        Map<Long, String> reasonMap = new HashMap<>();
        if (visibleUserIds != null) {
            for (Long uid : visibleUserIds) {
                String r = allParams.get("reason_" + uid);
                if (r != null) {
                    reasonMap.put(uid, r);
                }
            }
        }

        int savedCount = exemptionService.saveExemptions(month, year, visibleUserIds, selectedSet, reasonMap, actor);
        auditService.log("NQ52_EXEMPTION_SAVE", "NQ52_EXEMPTION", null,
                "Cập nhật danh sách nhân sự không đánh giá NQ52 Tháng " + month + "/" + year
                        + " (" + savedCount + " người trong phạm vi lọc)", request);

        redirectAttributes.addFlashAttribute("successMessage",
                "Đã lưu danh sách nhân sự không làm phiếu đánh giá Tháng " + month + "/" + year
                        + " (" + savedCount + " nhân sự được chọn).");

        StringBuilder redirect = new StringBuilder("redirect:/nq52/exemptions?month=" + month + "&year=" + year);
        if (campusId != null) redirect.append("&campusId=").append(campusId);
        if (departmentId != null) redirect.append("&departmentId=").append(departmentId);
        if (search != null && !search.isBlank()) redirect.append("&search=").append(java.net.URLEncoder.encode(search, java.nio.charset.StandardCharsets.UTF_8));
        return redirect.toString();
    }
}
