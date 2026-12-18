package com.dineaura.common.tenant;

import com.dineaura.DineauraApplication;
import com.dineaura.branch.Branch;
import com.dineaura.config.AppProperties;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.room.Room;
import com.dineaura.security.JwtService;
import com.dineaura.table.Table;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.context.annotation.Profile;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@EnabledIfEnvironmentVariable(named = "DINEAURA_TEST_MONGOD", matches = ".+")
class TenantIsolationIntegrationTest {
    private static final String TEST_DATABASE = "dineaura_tenant_test";
    private static final String TEST_JWT_KEY = "dineaura-tenant-test-signing-key-only";
    private static final String TENANT_ROUTE = "/api/tenant-probe/";
    private static final String ADMIN_ROUTE = "/api/admin/tenant-probe/";
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ObjectMapper JSON = new ObjectMapper();

    @TempDir(cleanup = CleanupMode.NEVER)
    static Path mongoData;
    private static Process mongoProcess;
    private static ServletWebServerApplicationContext application;
    private static URI baseUri;
    private static MongoTemplate mongo;
    private static JwtService jwt;
    private static Restaurant restaurantA, restaurantB;
    private static Branch branchA1, branchA2, branchB1;
    private static User ownerA, ownerB, managerA, managerB, staffA, staffB, kdsA, admin;
    private static Room roomA1, roomA2;
    private static Table tableA1, tableA2, mismatchedTable;

    @BeforeAll
    static void startIsolatedApplication() throws Exception {
        int mongoPort;
        try (var socket = new ServerSocket(0)) {
            mongoPort = socket.getLocalPort();
        }
        mongoProcess = new ProcessBuilder(System.getenv("DINEAURA_TEST_MONGOD"), "--dbpath", mongoData.toString(),
                "--bind_ip", "127.0.0.1", "--port", Integer.toString(mongoPort))
                .redirectErrorStream(true)
                .redirectOutput(mongoData.resolve("mongod.log").toFile()).start();
        application = (ServletWebServerApplicationContext) new SpringApplicationBuilder(
                DineauraApplication.class, ProbeController.class)
                .run("--server.address=127.0.0.1", "--server.port=0", "--debug=false",
                        "--app.jwt.secret=" + TEST_JWT_KEY,
                        "--spring.profiles.include=tenant-isolation-test",
                        "--spring.data.mongodb.uri=mongodb://127.0.0.1:" + mongoPort + "/" + TEST_DATABASE);
        baseUri = URI.create("http://127.0.0.1:" + application.getWebServer().getPort());
        mongo = application.getBean(MongoTemplate.class);
        jwt = application.getBean(JwtService.class);
        assertThat(mongo.getDb().getName()).isEqualTo(TEST_DATABASE);
        mongo.executeCommand(new Document("ping", 1));

        ownerA = user(Role.OWNER, null, null);
        ownerB = user(Role.OWNER, null, null);
        restaurantA = restaurant(ownerA);
        restaurantB = restaurant(ownerB);
        ownerA.setRestaurantId(restaurantA.getId());
        mongo.save(ownerA);
        managerA = user(Role.MANAGER, restaurantA, null);
        managerB = user(Role.MANAGER, restaurantB, null);
        branchA1 = branch(restaurantA, managerA);
        branchA2 = branch(restaurantA);
        branchB1 = branch(restaurantB, managerB);
        staffA = user(Role.STAFF, restaurantA, branchA1);
        staffB = user(Role.STAFF, restaurantB, branchB1);
        kdsA = user(Role.KDS, restaurantA, branchA1);
        admin = user(Role.ADMIN, null, null);
        roomA1 = room(branchA1);
        roomA2 = room(branchA2);
        tableA1 = table(branchA1, roomA1);
        tableA2 = table(branchA2, roomA2);
        mismatchedTable = table(branchA1, roomA2);
    }

    @AfterAll
    static void stopIsolatedApplication() throws InterruptedException {
        try {
            if (application != null) {
                application.close();
            }
        } finally {
            if (mongoProcess != null && mongoProcess.isAlive()) {
                mongoProcess.destroyForcibly();
                assertThat(mongoProcess.waitFor(10, TimeUnit.SECONDS)).isTrue();
            }
        }
    }

    @Test
    void ownerScopeRejectsRestaurantAndBranchIdSubstitution() throws Exception {
        assertStatus(ownerA, "RESTAURANT", restaurantA.getId(), 200);
        assertStatus(ownerA, "RESTAURANT", restaurantB.getId(), 403);
        assertStatus(ownerA, "BRANCH", branchA1.getId(), 200);
        assertStatus(ownerA, "BRANCH", branchA2.getId(), 200);
        assertStatus(ownerA, "BRANCH", branchB1.getId(), 403);
        assertStatus(ownerB, "RESTAURANT", restaurantB.getId(), 200);
        var branches = get(TENANT_ROUTE + "branches", jwt.accessToken(ownerA));
        assertThat(branches.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(branches.body())
                .findValuesAsText("id")).containsExactlyInAnyOrder(branchA1.getId(), branchA2.getId());
    }

    @Test
    void managerAssignmentChecksActorAndTenantForIdsFromRequestBody() throws Exception {
        String path = TENANT_ROUTE + "manager-assignment";
        assertThat(sendJson("POST", path, new Assignment(branchA1.getId(), managerA.getId()), ownerA)
                .statusCode()).isEqualTo(200);
        assertError(sendJson("POST", path, new Assignment(branchB1.getId(), managerB.getId()), ownerA),
                403, "FORBIDDEN");
        assertError(sendJson("POST", path, new Assignment(branchA1.getId(), managerB.getId()), ownerA),
                403, "FORBIDDEN");
        assertError(sendJson("POST", path, new Assignment(branchA1.getId(), managerA.getId()), staffA),
                403, "FORBIDDEN");
    }

    @Test
    void profileUpdateTakesItsUserIdFromAuthenticationAndOnlyChangesProfileFields() throws Exception {
        String profilePath = "/api/users/me";
        User staff = user(Role.STAFF, restaurantA, branchA1);
        var response = sendJson("PUT", profilePath, Map.of("name", "Updated", "userId", ownerB.getId(),
                "role", "ADMIN", "restaurantId", restaurantB.getId(), "branchId", branchB1.getId()), staff);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(response.body()).at("/data/id").asText()).isEqualTo(staff.getId());
        User updated = mongo.findById(staff.getId(), User.class);
        assertThat(updated.getName()).isEqualTo("Updated");
        assertThat(updated.getRole()).isEqualTo(Role.STAFF);
        assertThat(updated.getRestaurantId()).isEqualTo(restaurantA.getId());
        assertThat(updated.getBranchId()).isEqualTo(branchA1.getId());
    }

    @Test
    void managerUsesScopedBranchAssignmentsIncludingMultipleBranches() throws Exception {
        Branch secondAssignment = branch(restaurantA, managerA);
        // A malformed cross-restaurant membership must not extend the manager's scope.
        Branch crossTenant = branch(restaurantB, managerA);
        assertStatus(managerA, "BRANCH", branchA1.getId(), 200);
        assertStatus(managerA, "BRANCH", secondAssignment.getId(), 200);
        assertStatus(managerA, "BRANCH", branchA2.getId(), 403);
        assertStatus(managerA, "BRANCH", branchB1.getId(), 403);
        assertStatus(managerA, "BRANCH", crossTenant.getId(), 403);
        assertStatus(managerB, "BRANCH", branchB1.getId(), 200);
        assertStatus(managerA, "USER", staffA.getId(), 200);
        assertStatus(managerA, "USER", staffB.getId(), 403);
        assertStatus(managerA, "USER", ownerA.getId(), 403);
        assertStatus(managerA, "RESTAURANT", restaurantA.getId(), 403);
        // Test-only fixture removal, isolated by the test Mongo process.
        mongo.remove(secondAssignment);
        mongo.remove(crossTenant);
    }

    @Test
    void staffAndKdsAreLimitedToTheirAssignedBranchAndOperation() throws Exception {
        assertStatus(staffA, "BRANCH", branchA1.getId(), 200);
        assertStatus(staffA, "BRANCH", branchA2.getId(), 403);
        assertStatus(staffA, "BRANCH", branchB1.getId(), 403);
        assertStatus(staffA, "USER", managerA.getId(), 403);
        assertStatus(kdsA, "BRANCH", branchA1.getId(), 403);
        assertStatus(kdsA, "TABLE", tableA1.getId(), 403);
        assertThat(get(TENANT_ROUTE + "kitchen/" + branchA1.getId(), jwt.accessToken(kdsA)).statusCode())
                .isEqualTo(200);
        assertThat(get(TENANT_ROUTE + "kitchen/" + branchA2.getId(), jwt.accessToken(kdsA)).statusCode())
                .isEqualTo(403);
        assertThat(get(TENANT_ROUTE + "kitchen/" + branchB1.getId(), jwt.accessToken(kdsA)).statusCode())
                .isEqualTo(403);
    }

    @Test
    void roomAndTableMustMatchTheirStoredParentChain() throws Exception {
        assertStatus(managerA, "ROOM", roomA1.getId(), 200);
        assertStatus(managerA, "TABLE", tableA1.getId(), 200);
        assertStatus(managerA, "ROOM", roomA2.getId(), 403);
        assertStatus(managerA, "TABLE", tableA2.getId(), 403);
        assertStatus(managerA, "TABLE", mismatchedTable.getId(), 403);
        assertStatus(ownerA, "TABLE", mismatchedTable.getId(), 403);
        Room orphan = new Room();
        orphan.setRestaurantId(restaurantA.getId());
        orphan.setBranchId(branchB1.getId());
        mongo.save(orphan);
        assertStatus(ownerA, "ROOM", orphan.getId(), 403);
    }

    @Test
    void distinguishesAuthenticationFailureFromTenantDenial() throws Exception {
        String path = TENANT_ROUTE + "BRANCH/" + branchA1.getId();
        assertError(get(path, null), 401, "NOT_LOGGED_IN");
        assertError(get(path, "invalid"), 401, "INVALID_TOKEN");
        var expired = new JwtService(new AppProperties(new AppProperties.Jwt(TEST_JWT_KEY,
                Duration.ofMinutes(-5), Duration.ofDays(1)), null));
        assertError(get(path, expired.accessToken(ownerA)), 401, "TOKEN_EXPIRED");
        assertError(get(path, jwt.accessToken(ownerB)), 403, "FORBIDDEN");
        assertError(get(TENANT_ROUTE + "BRANCH/" + new ObjectId(), jwt.accessToken(ownerA)), 403, "FORBIDDEN");
        User unassigned = user(Role.OWNER, null, null);
        assertError(get(path, jwt.accessToken(unassigned)), 403, "FORBIDDEN");
        assertThat(get("/api/users/me", jwt.accessToken(unassigned)).statusCode()).isEqualTo(200);
    }

    @Test
    void resolvesLiveAssignmentsInsteadOfTrustingJwtScopeClaims() throws Exception {
        User staff = user(Role.STAFF, restaurantA, branchA1);
        String token = jwt.accessToken(staff);
        mongo.updateFirst(query(where("id").is(staff.getId())), new Update().set("branchId", branchA2.getId()),
                User.class);
        assertError(get(TENANT_ROUTE + "BRANCH/" + branchA1.getId(), token), 403, "FORBIDDEN");
        assertThat(get(TENANT_ROUTE + "BRANCH/" + branchA2.getId(), token).statusCode()).isEqualTo(200);
    }

    @Test
    void adminMustUseAnExplicitPlatformOperation() throws Exception {
        assertStatus(admin, "BRANCH", branchB1.getId(), 403);
        assertThat(get(ADMIN_ROUTE + "BRANCH/" + branchB1.getId(), jwt.accessToken(admin)).statusCode())
                .isEqualTo(200);
        assertError(get(ADMIN_ROUTE + "BRANCH/" + branchB1.getId(), jwt.accessToken(ownerA)), 403, "FORBIDDEN");
        assertError(get(ADMIN_ROUTE + "TABLE/" + mismatchedTable.getId(), jwt.accessToken(admin)), 403, "FORBIDDEN");
    }

    @Test
    void concurrentRequestsRetainTheirOwnTenantContext() {
        List<CompletableFuture<Void>> requests = IntStream.range(0, 20).mapToObj(i -> {
            User owner = i % 2 == 0 ? ownerA : ownerB;
            Restaurant restaurant = i % 2 == 0 ? restaurantA : restaurantB;
            return HTTP.sendAsync(request(TENANT_ROUTE + "RESTAURANT/" + restaurant.getId(), jwt.accessToken(owner)),
                            HttpResponse.BodyHandlers.ofString())
                    .thenAccept(response -> {
                        assertThat(response.statusCode()).isEqualTo(200);
                        assertThat(response.body()).contains(restaurant.getId());
                    });
        }).toList();
        CompletableFuture.allOf(requests.toArray(CompletableFuture[]::new)).join();
    }

    private static HttpRequest request(String path, String token) {
        var request = HttpRequest.newBuilder(baseUri.resolve(path)).timeout(Duration.ofSeconds(15));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return request.build();
    }

    private static HttpResponse<String> get(String path, String token) throws Exception {
        return HTTP.send(request(path, token), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> sendJson(String method, String path, Object body, User user) throws Exception {
        var request = HttpRequest.newBuilder(baseUri.resolve(path)).timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + jwt.accessToken(user))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static void assertStatus(User user, String type, String id, int status) throws Exception {
        assertThat(get(TENANT_ROUTE + type + "/" + id, jwt.accessToken(user)).statusCode()).isEqualTo(status);
    }

    private static void assertError(HttpResponse<String> response, int code, String errorCode) throws Exception {
        assertThat(response.statusCode()).isEqualTo(code);
        JsonNode body = JSON.readTree(response.body());
        assertThat(body.path("errorCode").asText()).isEqualTo(errorCode);
        assertThat(body.path("data").isNull()).isTrue();
        assertThat(body.has("trace")).isFalse();
    }

    private static User user(Role role, Restaurant restaurant, Branch branch) {
        User user = new User();
        user.setEmail(new ObjectId() + "@example.test");
        user.setRole(role);
        if (restaurant != null) user.setRestaurantId(restaurant.getId());
        if (branch != null) user.setBranchId(branch.getId());
        return mongo.save(user);
    }

    private static Restaurant restaurant(User owner) {
        Restaurant restaurant = new Restaurant();
        restaurant.setOwnerId(owner.getId());
        // BR1-21: OWNER va MANAGER chi goi duoc API quan ly khi nha hang co goi con han.
        restaurant.setSubscriptionId(new ObjectId().toHexString());
        restaurant.setSubscriptionExpireTime(Instant.now().plus(Duration.ofDays(5)));
        return mongo.save(restaurant);
    }

    private static Branch branch(Restaurant restaurant, User... managers) {
        Branch branch = new Branch();
        branch.setRestaurantId(restaurant.getId());
        branch.setManagerIds(List.of(managers).stream().map(User::getId).toList());
        return mongo.save(branch);
    }

    private static Room room(Branch branch) {
        Room room = new Room();
        room.setRestaurantId(branch.getRestaurantId());
        room.setBranchId(branch.getId());
        return mongo.save(room);
    }

    private static Table table(Branch branch, Room room) {
        Table table = new Table();
        table.setRestaurantId(branch.getRestaurantId());
        table.setBranchId(branch.getId());
        table.setRoomId(room.getId());
        return mongo.save(table);
    }

    record Assignment(String branchId, String managerId) {
    }

    @RestController
    @Profile("tenant-isolation-test")
    static class ProbeController {
        private final TenantService tenants;

        ProbeController(TenantService tenants) {
            this.tenants = tenants;
        }

        @GetMapping(TENANT_ROUTE + "{type}/{id}")
        Map<String, String> resource(@PathVariable TenantResourceType type, @PathVariable String id) {
            tenants.validateResourceAccess(id, type);
            return Map.of("restaurantId", tenants.getCurrentRestaurantId());
        }

        @GetMapping(TENANT_ROUTE + "branches")
        List<Map<String, String>> branches() {
            return tenants.getAccessibleBranchIds().stream().map(id -> Map.of("id", id)).toList();
        }

        @GetMapping(TENANT_ROUTE + "kitchen/{branchId}")
        void kitchen(@PathVariable String branchId) {
            tenants.validateKitchenBranchAccess(branchId);
        }

        @PostMapping(TENANT_ROUTE + "manager-assignment")
        void assignment(@RequestBody Assignment request) {
            tenants.validateManagerAssignment(request.branchId(), request.managerId());
        }

        @GetMapping(ADMIN_ROUTE + "{type}/{id}")
        void admin(@PathVariable TenantResourceType type, @PathVariable String id) {
            tenants.validateAdminResourceAccess(id, type);
        }
    }
}
