package com.dineaura.it;

import com.dineaura.model.Branch;
import com.dineaura.model.Subscription;
import com.dineaura.model.User;
import com.dineaura.model.enums.OtpPurpose;
import com.dineaura.model.enums.Role;
import com.fasterxml.jackson.databind.JsonNode;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Toan bo Workflow 1 + quan ly tai khoan qua HTTP: Super Admin tao goi -> Owner tao nha hang / chi nhanh ->
 * dang ky goi -> Admin duyet (kich hoat goi + ghi nhan thanh toan) -> Owner / Manager tao nhan vien -> goi het han
 * thi nhan vien bi chan -> gia han -> khoa nha hang. Cac buoc phu thuoc nhau theo thu tu.
 */
@SpringBootTest(properties = {
        "app.socket.enabled=false",
        "ADMIN_EMAIL=admin@dineaura.test",
        "ADMIN_PASSWORD=AdminPass123",
        "app.auth.rate-limit.enabled=false"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class Workflow1IntegrationTest extends ApiTestSupport {
    static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    static final String ADMIN = "admin@dineaura.test";
    static final String ADMIN_PW = "AdminPass123";
    static final String OWNER1 = "owner1@quanan.com";
    static final String OWNER2 = "owner2@quanb.com";
    static final String PW = "Passw0rdOk";

    String admin, owner1, owner2;
    String planId, restaurantId, branchA, branchB, foreignBranch, restaurant2Id;
    String regId, paymentId;
    String managerId, staffBId, kdsId;
    String managerToken, kdsToken;
    String owner1Id, owner2Id;

    @DynamicPropertySource
    static void mongoUri(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> TestMongo.uri("dineaura_it_wf1"));
    }

    // ---- ham tien ich ----

    private static List<String> ids(Res res) {
        List<String> ids = new ArrayList<>();
        res.data().forEach(n -> ids.add(n.path("_id").asText()));
        return ids;
    }

    private String registerOwner(String email) throws Exception {
        assertThat(post("/auth/signup", null, map("email", email, "password", PW, "name", "Chu " + email)).status())
                .isEqualTo(201);
        assertThat(post("/auth/verify-email", null,
                map("email", email, "otp", lastOtp(email, OtpPurpose.VERIFY_EMAIL))).status()).isEqualTo(200);
        return accessToken(email, PW);
    }

    private Res createStaff(String token, String email, String role, String branchId) throws Exception {
        return post("/api/staff-accounts", token,
                map("email", email, "name", "Nhan vien " + email, "phone", "0901234567", "role", role,
                        "branchId", branchId));
    }

    /** Owner gui yeu cau dang ky goi {@code planId}, Admin duyet; tra ve registration da duyet. */
    private Res registerAndApprove(String ownerToken, String method, String reference) throws Exception {
        Res reg = post("/api/owner/plan-registrations", ownerToken, map("planId", planId, "note", "Dang ky goi Pro"));
        assertThat(reg.status()).as(reg.toString()).isEqualTo(201);
        return patch("/api/admin/plan-registrations/" + reg.data().path("_id").asText() + "/approve", admin,
                map("note", "Da nhan tien", "paymentMethod", method, "paymentReference", reference));
    }

    private void expireSubscriptions() {
        mongo.updateMulti(new Query(Criteria.where("restaurantId").is(new ObjectId(restaurantId))),
                new Update().set("endDate", Instant.now().minusSeconds(60)), Subscription.class);
    }

    // ---------------------------------------------------------------------------------------------

    @Test
    @Order(1)
    void prepareAccounts() throws Exception {
        admin = accessToken(ADMIN, ADMIN_PW);
        owner1 = registerOwner(OWNER1);
        owner2 = registerOwner(OWNER2);
        owner1Id = get("/api/users/me", owner1).data().path("_id").asText();
        owner2Id = get("/api/users/me", owner2).data().path("_id").asText();
        assertThat(owner1Id).isNotEqualTo(owner2Id);
    }

    @Test
    @Order(2)
    void superAdminManagesPlans() throws Exception {
        Res bad = post("/api/admin/plans", admin, map("name", " ", "price", -1, "durationDays", 0));
        assertThat(bad.status()).isEqualTo(400);

        Res created = post("/api/admin/plans", admin, map("name", "  Pro  ", "description", "Goi pho bien",
                "price", 500_000, "currency", "vnd", "durationDays", 30, "features", List.of("2 chi nhanh"),
                "permissions", List.of("kds", "Reports"), "maxBranches", 2, "maxStaff", 5));
        assertThat(created.status()).as(created.toString()).isEqualTo(201);
        planId = created.data().path("_id").asText();
        assertThat(created.data().path("name").asText()).isEqualTo("Pro");
        assertThat(created.data().path("currency").asText()).isEqualTo("VND");
        assertThat(created.data().path("isActive").asBoolean()).isTrue();
        assertThat(created.data().path("permissions")).extracting(JsonNode::asText)
                .containsExactlyInAnyOrder("KDS", "REPORTS");

        assertThat(post("/api/admin/plans", admin, map("name", "PRO", "price", 1, "durationDays", 1)).errorCode())
                .isEqualTo("PLAN_NAME_EXISTS");
        assertThat(post("/api/admin/plans", admin,
                map("name", "Bad", "price", 1, "durationDays", 1, "permissions", List.of("not valid!"))).status())
                .isEqualTo(400);
        // chi Super Admin quan ly goi
        assertThat(post("/api/admin/plans", owner1, map("name", "X", "price", 1, "durationDays", 1)).status())
                .isEqualTo(403);
        assertThat(get("/api/admin/plans", null).status()).isEqualTo(401);

        assertThat(put("/api/admin/plans/" + planId, admin, map("name", "Pro", "description", "Mo ta moi",
                "price", 500_000, "durationDays", 30, "permissions", List.of("KDS", "REPORTS"),
                "maxBranches", 2, "maxStaff", 5)).data().path("description").asText()).isEqualTo("Mo ta moi");

        // dong goi thi Owner khong con thay, mo lai thi thay
        assertThat(patch("/api/admin/plans/" + planId + "/status", admin, map("isActive", false)).status()).isEqualTo(200);
        assertThat(ids(get("/api/plans", owner1))).doesNotContain(planId);
        assertThat(post("/api/owner/restaurant", owner1, map("name", "Quan An Ngon")).status()).isEqualTo(201);
        assertThat(post("/api/owner/plan-registrations", owner1, map("planId", planId)).errorCode())
                .isEqualTo("PLAN_NOT_AVAILABLE");
        assertThat(patch("/api/admin/plans/" + planId + "/status", admin, map("isActive", true)).status()).isEqualTo(200);
        assertThat(ids(get("/api/plans", owner1))).contains(planId);

        // xoa mem
        String temp = post("/api/admin/plans", admin, map("name", "Tam", "price", 1, "durationDays", 1))
                .data().path("_id").asText();
        assertThat(delete("/api/admin/plans/" + temp, admin).status()).isEqualTo(200);
        assertThat(ids(get("/api/admin/plans", admin))).doesNotContain(temp).contains(planId);
        assertThat(get("/api/admin/plans/" + temp, admin).errorCode()).isEqualTo("PLAN_NOT_FOUND");
    }

    @Test
    @Order(3)
    void ownersCreateRestaurantsAndBranches() throws Exception {
        // owner1 da tao nha hang o buoc truoc (de thu goi dong); tao lai bi chan
        Res again = post("/api/owner/restaurant", owner1, map("name", "Nha Hang Khac"));
        assertThat(again.status()).isEqualTo(409);
        assertThat(again.errorCode()).isEqualTo("RESTAURANT_EXISTS");

        Res mine = get("/api/owner/restaurant", owner1);
        restaurantId = mine.data().path("_id").asText();
        assertThat(mine.data().path("status").asText()).isEqualTo("active");   // chi co active / inactive
        assertThat(mine.data().path("slug").asText()).isEqualTo("quan-an-ngon");
        assertThat(mine.data().path("settings").path("currency").asText()).isEqualTo("VND");
        assertThat(mine.data().path("subscription").isNull()).isTrue();

        branchA = post("/api/owner/branches", owner1, map("name", "Chi nhanh A", "address", "1 Le Loi"))
                .data().path("_id").asText();
        branchB = post("/api/owner/branches", owner1, map("name", "Chi nhanh B", "address", "2 Le Loi",
                "openingHours", List.of(map("dayOfWeek", "Monday", "openTime", "08:00", "closeTime", "22:00"))))
                .data().path("_id").asText();
        assertThat(post("/api/owner/branches", owner1, map("name", "", "address", "x")).status()).isEqualTo(400);
        assertThat(ids(get("/api/owner/branches", owner1))).containsExactly(branchA, branchB);

        // chu nha hang khac
        Res second = post("/api/owner/restaurant", owner2, map("name", "Quan Bun Bo", "taxRate", 8));
        assertThat(second.status()).isEqualTo(201);
        restaurant2Id = second.data().path("_id").asText();
        foreignBranch = post("/api/owner/branches", owner2, map("name", "B1", "address", "9 Hai Ba Trung"))
                .data().path("_id").asText();
        assertThat(get("/api/owner/branches/" + foreignBranch, owner1).status()).isEqualTo(404);   // khong thay chi nhanh nha khac
        assertThat(put("/api/owner/branches/" + foreignBranch, owner1,
                map("name", "Hack", "address", "x")).status()).isEqualTo(404);

        // chua co goi thi chua tao duoc tai khoan nhan vien
        Res early = createStaff(owner1, "early@x.com", "STAFF", branchA);
        assertThat(early.status()).isEqualTo(403);
        assertThat(early.errorCode()).isEqualTo("NO_ACTIVE_PLAN");
    }

    @Test
    @Order(4)
    void ownerRegistersPlanAndAdminApprovalActivatesItAndRecordsPayment() throws Exception {
        Res reg = post("/api/owner/plan-registrations", owner1, map("planId", planId, "note", "Cho mo som"));
        assertThat(reg.status()).isEqualTo(201);
        regId = reg.data().path("_id").asText();
        assertThat(reg.data().path("status").asText()).isEqualTo("pending");
        assertThat(post("/api/owner/plan-registrations", owner1, map("planId", planId)).errorCode())
                .isEqualTo("REGISTRATION_PENDING");

        assertThat(ids(get("/api/admin/plan-registrations?status=pending", admin))).contains(regId);
        assertThat(get("/api/admin/plan-registrations?status=bogus", admin).status()).isEqualTo(400);

        // phuong thuc thanh toan sai: bi tu choi va yeu cau van con cho duyet
        Res badMethod = patch("/api/admin/plan-registrations/" + regId + "/approve", admin,
                map("paymentMethod", "crypto"));
        assertThat(badMethod.status()).isEqualTo(400);
        assertThat(badMethod.errorCode()).isEqualTo("INVALID_METHOD");
        assertThat(get("/api/admin/plan-registrations/" + regId, admin).data().path("status").asText())
                .isEqualTo("pending");
        assertThat(get("/api/owner/subscription", owner1).data().isNull()).isTrue();

        Res approved = patch("/api/admin/plan-registrations/" + regId + "/approve", admin,
                map("note", "Da nhan tien", "paymentMethod", "bank_transfer", "paymentReference", "FT001"));
        assertThat(approved.status()).as(approved.toString()).isEqualTo(200);
        assertThat(approved.data().path("status").asText()).isEqualTo("approved");
        assertThat(approved.data().path("subscriptionId").asText()).isNotBlank();
        assertThat(patch("/api/admin/plan-registrations/" + regId + "/approve", admin, null).errorCode())
                .isEqualTo("REGISTRATION_NOT_PENDING");

        Res sub = get("/api/owner/subscription", owner1);
        assertThat(sub.data().path("status").asText()).isEqualTo("active");
        assertThat(sub.data().path("plan").path("name").asText()).isEqualTo("Pro");
        assertThat(sub.data().path("daysRemaining").asLong()).isBetween(29L, 31L);
        assertThat(get("/api/owner/restaurant", owner1).data().path("subscription").path("status").asText())
                .isEqualTo("active");

        // lich su thanh toan
        Res mine = get("/api/owner/payments", owner1);
        assertThat(mine.json().path("total").asLong()).isEqualTo(1);
        JsonNode payment = mine.data().get(0);
        paymentId = payment.path("_id").asText();
        assertThat(payment.path("amount").asLong()).isEqualTo(500_000);
        assertThat(payment.path("currency").asText()).isEqualTo("VND");
        assertThat(payment.path("method").asText()).isEqualTo("bank_transfer");
        assertThat(payment.path("reference").asText()).isEqualTo("FT001");
        assertThat(payment.path("planName").asText()).isEqualTo("Pro");
        assertThat(payment.path("status").asText()).isEqualTo("paid");
        assertThat(payment.path("periodEnd").asText()).isNotBlank();
        assertThat(get("/api/owner/payments/" + paymentId, owner1).data().path("amount").asLong()).isEqualTo(500_000);

        String today = LocalDate.now(VN).toString();
        Res admins = get("/api/admin/payments", admin);
        assertThat(admins.json().path("total").asLong()).isEqualTo(1);
        assertThat(admins.data().get(0).path("restaurant").path("name").asText()).isEqualTo("Quan An Ngon");
        assertThat(get("/api/admin/payments?method=cash", admin).json().path("total").asLong()).isZero();
        assertThat(get("/api/admin/payments?method=bank_transfer&from=" + today + "&to=" + today, admin)
                .json().path("total").asLong()).isEqualTo(1);
        assertThat(get("/api/admin/payments?from=" + LocalDate.now(VN).plusDays(1), admin)
                .json().path("total").asLong()).isZero();
        assertThat(get("/api/admin/payments?restaurantId=" + restaurant2Id, admin).json().path("total").asLong())
                .isZero();
        assertThat(get("/api/admin/payments?method=crypto", admin).errorCode()).isEqualTo("INVALID_METHOD");
        assertThat(get("/api/admin/payments?from=yesterday", admin).errorCode()).isEqualTo("INVALID_DATE");
        assertThat(get("/api/admin/payments", owner1).status()).isEqualTo(403);
        assertThat(get("/api/admin/payments/" + paymentId, admin).data().path("reference").asText()).isEqualTo("FT001");
    }

    @Test
    @Order(5)
    void adminDashboardReflectsTheApproval() throws Exception {
        Res res = get("/api/admin/dashboard", admin);
        assertThat(res.status()).isEqualTo(200);
        JsonNode d = res.data();

        assertThat(d.path("restaurants").path("total").asLong()).isEqualTo(2);
        assertThat(d.path("restaurants").path("active").asLong()).isEqualTo(2);
        assertThat(d.path("restaurants").path("withoutActivePlan").asLong()).isEqualTo(1);   // nha hang cua owner2
        assertThat(d.path("branches").path("total").asLong()).isEqualTo(3);
        assertThat(d.path("users").path("byRole").path("OWNER").asLong()).isEqualTo(2);
        assertThat(d.path("users").path("byRole").path("ADMIN").asLong()).isEqualTo(1);
        assertThat(d.path("plans").path("total").asLong()).isEqualTo(1);
        assertThat(d.path("subscriptions").path("active").asLong()).isEqualTo(1);
        assertThat(d.path("subscriptions").path("byPlan").get(0).path("planName").asText()).isEqualTo("Pro");
        assertThat(d.path("subscriptions").path("expiringSoon").asLong()).isZero();
        assertThat(d.path("registrations").path("approved").asLong()).isEqualTo(1);
        assertThat(d.path("registrations").path("pending").asLong()).isZero();
        assertThat(d.path("revenue").path("total").path("VND").asLong()).isEqualTo(500_000);
        assertThat(d.path("revenue").path("thisMonth").path("VND").asLong()).isEqualTo(500_000);
        assertThat(d.path("revenue").path("last30Days").path("VND").asLong()).isEqualTo(500_000);
        JsonNode monthly = d.path("revenue").path("monthly");
        assertThat(monthly).hasSize(6);
        assertThat(monthly.get(5).path("month").asText()).isEqualTo(java.time.YearMonth.now(VN).toString());
        assertThat(monthly.get(5).path("totals").path("VND").asLong()).isEqualTo(500_000);
        assertThat(monthly.get(0).path("totals").isEmpty()).isTrue();
        assertThat(d.path("recentPayments")).hasSize(1);
        assertThat(d.path("pendingRegistrations")).isEmpty();

        assertThat(get("/api/admin/dashboard", owner1).status()).isEqualTo(403);
        assertThat(get("/api/admin/dashboard", null).status()).isEqualTo(401);
    }

    @Test
    @Order(6)
    void ownerAndManagerManageStaffAccounts() throws Exception {
        // ---- Owner tao 3 tai khoan ----
        Res manager = createStaff(owner1, "Manager@x.com", "MANAGER", branchA);
        assertThat(manager.status()).as(manager.toString()).isEqualTo(201);
        managerId = manager.data().path("_id").asText();
        assertThat(manager.data().path("email").asText()).isEqualTo("manager@x.com");
        assertThat(manager.data().path("branchName").asText()).isEqualTo("Chi nhanh A");
        assertThat(manager.json().toString()).doesNotContain("password").doesNotContain("$2");
        String managerTemp = lastTempPassword("manager@x.com");
        assertThat(managerTemp).hasSize(12);

        staffBId = createStaff(owner1, "staffb@x.com", "STAFF", branchB).data().path("_id").asText();
        kdsId = createStaff(owner1, "kds@x.com", "KDS", branchA).data().path("_id").asText();
        assertThat(mongo.findById(branchA, Branch.class).getManagerIds()).contains(managerId);

        assertThat(createStaff(owner1, "MANAGER@x.com", "STAFF", branchA).errorCode()).isEqualTo("EMAIL_EXISTS");
        assertThat(createStaff(owner1, "x@x.com", "OWNER", branchA).status()).isEqualTo(403);
        assertThat(createStaff(owner1, "x@x.com", "ADMIN", branchA).status()).isEqualTo(403);
        assertThat(createStaff(owner1, "x@x.com", "STAFF", null).errorCode()).isEqualTo("BRANCH_REQUIRED");
        assertThat(createStaff(owner1, "x@x.com", "STAFF", foreignBranch).errorCode()).isEqualTo("BRANCH_NOT_FOUND");
        assertThat(createStaff(owner1, "bad", "STAFF", branchA).status()).isEqualTo(400);
        assertThat(mongo.count(new Query(Criteria.where("email").is("x@x.com")), User.class)).isZero();

        // ---- nhan vien dang nhap bang mat khau tam, bat buoc doi mat khau ----
        Res first = login("manager@x.com", managerTemp);
        assertThat(first.status()).isEqualTo(200);
        assertThat(first.data().path("isFirstLogin").asBoolean()).isTrue();
        assertThat(first.data().path("user").path("role").asText()).isEqualTo("MANAGER");
        assertThat(login("manager@x.com", "WrongPass123").status()).isEqualTo(401);
        Res changed = put("/api/users/me/password", first.json().path("accessToken").asText(),
                map("currentPassword", managerTemp, "newPassword", "ManagerNew123"));
        assertThat(changed.status()).isEqualTo(200);
        Res second = login("manager@x.com", "ManagerNew123");
        assertThat(second.data().path("isFirstLogin").asBoolean()).isFalse();
        managerToken = second.json().path("accessToken").asText();

        kdsToken = accessToken("kds@x.com", lastTempPassword("kds@x.com"));
        String staffBToken = accessToken("staffb@x.com", lastTempPassword("staffb@x.com"));

        // ---- Manager chi thay STAFF / KDS cua chi nhanh minh ----
        Res list = get("/api/staff-accounts", managerToken);
        assertThat(list.status()).isEqualTo(200);
        assertThat(ids(list)).containsExactly(kdsId);   // khong co staffB (chi nhanh B) va khong co chinh Manager
        assertThat(get("/api/staff-accounts/" + staffBId, managerToken).errorCode()).isEqualTo("STAFF_NOT_FOUND");
        assertThat(patch("/api/staff-accounts/" + staffBId + "/status", managerToken, map("isActive", false)).status())
                .isEqualTo(404);
        assertThat(createStaff(managerToken, "s2@x.com", "STAFF", branchB).status()).isEqualTo(403);   // chi nhanh khac
        assertThat(createStaff(managerToken, "m2@x.com", "MANAGER", branchA).status()).isEqualTo(403);   // khong tao Manager
        assertThat(createStaff(managerToken, "s2@x.com", "STAFF", null).status()).isEqualTo(201);        // mac dinh chi nhanh minh
        assertThat(mongo.findOne(new Query(Criteria.where("email").is("s2@x.com")), User.class).getBranchId())
                .isEqualTo(branchA);

        // STAFF / KDS khong quan ly duoc tai khoan
        assertThat(get("/api/staff-accounts", staffBToken).status()).isEqualTo(403);
        assertThat(get("/api/staff-accounts", kdsToken).status()).isEqualTo(403);
        assertThat(createStaff(staffBToken, "s9@x.com", "STAFF", branchB).status()).isEqualTo(403);

        // ---- gioi han so nhan vien cua goi (maxStaff = 5: da co 4 tai khoan) ----
        assertThat(createStaff(owner1, "s3@x.com", "STAFF", branchA).status()).isEqualTo(201);
        Res full = createStaff(owner1, "s4@x.com", "STAFF", branchA);
        assertThat(full.status()).isEqualTo(409);
        assertThat(full.errorCode()).isEqualTo("PLAN_LIMIT_EXCEEDED");

        // ---- bo loc danh sach cua Owner ----
        assertThat(get("/api/staff-accounts", owner1).json().path("total").asLong()).isEqualTo(5);
        assertThat(ids(get("/api/staff-accounts?role=KDS", owner1))).containsExactly(kdsId);
        assertThat(ids(get("/api/staff-accounts?branchId=" + branchB, owner1))).containsExactly(staffBId);
        assertThat(ids(get("/api/staff-accounts?keyword=MANAGER", owner1))).containsExactly(managerId);
        assertThat(get("/api/staff-accounts?status=inactive", owner1).json().path("total").asLong()).isZero();
        assertThat(get("/api/staff-accounts?role=OWNER", owner1).errorCode()).isEqualTo("INVALID_ROLE");
        assertThat(get("/api/staff-accounts?status=zzz", owner1).errorCode()).isEqualTo("INVALID_STATUS");
        assertThat(get("/api/staff-accounts?limit=2&page=2", owner1).data()).hasSize(2);
    }

    @Test
    @Order(7)
    void lockUnlockResetPasswordAndRoleChanges() throws Exception {
        String oldKdsAccess = kdsToken;
        String oldKdsTemp = lastTempPassword("kds@x.com");
        pause();

        // ---- Owner khoa: moi phien bi dung ngay, dang nhap bi chan ----
        Res locked = patch("/api/staff-accounts/" + kdsId + "/status", owner1, map("isActive", false));
        assertThat(locked.status()).isEqualTo(200);
        assertThat(locked.data().path("isActive").asBoolean()).isFalse();
        assertThat(locked.data().path("status").asText()).isEqualTo("inactive");
        assertThat(get("/api/users/me", oldKdsAccess).status()).isEqualTo(403);
        assertThat(login("kds@x.com", oldKdsTemp).errorCode()).isEqualTo("ACCOUNT_BANNED");
        assertThat(patch("/api/staff-accounts/" + kdsId + "/status", owner1, map("isActive", true)).status())
                .isEqualTo(200);
        assertThat(login("kds@x.com", oldKdsTemp).status()).isEqualTo(200);

        // ---- Super Admin cam: Owner khong mo lai duoc ----
        Res banned = patch("/api/admin/users/" + staffBId + "/status", admin, map("isActive", false));
        assertThat(banned.data().path("status").asText()).isEqualTo("banned");
        assertThat(login("staffb@x.com", lastTempPassword("staffb@x.com")).errorCode()).isEqualTo("ACCOUNT_BANNED");
        Res stuck = patch("/api/staff-accounts/" + staffBId + "/status", owner1, map("isActive", true));
        assertThat(stuck.status()).isEqualTo(403);
        assertThat(stuck.errorCode()).isEqualTo("ACCOUNT_BANNED_BY_ADMIN");
        assertThat(patch("/api/admin/users/" + staffBId + "/status", admin, map("isActive", true)).status())
                .isEqualTo(200);
        assertThat(login("staffb@x.com", lastTempPassword("staffb@x.com")).status()).isEqualTo(200);

        // ---- Owner cap lai mat khau tam ----
        String before = lastTempPassword("kds@x.com");
        String kdsAccess = accessToken("kds@x.com", before);
        pause();
        assertThat(post("/api/staff-accounts/" + kdsId + "/reset-password", owner1, null).status()).isEqualTo(200);
        String after = lastTempPassword("kds@x.com");
        assertThat(after).isNotEqualTo(before).hasSize(12);
        assertThat(get("/api/users/me", kdsAccess).errorCode()).isEqualTo("TOKEN_REVOKED");
        assertThat(login("kds@x.com", before).errorCode()).isEqualTo("INCORRECT_PASSWORD");
        Res relogin = login("kds@x.com", after);
        assertThat(relogin.status()).isEqualTo(200);
        assertThat(relogin.data().path("isFirstLogin").asBoolean()).isTrue();
        kdsToken = relogin.json().path("accessToken").asText();

        // ---- doi vai tro / chi nhanh, managerIds cua chi nhanh duoc cap nhat theo ----
        Res promoted = put("/api/staff-accounts/" + staffBId, owner1,
                map("name", "Ten Moi", "role", "MANAGER", "branchId", branchA));
        assertThat(promoted.status()).as(promoted.toString()).isEqualTo(200);
        assertThat(promoted.data().path("role").asText()).isEqualTo("MANAGER");
        assertThat(promoted.data().path("branchName").asText()).isEqualTo("Chi nhanh A");
        assertThat(promoted.data().path("name").asText()).isEqualTo("Ten Moi");
        assertThat(mongo.findById(branchA, Branch.class).getManagerIds()).contains(managerId, staffBId);
        assertThat(put("/api/staff-accounts/" + staffBId, owner1, map("role", "STAFF", "branchId", branchB)).status())
                .isEqualTo(200);
        assertThat(mongo.findById(branchA, Branch.class).getManagerIds()).contains(managerId).doesNotContain(staffBId);

        assertThat(put("/api/staff-accounts/" + staffBId, owner1, map("branchId", foreignBranch)).errorCode())
                .isEqualTo("BRANCH_NOT_FOUND");
        assertThat(put("/api/staff-accounts/" + staffBId, owner1, map("role", "OWNER")).status()).isEqualTo(403);
        // Manager khong thang cap / chuyen chi nhanh
        assertThat(put("/api/staff-accounts/" + kdsId, managerToken, map("role", "MANAGER")).status()).isEqualTo(403);
        assertThat(put("/api/staff-accounts/" + kdsId, managerToken, map("branchId", branchB)).status()).isEqualTo(403);
        assertThat(put("/api/staff-accounts/" + kdsId, managerToken, map("name", "Bep Truong")).data().path("name")
                .asText()).isEqualTo("Bep Truong");
    }

    @Test
    @Order(8)
    void restaurantsAreIsolatedFromEachOther() throws Exception {
        // owner2 co nha hang nhung chua co goi
        assertThat(get("/api/staff-accounts", owner2).json().path("total").asLong()).isZero();
        for (String id : List.of(kdsId, managerId, staffBId)) {
            assertThat(get("/api/staff-accounts/" + id, owner2).errorCode()).isEqualTo("STAFF_NOT_FOUND");
            assertThat(patch("/api/staff-accounts/" + id + "/status", owner2, map("isActive", false)).status())
                    .isEqualTo(404);
            assertThat(put("/api/staff-accounts/" + id, owner2, map("name", "Hack")).status()).isEqualTo(404);
            assertThat(post("/api/staff-accounts/" + id + "/reset-password", owner2, null).status()).isEqualTo(404);
        }
        assertThat(mongo.findById(kdsId, User.class).accountActive()).isTrue();
        assertThat(createStaff(owner2, "own@x.com", "STAFF", foreignBranch).errorCode()).isEqualTo("NO_ACTIVE_PLAN");

        assertThat(get("/api/owner/payments", owner2).json().path("total").asLong()).isZero();
        assertThat(get("/api/owner/payments/" + paymentId, owner2).errorCode()).isEqualTo("PAYMENT_NOT_FOUND");
        assertThat(get("/api/owner/subscription", owner2).data().isNull()).isTrue();

        // yeu cau cua owner2 bi tu choi kem ly do; owner1 khong dong vao duoc yeu cau cua owner2
        Res reg = post("/api/owner/plan-registrations", owner2, map("planId", planId));
        String reg2 = reg.data().path("_id").asText();
        assertThat(patch("/api/owner/plan-registrations/" + reg2 + "/cancel", owner1, null).status()).isEqualTo(404);
        assertThat(patch("/api/admin/plan-registrations/" + reg2 + "/reject", admin, map("reason", " ")).status())
                .isEqualTo(400);
        Res rejected = patch("/api/admin/plan-registrations/" + reg2 + "/reject", admin,
                map("reason", "Thieu giay phep kinh doanh"));
        assertThat(rejected.data().path("status").asText()).isEqualTo("rejected");
        Res listed = get("/api/owner/plan-registrations", owner2);
        assertThat(listed.data().get(0).path("reviewNote").asText()).isEqualTo("Thieu giay phep kinh doanh");
        assertThat(patch("/api/admin/plan-registrations/" + reg2 + "/approve", admin, null).errorCode())
                .isEqualTo("REGISTRATION_NOT_PENDING");
        assertThat(get("/api/owner/subscription", owner2).data().isNull()).isTrue();
        assertThat(get("/api/owner/plan-registrations", owner1).json().path("total").asLong()).isEqualTo(1);
    }

    @Test
    @Order(9)
    void expiredPlanBlocksStaffAndRenewalRestoresAccess() throws Exception {
        expireSubscriptions();

        // nhan vien bi chan moi API (tru ho so ca nhan)
        Res blocked = get("/api/staff-accounts", managerToken);
        assertThat(blocked.status()).isEqualTo(403);
        assertThat(blocked.errorCode()).isEqualTo("PLAN_EXPIRED");
        assertThat(get("/api/plans", kdsToken).errorCode()).isEqualTo("PLAN_EXPIRED");
        assertThat(get("/api/users/me", managerToken).status()).isEqualTo(200);

        // Owner van vao duoc de gia han, nhung khong tao them tai khoan
        assertThat(get("/api/plans", owner1).status()).isEqualTo(200);
        assertThat(get("/api/owner/subscription", owner1).data().isNull()).isTrue();
        assertThat(get("/api/owner/subscription/history", owner1).data().get(0).path("status").asText())
                .isEqualTo("expired");
        assertThat(createStaff(owner1, "late@x.com", "STAFF", branchA).errorCode()).isEqualTo("PLAN_EXPIRED");
        assertThat(get("/api/staff-accounts", owner1).status()).isEqualTo(200);
        assertThat(patch("/api/staff-accounts/" + kdsId + "/status", owner1, map("isActive", true)).status())
                .isEqualTo(200);

        // gia han: thoi gian tinh tu bay gio (khong cong don vao goi da het han)
        Res renewed = registerAndApprove(owner1, "cash", "PT-002");
        assertThat(renewed.status()).as(renewed.toString()).isEqualTo(200);
        assertThat(get("/api/owner/subscription", owner1).data().path("daysRemaining").asLong()).isBetween(29L, 31L);
        assertThat(get("/api/staff-accounts", managerToken).status()).isEqualTo(200);
        assertThat(createStaff(owner1, "late@x.com", "STAFF", branchA).status()).isEqualTo(409);   // van het cho (maxStaff=5)

        // gia han khi goi con han: cong don vao ngay het han hien tai
        assertThat(registerAndApprove(owner1, null, null).status()).isEqualTo(200);
        assertThat(get("/api/owner/subscription", owner1).data().path("daysRemaining").asLong()).isBetween(59L, 61L);
        JsonNode history = get("/api/owner/subscription/history", owner1).data();
        assertThat(history).hasSize(3);
        assertThat(history).extracting(n -> n.path("status").asText())
                .containsExactlyInAnyOrder("active", "replaced", "expired");

        // moi lan duyet co mot dong thanh toan; khong chon phuong thuc thi la "other"
        Res payments = get("/api/owner/payments", owner1);
        assertThat(payments.json().path("total").asLong()).isEqualTo(3);
        assertThat(payments.data()).extracting(n -> n.path("method").asText())
                .containsExactlyInAnyOrder("other", "cash", "bank_transfer");
        assertThat(mongo.count(new Query(), com.dineaura.model.PlanPayment.class)).isEqualTo(3);
    }

    @Test
    @Order(10)
    void lockedRestaurantIsBlockedUntilSuperAdminUnlocksIt() throws Exception {
        assertThat(patch("/api/admin/restaurants/" + restaurantId + "/status", admin, map("status", "pending")).status())
                .isEqualTo(400);   // chi active / inactive
        Res locked = patch("/api/admin/restaurants/" + restaurantId + "/status", admin, map("status", "inactive"));
        assertThat(locked.status()).isEqualTo(200);
        assertThat(locked.data().path("status").asText()).isEqualTo("inactive");

        assertThat(get("/api/staff-accounts", managerToken).errorCode()).isEqualTo("RESTAURANT_INACTIVE");
        assertThat(createStaff(owner1, "late@x.com", "STAFF", branchA).errorCode()).isEqualTo("RESTAURANT_INACTIVE");
        assertThat(post("/api/owner/plan-registrations", owner1, map("planId", planId)).errorCode())
                .isEqualTo("RESTAURANT_INACTIVE");
        assertThat(get("/api/admin/restaurants?status=inactive", admin).json().path("total").asLong()).isEqualTo(1);

        assertThat(patch("/api/admin/restaurants/" + restaurantId + "/status", admin, map("status", "active")).status())
                .isEqualTo(200);
        assertThat(get("/api/staff-accounts", managerToken).status()).isEqualTo(200);
    }

    @Test
    @Order(11)
    void superAdminManagesAccounts() throws Exception {
        assertThat(get("/api/admin/users", owner1).status()).isEqualTo(403);
        assertThat(get("/api/admin/users", managerToken).status()).isEqualTo(403);

        assertThat(ids(get("/api/admin/users?role=OWNER", admin))).containsExactlyInAnyOrder(owner1Id, owner2Id);
        assertThat(get("/api/admin/users?role=MANAGER", admin).json().path("total").asLong()).isEqualTo(1);   // staffB da duoc doi lai STAFF
        assertThat(ids(get("/api/admin/users?keyword=OWNER2", admin))).containsExactly(owner2Id);
        assertThat(get("/api/admin/users?restaurantId=" + restaurantId, admin).json().path("total").asLong())
                .isEqualTo(6);   // owner1 + manager + staffB + kds + 2 nhan vien
        assertThat(get("/api/admin/users?verified=false", admin).json().path("total").asLong()).isZero();
        assertThat(get("/api/admin/users?status=banned", admin).json().path("total").asLong()).isZero();
        assertThat(get("/api/admin/users?role=BOSS", admin).errorCode()).isEqualTo("INVALID_ROLE");
        assertThat(get("/api/admin/users?status=zzz", admin).errorCode()).isEqualTo("INVALID_STATUS");
        Res page = get("/api/admin/users?limit=3&page=1", admin);
        assertThat(page.data()).hasSize(3);
        assertThat(page.json().path("pagination").path("totalPages").asInt()).isGreaterThan(1);

        Res detail = get("/api/admin/users/" + managerId, admin);
        assertThat(detail.data().path("restaurant").path("name").asText()).isEqualTo("Quan An Ngon");
        assertThat(detail.data().path("role").asText()).isEqualTo("MANAGER");
        assertThat(detail.json().toString()).doesNotContain("password");
        assertThat(get("/api/admin/users/" + new ObjectId().toHexString(), admin).errorCode()).isEqualTo("USER_NOT_FOUND");
        assertThat(get("/api/admin/users/not-an-id", admin).errorCode()).isEqualTo("INVALID_ID");

        // khoa Owner: token dang dung va dang nhap deu bi chan; mo khoa thi lai dung duoc
        assertThat(patch("/api/admin/users/" + owner2Id + "/status", admin, map("isActive", false)).status())
                .isEqualTo(200);
        assertThat(get("/api/users/me", owner2).status()).isEqualTo(403);
        assertThat(login(OWNER2, PW).errorCode()).isEqualTo("ACCOUNT_BANNED");
        assertThat(get("/api/admin/users?status=banned", admin).json().path("total").asLong()).isEqualTo(1);
        assertThat(patch("/api/admin/users/" + owner2Id + "/status", admin, map("isActive", true)).status())
                .isEqualTo(200);
        assertThat(login(OWNER2, PW).status()).isEqualTo(200);

        // khong tu khoa minh, khong khoa Super Admin khac
        String adminId = get("/api/users/me", admin).data().path("_id").asText();
        assertThat(patch("/api/admin/users/" + adminId + "/status", admin, map("isActive", false)).errorCode())
                .isEqualTo("CANNOT_MODIFY_SELF");
        User other = new User();
        other.setEmail("admin2@dineaura.test");
        other.setRole(Role.ADMIN);
        other.setIsVerified(true);
        other = mongo.save(other);
        assertThat(patch("/api/admin/users/" + other.getId() + "/status", admin, map("isActive", false)).status())
                .isEqualTo(403);
        assertThat(mongo.findById(other.getId(), User.class).accountActive()).isTrue();
    }

    @Test
    @Order(12)
    void finalDashboardTotalsMatchEverythingThatHappened() throws Exception {
        JsonNode d = get("/api/admin/dashboard", admin).data();

        assertThat(d.path("registrations").path("approved").asLong()).isEqualTo(3);
        assertThat(d.path("registrations").path("rejected").asLong()).isEqualTo(1);
        assertThat(d.path("registrations").path("pending").asLong()).isZero();
        assertThat(d.path("revenue").path("total").path("VND").asLong()).isEqualTo(1_500_000);
        assertThat(d.path("revenue").path("thisMonth").path("VND").asLong()).isEqualTo(1_500_000);
        assertThat(d.path("subscriptions").path("active").asLong()).isEqualTo(1);
        assertThat(d.path("restaurants").path("withoutActivePlan").asLong()).isEqualTo(1);
        assertThat(d.path("recentPayments")).hasSize(3);
        assertThat(d.path("users").path("byRole").path("MANAGER").asLong()).isEqualTo(1);
        assertThat(d.path("users").path("byRole").path("ADMIN").asLong()).isEqualTo(2);   // them admin2 o buoc truoc
        assertThat(d.path("users").path("banned").asLong()).isZero();
    }
}
