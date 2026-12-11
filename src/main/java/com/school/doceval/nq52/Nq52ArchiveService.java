package com.school.doceval.nq52;

import com.school.doceval.nq52.dto.Nq52EvaluationForm;
import com.school.doceval.nq52.dto.Nq52WorkResultForm;
import com.school.doceval.nq52.signature.Nq52DigitalSignature;
import com.school.doceval.nq52.signature.Nq52DigitalSignatureRepository;
import com.school.doceval.user.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.OutputStream;
import java.text.Normalizer;
import java.time.Instant;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Service
public class Nq52ArchiveService {

    public static final String SCOPE_SUBMITTED_PLUS = "SUBMITTED_PLUS";
    public static final String SCOPE_COUNCIL_REVIEWED = "COUNCIL_REVIEWED";
    public static final String SCOPE_ALL = "ALL";

    public static final String TYPE_BOTH = "BOTH";
    public static final String TYPE_EVALUATION = "EVALUATION";
    public static final String TYPE_WORK_RESULT = "WORK_RESULT";

    private final Nq52EvaluationRepository evaluationRepository;
    private final Nq52WorkResultRepository workResultRepository;
    private final Nq52EvaluationService evaluationService;
    private final Nq52WorkResultService workResultService;
    private final Nq52DocxExportService docxExportService;
    private final Nq52ExcelExportService excelExportService;
    private final Nq52DigitalSignatureRepository signatureRepository;

    public Nq52ArchiveService(Nq52EvaluationRepository evaluationRepository,
                              Nq52WorkResultRepository workResultRepository,
                              Nq52EvaluationService evaluationService,
                              Nq52WorkResultService workResultService,
                              Nq52DocxExportService docxExportService,
                              Nq52ExcelExportService excelExportService,
                              Nq52DigitalSignatureRepository signatureRepository) {
        this.evaluationRepository = evaluationRepository;
        this.workResultRepository = workResultRepository;
        this.evaluationService = evaluationService;
        this.workResultService = workResultService;
        this.docxExportService = docxExportService;
        this.excelExportService = excelExportService;
        this.signatureRepository = signatureRepository;
    }

    public record GroupArchiveStat(String groupName, long evalCount, long workResultCount, long totalFiles) {}

    public record ArchiveFileItem(
            String docType,
            Long id,
            String teacherName,
            String campusName,
            String departmentName,
            Nq52Status status,
            String zipPath,
            Instant updatedAt
    ) {}

    public record ArchiveSummary(
            int month,
            int year,
            String statusScope,
            String docType,
            long evalCount,
            long workResultCount,
            long totalFiles,
            List<GroupArchiveStat> campusStats,
            List<GroupArchiveStat> departmentStats,
            List<ArchiveFileItem> items
    ) {}

    @Transactional(readOnly = true)
    public ArchiveSummary getArchiveSummary(int month,
                                            int year,
                                            Long campusId,
                                            Long departmentId,
                                            String statusScope,
                                            String docType) {
        String scope = normalizeScope(statusScope);
        String type = normalizeDocType(docType);

        List<Nq52Evaluation> evals = includeEval(type)
                ? evaluationRepository.findDepartmentEvaluationsFiltered(campusId, departmentId, null, month, year)
                        .stream()
                        .filter(e -> matchesScope(e.getStatus(), scope))
                        .toList()
                : Collections.emptyList();

        List<Nq52WorkResult> workResults = includeWorkResult(type)
                ? workResultRepository.findDepartmentWorkResultsFiltered(campusId, departmentId, null, month, year)
                        .stream()
                        .filter(r -> matchesScope(r.getStatus(), scope))
                        .toList()
                : Collections.emptyList();

        List<ArchiveFileItem> items = new ArrayList<>();
        for (Nq52Evaluation e : evals) {
            String campusName = resolveCampusName(e.getUser(), null);
            String deptName = e.getDepartment() != null ? e.getDepartment().getName() : safe(e.getDepartmentNameSnapshot(), "Chua_phan_to");
            String zipPath = buildEntryPath(month, year, campusName, deptName,
                    String.format("Mau03_Phieu_Danh_Gia_%s_T%02d_%d.docx", slugify(e.getTeacherNameSnapshot()), month, year));
            items.add(new ArchiveFileItem("EVALUATION", e.getId(), e.getTeacherNameSnapshot(), campusName, deptName, e.getStatus(), zipPath, e.getUpdatedAt()));
        }
        for (Nq52WorkResult r : workResults) {
            String campusName = resolveCampusName(r.getUser(), r.getCampusNameSnapshot());
            String deptName = r.getDepartment() != null ? r.getDepartment().getName() : safe(r.getDepartmentNameSnapshot(), "Chua_phan_to");
            String zipPath = buildEntryPath(month, year, campusName, deptName,
                    String.format("Mau01TKNV_Tu_Danh_Gia_Ket_Qua_%s_T%02d_%d.xlsx", slugify(r.getTeacherNameSnapshot()), month, year));
            items.add(new ArchiveFileItem("WORK_RESULT", r.getId(), r.getTeacherNameSnapshot(), campusName, deptName, r.getStatus(), zipPath, r.getUpdatedAt()));
        }

        items.sort(Comparator
                .comparing(ArchiveFileItem::campusName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(ArchiveFileItem::departmentName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(ArchiveFileItem::teacherName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(ArchiveFileItem::docType));

        List<GroupArchiveStat> campusStats = buildGroupStats(items, ArchiveFileItem::campusName);
        List<GroupArchiveStat> departmentStats = buildGroupStats(items, ArchiveFileItem::departmentName);

        return new ArchiveSummary(
                month, year, scope, type,
                evals.size(), workResults.size(), items.size(),
                campusStats, departmentStats, items
        );
    }

    @Transactional(readOnly = true)
    public void writeArchiveZip(int month,
                                int year,
                                Long campusId,
                                Long departmentId,
                                String statusScope,
                                String docType,
                                OutputStream out) throws IOException {
        String scope = normalizeScope(statusScope);
        String type = normalizeDocType(docType);

        List<Nq52Evaluation> evals = includeEval(type)
                ? evaluationRepository.findDepartmentEvaluationsFiltered(campusId, departmentId, null, month, year)
                        .stream()
                        .filter(e -> matchesScope(e.getStatus(), scope))
                        .toList()
                : Collections.emptyList();

        List<Nq52WorkResult> workResults = includeWorkResult(type)
                ? workResultRepository.findDepartmentWorkResultsFiltered(campusId, departmentId, null, month, year)
                        .stream()
                        .filter(r -> matchesScope(r.getStatus(), scope))
                        .toList()
                : Collections.emptyList();

        Set<String> usedPaths = new HashSet<>();

        try (ZipOutputStream zos = new ZipOutputStream(out)) {
            for (Nq52Evaluation e : evals) {
                Nq52EvaluationForm form = evaluationService.populateForm(e);
                List<Nq52DigitalSignature> sigs = signatureRepository
                        .findByDocumentTypeAndDocumentIdOrderBySignedAtAsc("EVALUATION", e.getId());
                byte[] docxBytes = docxExportService.generateM03Docx(e, form, sigs);

                String campusName = resolveCampusName(e.getUser(), null);
                String deptName = e.getDepartment() != null ? e.getDepartment().getName() : safe(e.getDepartmentNameSnapshot(), "Chua_phan_to");
                String entryPath = deduplicatePath(usedPaths, buildEntryPath(month, year, campusName, deptName,
                        String.format("Mau03_Phieu_Danh_Gia_%s_T%02d_%d.docx", slugify(e.getTeacherNameSnapshot()), month, year)));

                zos.putNextEntry(new ZipEntry(entryPath));
                zos.write(docxBytes);
                zos.closeEntry();
            }

            for (Nq52WorkResult r : workResults) {
                Nq52WorkResultForm form = workResultService.populateForm(r);
                List<Nq52DigitalSignature> sigs = signatureRepository
                        .findByDocumentTypeAndDocumentIdOrderBySignedAtAsc("WORK_RESULT", r.getId());
                byte[] xlsxBytes = excelExportService.generateWorkResultExcel(r, form, sigs);

                String campusName = resolveCampusName(r.getUser(), r.getCampusNameSnapshot());
                String deptName = r.getDepartment() != null ? r.getDepartment().getName() : safe(r.getDepartmentNameSnapshot(), "Chua_phan_to");
                String entryPath = deduplicatePath(usedPaths, buildEntryPath(month, year, campusName, deptName,
                        String.format("Mau01TKNV_Tu_Danh_Gia_Ket_Qua_%s_T%02d_%d.xlsx", slugify(r.getTeacherNameSnapshot()), month, year)));

                zos.putNextEntry(new ZipEntry(entryPath));
                zos.write(xlsxBytes);
                zos.closeEntry();
            }

            if (usedPaths.isEmpty()) {
                String readme = String.format("Khong co ho so nao trong ky Thang %02d/%d theo bo loc da chon.%n", month, year);
                zos.putNextEntry(new ZipEntry(String.format("Ho_so_NQ52_Thang_%02d_%d/README.txt", month, year)));
                zos.write(readme.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                zos.closeEntry();
            }
            zos.finish();
        }
    }

    private List<GroupArchiveStat> buildGroupStats(List<ArchiveFileItem> items,
                                                 java.util.function.Function<ArchiveFileItem, String> extractor) {
        Map<String, List<ArchiveFileItem>> grouped = items.stream()
                .collect(java.util.stream.Collectors.groupingBy(extractor, TreeMap::new, java.util.stream.Collectors.toList()));
        List<GroupArchiveStat> stats = new ArrayList<>();
        for (var entry : grouped.entrySet()) {
            long evalCount = entry.getValue().stream().filter(i -> "EVALUATION".equals(i.docType())).count();
            long wrCount = entry.getValue().stream().filter(i -> "WORK_RESULT".equals(i.docType())).count();
            stats.add(new GroupArchiveStat(entry.getKey(), evalCount, wrCount, entry.getValue().size()));
        }
        return stats;
    }

    private String buildEntryPath(int month, int year, String campusName, String deptName, String fileName) {
        return String.format("Ho_so_NQ52_Thang_%02d_%d/%s/%s/%s",
                month, year, slugify(campusName), slugify(deptName), fileName);
    }

    private String deduplicatePath(Set<String> usedPaths, String path) {
        if (usedPaths.add(path)) {
            return path;
        }
        int dotIdx = path.lastIndexOf('.');
        String base = dotIdx > 0 ? path.substring(0, dotIdx) : path;
        String ext = dotIdx > 0 ? path.substring(dotIdx) : "";
        int counter = 2;
        String candidate = base + "_" + counter + ext;
        while (!usedPaths.add(candidate)) {
            counter++;
            candidate = base + "_" + counter + ext;
        }
        return candidate;
    }

    private boolean matchesScope(Nq52Status status, String scope) {
        if (status == null) return false;
        return switch (scope) {
            case SCOPE_COUNCIL_REVIEWED -> status == Nq52Status.COUNCIL_REVIEWED;
            case SCOPE_ALL -> true;
            default -> status != Nq52Status.DRAFT;
        };
    }

    private boolean includeEval(String type) {
        return TYPE_BOTH.equals(type) || TYPE_EVALUATION.equals(type);
    }

    private boolean includeWorkResult(String type) {
        return TYPE_BOTH.equals(type) || TYPE_WORK_RESULT.equals(type);
    }

    private String normalizeScope(String scope) {
        if (SCOPE_SUBMITTED_PLUS.equalsIgnoreCase(scope)) return SCOPE_SUBMITTED_PLUS;
        if (SCOPE_ALL.equalsIgnoreCase(scope)) return SCOPE_ALL;
        return SCOPE_COUNCIL_REVIEWED;
    }

    private String normalizeDocType(String docType) {
        if (TYPE_EVALUATION.equalsIgnoreCase(docType)) return TYPE_EVALUATION;
        if (TYPE_WORK_RESULT.equalsIgnoreCase(docType)) return TYPE_WORK_RESULT;
        return TYPE_BOTH;
    }

    private String resolveCampusName(User user, String fallback) {
        if (user != null && user.getCampus() != null && user.getCampus().getName() != null) {
            return user.getCampus().getName();
        }
        return safe(fallback, "Chua_phan_diem_truong");
    }

    private static String safe(String val, String def) {
        return (val == null || val.isBlank()) ? def : val.trim();
    }

    private static String slugify(String input) {
        if (input == null || input.isBlank()) return "Khong_ro";
        String normalized = Normalizer.normalize(input.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'D');
        return normalized.replaceAll("[^a-zA-Z0-9]+", "_").replaceAll("^_+|_+$", "");
    }
}
