package com.dineaura.restaurant;

import com.dineaura.common.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Service
class BankAccountLookup {
    private static final URI TOKEN_URL = URI.create("https://openapi.casso.vn/oauth/token");
    private static final URI LOOKUP_URL = URI.create("https://openapi.casso.vn/paykit/v1/lookup");
    private static final Duration TIME_BUDGET = Duration.ofSeconds(5);

    private final HttpClient http;
    private final ObjectMapper json;
    private final String appId;
    private final String appSecret;
    private volatile AccessToken cachedToken;

    @Autowired
    BankAccountLookup(ObjectMapper json, @Value("${CASSO_LOOKUP_APP_ID:}") String appId,
                      @Value("${CASSO_LOOKUP_APP_SECRET:}") String appSecret) {
        this(HttpClient.newBuilder().connectTimeout(TIME_BUDGET).build(), json, appId, appSecret);
    }

    BankAccountLookup(HttpClient http, ObjectMapper json, String appId, String appSecret) {
        this.http = http;
        this.json = json;
        this.appId = appId;
        this.appSecret = appSecret;
    }

    // Tra cứu tên chủ tài khoản ngân hàng qua Casso từ mã BIN và số tài khoản
    String lookup(String bankPin, String accountNumber) {
        if (appId.isBlank() || appSecret.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "BANK_LOOKUP_NOT_CONFIGURED",
                    "Chưa cấu hình tra cứu Casso. Bạn có thể nhập tên chủ tài khoản.");
        }
        long deadline = System.nanoTime() + TIME_BUDGET.toNanos();
        try {
            AccessToken token = accessToken(deadline);
            var request = post(LOOKUP_URL, Map.of("bin", Integer.parseInt(bankPin), "accountNumber", accountNumber))
                    .header("Authorization", "Bearer " + token.value()).build();
            var response = send(request, deadline);
            if (response.statusCode() == 401 && cachedToken == token) cachedToken = null;
            return readAccountName(response);
        } catch (TimeoutException exception) {
            throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, "BANK_LOOKUP_TIMEOUT",
                    "Tra cứu quá thời gian chờ. Bạn có thể nhập tên chủ tài khoản.");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (IOException | ExecutionException exception) {
            throw unavailable();
        }
    }

    // Lấy hoặc dùng lại access token Casso còn hạn để gọi API tra cứu
    private AccessToken accessToken(long deadline) throws IOException, ExecutionException, InterruptedException, TimeoutException {
        var token = cachedToken;
        if (token != null && token.refreshAt().isAfter(Instant.now())) return token;

        var request = post(TOKEN_URL, Map.of("app_id", appId, "app_secret", appSecret)).build();
        var response = send(request, deadline);
        if (response.statusCode() != 200) throw unavailable();
        JsonNode payload = json.readTree(response.body());
        if (payload == null) throw unavailable();
        String value = payload.path("access_token").asText();
        if (value.isBlank()) throw unavailable();
        long ttl = payload.path("expires_in").asLong(900);
        token = new AccessToken(value, Instant.now().plusSeconds(Math.max(0, Math.min(ttl, 900) - 30)));
        cachedToken = token;
        return token;
    }

    // Đọc và kiểm tra tên chủ tài khoản từ phản hồi HTTP của Casso
    private String readAccountName(HttpResponse<String> response) throws IOException {
        if (response.statusCode() != 200) throw unavailable();
        var payload = json.readTree(response.body());
        if (payload == null) throw unavailable();
        String code = payload.path("code").asText();
        if ("42".equals(code)) {
            throw ApiException.notFound("BANK_ACCOUNT_NOT_FOUND", "Không tìm thấy tài khoản. Hãy kiểm tra lại số tài khoản.");
        }
        var name = payload.path("data").path("accountName");
        if (!"00".equals(code) || !name.isTextual() || name.asText().isBlank() || name.asText().length() > 120) {
            throw unavailable();
        }
        return name.asText().strip();
    }

    // Tạo HTTP POST request kèm nội dung JSON tới dịch vụ Casso
    private HttpRequest.Builder post(URI uri, Map<String, ?> body) throws IOException {
        return HttpRequest.newBuilder(uri).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
    }

    // Gửi HTTP request bất đồng bộ với giới hạn thời gian chờ còn lại
    private HttpResponse<String> send(HttpRequest request, long deadline)
            throws InterruptedException, ExecutionException, TimeoutException {
        long remaining = deadline - System.nanoTime();
        if (remaining <= 0) throw new TimeoutException();
        var response = http.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        try {
            return response.get(remaining, TimeUnit.NANOSECONDS);
        } catch (TimeoutException | InterruptedException exception) {
            response.cancel(true);
            throw exception;
        }
    }

    // Tạo ngoại lệ thông báo dịch vụ tra cứu tên tài khoản tạm thời không khả dụng
    private static ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "BANK_LOOKUP_UNAVAILABLE",
                "Chưa tra cứu được tên. Bạn có thể nhập tên chủ tài khoản.");
    }

    private record AccessToken(String value, Instant refreshAt) {}
}
