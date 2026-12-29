package com.school.doceval.nq52;

import com.school.doceval.campus.CampusRepository;
import com.school.doceval.department.DepartmentRepository;
import com.school.doceval.user.User;
import com.school.doceval.user.UserRepository;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

@Controller
@RequestMapping("/admin/nq52-user-forms")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('NQ52_USER_FORMS_VIEW')")
public class AdminNq52UserFormsController {

    private final Nq52EvaluationRepository evaluationRepository;
    private final Nq52WorkResultRepository workResultRepository;
    private final UserRepository userRepository;
    private final CampusRepository campusRepository;
    private final DepartmentRepository departmentRepository;

    public AdminNq52UserFormsController(Nq52EvaluationRepository evaluationRepository,
                                        Nq52WorkResultRepository workResultRepository,
                                        UserRepository userRepository,
                                        CampusRepository campusRepository,
                                        DepartmentRepository departmentRepository) {
        this.evaluationRepository = evaluationRepository;
        this.workResultRepository = workResultRepository;
        this.userRepository = userRepository;
        this.campusRepository = campusRepository;
        this.departmentRepository = departmentRepository;
    }

    @GetMapping
    public String viewUserForms(
            @RequestParam(name = "userId", required = false) Long userId,
            @RequestParam(name = "month", required = false) Integer month,
            @RequestParam(name = "year", required = false) Integer year,
            @RequestParam(name = "campusId", required = false) Long campusId,
            @RequestParam(name = "departmentId", required = false) Long departmentId,
            @RequestParam(name = "status", required = false) Nq52Status status,
            @RequestParam(name = "search", required = false) String search,
            Model model) {

        Integer targetMonth = (month != null && month >= 1 && month <= 12) ? month : null;
        Integer targetYear = (year != null && year >= 2020) ? year : null;
        String cleanSearch = (search != null && !search.isBlank()) ? search.trim().toLowerCase(Locale.ROOT) : null;

        List<Nq52Evaluation> evaluations = evaluationRepository
                .findDepartmentEvaluationsFiltered(campusId, departmentId, status, targetMonth, targetYear)
                .stream()
                .filter(e -> userId == null || (e.getUser() != null && userId.equals(e.getUser().getId())))
                .filter(e -> cleanSearch == null || matchesSearch(
                        e.getTeacherNameSnapshot(),
                        e.getUser() != null ? e.getUser().getFullName() : null,
                        e.getUser() != null ? e.getUser().getEmail() : null,
                        cleanSearch))
                .toList();

        List<Nq52WorkResult> workResults = workResultRepository
                .findDepartmentWorkResultsFiltered(campusId, departmentId, status, targetMonth, targetYear)
                .stream()
                .filter(r -> userId == null || (r.getUser() != null && userId.equals(r.getUser().getId())))
                .filter(r -> cleanSearch == null || matchesSearch(
                        r.getTeacherNameSnapshot(),
                        r.getUser() != null ? r.getUser().getFullName() : null,
                        r.getUser() != null ? r.getUser().getEmail() : null,
                        cleanSearch))
                .toList();

        User selectedUser = (userId != null) ? userRepository.findById(userId).orElse(null) : null;
        List<User> allUsers = userRepository.findAll(Sort.by(Sort.Direction.ASC, "givenName", "lastName"));

        int currentYear = LocalDate.now().getYear();
        model.addAttribute("pageTitle", "Xem phiếu người dùng");
        model.addAttribute("evaluations", evaluations);
        model.addAttribute("workResults", workResults);
        model.addAttribute("selectedUser", selectedUser);
        model.addAttribute("allUsers", allUsers);
        model.addAttribute("campuses", campusRepository.findAll());
        model.addAttribute("departments", departmentRepository.findAll());
        model.addAttribute("statuses", Nq52Status.values());
        model.addAttribute("selectedUserId", userId);
        model.addAttribute("selectedMonth", targetMonth);
        model.addAttribute("selectedYear", targetYear);
        model.addAttribute("selectedCampusId", campusId);
        model.addAttribute("selectedDepartmentId", departmentId);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("search", search != null ? search.trim() : "");
        model.addAttribute("currentYear", currentYear);

        return "admin/nq52-user-forms";
    }

    private boolean matchesSearch(String snapshotName, String userFullName, String email, String cleanSearch) {
        if (snapshotName != null && snapshotName.toLowerCase(Locale.ROOT).contains(cleanSearch)) return true;
        if (userFullName != null && userFullName.toLowerCase(Locale.ROOT).contains(cleanSearch)) return true;
        return email != null && email.toLowerCase(Locale.ROOT).contains(cleanSearch);
    }
}
