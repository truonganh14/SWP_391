package com.dineaura.service;

import com.dineaura.exception.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Noi chuyen voi Google cho tinh nang "Tiep tuc voi Google" (OAuth2 Authorization Code): doi {@code code} lay access
 * token bang Client ID + Client Secret (GOOGLE_CLIENT_ID / GOOGLE_CLIENT_SECRET), roi hoi Google thong tin nguoi dung
 * (email da xac minh, ten, anh). Secret nam o backend, khong bao gio xuong frontend. Khong ghi secret, code hay token
 * ra log.
 */
@Slf4j
@Component
public class GoogleOAuthClient {
    static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    static final String USERINFO_URL = "https://openidconnect.googleapis.com/v1/userinfo";

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);

    /** Thong tin Google xac nhan ve nguoi dung ({@code subject} = ma on dinh cua tai khoan Google). */
    public record Profile(String subject, String email, boolean emailVerified, String name, String picture) {
    }

    private final String clientId;
    private final String clientSecret;
    private final String tokenUrl;
    private final String userinfoUrl;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();
    private final ObjectMapper json = new ObjectMapper();

    public GoogleOAuthClient(@Value("${app.auth.google.client-id:}") String clientId,
                             @Value("${app.auth.google.client-secret:}") String clientSecret,
                             @Value("${app.auth.google.token-url:" + TOKEN_URL + "}") String tokenUrl,
                             @Value("${app.auth.google.userinfo-url:" + USERINFO_URL + "}") String userinfoUrl) {
        this.clientId = clean(clientId);
        this.clientSecret = clean(clientSecret);
        this.tokenUrl = clean(tokenUrl).isEmpty() ? TOKEN_URL : clean(tokenUrl);
        this.userinfoUrl = clean(userinfoUrl).isEmpty() ? USERINFO_URL : clean(userinfoUrl);
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }

    /** Can ca Client ID lan Client Secret (khong can refresh token: do la cua tinh nang gui mail). */
    public boolean isConfigured() {
        return !clientId.isEmpty() && !clientSecret.isEmpty();
    }

    /** Client ID (cong khai, khong phai bi mat): frontend dung de dung duong dan dang nhap cua Google. */
    public String clientId() {
        return clientId;
    }

    /** Doi {@code code} (chi dung duoc mot lan, gan voi {@code redirectUri}) lay thong tin nguoi dung Google. */
    public Profile profileForCode(String code, String redirectUri) {
        return fetchProfile(exchangeCode(code, redirectUri));
    }

    private String exchangeCode(String code, String redirectUri) {
        String form = "code=" + enc(code) + "&client_id=" + enc(clientId) + "&client_secret=" + enc(clientSecret)
                + "&redirect_uri=" + enc(redirectUri) + "&grant_type=authorization_code";
        HttpResponse<String> response = send(HttpRequest.newBuilder(URI.create(tokenUrl))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8)));
        if (response.statusCode() != 200) {
            throw tokenError(response);
        }
        String accessToken = parse(response.body()).path("access_token").asText("");
        if (accessToken.isBlank()) {
            log.error("Dang nhap Google: Google khong tra access token.");
            throw unavailable();
        }
        return accessToken;
    }

    private Profile fetchProfile(String accessToken) {
        HttpResponse<String> response = send(HttpRequest.newBuilder(URI.create(userinfoUrl))
                .header("Authorization", "Bearer " + accessToken).GET());
        if (response.statusCode() != 200) {
            log.error("Dang nhap Google: khong lay duoc thong tin nguoi dung (HTTP {}): {}", response.statusCode(),
                    errorText(response.body()));
            throw unavailable();
        }
        JsonNode body = parse(response.body());
        return new Profile(body.path("sub").asText(""), body.path("email").asText(""),
                body.path("email_verified").asBoolean(false), body.path("name").asText(""),
                body.path("picture").asText(""));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) {
        try {
            return http.send(request.timeout(REQUEST_TIMEOUT).build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            log.error("Dang nhap Google: khong ket noi duoc toi Google ({}). Kiem tra mang / tuong lua / VPN.", e.toString());
            throw unavailable();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable();
        }
    }

    private ApiException tokenError(HttpResponse<String> response) {
        JsonNode body = parse(response.body());
        String error = body.path("error").isTextual() ? body.path("error").asText() : "";
        String description = errorText(response.body());
        switch (error) {
            case "invalid_grant", "redirect_uri_mismatch", "invalid_request" -> {
                // Code het han / da dung / sai redirect URI. Nguoi dung chi can dang nhap lai; neu lap lai thi
                // thuong la redirect URI chua duoc khai bao trong Google Cloud.
                log.warn("Dang nhap Google: Google tu choi ma dang nhap ({}). Neu lap lai, kiem tra \"Authorized "
                        + "redirect URIs\" cua OAuth client co dung redirect URI cua frontend khong.", description);
                return ApiException.unauthorized("GOOGLE_CODE_INVALID",
                        "Phien dang nhap Google khong hop le hoac da het han. Vui long thu lai.")
                        .with("googleError", error);
            }
            case "invalid_client", "unauthorized_client" -> {
                log.error("Dang nhap Google: Google tu choi Client ID / Client Secret ({}). Kiem tra GOOGLE_CLIENT_ID "
                        + "va GOOGLE_CLIENT_SECRET trong .env (phai la cap cua mot OAuth client kieu Web).", description);
                return new ApiException(HttpStatus.BAD_GATEWAY, "GOOGLE_CONFIG_INVALID",
                        "Cau hinh dang nhap Google tren may chu chua dung. Vui long lien he quan tri vien.")
                        .with("googleError", error);
            }
            default -> {
                log.error("Dang nhap Google: loi khi doi ma (HTTP {}): {}", response.statusCode(), description);
                return unavailable();
            }
        }
    }

    private static ApiException unavailable() {
        return new ApiException(HttpStatus.BAD_GATEWAY, "GOOGLE_UNAVAILABLE",
                "Khong ket noi duoc voi Google luc nay. Vui long thu lai sau.");
    }

    private JsonNode parse(String body) {
        try {
            return json.readTree(body == null ? "" : body);
        } catch (IOException e) {
            return json.createObjectNode();
        }
    }

    private String errorText(String body) {
        JsonNode root = parse(body);
        String error = root.path("error").isTextual() ? root.path("error").asText() : "";
        String description = root.path("error_description").asText("");
        String text = description.isBlank() ? error : error + " - " + description;
        if (text.isBlank()) {
            String raw = body == null ? "" : body.strip();
            text = raw.length() > 200 ? raw.substring(0, 200) + "..." : raw;
        }
        return text.isBlank() ? "(khong co noi dung)" : text;
    }

    private static String enc(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }
}
