package com.dineaura.branch;

import com.dineaura.DineauraApplication;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantStatus;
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
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@EnabledIfEnvironmentVariable(named = "DINEAURA_TEST_MONGOD", matches = ".+")
class BranchStaffIntegrationTest {
    private static final String DATABASE = "dineaura_branch_staff_test";
    private static final String JWT_KEY = "dineaura-branch-staff-integration-signing-key";
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ObjectMapper JSON = new ObjectMapper();

    @TempDir(cleanup = CleanupMode.NEVER)
    static Path data;
    private static Process mongod;
    private static ServletWebServerApplicationContext app;
    private static MongoTemplate mongo;
    private static JwtService jwt;
    private static PasswordEncoder passwordEncoder;
    private static URI base;

    @BeforeAll
    static void start() throws Exception {
        int mongoPort;
        try (var socket = new ServerSocket(0)) {
            mongoPort = socket.getLocalPort();
        }
        mongod = new ProcessBuilder(System.getenv("DINEAURA_TEST_MONGOD"), "--dbpath", data.toString(),
                "--bind_ip", "127.0.0.1", "--port", Integer.toString(mongoPort))
                .redirectErrorStream(true).redirectOutput(data.resolve("mongod.log").toFile()).start();
        app = (ServletWebServerApplicationContext) new SpringApplicationBuilder(DineauraApplication.class)
                .run("--server.address=127.0.0.1", "--server.port=0",
                        "--app.jwt.secret=" + JWT_KEY,
                        "--spring.data.mongodb.uri=mongodb://127.0.0.1:" + mongoPort + "/" + DATABASE);
        mongo = app.getBean(MongoTemplate.class);
        assertThat(mongo.getDb().getName()).isEqualTo(DATABASE);
        mongo.executeCommand(new Document("ping", 1));
        jwt = app.getBean(JwtService.class);
        passwordEncoder = app.getBean(PasswordEncoder.class);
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
    void listFilterSearchAndTenantIsolation() throws Exception {
        // TEST 01 - TEST 06
        Fixture tenantA = fixture("TenantA");
        Fixture tenantB = fixture("TenantB");
        Branch branchA = branch(tenantA, "A-Main");
        Branch branchB = branch(tenantB, "B-Main");

        String mgrJson = createAccount(branchA.getId(), tenantA.owner(), "Tran Quan Ly", "mgr.list@test.vn", "Pass1234", "0901112222", "MANAGER");
        String mgr2Json = createAccount(branchA.getId(), tenantA.owner(), "Pham Quan Ly Hai", "mgr2.list@test.vn", "Pass1234", "0901112233", "MANAGER");
        String staffJson = createAccount(branchA.getId(), tenantA.owner(), "Nguyen Nhan Vien", "staff.list@test.vn", "Pass1234", "0903334444", "STAFF");
        createAccount(branchA.getId(), tenantA.owner(), "Le Bep Truong", "kds.list@test.vn", "Pass1234", "0905556666", "KDS");
        createAccount(branchB.getId(), tenantB.owner(), "Other Tenant Staff", "other.b@test.vn", "Pass1234", "0907778888", "STAFF");

        String mgrId = JSON.readTree(mgrJson).path("data").path("userId").asText();
        String mgr2Id = JSON.readTree(mgr2Json).path("data").path("userId").asText();
        String staffId = JSON.readTree(staffJson).path("data").path("userId").asText();
        User mgrUser = mongo.findById(mgrId, User.class);

        // Lock staff so we can test status filter
        ok(send("PATCH", "/api/branches/" + branchA.getId() + "/staff/" + staffId + "/status",
                tenantA.owner(), "{\"accountStatus\":\"INACTIVE\"}"), 200);

        // TEST 01: Owner lists staff (includes multiple managers assigned to the same branch)
        var ownerListResp = send("GET", "/api/branches/" + branchA.getId() + "/staff", tenantA.owner(), null);
        assertThat(ownerListResp.body()).doesNotContain("password", "$2a$", "$2b$", "Pass1234");
        JsonNode ownerList = root(ownerListResp, 200);
        assertThat(ownerList.path("total").asInt()).isEqualTo(4);
        assertThat(ownerList.path("data")).hasSize(4);

        JsonNode managersOnly = root(send("GET", "/api/branches/" + branchA.getId() + "/staff?role=MANAGER", tenantA.owner(), null), 200);
        assertThat(managersOnly.path("total").asInt()).isEqualTo(2);
        assertThat(managersOnly.path("data")).extracting(node -> node.path("userId").asText())
                .containsExactlyInAnyOrder(mgrId, mgr2Id);

        // TEST 02: Assigned Manager lists staff
        JsonNode mgrList = root(send("GET", "/api/branches/" + branchA.getId() + "/staff", mgrUser, null), 200);
        assertThat(mgrList.path("total").asInt()).isEqualTo(4);

        // TEST 03: Filter by role
        JsonNode kdsOnly = root(send("GET", "/api/branches/" + branchA.getId() + "/staff?role=KDS", tenantA.owner(), null), 200);
        assertThat(kdsOnly.path("total").asInt()).isEqualTo(1);
        assertThat(kdsOnly.path("data").get(0).path("email").asText()).isEqualTo("kds.list@test.vn");

        // TEST 04: Filter by status strictly distinguishes ACTIVE, INACTIVE, and BANNED (rejects non-WF1 LOCKED)
        User bannedKds = rawUser(tenantA.id(), branchA.getId(), "banned.list@test.vn", "Pass1234", "Banned KDS", Role.KDS, User.STATUS_BANNED);
        JsonNode inactiveOnly = root(send("GET", "/api/branches/" + branchA.getId() + "/staff?status=INACTIVE", tenantA.owner(), null), 200);
        assertThat(inactiveOnly.path("total").asInt()).isEqualTo(1);
        assertThat(inactiveOnly.path("data").get(0).path("userId").asText()).isEqualTo(staffId);

        JsonNode bannedOnly = root(send("GET", "/api/branches/" + branchA.getId() + "/staff?status=BANNED", tenantA.owner(), null), 200);
        assertThat(bannedOnly.path("total").asInt()).isEqualTo(1);
        assertThat(bannedOnly.path("data").get(0).path("userId").asText()).isEqualTo(bannedKds.getId());
        assertThat(bannedOnly.path("data").get(0).path("accountStatus").asText()).isEqualTo("BANNED");

        error(send("GET", "/api/branches/" + branchA.getId() + "/staff?status=LOCKED", tenantA.owner(), null), 400, "INVALID_STATUS");

        // TEST 05: Search by name / email / phone
        JsonNode byName = root(send("GET", "/api/branches/" + branchA.getId() + "/staff?search=bep", tenantA.owner(), null), 200);
        assertThat(byName.path("total").asInt()).isEqualTo(1);
        assertThat(byName.path("data").get(0).path("role").asText()).isEqualTo("KDS");

        JsonNode byEmail = root(send("GET", "/api/branches/" + branchA.getId() + "/staff?keyword=staff.list@", tenantA.owner(), null), 200);
        assertThat(byEmail.path("total").asInt()).isEqualTo(1);
        assertThat(byEmail.path("data").get(0).path("userId").asText()).isEqualTo(staffId);

        // TEST 06: No cross-tenant data leakage
        for (JsonNode item : ownerList.path("data")) {
            assertThat(item.path("restaurantId").asText()).isEqualTo(tenantA.id());
            assertThat(item.path("email").asText()).isNotEqualTo("other.b@test.vn");
        }
        error(send("GET", "/api/branches/" + branchB.getId() + "/staff", tenantA.owner(), null), 404, "BRANCH_NOT_FOUND");
    }

    @Test
    void createManagerStaffKdsValidationsAndWf1Login() throws Exception {
        // TEST 07 - TEST 14
        Fixture tenantA = fixture("CreateA");
        Fixture tenantB = fixture("CreateB");
        Branch branchA = branch(tenantA, "Create-A");
        Branch branchB = branch(tenantB, "Create-B");

        // TEST 07: Create valid Manager (forged ownerId/restaurantId/passwordHash ignored)
        String mgrRespBody = createAccountRaw(branchA.getId(), tenantA.owner(), """
                {"fullName":"Manager One","email":"MGR.Create@Test.VN","password":"MgrPass123","phone":"0901000001",
                 "role":"MANAGER","ownerId":"%s","restaurantId":"%s","passwordHash":"fake-hash","status":"banned"}
                """.formatted(tenantB.owner().getId(), tenantB.id()));
        JsonNode mgrData = JSON.readTree(mgrRespBody).path("data");
        assertThat(mgrData.path("role").asText()).isEqualTo("MANAGER");
        assertThat(mgrData.path("email").asText()).isEqualTo("mgr.create@test.vn");
        assertThat(mgrData.path("restaurantId").asText()).isEqualTo(tenantA.id());
        assertThat(mgrData.path("accountStatus").asText()).isEqualTo("ACTIVE");
        assertThat(mgrData.path("assignmentStatus").asText()).isEqualTo("ACTIVE");
        assertThat(mgrRespBody).doesNotContain("MgrPass123", "$2a$", "$2b$");

        User dbMgr = mongo.findById(mgrData.path("userId").asText(), User.class);
        assertThat(dbMgr.getBranchId()).isNull();
        assertThat(passwordEncoder.matches("MgrPass123", dbMgr.getPassword())).isTrue();
        assertThat(mongo.findById(branchA.getId(), Branch.class).getManagerIds()).contains(dbMgr.getId());

        // Verify newly created Manager can authenticate via WF1 /auth/login
        var loginRes = send("POST", "/auth/login", (String) null,
                "{\"email\":\"mgr.create@test.vn\",\"password\":\"MgrPass123\"}");
        assertThat(loginRes.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(loginRes.body()).path("accessToken").asText()).isNotBlank();

        // TEST 08: Create valid Staff (by assigned Manager)
        String staffRespBody = createAccount(branchA.getId(), dbMgr, "Staff One", "staff.create@test.vn", "StaffPass123", "0901000002", "STAFF");
        String staffId = JSON.readTree(staffRespBody).path("data").path("userId").asText();
        assertThat(mongo.findById(staffId, User.class).getBranchId()).isEqualTo(branchA.getId());

        // TEST 09: Creating KDS without password is rejected (no silent lost temporary password);
        // creating with explicit password succeeds, sets isFirstLogin=true, and works with WF1 login.
        error(send("POST", "/api/branches/" + branchA.getId() + "/staff", tenantA.owner(), """
                {"fullName":"KDS No Pass","email":"kds.nopass@test.vn","role":"KDS"}
                """), 400, "VALIDATION_ERROR");
        assertThat(mongo.exists(query(where("email").is("kds.nopass@test.vn")), User.class)).isFalse();

        String kdsRespBody = createAccountRaw(branchA.getId(), tenantA.owner(), """
                {"fullName":"KDS Station 1","email":"kds.create@test.vn","password":"KdsPass123","role":"KDS"}
                """);
        assertThat(kdsRespBody).doesNotContain("KdsPass123", "$2a$", "$2b$");
        String kdsId = JSON.readTree(kdsRespBody).path("data").path("userId").asText();
        User dbKds = mongo.findById(kdsId, User.class);
        assertThat(dbKds.getRole()).isEqualTo(Role.KDS);
        assertThat(dbKds.getBranchId()).isEqualTo(branchA.getId());
        assertThat(dbKds.getIsFirstLogin()).isTrue();
        assertThat(passwordEncoder.matches("KdsPass123", dbKds.getPassword())).isTrue();
        var kdsLogin = send("POST", "/auth/login", (String) null,
                "{\"email\":\"kds.create@test.vn\",\"password\":\"KdsPass123\"}");
        assertThat(kdsLogin.statusCode()).isEqualTo(200);

        // TEST 10 & TEST 14: Duplicate email (same tenant AND cross tenant) -> 409 DUPLICATE_EMAIL
        error(send("POST", "/api/branches/" + branchA.getId() + "/staff", tenantA.owner(), """
                {"fullName":"Dup","email":"STAFF.CREATE@TEST.VN","password":"Pass1234","role":"STAFF"}
                """), 409, "DUPLICATE_EMAIL");
        error(send("POST", "/api/branches/" + branchB.getId() + "/staff", tenantB.owner(), """
                {"fullName":"Cross Dup","email":"staff.create@test.vn","password":"Pass1234","role":"STAFF"}
                """), 409, "DUPLICATE_EMAIL");
        assertThat(mongo.count(query(where("email").is("staff.create@test.vn")), User.class)).isEqualTo(1);

        // TEST 11: Invalid role
        error(send("POST", "/api/branches/" + branchA.getId() + "/staff", tenantA.owner(), """
                {"fullName":"Bad Role","email":"badrole@test.vn","password":"Pass1234","role":"OWNER"}
                """), 400, "INVALID_ROLE");
        error(send("POST", "/api/branches/" + branchA.getId() + "/staff", tenantA.owner(), """
                {"fullName":"Bad Role 2","email":"badrole2@test.vn","password":"Pass1234","role":"ADMIN"}
                """), 400, "INVALID_ROLE");

        // TEST 12: Non-existent branch
        error(send("POST", "/api/branches/" + new ObjectId().toHexString() + "/staff", tenantA.owner(), """
                {"fullName":"Ghost","email":"ghost@test.vn","password":"Pass1234","role":"STAFF"}
                """), 404, "BRANCH_NOT_FOUND");

        // TEST 13: Cannot create user in another tenant's branch
        error(send("POST", "/api/branches/" + branchB.getId() + "/staff", tenantA.owner(), """
                {"fullName":"Cross","email":"cross@test.vn","password":"Pass1234","role":"STAFF"}
                """), 404, "BRANCH_NOT_FOUND");
        assertThat(mongo.exists(query(where("email").is("cross@test.vn")), User.class)).isFalse();
    }

    @Test
    void assignmentsTransfersUpdateRemoveAndLockLifecycle() throws Exception {
        // TEST 15 - TEST 32
        Fixture tenantA = fixture("LifeA");
        Fixture tenantB = fixture("LifeB");
        Branch branch1 = branch(tenantA, "Branch-1");
        Branch branch2 = branch(tenantA, "Branch-2");
        Branch branchOther = branch(tenantB, "Other-1");

        User existingMgr = rawUser(tenantA.id(), null, "exist.mgr@test.vn", "Pass1234", "Existing Mgr", Role.MANAGER, User.STATUS_ACTIVE);
        User existingStaff = rawUser(tenantA.id(), null, "exist.staff@test.vn", "Pass1234", "Existing Staff", Role.STAFF, User.STATUS_ACTIVE);
        User existingKds = rawUser(tenantA.id(), null, "exist.kds@test.vn", "Pass1234", "Existing KDS", Role.KDS, User.STATUS_ACTIVE);
        User tenantBStaff = rawUser(tenantB.id(), null, "tenantb.staff@test.vn", "Pass1234", "Tenant B Staff", Role.STAFF, User.STATUS_ACTIVE);

        // Candidates list only shows active same-tenant eligible users
        JsonNode candidates = root(send("GET", "/api/branches/" + branch1.getId() + "/staff/candidates", tenantA.owner(), null), 200);
        assertThat(candidates.path("total").asInt()).isEqualTo(3);

        // TEST 15: Assign Manager to Branch 1 AND Branch 2 (multi-branch)
        ok(send("PUT", "/api/branches/" + branch1.getId() + "/manager", tenantA.owner(),
                "{\"managerId\":\"" + existingMgr.getId() + "\"}"), 200);
        ok(send("PUT", "/api/branches/" + branch2.getId() + "/manager", tenantA.owner(),
                "{\"managerId\":\"" + existingMgr.getId() + "\"}"), 200);
        // TEST 18: Duplicate Manager assignment -> 409 USER_ALREADY_ASSIGNED
        error(send("PUT", "/api/branches/" + branch1.getId() + "/manager", tenantA.owner(),
                "{\"managerId\":\"" + existingMgr.getId() + "\"}"), 409, "USER_ALREADY_ASSIGNED");

        // TEST 16 & TEST 17: Assign Staff & KDS to Branch 1
        ok(send("POST", "/api/branches/" + branch1.getId() + "/staff/" + existingStaff.getId() + "/assignment",
                tenantA.owner(), "{\"role\":\"STAFF\"}"), 200);
        ok(send("POST", "/api/branches/" + branch1.getId() + "/staff/" + existingKds.getId() + "/assignment",
                tenantA.owner(), "{\"role\":\"KDS\"}"), 200);

        // TEST 18: Duplicate Staff assignment -> 409 USER_ALREADY_ASSIGNED; other branch without transfer -> 409 ASSIGNMENT_CONFLICT
        error(send("POST", "/api/branches/" + branch1.getId() + "/staff/" + existingStaff.getId() + "/assignment",
                tenantA.owner(), "{}"), 409, "USER_ALREADY_ASSIGNED");
        error(send("POST", "/api/branches/" + branch2.getId() + "/staff/" + existingStaff.getId() + "/assignment",
                tenantA.owner(), "{\"transfer\":false}"), 409, "ASSIGNMENT_CONFLICT");

        // TEST 19: Cross-tenant assignment rejected
        error(send("POST", "/api/branches/" + branch1.getId() + "/staff/" + tenantBStaff.getId() + "/assignment",
                tenantA.owner(), "{}"), 404, "USER_NOT_FOUND");
        error(send("POST", "/api/branches/" + branchOther.getId() + "/staff/" + existingStaff.getId() + "/assignment",
                tenantA.owner(), "{}"), 404, "BRANCH_NOT_FOUND");

        // TEST 20: Manager outside scope
        User mgrOnlyBranch1 = rawUser(tenantA.id(), null, "mgr.b1@test.vn", "Pass1234", "Mgr B1", Role.MANAGER, User.STATUS_ACTIVE);
        ok(send("PUT", "/api/branches/" + branch1.getId() + "/manager", tenantA.owner(),
                "{\"managerId\":\"" + mgrOnlyBranch1.getId() + "\"}"), 200);
        error(send("GET", "/api/branches/" + branch2.getId() + "/staff", mgrOnlyBranch1, null), 404, "BRANCH_NOT_FOUND");

        // TEST 21, 22, 23, 24, 25: Update profile, transfer branch, ignore ownerId/restaurantId, block role escalation
        JsonNode updatedStaff = ok(send("PUT", "/api/branches/" + branch1.getId() + "/staff/" + existingStaff.getId(),
                tenantA.owner(), """
                {"fullName":"Updated Staff Name","phone":"0912345678","role":"KDS","targetBranchId":"%s",
                 "ownerId":"%s","restaurantId":"%s"}
                """.formatted(branch2.getId(), tenantB.owner().getId(), tenantB.id())), 200);
        assertThat(updatedStaff.path("fullName").asText()).isEqualTo("Updated Staff Name");
        assertThat(updatedStaff.path("role").asText()).isEqualTo("KDS");
        assertThat(updatedStaff.path("branchId").asText()).isEqualTo(branch2.getId());
        assertThat(updatedStaff.path("restaurantId").asText()).isEqualTo(tenantA.id());
        assertThat(mongo.findById(tenantA.id(), Restaurant.class).getOwnerId()).isEqualTo(tenantA.owner().getId());

        // TEST 25: Privilege escalation blocked
        error(send("PUT", "/api/branches/" + branch2.getId() + "/staff/" + existingStaff.getId(),
                tenantA.owner(), "{\"role\":\"MANAGER\"}"), 409, "ROLE_CONFLICT");
        error(send("PUT", "/api/branches/" + branch2.getId() + "/staff/" + existingStaff.getId(),
                tenantA.owner(), "{\"role\":\"OWNER\"}"), 400, "INVALID_ROLE");

        // TEST 26, 27, 28, 29: Remove assignments WITHOUT locking or deleting User
        JsonNode removedStaff = ok(send("DELETE", "/api/branches/" + branch2.getId() + "/staff/" + existingStaff.getId() + "/assignment",
                tenantA.owner(), null), 200);
        assertThat(removedStaff.path("assignmentStatus").asText()).isEqualTo("REMOVED");
        assertThat(removedStaff.path("accountStatus").asText()).isEqualTo("ACTIVE");
        User dbUnassignedStaff = mongo.findById(existingStaff.getId(), User.class);
        assertThat(dbUnassignedStaff).isNotNull();
        assertThat(dbUnassignedStaff.getBranchId()).isNull();
        assertThat(dbUnassignedStaff.accountActive()).isTrue();
        // Removed user can still access /api/users/me (account NOT locked!)
        assertThat(send("GET", "/api/users/me", dbUnassignedStaff, null).statusCode()).isEqualTo(200);

        // TEST 27: Remove Manager from Branch 1 -> still assigned to Branch 2 and ACTIVE!
        JsonNode removedMgr = ok(send("DELETE", "/api/branches/" + branch1.getId() + "/staff/" + existingMgr.getId() + "/assignment",
                tenantA.owner(), null), 200);
        assertThat(removedMgr.path("assignmentStatus").asText()).isEqualTo("REMOVED");
        assertThat(removedMgr.path("accountStatus").asText()).isEqualTo("ACTIVE");
        assertThat(mongo.findById(branch1.getId(), Branch.class).getManagerIds()).doesNotContain(existingMgr.getId());
        assertThat(mongo.findById(branch2.getId(), Branch.class).getManagerIds()).contains(existingMgr.getId());

        // TEST 28: Remove KDS
        ok(send("DELETE", "/api/branches/" + branch1.getId() + "/staff/" + existingKds.getId() + "/assignment",
                tenantA.owner(), null), 200);
        assertThat(mongo.findById(existingKds.getId(), User.class).getBranchId()).isNull();
        assertThat(mongo.findById(existingKds.getId(), User.class).accountActive()).isTrue();

        // Reassign Staff to Branch 1 for Lock/Unlock tests (TEST 30 - TEST 32)
        ok(send("POST", "/api/branches/" + branch1.getId() + "/staff/" + existingStaff.getId() + "/assignment",
                tenantA.owner(), "{}"), 200);
        User activeStaff = mongo.findById(existingStaff.getId(), User.class);
        String staffToken = jwt.accessToken(activeStaff);

        // TEST 30: Lock account via WF1 (only ACTIVE / INACTIVE allowed; LOCKED / BANNED rejected)
        error(send("PATCH", "/api/branches/" + branch1.getId() + "/staff/" + existingStaff.getId() + "/status",
                tenantA.owner(), "{\"accountStatus\":\"LOCKED\"}"), 400, "INVALID_STATUS");
        error(send("PATCH", "/api/branches/" + branch1.getId() + "/staff/" + existingStaff.getId() + "/status",
                tenantA.owner(), "{\"accountStatus\":\"BANNED\"}"), 400, "INVALID_STATUS");
        JsonNode locked = ok(send("PATCH", "/api/branches/" + branch1.getId() + "/staff/" + existingStaff.getId() + "/status",
                tenantA.owner(), "{\"accountStatus\":\"INACTIVE\"}"), 200);
        assertThat(locked.path("accountStatus").asText()).isEqualTo("INACTIVE");
        assertThat(locked.path("assignmentStatus").asText()).isEqualTo("ACTIVE");

        // Locked user's existing JWT AND login are immediately rejected by WF1 JwtAuthFilter & AuthService!
        error(send("GET", "/api/users/me", staffToken, null), 403, "ACCOUNT_BANNED");
        error(send("POST", "/auth/login", (String) null,
                "{\"email\":\"exist.staff@test.vn\",\"password\":\"Pass1234\"}"), 403, "ACCOUNT_BANNED");

        // TEST 32: Assignment stays consistent (not corrupted/orphaned) and locked user cannot be newly assigned or transferred to Branch 2
        assertThat(mongo.findById(existingStaff.getId(), User.class).getBranchId()).isEqualTo(branch1.getId());
        error(send("POST", "/api/branches/" + branch2.getId() + "/staff/" + existingStaff.getId() + "/assignment",
                tenantA.owner(), "{\"transfer\":true}"), 409, "ACCOUNT_INACTIVE");
        error(send("PUT", "/api/branches/" + branch1.getId() + "/staff/" + existingStaff.getId(),
                tenantA.owner(), "{\"targetBranchId\":\"" + branch2.getId() + "\"}"), 409, "ACCOUNT_INACTIVE");

        // TEST 31: Unlock account -> immediately able to access again
        JsonNode unlocked = ok(send("PATCH", "/api/branches/" + branch1.getId() + "/staff/" + existingStaff.getId() + "/status",
                tenantA.owner(), "{\"isActive\":true}"), 200);
        assertThat(unlocked.path("accountStatus").asText()).isEqualTo("ACTIVE");
        assertThat(send("GET", "/api/users/me", staffToken, null).statusCode()).isEqualTo(200);

        // Multi-branch Manager lock guard: requires explicit confirmMultiBranch=true when Manager manages >1 branch
        ok(send("PUT", "/api/branches/" + branch1.getId() + "/manager", tenantA.owner(),
                "{\"managerId\":\"" + existingMgr.getId() + "\"}"), 200);
        error(send("PATCH", "/api/branches/" + branch1.getId() + "/staff/" + existingMgr.getId() + "/status",
                tenantA.owner(), "{\"accountStatus\":\"INACTIVE\"}"), 409, "MULTI_BRANCH_MANAGER_LOCK_REQUIRES_CONFIRMATION");
        assertThat(mongo.findById(existingMgr.getId(), User.class).accountActive()).isTrue();
        JsonNode lockedMgr = ok(send("PATCH", "/api/branches/" + branch1.getId() + "/staff/" + existingMgr.getId() + "/status",
                tenantA.owner(), "{\"accountStatus\":\"INACTIVE\",\"confirmMultiBranch\":true}"), 200);
        assertThat(lockedMgr.path("accountStatus").asText()).isEqualTo("INACTIVE");
        ok(send("PATCH", "/api/branches/" + branch1.getId() + "/staff/" + existingMgr.getId() + "/status",
                tenantA.owner(), "{\"accountStatus\":\"ACTIVE\"}"), 200);

        // Super Admin BANNED account protection: cannot unlock, lock, update, or assign
        User bannedStaff = rawUser(tenantA.id(), branch1.getId(), "admin.banned@test.vn", "Pass1234", "Admin Banned", Role.STAFF, User.STATUS_BANNED);
        error(send("PATCH", "/api/branches/" + branch1.getId() + "/staff/" + bannedStaff.getId() + "/status",
                tenantA.owner(), "{\"accountStatus\":\"ACTIVE\"}"), 403, "ACCOUNT_BANNED_BY_ADMIN");
        error(send("PATCH", "/api/branches/" + branch1.getId() + "/staff/" + bannedStaff.getId() + "/status",
                tenantA.owner(), "{\"accountStatus\":\"INACTIVE\"}"), 403, "ACCOUNT_BANNED_BY_ADMIN");
        error(send("PUT", "/api/branches/" + branch1.getId() + "/staff/" + bannedStaff.getId(),
                tenantA.owner(), "{\"fullName\":\"Cannot Edit\"}"), 403, "ACCOUNT_BANNED_BY_ADMIN");
        error(send("POST", "/api/branches/" + branch2.getId() + "/staff/" + bannedStaff.getId() + "/assignment",
                tenantA.owner(), "{\"transfer\":true}"), 403, "ACCOUNT_BANNED_BY_ADMIN");
        assertThat(mongo.findById(bannedStaff.getId(), User.class).getStatus()).isEqualTo(User.STATUS_BANNED);
    }

    @Test
    void securityGuardsExpiredJwtRolesAndCrossTenant() throws Exception {
        // TEST 33 - TEST 38
        Fixture tenantA = fixture("SecA");
        Fixture tenantB = fixture("SecB");
        Branch branchA1 = branch(tenantA, "Sec-A1");
        Branch branchA2 = branch(tenantA, "Sec-A2");

        User mgrA1 = rawUser(tenantA.id(), null, "sec.mgr@test.vn", "Pass1234", "Sec Mgr", Role.MANAGER, User.STATUS_ACTIVE);
        ok(send("PUT", "/api/branches/" + branchA1.getId() + "/manager", tenantA.owner(),
                "{\"managerId\":\"" + mgrA1.getId() + "\"}"), 200);
        User staffA1 = rawUser(tenantA.id(), branchA1.getId(), "sec.staff@test.vn", "Pass1234", "Sec Staff", Role.STAFF, User.STATUS_ACTIVE);
        User kdsA1 = rawUser(tenantA.id(), branchA1.getId(), "sec.kds@test.vn", "Pass1234", "Sec KDS", Role.KDS, User.STATUS_ACTIVE);

        // TEST 33: Missing & Expired JWT -> 401
        error(send("GET", "/api/branches/" + branchA1.getId() + "/staff", (String) null, null), 401, "NOT_LOGGED_IN");
        String expired = Jwts.builder()
                .subject(tenantA.owner().getId())
                .claim("type", JwtService.TYPE_ACCESS)
                .issuedAt(Date.from(Instant.now().minus(Duration.ofHours(2))))
                .expiration(Date.from(Instant.now().minus(Duration.ofHours(1))))
                .signWith(Keys.hmacShaKeyFor(JWT_KEY.getBytes(StandardCharsets.UTF_8)))
                .compact();
        error(send("GET", "/api/branches/" + branchA1.getId() + "/staff", expired, null), 401, "TOKEN_EXPIRED");

        // TEST 34: Manager calling Owner-only endpoints or attempting role change -> 403
        error(send("PUT", "/api/branches/" + branchA1.getId() + "/manager", mgrA1,
                "{\"managerId\":\"" + mgrA1.getId() + "\"}"), 403, "FORBIDDEN");
        error(send("POST", "/api/branches/" + branchA1.getId() + "/staff", mgrA1,
                "{\"fullName\":\"Mgr2\",\"email\":\"sec.mgr2@test.vn\",\"password\":\"Pass1234\",\"role\":\"MANAGER\"}"), 403, "FORBIDDEN");
        error(send("PUT", "/api/branches/" + branchA1.getId() + "/staff/" + staffA1.getId(), mgrA1,
                "{\"role\":\"KDS\"}"), 403, "FORBIDDEN");

        // TEST 35: Manager operating outside assigned branch -> 404 BRANCH_NOT_FOUND
        error(send("GET", "/api/branches/" + branchA2.getId() + "/staff", mgrA1, null), 404, "BRANCH_NOT_FOUND");
        error(send("POST", "/api/branches/" + branchA2.getId() + "/staff", mgrA1,
                "{\"fullName\":\"Out\",\"email\":\"out@test.vn\",\"password\":\"Pass1234\",\"role\":\"STAFF\"}"), 404, "BRANCH_NOT_FOUND");

        // TEST 36: Staff trying to manage users -> 403
        error(send("GET", "/api/branches/" + branchA1.getId() + "/staff", staffA1, null), 403, "FORBIDDEN");
        error(send("POST", "/api/branches/" + branchA1.getId() + "/staff", staffA1,
                "{\"fullName\":\"X\",\"email\":\"x@test.vn\",\"password\":\"Pass1234\",\"role\":\"STAFF\"}"), 403, "FORBIDDEN");
        error(send("PATCH", "/api/branches/" + branchA1.getId() + "/staff/" + kdsA1.getId() + "/status",
                staffA1, "{\"isActive\":false}"), 403, "FORBIDDEN");

        // TEST 37: KDS trying to manage users -> 403
        error(send("GET", "/api/branches/" + branchA1.getId() + "/staff", kdsA1, null), 403, "FORBIDDEN");
        error(send("DELETE", "/api/branches/" + branchA1.getId() + "/staff/" + staffA1.getId() + "/assignment",
                kdsA1, null), 403, "FORBIDDEN");

        // TEST 38: Cross-tenant access -> 404
        error(send("GET", "/api/branches/" + branchA1.getId() + "/staff", tenantB.owner(), null), 404, "BRANCH_NOT_FOUND");
        error(send("PATCH", "/api/branches/" + branchA1.getId() + "/staff/" + staffA1.getId() + "/status",
                tenantB.owner(), "{\"isActive\":false}"), 404, "BRANCH_NOT_FOUND");
    }

    @Test
    void managerRoutesPreserveTenantPermissionsAndCompeteForOneAssignment() throws Exception {
        Fixture tenant = fixture("ManagerRoutes");
        Fixture foreignTenant = fixture("ForeignManager");
        Branch branch = branch(tenant, "Shared manager target");
        User manager = rawUser(tenant.id(), null, "shared.manager@test.vn", "Pass1234",
                "Shared Manager", Role.MANAGER, User.STATUS_ACTIVE);
        User foreign = rawUser(foreignTenant.id(), null, "foreign.shared.manager@test.vn", "Pass1234",
                "Foreign Manager", Role.MANAGER, User.STATUS_ACTIVE);
        String legacyPath = "/api/branches/managers";
        String modernPath = "/api/branches/" + branch.getId() + "/manager";
        String target = "{\"managerId\":\"" + manager.getId() + "\"}";
        String legacyTarget = "{\"branchId\":\"" + branch.getId() + "\",\"managerId\":\"" + manager.getId() + "\"}";
        error(send("POST", legacyPath, tenant.owner(), legacyTarget.replace(manager.getId(), foreign.getId())),
                403, "FORBIDDEN");
        error(send("PUT", modernPath, tenant.owner(), target.replace(manager.getId(), foreign.getId())),
                404, "USER_NOT_FOUND");

        var results = runConcurrently(
                () -> send("POST", legacyPath, tenant.owner(), legacyTarget),
                () -> send("PUT", modernPath, tenant.owner(), target));
        assertThat(results).extracting(HttpResponse::statusCode).containsExactlyInAnyOrder(200, 409);
        if (results.get(0).statusCode() == 200) {
            assertThat(ok(results.get(0), 200).isNull()).isTrue();
            error(results.get(1), 409, "USER_ALREADY_ASSIGNED");
        } else {
            error(results.get(0), 409, "MANAGER_ALREADY_ASSIGNED");
            assertThat(ok(results.get(1), 200).path("assignmentStatus").asText()).isEqualTo("ACTIVE");
        }
        assertThat(mongo.findById(branch.getId(), Branch.class).getManagerIds()).containsExactly(manager.getId());
        var assignments = mongo.find(query(where("restaurantId").is(tenant.id())
                .and("branchId").is(branch.getId()).and("userId").is(manager.getId())), BranchStaffAssignment.class);
        assertThat(assignments).hasSize(results.get(1).statusCode() == 200 ? 1 : 0);
        error(send("POST", legacyPath, manager, legacyTarget), 403, "FORBIDDEN");
        error(send("PUT", modernPath, manager, target), 403, "FORBIDDEN");
    }

    @Test
    void rollsBackManagerAttachmentIfMongoRejectsAssignmentMetadata() throws Exception {
        Fixture tenant = fixture("ManagerCompensation");
        Branch existing = branch(tenant, "Existing assignment");
        Branch target = branch(tenant, "Compensation target");
        User manager = rawUser(tenant.id(), null, "compensated.manager@test.vn", "Pass1234",
                "Compensated Manager", Role.MANAGER, User.STATUS_ACTIVE);
        String body = "{\"managerId\":\"" + manager.getId() + "\"}";
        ok(send("PUT", "/api/branches/" + existing.getId() + "/manager", tenant.owner(), body), 200);

        String targetPath = "/api/branches/" + target.getId() + "/manager";
        String collection = mongo.getCollectionName(BranchStaffAssignment.class);
        // Reject metadata for the target branch only, after its managerIds update succeeds.
        mongo.executeCommand(new Document("collMod", collection)
                .append("validator", new Document("branchId", new Document("$ne", new ObjectId(target.getId())))));
        try {
            error(send("PUT", targetPath, tenant.owner(), body), 500, "INTERNAL_SERVER_ERROR");
            assertThat(mongo.findById(target.getId(), Branch.class).getManagerIds()).isEmpty();
            assertThat(mongo.findById(existing.getId(), Branch.class).getManagerIds()).containsExactly(manager.getId());
            assertThat(mongo.count(query(where("branchId").is(target.getId())), BranchStaffAssignment.class)).isZero();
        } finally {
            mongo.executeCommand(new Document("collMod", collection).append("validator", new Document()));
        }
        assertThat(ok(send("PUT", targetPath, tenant.owner(), body), 200).path("userId").asText())
                .isEqualTo(manager.getId());
        assertThat(mongo.findById(manager.getId(), User.class).getBranchId()).isNull();
    }

    @Test
    void concurrencyDuplicateEmailAssignAndRemoveVsUpdate() throws Exception {
        // TEST 39 - TEST 42
        Fixture tenant = fixture("Conc");
        Branch branch = branch(tenant, "Conc-Branch");

        // TEST 39: Two concurrent creates with same email -> 1x 201, 1x 409 DUPLICATE_EMAIL
        String dupBody = "{\"fullName\":\"Race User\",\"email\":\"race.dup@test.vn\",\"password\":\"Pass1234\",\"role\":\"STAFF\"}";
        List<HttpResponse<String>> dupResults = runConcurrently(
                () -> send("POST", "/api/branches/" + branch.getId() + "/staff", tenant.owner(), dupBody),
                () -> send("POST", "/api/branches/" + branch.getId() + "/staff", tenant.owner(), dupBody)
        );
        assertThat(dupResults).extracting(HttpResponse::statusCode).containsExactlyInAnyOrder(201, 409);
        assertThat(mongo.count(query(where("email").is("race.dup@test.vn")), User.class)).isEqualTo(1);

        // TEST 40: Two concurrent Manager assignments -> 1x 200, 1x 409 USER_ALREADY_ASSIGNED
        User raceMgr = rawUser(tenant.id(), null, "race.mgr@test.vn", "Pass1234", "Race Mgr", Role.MANAGER, User.STATUS_ACTIVE);
        String mgrBody = "{\"managerId\":\"" + raceMgr.getId() + "\"}";
        List<HttpResponse<String>> mgrResults = runConcurrently(
                () -> send("PUT", "/api/branches/" + branch.getId() + "/manager", tenant.owner(), mgrBody),
                () -> send("PUT", "/api/branches/" + branch.getId() + "/manager", tenant.owner(), mgrBody)
        );
        assertThat(mgrResults).extracting(HttpResponse::statusCode).containsExactlyInAnyOrder(200, 409);
        assertThat(mongo.findById(branch.getId(), Branch.class).getManagerIds())
                .filteredOn(raceMgr.getId()::equals).hasSize(1);

        // TEST 41: Two concurrent Staff assignments -> 1x 200, 1x 409
        User raceStaff = rawUser(tenant.id(), null, "race.staff@test.vn", "Pass1234", "Race Staff", Role.STAFF, User.STATUS_ACTIVE);
        List<HttpResponse<String>> staffResults = runConcurrently(
                () -> send("POST", "/api/branches/" + branch.getId() + "/staff/" + raceStaff.getId() + "/assignment", tenant.owner(), "{}"),
                () -> send("POST", "/api/branches/" + branch.getId() + "/staff/" + raceStaff.getId() + "/assignment", tenant.owner(), "{}")
        );
        assertThat(staffResults).extracting(HttpResponse::statusCode).containsExactlyInAnyOrder(200, 409);
        assertThat(mongo.findById(raceStaff.getId(), User.class).getBranchId()).isEqualTo(branch.getId());

        // TEST 42: Concurrent Remove Assignment + Update on the same Staff -> serialized cleanly, final state unassigned!
        List<HttpResponse<String>> removeVsUpdate = runConcurrently(
                () -> send("DELETE", "/api/branches/" + branch.getId() + "/staff/" + raceStaff.getId() + "/assignment", tenant.owner(), null),
                () -> send("PUT", "/api/branches/" + branch.getId() + "/staff/" + raceStaff.getId(), tenant.owner(), "{\"fullName\":\"Updated During Race\"}")
        );
        assertThat(removeVsUpdate.get(0).statusCode()).isEqualTo(200);
        assertThat(removeVsUpdate.get(1).statusCode()).isIn(200, 404);
        User finalStaff = mongo.findById(raceStaff.getId(), User.class);
        assertThat(finalStaff.getBranchId()).isNull();
        assertThat(finalStaff.accountActive()).isTrue();
    }

    /** BR2-21 (T204): nhat ky nhan su co nguoi lam, truoc/sau; khong ghi mat khau. */
    @Test
    void staffChangesAreAuditedInTheirBranchWithoutPasswords() throws Exception {
        Fixture tenant = fixture("AuditStaff");
        Branch branch = branch(tenant, "Audit-Staff");
        String body = createAccount(branch.getId(), tenant.owner(), "Staff Audit", "staff.audit@test.vn",
                "StaffPass123", "0901000088", "STAFF");
        String id = JSON.readTree(body).path("data").path("userId").asText();
        ok(send("PUT", "/api/branches/" + branch.getId() + "/staff/" + id, tenant.owner(),
                "{\"fullName\":\"Staff Renamed\"}"), 200);
        var logs = mongo.find(query(where("branchId").is(branch.getId())), com.dineaura.activity.AuditLog.class);
        assertThat(logs).extracting(com.dineaura.activity.AuditLog::getAction).contains("STAFF_ASSIGNED", "STAFF_UPDATED");
        assertThat(logs).allSatisfy(log -> {
            assertThat(log.getActorId()).isEqualTo(tenant.owner().getId());
            assertThat(log.getBefore() + " " + log.getAfter()).doesNotContain("StaffPass123", "$2a$", "$2b$");
        });
        assertThat(logs).filteredOn(log -> "STAFF_UPDATED".equals(log.getAction())).singleElement().satisfies(log -> {
            assertThat(String.valueOf(log.getBefore())).contains("Staff Audit");
            assertThat(String.valueOf(log.getAfter())).contains("Staff Renamed");
        });
    }

    @Test
    void swaggerOpenApiDocumentsAllBranchStaffEndpoints() throws Exception {
        var docsResp = send("GET", "/api-docs", (String) null, null);
        assertThat(docsResp.statusCode()).isEqualTo(200);
        JsonNode paths = JSON.readTree(docsResp.body()).path("paths");
        assertThat(paths.has("/api/branches/{branchId}/staff")).isTrue();
        assertThat(paths.has("/api/branches/{branchId}/staff/candidates")).isTrue();
        assertThat(paths.has("/api/branches/{branchId}/staff/{userId}")).isTrue();
        assertThat(paths.has("/api/branches/{branchId}/manager")).isTrue();
        assertThat(paths.has("/api/branches/{branchId}/staff/{userId}/assignment")).isTrue();
        assertThat(paths.has("/api/branches/{branchId}/staff/{userId}/status")).isTrue();
    }

    private String createAccount(String branchId, User actor, String name, String email, String password, String phone, String role) throws Exception {
        return createAccountRaw(branchId, actor, """
                {"fullName":"%s","email":"%s","password":"%s","phone":"%s","role":"%s"}
                """.formatted(name, email, password, phone, role));
    }

    private String createAccountRaw(String branchId, User actor, String jsonBody) throws Exception {
        var res = send("POST", "/api/branches/" + branchId + "/staff", actor, jsonBody);
        assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
        return res.body();
    }

    private Fixture fixture(String name) {
        ObjectId planId = new ObjectId();
        mongo.insert(new Document("_id", planId)
                .append("name", "Plan " + name)
                .append("allowedRightKeys", List.of("manage_branch", "manage_room", "manage_table"))
                .append("numberOfBranch", 10), "subscriptions");

        User owner = new User();
        owner.setEmail("owner." + name.toLowerCase() + "." + new ObjectId() + "@test.vn");
        owner.setPassword(passwordEncoder.encode("OwnerPass123"));
        owner.setName("Owner " + name);
        owner.setRole(Role.OWNER);
        owner.setStatus(User.STATUS_ACTIVE);
        owner.setIsVerified(true);
        mongo.insert(owner);

        Restaurant restaurant = new Restaurant();
        restaurant.setOwnerId(owner.getId());
        restaurant.setName("Restaurant " + name);
        restaurant.setSlug("rest-" + name.toLowerCase() + "-" + new ObjectId());
        restaurant.setStatus(RestaurantStatus.active);
        restaurant.setSubscriptionId(planId.toHexString());
        restaurant.setSubscriptionExpireTime(Instant.now().plus(Duration.ofDays(30)));
        mongo.insert(restaurant);

        owner.setRestaurantId(restaurant.getId());
        mongo.save(owner);
        return new Fixture(owner, restaurant);
    }

    private Branch branch(Fixture fixture, String name) {
        Branch b = new Branch();
        b.setRestaurantId(fixture.id());
        b.setName(name);
        b.setAddress("123 Street");
        b.setPhone("0901234567");
        b.setIsActive(true);
        b.setIsDeleted(false);
        return mongo.insert(b);
    }

    private User rawUser(String restaurantId, String branchId, String email, String rawPassword,
                         String name, Role role, String status) {
        User u = new User();
        u.setRestaurantId(restaurantId);
        u.setBranchId(branchId);
        u.setEmail(email);
        u.setPassword(passwordEncoder.encode(rawPassword));
        u.setName(name);
        u.setRole(role);
        u.setStatus(status);
        u.setIsVerified(true);
        u.setIsFirstLogin(false);
        return mongo.insert(u);
    }

    private HttpResponse<String> send(String method, String path, User actor, String body) throws Exception {
        return send(method, path, actor == null ? null : jwt.accessToken(actor), body);
    }

    private HttpResponse<String> send(String method, String path, String bearerToken, String body) throws Exception {
        var req = HttpRequest.newBuilder(base.resolve(path));
        if (bearerToken != null) {
            req.header("Authorization", "Bearer " + bearerToken);
        }
        if (body != null) {
            req.header("Content-Type", "application/json");
            req.method(method, HttpRequest.BodyPublishers.ofString(body));
        } else {
            req.method(method, HttpRequest.BodyPublishers.noBody());
        }
        return HTTP.send(req.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static List<HttpResponse<String>> runConcurrently(ThrowingCall first, ThrowingCall second) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<HttpResponse<String>> f1 = CompletableFuture.supplyAsync(() -> invoke(ready, start, first));
        CompletableFuture<HttpResponse<String>> f2 = CompletableFuture.supplyAsync(() -> invoke(ready, start, second));
        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        start.countDown();
        return List.of(f1.get(15, TimeUnit.SECONDS), f2.get(15, TimeUnit.SECONDS));
    }

    private static HttpResponse<String> invoke(CountDownLatch ready, CountDownLatch start, ThrowingCall call) {
        try {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            return call.run();
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
    }

    private static JsonNode root(HttpResponse<String> response, int expectedStatus) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(expectedStatus);
        JsonNode json = JSON.readTree(response.body());
        assertThat(json.path("success").asBoolean()).isTrue();
        return json;
    }

    private static JsonNode ok(HttpResponse<String> response, int expectedStatus) throws Exception {
        return root(response, expectedStatus).path("data");
    }

    private static void error(HttpResponse<String> response, int expectedStatus, String expectedCode) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(expectedStatus);
        JsonNode json = JSON.readTree(response.body());
        assertThat(json.path("success").asBoolean()).isFalse();
        assertThat(json.path("errorCode").asText()).isEqualTo(expectedCode);
    }

    private record Fixture(User owner, Restaurant restaurant) {
        String id() {
            return restaurant.getId();
        }
    }

    @FunctionalInterface
    private interface ThrowingCall {
        HttpResponse<String> run() throws Exception;
    }
}

