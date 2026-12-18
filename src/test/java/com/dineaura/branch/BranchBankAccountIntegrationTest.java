package com.dineaura.branch;

import com.dineaura.DineauraApplication;
import com.dineaura.restaurant.DefaultBankAccount;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.security.CassoTokenEncryptionService;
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

import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "DINEAURA_TEST_MONGOD", matches = ".+")
class BranchBankAccountIntegrationTest {
    private static final String DATABASE = "dineaura_branch_bank_test";
    private static final String JWT_KEY = "dineaura-branch-bank-integration-key";
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ObjectMapper JSON = new ObjectMapper();

    @TempDir(cleanup = CleanupMode.NEVER)
    static Path data;
    private static Process mongod;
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
        mongod = new ProcessBuilder(System.getenv("DINEAURA_TEST_MONGOD"), "--dbpath", data.toString(),
                "--bind_ip", "127.0.0.1", "--port", Integer.toString(port))
                .redirectErrorStream(true).redirectOutput(data.resolve("mongod.log").toFile()).start();
        app = (ServletWebServerApplicationContext) new SpringApplicationBuilder(DineauraApplication.class)
                .run("--server.address=127.0.0.1", "--server.port=0",
                        "--app.jwt.secret=" + JWT_KEY,
                        "--app.casso.master-key=" + HexFormat.of().formatHex(new SecureRandom().generateSeed(32)),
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
            if (mongod != null && mongod.isAlive()) {
                assertThat(mongod.destroyForcibly().waitFor(10, TimeUnit.SECONDS)).isTrue();
            }
        }
    }

    @Test
    void ownerConfiguresUpdatesEncryptsAndClearsBranchBankWithoutAffectingRestaurantDefault() throws Exception {
        var tenant = fixtureWithDefaultBank();
        var branch = branch(tenant.restaurant(), "Riverside");
        String path = bankPath(branch.getId());

        // TEST 12: Branch inherits restaurant default when no custom account exists.
        var initialReply = send("GET", path, jwt.accessToken(tenant.owner()), null);
        assertThat(initialReply.headers().firstValue("cache-control").orElse("")).contains("no-store");
        JsonNode initial = ok(initialReply, 200);
        assertThat(initial.path("branchId").asText()).isEqualTo(branch.getId());
        assertThat(initial.path("source").asText()).isEqualTo("INHERITED");
        assertThat(initial.path("hasCustomBankAccount").asBoolean()).isFalse();
        assertThat(initial.path("usingDefaultBankAccount").asBoolean()).isTrue();
        assertThat(initial.path("configured").asBoolean()).isTrue();
        assertThat(initial.path("customAccount").isNull()).isTrue();
        assertThat(initial.path("effectiveAccount").path("bankName").asText()).isEqualTo("Restaurant Bank");
        assertThat(initial.path("effectiveAccount").path("maskedAccountNumber").asText()).isEqualTo("****7890");
        assertThat(initialReply.body()).doesNotContain("001234567890");

        // TEST 02, 09, 10, 11, 13, 17, 18, 22, 23: Create custom branch bank account with encrypted Casso token.
        String secret = "synthetic-branch-casso-" + new ObjectId();
        String number = "009876543210";
        String fakeId = new ObjectId().toHexString();
        var putReply = send("PUT", path, jwt.accessToken(tenant.owner()), """
                {"bankName":"  Branch Bank  ","accountName":"  NGUYEN VAN B  ","accountNumber":" %s ",
                 "bankPin":"970415","cassoSecretToken":"%s",
                 "ownerId":"%s","restaurantId":"%s","isDeleted":true,"isActive":false,"authTag":"forged"}
                """.formatted(number, secret, fakeId, fakeId));
        assertThat(putReply.headers().firstValue("cache-control").orElse("")).contains("no-store");
        JsonNode saved = ok(putReply, 200);
        assertThat(saved.path("source").asText()).isEqualTo("CUSTOM");
        assertThat(saved.path("hasCustomBankAccount").asBoolean()).isTrue();
        assertThat(saved.path("usingDefaultBankAccount").asBoolean()).isFalse();
        assertThat(saved.path("effectiveAccount").path("bankName").asText()).isEqualTo("Branch Bank");
        assertThat(saved.path("effectiveAccount").path("accountName").asText()).isEqualTo("NGUYEN VAN B");
        assertThat(saved.path("effectiveAccount").path("bankPin").asText()).isEqualTo("970415");
        assertThat(saved.path("effectiveAccount").path("maskedAccountNumber").asText()).isEqualTo("****3210");
        assertThat(saved.path("effectiveAccount").path("cassoConfigured").asBoolean()).isTrue();
        assertThat(saved.path("defaultAccount").path("bankName").asText()).isEqualTo("Restaurant Bank");

        // Verify MongoDB BSON has ciphertext + metadata, never plaintext or forged values, and did not mutate system fields.
        Branch dbBranch = mongo.findById(branch.getId(), Branch.class);
        assertThat(dbBranch).isNotNull();
        assertThat(dbBranch.getRestaurantId()).isEqualTo(tenant.restaurant().getId());
        assertThat(dbBranch.getIsDeleted()).isFalse();
        assertThat(dbBranch.getIsActive()).isTrue();
        assertThat(dbBranch.getCustomBankAccount().getAccountNumber()).isEqualTo(number);
        Document bson = mongo.getCollection("branches").find(new Document("_id", new ObjectId(branch.getId()))).first();
        Document stored = bson.get("customBankAccount", Document.class);
        assertThat(bson.toJson()).doesNotContain(secret, "forged");
        assertThat(stored.getString("iv")).hasSize(24);
        assertThat(stored.getString("authTag")).hasSize(32);
        assertThat(stored.getInteger("cassoEncryptionVersion")).isEqualTo(1);

        // Verify internal WF5 resolution & decryption handoff.
        var bankService = app.getBean(BranchBankAccountService.class);
        var effective = bankService.resolveEffective(tenant.restaurant().getId(), branch.getId());
        assertThat(effective.source()).isEqualTo(BankAccountSource.CUSTOM);
        assertThat(bankService.decryptEffectiveCassoToken(effective)).contains(secret);

        // Verify zero credential leakage across bank and branch endpoints.
        for (var reply : List.of(putReply, send("GET", path, jwt.accessToken(tenant.owner()), null))) {
            assertThat(reply.body()).doesNotContain(number, secret, stored.getString("cassoSecretToken"),
                    stored.getString("iv"), stored.getString("authTag"), "\"cassoSecretToken\"", "\"authTag\"", "\"iv\"");
        }

        // Verify Restaurant default bank account was untouched.
        Restaurant dbRestaurant = mongo.findById(tenant.restaurant().getId(), Restaurant.class);
        assertThat(dbRestaurant.getOwnerId()).isEqualTo(tenant.owner().getId());
        assertThat(dbRestaurant.getDefaultBankAccount().getBankName()).isEqualTo("Restaurant Bank");
        assertThat(dbRestaurant.getDefaultBankAccount().getAccountNumber()).isEqualTo("001234567890");

        // TEST 03: Update without bankPin/cassoSecretToken preserves existing optional fields.
        JsonNode updated = ok(send("PUT", path, jwt.accessToken(tenant.owner()), """
                {"bankName":"Branch Bank Updated","accountName":"NGUYEN VAN B","accountNumber":"001122334455"}
                """), 200);
        assertThat(updated.path("effectiveAccount").path("bankName").asText()).isEqualTo("Branch Bank Updated");
        assertThat(updated.path("effectiveAccount").path("maskedAccountNumber").asText()).isEqualTo("****4455");
        assertThat(updated.path("effectiveAccount").path("bankPin").asText()).isEqualTo("970415");
        assertThat(updated.path("effectiveAccount").path("cassoConfigured").asBoolean()).isTrue();
        var afterPreserved = mongo.findById(branch.getId(), Branch.class).getCustomBankAccount();
        assertThat(afterPreserved.getCassoSecretToken()).isEqualTo(stored.getString("cassoSecretToken"));
        assertThat(afterPreserved.getIv()).isEqualTo(stored.getString("iv"));
        assertThat(afterPreserved.getAuthTag()).isEqualTo(stored.getString("authTag"));

        // TEST 19: Updating with a replacement token generates a brand new random IV.
        String replacement = "synthetic-branch-replacement-" + new ObjectId();
        var replacementReply = send("PUT", path, jwt.accessToken(tenant.owner()), """
                {"bankName":"Branch Bank Updated","accountName":"NGUYEN VAN B","accountNumber":"001122334455",
                 "cassoSecretToken":"%s"}
                """.formatted(replacement));
        assertThat(ok(replacementReply, 200).path("effectiveAccount").path("cassoConfigured").asBoolean()).isTrue();
        assertThat(replacementReply.body()).doesNotContain(replacement);
        var replaced = mongo.findById(branch.getId(), Branch.class).getCustomBankAccount();
        assertThat(replaced.getIv()).isNotEqualTo(afterPreserved.getIv());
        assertThat(app.getBean(CassoTokenEncryptionService.class).decrypt(replaced)).isEqualTo(replacement);

        // TEST 14: Clear custom account -> branch reverts to INHERITED, restaurant default remains intact.
        JsonNode cleared = ok(send("DELETE", path, jwt.accessToken(tenant.owner()), null), 200);
        assertThat(cleared.path("source").asText()).isEqualTo("INHERITED");
        assertThat(cleared.path("hasCustomBankAccount").asBoolean()).isFalse();
        assertThat(cleared.path("usingDefaultBankAccount").asBoolean()).isTrue();
        assertThat(cleared.path("customAccount").isNull()).isTrue();
        assertThat(cleared.path("effectiveAccount").path("bankName").asText()).isEqualTo("Restaurant Bank");
        assertThat(mongo.findById(branch.getId(), Branch.class).getCustomBankAccount()).isNull();
        assertThat(mongo.findById(tenant.restaurant().getId(), Restaurant.class)
                .getDefaultBankAccount().getBankName()).isEqualTo("Restaurant Bank");

        // TEST 15: When restaurant updates its default bank account, inheriting branch sees new account automatically.
        ok(send("PUT", "/api/restaurants/bank-account", jwt.accessToken(tenant.owner()), """
                {"bankName":"New Restaurant Default","accountName":"NEW OWNER","accountNumber":"005566778899","bankPin":"970422"}
                """), 200);
        JsonNode afterDefaultChange = ok(send("GET", path, jwt.accessToken(tenant.owner()), null), 200);
        assertThat(afterDefaultChange.path("source").asText()).isEqualTo("INHERITED");
        assertThat(afterDefaultChange.path("effectiveAccount").path("bankName").asText()).isEqualTo("New Restaurant Default");
        assertThat(afterDefaultChange.path("effectiveAccount").path("maskedAccountNumber").asText()).isEqualTo("****8899");
        assertThat(bankService.resolveEffective(tenant.restaurant().getId(), branch.getId()).source())
                .isEqualTo(BankAccountSource.INHERITED);
    }

    @Test
    void returnsNoneWhenNeitherBranchNorRestaurantHasBankAccount() throws Exception {
        var tenant = fixtureWithoutDefaultBank();
        var branch = branch(tenant.restaurant(), "Unconfigured Branch");
        JsonNode data = ok(send("GET", bankPath(branch.getId()), jwt.accessToken(tenant.owner()), null), 200);
        assertThat(data.path("source").asText()).isEqualTo("NONE");
        assertThat(data.path("configured").asBoolean()).isFalse();
        assertThat(data.path("hasCustomBankAccount").asBoolean()).isFalse();
        assertThat(data.path("usingDefaultBankAccount").asBoolean()).isFalse();
        assertThat(data.path("effectiveAccount").isNull()).isTrue();
        assertThat(data.path("customAccount").isNull()).isTrue();
        assertThat(data.path("defaultAccount").isNull()).isTrue();
    }

    @Test
    void enforcesValidationTenantIsolationRoleMatrixAndExpiredJwt() throws Exception {
        var tenantA = fixtureWithDefaultBank();
        var tenantB = fixtureWithDefaultBank();
        var assignedManager = user(Role.MANAGER, tenantA.restaurant().getId(), null);
        var staff = user(Role.STAFF, tenantA.restaurant().getId(), null);
        var kds = user(Role.KDS, tenantA.restaurant().getId(), null);
        var admin = user(Role.ADMIN, null, null);

        var a1 = branch(tenantA.restaurant(), "A1", assignedManager);
        var a2 = branch(tenantA.restaurant(), "A2");
        var deletedBranch = branch(tenantA.restaurant(), "Deleted");
        deletedBranch.setIsDeleted(true);
        mongo.save(deletedBranch);
        var b1 = branch(tenantB.restaurant(), "B1");

        String validBody = """
                {"bankName":"Valid Bank","accountName":"NGUYEN VAN B","accountNumber":"0012345678"}
                """;
        String ownerAToken = jwt.accessToken(tenantA.owner());

        // TEST 05, 06: Validation errors do not write to MongoDB.
        error(send("PUT", bankPath(a1.getId()), ownerAToken, "{}"), 400, "VALIDATION_ERROR");
        error(send("PUT", bankPath(a1.getId()), ownerAToken, validBody.replace("0012345678", "ab34567")), 400, "VALIDATION_ERROR");
        error(send("PUT", bankPath(a1.getId()), ownerAToken, validBody.replace("0012345678", "12345")), 400, "VALIDATION_ERROR");
        error(send("PUT", bankPath(a1.getId()), ownerAToken, validBody.replace("0012345678", "1".repeat(21))), 400, "VALIDATION_ERROR");
        error(send("PUT", bankPath(a1.getId()), ownerAToken, validBody.replace("\"0012345678\"", "12345678")), 400, "BAD_REQUEST");
        error(send("PUT", bankPath(a1.getId()), ownerAToken, validBody.replace("}", ",\"bankPin\":\"12345\"}")), 400, "VALIDATION_ERROR");
        error(send("PUT", bankPath(a1.getId()), ownerAToken, validBody.replace("}", ",\"cassoSecretToken\":\"  \"}")), 400, "INVALID_CASSO_TOKEN");
        assertThat(mongo.findById(a1.getId(), Branch.class).getCustomBankAccount()).isNull();

        // TEST 07: Non-existent, soft-deleted, and invalid branch IDs.
        error(send("GET", bankPath(new ObjectId().toHexString()), ownerAToken, null), 404, "BRANCH_NOT_FOUND");
        error(send("PUT", bankPath(new ObjectId().toHexString()), ownerAToken, validBody), 404, "BRANCH_NOT_FOUND");
        error(send("GET", bankPath(deletedBranch.getId()), ownerAToken, null), 404, "BRANCH_NOT_FOUND");
        error(send("GET", bankPath("not-an-object-id"), ownerAToken, null), 400, "INVALID_ID");

        // TEST 08, 25, 26: Cross-tenant isolation — Owner A cannot access or mutate Tenant B's branch.
        error(send("GET", bankPath(b1.getId()), ownerAToken, null), 404, "BRANCH_NOT_FOUND");
        error(send("PUT", bankPath(b1.getId()), ownerAToken, validBody), 404, "BRANCH_NOT_FOUND");
        error(send("DELETE", bankPath(b1.getId()), ownerAToken, null), 404, "BRANCH_NOT_FOUND");
        assertThat(mongo.findById(b1.getId(), Branch.class).getCustomBankAccount()).isNull();

        // TEST 27, 28: Assigned manager can read masked status on A1, cannot read unassigned A2 or B1, cannot PUT/DELETE A1.
        String managerToken = jwt.accessToken(assignedManager);
        var managerRead = send("GET", bankPath(a1.getId()), managerToken, null);
        assertThat(ok(managerRead, 200).path("source").asText()).isEqualTo("INHERITED");
        assertThat(managerRead.body()).doesNotContain("001234567890", "\"cassoSecretToken\"", "\"iv\"", "\"authTag\"");
        error(send("GET", bankPath(a2.getId()), managerToken, null), 404, "BRANCH_NOT_FOUND");
        error(send("GET", bankPath(b1.getId()), managerToken, null), 404, "BRANCH_NOT_FOUND");
        error(send("PUT", bankPath(a1.getId()), managerToken, validBody), 403, "FORBIDDEN");
        error(send("DELETE", bankPath(a1.getId()), managerToken, null), 403, "FORBIDDEN");

        // TEST 29: STAFF, KDS, ADMIN forbidden on all branch bank endpoints.
        for (User denied : List.of(staff, kds, admin)) {
            String token = jwt.accessToken(denied);
            error(send("GET", bankPath(a1.getId()), token, null), 403, "FORBIDDEN");
            error(send("PUT", bankPath(a1.getId()), token, validBody), 403, "FORBIDDEN");
            error(send("DELETE", bankPath(a1.getId()), token, null), 403, "FORBIDDEN");
        }

        // TEST 30: Missing, invalid, and expired JWT rejected with 401.
        String expiredToken = Jwts.builder()
                .subject(tenantA.owner().getId())
                .claim("type", "access")
                .claim("role", "OWNER")
                .issuedAt(Date.from(Instant.now().minusSeconds(120)))
                .expiration(Date.from(Instant.now().minusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(JWT_KEY.getBytes(StandardCharsets.UTF_8)))
                .compact();
        for (String method : List.of("GET", "PUT", "DELETE")) {
            String body = method.equals("PUT") ? validBody : null;
            error(send(method, bankPath(a1.getId()), null, body), 401, "NOT_LOGGED_IN");
            error(send(method, bankPath(a1.getId()), "malformed-jwt", body), 401, "INVALID_TOKEN");
            error(send(method, bankPath(a1.getId()), expiredToken, body), 401, "TOKEN_EXPIRED");
        }
    }

    @Test
    void swaggerPublishesBranchBankAccountEndpointsWithoutExposingSecrets() throws Exception {
        var reply = send("GET", "/api-docs", null, null);
        assertThat(reply.statusCode()).isEqualTo(200);
        JsonNode openApi = JSON.readTree(reply.body());
        JsonNode bankItem = openApi.path("paths").path("/api/branches/{branchId}/bank-account");
        for (String method : List.of("get", "put", "delete")) {
            JsonNode operation = bankItem.path(method);
            assertThat(operation.isMissingNode()).isFalse();
            assertThat(operation.path("security").get(0).has("bearerAuth")).isTrue();
            assertThat(operation.path("responses").has("401")).isTrue();
            assertThat(operation.path("responses").has("403")).isTrue();
            assertThat(operation.path("responses").has("404")).isTrue();
        }
        assertThat(openApi.at("/components/schemas/BranchBankAccountRequest/properties/cassoSecretToken/writeOnly").asBoolean()).isTrue();
        assertThat(openApi.at("/components/schemas/BranchBankAccountRequest/properties/accountNumber/writeOnly").asBoolean()).isTrue();
        JsonNode summaryProps = openApi.at("/components/schemas/AccountSummary/properties");
        assertThat(summaryProps.has("maskedAccountNumber")).isTrue();
        assertThat(summaryProps.has("cassoConfigured")).isTrue();
        assertThat(summaryProps.has("cassoSecretToken")).isFalse();
        assertThat(summaryProps.has("accountNumber")).isFalse();
        assertThat(summaryProps.has("iv")).isFalse();
        assertThat(summaryProps.has("authTag")).isFalse();
    }

    private Fixture fixtureWithDefaultBank() {
        var tenant = fixtureWithoutDefaultBank();
        var defaultBank = new DefaultBankAccount();
        defaultBank.setBankName("Restaurant Bank");
        defaultBank.setAccountName("NGUYEN VAN A");
        defaultBank.setAccountNumber("001234567890");
        defaultBank.setBankPin("970400");
        tenant.restaurant().setDefaultBankAccount(defaultBank);
        mongo.save(tenant.restaurant());
        return tenant;
    }

    private Fixture fixtureWithoutDefaultBank() {
        User owner = user(Role.OWNER, null, null);
        var restaurant = new Restaurant();
        restaurant.setOwnerId(owner.getId());
        restaurant.setName("Restaurant " + new ObjectId());
        restaurant.setSlug("rest-" + new ObjectId());
        // BR1-21: OWNER va MANAGER chi goi duoc API quan ly khi nha hang co goi con han.
        restaurant.setSubscriptionId(new ObjectId().toHexString());
        restaurant.setSubscriptionExpireTime(Instant.now().plus(Duration.ofDays(5)));
        mongo.insert(restaurant);
        owner.setRestaurantId(restaurant.getId());
        mongo.save(owner);
        return new Fixture(owner, restaurant);
    }

    private Branch branch(Restaurant restaurant, String name, User... managers) {
        var branch = new Branch();
        branch.setRestaurantId(restaurant.getId());
        branch.setName(name);
        branch.setAddress("18 Nguyen Hue");
        branch.setPhone("0901234567");
        branch.setIsActive(true);
        branch.setIsDeleted(false);
        for (User manager : managers) {
            branch.getManagerIds().add(manager.getId());
        }
        return mongo.insert(branch);
    }

    private User user(Role role, String restaurantId, String branchId) {
        var user = new User();
        user.setRole(role);
        user.setEmail(new ObjectId() + "@example.com");
        user.setRestaurantId(restaurantId);
        user.setBranchId(branchId);
        return mongo.insert(user);
    }

    private static String bankPath(String branchId) {
        return "/api/branches/" + branchId + "/bank-account";
    }

    private static HttpResponse<String> send(String method, String path, String token, String body) throws Exception {
        var builder = HttpRequest.newBuilder(base.resolve(path)).timeout(Duration.ofSeconds(12));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (body != null) builder.header("Content-Type", "application/json");
        var req = builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body)).build();
        return HTTP.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private static JsonNode ok(HttpResponse<String> response, int status) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        JsonNode json = JSON.readTree(response.body());
        assertThat(json.path("code").asInt()).isEqualTo(status);
        assertThat(json.path("success").asBoolean()).isTrue();
        return json.path("data");
    }

    private static void error(HttpResponse<String> response, int status, String code) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        JsonNode json = JSON.readTree(response.body());
        assertThat(json.path("success").asBoolean()).isFalse();
        assertThat(json.path("errorCode").asText()).isEqualTo(code);
    }

    private record Fixture(User owner, Restaurant restaurant) {}
}
