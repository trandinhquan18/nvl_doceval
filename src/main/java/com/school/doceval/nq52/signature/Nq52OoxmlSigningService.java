package com.school.doceval.nq52.signature;

import org.apache.jcp.xml.dsig.internal.dom.DOMSignedInfo;
import org.apache.jcp.xml.dsig.internal.dom.DOMSubTreeData;
import org.apache.poi.ooxml.util.DocumentHelper;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackageAccess;
import org.apache.poi.poifs.crypt.HashAlgorithm;
import org.apache.poi.poifs.crypt.dsig.SignatureConfig;
import org.apache.poi.poifs.crypt.dsig.SignatureInfo;
import org.apache.poi.poifs.crypt.dsig.SignaturePart;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import javax.xml.crypto.dsig.dom.DOMSignContext;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.List;

/**
 * Dịch vụ ký số mật mã thực tế (OOXML XMLDSig chuẩn Microsoft Office / Nghị định 130)
 * cho file Word (.docx) và Excel (.xlsx) theo cơ chế External Signing (SignHash):
 * 1. preSign: Tính mã băm SHA-256 chuẩn của SignedInfo (bao phủ toàn bộ nội dung file .docx/.xlsx)
 * 2. Gửi đúng mã băm SHA-256 đó sang Cổng HSM nhà phát hành (Viettel MySign / VNPT SmartCA) để ký bằng khóa bí mật
 * 3. postSign: Nhúng chữ ký RSA thật + chuỗi chứng thư số X.509 vào _xmlsignatures/sigN.xml bên trong file .docx/.xlsx
 *
 * File tải về mở bằng Microsoft Word / Excel sẽ hiện xác thực chữ ký số thật của Viettel-CA / VNPT-CA.
 */
@Service
public class Nq52OoxmlSigningService {

    private static final Logger log = LoggerFactory.getLogger(Nq52OoxmlSigningService.class);
    private static final PrivateKey PLACEHOLDER_PRIVATE_KEY;

    static {
        // Bắt buộc với Microsoft Office để XmlSec không chèn ký tự xuống dòng vào Base64 digest/signature
        System.setProperty("org.apache.xml.security.ignoreLineBreaks", "true");
        try {
            KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
            kpg.initialize(2048);
            PLACEHOLDER_PRIVATE_KEY = kpg.generateKeyPair().getPrivate();
        } catch (Exception e) {
            throw new IllegalStateException("Không thể khởi tạo khóa placeholder RSA cho DOMSignContext", e);
        }
    }

    public static class PreparedOoxmlSign {
        private final Path tempFile;
        private final OPCPackage opcPackage;
        private final SignatureInfo signatureInfo;
        private final DOMSignContext xmlSignContext;
        private final String digestBase64;

        public PreparedOoxmlSign(Path tempFile, OPCPackage opcPackage, SignatureInfo signatureInfo,
                                 DOMSignContext xmlSignContext, String digestBase64) {
            this.tempFile = tempFile;
            this.opcPackage = opcPackage;
            this.signatureInfo = signatureInfo;
            this.xmlSignContext = xmlSignContext;
            this.digestBase64 = digestBase64;
        }

        public String getDigestBase64() {
            return digestBase64;
        }
    }

    /**
     * Giải mã chuỗi chứng thư số X.509 Base64 (từ Viettel CertificateInfo: User -> Intermediate -> Root)
     */
    public List<X509Certificate> parseCertificateChain(List<String> base64Certs) {
        List<X509Certificate> chain = new ArrayList<>();
        if (base64Certs == null || base64Certs.isEmpty()) {
            return chain;
        }
        try {
            CertificateFactory cf = CertificateFactory.getInstance("X.509");
            for (String b64 : base64Certs) {
                if (b64 == null || b64.isBlank()) continue;
                String cleaned = b64
                        .replace("-----BEGIN CERTIFICATE-----", "")
                        .replace("-----END CERTIFICATE-----", "")
                        .replaceAll("\\s+", "");
                byte[] der = Base64.getDecoder().decode(cleaned);
                X509Certificate cert = (X509Certificate) cf.generateCertificate(new ByteArrayInputStream(der));
                chain.add(cert);
            }
        } catch (Exception e) {
            log.warn("Không thể giải mã chuỗi chứng thư X.509: {}", e.getMessage());
        }
        // Đảm bảo chứng thư số của người ký (End-Entity: basicConstraints == -1) luôn đứng đầu chuỗi [0],
        // tiếp theo là Intermediate CA và Root CA theo đúng chuẩn Microsoft Office / XAdES
        if (chain.size() > 1) {
            chain.sort((c1, c2) -> {
                int bc1 = c1.getBasicConstraints();
                int bc2 = c2.getBasicConstraints();
                boolean isEnd1 = (bc1 == -1);
                boolean isEnd2 = (bc2 == -1);
                if (isEnd1 != isEnd2) return isEnd1 ? -1 : 1;
                boolean isRoot1 = c1.getSubjectX500Principal().equals(c1.getIssuerX500Principal());
                boolean isRoot2 = c2.getSubjectX500Principal().equals(c2.getIssuerX500Principal());
                if (isRoot1 != isRoot2) return isRoot1 ? 1 : -1;
                return 0;
            });
        }
        return chain;
    }

    /**
     * Bước 1 (Pre-Sign): Mở file .docx/.xlsx, tạo khung XMLDSig và tính chính xác mã băm SHA-256 (Base64) của SignedInfo
     * để gửi sang API SignHash của Viettel MySign / VNPT SmartCA.
     */
    public PreparedOoxmlSign prepareExternalSign(byte[] ooxmlBytes,
                                                 String extension,
                                                 List<X509Certificate> certChain,
                                                 String signatureDescription,
                                                 Date signingTime) throws Exception {
        if (ooxmlBytes == null || ooxmlBytes.length == 0) {
            throw new IllegalArgumentException("Dữ liệu file .docx/.xlsx cần ký không được rỗng.");
        }
        if (certChain == null || certChain.isEmpty()) {
            throw new IllegalArgumentException("Thiếu chuỗi chứng thư số X.509 từ nhà phát hành để nhúng vào file.");
        }

        String suffix = (extension != null && extension.startsWith(".")) ? extension : ("." + (extension != null ? extension : "docx"));
        Path tempFile = Files.createTempFile("nvl_ooxml_sign_", suffix);
        Files.write(tempFile, ooxmlBytes);

        OPCPackage pkg = null;
        try {
            pkg = OPCPackage.open(tempFile.toFile(), PackageAccess.READ_WRITE);

            SignatureConfig sigConfig = new SignatureConfig();
            sigConfig.setKey(null); // External HSM signing (khóa bí mật nằm trên HSM của Viettel/VNPT)
            sigConfig.setSigningCertificateChain(certChain);
            sigConfig.setDigestAlgo(HashAlgorithm.sha256);
            sigConfig.setXadesDigestAlgo(HashAlgorithm.sha256);
            sigConfig.setExecutionTime(signingTime != null ? signingTime : new Date());
            sigConfig.setIncludeEntireCertificateChain(true);
            sigConfig.setIncludeIssuerSerial(true);
            if (signatureDescription != null && !signatureDescription.isBlank()) {
                sigConfig.setSignatureDescription(signatureDescription);
            }

            SignatureInfo sigInfo = new SignatureInfo() {
                @Override
                public DOMSignContext createXMLSignContext(Document doc) {
                    initXmlProvider();
                    DOMSignContext ctx = new DOMSignContext(PLACEHOLDER_PRIVATE_KEY, doc);
                    ctx.setURIDereferencer(getUriDereferencer());
                    return ctx;
                }
            };
            sigInfo.setOpcPackage(pkg);
            sigInfo.setSignatureConfig(sigConfig);

            Document document = DocumentHelper.createDocument();
            DOMSignContext xmlSignContext = sigInfo.createXMLSignContext(document);
            DOMSignedInfo signedInfo = sigInfo.preSign(xmlSignContext);

            // Tính chính xác mã băm SHA-256 của phần tử <SignedInfo> trong DOM (y hệt SignatureInfo.signDigest của Apache POI)
            Element signedInfoEl = (Element) document.getElementsByTagNameNS("http://www.w3.org/2000/09/xmldsig#", "SignedInfo").item(0);
            DOMSubTreeData subTree = new DOMSubTreeData(signedInfoEl, true);
            ByteArrayOutputStream c14nBaos = new ByteArrayOutputStream();
            signedInfo.getCanonicalizationMethod().transform(subTree, xmlSignContext, c14nBaos);
            byte[] sha256Digest = MessageDigest.getInstance("SHA-256").digest(c14nBaos.toByteArray());
            String digestBase64 = Base64.getEncoder().encodeToString(sha256Digest);

            log.info("[OOXML Sign] PreSign thành công ({} bytes), SHA-256 SignedInfo (Base64) len={}",
                    ooxmlBytes.length, digestBase64 != null ? digestBase64.length() : 0);

            return new PreparedOoxmlSign(tempFile, pkg, sigInfo, xmlSignContext, digestBase64);
        } catch (Exception e) {
            if (pkg != null) {
                try { pkg.revert(); } catch (Exception ignored) {}
            }
            try { Files.deleteIfExists(tempFile); } catch (Exception ignored) {}
            throw e;
        }
    }

    /**
     * Bước 2 (Post-Sign): Nhúng chữ ký RSA Base64 thật từ nhà phát hành vào file .docx/.xlsx và trả về file đã ký hoàn chỉnh.
     */
    public byte[] completeExternalSign(PreparedOoxmlSign prepared, String realBase64Signature) throws Exception {
        if (prepared == null) {
            throw new IllegalArgumentException("Phiên chuẩn bị ký OOXML không tồn tại.");
        }
        if (realBase64Signature == null || realBase64Signature.isBlank()) {
            abortPreparedSign(prepared);
            throw new IllegalArgumentException("Thiếu giá trị chữ ký số Base64 thật từ nhà phát hành.");
        }

        try {
            String cleanSig = realBase64Signature.replaceAll("\\s+", "");
            prepared.signatureInfo.postSign(prepared.xmlSignContext, cleanSig);
            prepared.opcPackage.close(); // Ghi chính thức _xmlsignatures/sigN.xml vào gói OOXML

            byte[] signedBytes = Files.readAllBytes(prepared.tempFile);
            log.info("[OOXML Sign] PostSign hoàn tất! File đã nhúng chữ ký số thật ({} bytes).", signedBytes.length);
            return signedBytes;
        } catch (Exception e) {
            try { prepared.opcPackage.revert(); } catch (Exception ignored) {}
            throw e;
        } finally {
            try { Files.deleteIfExists(prepared.tempFile); } catch (Exception ignored) {}
        }
    }

    /**
     * Hủy phiên ký tạm khi người dùng từ chối ký, hết hạn hoặc gặp lỗi
     */
    public void abortPreparedSign(PreparedOoxmlSign prepared) {
        if (prepared == null) return;
        try { prepared.opcPackage.revert(); } catch (Exception ignored) {}
        try { Files.deleteIfExists(prepared.tempFile); } catch (Exception ignored) {}
    }

    /**
     * Kiểm tra file .docx/.xlsx có chứa chữ ký số mật mã XMLDSig thực tế hay không
     */
    public boolean hasXmlSignatures(byte[] ooxmlBytes) {
        if (ooxmlBytes == null || ooxmlBytes.length < 100) return false;
        try (OPCPackage pkg = OPCPackage.open(new ByteArrayInputStream(ooxmlBytes))) {
            SignatureInfo sigInfo = new SignatureInfo();
            sigInfo.setSignatureConfig(new SignatureConfig());
            sigInfo.setOpcPackage(pkg);
            for (SignaturePart ignored : sigInfo.getSignatureParts()) {
                return true;
            }
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Xác thực mật mã toàn bộ chữ ký số XMLDSig bên trong file .docx/.xlsx
     */
    public boolean verifyOoxmlSignatures(byte[] ooxmlBytes) {
        if (ooxmlBytes == null || ooxmlBytes.length < 100) return false;
        try (OPCPackage pkg = OPCPackage.open(new ByteArrayInputStream(ooxmlBytes))) {
            SignatureInfo sigInfo = new SignatureInfo();
            sigInfo.setSignatureConfig(new SignatureConfig());
            sigInfo.setOpcPackage(pkg);
            boolean hasAny = false;
            for (SignaturePart part : sigInfo.getSignatureParts()) {
                hasAny = true;
                if (!part.validate()) {
                    return false;
                }
            }
            return hasAny;
        } catch (Exception e) {
            log.warn("[OOXML Verify] Lỗi xác thực chữ ký trong file: {}", e.getMessage());
            return false;
        }
    }
}
