package com.dineaura.it;

import com.dineaura.model.enums.OtpPurpose;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Hai frontend (Next.js chinh + Vite khach) duoc viet theo hop dong cua backend Express cu. Test nay goi lai
 * dung cac request ma man hinh quan ly gui: chi nhanh (PUT co id trong body, dau "/" cuoi, "openningHours"),
 * tai khoan nhan vien {@code /api/users}, sua nha hang voi settings long + tai khoan ngan hang, danh sach goi va
 * mua goi {@code /api/subscriptions}, va goi y mon cua khach. Cac buoc phu thuoc nhau theo thu tu.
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
class FrontendCompatIntegrationTest extends ApiTestSupport {
    static final String OWNER = "compat.owner@x.com";
    static final String PW = "Owner1Pass1";

    String admin, owner;
    String planId, registrationId, restaurantId;
    String branchA, branchB, managerId, staffId;

    @DynamicPropertySource
    static void mongoUri(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> TestMongo.uri("dineaura_it_frontend_compat"));
    }

    private static List<String> ids(JsonNode array) {
        List<String> ids = new ArrayList<>();
        array.forEach(n -> ids.add(n.path("_id").asText()));
        return ids;
    }

    private static Map<String, Object> hours(String open, String close) {
        return map("dayOfWeek", "Monday", "openTime", open, "closeTime", close);
    }

    // ---------------------------------------------------------------------------------------------

    @Test
    @Order(1)
    void prepareOwnerRestaurantAndPlan() throws Exception {
        admin = accessToken("admin@dineaura.test", "AdminPass123");

        assertThat(post("/auth/signup", null, map("email", OWNER, "password", PW, "name", "Chu Quan")).status())
                .isEqualTo(201);
        assertThat(post("/auth/verify-email", null,
                map("email", OWNER, "otp", lastOtp(OWNER, OtpPurpose.VERIFY_EMAIL))).status()).isEqualTo(200);
        owner = accessToken(OWNER, PW);

        Res restaurant = post("/api/restaurants/", owner, map("name", "Quan Compat"));
        assertThat(restaurant.status()).as(restaurant.toString()).isEqualTo(201);
        restaurantId = restaurant.data().path("_id").asText();

        Res plan = post("/api/admin/plans", admin, map("name", "Pro", "price", 300_000, "currency", "VND",
                "durationDays", 30, "permissions", List.of("KDS"), "maxBranches", 2, "maxStaff", 3));
        assertThat(plan.status()).as(plan.toString()).isEqualTo(201);
        planId = plan.data().path("_id").asText();
    }

    // ---- /api/subscriptions: danh sach goi + mua goi (trang goi dich vu) ----

    @Test
    @Order(2)
    void planCatalogueIsShapedLikeTheExpressOne() throws Exception {
        Res list = get("/api/subscriptions/", owner);   // frontend goi co dau "/" cuoi
        assertThat(list.status()).as(list.toString()).isEqualTo(200);
        JsonNode plan = null;
        for (JsonNode n : list.data()) {
            if (planId.equals(n.path("_id").asText())) plan = n;
        }
        assertThat(plan).as("plan in catalogue").isNotNull();

        // price: bang gia theo so thang (1 / 3 / 6 / 12), khong giam gia theo ky han
        JsonNode price = plan.path("price");
        assertThat(price.isArray()).isTrue();
        assertThat(price).hasSize(4);
        assertThat(price.get(0).path("numberOfMonths").asInt()).isEqualTo(1);
        assertThat(price.get(0).path("price").asLong()).isEqualTo(300_000);
        assertThat(price.get(2).path("numberOfMonths").asInt()).isEqualTo(6);
        assertThat(price.get(2).path("price").asLong()).isEqualTo(1_800_000);
        assertThat(plan.path("numberOfBranch").asInt()).isEqualTo(2);
        assertThat(plan.path("numberOfStaff").asInt()).isEqualTo(3);
        assertThat(plan.path("numberOfKDS").asInt()).isEqualTo(999);   // 999 = khong gioi han
        assertThat(plan.path("allowedRightKeys")).extracting(JsonNode::asText).contains("KDS");

        assertThat(get("/api/subscriptions/" + planId, owner).status()).isEqualTo(200);
        assertThat(get("/api/subscriptions", null).status()).isEqualTo(401);
    }

    @Test
    @Order(3)
    void buyScalesThePriceByMonthsAndWaitsForAdminApproval() throws Exception {
        assertThat(post("/api/subscriptions/buy", owner, map("id", planId, "numberOfMonths", 0)).status())
                .isEqualTo(400);
        assertThat(post("/api/subscriptions/buy", admin, map("id", planId, "numberOfMonths", 3)).status())
                .isEqualTo(403);

        Res buy = post("/api/subscriptions/buy", owner, map("id", planId, "numberOfMonths", 3));
        assertThat(buy.status()).as(buy.toString()).isEqualTo(200);
        assertThat(buy.data().path("amount").asLong()).isEqualTo(900_000);
        assertThat(buy.data().path("numberOfMonths").asInt()).isEqualTo(3);
        assertThat(buy.data().path("status").asText()).isEqualTo("pending");
        assertThat(buy.data().path("bankingDescription").asText()).startsWith("DINEAURA");
        // chua cau hinh tai khoan ngan hang nen tang -> khong co thong tin chuyen khoan
        assertThat(buy.data().path("paymentInfo").isNull()).isTrue();
        registrationId = buy.data().path("registrationId").asText();
        assertThat(registrationId).isNotBlank();
    }

    @Test
    @Order(4)
    void approvedPurchaseShowsUpOnTheRestaurantLikeTheDashboardExpects() throws Exception {
        Res approved = patch("/api/admin/plan-registrations/" + registrationId + "/approve", admin,
                map("note", "Da nhan tien", "paymentMethod", "bank_transfer", "paymentReference", "FT123"));
        assertThat(approved.status()).as(approved.toString()).isEqualTo(200);

        Res mine = get("/api/restaurants/owned", owner);
        assertThat(mine.status()).isEqualTo(200);
        JsonNode r = mine.data();
        assertThat(r.path("subscriptionId").asText()).isEqualTo(planId);   // id cua GOI, khong phai cua subscription
        assertThat(r.path("numberOfBranches").asInt()).isZero();
        Instant expire = Instant.parse(r.path("subscriptionExpireTime").asText());
        assertThat(Duration.between(Instant.now(), expire).toDays()).isBetween(88L, 90L);   // 3 thang = 90 ngay
        assertThat(r.path("subscription").path("numberOfBranch").asInt()).isEqualTo(2);
        assertThat(r.path("paymentHistory")).hasSize(1);
        assertThat(r.path("paymentHistory").get(0).path("amount").asLong()).isEqualTo(900_000);
    }

    // ---- /api/branches (man hinh quan ly chi nhanh) ----

    @Test
    @Order(5)
    void createBranchesAndListThemWithTheirDetails() throws Exception {
        Res missing = post("/api/branches/", owner, map("name", "Thieu dia chi"));
        assertThat(missing.status()).isEqualTo(400);

        Res a = post("/api/branches/", owner, map("name", "Chi nhanh A", "address", "1 Le Loi", "phone", "0901234567",
                "openningHours", List.of(hours("08:00", "22:00"))));
        assertThat(a.status()).as(a.toString()).isEqualTo(201);
        branchA = a.data().path("_id").asText();
        assertThat(a.data().path("id").asText()).isEqualTo(branchA);
        // frontend doc ca "openningHours" (viet sai chinh ta nhu backend cu) lan "openingHours"
        assertThat(a.data().path("openningHours")).hasSize(1);
        assertThat(a.data().path("openingHours")).hasSize(1);
        assertThat(a.data().path("status").asText()).isEqualTo("ACTIVE");

        assertThat(post("/api/branches/", owner, map("name", "chi nhanh a", "address", "x")).errorCode())
                .isEqualTo("DUPLICATE_BRANCH");

        Res b = post("/api/branches/", owner, map("name", "Chi nhanh B", "address", "2 Nguyen Hue"));
        branchB = b.data().path("_id").asText();
        // goi chi cho 2 chi nhanh
        Res third = post("/api/branches/", owner, map("name", "Chi nhanh C", "address", "3 Hai Ba Trung"));
        assertThat(third.status()).isEqualTo(409);

        Res list = get("/api/branches/", owner);
        assertThat(list.status()).isEqualTo(200);
        assertThat(ids(list.data())).containsExactlyInAnyOrder(branchA, branchB);
        assertThat(get("/api/restaurants/owned", owner).data().path("numberOfBranches").asInt()).isEqualTo(2);
    }

    @Test
    @Order(6)
    void updateBranchWithTheIdInTheBodyKeepsOtherFields() throws Exception {
        // PUT /api/branches/ {id, ...}: chi gui cac truong thay doi
        Res res = put("/api/branches/", owner, map("id", branchA, "phone", "0911111111"));
        assertThat(res.status()).as(res.toString()).isEqualTo(200);
        assertThat(res.data().path("phone").asText()).isEqualTo("0911111111");
        assertThat(res.data().path("name").asText()).isEqualTo("Chi nhanh A");
        assertThat(res.data().path("openningHours")).hasSize(1);

        assertThat(put("/api/branches/", owner, map("phone", "0922222222")).status()).isEqualTo(400);
        assertThat(put("/api/branches/" + branchA, owner,
                map("openningHours", List.of(hours("20:00", "08:00")))).status()).isEqualTo(400);   // gio dong truoc gio mo
        assertThat(put("/api/branches/" + branchA, owner, map("name", "Chi nhanh B")).errorCode())
                .isEqualTo("DUPLICATE_BRANCH");
    }

    @Test
    @Order(7)
    void branchBankAccountNeverLeaksTheCassoTokenAndSurvivesAMaskedResubmit() throws Exception {
        Res set = put("/api/branches/" + branchA, owner, map("customBankAccount", map("bankName", "MB Bank",
                "bankPin", "970422", "accountName", "NGUYEN VAN A", "accountNumber", "0123456789",
                "cassoSecretToken", "secret-token-xyz")));
        assertThat(set.status()).as(set.toString()).isEqualTo(200);
        JsonNode bank = set.data().path("customBankAccount");
        assertThat(bank.path("accountNumber").asText()).isEqualTo("0123456789");
        assertThat(bank.path("cassoConfigured").asBoolean()).isTrue();
        assertThat(bank.path("cassoSecretToken").asText()).isEqualTo("********");
        assertThat(set.raw().getContentAsString()).doesNotContain("secret-token-xyz");

        // form gui lai gia tri che "********" da doc ve: khong duoc ghi de len token that
        Res again = put("/api/branches/" + branchA, owner, map("customBankAccount",
                map("accountName", "NGUYEN VAN B", "cassoSecretToken", "********")));
        assertThat(again.data().path("customBankAccount").path("accountName").asText()).isEqualTo("NGUYEN VAN B");
        assertThat(again.data().path("customBankAccount").path("cassoConfigured").asBoolean()).isTrue();

        Res removed = delete("/api/branches/" + branchA + "/bank-account", owner);
        assertThat(removed.status()).isEqualTo(200);
        assertThat(removed.data().path("customBankAccount").isNull()).isTrue();
    }

    @Test
    @Order(8)
    void deactivateAndReactivateABranch() throws Exception {
        Res off = put("/api/branches/" + branchB + "/status", owner, map("isActive", false));
        assertThat(off.status()).as(off.toString()).isEqualTo(200);
        assertThat(off.data().path("isActive").asBoolean()).isFalse();
        assertThat(off.data().path("status").asText()).isEqualTo("INACTIVE");

        assertThat(post("/api/branches/" + branchB + "/active", owner, null).data().path("isActive").asBoolean())
                .isTrue();
        assertThat(post("/api/branches/" + branchB + "/deactive", owner, null).data().path("isActive").asBoolean())
                .isFalse();
        assertThat(put("/api/branches/" + branchB + "/status", owner, map("isActive", "khong")).status())
                .isEqualTo(400);
        assertThat(put("/api/branches/000000000000000000000000/status", owner, map("isActive", true)).errorCode())
                .isEqualTo("BRANCH_NOT_FOUND");
    }

    // ---- /api/users (man hinh nhan vien) + gan quan ly cho chi nhanh ----

    @Test
    @Order(9)
    void createAndManageStaffThroughApiUsers() throws Exception {
        Res manager = post("/api/users/", owner, map("name", "Quan Ly Mot", "email", "compat.manager@x.com",
                "phone", "0903334444", "role", "MANAGER", "branchId", branchA));
        assertThat(manager.status()).as(manager.toString()).isEqualTo(201);
        managerId = manager.data().path("_id").asText();

        Res staff = post("/api/users/", owner, map("name", "Phuc Vu", "email", "compat.staff@x.com",
                "role", "STAFF", "branchId", branchA));
        assertThat(staff.status()).as(staff.toString()).isEqualTo(201);
        staffId = staff.data().path("_id").asText();

        Res list = get("/api/users/?role=STAFF&branchId=" + branchA, owner);
        assertThat(list.status()).as(list.toString()).isEqualTo(200);
        assertThat(ids(list.data())).containsExactly(staffId);
        assertThat(list.json().path("pagination").path("total").asInt()).isEqualTo(1);
        // mot tu khoa duoc tim trong ca ten / email / so dien thoai
        assertThat(ids(get("/api/users/?name=0903334444", owner).data())).containsExactly(managerId);
        assertThat(ids(get("/api/users/?email=compat.staff", owner).data())).containsExactly(staffId);

        assertThat(get("/api/users/" + staffId, owner).status()).isEqualTo(200);
        assertThat(get("/api/users", null).status()).isEqualTo(401);
    }

    @Test
    @Order(10)
    void lockAndUnlockStaffWithStatusInThePutBody() throws Exception {
        Res locked = put("/api/users/" + staffId, owner, map("status", "INACTIVE"));
        assertThat(locked.status()).as(locked.toString()).isEqualTo(200);
        assertThat(locked.data().path("isActive").asBoolean()).isFalse();
        assertThat(ids(get("/api/users/?status=INACTIVE", owner).data())).containsExactly(staffId);

        Res unlocked = put("/api/users/" + staffId, owner, map("status", "ACTIVE"));
        assertThat(unlocked.data().path("isActive").asBoolean()).isTrue();

        assertThat(put("/api/users/" + staffId, owner, map("status", "KHONG_HOP_LE")).errorCode())
                .isEqualTo("INVALID_STATUS");
        assertThat(put("/api/users/" + staffId, owner, map()).status()).isEqualTo(400);
    }

    @Test
    @Order(11)
    void assignManagerToABranchMovesThemAndIsIdempotent() throws Exception {
        Res moved = post("/api/branches/managers", owner, map("branchId", branchB, "managerId", managerId));
        assertThat(moved.status()).as(moved.toString()).isEqualTo(200);
        JsonNode managers = moved.data().path("managerIds");
        assertThat(managers).hasSize(1);
        assertThat(managers.get(0).path("_id").asText()).isEqualTo(managerId);
        assertThat(moved.data().path("managerName").asText()).isEqualTo("Quan Ly Mot");

        assertThat(post("/api/branches/managers", owner, map("branchId", branchB, "managerId", managerId)).status())
                .isEqualTo(200);
        // chi nhanh cu khong con quan ly do
        assertThat(get("/api/branches/" + branchA, owner).data().path("managerIds")).isEmpty();
        // chi MANAGER cua nha hang nay moi gan duoc; tai khoan khac vai tro duoc coi nhu khong ton tai
        Res notManager = post("/api/branches/managers", owner, map("branchId", branchB, "managerId", staffId));
        assertThat(notManager.status()).isEqualTo(404);
        assertThat(notManager.errorCode()).isEqualTo("USER_NOT_FOUND");
    }

    // ---- sua nha hang (man hinh cai dat) ----

    @Test
    @Order(12)
    void updateRestaurantWithNestedSettingsAndDefaultBankAccount() throws Exception {
        Res res = put("/api/restaurants/", owner, map("name", "Quan Compat Moi",
                "settings", map("taxRate", 8, "currency", "vnd", "timezone", "Asia/Ho_Chi_Minh"),
                "defaultBankAccount", map("bankName", "Vietcombank", "bankPin", "970436",
                        "accountName", "CONG TY ABC", "accountNumber", "9704360001", "cassoSecretToken", "tok-1")));
        assertThat(res.status()).as(res.toString()).isEqualTo(200);
        JsonNode r = res.data();
        assertThat(r.path("name").asText()).isEqualTo("Quan Compat Moi");
        assertThat(r.path("slug").asText()).isEqualTo("quan-compat-moi");
        assertThat(r.path("settings").path("taxRate").asDouble()).isEqualTo(8.0);
        assertThat(r.path("settings").path("currency").asText()).isEqualTo("VND");
        assertThat(r.path("defaultBankAccount").path("accountNumber").asText()).isEqualTo("9704360001");
        assertThat(r.path("defaultBankAccount").path("cassoSecretToken").asText()).isEqualTo("********");
        assertThat(r.path("cassoConfigured").asBoolean()).isTrue();
        assertThat(res.raw().getContentAsString()).doesNotContain("tok-1");
        assertThat(r.path("paymentHistory")).hasSize(1);

        // chi gui bank (khong gui name): doi ten khong bat buoc nua, truong khac giu nguyen
        Res partial = put("/api/restaurants/", owner, map("defaultBankAccount", map("accountName", "CTY XYZ")));
        assertThat(partial.status()).isEqualTo(200);
        assertThat(partial.data().path("name").asText()).isEqualTo("Quan Compat Moi");
        assertThat(partial.data().path("settings").path("taxRate").asDouble()).isEqualTo(8.0);
        assertThat(partial.data().path("defaultBankAccount").path("accountName").asText()).isEqualTo("CTY XYZ");
        assertThat(partial.data().path("defaultBankAccount").path("accountNumber").asText()).isEqualTo("9704360001");
    }

    @Test
    @Order(13)
    void restaurantUpdateValidatesNameTaxAndTimezone() throws Exception {
        // owner 2 co nha hang trung ten (khong phan biet hoa thuong)
        assertThat(post("/auth/signup", null, map("email", "compat.owner2@x.com", "password", PW)).status())
                .isEqualTo(201);
        assertThat(post("/auth/verify-email", null, map("email", "compat.owner2@x.com",
                "otp", lastOtp("compat.owner2@x.com", OtpPurpose.VERIFY_EMAIL))).status()).isEqualTo(200);
        String owner2 = accessToken("compat.owner2@x.com", PW);
        assertThat(post("/api/restaurants/", owner2, map("name", "Quan Hai")).status()).isEqualTo(201);

        assertThat(put("/api/restaurants/", owner2, map("name", "QUAN COMPAT MOI")).errorCode())
                .isEqualTo("NAME_EXISTED");
        assertThat(put("/api/restaurants/", owner2, map("name", "Quan Hai")).status()).isEqualTo(200);   // chinh no
        assertThat(put("/api/restaurants/", owner2, map("settings", map("taxRate", 150))).errorCode())
                .isEqualTo("INVALID_FIELDS");
        assertThat(put("/api/restaurants/", owner2, map("settings", map("taxRate", "abc"))).errorCode())
                .isEqualTo("INVALID_FIELDS");
        assertThat(put("/api/restaurants/", owner2, map("timezone", "Mars/Olympus")).errorCode())
                .isEqualTo("INVALID_TIMEZONE");
    }

    @Test
    @Order(14)
    void branchesDoNotLeakAcrossRestaurantsAndStaffCannotManageThem() throws Exception {
        String owner2 = accessToken("compat.owner2@x.com", PW);
        assertThat(get("/api/branches/" + branchA, owner2).status()).isEqualTo(404);
        assertThat(put("/api/branches/", owner2, map("id", branchA, "phone", "0900000000")).status()).isEqualTo(404);
        assertThat(get("/api/users/" + staffId, owner2).status()).isEqualTo(404);

        // nhan vien phuc vu khong duoc vao man hinh quan ly
        String staffToken = accessToken("compat.staff@x.com", lastTempPassword("compat.staff@x.com"));
        assertThat(get("/api/branches/", staffToken).status()).isEqualTo(403);
        assertThat(get("/api/users/", staffToken).status()).isEqualTo(403);
    }

    // ---- khach tai ban: goi y mon ----

    @Test
    @Order(15)
    void aiSuggestAnswersWithoutAnExternalAiAndKeepsTheContractShape() throws Exception {
        // thuc don chua co mon nao: van tra 200 voi danh sach rong (khong 404 / 500)
        Res empty = post("/api/customer/ai/suggest/", null, map("restaurantId", restaurantId, "branchId", branchA,
                "prompt", "Suggest 3 dishes for 2 guests. Guest follow-up: something spicy"));
        assertThat(empty.status()).as(empty.toString()).isEqualTo(200);
        assertThat(empty.json().path("data").isArray()).isTrue();
        assertThat(empty.json().path("message").asText()).isNotBlank();

        assertThat(post("/api/customer/ai/suggest/", null, map("branchId", branchA)).status()).isEqualTo(400);
        assertThat(post("/api/customer/ai/suggest", null,
                map("restaurantId", restaurantId, "branchId", "000000000000000000000000")).status()).isEqualTo(404);
    }
}
