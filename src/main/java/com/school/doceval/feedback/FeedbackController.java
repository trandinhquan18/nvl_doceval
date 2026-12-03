package com.school.doceval.feedback;

import com.school.doceval.audit.AuditService;
import com.school.doceval.security.CurrentUser;
import com.school.doceval.user.User;
import com.school.doceval.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/feedback")
public class FeedbackController {

    private final FeedbackRepository feedbackRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public FeedbackController(FeedbackRepository feedbackRepository,
                              UserRepository userRepository,
                              AuditService auditService) {
        this.feedbackRepository = feedbackRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    @GetMapping
    public String feedbackPage(@AuthenticationPrincipal CurrentUser currentUser, Model model) {
        if (currentUser == null) {
            return "redirect:/login";
        }
        model.addAttribute("pageTitle", "Góp ý & Báo lỗi");
        model.addAttribute("myFeedbacks", feedbackRepository.findByUserIdOrderByCreatedAtDesc(currentUser.getId()));
        return "feedback/feedback-page";
    }

    @PostMapping
    public String submitFeedback(
            @AuthenticationPrincipal CurrentUser currentUser,
            @RequestParam(name = "category", defaultValue = "GOP_Y") String category,
            @RequestParam("subject") String subject,
            @RequestParam("content") String content,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {
        if (currentUser == null) {
            return "redirect:/login";
        }

        String cleanSubject = subject != null ? subject.trim() : "";
        String cleanContent = content != null ? content.trim() : "";

        if (cleanSubject.isEmpty() || cleanContent.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Vui lòng nhập đầy đủ tiêu đề và nội dung góp ý.");
            return "redirect:/feedback";
        }
        if (cleanSubject.length() > 255) {
            cleanSubject = cleanSubject.substring(0, 255);
        }

        User user = userRepository.findById(currentUser.getId()).orElse(null);
        if (user == null) {
            return "redirect:/login";
        }

        Feedback fb = new Feedback();
        fb.setUser(user);
        fb.setCategory(ListCategory(category));
        fb.setSubject(cleanSubject);
        fb.setContent(cleanContent);
        fb.setStatus("NEW");
        fb = feedbackRepository.save(fb);

        auditService.log("FEEDBACK_SUBMIT", "FEEDBACK", fb.getId(),
                "Gửi góp ý [" + fb.getCategoryLabel() + "]: " + fb.getSubject(), request);

        redirectAttributes.addFlashAttribute("successMessage",
                "Cảm ơn bạn đã gửi góp ý! Ban Giám Hiệu và Quản trị viên sẽ xem xét và phản hồi sớm nhất.");
        return "redirect:/feedback";
    }

    private String ListCategory(String category) {
        if ("BAO_LOI".equalsIgnoreCase(category)) return "BAO_LOI";
        if ("DE_XUAT".equalsIgnoreCase(category)) return "DE_XUAT";
        return "GOP_Y";
    }
}
