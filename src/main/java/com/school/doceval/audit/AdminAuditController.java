package com.school.doceval.audit;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.ArrayList;
import java.util.List;

@Controller
@RequestMapping("/admin/audit-logs")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('AUDIT_VIEW')")
public class AdminAuditController {

    private final AuditLogRepository auditLogRepository;

    public AdminAuditController(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @GetMapping
    public String listAuditLogs(
            @RequestParam(name = "action", required = false) String action,
            @RequestParam(name = "actorEmail", required = false) String actorEmail,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size,
            Model model) {

        String cleanAction = (action != null && !action.isBlank()) ? action.trim() : null;
        String cleanEmail = (actorEmail != null && !actorEmail.isBlank()) ? actorEmail.trim() : null;

        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);

        Specification<AuditLog> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (cleanAction != null) {
                predicates.add(cb.equal(cb.upper(root.get("action")), cleanAction.toUpperCase()));
            }
            if (cleanEmail != null) {
                predicates.add(cb.like(cb.lower(root.get("actorEmailSnapshot")), "%" + cleanEmail.toLowerCase() + "%"));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<AuditLog> logPage = auditLogRepository.findAll(
                spec,
                PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"))
        );

        model.addAttribute("logPage", logPage);
        model.addAttribute("action", action);
        model.addAttribute("actorEmail", actorEmail);

        return "admin/audit/audit-log-viewer";
    }
}
