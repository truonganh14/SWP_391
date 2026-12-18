package com.dineaura.customer;

import com.dineaura.common.ApiException;
import com.dineaura.realtime.RealtimeNotifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** WF4 - BR4-4, BR4-5 (T402): gio doi thi phat cart:updated cho ca ban; sua cung luc khong ghi de nhau. */
class SessionCartServiceTest {
    private final SessionCartRepository carts = mock(SessionCartRepository.class);
    private final GuestSessionRepository sessions = mock(GuestSessionRepository.class);
    private final RealtimeNotifier notifier = mock(RealtimeNotifier.class);
    private final SessionCartService service =
            new SessionCartService(carts, sessions, mock(CustomerMenuService.class), notifier);
    private final GuestPrincipal guest = new GuestPrincipal("g1", "An", "s1", false);

    @BeforeEach
    void setUp() {
        GuestSession session = new GuestSession();
        session.setId("s1");
        when(sessions.findById("s1")).thenReturn(Optional.of(session));
        when(carts.existsById("s1")).thenReturn(true);
        when(carts.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    private static SessionCart cart(String item, int quantity) {
        SessionCart.Line line = new SessionCart.Line();
        line.setMenuItemId(item);
        line.setQuantity(quantity);
        SessionCart cart = new SessionCart();
        cart.setId("s1");
        cart.getItems().add(line);
        return cart;
    }

    @Test
    void everyChangeBroadcastsTheWholeCartToTheSession() {
        when(carts.findById("s1")).thenReturn(Optional.of(cart("pho", 3)));
        Map<String, Object> view = service.clear(guest);
        assertThat(view.get("totalQuantity")).isEqualTo(0);
        verify(notifier).emit("cart:updated", view, "session:s1");
    }

    @Test
    void staleCartIsReadAgainSoTheOtherGuestsChangeIsKept() {
        when(carts.findById("s1")).thenReturn(Optional.of(cart("pho", 2)), Optional.of(cart("pho", 5)));
        when(carts.save(any())).thenThrow(new OptimisticLockingFailureException("stale"))
                .thenAnswer(call -> call.getArgument(0));
        service.removeOrdered("s1", "An", Map.of("pho", 2));
        verify(carts, times(2)).save(any());
        verify(notifier).emit(eq("cart:updated"),
                argThat(view -> ((Map<?, ?>) view).get("totalQuantity").equals(3)), eq("session:s1"));
    }

    @Test
    void repeatedConflictReturnsCartConflictInsteadOfOverwriting() {
        when(carts.findById("s1")).thenAnswer(call -> Optional.of(cart("pho", 2)));
        when(carts.save(any())).thenThrow(new OptimisticLockingFailureException("stale"));
        assertThatThrownBy(() -> service.clear(guest)).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getErrorCode()).isEqualTo("CART_CONFLICT");
            assertThat(e.getStatus().value()).isEqualTo(409);
        });
        verifyNoInteractions(notifier);
    }
}
