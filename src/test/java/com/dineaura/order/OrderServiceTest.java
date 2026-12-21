package com.dineaura.order;

import com.dineaura.common.ApiException;
import com.dineaura.order.dto.StaffUpdateItemRequest;
import com.dineaura.realtime.SocketEvents;
import com.dineaura.security.AuthUser;
import com.dineaura.table.TableRepository;
import com.dineaura.tasknotif.TaskNotifService;
import com.dineaura.user.Role;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** WF4 - T403 (BR4-11 phia nhan vien) va T404 (BR4-12, BR4-13, BR4-14). */
class OrderServiceTest {
    private final OrderRepository orders = mock(OrderRepository.class);
    private final OrderItemRepository items = mock(OrderItemRepository.class);
    private final OrderEvents events = mock(OrderEvents.class);
    private final OrderStockService orderStock = mock(OrderStockService.class);
    private final OrderService service = new OrderService(mock(BranchAccess.class), orders, items,
            mock(TableRepository.class), mock(TaskNotifService.class), events, orderStock);
    private final AuthUser staff = new AuthUser("u1", "u1@x.test", "Bình", Role.STAFF, "r1", "b1");
    private final Order order = order("o1");

    private static Order order(String id) {
        Order order = new Order();
        order.setId(id);
        order.setBranchId("b1");
        order.setTableId("t1");
        return order;
    }

    private static OrderItem item(String id, String status, String orderedAt) {
        OrderItem item = new OrderItem();
        item.setId(id);
        item.setOrderId("o1");
        item.setNameSnapshot(id);
        item.setStatus(status);
        item.setQuantity(2);
        item.setCreatedAt(Instant.parse("2026-12-18T" + orderedAt + ":00Z"));
        return item;
    }

    @BeforeEach
    void setUp() {
        when(orders.findById("o1")).thenReturn(Optional.of(order));
        when(items.groupByOrder(any())).thenReturn(Map.of());
    }

    @Test
    void confirmMovesEveryPendingItemAndLeavesTheRest() {
        OrderItem first = item("a", OrderItemStatus.PENDING, "01:00");
        OrderItem second = item("b", OrderItemStatus.PENDING, "01:00");
        OrderItem cookingItem = item("c", OrderItemStatus.COOKING, "01:00");
        OrderItem cancelled = item("d", OrderItemStatus.CANCELLED, "01:00");
        when(items.findByOrderId("o1")).thenReturn(List.of(first, second, cookingItem, cancelled));

        service.confirm(staff, "b1", "o1");

        assertThat(List.of(first, second)).extracting(OrderItem::getStatus).containsOnly(OrderItemStatus.CONFIRMED);
        assertThat(cookingItem.getStatus()).isEqualTo(OrderItemStatus.COOKING);
        assertThat(cancelled.getStatus()).isEqualTo(OrderItemStatus.CANCELLED);
        assertThat(order.getStaffId()).isEqualTo("u1");
        verify(events).send(SocketEvents.ORDER_CONFIRM, order);

        assertThatThrownBy(() -> service.confirm(staff, "b1", "o1")).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo("NOTHING_TO_CONFIRM"));
    }

    /** BR5-9, BR5-39 (AC4-14): kho khong du thi khong duyet; duyet duoc thi ghi so kho cho tung mon vua duyet. */
    @Test
    void confirmChecksStockFirstAndRecordsEveryConfirmedItem() {
        OrderItem first = item("a", OrderItemStatus.PENDING, "01:00");
        OrderItem second = item("b", OrderItemStatus.PENDING, "01:00");
        when(items.findByOrderId("o1")).thenReturn(List.of(first, second));
        doThrow(new ApiException(org.springframework.http.HttpStatus.BAD_REQUEST, "MENU_ITEM_INSUFFICIENT_STOCK", "het"))
                .when(orderStock).requireStock(eq(order), anyList(), eq(false));

        assertThatThrownBy(() -> service.confirm(staff, "b1", "o1")).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo("MENU_ITEM_INSUFFICIENT_STOCK"));
        assertThat(List.of(first, second)).extracting(OrderItem::getStatus).containsOnly(OrderItemStatus.PENDING);
        verify(items, never()).saveAll(any());
        verify(orderStock, never()).syncStock(any(), any(), any());

        org.mockito.Mockito.reset(orderStock);
        service.confirm(staff, "b1", "o1");
        verify(orderStock).requireStock(order, List.of(first, second), false);
        verify(orderStock).syncStock(staff, order, first);
        verify(orderStock).syncStock(staff, order, second);
    }

    /** BR5-38 -> BR5-40: tang so luong phai du kho; mon da duyet doi so luong hay huy thi ghi lai so kho. */
    @Test
    void staffEditsCheckStockForMoreAndSettleConfirmedItems() {
        order.setRestaurantId("r1");
        OrderItem confirmed = item("a", OrderItemStatus.CONFIRMED, "01:00");
        OrderItem pending = item("b", OrderItemStatus.PENDING, "01:00");
        when(items.findById("a")).thenReturn(Optional.of(confirmed));
        when(items.findById("b")).thenReturn(Optional.of(pending));
        when(items.findByOrderId("o1")).thenReturn(List.of(confirmed, pending));

        service.updateItem(staff, "b1", "a", new StaffUpdateItemRequest(5, null));
        verify(orderStock).requireStock(eq(order), org.mockito.ArgumentMatchers.argThat(list ->
                list.size() == 1 && list.get(0).getQuantity() == 3), eq(false));
        verify(orderStock).syncStock(staff, order, confirmed);

        service.updateItem(staff, "b1", "b", new StaffUpdateItemRequest(4, null));
        verify(orderStock).requireStock(eq(order), org.mockito.ArgumentMatchers.argThat(list ->
                list.size() == 1 && list.get(0).getQuantity() == 2), eq(true));
        verify(orderStock, never()).syncStock(staff, order, pending);

        service.cancelItem(staff, "b1", "a");
        verify(orderStock, org.mockito.Mockito.times(2)).syncStock(staff, order, confirmed);
        // BR5-38: moi lan sua hay huy deu bao cac ban tai lai thuc don.
        verify(orderStock, org.mockito.Mockito.times(2)).notifyPortionsChanged(order, confirmed);
        verify(orderStock).notifyPortionsChanged(order, pending);
    }

    @Test
    void kitchenQueueKeepsOnlyKitchenStatusesOldestFirst() {
        when(orders.findByBranchIdAndIsPaidFalseOrderByCreatedAtAsc("b1")).thenReturn(List.of(order, order("o2")));
        when(items.groupByOrder(any())).thenReturn(Map.of(
                "o1", List.of(item("pending", OrderItemStatus.PENDING, "01:00"),
                        item("ready", OrderItemStatus.READY, "01:30"),
                        item("served", OrderItemStatus.SERVED, "01:00")),
                "o2", List.of(item("cooking", OrderItemStatus.COOKING, "01:10"),
                        item("confirmed", OrderItemStatus.CONFIRMED, "01:20"),
                        item("cancelled", OrderItemStatus.CANCELLED, "01:00"))));

        assertThat(service.kitchenQueue(staff, "b1")).extracting("status").containsExactly(
                OrderItemStatus.COOKING, OrderItemStatus.CONFIRMED, OrderItemStatus.READY);
    }

    @Test
    void paidOrderCannotBeChangedByStaff() {
        order.setIsPaid(true);
        OrderItem pho = item("a", OrderItemStatus.PENDING, "01:00");
        when(items.findById("a")).thenReturn(Optional.of(pho));
        List<ThrowingCallable> changes = List.of(
                () -> service.confirm(staff, "b1", "o1"),
                () -> service.cancelItem(staff, "b1", "a"),
                () -> service.updateItem(staff, "b1", "a", new StaffUpdateItemRequest(1, null)));
        for (var change : changes) {
            assertThatThrownBy(change).isInstanceOfSatisfying(ApiException.class,
                    e -> assertThat(e.getErrorCode()).isEqualTo("ORDER_PAID"));
        }
        assertThat(pho.getStatus()).isEqualTo(OrderItemStatus.PENDING);
        verify(items, never()).save(any());
        verifyNoInteractions(events);
    }

    /** BR4-14: ngoai PaymentLifecycleService (order:paid), khong file nao tu emit su kien don hang. */
    @Test
    void orderEventsAreEmittedFromOnePlaceOnly() throws IOException {
        Pattern direct = Pattern.compile("emit\\(\\s*(SocketEvents\\.ORDER_|\"order:)");
        try (var files = Files.walk(Path.of("src/main/java"))) {
            var emitters = files.filter(path -> path.toString().endsWith(".java"))
                    .filter(path -> direct.matcher(read(path)).find())
                    .map(path -> path.getFileName().toString()).toList();
            assertThat(emitters).isSubsetOf("PaymentLifecycleService.java");
        }
    }

    private static String read(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
