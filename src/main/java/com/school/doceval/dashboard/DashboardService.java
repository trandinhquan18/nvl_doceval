package com.school.doceval.dashboard;

import com.school.doceval.nq52.Nq52Evaluation;
import com.school.doceval.nq52.Nq52EvaluationRepository;
import com.school.doceval.nq52.Nq52Status;
import com.school.doceval.nq52.Nq52WorkResult;
import com.school.doceval.nq52.Nq52WorkResultRepository;
import com.school.doceval.nq52.signature.Nq52DigitalSignatureRepository;
import com.school.doceval.security.ActiveUserService;
import com.school.doceval.security.CurrentUser;
import com.school.doceval.user.UserRepository;
import org.springframework.stereotype.Service;

import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class DashboardService {

    private final Nq52EvaluationRepository evaluationRepository;
    private final Nq52WorkResultRepository workResultRepository;
    private final Nq52DigitalSignatureRepository signatureRepository;
    private final UserRepository userRepository;
    private final ActiveUserService activeUserService;

    public DashboardService(Nq52EvaluationRepository evaluationRepository,
                            Nq52WorkResultRepository workResultRepository,
                            Nq52DigitalSignatureRepository signatureRepository,
                            UserRepository userRepository,
                            ActiveUserService activeUserService) {
        this.evaluationRepository = evaluationRepository;
        this.workResultRepository = workResultRepository;
        this.signatureRepository = signatureRepository;
        this.userRepository = userRepository;
        this.activeUserService = activeUserService;
    }

    public Map<String, Object> getTeacherDashboardStats(CurrentUser user) {
        Map<String, Object> stats = new HashMap<>();
        List<Nq52Evaluation> myEvals = evaluationRepository.findByUserIdOrderByEvaluationYearDescEvaluationMonthDesc(user.getId());
        List<Nq52WorkResult> myWorkResults = workResultRepository.findByUserIdOrderByEvaluationYearDescEvaluationMonthDesc(user.getId());

        long draftCount = myEvals.stream().filter(e -> e.getStatus() == Nq52Status.DRAFT).count();
        long submittedCount = myEvals.stream().filter(e -> e.getStatus() == Nq52Status.SUBMITTED).count();
        long reviewedCount = myEvals.stream().filter(e -> e.getStatus() == Nq52Status.REVIEWED || e.getStatus() == Nq52Status.COUNCIL_REVIEWED).count();

        stats.put("totalEvaluations", (long) myEvals.size());
        stats.put("totalWorkResults", (long) myWorkResults.size());
        stats.put("draftCount", draftCount);
        stats.put("submittedCount", submittedCount);
        stats.put("reviewedCount", reviewedCount);

        Map<String, Long> monthlyStats = computeMonthlyEvaluationCounts(myEvals);
        stats.put("monthlyLabels", new ArrayList<>(monthlyStats.keySet()));
        stats.put("monthlyData", new ArrayList<>(monthlyStats.values()));

        return stats;
    }

    public Map<String, Object> getAdminDashboardStats() {
        Map<String, Object> stats = new HashMap<>();
        List<Nq52Evaluation> allEvals = evaluationRepository.findAllByOrderByEvaluationYearDescEvaluationMonthDesc();
        List<Nq52WorkResult> allWorkResults = workResultRepository.findAll();

        long submittedCount = allEvals.stream().filter(e -> e.getStatus() == Nq52Status.SUBMITTED).count();
        long reviewedCount = allEvals.stream().filter(e -> e.getStatus() == Nq52Status.REVIEWED).count();
        long councilReviewedCount = allEvals.stream().filter(e -> e.getStatus() == Nq52Status.COUNCIL_REVIEWED).count();
        long totalSignatures = signatureRepository.count();
        long totalUsers = userRepository.count();

        stats.put("totalEvaluations", (long) allEvals.size());
        stats.put("totalWorkResults", (long) allWorkResults.size());
        stats.put("submittedCount", submittedCount);
        stats.put("reviewedCount", reviewedCount);
        stats.put("councilReviewedCount", councilReviewedCount);
        stats.put("totalSignatures", totalSignatures);
        stats.put("totalUsers", totalUsers);
        stats.put("activeUsersCount", activeUserService.getActiveCount());
        stats.put("activeUsers", activeUserService.getActiveUsersList());

        Map<String, Long> monthlyStats = computeMonthlyEvaluationCounts(allEvals);
        stats.put("monthlyLabels", new ArrayList<>(monthlyStats.keySet()));
        stats.put("monthlyData", new ArrayList<>(monthlyStats.values()));

        // Thống kê theo Tổ chuyên môn
        Map<String, Long> deptCounts = new LinkedHashMap<>();
        for (Nq52Evaluation ev : allEvals) {
            String dept = ev.getDepartmentNameSnapshot() != null ? ev.getDepartmentNameSnapshot() : "Khác";
            deptCounts.put(dept, deptCounts.getOrDefault(dept, 0L) + 1);
        }
        stats.put("deptLabels", new ArrayList<>(deptCounts.keySet()));
        stats.put("deptData", new ArrayList<>(deptCounts.values()));

        return stats;
    }

    private Map<String, Long> computeMonthlyEvaluationCounts(List<Nq52Evaluation> evals) {
        Map<String, Long> counts = new LinkedHashMap<>();
        ZoneId zone = ZoneId.of("Asia/Ho_Chi_Minh");
        YearMonth current = YearMonth.now(zone);
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("MM/yyyy");

        for (int i = 11; i >= 0; i--) {
            YearMonth ym = current.minusMonths(i);
            counts.put(ym.format(formatter), 0L);
        }

        for (Nq52Evaluation ev : evals) {
            String key = String.format("%02d/%d", ev.getEvaluationMonth(), ev.getEvaluationYear());
            if (counts.containsKey(key)) {
                counts.put(key, counts.get(key) + 1);
            }
        }
        return counts;
    }
}