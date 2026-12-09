package com.dineaura;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "DINEAURA_TEST_MONGOD", matches = ".+")
@ExtendWith(OutputCaptureExtension.class)
class MongoRecoveryTest {
    private static final String CREDENTIALS =
            """
            {"email":"recovery@example.test","password":"integration-test-password1"}
            """;

    @TempDir(cleanup = CleanupMode.NEVER)
    Path mongoData;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final ObjectMapper json = new ObjectMapper();
    private Process mongo;
    private URI baseUri;

    @Test
    void readsAndAuthenticatesAfterMongoRestartsInTheSameApplication(CapturedOutput logs) throws Exception {
        int mongoPort = freePort();
        startMongo(mongoPort);
        try (var application = startBackend(mongoPort)) {
            waitForMongo();
            var signup = request("POST", "/auth/signup", CREDENTIALS, null);
            assertThat(body(signup, 201).at("/data/email").asText()).isEqualTo("recovery@example.test");
            // WF1: dang ky xong phai xac thuc email bang OTP; test danh dau da xac thuc thay cho buoc nhap OTP.
            application.getBean(org.springframework.data.mongodb.core.MongoTemplate.class).updateFirst(
                    org.springframework.data.mongodb.core.query.Query.query(
                            org.springframework.data.mongodb.core.query.Criteria.where("email").is("recovery@example.test")),
                    org.springframework.data.mongodb.core.query.Update.update("isVerified", true),
                    com.dineaura.user.User.class);
            assertThat(body(request("POST", "/auth/signup", CREDENTIALS, null), 409).path("errorCode").asText())
                    .isEqualTo("EMAIL_EXISTS");
            assertThat(request("GET", "/api/users/me", null, null).statusCode()).isEqualTo(401);
            var login = body(request("POST", "/auth/login", CREDENTIALS, null), 200);
            String token = login.path("accessToken").asText();
            String refresh = login.path("refreshToken").asText();
            assertThat(token).isNotBlank();
            assertThat(refresh).isNotBlank();
            assertThat(body(request("POST", "/auth/refresh", "{\"refreshToken\":\"" + refresh + "\"}", null), 200)
                    .path("accessToken").asText()).isNotBlank();
            var update = request("PUT", "/api/users/me", "{\"name\":\"Recovery test\"}", token);
            String userId = body(update, 200).at("/data/id").asText();
            assertThat(userId).isNotBlank();
            assertThat(body(request("GET", "/api/users/me", null, token), 200).at("/data/id").asText())
                    .isEqualTo(userId);
            verifyOpenApi();

            stopMongo();
            assertThat(body(request("GET", "/actuator/health", null, token), 503)
                    .at("/components/mongo/status").asText()).isEqualTo("DOWN");
            assertThat(request("GET", "/actuator/health/readiness", null, null).statusCode()).isEqualTo(503);
            assertThat(request("GET", "/actuator/health/liveness", null, null).statusCode()).isEqualTo(200);
            assertThat(request("GET", "/", null, null).statusCode()).isEqualTo(200);
            assertUnavailable(request("POST", "/auth/login", CREDENTIALS, null));
            assertUnavailable(request("GET", "/api/users/me", null, token));

            startMongo(mongoPort);
            waitForMongo();
            assertThat(application.isActive()).isTrue();
            var recovered = body(request("GET", "/api/users/me", null, token), 200);
            assertThat(recovered.at("/data/id").asText()).isEqualTo(userId);
            assertThat(recovered.at("/data/name").asText()).isEqualTo("Recovery test");
            assertThat(request("POST", "/auth/login", CREDENTIALS, null).statusCode()).isEqualTo(200);
            assertThat(logs.getAll()).contains("MongoDB server unavailable", "MongoDB connectivity restored")
                    .doesNotContain("integration-test-password", token, refresh, "Using generated security password",
                            "MongoDB health check failed");
        }
    }

    @Test
    void startsBeforeMongoAndCanSignupWhenItBecomesReady() throws Exception {
        int mongoPort = freePort();
        try (var application = startBackend(mongoPort)) {
            assertThat(application.isActive()).isTrue();
            assertThat(request("GET", "/", null, null).statusCode()).isEqualTo(200);
            assertUnavailable(request("POST", "/auth/signup", CREDENTIALS, null));
            startMongo(mongoPort);
            waitForMongo();
            assertThat(request("POST", "/auth/signup", CREDENTIALS, null).statusCode()).isEqualTo(201);
        }
    }

    private ServletWebServerApplicationContext startBackend(int mongoPort) {
        var context = (ServletWebServerApplicationContext) new SpringApplicationBuilder(DineauraApplication.class)
                .run("--server.port=0", "--server.address=127.0.0.1", "--debug=false",
                        "--spring.data.mongodb.uri=mongodb://127.0.0.1:" + mongoPort + "/dineaura");
        baseUri = URI.create("http://127.0.0.1:" + context.getWebServer().getPort());
        return context;
    }

    private void verifyOpenApi() throws Exception {
        assertThat(request("GET", "/swagger-ui/index.html", null, null).body()).contains("Swagger UI");
        assertThat(request("GET", "/api-docs/swagger-config", null, null).statusCode()).isEqualTo(200);
        var docs = body(request("GET", "/api-docs", null, null), 200);
        assertThat(docs.at("/components/securitySchemes/bearerAuth/scheme").asText()).isEqualTo("bearer");
        assertThat(docs.at("/paths/~1auth~1signup/post/responses/201").isObject()).isTrue();
        assertThat(docs.at("/paths/~1auth~1login/post/requestBody").isObject()).isTrue();
        assertThat(docs.at("/paths/~1auth~1logout/post/responses/204").isObject()).isTrue();
        assertThat(docs.at("/paths/~1api~1users~1me/get/security/0/bearerAuth").isArray()).isTrue();
        assertThat(docs.at("/paths/~1api~1users~1me/put/responses/503").isObject()).isTrue();
        assertThat(request("GET", "/actuator/env", null, null).statusCode()).isEqualTo(401);
    }

    private void assertUnavailable(HttpResponse<String> response) throws IOException {
        var error = body(response, 503);
        assertThat(error.path("errorCode").asText()).isEqualTo("DATABASE_UNAVAILABLE");
        assertThat(error.path("data").isNull()).isTrue();
        assertThat(error.path("trace").isMissingNode()).isTrue();
    }

    private HttpResponse<String> request(String method, String path, String body, String token)
            throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(baseUri.resolve(path)).timeout(Duration.ofSeconds(12));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        return client.send(request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode body(HttpResponse<String> response, int status) throws IOException {
        assertThat(response.statusCode()).as("HTTP status for %s", response.uri()).isEqualTo(status);
        return json.readTree(response.body());
    }

    private void waitForMongo() throws Exception {
        Instant deadline = Instant.now().plusSeconds(30);
        do {
            assertThat(mongo.isAlive()).as("mongod process (see %s)", mongoData.resolve("mongod.log")).isTrue();
            var health = request("GET", "/actuator/health", null, null);
            if (health.statusCode() == 200
                    && json.readTree(health.body()).at("/components/mongo/status").asText().equals("UP")) {
                return;
            }
            Thread.sleep(200);
        } while (Instant.now().isBefore(deadline));
        throw new AssertionError("MongoDB did not become healthy");
    }

    private void startMongo(int port) throws IOException {
        mongo = new ProcessBuilder(System.getenv("DINEAURA_TEST_MONGOD"), "--dbpath", mongoData.toString(),
                "--bind_ip", "127.0.0.1", "--port", Integer.toString(port))
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(mongoData.resolve("mongod.log").toFile()))
                .start();
    }

    @AfterEach
    void stopMongo() throws InterruptedException {
        if (mongo != null && mongo.isAlive()) {
            mongo.destroyForcibly();
            assertThat(mongo.waitFor(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    private static int freePort() throws IOException {
        try (var socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }
}
