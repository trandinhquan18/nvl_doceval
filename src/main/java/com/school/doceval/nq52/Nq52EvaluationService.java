package com.school.doceval.nq52;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.school.doceval.campus.CampusRepository;
import com.school.doceval.config.AppProperties;
import com.school.doceval.department.Department;
import com.school.doceval.department.DepartmentRepository;
import com.school.doceval.nq52.dto.Nq52EvaluationForm;
import com.school.doceval.nq52.dto.Nq52EvaluationSummaryDto;
import com.school.doceval.nq52.dto.Nq52EvaluationSummaryItemDto;
import com.school.doceval.nq52.signature.Nq52DigitalSignature;
import com.school.doceval.nq52.signature.Nq52DigitalSignatureRepository;
import com.school.doceval.nq52.signature.Nq52SigningRole;
import com.school.doceval.nq52.signature.Nq52UserSignatureProfile;
import com.school.doceval.nq52.signature.Nq52UserSignatureProfileRepository;
import com.school.doceval.role.Role;
import com.school.doceval.user.User;
import com.school.doceval.user.UserRepository;
import com.school.doceval.user.UserStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@Transactional
public class Nq52EvaluationService {

    private static final Logger log = LoggerFactory.getLogger(Nq52EvaluationService.class);

    public static final String NQ52_DIR = "nq52";
    public static final String DIR_CAN_NHAN = "nq52/nq52_canhandanhgia";
    public static final String DIR_TO_TRUONG = "nq52/nq52_totruongdanhgia";
    public static final String DIR_BAN_GIAM_HIEU = "nq52/nq52_bangiamhieu";
    public static final String DIR_TU_DANH_GIA_KET_QUA = "nq52/nq52_tudanhgiaketqua";

    private final Nq52EvaluationRepository evaluationRepository;
    private final DepartmentRepository departmentRepository;
    private final CampusRepository campusRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final Nq52DocxExportService docxExportService;
    private final AppProperties appProperties;
    private final Nq52DigitalSignatureRepository signatureRepository;
    private final Nq52UserSignatureProfileRepository profileRepository;
    private final Nq52ExemptionService exemptionService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private Nq52WorkResultRepository workResultRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.school.doceval.nq52.signature.Nq52OoxmlSigningService ooxmlSigningService;

    public Nq52EvaluationService(Nq52EvaluationRepository evaluationRepository,
                                 DepartmentRepository departmentRepository,
                                 CampusRepository campusRepository,
                                 UserRepository userRepository,
                                 ObjectMapper objectMapper,
                                 Nq52DocxExportService docxExportService,
                                 AppProperties appProperties,
                                 Nq52DigitalSignatureRepository signatureRepository,
                                 Nq52UserSignatureProfileRepository profileRepository,
                                 Nq52ExemptionService exemptionService) {
        this.evaluationRepository = evaluationRepository;
        this.departmentRepository = departmentRepository;
        this.campusRepository = campusRepository;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
        this.docxExportService = docxExportService;
        this.appProperties = appProperties;
        this.signatureRepository = signatureRepository;
        this.profileRepository = profileRepository;
        this.exemptionService = exemptionService;
        initStorageDirectories();
    }

    /**
     * Khởi tạo cấu trúc các thư mục lưu trữ NQ52 nếu chưa tồn tại
     */
    private void initStorageDirectories() {
        if (appProperties != null && appProperties.getStorage() != null && appProperties.getStorage().getRoot() != null) {
            try {
                Path rootPath = Paths.get(appProperties.getStorage().getRoot()).toAbsolutePath().normalize();
                Files.createDirectories(rootPath.resolve(DIR_CAN_NHAN));
                Files.createDirectories(rootPath.resolve(DIR_TO_TRUONG));
                Files.createDirectories(rootPath.resolve(DIR_BAN_GIAM_HIEU));
                Files.createDirectories(rootPath.resolve(DIR_TU_DANH_GIA_KET_QUA));
            } catch (Exception e) {
                log.warn("Không thể tự động tạo cấu trúc thư mục lưu trữ NQ52: {}", e.getMessage());
            }
        }
    }

    /**
     * Lấy danh sách phiếu của cá nhân giáo viên
     */
    @Transactional(readOnly = true)
    public List<Nq52Evaluation> getMyEvaluations(Long userId) {
        return getMyEvaluations(userId, null, null);
    }

    @Transactional(readOnly = true)
    public List<Nq52Evaluation> getMyEvaluations(Long userId, Integer month, Integer year) {
        return evaluationRepository.findMyEvaluationsFiltered(userId, month, year);
    }

    /**
     * Lấy hoặc tạo mới phiếu đánh giá cho tháng/năm chỉ định
     */
    public Nq52Evaluation getOrCreateEvaluation(User user, int month, int year) {
        if (month < 1 || month > 12) month = LocalDate.now().getMonthValue();
        if (year < 2020 || year > 2050) year = LocalDate.now().getYear();

        final int fMonth = month;
        final int fYear = year;

        return evaluationRepository.findByUserIdAndEvaluationMonthAndEvaluationYear(user.getId(), fMonth, fYear)
                .orElseGet(() -> {
                    Nq52Evaluation evaluation = new Nq52Evaluation();
                    evaluation.setUser(user);
                    Department dept = user.getDepartment();
                    if (dept == null) {
                        dept = departmentRepository.findAll().stream().findFirst().orElse(null);
                    }
                    evaluation.setDepartment(dept);
                    evaluation.setEvaluationMonth(fMonth);
                    evaluation.setEvaluationYear(fYear);
                    evaluation.setStatus(Nq52Status.DRAFT);
                    evaluation.setTeacherNameSnapshot(user.getFullName());
                    evaluation.setPositionTitle(user.getPositionTitle() != null && !user.getPositionTitle().isBlank()
                ? user.getPositionTitle().trim()
                : "Giáo viên");
                    evaluation.setWorkUnit("Trường THCS Nguyễn Văn Linh");
                    evaluation.setDepartmentNameSnapshot(dept != null ? dept.getName() : "Chưa phân tổ");
                    
                    // Khởi tạo các giá trị mặc định cho form (để trống để giáo viên tự điền)
                    Map<String, Object> initialData = new HashMap<>();
                    initialData.put("selfScores", new HashMap<String, Double>());
                    initialData.put("explanations", new HashMap<String, String>());
                    try {
                        evaluation.setCriteriaDataJson(objectMapper.writeValueAsString(initialData));
                    } catch (Exception e) {
                        evaluation.setCriteriaDataJson("{}");
                    }
                    
                    return evaluationRepository.save(evaluation);
                });
    }

    /**
     * Lấy chi tiết phiếu và kiểm tra quyền truy cập:
     * - Giáo viên: Chỉ xem được phiếu của chính mình.
     * - Tổ trưởng: Xem được phiếu của giáo viên trong tổ mình phụ trách.
     * - Ban Giám Hiệu (ADMIN): Xem được toàn bộ phiếu của mọi tổ.
     */
    @Transactional(readOnly = true)
    public Nq52Evaluation getEvaluationForView(Long id, User currentUser) {
        Nq52Evaluation eval = evaluationRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy phiếu đánh giá ID: " + id));

        if (!canView(currentUser, eval)) {
            log.warn("User {} cố gắng truy cập trái phép phiếu ID {}", currentUser.getEmail(), id);
            throw new AccessDeniedException("Bạn không có quyền truy cập phiếu đánh giá này.");
        }

        return eval;
    }

    /**
     * Giáo viên lưu bản nháp hoặc nộp phiếu
     */
    public Nq52Evaluation saveTeacherEvaluation(Long id, Nq52EvaluationForm form, User currentUser, boolean isSubmit) {
        Nq52Evaluation eval = evaluationRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy phiếu đánh giá ID: " + id));

        // Kiểm tra quyền sở hữu (cho phép chính chủ sở hữu hoặc Ban Giám Hiệu quản trị)
        if ((eval.getUser() == null || !eval.getUser().getId().equals(currentUser.getId())) && !isAdmin(currentUser)) {
            throw new AccessDeniedException("Bạn chỉ được chỉnh sửa phiếu đánh giá của chính mình.");
        }

        // Nếu đã được Tổ trưởng hoặc BGH thẩm định hoàn tất thì khóa chỉnh sửa (ngoại trừ BGH)
        if ((eval.getStatus() == Nq52Status.REVIEWED || eval.getStatus() == Nq52Status.COUNCIL_REVIEWED) && !isAdmin(currentUser)) {
            throw new IllegalStateException("Phiếu đã được Tổ trưởng hoặc Ban Giám Hiệu thẩm định, không thể chỉnh sửa.");
        }

        // Đọc dữ liệu JSON hiện có để bảo toàn dữ liệu đa cấp
        Map<String, Object> data = parseJson(eval.getCriteriaDataJson());

        if (form.getPositionTitle() != null && !form.getPositionTitle().isBlank()) {
            eval.setPositionTitle(form.getPositionTitle().trim());
        }
        if (form.getStrengths() != null && !form.getStrengths().isBlank()) {
            eval.setStrengths(form.getStrengths());
        }
        if (form.getWeaknesses() != null && !form.getWeaknesses().isBlank()) {
            eval.setWeaknesses(form.getWeaknesses());
        }

        boolean isM02 = isLeaderTemplate(eval);

        // Bảo toàn lựa chọn Phần B nếu form không gửi lên
        String selB1 = form.getSelectedB1();
        if ((selB1 == null || selB1.isBlank()) && data.containsKey("selectedB1")) {
            selB1 = (String) data.get("selectedB1");
        }
        String selB2 = form.getSelectedB2();
        if ((selB2 == null || selB2.isBlank()) && data.containsKey("selectedB2")) {
            selB2 = (String) data.get("selectedB2");
        }
        String selB3 = form.getSelectedB3();
        if ((selB3 == null || selB3.isBlank()) && data.containsKey("selectedB3")) {
            selB3 = (String) data.get("selectedB3");
        }
        String selBII = form.getSelectedBII();
        if ((selBII == null || selBII.isBlank()) && data.containsKey("selectedBII")) {
            selBII = (String) data.get("selectedBII");
        }
        String selBIII = form.getSelectedBIII();
        if ((selBIII == null || selBIII.isBlank()) && data.containsKey("selectedBIII")) {
            selBIII = (String) data.get("selectedBIII");
        }
        String selBIV = form.getSelectedBIV();
        if ((selBIV == null || selBIV.isBlank()) && data.containsKey("selectedBIV")) {
            selBIV = (String) data.get("selectedBIV");
        }

        // Bảo toàn selfScores: đọc scores cũ và merge thêm scores mới nếu có
        Map<String, Double> existingSelfScores = new HashMap<>();
        if (data.containsKey("selfScores") && data.get("selfScores") instanceof Map<?, ?> rawMap) {
            rawMap.forEach((k, v) -> {
                if (k instanceof String sk && v instanceof Number nv) {
                    existingSelfScores.put(sk, nv.doubleValue());
                }
            });
        }
        Map<String, Double> incomingScores = sanitizeAndClampScores(form.getSelfScores(), isM02);
        Map<String, Double> selfScores = new HashMap<>(existingSelfScores);
        if (incomingScores != null && !incomingScores.isEmpty()) {
            selfScores.putAll(incomingScores);
        }

        // Bảo toàn giải trình nếu form không gửi lên
        Map<String, String> existingExplanations = new HashMap<>();
        if (data.containsKey("explanations") && data.get("explanations") instanceof Map<?, ?> rawExp) {
            rawExp.forEach((k, v) -> {
                if (k instanceof String sk && v != null) {
                    existingExplanations.put(sk, v.toString());
                }
            });
        }
        if (form.getExplanations() != null && !form.getExplanations().isEmpty()) {
            existingExplanations.putAll(form.getExplanations());
        }

        // 1. Tính điểm Phần A (Tối đa 30) - Ràng buộc cứng không vượt quá thang điểm tối đa
        double scoreA = 0.0;
        for (Map.Entry<String, Double> entry : Nq52CriteriaCatalog.getPartAMap(isM02).entrySet()) {
            Double val = selfScores.get(entry.getKey());
            if (val != null && val > 0) {
                scoreA += val;
            }
        }
        scoreA = Math.min(scoreA, 30.0);
        eval.setSelfScoreA(BigDecimal.valueOf(scoreA).setScale(2, RoundingMode.HALF_UP));

        // 2. Tính điểm Phần B (Tối đa 70)
        double scoreB = Nq52CriteriaCatalog.getScoreB1(selB1, isM02)
                      + Nq52CriteriaCatalog.getScoreB2(selB2, isM02)
                      + Nq52CriteriaCatalog.getScoreB3(selB3, isM02);
        if (isM02) {
            scoreB += Nq52CriteriaCatalog.getScoreBII(selBII)
                    + Nq52CriteriaCatalog.getScoreBIII(selBIII)
                    + Nq52CriteriaCatalog.getScoreBIV(selBIV);
        }
        scoreB = Math.min(scoreB, 70.0);
        eval.setSelfScoreB(BigDecimal.valueOf(scoreB).setScale(2, RoundingMode.HALF_UP));

        // 3. Tính điểm Phần C (Điểm cộng & trừ)
        double scoreCPlus = 0.0;
        for (Map.Entry<String, Double> entry : Nq52CriteriaCatalog.MAX_SCORES_PART_C1.entrySet()) {
            Double val = selfScores.get(entry.getKey());
            if (val != null && val > 0) {
                scoreCPlus += Math.min(val, entry.getValue());
            }
        }
        scoreCPlus = Math.min(scoreCPlus, 6.0); // Tối đa 6 điểm cộng

        double scoreCMinus = 0.0;
        Double cMinus1 = selfScores.get("C_II_1");
        if (cMinus1 != null && cMinus1 > 0) scoreCMinus += cMinus1;
        Double cMinus2 = selfScores.get("C_II_2");
        if (cMinus2 != null && cMinus2 > 0) scoreCMinus += cMinus2;
        Double cMinus3 = selfScores.get("C_II_3");
        if (cMinus3 != null && cMinus3 > 0) scoreCMinus += cMinus3;

        eval.setSelfScoreCPlus(BigDecimal.valueOf(scoreCPlus).setScale(2, RoundingMode.HALF_UP));
        eval.setSelfScoreCMinus(BigDecimal.valueOf(scoreCMinus).setScale(2, RoundingMode.HALF_UP));

        // Tổng điểm tự chấm
        double total = scoreA + scoreB + scoreCPlus - scoreCMinus;
        if (total < 0) total = 0.0;
        eval.setSelfTotalScore(BigDecimal.valueOf(total).setScale(2, RoundingMode.HALF_UP));

        // Xếp loại tự đề xuất
        if (form.getSelfClassification() != null && !form.getSelfClassification().isBlank()) {
            eval.setSelfClassification(form.getSelfClassification().trim());
        } else if (eval.getSelfClassification() == null || eval.getSelfClassification().isBlank() || eval.getSelfTotalScore().compareTo(BigDecimal.ZERO) > 0) {
            eval.setSelfClassification(Nq52CriteriaCatalog.determineClassification(eval.getSelfTotalScore()));
        }

        // Lưu toàn bộ chi tiết vào JSON
        data.put("selectedB1", selB1);
        data.put("selectedB2", selB2);
        data.put("selectedB3", selB3);
        if (isM02) {
            data.put("selectedBII", selBII);
            data.put("selectedBIII", selBIII);
            data.put("selectedBIV", selBIV);
        }
        data.put("selfScores", selfScores);
        data.put("explanations", existingExplanations);

        if (isSubmit) {
            if (eval.getStrengths() == null || eval.getStrengths().isBlank()) {
                throw new IllegalStateException("Vui lòng nhập nội dung \"Ưu điểm của bản thân\" trước khi nộp phiếu.");
            }
            if (eval.getWeaknesses() == null || eval.getWeaknesses().isBlank()) {
                throw new IllegalStateException("Vui lòng nhập nội dung \"Hạn chế, khuyết điểm\" trước khi nộp phiếu.");
            }
        }

        boolean principalSelfComplete = isSubmit && (isPrincipalTarget(eval)
                || (isPrincipal(currentUser) && eval.getUser() != null && eval.getUser().getId().equals(currentUser.getId())));
        if (principalSelfComplete) {
            Instant now = Instant.now();
            User principalSigner = eval.getUser() != null ? eval.getUser() : currentUser;
            eval.setSubmittedAt(now);
            eval.setStatus(Nq52Status.COUNCIL_REVIEWED);
            eval.setBghScoreA(eval.getSelfScoreA());
            eval.setBghScoreB(eval.getSelfScoreB());
            eval.setBghScoreCPlus(eval.getSelfScoreCPlus());
            eval.setBghScoreCMinus(eval.getSelfScoreCMinus());
            eval.setBghTotalScore(eval.getSelfTotalScore());
            eval.setBghClassification(eval.getSelfClassification());
            eval.setBghReviewer(principalSigner);
            eval.setBghReviewerNameSnapshot(principalSigner.getFullName());
            eval.setBghReviewedAt(now);

            data.put("bghSelectedB1", selB1);
            data.put("bghSelectedB2", selB2);
            data.put("bghSelectedB3", selB3);
            if (isM02) {
                data.put("bghSelectedBII", selBII);
                data.put("bghSelectedBIII", selBIII);
                data.put("bghSelectedBIV", selBIV);
            }
            data.put("bghScores", new HashMap<>(selfScores));
        }

        try {
            eval.setCriteriaDataJson(objectMapper.writeValueAsString(data));
        } catch (Exception e) {
            log.error("Lỗi khi lưu JSON tiêu chí NQ52", e);
        }

        // Cập nhật trạng thái nếu nộp
        if (principalSelfComplete) {
            log.info("Hiệu trưởng {} đã tự đánh giá và lưu hoàn tất phiếu NQ52 ID {}", currentUser.getEmail(), eval.getId());
            Nq52Evaluation saved = evaluationRepository.save(eval);
            try {
                exportAndSaveDocx(saved.getId(), currentUser);
            } catch (Exception e) {
                log.warn("Không thể tự động xuất lưu file sau khi Hiệu trưởng tự đánh giá: {}", e.getMessage());
            }
            return saved;
        } else if (isSubmit) {
            eval.setStatus(Nq52Status.SUBMITTED);
            eval.setSubmittedAt(Instant.now());
            log.info("Giáo viên {} đã nộp phiếu NQ52 ID {}", currentUser.getEmail(), eval.getId());
        } else {
            log.info("Giáo viên {} đã lưu nháp phiếu NQ52 ID {}", currentUser.getEmail(), eval.getId());
        }

        return evaluationRepository.save(eval);
    }

    /**
     * Tổ trưởng hoặc Ban Giám Hiệu chấm điểm và duyệt phiếu
     */
    public Nq52Evaluation reviewEvaluation(Long id, Nq52EvaluationForm form, User reviewer) {
        Nq52Evaluation eval = evaluationRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy phiếu đánh giá ID: " + id));

        if (isPrincipalTarget(eval)) {
            throw new IllegalStateException("Phiếu đánh giá của Hiệu trưởng được tự đánh giá và kết luận trực tiếp, không qua duyệt các cấp.");
        }

        if (!canReview(reviewer, eval)) {
            throw new AccessDeniedException("Bạn không có quyền đánh giá phiếu của giáo viên này.");
        }

        if (eval.getStatus() == Nq52Status.DRAFT) {
            throw new IllegalStateException("Giáo viên chưa nộp phiếu, Tổ trưởng chưa thể đánh giá.");
        }

        // Đọc dữ liệu JSON hiện có để bảo toàn dữ liệu
        Map<String, Object> data = parseJson(eval.getCriteriaDataJson());
        applyReviewerAssessment(eval, form, reviewer, data);
        eval.setStatus(Nq52Status.REVIEWED);

        try {
            eval.setCriteriaDataJson(objectMapper.writeValueAsString(data));
        } catch (Exception e) {
            log.error("Lỗi cập nhật JSON tiêu chí reviewer", e);
        }

        log.info("Tổ trưởng/BGH {} đã đánh giá xong phiếu NQ52 ID {}", reviewer.getEmail(), eval.getId());
        Nq52Evaluation saved = evaluationRepository.save(eval);

        // Tự động lưu bản file Word hoàn tất đánh giá vào thư mục tương ứng (nq52_totruongdanhgia / nq52_bangiamhieu)
        try {
            exportAndSaveDocx(saved.getId(), reviewer);
        } catch (Exception e) {
            log.warn("Không thể tự động xuất lưu file sau khi đánh giá: {}", e.getMessage());
        }

        return saved;
    }

    private void applyReviewerAssessment(Nq52Evaluation eval, Nq52EvaluationForm form, User reviewer, Map<String, Object> data) {
        boolean isM02 = isLeaderTemplate(eval);
        String revB1 = form.getReviewerSelectedB1();
        if ((revB1 == null || revB1.isBlank()) && data.containsKey("reviewerSelectedB1")) {
            revB1 = (String) data.get("reviewerSelectedB1");
        }
        String revB2 = form.getReviewerSelectedB2();
        if ((revB2 == null || revB2.isBlank()) && data.containsKey("reviewerSelectedB2")) {
            revB2 = (String) data.get("reviewerSelectedB2");
        }
        String revB3 = form.getReviewerSelectedB3();
        if ((revB3 == null || revB3.isBlank()) && data.containsKey("reviewerSelectedB3")) {
            revB3 = (String) data.get("reviewerSelectedB3");
        }
        String revBII = form.getReviewerSelectedBII();
        if ((revBII == null || revBII.isBlank()) && data.containsKey("reviewerSelectedBII")) {
            revBII = (String) data.get("reviewerSelectedBII");
        }
        String revBIII = form.getReviewerSelectedBIII();
        if ((revBIII == null || revBIII.isBlank()) && data.containsKey("reviewerSelectedBIII")) {
            revBIII = (String) data.get("reviewerSelectedBIII");
        }
        String revBIV = form.getReviewerSelectedBIV();
        if ((revBIV == null || revBIV.isBlank()) && data.containsKey("reviewerSelectedBIV")) {
            revBIV = (String) data.get("reviewerSelectedBIV");
        }

        Map<String, Double> existingRevScores = new HashMap<>();
        if (data.containsKey("reviewerScores") && data.get("reviewerScores") instanceof Map<?, ?> rawMap) {
            rawMap.forEach((k, v) -> {
                if (k instanceof String sk && v instanceof Number nv) {
                    existingRevScores.put(sk, nv.doubleValue());
                }
            });
        }
        Map<String, Double> incomingRevScores = sanitizeAndClampScores(form.getReviewerScores(), isM02);
        Map<String, Double> reviewerScores = new HashMap<>(existingRevScores);
        if (incomingRevScores != null && !incomingRevScores.isEmpty()) {
            reviewerScores.putAll(incomingRevScores);
        }

        // 1. Tính điểm Tổ trưởng Phần A (Tối đa 30) - Ràng buộc cứng không vượt quá thang điểm tối đa
        double scoreA = 0.0;
        for (Map.Entry<String, Double> entry : Nq52CriteriaCatalog.getPartAMap(isM02).entrySet()) {
            Double val = reviewerScores.get(entry.getKey());
            if (val != null && val > 0) {
                scoreA += val;
            }
        }
        scoreA = Math.min(scoreA, 30.0);
        eval.setReviewerScoreA(BigDecimal.valueOf(scoreA).setScale(2, RoundingMode.HALF_UP));

        // 2. Tính điểm Tổ trưởng Phần B (Tối đa 70)
        double scoreB = Nq52CriteriaCatalog.getScoreB1(revB1, isM02)
                      + Nq52CriteriaCatalog.getScoreB2(revB2, isM02)
                      + Nq52CriteriaCatalog.getScoreB3(revB3, isM02);
        if (isM02) {
            scoreB += Nq52CriteriaCatalog.getScoreBII(revBII)
                    + Nq52CriteriaCatalog.getScoreBIII(revBIII)
                    + Nq52CriteriaCatalog.getScoreBIV(revBIV);
        }
        scoreB = Math.min(scoreB, 70.0);
        eval.setReviewerScoreB(BigDecimal.valueOf(scoreB).setScale(2, RoundingMode.HALF_UP));

        // 3. Tính điểm Tổ trưởng Phần C (Điểm cộng & trừ)
        double scoreCPlus = 0.0;
        for (Map.Entry<String, Double> entry : Nq52CriteriaCatalog.MAX_SCORES_PART_C1.entrySet()) {
            Double val = reviewerScores.get(entry.getKey());
            if (val != null && val > 0) {
                scoreCPlus += Math.min(val, entry.getValue());
            }
        }
        scoreCPlus = Math.min(scoreCPlus, 6.0);

        double scoreCMinus = 0.0;
        Double cMinus1 = reviewerScores.get("C_II_1");
        if (cMinus1 != null && cMinus1 > 0) scoreCMinus += cMinus1;
        Double cMinus2 = reviewerScores.get("C_II_2");
        if (cMinus2 != null && cMinus2 > 0) scoreCMinus += cMinus2;
        Double cMinus3 = reviewerScores.get("C_II_3");
        if (cMinus3 != null && cMinus3 > 0) scoreCMinus += cMinus3;

        eval.setReviewerScoreCPlus(BigDecimal.valueOf(scoreCPlus).setScale(2, RoundingMode.HALF_UP));
        eval.setReviewerScoreCMinus(BigDecimal.valueOf(scoreCMinus).setScale(2, RoundingMode.HALF_UP));

        // Tổng điểm Tổ trưởng
        double total = scoreA + scoreB + scoreCPlus - scoreCMinus;
        if (total < 0) total = 0.0;
        eval.setReviewerTotalScore(BigDecimal.valueOf(total).setScale(2, RoundingMode.HALF_UP));

        // Xếp loại Tổ trưởng đề xuất
        if (form.getReviewerClassification() != null && !form.getReviewerClassification().isBlank()) {
            eval.setReviewerClassification(form.getReviewerClassification().trim());
        } else if (eval.getReviewerClassification() == null || eval.getReviewerClassification().isBlank() || eval.getReviewerTotalScore().compareTo(BigDecimal.ZERO) > 0) {
            eval.setReviewerClassification(Nq52CriteriaCatalog.determineClassification(eval.getReviewerTotalScore()));
        }

        if (form.getReviewerNotes() != null && !form.getReviewerNotes().isBlank()) {
            eval.setReviewerNotes(form.getReviewerNotes());
        }
        eval.setReviewer(reviewer);
        eval.setReviewerNameSnapshot(reviewer.getFullName());
        eval.setReviewedAt(Instant.now());

        // Cập nhật JSON
        data.put("reviewerSelectedB1", revB1);
        data.put("reviewerSelectedB2", revB2);
        data.put("reviewerSelectedB3", revB3);
        if (isM02) {
            data.put("reviewerSelectedBII", revBII);
            data.put("reviewerSelectedBIII", revBIII);
            data.put("reviewerSelectedBIV", revBIV);
        }
        data.put("reviewerScores", reviewerScores);
    }

    /**
     * Ban Giám Hiệu / Hội đồng thi đua, khen thưởng chấm điểm và xếp loại chính thức (Cấp 3)
     */
    public Nq52Evaluation councilReviewEvaluation(Long id, Nq52EvaluationForm form, User bghAdmin) {
        Nq52Evaluation eval = evaluationRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy phiếu đánh giá ID: " + id));

        if (isPrincipalTarget(eval)) {
            throw new IllegalStateException("Phiếu đánh giá của Hiệu trưởng được tự đánh giá và kết luận trực tiếp, không qua duyệt các cấp.");
        }

        boolean isManagementTarget = isManagementTarget(eval);
        boolean isPrincipal = isPrincipal(bghAdmin);
        boolean isSysAdmin = isSystemAdmin(bghAdmin);
        if (!hasPermission(bghAdmin, PERM_NQ52_REVIEW)) {
            throw new AccessDeniedException("Tài khoản chưa được cấp quyền duyệt & thẩm định Nghị quyết 52 (NQ52_REVIEW).");
        }
        if (isDeptHeadTarget(eval)) {
            if (!isPrincipal && !isSysAdmin) {
                throw new AccessDeniedException("Chỉ người dùng có Nhóm chức vụ Hiệu trưởng (hoặc Quản trị viên) mới có thẩm quyền duyệt cấp 2 hồ sơ của Tổ trưởng / Tổ phó.");
            }
            if (eval.getStatus() == Nq52Status.DRAFT) {
                throw new IllegalStateException("Người được đánh giá chưa nộp phiếu, chưa thể duyệt.");
            }
            if (!isSysAdmin && eval.getStatus() == Nq52Status.SUBMITTED) {
                throw new IllegalStateException("Hồ sơ Tổ trưởng / Tổ phó cần được Phó hiệu trưởng phụ trách điểm trường duyệt cấp 1 trước khi Hiệu trưởng kết luận.");
            }
        } else if (isManagementTarget) {
            if (!isPrincipal && !isSysAdmin) {
                throw new AccessDeniedException("Chỉ người dùng có Nhóm chức vụ Hiệu trưởng (hoặc Quản trị viên) mới có thẩm quyền duyệt phiếu của Phó hiệu trưởng.");
            }
            if (eval.getStatus() == Nq52Status.DRAFT) {
                throw new IllegalStateException("Người được đánh giá chưa nộp phiếu, Hiệu trưởng chưa thể duyệt.");
            }
        } else {
            if (!isVicePrincipalOrBgh(bghAdmin) && !isSysAdmin) {
                throw new AccessDeniedException("Chỉ Phó hiệu trưởng / Ban Giám Hiệu (hoặc Quản trị viên) mới có thẩm quyền kết luận phiếu của giáo viên/nhân viên.");
            }
            if (!isSysAdmin && !sameCampus(bghAdmin, eval)) {
                throw new AccessDeniedException("Phó hiệu trưởng chỉ có thẩm quyền duyệt phiếu thuộc Điểm trường / Phân hiệu của mình.");
            }

            if (eval.getStatus() == Nq52Status.DRAFT) {
                throw new IllegalStateException("Giáo viên chưa nộp phiếu, Hội đồng thi đua khen thưởng chưa thể đánh giá.");
            }

            if (eval.getStatus() == Nq52Status.SUBMITTED) {
                throw new IllegalStateException("Hồ sơ chưa được Tổ trưởng chuyên môn thẩm định, Ban Giám Hiệu duyệt cuối cùng sau khi Tổ trưởng hoàn tất.");
            }
        }

        // Đọc dữ liệu JSON hiện có để bảo toàn dữ liệu
        Map<String, Object> data = parseJson(eval.getCriteriaDataJson());

        // Với Phó hiệu trưởng (duyệt 1 cấp trực tiếp), Hiệu trưởng điền cả mục III & IV
        if (isManagementTarget && !isDeptHeadTarget(eval)) {
            applyReviewerAssessment(eval, form, bghAdmin, data);
        }

        boolean isM02 = isLeaderTemplate(eval);
        String bghB1 = form.getBghSelectedB1();
        if ((bghB1 == null || bghB1.isBlank()) && data.containsKey("bghSelectedB1")) {
            bghB1 = (String) data.get("bghSelectedB1");
        }
        String bghB2 = form.getBghSelectedB2();
        if ((bghB2 == null || bghB2.isBlank()) && data.containsKey("bghSelectedB2")) {
            bghB2 = (String) data.get("bghSelectedB2");
        }
        String bghB3 = form.getBghSelectedB3();
        if ((bghB3 == null || bghB3.isBlank()) && data.containsKey("bghSelectedB3")) {
            bghB3 = (String) data.get("bghSelectedB3");
        }
        String bghBII = form.getBghSelectedBII();
        if ((bghBII == null || bghBII.isBlank()) && data.containsKey("bghSelectedBII")) {
            bghBII = (String) data.get("bghSelectedBII");
        }
        String bghBIII = form.getBghSelectedBIII();
        if ((bghBIII == null || bghBIII.isBlank()) && data.containsKey("bghSelectedBIII")) {
            bghBIII = (String) data.get("bghSelectedBIII");
        }
        String bghBIV = form.getBghSelectedBIV();
        if ((bghBIV == null || bghBIV.isBlank()) && data.containsKey("bghSelectedBIV")) {
            bghBIV = (String) data.get("bghSelectedBIV");
        }

        Map<String, Double> existingBghScores = new HashMap<>();
        if (data.containsKey("bghScores") && data.get("bghScores") instanceof Map<?, ?> rawMap) {
            rawMap.forEach((k, v) -> {
                if (k instanceof String sk && v instanceof Number nv) {
                    existingBghScores.put(sk, nv.doubleValue());
                }
            });
        }
        Map<String, Double> incomingBghScores = sanitizeAndClampScores(form.getBghScores(), isM02);
        Map<String, Double> bghScores = new HashMap<>(existingBghScores);
        if (incomingBghScores != null && !incomingBghScores.isEmpty()) {
            bghScores.putAll(incomingBghScores);
        }

        // 1. Tính điểm Hội đồng Phần A (Tối đa 30)
        double scoreA = 0.0;
        for (Map.Entry<String, Double> entry : Nq52CriteriaCatalog.getPartAMap(isM02).entrySet()) {
            Double val = bghScores.get(entry.getKey());
            if (val != null && val > 0) {
                scoreA += val;
            }
        }
        scoreA = Math.min(scoreA, 30.0);
        eval.setBghScoreA(BigDecimal.valueOf(scoreA).setScale(2, RoundingMode.HALF_UP));

        // 2. Tính điểm Hội đồng Phần B (Tối đa 70)
        double scoreB = Nq52CriteriaCatalog.getScoreB1(bghB1, isM02)
                      + Nq52CriteriaCatalog.getScoreB2(bghB2, isM02)
                      + Nq52CriteriaCatalog.getScoreB3(bghB3, isM02);
        if (isM02) {
            scoreB += Nq52CriteriaCatalog.getScoreBII(bghBII)
                    + Nq52CriteriaCatalog.getScoreBIII(bghBIII)
                    + Nq52CriteriaCatalog.getScoreBIV(bghBIV);
        }
        scoreB = Math.min(scoreB, 70.0);
        eval.setBghScoreB(BigDecimal.valueOf(scoreB).setScale(2, RoundingMode.HALF_UP));

        // 3. Tính điểm Hội đồng Phần C (Điểm cộng & trừ)
        double scoreCPlus = 0.0;
        for (Map.Entry<String, Double> entry : Nq52CriteriaCatalog.MAX_SCORES_PART_C1.entrySet()) {
            Double val = bghScores.get(entry.getKey());
            if (val != null && val > 0) {
                scoreCPlus += Math.min(val, entry.getValue());
            }
        }
        scoreCPlus = Math.min(scoreCPlus, 6.0);

        double scoreCMinus = 0.0;
        Double cMinus1 = bghScores.get("C_II_1");
        if (cMinus1 != null && cMinus1 > 0) scoreCMinus += cMinus1;
        Double cMinus2 = bghScores.get("C_II_2");
        if (cMinus2 != null && cMinus2 > 0) scoreCMinus += cMinus2;
        Double cMinus3 = bghScores.get("C_II_3");
        if (cMinus3 != null && cMinus3 > 0) scoreCMinus += cMinus3;

        eval.setBghScoreCPlus(BigDecimal.valueOf(scoreCPlus).setScale(2, RoundingMode.HALF_UP));
        eval.setBghScoreCMinus(BigDecimal.valueOf(scoreCMinus).setScale(2, RoundingMode.HALF_UP));

        // Tổng điểm Hội đồng
        double total = scoreA + scoreB + scoreCPlus - scoreCMinus;
        if (total < 0) total = 0.0;
        eval.setBghTotalScore(BigDecimal.valueOf(total).setScale(2, RoundingMode.HALF_UP));

        // Xếp loại Hội đồng đề xuất
        if (form.getBghClassification() != null && !form.getBghClassification().isBlank()) {
            eval.setBghClassification(form.getBghClassification().trim());
        } else if (eval.getBghClassification() == null || eval.getBghClassification().isBlank() || eval.getBghTotalScore().compareTo(BigDecimal.ZERO) > 0) {
            eval.setBghClassification(Nq52CriteriaCatalog.determineClassification(eval.getBghTotalScore()));
        }

        if (form.getBghNotes() != null && !form.getBghNotes().isBlank()) {
            eval.setBghNotes(form.getBghNotes());
        }
        eval.setBghReviewer(bghAdmin);
        eval.setBghReviewerNameSnapshot(bghAdmin.getFullName());
        eval.setStatus(Nq52Status.COUNCIL_REVIEWED);
        eval.setBghReviewedAt(Instant.now());

        // Cập nhật JSON
        data.put("bghSelectedB1", bghB1);
        data.put("bghSelectedB2", bghB2);
        data.put("bghSelectedB3", bghB3);
        if (isM02) {
            data.put("bghSelectedBII", bghBII);
            data.put("bghSelectedBIII", bghBIII);
            data.put("bghSelectedBIV", bghBIV);
        }
        data.put("bghScores", bghScores);
        try {
            eval.setCriteriaDataJson(objectMapper.writeValueAsString(data));
        } catch (Exception e) {
            log.error("Lỗi cập nhật JSON tiêu chí BGH", e);
        }

        log.info("Ban Giám Hiệu {} đã hoàn tất đánh giá chính thức của Hội đồng TĐ-KT cho phiếu NQ52 ID {}", bghAdmin.getEmail(), eval.getId());
        Nq52Evaluation saved = evaluationRepository.save(eval);

        try {
            exportAndSaveDocx(saved.getId(), bghAdmin);
        } catch (Exception e) {
            log.warn("Không thể tự động xuất lưu file sau khi BGH đánh giá: {}", e.getMessage());
        }

        return saved;
    }

    /**
     * Lấy danh sách phiếu giáo viên nộp cho Tổ trưởng / BGH duyệt
     * - BGH: Có thể xem toàn quyền ở 3 điểm trường hoặc lọc theo campusId, deptId.
     * - Tổ trưởng: Cố định chỉ xem được đúng tổ môn và đúng điểm trường / phân hiệu của mình.
     */
    @Transactional(readOnly = true)
    public List<Nq52Evaluation> getDepartmentEvaluations(User reviewer, Long filterCampusId, Long filterDepartmentId, Nq52Status filterStatus) {
        return getDepartmentEvaluations(reviewer, filterCampusId, filterDepartmentId, filterStatus, null, null);
    }

    @Transactional(readOnly = true)
    public List<Nq52Evaluation> getDepartmentEvaluations(User reviewer, Long filterCampusId, Long filterDepartmentId, Nq52Status filterStatus,
                                                         Integer filterMonth, Integer filterYear) {
        boolean isAdmin = isAdmin(reviewer);
        boolean isSysAdmin = isSystemAdmin(reviewer);
        boolean isPrincipal = isPrincipal(reviewer);
        Long deptId = filterDepartmentId;
        Long campusId = filterCampusId;

        if (!hasPermission(reviewer, PERM_NQ52_REVIEW)) {
            return Collections.emptyList();
        }
        if (isSysAdmin) {
            // Quản trị viên xem toàn bộ
        } else if (isPrincipal) {
            // Hiệu trưởng xem phiếu cán bộ quản lý ở tất cả các điểm trường / phân hiệu
        } else if (isAdmin) {
            // Phó hiệu trưởng / BGH: cố định theo Điểm trường / Phân hiệu của mình
            if (reviewer.getCampus() == null) {
                return Collections.emptyList();
            }
            campusId = reviewer.getCampus().getId();
        } else {
            // Tổ trưởng / Tổ phó Chuyên môn: cố định đúng Tổ chuyên môn VÀ đúng Điểm trường / Phân hiệu của mình
            if (!isReviewer(reviewer) || reviewer.getDepartment() == null || reviewer.getCampus() == null) {
                return Collections.emptyList();
            }
            campusId = reviewer.getCampus().getId();
            deptId = reviewer.getDepartment().getId();
        }

        List<Nq52Evaluation> results = evaluationRepository.findDepartmentEvaluationsFiltered(campusId, deptId, filterStatus, filterMonth, filterYear)
                .stream()
                .filter(e -> !isPrincipalTarget(e))
                .toList();
        if (isSysAdmin) {
            return results;
        }
        if (isPrincipal) {
            // Hiệu trưởng duyệt phiếu của cán bộ quản lý (Phó hiệu trưởng, Tổ trưởng, Tổ phó) trên toàn trường
            return results.stream()
                    .filter(this::isManagementTarget)
                    .toList();
        }

        if (isVicePrincipalOrBgh(reviewer)) {
            // Phó hiệu trưởng duyệt cấp 1 cho Tổ trưởng/Tổ phó và duyệt cấp 2 cho GV/NV thuộc điểm trường mình phụ trách
            return results.stream()
                    .filter(e -> !isManagementTarget(e) || isDeptHeadTarget(e))
                    .toList();
        }

        // Tổ trưởng/Tổ phó chuyên môn: chỉ xem/duyệt phiếu của người không giữ chức vụ quản lý
        return results.stream()
                .filter(e -> !isManagementTarget(e))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Nq52Evaluation> getDepartmentEvaluations(User reviewer, Long filterDepartmentId, Nq52Status filterStatus) {
        return getDepartmentEvaluations(reviewer, null, filterDepartmentId, filterStatus, null, null);
    }

    @Transactional(readOnly = true)
    public List<Nq52Evaluation> getDepartmentEvaluations(User reviewer, Long filterDepartmentId, Nq52Status filterStatus,
                                                         Integer filterMonth, Integer filterYear) {
        return getDepartmentEvaluations(reviewer, null, filterDepartmentId, filterStatus, filterMonth, filterYear);
    }

    /**
     * Nạp dữ liệu từ Entity sang DTO Form
     */
    public Nq52EvaluationForm populateForm(Nq52Evaluation eval) {
        Nq52EvaluationForm form = new Nq52EvaluationForm();
        form.setId(eval.getId());
        form.setLeaderTemplate(isLeaderTemplate(eval));
        form.setMonth(eval.getEvaluationMonth());
        form.setYear(eval.getEvaluationYear());
        form.setPositionTitle(eval.getPositionTitle());
        form.setWorkUnit(eval.getWorkUnit());
        form.setStrengths(eval.getStrengths());
        form.setWeaknesses(eval.getWeaknesses());
        form.setSelfClassification(eval.getSelfClassification());
        form.setReviewerNotes(eval.getReviewerNotes());
        form.setReviewerClassification(eval.getReviewerClassification());
        form.setBghNotes(eval.getBghNotes());
        form.setBghClassification(eval.getBghClassification());

        Map<String, Object> data = parseJson(eval.getCriteriaDataJson());
        form.setSelectedB1((String) data.get("selectedB1"));
        form.setSelectedB2((String) data.get("selectedB2"));
        form.setSelectedB3((String) data.get("selectedB3"));
        form.setSelectedBII((String) data.get("selectedBII"));
        form.setSelectedBIII((String) data.get("selectedBIII"));
        form.setSelectedBIV((String) data.get("selectedBIV"));

        form.setReviewerSelectedB1((String) data.get("reviewerSelectedB1"));
        form.setReviewerSelectedB2((String) data.get("reviewerSelectedB2"));
        form.setReviewerSelectedB3((String) data.get("reviewerSelectedB3"));
        form.setReviewerSelectedBII((String) data.get("reviewerSelectedBII"));
        form.setReviewerSelectedBIII((String) data.get("reviewerSelectedBIII"));
        form.setReviewerSelectedBIV((String) data.get("reviewerSelectedBIV"));

        form.setBghSelectedB1((String) data.get("bghSelectedB1"));
        form.setBghSelectedB2((String) data.get("bghSelectedB2"));
        form.setBghSelectedB3((String) data.get("bghSelectedB3"));
        form.setBghSelectedBII((String) data.get("bghSelectedBII"));
        form.setBghSelectedBIII((String) data.get("bghSelectedBIII"));
        form.setBghSelectedBIV((String) data.get("bghSelectedBIV"));

        if (data.containsKey("selfScores")) {
            Map<String, Object> rawScores = (Map<String, Object>) data.get("selfScores");
            Map<String, Double> scores = new HashMap<>();
            rawScores.forEach((k, v) -> {
                if (v instanceof Number n) {
                    scores.put(k, n.doubleValue());
                } else if (v instanceof String s && !s.isBlank()) {
                    try {
                        scores.put(k, Double.parseDouble(s.trim()));
                    } catch (Exception ignored) {}
                }
            });
            form.setSelfScores(scores);
        }

        if (data.containsKey("reviewerScores")) {
            Map<String, Object> rawScores = (Map<String, Object>) data.get("reviewerScores");
            Map<String, Double> scores = new HashMap<>();
            rawScores.forEach((k, v) -> {
                if (v instanceof Number n) {
                    scores.put(k, n.doubleValue());
                } else if (v instanceof String s && !s.isBlank()) {
                    try {
                        scores.put(k, Double.parseDouble(s.trim()));
                    } catch (Exception ignored) {}
                }
            });
            form.setReviewerScores(scores);
        }

        if (data.containsKey("bghScores")) {
            Map<String, Object> rawScores = (Map<String, Object>) data.get("bghScores");
            Map<String, Double> scores = new HashMap<>();
            rawScores.forEach((k, v) -> {
                if (v instanceof Number n) {
                    scores.put(k, n.doubleValue());
                } else if (v instanceof String s && !s.isBlank()) {
                    try {
                        scores.put(k, Double.parseDouble(s.trim()));
                    } catch (Exception ignored) {}
                }
            });
            form.setBghScores(scores);
        }

        if (data.containsKey("explanations")) {
            Map<String, String> exp = (Map<String, String>) data.get("explanations");
            form.setExplanations(exp);
        }

        // Tự động suy luận xếp loại nếu chưa có nhưng đã có điểm tổng
        if ((form.getSelfClassification() == null || form.getSelfClassification().isBlank()) && eval.getSelfTotalScore() != null && eval.getSelfTotalScore().compareTo(BigDecimal.ZERO) > 0) {
            form.setSelfClassification(Nq52CriteriaCatalog.determineClassification(eval.getSelfTotalScore()));
        }
        if ((form.getReviewerClassification() == null || form.getReviewerClassification().isBlank()) && eval.getReviewerTotalScore() != null && eval.getReviewerTotalScore().compareTo(BigDecimal.ZERO) > 0) {
            form.setReviewerClassification(Nq52CriteriaCatalog.determineClassification(eval.getReviewerTotalScore()));
        }
        if ((form.getBghClassification() == null || form.getBghClassification().isBlank()) && eval.getBghTotalScore() != null && eval.getBghTotalScore().compareTo(BigDecimal.ZERO) > 0) {
            form.setBghClassification(Nq52CriteriaCatalog.determineClassification(eval.getBghTotalScore()));
        }

        return form;
    }

    public boolean canView(User user, Nq52Evaluation eval) {
        if (user == null || eval == null) return false;
        // Chủ sở hữu
        if (eval.getUser() != null && eval.getUser().getId().equals(user.getId())) return true;
        // Quản trị viên toàn quyền hoặc người có quyền xem tất cả phiếu người dùng
        if (isSystemAdmin(user) || hasPermission(user, com.school.doceval.role.Permission.NQ52_USER_FORMS_VIEW)) return true;
        // Hiệu trưởng xem toàn bộ phiếu cán bộ quản lý ở tất cả điểm trường
        if (isPrincipal(user)) return isManagementTarget(eval);
        // Phó hiệu trưởng xem phiếu GV/NV và phiếu Tổ trưởng/Tổ phó ở đúng điểm trường của mình
        if (isVicePrincipalOrBgh(user)) return (!isManagementTarget(eval) || isDeptHeadTarget(eval)) && sameCampus(user, eval);
        // Tổ trưởng / Tổ phó của đúng tổ bộ môn và đúng điểm trường / phân hiệu
        return isDeptLeaderOf(user, eval);
    }

    public boolean canReview(User user, Nq52Evaluation eval) {
        if (user == null || eval == null) return false;
        if (isPrincipalTarget(eval)) return false;
        if (!hasPermission(user, PERM_NQ52_REVIEW)) return false;
        // Quản trị (Admin) sử dụng được tất cả các tính năng khi được bật quyền
        if (isSystemAdmin(user)) return true;
        // Phiếu của Tổ trưởng / Tổ phó: cấp 1 do Phó hiệu trưởng phụ trách điểm trường/phân hiệu đó duyệt Mục III
        if (isDeptHeadTarget(eval)) {
            return isVicePrincipalOrBgh(user) && sameCampus(user, eval);
        }
        // Phiếu của Phó hiệu trưởng: Hiệu trưởng duyệt trực tiếp
        if (isManagementTarget(eval)) {
            return isPrincipal(user);
        }
        // Phiếu của người không giữ chức vụ quản lý: Tổ trưởng / Tổ phó chuyên môn chấm điểm & nhận xét mục III
        return isDeptLeaderOf(user, eval);
    }

    public boolean canBghReview(User user, Nq52Evaluation eval) {
        if (user == null || eval == null) return false;
        if (isPrincipalTarget(eval)) return false;
        if (!hasPermission(user, PERM_NQ52_REVIEW)) return false;
        if (isSystemAdmin(user)) {
            return eval.getStatus() != Nq52Status.DRAFT;
        }
        // Phiếu của Tổ trưởng / Tổ phó: cấp 2 do Hiệu trưởng duyệt toàn trường sau khi Phó hiệu trưởng đã duyệt cấp 1
        if (isDeptHeadTarget(eval)) {
            return isPrincipal(user) && (eval.getStatus() == Nq52Status.REVIEWED || eval.getStatus() == Nq52Status.COUNCIL_REVIEWED);
        }
        if (isManagementTarget(eval)) {
            return isPrincipal(user) && eval.getStatus() != Nq52Status.DRAFT;
        }
        // Phiếu của người không giữ chức vụ quản lý sau khi Tổ trưởng/Tổ phó chấm (REVIEWED) chỉ gửi qua Phó hiệu trưởng cùng điểm trường kết luận mục IV
        return isVicePrincipalOrBgh(user)
                && sameCampus(user, eval)
                && (eval.getStatus() == Nq52Status.REVIEWED || eval.getStatus() == Nq52Status.COUNCIL_REVIEWED);
    }

    private static final String PERM_NQ52_REVIEW = "NQ52_REVIEW";

    public boolean isReviewer(User user) {
        if (user == null) return false;
        return hasPermission(user, PERM_NQ52_REVIEW);
    }

    public boolean isSystemAdmin(User user) {
        return hasRole(user, "ADMIN");
    }

    public boolean isLeaderTemplate(Nq52Evaluation eval) {
        return eval != null && eval.getUser() != null && eval.getUser().isBghByPositionGroup();
    }

    public boolean isPrincipal(User user) {
        return user != null && user.isPrincipalByPositionGroup();
    }

    public boolean isPrincipalTarget(Nq52Evaluation eval) {
        return eval != null && isPrincipal(eval.getUser());
    }

    /**
     * Đồng bộ kết luận chính thức từ cột điểm tự đánh giá cho phiếu của Hiệu trưởng
     * (không qua duyệt các cấp, xếp thẳng vào bảng tổng hợp toàn trường).
     */
    public void applyPrincipalSelfConclusion(Nq52Evaluation eval, User signer, Instant concludedAt) {
        if (eval == null) return;
        Instant now = concludedAt != null ? concludedAt : Instant.now();
        User principalSigner = eval.getUser() != null ? eval.getUser() : signer;
        eval.setSubmittedAt(now);
        eval.setStatus(Nq52Status.COUNCIL_REVIEWED);
        eval.setBghScoreA(eval.getSelfScoreA());
        eval.setBghScoreB(eval.getSelfScoreB());
        eval.setBghScoreCPlus(eval.getSelfScoreCPlus());
        eval.setBghScoreCMinus(eval.getSelfScoreCMinus());
        eval.setBghTotalScore(eval.getSelfTotalScore());
        eval.setBghClassification(eval.getSelfClassification());
        if (principalSigner != null) {
            eval.setBghReviewer(principalSigner);
            eval.setBghReviewerNameSnapshot(principalSigner.getFullName());
        }
        eval.setBghReviewedAt(now);

        Map<String, Object> data = parseJson(eval.getCriteriaDataJson());
        boolean isM02 = isLeaderTemplate(eval);
        if (data.containsKey("selectedB1")) data.put("bghSelectedB1", data.get("selectedB1"));
        if (data.containsKey("selectedB2")) data.put("bghSelectedB2", data.get("selectedB2"));
        if (data.containsKey("selectedB3")) data.put("bghSelectedB3", data.get("selectedB3"));
        if (isM02) {
            if (data.containsKey("selectedBII")) data.put("bghSelectedBII", data.get("selectedBII"));
            if (data.containsKey("selectedBIII")) data.put("bghSelectedBIII", data.get("selectedBIII"));
            if (data.containsKey("selectedBIV")) data.put("bghSelectedBIV", data.get("selectedBIV"));
        }
        if (data.containsKey("selfScores") && data.get("selfScores") instanceof Map<?, ?> rawSelf) {
            data.put("bghScores", new HashMap<>(rawSelf));
        }
        try {
            eval.setCriteriaDataJson(objectMapper.writeValueAsString(data));
        } catch (Exception e) {
            log.error("Lỗi khi đồng bộ JSON kết luận tự đánh giá của Hiệu trưởng", e);
        }
    }

    public boolean isVicePrincipalOrBgh(User user) {
        if (user == null || isPrincipal(user)) return false;
        return user.isVicePrincipalByPositionGroup() || hasRole(user, "BGH");
    }

    public boolean isDeptHeadUser(User u) {
        if (u == null) return false;
        if (isSystemAdmin(u) || u.isBghByPositionGroup() || hasRole(u, "BGH")) return false;
        return u.isDepartmentHeadByPositionGroup() || hasRole(u, "DEPT_LEADER");
    }

    public boolean isDeptHeadTarget(Nq52Evaluation eval) {
        return eval != null && isDeptHeadUser(eval.getUser());
    }

    public boolean isManagementTarget(Nq52Evaluation eval) {
        return eval != null && eval.getUser() != null
                && (eval.getUser().isManagementPositionByPositionGroup() || isDeptHeadUser(eval.getUser()));
    }

    /**
     * Quản trị (Admin) hoặc Ban Giám Hiệu (role BGH hoặc Nhóm chức vụ Hiệu trưởng / Phó hiệu trưởng)
     */
    public boolean isAdmin(User user) {
        if (user == null) return false;
        return isSystemAdmin(user) || hasRole(user, "BGH") || user.isBghByPositionGroup();
    }

    public boolean canViewSummary(User user) {
        return hasPermission(user, com.school.doceval.role.Permission.NQ52_SUMMARY);
    }

    /**
     * Kiểm tra người dùng có phải là Tổ trưởng/Tổ phó của đúng Tổ môn VÀ đúng Điểm trường / Phân hiệu của giáo viên không
     */
    public boolean isDeptLeaderOf(User user, Nq52Evaluation eval) {
        if (user == null || eval == null || user.getDepartment() == null || user.getCampus() == null) return false;
        if (eval.getUser() != null && user.getId() != null && user.getId().equals(eval.getUser().getId())) return false;
        if (isManagementTarget(eval)) return false;
        boolean isLeader = hasRole(user, "DEPT_LEADER")
                || hasPermission(user, PERM_NQ52_REVIEW)
                || user.isDepartmentHeadByPositionGroup();
        if (!isLeader) return false;

        // Phải cùng Điểm trường / Phân hiệu VÀ cùng Tổ chuyên môn
        return sameCampus(user, eval)
                && eval.getDepartment() != null
                && user.getDepartment().getId().equals(eval.getDepartment().getId());
    }

    private boolean sameCampus(User user, Nq52Evaluation eval) {
        return user != null && eval != null
                && user.getCampus() != null
                && eval.getUser() != null && eval.getUser().getCampus() != null
                && user.getCampus().getId().equals(eval.getUser().getCampus().getId());
    }

    private boolean hasRole(User user, String roleCode) {
        if (user == null || user.getRoles() == null) return false;
        return user.getRoles().stream().anyMatch(r -> roleCode.equalsIgnoreCase(r.getCode()));
    }

    private boolean hasPermission(User user, String permCode) {
        if (user == null || user.getRoles() == null) return false;
        return user.getRoles().stream()
                .filter(r -> r.getPermissions() != null)
                .flatMap(r -> r.getPermissions().stream())
                .anyMatch(p -> permCode.equalsIgnoreCase(p.getCode()));
    }

    private Map<String, Object> parseJson(String json) {
        if (json == null || json.isBlank()) return new HashMap<>();
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            return new HashMap<>();
        }
    }

    /**
     * Ràng buộc logic: Điểm từng tiêu chí không được vượt quá thang điểm tối đa theo cột mẫu
     * và không được nhỏ hơn 0.
     */
    private Map<String, Double> sanitizeAndClampScores(Map<String, Double> inputScores, boolean isM02) {
        Map<String, Double> partAMap = Nq52CriteriaCatalog.getPartAMap(isM02);
        Map<String, Double> sanitized = new HashMap<>();
        if (inputScores == null) return sanitized;

        for (Map.Entry<String, Double> entry : inputScores.entrySet()) {
            String code = entry.getKey();
            Double val = entry.getValue();
            if (val == null) continue;

            if (val < 0) {
                val = 0.0;
            }

            // Tiêu chí Phần A
            if (partAMap.containsKey(code)) {
                double max = partAMap.get(code);
                if (val > max) {
                    log.warn("Điểm tiêu chí {} ({}) vượt quá thang tối đa ({}). Tự động khống chế về tối đa.", code, val, max);
                    val = max;
                }
            }
            // Tiêu chí Phần C.I (Điểm cộng)
            else if (Nq52CriteriaCatalog.MAX_SCORES_PART_C1.containsKey(code)) {
                double max = Nq52CriteriaCatalog.MAX_SCORES_PART_C1.get(code);
                if (val > max) {
                    log.warn("Điểm tiêu chí {} ({}) vượt quá thang tối đa ({}). Tự động khống chế về tối đa.", code, val, max);
                    val = max;
                }
            }

            sanitized.put(code, BigDecimal.valueOf(val).setScale(2, RoundingMode.HALF_UP).doubleValue());
        }
        return sanitized;
    }

    /**
     * Xác định thư mục con tương đối dưới root uploads/ cho file NQ52
     * - nq52/nq52_canhandanhgia: Phiếu cá nhân giáo viên tự đánh giá
     * - nq52/nq52_totruongdanhgia: Phiếu do Tổ trưởng chuyên môn đánh giá
     * - nq52/nq52_bangiamhieu: Phiếu do Ban Giám Hiệu đánh giá
     */
    public String resolveStorageSubfolder(Nq52Evaluation eval, User currentUser) {
        if (eval.getStatus() == Nq52Status.COUNCIL_REVIEWED || eval.getBghTotalScore() != null) {
            return DIR_BAN_GIAM_HIEU;
        }
        if (eval.getStatus() == Nq52Status.REVIEWED) {
            boolean isBgh = isAdmin(currentUser) || (eval.getReviewer() != null && isAdmin(eval.getReviewer()));
            return isBgh ? DIR_BAN_GIAM_HIEU : DIR_TO_TRUONG;
        }
        return DIR_CAN_NHAN;
    }

    /**
     * Đường dẫn thư mục lưu trữ file excel tự đánh giá kết quả (sẵn sàng scale)
     */
    public Path getExcelResultsStoragePath() {
        if (appProperties != null && appProperties.getStorage() != null && appProperties.getStorage().getRoot() != null) {
            return Paths.get(appProperties.getStorage().getRoot()).toAbsolutePath().normalize().resolve(DIR_TU_DANH_GIA_KET_QUA);
        }
        return Paths.get("uploads").toAbsolutePath().normalize().resolve(DIR_TU_DANH_GIA_KET_QUA);
    }

    /**
     * Xuất file Word Mẫu 03 (.docx) và lưu vào database (cả binary và metadata),
     * đồng thời phân loại lưu trữ theo đúng thư mục:
     * - uploads/nq52/nq52_canhandanhgia
     * - uploads/nq52/nq52_totruongdanhgia
     * - uploads/nq52/nq52_bangiamhieu
     */
    public Nq52Evaluation exportAndSaveDocx(Long id, User currentUser) {
        Nq52Evaluation eval = getEvaluationForView(id, currentUser);
        // Nếu phiếu đã có file Word được nhúng chữ ký số mật mã thật (XMLDSig) -> giữ nguyên, không ghi đè mất chữ ký!
        if (eval.getExportedFileData() != null
                && ooxmlSigningService != null
                && ooxmlSigningService.hasXmlSignatures(eval.getExportedFileData())) {
            return eval;
        }
        Nq52EvaluationForm form = populateForm(eval);

        List<com.school.doceval.nq52.signature.Nq52DigitalSignature> signatures =
                signatureRepository.findByDocumentTypeAndDocumentIdOrderBySignedAtAsc("EVALUATION", id);
        byte[] docxBytes = docxExportService.generateM03Docx(eval, form, signatures);
        return persistDocxBytes(eval, docxBytes, currentUser);
    }

    /**
     * Lưu trực tiếp file Word (.docx) đã được nhúng chữ ký số mật mã thật (XMLDSig từ Viettel/VNPT)
     */
    public Nq52Evaluation saveSignedDocxBytes(Long id, byte[] signedDocxBytes, User currentUser) {
        Nq52Evaluation eval = evaluationRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy phiếu đánh giá ID: " + id));
        return persistDocxBytes(eval, signedDocxBytes, currentUser);
    }

    private Nq52Evaluation persistDocxBytes(Nq52Evaluation eval, byte[] docxBytes, User currentUser) {
        String cleanName = removeAccents(eval.getTeacherNameSnapshot()).replaceAll("[^a-zA-Z0-9_]", "_");
        String filename = "Phieu_Danh_Gia_NQ52_Thang_" + eval.getEvaluationMonth() + "_" + eval.getEvaluationYear() + "_" + cleanName + ".docx";

        eval.setExportedFileName(filename);
        eval.setExportedFileSize((long) docxBytes.length);
        eval.setExportedFileType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        eval.setExportedAt(Instant.now());
        eval.setExportedFileData(docxBytes);

        try {
            if (appProperties != null && appProperties.getStorage() != null && appProperties.getStorage().getRoot() != null) {
                Path rootPath = Paths.get(appProperties.getStorage().getRoot()).toAbsolutePath().normalize();
                String subfolder = resolveStorageSubfolder(eval, currentUser);
                Path targetDir = rootPath.resolve(subfolder);
                Files.createDirectories(targetDir);

                String storedFilename = UUID.randomUUID().toString() + ".docx";
                Path targetPath = targetDir.resolve(storedFilename);
                Files.write(targetPath, docxBytes);

                eval.setExportedFilePath(subfolder + "/" + storedFilename);
                log.info("Đã lưu file Word NQ52 vào đĩa: {}/{}", subfolder, storedFilename);
            }
        } catch (Exception e) {
            log.warn("Không thể lưu bản sao file lên đĩa (đã lưu an toàn trong database): {}", e.getMessage());
        }

        return evaluationRepository.save(eval);
    }

    /**
     * Lấy dữ liệu file đã xuất lưu trong CSDL (ưu tiên trả về đúng bản đã nhúng chữ ký số thật)
     */
    public byte[] getExportedFileData(Long id, User currentUser) {
        Nq52Evaluation eval = getEvaluationForView(id, currentUser);
        if (eval.getExportedFileData() != null
                && ooxmlSigningService != null
                && ooxmlSigningService.hasXmlSignatures(eval.getExportedFileData())) {
            return eval.getExportedFileData();
        }
        eval = exportAndSaveDocx(id, currentUser);
        return eval.getExportedFileData();
    }

    public String removeAccents(String text) {
        if (text == null) return "Giao_Vien";
        String normalized = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD);
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
        return pattern.matcher(normalized).replaceAll("").replace("đ", "d").replace("Đ", "D");
    }

    /**
     * Báo cáo tổng hợp kết quả đánh giá, xếp loại chất lượng viên chức NQ52 dành riêng cho Ban Giám Hiệu
     */
    @Transactional(readOnly = true)
    public Nq52EvaluationSummaryDto getSummaryReport(Integer month, Integer year, Long campusId, Long deptId, User currentUser) {
        if (!canViewSummary(currentUser)) {
            throw new AccessDeniedException("Bạn không có quyền truy cập Báo cáo tổng hợp xếp loại NQ52.");
        }

        int targetMonth = (month != null && month >= 1 && month <= 12) ? month : LocalDate.now().getMonthValue();
        int targetYear = (year != null && year >= 2020) ? year : LocalDate.now().getYear();

        Nq52EvaluationSummaryDto summary = new Nq52EvaluationSummaryDto();
        summary.setMonth(targetMonth);
        summary.setYear(targetYear);
        summary.setCampusId(campusId);
        summary.setDepartmentId(deptId);

        if (deptId != null) {
            departmentRepository.findById(deptId).ifPresent(d -> summary.setDepartmentName(d.getName()));
        }
        if (campusId != null) {
            campusRepository.findById(campusId).ifPresent(c -> summary.setCampusName(c.getName()));
        }

        // 1. Chỉ lấy các phiếu đã được cơ quan có thẩm quyền kết luận hoàn tất (COUNCIL_REVIEWED)
        List<Nq52Evaluation> evals = new ArrayList<>(
                evaluationRepository.findDepartmentEvaluationsFiltered(campusId, deptId, Nq52Status.COUNCIL_REVIEWED, targetMonth, targetYear));

        // Sắp xếp danh sách phiếu: Ban Giám Hiệu trước, sau đó theo Tổ/Bộ môn, rồi theo Họ tên giáo viên
        evals.sort((e1, e2) -> {
            User u1 = e1.getUser();
            User u2 = e2.getUser();
            boolean u1Admin = u1 != null && isAdmin(u1);
            boolean u2Admin = u2 != null && isAdmin(u2);
            if (u1Admin != u2Admin) return u1Admin ? -1 : 1;

            String dept1 = e1.getDepartment() != null ? e1.getDepartment().getName() : (u1 != null && u1.getDepartment() != null ? u1.getDepartment().getName() : "");
            String dept2 = e2.getDepartment() != null ? e2.getDepartment().getName() : (u2 != null && u2.getDepartment() != null ? u2.getDepartment().getName() : "");
            int deptCompare = dept1.compareToIgnoreCase(dept2);
            if (deptCompare != 0) return deptCompare;

            String name1 = e1.getTeacherNameSnapshot() != null ? e1.getTeacherNameSnapshot() : (u1 != null ? u1.getFullName() : "");
            String name2 = e2.getTeacherNameSnapshot() != null ? e2.getTeacherNameSnapshot() : (u2 != null ? u2.getFullName() : "");
            return name1.compareToIgnoreCase(name2);
        });

        // 2. Nạp danh sách năm sinh từ profile
        Map<Long, String> birthYearByUserId = new HashMap<>();
        if (profileRepository != null) {
            List<Nq52UserSignatureProfile> profiles = profileRepository.findAll();
            Pattern yearPattern = Pattern.compile("(19\\d{2}|20\\d{2})");
            for (Nq52UserSignatureProfile prof : profiles) {
                if (prof.getUser() != null && prof.getDob() != null) {
                    Matcher m = yearPattern.matcher(prof.getDob());
                    if (m.find()) {
                        birthYearByUserId.put(prof.getUser().getId(), m.group(1));
                    }
                }
            }
        }

        // 3. Duyệt danh sách các phiếu đánh giá thực tế và tính toán chỉ số
        int stt = 1;
        int countExcellent = 0;
        int countGood = 0;
        int countSatisfactory = 0;
        int countUnsatisfactory = 0;
        int reviewedCount = 0;
        int bghSignedCount = 0;

        DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.of("Asia/Ho_Chi_Minh"));
        List<Nq52EvaluationSummaryItemDto> permanentItems = new ArrayList<>();
        List<Nq52EvaluationSummaryItemDto> contractItems = new ArrayList<>();

        List<Nq52Exemption> exemptions = exemptionService.getExemptionsForPeriod(targetMonth, targetYear, campusId, deptId);
        Set<Long> exemptUserIds = exemptions.stream()
                .map(ex -> ex.getUser().getId())
                .collect(Collectors.toSet());

        Map<Long, Nq52WorkResult> workResultByUserId = new HashMap<>();
        if (workResultRepository != null) {
            for (Nq52WorkResult wr : workResultRepository.findAllByMonthAndYearWithDetails(targetMonth, targetYear)) {
                if (wr.getUser() != null) {
                    workResultByUserId.putIfAbsent(wr.getUser().getId(), wr);
                }
            }
        }

        for (Nq52Evaluation eval : evals) {
            User u = eval.getUser();
            if (u != null && exemptUserIds.contains(u.getId())) {
                continue;
            }
            Nq52EvaluationSummaryItemDto item = new Nq52EvaluationSummaryItemDto();
            boolean isContractLabor = u != null && u.isContractLabor();
            item.setContractLabor(isContractLabor);

            if (u != null) {
                item.setUserId(u.getId());
                item.setFullName(u.getFullName());
                String birthYear = (u.getDateOfBirth() != null)
                        ? String.valueOf(u.getDateOfBirth().getYear())
                        : birthYearByUserId.getOrDefault(u.getId(), "");
                item.setBirthYear(birthYear);
                if (u.getCampus() != null) {
                    item.setCampusId(u.getCampus().getId());
                    item.setCampusName(u.getCampus().getName());
                }
            } else {
                item.setFullName(eval.getTeacherNameSnapshot() != null ? eval.getTeacherNameSnapshot() : "Giáo viên");
                item.setBirthYear("");
            }

            if (eval.getDepartment() != null) {
                item.setDepartmentId(eval.getDepartment().getId());
                item.setDepartmentName(eval.getDepartment().getName());
            } else if (u != null && u.getDepartment() != null) {
                item.setDepartmentId(u.getDepartment().getId());
                item.setDepartmentName(u.getDepartment().getName());
            }

            item.setEvaluationId(eval.getId());
            item.setStatus(eval.getStatus());
            item.setStatusDisplayName(eval.getStatus() != null ? eval.getStatus().getDisplayName() : "Đã nộp");
            String resolvedPos = (u != null && u.getPositionTitle() != null && !u.getPositionTitle().isBlank())
                    ? u.getPositionTitle().trim()
                    : (eval.getPositionTitle() != null && !eval.getPositionTitle().isBlank()
                            ? eval.getPositionTitle()
                            : (u != null ? resolveDefaultPositionTitle(u) : "Giáo viên/ Nhân viên"));
            item.setPositionTitle(resolvedPos);

            item.setSelfTotalScore(eval.getSelfTotalScore());
            item.setSelfClassification(eval.getSelfClassification());
            item.setReviewerClassification(eval.getReviewerClassification());

            // 1. Điểm số chính thức (ưu tiên BGH -> Tổ trưởng -> Cá nhân)
            BigDecimal finalScore = eval.getBghTotalScore();
            if (finalScore == null || finalScore.compareTo(BigDecimal.ZERO) <= 0) {
                finalScore = eval.getReviewerTotalScore();
            }
            if (finalScore == null || finalScore.compareTo(BigDecimal.ZERO) <= 0) {
                finalScore = eval.getSelfTotalScore();
            }
            item.setBghTotalScore(finalScore);

            // 2. Mức xếp loại chất lượng chính thức (BGH phê duyệt cuối cùng: ưu tiên BGH -> Tổ trưởng thẩm định -> Tự đánh giá -> Quy đổi từ điểm)
            String finalClass = eval.getBghClassification();
            if (finalClass == null || finalClass.isBlank()) {
                if (eval.getBghTotalScore() != null && eval.getBghTotalScore().compareTo(BigDecimal.ZERO) > 0) {
                    finalClass = Nq52CriteriaCatalog.determineClassification(eval.getBghTotalScore());
                }
            }
            if (finalClass == null || finalClass.isBlank()) {
                finalClass = eval.getReviewerClassification();
            }
            if (finalClass == null || finalClass.isBlank()) {
                if (eval.getReviewerTotalScore() != null && eval.getReviewerTotalScore().compareTo(BigDecimal.ZERO) > 0) {
                    finalClass = Nq52CriteriaCatalog.determineClassification(eval.getReviewerTotalScore());
                }
            }
            if (finalClass == null || finalClass.isBlank()) {
                finalClass = eval.getSelfClassification();
            }
            if (finalClass == null || finalClass.isBlank()) {
                if (eval.getSelfTotalScore() != null && eval.getSelfTotalScore().compareTo(BigDecimal.ZERO) > 0) {
                    finalClass = Nq52CriteriaCatalog.determineClassification(eval.getSelfTotalScore());
                }
            }
            item.setBghClassification(finalClass);
            item.setBghNotes(eval.getBghNotes() != null ? eval.getBghNotes() : eval.getReviewerNotes());

            // Chỉ lấy nội dung phiếu tự đánh giá kết quả (Mẫu 01TKNV) đã được duyệt chính thức (COUNCIL_REVIEWED)
            // cho người đã duyệt kết luận Hoàn thành xuất sắc nhiệm vụ
            if (eval.getStatus() == Nq52Status.COUNCIL_REVIEWED && item.isExcellent() && u != null) {
                Nq52WorkResult wr = workResultByUserId.get(u.getId());
                if (wr != null && wr.getStatus() == Nq52Status.COUNCIL_REVIEWED
                        && wr.getTasksDataJson() != null && !wr.getTasksDataJson().isBlank()) {
                    item.setExcellentBasisSummary(formatWorkResultTasksAsBullets(wr.getTasksDataJson()));
                }
            }

            // 3. Kiểm tra chữ ký số BGH
            List<Nq52DigitalSignature> sigs = signatureRepository.findActiveSignatures("EVALUATION", eval.getId());
            for (Nq52DigitalSignature s : sigs) {
                if (s.getSigningRole() == Nq52SigningRole.PRINCIPAL) {
                    item.setBghSigned(true);
                    item.setBghSignerName(s.getSignerNameSnapshot());
                    item.setBghSignedAtFormatted(s.getSignedAt() != null ? dtf.format(s.getSignedAt()) : "");
                    bghSignedCount++;
                    break;
                }
            }

            // 4. Số hồ sơ đã duyệt (COUNCIL_REVIEWED hoặc REVIEWED hoặc đã có kết quả xếp loại thẩm định)
            if (eval.getStatus() == Nq52Status.COUNCIL_REVIEWED || eval.getStatus() == Nq52Status.REVIEWED
                    || (finalClass != null && !finalClass.isBlank())) {
                reviewedCount++;
            }

            // 5. Thống kê theo 4 mức xếp loại
            String cat = item.getClassificationCategory();
            switch (cat) {
                case "EXCELLENT" -> countExcellent++;
                case "GOOD" -> countGood++;
                case "SATISFACTORY" -> countSatisfactory++;
                case "UNSATISFACTORY" -> countUnsatisfactory++;
            }

            if (isContractLabor) {
                contractItems.add(item);
            } else {
                permanentItems.add(item);
            }
        }

        // Bổ sung nhân sự được đánh dấu không làm phiếu đánh giá (Không làm việc / Thai sản...)
        int exemptCount = 0;
        for (Nq52Exemption ex : exemptions) {
            User u = ex.getUser();
            if (u == null) continue;
            exemptCount++;
            Nq52EvaluationSummaryItemDto item = new Nq52EvaluationSummaryItemDto();
            boolean isContractLabor = u.isContractLabor();
            item.setContractLabor(isContractLabor);
            item.setExempt(true);
            item.setUserId(u.getId());
            item.setFullName(u.getFullName());
            String birthYear = (u.getDateOfBirth() != null)
                    ? String.valueOf(u.getDateOfBirth().getYear())
                    : birthYearByUserId.getOrDefault(u.getId(), "");
            item.setBirthYear(birthYear);
            if (u.getCampus() != null) {
                item.setCampusId(u.getCampus().getId());
                item.setCampusName(u.getCampus().getName());
            }
            if (u.getDepartment() != null) {
                item.setDepartmentId(u.getDepartment().getId());
                item.setDepartmentName(u.getDepartment().getName());
            }
            String resolvedPos = (u.getPositionTitle() != null && !u.getPositionTitle().isBlank())
                    ? u.getPositionTitle().trim()
                    : resolveDefaultPositionTitle(u);
            item.setPositionTitle(resolvedPos);
            item.setSummaryNote(ex.getReason() != null && !ex.getReason().isBlank() ? ex.getReason().trim() : "Không làm việc");

            if (isContractLabor) {
                contractItems.add(item);
            } else {
                permanentItems.add(item);
            }
        }

        Comparator<Nq52EvaluationSummaryItemDto> summaryItemComparator = Comparator
                .comparingInt(this::resolveSummaryRoleRank)
                .thenComparingInt(this::resolveSummaryCampusRank)
                .thenComparing(i -> i.getDepartmentName() != null ? i.getDepartmentName() : "", String.CASE_INSENSITIVE_ORDER)
                .thenComparing(i -> i.getFullName() != null ? i.getFullName() : "", String.CASE_INSENSITIVE_ORDER);
        permanentItems.sort(summaryItemComparator);
        contractItems.sort(summaryItemComparator);

        int pStt = 1;
        for (Nq52EvaluationSummaryItemDto item : permanentItems) {
            item.setStt(pStt++);
        }
        int cStt = 1;
        for (Nq52EvaluationSummaryItemDto item : contractItems) {
            item.setStt(cStt++);
        }

        List<Nq52EvaluationSummaryItemDto> items = new ArrayList<>(permanentItems.size() + contractItems.size());
        items.addAll(permanentItems);
        items.addAll(contractItems);
        items.sort(summaryItemComparator);

        summary.setItems(items);
        summary.setTotalCount(items.size());
        summary.setReviewedCount(reviewedCount);
        summary.setExemptCount(exemptCount);
        summary.setUnreviewedCount(Math.max(0, items.size() - exemptCount - reviewedCount));
        summary.setExcellentCount(countExcellent);
        summary.setGoodCount(countGood);
        summary.setSatisfactoryCount(countSatisfactory);
        summary.setUnsatisfactoryCount(countUnsatisfactory);
        summary.setBghSignedCount(bghSignedCount);

        return summary;
    }

    private int resolveSummaryRoleRank(Nq52EvaluationSummaryItemDto item) {
        String pos = item != null && item.getPositionTitle() != null
                ? item.getPositionTitle().trim().toLowerCase(Locale.ROOT)
                : "";
        if (pos.contains("hiệu trưởng") && !pos.contains("phó hiệu trưởng")) {
            return 1;
        }
        if (pos.contains("phó hiệu trưởng")) {
            return 2;
        }
        return 3;
    }

    private int resolveSummaryCampusRank(Nq52EvaluationSummaryItemDto item) {
        String campus = item != null && item.getCampusName() != null
                ? item.getCampusName().trim().toLowerCase(Locale.ROOT)
                : "";
        if (campus.contains("chính")) return 1;
        if (campus.contains("1")) return 2;
        if (campus.contains("2")) return 3;
        return 4;
    }

    private String formatWorkResultTasksAsBullets(String tasksDataJson) {
        try {
            List<com.school.doceval.nq52.dto.Nq52WorkResultTaskItem> tasks = objectMapper.readValue(
                    tasksDataJson,
                    new TypeReference<List<com.school.doceval.nq52.dto.Nq52WorkResultTaskItem>>() {});
            if (tasks == null || tasks.isEmpty()) return "";
            StringBuilder sb = new StringBuilder();
            for (var t : tasks) {
                if (t.getContent() != null && !t.getContent().trim().isEmpty()) {
                    if (sb.length() > 0) sb.append("\n");
                    sb.append("- ").append(t.getContent().trim());
                }
            }
            return sb.toString();
        } catch (Exception e) {
            log.warn("Không thể đọc nội dung nhiệm vụ từ tasksDataJson: {}", e.getMessage());
            return "";
        }
    }

    private String resolveDefaultPositionTitle(User u) {
        if (isAdmin(u)) {
            return "Hiệu trưởng";
        }
        if (u.getDepartment() != null && u.getDepartment().getName() != null) {
            String dept = u.getDepartment().getName().trim();
            if (dept.equalsIgnoreCase("Văn phòng") || dept.equalsIgnoreCase("Hành chính")) {
                return "Nhân viên";
            }
            return "Giáo viên " + dept;
        }
        return "Giáo viên";
    }
}

