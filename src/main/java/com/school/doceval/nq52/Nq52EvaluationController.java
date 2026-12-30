package com.school.doceval.nq52;

import com.school.doceval.audit.AuditService;
import com.school.doceval.campus.Campus;
import jakarta.servlet.http.HttpServletRequest;
import com.school.doceval.campus.CampusRepository;
import com.school.doceval.department.Department;
import com.school.doceval.department.DepartmentRepository;
import com.school.doceval.nq52.dto.Nq52EvaluationForm;
import com.school.doceval.nq52.dto.Nq52EvaluationSummaryDto;
import com.school.doceval.security.CurrentUser;
import com.school.doceval.user.User;
import com.school.doceval.user.UserRepository;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

@Controller
@RequestMapping("/nq52")
public class Nq52EvaluationController {

    private final Nq52EvaluationService evaluationService;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final CampusRepository campusRepository;
    private final com.school.doceval.nq52.signature.Nq52SignatureService signatureService;
    private final Nq52ExcelExportService excelExportService;
    private final Nq52DocxExportService docxExportService;
    private final AuditService auditService;

    public Nq52EvaluationController(Nq52EvaluationService evaluationService,
                                    UserRepository userRepository,
                                    DepartmentRepository departmentRepository,
                                    CampusRepository campusRepository,
                                    com.school.doceval.nq52.signature.Nq52SignatureService signatureService,
                                    Nq52ExcelExportService excelExportService,
                                    Nq52DocxExportService docxExportService,
                                    AuditService auditService) {
        this.evaluationService = evaluationService;
        this.userRepository = userRepository;
        this.departmentRepository = departmentRepository;
        this.campusRepository = campusRepository;
        this.signatureService = signatureService;
        this.excelExportService = excelExportService;
        this.docxExportService = docxExportService;
        this.auditService = auditService;
    }

    /**
     * Màn hình danh sách phiếu đánh giá của cá nhân giáo viên
     */
    @GetMapping({"", "/evaluations"})
    public String myEvaluations(@AuthenticationPrincipal CurrentUser currentUser,
                                @RequestParam(name = "month", required = false) Integer month,
                                @RequestParam(name = "year", required = false) Integer year,
                                Model model) {
        User user = getUser(currentUser);
        List<Nq52Evaluation> evaluations = evaluationService.getMyEvaluations(user.getId(), month, year);

        List<Nq52Evaluation> allMy = evaluationService.getMyEvaluations(user.getId());
        long totalCount = allMy.size();
        long draftCount = allMy.stream().filter(e -> e.getStatus() == Nq52Status.DRAFT).count();
        long submittedCount = allMy.stream().filter(e -> e.getStatus() == Nq52Status.SUBMITTED).count();
        long reviewedCount = allMy.stream().filter(e -> e.getStatus() == Nq52Status.REVIEWED || e.getStatus() == Nq52Status.COUNCIL_REVIEWED).count();

        int currentYear = LocalDate.now().getYear();
        List<Integer> years = List.of(currentYear + 1, currentYear, currentYear - 1, currentYear - 2);

        model.addAttribute("pageTitle", "Đánh giá Nghị quyết 52, Nghị quyết 109");
        model.addAttribute("evaluations", evaluations);
        model.addAttribute("currentMonth", LocalDate.now().getMonthValue());
        model.addAttribute("currentYear", currentYear);
        model.addAttribute("selectedMonth", month);
        model.addAttribute("selectedYear", year);
        model.addAttribute("availableYears", years);
        model.addAttribute("isReviewer", evaluationService.isReviewer(user));
        model.addAttribute("totalCount", totalCount);
        model.addAttribute("draftCount", draftCount);
        model.addAttribute("submittedCount", submittedCount);
        model.addAttribute("reviewedCount", reviewedCount);

        return "nq52/evaluation-list";
    }

    /**
     * Tạo hoặc mở phiếu đánh giá theo tháng và năm
     */
    @GetMapping("/new")
    public String createOrOpen(@AuthenticationPrincipal CurrentUser currentUser,
                               @RequestParam(name = "month", required = false) Integer month,
                               @RequestParam(name = "year", required = false) Integer year) {
        User user = getUser(currentUser);
        int m = (month != null && month >= 1 && month <= 12) ? month : LocalDate.now().getMonthValue();
        int y = (year != null && year >= 2020 && year <= 2050) ? year : LocalDate.now().getYear();

        Nq52Evaluation eval = evaluationService.getOrCreateEvaluation(user, m, y);
        return "redirect:/nq52/evaluations/" + eval.getId();
    }

    /**
     * Xem / Soạn thảo phiếu đánh giá
     */
    @GetMapping("/evaluations/{id}")
    public String viewOrEdit(@PathVariable("id") Long id,
                             @AuthenticationPrincipal CurrentUser currentUser,
                             HttpServletRequest request,
                             Model model) {
        User user = getUser(currentUser);
        Nq52Evaluation eval = evaluationService.getEvaluationForView(id, user);
        auditService.log("NQ52_EVAL_ENTER", "NQ52_EVALUATION", id,
                "Vào phiếu đánh giá (Mẫu 03) Tháng " + eval.getEvaluationMonth() + "/" + eval.getEvaluationYear()
                        + " — " + eval.getTeacherNameSnapshot(), request);

        boolean isOwner = eval.getUser() != null && eval.getUser().getId().equals(user.getId());
        boolean isContractLabor = eval.getUser() != null && eval.getUser().isContractLabor();
        model.addAttribute("isContractLabor", isContractLabor);
        boolean isAdmin = evaluationService.isAdmin(user);
        boolean isDeptLeader = evaluationService.isDeptLeaderOf(user, eval);

        // Cấp 1: Giáo viên tự chấm (Chủ sở hữu khi phiếu đang ở trạng thái DRAFT)
        boolean canEdit = isOwner && eval.getStatus() == Nq52Status.DRAFT;

        boolean isSysAdmin = evaluationService.isSystemAdmin(user);
        boolean isPrincipal = evaluationService.isPrincipal(user);
        boolean isPrincipalTarget = evaluationService.isPrincipalTarget(eval);
        boolean isManagementTarget = evaluationService.isManagementTarget(eval);
        boolean isDeptHeadTarget = evaluationService.isDeptHeadTarget(eval);

        // Cấp duyệt 1 (Mục III):
        // - Hiệu trưởng: tự đánh giá & kết luận trực tiếp, không qua duyệt các cấp
        // - GV/NV: Tổ trưởng/Tổ phó chấm điểm
        // - Tổ trưởng/Tổ phó: Phó hiệu trưởng phụ trách điểm trường chấm điểm cấp 1
        // - Phó hiệu trưởng: Hiệu trưởng duyệt trực tiếp
        boolean canReview = !isPrincipalTarget && (isDeptHeadTarget
                ? ((isSysAdmin || evaluationService.isVicePrincipalOrBgh(user)) && evaluationService.canReview(user, eval) && eval.getStatus() != Nq52Status.DRAFT)
                : (isManagementTarget
                        ? ((isPrincipal || isSysAdmin) && eval.getStatus() != Nq52Status.DRAFT)
                        : ((isSysAdmin || !isAdmin) && evaluationService.canReview(user, eval) && eval.getStatus() != Nq52Status.DRAFT)));

        // Cấp duyệt 2 (Mục IV): Ban Giám Hiệu / Hiệu trưởng kết luận chính thức
        boolean canBghReview = !isPrincipalTarget && evaluationService.canBghReview(user, eval);

        Nq52EvaluationForm form = evaluationService.populateForm(eval);

        model.addAttribute("pageTitle", "Phiếu đánh giá NQ52, NQ109 - Tháng " + eval.getEvaluationMonth() + "/" + eval.getEvaluationYear());
        model.addAttribute("eval", eval);
        model.addAttribute("form", form);
        model.addAttribute("isOwner", isOwner);
        model.addAttribute("canEdit", canEdit);
        model.addAttribute("canReview", canReview);
        model.addAttribute("canBghReview", canBghReview);
        model.addAttribute("isAdmin", isAdmin);
        model.addAttribute("isPrincipal", isPrincipal);
        model.addAttribute("isPrincipalTarget", isPrincipalTarget);
        model.addAttribute("isLeaderTemplate", evaluationService.isLeaderTemplate(eval));
        model.addAttribute("isManagementTarget", isManagementTarget);
        model.addAttribute("isDeptHeadTarget", isDeptHeadTarget);
        model.addAttribute("isDeptLeader", isDeptLeader);
        model.addAttribute("isReviewer", evaluationService.isReviewer(user));

        List<com.school.doceval.nq52.signature.dto.SignatureItemDto> signatures = signatureService.getSignaturesForDocument("EVALUATION", id);
        model.addAttribute("signatures", signatures);
        model.addAttribute("sigTeacher", getSigByRole(signatures, "TEACHER"));
        model.addAttribute("sigDeptLeader", getSigByRole(signatures, "DEPT_LEADER"));
        model.addAttribute("sigPrincipal", getSigByRole(signatures, "PRINCIPAL"));
        model.addAttribute("docType", "EVALUATION");
        model.addAttribute("docId", id);

        return "nq52/evaluation-form";
    }

    /**
     * Giáo viên lưu nháp, nộp phiếu hoặc xuất file Word
     */
    @PostMapping("/evaluations/{id}/save")
    public String saveTeacherEvaluation(@PathVariable("id") Long id,
                                        @ModelAttribute("form") Nq52EvaluationForm form,
                                        @AuthenticationPrincipal CurrentUser currentUser,
                                        HttpServletRequest request,
                                        RedirectAttributes redirectAttributes) {
        User user = getUser(currentUser);
        boolean isSubmit = "SUBMIT".equalsIgnoreCase(form.getAction());
        boolean isExport = "EXPORT".equalsIgnoreCase(form.getAction()) || "SAVE_AND_EXPORT".equalsIgnoreCase(form.getAction());

        try {
            Nq52Evaluation saved = evaluationService.saveTeacherEvaluation(id, form, user, isSubmit);
            if (isExport) {
                return "redirect:/nq52/evaluations/" + id + "/export";
            }
            if (isSubmit) {
                if (evaluationService.isPrincipalTarget(saved) || evaluationService.isPrincipal(user)) {
                    auditService.log("NQ52_EVAL_SUBMIT", "NQ52_EVALUATION", saved.getId(),
                            "Hiệu trưởng tự đánh giá và kết luận xếp loại (Mẫu 02) Tháng "
                                    + saved.getEvaluationMonth() + "/" + saved.getEvaluationYear()
                                    + " (Điểm tự chấm: " + saved.getSelfTotalScore() + ")", request);
                    redirectAttributes.addFlashAttribute("successMessage",
                            "Đã nộp và kết luận xếp loại phiếu đánh giá Tháng " + saved.getEvaluationMonth() + "/" + saved.getEvaluationYear() + " vào bảng tổng hợp toàn trường thành công!");
                } else {
                    auditService.log("NQ52_EVAL_SUBMIT", "NQ52_EVALUATION", saved.getId(),
                            "Nộp phiếu đánh giá (Mẫu 03) Tháng " + saved.getEvaluationMonth() + "/" + saved.getEvaluationYear()
                                    + " (Điểm tự chấm: " + saved.getSelfTotalScore() + ")", request);
                    String targetRecipient = user.isManagementPositionByPositionGroup()
                            ? "Người có thẩm quyền Quản lý"
                            : "Tổ trưởng";
                    redirectAttributes.addFlashAttribute("successMessage",
                            "Đã nộp phiếu đánh giá Tháng " + saved.getEvaluationMonth() + "/" + saved.getEvaluationYear() + " đến " + targetRecipient + " thành công!");
                }
            } else {
                auditService.log("NQ52_EVAL_SAVE_DRAFT", "NQ52_EVALUATION", saved.getId(),
                        "Lưu nháp phiếu đánh giá (Mẫu 03) Tháng " + saved.getEvaluationMonth() + "/" + saved.getEvaluationYear()
                                + " (Điểm tự chấm: " + saved.getSelfTotalScore() + ")", request);
                redirectAttributes.addFlashAttribute("successMessage", "Đã lưu bản nháp phiếu đánh giá thành công!");
            }
        } catch (IllegalStateException | AccessDeniedException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Có lỗi xảy ra khi lưu phiếu: " + e.getMessage());
        }

        return "redirect:/nq52/evaluations/" + id;
    }

    /**
     * Xuất file Word Mẫu 03 (.docx) và lưu lại vào database, đồng thời tải xuống máy
     */
    @GetMapping("/evaluations/{id}/export")
    public ResponseEntity<byte[]> exportAndDownload(@PathVariable("id") Long id,
                                                    @AuthenticationPrincipal CurrentUser currentUser,
                                                    HttpServletRequest request) {
        User user = getUser(currentUser);
        Nq52Evaluation eval = evaluationService.exportAndSaveDocx(id, user);
        auditService.log("NQ52_EVAL_EXPORT_DOCX", "NQ52_EVALUATION", id,
                "Xuất file Word (Mẫu 03) Tháng " + eval.getEvaluationMonth() + "/" + eval.getEvaluationYear()
                        + " — " + eval.getTeacherNameSnapshot(), request);
        byte[] data = eval.getExportedFileData();

        String filename = eval.getExportedFileName() != null ? eval.getExportedFileName() : "Phieu_Danh_Gia_NQ52.docx";
        String encodedFilename = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"; filename*=UTF-8''" + encodedFilename)
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .contentLength(data.length)
                .body(data);
    }

    /**
     * Tải file Word đã lưu trước đó trong cơ sở dữ liệu
     */
    @GetMapping("/evaluations/{id}/download")
    public ResponseEntity<byte[]> downloadSavedFile(@PathVariable("id") Long id,
                                                    @AuthenticationPrincipal CurrentUser currentUser) {
        User user = getUser(currentUser);
        Nq52Evaluation eval = evaluationService.getEvaluationForView(id, user);
        byte[] data = evaluationService.getExportedFileData(id, user);

        String filename = eval.getExportedFileName() != null ? eval.getExportedFileName() : "Phieu_Danh_Gia_NQ52.docx";
        String encodedFilename = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"; filename*=UTF-8''" + encodedFilename)
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .contentLength(data.length)
                .body(data);
    }

    /**
     * Tổ trưởng / Ban Giám Hiệu chấm điểm và duyệt phiếu
     */
    @PostMapping("/evaluations/{id}/review")
    public String reviewEvaluation(@PathVariable("id") Long id,
                                   @ModelAttribute("form") Nq52EvaluationForm form,
                                   @AuthenticationPrincipal CurrentUser currentUser,
                                   HttpServletRequest request,
                                   RedirectAttributes redirectAttributes) {
        User reviewer = getUser(currentUser);

        try {
            Nq52Evaluation reviewed = evaluationService.reviewEvaluation(id, form, reviewer);
            auditService.log("NQ52_EVAL_REVIEW", "NQ52_EVALUATION", reviewed.getId(),
                    "Thẩm định & chấm điểm phiếu Tháng " + reviewed.getEvaluationMonth() + "/" + reviewed.getEvaluationYear()
                            + " của " + reviewed.getTeacherNameSnapshot()
                            + " (Điểm: " + reviewed.getReviewerTotalScore() + " - " + reviewed.getReviewerClassification() + ")", request);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã hoàn tất đánh giá phiếu của giáo viên " + reviewed.getTeacherNameSnapshot() + " (Điểm: " + reviewed.getReviewerTotalScore() + " - " + reviewed.getReviewerClassification() + ")!");
        } catch (IllegalStateException | AccessDeniedException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/nq52/evaluations/" + id;
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Có lỗi xảy ra khi đánh giá phiếu: " + e.getMessage());
            return "redirect:/nq52/evaluations/" + id;
        }

        return "redirect:/nq52/reviews";
    }

    /**
     * Ban Giám Hiệu chấm điểm và hoàn tất đánh giá của Hội đồng thi đua, khen thưởng (Cấp 3)
     */
    @PostMapping("/evaluations/{id}/council-review")
    public String councilReviewEvaluation(@PathVariable("id") Long id,
                                          @ModelAttribute("form") Nq52EvaluationForm form,
                                          @AuthenticationPrincipal CurrentUser currentUser,
                                          HttpServletRequest request,
                                          RedirectAttributes redirectAttributes) {
        User bghAdmin = getUser(currentUser);

        try {
            Nq52Evaluation reviewed = evaluationService.councilReviewEvaluation(id, form, bghAdmin);
            auditService.log("NQ52_EVAL_COUNCIL_REVIEW", "NQ52_EVALUATION", reviewed.getId(),
                    "BGH kết luận xếp loại (Mục IV) phiếu Tháng " + reviewed.getEvaluationMonth() + "/" + reviewed.getEvaluationYear()
                            + " của " + reviewed.getTeacherNameSnapshot()
                            + " (Điểm: " + reviewed.getBghTotalScore() + " - " + reviewed.getBghClassification() + ")", request);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Ban Giám Hiệu đã hoàn tất đánh giá của Hội đồng thi đua, khen thưởng cho giáo viên " + reviewed.getTeacherNameSnapshot() + " (Điểm chính thức: " + reviewed.getBghTotalScore() + " - " + reviewed.getBghClassification() + ")!");
        } catch (IllegalStateException | AccessDeniedException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/nq52/evaluations/" + id;
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Có lỗi xảy ra khi Hội đồng đánh giá phiếu: " + e.getMessage());
            return "redirect:/nq52/evaluations/" + id;
        }

        return "redirect:/nq52/reviews";
    }

    /**
     * Danh sách phiếu cần duyệt dành cho Tổ trưởng chuyên môn & Ban Giám Hiệu
     * - BGH: Có toàn quyền xem và chuyển đổi giữa 3 Điểm trường / Phân hiệu (hoặc xem toàn trường).
     * - Tổ trưởng: Cố định phạm vi xét duyệt tại đúng Điểm trường / Phân hiệu và Tổ môn được phân công.
     */
    /**
     * Danh sách phiếu cần duyệt dành cho Tổ trưởng chuyên môn & Ban Giám Hiệu
     * - BGH: Có toàn quyền xem và chuyển đổi giữa 3 Điểm trường / Phân hiệu (hoặc xem toàn trường).
     * - Tổ trưởng: Cố định phạm vi xét duyệt tại đúng Điểm trường / Phân hiệu và Tổ môn được phân công.
     * - Mặc định hiển thị phiếu ở tháng hiện tại theo thời gian thực, có thanh lọc linh hoạt để xem các tháng khác.
     */
    @GetMapping("/reviews")
    public String reviewQueue(@AuthenticationPrincipal CurrentUser currentUser,
                              @RequestParam(name = "campusId", required = false) Long campusId,
                              @RequestParam(name = "deptId", required = false) Long deptId,
                              @RequestParam(name = "status", required = false) String statusStr,
                              @RequestParam(name = "month", required = false) Integer month,
                              @RequestParam(name = "year", required = false) Integer year,
                              @RequestParam(name = "allMonths", required = false) Boolean allMonths,
                              Model model) {
        User user = getUser(currentUser);
        if (!evaluationService.isReviewer(user)) {
            throw new AccessDeniedException("Bạn không có quyền truy cập khu vực duyệt phiếu của Tổ trưởng.");
        }

        boolean isAdmin = evaluationService.isAdmin(user);
        boolean isSysAdmin = evaluationService.isSystemAdmin(user);
        boolean isPrincipal = evaluationService.isPrincipal(user) || isSysAdmin;
        boolean canViewAllCampuses = isAdmin || isPrincipal;
        boolean canFilterCampus = isSysAdmin || evaluationService.isPrincipal(user);

        // Nếu không phải Hiệu trưởng hoặc Admin: Cố định theo Điểm trường / Phân hiệu của mình
        if (!canFilterCampus) {
            campusId = (user.getCampus() != null) ? user.getCampus().getId() : null;
        }
        // Nếu là Tổ trưởng / Tổ phó: Cố định theo Tổ chuyên môn của mình
        if (!canViewAllCampuses) {
            deptId = (user.getDepartment() != null) ? user.getDepartment().getId() : null;
        }

        // Xác định tháng và năm hiện tại theo thời gian thực
        LocalDate today = LocalDate.now();
        int currentRealTimeMonth = today.getMonthValue();
        int currentRealTimeYear = today.getYear();

        // Xử lý logic lọc tháng:
        // - Nếu allMonths = true hoặc month == 0: Xem tất cả các tháng
        // - Nếu không truyền month và year (truy cập ban đầu): Tự động hiển thị tháng hiện tại theo thời gian thực
        // - Nếu người dùng chọn tháng/năm cụ thể: lọc theo tháng/năm được chọn
        boolean isAllMonths = Boolean.TRUE.equals(allMonths) || (month != null && month == 0);
        Integer filterMonth;
        Integer filterYear;

        if (isAllMonths) {
            filterMonth = null;
            filterYear = (year != null && year > 0) ? year : null;
        } else if (month == null && year == null) {
            filterMonth = currentRealTimeMonth;
            filterYear = currentRealTimeYear;
        } else {
            filterMonth = month;
            filterYear = (year != null && year > 0) ? year : currentRealTimeYear;
        }

        // Mặc định ở site duyệt phiếu chỉ hiển thị danh sách CẦN DUYỆT:
        // - Ban Giám Hiệu duyệt cuối cùng: chỉ hiển thị các đánh giá cần duyệt khi Tổ trưởng đã duyệt (REVIEWED)
        // - Tổ trưởng: Cần duyệt là các phiếu giáo viên đã nộp (SUBMITTED)
        String defaultStatus = canViewAllCampuses ? "REVIEWED" : "SUBMITTED";
        String selectedStatus = (statusStr != null && !statusStr.isBlank()) ? statusStr.toUpperCase() : defaultStatus;

        // 1. Lấy toàn bộ hồ sơ trong kỳ lọc (loại bỏ DRAFT) rồi lọc theo tab trạng thái để hỗ trợ luồng duyệt thẳng của Hiệu trưởng
        List<Nq52Evaluation> periodDept = evaluationService.getDepartmentEvaluations(user, campusId, deptId, null, filterMonth, filterYear);
        List<Nq52Evaluation> nonDraftPeriod = periodDept.stream()
                .filter(e -> e.getStatus() != Nq52Status.DRAFT)
                .toList();

        List<Nq52Evaluation> evaluations;
        if (canViewAllCampuses && "REVIEWED".equals(selectedStatus)) {
            evaluations = nonDraftPeriod.stream()
                    .filter(e -> isPendingForHighLevel(e, isPrincipal))
                    .toList();
        } else if ("SUBMITTED".equals(selectedStatus)) {
            evaluations = nonDraftPeriod.stream()
                    .filter(e -> e.getStatus() == Nq52Status.SUBMITTED)
                    .toList();
        } else if ("REVIEWED".equals(selectedStatus)) {
            evaluations = nonDraftPeriod.stream()
                    .filter(e -> e.getStatus() == Nq52Status.REVIEWED)
                    .toList();
        } else if ("COUNCIL_REVIEWED".equals(selectedStatus)) {
            evaluations = canViewAllCampuses
                    ? nonDraftPeriod.stream().filter(e -> isCompletedForHighLevel(e, isPrincipal)).toList()
                    : nonDraftPeriod.stream().filter(e -> e.getStatus() == Nq52Status.COUNCIL_REVIEWED).toList();
        } else {
            evaluations = nonDraftPeriod;
        }

        List<Department> departments = departmentRepository.findAll();
        List<Campus> campuses = campusRepository.findAll();

        long councilReviewedCount = nonDraftPeriod.stream().filter(e -> isCompletedForHighLevel(e, isPrincipal)).count();
        long draftReviewCount = periodDept.stream().filter(e -> e.getStatus() == Nq52Status.DRAFT).count();

        long pendingReviewCount;
        long completedReviewCount;
        long totalSubmittedCount;

        if (canViewAllCampuses) {
            pendingReviewCount = nonDraftPeriod.stream().filter(e -> isPendingForHighLevel(e, isPrincipal)).count();
            completedReviewCount = councilReviewedCount;
            totalSubmittedCount = pendingReviewCount + completedReviewCount;
        } else {
            pendingReviewCount = periodDept.stream().filter(e -> e.getStatus() == Nq52Status.SUBMITTED).count();
            completedReviewCount = periodDept.stream().filter(e -> e.getStatus() == Nq52Status.REVIEWED || e.getStatus() == Nq52Status.COUNCIL_REVIEWED).count();
            totalSubmittedCount = pendingReviewCount + completedReviewCount;
        }

        // 2. Số liệu tổng thể toàn bộ các tháng (để phát hiện và thông báo nếu có hồ sơ tồn đọng ở tháng khác)
        long allTimePendingCount = 0;
        if (filterMonth != null) {
            List<Nq52Evaluation> allDeptAllTime = evaluationService.getDepartmentEvaluations(user, campusId, deptId, null, null, null);
            allTimePendingCount = canViewAllCampuses
                    ? allDeptAllTime.stream().filter(e -> isPendingForHighLevel(e, isPrincipal)).count()
                    : allDeptAllTime.stream().filter(e -> e.getStatus() == Nq52Status.SUBMITTED).count();
        }

        // Xác định Điểm trường / Phân hiệu đang xem
        Campus currentViewingCampus = null;
        if (campusId != null) {
            final Long cid = campusId;
            currentViewingCampus = campuses.stream().filter(c -> c.getId().equals(cid)).findFirst().orElse(null);
        } else if (!canViewAllCampuses && user.getCampus() != null) {
            currentViewingCampus = user.getCampus();
        }

        List<Integer> years = List.of(currentRealTimeYear + 1, currentRealTimeYear, currentRealTimeYear - 1, currentRealTimeYear - 2);

        // Tính tháng trước / tháng sau cho thanh điều hướng nhanh
        int targetNavYear = (filterYear != null) ? filterYear : currentRealTimeYear;
        int targetNavMonth = (filterMonth != null) ? filterMonth : currentRealTimeMonth;
        int prevNavMonth = (targetNavMonth == 1) ? 12 : targetNavMonth - 1;
        int prevNavYear = (targetNavMonth == 1) ? targetNavYear - 1 : targetNavYear;
        int nextNavMonth = (targetNavMonth == 12) ? 1 : targetNavMonth + 1;
        int nextNavYear = (targetNavMonth == 12) ? targetNavYear + 1 : targetNavYear;

        boolean isViewingCurrentMonth = (filterMonth != null && filterMonth == currentRealTimeMonth && filterYear != null && filterYear == currentRealTimeYear);

        model.addAttribute("pageTitle", canViewAllCampuses ? "Ban Giám Hiệu / Hiệu trưởng duyệt đánh giá NQ52, NQ109" : "Duyệt phiếu đánh giá NQ52, NQ109 cấp Tổ");
        model.addAttribute("evaluations", evaluations);
        model.addAttribute("departments", departments);
        model.addAttribute("campuses", campuses);
        model.addAttribute("selectedCampusId", campusId);
        model.addAttribute("selectedDeptId", deptId);
        model.addAttribute("currentViewingCampus", currentViewingCampus);
        model.addAttribute("selectedStatus", selectedStatus);

        model.addAttribute("selectedMonth", filterMonth);
        model.addAttribute("selectedYear", filterYear);
        model.addAttribute("isAllMonths", isAllMonths);
        model.addAttribute("isCurrentMonth", isViewingCurrentMonth);
        model.addAttribute("currentRealTimeMonth", currentRealTimeMonth);
        model.addAttribute("currentRealTimeYear", currentRealTimeYear);
        model.addAttribute("currentMonth", currentRealTimeMonth);
        model.addAttribute("currentYear", currentRealTimeYear);
        model.addAttribute("availableYears", years);

        model.addAttribute("prevNavMonth", prevNavMonth);
        model.addAttribute("prevNavYear", prevNavYear);
        model.addAttribute("nextNavMonth", nextNavMonth);
        model.addAttribute("nextNavYear", nextNavYear);

        model.addAttribute("isAdmin", isAdmin);
        model.addAttribute("isPrincipal", isPrincipal);
        model.addAttribute("canViewAllCampuses", canViewAllCampuses);
        model.addAttribute("canFilterCampus", canFilterCampus);
        model.addAttribute("userDept", user.getDepartment());
        model.addAttribute("userCampus", user.getCampus());
        model.addAttribute("totalCount", totalSubmittedCount);
        model.addAttribute("pendingCount", pendingReviewCount);
        model.addAttribute("completedCount", completedReviewCount);
        model.addAttribute("councilReviewedCount", councilReviewedCount);
        model.addAttribute("draftCount", draftReviewCount);
        model.addAttribute("allTimePendingCount", allTimePendingCount);

        return "nq52/review-list";
    }

    private boolean isPendingForHighLevel(Nq52Evaluation eval, boolean isPrincipal) {
        if (evaluationService.isDeptHeadTarget(eval)) {
            return isPrincipal ? eval.getStatus() == Nq52Status.REVIEWED : eval.getStatus() == Nq52Status.SUBMITTED;
        }
        if (eval.getStatus() == Nq52Status.REVIEWED) {
            return true;
        }
        return isPrincipal && evaluationService.isManagementTarget(eval) && eval.getStatus() == Nq52Status.SUBMITTED;
    }

    private boolean isCompletedForHighLevel(Nq52Evaluation eval, boolean isPrincipal) {
        if (eval.getStatus() == Nq52Status.COUNCIL_REVIEWED) {
            return true;
        }
        return !isPrincipal && evaluationService.isDeptHeadTarget(eval) && eval.getStatus() == Nq52Status.REVIEWED;
    }

    /**
     * Bản in chuẩn công văn Mẫu 03
     */
    @GetMapping("/evaluations/{id}/print")
    public String printEvaluation(@PathVariable("id") Long id,
                                  @AuthenticationPrincipal CurrentUser currentUser,
                                  Model model) {
        User user = getUser(currentUser);
        Nq52Evaluation eval = evaluationService.getEvaluationForView(id, user);
        Nq52EvaluationForm form = evaluationService.populateForm(eval);

        model.addAttribute("eval", eval);
        model.addAttribute("form", form);

        List<com.school.doceval.nq52.signature.dto.SignatureItemDto> signatures = signatureService.getSignaturesForDocument("EVALUATION", id);
        model.addAttribute("signatures", signatures);
        model.addAttribute("sigTeacher", getSigByRole(signatures, "TEACHER"));
        model.addAttribute("sigDeptLeader", getSigByRole(signatures, "DEPT_LEADER"));
        model.addAttribute("sigPrincipal", getSigByRole(signatures, "PRINCIPAL"));
        model.addAttribute("docType", "EVALUATION");
        model.addAttribute("docId", id);
        model.addAttribute("isContractLabor", eval.getUser() != null && eval.getUser().isContractLabor());
        model.addAttribute("isManagementTarget", eval.getUser() != null && eval.getUser().isManagementPositionByPositionGroup());
        model.addAttribute("isLeaderTemplate", evaluationService.isLeaderTemplate(eval));
        model.addAttribute("printRows", docxExportService.buildPrintTableRows(eval, form));

        return "nq52/evaluation-print";
    }

    /**
     * Màn hình tổng hợp kết quả đánh giá, xếp loại NQ52 dành riêng cho Ban Giám Hiệu
     */
    @GetMapping("/summary")
    public String evaluationSummary(@AuthenticationPrincipal CurrentUser currentUser,
                                    @RequestParam(name = "month", required = false) Integer month,
                                    @RequestParam(name = "year", required = false) Integer year,
                                    @RequestParam(name = "campusId", required = false) Long campusId,
                                    @RequestParam(name = "departmentId", required = false) Long departmentId,
                                    Model model) {
        User user = getUser(currentUser);
        if (!evaluationService.canViewSummary(user)) {
            throw new AccessDeniedException("Bạn không có quyền truy cập trang tổng hợp xếp loại NQ52.");
        }

        int targetMonth = (month != null && month >= 1 && month <= 12) ? month : LocalDate.now().getMonthValue();
        int targetYear = (year != null && year >= 2020) ? year : LocalDate.now().getYear();

        Nq52EvaluationSummaryDto summary = evaluationService.getSummaryReport(targetMonth, targetYear, campusId, departmentId, user);

        model.addAttribute("summary", summary);
        model.addAttribute("selectedMonth", targetMonth);
        model.addAttribute("selectedYear", targetYear);
        model.addAttribute("selectedCampusId", campusId);
        model.addAttribute("selectedDepartmentId", departmentId);
        model.addAttribute("departments", departmentRepository.findAll());
        model.addAttribute("campuses", campusRepository.findAll());
        model.addAttribute("isAdmin", true);
        model.addAttribute("pageTitle", "Tổng hợp xếp loại NQ52, NQ109");

        return "nq52/summary";
    }

    /**
     * Xuất file Excel tổng hợp đánh giá xếp loại theo đúng định dạng mẫu
     */
    @GetMapping("/summary/export-excel")
    public ResponseEntity<byte[]> exportSummaryExcel(@AuthenticationPrincipal CurrentUser currentUser,
                                                     @RequestParam(name = "month", required = false) Integer month,
                                                     @RequestParam(name = "year", required = false) Integer year,
                                                     @RequestParam(name = "campusId", required = false) Long campusId,
                                                     @RequestParam(name = "departmentId", required = false) Long departmentId,
                                                     HttpServletRequest request) {
        User user = getUser(currentUser);
        if (!evaluationService.canViewSummary(user)) {
            throw new AccessDeniedException("Bạn không có quyền xuất file tổng hợp xếp loại NQ52.");
        }

        int targetMonth = (month != null && month >= 1 && month <= 12) ? month : LocalDate.now().getMonthValue();
        int targetYear = (year != null && year >= 2020) ? year : LocalDate.now().getYear();

        Nq52EvaluationSummaryDto summary = evaluationService.getSummaryReport(targetMonth, targetYear, campusId, departmentId, user);
        byte[] excelBytes = excelExportService.generateEvaluationSummaryExcel(summary);
        auditService.log("NQ52_SUMMARY_EXPORT_EXCEL", "NQ52_SUMMARY", null,
                "Xuất file Excel Tổng hợp xếp loại NQ52 Tháng " + targetMonth + "/" + targetYear, request);

        StringBuilder filenameBuilder = new StringBuilder("Tong_hop_xep_loai_NQ52_Thang_")
                .append(targetMonth).append("_").append(targetYear);
        if (summary.getDepartmentName() != null && !summary.getDepartmentName().isBlank()) {
            filenameBuilder.append("_").append(evaluationService.removeAccents(summary.getDepartmentName()).replaceAll("[^a-zA-Z0-9_]", "_"));
        }
        if (summary.getCampusName() != null && !summary.getCampusName().isBlank()) {
            filenameBuilder.append("_").append(evaluationService.removeAccents(summary.getCampusName()).replaceAll("[^a-zA-Z0-9_]", "_"));
        }
        filenameBuilder.append(".xlsx");
        String filename = filenameBuilder.toString();
        String encodedFilename = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"; filename*=UTF-8''" + encodedFilename)
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(excelBytes);
    }

    /**
     * Xuất Excel Mẫu 2: Tổng hợp điểm chấm tiêu chí làm cơ sở xếp loại hàng tháng
     */
    @GetMapping("/summary/export-score-basis-excel")
    public ResponseEntity<byte[]> exportScoreBasisSummaryExcel(@AuthenticationPrincipal CurrentUser currentUser,
                                                               @RequestParam(name = "month", required = false) Integer month,
                                                               @RequestParam(name = "year", required = false) Integer year,
                                                               @RequestParam(name = "campusId", required = false) Long campusId,
                                                               @RequestParam(name = "departmentId", required = false) Long departmentId,
                                                               HttpServletRequest request) {
        User user = getUser(currentUser);
        if (!evaluationService.canViewSummary(user)) {
            throw new AccessDeniedException("Bạn không có quyền xuất file tổng hợp.");
        }
        int targetMonth = (month != null && month >= 1 && month <= 12) ? month : LocalDate.now().getMonthValue();
        int targetYear = (year != null && year >= 2020) ? year : LocalDate.now().getYear();
        Nq52EvaluationSummaryDto summary = evaluationService.getSummaryReport(targetMonth, targetYear, campusId, departmentId, user);
        byte[] excelBytes = excelExportService.generateScoreBasisSummaryExcel(summary);
        auditService.log("NQ52_SUMMARY_EXPORT_SCORE_BASIS", "NQ52_SUMMARY", null,
                "Xuất Excel Tổng hợp điểm chấm tiêu chí Tháng " + targetMonth + "/" + targetYear, request);
        String filename = "Tong_hop_diem_cham_tieu_chi_Thang_" + targetMonth + "_" + targetYear + ".xlsx";
        String encodedFilename = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"; filename*=UTF-8''" + encodedFilename)
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(excelBytes);
    }

    /**
     * Xuất Excel Mẫu 3: Tổng hợp kết quả đánh giá và đề xuất xếp loại tháng/năm
     */
    @GetMapping("/summary/export-proposal-excel")
    public ResponseEntity<byte[]> exportProposalSummaryExcel(@AuthenticationPrincipal CurrentUser currentUser,
                                                             @RequestParam(name = "month", required = false) Integer month,
                                                             @RequestParam(name = "year", required = false) Integer year,
                                                             @RequestParam(name = "campusId", required = false) Long campusId,
                                                             @RequestParam(name = "departmentId", required = false) Long departmentId,
                                                             HttpServletRequest request) {
        User user = getUser(currentUser);
        if (!evaluationService.canViewSummary(user)) {
            throw new AccessDeniedException("Bạn không có quyền xuất file tổng hợp.");
        }
        int targetMonth = (month != null && month >= 1 && month <= 12) ? month : LocalDate.now().getMonthValue();
        int targetYear = (year != null && year >= 2020) ? year : LocalDate.now().getYear();
        Nq52EvaluationSummaryDto summary = evaluationService.getSummaryReport(targetMonth, targetYear, campusId, departmentId, user);
        byte[] excelBytes = excelExportService.generateProposalSummaryExcel(summary);
        auditService.log("NQ52_SUMMARY_EXPORT_PROPOSAL_EXCEL", "NQ52_SUMMARY", null,
                "Xuất Excel Tổng hợp đề xuất xếp loại Tháng " + targetMonth + "/" + targetYear, request);
        String filename = "Tong_hop_de_xuat_xep_loai_Thang_" + targetMonth + "_" + targetYear + ".xlsx";
        String encodedFilename = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"; filename*=UTF-8''" + encodedFilename)
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(excelBytes);
    }

    /**
     * Xuất Word Mẫu 3: Tổng hợp kết quả đánh giá và đề xuất xếp loại tháng/năm
     */
    @GetMapping("/summary/export-proposal-docx")
    public ResponseEntity<byte[]> exportProposalSummaryDocx(@AuthenticationPrincipal CurrentUser currentUser,
                                                            @RequestParam(name = "month", required = false) Integer month,
                                                            @RequestParam(name = "year", required = false) Integer year,
                                                            @RequestParam(name = "campusId", required = false) Long campusId,
                                                            @RequestParam(name = "departmentId", required = false) Long departmentId,
                                                            HttpServletRequest request) {
        User user = getUser(currentUser);
        if (!evaluationService.canViewSummary(user)) {
            throw new AccessDeniedException("Bạn không có quyền xuất file tổng hợp.");
        }
        int targetMonth = (month != null && month >= 1 && month <= 12) ? month : LocalDate.now().getMonthValue();
        int targetYear = (year != null && year >= 2020) ? year : LocalDate.now().getYear();
        Nq52EvaluationSummaryDto summary = evaluationService.getSummaryReport(targetMonth, targetYear, campusId, departmentId, user);
        byte[] docxBytes = docxExportService.generateProposalSummaryDocx(summary);
        auditService.log("NQ52_SUMMARY_EXPORT_PROPOSAL_DOCX", "NQ52_SUMMARY", null,
                "Xuất Word Tổng hợp đề xuất xếp loại Tháng " + targetMonth + "/" + targetYear, request);
        String filename = "Tong_hop_de_xuat_xep_loai_Thang_" + targetMonth + "_" + targetYear + ".docx";
        String encodedFilename = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"; filename*=UTF-8''" + encodedFilename)
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .body(docxBytes);
    }

    /**
     * Xem bản in A4 tổng hợp đánh giá xếp loại NQ52
     */
    @GetMapping("/summary/print")
    public String printSummary(@AuthenticationPrincipal CurrentUser currentUser,
                               @RequestParam(name = "month", required = false) Integer month,
                               @RequestParam(name = "year", required = false) Integer year,
                               @RequestParam(name = "campusId", required = false) Long campusId,
                               @RequestParam(name = "departmentId", required = false) Long departmentId,
                               Model model) {
        User user = getUser(currentUser);
        if (!evaluationService.canViewSummary(user)) {
            throw new AccessDeniedException("Bạn không có quyền in bảng tổng hợp xếp loại NQ52.");
        }

        int targetMonth = (month != null && month >= 1 && month <= 12) ? month : LocalDate.now().getMonthValue();
        int targetYear = (year != null && year >= 2020) ? year : LocalDate.now().getYear();

        Nq52EvaluationSummaryDto summary = evaluationService.getSummaryReport(targetMonth, targetYear, campusId, departmentId, user);
        model.addAttribute("summary", summary);
        model.addAttribute("pageTitle", "In Tổng hợp xếp loại NQ52, NQ109");

        return "nq52/summary-print";
    }

    private com.school.doceval.nq52.signature.dto.SignatureItemDto getSigByRole(
            List<com.school.doceval.nq52.signature.dto.SignatureItemDto> list, String role) {
        if (list == null) return null;
        return list.stream()
                .filter(s -> role.equalsIgnoreCase(s.getSigningRole()) && s.isValid())
                .reduce((first, second) -> second)
                .orElse(null);
    }

    private User getUser(CurrentUser currentUser) {
        if (currentUser == null) {
            throw new AccessDeniedException("Vui lòng đăng nhập để tiếp tục.");
        }
        return userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new AccessDeniedException("Không tìm thấy thông tin tài khoản."));
    }
}

