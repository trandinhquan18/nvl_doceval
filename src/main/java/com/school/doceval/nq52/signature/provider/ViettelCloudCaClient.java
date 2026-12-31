package com.school.doceval.nq52.signature.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.school.doceval.nq52.signature.Nq52OoxmlSigningService;
import com.school.doceval.nq52.signature.config.SignatureProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client kết nối API thật dịch vụ Viettel MySign / Viettel Cloud-CA.
 * Tuân thủ chính xác Tài liệu tích hợp dịch vụ chữ ký số Mysign Viettel v1.8 (02/2025):
 * 1. Login: POST {BASE_URL}/vtss/service/ras/v1/login
 * 2. CertificateInfo: POST {BASE_URL}/vtss/service/certificates/info (Bearer Token)
 * 3. SignHash: POST {BASE_URL}/vtss/service/signHash (async=0 đồng bộ, async=2 bất đồng bộ, Bearer Token)
 * 4. Get signing request status: POST {BASE_URL}/vtss/service/requests/status (Bearer Token)
 *
 * Tuyệt đối không sử dụng dữ liệu mock.
 */
@Component
public class ViettelCloudCaClient {

    private static final Logger log = LoggerFactory.getLogger(ViettelCloudCaClient.class);

    public static final String DEFAULT_PROFILE_ID = "ADSS RAS Profile 001";
    public static final String HASH_ALGO_SHA256_OID = "2.16.840.1.101.3.4.2.1";
    public static final String SIGN_ALGO_RSA_OID = "1.2.840.113549.1.1.1";
    private static final int SYNC_SIGN_TIMEOUT_SECONDS = 90;

    private final SignatureProperties signatureProperties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final Nq52OoxmlSigningService ooxmlSigningService;

    /**
     * Lưu phiên giao dịch bất đồng bộ đang chờ ký (key = Viettel transactionId)
     * để dùng lại access_token và metadata chứng thư số thật khi gọi /vtss/service/requests/status.
     */
    private final Map<String, PendingViettelTx> pendingTransactions = new ConcurrentHashMap<>();
    private final Map<String, PendingOtpSession> pendingOtpSessions = new ConcurrentHashMap<>();

    public static class OtpChannelInfo {
        public final String otpType; // SMS_OTP hoặc EMAIL_OTP
        public final String sentTo;

        public OtpChannelInfo(String otpType, String sentTo) {
            this.otpType = otpType;
            this.sentTo = sentTo;
        }
    }

    public static class ViettelOtpRequestResult {
        public final String sessionId;
        public final String userId;
        public final String authType;
        public final List<OtpChannelInfo> otpChannels;
        public final String rawResponse;

        public ViettelOtpRequestResult(String sessionId, String userId, String authType,
                                       List<OtpChannelInfo> otpChannels, String rawResponse) {
            this.sessionId = sessionId;
            this.userId = userId;
            this.authType = authType;
            this.otpChannels = otpChannels;
            this.rawResponse = rawResponse;
        }
    }

    private static class PendingOtpSession {
        final String userId;
        final String authToken; // application_access_token từ API 1 (hoặc access_token từ API 2)
        final List<OtpChannelInfo> channels;
        final Instant expiresAt;

        PendingOtpSession(String userId, String authToken, List<OtpChannelInfo> channels, Instant expiresAt) {
            this.userId = userId;
            this.authToken = authToken;
            this.channels = channels;
            this.expiresAt = expiresAt;
        }
    }

    public static class PendingViettelTx {
        public final String accessToken;
        public final ViettelCredentialDetail credential;
        public final Nq52OoxmlSigningService.PreparedOoxmlSign preparedOoxml;
        public final Instant createdAt;

        public PendingViettelTx(String accessToken, ViettelCredentialDetail credential,
                                Nq52OoxmlSigningService.PreparedOoxmlSign preparedOoxml) {
            this.accessToken = accessToken;
            this.credential = credential;
            this.preparedOoxml = preparedOoxml;
            this.createdAt = Instant.now();
        }
    }

    /**
     * Kết quả tra cứu trạng thái giao dịch ký số Viettel MySign (từ /vtss/service/requests/status)
     */
    public static class ViettelSignStatusResult {
        public final String status; // WAITING, APPROVED, REJECTED, EXPIRED, FAILED
        public final String viettelStatusCode;
        public final String message;
        public final String signatureValue; // Chữ ký RSA Base64 thật từ Viettel HSM
        public final ViettelCredentialDetail credential;
        public final byte[] signedFileBytes; // File .docx/.xlsx đã nhúng chữ ký số XMLDSig thật
        public final String rawResponse;

        public ViettelSignStatusResult(String status, String viettelStatusCode, String message,
                                       String signatureValue, ViettelCredentialDetail credential, String rawResponse) {
            this(status, viettelStatusCode, message, signatureValue, credential, null, rawResponse);
        }

        public ViettelSignStatusResult(String status, String viettelStatusCode, String message,
                                       String signatureValue, ViettelCredentialDetail credential,
                                       byte[] signedFileBytes, String rawResponse) {
            this.status = status;
            this.viettelStatusCode = viettelStatusCode;
            this.message = message;
            this.signatureValue = signatureValue;
            this.credential = credential;
            this.signedFileBytes = signedFileBytes;
            this.rawResponse = rawResponse;
        }
    }

    @Autowired
    public ViettelCloudCaClient(SignatureProperties signatureProperties,
                                ObjectMapper objectMapper,
                                Nq52OoxmlSigningService ooxmlSigningService) {
        this.signatureProperties = signatureProperties;
        this.objectMapper = objectMapper;
        this.ooxmlSigningService = ooxmlSigningService;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    /**
     * DTO lưu trữ thông tin chứng thư số Viettel trả về từ /vtss/service/certificates/info
     */
    public static class ViettelCredentialDetail {
        private String credentialId;
        private String serialNumber;
        private String subjectDN;
        private String issuerDN;
        private Instant validFrom;
        private Instant validTo;
        private String certStatus;
        private String keyStatus;
        private String signAlgo = SIGN_ALGO_RSA_OID;
        private List<String> certificates = new ArrayList<>();
        private String rawResponse;

        public String getCredentialId() { return credentialId; }
        public void setCredentialId(String credentialId) { this.credentialId = credentialId; }
        public String getSerialNumber() { return serialNumber; }
        public void setSerialNumber(String serialNumber) { this.serialNumber = serialNumber; }
        public String getSubjectDN() { return subjectDN; }
        public void setSubjectDN(String subjectDN) { this.subjectDN = subjectDN; }
        public String getIssuerDN() { return issuerDN; }
        public void setIssuerDN(String issuerDN) { this.issuerDN = issuerDN; }
        public Instant getValidFrom() { return validFrom; }
        public void setValidFrom(Instant validFrom) { this.validFrom = validFrom; }
        public Instant getValidTo() { return validTo; }
        public void setValidTo(Instant validTo) { this.validTo = validTo; }
        public String getCertStatus() { return certStatus; }
        public void setCertStatus(String certStatus) { this.certStatus = certStatus; }
        public String getKeyStatus() { return keyStatus; }
        public void setKeyStatus(String keyStatus) { this.keyStatus = keyStatus; }
        public String getSignAlgo() { return signAlgo; }
        public void setSignAlgo(String signAlgo) { this.signAlgo = signAlgo; }
        public List<String> getCertificates() { return certificates; }
        public void setCertificates(List<String> certificates) { this.certificates = certificates; }
        public String getRawResponse() { return rawResponse; }
        public void setRawResponse(String rawResponse) { this.rawResponse = rawResponse; }
    }

    /**
     * Chuyển đổi mã băm SHA-256 dạng Hex (64 ký tự) thành dạng Base64 (44 ký tự) theo đặc tả Viettel MySign
     */
    public static String ensureBase64Hash(String hashInput) {
        if (hashInput == null || hashInput.isBlank()) return "";
        String trimmed = hashInput.trim();
        if (trimmed.length() == 64 && trimmed.matches("^[0-9a-fA-F]{64}$")) {
            byte[] bytes = new byte[32];
            for (int i = 0; i < 32; i++) {
                bytes[i] = (byte) Integer.parseInt(trimmed.substring(i * 2, i * 2 + 2), 16);
            }
            return Base64.getEncoder().encodeToString(bytes);
        }
        return trimmed;
    }

    /**
     * Chuẩn hóa tên tài liệu / mô tả hiển thị trên ứng dụng Viettel MySign (Tài liệu v1.8 trang 23-24, 37-38):
     * - Chỉ gồm [a-zA-Z0-9_ -] (không dấu tiếng Việt)
     * - Mã hóa Base64 UTF-8 có độ dài < 100 ký tự (raw <= 72 ký tự => Base64 <= 96 ký tự)
     */
    public static String encodeDocumentName(String docName) {
        if (docName == null || docName.isBlank()) {
            docName = "Tai lieu danh gia NQ52";
        }
        String unaccented = Normalizer.normalize(docName, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replaceAll("[đĐ]", "d")
                .replaceAll("[^a-zA-Z0-9_\\- ]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (unaccented.isEmpty()) {
            unaccented = "Tai lieu danh gia NQ52";
        }
        if (unaccented.length() > 70) {
            unaccented = unaccented.substring(0, 70).trim();
        }
        return Base64.getEncoder().encodeToString(unaccented.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Parse thời gian GeneralizedTime RFC 5280 từ Viettel (ví dụ: "20180709132216+0000" hoặc "20180709132216Z")
     */
    public static Instant parseGeneralizedTime(String val) {
        if (val == null || val.isBlank()) return null;
        try {
            return Instant.parse(val);
        } catch (Exception ignored) {}
        try {
            DateTimeFormatter dtf = DateTimeFormatter.ofPattern("yyyyMMddHHmmss[X][Z][xx][xxx]");
            return ZonedDateTime.parse(val, dtf.withZone(ZoneId.of("UTC"))).toInstant();
        } catch (Exception ignored) {}
        try {
            if (val.length() >= 14) {
                DateTimeFormatter dtf = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
                return LocalDateTime.parse(val.substring(0, 14), dtf).atZone(ZoneId.of("UTC")).toInstant();
            }
        } catch (Exception ignored) {}
        return null;
    }

    private SignatureProperties.ProviderConfig requireConfiguredConfig() {
        SignatureProperties.ProviderConfig config = signatureProperties != null
                ? signatureProperties.getViettelCloudCa()
                : null;
        if (config == null || !config.isConfigured()) {
            throw new IllegalStateException(
                    "Chưa cấu hình đầy đủ VIETTEL_CLIENT_ID và VIETTEL_CLIENT_SECRET trong file .env của máy chủ.");
        }
        return config;
    }

    private String resolveBaseUrl(SignatureProperties.ProviderConfig config) {
        String url = (config != null && config.getBaseUrl() != null && !config.getBaseUrl().isBlank())
                ? config.getBaseUrl().trim()
                : "https://remotesigning.viettel.vn";
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        return url;
    }

    private String resolveProfileId(SignatureProperties.ProviderConfig config) {
        if (config != null && config.getProfileId() != null && !config.getProfileId().isBlank()) {
            return config.getProfileId().trim();
        }
        return DEFAULT_PROFILE_ID;
    }

    // =========================================================================
    // PHỤ LỤC 2 — XÁC THỰC LIÊN KẾT TÀI KHOẢN VIETTEL MYSIGN (TRANG 61-67):
    // 1. POST /vtss/service/ras/v1/authenticate (form-urlencoded, client_credentials)
    // 2. POST /vtss/service/ras/v1/user/enrol (Bearer appToken -> gửi OTP SMS/Email)
    // 3. POST /vtss/service/ras/v1/authentication/otp/verify (Bearer token -> xác thực OTP)
    // =========================================================================

    /**
     * Phụ lục 2 - API 1: Xác thực Client (authenticate) lấy application_access_token
     */
    public String authenticateClient() throws Exception {
        SignatureProperties.ProviderConfig config = requireConfiguredConfig();
        String targetUrl = resolveBaseUrl(config);
        String clientId = config.getClientId().trim();
        String clientSecret = config.getClientSecret().trim();

        String formBody = "client_id=" + URLEncoder.encode(clientId, StandardCharsets.UTF_8)
                + "&client_secret=" + URLEncoder.encode(clientSecret, StandardCharsets.UTF_8)
                + "&grant_type=client_credentials";

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(targetUrl + "/vtss/service/ras/v1/authenticate"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(Math.max(15, config.getTimeoutSeconds())))
                .POST(HttpRequest.BodyPublishers.ofString(formBody))
                .build();

        log.info("[Viettel MySign] Phụ lục 2 - API 1 (Authenticate Client): POST {}/vtss/service/ras/v1/authenticate", targetUrl);
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        log.info("[Viettel MySign] Phụ lục 2 - API 1 HTTP {}", response.statusCode());

        if (response.statusCode() == 200) {
            JsonNode node = objectMapper.readTree(response.body());
            String accessToken = node.path("access_token").asText("");
            if (accessToken.isBlank()) {
                throw new IllegalStateException("Cổng Viettel MySign không trả về access_token khi xác thực Client.");
            }
            return accessToken;
        }
        throw new IllegalArgumentException(parseViettelError(response.statusCode(), response.body(), clientId, clientId));
    }

    /**
     * Phụ lục 2 - API 1 + API 2: Xác thực User (user/enrol) -> Viettel gửi mã OTP về SĐT/Email đã đăng ký
     */
    public ViettelOtpRequestResult requestUserEnrolOtp(String userId) throws Exception {
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("Tên tài khoản / User ID Viettel MySign không được để trống.");
        }
        cleanupExpiredOtpSessions();

        SignatureProperties.ProviderConfig config = requireConfiguredConfig();
        String targetUrl = resolveBaseUrl(config);
        String appAccessToken = authenticateClient();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("user_id", userId.trim());

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(targetUrl + "/vtss/service/ras/v1/user/enrol"))
                .header("Authorization", "Bearer " + appAccessToken)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(Math.max(15, config.getTimeoutSeconds())))
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();

        log.info("[Viettel MySign] Phụ lục 2 - API 2 (User Enrol): POST {}/vtss/service/ras/v1/user/enrol cho user_id={}",
                targetUrl, userId.trim());
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        log.info("[Viettel MySign] Phụ lục 2 - API 2 HTTP {}", response.statusCode());

        if (response.statusCode() != 200) {
            throw new IllegalArgumentException(
                    parseViettelError(response.statusCode(), response.body(), userId.trim(), config.getClientId()));
        }

        JsonNode root = objectMapper.readTree(response.body());
        String authType = root.path("auth_type").asText("OTP");
        String enrolToken = root.path("access_token").asText("");
        String verifyBearer = !enrolToken.isBlank() ? enrolToken : appAccessToken;

        List<OtpChannelInfo> channels = new ArrayList<>();
        JsonNode otpInfoArr = root.path("otp_info");
        if (otpInfoArr.isArray()) {
            for (JsonNode item : otpInfoArr) {
                String otpType = item.path("otp_type").asText("").trim();
                String sentTo = item.path("sent_to").asText("").trim();
                if (!otpType.isBlank()) {
                    channels.add(new OtpChannelInfo(otpType, sentTo));
                }
            }
        }
        if (channels.isEmpty()) {
            channels.add(new OtpChannelInfo("SMS_OTP", ""));
        }

        String sessionId = UUID.randomUUID().toString();
        pendingOtpSessions.put(sessionId, new PendingOtpSession(
                userId.trim(), verifyBearer, channels, Instant.now().plusSeconds(300)));

        return new ViettelOtpRequestResult(sessionId, userId.trim(), authType, channels, response.body());
    }

    /**
     * Phụ lục 2 - API 3: Xác thực OTP (authentication/otp/verify) -> chỉ khi Viettel xác nhận 200 OK mới trả về chứng thư số thật.
     */
    public CaSignResult verifyUserOtpAndFetchCertificate(String sessionId, String smsOtp, String emailOtp) {
        if (sessionId == null || sessionId.isBlank()) {
            return CaSignResult.error("Phiên xác thực OTP không hợp lệ. Vui lòng gửi lại mã OTP.");
        }
        PendingOtpSession session = pendingOtpSessions.get(sessionId.trim());
        if (session == null || Instant.now().isAfter(session.expiresAt)) {
            pendingOtpSessions.remove(sessionId.trim());
            return CaSignResult.error("Phiên xác thực OTP đã hết hạn. Vui lòng bấm gửi lại mã OTP mới.");
        }

        try {
            SignatureProperties.ProviderConfig config = requireConfiguredConfig();
            String targetUrl = resolveBaseUrl(config);

            List<Map<String, String>> otpInfoPayload = new ArrayList<>();
            for (OtpChannelInfo ch : session.channels) {
                if ("SMS_OTP".equalsIgnoreCase(ch.otpType)) {
                    if (smsOtp == null || smsOtp.isBlank()) {
                        return CaSignResult.error("Vui lòng nhập mã OTP gửi về số điện thoại (" + ch.sentTo + ").");
                    }
                    Map<String, String> item = new LinkedHashMap<>();
                    item.put("otp", smsOtp.trim());
                    item.put("otp_type", "SMS_OTP");
                    otpInfoPayload.add(item);
                } else if ("EMAIL_OTP".equalsIgnoreCase(ch.otpType)) {
                    if (emailOtp == null || emailOtp.isBlank()) {
                        return CaSignResult.error("Vui lòng nhập mã OTP gửi về Email (" + ch.sentTo + ").");
                    }
                    Map<String, String> item = new LinkedHashMap<>();
                    item.put("otp", emailOtp.trim());
                    item.put("otp_type", "EMAIL_OTP");
                    otpInfoPayload.add(item);
                }
            }

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("user_id", session.userId);
            body.put("otp_info", otpInfoPayload);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(targetUrl + "/vtss/service/ras/v1/authentication/otp/verify"))
                    .header("Authorization", "Bearer " + session.authToken)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .timeout(Duration.ofSeconds(Math.max(15, config.getTimeoutSeconds())))
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                    .build();

            log.info("[Viettel MySign] Phụ lục 2 - API 3 (Verify OTP): POST {}/vtss/service/ras/v1/authentication/otp/verify cho user_id={}",
                    targetUrl, session.userId);
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            log.info("[Viettel MySign] Phụ lục 2 - API 3 (Verify OTP) HTTP {}", response.statusCode());

            if (response.statusCode() != 200) {
                String errMsg = parseViettelError(response.statusCode(), response.body(), session.userId, config.getClientId());
                CaSignResult err = CaSignResult.error(errMsg);
                err.setRawResponse(response.body());
                return err;
            }

            JsonNode verifyNode = objectMapper.readTree(response.body());
            String verifiedAccessToken = verifyNode.path("access_token").asText("");
            if (verifiedAccessToken.isBlank()) {
                return CaSignResult.error("Cổng Viettel MySign không trả về access_token sau khi xác thực OTP.");
            }

            // OTP đã được Viettel xác thực chính xác -> xóa phiên OTP và lấy chứng thư số X.509 thật
            pendingOtpSessions.remove(sessionId.trim());

            String loginToken = login(session.userId);
            ViettelCredentialDetail certDetail = getCertificateInfo(loginToken, session.userId, null);

            CaSignResult res = CaSignResult.success(
                    certDetail.getSubjectDN(),
                    certDetail.getSerialNumber() != null && !certDetail.getSerialNumber().isBlank()
                            ? certDetail.getSerialNumber() : certDetail.getCredentialId(),
                    certDetail.getIssuerDN(),
                    certDetail.getValidFrom(),
                    certDetail.getValidTo(),
                    null,
                    "VIETTEL-OTP-VERIFIED-" + System.currentTimeMillis()
            );
            res.setRawResponse(certDetail.getRawResponse());
            return res;
        } catch (IllegalArgumentException | IllegalStateException e) {
            return CaSignResult.error(e.getMessage());
        } catch (Exception e) {
            log.error("[Viettel MySign] Lỗi xác thực OTP: {}", e.getMessage(), e);
            return CaSignResult.error("Lỗi kết nối Cổng Viettel MySign khi xác thực OTP: " + e.getMessage());
        }
    }

    public String getPendingOtpUserId(String sessionId) {
        if (sessionId == null) return null;
        PendingOtpSession s = pendingOtpSessions.get(sessionId.trim());
        return s != null ? s.userId : null;
    }

    private void cleanupExpiredOtpSessions() {
        Instant now = Instant.now();
        pendingOtpSessions.entrySet().removeIf(e -> now.isAfter(e.getValue().expiresAt));
    }

    // =========================================================================
    // 1. API LOGIN: POST {BASE_URL}/vtss/service/ras/v1/login
    // =========================================================================
    public String login(String userId) throws Exception {
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("User ID (tài khoản Viettel MySign) không được để trống.");
        }
        SignatureProperties.ProviderConfig config = requireConfiguredConfig();
        String targetUrl = resolveBaseUrl(config);
        String clientId = config.getClientId().trim();
        String clientSecret = config.getClientSecret().trim();
        String profileId = resolveProfileId(config);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("client_id", clientId);
        body.put("client_secret", clientSecret);
        body.put("profile_id", profileId);
        body.put("user_id", userId.trim());

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(targetUrl + "/vtss/service/ras/v1/login"))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(Math.max(15, config.getTimeoutSeconds())))
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();

        log.info("[Viettel MySign] API 1 (Login): POST {}/vtss/service/ras/v1/login cho user_id={}", targetUrl, userId.trim());
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        log.info("[Viettel MySign] API 1 (Login) HTTP {}", response.statusCode());

        if (response.statusCode() == 200) {
            JsonNode node = objectMapper.readTree(response.body());
            String accessToken = node.path("access_token").asText("");
            if (accessToken.isBlank()) {
                throw new IllegalStateException("Cổng Viettel MySign phản hồi 200 nhưng không tìm thấy access_token.");
            }
            return accessToken;
        }
        throw new IllegalArgumentException(parseViettelError(response.statusCode(), response.body(), userId.trim(), clientId));
    }

    // =========================================================================
    // 2. API CERTIFICATE INFO: POST {BASE_URL}/vtss/service/certificates/info
    // =========================================================================
    public ViettelCredentialDetail getCertificateInfo(String accessToken, String userId, String preferredCertSerial) throws Exception {
        SignatureProperties.ProviderConfig config = requireConfiguredConfig();
        String targetUrl = resolveBaseUrl(config);
        String clientId = config.getClientId().trim();
        String clientSecret = config.getClientSecret().trim();
        String profileId = resolveProfileId(config);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("client_id", clientId);
        body.put("client_secret", clientSecret);
        body.put("profile_id", profileId);
        body.put("user_id", userId.trim());
        body.put("certificates", "chain");
        body.put("certInfo", true);
        body.put("authInfo", true);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(targetUrl + "/vtss/service/certificates/info"))
                .header("Authorization", "Bearer " + accessToken)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(Math.max(15, config.getTimeoutSeconds())))
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();

        log.info("[Viettel MySign] API 2 (CertificateInfo): POST {}/vtss/service/certificates/info cho user_id={}", targetUrl, userId.trim());
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        log.info("[Viettel MySign] API 2 (CertificateInfo) HTTP {}", response.statusCode());

        if (response.statusCode() != 200) {
            throw new IllegalArgumentException(parseViettelError(response.statusCode(), response.body(), userId.trim(), clientId));
        }

        JsonNode root = objectMapper.readTree(response.body());
        JsonNode selectedNode = selectBestCredentialNode(root, preferredCertSerial);
        if (selectedNode == null || selectedNode.isMissingNode()) {
            throw new IllegalArgumentException(
                    "Tài khoản Viettel MySign '" + userId.trim() + "' không có chứng thư số nào đang hoạt động.");
        }

        ViettelCredentialDetail detail = parseCredentialNode(selectedNode, response.body());
        if (detail.getCredentialId() == null || detail.getCredentialId().isBlank()) {
            throw new IllegalArgumentException(
                    "Không tìm thấy credential_id hợp lệ trong danh sách chứng thư số Viettel MySign của tài khoản '" + userId.trim() + "'.");
        }
        return detail;
    }

    private JsonNode selectBestCredentialNode(JsonNode root, String preferredCertSerial) {
        if (root == null || root.isNull() || root.isMissingNode()) return null;
        if (!root.isArray()) {
            return root;
        }
        if (root.isEmpty()) return null;

        // 1. Ưu tiên chứng thư số khớp serialNumber đã liên kết (nếu có) và đang ENABLED
        if (preferredCertSerial != null && !preferredCertSerial.isBlank()) {
            String targetSerial = preferredCertSerial.trim().replaceAll("[^0-9a-fA-F]", "");
            for (JsonNode item : root) {
                JsonNode certNode = item.path("cert");
                String itemSerial = certNode.path("SerialNumber").asText(certNode.path("serialNumber").asText(""))
                        .replaceAll("[^0-9a-fA-F]", "");
                if (!itemSerial.isBlank() && itemSerial.equalsIgnoreCase(targetSerial)) {
                    return item;
                }
            }
        }

        // 2. Ưu tiên chứng thư số có key.status = ENABLED và cert.status = valid
        for (JsonNode item : root) {
            String keyStatus = item.path("key").path("status").asText("");
            String certStatus = item.path("cert").path("status").asText("");
            String credId = item.path("credential_id").asText(item.path("credentialID").asText(""));
            if (!credId.isBlank()
                    && "ENABLED".equalsIgnoreCase(keyStatus)
                    && ("valid".equalsIgnoreCase(certStatus) || certStatus.isBlank())) {
                return item;
            }
        }

        // 3. Fallback: phần tử đầu tiên có credential_id
        for (JsonNode item : root) {
            String credId = item.path("credential_id").asText(item.path("credentialID").asText(""));
            if (!credId.isBlank()) {
                return item;
            }
        }
        return root.get(0);
    }

    private ViettelCredentialDetail parseCredentialNode(JsonNode item, String rawResponse) {
        ViettelCredentialDetail detail = new ViettelCredentialDetail();
        detail.setRawResponse(rawResponse);
        detail.setCredentialId(item.path("credential_id").asText(item.path("credentialID").asText("")));

        JsonNode keyNode = item.path("key");
        detail.setKeyStatus(keyNode.path("status").asText("ENABLED"));
        JsonNode algoArr = keyNode.path("algo");
        if (algoArr.isArray() && !algoArr.isEmpty()) {
            String firstAlgo = algoArr.get(0).asText("");
            if (!firstAlgo.isBlank()) {
                detail.setSignAlgo(firstAlgo);
            }
        }

        JsonNode certNode = item.path("cert");
        detail.setCertStatus(certNode.path("status").asText("valid"));
        detail.setSerialNumber(certNode.path("SerialNumber").asText(certNode.path("serialNumber").asText("")));
        detail.setSubjectDN(certNode.path("subjectDN").asText(""));
        detail.setIssuerDN(certNode.path("issuerDN").asText(""));
        detail.setValidFrom(parseGeneralizedTime(certNode.path("validFrom").asText("")));
        detail.setValidTo(parseGeneralizedTime(certNode.path("validTo").asText("")));

        JsonNode certsArr = certNode.path("certificates");
        if (certsArr.isArray() && !certsArr.isEmpty()) {
            for (JsonNode c : certsArr) {
                if (c != null && !c.asText("").isBlank()) {
                    detail.getCertificates().add(c.asText());
                }
            }
            try {
                byte[] certBytes = Base64.getDecoder().decode(certsArr.get(0).asText().replaceAll("\\s+", ""));
                CertificateFactory cf = CertificateFactory.getInstance("X.509");
                X509Certificate x509 = (X509Certificate) cf.generateCertificate(new ByteArrayInputStream(certBytes));
                if (detail.getSubjectDN() == null || detail.getSubjectDN().isBlank()) {
                    detail.setSubjectDN(x509.getSubjectX500Principal().getName());
                }
                if (detail.getIssuerDN() == null || detail.getIssuerDN().isBlank()) {
                    detail.setIssuerDN(x509.getIssuerX500Principal().getName());
                }
                if (detail.getSerialNumber() == null || detail.getSerialNumber().isBlank()) {
                    detail.setSerialNumber(x509.getSerialNumber().toString(16).toUpperCase());
                }
                if (detail.getValidFrom() == null) {
                    detail.setValidFrom(x509.getNotBefore().toInstant());
                }
                if (detail.getValidTo() == null) {
                    detail.setValidTo(x509.getNotAfter().toInstant());
                }
            } catch (Exception e) {
                log.debug("[Viettel MySign] Không thể parse X.509 từ cert/certificates[0]: {}", e.getMessage());
            }
        }
        return detail;
    }

    // =========================================================================
    // 3A. API SIGNHASH (ĐỒNG BỘ - async = 0): POST {BASE_URL}/vtss/service/signHash
    // =========================================================================
    public String signHashSync(String accessToken, ViettelCredentialDetail credential, String hashSha256,
                               String docId, String docName) throws Exception {
        SignatureProperties.ProviderConfig config = requireConfiguredConfig();
        String targetUrl = resolveBaseUrl(config);
        Map<String, Object> body = buildSignHashPayload(config, credential, hashSha256, docId, docName, 0);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(targetUrl + "/vtss/service/signHash"))
                .header("Authorization", "Bearer " + accessToken)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(Math.max(SYNC_SIGN_TIMEOUT_SECONDS, config.getTimeoutSeconds())))
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();

        log.info("[Viettel MySign] API 3 (SignHash Sync async=0): POST {}/vtss/service/signHash credentialID={}",
                targetUrl, credential.getCredentialId());
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        log.info("[Viettel MySign] API 3 (SignHash Sync) HTTP {}", response.statusCode());

        if (response.statusCode() == 200) {
            JsonNode root = objectMapper.readTree(response.body());
            JsonNode sigs = root.path("signatures");
            if (sigs.isArray() && !sigs.isEmpty() && !sigs.get(0).asText("").isBlank()) {
                return sigs.get(0).asText();
            }
            throw new IllegalStateException(
                    "Cổng Viettel MySign phản hồi 200 nhưng không trả về chữ ký số trong trường 'signatures'.");
        }
        throw new IllegalArgumentException(
                parseViettelError(response.statusCode(), response.body(), credential.getCredentialId(), config.getClientId()));
    }

    // =========================================================================
    // 3B. API SIGNHASH (BẤT ĐỒNG BỘ - async = 2): POST {BASE_URL}/vtss/service/signHash
    // =========================================================================
    public String signHashAsync(String accessToken, ViettelCredentialDetail credential, String hashSha256,
                                String docId, String docName) throws Exception {
        SignatureProperties.ProviderConfig config = requireConfiguredConfig();
        String targetUrl = resolveBaseUrl(config);
        Map<String, Object> body = buildSignHashPayload(config, credential, hashSha256, docId, docName, 2);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(targetUrl + "/vtss/service/signHash"))
                .header("Authorization", "Bearer " + accessToken)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(Math.max(20, config.getTimeoutSeconds())))
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();

        log.info("[Viettel MySign] API 3 (SignHash Async async=2): POST {}/vtss/service/signHash credentialID={}",
                targetUrl, credential.getCredentialId());
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        log.info("[Viettel MySign] API 3 (SignHash Async) HTTP {} - {}", response.statusCode(), response.body());

        if (response.statusCode() == 200) {
            JsonNode root = objectMapper.readTree(response.body());
            String txId = root.path("transactionId").asText(root.path("transaction_id").asText(""));
            if (!txId.isBlank()) {
                return txId;
            }
            throw new IllegalStateException(
                    "Cổng Viettel MySign phản hồi 200 nhưng không trả về mã transactionId.");
        }
        throw new IllegalArgumentException(
                parseViettelError(response.statusCode(), response.body(), credential.getCredentialId(), config.getClientId()));
    }

    private Map<String, Object> buildSignHashPayload(SignatureProperties.ProviderConfig config,
                                                     ViettelCredentialDetail credential,
                                                     String hashSha256,
                                                     String docId,
                                                     String docName,
                                                     int asyncMode) {
        String base64Hash = ensureBase64Hash(hashSha256);
        if (base64Hash.isBlank()) {
            throw new IllegalArgumentException("Mã băm SHA-256 của tài liệu ký không được để trống.");
        }
        String base64DocName = encodeDocumentName(docName);

        Map<String, Object> docItem = new LinkedHashMap<>();
        docItem.put("document_id", docId != null && !docId.isBlank() ? docId : String.valueOf(System.currentTimeMillis()));
        docItem.put("document_name", base64DocName);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("credentialID", credential.getCredentialId());
        body.put("client_id", config.getClientId().trim());
        body.put("client_secret", config.getClientSecret().trim());
        body.put("numSignatures", 1);
        body.put("description", base64DocName);
        body.put("documents", Collections.singletonList(docItem));
        body.put("hash", Collections.singletonList(base64Hash));
        body.put("hashAlgo", HASH_ALGO_SHA256_OID);
        body.put("signAlgo", credential.getSignAlgo() != null && !credential.getSignAlgo().isBlank()
                ? credential.getSignAlgo() : SIGN_ALGO_RSA_OID);
        body.put("async", asyncMode);
        return body;
    }

    // =========================================================================
    // 4. API GET SIGNING REQUEST STATUS: POST {BASE_URL}/vtss/service/requests/status
    // =========================================================================
    public ViettelSignStatusResult checkSigningStatus(String viettelTransactionId) {
        if (viettelTransactionId == null || viettelTransactionId.isBlank()) {
            return new ViettelSignStatusResult("FAILED", "MISSING_TX",
                    "Thiếu mã giao dịch Viettel transactionId.", null, null, null);
        }
        PendingViettelTx pending = pendingTransactions.get(viettelTransactionId);
        if (pending == null) {
            return new ViettelSignStatusResult("EXPIRED", "4001",
                    "Phiên giao dịch Viettel MySign không tồn tại hoặc đã hết hạn.", null, null, null);
        }

        try {
            SignatureProperties.ProviderConfig config = requireConfiguredConfig();
            String targetUrl = resolveBaseUrl(config);

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("transactionId", viettelTransactionId);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(targetUrl + "/vtss/service/requests/status"))
                    .header("Authorization", "Bearer " + pending.accessToken)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .timeout(Duration.ofSeconds(Math.max(15, config.getTimeoutSeconds())))
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            log.info("[Viettel MySign] API 4 (Request Status): txId={} HTTP {}", viettelTransactionId, response.statusCode());

            if (response.statusCode() != 200) {
                String errMsg = parseViettelError(response.statusCode(), response.body(), viettelTransactionId, config.getClientId());
                return new ViettelSignStatusResult("FAILED", String.valueOf(response.statusCode()),
                        errMsg, null, pending.credential, response.body());
            }

            JsonNode root = objectMapper.readTree(response.body());
            String code = root.path("status").asText("").trim();

            if ("1".equals(code)) {
                JsonNode sigs = root.path("signatures");
                if (sigs.isArray() && !sigs.isEmpty() && !sigs.get(0).asText("").isBlank()) {
                    String realSignature = sigs.get(0).asText();
                    pendingTransactions.remove(viettelTransactionId);
                    byte[] signedFile = null;
                    if (pending.preparedOoxml != null && ooxmlSigningService != null) {
                        try {
                            signedFile = ooxmlSigningService.completeExternalSign(pending.preparedOoxml, realSignature);
                        } catch (Exception ex) {
                            log.error("[Viettel MySign] Lỗi nhúng chữ ký thật vào file OOXML: {}", ex.getMessage(), ex);
                            return new ViettelSignStatusResult("FAILED", "EMBED_ERROR",
                                    "Đã nhận chữ ký từ Viettel nhưng không thể nhúng chữ ký vào file: " + ex.getMessage(),
                                    null, pending.credential, response.body());
                        }
                    }
                    return new ViettelSignStatusResult("APPROVED", "1",
                            "Ký số thành công qua Viettel MySign và đã nhúng chữ ký số thật vào file!",
                            realSignature, pending.credential, signedFile, response.body());
                }
                return new ViettelSignStatusResult("WAITING", "6000",
                        "Viettel MySign đang hoàn tất sinh chữ ký số...", null, pending.credential, response.body());
            }

            if ("4000".equals(code)) {
                return new ViettelSignStatusResult("WAITING", "4000",
                        "Đang chờ người dùng xác nhận trên ứng dụng Viettel MySign...", null, pending.credential, response.body());
            }
            if ("6000".equals(code) || "4003".equals(code) || "4007".equals(code)) {
                return new ViettelSignStatusResult("WAITING", code,
                        "Yêu cầu đã được xác nhận trên Viettel MySign, hệ thống Viettel đang ký số...", null, pending.credential, response.body());
            }
            if ("4001".equals(code)) {
                pendingTransactions.remove(viettelTransactionId);
                if (pending.preparedOoxml != null && ooxmlSigningService != null) {
                    ooxmlSigningService.abortPreparedSign(pending.preparedOoxml);
                }
                return new ViettelSignStatusResult("EXPIRED", "4001",
                        "Yêu cầu ký số Viettel MySign đã hết thời gian chờ (Timeout).", null, pending.credential, response.body());
            }
            if ("4002".equals(code)) {
                pendingTransactions.remove(viettelTransactionId);
                if (pending.preparedOoxml != null && ooxmlSigningService != null) {
                    ooxmlSigningService.abortPreparedSign(pending.preparedOoxml);
                }
                return new ViettelSignStatusResult("REJECTED", "4002",
                        "Người dùng đã từ chối yêu cầu ký số trên ứng dụng Viettel MySign.", null, pending.credential, response.body());
            }

            pendingTransactions.remove(viettelTransactionId);
            if (pending.preparedOoxml != null && ooxmlSigningService != null) {
                ooxmlSigningService.abortPreparedSign(pending.preparedOoxml);
            }
            String failMsg = switch (code) {
                case "4004" -> "Viettel MySign báo ký số thất bại (Mã 4004).";
                case "4005" -> "Tài khoản Viettel MySign không đủ số dư/lượt ký (Mã 4005).";
                case "4006" -> "Chứng thư số Viettel MySign chưa nghiệm thu (Mã 4006).";
                case "4008" -> "Thuê bao Viettel MySign không hợp lệ (Mã 4008).";
                case "13003" -> "Chứng thư số Viettel MySign đã hết hạn (Mã 13003).";
                case "13004" -> "Chứng thư số Viettel MySign đã hết hạn hoặc bị thu hồi (Mã 13004).";
                case "50000" -> "Cổng Viettel MySign gặp lỗi khi lấy thông tin giao dịch (Mã 50000).";
                default -> "Cổng Viettel MySign trả về trạng thái lỗi (Mã " + code + ").";
            };
            return new ViettelSignStatusResult("REJECTED", code, failMsg, null, pending.credential, response.body());

        } catch (Exception e) {
            log.error("[Viettel MySign] Lỗi tra cứu trạng thái giao dịch {}: {}", viettelTransactionId, e.getMessage());
            return new ViettelSignStatusResult("WAITING", "NETWORK_RETRY",
                    "Đang kết nối lại Cổng Viettel MySign để kiểm tra trạng thái...", null, pending.credential, null);
        }
    }

    /**
     * Lấy thông tin chứng thư số Viettel MySign (dùng cho chức năng Liên kết tài khoản CA).
     * Gọi thật: Login -> CertificateInfo (không yêu cầu mật khẩu người dùng vì Viettel MySign xác thực theo client_id/client_secret/profile_id/user_id).
     */
    public CaSignResult getCertificateOnly(String username, String userFullName, String workUnit) {
        return getCertificateOnly(username, null, userFullName, workUnit);
    }

    public CaSignResult getCertificateOnly(String username, String password, String userFullName, String workUnit) {
        if (username == null || username.isBlank()) {
            return CaSignResult.error("Tên tài khoản / User ID Viettel MySign không được để trống.");
        }

        try {
            log.info("[Viettel MySign] Liên kết chứng thư số cho user_id={}", username.trim());
            String accessToken = login(username.trim());
            ViettelCredentialDetail certDetail = getCertificateInfo(accessToken, username.trim(), null);

            CaSignResult res = CaSignResult.success(
                    certDetail.getSubjectDN(),
                    certDetail.getSerialNumber() != null && !certDetail.getSerialNumber().isBlank()
                            ? certDetail.getSerialNumber() : certDetail.getCredentialId(),
                    certDetail.getIssuerDN(),
                    certDetail.getValidFrom(),
                    certDetail.getValidTo(),
                    null,
                    "VIETTEL-CERT-LINKED-" + System.currentTimeMillis()
            );
            res.setRawResponse(certDetail.getRawResponse());
            return res;
        } catch (IllegalArgumentException | IllegalStateException e) {
            return CaSignResult.error(e.getMessage());
        } catch (Exception e) {
            log.error("[Viettel MySign] Lỗi kết nối Cổng Viettel: {}", e.getMessage(), e);
            return CaSignResult.error("Lỗi kết nối thời gian thực tới Cổng Viettel MySign: " + e.getMessage());
        }
    }

    /**
     * Ký số đồng bộ (async = 0): Login -> CertificateInfo -> SignHash (async = 0).
     * Trả về chữ ký số RSA Base64 thật từ Viettel HSM.
     */
    public CaSignResult authenticateAndSign(String username, String password, String hashSha256,
                                            String userFullName, String workUnit) {
        return signDocumentSync(username, hashSha256, "DOC-" + System.currentTimeMillis(),
                "Phieu danh gia chat luong NQ52", null);
    }

    public CaSignResult signDocumentSync(String username, String hashSha256, String docId,
                                         String docName, String preferredCertSerial) {
        if (username == null || username.isBlank()) {
            return CaSignResult.error("Tên tài khoản / User ID Viettel MySign không được để trống.");
        }

        try {
            String accessToken = login(username.trim());
            ViettelCredentialDetail certDetail = getCertificateInfo(accessToken, username.trim(), preferredCertSerial);
            String signatureValue = signHashSync(accessToken, certDetail, hashSha256, docId, docName);

            CaSignResult res = CaSignResult.success(
                    certDetail.getSubjectDN(),
                    certDetail.getSerialNumber() != null && !certDetail.getSerialNumber().isBlank()
                            ? certDetail.getSerialNumber() : certDetail.getCredentialId(),
                    certDetail.getIssuerDN(),
                    certDetail.getValidFrom(),
                    certDetail.getValidTo(),
                    signatureValue,
                    "TSA-VIETTEL-" + System.currentTimeMillis()
            );
            res.setRawResponse(certDetail.getRawResponse());
            return res;
        } catch (IllegalArgumentException | IllegalStateException e) {
            return CaSignResult.error(e.getMessage());
        } catch (Exception e) {
            log.error("[Viettel MySign] Lỗi ký số đồng bộ: {}", e.getMessage(), e);
            return CaSignResult.error("Lỗi kết nối thời gian thực tới Cổng Viettel MySign: " + e.getMessage());
        }
    }

    /**
     * Khởi tạo giao dịch ký số bất đồng bộ (async = 2) theo chuẩn Viettel MySign v1.8:
     * 1. Login -> access_token
     * 2. CertificateInfo -> credential_id & thông tin CTS X.509 thật
     * 3. SignHash (async = 2) -> trả về viettelTransactionId để Web App polling qua /vtss/service/requests/status
     */
    public VnptSmartCaClient.ProviderSignResult initiateSign(String transactionId, String hashSha256,
                                                             String userIdentifier, String userName) {
        return initiateSign(transactionId, hashSha256, userIdentifier, userName, null, null, null);
    }

    public VnptSmartCaClient.ProviderSignResult initiateSign(String transactionId, String hashSha256,
                                                             String userIdentifier, String userName,
                                                             String certSerial, String caPassword) {
        return initiateSign(transactionId, hashSha256, userIdentifier, userName, certSerial, transactionId,
                "Tai lieu danh gia Nghi quyet 52");
    }

    public VnptSmartCaClient.ProviderSignResult initiateSign(String transactionId, String hashSha256,
                                                             String userIdentifier, String userName,
                                                             String certSerial, String docId, String docName) {
        return initiateSignWithOoxmlFile(transactionId, hashSha256, null, null,
                userIdentifier, userName, certSerial, docId, docName);
    }

    /**
     * Khởi tạo ký số bất đồng bộ (async = 2) kèm file .docx/.xlsx thực tế:
     * 1. Login -> access_token
     * 2. CertificateInfo -> lấy chuỗi chứng thư số X.509 thật từ Viettel
     * 3. Nếu có fileBytes (.docx/.xlsx): chạy OOXML PreSign để tính đúng mã băm SHA-256 của SignedInfo
     * 4. Gửi chính mã băm đó sang Viettel SignHash (async = 2) -> khi người dùng xác nhận trên App MySign,
     *    checkSigningStatus sẽ tự nhúng chữ ký RSA thật vào file .docx/.xlsx!
     */
    public VnptSmartCaClient.ProviderSignResult initiateSignWithOoxmlFile(String transactionId,
                                                                          String fallbackHashSha256,
                                                                          byte[] ooxmlFileBytes,
                                                                          String fileExtension,
                                                                          String userIdentifier,
                                                                          String userName,
                                                                          String certSerial,
                                                                          String docId,
                                                                          String docName) {
        Nq52OoxmlSigningService.PreparedOoxmlSign prepared = null;
        try {
            cleanupExpiredPendingTx();
            log.info("[Viettel MySign] Khởi tạo ký số bất đồng bộ (async=2) cho user_id={} (docId={}, docName={}, hasFile={})",
                    userIdentifier, docId, docName, ooxmlFileBytes != null && ooxmlFileBytes.length > 0);

            String accessToken = login(userIdentifier.trim());
            ViettelCredentialDetail certDetail = getCertificateInfo(accessToken, userIdentifier.trim(), certSerial);

            String hashToSign = fallbackHashSha256;
            if (ooxmlFileBytes != null && ooxmlFileBytes.length > 0 && ooxmlSigningService != null) {
                List<X509Certificate> certChain = ooxmlSigningService.parseCertificateChain(certDetail.getCertificates());
                if (!certChain.isEmpty()) {
                    prepared = ooxmlSigningService.prepareExternalSign(
                            ooxmlFileBytes,
                            fileExtension,
                            certChain,
                            "Ký số điện tử bởi " + userName + " qua Viettel MySign",
                            new Date()
                    );
                    hashToSign = prepared.getDigestBase64();
                } else {
                    log.warn("[Viettel MySign] CertificateInfo không trả về mảng X.509 cert/certificates; fallback ký hash nội dung.");
                }
            }

            String viettelTxId = signHashAsync(accessToken, certDetail, hashToSign,
                    docId != null ? docId : transactionId,
                    docName != null ? docName : "Tai lieu danh gia NQ52");

            pendingTransactions.put(viettelTxId, new PendingViettelTx(accessToken, certDetail, prepared));

            return new VnptSmartCaClient.ProviderSignResult(
                    true,
                    viettelTxId,
                    "WAITING",
                    "Đã gửi yêu cầu ký số tài liệu tới ứng dụng Viettel MySign của " + userName
                            + ". Vui lòng mở ứng dụng Viettel MySign trên điện thoại để xác thực sinh trắc học (FaceID/Vân tay).",
                    certDetail.getRawResponse(),
                    200
            );
        } catch (IllegalArgumentException | IllegalStateException e) {
            if (prepared != null && ooxmlSigningService != null) {
                ooxmlSigningService.abortPreparedSign(prepared);
            }
            log.warn("[Viettel MySign] Khởi tạo ký số bị từ chối: {}", e.getMessage());
            return new VnptSmartCaClient.ProviderSignResult(false, null, "FAILED", e.getMessage(), null, 400);
        } catch (Exception e) {
            if (prepared != null && ooxmlSigningService != null) {
                ooxmlSigningService.abortPreparedSign(prepared);
            }
            log.error("[Viettel MySign] Lỗi khởi tạo ký số: {}", e.getMessage(), e);
            return new VnptSmartCaClient.ProviderSignResult(false, null, "FAILED",
                    "Lỗi kết nối thời gian thực tới Cổng Viettel MySign: " + e.getMessage(), null, 500);
        }
    }

    /**
     * Tương thích chữ ký method cũ (gọi thật /vtss/service/requests/status)
     */
    public VnptSmartCaClient.ProviderStatusResult checkStatus(String providerTxId) {
        ViettelSignStatusResult r = checkSigningStatus(providerTxId);
        String serial = r.credential != null ? r.credential.getSerialNumber() : null;
        return new VnptSmartCaClient.ProviderStatusResult(r.status, r.signatureValue, serial);
    }

    private void cleanupExpiredPendingTx() {
        Instant cutoff = Instant.now().minusSeconds(600);
        pendingTransactions.entrySet().removeIf(e -> {
            if (e.getValue().createdAt.isBefore(cutoff)) {
                if (e.getValue().preparedOoxml != null && ooxmlSigningService != null) {
                    ooxmlSigningService.abortPreparedSign(e.getValue().preparedOoxml);
                }
                return true;
            }
            return false;
        });
    }

    /**
     * Chuẩn hóa và dịch các mã lỗi theo Phụ lục 1 Mục 4 Tài liệu Viettel MySign v1.8 (trang 49-60)
     */
    private String parseViettelError(int statusCode, String rawBody, String identifier, String clientId) {
        String errorCode = "";
        String errorDesc = "";

        try {
            JsonNode node = objectMapper.readTree(rawBody);
            errorCode = node.path("error").asText(node.path("error_code").asText(""));
            errorDesc = node.path("error_description").asText(node.path("message").asText(""));
        } catch (Exception e) {
            errorDesc = rawBody != null ? rawBody : "";
        }

        String descLower = errorDesc.toLowerCase(Locale.ROOT);

        return switch (errorCode) {
            case "invalid_otp" -> "Cổng Viettel MySign từ chối: Mã OTP không chính xác hoặc đã hết hạn.";
            case "58034" -> "Cổng Viettel MySign từ chối (Mã 58034): Thiếu mã SMS OTP trong yêu cầu.";
            case "58035" -> "Cổng Viettel MySign từ chối (Mã 58035): Thiếu mã Email OTP trong yêu cầu.";
            case "58096" -> "Cổng Viettel MySign từ chối (Mã 58096): Tài khoản chưa cấu hình kênh nhận SMS/Email OTP trên hệ thống Viettel.";
            case "59033" -> "Cổng Viettel MySign từ chối (Mã 59033): User ID hoặc thông tin xác thực không hợp lệ.";
            case "58007", "86011", "58032" -> "Cổng Viettel MySign từ chối (Mã " + errorCode + "): Client ID '" + clientId + "' không tồn tại hoặc không hợp lệ.";
            case "58008" -> "Cổng Viettel MySign từ chối (Mã 58008): Tài khoản Viettel MySign '" + identifier + "' không tồn tại.";
            case "58029", "86019", "86020", "86021" -> "Cổng Viettel MySign từ chối (Mã " + errorCode + "): Profile ID không tồn tại, đang bị khóa hoặc chưa được cấp quyền cho Client ID.";
            case "58031" -> "Cổng Viettel MySign từ chối (Mã 58031): Thiếu tham số Profile ID trong yêu cầu.";
            case "58038" -> "Cổng Viettel MySign từ chối (Mã 58038): Access token không hợp lệ hoặc đã hết hạn.";
            case "58061" -> "Cổng Viettel MySign (Mã 58061): Quá thời gian chờ người dùng xác nhận trên ứng dụng Viettel MySign.";
            case "58062" -> "Cổng Viettel MySign (Mã 58062): Người dùng đã hủy/từ chối yêu cầu ký trên ứng dụng Viettel MySign.";
            case "58063" -> "Cổng Viettel MySign từ chối (Mã 58063): Mã chứng thư số credentialID không hợp lệ.";
            case "58067" -> "Cổng Viettel MySign từ chối (Mã 58067): Mã băm Base64 SHA-256 không đúng định dạng.";
            case "58071" -> "Cổng Viettel MySign từ chối (Mã 58071): Thiếu tham số bắt buộc hoặc tham số không hợp lệ (" + errorDesc + ").";
            case "58079" -> "Cổng Viettel MySign từ chối (Mã 58079): Tài khoản người ký đang bị khóa hoặc không hoạt động.";
            case "58082", "86024" -> "Cổng Viettel MySign từ chối (Mã " + errorCode + "): Client Secret không hợp lệ hoặc bị thiếu.";
            case "86017", "86018" -> "Cổng Viettel MySign từ chối (Mã " + errorCode + "): Client ID đang bị khóa hoặc chưa được cấp quyền sử dụng dịch vụ.";
            default -> {
                if (descLower.contains("client secret is invalid")) {
                    yield "Cổng Viettel MySign từ chối: Client Secret không chính xác.";
                }
                if (descLower.contains("user id does not exist")) {
                    yield "Cổng Viettel MySign từ chối: Tài khoản '" + identifier + "' không tồn tại trên hệ thống Viettel MySign.";
                }
                yield "Cổng Viettel MySign phản hồi lỗi (HTTP " + statusCode
                        + (!errorCode.isBlank() ? " / Mã " + errorCode : "") + "): "
                        + (!errorDesc.isBlank() ? errorDesc : "Vui lòng kiểm tra lại cấu hình VIETTEL_CA_URL, VIETTEL_PROFILE_ID, VIETTEL_CLIENT_ID, VIETTEL_CLIENT_SECRET và tài khoản MySign.");
            }
        };
    }
}
