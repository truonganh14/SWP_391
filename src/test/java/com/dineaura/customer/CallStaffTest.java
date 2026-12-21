package com.dineaura.customer;

import com.dineaura.common.ApiException;
import com.dineaura.realtime.RealtimeNotifier;
import com.dineaura.restaurant.RestaurantRepository;
import com.dineaura.room.RoomRepository;
import com.dineaura.table.Table;
import com.dineaura.table.TableRepository;
import com.dineaura.tasknotif.TaskNotifService;
import com.dineaura.tasknotif.TaskNotifType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** WF4 - BR4-15, BR4-16 (T405): goi nhan vien, moi phien 1 lan / 60 giay. */
class CallStaffTest {
    private final BranchOpenCheck guard = mock(BranchOpenCheck.class);
    private final GuestSessionRepository sessions = mock(GuestSessionRepository.class);
    private final TableRepository tables = mock(TableRepository.class);
    private final TaskNotifService notifs = mock(TaskNotifService.class);
    private final RealtimeNotifier notifier = mock(RealtimeNotifier.class);
    private final CustomerService service = new CustomerService(guard, mock(GuestSessionService.class),
            mock(GuestRepository.class), sessions, mock(GuestTokenService.class), mock(RestaurantRepository.class),
            tables, mock(RoomRepository.class), notifs, notifier, new CallStaffThrottle());

    private static GuestPrincipal guestOf(String sessionId) {
        return new GuestPrincipal("g1", "An", sessionId, false);
    }

    @BeforeEach
    void setUp() {
        for (String id : new String[]{"s1", "s2"}) {
            GuestSession session = new GuestSession();
            session.setId(id);
            session.setRestaurantId("r1");
            session.setBranchId("b1");
            session.setTableId("t1");
            when(sessions.findById(id)).thenReturn(Optional.of(session));
        }
        Table table = new Table();
        table.setId("t1");
        table.setName("A1");
        when(tables.findById("t1")).thenReturn(Optional.of(table));
    }

    @Test
    void callCreatesATaskAndNotifiesBranchStaffAndOwner() {
        Map<String, Object> result = service.callStaff(guestOf("s1"), CallStaffType.REFILL_WATER, " 2 cốc ");
        assertThat(result).containsEntry("tableName", "A1").containsEntry("cooldownSeconds", 60L);
        verify(notifs).add(TaskNotifType.CUSTOMER_CALL, "Bàn A1: Cần thêm nước - 2 cốc", "t1", null, "r1", "b1", false);
        verify(notifier).emit(eq("staff:call"),
                argThat(event -> ((Map<?, ?>) event).get("requestType") == CallStaffType.REFILL_WATER),
                eq("branch:STAFF:b1"), eq("restaurant:OWNER:r1"));
    }

    @Test
    void secondCallWithinSixtySecondsIsRejectedPerSession() {
        assertThat(CallStaffThrottle.COOLDOWN).hasSeconds(60);
        service.callStaff(guestOf("s1"), CallStaffType.GENERAL_ASSISTANCE, null);
        assertThatThrownBy(() -> service.callStaff(guestOf("s1"), CallStaffType.CASH_PAYMENT, null))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus().value()).isEqualTo(429));
        assertThatCode(() -> service.callStaff(guestOf("s2"), null, null)).doesNotThrowAnyException();
    }

    @Test
    void failedCallDoesNotUseUpTheTurn() {
        when(guard.activeBranch("b1")).thenThrow(ApiException.badRequest("BRANCH_NOT_ACTIVE", "off")).thenReturn(null);
        assertThatThrownBy(() -> service.callStaff(guestOf("s1"), null, null)).isInstanceOf(ApiException.class);
        verifyNoInteractions(notifs, notifier);
        assertThatCode(() -> service.callStaff(guestOf("s1"), null, null)).doesNotThrowAnyException();
    }
}
