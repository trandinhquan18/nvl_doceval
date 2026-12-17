package com.school.doceval.nq52;

import com.school.doceval.user.User;
import com.school.doceval.user.UserRepository;
import com.school.doceval.user.UserStatus;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class Nq52TrackingService {

    public static final String DOC_TYPE_EVALUATION = "EVALUATION";
    public static final String DOC_TYPE_WORK_RESULT = "WORK_RESULT";

    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final UserRepository userRepository;
    private final Nq52EvaluationRepository evaluationRepository;
    private final Nq52WorkResultRepository workResultRepository;
    private final Nq52ExemptionService exemptionService;

    public Nq52TrackingService(UserRepository userRepository,
                               Nq52EvaluationRepository evaluationRepository,
                               Nq52WorkResultRepository workResultRepository,
                               Nq52ExemptionService exemptionService) {
        this.userRepository = userRepository;
        this.evaluationRepository = evaluationRepository;
        this.workResultRepository = workResultRepository;
        this.exemptionService = exemptionService;
    }

    public record UserTrackingItem(
            Long userId,
            String fullName,
            String email,
            String campusName,
            String departmentName,
            String positionTitle,
            String positionGroup,
            String contractType,
            Long evaluationId,
            String trackingCode,
            String statusLabel,
            String badgeClass,
            boolean submitted,
            Instant submittedAt,
            String resultPrimary,
            String resultSecondary
    ) {}

    public record GroupBreakdown(
            String groupName,
            long totalUsers,
            long submittedCount,
            long missingCount,
            long notCreatedCount,
            long draftCount,
            long councilReviewedCount,
            double submittedRate
    ) {}

    public record TrackingReport(
            String docType,
            int month,
            int year,
            long totalUsers,
            long submittedCount,
            long missingCount,
            long notCreatedCount,
            long draftCount,
            long inReviewCount,
            long councilReviewedCount,
            double submittedRate,
            List<GroupBreakdown> campusBreakdowns,
            List<GroupBreakdown> departmentBreakdowns,
            List<UserTrackingItem> items
    ) {}

    @Transactional(readOnly = true)
    public TrackingReport getTrackingReport(String docType,
                                            int month,
                                            int year,
                                            Long campusId,
                                            Long departmentId,
                                            String submissionStatus,
                                            String search) {
        String normalizedType = DOC_TYPE_WORK_RESULT.equalsIgnoreCase(docType)
                ? DOC_TYPE_WORK_RESULT
                : DOC_TYPE_EVALUATION;
        boolean isWorkResult = DOC_TYPE_WORK_RESULT.equals(normalizedType);

        List<User> activeUsers = userRepository.findAllByStatusWithDetails(UserStatus.ACTIVE);
        Map<Long, Nq52Evaluation> evalByUserId = isWorkResult
                ? Collections.emptyMap()
                : evaluationRepository.findAllByMonthAndYearWithDetails(month, year).stream()
                        .filter(e -> e.getUser() != null)
                        .collect(Collectors.toMap(e -> e.getUser().getId(), e -> e, (a, b) -> b));
        Map<Long, Nq52WorkResult> wrByUserId = isWorkResult
                ? workResultRepository.findAllByMonthAndYearWithDetails(month, year).stream()
                        .filter(r -> r.getUser() != null)
                        .collect(Collectors.toMap(r -> r.getUser().getId(), r -> r, (a, b) -> b))
                : Collections.emptyMap();

        String normalizedSearch = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        String statusFilter = submissionStatus == null || submissionStatus.isBlank()
                ? "ALL"
                : submissionStatus.trim().toUpperCase(Locale.ROOT);

        Set<Long> exemptUserIds = exemptionService.getExemptUserIds(month, year);

        List<UserTrackingItem> scopedItems = new ArrayList<>();
        for (User user : activeUsers) {
            if (hasAdminRole(user) || user.isPrincipalByPositionGroup() || exemptUserIds.contains(user.getId())) {
                continue;
            }
            if (campusId != null && (user.getCampus() == null || !campusId.equals(user.getCampus().getId()))) {
                continue;
            }
            if (departmentId != null && (user.getDepartment() == null || !departmentId.equals(user.getDepartment().getId()))) {
                continue;
            }

            String fullName = user.getFullName();
            String email = safe(user.getEmail());
            String campusName = user.getCampus() != null ? user.getCampus().getName() : "Chưa phân điểm trường";
            String deptName = user.getDepartment() != null ? user.getDepartment().getName() : "Chưa phân tổ";
            String posTitle = safe(user.getPositionTitle());

            if (!normalizedSearch.isEmpty()) {
                boolean matched = fullName.toLowerCase(Locale.ROOT).contains(normalizedSearch)
                        || email.toLowerCase(Locale.ROOT).contains(normalizedSearch)
                        || posTitle.toLowerCase(Locale.ROOT).contains(normalizedSearch)
                        || deptName.toLowerCase(Locale.ROOT).contains(normalizedSearch);
                if (!matched) {
                    continue;
                }
            }

            if (isWorkResult) {
                scopedItems.add(toWorkResultTrackingItem(user, campusName, deptName, wrByUserId.get(user.getId())));
            } else {
                scopedItems.add(toEvaluationTrackingItem(user, campusName, deptName, evalByUserId.get(user.getId())));
            }
        }

        long total = scopedItems.size();
        long submitted = scopedItems.stream().filter(UserTrackingItem::submitted).count();
        long notCreated = scopedItems.stream().filter(i -> "NOT_CREATED".equals(i.trackingCode())).count();
        long draft = scopedItems.stream().filter(i -> "DRAFT".equals(i.trackingCode())).count();
        long missing = notCreated + draft;
        long councilReviewed = scopedItems.stream().filter(i -> "COUNCIL_REVIEWED".equals(i.trackingCode())).count();
        long inReview = submitted - councilReviewed;
        double rate = total == 0 ? 0.0 : (submitted * 100.0) / total;

        List<GroupBreakdown> campusBreakdowns = buildBreakdown(scopedItems, UserTrackingItem::campusName);
        List<GroupBreakdown> departmentBreakdowns = buildBreakdown(scopedItems, UserTrackingItem::departmentName);

        List<UserTrackingItem> filteredItems = scopedItems.stream()
                .filter(item -> matchesStatusFilter(item, statusFilter))
                .sorted(Comparator
                        .comparing(UserTrackingItem::submitted)
                        .thenComparing(UserTrackingItem::campusName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(UserTrackingItem::departmentName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(UserTrackingItem::fullName, String.CASE_INSENSITIVE_ORDER))
                .toList();

        return new TrackingReport(
                normalizedType, month, year, total, submitted, missing, notCreated, draft, inReview, councilReviewed,
                rate, campusBreakdowns, departmentBreakdowns, filteredItems
        );
    }

    @Transactional(readOnly = true)
    public byte[] exportTrackingExcel(String docType,
                                      int month,
                                      int year,
                                      Long campusId,
                                      Long departmentId,
                                      String submissionStatus,
                                      String search) {
        TrackingReport report = getTrackingReport(docType, month, year, campusId, departmentId, submissionStatus, search);
        boolean isWorkResult = DOC_TYPE_WORK_RESULT.equals(report.docType());
        String reportDocTitle = isWorkResult
                ? "BẢNG TỰ ĐÁNH GIÁ KẾT QUẢ (MẪU 01TKNV)"
                : "PHIẾU ĐÁNH GIÁ NQ52, NQ109 (MẪU 03)";

        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            Font fontRegular = createFont(workbook, (short) 10, false);
            Font fontBold = createFont(workbook, (short) 10, true);
            Font fontTitle = createFont(workbook, (short) 13, true);
            Font fontSub = createFont(workbook, (short) 10, true);
            fontSub.setItalic(true);

            CellStyle titleStyle = workbook.createCellStyle();
            titleStyle.setFont(fontTitle);
            titleStyle.setAlignment(HorizontalAlignment.CENTER);
            titleStyle.setVerticalAlignment(VerticalAlignment.CENTER);

            CellStyle subStyle = workbook.createCellStyle();
            subStyle.setFont(fontSub);
            subStyle.setAlignment(HorizontalAlignment.CENTER);

            CellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setFont(fontBold);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);
            headerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            headerStyle.setWrapText(true);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            applyThinBorder(headerStyle);

            CellStyle textStyle = workbook.createCellStyle();
            textStyle.setFont(fontRegular);
            textStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            textStyle.setWrapText(true);
            applyThinBorder(textStyle);

            CellStyle centerStyle = workbook.createCellStyle();
            centerStyle.cloneStyleFrom(textStyle);
            centerStyle.setAlignment(HorizontalAlignment.CENTER);

            CellStyle boldCenterStyle = workbook.createCellStyle();
            boldCenterStyle.cloneStyleFrom(centerStyle);
            boldCenterStyle.setFont(fontBold);

            CellStyle boldTextStyle = workbook.createCellStyle();
            boldTextStyle.cloneStyleFrom(textStyle);
            boldTextStyle.setFont(fontBold);

            // Sheet 1: Tổng hợp tiến độ
            Sheet summarySheet = workbook.createSheet("Tong_hop_tien_do");
            int[] summaryWidths = {8, 34, 14, 14, 14, 14, 14, 14};
            for (int i = 0; i < summaryWidths.length; i++) {
                summarySheet.setColumnWidth(i, summaryWidths[i] * 256);
            }

            int r = 0;
            Row titleRow = summarySheet.createRow(r++);
            titleRow.setHeightInPoints(24);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue(String.format("BÁO CÁO TIẾN ĐỘ NỘP %s - THÁNG %02d/%d", reportDocTitle, month, year));
            titleCell.setCellStyle(titleStyle);
            summarySheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 7));

            Row subRow = summarySheet.createRow(r++);
            Cell subCell = subRow.createCell(0);
            subCell.setCellValue("Số liệu tính trên tài khoản đang hoạt động");
            subCell.setCellStyle(subStyle);
            summarySheet.addMergedRegion(new CellRangeAddress(1, 1, 0, 7));

            r++;
            Row kpiHeader = summarySheet.createRow(r++);
            String[] kpiCols = {"Chỉ tiêu thống kê", "Số lượng", "Tỷ lệ"};
            for (int i = 0; i < kpiCols.length; i++) {
                Cell c = kpiHeader.createCell(i + 1);
                c.setCellValue(kpiCols[i]);
                c.setCellStyle(headerStyle);
            }
            Object[][] kpiRows = {
                    {"Tổng nhân sự cần nộp", report.totalUsers(), "100%"},
                    {"Đã nộp (bao gồm chờ duyệt & đã hoàn tất)", report.submittedCount(), formatRate(report.submittedRate())},
                    {"Còn thiếu / Chưa nộp", report.missingCount(), formatRate(report.totalUsers() == 0 ? 0 : (report.missingCount() * 100.0 / report.totalUsers()))},
                    {"  - Chưa tạo", report.notCreatedCount(), "-"},
                    {"  - Đang lưu bản nháp", report.draftCount(), "-"},
                    {"Đang chờ Tổ / BGH duyệt", report.inReviewCount(), "-"},
                    {"Đã hoàn tất (BGH kết luận)", report.councilReviewedCount(), "-"}
            };
            for (Object[] kpi : kpiRows) {
                Row row = summarySheet.createRow(r++);
                createStyledCell(row, 1, String.valueOf(kpi[0]), textStyle);
                createStyledCell(row, 2, String.valueOf(kpi[1]), boldCenterStyle);
                createStyledCell(row, 3, String.valueOf(kpi[2]), centerStyle);
            }

            r++;
            r = writeBreakdownTable(summarySheet, r, "I. THỐNG KÊ THEO ĐIỂM TRƯỜNG / PHÂN HIỆU",
                    "Điểm trường / Phân hiệu", report.campusBreakdowns(), headerStyle, textStyle, centerStyle, boldTextStyle);

            r++;
            writeBreakdownTable(summarySheet, r, "II. THỐNG KÊ THEO TỔ CHUYÊN MÔN",
                    "Tổ chuyên môn", report.departmentBreakdowns(), headerStyle, textStyle, centerStyle, boldTextStyle);

            // Sheet 2: Chi tiết từng người dùng
            Sheet detailSheet = workbook.createSheet("Chi_tiet_nop_phieu");
            int[] detailWidths = {6, 26, 28, 20, 22, 24, 22, 22, 24, 18, 20, 26};
            for (int i = 0; i < detailWidths.length; i++) {
                detailSheet.setColumnWidth(i, detailWidths[i] * 256);
            }

            int dr = 0;
            Row dTitleRow = detailSheet.createRow(dr++);
            dTitleRow.setHeightInPoints(24);
            Cell dTitleCell = dTitleRow.createCell(0);
            dTitleCell.setCellValue(String.format("DANH SÁCH CHI TIẾT NỘP %s - THÁNG %02d/%d", reportDocTitle, month, year));
            dTitleCell.setCellStyle(titleStyle);
            detailSheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 11));

            dr++;
            String[] detailHeaders = {
                    "STT", "Họ và tên", "Email", "Điểm trường / Phân hiệu", "Tổ chuyên môn",
                    "Chức vụ / Chức danh", "Nhóm chức vụ", "Hình thức hợp đồng",
                    "Trạng thái nộp", "Thời gian nộp",
                    isWorkResult ? "Tỷ lệ hoàn thành" : "Điểm BGH",
                    isWorkResult ? "Đúng hạn / Chất lượng" : "Xếp loại BGH"
            };
            Row dHeaderRow = detailSheet.createRow(dr++);
            dHeaderRow.setHeightInPoints(26);
            for (int i = 0; i < detailHeaders.length; i++) {
                Cell c = dHeaderRow.createCell(i);
                c.setCellValue(detailHeaders[i]);
                c.setCellStyle(headerStyle);
            }

            int stt = 1;
            for (UserTrackingItem item : report.items()) {
                Row row = detailSheet.createRow(dr++);
                createStyledCell(row, 0, String.valueOf(stt++), centerStyle);
                createStyledCell(row, 1, item.fullName(), textStyle);
                createStyledCell(row, 2, item.email(), textStyle);
                createStyledCell(row, 3, item.campusName(), textStyle);
                createStyledCell(row, 4, item.departmentName(), textStyle);
                createStyledCell(row, 5, item.positionTitle(), textStyle);
                createStyledCell(row, 6, item.positionGroup(), textStyle);
                createStyledCell(row, 7, item.contractType(), textStyle);
                createStyledCell(row, 8, item.statusLabel(), centerStyle);
                createStyledCell(row, 9, item.submittedAt() != null ? TIME_FMT.format(item.submittedAt()) : "-", centerStyle);
                createStyledCell(row, 10, item.resultPrimary() != null && !item.resultPrimary().isBlank() ? item.resultPrimary() : "-", centerStyle);
                createStyledCell(row, 11, item.resultSecondary() != null && !item.resultSecondary().isBlank() ? item.resultSecondary() : "-", textStyle);
            }

            workbook.write(bos);
            return bos.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Không thể xuất file Excel tiến độ NQ52", e);
        }
    }

    private int writeBreakdownTable(Sheet sheet,
                                    int startRow,
                                    String sectionTitle,
                                    String groupColumnTitle,
                                    List<GroupBreakdown> breakdowns,
                                    CellStyle headerStyle,
                                    CellStyle textStyle,
                                    CellStyle centerStyle,
                                    CellStyle boldTextStyle) {
        int r = startRow;
        Row secRow = sheet.createRow(r++);
        createStyledCell(secRow, 0, sectionTitle, boldTextStyle);
        sheet.addMergedRegion(new CellRangeAddress(secRow.getRowNum(), secRow.getRowNum(), 0, 7));

        String[] headers = {"STT", groupColumnTitle, "Tổng NS", "Đã nộp", "Còn thiếu", "Chưa tạo", "Bản nháp", "Tỷ lệ nộp"};
        Row headerRow = sheet.createRow(r++);
        headerRow.setHeightInPoints(24);
        for (int i = 0; i < headers.length; i++) {
            Cell c = headerRow.createCell(i);
            c.setCellValue(headers[i]);
            c.setCellStyle(headerStyle);
        }

        int idx = 1;
        for (GroupBreakdown g : breakdowns) {
            Row row = sheet.createRow(r++);
            createStyledCell(row, 0, String.valueOf(idx++), centerStyle);
            createStyledCell(row, 1, g.groupName(), textStyle);
            createStyledCell(row, 2, String.valueOf(g.totalUsers()), centerStyle);
            createStyledCell(row, 3, String.valueOf(g.submittedCount()), centerStyle);
            createStyledCell(row, 4, String.valueOf(g.missingCount()), centerStyle);
            createStyledCell(row, 5, String.valueOf(g.notCreatedCount()), centerStyle);
            createStyledCell(row, 6, String.valueOf(g.draftCount()), centerStyle);
            createStyledCell(row, 7, formatRate(g.submittedRate()), centerStyle);
        }
        return r;
    }

    private UserTrackingItem toEvaluationTrackingItem(User user, String campusName, String deptName, Nq52Evaluation eval) {
        StatusMeta meta = resolveStatusMeta(eval != null ? eval.getStatus() : null, true);
        String primary = (eval != null && eval.getBghTotalScore() != null)
                ? eval.getBghTotalScore().toPlainString() + " điểm"
                : null;
        String secondary = eval != null ? eval.getBghClassification() : null;
        return new UserTrackingItem(
                user.getId(),
                user.getFullName(),
                safe(user.getEmail()),
                campusName,
                deptName,
                safe(user.getPositionTitle()),
                safe(user.getPositionGroup()),
                safe(user.getContractType()),
                eval != null ? eval.getId() : null,
                meta.trackingCode(),
                meta.statusLabel(),
                meta.badgeClass(),
                meta.submitted(),
                eval != null ? eval.getSubmittedAt() : null,
                primary,
                secondary
        );
    }

    private UserTrackingItem toWorkResultTrackingItem(User user, String campusName, String deptName, Nq52WorkResult wr) {
        StatusMeta meta = resolveStatusMeta(wr != null ? wr.getStatus() : null, false);
        String primary = null;
        String secondary = null;
        if (wr != null) {
            primary = wr.getTotalCompleted() + "/" + wr.getTotalAssigned() + " CV (" + formatDecimal(wr.getCompletionRate()) + "%)";
            secondary = "Đúng hạn: " + formatDecimal(wr.getOnTimeRate()) + "% • CL: " + formatDecimal(wr.getQualityRate()) + "%";
        }
        return new UserTrackingItem(
                user.getId(),
                user.getFullName(),
                safe(user.getEmail()),
                campusName,
                deptName,
                safe(user.getPositionTitle()),
                safe(user.getPositionGroup()),
                safe(user.getContractType()),
                wr != null ? wr.getId() : null,
                meta.trackingCode(),
                meta.statusLabel(),
                meta.badgeClass(),
                meta.submitted(),
                wr != null ? wr.getSubmittedAt() : null,
                primary,
                secondary
        );
    }

    private record StatusMeta(String trackingCode, String statusLabel, String badgeClass, boolean submitted) {}

    private StatusMeta resolveStatusMeta(Nq52Status status, boolean isEvaluation) {
        if (status == null) {
            return new StatusMeta(
                    "NOT_CREATED",
                    isEvaluation ? "Chưa tạo phiếu" : "Chưa tạo bảng",
                    "bg-slate-100 text-slate-700 border-slate-300",
                    false
            );
        }
        return switch (status) {
            case DRAFT -> new StatusMeta("DRAFT", "Bản nháp (Chưa nộp)", "bg-amber-50 text-amber-800 border-amber-300", false);
            case SUBMITTED -> new StatusMeta("SUBMITTED", "Đã nộp (Chờ duyệt)", "bg-sky-50 text-sky-800 border-sky-300", true);
            case REVIEWED -> new StatusMeta("REVIEWED", "Tổ đã duyệt (Chờ BGH)", "bg-indigo-50 text-indigo-800 border-indigo-300", true);
            case COUNCIL_REVIEWED -> new StatusMeta("COUNCIL_REVIEWED", "Hoàn tất (BGH kết luận)", "bg-emerald-50 text-emerald-800 border-emerald-300", true);
        };
    }

    private List<GroupBreakdown> buildBreakdown(List<UserTrackingItem> items,
                                                java.util.function.Function<UserTrackingItem, String> groupExtractor) {
        Map<String, List<UserTrackingItem>> grouped = items.stream()
                .collect(Collectors.groupingBy(groupExtractor, TreeMap::new, Collectors.toList()));

        List<GroupBreakdown> result = new ArrayList<>();
        for (Map.Entry<String, List<UserTrackingItem>> entry : grouped.entrySet()) {
            List<UserTrackingItem> groupItems = entry.getValue();
            long total = groupItems.size();
            long submitted = groupItems.stream().filter(UserTrackingItem::submitted).count();
            long notCreated = groupItems.stream().filter(i -> "NOT_CREATED".equals(i.trackingCode())).count();
            long draft = groupItems.stream().filter(i -> "DRAFT".equals(i.trackingCode())).count();
            long missing = notCreated + draft;
            long councilReviewed = groupItems.stream().filter(i -> "COUNCIL_REVIEWED".equals(i.trackingCode())).count();
            double rate = total == 0 ? 0.0 : (submitted * 100.0) / total;
            result.add(new GroupBreakdown(entry.getKey(), total, submitted, missing, notCreated, draft, councilReviewed, rate));
        }
        return result;
    }

    private boolean matchesStatusFilter(UserTrackingItem item, String statusFilter) {
        return switch (statusFilter) {
            case "SUBMITTED" -> item.submitted();
            case "MISSING" -> !item.submitted();
            case "NOT_CREATED" -> "NOT_CREATED".equals(item.trackingCode());
            case "DRAFT" -> "DRAFT".equals(item.trackingCode());
            case "COUNCIL_REVIEWED" -> "COUNCIL_REVIEWED".equals(item.trackingCode());
            default -> true;
        };
    }

    private boolean hasAdminRole(User user) {
        if (user.getRoles() == null) {
            return false;
        }
        return user.getRoles().stream()
                .anyMatch(r -> "ADMIN".equalsIgnoreCase(r.getCode()));
    }

    private static String safe(String value) {
        return value == null ? "" : value.trim();
    }

    private static String formatDecimal(BigDecimal val) {
        return val == null ? "0.0" : String.format(Locale.US, "%.1f", val.doubleValue());
    }

    private static String formatRate(double rate) {
        return String.format(Locale.US, "%.1f%%", rate);
    }

    private static Font createFont(Workbook workbook, short size, boolean bold) {
        Font font = workbook.createFont();
        font.setFontName("Times New Roman");
        font.setFontHeightInPoints(size);
        font.setBold(bold);
        return font;
    }

    private static void applyThinBorder(CellStyle style) {
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
    }

    private static void createStyledCell(Row row, int colIdx, String value, CellStyle style) {
        Cell cell = row.createCell(colIdx);
        cell.setCellValue(value != null ? value : "");
        cell.setCellStyle(style);
    }
}
