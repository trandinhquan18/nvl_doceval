package com.school.doceval.nq52.signature;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.bouncycastle.asn1.ASN1Encoding;
import org.bouncycastle.asn1.DERNull;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.asn1.x509.DigestInfo;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.junit.jupiter.api.Test;

import javax.crypto.Cipher;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Security;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class Nq52OoxmlSigningServiceTest {

    private final Nq52OoxmlSigningService signingService = new Nq52OoxmlSigningService();

    @Test
    void externalSignDocx_producesCryptographicallyValidOoxmlSignature() throws Exception {
        KeyPair kp = generateRsaKeyPair();
        X509Certificate cert = generateSelfSignedCert(kp, "CN=Nguyen Van A, O=Truong THCS Nguyen Van Linh, C=VN");

        byte[] docxBytes;
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            doc.createParagraph().createRun().setText("Phieu danh gia xep loai vien chuc NQ52");
            doc.write(bos);
            docxBytes = bos.toByteArray();
        }

        assertFalse(signingService.hasXmlSignatures(docxBytes));

        var prepared = signingService.prepareExternalSign(docxBytes, ".docx", List.of(cert), "Ky so Viettel MySign", new Date());
        assertNotNull(prepared.getDigestBase64());
        assertEquals(32, Base64.getDecoder().decode(prepared.getDigestBase64()).length);

        String rsaSigBase64 = signSha256HashLikeViettelHsm(prepared.getDigestBase64(), kp.getPrivate());
        byte[] signedDocx = signingService.completeExternalSign(prepared, rsaSigBase64);

        assertTrue(signingService.hasXmlSignatures(signedDocx), "Signed DOCX must contain XMLDSig signature part");
        assertTrue(signingService.verifyOoxmlSignatures(signedDocx), "Embedded XMLDSig signature must be cryptographically valid");
    }

    @Test
    void externalSignXlsx_supportsSequentialMultiLevelSignatures() throws Exception {
        KeyPair kp1 = generateRsaKeyPair();
        X509Certificate cert1 = generateSelfSignedCert(kp1, "CN=Giao Vien 1, C=VN");
        KeyPair kp2 = generateRsaKeyPair();
        X509Certificate cert2 = generateSelfSignedCert(kp2, "CN=To Truong 1, C=VN");

        byte[] xlsxBytes;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            wb.createSheet("Mau_01TKNV").createRow(0).createCell(0).setCellValue("Bang tu danh gia ket qua");
            wb.write(bos);
            xlsxBytes = bos.toByteArray();
        }

        // Level 1: Teacher signs
        var prep1 = signingService.prepareExternalSign(xlsxBytes, ".xlsx", List.of(cert1), "Giao vien ky so", new Date());
        String sig1 = signSha256HashLikeViettelHsm(prep1.getDigestBase64(), kp1.getPrivate());
        byte[] signedOnce = signingService.completeExternalSign(prep1, sig1);
        assertTrue(signingService.verifyOoxmlSignatures(signedOnce));

        // Level 2: Dept Leader signs sequentially on the same signed Excel file
        var prep2 = signingService.prepareExternalSign(signedOnce, ".xlsx", List.of(cert2), "To truong ky so", new Date());
        String sig2 = signSha256HashLikeViettelHsm(prep2.getDigestBase64(), kp2.getPrivate());
        byte[] signedTwice = signingService.completeExternalSign(prep2, sig2);

        assertTrue(signingService.verifyOoxmlSignatures(signedTwice), "Both sequential signatures must remain valid");
    }

    private KeyPair generateRsaKeyPair() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        return kpg.generateKeyPair();
    }

    private X509Certificate generateSelfSignedCert(KeyPair kp, String dn) throws Exception {
        if (Security.getProvider("BC") == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
        long now = System.currentTimeMillis();
        Date from = new Date(now - 60_000L);
        Date to = new Date(now + 365L * 24 * 60 * 60 * 1000);
        X500Name name = new X500Name(dn);
        JcaX509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
                name, BigInteger.valueOf(now), from, to, name, kp.getPublic());
        ContentSigner signer = new JcaContentSignerBuilder("SHA256withRSA").setProvider("BC").build(kp.getPrivate());
        return new JcaX509CertificateConverter().setProvider("BC").getCertificate(builder.build(signer));
    }

    /**
     * Simulates exact Viettel MySign HSM SignHash (hashAlgo=SHA-256, signAlgo=RSA PKCS#1 v1.5)
     */
    private String signSha256HashLikeViettelHsm(String sha256Base64, PrivateKey privateKey) throws Exception {
        byte[] digestBytes = Base64.getDecoder().decode(sha256Base64);
        DigestInfo digestInfo = new DigestInfo(new AlgorithmIdentifier(NISTObjectIdentifiers.id_sha256, DERNull.INSTANCE), digestBytes);
        byte[] derDigestInfo = digestInfo.getEncoded(ASN1Encoding.DER);
        Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        cipher.init(Cipher.ENCRYPT_MODE, privateKey);
        byte[] signatureBytes = cipher.doFinal(derDigestInfo);
        return Base64.getEncoder().encodeToString(signatureBytes);
    }
}
