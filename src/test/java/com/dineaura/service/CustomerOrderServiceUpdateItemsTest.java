package com.dineaura.service;

import com.dineaura.dto.request.UpdateOrderItemsRequest;
import com.dineaura.exception.ApiException;
import com.dineaura.model.Order;
import com.dineaura.model.OrderItem;
import com.dineaura.model.OrderItemStatus;
import com.dineaura.realtime.RealtimeNotifier;
import com.dineaura.repository.GuestRepository;
import com.dineaura.repository.OrderItemRepository;
import com.dineaura.repository.OrderRepository;
import com.dineaura.security.GuestPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * "Sua don" cua khach: frontend (man hinh "Sua don") luon gui lai TOAN BO mon dang sua kem so luong hien tai, ke ca
 * mon chi doi ghi chu, nen so luong bang hien tai phai la hop le; chi tu choi khi muon TANG.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CustomerOrderServiceUpdateItemsTest {
    static final GuestPrincipal GUEST = new GuestPrincipal("g1", "An", "s1", false);

    @Mock OrderRepository orderRepository;
    @Mock OrderItemRepository orderItemRepository;
    @Mock GuestRepository guestRepository;
    @Mock RealtimeNotifier notifier;
    @InjectMocks CustomerOrderService service;

    Order order;
    OrderItem pho, cafe;

    @BeforeEach
    void setUp() {
        order = new Order();
        order.setId("o1");
        order.setGuestSessionId("s1");
        order.setTableId("t1");
        pho = item("i1", 3, OrderItemStatus.PENDING);
        cafe = item("i2", 2, OrderItemStatus.PENDING);
        when(orderRepository.findById("o1")).thenReturn(java.util.Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenAnswer(i -> i.getArgument(0));
        when(orderItemRepository.findByOrderId("o1")).thenReturn(List.of(pho, cafe));
        when(guestRepository.existsBySessionIdAndName("s1", "An")).thenReturn(true);
    }

    private static OrderItem item(String id, int quantity, String status) {
        OrderItem oi = new OrderItem();
        oi.setId(id);
        oi.setOrderId("o1");
        oi.setQuantity(quantity);
        oi.setStatus(status);
        oi.setPriceSnapshot(10_000d);
        oi.setTaxRateSnapshot(0d);
        return oi;
    }

    private static UpdateOrderItemsRequest.Item line(String id, Integer quantity, String note) {
        return new UpdateOrderItemsRequest.Item(id, quantity, note, "An");
    }

    @Test
    void resendingTheCurrentQuantityIsAllowedSoAnItemCanChangeOnlyItsNote() {
        service.updateItems(GUEST, "o1", new UpdateOrderItemsRequest(List.of(
                line("i1", 3, "it cay"),        // so luong giu nguyen, chi doi ghi chu
                line("i2", 1, null))));         // giam 2 -> 1

        assertThat(pho.getQuantity()).isEqualTo(3);
        assertThat(pho.getNote()).isEqualTo("it cay");
        assertThat(cafe.getQuantity()).isEqualTo(1);
        assertThat(order.getSubtotal()).isEqualTo(40_000d);   // 3*10k + 1*10k
    }

    @Test
    void increasingTheQuantityIsStillRejectedAndNothingIsSaved() {
        assertThatThrownBy(() -> service.updateItems(GUEST, "o1", new UpdateOrderItemsRequest(List.of(
                line("i2", 1, null), line("i1", 4, null)))))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo("INVALID_FIELDS"));

        // Khong ghi gi xuong DB (ke ca mon hop le dung truoc dong loi): entity chi ton tai trong request nay.
        verify(orderItemRepository, never()).saveAll(any());
        verify(orderRepository, never()).save(any(Order.class));
        verifyNoInteractions(notifier);
    }
}
