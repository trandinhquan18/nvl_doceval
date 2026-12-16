package com.school.doceval.nq52;

import com.school.doceval.user.User;
import com.school.doceval.user.UserRepository;
import com.school.doceval.user.UserStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional
public class Nq52ExemptionService {

    private final Nq52ExemptionRepository exemptionRepository;
    private final UserRepository userRepository;

    public Nq52ExemptionService(Nq52ExemptionRepository exemptionRepository,
                                UserRepository userRepository) {
        this.exemptionRepository = exemptionRepository;
        this.userRepository = userRepository;
    }

    public static class ExemptionUserRow {
        private final User user;
        private final boolean exempt;
        private final String reason;

        public ExemptionUserRow(User user, boolean exempt, String reason) {
            this.user = user;
            this.exempt = exempt;
            this.reason = reason;
        }

        public User getUser() { return user; }
        public boolean isExempt() { return exempt; }
        public String getReason() { return reason; }
    }

    @Transactional(readOnly = true)
    public List<ExemptionUserRow> getUsersWithExemptionStatus(int month, int year, Long campusId, Long deptId, String search) {
        List<User> allActive = userRepository.findAll().stream()
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .filter(u -> !isAdminUser(u))
                .filter(u -> campusId == null || (u.getCampus() != null && Objects.equals(u.getCampus().getId(), campusId)))
                .filter(u -> deptId == null || (u.getDepartment() != null && Objects.equals(u.getDepartment().getId(), deptId)))
                .filter(u -> matchesSearch(u, search))
                .sorted(Comparator
                        .comparing((User u) -> u.getCampus() != null ? u.getCampus().getName() : "")
                        .thenComparing(u -> u.getDepartment() != null ? u.getDepartment().getName() : "")
                        .thenComparing(u -> u.getFullName() != null ? u.getFullName() : ""))
                .toList();

        Map<Long, Nq52Exemption> map = exemptionRepository.findByPeriodWithUser(month, year).stream()
                .collect(Collectors.toMap(e -> e.getUser().getId(), e -> e, (a, b) -> a));

        List<ExemptionUserRow> rows = new ArrayList<>();
        for (User u : allActive) {
            Nq52Exemption ex = map.get(u.getId());
            rows.add(new ExemptionUserRow(u, ex != null, ex != null ? ex.getReason() : "Không làm việc"));
        }
        return rows;
    }

    public int saveExemptions(int month, int year, List<Long> visibleUserIds, Set<Long> selectedUserIds,
                              Map<Long, String> reasonByUserId, User actor) {
        if (visibleUserIds == null || visibleUserIds.isEmpty()) {
            return 0;
        }
        Set<Long> selected = selectedUserIds != null ? selectedUserIds : Set.of();

        // Xóa các user nằm trong danh sách hiển thị nhưng không được tick
        List<Long> toRemove = visibleUserIds.stream()
                .filter(id -> !selected.contains(id))
                .toList();
        if (!toRemove.isEmpty()) {
            exemptionRepository.deleteByUserIdInAndEvalMonthAndEvalYear(toRemove, month, year);
        }

        // Thêm hoặc cập nhật lý do cho các user được tick
        Map<Long, Nq52Exemption> existingMap = exemptionRepository.findByPeriodWithUser(month, year).stream()
                .collect(Collectors.toMap(e -> e.getUser().getId(), e -> e, (a, b) -> a));

        int count = 0;
        for (Long uid : visibleUserIds) {
            if (!selected.contains(uid)) continue;
            String rawReason = reasonByUserId != null ? reasonByUserId.get(uid) : null;
            String cleanReason = (rawReason != null && !rawReason.isBlank()) ? rawReason.trim() : "Không làm việc";
            Nq52Exemption ex = existingMap.get(uid);
            if (ex == null) {
                User target = userRepository.findById(uid).orElse(null);
                if (target == null) continue;
                ex = new Nq52Exemption();
                ex.setUser(target);
                ex.setEvalMonth(month);
                ex.setEvalYear(year);
                ex.setCreatedBy(actor);
            }
            ex.setReason(cleanReason);
            exemptionRepository.save(ex);
            count++;
        }
        return count;
    }

    @Transactional(readOnly = true)
    public List<Nq52Exemption> getExemptionsForPeriod(int month, int year, Long campusId, Long deptId) {
        return exemptionRepository.findByPeriodWithUser(month, year).stream()
                .filter(e -> e.getUser() != null && e.getUser().getStatus() == UserStatus.ACTIVE)
                .filter(e -> campusId == null || (e.getUser().getCampus() != null && Objects.equals(e.getUser().getCampus().getId(), campusId)))
                .filter(e -> deptId == null || (e.getUser().getDepartment() != null && Objects.equals(e.getUser().getDepartment().getId(), deptId)))
                .toList();
    }

    @Transactional(readOnly = true)
    public Set<Long> getExemptUserIds(int month, int year) {
        return exemptionRepository.findByPeriodWithUser(month, year).stream()
                .map(e -> e.getUser().getId())
                .collect(Collectors.toSet());
    }

    private boolean isAdminUser(User u) {
        return u.getRoles() != null && u.getRoles().stream()
                .anyMatch(r -> "ADMIN".equalsIgnoreCase(r.getCode()));
    }

    private boolean matchesSearch(User u, String search) {
        if (search == null || search.isBlank()) return true;
        String q = search.trim().toLowerCase();
        return (u.getFullName() != null && u.getFullName().toLowerCase().contains(q))
                || (u.getEmail() != null && u.getEmail().toLowerCase().contains(q))
                || (u.getPositionTitle() != null && u.getPositionTitle().toLowerCase().contains(q));
    }
}
