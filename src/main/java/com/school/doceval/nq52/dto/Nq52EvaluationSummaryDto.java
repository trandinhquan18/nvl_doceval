package com.school.doceval.nq52.dto;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * DTO tổng hợp toàn bộ kết quả đánh giá xếp loại NQ52 của một tháng/năm dành riêng cho Ban Giám Hiệu.
 */
public class Nq52EvaluationSummaryDto {

    private int month;
    private int year;
    private Long campusId;
    private String campusName;
    private Long departmentId;
    private String departmentName;

    private int totalCount;
    private int reviewedCount;
    private int unreviewedCount;
    private int exemptCount;

    private int excellentCount;       // Hoàn thành Xuất sắc nhiệm vụ
    private int goodCount;            // Hoàn thành tốt nhiệm vụ
    private int satisfactoryCount;    // Hoàn thành nhiệm vụ
    private int unsatisfactoryCount;  // Không hoàn thành nhiệm vụ

    private int bghSignedCount;       // Đã được BGH ký số

    private LocalDate exportDate = LocalDate.now();
    private String bghSignerName;
    private String bghSignedAtFormatted;

    private List<Nq52EvaluationSummaryItemDto> items = new ArrayList<>();

    public Nq52EvaluationSummaryDto() {}

    public int getMonth() { return month; }
    public void setMonth(int month) { this.month = month; }

    public int getYear() { return year; }
    public void setYear(int year) { this.year = year; }

    public Long getCampusId() { return campusId; }
    public void setCampusId(Long campusId) { this.campusId = campusId; }

    public String getCampusName() { return campusName; }
    public void setCampusName(String campusName) { this.campusName = campusName; }

    public Long getDepartmentId() { return departmentId; }
    public void setDepartmentId(Long departmentId) { this.departmentId = departmentId; }

    public String getDepartmentName() { return departmentName; }
    public void setDepartmentName(String departmentName) { this.departmentName = departmentName; }

    public int getTotalCount() { return totalCount; }
    public void setTotalCount(int totalCount) { this.totalCount = totalCount; }

    public int getReviewedCount() { return reviewedCount; }
    public void setReviewedCount(int reviewedCount) { this.reviewedCount = reviewedCount; }

    public int getUnreviewedCount() { return unreviewedCount; }
    public void setUnreviewedCount(int unreviewedCount) { this.unreviewedCount = unreviewedCount; }

    public int getExemptCount() { return exemptCount; }
    public void setExemptCount(int exemptCount) { this.exemptCount = exemptCount; }

    public int getExcellentCount() { return excellentCount; }
    public void setExcellentCount(int excellentCount) { this.excellentCount = excellentCount; }

    public int getGoodCount() { return goodCount; }
    public void setGoodCount(int goodCount) { this.goodCount = goodCount; }

    public int getSatisfactoryCount() { return satisfactoryCount; }
    public void setSatisfactoryCount(int satisfactoryCount) { this.satisfactoryCount = satisfactoryCount; }

    public int getUnsatisfactoryCount() { return unsatisfactoryCount; }
    public void setUnsatisfactoryCount(int unsatisfactoryCount) { this.unsatisfactoryCount = unsatisfactoryCount; }

    public int getBghSignedCount() { return bghSignedCount; }
    public void setBghSignedCount(int bghSignedCount) { this.bghSignedCount = bghSignedCount; }

    public LocalDate getExportDate() { return exportDate; }
    public void setExportDate(LocalDate exportDate) { this.exportDate = exportDate; }

    public String getBghSignerName() { return bghSignerName; }
    public void setBghSignerName(String bghSignerName) { this.bghSignerName = bghSignerName; }

    public String getBghSignedAtFormatted() { return bghSignedAtFormatted; }
    public void setBghSignedAtFormatted(String bghSignedAtFormatted) { this.bghSignedAtFormatted = bghSignedAtFormatted; }

    public List<Nq52EvaluationSummaryItemDto> getItems() { return items; }
    public void setItems(List<Nq52EvaluationSummaryItemDto> items) { this.items = items; }

    public List<Nq52EvaluationSummaryItemDto> getPermanentItems() {
        if (items == null) return List.of();
        return items.stream().filter(i -> !i.isContractLabor()).toList();
    }

    public List<Nq52EvaluationSummaryItemDto> getContractItems() {
        if (items == null) return List.of();
        return items.stream().filter(Nq52EvaluationSummaryItemDto::isContractLabor).toList();
    }

    private int getEvaluatedDenominator() {
        int evaluated = totalCount - exemptCount;
        return evaluated > 0 ? evaluated : totalCount;
    }

    public double getExcellentPercent() {
        int denom = excellentCount + goodCount;
        return denom > 0 ? (double) excellentCount * 100.0 / denom : 0.0;
    }

    public double getGoodPercent() {
        int denom = getEvaluatedDenominator();
        return denom > 0 ? (double) goodCount * 100.0 / denom : 0.0;
    }

    public double getSatisfactoryPercent() {
        int denom = getEvaluatedDenominator();
        return denom > 0 ? (double) satisfactoryCount * 100.0 / denom : 0.0;
    }

    public double getUnsatisfactoryPercent() {
        int denom = getEvaluatedDenominator();
        return denom > 0 ? (double) unsatisfactoryCount * 100.0 / denom : 0.0;
    }

    public record ScoreBasisRow(
            int stt,
            Nq52EvaluationSummaryItemDto item,
            boolean exemptGroupFirst,
            int exemptRowspan,
            String exemptReason
    ) {}

    /**
     * Trả về danh sách dòng cho Mẫu 2 (Tổng hợp điểm chấm tiêu chí):
     * - Người đánh giá bình thường: Hiệu trưởng -> Phó Hiệu trưởng -> Chính -> PH1 -> PH2 (trong mỗi nhóm điểm cao xuống thấp)
     * - Người không đánh giá (exempt): xếp cuối, gom nhóm theo cùng lý do (ví dụ "Nghỉ thai sản", "Không làm việc") để gộp cột 4..7.
     */
    public List<ScoreBasisRow> getScoreBasisRows() {
        if (items == null || items.isEmpty()) return List.of();
        List<Nq52EvaluationSummaryItemDto> sorted = new ArrayList<>(items);
        sorted.sort((a, b) -> {
            if (a.isExempt() != b.isExempt()) return a.isExempt() ? 1 : -1;
            if (!a.isExempt()) {
                int roleCmp = Integer.compare(roleRank(a), roleRank(b));
                if (roleCmp != 0) return roleCmp;
                int campusCmp = Integer.compare(campusRank(a), campusRank(b));
                if (campusCmp != 0) return campusCmp;
                java.math.BigDecimal sa = a.getBghTotalScore() != null ? a.getBghTotalScore() : java.math.BigDecimal.ZERO;
                java.math.BigDecimal sb = b.getBghTotalScore() != null ? b.getBghTotalScore() : java.math.BigDecimal.ZERO;
                return sb.compareTo(sa);
            } else {
                String ra = normalizeReason(a);
                String rb = normalizeReason(b);
                int rCmp = ra.compareToIgnoreCase(rb);
                if (rCmp != 0) return rCmp;
                int campusCmp = Integer.compare(campusRank(a), campusRank(b));
                if (campusCmp != 0) return campusCmp;
                String na = a.getFullName() != null ? a.getFullName() : "";
                String nb = b.getFullName() != null ? b.getFullName() : "";
                return na.compareToIgnoreCase(nb);
            }
        });

        List<ScoreBasisRow> rows = new ArrayList<>(sorted.size());
        int n = sorted.size();
        for (int i = 0; i < n; ) {
            Nq52EvaluationSummaryItemDto cur = sorted.get(i);
            if (!cur.isExempt()) {
                rows.add(new ScoreBasisRow(i + 1, cur, false, 1, ""));
                i++;
            } else {
                String reason = normalizeReason(cur);
                int j = i + 1;
                while (j < n && sorted.get(j).isExempt() && normalizeReason(sorted.get(j)).equalsIgnoreCase(reason)) {
                    j++;
                }
                int span = j - i;
                for (int k = i; k < j; k++) {
                    rows.add(new ScoreBasisRow(k + 1, sorted.get(k), k == i, k == i ? span : 0, reason));
                }
                i = j;
            }
        }
        return rows;
    }

    private static String normalizeReason(Nq52EvaluationSummaryItemDto item) {
        if (item == null || item.getSummaryNote() == null || item.getSummaryNote().isBlank()) {
            return "Không làm việc";
        }
        return item.getSummaryNote().trim();
    }

    private static int roleRank(Nq52EvaluationSummaryItemDto item) {
        String pos = item != null && item.getPositionTitle() != null
                ? item.getPositionTitle().trim().toLowerCase(java.util.Locale.ROOT) : "";
        if (pos.contains("hiệu trưởng") && !pos.contains("phó hiệu trưởng")) return 1;
        if (pos.contains("phó hiệu trưởng")) return 2;
        return 3;
    }

    private static int campusRank(Nq52EvaluationSummaryItemDto item) {
        String campus = item != null && item.getCampusName() != null
                ? item.getCampusName().trim().toLowerCase(java.util.Locale.ROOT) : "";
        if (campus.contains("chính")) return 1;
        if (campus.contains("1")) return 2;
        if (campus.contains("2")) return 3;
        return 4;
    }
}

