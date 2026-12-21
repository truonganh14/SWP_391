package com.dineaura.customer;

import com.dineaura.customer.dto.UpdateOrderItemsRequest;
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
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** WF4 - BR4-8: khach huy mon bang cach giam so luong ve 0; mon duoc xoa mem, khong mat khoi DB. */
class CustomerOrderCancelTest {
    private final GuestRepository guests = mock(GuestRepository.class);
    private final OrderRepository orders = mock(OrderRepository.class);
    private final OrderItemRepository items = mock(OrderItemRepository.class);
    private final OrderEvents events = mock(OrderEvents.class);
    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final CustomerOrderService service = new CustomerOrderService(
            mock(BranchOpenCheck.class), mock(CustomerService.class), mock(CustomerMenuService.class),
            mock(GuestSessionRepository.class), guests, orders, items, mock(TableRepository.class),
            mock(TaskNotifService.class), events, new ObjectMapper(), mock(SessionCartService.class), payments,
            mock(TableStatusService.class), mock(com.dineaura.inventory.InventoryService.class),
            mock(com.dineaura.order.OrderStockService.class));

    private final GuestPrincipal guest = new GuestPrincipal("g1", "An", "s1", false);

    private static OrderItem item(String id, double price, int quantity) {
        OrderItem item = new OrderItem();
        item.setId(id);
        item.setOrderId("o1");
        item.setNameSnapshot("Mon " + id);
        item.setStatus(OrderItemStatus.PENDING);
        item.setPriceSnapshot(price);
        item.setQuantity(quantity);
        item.setTaxRateSnapshot(0d);
        return item;
    }

    @Test
    void quantityZeroCancelsTheItemInsteadOfDeletingIt() {
        Order order = new Order();
        order.setId("o1");
        order.setGuestSessionId("s1");
        OrderItem pho = item("i1", 50_000, 2);
        OrderItem tea = item("i2", 10_000, 1);
        when(orders.findById("o1")).thenReturn(Optional.of(order));
        when(items.findByOrderId("o1")).thenReturn(List.of(pho, tea));
        when(guests.existsBySessionIdAndName("s1", "An")).thenReturn(true);
        when(orders.save(any(Order.class))).thenAnswer(call -> call.getArgument(0));

        Order saved = service.updateItems(guest, "o1", new UpdateOrderItemsRequest(
                List.of(new UpdateOrderItemsRequest.Item("i2", 0, null, "An"))));

        assertThat(tea.getStatus()).isEqualTo(OrderItemStatus.CANCELLED);
        assertThat(tea.getQuantity()).as("giu so luong goc de tra cuu").isEqualTo(1);
        assertThat(saved.getTotal()).as("mon huy khong tinh tien").isEqualTo(100_000);
        verify(items, never()).delete(any());
        verify(orders, never()).delete(any());
        verify(events).send(eq(SocketEvents.ORDER_UPDATE), eq(saved));
    }
}
