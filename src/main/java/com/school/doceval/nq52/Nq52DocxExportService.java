package com.school.doceval.nq52;

import com.school.doceval.nq52.dto.Nq52EvaluationForm;
import com.school.doceval.nq52.signature.Nq52DigitalSignature;
import com.school.doceval.nq52.signature.Nq52SignatureImageHelper;
import com.school.doceval.nq52.signature.Nq52SignatureStatus;
import com.school.doceval.nq52.signature.Nq52SigningRole;
import org.apache.poi.xwpf.usermodel.*;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSpacing;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Service
public class Nq52DocxExportService {

    private static final Logger log = LoggerFactory.getLogger(Nq52DocxExportService.class);
    private static final DecimalFormat SCORE_FMT = new DecimalFormat("#,##0.##");
    private static final DateTimeFormatter SIG_DOCX_FMT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss").withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private record RowMapping(int tableIdx, int rowIdx, String key, RowType type) {}
    private enum RowType {
        HEADER,
        SUBTOTAL,
        CRITERIA,
        SECTION_EMPTY
    }

    private static final List<RowMapping> ROW_MAPPINGS = List.of(
        // Table 0
        new RowMapping(0, 0, "HEADER", RowType.HEADER),
        new RowMapping(0, 1, "A", RowType.SUBTOTAL),
        new RowMapping(0, 2, "A_I", RowType.SUBTOTAL),
        new RowMapping(0, 3, "A_I_1", RowType.SUBTOTAL),
        new RowMapping(0, 4, "A_I_1_a", RowType.CRITERIA),
        new RowMapping(0, 5, "A_I_1_b", RowType.CRITERIA),
        new RowMapping(0, 6, "A_I_1_c", RowType.CRITERIA),
        new RowMapping(0, 7, "A_I_1_d", RowType.CRITERIA),
        new RowMapping(0, 8, "A_I_1_dd", RowType.CRITERIA),
        new RowMapping(0, 9, "A_I_1_e", RowType.CRITERIA),
        new RowMapping(0, 10, "A_I_1_ee", RowType.CRITERIA),
        // Table 1
        new RowMapping(1, 0, "A_I_1_g", RowType.CRITERIA),
        new RowMapping(1, 1, "A_I_2", RowType.SUBTOTAL),
        new RowMapping(1, 2, "A_I_2_a", RowType.CRITERIA),
        new RowMapping(1, 3, "A_I_2_b", RowType.CRITERIA),
        new RowMapping(1, 4, "A_I_2_c", RowType.CRITERIA),
        new RowMapping(1, 5, "A_I_2_d", RowType.CRITERIA),
        new RowMapping(1, 6, "A_II", RowType.SUBTOTAL),
        new RowMapping(1, 7, "A_II_1", RowType.SUBTOTAL),
        new RowMapping(1, 8, "A_II_1_a", RowType.CRITERIA),
        new RowMapping(1, 9, "A_II_1_b", RowType.CRITERIA),
        new RowMapping(1, 10, "A_II_1_c", RowType.CRITERIA),
        new RowMapping(1, 11, "A_II_2", RowType.SUBTOTAL),
        new RowMapping(1, 12, "A_II_2_a", RowType.CRITERIA),
        new RowMapping(1, 13, "A_II_2_b", RowType.CRITERIA),
        new RowMapping(1, 14, "A_II_3", RowType.SUBTOTAL),
        new RowMapping(1, 15, "A_II_3_a", RowType.CRITERIA),
        new RowMapping(1, 16, "A_II_3_b", RowType.CRITERIA),
        new RowMapping(1, 17, "A_II_4", RowType.SUBTOTAL),
        new RowMapping(1, 18, "A_II_4_a", RowType.CRITERIA),
        new RowMapping(1, 19, "A_II_4_b", RowType.CRITERIA),
        // Table 2
        new RowMapping(2, 0, "A_III", RowType.SUBTOTAL),
        new RowMapping(2, 1, "A_III_1", RowType.CRITERIA),
        new RowMapping(2, 2, "A_III_2", RowType.CRITERIA),
        new RowMapping(2, 3, "A_III_3", RowType.CRITERIA),
        new RowMapping(2, 4, "A_III_4", RowType.CRITERIA),
        new RowMapping(2, 5, "B", RowType.SUBTOTAL),
        new RowMapping(2, 6, "B_1", RowType.SUBTOTAL),
        new RowMapping(2, 7, "B_1_a", RowType.CRITERIA),
        new RowMapping(2, 8, "B_1_b", RowType.CRITERIA),
        new RowMapping(2, 9, "B_1_c", RowType.CRITERIA),
        new RowMapping(2, 10, "B_1_d", RowType.CRITERIA),
        new RowMapping(2, 11, "B_1_dd", RowType.CRITERIA),
        new RowMapping(2, 12, "B_1_e", RowType.CRITERIA),
        new RowMapping(2, 13, "B_2", RowType.SUBTOTAL),
        new RowMapping(2, 14, "B_2_a", RowType.CRITERIA),
        new RowMapping(2, 15, "B_2_b", RowType.CRITERIA),
        new RowMapping(2, 16, "B_2_c", RowType.CRITERIA),
        new RowMapping(2, 17, "B_2_d", RowType.CRITERIA),
        // Table 3
        new RowMapping(3, 0, "B_2_dd", RowType.CRITERIA),
        new RowMapping(3, 1, "B_2_e", RowType.CRITERIA),
        new RowMapping(3, 2, "B_3", RowType.SUBTOTAL),
        new RowMapping(3, 3, "B_3_a", RowType.CRITERIA),
        new RowMapping(3, 4, "B_3_b", RowType.CRITERIA),
        new RowMapping(3, 5, "B_3_c", RowType.CRITERIA),
        new RowMapping(3, 6, "B_3_d", RowType.CRITERIA),
        new RowMapping(3, 7, "B_3_dd", RowType.CRITERIA),
        new RowMapping(3, 8, "B_3_e", RowType.CRITERIA),
        new RowMapping(3, 9, "B_3_g", RowType.CRITERIA),
        new RowMapping(3, 10, "A_PLUS_B", RowType.SUBTOTAL),
        new RowMapping(3, 11, "C", RowType.SECTION_EMPTY),
        new RowMapping(3, 12, "C_I", RowType.SECTION_EMPTY),
        new RowMapping(3, 13, "C_I_1", RowType.CRITERIA),
        new RowMapping(3, 14, "C_I_2", RowType.CRITERIA),
        new RowMapping(3, 15, "C_I_3", RowType.CRITERIA),
        new RowMapping(3, 16, "C_I_4", RowType.CRITERIA),
        new RowMapping(3, 17, "C_II", RowType.SECTION_EMPTY),
        // Table 4
        new RowMapping(4, 0, "C_II_1", RowType.CRITERIA),
        new RowMapping(4, 1, "C_II_2", RowType.CRITERIA),
        new RowMapping(4, 2, "C_II_3", RowType.CRITERIA)
    );

    /**
     * Tạo file Word Mẫu 03 (.docx) từ template chính thức và nạp dữ liệu đánh giá
     */
    public byte[] generateM03Docx(Nq52Evaluation eval, Nq52EvaluationForm form) {
        return generateM03Docx(eval, form, Collections.emptyList());
    }

    public byte[] generateM03Docx(Nq52Evaluation eval, Nq52EvaluationForm form, List<Nq52DigitalSignature> signatures) {
        if (isLeaderTemplate(eval)) {
            return generateM02Docx(eval, form, signatures);
        }
        try {
            ClassPathResource templateResource = new ClassPathResource("templates/nq52/template_mau_03.docx");
            try (InputStream is = templateResource.getInputStream();
                 XWPFDocument doc = new XWPFDocument(is)) {

                // 1. Điền các trường thông tin chung và phần tổng hợp đánh giá kèm chữ ký số
                fillHeaderAndSummaryParagraphs(doc, eval, form, signatures);

                // 2. Điền điểm vào các bảng tiêu chí (Tables 0 đến 4)
                fillCriteriaTables(doc, eval, form);

                // 3. Đánh dấu kết quả xếp loại vào Table 5
                fillClassificationCheckbox(doc, eval, form);

                // 4. Xuất file dạng byte array
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                doc.write(out);
                return out.toByteArray();
            }
        } catch (Exception e) {
            log.error("Lỗi khi tạo file Word Mẫu 03 cho evaluation id={}", eval.getId(), e);
            throw new RuntimeException("Không thể tạo file Word Mẫu 03: " + e.getMessage(), e);
        }
    }

    private void fillHeaderAndSummaryParagraphs(XWPFDocument doc, Nq52Evaluation eval, Nq52EvaluationForm form, List<Nq52DigitalSignature> signatures) {
        boolean isContractLabor = eval.getUser() != null && eval.getUser().isContractLabor();
        boolean isManagementRole = eval.getUser() != null
                && (eval.getUser().isManagementPositionByPositionGroup() || eval.getUser().isBghByPositionGroup());
        String evalPeriod = "Kỳ đánh giá: Tháng " + eval.getEvaluationMonth() + " / Năm " + eval.getEvaluationYear();
        String teacherName = (isContractLabor ? "Họ và tên hợp đồng lao động: " : "Họ và tên viên chức: ") + eval.getTeacherNameSnapshot();
        String rawPosition = eval.getUser() != null
                ? eval.getUser().resolveDisplayPositionTitle()
                : (eval.getPositionTitle() != null && !eval.getPositionTitle().isBlank() ? eval.getPositionTitle().trim() : "Giáo viên");
        String position = "Chức vụ, chức danh: " + rawPosition;
        String professionalPosition = "Chức danh nghề nghiệp / Chức vụ: " + rawPosition;
        String unit = "Đơn vị công tác: " + eval.getWorkUnit() + " — Tổ chuyên môn: " + eval.getDepartmentNameSnapshot();

        Nq52DigitalSignature sigTeacher = null;
        Nq52DigitalSignature sigDeptLeader = null;
        Nq52DigitalSignature sigPrincipal = null;

        if (signatures != null) {
            for (Nq52DigitalSignature s : signatures) {
                if (s.getStatus() == Nq52SignatureStatus.VALID) {
                    if (s.getSigningRole() == Nq52SigningRole.TEACHER) sigTeacher = s;
                    else if (s.getSigningRole() == Nq52SigningRole.DEPT_LEADER) sigDeptLeader = s;
                    else if (s.getSigningRole() == Nq52SigningRole.PRINCIPAL) sigPrincipal = s;
                }
            }
        }

        BigDecimal finalScoreA = eval.getBghScoreA() != null ? eval.getBghScoreA() : (eval.getReviewerScoreA() != null ? eval.getReviewerScoreA() : eval.getSelfScoreA());
        BigDecimal finalScoreB = eval.getBghScoreB() != null ? eval.getBghScoreB() : (eval.getReviewerScoreB() != null ? eval.getReviewerScoreB() : eval.getSelfScoreB());
        BigDecimal finalTotal = eval.getBghTotalScore() != null ? eval.getBghTotalScore() : (eval.getReviewerTotalScore() != null ? eval.getReviewerTotalScore() : eval.getSelfTotalScore());
        BigDecimal finalCPlus = eval.getBghScoreCPlus() != null ? eval.getBghScoreCPlus() : (eval.getReviewerScoreCPlus() != null ? eval.getReviewerScoreCPlus() : eval.getSelfScoreCPlus());
        BigDecimal finalCMinus = eval.getBghScoreCMinus() != null ? eval.getBghScoreCMinus() : (eval.getReviewerScoreCMinus() != null ? eval.getReviewerScoreCMinus() : eval.getSelfScoreCMinus());

        String scoreAStr = "Điểm tiêu chí chung: " + formatScore(finalScoreA) + " điểm";
        String scoreBStr = "Điểm tiêu chí kết quả thực hiện nhiệm vụ: " + formatScore(finalScoreB) + " điểm";
        String totalScoreStr = "Tổng điểm theo dõi, đánh giá chính thức: " + formatScore(finalTotal) + " điểm";

        String cPlusStr = "Tổng điểm cộng (nếu có): " + (finalCPlus != null && finalCPlus.compareTo(BigDecimal.ZERO) > 0 ? ("+" + formatScore(finalCPlus)) : "0") + " điểm";
        String cMinusStr = "Tổng điểm trừ (nếu có): " + (finalCMinus != null && finalCMinus.compareTo(BigDecimal.ZERO) > 0 ? ("-" + formatScore(finalCMinus)) : "0") + " điểm";

        String strengths = "Ưu điểm: " + (eval.getStrengths() != null && !eval.getStrengths().isBlank() ? eval.getStrengths() : "Hoàn thành tốt nhiệm vụ giảng dạy và công tác được giao.");
        String weaknesses = "Hạn chế, khuyết điểm: " + (eval.getWeaknesses() != null && !eval.getWeaknesses().isBlank() ? eval.getWeaknesses() : "Không");

        ZoneId vnZone = ZoneId.of("Asia/Ho_Chi_Minh");
        LocalDate todayVn = LocalDate.now(vnZone);

        // 1. Ngày ký của Giáo viên (P37 - phía trên "NGƯỜI TỰ ĐÁNH GIÁ")
        LocalDate teacherDate = todayVn;
        if (sigTeacher != null && sigTeacher.getSignedAt() != null) {
            teacherDate = sigTeacher.getSignedAt().atZone(vnZone).toLocalDate();
        } else if (eval.getSubmittedAt() != null) {
            teacherDate = eval.getSubmittedAt().atZone(vnZone).toLocalDate();
        }
        String teacherDateLine = "Cẩm Lệ, ngày " + String.format("%02d", teacherDate.getDayOfMonth())
                + " tháng " + String.format("%02d", teacherDate.getMonthValue())
                + " năm " + teacherDate.getYear();

        // 2. Ngày ký của Tổ trưởng (P52 - phía trên "NGƯỜI CÓ THẨM QUYỀN QUẢN LÝ TRỰC TIẾP ĐÁNH GIÁ")
        String reviewerDateLine;
        if (sigDeptLeader != null && sigDeptLeader.getSignedAt() != null) {
            LocalDate revDate = sigDeptLeader.getSignedAt().atZone(vnZone).toLocalDate();
            reviewerDateLine = "Cẩm Lệ, ngày " + String.format("%02d", revDate.getDayOfMonth())
                    + " tháng " + String.format("%02d", revDate.getMonthValue())
                    + " năm " + revDate.getYear();
        } else if (eval.getReviewedAt() != null) {
            LocalDate revDate = eval.getReviewedAt().atZone(vnZone).toLocalDate();
            reviewerDateLine = "Cẩm Lệ, ngày " + String.format("%02d", revDate.getDayOfMonth())
                    + " tháng " + String.format("%02d", revDate.getMonthValue())
                    + " năm " + revDate.getYear();
        } else {
            reviewerDateLine = "Cẩm Lệ, ngày    tháng " + String.format("%02d", eval.getEvaluationMonth()) + " năm " + eval.getEvaluationYear();
        }

        // 3. Ngày ký của Ban Giám Hiệu (P66 - phía trên "THỦ TRƯỞNG ĐƠN VỊ")
        String bghDateLine;
        if (sigPrincipal != null && sigPrincipal.getSignedAt() != null) {
            LocalDate bghDate = sigPrincipal.getSignedAt().atZone(vnZone).toLocalDate();
            bghDateLine = "Cẩm Lệ, ngày " + String.format("%02d", bghDate.getDayOfMonth())
                    + " tháng " + String.format("%02d", bghDate.getMonthValue())
                    + " năm " + bghDate.getYear();
        } else if (eval.getBghReviewedAt() != null) {
            LocalDate bghDate = eval.getBghReviewedAt().atZone(vnZone).toLocalDate();
            bghDateLine = "Cẩm Lệ, ngày " + String.format("%02d", bghDate.getDayOfMonth())
                    + " tháng " + String.format("%02d", bghDate.getMonthValue())
                    + " năm " + bghDate.getYear();
        } else {
            bghDateLine = "Cẩm Lệ, ngày     tháng " + String.format("%02d", eval.getEvaluationMonth()) + " năm " + eval.getEvaluationYear();
        }

        // 4. Ngày ở tiêu đề đầu văn bản (P8) dưới "Độc lập – Tự do – Hạnh phúc":
        // Luôn là ngày giáo viên đánh giá và ký số (hoặc ngày nộp phiếu)
        String headerDateLine = teacherDateLine;

        for (int i = 0; i < doc.getParagraphs().size(); i++) {
            XWPFParagraph p = doc.getParagraphs().get(i);
            String text = p.getText();

            if (isContractLabor && text.contains("không giữ chức vụ quản lý")) {
                int pos = doc.getPosOfParagraph(p);
                if (pos >= 0) {
                    doc.removeBodyElement(pos);
                    i--;
                } else {
                    replaceParagraphText(p, "", false, false, p.getAlignment());
                }
                continue;
            } else if (!isContractLabor && isManagementRole && text.contains("không giữ chức vụ quản lý")) {
                replaceParagraphText(p, "(Dành cho viên chức giữ chức vụ quản lý)", false, true, p.getAlignment());
            } else if (isContractLabor && text.contains("PHIẾU THEO DÕI, ĐÁNH GIÁ, XẾP LOẠI CHẤT LƯỢNG VIÊN CHỨC")) {
                replaceParagraphText(p, text.replace("VIÊN CHỨC", "HỢP ĐỒNG LAO ĐỘNG"), true, false, p.getAlignment());
            } else if (isContractLabor && text.contains("KẾT QUẢ THEO DÕI, ĐÁNH GIÁ VIÊN CHỨC")) {
                replaceParagraphText(p, text.replace("VIÊN CHỨC", "HỢP ĐỒNG LAO ĐỘNG"), true, false, p.getAlignment());
            } else if (text.contains("Kỳ đánh giá: Tháng")) {
                replaceParagraphText(p, evalPeriod, false, false, ParagraphAlignment.CENTER);
            } else if (text.startsWith("Họ và tên:") || text.startsWith("Họ và tên viên chức:")) {
                replaceParagraphText(p, teacherName, false, false, ParagraphAlignment.LEFT);
            } else if (text.startsWith("Chức danh nghề nghiệp / Chức vụ:") || text.startsWith("Chức danh nghề nghiệp/Chức vụ:")) {
                replaceParagraphText(p, professionalPosition, false, false, ParagraphAlignment.LEFT);
            } else if (text.startsWith("Chức vụ, chức danh:")) {
                replaceParagraphText(p, position, false, false, ParagraphAlignment.LEFT);
            } else if (text.startsWith("Đơn vị công tác:")) {
                replaceParagraphText(p, unit, false, false, ParagraphAlignment.LEFT);
            } else if (text.startsWith("Điểm tiêu chí chung:")) {
                replaceParagraphText(p, scoreAStr, false, false, ParagraphAlignment.LEFT);
            } else if (text.startsWith("Điểm tiêu chí kết quả thực hiện nhiệm vụ:")) {
                replaceParagraphText(p, scoreBStr, false, false, ParagraphAlignment.LEFT);
            } else if (text.startsWith("Tổng điểm theo dõi, đánh giá chính thức:")) {
                replaceParagraphText(p, totalScoreStr, true, false, ParagraphAlignment.LEFT);
            } else if (text.startsWith("Tổng điểm cộng (nếu có):")) {
                replaceParagraphText(p, cPlusStr, false, false, ParagraphAlignment.LEFT);
            } else if (text.startsWith("Tổng điểm trừ (nếu có):")) {
                replaceParagraphText(p, cMinusStr, false, false, ParagraphAlignment.LEFT);
            } else if (text.startsWith("Ưu điểm:")) {
                replaceParagraphText(p, strengths, false, false, ParagraphAlignment.LEFT);
            } else if (text.startsWith("Hạn chế, khuyết điểm:")) {
                replaceParagraphText(p, weaknesses, false, false, ParagraphAlignment.LEFT);
            } else if (text.contains("Cẩm Lệ, ngày") && (text.contains("năm 2026") || text.contains("năm 20") || text.contains("tháng"))) {
                if (i < 15) {
                    replaceParagraphText(p, headerDateLine, false, true, p.getAlignment());
                } else {
                    String nextText = "";
                    for (int k = i + 1; k < Math.min(i + 4, doc.getParagraphs().size()); k++) {
                        String t = doc.getParagraphs().get(k).getText().trim();
                        if (!t.isEmpty()) {
                            nextText = t;
                            break;
                        }
                    }
                    if (nextText.contains("NGƯỜI TỰ ĐÁNH GIÁ")) {
                        replaceParagraphText(p, teacherDateLine, false, true, p.getAlignment());
                    } else if (nextText.contains("NGƯỜI CÓ THẨM QUYỀN") || nextText.contains("QUẢN LÝ TRỰC TIẾP")) {
                        replaceParagraphText(p, reviewerDateLine, false, true, p.getAlignment());
                    } else if (nextText.contains("THỦ TRƯỞNG ĐƠN VỊ") || nextText.contains("HIỆU TRƯỞNG")) {
                        replaceParagraphText(p, bghDateLine, false, true, p.getAlignment());
                    } else {
                        replaceParagraphText(p, headerDateLine, false, true, p.getAlignment());
                    }
                }
            } else if (text.contains("NHẬN XÉT, ĐÁNH GIÁ") && text.contains("ĐƠN VỊ TRỰC TIẾP SỬ DỤNG")) {
                if (isContractLabor && text.contains("VIÊN CHỨC")) {
                    replaceParagraphText(p, text.replace("VIÊN CHỨC", "HỢP ĐỒNG LAO ĐỘNG"), true, false, p.getAlignment());
                }
                String revNotes = eval.getReviewerNotes();
                if ((revNotes == null || revNotes.isBlank()) && form != null) {
                    revNotes = form.getReviewerNotes();
                }
                fillReviewerNotes(doc, i, revNotes);
            } else if (text.contains("* Đề xuất mức xếp loại chất lượng:")) {
                String revClass = eval.getReviewerClassification();
                if ((revClass == null || revClass.isBlank()) && form != null) {
                    revClass = form.getReviewerClassification();
                }
                if ((revClass == null || revClass.isBlank()) && eval.getReviewerTotalScore() != null && eval.getReviewerTotalScore().compareTo(BigDecimal.ZERO) > 0) {
                    revClass = Nq52CriteriaCatalog.determineClassification(eval.getReviewerTotalScore());
                }
                if (revClass != null && !revClass.isBlank()) {
                    replaceParagraphRun(p, "* Đề xuất mức xếp loại chất lượng: " + revClass, true, false, 14, "000000", ParagraphAlignment.LEFT, 994, 0);
                } else {
                    replaceParagraphRun(p, "* Đề xuất mức xếp loại chất lượng: ..............................................................", false, false, 14, "000000", ParagraphAlignment.LEFT, 994, 0);
                }
            } else if (text.trim().startsWith("Xếp loại:") || (text.contains("Xếp loại:") && (text.contains("…") || text.contains("...")))) {
                String bghClass = eval.getBghClassification();
                if ((bghClass == null || bghClass.isBlank()) && form != null) {
                    bghClass = form.getBghClassification();
                }
                if ((bghClass == null || bghClass.isBlank()) && eval.getBghTotalScore() != null && eval.getBghTotalScore().compareTo(BigDecimal.ZERO) > 0) {
                    bghClass = Nq52CriteriaCatalog.determineClassification(eval.getBghTotalScore());
                }
                if (bghClass != null && !bghClass.isBlank()) {
                    replaceParagraphRun(p, "Xếp loại: " + bghClass.trim(), true, false, 14, "000000", ParagraphAlignment.LEFT, 994, 0);
                } else {
                    replaceParagraphRun(p, "Xếp loại: ………………………………………………………………………….", false, false, 14, "000000", ParagraphAlignment.LEFT, 994, 0);
                }
            } else if (text.contains("NGƯỜI TỰ ĐÁNH GIÁ")) {
                insertTeacherSignatureBlock(doc, i, eval.getTeacherNameSnapshot(), sigTeacher);
            } else if (text.contains("NGƯỜI CÓ THẨM QUYỀN QUẢN LÝ TRỰC TIẾP ĐÁNH GIÁ")) {
                insertReviewerSignatureBlock(doc, i, eval.getReviewerNameSnapshot(), sigDeptLeader);
            } else if (text.contains("THỦ TRƯỞNG ĐƠN VỊ")) {
                String bghSignerName = (eval.getBghReviewer() != null && eval.getBghReviewer().getFullName() != null && !eval.getBghReviewer().getFullName().isBlank())
                        ? eval.getBghReviewer().getFullName()
                        : ((eval.getBghReviewerNameSnapshot() != null && !eval.getBghReviewerNameSnapshot().isBlank()
                                && !"Ban Giám Hiệu".equalsIgnoreCase(eval.getBghReviewerNameSnapshot().trim()))
                                ? eval.getBghReviewerNameSnapshot()
                                : null);
                insertPrincipalSignatureBlock(doc, i, bghSignerName, sigPrincipal);
            }
        }
    }

    private void fillCriteriaTables(XWPFDocument doc, Nq52Evaluation eval, Nq52EvaluationForm form) {
        List<XWPFTable> tables = doc.getTables();
        if (tables.size() < 5) {
            log.warn("Document contains less than 5 tables, skipping criteria table filling");
            return;
        }

        Map<String, Double> selfScores = form.getSelfScores();
        Map<String, Double> revScores = form.getReviewerScores();
        Map<String, Double> bghScores = form.getBghScores();
        Map<String, String> explanations = form.getExplanations();
        boolean hasReviewer = eval.getStatus() == Nq52Status.REVIEWED || form.hasReviewerData();
        boolean hasBgh = eval.getStatus() == Nq52Status.COUNCIL_REVIEWED || form.hasBghData() || eval.getBghTotalScore() != null;

        for (RowMapping rm : ROW_MAPPINGS) {
            if (rm.tableIdx() >= tables.size()) continue;
            XWPFTable tbl = tables.get(rm.tableIdx());
            if (rm.rowIdx() >= tbl.getRows().size()) continue;
            XWPFTableRow row = tbl.getRow(rm.rowIdx());
            List<XWPFTableCell> cells = row.getTableCells();
            if (cells.size() < 4) continue;

            XWPFTableCell cellSelf = cells.get(3);
            XWPFTableCell cellRev = cells.size() > 4 ? cells.get(4) : null;
            XWPFTableCell cellBgh = cells.size() > 5 ? cells.get(5) : null;
            XWPFTableCell cellNote = cells.size() > 6 ? cells.get(6) : null;

            switch (rm.type()) {
                case HEADER:
                    break;

                case SECTION_EMPTY:
                    // Dòng C, C.I, C.II: Không hiển thị số điểm
                    setCellText(cellSelf, "", false, ParagraphAlignment.CENTER);
                    if (cellRev != null) setCellText(cellRev, "", false, ParagraphAlignment.CENTER);
                    if (cellBgh != null) setCellText(cellBgh, "", false, ParagraphAlignment.CENTER);
                    break;

                case SUBTOTAL:
                    Double selfSubtotal = getSubtotalValue(rm.key(), form, eval);
                    if (selfSubtotal != null && (selfSubtotal > 0 || hasSelfScoredSection(rm.key(), form))) {
                        setCellText(cellSelf, formatScore(selfSubtotal), true, ParagraphAlignment.CENTER);
                    } else {
                        setCellText(cellSelf, "", false, ParagraphAlignment.CENTER);
                    }
                    if (cellRev != null) {
                        if (hasReviewer) {
                            Double revSubtotal = getReviewerSubtotalValue(rm.key(), form, eval);
                            if (revSubtotal != null && (revSubtotal > 0 || hasReviewerScoredSection(rm.key(), form))) {
                                setCellText(cellRev, formatScore(revSubtotal), true, ParagraphAlignment.CENTER);
                            } else {
                                setCellText(cellRev, "", false, ParagraphAlignment.CENTER);
                            }
                        } else {
                            setCellText(cellRev, "-", false, ParagraphAlignment.CENTER);
                        }
                    }
                    if (cellBgh != null) {
                        if (hasBgh) {
                            Double bghSubtotal = getBghSubtotalValue(rm.key(), form, eval);
                            if (bghSubtotal != null && (bghSubtotal > 0 || hasBghScoredSection(rm.key(), form))) {
                                setCellText(cellBgh, formatScore(bghSubtotal), true, ParagraphAlignment.CENTER);
                            } else {
                                setCellText(cellBgh, "", false, ParagraphAlignment.CENTER);
                            }
                        } else {
                            setCellText(cellBgh, "-", false, ParagraphAlignment.CENTER);
                        }
                    }
                    break;

                case CRITERIA:
                    String k = rm.key();
                    Double sVal = null;
                    boolean isSelectedSelfB = false;

                    // Xử lý nhóm chọn radio B1, B2, B3
                    if (k.startsWith("B_1_")) {
                        isSelectedSelfB = isOptionMatch(k, "B_1_", form.getSelectedB1());
                        if (isSelectedSelfB) sVal = getBScore(k);
                    } else if (k.startsWith("B_2_")) {
                        isSelectedSelfB = isOptionMatch(k, "B_2_", form.getSelectedB2());
                        if (isSelectedSelfB) sVal = getBScore(k);
                    } else if (k.startsWith("B_3_")) {
                        isSelectedSelfB = isOptionMatch(k, "B_3_", form.getSelectedB3());
                        if (isSelectedSelfB) sVal = getBScore(k);
                    } else if (selfScores != null && selfScores.containsKey(k)) {
                        sVal = selfScores.get(k);
                    }

                    if (sVal != null && (sVal > 0 || (selfScores != null && selfScores.containsKey(k)) || isSelectedSelfB)) {
                        setCellText(cellSelf, formatScore(sVal), false, ParagraphAlignment.CENTER);
                    } else {
                        setCellText(cellSelf, "", false, ParagraphAlignment.CENTER);
                    }

                    // Điểm Tổ trưởng
                    if (cellRev != null) {
                        Double rVal = null;
                        boolean isSelectedRevB = false;
                        if (hasReviewer) {
                            if (k.startsWith("B_1_")) {
                                isSelectedRevB = isOptionMatch(k, "B_1_", form.getReviewerSelectedB1());
                                if (isSelectedRevB) rVal = getBScore(k);
                            } else if (k.startsWith("B_2_")) {
                                isSelectedRevB = isOptionMatch(k, "B_2_", form.getReviewerSelectedB2());
                                if (isSelectedRevB) rVal = getBScore(k);
                            } else if (k.startsWith("B_3_")) {
                                isSelectedRevB = isOptionMatch(k, "B_3_", form.getReviewerSelectedB3());
                                if (isSelectedRevB) rVal = getBScore(k);
                            } else if (revScores != null && revScores.containsKey(k)) {
                                rVal = revScores.get(k);
                            }
                        }

                        if (rVal != null && (rVal > 0 || (revScores != null && revScores.containsKey(k)) || isSelectedRevB)) {
                            setCellText(cellRev, formatScore(rVal), false, ParagraphAlignment.CENTER);
                        } else {
                            setCellText(cellRev, hasReviewer ? "" : "-", false, ParagraphAlignment.CENTER);
                        }
                    }

                    // Điểm Hội đồng thi đua, khen thưởng (Ban Giám Hiệu)
                    if (cellBgh != null) {
                        Double bVal = null;
                        boolean isSelectedBghB = false;
                        if (hasBgh) {
                            if (k.startsWith("B_1_")) {
                                isSelectedBghB = isOptionMatch(k, "B_1_", form.getBghSelectedB1());
                                if (isSelectedBghB) bVal = getBScore(k);
                            } else if (k.startsWith("B_2_")) {
                                isSelectedBghB = isOptionMatch(k, "B_2_", form.getBghSelectedB2());
                                if (isSelectedBghB) bVal = getBScore(k);
                            } else if (k.startsWith("B_3_")) {
                                isSelectedBghB = isOptionMatch(k, "B_3_", form.getBghSelectedB3());
                                if (isSelectedBghB) bVal = getBScore(k);
                            } else if (bghScores != null && bghScores.containsKey(k)) {
                                bVal = bghScores.get(k);
                            }
                        }

                        if (bVal != null && (bVal > 0 || (bghScores != null && bghScores.containsKey(k)) || isSelectedBghB)) {
                            setCellText(cellBgh, formatScore(bVal), false, ParagraphAlignment.CENTER);
                        } else {
                            setCellText(cellBgh, hasBgh ? "" : "-", false, ParagraphAlignment.CENTER);
                        }
                    }

                    // Giải trình
                    if (cellNote != null && explanations != null && explanations.containsKey(k)) {
                        String exp = explanations.get(k);
                        if (exp != null && !exp.isBlank()) {
                            setCellText(cellNote, exp, false, ParagraphAlignment.LEFT);
                        }
                    }
                    break;
            }
        }
    }

    private boolean hasSelfScoredSection(String key, Nq52EvaluationForm form) {
        if (form == null || form.getSelfScores() == null) return false;
        Map<String, Double> s = form.getSelfScores();
        return switch (key) {
            case "A" -> hasSelfScoredSection("A_I", form) || hasSelfScoredSection("A_II", form) || hasSelfScoredSection("A_III", form);
            case "A_I" -> hasSelfScoredSection("A_I_1", form) || hasSelfScoredSection("A_I_2", form);
            case "A_I_1" -> s.containsKey("A_I_1_a") || s.containsKey("A_I_1_b") || s.containsKey("A_I_1_c") || s.containsKey("A_I_1_d") || s.containsKey("A_I_1_dd") || s.containsKey("A_I_1_e") || s.containsKey("A_I_1_ee") || s.containsKey("A_I_1_g");
            case "A_I_2" -> s.containsKey("A_I_2_a") || s.containsKey("A_I_2_b") || s.containsKey("A_I_2_c") || s.containsKey("A_I_2_d");
            case "A_II" -> hasSelfScoredSection("A_II_1", form) || hasSelfScoredSection("A_II_2", form) || hasSelfScoredSection("A_II_3", form) || hasSelfScoredSection("A_II_4", form);
            case "A_II_1" -> s.containsKey("A_II_1_a") || s.containsKey("A_II_1_b") || s.containsKey("A_II_1_c");
            case "A_II_2" -> s.containsKey("A_II_2_a") || s.containsKey("A_II_2_b");
            case "A_II_3" -> s.containsKey("A_II_3_a") || s.containsKey("A_II_3_b");
            case "A_II_4" -> s.containsKey("A_II_4_a") || s.containsKey("A_II_4_b");
            case "A_III" -> s.containsKey("A_III_1") || s.containsKey("A_III_2") || s.containsKey("A_III_3") || s.containsKey("A_III_4");
            case "B" -> form.getSelectedB1() != null || form.getSelectedB2() != null || form.getSelectedB3() != null;
            case "B_1" -> form.getSelectedB1() != null;
            case "B_2" -> form.getSelectedB2() != null;
            case "B_3" -> form.getSelectedB3() != null;
            case "A_PLUS_B" -> hasSelfScoredSection("A", form) || hasSelfScoredSection("B", form);
            default -> false;
        };
    }

    private boolean hasReviewerScoredSection(String key, Nq52EvaluationForm form) {
        if (form == null || form.getReviewerScores() == null) return false;
        Map<String, Double> r = form.getReviewerScores();
        return switch (key) {
            case "A" -> hasReviewerScoredSection("A_I", form) || hasReviewerScoredSection("A_II", form) || hasReviewerScoredSection("A_III", form);
            case "A_I" -> hasReviewerScoredSection("A_I_1", form) || hasReviewerScoredSection("A_I_2", form);
            case "A_I_1" -> r.containsKey("A_I_1_a") || r.containsKey("A_I_1_b") || r.containsKey("A_I_1_c") || r.containsKey("A_I_1_d") || r.containsKey("A_I_1_dd") || r.containsKey("A_I_1_e") || r.containsKey("A_I_1_ee") || r.containsKey("A_I_1_g");
            case "A_I_2" -> r.containsKey("A_I_2_a") || r.containsKey("A_I_2_b") || r.containsKey("A_I_2_c") || r.containsKey("A_I_2_d");
            case "A_II" -> hasReviewerScoredSection("A_II_1", form) || hasReviewerScoredSection("A_II_2", form) || hasReviewerScoredSection("A_II_3", form) || hasReviewerScoredSection("A_II_4", form);
            case "A_II_1" -> r.containsKey("A_II_1_a") || r.containsKey("A_II_1_b") || r.containsKey("A_II_1_c");
            case "A_II_2" -> r.containsKey("A_II_2_a") || r.containsKey("A_II_2_b");
            case "A_II_3" -> r.containsKey("A_II_3_a") || r.containsKey("A_II_3_b");
            case "A_II_4" -> r.containsKey("A_II_4_a") || r.containsKey("A_II_4_b");
            case "A_III" -> r.containsKey("A_III_1") || r.containsKey("A_III_2") || r.containsKey("A_III_3") || r.containsKey("A_III_4");
            case "B" -> form.getReviewerSelectedB1() != null || form.getReviewerSelectedB2() != null || form.getReviewerSelectedB3() != null;
            case "B_1" -> form.getReviewerSelectedB1() != null;
            case "B_2" -> form.getReviewerSelectedB2() != null;
            case "B_3" -> form.getReviewerSelectedB3() != null;
            case "A_PLUS_B" -> hasReviewerScoredSection("A", form) || hasReviewerScoredSection("B", form);
            default -> false;
        };
    }

    private boolean isOptionMatch(String rowKey, String prefix, String selected) {
        if (selected == null || rowKey == null) return false;
        if (rowKey.equals(selected)) return true;
        if (rowKey.equals(prefix + selected)) return true;
        String normSelected = selected.startsWith(prefix) ? selected.substring(prefix.length()) : selected;
        String normRowKey = rowKey.startsWith(prefix) ? rowKey.substring(prefix.length()) : rowKey;
        return normRowKey.equals(normSelected);
    }

    private void fillClassificationCheckbox(XWPFDocument doc, Nq52Evaluation eval, Nq52EvaluationForm form) {
        if (doc.getTables().size() < 6) return;
        XWPFTable t5 = doc.getTables().get(5);
        if (t5.getRows().isEmpty()) return;
        XWPFTableRow r = t5.getRow(0);
        List<XWPFTableCell> cells = r.getTableCells();
        if (cells.size() < 7) return;

        // Xóa dấu X cũ trong p[0] của 4 ô xếp loại (Cell 0, 2, 4, 6) và các ô đệm (Cell 1, 3, 5)
        for (int cIdx : new int[]{0, 2, 4, 6}) {
            if (cIdx < cells.size()) {
                clearParagraphRuns(cells.get(cIdx), 0);
            }
        }
        for (int spacerIdx : new int[]{1, 3, 5}) {
            if (spacerIdx < cells.size()) {
                clearCell(cells.get(spacerIdx));
            }
        }

        // 1. CỐ ĐỊNH THEO DỮ LIỆU CỦA GIÁO VIÊN TỰ ĐÁNH GIÁ:
        // Dấu X tại Bảng 5 (mục "1. Tự đề xuất xếp loại mức chất lượng") hoàn toàn phụ thuộc
        // vào dữ liệu tự đánh giá của cá nhân người giáo viên, luôn giữ giá trị cố định theo dữ liệu
        // giáo viên nhập, gửi và ký số. TUYỆT ĐỐI KHÔNG THAY ĐỔI khi tổ trưởng và ban giám hiệu đánh giá ký số.
        String selfClass = eval.getSelfClassification();
        if ((selfClass == null || selfClass.isBlank()) && form != null) {
            selfClass = form.getSelfClassification();
        }

        // 2. Nếu giáo viên chưa có chuỗi xếp loại rõ ràng, tự động tính toán cố định từ tổng điểm tự chấm của giáo viên (selfTotalScore)
        if (selfClass == null || selfClass.isBlank()) {
            BigDecimal selfScore = eval.getSelfTotalScore();
            if ((selfScore == null || selfScore.compareTo(BigDecimal.ZERO) <= 0) && form != null && form.getSelfTotalScore() > 0) {
                selfScore = BigDecimal.valueOf(form.getSelfTotalScore());
            }
            if (selfScore != null && selfScore.compareTo(BigDecimal.ZERO) > 0) {
                selfClass = Nq52CriteriaCatalog.determineClassification(selfScore);
            }
        }

        // 3. Nếu chưa có dữ liệu tự chấm hoặc chưa chọn, mặc định mức tự đề xuất là "Hoàn thành nhiệm vụ" (Cell 4)
        // LƯU Ý BẮT BUỘC: Tuyệt đối không fallback sang reviewerClassification hay bghClassification,
        // cũng như không phụ thuộc vào reviewerTotalScore hay bghTotalScore vì bảng này là phần "Tự đề xuất" của giáo viên.
        if (selfClass == null || selfClass.isBlank()) {
            selfClass = "Hoàn thành nhiệm vụ";
        }
        selfClass = selfClass.trim().toLowerCase();

        // Cell 0: Hoàn thành xuất sắc nhiệm vụ (Từ 90 điểm trở lên)
        // Cell 2: Hoàn thành tốt nhiệm vụ (Từ 70 điểm đến dưới 90 điểm)
        // Cell 4: Hoàn thành nhiệm vụ (Từ 50 điểm đến dưới 70 điểm)
        // Cell 6: Không hoàn thành nhiệm vụ (Dưới 50 điểm)
        // Lưu ý: Cell 1, 3, 5 là các cột khoảng cách (spacer) giữa các khung
        int targetCellIdx = -1;
        if (selfClass.contains("xuất sắc")) {
            targetCellIdx = 0;
        } else if (selfClass.contains("không hoàn thành")) {
            targetCellIdx = 6;
        } else if (selfClass.contains("tốt")) {
            targetCellIdx = 2;
        } else if (selfClass.contains("hoàn thành")) {
            targetCellIdx = 4;
        }

        if (targetCellIdx >= 0 && targetCellIdx < cells.size()) {
            XWPFTableCell cell = cells.get(targetCellIdx);
            if (!cell.getParagraphs().isEmpty()) {
                XWPFParagraph p0 = cell.getParagraphs().get(0);
                while (!p0.getRuns().isEmpty()) {
                    p0.removeRun(0);
                }
                if (p0.getCTP().getPPr() != null && p0.getCTP().getPPr().getSpacing() != null) {
                    CTSpacing sp = p0.getCTP().getPPr().getSpacing();
                    if (sp.isSetBefore()) sp.unsetBefore();
                    if (sp.isSetAfter()) sp.unsetAfter();
                    if (sp.isSetLine()) sp.unsetLine();
                    if (sp.isSetLineRule()) sp.unsetLineRule();
                }
                p0.setAlignment(ParagraphAlignment.CENTER);
                p0.setIndentationLeft(0);
                p0.setIndentationRight(0);
                p0.setIndentationFirstLine(0);
                p0.setIndentationHanging(0);
                XWPFRun run = p0.createRun();
                run.setText("X");
                run.setFontFamily("Times New Roman");
                run.setFontSize(14);
                run.setBold(true);
                run.setColor("000000");
            }
        }
    }

    private void clearParagraphRuns(XWPFTableCell cell, int paraIdx) {
        if (cell != null && cell.getParagraphs().size() > paraIdx) {
            XWPFParagraph p = cell.getParagraphs().get(paraIdx);
            while (!p.getRuns().isEmpty()) {
                p.removeRun(0);
            }
        }
    }

    private void clearCell(XWPFTableCell cell) {
        if (cell != null) {
            for (XWPFParagraph p : cell.getParagraphs()) {
                while (!p.getRuns().isEmpty()) {
                    p.removeRun(0);
                }
            }
        }
    }

    private Double getSubtotalValue(String key, Nq52EvaluationForm form, Nq52Evaluation eval) {
        return switch (key) {
            case "A" -> Double.valueOf(form.getSelfScoreA());
            case "A_I" -> Double.valueOf(form.getSelfScoreAi());
            case "A_I_1" -> Double.valueOf(form.getSelfScoreAi1());
            case "A_I_2" -> Double.valueOf(form.getSelfScoreAi2());
            case "A_II" -> Double.valueOf(form.getSelfScoreAii());
            case "A_II_1" -> Double.valueOf(form.getSelfScoreAii1());
            case "A_II_2" -> Double.valueOf(form.getSelfScoreAii2());
            case "A_II_3" -> Double.valueOf(form.getSelfScoreAii3());
            case "A_II_4" -> Double.valueOf(form.getSelfScoreAii4());
            case "A_III" -> Double.valueOf(form.getSelfScoreAiii());
            case "B" -> Double.valueOf(form.getSelfScoreB());
            case "B_1" -> Double.valueOf(form.getSelfScoreB1());
            case "B_2" -> Double.valueOf(form.getSelfScoreB2());
            case "B_3" -> Double.valueOf(form.getSelfScoreB3());
            case "A_PLUS_B" -> Double.valueOf(form.getSelfScoreAb());
            default -> null;
        };
    }

    private Double getReviewerSubtotalValue(String key, Nq52EvaluationForm form, Nq52Evaluation eval) {
        if (!form.hasReviewerData() && eval.getStatus() != Nq52Status.REVIEWED) {
            return null;
        }
        return switch (key) {
            case "A" -> form.getReviewerScoreA();
            case "A_I" -> form.getReviewerScoreAi();
            case "A_I_1" -> form.getReviewerScoreAi1();
            case "A_I_2" -> form.getReviewerScoreAi2();
            case "A_II" -> form.getReviewerScoreAii();
            case "A_II_1" -> form.getReviewerScoreAii1();
            case "A_II_2" -> form.getReviewerScoreAii2();
            case "A_II_3" -> form.getReviewerScoreAii3();
            case "A_II_4" -> form.getReviewerScoreAii4();
            case "A_III" -> form.getReviewerScoreAiii();
            case "B" -> form.getReviewerScoreB();
            case "B_1" -> form.getReviewerScoreB1();
            case "B_2" -> form.getReviewerScoreB2();
            case "B_3" -> form.getReviewerScoreB3();
            case "A_PLUS_B" -> form.getReviewerScoreAb();
            default -> null;
        };
    }

    private Double getBghSubtotalValue(String key, Nq52EvaluationForm form, Nq52Evaluation eval) {
        if (!form.hasBghData() && eval.getStatus() != Nq52Status.COUNCIL_REVIEWED && eval.getBghTotalScore() == null) {
            return null;
        }
        return switch (key) {
            case "A" -> form.getBghScoreA();
            case "A_I" -> form.getBghScoreAi();
            case "A_I_1" -> form.getBghScoreAi1();
            case "A_I_2" -> form.getBghScoreAi2();
            case "A_II" -> form.getBghScoreAii();
            case "A_II_1" -> form.getBghScoreAii1();
            case "A_II_2" -> form.getBghScoreAii2();
            case "A_II_3" -> form.getBghScoreAii3();
            case "A_II_4" -> form.getBghScoreAii4();
            case "A_III" -> form.getBghScoreAiii();
            case "B" -> form.getBghScoreB();
            case "B_1" -> form.getBghScoreB1();
            case "B_2" -> form.getBghScoreB2();
            case "B_3" -> form.getBghScoreB3();
            case "A_PLUS_B" -> form.getBghScoreAb();
            default -> null;
        };
    }

    private boolean hasBghScoredSection(String key, Nq52EvaluationForm form) {
        if (form == null || form.getBghScores() == null) return false;
        Map<String, Double> b = form.getBghScores();
        return switch (key) {
            case "A" -> hasBghScoredSection("A_I", form) || hasBghScoredSection("A_II", form) || hasBghScoredSection("A_III", form);
            case "A_I" -> hasBghScoredSection("A_I_1", form) || hasBghScoredSection("A_I_2", form);
            case "A_I_1" -> b.containsKey("A_I_1_a") || b.containsKey("A_I_1_b") || b.containsKey("A_I_1_c") || b.containsKey("A_I_1_d") || b.containsKey("A_I_1_dd") || b.containsKey("A_I_1_e") || b.containsKey("A_I_1_ee") || b.containsKey("A_I_1_g");
            case "A_I_2" -> b.containsKey("A_I_2_a") || b.containsKey("A_I_2_b") || b.containsKey("A_I_2_c") || b.containsKey("A_I_2_d");
            case "A_II" -> hasBghScoredSection("A_II_1", form) || hasBghScoredSection("A_II_2", form) || hasBghScoredSection("A_II_3", form) || hasBghScoredSection("A_II_4", form);
            case "A_II_1" -> b.containsKey("A_II_1_a") || b.containsKey("A_II_1_b") || b.containsKey("A_II_1_c");
            case "A_II_2" -> b.containsKey("A_II_2_a") || b.containsKey("A_II_2_b");
            case "A_II_3" -> b.containsKey("A_II_3_a") || b.containsKey("A_II_3_b");
            case "A_II_4" -> b.containsKey("A_II_4_a") || b.containsKey("A_II_4_b");
            case "A_III" -> b.containsKey("A_III_1") || b.containsKey("A_III_2") || b.containsKey("A_III_3") || b.containsKey("A_III_4");
            case "B" -> form.getBghSelectedB1() != null || form.getBghSelectedB2() != null || form.getBghSelectedB3() != null;
            case "B_1" -> form.getBghSelectedB1() != null;
            case "B_2" -> form.getBghSelectedB2() != null;
            case "B_3" -> form.getBghSelectedB3() != null;
            case "A_PLUS_B" -> hasBghScoredSection("A", form) || hasBghScoredSection("B", form);
            default -> false;
        };
    }

    private Double getBScore(String key) {
        return switch (key) {
            case "B_1_a", "B_2_a" -> 20.0;
            case "B_1_b", "B_2_b" -> 15.0;
            case "B_1_c", "B_2_c" -> 10.0;
            case "B_1_d", "B_2_d" -> 5.0;
            case "B_1_dd", "B_2_dd" -> 1.0;
            case "B_1_e", "B_2_e", "B_3_g" -> 0.0;
            case "B_3_a" -> 30.0;
            case "B_3_b" -> 25.0;
            case "B_3_c" -> 20.0;
            case "B_3_d" -> 15.0;
            case "B_3_dd" -> 10.0;
            case "B_3_e" -> 5.0;
            default -> 0.0;
        };
    }

    private void setCellText(XWPFTableCell cell, String text, boolean bold, ParagraphAlignment alignment) {
        while (cell.getParagraphs().size() > 1) {
            cell.removeParagraph(1);
        }
        XWPFParagraph p = cell.getParagraphs().isEmpty() ? cell.addParagraph() : cell.getParagraphs().get(0);
        while (!p.getRuns().isEmpty()) {
            p.removeRun(0);
        }
        p.setAlignment(alignment);
        if (text != null && !text.isEmpty()) {
            XWPFRun run = p.createRun();
            run.setText(text);
            run.setFontFamily("Times New Roman");
            run.setFontSize(11);
            run.setBold(bold);
        }
    }

    private void replaceParagraphText(XWPFParagraph p, String newText, boolean bold, boolean italic, ParagraphAlignment alignment) {
        while (!p.getRuns().isEmpty()) {
            p.removeRun(0);
        }
        if (alignment != null) {
            p.setAlignment(alignment);
        }
        XWPFRun run = p.createRun();
        run.setText(newText);
        run.setFontFamily("Times New Roman");
        run.setFontSize(12);
        run.setBold(bold);
        run.setItalic(italic);
    }

    private void fillReviewerNotes(XWPFDocument doc, int headingParaIdx, String revNotes) {
        if (revNotes == null || revNotes.isBlank()) {
            return;
        }

        List<XWPFParagraph> dotParas = new ArrayList<>();
        for (int j = headingParaIdx + 1; j < doc.getParagraphs().size(); j++) {
            XWPFParagraph pNext = doc.getParagraphs().get(j);
            String tNext = pNext.getText();
            if (tNext.contains("Đề xuất mức xếp loại") || tNext.contains("NGƯỜI CÓ THẨM QUYỀN")) {
                break;
            }
            dotParas.add(pNext);
        }
        if (dotParas.isEmpty()) return;

        List<String> lines = Arrays.stream(revNotes.trim().split("\\r?\\n"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        if (lines.isEmpty()) return;

        for (int k = 0; k < dotParas.size(); k++) {
            XWPFParagraph p = dotParas.get(k);
            if (k < lines.size()) {
                if (k == dotParas.size() - 1 && lines.size() > dotParas.size()) {
                    List<String> remaining = lines.subList(k, lines.size());
                    setMultilineParagraphText(p, remaining, false, false, 14, "000000", ParagraphAlignment.BOTH, 994, 0);
                } else {
                    replaceParagraphRun(p, lines.get(k), false, false, 14, "000000", ParagraphAlignment.BOTH, 994, 0);
                }
            } else {
                collapseParagraph(p);
            }
        }
    }

    private void setMultilineParagraphText(XWPFParagraph p, List<String> lines, boolean bold, boolean italic, int fontSize, String hexColor, ParagraphAlignment alignment, int indentLeft, int indentRight) {
        while (!p.getRuns().isEmpty()) {
            p.removeRun(0);
        }
        if (p.getCTP().getPPr() != null && p.getCTP().getPPr().getSpacing() != null) {
            CTSpacing sp = p.getCTP().getPPr().getSpacing();
            if (sp.isSetLine()) sp.unsetLine();
            if (sp.isSetLineRule()) sp.unsetLineRule();
        }
        if (alignment != null) {
            p.setAlignment(alignment);
        }
        p.setIndentationLeft(indentLeft);
        p.setIndentationRight(indentRight);
        p.setIndentationFirstLine(0);
        p.setIndentationHanging(0);

        XWPFRun run = p.createRun();
        run.setFontFamily("Times New Roman");
        run.setFontSize(fontSize);
        run.setBold(bold);
        run.setItalic(italic);
        if (hexColor != null) {
            run.setColor(hexColor);
        }
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) {
                run.addBreak();
            }
            run.setText(lines.get(i));
        }
    }

    private void insertTeacherSignatureBlock(XWPFDocument doc, int afterParaIdx, String teacherName, Nq52DigitalSignature sig) {
        String name = teacherName != null && !teacherName.isBlank() ? teacherName : (sig != null ? sig.getSignerNameSnapshot() : "");
        if (sig != null) {
            byte[] img = Nq52SignatureImageHelper.getSignaturePngBytes(sig, teacherName, "Giáo viên", false, false);
            // P[afterParaIdx + 2]: Dán ảnh chữ ký số ngay phía dưới dòng "(Ký, ghi rõ họ tên)"
            if (img != null && afterParaIdx + 2 < doc.getParagraphs().size()) {
                XWPFParagraph pImg = doc.getParagraphs().get(afterParaIdx + 2);
                insertPictureToParagraph(pImg, img, 140, 48, 3850, 0);
            }
            // P[afterParaIdx + 3]: Họ và tên ngay phía dưới ảnh chữ ký
            if (afterParaIdx + 3 < doc.getParagraphs().size()) {
                XWPFParagraph pName = doc.getParagraphs().get(afterParaIdx + 3);
                replaceParagraphRun(pName, name, true, false, 12, "000000", ParagraphAlignment.CENTER, 3850, 0);
            }
            // P[afterParaIdx + 4] và P[afterParaIdx + 5]: Thu gọn paragraph trống để tránh đẩy trang
            if (afterParaIdx + 4 < doc.getParagraphs().size()) {
                collapseParagraph(doc.getParagraphs().get(afterParaIdx + 4));
            }
            if (afterParaIdx + 5 < doc.getParagraphs().size()) {
                collapseParagraph(doc.getParagraphs().get(afterParaIdx + 5));
            }
        } else {
            // Chưa ký số điện tử: Để khoảng trống cho chữ ký tay và ghi tên ở P[afterParaIdx + 5]
            if (afterParaIdx + 2 < doc.getParagraphs().size()) clearParagraphRuns(doc.getParagraphs().get(afterParaIdx + 2));
            if (afterParaIdx + 3 < doc.getParagraphs().size()) clearParagraphRuns(doc.getParagraphs().get(afterParaIdx + 3));
            if (afterParaIdx + 4 < doc.getParagraphs().size()) clearParagraphRuns(doc.getParagraphs().get(afterParaIdx + 4));
            if (afterParaIdx + 5 < doc.getParagraphs().size()) {
                XWPFParagraph p = doc.getParagraphs().get(afterParaIdx + 5);
                replaceParagraphRun(p, name, true, false, 12, "000000", ParagraphAlignment.CENTER, 3850, 0);
            }
        }
    }

    private void insertReviewerSignatureBlock(XWPFDocument doc, int afterParaIdx, String reviewerName, Nq52DigitalSignature sig) {
        String name = reviewerName != null && !reviewerName.isBlank() ? reviewerName : (sig != null ? sig.getSignerNameSnapshot() : "");
        if (sig != null) {
            byte[] img = Nq52SignatureImageHelper.getSignaturePngBytes(sig, reviewerName, "Tổ trưởng chuyên môn", false, true);
            // P[afterParaIdx + 2]: Dán ảnh chữ ký số ngay dưới "(Ký, ghi rõ họ tên)"
            if (img != null && afterParaIdx + 2 < doc.getParagraphs().size()) {
                XWPFParagraph pImg = doc.getParagraphs().get(afterParaIdx + 2);
                insertPictureToParagraph(pImg, img, 140, 48, 5137, 469);
            }
            // P[afterParaIdx + 3]: Họ và tên người đánh giá ngay dưới ảnh chữ ký
            if (afterParaIdx + 3 < doc.getParagraphs().size()) {
                XWPFParagraph pName = doc.getParagraphs().get(afterParaIdx + 3);
                if (!name.isBlank()) {
                    replaceParagraphRun(pName, name, true, false, 12, "000000", ParagraphAlignment.CENTER, 5137, 469);
                } else {
                    collapseParagraph(pName);
                }
            }
            // Thu gọn các đoạn văn bản thừa còn lại
            for (int k = 4; k <= 10; k++) {
                if (afterParaIdx + k < doc.getParagraphs().size()) {
                    collapseParagraph(doc.getParagraphs().get(afterParaIdx + k));
                }
            }
        } else {
            if (afterParaIdx + 2 < doc.getParagraphs().size()) clearParagraphRuns(doc.getParagraphs().get(afterParaIdx + 2));
            if (afterParaIdx + 3 < doc.getParagraphs().size()) clearParagraphRuns(doc.getParagraphs().get(afterParaIdx + 3));
            if (afterParaIdx + 4 < doc.getParagraphs().size()) clearParagraphRuns(doc.getParagraphs().get(afterParaIdx + 4));
            if (afterParaIdx + 5 < doc.getParagraphs().size()) clearParagraphRuns(doc.getParagraphs().get(afterParaIdx + 5));
            if (afterParaIdx + 6 < doc.getParagraphs().size()) {
                XWPFParagraph p = doc.getParagraphs().get(afterParaIdx + 6);
                if (!name.isBlank()) {
                    replaceParagraphRun(p, name, true, false, 12, "000000", ParagraphAlignment.CENTER, 5137, 469);
                }
            }
        }
    }

    private void insertPrincipalSignatureBlock(XWPFDocument doc, int afterParaIdx, String bghName, Nq52DigitalSignature sig) {
        // Căn giữa tiêu đề Thủ trưởng đơn vị đồng bộ
        if (afterParaIdx < doc.getParagraphs().size()) {
            XWPFParagraph pTitle = doc.getParagraphs().get(afterParaIdx);
            pTitle.setAlignment(ParagraphAlignment.CENTER);
            pTitle.setIndentationLeft(4845);
            pTitle.setIndentationRight(0);
        }

        XWPFParagraph pNote = doc.createParagraph();
        replaceParagraphRun(pNote, "(Ký, đóng dấu cơ quan)", false, true, 11, "64748b", ParagraphAlignment.CENTER, 4845, 0);

        String displayName = (bghName != null && !bghName.isBlank())
                ? bghName.trim()
                : (sig != null && sig.getSignerNameSnapshot() != null && !sig.getSignerNameSnapshot().isBlank()
                        ? sig.getSignerNameSnapshot().trim()
                        : "");

        if (sig != null) {
            byte[] img = Nq52SignatureImageHelper.getSignaturePngBytes(sig, displayName, "BGH", true, false);
            if (img != null) {
                XWPFParagraph pImg = doc.createParagraph();
                insertPictureToParagraph(pImg, img, 140, 48, 4845, 0);
            } else {
                for (int k = 0; k < 4; k++) {
                    doc.createParagraph();
                }
            }
            XWPFParagraph pName = doc.createParagraph();
            replaceParagraphRun(pName, displayName, true, false, 12, "000000", ParagraphAlignment.CENTER, 4845, 0);
        } else {
            for (int k = 0; k < 4; k++) {
                doc.createParagraph();
            }
            XWPFParagraph pName = doc.createParagraph();
            replaceParagraphRun(pName, displayName, true, false, 12, "000000", ParagraphAlignment.CENTER, 4845, 0);
        }
    }

    private void clearParagraphRuns(XWPFParagraph p) {
        if (p == null) return;
        while (!p.getRuns().isEmpty()) {
            p.removeRun(0);
        }
    }

    private void collapseParagraph(XWPFParagraph p) {
        if (p == null) return;
        clearParagraphRuns(p);
        if (p.getCTP().getPPr() != null && p.getCTP().getPPr().getSpacing() != null) {
            CTSpacing sp = p.getCTP().getPPr().getSpacing();
            if (sp.isSetLine()) sp.unsetLine();
            if (sp.isSetLineRule()) sp.unsetLineRule();
            sp.setBefore(BigInteger.ZERO);
            sp.setAfter(BigInteger.ZERO);
        }
    }

    private void insertPictureToParagraph(XWPFParagraph p, byte[] imgBytes, int maxWPt, int maxHPt, int indentLeft, int indentRight) {
        if (p == null || imgBytes == null || imgBytes.length == 0) return;
        clearParagraphRuns(p);
        // Hủy bỏ giới hạn chiều cao dòng cố định (lineRule="exact") để ảnh không bị che/mất
        if (p.getCTP().getPPr() != null && p.getCTP().getPPr().getSpacing() != null) {
            CTSpacing sp = p.getCTP().getPPr().getSpacing();
            if (sp.isSetLine()) sp.unsetLine();
            if (sp.isSetLineRule()) sp.unsetLineRule();
            sp.setBefore(BigInteger.valueOf(40));
            sp.setAfter(BigInteger.valueOf(20));
        }
        p.setAlignment(ParagraphAlignment.CENTER);
        p.setIndentationLeft(indentLeft);
        p.setIndentationRight(indentRight);
        p.setIndentationFirstLine(0);
        p.setIndentationHanging(0);
        XWPFRun run = p.createRun();
        try {
            java.awt.Dimension dim = Nq52SignatureImageHelper.getProportionalDimension(imgBytes, maxWPt, maxHPt);
            int widthEmu = (int) (dim.width * 12700);
            int heightEmu = (int) (dim.height * 12700);
            run.addPicture(
                    new ByteArrayInputStream(imgBytes),
                    XWPFDocument.PICTURE_TYPE_PNG,
                    "signature.png",
                    widthEmu,
                    heightEmu
            );
        } catch (Exception e) {
            log.warn("Không thể chèn hình ảnh chữ ký vào Word: {}", e.getMessage());
        }
    }

    private void replaceParagraphRun(XWPFParagraph p, String text, boolean bold, boolean italic, int fontSize, String hexColor, ParagraphAlignment alignment, int indentLeft, int indentRight) {
        while (!p.getRuns().isEmpty()) {
            p.removeRun(0);
        }
        if (p.getCTP().getPPr() != null && p.getCTP().getPPr().getSpacing() != null) {
            CTSpacing sp = p.getCTP().getPPr().getSpacing();
            if (sp.isSetLine()) sp.unsetLine();
            if (sp.isSetLineRule()) sp.unsetLineRule();
        }
        if (alignment != null) {
            p.setAlignment(alignment);
        }
        p.setIndentationLeft(indentLeft);
        p.setIndentationRight(indentRight);
        p.setIndentationFirstLine(0);
        p.setIndentationHanging(0);

        XWPFRun run = p.createRun();
        run.setText(text);
        run.setFontFamily("Times New Roman");
        run.setFontSize(fontSize);
        run.setBold(bold);
        run.setItalic(italic);
        if (hexColor != null) {
            run.setColor(hexColor);
        }
    }

    private String formatCaProviderName(String ca) {
        if ("VNPT_SMARTCA".equalsIgnoreCase(ca)) return "VNPT SmartCA";
        if ("VIETTEL_CLOUD_CA".equalsIgnoreCase(ca)) return "Viettel Cloud-CA";
        if ("VN_EID".equalsIgnoreCase(ca)) return "VNeID (BCA)";
        if ("BAN_CO_YEU_CHINH_PHU".equalsIgnoreCase(ca)) return "Ban Cơ yếu CP";
        return ca != null ? ca : "Cloud CA";
    }

    private String formatScore(Double score) {
        if (score == null) return "";
        if (Math.abs(score - Math.round(score)) < 0.001) {
            return String.valueOf(Math.round(score));
        }
        return SCORE_FMT.format(score);
    }

    public record PrintRow(
            String tt,
            String criteria,
            String maxScore,
            String selfScore,
            String reviewerScore,
            String bghScore,
            String note,
            boolean bold,
            boolean groupHeader
    ) {}

    /**
     * Trích xuất toàn bộ 70+ dòng tiêu chí đã điền điểm từ template Mẫu 03 (.docx)
     * để bản in A4 hiển thị đầy đủ và đồng nhất 100% với file Word xuất ra.
     */
    public List<PrintRow> buildPrintTableRows(Nq52Evaluation eval, Nq52EvaluationForm form) {
        if (isLeaderTemplate(eval)) {
            return buildLeaderPrintTableRows(eval, form);
        }
        List<PrintRow> rows = new ArrayList<>();
        try {
            ClassPathResource templateResource = new ClassPathResource("templates/nq52/template_mau_03.docx");
            try (InputStream is = templateResource.getInputStream();
                 XWPFDocument doc = new XWPFDocument(is)) {
                fillCriteriaTables(doc, eval, form);
                List<XWPFTable> tables = doc.getTables();
                int maxTable = Math.min(tables.size(), 5);
                for (int ti = 0; ti < maxTable; ti++) {
                    XWPFTable tbl = tables.get(ti);
                    int startRow = (ti == 0) ? 1 : 0; // Bỏ qua dòng tiêu đề bảng 0
                    for (int ri = startRow; ri < tbl.getRows().size(); ri++) {
                        XWPFTableRow r = tbl.getRow(ri);
                        List<XWPFTableCell> cells = r.getTableCells();
                        if (cells.size() < 4) continue;
                        String tt = cells.get(0).getText() != null ? cells.get(0).getText().trim() : "";
                        String criteria = cells.get(1).getText() != null ? cells.get(1).getText().trim() : "";
                        String maxS = cells.get(2).getText() != null ? cells.get(2).getText().trim() : "";
                        String selfS = cells.get(3).getText() != null ? cells.get(3).getText().trim() : "";
                        String revS = cells.size() > 4 && cells.get(4).getText() != null ? cells.get(4).getText().trim() : "";
                        String bghS = cells.size() > 5 && cells.get(5).getText() != null ? cells.get(5).getText().trim() : "";
                        String note = cells.size() > 6 && cells.get(6).getText() != null ? cells.get(6).getText().trim() : "";

                        final int fTi = ti;
                        final int fRi = ri;
                        RowMapping rm = ROW_MAPPINGS.stream()
                                .filter(m -> m.tableIdx() == fTi && m.rowIdx() == fRi)
                                .findFirst()
                                .orElse(null);
                        boolean bold = rm != null && (rm.type() == RowType.SUBTOTAL || rm.type() == RowType.SECTION_EMPTY);
                        boolean groupHeader = rm != null && (
                                "A".equals(rm.key()) || "B".equals(rm.key())
                                || "C".equals(rm.key()) || "A_PLUS_B".equals(rm.key())
                        );
                        rows.add(new PrintRow(tt, criteria, maxS, selfS, revS, bghS, note, bold, groupHeader));
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Không thể đọc bảng tiêu chí từ template Mẫu 03 cho bản in: {}", e.getMessage());
        }
        return rows;
    }

    private String formatScore(BigDecimal score) {
        if (score == null) return "0";
        BigDecimal rounded = score.setScale(2, RoundingMode.HALF_UP);
        if (rounded.remainder(BigDecimal.ONE).compareTo(BigDecimal.ZERO) == 0) {
            return String.valueOf(rounded.intValue());
        }
        return SCORE_FMT.format(rounded);
    }

    private boolean isLeaderTemplate(Nq52Evaluation eval) {
        return eval != null && eval.getUser() != null && eval.getUser().isBghByPositionGroup();
    }

    private String fmtDbl(Double d) {
        if (d == null) return "";
        return formatScore(BigDecimal.valueOf(d));
    }

    private String markX(String selected, String expected) {
        return selected != null && selected.equalsIgnoreCase(expected) ? "X" : "";
    }

    private String revScore(Nq52EvaluationForm form, String key) {
        if (form == null || !form.hasReviewerData() || form.getReviewerScores() == null) return "";
        Double v = form.getReviewerScores().get(key);
        return v != null ? fmtDbl(v) : "";
    }

    private String bghScore(Nq52EvaluationForm form, String key) {
        if (form == null || !form.hasBghData() || form.getBghScores() == null) return "";
        Double v = form.getBghScores().get(key);
        return v != null ? fmtDbl(v) : "";
    }

    private String selfScore(Nq52EvaluationForm form, String key) {
        if (form == null || form.getSelfScores() == null) return "";
        Double v = form.getSelfScores().get(key);
        return v != null ? fmtDbl(v) : "";
    }

    private String expNote(Nq52EvaluationForm form, String key) {
        if (form == null || form.getExplanations() == null) return "";
        String v = form.getExplanations().get(key);
        return v != null ? v.trim() : "";
    }

    private PrintRow m02Crit(String tt, String label, String max, String key, Nq52EvaluationForm form) {
        return new PrintRow(tt, label, max, selfScore(form, key), revScore(form, key), bghScore(form, key), expNote(form, key), false, false);
    }

    private PrintRow m02Radio(String tt, String label, String max, String optKey,
                              String selfSel, String revSel, String bghSel,
                              boolean hasRev, boolean hasBgh) {
        return new PrintRow(
                tt, label, max,
                markX(selfSel, optKey),
                hasRev ? markX(revSel, optKey) : "",
                hasBgh ? markX(bghSel, optKey) : "",
                "", false, false
        );
    }

    /**
     * Dựng toàn bộ bảng tiêu chí Mẫu 02 (Dành cho CBCCVC lãnh đạo, quản lý: Hiệu trưởng, Phó Hiệu trưởng)
     */
    private List<PrintRow> buildLeaderPrintTableRows(Nq52Evaluation eval, Nq52EvaluationForm form) {
        List<PrintRow> rows = new ArrayList<>();
        boolean hasRev = form.hasReviewerData();
        boolean hasBgh = form.hasBghData();

        rows.add(new PrintRow("A", "TIÊU CHÍ CHUNG", "30",
                fmtDbl(form.getSelfScoreA()), hasRev ? fmtDbl(form.getReviewerScoreA()) : "", hasBgh ? fmtDbl(form.getBghScoreA()) : "", "", true, true));
        rows.add(new PrintRow("I", "Phẩm chất chính trị, phẩm chất đạo đức, văn hóa thực thi công vụ và ý thức kỷ luật, kỷ cương trong thực thi công vụ", "10",
                fmtDbl(form.getSelfScoreAi()), hasRev ? fmtDbl(form.getReviewerScoreAi()) : "", hasBgh ? fmtDbl(form.getBghScoreAi()) : "", "", true, false));
        rows.add(new PrintRow("1", "Phẩm chất chính trị, phẩm chất đạo đức, văn hóa thực thi công vụ", "5",
                fmtDbl(form.getSelfScoreAi1()), hasRev ? fmtDbl(form.getReviewerScoreAi1()) : "", hasBgh ? fmtDbl(form.getBghScoreAi1()) : "", "", true, false));
        rows.add(m02Crit("a", "Chấp hành nghiêm túc đường lối, chủ trương của Đảng, chính sách pháp luật của Nhà nước và các nguyên tắc tổ chức, kỷ luật của Đảng", "0,75", "A_I_1_a", form));
        rows.add(m02Crit("b", "Có quan điểm, bản lĩnh chính trị vững vàng; kiên định lập trường; không dao động trước mọi khó khăn, thách thức", "0,5", "A_I_1_b", form));
        rows.add(m02Crit("c", "Có ý thức nghiên cứu, học tập, vận dụng chủ nghĩa Mác - Lênin, tư tưởng Hồ Chí Minh, nghị quyết, chỉ thị, quyết định và các văn bản của Đảng và Nhà nước", "0,5", "A_I_1_c", form));
        rows.add(m02Crit("d", "Giữ gìn phẩm chất đạo đức, lối sống trong sáng, trung thực, khiêm tốn, chân thành, giản dị; cần, kiệm, liêm, chính, chí công vô tư trong thực thi công vụ; không có biểu hiện suy thoái về tư tưởng chính trị, đạo đức, lối sống, “tự diễn biến”, “tự chuyển hóa”", "0,75", "A_I_1_d", form));
        rows.add(m02Crit("d", "Không tham ô, tham nhũng, lãng phí, tiêu cực, quan liêu, hách dịch, cửa quyền, vụ lợi; không để người thân, người quen lợi dụng chức vụ, quyền hạn của mình để trục lợi", "0,75", "A_I_1_dd", form));
        rows.add(m02Crit("e", "Có tinh thần đoàn kết, ý thức xây dựng cơ quan, tổ chức, đơn vị trong sạch, vững mạnh; tích cực tham gia các hoạt động tập thể", "0,75", "A_I_1_e", form));
        rows.add(m02Crit("g", "Thực hiện văn hóa công vụ: có thái độ đúng mực, phong cách làm việc chuẩn mực, chuyên nghiệp trong quan hệ công tác", "0,5", "A_I_1_ee", form));
        rows.add(m02Crit("h", "Tinh thần tự phê bình; tự soi, tự sửa; mức độ tự giác nhận diện hạn chế, khuyết điểm của bản thân và kết quả khắc phục sau khi đã được chỉ ra", "0,5", "A_I_1_g", form));

        rows.add(new PrintRow("2", "Ý thức kỷ luật, kỷ cương trong thực thi công vụ", "5",
                fmtDbl(form.getSelfScoreAi2()), hasRev ? fmtDbl(form.getReviewerScoreAi2()) : "", hasBgh ? fmtDbl(form.getBghScoreAi2()) : "", "", true, false));
        rows.add(m02Crit("a", "Chấp hành sự phân công của tổ chức", "1", "A_I_2_a", form));
        rows.add(m02Crit("b", "Thực hiện các quy định, quy chế, nội quy của cơ quan, tổ chức, đơn vị nơi công tác", "1", "A_I_2_b", form));
        rows.add(m02Crit("c", "Thực hiện việc kê khai và công khai tài sản, thu nhập theo quy định", "1", "A_I_2_c", form));
        rows.add(m02Crit("d", "Báo cáo đầy đủ, trung thực, cung cấp thông tin chính xác, khách quan về những nội dung liên quan đến việc thực hiện chức trách, nhiệm vụ được giao và hoạt động của cơ quan, tổ chức, đơn vị với cấp trên khi được yêu cầu", "2", "A_I_2_d", form));

        rows.add(new PrintRow("II", "Năng lực chuyên môn, nghiệp vụ theo yêu cầu của vị trí việc làm; khả năng đáp ứng yêu cầu thực thi nhiệm vụ được giao; tinh thần trách nhiệm trong thực thi công vụ; thái độ phục vụ người dân, doanh nghiệp và khả năng phối hợp với đồng nghiệp", "10",
                fmtDbl(form.getSelfScoreAii()), hasRev ? fmtDbl(form.getReviewerScoreAii()) : "", hasBgh ? fmtDbl(form.getBghScoreAii()) : "", "", true, false));
        rows.add(new PrintRow("1", "Năng lực chuyên môn, nghiệp vụ theo yêu cầu của vị trí việc làm", "2,5",
                fmtDbl(form.getSelfScoreAii1()), hasRev ? fmtDbl(form.getReviewerScoreAii1()) : "", hasBgh ? fmtDbl(form.getBghScoreAii1()) : "", "", true, false));
        rows.add(m02Crit("a", "Có kiến thức, hiểu biết đầy đủ, toàn diện, chuyên sâu về quy định của pháp luật liên quan ngành, lĩnh vực công tác được phân công phụ trách; chủ động nghiên cứu, đề xuất giải pháp thực hiện hiệu quả các công việc phát sinh có tính chất chuyên môn cao", "0,5", "A_II_1_a", form));
        rows.add(m02Crit("b", "Thường xuyên cập nhật kiến thức mới, có khả năng nghiên cứu, phân tích, tổng hợp và vận dụng sáng tạo vào công việc; đáp ứng yêu cầu đổi mới, cải cách hành chính", "0,5", "A_II_1_b", form));
        rows.add(m02Crit("c", "Có kỹ năng xử lý công việc độc lập, làm việc nhóm hiệu quả; sử dụng thành thạo công nghệ thông tin và các công cụ hỗ trợ phục vụ chuyên môn, nghiệp vụ; tích cực cập nhật, ứng dụng công nghệ mới trong công việc chuyên môn", "0,5", "A_II_1_c", form));
        rows.add(m02Crit("d", "Có năng lực lãnh đạo, chỉ đạo, điều hành, tổ chức triển khai thực hiện nhiệm vụ của cơ quan, tổ chức, đơn vị thuộc phạm vi phụ trách, quản lý đảm bảo kịp thời, khoa học, hiệu quả, không bỏ sót nhiệm vụ", "0,5", "A_II_1_d", form));
        rows.add(m02Crit("d", "Có năng lực tập hợp, quy tụ cán bộ, công chức, viên chức thuộc phạm vi quản lý, xây dựng tập thể đoàn kết, thống nhất, vững mạnh; không để xảy ra tình trạng mâu thuẫn, mất đoàn kết nội bộ", "0,5", "A_II_1_dd", form));

        rows.add(new PrintRow("2", "Khả năng đáp ứng yêu cầu thực thi nhiệm vụ được giao thường xuyên, đột xuất", "2,5",
                fmtDbl(form.getSelfScoreAii2()), hasRev ? fmtDbl(form.getReviewerScoreAii2()) : "", hasBgh ? fmtDbl(form.getBghScoreAii2()) : "", "", true, false));
        rows.add(m02Crit("a", "Nhiệm vụ thường xuyên: Có khả năng vận dụng thành thạo kiến thức chuyên môn, nghiệp vụ để xử lý công việc chuyên môn theo kế hoạch định kỳ; duy trì ổn định chất lượng chuyên môn", "1,5", "A_II_2_a", form));
        rows.add(m02Crit("b", "Nhiệm vụ đột xuất: Chủ động đề xuất giải pháp, thực hiện hiệu quả các công việc phát sinh có tính chất chuyên môn cao; có khả năng phản ứng nhanh, chính xác với yêu cầu mới", "1", "A_II_2_b", form));

        rows.add(new PrintRow("3", "Tinh thần trách nhiệm trong thực thi công vụ", "2,5",
                fmtDbl(form.getSelfScoreAii3()), hasRev ? fmtDbl(form.getReviewerScoreAii3()) : "", hasBgh ? fmtDbl(form.getBghScoreAii3()) : "", "", true, false));
        rows.add(m02Crit("a", "Có tinh thần trách nhiệm trong việc nghiên cứu, đề xuất, tham mưu nội dung chuyên môn; chủ động tiếp cận thông tin, kịp thời điều chỉnh cách làm để phù hợp với yêu cầu mới", "1,5", "A_II_3_a", form));
        rows.add(m02Crit("b", "Tích cực cập nhật, ứng dụng kiến thức, công nghệ mới trong công việc chuyên môn; có tinh thần cầu thị, phối hợp tốt trong các hoạt động liên quan đến chuyên môn", "1", "A_II_3_b", form));

        rows.add(new PrintRow("4", "Thái độ phục vụ người dân, doanh nghiệp và khả năng phối hợp với đồng nghiệp", "2,5",
                fmtDbl(form.getSelfScoreAii4()), hasRev ? fmtDbl(form.getReviewerScoreAii4()) : "", hasBgh ? fmtDbl(form.getBghScoreAii4()) : "", "", true, false));
        rows.add(m02Crit("a", "Được người dân, doanh nghiệp đánh giá tích cực về tính chuyên nghiệp, rõ ràng, minh bạch trong tiếp nhận, giải quyết thủ tục hành chính, cung cấp thông tin, tư vấn chuyên môn (đối với các vị trí việc làm tiếp xúc trực tiếp với người dân, doanh nghiệp).", "1,5", "A_II_4_a", form));
        rows.add(m02Crit("b", "Được đánh giá có tinh thần trách nhiệm, hợp tác trong chuyên môn; bảo đảm phối hợp hiệu quả trong xử lý liên thông các thủ tục, công việc (đối với các vị trí việc làm không tiếp xúc trực tiếp với người dân, doanh nghiệp).", "1", "A_II_4_b", form));

        rows.add(new PrintRow("III", "Năng lực đổi mới, sáng tạo, dám nghĩ, dám làm, dám chịu trách nhiệm vì lợi ích chung trong thực thi công vụ", "10",
                fmtDbl(form.getSelfScoreAiii()), hasRev ? fmtDbl(form.getReviewerScoreAiii()) : "", hasBgh ? fmtDbl(form.getBghScoreAiii()) : "", "", true, false));
        rows.add(m02Crit("1", "Có sản phẩm, giải pháp đột phá, sáng tạo, đem lại giá trị, hiệu quả thiết thực, tác động tích cực đến kết quả thực hiện nhiệm vụ của cơ quan, tổ chức, đơn vị", "2,5", "A_III_1", form));
        rows.add(m02Crit("2", "Có năng lực đổi mới, sáng tạo, dám nghĩ, dám làm, dám chịu trách nhiệm vì lợi ích chung trong thực thi công vụ; dám đương đầu với khó khăn, thách thức, sẵn sàng tham gia thực hiện nhiệm vụ chính trị đặc biệt quan trọng, nhiệm vụ có tính chất đột xuất, phức tạp hoặc trong điều kiện khó khăn", "2,5", "A_III_2", form));
        rows.add(m02Crit("3", "Có tinh thần chịu trách nhiệm trước kết quả công việc; chủ động nhận trách nhiệm khi có sai sót và có biện pháp khắc phục rõ ràng, cụ thể", "2,5", "A_III_3", form));
        rows.add(m02Crit("4", "Chủ động đưa ra quyết định trong phạm vi thẩm quyền, không có biểu hiện né tránh, đùn đẩy, không làm đúng, đầy đủ chức trách, nhiệm vụ, quyền hạn được giao theo quy định của cơ quan có thẩm quyền; có tinh thần tiên phong trong thực hiện những nhiệm vụ mới", "2,5", "A_III_4", form));

        // PHẦN B - MẪU 02
        rows.add(new PrintRow("B", "KẾT QUẢ THỰC HIỆN NHIỆM VỤ ĐƯỢC GIAO", "70",
                fmtDbl(form.getSelfScoreB()), hasRev ? fmtDbl(form.getReviewerScoreB()) : "", hasBgh ? fmtDbl(form.getBghScoreB()) : "", "", true, true));
        double biSelf = form.getSelfScoreB1() + form.getSelfScoreB2() + form.getSelfScoreB3();
        Double biRev = hasRev ? ((form.getReviewerScoreB1() != null ? form.getReviewerScoreB1() : 0.0)
                + (form.getReviewerScoreB2() != null ? form.getReviewerScoreB2() : 0.0)
                + (form.getReviewerScoreB3() != null ? form.getReviewerScoreB3() : 0.0)) : null;
        Double biBgh = hasBgh ? ((form.getBghScoreB1() != null ? form.getBghScoreB1() : 0.0)
                + (form.getBghScoreB2() != null ? form.getBghScoreB2() : 0.0)
                + (form.getBghScoreB3() != null ? form.getBghScoreB3() : 0.0)) : null;
        rows.add(new PrintRow("I", "Nhiệm vụ được giao trực tiếp thực hiện và nhiệm vụ chỉ đạo, điều hành, tổ chức thực hiện nhiệm vụ", "35",
                fmtDbl(biSelf), hasRev ? fmtDbl(biRev) : "", hasBgh ? fmtDbl(biBgh) : "", "", true, false));

        rows.add(new PrintRow("1", "Tỷ lệ số lượng công việc, sản phẩm hoàn thành", "10",
                fmtDbl(form.getSelfScoreB1()), hasRev ? fmtDbl(form.getReviewerScoreB1()) : "", hasBgh ? fmtDbl(form.getBghScoreB1()) : "", "", true, false));
        rows.add(m02Radio("a", "Hoàn thành 100% số lượng công việc, sản phẩm được giao", "10", "a", form.getSelectedB1(), form.getReviewerSelectedB1(), form.getBghSelectedB1(), hasRev, hasBgh));
        rows.add(m02Radio("b", "Hoàn thành từ 90% đến dưới 100% số lượng công việc, sản phẩm được giao", "8", "b", form.getSelectedB1(), form.getReviewerSelectedB1(), form.getBghSelectedB1(), hasRev, hasBgh));
        rows.add(m02Radio("c", "Hoàn thành từ 80% đến dưới 90% số lượng công việc, sản phẩm được giao", "6", "c", form.getSelectedB1(), form.getReviewerSelectedB1(), form.getBghSelectedB1(), hasRev, hasBgh));
        rows.add(m02Radio("d", "Hoàn thành từ 70% đến dưới 80% số lượng công việc, sản phẩm được giao", "4", "d", form.getSelectedB1(), form.getReviewerSelectedB1(), form.getBghSelectedB1(), hasRev, hasBgh));
        rows.add(m02Radio("d", "Hoàn thành từ 60% đến dưới 70% số lượng công việc, sản phẩm được giao", "1", "dd", form.getSelectedB1(), form.getReviewerSelectedB1(), form.getBghSelectedB1(), hasRev, hasBgh));
        rows.add(m02Radio("e", "Hoàn thành dưới 60% số lượng công việc, sản phẩm được giao", "0", "e", form.getSelectedB1(), form.getReviewerSelectedB1(), form.getBghSelectedB1(), hasRev, hasBgh));

        rows.add(new PrintRow("2", "Tỷ lệ số lượng công việc, sản phẩm đảm bảo tiến độ", "10",
                fmtDbl(form.getSelfScoreB2()), hasRev ? fmtDbl(form.getReviewerScoreB2()) : "", hasBgh ? fmtDbl(form.getBghScoreB2()) : "", "", true, false));
        rows.add(m02Radio("a", "Có 100% công việc, sản phẩm đảm bảo đúng tiến độ được giao", "10", "a", form.getSelectedB2(), form.getReviewerSelectedB2(), form.getBghSelectedB2(), hasRev, hasBgh));
        rows.add(m02Radio("b", "Có từ 90% đến dưới 100% công việc, sản phẩm đảm bảo đúng tiến độ", "8", "b", form.getSelectedB2(), form.getReviewerSelectedB2(), form.getBghSelectedB2(), hasRev, hasBgh));
        rows.add(m02Radio("c", "Có từ 80% đến dưới 90% công việc, sản phẩm đảm bảo đúng tiến độ", "6", "c", form.getSelectedB2(), form.getReviewerSelectedB2(), form.getBghSelectedB2(), hasRev, hasBgh));
        rows.add(m02Radio("d", "Có từ 70% đến dưới 80% công việc, sản phẩm đảm bảo đúng tiến độ", "4", "d", form.getSelectedB2(), form.getReviewerSelectedB2(), form.getBghSelectedB2(), hasRev, hasBgh));
        rows.add(m02Radio("đ", "Có từ 60% đến dưới 70% công việc, sản phẩm đảm bảo đúng tiến độ", "1", "dd", form.getSelectedB2(), form.getReviewerSelectedB2(), form.getBghSelectedB2(), hasRev, hasBgh));
        rows.add(m02Radio("e", "Có dưới 60% công việc, sản phẩm đảm bảo đúng tiến độ", "0", "e", form.getSelectedB2(), form.getReviewerSelectedB2(), form.getBghSelectedB2(), hasRev, hasBgh));

        rows.add(new PrintRow("3", "Tỷ lệ số lượng công việc, sản phẩm đảm bảo chất lượng", "15",
                fmtDbl(form.getSelfScoreB3()), hasRev ? fmtDbl(form.getReviewerScoreB3()) : "", hasBgh ? fmtDbl(form.getBghScoreB3()) : "", "", true, false));
        rows.add(m02Radio("a", "Có từ 90 đến 100% công việc, sản phẩm đảm bảo chất lượng được cấp có thẩm quyền xác nhận, phê duyệt", "15", "a", form.getSelectedB3(), form.getReviewerSelectedB3(), form.getBghSelectedB3(), hasRev, hasBgh));
        rows.add(m02Radio("b", "Có từ 80 đến dưới 90% công việc, sản phẩm đảm bảo chất lượng được cấp có thẩm quyền xác nhận, phê duyệt", "12", "b", form.getSelectedB3(), form.getReviewerSelectedB3(), form.getBghSelectedB3(), hasRev, hasBgh));
        rows.add(m02Radio("c", "Có từ 70 đến dưới 80% công việc, sản phẩm đảm bảo chất lượng được cấp có thẩm quyền xác nhận, phê duyệt", "10", "c", form.getSelectedB3(), form.getReviewerSelectedB3(), form.getBghSelectedB3(), hasRev, hasBgh));
        rows.add(m02Radio("d", "Có từ 60 đến dưới 70% công việc, sản phẩm đảm bảo chất lượng được cấp có thẩm quyền xác nhận, phê duyệt", "8", "d", form.getSelectedB3(), form.getReviewerSelectedB3(), form.getBghSelectedB3(), hasRev, hasBgh));
        rows.add(m02Radio("đ", "Có từ 50 đến dưới 60% công việc, sản phẩm đảm bảo chất lượng được cấp có thẩm quyền xác nhận, phê duyệt", "5", "dd", form.getSelectedB3(), form.getReviewerSelectedB3(), form.getBghSelectedB3(), hasRev, hasBgh));
        rows.add(m02Radio("e", "Có dưới 50% công việc, sản phẩm đảm bảo chất lượng được cấp có thẩm quyền xác nhận, phê duyệt", "0", "e", form.getSelectedB3(), form.getReviewerSelectedB3(), form.getBghSelectedB3(), hasRev, hasBgh));

        rows.add(new PrintRow("II", "Kết quả hoạt động của cơ quan, tổ chức, đơn vị (100% công chức/viên chức đạt hoàn thành nhiệm vụ trở lên: 15đ; có trường hợp không hoàn thành nhiệm vụ: 7,5đ)", "15",
                fmtDbl(form.getSelfScoreBII()), hasRev ? fmtDbl(form.getReviewerScoreBII()) : "", hasBgh ? fmtDbl(form.getBghScoreBII()) : "", "", true, false));
        rows.add(new PrintRow("III", "Khả năng tổ chức triển khai thực hiện nhiệm vụ (Hoàn thành đầy đủ, đúng hạn, chất lượng, có sáng kiến: 10đ; có tồn tại, chậm trễ kéo dài: 5đ)", "10",
                fmtDbl(form.getSelfScoreBIII()), hasRev ? fmtDbl(form.getReviewerScoreBIII()) : "", hasBgh ? fmtDbl(form.getBghScoreBIII()) : "", "", true, false));
        rows.add(new PrintRow("IV", "Năng lực tập hợp, đoàn kết công chức thuộc phạm vi quản lý (Đoàn kết, phối hợp hiệu quả: 10đ; phát sinh mâu thuẫn kéo dài: 5đ)", "10",
                fmtDbl(form.getSelfScoreBIV()), hasRev ? fmtDbl(form.getReviewerScoreBIV()) : "", hasBgh ? fmtDbl(form.getBghScoreBIV()) : "", "", true, false));

        rows.add(new PrintRow("", "TỔNG SỐ ĐIỂM CHÍNH THỨC ĐẠT ĐƯỢC (A+B)", "100",
                fmtDbl(form.getSelfScoreAb()), hasRev ? fmtDbl(form.getReviewerScoreAb()) : "", hasBgh ? fmtDbl(form.getBghScoreAb()) : "", "", true, true));

        // PHẦN C
        rows.add(new PrintRow("C", "ĐIỂM CỘNG, ĐIỂM TRỪ (nếu có)", "", "", "", "", "", true, true));
        rows.add(new PrintRow("I", "ĐIỂM CỘNG", "", "", "", "", "", true, false));
        rows.add(m02Crit("1", "Có công việc, sản phẩm phát sinh đột xuất, ngoài kế hoạch, công việc chuyên môn thường xuyên được hoàn thành (Mỗi công việc cộng 0,5 điểm; tối đa 01 điểm)", "1", "C_I_1", form));
        rows.add(m02Crit("2", "Có công việc, sản phẩm được giao hoàn thành sớm tiến độ (Từ 50% đến dưới 80%: +0,5đ; Từ 80% trở lên: +1đ)", "1", "C_I_2", form));
        rows.add(m02Crit("3", "Có công việc, sản phẩm hoàn thành đảm bảo chất lượng, được cấp có thẩm quyền biểu dương, khen thưởng hoặc có thành tích xuất sắc (Mỗi công việc +1đ; tối đa 02 điểm)", "2", "C_I_3", form));
        rows.add(m02Crit("4", "Hoàn thành công việc có tính chất phức tạp, nội dung hoàn toàn mới, có tác động tích cực trên phạm vi rộng (Mỗi công việc +1đ; tối đa 02 điểm)", "2", "C_I_4", form));
        rows.add(new PrintRow("II", "ĐIỂM TRỪ", "", "", "", "", "", true, false));
        rows.add(m02Crit("1", "Có hành vi vi phạm quy định (Mỗi hành vi bị nhắc nhở, phê bình trừ 01 điểm/lần)", "", "C_II_1", form));
        rows.add(m02Crit("2", "Có công việc, sản phẩm được giao chưa hoàn thành hoặc hoàn thành chậm tiến độ gây ảnh hưởng đến kết quả chung (Chậm: -1đ; Chưa hoàn thành: -2đ)", "", "C_II_2", form));
        rows.add(m02Crit("3", "Có công việc, sản phẩm không đảm bảo chất lượng, gây hậu quả nghiêm trọng, ảnh hưởng đến kết quả chung (Trừ 02 điểm/công việc)", "", "C_II_3", form));
        return rows;
    }

    /**
     * Tạo file Word Mẫu 02 (.docx) chuẩn cho CBCCVC lãnh đạo, quản lý (Hiệu trưởng, Phó Hiệu trưởng)
     */
    public byte[] generateM02Docx(Nq52Evaluation eval, Nq52EvaluationForm form, List<Nq52DigitalSignature> signatures) {
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            // Quốc hiệu
            XWPFTable hdrTable = doc.createTable(1, 2);
            hdrTable.setWidth("100%");
            hdrTable.removeBorders();
            XWPFTableCell leftCell = hdrTable.getRow(0).getCell(0);
            XWPFParagraph lp1 = leftCell.getParagraphs().get(0);
            lp1.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun lr1 = lp1.createRun();
            lr1.setText("UBND PHƯỜNG CẨM LỆ");
            lr1.setFontFamily("Times New Roman");
            lr1.setFontSize(11);
            XWPFParagraph lp2 = leftCell.addParagraph();
            lp2.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun lr2 = lp2.createRun();
            lr2.setText("TRƯỜNG THCS NGUYỄN VĂN LINH");
            lr2.setBold(true);
            lr2.setFontFamily("Times New Roman");
            lr2.setFontSize(11);

            XWPFTableCell rightCell = hdrTable.getRow(0).getCell(1);
            XWPFParagraph rp1 = rightCell.getParagraphs().get(0);
            rp1.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun rr1 = rp1.createRun();
            rr1.setText("CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM");
            rr1.setBold(true);
            rr1.setFontFamily("Times New Roman");
            rr1.setFontSize(11);
            XWPFParagraph rp2 = rightCell.addParagraph();
            rp2.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun rr2 = rp2.createRun();
            rr2.setText("Độc lập – Tự do – Hạnh phúc");
            rr2.setBold(true);
            rr2.setFontFamily("Times New Roman");
            rr2.setFontSize(11);

            XWPFParagraph pMau = doc.createParagraph();
            pMau.setAlignment(ParagraphAlignment.RIGHT);
            XWPFRun rMau = pMau.createRun();
            rMau.setText("Mẫu 02");
            rMau.setItalic(true);
            rMau.setFontFamily("Times New Roman");
            rMau.setFontSize(11);

            XWPFParagraph pTitle = doc.createParagraph();
            pTitle.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun rTitle = pTitle.createRun();
            rTitle.setText("PHIẾU THEO DÕI, ĐÁNH GIÁ, XẾP LOẠI CHẤT LƯỢNG VIÊN CHỨC");
            rTitle.setBold(true);
            rTitle.setFontFamily("Times New Roman");
            rTitle.setFontSize(13);

            XWPFParagraph pPeriod = doc.createParagraph();
            pPeriod.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun rPeriod = pPeriod.createRun();
            rPeriod.setText("Kỳ đánh giá: Tháng " + eval.getEvaluationMonth() + "/" + eval.getEvaluationYear());
            rPeriod.setBold(true);
            rPeriod.setFontFamily("Times New Roman");
            rPeriod.setFontSize(12);

            XWPFParagraph pSub = doc.createParagraph();
            pSub.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun rSub = pSub.createRun();
            rSub.setText("(Dành cho CBCCVC lãnh đạo, quản lý)");
            rSub.setFontFamily("Times New Roman");
            rSub.setFontSize(12);

            String posDisplay = eval.getUser() != null ? eval.getUser().resolveDisplayPositionTitle() : eval.getPositionTitle();
            addM02Line(doc, "Họ và tên: " + (eval.getTeacherNameSnapshot() != null ? eval.getTeacherNameSnapshot() : ""), false);
            addM02Line(doc, "Chức vụ, chức danh: " + (posDisplay != null ? posDisplay : ""), false);
            addM02Line(doc, "Đơn vị công tác: Trường THCS Nguyễn Văn Linh", false);
            addM02Line(doc, "I. KẾT QUẢ THEO DÕI, ĐÁNH GIÁ VIÊN CHỨC:", true);

            List<PrintRow> rows = buildLeaderPrintTableRows(eval, form);
            XWPFTable table = doc.createTable(rows.size() + 1, 7);
            int[] m02ColWidths = {620, 4400, 820, 880, 960, 980, 980};
            configureWordTableLayout(table, m02ColWidths);
            String[] headers = {
                "STT", "Tiêu chí chấm điểm", "Thang điểm tối đa",
                "Điểm cá nhân tự chấm",
                "Điểm đánh giá của cấp có thẩm quyền quản lý trực tiếp",
                "Điểm đánh giá chính thức (do cấp có thẩm quyền đánh giá, xếp loại)",
                "Giải trình (nếu có)"
            };
            XWPFTableRow hRow = table.getRow(0);
            markHeaderRow(hRow);
            for (int c = 0; c < 7; c++) {
                setCellWidthTwips(hRow.getCell(c), m02ColWidths[c]);
                setM02Cell(hRow.getCell(c), headers[c], true, ParagraphAlignment.CENTER);
            }
            for (int i = 0; i < rows.size(); i++) {
                PrintRow pr = rows.get(i);
                XWPFTableRow tr = table.getRow(i + 1);
                preventRowSplit(tr);
                setCellWidthTwips(tr.getCell(0), m02ColWidths[0]);
                setCellWidthTwips(tr.getCell(1), m02ColWidths[1]);
                setCellWidthTwips(tr.getCell(2), m02ColWidths[2]);
                setCellWidthTwips(tr.getCell(3), m02ColWidths[3]);
                setCellWidthTwips(tr.getCell(4), m02ColWidths[4]);
                setCellWidthTwips(tr.getCell(5), m02ColWidths[5]);
                setCellWidthTwips(tr.getCell(6), m02ColWidths[6]);
                setM02Cell(tr.getCell(0), pr.tt(), pr.bold(), ParagraphAlignment.CENTER);
                setM02Cell(tr.getCell(1), pr.criteria(), pr.bold(), ParagraphAlignment.LEFT);
                setM02Cell(tr.getCell(2), pr.maxScore(), pr.bold(), ParagraphAlignment.CENTER);
                setM02Cell(tr.getCell(3), pr.selfScore(), pr.bold(), ParagraphAlignment.CENTER);
                setM02Cell(tr.getCell(4), pr.reviewerScore(), pr.bold(), ParagraphAlignment.CENTER);
                setM02Cell(tr.getCell(5), pr.bghScore(), pr.bold(), ParagraphAlignment.CENTER);
                setM02Cell(tr.getCell(6), pr.note(), false, ParagraphAlignment.LEFT);
            }

            addM02Line(doc, "", false);
            addM02Line(doc, "II. TỔNG HỢP KẾT QUẢ THEO DÕI, ĐÁNH GIÁ CÁN BỘ/CÔNG CHỨC/VIÊN CHỨC:", true);
            BigDecimal finalA = eval.getBghScoreA() != null ? eval.getBghScoreA() : eval.getSelfScoreA();
            BigDecimal finalB = eval.getBghScoreB() != null ? eval.getBghScoreB() : eval.getSelfScoreB();
            BigDecimal finalCPlus = eval.getBghScoreCPlus() != null ? eval.getBghScoreCPlus() : eval.getSelfScoreCPlus();
            BigDecimal finalCMinus = eval.getBghScoreCMinus() != null ? eval.getBghScoreCMinus() : eval.getSelfScoreCMinus();
            BigDecimal finalTotal = eval.getBghTotalScore() != null ? eval.getBghTotalScore() : eval.getSelfTotalScore();
            String finalClass = eval.getBghClassification() != null && !eval.getBghClassification().isBlank()
                    ? eval.getBghClassification() : eval.getSelfClassification();

            addM02Line(doc, "1. Điểm tiêu chí chung: " + formatScore(finalA), false);
            addM02Line(doc, "2. Điểm tiêu chí kết quả thực hiện nhiệm vụ: " + formatScore(finalB), false);
            addM02Line(doc, "3. Tổng điểm theo dõi, đánh giá chính thức: " + formatScore(finalTotal), false);
            addM02Line(doc, "4. Tổng điểm cộng (nếu có): " + formatScore(finalCPlus), false);
            addM02Line(doc, "5. Tổng điểm trừ (nếu có): " + formatScore(finalCMinus), false);
            addM02Line(doc, "6. Ưu điểm: " + (eval.getStrengths() != null ? eval.getStrengths().trim() : ""), false);
            addM02Line(doc, "7. Hạn chế, khuyết điểm: " + (eval.getWeaknesses() != null ? eval.getWeaknesses().trim() : ""), false);
            addM02Line(doc, "8. Tự đề xuất xếp loại chất lượng: " + (eval.getSelfClassification() != null ? eval.getSelfClassification() : ""), false);

            addM02Line(doc, "III. NHẬN XÉT, ĐÁNH GIÁ, XẾP LOẠI CỦA CƠ QUAN, TỔ CHỨC, ĐƠN VỊ TRỰC TIẾP SỬ DỤNG CÁN BỘ/CÔNG CHỨC/VIÊN CHỨC:", true);
            addM02Line(doc, "Nhận xét: " + (eval.getReviewerNotes() != null ? eval.getReviewerNotes().trim() : ""), false);
            addM02Line(doc, "Đề xuất mức xếp loại chất lượng: " + (eval.getReviewerClassification() != null ? eval.getReviewerClassification() : ""), false);

            addM02Line(doc, "IV. KẾT LUẬN CỦA CƠ QUAN CÓ THẨM QUYỀN: Xếp loại: " + (finalClass != null ? finalClass : ""), true);
            String bghSigner = eval.getBghReviewerNameSnapshot() != null ? eval.getBghReviewerNameSnapshot() : "";
            addM02Line(doc, "Người có thẩm quyền đánh giá, xếp loại: " + bghSigner, false);

            doc.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi tạo file Word Mẫu 02", e);
            throw new RuntimeException("Không thể tạo file Word Mẫu 02: " + e.getMessage(), e);
        }
    }

    private void addM02Line(XWPFDocument doc, String text, boolean bold) {
        XWPFParagraph p = doc.createParagraph();
        p.setSpacingAfter(60);
        XWPFRun r = p.createRun();
        r.setText(text);
        r.setBold(bold);
        r.setFontFamily("Times New Roman");
        r.setFontSize(12);
    }

    private void setM02Cell(XWPFTableCell cell, String text, boolean bold, ParagraphAlignment align) {
        XWPFParagraph p = cell.getParagraphs().get(0);
        p.setAlignment(align);
        p.setSpacingBefore(20);
        p.setSpacingAfter(20);
        XWPFRun r = p.createRun();
        r.setText(text != null ? text : "");
        r.setBold(bold);
        r.setFontFamily("Times New Roman");
        r.setFontSize(11);
    }

    private void setM02CellMultiline(XWPFTableCell cell, String text, boolean bold, ParagraphAlignment align) {
        if (text == null || text.isEmpty()) {
            setM02Cell(cell, "", bold, align);
            return;
        }
        String[] lines = text.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            XWPFParagraph p = (i == 0) ? cell.getParagraphs().get(0) : cell.addParagraph();
            p.setAlignment(align);
            p.setSpacingBefore(15);
            p.setSpacingAfter(15);
            XWPFRun r = p.createRun();
            r.setText(lines[i]);
            r.setBold(bold);
            r.setFontFamily("Times New Roman");
            r.setFontSize(11);
        }
    }

    /**
     * Mẫu 3: TỔNG HỢP KẾT QUẢ ĐÁNH GIÁ VÀ ĐỀ XUẤT XẾP LOẠI THÁNG ... NĂM ... (.docx)
     */
    public byte[] generateProposalSummaryDocx(com.school.doceval.nq52.dto.Nq52EvaluationSummaryDto summary) {
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            // A4 Ngang (Landscape)
            org.openxmlformats.schemas.wordprocessingml.x2006.main.CTDocument1 ctDoc = doc.getDocument();
            org.openxmlformats.schemas.wordprocessingml.x2006.main.CTBody body = ctDoc.getBody();
            org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSectPr sectPr = body.isSetSectPr() ? body.getSectPr() : body.addNewSectPr();
            org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageSz pageSz = sectPr.isSetPgSz() ? sectPr.getPgSz() : sectPr.addNewPgSz();
            pageSz.setOrient(org.openxmlformats.schemas.wordprocessingml.x2006.main.STPageOrientation.LANDSCAPE);
            pageSz.setW(BigInteger.valueOf(16840));
            pageSz.setH(BigInteger.valueOf(11906));

            XWPFTable hdrTable = doc.createTable(1, 2);
            hdrTable.setWidth("100%");
            hdrTable.removeBorders();
            XWPFTableCell left = hdrTable.getRow(0).getCell(0);
            XWPFParagraph lp1 = left.getParagraphs().get(0);
            lp1.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun lr1 = lp1.createRun();
            lr1.setText("UBND PHƯỜNG CẨM LỆ");
            lr1.setFontFamily("Times New Roman");
            lr1.setFontSize(11);
            XWPFParagraph lp2 = left.addParagraph();
            lp2.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun lr2 = lp2.createRun();
            lr2.setText("TRƯỜNG THCS NGUYỄN VĂN LINH");
            lr2.setBold(true);
            lr2.setFontFamily("Times New Roman");
            lr2.setFontSize(11);

            XWPFTableCell right = hdrTable.getRow(0).getCell(1);
            XWPFParagraph rp1 = right.getParagraphs().get(0);
            rp1.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun rr1 = rp1.createRun();
            rr1.setText("CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM");
            rr1.setBold(true);
            rr1.setFontFamily("Times New Roman");
            rr1.setFontSize(11);
            XWPFParagraph rp2 = right.addParagraph();
            rp2.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun rr2 = rp2.createRun();
            rr2.setText("Độc lập - Tự do - Hạnh phúc");
            rr2.setBold(true);
            rr2.setFontFamily("Times New Roman");
            rr2.setFontSize(11);
            XWPFParagraph rp3 = right.addParagraph();
            rp3.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun rr3 = rp3.createRun();
            rr3.setText("Cẩm Lệ, ngày     tháng     năm " + summary.getYear());
            rr3.setItalic(true);
            rr3.setFontFamily("Times New Roman");
            rr3.setFontSize(11);

            XWPFParagraph pTitle = doc.createParagraph();
            pTitle.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun rTitle = pTitle.createRun();
            rTitle.setText("TỔNG HỢP KẾT QUẢ ĐÁNH GIÁ VÀ ĐỀ XUẤT XẾP LOẠI THÁNG " + summary.getMonth() + " NĂM " + summary.getYear());
            rTitle.setBold(true);
            rTitle.setFontFamily("Times New Roman");
            rTitle.setFontSize(13);

            XWPFParagraph pSub = doc.createParagraph();
            pSub.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun rSub = pSub.createRun();
            rSub.setText("(Kèm theo Tờ trình số:        /TTr-TTHCSNVL của trường THCS Nguyễn Văn Linh)");
            rSub.setItalic(true);
            rSub.setFontFamily("Times New Roman");
            rSub.setFontSize(11);

            var items = summary.getItems();
            XWPFTable table = doc.createTable(items.size() + 1, 9);
            int[] m3ColWidths = {560, 2100, 2300, 950, 950, 950, 950, 4600, 1480};
            configureWordTableLayout(table, m3ColWidths);
            String[] headers = {
                "STT", "Họ và tên", "Chức vụ, đơn vị công tác",
                "Cá nhân tự đánh giá (Điểm)", "Cá nhân tự đánh giá (Xếp loại)",
                "Cơ quan đề xuất (Điểm)", "Cơ quan đề xuất (Xếp loại)",
                "Tóm tắt căn cứ, cơ sở, lý do (Xuất sắc / Từ Hoàn thành trở xuống)",
                "Ghi chú các nội dung khác (Nếu có)"
            };
            XWPFTableRow hRow = table.getRow(0);
            markHeaderRow(hRow);
            for (int c = 0; c < 9; c++) {
                setCellWidthTwips(hRow.getCell(c), m3ColWidths[c]);
                setM02Cell(hRow.getCell(c), headers[c], true, ParagraphAlignment.CENTER);
            }

            int stt = 1;
            for (int i = 0; i < items.size(); i++) {
                var item = items.get(i);
                XWPFTableRow tr = table.getRow(i + 1);
                preventRowSplit(tr);
                for (int c = 0; c < 9; c++) {
                    setCellWidthTwips(tr.getCell(c), m3ColWidths[c]);
                }
                setM02Cell(tr.getCell(0), String.valueOf(stt++), false, ParagraphAlignment.CENTER);
                setM02Cell(tr.getCell(1), item.getFullName() != null ? item.getFullName() : "", false, ParagraphAlignment.LEFT);
                String pos = item.getPositionTitle() != null ? item.getPositionTitle() : "";
                setM02CellMultiline(tr.getCell(2), pos.isEmpty() ? "Trường THCS Nguyễn Văn Linh" : pos + "\nTrường THCS Nguyễn Văn Linh", false, ParagraphAlignment.LEFT);
                setM02Cell(tr.getCell(3), item.isExempt() || item.getSelfTotalScore() == null ? "" : formatScore(item.getSelfTotalScore()), false, ParagraphAlignment.CENTER);
                setM02Cell(tr.getCell(4), item.isExempt() ? "" : item.getSelfClassificationShort(), false, ParagraphAlignment.CENTER);
                setM02Cell(tr.getCell(5), item.isExempt() || item.getBghTotalScore() == null ? "" : formatScore(item.getBghTotalScore()), false, ParagraphAlignment.CENTER);
                setM02Cell(tr.getCell(6), item.isExempt() ? "" : item.getFinalClassificationShort(), false, ParagraphAlignment.CENTER);
                String reason = !item.isExempt() && item.getExcellentBasisSummary() != null ? item.getExcellentBasisSummary() : "";
                setM02CellMultiline(tr.getCell(7), reason, false, ParagraphAlignment.LEFT);
                String note = item.isExempt() ? (item.getSummaryNote() != null ? item.getSummaryNote() : "Không làm việc") : "";
                setM02Cell(tr.getCell(8), note, false, ParagraphAlignment.CENTER);
            }

            XWPFParagraph pSig = doc.createParagraph();
            pSig.setAlignment(ParagraphAlignment.RIGHT);
            pSig.setSpacingBefore(200);
            XWPFRun rSig = pSig.createRun();
            rSig.setText("CẤP CÓ THẨM QUYỀN THEO DÕI, ĐÁNH GIÁ, ĐỀ XUẤT");
            rSig.setBold(true);
            rSig.setFontFamily("Times New Roman");
            rSig.setFontSize(11);

            doc.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi tạo file Word Mẫu 3 tổng hợp đề xuất xếp loại", e);
            throw new RuntimeException("Không thể tạo file Word Mẫu 3: " + e.getMessage(), e);
        }
    }

    private void configureWordTableLayout(XWPFTable table, int[] colWidthsTwips) {
        int totalWidth = 0;
        for (int w : colWidthsTwips) totalWidth += w;
        org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTbl ctTbl = table.getCTTbl();
        org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblPr tblPr =
                ctTbl.getTblPr() != null ? ctTbl.getTblPr() : ctTbl.addNewTblPr();
        org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblWidth tblW =
                tblPr.isSetTblW() ? tblPr.getTblW() : tblPr.addNewTblW();
        tblW.setType(org.openxmlformats.schemas.wordprocessingml.x2006.main.STTblWidth.DXA);
        tblW.setW(BigInteger.valueOf(totalWidth));
        org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblLayoutType layout =
                tblPr.isSetTblLayout() ? tblPr.getTblLayout() : tblPr.addNewTblLayout();
        layout.setType(org.openxmlformats.schemas.wordprocessingml.x2006.main.STTblLayoutType.FIXED);

        org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblGrid tblGrid =
                ctTbl.getTblGrid() != null ? ctTbl.getTblGrid() : ctTbl.addNewTblGrid();
        while (tblGrid.sizeOfGridColArray() > 0) {
            tblGrid.removeGridCol(0);
        }
        for (int w : colWidthsTwips) {
            tblGrid.addNewGridCol().setW(BigInteger.valueOf(w));
        }
    }

    private void setCellWidthTwips(XWPFTableCell cell, int widthTwips) {
        org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcPr tcPr =
                cell.getCTTc().isSetTcPr() ? cell.getCTTc().getTcPr() : cell.getCTTc().addNewTcPr();
        org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblWidth tcW =
                tcPr.isSetTcW() ? tcPr.getTcW() : tcPr.addNewTcW();
        tcW.setType(org.openxmlformats.schemas.wordprocessingml.x2006.main.STTblWidth.DXA);
        tcW.setW(BigInteger.valueOf(widthTwips));
        org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcMar mar =
                tcPr.isSetTcMar() ? tcPr.getTcMar() : tcPr.addNewTcMar();
        (mar.isSetTop() ? mar.getTop() : mar.addNewTop()).setW(BigInteger.valueOf(60));
        (mar.isSetBottom() ? mar.getBottom() : mar.addNewBottom()).setW(BigInteger.valueOf(60));
        (mar.isSetLeft() ? mar.getLeft() : mar.addNewLeft()).setW(BigInteger.valueOf(90));
        (mar.isSetRight() ? mar.getRight() : mar.addNewRight()).setW(BigInteger.valueOf(90));
    }

    private void markHeaderRow(XWPFTableRow row) {
        org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTrPr trPr =
                row.getCtRow().isSetTrPr() ? row.getCtRow().getTrPr() : row.getCtRow().addNewTrPr();
        trPr.addNewTblHeader();
        trPr.addNewCantSplit();
    }

    private void preventRowSplit(XWPFTableRow row) {
        org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTrPr trPr =
                row.getCtRow().isSetTrPr() ? row.getCtRow().getTrPr() : row.getCtRow().addNewTrPr();
        trPr.addNewCantSplit();
    }
}
