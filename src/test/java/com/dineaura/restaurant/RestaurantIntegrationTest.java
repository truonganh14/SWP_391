package com.dineaura.restaurant;

import com.dineaura.branch.Branch;

import com.dineaura.DineauraApplication;
import com.dineaura.security.JwtService;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Update;

import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@EnabledIfEnvironmentVariable(named = "DINEAURA_TEST_MONGOD", matches = ".+")
class RestaurantIntegrationTest {
    private static final String DATABASE = "dineaura_restaurant_test";
    private static final String TEST_JWT_KEY = "dineaura-restaurant-tests-signing-key";
    private static final String PROFILE = "/api/restaurants/";
    private static final String OWNED = PROFILE + "owned";
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ObjectMapper JSON = new ObjectMapper();

    @TempDir(cleanup = CleanupMode.NEVER)
    static Path data;
    private static Process mongoProcess;
    private static ServletWebServerApplicationContext app;
    private static MongoTemplate mongo;
    private static JwtService jwt;
    private static URI base;

    @BeforeAll
    static void start() throws Exception {
        int port;
        try (var socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        mongoProcess = new ProcessBuilder(System.getenv("DINEAURA_TEST_MONGOD"), "--dbpath", data.toString(),
                "--bind_ip", "127.0.0.1", "--port", Integer.toString(port)).redirectErrorStream(true)
                .redirectOutput(data.resolve("mongod.log").toFile()).start();
        app = (ServletWebServerApplicationContext) new SpringApplicationBuilder(DineauraApplication.class)
                .run("--server.address=127.0.0.1", "--server.port=0",
                        "--app.jwt.secret=" + TEST_JWT_KEY,
                        "--spring.data.mongodb.uri=mongodb://127.0.0.1:" + port + "/" + DATABASE);
        mongo = app.getBean(MongoTemplate.class);
        assertThat(mongo.getDb().getName()).isEqualTo(DATABASE);
        mongo.executeCommand(new Document("ping", 1));
        jwt = app.getBean(JwtService.class);
        base = URI.create("http://127.0.0.1:" + app.getWebServer().getPort());
    }

    @AfterAll
    static void stop() throws Exception {
        try {
            if (app != null) app.close();
        } finally {
            if (mongoProcess != null && mongoProcess.isAlive()) {
                assertThat(mongoProcess.destroyForcibly().waitFor(10, TimeUnit.SECONDS)).isTrue();
            }
        }
    }

    @Test
    void signupLoginAndCreateWithDefaultsAndTrustedOwner() throws Exception {
        String credentials = """
                {"email":"registered-owner@example.com","password":"Dineaura123"}
                """;
        success(send("POST", "/auth/signup", null, credentials), 201);
        var login = send("POST", "/auth/login", null, credentials);
        assertThat(login.statusCode()).isEqualTo(200);
        String token = JSON.readTree(login.body()).path("accessToken").asText();
        var user = success(send("GET", "/api/users/me", token, null), 200);
        String ownerId = user.path("id").asText();
        String otherId = new ObjectId().toHexString();
        var created = success(send("POST", PROFILE, token, """
                {"name":"Bếp Khởi Tạo","ownerId":"%s","_id":"%s","status":"inactive","usedTrial":true,
                 "createdAt":"2000-01-01T00:00:00Z","numberOfBranches":99,"subscriptionId":"%s"}
                """.formatted(otherId, otherId, otherId)), 201);
        String id = created.path("id").asText();
        assertThat(id).isNotEqualTo(otherId);
        assertThat(created.path("_id").asText()).isEqualTo(id);
        assertThat(created.path("ownerId").asText()).isEqualTo(ownerId);
        assertThat(created.path("slug").asText()).isEqualTo("bep-khoi-tao");
        assertThat(created.path("status").asText()).isEqualTo("active");
        assertThat(created.path("settings")).isEqualTo(
                JSON.readTree("{\"currency\":\"VND\",\"timezone\":\"Asia/Ho_Chi_Minh\",\"taxRate\":10}"));
        assertThat(created.path("logoLink").asText()).startsWith("https://");
        assertThat(created.path("createdAt").asText()).isNotBlank().doesNotStartWith("2000");
        assertThat(created.path("updatedAt").asText()).isNotBlank();
        assertThat(created.path("numberOfBranches").asInt()).isZero();
        assertThat(created.path("usedTrial").asBoolean()).isTrue();
        String planId = created.path("subscriptionId").asText();
        assertThat(planId).isNotEqualTo(otherId);
        Instant started = Instant.parse(created.path("subscriptionPurchasedDate").asText());
        assertThat(Instant.parse(created.path("subscriptionExpireTime").asText()))
                .isEqualTo(started.atOffset(java.time.ZoneOffset.UTC).plusMonths(1).toInstant());
        assertThat(created.path("defaultBankAccount").isNull()).isTrue();
        Document plan = mongo.findById(new ObjectId(planId), Document.class, "subscriptions");
        assertThat(plan.getString("name")).isEqualTo("DineAura Starter Trial");
        assertThat(plan.getList("allowedRightKeys", String.class))
                .containsExactlyInAnyOrder("manage_branch", "manage_room", "manage_table");
        assertThat(plan.getInteger("numberOfBranch")).isEqualTo(5);
        assertThat(mongo.findById(ownerId, User.class).getRestaurantId()).isEqualTo(id);
        assertThat(success(send("GET", OWNED, token, null), 200).path("id").asText()).isEqualTo(id);

        String branchId = success(send("POST", "/api/branches/", token, """
                {"name":"First branch","address":"18 Nguyen Hue","phone":"0901234567",
                 "openningHours":[{"dayOfWeek":"Monday","openTime":"09:00","closeTime":"18:00"}]}
                """), 201).path("id").asText();
        String roomId = success(send("POST", "/api/rooms/", token,
                "{\"name\":\"First room\",\"branchId\":\"%s\"}".formatted(branchId)), 200).path("id").asText();
        var table = success(send("POST", "/api/tables/", token,
                "{\"name\":\"T01\",\"roomId\":\"%s\",\"capacity\":4}".formatted(roomId)), 201);
        assertThat(table.path("branchId").asText()).isEqualTo(branchId);
    }

    @Test
    void eligibleExistingRestaurantStartsOnceButExpiredTrialIsNotRenewed() throws Exception {
        User owner = user(Role.OWNER);
        Restaurant old = new Restaurant();
        old.setOwnerId(owner.getId());
        old.setName("Previous onboarding");
        old.setSlug("previous-onboarding");
        mongo.insert(old);
        String token = jwt.accessToken(owner);

        var branches = HTTP.sendAsync(request("GET", "/api/branches/", token, null),
                HttpResponse.BodyHandlers.ofString());
        var rooms = HTTP.sendAsync(request("GET", "/api/rooms/", token, null),
                HttpResponse.BodyHandlers.ofString());
        success(branches.get(15, TimeUnit.SECONDS), 200);
        success(rooms.get(15, TimeUnit.SECONDS), 200);
        var activated = mongo.findById(old.getId(), Restaurant.class);
        assertThat(activated.getUsedTrial()).isTrue();
        assertThat(activated.getSubscriptionId()).isNotBlank();
        success(send("GET", "/api/branches/", token, null), 200);
        assertThat(mongo.findById(old.getId(), Restaurant.class).getSubscriptionExpireTime())
                .isEqualTo(activated.getSubscriptionExpireTime());

        Instant expired = Instant.now().minus(Duration.ofDays(1));
        mongo.updateFirst(query(where("id").is(old.getId())), Update.update("subscriptionExpireTime", expired),
                Restaurant.class);
        error(send("GET", "/api/branches/", token, null), 409, "SUBSCRIPTION_EXPIRED");
        assertThat(mongo.findById(old.getId(), Restaurant.class).getSubscriptionExpireTime()).isBefore(Instant.now());
    }

    @Test
    void restrictsAllEndpointsToOwnersWithValidAccessTokens() throws Exception {
        var owner = user(Role.OWNER);
        String customerToken = Jwts.builder().subject(owner.getId()).claim("type", "guest")
                .claim("role", "CUSTOMER").signWith(Keys.hmacShaKeyFor(TEST_JWT_KEY.getBytes(StandardCharsets.UTF_8)))
                .compact();
        for (String method : List.of("POST", "PUT", "GET")) {
            String path = method.equals("GET") ? OWNED : PROFILE;
            error(send(method, path, null, "{}"), 401, "NOT_LOGGED_IN");
            error(send(method, path, "invalid", "{}"), 401, "INVALID_TOKEN");
            for (Role role : List.of(Role.MANAGER, Role.STAFF, Role.KDS, Role.ADMIN)) {
                error(send(method, path, jwt.accessToken(user(role)), "{}"), 403, "FORBIDDEN");
            }
            error(send(method, path, customerToken, "{}"), 401, "INVALID_TOKEN");
            error(send(method, path, jwt.refreshToken(owner), "{}"), 401, "INVALID_TOKEN");
        }
    }

    @Test
    void validatesTypesAndValuesBeforeWriting() throws Exception {
        String token = jwt.accessToken(user(Role.OWNER));
        for (String body : List.of("{}", "{\"name\":\" \"}", "{\"name\":\"X\",\"slug\":\"Upper_Case\"}",
                "{\"name\":\"X\",\"settings\":{\"taxRate\":100.01}}",
                "{\"name\":\"X\",\"settings\":{\"taxRate\":-1}}")) {
            error(send("POST", PROFILE, token, body), 400, "VALIDATION_ERROR");
        }
        for (String body : List.of("{\"name\":123}", "{\"name\":\"X\",\"settings\":[]}",
                "{\"name\":\"X\",\"settings\":{\"taxRate\":\"12\"}}")) {
            error(send("POST", PROFILE, token, body), 400, "BAD_REQUEST");
        }
        error(send("POST", PROFILE, token, "{\"name\":\"X\",\"logoLink\":\"ftp://example.org/a\"}"),
                400, "INVALID_LOGO_LINK");
        error(send("POST", PROFILE, token, "{\"name\":\"X\",\"settings\":{\"currency\":\"ZZZ\"}}"),
                400, "INVALID_CURRENCY");
        error(send("POST", PROFILE, token, "{\"name\":\"X\",\"settings\":{\"timezone\":\"Unknown\"}}"),
                400, "INVALID_TIMEZONE");
        error(send("GET", OWNED, token, null), 404, "RESTAURANT_NOT_FOUND");
        error(send("PUT", PROFILE, token, "{\"name\":\"Missing\"}"), 404, "RESTAURANT_NOT_FOUND");
    }

    @Test
    void duplicateSlugAndConcurrentOnboardingKeepOneRestaurantPerOwner() throws Exception {
        String token = jwt.accessToken(user(Role.OWNER));
        String other = jwt.accessToken(user(Role.OWNER));
        var first = HTTP.sendAsync(request("POST", PROFILE, token, "{\"name\":\"Concurrent A\"}"),
                HttpResponse.BodyHandlers.ofString());
        var second = HTTP.sendAsync(request("POST", PROFILE, token, "{\"name\":\"Concurrent B\"}"),
                HttpResponse.BodyHandlers.ofString());
        var replies = List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
        assertThat(replies).extracting(HttpResponse::statusCode).containsExactlyInAnyOrder(201, 409);
        error(replies.stream().filter(r -> r.statusCode() == 409).findFirst().orElseThrow(), 409, "ALREADY_OWNED_RESTAURANT");
        var current = success(send("GET", OWNED, token, null), 200);
        var duplicate = "{\"name\":\"Other profile\",\"slug\":\"" + current.path("slug").asText() + "\"}";
        error(send("POST", PROFILE, other, duplicate), 409, "SLUG_ALREADY_EXISTS");
        success(send("POST", PROFILE, other, "{\"name\":\"Other concurrent profile\"}"), 201);
        error(send("PUT", PROFILE, other, duplicate), 409, "SLUG_ALREADY_EXISTS");
        success(send("PUT", PROFILE, token, "{\"slug\":\"" + current.path("slug").asText() + "\"}"), 200);
    }

    @Test
    void partialUpdateKeepsSecretsSystemFieldsAndOtherTenantUntouched() throws Exception {
        var owner = user(Role.OWNER);
        var other = user(Role.OWNER);
        var bank = new DefaultBankAccount();
        bank.setAccountNumber("memory-test-only");
        bank.setCassoSecretToken("test-secret");
        bank.setBankPin("000-test");
        bank.setIv("test-iv");
        bank.setAuthTag("test-tag");
        var restaurant = new Restaurant();
        restaurant.setOwnerId(owner.getId());
        restaurant.setName("Existing profile");
        restaurant.setSlug("existing-profile");
        restaurant.setDefaultBankAccount(bank);
        restaurant.setUsedTrial(true);
        restaurant.setNumberOfBranches(4);
        restaurant.setStatus(RestaurantStatus.inactive);
        restaurant.setSubscriptionId(new ObjectId().toHexString());
        restaurant.setSubscriptionExpireTime(Instant.parse("2030-01-01T00:00:00Z"));
        restaurant.setSubscriptionPurchasedDate(Instant.parse("2025-01-01T00:00:00Z"));
        mongo.insert(restaurant);
        String token = jwt.accessToken(owner);
        String otherToken = jwt.accessToken(other);
        var foreign = success(send("POST", PROFILE, otherToken, "{\"name\":\"Foreign profile\"}"), 201);

        var read = success(send("GET", OWNED + "?ownerId=" + other.getId()
                + "&restaurantId=" + foreign.path("id").asText(), token, null), 200);
        assertThat(read.path("id").asText()).isEqualTo(restaurant.getId());
        var updated = success(send("PUT", PROFILE, token, """
                {"id":"%s","restaurantId":"%s","ownerId":"%s","name":"Updated profile","numberOfBranches":0,
                 "createdAt":"2000-01-01T00:00:00Z","updatedAt":"2000-01-01T00:00:00Z","status":"active",
                 "usedTrial":false,"subscriptionId":"%s","subscriptionExpireTime":"2000-01-01T00:00:00Z",
                 "settings":{"taxRate":8.5},"defaultBankAccount":{"bankName":"$other","cassoSecretToken":"malicious"}}
                """.formatted(foreign.path("id").asText(), foreign.path("id").asText(), other.getId(), new ObjectId())), 200);
        assertThat(updated.path("slug").asText()).isEqualTo("updated-profile");
        assertThat(updated.path("settings").path("taxRate").asDouble()).isEqualTo(8.5);
        assertThat(updated.path("settings").path("currency").asText()).isEqualTo("VND");
        assertThat(updated.path("defaultBankAccount").path("bankName").asText()).isEqualTo("$other");
        for (var response : List.of(read, updated)) {
            assertThat(response.toString()).doesNotContain(
                    "cassoSecretToken", "bankPin", "\"iv\"", "authTag", "accountNumber", "password", "test-secret");
        }
        assertThat(updated.path("ownerId").asText()).isEqualTo(owner.getId());
        assertThat(updated.path("status").asText()).isEqualTo("inactive");
        assertThat(updated.path("usedTrial").asBoolean()).isTrue();
        assertThat(updated.path("numberOfBranches").asInt()).isEqualTo(4);
        assertThat(updated.path("subscriptionId").asText()).isEqualTo(restaurant.getSubscriptionId());
        assertThat(updated.path("subscriptionExpireTime")).isEqualTo(read.path("subscriptionExpireTime"));
        assertThat(updated.path("subscriptionPurchasedDate")).isEqualTo(read.path("subscriptionPurchasedDate"));
        assertThat(updated.path("createdAt")).isEqualTo(read.path("createdAt"));
        assertThat(Instant.parse(updated.path("updatedAt").asText())).isAfter(restaurant.getUpdatedAt());
        var saved = mongo.findById(restaurant.getId(), Restaurant.class);
        assertThat(saved.getDefaultBankAccount().getCassoSecretToken()).isEqualTo("test-secret");
        assertThat(success(send("GET", OWNED, otherToken, null), 200).path("name").asText()).isEqualTo("Foreign profile");

        mongo.updateFirst(query(where("id").is(owner.getId())),
                Update.update("restaurantId", foreign.path("id").asText()), User.class);
        error(send("GET", OWNED, token, null), 403, "FORBIDDEN");
        error(send("PUT", PROFILE, token, "{\"name\":\"Wrong tenant\"}"), 403, "FORBIDDEN");
    }

    @Test
    void profileCountsOnlyVisibleBranchesWithoutDependingOnTheSubscription() throws Exception {
        var owner = user(Role.OWNER);
        var other = user(Role.OWNER);
        var token = jwt.accessToken(owner);
        var profile = success(send("POST", PROFILE, token, "{\"name\":\"Branch count profile\"}"), 201);
        var foreign = success(send("POST", PROFILE, jwt.accessToken(other), "{\"name\":\"Other branch count profile\"}"), 201);
        String restaurantId = profile.path("id").asText();
        assertThat(profile.path("visibleBranchCount").asInt(-1)).isZero();

        insertBranch(restaurantId, true, false);
        insertBranch(restaurantId, false, false);
        insertBranch(restaurantId, true, true);
        insertBranch(restaurantId, false, true);
        insertBranch(foreign.path("id").asText(), true, false);
        mongo.updateFirst(query(where("id").is(restaurantId)),
                Update.update("numberOfBranches", 99), Restaurant.class);

        var owned = success(send("GET", OWNED, token, null), 200);
        assertThat(owned.path("visibleBranchCount").asInt(-1)).isEqualTo(2);
        assertThat(owned.path("numberOfBranches").asInt()).isEqualTo(99);
        var updated = success(send("PUT", PROFILE, token,
                "{\"settings\":{\"taxRate\":8.5},\"visibleBranchCount\":50}"), 200);
        assertThat(updated.path("visibleBranchCount").asInt(-1)).isEqualTo(2);
        assertThat(updated.path("numberOfBranches").asInt()).isEqualTo(99);
    }

    private void insertBranch(String restaurantId, boolean active, boolean deleted) {
        var branch = new Branch();
        branch.setRestaurantId(restaurantId);
        branch.setName("Count fixture " + new ObjectId());
        branch.setIsActive(active);
        branch.setIsDeleted(deleted);
        mongo.insert(branch);
    }

    @Test
    void retryRepairsMissingReverseLinkWithoutOverwritingTheProfile() throws Exception {
        var owner = user(Role.OWNER);
        String token = jwt.accessToken(owner);
        mongo.executeCommand(new Document("collMod", "users")
                .append("validator", new Document("restaurantId", new Document("$exists", false))));
        try {
            error(send("POST", PROFILE, token, "{\"name\":\"Recoverable profile\"}"), 500, "INTERNAL_SERVER_ERROR");
        } finally {
            mongo.executeCommand(new Document("collMod", "users").append("validator", new Document()));
        }
        assertThat(mongo.findById(owner.getId(), User.class).getRestaurantId()).isNull();
        var profile = success(send("GET", OWNED, token, null), 200);
        error(send("POST", PROFILE, token, "{\"name\":\"Do not replace\"}"), 409, "ALREADY_OWNED_RESTAURANT");
        assertThat(mongo.findById(owner.getId(), User.class).getRestaurantId()).isEqualTo(profile.path("id").asText());
        assertThat(success(send("GET", OWNED, token, null), 200).path("name").asText()).isEqualTo("Recoverable profile");
    }

    @Test
    void swaggerPublishesBearerRequestAndResponseSchemas() throws Exception {
        var reply = send("GET", "/api-docs", null, null);
        assertThat(reply.statusCode()).isEqualTo(200);
        var openApi = JSON.readTree(reply.body());
        var paths = openApi.path("paths");
        var post = paths.path(PROFILE).path("post");
        var put = paths.path(PROFILE).path("put");
        var owned = paths.path(OWNED).path("get");
        for (var operation : List.of(post, put, owned)) {
            assertThat(operation.path("security").get(0).has("bearerAuth")).isTrue();
            assertThat(operation.path("responses").has("401")).isTrue();
        }
        assertThat(post.at("/requestBody/content/application~1json/schema/$ref").asText())
                .endsWith("/CreateProfileBody");
        assertThat(openApi.at("/components/schemas/CreateProfileBody/required/0").asText()).isEqualTo("name");
        assertThat(put.at("/requestBody/content/application~1json/schema/$ref").asText())
                .endsWith("/RestaurantProfileRequest");
        assertThat(owned.at("/responses/200/content/application~1json/schema/$ref").asText())
                .endsWith("/ProfileBody");
    }

    private static User user(Role role) {
        var user = new User();
        user.setRole(role);
        user.setEmail(new ObjectId() + "@example.com");
        return mongo.insert(user);
    }

    private static HttpRequest request(String method, String path, String token, String body) {
        var builder = HttpRequest.newBuilder(base.resolve(path)).timeout(Duration.ofSeconds(12));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (body != null) builder.header("Content-Type", "application/json");
        return builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body)).build();
    }

    private static HttpResponse<String> send(String method, String path, String token, String body) throws Exception {
        return HTTP.send(request(method, path, token, body), HttpResponse.BodyHandlers.ofString());
    }

    private static JsonNode success(HttpResponse<String> response, int status) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        var json = JSON.readTree(response.body());
        assertThat(json.path("code").asInt()).isEqualTo(status);
        assertThat(json.path("success").asBoolean()).isTrue();
        return json.path("data");
    }

    private static void error(HttpResponse<String> response, int status, String code) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        var json = JSON.readTree(response.body());
        assertThat(json.path("success").asBoolean()).isFalse();
        assertThat(json.path("errorCode").asText()).isEqualTo(code);
    }
}
