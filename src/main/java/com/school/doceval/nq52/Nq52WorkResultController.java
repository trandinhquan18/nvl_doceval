package com.school.doceval.nq52;

import com.school.doceval.audit.AuditService;
import com.school.doceval.campus.CampusRepository;
import jakarta.servlet.http.HttpServletRequest;
import com.school.doceval.department.DepartmentRepository;
import com.school.doceval.nq52.dto.Nq52WorkResultForm;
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
@RequestMapping("/nq52/work-results")
public class Nq52WorkResultController {

    private final Nq52WorkResultService workResultService;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final CampusRepository campusRepository;
    private final com.school.doceval.nq52.signature.Nq52SignatureService signatureService;
    private final AuditService auditService;

    public Nq52WorkResultController(Nq52WorkResultService workResultService,
                                    UserRepository userRepository,
                                    DepartmentRepository departmentRepository,
                                    CampusRepository campusRepository,
                                    com.school.doceval.nq52.signature.Nq52SignatureService signatureService,
                                    AuditService auditService) {
        this.workResultService = workResultService;
        this.userRepository = userRepository;
        this.departmentRepository = departmentRepository;
        this.campusRepository = campusRepository;
        this.signatureService = signatureService;
        this.auditService = auditService;
    }

    /**
     * Danh sách bảng tự đánh giá kết quả:
     * - Giáo viên: Bảng tự đánh giá của cá nhân.
     * - Tổ trưởng & Ban Giám Hiệu: Hỗ trợ duyệt bảng kết quả của giáo viên trong tổ/trường,
     *   chọn Điểm trường / Phân hiệu, và chuyển đổi linh hoạt sang bảng cá nhân.
     */
    @GetMapping("")
    public String workResultsList(@AuthenticationPrincipal CurrentUser currentUser,
                                  @RequestParam(name = "tab", required = false) String tab,
                                  @RequestParam(name = "campusId", required = false) Long campusId,
                                  @RequestParam(name = "deptId", required = false) Long deptId,
                                  @RequestParam(name = "status", required = false) String statusStr,
                                  @RequestParam(name = "month", required = false) Integer month,
                                  @RequestParam(name = "year", required = false) Integer year,
                                  Model model) {
        User user = getUser(currentUser);
        boolean isReviewer = workResultService.isReviewer(user);
        boolean isAdmin = workResultService.isAdmin(user);
        boolean isSysAdmin = workResultService.isSystemAdmin(user);
        boolean isPrincipal = workResultService.isPrincipal(user) || isSysAdmin;
        boolean canViewAllCampuses = isAdmin || isPrincipal;
        boolean canFilterCampus = isSysAdmin || workResultService.isPrincipal(user);

        String activeTab = tab;
        if (activeTab == null || activeTab.isBlank()) {
            activeTab = isReviewer ? "review" : "my";
        } else if (!isReviewer) {
            activeTab = "my";
        }

        int currentMonth = LocalDate.now().getMonthValue();
        int currentYear = LocalDate.now().getYear();
        List<Integer> years = List.of(currentYear + 1, currentYear, currentYear - 1, currentYear - 2);

        var campuses = campusRepository.findAll();
        var departments = departmentRepository.findAll();

        // Nếu không phải Hiệu trưởng hoặc Admin: cố định Điểm trường / Phân hiệu theo tài khoản
        if (isReviewer && !canFilterCampus) {
            campusId = (user.getCampus() != null) ? user.getCampus().getId() : null;
        }
        // Nếu là Tổ trưởng / Tổ phó: cố định Tổ chuyên môn theo tài khoản
        if (isReviewer && !canViewAllCampuses) {
            deptId = (user.getDepartment() != null) ? user.getDepartment().getId() : null;
        }

        // Điểm trường / Phân hiệu đang xem
        com.school.doceval.campus.Campus currentViewingCampus = null;
        if (campusId != null) {
            final Long cid = campusId;
            currentViewingCampus = campuses.stream().filter(c -> c.getId().equals(cid)).findFirst().orElse(null);
        } else if (!isAdmin && user.getCampus() != null) {
            currentViewingCampus = user.getCampus();
        }

        // 1. Danh sách bảng tự đánh giá cá nhân
        List<Nq52WorkResult> myWorkResults = workResultService.getMyWorkResults(user.getId(), month, year);
        long myTotalCount = myWorkResults.size();
        long myDraftCount = myWorkResults.stream().filter(w -> w.getStatus() == Nq52Status.DRAFT).count();
        long mySubmittedCount = myWorkResults.stream().filter(w -> w.getStatus() == Nq52Status.SUBMITTED).count();
        long myReviewedCount = myWorkResults.stream().filter(w -> w.getStatus() == Nq52Status.REVIEWED || w.getStatus() == Nq52Status.COUNCIL_REVIEWED).count();

        // 2. Danh sách bảng kết quả cần duyệt (cho Reviewer)
        List<Nq52WorkResult> reviewWorkResults = List.of();
        long pendingReviewCount = 0;
        long completedReviewCount = 0;
        long totalReviewCount = 0;
        String defaultStatus = isAdmin ? "REVIEWED" : "SUBMITTED";
        String selectedStatus = (statusStr != null && !statusStr.isBlank()) ? statusStr.toUpperCase() : defaultStatus;

        if (isReviewer) {
            List<Nq52WorkResult> allDept = workResultService.getDepartmentWorkResults(user, campusId, deptId, null, month, year)
                    .stream().filter(r -> r.getStatus() != Nq52Status.DRAFT).toList();
            if (canViewAllCampuses) {
                pendingReviewCount = allDept.stream().filter(r -> isPendingForHighLevel(r, isPrincipal)).count();
                completedReviewCount = allDept.stream().filter(r -> isCompletedForHighLevel(r, isPrincipal)).count();
                totalReviewCount = pendingReviewCount + completedReviewCount;
            } else {
                pendingReviewCount = allDept.stream().filter(r -> r.getStatus() == Nq52Status.SUBMITTED).count();
                completedReviewCount = allDept.stream().filter(r -> r.getStatus() == Nq52Status.REVIEWED || r.getStatus() == Nq52Status.COUNCIL_REVIEWED).count();
                totalReviewCount = pendingReviewCount + completedReviewCount;
            }

            if (canViewAllCampuses && "REVIEWED".equals(selectedStatus)) {
                reviewWorkResults = allDept.stream().filter(r -> isPendingForHighLevel(r, isPrincipal)).toList();
            } else if ("SUBMITTED".equals(selectedStatus)) {
                reviewWorkResults = allDept.stream().filter(r -> r.getStatus() == Nq52Status.SUBMITTED).toList();
            } else if ("REVIEWED".equals(selectedStatus)) {
                reviewWorkResults = allDept.stream().filter(r -> r.getStatus() == Nq52Status.REVIEWED).toList();
            } else if ("COUNCIL_REVIEWED".equals(selectedStatus)) {
                reviewWorkResults = canViewAllCampuses
                        ? allDept.stream().filter(r -> isCompletedForHighLevel(r, isPrincipal)).toList()
                        : allDept.stream().filter(r -> r.getStatus() == Nq52Status.COUNCIL_REVIEWED).toList();
            } else {
                reviewWorkResults = allDept;
            }
        }

        model.addAttribute("pageTitle", "Tự đánh giá kết quả thực hiện nhiệm vụ (Mẫu 01TKNV)");
        model.addAttribute("activeTab", activeTab);
        model.addAttribute("isReviewer", isReviewer);
        model.addAttribute("isAdmin", isAdmin);
        model.addAttribute("isPrincipal", isPrincipal);
        model.addAttribute("canFilterCampus", canFilterCampus);
        model.addAttribute("canViewAllCampuses", canViewAllCampuses);
        model.addAttribute("user", user);
        model.addAttribute("userCampus", user.getCampus());
        model.addAttribute("userDept", user.getDepartment());
        model.addAttribute("campuses", campuses);
        model.addAttribute("departments", departments);
        model.addAttribute("selectedCampusId", campusId);
        model.addAttribute("selectedDeptId", deptId);
        model.addAttribute("currentViewingCampus", currentViewingCampus);
        model.addAttribute("selectedStatus", selectedStatus);
        model.addAttribute("selectedMonth", month);
        model.addAttribute("selectedYear", year);
        model.addAttribute("currentMonth", currentMonth);
        model.addAttribute("currentYear", currentYear);
        model.addAttribute("availableYears", years);

        // Thuộc tính tab Cá nhân
        model.addAttribute("workResults", myWorkResults);
        model.addAttribute("totalCount", myTotalCount);
        model.addAttribute("draftCount", myDraftCount);
        model.addAttribute("submittedCount", mySubmittedCount);
        model.addAttribute("reviewedCount", myReviewedCount);

        // Thuộc tính tab Duyệt cấp Tổ / Trường
        model.addAttribute("reviewWorkResults", reviewWorkResults);
        model.addAttribute("pendingCount", pendingReviewCount);
        model.addAttribute("completedCount", completedReviewCount);
        model.addAttribute("totalReviewCount", totalReviewCount);

        return "nq52/work-result-list";
    }

    /**
     * Tạo mới hoặc mở bảng tự đánh giá kết quả theo tháng/năm
     */
    @GetMapping("/create")
    public String createOrOpen(@RequestParam(name = "month", required = false) Integer month,
                               @RequestParam(name = "year", required = false) Integer year,
                               @RequestParam(name = "fresh", required = false, defaultValue = "false") Boolean fresh,
                               @AuthenticationPrincipal CurrentUser currentUser) {
        User user = getUser(currentUser);
        int m = (month != null && month >= 1 && month <= 12) ? month : LocalDate.now().getMonthValue();
        int y = (year != null && year >= 2020) ? year : LocalDate.now().getYear();

        Nq52WorkResult wr = workResultService.getOrCreateWorkResult(user, m, y, Boolean.TRUE.equals(fresh));
        return "redirect:/nq52/work-results/" + wr.getId();
    }

    /**
     * Xem / Soạn thảo bảng tự đánh giá kết quả
     */
    @GetMapping("/{id}")
    public String viewOrEdit(@PathVariable("id") Long id,
                             @AuthenticationPrincipal CurrentUser currentUser,
                             HttpServletRequest request,
                             Model model) {
        User user = getUser(currentUser);
        Nq52WorkResult wr = workResultService.getWorkResultForView(id, user);
        auditService.log("NQ52_WR_ENTER", "NQ52_WORK_RESULT", id,
                "Vào bảng tự đánh giá kết quả (Mẫu 01TKNV) Tháng " + wr.getEvaluationMonth() + "/" + wr.getEvaluationYear()
                        + " — " + wr.getTeacherNameSnapshot(), request);

        boolean isOwner = wr.getUser() != null && wr.getUser().getId().equals(user.getId());
        model.addAttribute("isContractLabor", wr.getUser() != null && wr.getUser().isContractLabor());
        boolean isAdmin = workResultService.isAdmin(user);
        boolean isDeptLeader = workResultService.isDeptLeaderOf(user, wr);
        boolean isManagementTarget = workResultService.isManagementTarget(wr);

        boolean isDeptHeadTarget = workResultService.isDeptHeadTarget(wr);
        boolean isPrincipal = workResultService.isPrincipal(user);
        boolean isPrincipalTarget = workResultService.isPrincipalTarget(wr);
        boolean canEdit = isOwner && wr.getStatus() == Nq52Status.DRAFT;
        boolean canDeptReview = !isPrincipalTarget && (isDeptHeadTarget
                ? workResultService.canDeptReview(user, wr)
                : (!isAdmin && workResultService.canDeptReview(user, wr)));
        boolean canBghReview = !isPrincipalTarget && isAdmin && workResultService.canBghReview(user, wr);
        boolean canReview = canDeptReview || canBghReview;
        boolean isWaitingDeptReview = !isPrincipalTarget && (isDeptHeadTarget
                ? (isPrincipal && wr.getStatus() == Nq52Status.SUBMITTED)
                : (isAdmin && !isManagementTarget && wr.getStatus() == Nq52Status.SUBMITTED));

        Nq52WorkResultForm form = workResultService.populateForm(wr);

        model.addAttribute("pageTitle", "Bảng tự đánh giá kết quả (Mẫu 01TKNV) - Tháng " + wr.getEvaluationMonth() + "/" + wr.getEvaluationYear());
        model.addAttribute("wr", wr);
        model.addAttribute("form", form);
        model.addAttribute("isOwner", isOwner);
        model.addAttribute("canEdit", canEdit);
        model.addAttribute("canReview", canReview);
        model.addAttribute("canDeptReview", canDeptReview);
        model.addAttribute("canBghReview", canBghReview);
        model.addAttribute("isWaitingDeptReview", isWaitingDeptReview);
        model.addAttribute("isManagementTarget", isManagementTarget);
        model.addAttribute("isPrincipalTarget", isPrincipalTarget);
        model.addAttribute("isDeptHeadTarget", isDeptHeadTarget);
        model.addAttribute("isDeptLeader", isDeptLeader);
        model.addAttribute("isReviewer", workResultService.isReviewer(user));
        model.addAttribute("isAdmin", isAdmin);
        model.addAttribute("user", user);

        List<com.school.doceval.nq52.signature.dto.SignatureItemDto> signatures = signatureService.getSignaturesForDocument("WORK_RESULT", id);
        model.addAttribute("signatures", signatures);
        model.addAttribute("sigTeacher", getSigByRole(signatures, "TEACHER"));
        model.addAttribute("sigDeptLeader", getSigByRole(signatures, "DEPT_LEADER"));
        model.addAttribute("sigPrincipal", getSigByRole(signatures, "PRINCIPAL"));
        model.addAttribute("docType", "WORK_RESULT");
        model.addAttribute("docId", id);

        return "nq52/work-result-form";
    }

    /**
     * Lưu bản nháp hoặc nộp bảng tự đánh giá kết quả
     */
    @PostMapping("/{id}/save")
    public String saveWorkResult(@PathVariable("id") Long id,
                                 @ModelAttribute("form") Nq52WorkResultForm form,
                                 @AuthenticationPrincipal CurrentUser currentUser,
                                 HttpServletRequest request,
                                 RedirectAttributes redirectAttributes) {
        User user = getUser(currentUser);
        boolean isSubmit = "SUBMIT".equalsIgnoreCase(form.getAction());
        boolean isExport = "EXPORT".equalsIgnoreCase(form.getAction()) || "SAVE_AND_EXPORT".equalsIgnoreCase(form.getAction());

        try {
            Nq52WorkResult saved = workResultService.saveWorkResult(id, form, user, isSubmit);
            if (isExport) {
                return "redirect:/nq52/work-results/" + id + "/export";
            }
            if (isSubmit) {
                if (workResultService.isPrincipalTarget(saved) || workResultService.isPrincipal(user)) {
                    auditService.log("NQ52_WR_SUBMIT", "NQ52_WORK_RESULT", saved.getId(),
                            "Hiệu trưởng tự đánh giá và kết luận bảng kết quả (Mẫu 01TKNV) Tháng "
                                    + saved.getEvaluationMonth() + "/" + saved.getEvaluationYear(), request);
                    redirectAttributes.addFlashAttribute("successMessage",
                            "Đã nộp và kết luận Bảng tự đánh giá kết quả Tháng " + saved.getEvaluationMonth() + "/" + saved.getEvaluationYear() + " vào bảng tổng hợp thành công!");
                } else {
                    auditService.log("NQ52_WR_SUBMIT", "NQ52_WORK_RESULT", saved.getId(),
                            "Nộp bảng tự đánh giá kết quả (Mẫu 01TKNV) Tháng " + saved.getEvaluationMonth() + "/" + saved.getEvaluationYear(), request);
                    String targetRecipient = user.isManagementPositionByPositionGroup()
                            ? "Người có thẩm quyền Quản lý"
                            : "Tổ trưởng";
                    redirectAttributes.addFlashAttribute("successMessage",
                            "Đã nộp Bảng tự đánh giá kết quả Tháng " + saved.getEvaluationMonth() + "/" + saved.getEvaluationYear() + " đến " + targetRecipient + " thành công!");
                }
            } else {
                auditService.log("NQ52_WR_SAVE_DRAFT", "NQ52_WORK_RESULT", saved.getId(),
                        "Lưu nháp bảng tự đánh giá kết quả (Mẫu 01TKNV) Tháng " + saved.getEvaluationMonth() + "/" + saved.getEvaluationYear(), request);
                redirectAttributes.addFlashAttribute("successMessage",
                        "Đã lưu bản nháp Bảng tự đánh giá kết quả thành công!");
            }
        } catch (IllegalStateException | AccessDeniedException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Có lỗi xảy ra khi lưu: " + e.getMessage());
        }

        return "redirect:/nq52/work-results/" + id;
    }

    /**
     * Tổ trưởng chuyên môn / Ban Giám Hiệu xét duyệt & ký xác nhận bảng kết quả
     */
    @PostMapping("/{id}/review")
    public String reviewWorkResult(@PathVariable("id") Long id,
                                   @RequestParam(name = "action", required = false, defaultValue = "APPROVE") String action,
                                   @RequestParam(name = "reviewerNotes", required = false) String reviewerNotes,
                                   @RequestParam(name = "bghNotes", required = false) String bghNotes,
                                   @AuthenticationPrincipal CurrentUser currentUser,
                                   HttpServletRequest request,
                                   RedirectAttributes redirectAttributes) {
        User user = getUser(currentUser);
        boolean isAdmin = workResultService.isAdmin(user);
        String notes = isAdmin ? (bghNotes != null && !bghNotes.isBlank() ? bghNotes : reviewerNotes) : reviewerNotes;
        try {
            if ("REJECT".equalsIgnoreCase(action)) {
                workResultService.rejectWorkResult(id, notes, user);
                signatureService.revokeSignatures("WORK_RESULT", id, notes, user);
                auditService.log("NQ52_WR_REJECT", "NQ52_WORK_RESULT", id,
                        "Trả lại bảng tự đánh giá kết quả (Mẫu 01TKNV) ID " + id
                                + (notes != null && !notes.isBlank() ? " — Lý do: " + notes : ""), request);
                redirectAttributes.addFlashAttribute("successMessage",
                        "Đã trả lại bảng tự đánh giá để giáo viên bổ sung, chỉnh sửa.");
            } else {
                Nq52WorkResult reviewed = workResultService.reviewWorkResult(id, notes, user);
                auditService.log(isAdmin ? "NQ52_WR_BGH_APPROVE" : "NQ52_WR_DEPT_APPROVE",
                        "NQ52_WORK_RESULT", reviewed.getId(),
                        (isAdmin ? "BGH duyệt chính thức " : "Tổ trưởng thẩm định ")
                                + "bảng tự đánh giá kết quả Tháng " + reviewed.getEvaluationMonth() + "/" + reviewed.getEvaluationYear()
                                + " của " + reviewed.getTeacherNameSnapshot(), request);
                if (isAdmin) {
                    redirectAttributes.addFlashAttribute("successMessage",
                            "Ban Giám Hiệu đã hoàn tất xét duyệt và ký chính thức Bảng tự đánh giá kết quả Tháng "
                                    + reviewed.getEvaluationMonth() + "/" + reviewed.getEvaluationYear() + " thành công!");
                } else {
                    redirectAttributes.addFlashAttribute("successMessage",
                            "Tổ trưởng đã thẩm định và ký xác nhận Bảng tự đánh giá kết quả Tháng "
                                    + reviewed.getEvaluationMonth() + "/" + reviewed.getEvaluationYear() + " thành công!");
                }
            }
        } catch (IllegalStateException | AccessDeniedException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Có lỗi xảy ra: " + e.getMessage());
        }
        return "redirect:/nq52/work-results/" + id;
    }

    /**
     * Xuất file Excel Mẫu 01TKNV (.xlsx) và lưu trữ vào database & disk
     */
    @GetMapping("/{id}/export")
    public ResponseEntity<byte[]> exportAndDownload(@PathVariable("id") Long id,
                                                    @AuthenticationPrincipal CurrentUser currentUser,
                                                    HttpServletRequest request) {
        User user = getUser(currentUser);
        Nq52WorkResult wr = workResultService.exportAndSaveExcel(id, user);
        auditService.log("NQ52_WR_EXPORT_EXCEL", "NQ52_WORK_RESULT", id,
                "Xuất file Excel (Mẫu 01TKNV) Tháng " + wr.getEvaluationMonth() + "/" + wr.getEvaluationYear()
                        + " — " + wr.getTeacherNameSnapshot(), request);
        byte[] data = wr.getExportedFileData();

        String filename = wr.getExportedFileName() != null ? wr.getExportedFileName() : "Bang_Tu_Danh_Gia_Ket_Qua_01TKNV.xlsx";
        String encodedFilename = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"; filename*=UTF-8''" + encodedFilename)
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .contentLength(data.length)
                .body(data);
    }

    /**
     * Tải file Excel đã lưu trữ trước đó trong CSDL
     */
    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> downloadSavedFile(@PathVariable("id") Long id,
                                                    @AuthenticationPrincipal CurrentUser currentUser) {
        User user = getUser(currentUser);
        Nq52WorkResult wr = workResultService.getWorkResultForView(id, user);
        byte[] data = workResultService.getExportedFileData(id, user);

        String filename = wr.getExportedFileName() != null ? wr.getExportedFileName() : "Bang_Tu_Danh_Gia_Ket_Qua_01TKNV.xlsx";
        String encodedFilename = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"; filename*=UTF-8''" + encodedFilename)
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .contentLength(data.length)
                .body(data);
    }

    /**
     * Bản in chuẩn công văn Mẫu 01TKNV (khổ ngang landscape)
     */
    @GetMapping("/{id}/print")
    public String printWorkResult(@PathVariable("id") Long id,
                                  @AuthenticationPrincipal CurrentUser currentUser,
                                  Model model) {
        User user = getUser(currentUser);
        Nq52WorkResult wr = workResultService.getWorkResultForView(id, user);
        Nq52WorkResultForm form = workResultService.populateForm(wr);

        model.addAttribute("pageTitle", "In Mẫu 01TKNV - Bảng thống kê, tự đánh giá kết quả");
        model.addAttribute("wr", wr);
        model.addAttribute("form", form);

        List<com.school.doceval.nq52.signature.dto.SignatureItemDto> signatures = signatureService.getSignaturesForDocument("WORK_RESULT", id);
        model.addAttribute("signatures", signatures);
        model.addAttribute("sigTeacher", getSigByRole(signatures, "TEACHER"));
        model.addAttribute("sigDeptLeader", getSigByRole(signatures, "DEPT_LEADER"));
        model.addAttribute("sigPrincipal", getSigByRole(signatures, "PRINCIPAL"));
        model.addAttribute("docType", "WORK_RESULT");
        model.addAttribute("docId", id);
        model.addAttribute("isContractLabor", wr.getUser() != null && wr.getUser().isContractLabor());

        return "nq52/work-result-print";
    }

    private com.school.doceval.nq52.signature.dto.SignatureItemDto getSigByRole(
            List<com.school.doceval.nq52.signature.dto.SignatureItemDto> list, String role) {
        if (list == null) return null;
        return list.stream()
                .filter(s -> role.equalsIgnoreCase(s.getSigningRole()) && s.isValid())
                .reduce((first, second) -> second)
                .orElse(null);
    }

    private boolean isPendingForHighLevel(Nq52WorkResult wr, boolean isPrincipal) {
        if (workResultService.isDeptHeadTarget(wr)) {
            return isPrincipal ? wr.getStatus() == Nq52Status.REVIEWED : wr.getStatus() == Nq52Status.SUBMITTED;
        }
        if (wr.getStatus() == Nq52Status.REVIEWED) {
            return true;
        }
        return isPrincipal
                && wr.getStatus() == Nq52Status.SUBMITTED
                && workResultService.isManagementTarget(wr);
    }

    private boolean isCompletedForHighLevel(Nq52WorkResult wr, boolean isPrincipal) {
        if (wr.getStatus() == Nq52Status.COUNCIL_REVIEWED) {
            return true;
        }
        return !isPrincipal && workResultService.isDeptHeadTarget(wr) && wr.getStatus() == Nq52Status.REVIEWED;
    }

    private User getUser(CurrentUser currentUser) {
        if (currentUser == null) {
            throw new AccessDeniedException("Yêu cầu đăng nhập.");
        }
        return userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new AccessDeniedException("Không tìm thấy người dùng."));
    }
}

