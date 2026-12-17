package com.school.doceval.nq52;

import com.school.doceval.audit.AuditService;
import com.school.doceval.campus.CampusRepository;
import com.school.doceval.department.DepartmentRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

@Controller
@RequestMapping("/admin/nq52-tracking")
@PreAuthorize("hasAuthority('NQ52_TRACKING')")
public class AdminNq52TrackingController {

    private final Nq52TrackingService trackingService;
    private final CampusRepository campusRepository;
    private final DepartmentRepository departmentRepository;
    private final AuditService auditService;

    public AdminNq52TrackingController(Nq52TrackingService trackingService,
                                       CampusRepository campusRepository,
                                       DepartmentRepository departmentRepository,
                                       AuditService auditService) {
        this.trackingService = trackingService;
        this.campusRepository = campusRepository;
        this.departmentRepository = departmentRepository;
        this.auditService = auditService;
    }

    @GetMapping
    public String trackingPage(@RequestParam(required = false, defaultValue = "EVALUATION") String docType,
                               @RequestParam(required = false) Integer month,
                               @RequestParam(required = false) Integer year,
                               @RequestParam(required = false) Long campusId,
                               @RequestParam(required = false) Long departmentId,
                               @RequestParam(required = false, defaultValue = "ALL") String submissionStatus,
                               @RequestParam(required = false) String search,
                               Model model) {
        LocalDate now = LocalDate.now();
        int targetMonth = (month != null && month >= 1 && month <= 12) ? month : now.getMonthValue();
        int targetYear = (year != null && year >= 2020 && year <= 2100) ? year : now.getYear();
        String normalizedType = Nq52TrackingService.DOC_TYPE_WORK_RESULT.equalsIgnoreCase(docType)
                ? Nq52TrackingService.DOC_TYPE_WORK_RESULT
                : Nq52TrackingService.DOC_TYPE_EVALUATION;

        Nq52TrackingService.TrackingReport report = trackingService.getTrackingReport(
                normalizedType, targetMonth, targetYear, campusId, departmentId, submissionStatus, search
        );

        model.addAttribute("pageTitle", "Theo dõi nộp phiếu NQ52, NQ109");
        model.addAttribute("report", report);
        model.addAttribute("selectedDocType", normalizedType);
        model.addAttribute("isWorkResult", Nq52TrackingService.DOC_TYPE_WORK_RESULT.equals(normalizedType));
        model.addAttribute("selectedMonth", targetMonth);
        model.addAttribute("selectedYear", targetYear);
        model.addAttribute("selectedCampusId", campusId);
        model.addAttribute("selectedDepartmentId", departmentId);
        model.addAttribute("selectedStatus", submissionStatus);
        model.addAttribute("search", search != null ? search : "");
        model.addAttribute("campuses", campusRepository.findAll());
        model.addAttribute("departments", departmentRepository.findAll());
        model.addAttribute("currentYear", now.getYear());

        return "admin/nq52-tracking";
    }

    @GetMapping("/export-excel")
    public ResponseEntity<byte[]> exportExcel(@RequestParam(required = false, defaultValue = "EVALUATION") String docType,
                                              @RequestParam(required = false) Integer month,
                                              @RequestParam(required = false) Integer year,
                                              @RequestParam(required = false) Long campusId,
                                              @RequestParam(required = false) Long departmentId,
                                              @RequestParam(required = false, defaultValue = "ALL") String submissionStatus,
                                              @RequestParam(required = false) String search,
                                              HttpServletRequest request) {
        LocalDate now = LocalDate.now();
        int targetMonth = (month != null && month >= 1 && month <= 12) ? month : now.getMonthValue();
        int targetYear = (year != null && year >= 2020 && year <= 2100) ? year : now.getYear();
        String normalizedType = Nq52TrackingService.DOC_TYPE_WORK_RESULT.equalsIgnoreCase(docType)
                ? Nq52TrackingService.DOC_TYPE_WORK_RESULT
                : Nq52TrackingService.DOC_TYPE_EVALUATION;

        byte[] bytes = trackingService.exportTrackingExcel(
                normalizedType, targetMonth, targetYear, campusId, departmentId, submissionStatus, search
        );
        auditService.log("NQ52_TRACKING_EXPORT_EXCEL", "NQ52_TRACKING", null,
                "Xuất báo cáo Excel tiến độ nộp (" + normalizedType + ") Tháng " + targetMonth + "/" + targetYear, request);

        String prefix = Nq52TrackingService.DOC_TYPE_WORK_RESULT.equals(normalizedType)
                ? "Tien_do_nop_tu_danh_gia_ket_qua"
                : "Tien_do_nop_phieu_NQ52";
        String fileName = String.format("%s_Thang_%02d_%d.xlsx", prefix, targetMonth, targetYear);
        String encodedFileName = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encodedFileName)
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }
}
