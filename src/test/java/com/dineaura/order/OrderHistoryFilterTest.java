package com.dineaura.order;

import com.dineaura.common.ApiException;
import com.dineaura.common.PageResult;
import com.dineaura.order.dto.HistoryFilter;
import com.dineaura.order.dto.OrderCard;
import com.dineaura.order.dto.OrderDetail;
import com.dineaura.security.AuthUser;
import com.dineaura.table.TableRepository;
import com.dineaura.tasknotif.TaskNotifService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** WF4 - BR4-20: loc lich su don theo ban, da/chua thanh toan, ten khach; chi tiet don dung chi nhanh. */
class OrderHistoryFilterTest {
    private final OrderRepository orders = mock(OrderRepository.class);
    private final OrderItemRepository items = mock(OrderItemRepository.class);
    private final TableRepository tables = mock(TableRepository.class);
    private final OrderService service = new OrderService(mock(BranchAccess.class), orders, items, tables,
            mock(TaskNotifService.class), mock(OrderEvents.class), mock(OrderStockService.class));
    private final AuthUser staff = new AuthUser("u1", "s@x.test", "Staff", null, "r1", "b1");
    private final LocalDate day = LocalDate.of(2026, 12, 14);

    private static Order order(String id, String tableId, boolean paid) {
        Order o = new Order();
        o.setId(id);
        o.setBranchId("b1");
        o.setTableId(tableId);
        o.setIsPaid(paid);
        o.setCreatedAt(Instant.parse("2026-12-14T05:00:00Z"));
        o.setSubtotal(100_000d);
        o.setTaxAmount(10_000d);
        o.setTotal(110_000d);
        return o;
    }

    private static OrderItem item(String orderId, String guest) {
        OrderItem i = new OrderItem();
        i.setId(orderId + "-i");
        i.setOrderId(orderId);
        i.setCreatedBy(guest);
        return i;
    }

    @BeforeEach
    void setUp() {
        Order a = order("oA", "tA", false);
        Order b = order("oB", "tB", true);
        when(orders.findAllByBranchIdAndCreatedAtBetweenOrderByCreatedAtDesc(eq("b1"), any(), any()))
                .thenReturn(List.of(a, b));
        when(orders.findById("oA")).thenReturn(Optional.of(a));
        when(items.findByOrderIdIn(anyCollection())).thenReturn(List.of(item("oA", "Nguyễn An"), item("oB", "Bình")));
        when(items.groupByOrder(anyCollection())).thenCallRealMethod();
        when(tables.findAllById(anyIterable())).thenReturn(List.of());
    }

    private List<String> ids(HistoryFilter filter) {
        PageResult<OrderCard> page = service.history(staff, "b1", day, filter, 1, 20);
        return page.items().stream().map(OrderCard::orderId).toList();
    }

    @Test
    void filtersByPaidTableAndGuestName() {
        assertThat(ids(new HistoryFilter(null, false, null))).containsExactly("oA");
        assertThat(ids(new HistoryFilter("tB", null, null))).containsExactly("oB");
        assertThat(ids(new HistoryFilter(null, null, "an"))).as("khong phan biet hoa thuong").containsExactly("oA");
        assertThat(ids(new HistoryFilter("tA", true, null))).as("phai khop moi dieu kien").isEmpty();
    }

    @Test
    void pagesAfterFiltering() {
        PageResult<OrderCard> page = service.history(staff, "b1", day, new HistoryFilter(null, null, "b"), 2, 1);
        assertThat(page.total()).isEqualTo(1);
        assertThat(page.items()).isEmpty();
    }

    @Test
    void detailHasTaxAndGuestsAndRejectsOtherBranch() {
        OrderDetail detail = service.detail(staff, "b1", "oA");
        assertThat(detail.subtotal()).isEqualTo(100_000d);
        assertThat(detail.taxAmount()).isEqualTo(10_000d);
        assertThat(detail.guests()).containsExactly("Nguyễn An");

        assertThatThrownBy(() -> service.detail(staff, "other-branch", "oA")).isInstanceOf(ApiException.class);
    }
}
