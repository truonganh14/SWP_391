package com.dineaura.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * Gui email qua Gmail API bang OAuth2 refresh token (3 bien trong .env: GOOGLE_CLIENT_ID, GOOGLE_CLIENT_SECRET,
 * GOOGLE_REFRESH_TOKEN - cung bo bien cua backend Express cu). Khong can mat khau ung dung / SMTP.
 *
 * <p>Moi lan gui: doi refresh token lay access token (luu lai den khi gan het han), roi POST thu da ma hoa base64url
 * toi {@code users/me/messages/send}. Thu luon di tu chinh tai khoan Gmail da cap quyen (Gmail tu dien / ghi de o
 * "From"). Khong bao gio ghi secret hay token ra log.
 */
@Component
public class GmailApiSender {
    static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    static final String SEND_URL = "https://gmail.googleapis.com/gmail/v1/users/me/messages/send";

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);
    /** Lam moi access token som mot chut de khong gui bang token sap het han. */
    private static final Duration EXPIRY_MARGIN = Duration.ofSeconds(60);
    /** Cac scope cho phep gui thu. */
    private static final List<String> SEND_SCOPES = List.of(
            "https://www.googleapis.com/auth/gmail.send",
            "https://www.googleapis.com/auth/gmail.compose",
            "https://www.googleapis.com/auth/gmail.modify",
            "https://mail.google.com/");
    private static final Session MIME_SESSION = Session.getInstance(new Properties());

    private final String clientId;
    private final String clientSecret;
    private final String refreshToken;
    private final String tokenUrl;
    private final String sendUrl;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();
    private final ObjectMapper json = new ObjectMapper();

    // Chi doc / ghi trong accessToken() (synchronized).
    private String accessToken;
    private Instant accessTokenExpiresAt = Instant.EPOCH;
    private String grantedScope = "";

    public GmailApiSender(@Value("${app.mail.google.client-id:}") String clientId,
                          @Value("${app.mail.google.client-secret:}") String clientSecret,
                          @Value("${app.mail.google.refresh-token:}") String refreshToken,
                          @Value("${app.mail.google.token-url:" + TOKEN_URL + "}") String tokenUrl,
                          @Value("${app.mail.google.send-url:" + SEND_URL + "}") String sendUrl) {
        this.clientId = clean(clientId);
        this.clientSecret = clean(clientSecret);
        this.refreshToken = clean(refreshToken);
        this.tokenUrl = clean(tokenUrl).isEmpty() ? TOKEN_URL : clean(tokenUrl);
        this.sendUrl = clean(sendUrl).isEmpty() ? SEND_URL : clean(sendUrl);
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }

    /** Du ca 3 bien GOOGLE_* thi dung Gmail API de gui email. */
    public boolean isConfigured() {
        return missing().isEmpty();
    }

    /** Moi dien mot hoac hai bien: nhieu kha nang la quen dien not, can canh bao. */
    public boolean isPartiallyConfigured() {
        int missing = missing().size();
        return missing > 0 && missing < 3;
    }

    /** Ten cac bien .env con thieu. */
    public List<String> missing() {
        List<String> missing = new ArrayList<>();
        if (clientId.isEmpty()) missing.add("GOOGLE_CLIENT_ID");
        if (clientSecret.isEmpty()) missing.add("GOOGLE_CLIENT_SECRET");
        if (refreshToken.isEmpty()) missing.add("GOOGLE_REFRESH_TOKEN");
        return missing;
    }

    /**
     * Gui mot email van ban. {@code from} de trong thi de Gmail tu dien dia chi tai khoan da cap quyen.
     *
     * @throws GmailApiException neu Google tu choi hoac khong ket noi duoc (kem goi y cach sua)
     */
    public void send(String from, String to, String subject, String body) {
        String payload;
        try {
            payload = json.writeValueAsString(Map.of("raw", encodeRaw(from, to, subject, body)));
        } catch (IOException e) {
            throw new GmailApiException("Khong dung duoc noi dung email: " + e.getMessage(), "Kiem tra noi dung email.");
        }
        HttpResponse<String> response = post(sendUrl, "application/json", payload, accessToken(false));
        if (response.statusCode() == 401) {
            // Access token bi thu hoi giua chung: lay token moi va thu lai dung mot lan.
            response = post(sendUrl, "application/json", payload, accessToken(true));
        }
        if (response.statusCode() / 100 != 2) {
            int status = response.statusCode();
            throw new GmailApiException("Gmail API tra ve " + status + ": " + errorText(response.body()),
                    sendHint(status));
        }
    }

    /**
     * Kiem tra cau hinh ma khong gui thu: doi refresh token lay access token va xem token co quyen gui thu khong.
     *
     * @throws GmailApiException neu sai Client ID / Secret / refresh token hoac thieu quyen
     */
    public void verify() {
        accessToken(true);
        if (!grantedScope.isBlank() && SEND_SCOPES.stream().noneMatch(grantedScope::contains)) {
            throw new GmailApiException("Refresh token khong co quyen gui thu (scope duoc cap: " + grantedScope + ")",
                    "Lay lai refresh token o OAuth Playground va nhap dung scope "
                            + "https://www.googleapis.com/auth/gmail.send.");
        }
    }

    private synchronized String accessToken(boolean forceRefresh) {
        if (!forceRefresh && accessToken != null
                && Instant.now().isBefore(accessTokenExpiresAt.minus(EXPIRY_MARGIN))) {
            return accessToken;
        }
        String form = "client_id=" + enc(clientId) + "&client_secret=" + enc(clientSecret)
                + "&refresh_token=" + enc(refreshToken) + "&grant_type=refresh_token";
        HttpResponse<String> response = post(tokenUrl, "application/x-www-form-urlencoded", form, null);
        if (response.statusCode() != 200) {
            accessToken = null;
            throw new GmailApiException("Google tu choi refresh token (" + response.statusCode() + "): "
                    + errorText(response.body()), tokenHint(errorCode(response.body())));
        }
        JsonNode body = parse(response.body());
        String token = body.path("access_token").asText("");
        if (token.isBlank()) {
            throw new GmailApiException("Google khong tra access token", tokenHint(""));
        }
        accessToken = token;
        accessTokenExpiresAt = Instant.now().plusSeconds(body.path("expires_in").asLong(3600));
        grantedScope = body.path("scope").asText("");
        return token;
    }

    private HttpResponse<String> post(String url, String contentType, String body, String bearer) {
        try {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(REQUEST_TIMEOUT)
                    .header("Content-Type", contentType)
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
            if (bearer != null) request.header("Authorization", "Bearer " + bearer);
            return http.send(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new GmailApiException("Khong ket noi duoc toi Google: " + e,
                    "Kiem tra ket noi mang / tuong lua / VPN toi oauth2.googleapis.com va gmail.googleapis.com.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GmailApiException("Bi ngat khi dang goi Google", "Thu lai.");
        }
    }

    /** Thu RFC 822 dang base64url khong dem, dung theo yeu cau cua truong {@code raw}. */
    static String encodeRaw(String from, String to, String subject, String body) {
        try {
            MimeMessage message = new MimeMessage(MIME_SESSION);
            if (from != null && !from.isBlank()) message.setFrom(new InternetAddress(from.trim()));
            message.setRecipient(Message.RecipientType.TO, new InternetAddress(to.trim()));
            message.setSubject(subject, "UTF-8");
            message.setText(body, "UTF-8");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            message.writeTo(out);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
        } catch (MessagingException | IOException e) {
            throw new GmailApiException("Khong dung duoc thu gui toi " + to + ": " + e.getMessage(),
                    "Kiem tra dia chi nguoi nhan va dia chi gui.");
        }
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private JsonNode parse(String body) {
        try {
            return json.readTree(body == null ? "" : body);
        } catch (IOException e) {
            return json.createObjectNode();
        }
    }

    /** Ma loi OAuth ({@code invalid_grant}...) hoac chuoi rong neu khong co. */
    private String errorCode(String body) {
        JsonNode error = parse(body).path("error");
        return error.isTextual() ? error.asText() : "";
    }

    private String errorText(String body) {
        JsonNode root = parse(body);
        JsonNode error = root.path("error");
        String text;
        if (error.isTextual()) {            // OAuth: {"error":"invalid_grant","error_description":"..."}
            String description = root.path("error_description").asText("");
            text = description.isBlank() ? error.asText() : error.asText() + " - " + description;
        } else {                            // Gmail API: {"error":{"code":403,"message":"...","status":"..."}}
            text = error.path("message").asText("");
        }
        if (text.isBlank()) {
            String raw = body == null ? "" : body.strip();
            text = raw.length() > 200 ? raw.substring(0, 200) + "..." : raw;
        }
        return text.isBlank() ? "(khong co noi dung)" : text;
    }

    static String tokenHint(String code) {
        return switch (code == null ? "" : code) {
            case "invalid_grant" -> "GOOGLE_REFRESH_TOKEN het han, bi thu hoi hoac sai. Neu man hinh dong y OAuth dang o "
                    + "che do Testing thi token chi song 7 ngay: vao Google Auth Platform > Audience > Publish app, "
                    + "roi lay lai refresh token o OAuth Playground.";
            case "invalid_client", "unauthorized_client" -> "GOOGLE_CLIENT_ID / GOOGLE_CLIENT_SECRET sai, hoac refresh "
                    + "token duoc cap boi mot client khac. Dung dung cap Client ID / Secret da nhap trong OAuth "
                    + "Playground.";
            default -> "Kiem tra lai 3 bien GOOGLE_CLIENT_ID, GOOGLE_CLIENT_SECRET, GOOGLE_REFRESH_TOKEN trong .env "
                    + "(khong co dau cach hay dau ngoac kep thua).";
        };
    }

    static String sendHint(int status) {
        return switch (status) {
            case 401 -> "Google tu choi access token. Kiem tra lai GOOGLE_REFRESH_TOKEN.";
            case 403 -> "Chua bat Gmail API cho project Google Cloud, hoac refresh token khong co quyen gmail.send: "
                    + "bat Gmail API (APIs & Services > Library) va lay lai refresh token voi scope "
                    + "https://www.googleapis.com/auth/gmail.send.";
            case 429 -> "Vuot han muc gui cua Gmail, thu lai sau.";
            default -> "Xem chi tiet loi o tren.";
        };
    }

    /** Loi khi goi Google, kem goi y cach sua de hien trong log. */
    public static class GmailApiException extends RuntimeException {
        private final String hint;

        public GmailApiException(String message, String hint) {
            super(message);
            this.hint = hint;
        }

        public String hint() {
            return hint;
        }
    }
}
