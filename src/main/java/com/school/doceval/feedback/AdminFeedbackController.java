package com.school.doceval.feedback;

import com.school.doceval.audit.AuditService;
import com.school.doceval.security.CurrentUser;
import com.school.doceval.user.User;
import com.school.doceval.user.UserRepository;
import jakarta.persistence.criteria.Predicate;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Controller
@RequestMapping("/admin/feedbacks")
@PreAuthorize("hasRole('ADMIN')")
public class AdminFeedbackController {

    private final FeedbackRepository feedbackRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public AdminFeedbackController(FeedbackRepository feedbackRepository,
                                   UserRepository userRepository,
                                   AuditService auditService) {
        this.feedbackRepository = feedbackRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    @GetMapping
    public String listFeedbacks(
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "category", required = false) String category,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size,
            Model model) {

        String cleanStatus = (status != null && !status.isBlank()) ? status.trim() : null;
        String cleanCategory = (category != null && !category.isBlank()) ? category.trim() : null;
        String cleanSearch = (search != null && !search.isBlank()) ? search.trim().toLowerCase(Locale.ROOT) : null;

        Specification<Feedback> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (cleanStatus != null) {
                predicates.add(cb.equal(root.get("status"), cleanStatus));
            }
            if (cleanCategory != null) {
                predicates.add(cb.equal(root.get("category"), cleanCategory));
            }
            if (cleanSearch != null) {
                String pattern = "%" + cleanSearch + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("subject")), pattern),
                        cb.like(cb.lower(root.get("content")), pattern),
                        cb.like(cb.lower(root.get("user").get("email")), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Feedback> feedbackPage = feedbackRepository.findAll(
                spec,
                PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100), Sort.by(Sort.Direction.DESC, "createdAt"))
        );

        model.addAttribute("pageTitle", "Hòm thư Góp ý");
        model.addAttribute("feedbackPage", feedbackPage);
        model.addAttribute("status", status);
        model.addAttribute("category", category);
        model.addAttribute("search", search);
        model.addAttribute("newCount", feedbackRepository.countByStatus("NEW"));
        model.addAttribute("inProgressCount", feedbackRepository.countByStatus("IN_PROGRESS"));
        model.addAttribute("resolvedCount", feedbackRepository.countByStatus("RESOLVED"));
        model.addAttribute("totalCount", feedbackRepository.count());

        return "admin/feedbacks/feedback-inbox";
    }

    @PostMapping("/{id}/reply")
    public String replyFeedback(
            @PathVariable("id") Long id,
            @RequestParam("status") String status,
            @RequestParam(name = "adminReply", required = false) String adminReply,
            @AuthenticationPrincipal CurrentUser currentUser,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {

        Feedback fb = feedbackRepository.findById(id).orElse(null);
        if (fb == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "Không tìm thấy góp ý.");
            return "redirect:/admin/feedbacks";
        }

        String normalizedStatus = ("IN_PROGRESS".equals(status) || "RESOLVED".equals(status)) ? status : "NEW";
        fb.setStatus(normalizedStatus);

        if (adminReply != null && !adminReply.isBlank()) {
            fb.setAdminReply(adminReply.trim());
            fb.setRepliedAt(Instant.now());
            if (currentUser != null) {
                User admin = userRepository.findById(currentUser.getId()).orElse(null);
                fb.setRepliedBy(admin);
            }
        }

        feedbackRepository.save(fb);
        auditService.log("ADMIN_FEEDBACK_REPLY", "FEEDBACK", fb.getId(),
                "Cập nhật góp ý #" + fb.getId() + " (" + fb.getStatusLabel() + ")", request);

        redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật phản hồi góp ý thành công!");
        return "redirect:/admin/feedbacks";
    }
}
