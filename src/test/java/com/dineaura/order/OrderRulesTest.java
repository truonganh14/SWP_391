package com.dineaura.order;

import com.dineaura.common.ApiException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** WF4 - Quy tac cua mon trong don: chuyen trang thai, sua/huy va tinh tien. */
class OrderRulesTest {
    private static OrderItem item(String status, double price, int quantity, double taxRate) {
        OrderItem item = new OrderItem();
        item.setNameSnapshot("Pho bo");
        item.setStatus(status);
        item.setPriceSnapshot(price);
        item.setQuantity(quantity);
        item.setTaxRateSnapshot(taxRate);
        return item;
    }

    @Test
    void itemMovesForwardOneStepAtATime() {
        assertThat(OrderItemStatus.canMove("pending", "confirmed")).isTrue();
        assertThat(OrderItemStatus.canMove("confirmed", "cooking")).isTrue();
        assertThat(OrderItemStatus.canMove("cooking", "ready")).isTrue();
        assertThat(OrderItemStatus.canMove("ready", "served")).isTrue();
    }

    @Test
    void itemCannotSkipStepsOrGoBack() {
        assertThat(OrderItemStatus.canMove("pending", "cooking")).as("bep khong nau mon chua duyet").isFalse();
        assertThat(OrderItemStatus.canMove("confirmed", "ready")).isFalse();
        assertThat(OrderItemStatus.canMove("ready", "cooking")).isFalse();
        assertThat(OrderItemStatus.canMove("served", "ready")).isFalse();
        assertThat(OrderItemStatus.canMove("cancelled", "confirmed")).isFalse();
    }

    @Test
    void onlyItemsNotYetCookingCanBeEdited() {
        item("pending", 1, 1, 0).requireEditable();
        item("confirmed", 1, 1, 0).requireEditable();
        for (String status : List.of("cooking", "ready", "served", "cancelled")) {
            assertThatThrownBy(() -> item(status, 1, 1, 0).requireEditable())
                    .isInstanceOf(ApiException.class)
                    .hasMessageContaining(status);
        }
    }

    @Test
    void orderTotalSkipsCancelledItemsAndAddsTax() {
        Order order = new Order();
        order.recalculate(List.of(
                item("confirmed", 50_000, 2, 10),   // 100.000 + thue 10.000
                item("pending", 30_000, 1, 0),      //  30.000
                item("cancelled", 99_000, 3, 10))); // bo qua
        assertThat(order.getSubtotal()).isEqualTo(130_000);
        assertThat(order.getTaxAmount()).isEqualTo(10_000);
        assertThat(order.getTotal()).isEqualTo(140_000);
    }
}
