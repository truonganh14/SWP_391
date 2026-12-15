package com.dineaura.payment;

import com.dineaura.branch.Branch;
import com.dineaura.common.ApiException;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.customer.GuestSession;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantRepository;
import com.dineaura.restaurant.RestaurantSettings;
import com.dineaura.security.AuthUser;
import com.dineaura.table.Table;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaymentAnalyticsServiceTest {
    private final TenantService tenants = mock(TenantService.class);
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final RestaurantRepository restaurants = mock(RestaurantRepository.class);
    private final PaymentAnalyticsService service = new PaymentAnalyticsService(tenants, mongo, restaurants);

    @Test
    void aggregatesChainPeriodPreviousPeriodBranchesHeatmapAndDurationBuckets() {
        var owner = new AuthUser("owner-1", "", "", Role.OWNER, "tenant-1", null);
        when(tenants.getCurrentRestaurantId()).thenReturn("tenant-1");
        when(restaurants.findById("tenant-1")).thenReturn(Optional.of(restaurantWithZone("Asia/Ho_Chi_Minh")));

        Branch b1 = branch("b1", "Chi nhánh 1");
        Branch b2 = branch("b2", "Chi nhánh 2");
        when(mongo.find(any(Query.class), eq(Branch.class))).thenReturn(List.of(b1, b2));

        // Period: 2026-12-08 .. 2026-12-10 (3 days), Previous: 2026-12-05 .. 2026-12-07
        // 2026-12-09T11:30:00Z = 2026-12-09 18:30 ICT (Wednesday -> dayIndex = 2, hour = 18)
        Payment p1 = paid("p1", "b1", Instant.parse("2026-12-09T11:30:00Z"), Payment.METHOD_CASH, 120_000);
        Payment p2 = paid("p2", "b2", Instant.parse("2026-12-09T11:45:00Z"), Payment.METHOD_ONLINE, 80_000);
        // Previous period payment: 2026-12-06 12:00 ICT
        Payment prev = paid("p0", "b1", Instant.parse("2026-12-06T05:00:00Z"), Payment.METHOD_CASH, 100_000);

        // Two stream calls on Payment.class if today/yesterday fall outside range
        when(mongo.stream(any(Query.class), eq(Payment.class)))
                .thenReturn(Stream.of(p1, p2, prev), Stream.empty());

        GuestSession s1 = session(Instant.parse("2026-12-09T10:00:00Z"), Instant.parse("2026-12-09T10:20:00Z")); // 20m
        GuestSession s2 = session(Instant.parse("2026-12-09T11:00:00Z"), Instant.parse("2026-12-09T11:45:00Z")); // 45m
        GuestSession s3 = session(Instant.parse("2026-12-09T12:00:00Z"), Instant.parse("2026-12-09T13:15:00Z")); // 75m
        GuestSession s4 = session(Instant.parse("2026-12-09T13:00:00Z"), Instant.parse("2026-12-09T14:40:00Z")); // 100m
        when(mongo.stream(any(Query.class), eq(GuestSession.class))).thenReturn(Stream.of(s1, s2, s3, s4));
        when(mongo.count(any(Query.class), eq(Table.class))).thenReturn(10L);

        var report = service.report(owner, null, LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 10));

        assertThat(report.timezone()).isEqualTo("Asia/Ho_Chi_Minh");
        assertThat(report.totals()).isEqualTo(new PaymentRevenueService.Totals(200_000, 2, 120_000, 80_000));
        assertThat(report.previousTotals()).isEqualTo(new PaymentRevenueService.Totals(100_000, 1, 100_000, 0));
        assertThat(report.branches()).hasSize(2);
        assertThat(report.branches().get(0).totals().revenue()).isEqualTo(120_000);
        assertThat(report.branches().get(1).totals().revenue()).isEqualTo(80_000);
        assertThat(report.cells()).containsExactly(new PaymentAnalyticsService.Cell(2, 18, 200_000, 2));
        assertThat(report.operations().servedSessions()).isEqualTo(4);
        assertThat(report.operations().averageDurationMinutes()).isEqualTo(60.0);
        assertThat(report.operations().durationBuckets()).containsExactly(
                new PaymentAnalyticsService.DurationBucket("< 30 phút", 1),
                new PaymentAnalyticsService.DurationBucket("30 – 60 phút", 1),
                new PaymentAnalyticsService.DurationBucket("60 – 90 phút", 1),
                new PaymentAnalyticsService.DurationBucket("> 90 phút", 1));
    }

    @Test
    void scopesManagerToAssignedBranchAndEnrichesCellPayments() {
        var manager = new AuthUser("mgr-1", "", "", Role.MANAGER, "tenant-1", "b1");
        when(tenants.getCurrentRestaurantId()).thenReturn("tenant-1");
        when(tenants.getAccessibleBranchIds()).thenReturn(Set.of("b1"));
        Branch b1 = branch("b1", "Chi nhánh 1");
        when(tenants.requireBranch("b1")).thenReturn(b1);
        when(restaurants.findById("tenant-1")).thenReturn(Optional.of(restaurantWithZone("Asia/Ho_Chi_Minh")));
        when(mongo.find(any(Query.class), eq(Branch.class))).thenReturn(List.of(b1));

        // 2026-12-09T11:30:00Z = Wed 18:30 ICT (dayIndex=2, hour=18)
        Payment match = paid("p-match", "b1", Instant.parse("2026-12-09T11:30:00Z"), Payment.METHOD_ONLINE, 150_000);
        match.setStaffId("staff-1");
        match.setOnlineBankingDescription("DA1234567890");
        match.setInvoice(new Invoice("t1", "Bàn 05", List.of("o1"), List.of(), 150_000, 0, 150_000, true));

        Payment otherHour = paid("p-other", "b1", Instant.parse("2026-12-09T12:30:00Z"), Payment.METHOD_CASH, 50_000);
        when(mongo.stream(any(Query.class), eq(Payment.class))).thenReturn(Stream.of(match, otherHour));

        User cashier = new User();
        cashier.setId("staff-1");
        cashier.setName("Nguyễn Thu Ngân");
        when(mongo.find(any(Query.class), eq(User.class))).thenReturn(List.of(cashier));

        var list = service.cellPayments(manager, null, LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 10), 2, 18);

        assertThat(list).containsExactly(new PaymentAnalyticsService.CellPayment(
                "p-match", match.getPaidAt(), "Bàn 05", "Chi nhánh 1",
                "TRANSFER", 150_000, "Nguyễn Thu Ngân", "DA1234567890"));

        var queryCaptor = ArgumentCaptor.forClass(Query.class);
        verify(mongo).stream(queryCaptor.capture(), eq(Payment.class));
        assertThat(queryCaptor.getValue().getQueryObject())
                .containsEntry("restaurantId", "tenant-1")
                .containsEntry("branchId", "b1")
                .containsEntry("paymentSuccess", true);
    }

    @Test
    void rejectsInvalidRangeAndUnauthorizedRoles() {
        var staff = new AuthUser("s1", "", "", Role.STAFF, "tenant-1", "b1");
        assertThatThrownBy(() -> service.report(staff, "b1", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("không có quyền");

        var owner = new AuthUser("o1", "", "", Role.OWNER, "tenant-1", null);
        when(tenants.getCurrentRestaurantId()).thenReturn("tenant-1");
        assertThatThrownBy(() -> service.report(owner, null, LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 1)))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode").isEqualTo("INVALID_REPORT_RANGE");

        assertThatThrownBy(() -> service.cellPayments(owner, null, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7), 7, 10))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode").isEqualTo("INVALID_REPORT_CELL");
    }

    private static Restaurant restaurantWithZone(String tz) {
        var r = new Restaurant();
        var s = new RestaurantSettings();
        s.setTimezone(ZoneId.of(tz).getId());
        r.setSettings(s);
        return r;
    }

    private static Branch branch(String id, String name) {
        var b = new Branch();
        b.setId(id);
        b.setRestaurantId("tenant-1");
        b.setName(name);
        return b;
    }

    private static Payment paid(String id, String branchId, Instant paidAt, String method, double amount) {
        var p = new Payment();
        p.setId(id);
        p.setRestaurantId("tenant-1");
        p.setBranchId(branchId);
        p.setPaymentSuccess(true);
        p.setPaymentType(Payment.TYPE_ORDER);
        p.setPaidAt(paidAt);
        p.setMethod(method);
        p.setAmount(amount);
        return p;
    }

    private static GuestSession session(Instant createdAt, Instant endedAt) {
        var s = new GuestSession();
        s.setCreatedAt(createdAt);
        s.setEndedAt(endedAt);
        return s;
    }
}
