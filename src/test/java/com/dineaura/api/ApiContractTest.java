package com.dineaura.api;

import com.dineaura.dto.request.ActiveRequest;
import com.dineaura.dto.request.CreateStaffRequest;
import com.dineaura.dto.request.PlanRequest;
import com.dineaura.dto.request.ReviewRequest;
import com.dineaura.dto.request.UpdateStaffRequest;
import com.dineaura.dto.response.AdminUserView;
import com.dineaura.dto.response.BranchAdminView;
import com.dineaura.dto.response.StaffAccountView;
import com.dineaura.dto.response.SubscriptionView;
import com.dineaura.model.Plan;
import com.dineaura.model.PlanRegistration;
import com.dineaura.model.Restaurant;
import com.dineaura.model.Subscription;
import com.dineaura.model.User;
import com.dineaura.model.enums.Role;
import com.dineaura.util.Slugs;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Hinh dang JSON (ten field "isActive", "_id"...) va rang buoc validate cua cac API Workflow 1.
 * Dung ObjectMapper dung tay (cung builder voi Spring Boot) vi @JsonTest khong chay duoc khi
 * lop chinh co @EnableMongoAuditing.
 */
class ApiContractTest {
    final ObjectMapper mapper = Jackson2ObjectMapperBuilder.json().build();

    final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void requestBodiesBindTheIsActiveField() throws Exception {
        PlanRequest plan = mapper.readValue("""
                {"name":"Pro","price":100000,"durationDays":30,"isActive":false,"maxBranches":3}""",
                PlanRequest.class);
        assertThat(plan.isActive()).isFalse();
        assertThat(plan.maxBranches()).isEqualTo(3);
        assertThat(plan.maxTables()).isNull();

        assertThat(mapper.readValue("{\"isActive\":true}", ActiveRequest.class).isActive()).isTrue();
    }

    @Test
    void planSerialisesWithMongoStyleIdsAndIsActive() throws Exception {
        Plan p = new Plan();
        p.setId("665f1c2e8b3a4c0012345678");
        p.setName("Pro");

        JsonNode json = mapper.valueToTree(p);

        assertThat(json.get("_id").asText()).isEqualTo("665f1c2e8b3a4c0012345678");
        assertThat(json.get("id").asText()).isEqualTo("665f1c2e8b3a4c0012345678");
        assertThat(json.get("isActive").asBoolean()).isTrue();
        assertThat(json.has("active")).isFalse();
        assertThat(json.get("isDeleted").asBoolean()).isFalse();
    }

    @Test
    void viewRecordsKeepTheIsActiveName() throws Exception {
        BranchAdminView view = new BranchAdminView("a", "a", "r", "Chi nhanh", "Dia chi", null, List.of(), true,
                null, Instant.now(), Instant.now());

        JsonNode json = mapper.valueToTree(view);

        assertThat(json.get("isActive").asBoolean()).isTrue();
        assertThat(json.has("active")).isFalse();
        assertThat(json.get("_id").asText()).isEqualTo("a");
    }

    @Test
    void subscriptionViewReportsEffectiveStatusAndDaysRemaining() {
        Instant now = Instant.now();
        Subscription s = new Subscription();
        s.setId("665f1c2e8b3a4c0012345678");
        s.setStartDate(now.minus(5, ChronoUnit.DAYS));
        s.setEndDate(now.plus(10, ChronoUnit.DAYS).plusSeconds(60));

        SubscriptionView active = SubscriptionView.from(s, now);
        assertThat(active.status()).isEqualTo("active");
        assertThat(active.daysRemaining()).isEqualTo(11);   // lam tron len: con 10 ngay + 1 phut

        s.setEndDate(now.minus(1, ChronoUnit.HOURS));
        SubscriptionView lapsed = SubscriptionView.from(s, now);
        assertThat(lapsed.status()).isEqualTo("expired");
        assertThat(lapsed.daysRemaining()).isZero();
    }

    @Test
    void newRestaurantAndRegistrationStartInTheRightState() {
        assertThat(new PlanRegistration().getStatus()).isEqualTo("pending");
        assertThat(new PlanRegistration().pending()).isTrue();
        assertThat(new Subscription().getStatus()).isEqualTo("active");
        assertThat(new Restaurant().active()).isTrue();   // nha hang chi co 2 trang thai: active / inactive
    }

    @Test
    void planRequestValidation() {
        PlanRequest ok = new PlanRequest("Pro", null, 0L, null, 30, null, null, null, null, null, null);
        assertThat(validator.validate(ok)).isEmpty();   // goi mien phi (gia 0), khong gioi han

        PlanRequest bad = new PlanRequest(" ", null, -1L, null, 0, List.of(" "), null, 0, -5, 0, null);
        List<String> fields = validator.validate(bad).stream()
                .map(v -> v.getPropertyPath().toString().replaceAll("\\[\\d+]", "")).distinct().sorted().toList();
        assertThat(fields).contains("name", "price", "durationDays", "maxBranches", "maxTables", "maxStaff");

        assertThat(validator.validate(new PlanRequest("Pro", null, null, null, null, null, null, null, null, null,
                null)))
                .extracting(v -> v.getPropertyPath().toString())
                .containsExactlyInAnyOrder("price", "durationDays");

        // ma tinh nang chi gom chu, so, gach duoi
        PlanRequest badPermission = new PlanRequest("Pro", null, 0L, null, 30, null, Set.of("KDS", "bad perm!"),
                null, null, null, null);
        assertThat(validator.validate(badPermission)).hasSize(1)
                .allMatch(v -> v.getPropertyPath().toString().startsWith("permissions"));
        assertThat(validator.validate(new PlanRequest("Pro", null, 0L, null, 30, null, Set.of("KDS", "online_payment"),
                null, null, null, null))).isEmpty();
    }

    @Test
    void staffRequestsValidateInput() {
        CreateStaffRequest ok = new CreateStaffRequest("Bep@X.com", "Bep Truong", "0901 234 567", Role.KDS, null);
        assertThat(validator.validate(ok)).isEmpty();
        assertThat(ok.normalizedEmail()).isEqualTo("bep@x.com");

        CreateStaffRequest bad = new CreateStaffRequest("not-an-email", " ", "abc", null, null);
        assertThat(validator.validate(bad)).extracting(v -> v.getPropertyPath().toString())
                .containsExactlyInAnyOrder("email", "name", "phone", "role");

        assertThat(validator.validate(new UpdateStaffRequest(null, null, null, null))).isEmpty();
        assertThat(validator.validate(new UpdateStaffRequest("   ", null, null, null))).hasSize(1);
    }

    @Test
    void accountViewsKeepTheIsActiveNameAndNeverExposePasswords() throws Exception {
        User u = new User();
        u.setId("665f1c2e8b3a4c0012345678");
        u.setEmail("staff@x.com");
        u.setPassword("$2a$10$secret");
        u.setRole(Role.STAFF);
        u.setStatus(User.STATUS_BANNED);
        u.setLockedUntil(Instant.now().plus(5, ChronoUnit.MINUTES));

        JsonNode staff = mapper.valueToTree(StaffAccountView.of(u, "Chi nhanh 1"));
        assertThat(staff.get("_id").asText()).isEqualTo(u.getId());
        assertThat(staff.get("isActive").asBoolean()).isFalse();
        assertThat(staff.get("temporarilyLocked").asBoolean()).isTrue();
        assertThat(staff.get("branchName").asText()).isEqualTo("Chi nhanh 1");
        assertThat(staff.has("password")).isFalse();

        JsonNode admin = mapper.valueToTree(AdminUserView.of(u, null));
        assertThat(admin.get("status").asText()).isEqualTo("banned");
        assertThat(admin.get("isActive").asBoolean()).isFalse();
        assertThat(admin.has("lockedUntil")).isTrue();
        assertThat(admin.toString()).doesNotContain("secret");

        u.setLockedUntil(Instant.now().minusSeconds(5));   // khoa tam da het han -> khong con bao khoa
        assertThat(AdminUserView.of(u, null).temporarilyLocked()).isFalse();
        assertThat(AdminUserView.of(u, null).lockedUntil()).isNull();
    }

    @Test
    void reviewRequestAcceptsOptionalPaymentFields() throws Exception {
        ReviewRequest empty = mapper.readValue("{}", ReviewRequest.class);
        assertThat(empty.paymentMethod()).isNull();
        ReviewRequest full = mapper.readValue(
                "{\"note\":\"ok\",\"paymentMethod\":\"bank_transfer\",\"paymentReference\":\"FT123\"}",
                ReviewRequest.class);
        assertThat(full.paymentMethod()).isEqualTo("bank_transfer");
        assertThat(validator.validate(full)).isEmpty();
    }


    @Test
    void slugsDropVietnameseDiacritics() {
        assertThat(Slugs.of("Quán Phở Hà Nội")).isEqualTo("quan-pho-ha-noi");
        assertThat(Slugs.of("Đồng  Quê & Co.")).isEqualTo("dong-que-co");
        assertThat(Slugs.of("  !!!  ")).isEqualTo("restaurant");
        assertThat(Slugs.of(null)).isEqualTo("restaurant");
    }
}
