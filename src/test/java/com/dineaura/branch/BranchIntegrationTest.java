package com.dineaura.branch;

import com.dineaura.DineauraApplication;
import com.dineaura.common.ApiException;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantStatus;
import com.dineaura.room.Room;
import com.dineaura.security.JwtService;
import com.dineaura.table.Table;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import com.fasterxml.jackson.core.type.TypeReference;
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
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Update;

import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@EnabledIfEnvironmentVariable(named = "DINEAURA_TEST_MONGOD", matches = ".+")
class BranchIntegrationTest {
    private static final String DATABASE = "dineaura_branch_test";
    private static final String BASE = "/api/branches/";
    private static final String JWT_KEY = "dineaura-branch-integration-signing-key";
    private static final String HOURS = """
            [{"dayOfWeek":"Monday","openTime":"9:00","closeTime":"18:00"}]
            """;
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ObjectMapper JSON = new ObjectMapper();

    @TempDir(cleanup = CleanupMode.NEVER)
    static Path data;
    private static Process mongod;
    private static int mongoPort;
    private static ServletWebServerApplicationContext app;
    private static MongoTemplate mongo;
    private static JwtService jwt;

    @BeforeAll
    static void start() throws Exception {
        try (var socket = new ServerSocket(0)) {
            mongoPort = socket.getLocalPort();
        }
        mongod = new ProcessBuilder(System.getenv("DINEAURA_TEST_MONGOD"), "--dbpath", data.toString(),
                "--bind_ip", "127.0.0.1", "--port", Integer.toString(mongoPort))
                .redirectErrorStream(true).redirectOutput(data.resolve("mongod.log").toFile()).start();
        app = startApplication();
        mongo = app.getBean(MongoTemplate.class);
        assertThat(mongo.getDb().getName()).isEqualTo(DATABASE);
        mongo.executeCommand(new Document("ping", 1));
        jwt = app.getBean(JwtService.class);
    }

    private static ServletWebServerApplicationContext startApplication() {
        return (ServletWebServerApplicationContext) new SpringApplicationBuilder(DineauraApplication.class)
                .run("--server.address=127.0.0.1", "--server.port=0", "--app.jwt.secret=" + JWT_KEY,
                        "--spring.data.mongodb.uri=mongodb://127.0.0.1:" + mongoPort + "/" + DATABASE);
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
    void ownerCreatesInVerifiedTenantAndQuotaUsesRealCount() throws Exception {
        Fixture a = fixture(3);
        Fixture b = fixture(3);
        branch(a, "A1", false);
        branch(a, "A2", true);
        branch(b, "B1", true);
        mongo.updateFirst(query(where("id").is(a.id())), Update.update("numberOfBranches", 99), Restaurant.class);
        String otherId = new ObjectId().toHexString();
        var input = fields("A3");
        input.putAll(Map.of("restaurantId", b.id(), "_id", otherId, "managerIds", List.of(b.owner().getId()),
                "branchId", otherId, "userId", b.owner().getId(), "isSeed", true, "isDeleted", true,
                "isActive", false, "createdAt", "2000-01-01T00:00:00Z", "updatedAt", "2000-01-01T00:00:00Z"));

        JsonNode created = ok(send("POST", BASE, a.owner(), JSON.writeValueAsString(input)), 201);
        assertThat(created.path("restaurantId").asText()).isEqualTo(a.id());
        assertThat(created.path("_id").asText()).isEqualTo(created.path("id").asText()).isNotEqualTo(otherId);
        assertThat(created.path("managerIds").isEmpty()).isTrue();
        assertThat(created.path("isActive").asBoolean()).isTrue();
        assertThat(created.path("isDeleted").asBoolean()).isFalse();
        assertThat(created.path("isSeed").asBoolean()).isFalse();
        assertThat(created.path("createdAt").asText()).isNotBlank().doesNotStartWith("2000-");
        assertThat(mongo.findById(a.id(), Restaurant.class).getNumberOfBranches()).isEqualTo(3);
        assertThat(mongo.findById(b.id(), Restaurant.class).getNumberOfBranches()).isZero();
        error(send("POST", BASE, a.owner(), payload("A4")), 409, "MAX_BRANCHES_REACHED");
    }

    @Test
    void listAndDetailReachOnlyOwnedOrAssignedBranches() throws Exception {
        Fixture a = fixture(10);
        Fixture b = fixture(10);
        User managerA = user(Role.MANAGER, a.id());
        User managerB = user(Role.MANAGER, b.id());
        Branch a1 = branch(a, "A1", false, managerA);
        Branch a2 = branch(a, "A2", true);
        Branch b1 = branch(b, "B1", true, managerB);
        assertThat(ids(ok(send("GET", BASE + "?restaurantId=" + b.id(), a.owner(), null), 200)))
                .containsExactlyInAnyOrder(a1.getId(), a2.getId());
        JsonNode managed = ok(send("GET", BASE, managerA, null), 200);
        assertThat(ids(managed)).containsExactly(a1.getId());
        assertThat(managed.get(0).path("managerIds").get(0).path("_id").asText()).isEqualTo(managerA.getId());
        assertThat(ids(ok(send("GET", BASE, managerB, null), 200))).containsExactly(b1.getId());
        assertThat(ok(send("GET", BASE + a1.getId(), a.owner(), null), 200).path("isActive").asBoolean()).isFalse();
        ok(send("GET", BASE + a1.getId(), managerA, null), 200);
        error(send("GET", BASE + a2.getId(), managerA, null), 404, "BRANCH_NOT_FOUND");
        error(send("GET", BASE + b1.getId(), a.owner(), null), 404, "BRANCH_NOT_FOUND");
        error(send("GET", BASE + "bad", a.owner(), null), 400, "INVALID_ID");
    }

    @Test
    void updatesOnlyPermittedFieldsAndPreservesSecrets() throws Exception {
        Fixture a = fixture(10);
        Fixture b = fixture(10);
        User manager = user(Role.MANAGER, a.id());
        Branch a1 = branch(a, "A1", true, manager);
        Branch a2 = branch(a, "A2", true);
        var bank = new com.dineaura.common.BankAccount();
        bank.setBankName("Bank A");
        bank.setCassoSecretToken("sensitive-token");
        bank.setBankPin("sensitive-pin");
        bank.setIv("sensitive-iv");
        bank.setAuthTag("sensitive-tag");
        a1.setCustomBankAccount(bank);
        mongo.save(a1);

        JsonNode update = ok(send("PUT", BASE + a1.getId(), a.owner(), """
                {"name":"Renamed","customBankAccount":{"accountName":"DineAura","accountNumber":"12345",
                "bankPin":"tampered"},"restaurantId":"%s","managerIds":[],"isDeleted":true,"isActive":false}
                """.formatted(b.id())), 200);
        assertThat(update.path("name").asText()).isEqualTo("Renamed");
        assertThat(update.path("restaurantId").asText()).isEqualTo(a.id());
        assertThat(update.path("managerIds").get(0).asText()).isEqualTo(manager.getId());
        assertThat(update.path("isDeleted").asBoolean()).isFalse();
        assertThat(update.path("isActive").asBoolean()).isTrue();
        assertThat(update.path("customBankAccount").toString()).isEqualTo(
                "{\"bankName\":\"Bank A\",\"accountName\":\"DineAura\"}");
        assertThat(mongo.findById(a1.getId(), Branch.class).getCustomBankAccount().getBankPin())
                .isEqualTo("sensitive-pin");
        for (String route : List.of(BASE, BASE + a1.getId())) {
            assertThat(send("GET", route, manager, null).body()).doesNotContain("cassoSecretToken", "bankPin",
                    "\"iv\"", "authTag", "accountNumber", "sensitive-");
        }
        assertThat(ok(send("PUT", BASE + a1.getId(), manager, "{\"phone\":\"0901234567\"}"), 200)
                .path("phone").asText()).isEqualTo("0901234567");
        error(send("PUT", BASE + a1.getId(), manager, "{\"customBankAccount\":{\"bankName\":\"Other\"}}"),
                403, "FORBIDDEN");
        error(send("PUT", BASE + a2.getId(), manager, "{\"name\":\"Other\"}"), 404, "BRANCH_NOT_FOUND");
    }

    @Test
    void softDeleteChecksTenantAndRelatedRecordsAndHidesDeletedBranches() throws Exception {
        Fixture a = fixture(10);
        Fixture b = fixture(10);
        User manager = user(Role.MANAGER, a.id());
        Branch a1 = branch(a, "A1", false, manager);
        Branch a2 = branch(a, "A2", true);
        Branch b1 = branch(b, "B1", true);
        Room room = new Room();
        room.setName("Room A");
        room.setRestaurantId(a.id());
        room.setBranchId(a2.getId());
        mongo.insert(room);
        Table table = new Table();
        table.setRestaurantId(a.id());
        table.setBranchId(a2.getId());
        table.setRoomId(room.getId());
        mongo.insert(table);
        error(send("DELETE", BASE + a1.getId(), manager, null), 403, "FORBIDDEN");
        error(send("DELETE", BASE + b1.getId(), a.owner(), null), 404, "BRANCH_NOT_FOUND");
        error(send("DELETE", BASE + a2.getId(), a.owner(), null), 409, "BRANCH_HAS_DEPENDENCIES");
        assertThat(mongo.findById(room.getId(), Room.class)).isNotNull();
        assertThat(mongo.findById(table.getId(), Table.class)).isNotNull();
        mongo.remove(room);
        error(send("DELETE", BASE + a2.getId(), a.owner(), null), 409, "BRANCH_HAS_DEPENDENCIES");

        ok(send("DELETE", BASE + a1.getId(), a.owner(), null), 200);
        Branch deleted = mongo.findById(a1.getId(), Branch.class);
        assertThat(deleted.getIsDeleted()).isTrue();
        assertThat(deleted.getIsActive()).isFalse();
        assertThat(mongo.findById(a.id(), Restaurant.class).getNumberOfBranches()).isEqualTo(1);
        assertThat(mongo.findById(b1.getId(), Branch.class).getIsDeleted()).isFalse();
        error(send("DELETE", BASE + a1.getId(), a.owner(), null), 404, "BRANCH_NOT_FOUND");
        error(send("GET", BASE + a1.getId(), a.owner(), null), 404, "BRANCH_NOT_FOUND");
    }

    @Test
    void statusChangesAreScopedAndKeepTheBranchAndItsQuotaSlot() throws Exception {
        Fixture a = fixture(1);
        Fixture b = fixture(1);
        Branch a1 = branch(a, "A1", true);
        Branch b1 = branch(b, "B1", true);
        String status = BASE + a1.getId() + "/status";
        error(send("PUT", status, a.owner(), "{\"isActive\":\"false\"}"), 400, "BAD_REQUEST");
        error(send("PUT", BASE + b1.getId() + "/status", a.owner(), "{\"isActive\":false}"),
                404, "BRANCH_NOT_FOUND");
        ok(send("PUT", status, a.owner(), "{\"isActive\":false,\"isDeleted\":true}"), 200);
        Branch disabled = mongo.findById(a1.getId(), Branch.class);
        assertThat(disabled.getIsActive()).isFalse();
        assertThat(disabled.getIsDeleted()).isFalse();
        error(send("POST", BASE, a.owner(), payload("Still full")), 409, "MAX_BRANCHES_REACHED");
        ok(send("PUT", status, a.owner(), "{\"isActive\":true}"), 200);
        ok(send("PUT", status, a.owner(), "{\"isActive\":true}"), 200);
        assertThat(mongo.findById(a1.getId(), Branch.class).getIsActive()).isTrue();
        assertThat(mongo.findById(a.id(), Restaurant.class).getNumberOfBranches()).isEqualTo(1);
    }

    @Test
    void assignmentIsAtomicAndOneManagerCanBeAssignedToMultipleBranches() throws Exception {
        Fixture a = fixture(10);
        Fixture b = fixture(10);
        Branch a1 = branch(a, "A1", true);
        Branch a2 = branch(a, "A2", true);
        Branch b1 = branch(b, "B1", true);
        User manager = user(Role.MANAGER, a.id());
        User foreign = user(Role.MANAGER, b.id());
        User staff = user(Role.STAFF, a.id());
        User banned = user(Role.MANAGER, a.id());
        banned.setStatus(User.STATUS_BANNED);
        mongo.save(banned);
        String route = BASE + "managers";
        for (User forbidden : List.of(foreign, staff, banned)) {
            error(send("POST", route, a.owner(), assignment(a1, forbidden)), 403, "FORBIDDEN");
        }
        error(send("POST", route, a.owner(), assignment(b1, manager)), 404, "BRANCH_NOT_FOUND");
        error(send("POST", route, a.owner(), "{\"branchId\":\"BAD\",\"managerId\":\"BAD\"}"), 400, "INVALID_ID");
        var one = HTTP.sendAsync(request(app, "POST", route, a.owner(), assignment(a1, manager)),
                HttpResponse.BodyHandlers.ofString());
        var two = HTTP.sendAsync(request(app, "POST", route, a.owner(), assignment(a1, manager)),
                HttpResponse.BodyHandlers.ofString());
        assertThat(List.of(one.join().statusCode(), two.join().statusCode())).containsExactlyInAnyOrder(200, 409);
        ok(send("POST", route, a.owner(), assignment(a2, manager)), 200);
        assertThat(mongo.findById(a1.getId(), Branch.class).getManagerIds()).containsExactly(manager.getId());
        assertThat(mongo.findById(manager.getId(), User.class).getBranchId()).isNull();
        assertThat(ids(ok(send("GET", BASE, manager, null), 200))).containsExactlyInAnyOrder(a1.getId(), a2.getId());
    }

    @Test
    void rejectsMissingExpiredAndUnentitledSubscriptionsAndLockedRestaurants() throws Exception {
        Fixture a = fixture(4);
        String body = payload("New branch");
        mongo.updateFirst(query(where("id").is(a.id())), Update.update("subscriptionExpireTime",
                Instant.now().minusSeconds(60)), Restaurant.class);
        error(send("POST", BASE, a.owner(), body), 409, "SUBSCRIPTION_EXPIRED");
        mongo.updateFirst(query(where("id").is(a.id())), Update.update("subscriptionExpireTime",
                Instant.now().plusSeconds(600)), Restaurant.class);
        mongo.updateFirst(query(where("_id").is(a.plan())), Update.update("allowedRightKeys", List.of()), "subscriptions");
        error(send("POST", BASE, a.owner(), body), 403, "FORBIDDEN");
        mongo.updateFirst(query(where("_id").is(a.plan())), Update.update("allowedRightKeys", List.of("manage_branch"))
                .set("numberOfBranch", 1.5), "subscriptions");
        error(send("POST", BASE, a.owner(), body), 409, "SUBSCRIPTION_INVALID");
        mongo.remove(query(where("_id").is(a.plan())), "subscriptions");
        error(send("POST", BASE, a.owner(), body), 409, "SUBSCRIPTION_NOT_FOUND");
        mongo.updateFirst(query(where("id").is(a.id())), Update.update("status", RestaurantStatus.inactive), Restaurant.class);
        error(send("POST", BASE, a.owner(), body), 409, "RESTAURANT_INACTIVE");
        assertThat(mongo.count(query(where("restaurantId").is(a.id())), Branch.class)).isZero();
    }

    @Test
    void simultaneousCreatesAcrossInstancesCannotOverrunPlan() throws Exception {
        Fixture a = fixture(4);
        branch(a, "First", false);
        try (var second = startApplication()) {
            List<CompletableFuture<HttpResponse<String>>> responses = new ArrayList<>();
            for (int attempt = 0; attempt < 12; attempt++) {
                var instance = attempt % 2 == 0 ? app : second;
                responses.add(HTTP.sendAsync(request(instance, "POST", BASE, a.owner(), payload("Race " + attempt)),
                        HttpResponse.BodyHandlers.ofString()));
            }
            List<HttpResponse<String>> results = responses.stream().map(CompletableFuture::join).toList();
            assertThat(results.stream().filter(result -> result.statusCode() == 201)).hasSize(3);
            for (var result : results) {
                if (result.statusCode() != 201) error(result, 409, "MAX_BRANCHES_REACHED");
            }
        }
        assertThat(mongo.count(query(where("restaurantId").is(a.id())), Branch.class)).isEqualTo(4);
        assertThat(mongo.findById(a.id(), Restaurant.class).getNumberOfBranches()).isEqualTo(4);
    }

    @Test
    void validatesRequestsAndEnforcesJwtAndRoleRestrictions() throws Exception {
        Fixture a = fixture(10);
        User manager = user(Role.MANAGER, a.id());
        Branch branch = branch(a, "A1", true, manager);
        error(send("GET", BASE, null, null), 401, "NOT_LOGGED_IN");
        for (Role role : List.of(Role.STAFF, Role.KDS, Role.ADMIN)) {
            error(send("GET", BASE, user(role, a.id()), null), 403, "FORBIDDEN");
        }
        error(send("POST", BASE, manager, payload("Forbidden")), 403, "FORBIDDEN");
        error(send("PUT", BASE + branch.getId() + "/status", manager, "{\"isActive\":false}"), 403, "FORBIDDEN");
        error(send("POST", BASE, a.owner(), "{}"), 400, "VALIDATION_ERROR");
        error(send("POST", BASE, a.owner(), payload("A1")), 409, "DUPLICATE_BRANCH");
        error(send("POST", BASE, a.owner(), payload("Good").replace("0901234567", "bad")), 400, "VALIDATION_ERROR");
        error(send("POST", BASE, a.owner(), payload("Good").replace("18:00", "24:00")), 400, "VALIDATION_ERROR");
        error(send("PUT", BASE + branch.getId(), a.owner(), "{\"name\":123}"), 400, "BAD_REQUEST");
    }

    @Test
    void ownerCanKeepOrRenameTheBranchButCannotTakeAnExistingName() throws Exception {
        Fixture a = fixture(4);
        branch(a, "Hanoi", true);
        Branch danang = branch(a, "Danang", true);
        String route = BASE + danang.getId();

        assertThat(ok(send("PUT", route, a.owner(), nameChange("Danang")), 200).path("name").asText())
                .isEqualTo("Danang");
        var conflict = send("PUT", route, a.owner(), nameChange("  Hanoi  "));
        error(conflict, 409, "DUPLICATE_BRANCH");
        assertThat(JSON.readTree(conflict.body()).path("message").asText()).isEqualTo("A branch already has this name.");
        assertThat(mongo.findById(danang.getId(), Branch.class).getName()).isEqualTo("Danang");
        assertThat(ok(send("PUT", route, a.owner(), nameChange("  Hue  ")), 200).path("name").asText())
                .isEqualTo("Hue");
        assertThat(ok(send("PUT", route, a.owner(), "{\"phone\":\"0909999999\"}"), 200).path("name").asText())
                .isEqualTo("Hue");
        assertThat(ok(send("PUT", route, a.owner(), nameChange("hanoi")), 200).path("name").asText())
                .isEqualTo("hanoi");
    }

    @Test
    void aNameInAnotherRestaurantDoesNotBlockCreateOrRename() throws Exception {
        Fixture a = fixture(4);
        Fixture b = fixture(4);
        branch(a, "Hanoi", true);
        Branch danang = branch(a, "Danang", true);
        branch(b, "Hue", true);

        assertThat(ok(send("POST", BASE, b.owner(), payload("Hanoi")), 201).path("name").asText())
                .isEqualTo("Hanoi");
        assertThat(ok(send("PUT", BASE + danang.getId(), a.owner(), nameChange("Hue")), 200).path("name").asText())
                .isEqualTo("Hue");
    }

    @Test
    void softDeletedBranchStillReservesItsNameForCreateAndRename() throws Exception {
        Fixture a = fixture(4);
        Branch archived = branch(a, "Archived", false);
        Branch current = branch(a, "Current", true);
        ok(send("DELETE", BASE + archived.getId(), a.owner(), null), 200);
        assertThat(mongo.findById(archived.getId(), Branch.class).getIsDeleted()).isTrue();

        error(send("POST", BASE, a.owner(), payload("Archived")), 409, "DUPLICATE_BRANCH");
        error(send("PUT", BASE + current.getId(), a.owner(), nameChange("Archived")), 409, "DUPLICATE_BRANCH");
        assertThat(mongo.findById(current.getId(), Branch.class).getName()).isEqualTo("Current");
    }

    @Test
    void managerChecksTheEntireRestaurantForNameConflictsButCanOnlyUpdateAssignedBranches() throws Exception {
        Fixture a = fixture(4);
        Fixture b = fixture(4);
        User manager = user(Role.MANAGER, a.id());
        Branch assigned = branch(a, "Assigned", true, manager);
        Branch unassigned = branch(a, "Unassigned", true);
        Branch foreign = branch(b, "Foreign", true);

        error(send("PUT", BASE + assigned.getId(), manager, nameChange("Unassigned")), 409, "DUPLICATE_BRANCH");
        error(send("PUT", BASE + unassigned.getId(), manager, nameChange("Assigned")), 404, "BRANCH_NOT_FOUND");
        error(send("PUT", BASE + foreign.getId(), manager, nameChange("Assigned")), 404, "BRANCH_NOT_FOUND");
        assertThat(ok(send("PUT", BASE + assigned.getId(), manager, nameChange("Available")), 200).path("name").asText())
                .isEqualTo("Available");
        assertThat(mongo.findById(unassigned.getId(), Branch.class).getName()).isEqualTo("Unassigned");
        assertThat(mongo.findById(foreign.getId(), Branch.class).getName()).isEqualTo("Foreign");
    }

    @Test
    void existingDuplicateRecordsCanKeepTheirNamesDuringAnUpdate() throws Exception {
        Fixture a = fixture(4);
        branch(a, "Legacy", true);
        Branch legacy = branch(a, "Legacy", true);
        assertThat(mongo.count(query(where("restaurantId").is(a.id()).and("name").is("Legacy")), Branch.class))
                .isEqualTo(2);

        var updated = ok(send("PUT", BASE + legacy.getId(), a.owner(),
                "{\"name\":\"Legacy\",\"phone\":\"0909999999\"}"), 200);
        assertThat(updated.path("name").asText()).isEqualTo("Legacy");
        assertThat(updated.path("phone").asText()).isEqualTo("0909999999");
    }

    @Test
    void simultaneousRenamesAcrossInstancesCannotTakeTheSameName() throws Exception {
        Fixture a = fixture(4);
        Branch first = branch(a, "First", true);
        Branch second = branch(a, "Second", true);
        String update = nameChange("Hue");
        try (var other = startApplication()) {
            var renameFirst = HTTP.sendAsync(request(app, "PUT", BASE + first.getId(), a.owner(), update),
                    HttpResponse.BodyHandlers.ofString());
            var renameSecond = HTTP.sendAsync(request(other, "PUT", BASE + second.getId(), a.owner(), update),
                    HttpResponse.BodyHandlers.ofString());
            var results = List.of(renameFirst.get(20, TimeUnit.SECONDS), renameSecond.get(20, TimeUnit.SECONDS));
            assertThat(results).extracting(HttpResponse::statusCode).containsExactlyInAnyOrder(200, 409);
            error(results.stream().filter(result -> result.statusCode() == 409).findFirst().orElseThrow(),
                    409, "DUPLICATE_BRANCH");
        }
        assertThat(mongo.count(query(where("restaurantId").is(a.id()).and("name").is("Hue")), Branch.class))
                .isEqualTo(1);
    }

    @Test
    void simultaneousCreateAndRenameAcrossInstancesCannotTakeTheSameName() throws Exception {
        Fixture a = fixture(4);
        Branch current = branch(a, "Current", true);
        try (var other = startApplication()) {
            var create = HTTP.sendAsync(request(app, "POST", BASE, a.owner(), payload("Hue")),
                    HttpResponse.BodyHandlers.ofString());
            var rename = HTTP.sendAsync(request(other, "PUT", BASE + current.getId(), a.owner(), nameChange("Hue")),
                    HttpResponse.BodyHandlers.ofString());
            var created = create.get(20, TimeUnit.SECONDS);
            var renamed = rename.get(20, TimeUnit.SECONDS);
            if (created.statusCode() == 201) {
                ok(created, 201);
                error(renamed, 409, "DUPLICATE_BRANCH");
            } else {
                error(created, 409, "DUPLICATE_BRANCH");
                ok(renamed, 200);
            }
        }
        assertThat(mongo.count(query(where("restaurantId").is(a.id()).and("name").is("Hue")), Branch.class))
                .isEqualTo(1);
    }

    @Test
    void renameWaitsForTheRestaurantLeaseAndCanRetryAfterRelease() throws Exception {
        Fixture a = fixture(4);
        Branch current = branch(a, "Current", true);
        String route = BASE + current.getId();
        var mutations = app.getBean(BranchMutationLock.class);

        try (var lease = mutations.acquire(a.id())) {
            assertThat(ok(send("PUT", route, a.owner(), "{\"phone\":\"0909999999\"}"), 200).path("name").asText())
                    .isEqualTo("Current");
            error(send("PUT", route, a.owner(), nameChange("Hue")), 409, "BRANCH_MUTATION_BUSY");
            assertThat(mongo.findById(current.getId(), Branch.class).getName()).isEqualTo("Current");
            assertThat(mongo.getCollection("branch_mutation_locks").countDocuments(
                    new Document("_id", new ObjectId(a.id())))).isEqualTo(1);
        }

        assertThat(ok(send("PUT", route, a.owner(), nameChange("Hue")), 200).path("name").asText())
                .isEqualTo("Hue");
    }

    @Test
    void branchCreateReclaimsExpiredLeasesAndAbandonedLegacyLocks() throws Exception {
        for (boolean legacy : List.of(false, true)) {
            Fixture tenant = fixture(4);
            ObjectId id = new ObjectId(tenant.id());
            var locks = mongo.getCollection(BranchMutationLock.COLLECTION);
            var abandoned = new Document("_id", id).append("token", new ObjectId())
                    .append("acquiredAt", Date.from(Instant.now().minus(Duration.ofMinutes(10))));
            if (!legacy) {
                abandoned.append("expiresAt", Date.from(Instant.now().minusSeconds(1)));
            }
            locks.insertOne(abandoned);

            ok(send("POST", BASE, tenant.owner(), payload("Recovered branch")), 201);
            assertThat(locks.countDocuments(new Document("_id", id))).isZero();
        }
    }

    @Test
    void renewsLiveLeaseAndRejectsThePreviousOwnerAfterTakeover() throws Exception {
        ObjectId id = new ObjectId();
        var lookup = new Document("_id", id);
        var locks = mongo.getCollection(BranchMutationLock.COLLECTION);
        var fastRenewals = new BranchMutationLock(mongo, Duration.ofSeconds(30), Duration.ofMillis(50));
        try (var old = fastRenewals.acquire(id.toHexString())) {
            Date initial = locks.find(lookup).first().getDate("expiresAt");
            Date current = initial;
            long deadline = System.nanoTime() + Duration.ofSeconds(4).toNanos();
            while (!current.after(initial) && System.nanoTime() < deadline) {
                Thread.sleep(25);
                current = locks.find(lookup).first().getDate("expiresAt");
            }
            assertThat(current).isAfter(initial);

            locks.updateOne(lookup, new Document("$set", new Document("expiresAt", new Date(0))));
            var mutations = app.getBean(BranchMutationLock.class);
            try (var replacement = mutations.acquire(id.toHexString())) {
                ObjectId newToken = locks.find(lookup).first().getObjectId("token");
                assertThatThrownBy(old::checkpoint).isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo("BRANCH_MUTATION_BUSY"));
                old.close();
                assertThat(locks.find(lookup).first().getObjectId("token")).isEqualTo(newToken);
                replacement.checkpoint();
            }
        } finally {
            fastRenewals.stopRenewals();
        }
    }

    @Test
    void openApiDocumentsAllSevenOperations() throws Exception {
        var response = send("GET", "/api-docs", null, null);
        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode paths = JSON.readTree(response.body()).path("paths");
        var operations = Map.of(BASE, List.of("get", "post"), BASE + "{id}", List.of("get", "put", "delete"),
                BASE + "managers", List.of("post"), BASE + "{id}/status", List.of("put"));
        operations.forEach((path, methods) -> methods.forEach(method -> {
            JsonNode operation = paths.path(path).path(method);
            assertThat(operation.path("security").get(0).has("bearerAuth")).isTrue();
            var responses = operation.path("responses");
            var success = responses.path(BASE.equals(path) && "post".equals(method) ? "201" : "200");
            assertThat(success.path("content").path("application/json").has("schema")).isTrue();
            assertThat(responses.has("401")).isTrue();
            assertThat(responses.has("409")).isTrue();
            if ("post".equals(method) || "put".equals(method)) {
                assertThat(operation.path("requestBody").path("content").path("application/json").has("schema"))
                        .isTrue();
            }
        }));
        for (var operation : List.of(paths.path(BASE).path("post"), paths.path(BASE + "{id}").path("put"))) {
            var example = operation.path("responses").path("409").path("content").path("application/json")
                    .path("examples").path("DUPLICATE_BRANCH").path("value");
            assertThat(example.path("errorCode").asText()).isEqualTo("DUPLICATE_BRANCH");
        }
    }

    private record Fixture(String id, User owner, ObjectId plan) {}

    private static Fixture fixture(int limit) {
        User owner = user(Role.OWNER, null);
        ObjectId plan = new ObjectId();
        mongo.insert(new Document("_id", plan).append("numberOfBranch", limit * 1.0)
                .append("allowedRightKeys", List.of("manage_branch")), "subscriptions");
        Restaurant restaurant = new Restaurant();
        restaurant.setId(new ObjectId().toHexString());
        restaurant.setOwnerId(owner.getId());
        restaurant.setName("Restaurant " + restaurant.getId());
        restaurant.setSubscriptionId(plan.toHexString());
        restaurant.setSubscriptionExpireTime(Instant.now().plusSeconds(3600));
        mongo.insert(restaurant);
        owner.setRestaurantId(restaurant.getId());
        mongo.save(owner);
        return new Fixture(restaurant.getId(), owner, plan);
    }

    private static User user(Role role, String restaurantId) {
        User user = new User();
        user.setEmail(new ObjectId().toHexString() + "@example.test");
        user.setName(role.name());
        user.setRole(role);
        user.setRestaurantId(restaurantId);
        return mongo.insert(user);
    }

    private static Branch branch(Fixture fixture, String name, boolean active, User... managers) {
        Branch branch = new Branch();
        branch.setName(name);
        branch.setRestaurantId(fixture.id());
        branch.setIsActive(active);
        branch.setManagerIds(java.util.Arrays.stream(managers).map(User::getId).toList());
        return mongo.insert(branch);
    }

    private static String assignment(Branch branch, User manager) {
        return "{\"branchId\":\"%s\",\"managerId\":\"%s\"}".formatted(branch.getId(), manager.getId());
    }

    private static Map<String, Object> fields(String name) throws Exception {
        return JSON.readValue(payload(name), new TypeReference<>() {});
    }

    private static String payload(String name) {
        return """
                {"name":"%s","address":"18 Nguyen Hue","phone":"0901234567","openningHours":%s}
                """.formatted(name, HOURS);
    }

    private static String nameChange(String name) throws Exception {
        return JSON.writeValueAsString(Map.of("name", name));
    }

    private static List<String> ids(JsonNode data) {
        List<String> ids = new ArrayList<>();
        data.forEach(item -> ids.add(item.path("id").asText()));
        return ids;
    }

    private static HttpRequest request(ServletWebServerApplicationContext instance, String method, String path,
            User user, String body) {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + instance.getWebServer().getPort() + path))
                .timeout(Duration.ofSeconds(20));
        if (user != null) builder.header("Authorization", "Bearer " + jwt.accessToken(user));
        if (body != null) builder.header("Content-Type", "application/json");
        return builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body)).build();
    }

    private static HttpResponse<String> send(String method, String path, User user, String body) throws Exception {
        return HTTP.send(request(app, method, path, user, body), HttpResponse.BodyHandlers.ofString());
    }

    private static JsonNode ok(HttpResponse<String> response, int status) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        JsonNode body = JSON.readTree(response.body());
        assertThat(body.path("code").asInt()).isEqualTo(status);
        assertThat(body.path("success").asBoolean()).isTrue();
        return body.path("data");
    }

    private static void error(HttpResponse<String> response, int status, String errorCode) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        JsonNode body = JSON.readTree(response.body());
        assertThat(body.path("code").asInt()).isEqualTo(status);
        assertThat(body.path("errorCode").asText()).isEqualTo(errorCode);
    }
}
