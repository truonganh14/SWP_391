package com.dineaura.payment;

import com.dineaura.branch.Branch;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.customer.GuestSession;
import com.dineaura.menu.dto.TopMenuItemsReportResponse;
import com.dineaura.menu.service.MenuAnalyticsService;
import com.dineaura.restaurant.RestaurantRepository;
import com.dineaura.table.TableStatusService;
import com.dineaura.table.TableStatusSnapshotResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class BranchAnalyticsServiceTest {
    private final TenantService tenants = mock(TenantService.class);
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final MenuAnalyticsService menu = mock(MenuAnalyticsService.class);
    private final TableStatusService tables = mock(TableStatusService.class);
    private final BranchAnalyticsService service = new BranchAnalyticsService(
            tenants, mongo, menu, tables, mock(RestaurantRepository.class));

    @Test
    void keepsTodayAndYesterdayIndependentOfTheSelectedPeriod() {
        mockBranch();
        var zone = ZoneId.of("Asia/Ho_Chi_Minh");
        var today = LocalDate.now(zone);
        var midnight = today.atStartOfDay(zone).toInstant();
        var current = paid("today", midnight, "cash", 60_000);
        var yesterday = paid("yesterday", midnight.minusSeconds(1), "online", 40_000);
        var earlier = paid("earlier", midnight.minusSeconds(12 * 86_400), "online", 100_000);
        when(mongo.stream(any(Query.class), eq(Payment.class)))
                .thenReturn(Stream.of(current, yesterday), Stream.of(current, yesterday, earlier));
        when(mongo.stream(any(Query.class), eq(GuestSession.class))).thenAnswer(call -> Stream.empty());
        when(menu.topSellingByBranch(eq("branch"), anyString(), anyString(), isNull(), eq(10)))
                .thenReturn(new TopMenuItemsReportResponse("branch", "branch", zone.getId(), "", "", List.of()));
        when(tables.snapshot(any(Branch.class))).thenReturn(new TableStatusSnapshotResponse("tenant", "branch", true,
                0, midnight, new TableStatusSnapshotResponse.Summary(0, 0, 0, 0, 0), List.of()));

        var sevenDays = service.report("branch", "7d");
        var thirtyDays = service.report("branch", "30d");

        assertThat(sevenDays.from()).isEqualTo(today.minusDays(6));
        assertThat(thirtyDays.from()).isEqualTo(today.minusDays(29));
        assertThat(sevenDays.today()).isEqualTo(thirtyDays.today()).isEqualTo(new PaymentRevenueService.Totals(60_000, 1, 60_000, 0));
        assertThat(sevenDays.yesterday()).isEqualTo(thirtyDays.yesterday()).isEqualTo(new PaymentRevenueService.Totals(40_000, 1, 0, 40_000));
        assertThat(sevenDays.totals().revenue()).isEqualTo(100_000);
        assertThat(thirtyDays.totals().revenue()).isEqualTo(200_000);
        assertThat(sevenDays.cells()).contains(new BranchAnalyticsService.Cell(today.getDayOfWeek().getValue() - 1, 0, 60_000, 1));
    }

    @Test
    void returnsOnlyPaymentsFromTheScopedWeekdayAndHour() {
        mockBranch();
        var matching = paid("hour-match", Instant.parse("2026-12-09T17:25:00Z"), "cash", 60_000);
        matching.setInvoice(new Invoice("table", "Bàn 4", List.of(), List.of(), 60_000, 0, 60_000, true));
        var otherHour = paid("other-hour", Instant.parse("2026-12-09T18:25:00Z"), "online", 40_000);
        when(mongo.stream(any(Query.class), eq(Payment.class))).thenReturn(Stream.of(matching, otherHour));

        var payments = service.cellPayments("branch", LocalDate.of(2026, 12, 4), LocalDate.of(2026, 12, 10), 3, 0);

        assertThat(payments).containsExactly(new BranchAnalyticsService.CellPayment(
                "hour-match", matching.getPaidAt(), "Bàn 4", "cash", 60_000));
        var query = ArgumentCaptor.forClass(Query.class);
        verify(mongo).stream(query.capture(), eq(Payment.class));
        assertThat(query.getValue().getQueryObject()).containsEntry("branchId", "branch")
                .containsEntry("restaurantId", "tenant").containsEntry("paymentSuccess", true);
    }

    private void mockBranch() {
        var branch = new Branch();
        branch.setId("branch");
        branch.setRestaurantId("tenant");
        when(tenants.requireBranch("branch")).thenReturn(branch);
    }

    private static Payment paid(String id, Instant at, String method, double amount) {
        var payment = new Payment();
        payment.setId(id);
        payment.setPaidAt(at);
        payment.setMethod(method);
        payment.setAmount(amount);
        return payment;
    }
}
