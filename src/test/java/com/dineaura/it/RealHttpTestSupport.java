package com.dineaura.it;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.MissingNode;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Goi API qua HTTP THAT (Tomcat mo cong ngau nhien, request gui bang java.net.http) voi header Origin y het trinh duyet
 * chay Next.js. Khac MockMvc o cho phai di qua socket + CorsFilter nhu tren may nguoi dung. Lop con phai khai bao
 * {@code @SpringBootTest(webEnvironment = RANDOM_PORT)} va {@code @AutoConfigureMockMvc} (de dung chung ApiTestSupport).
 */
abstract class RealHttpTestSupport extends ApiTestSupport {
    static final String ORIGIN = "http://localhost:3000";

    @LocalServerPort
    protected int port;

    protected final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(5)).build();

    /** Phan hoi HTTP that: status, JSON (neu co) va header. */
    protected record Http(int status, JsonNode json, HttpResponse<String> raw) {
        public JsonNode data() {
            return json.path("data");
        }

        public String errorCode() {
            return json.path("errorCode").asText("");
        }

        public String message() {
            return json.path("message").asText("");
        }

        public String header(String name) {
            return raw.headers().firstValue(name).orElse(null);
        }

        @Override
        public String toString() {
            return status + " " + (json.isMissingNode() ? raw.body() : json);
        }
    }

    /**
     * Gui request nhu trinh duyet (co Origin). Phan hoi nao cung phai co header CORS: thieu header nay thi trinh duyet
     * bao "Failed to fetch" giong het khi backend khong chay, du backend da tra loi (ke ca 400/401/403/404/409/429).
     */
    protected Http browser(String method, String path, String bearer, String rawBody, Map<String, String> extra)
            throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(20))
                .header("Origin", ORIGIN)
                .header("Content-Type", "application/json");
        if (bearer != null) request.header("Authorization", "Bearer " + bearer);
        if (extra != null) extra.forEach(request::header);
        request.method(method, rawBody == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(rawBody, StandardCharsets.UTF_8));
        HttpResponse<String> response = http.send(request.build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        Http result = new Http(response.statusCode(), parse(response.body()), response);
        assertThat(result.header("Access-Control-Allow-Origin"))
                .as("CORS tren " + method + " " + path + " -> " + result)
                .isEqualTo(ORIGIN);
        return result;
    }

    protected Http postJson(String path, String bearer, Object body) throws Exception {
        return browser("POST", path, bearer, body == null ? null : mapper.writeValueAsString(body), null);
    }

    private JsonNode parse(String body) {
        if (body == null || body.isBlank()) return MissingNode.getInstance();
        try {
            return mapper.readTree(body);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            return MissingNode.getInstance();
        }
    }

    protected static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
