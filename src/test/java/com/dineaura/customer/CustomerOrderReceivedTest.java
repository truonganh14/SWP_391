package com.dineaura.customer;

import com.dineaura.common.ApiException;
import com.dineaura.order.Order;
import com.dineaura.order.OrderEvents;
import com.dineaura.order.OrderItem;
import com.dineaura.order.OrderItemRepository;
import com.dineaura.order.OrderItemStatus;
import com.dineaura.order.OrderRepository;
import com.dineaura.payment.PaymentRepository;
import com.dineaura.realtime.SocketEvents;
import com.dineaura.table.TableRepository;
import com.dineaura.table.TableStatusService;
import com.dineaura.tasknotif.TaskNotifService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** WF4 - BR4-21: khach xac nhan da nhan mon; chi mon served, khong doi trang thai, bam lai giu gio cu. */
class CustomerOrderReceivedTest {
    private final OrderRepository orders = mock(OrderRepository.class);
    private final OrderItemRepository items = mock(OrderItemRepository.class);
    private final OrderEvents events = mock(OrderEvents.class);
    private final CustomerOrderService service = new CustomerOrderService(
            mock(BranchOpenCheck.class), mock(CustomerService.class), mock(CustomerMenuService.class),
            mock(GuestSessionRepository.class), mock(GuestRepository.class), orders, items, mock(TableRepository.class),
            mock(TaskNotifService.class), events, new ObjectMapper(), mock(SessionCartService.class),
            mock(PaymentRepository.class), mock(TableStatusService.class), mock(com.dineaura.inventory.InventoryService.class),
            mock(com.dineaura.order.OrderStockService.class));

    private final GuestPrincipal guest = new GuestPrincipal("g1", "An", "s1", false);
    private final Order order = new Order();
    private final OrderItem pho = new OrderItem();

    @BeforeEach
    void setUp() {
        order.setId("o1");
        order.setGuestSessionId("s1");
        pho.setId("i1");
        pho.setOrderId("o1");
        pho.setNameSnapshot("Pho");
        when(items.findById("i1")).thenReturn(Optional.of(pho));
        when(orders.findById("o1")).thenReturn(Optional.of(order));
        when(items.save(any(OrderItem.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void servedItemGetsReceivedAtAndKeepsItsStatus() {
        pho.setStatus(OrderItemStatus.SERVED);

        OrderItem saved = service.markReceived(guest, "i1");

        assertThat(saved.getReceivedAt()).isNotNull();
        assertThat(saved.getStatus()).isEqualTo(OrderItemStatus.SERVED);
        verify(events).send(eq(SocketEvents.ORDER_UPDATE), eq(order), eq("i1"), eq(OrderItemStatus.SERVED));
    }

    @Test
    void itemNotServedYetIsRejected() {
        pho.setStatus(OrderItemStatus.READY);

        assertThatThrownBy(() -> service.markReceived(guest, "i1"))
                .isInstanceOf(ApiException.class).hasMessageContaining("chua duoc mang ra");
        verify(items, never()).save(any());
    }

    @Test
    void secondClickKeepsTheFirstTime() {
        Instant first = Instant.parse("2026-12-14T05:00:00Z");
        pho.setStatus(OrderItemStatus.SERVED);
        pho.setReceivedAt(first);

        assertThat(service.markReceived(guest, "i1").getReceivedAt()).isEqualTo(first);
        verify(items, never()).save(any());
        verify(events, never()).send(anyString(), any(), any(), any());
    }

    @Test
    void itemOfAnotherTableIsForbidden() {
        pho.setStatus(OrderItemStatus.SERVED);
        order.setGuestSessionId("other");

        assertThatThrownBy(() -> service.markReceived(guest, "i1")).isInstanceOf(ApiException.class);
        verify(items, never()).save(any());
    }
}
