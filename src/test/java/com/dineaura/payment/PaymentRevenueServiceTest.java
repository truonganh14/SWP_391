package com.dineaura.payment;

import com.dineaura.branch.Branch;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.menu.dto.TopMenuItemResponse;
import com.dineaura.menu.dto.TopMenuItemsReportResponse;
import com.dineaura.menu.service.MenuAnalyticsService;
import com.dineaura.security.AuthUser;
import com.dineaura.user.Role;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class PaymentRevenueServiceTest {
    @Test
    void scopesManagerToBranchAndTotalsPaidCashOnlineAndProducts() {
        var manager = new AuthUser("manager", "", "", Role.MANAGER, "tenant", "branch");
        var tenants = mock(TenantService.class);
        var mongo = mock(MongoTemplate.class);
        var menu = mock(MenuAnalyticsService.class);
        var service = new PaymentRevenueService(tenants, mongo, menu);
        when(tenants.getCurrentRestaurantId()).thenReturn("tenant");
        when(tenants.getAccessibleBranchIds()).thenReturn(Set.of("branch"));
        var branch = new Branch();
        branch.setId("branch");
        branch.setName("Demo");
        when(tenants.requireBranch("branch")).thenReturn(branch);
        when(mongo.find(any(Query.class), eq(Branch.class))).thenReturn(List.of(branch));
        when(mongo.stream(any(Query.class), eq(Payment.class))).thenReturn(
                Stream.of(paid("cash", 99_000), paid("online", 110_000)));

        LocalDate day = LocalDate.of(2026, 12, 10);
        var product = new TopMenuItemResponse("dish", "dish", "Món mẫu", 2, 2, 209_000, 209_000);
        when(menu.topSellingByScope("branch", day.toString(), day.toString(), null, 10)).thenReturn(
                new TopMenuItemsReportResponse("branch", "branch", "Asia/Ho_Chi_Minh",
                        day.toString(), day.toString(), List.of(product)));
        var report = service.report(manager, null, day, day);

        var query = ArgumentCaptor.forClass(Query.class);
        verify(mongo).stream(query.capture(), eq(Payment.class));
        assertThat(query.getValue().getQueryObject())
                .containsEntry("restaurantId", "tenant")
                .containsEntry("branchId", "branch")
                .containsEntry("paymentSuccess", true);
        assertThat(report).containsEntry("totals", new PaymentRevenueService.Totals(209_000, 2, 99_000, 110_000))
                .containsEntry("topProducts", List.of(product));
    }

    private Payment paid(String method, long amount) {
        var payment = new Payment();
        payment.setAmount((double) amount);
        payment.setMethod(method);
        payment.setBranchId("branch");
        payment.setPaymentSuccess(true);
        payment.setPaidAt(Instant.parse("2026-12-09T18:30:00Z"));
        payment.setInvoice(new Invoice("table", "Bàn 1", List.of("order"), List.of(
                new Invoice.Line("line", "dish", "Món mẫu", 1, amount, 0, amount)), amount, 0, amount, true));
        return payment;
    }
}
