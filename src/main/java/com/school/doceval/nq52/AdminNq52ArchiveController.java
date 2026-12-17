package com.school.doceval.nq52;

import com.school.doceval.audit.AuditService;
import com.school.doceval.campus.CampusRepository;
import com.school.doceval.department.DepartmentRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

@Controller
@RequestMapping("/admin/nq52-archive")
@PreAuthorize("hasAuthority('NQ52_ARCHIVE_EXPORT')")
public class AdminNq52ArchiveController {

    private final Nq52ArchiveService archiveService;
    private final CampusRepository campusRepository;
    private final DepartmentRepository departmentRepository;
    private final AuditService auditService;

    public AdminNq52ArchiveController(Nq52ArchiveService archiveService,
                                      CampusRepository campusRepository,
                                      DepartmentRepository departmentRepository,
                                      AuditService auditService) {
        this.archiveService = archiveService;
        this.campusRepository = campusRepository;
        this.departmentRepository = departmentRepository;
        this.auditService = auditService;
    }

    @GetMapping
    public String archivePage(@RequestParam(required = false) Integer month,
                              @RequestParam(required = false) Integer year,
                              @RequestParam(required = false) Long campusId,
                              @RequestParam(required = false) Long departmentId,
                              @RequestParam(required = false, defaultValue = "COUNCIL_REVIEWED") String statusScope,
                              @RequestParam(required = false, defaultValue = "BOTH") String docType,
                              Model model) {
        LocalDate now = LocalDate.now();
        int targetMonth = (month != null && month >= 1 && month <= 12) ? month : now.getMonthValue();
        int targetYear = (year != null && year >= 2020 && year <= 2100) ? year : now.getYear();

        Nq52ArchiveService.ArchiveSummary summary = archiveService.getArchiveSummary(
                targetMonth, targetYear, campusId, departmentId, statusScope, docType
        );

        model.addAttribute("pageTitle", "Xuất hồ sơ NQ52, NQ109");
        model.addAttribute("summary", summary);
        model.addAttribute("selectedMonth", targetMonth);
        model.addAttribute("selectedYear", targetYear);
        model.addAttribute("selectedCampusId", campusId);
        model.addAttribute("selectedDepartmentId", departmentId);
        model.addAttribute("selectedScope", summary.statusScope());
        model.addAttribute("selectedDocType", summary.docType());
        model.addAttribute("campuses", campusRepository.findAll());
        model.addAttribute("departments", departmentRepository.findAll());

        return "admin/nq52-archive";
    }

    @GetMapping("/download")
    public void downloadArchive(@RequestParam(required = false) Integer month,
                                @RequestParam(required = false) Integer year,
                                @RequestParam(required = false) Long campusId,
                                @RequestParam(required = false) Long departmentId,
                                @RequestParam(required = false, defaultValue = "COUNCIL_REVIEWED") String statusScope,
                                @RequestParam(required = false, defaultValue = "BOTH") String docType,
                                HttpServletRequest request,
                                HttpServletResponse response) throws IOException {
        LocalDate now = LocalDate.now();
        int targetMonth = (month != null && month >= 1 && month <= 12) ? month : now.getMonthValue();
        int targetYear = (year != null && year >= 2020 && year <= 2100) ? year : now.getYear();

        auditService.log("NQ52_ARCHIVE_DOWNLOAD_ZIP", "NQ52_ARCHIVE", null,
                "Xuất nén toàn bộ hồ sơ NQ52 (.zip) Tháng " + targetMonth + "/" + targetYear
                        + " (Loại: " + docType + ", Phạm vi: " + statusScope + ")", request);

        String fileName = String.format("Ho_so_NQ52_Thang_%02d_%d.zip", targetMonth, targetYear);
        String encodedFileName = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");

        response.setContentType("application/zip");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encodedFileName);

        archiveService.writeArchiveZip(
                targetMonth, targetYear, campusId, departmentId, statusScope, docType, response.getOutputStream()
        );
        response.flushBuffer();
    }
}
