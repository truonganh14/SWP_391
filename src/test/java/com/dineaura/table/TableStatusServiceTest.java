package com.dineaura.table;

import com.dineaura.branch.Branch;
import com.dineaura.branch.BranchMutationLock;
import com.dineaura.common.ApiException;
import com.dineaura.realtime.TableStatusEventPublisher;
import com.dineaura.room.Room;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TableStatusServiceTest {
    private static final String RESTAURANT_ID = "6748762d9758a962e4dfbd80";
    private static final String BRANCH_ID = "6748762d9758a962e4dfbd81";
    private static final String ROOM_ID = "6748762d9758a962e4dfbd82";
    private static final String TABLE_ID = "6748762d9758a962e4dfbd83";
    private static final String SESSION_ID = "6748762d9758a962e4dfbd84";
    private static final String PAYMENT_ID = "6748762d9758a962e4dfbd85";

    private final TableStatusAccess access = mock(TableStatusAccess.class);
    private final TableRepository tables = mock(TableRepository.class);
    private final TableSessions sessions = mock(TableSessions.class);
    private final TableStatusRevisionRepository revisions = mock(TableStatusRevisionRepository.class);
    private final TableStatusEventPublisher publisher = mock(TableStatusEventPublisher.class);
    private final BranchMutationLock mutations = mock(BranchMutationLock.class);
    private final BranchMutationLock.Lease lease = mock(BranchMutationLock.Lease.class);
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final TableStatusService service = new TableStatusService(
            access, tables, sessions, revisions, publisher, mutations, mongo);

    @BeforeEach
    void setUp() {
        when(mutations.acquire(RESTAURANT_ID)).thenReturn(lease);
        when(revisions.next(RESTAURANT_ID, BRANCH_ID, TABLE_ID))
                .thenReturn(new TableStatusRevisionRepository.AllocatedRevisions(1L, 1L));
    }

    @Test
    void distinguishesDisabledUnavailableOccupiedAndAvailableWithoutFalseInference() {
        Table activeAvailable = table(true, true, null);
        Table activeUnavailable = table(true, false, null);
        Table inactive = table(false, true, null);
        Table deleted = table(true, true, true);

        assertThat(TableStatus.resolve(true, true, activeAvailable, false, null)).isEqualTo(TableStatus.AVAILABLE);
        assertThat(TableStatus.resolve(true, true, activeUnavailable, false, null)).isEqualTo(TableStatus.UNAVAILABLE);
        // Scanning QR opens a session but does not occupy the table until an order is placed.
        assertThat(TableStatus.resolve(true, true, activeAvailable, true, false)).isEqualTo(TableStatus.AVAILABLE);
        assertThat(TableStatus.resolve(true, true, activeUnavailable, true, false)).isEqualTo(TableStatus.UNAVAILABLE);
        assertThat(TableStatus.resolve(true, true, activeUnavailable, true, true)).isEqualTo(TableStatus.OCCUPIED);
        // Legacy open sessions with unavailable tables remain occupied until closed.
        assertThat(TableStatus.resolve(true, true, activeUnavailable, true, null)).isEqualTo(TableStatus.OCCUPIED);
        // Inactive table/room/branch or soft-deleted => DISABLED (never AVAILABLE or OCCUPIED)
        assertThat(TableStatus.resolve(true, true, inactive, false, null)).isEqualTo(TableStatus.DISABLED);
        assertThat(TableStatus.resolve(true, true, inactive, true, false)).isEqualTo(TableStatus.DISABLED);
        assertThat(TableStatus.resolve(true, false, activeAvailable, false, null)).isEqualTo(TableStatus.DISABLED);
        assertThat(TableStatus.resolve(false, true, activeAvailable, false, null)).isEqualTo(TableStatus.DISABLED);
        assertThat(TableStatus.resolve(true, true, deleted, false, null)).isEqualTo(TableStatus.DISABLED);
    }

    @Test
    void mapsEventTypesAccuratelyAndNeverEmitsTableAvailableForDisabledTable() {
        assertThat(TableStatusEventType.resolve(null, TableStatus.AVAILABLE, TableStatusTrigger.TABLE_CREATED))
                .isEqualTo(TableStatusEventType.TABLE_CREATED);
        assertThat(TableStatusEventType.resolve(TableStatus.AVAILABLE, TableStatus.OCCUPIED, TableStatusTrigger.ORDER_CREATED))
                .isEqualTo(TableStatusEventType.TABLE_OCCUPIED);
        assertThat(TableStatusEventType.resolve(TableStatus.OCCUPIED, TableStatus.AVAILABLE, TableStatusTrigger.GUEST_SESSION_CLOSED))
                .isEqualTo(TableStatusEventType.TABLE_AVAILABLE);
        assertThat(TableStatusEventType.resolve(TableStatus.AVAILABLE, TableStatus.UNAVAILABLE, TableStatusTrigger.TABLE_AVAILABILITY_CHANGED))
                .isEqualTo(TableStatusEventType.TABLE_STATUS_CHANGED);
        assertThat(TableStatusEventType.resolve(TableStatus.AVAILABLE, TableStatus.DISABLED, TableStatusTrigger.TABLE_DEACTIVATED))
                .isEqualTo(TableStatusEventType.TABLE_DISABLED);
        assertThat(TableStatusEventType.resolve(TableStatus.DISABLED, TableStatus.AVAILABLE, TableStatusTrigger.TABLE_ACTIVATED))
                .isEqualTo(TableStatusEventType.TABLE_ENABLED);
        assertThat(TableStatusEventType.resolve(TableStatus.DISABLED, TableStatus.DISABLED, TableStatusTrigger.GUEST_SESSION_CLOSED))
                .isEqualTo(TableStatusEventType.TABLE_STATUS_CHANGED);
    }

    @Test
    void opensGuestSessionSynchronizesTableAndPublishesOccupiedEventAfterCommit() {
        Branch branch = branch(true);
        Room room = room(true);
        Table current = table(true, true, null);
        Table updated = table(true, false, null);
        var openSession = new TableSessions.OpenSession(SESSION_ID, TABLE_ID, BRANCH_ID, 0.0, Instant.now(), false);

        when(mongo.findOne(any(Query.class), eq(Branch.class))).thenReturn(branch);
        when(mongo.findOne(any(Query.class), eq(Table.class))).thenReturn(current);
        when(mongo.findOne(any(Query.class), eq(Room.class))).thenReturn(room);
        when(sessions.openSession(current)).thenReturn(Optional.empty());
        when(sessions.openIfAbsent(current)).thenReturn(new TableSessions.OpenResult(openSession, true));
        when(tables.update(eq(current), any(Update.class))).thenReturn(updated);

        var result = service.openGuestSessionForTable(RESTAURANT_ID, BRANCH_ID, TABLE_ID);

        assertThat(result.statusChanged()).isTrue();
        assertThat(result.tableStatus().tableStatus()).isEqualTo(TableStatus.UNAVAILABLE);
        assertThat(result.tableStatus().guestSessionId()).isEqualTo(SESSION_ID);
        assertThat(result.tableStatus().isAvailable()).isFalse();

        ArgumentCaptor<TableStatusEvent> captor = ArgumentCaptor.forClass(TableStatusEvent.class);
        verify(publisher).publish(captor.capture());
        TableStatusEvent event = captor.getValue();
        assertThat(event.eventId()).isNotBlank();
        assertThat(event.eventType()).isEqualTo(TableStatusEventType.TABLE_STATUS_CHANGED);
        assertThat(event.tableStatus()).isEqualTo(TableStatus.UNAVAILABLE);
        assertThat(event.previousStatus()).isEqualTo(TableStatus.AVAILABLE);
        assertThat(event.guestSessionId()).isEqualTo(SESSION_ID);
        assertThat(event.version()).isEqualTo(1L);
        assertThat(event.branchRevision()).isEqualTo(1L);
        assertThat(event.trigger()).isEqualTo(TableStatusTrigger.GUEST_SESSION_OPENED);
    }

    @Test
    void doesNotEmitDuplicateEventWhenTableAlreadyHasOpenSession() {
        Branch branch = branch(true);
        Room room = room(true);
        Table current = table(true, false, null);
        var openSession = new TableSessions.OpenSession(SESSION_ID, TABLE_ID, BRANCH_ID, 0.0, Instant.now());

        when(mongo.findOne(any(Query.class), eq(Branch.class))).thenReturn(branch);
        when(mongo.findOne(any(Query.class), eq(Table.class))).thenReturn(current);
        when(mongo.findOne(any(Query.class), eq(Room.class))).thenReturn(room);
        when(sessions.openSession(current)).thenReturn(Optional.of(openSession));
        when(sessions.openIfAbsent(current)).thenReturn(new TableSessions.OpenResult(openSession, false));
        when(revisions.currentTableVersions(RESTAURANT_ID, BRANCH_ID, List.of(TABLE_ID)))
                .thenReturn(java.util.Map.of(TABLE_ID, 3L));

        var result = service.openGuestSessionForTable(RESTAURANT_ID, BRANCH_ID, TABLE_ID);

        assertThat(result.statusChanged()).isFalse();
        assertThat(result.tableStatus().version()).isEqualTo(3L);
        verifyNoInteractions(publisher);
        verify(tables, never()).update(any(), any());
    }

    @Test
    void blocksOpeningSessionOnInactiveTableWithoutEmittingAnyEvent() {
        when(mongo.findOne(any(Query.class), eq(Branch.class))).thenReturn(branch(true));
        when(mongo.findOne(any(Query.class), eq(Table.class))).thenReturn(table(false, true, null));

        assertThatThrownBy(() -> service.openGuestSessionForTable(RESTAURANT_ID, BRANCH_ID, TABLE_ID))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(api.getErrorCode()).isEqualTo("TABLE_INACTIVE");
                });
        verifyNoInteractions(publisher, sessions);
    }

    @Test
    void blocksPaymentReleaseWhenActiveOrderItemsRemainWithoutEmittingEvent() {
        Branch branch = branch(true);
        Room room = room(true);
        Table current = table(true, false, null);
        var openSession = new TableSessions.OpenSession(SESSION_ID, TABLE_ID, BRANCH_ID, 0.0, Instant.now());

        when(mongo.findOne(any(Query.class), eq(Branch.class))).thenReturn(branch);
        when(mongo.findOne(any(Query.class), eq(Table.class))).thenReturn(current);
        when(mongo.findOne(any(Query.class), eq(Room.class))).thenReturn(room);
        when(sessions.openSession(current)).thenReturn(Optional.of(openSession));
        when(sessions.closeOpenSession(current, SESSION_ID, lease))
                .thenThrow(ApiException.conflict("NOT_PAYMENT_YET", "The table has active order items."));

        var paymentEvent = new TableStatusService.PaymentSucceededContract(
                PAYMENT_ID, RESTAURANT_ID, BRANCH_ID, TABLE_ID, SESSION_ID, Instant.now());

        assertThatThrownBy(() -> service.onPaymentSucceeded(paymentEvent))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getErrorCode()).isEqualTo("NOT_PAYMENT_YET"));

        verify(tables, never()).update(any(), any());
        verifyNoInteractions(publisher);
    }

    @Test
    void releasesTableAndPublishesAvailableEventOnValidPaymentSucceededContract() {
        Branch branch = branch(true);
        Room room = room(true);
        Table current = table(true, false, null);
        Table released = table(true, true, null);
        var openSession = new TableSessions.OpenSession(SESSION_ID, TABLE_ID, BRANCH_ID, 0.0, Instant.now());

        when(mongo.findOne(any(Query.class), eq(Branch.class))).thenReturn(branch);
        when(mongo.findOne(any(Query.class), eq(Table.class))).thenReturn(current);
        when(mongo.findOne(any(Query.class), eq(Room.class))).thenReturn(room);
        when(sessions.openSession(current)).thenReturn(Optional.of(openSession));
        when(sessions.closeOpenSession(current, SESSION_ID, lease)).thenReturn(true);
        when(tables.update(eq(current), any(Update.class))).thenReturn(released);
        when(sessions.openSession(released)).thenReturn(Optional.empty());

        var paymentEvent = new TableStatusService.PaymentSucceededContract(
                PAYMENT_ID, RESTAURANT_ID, BRANCH_ID, TABLE_ID, SESSION_ID, Instant.now());
        var result = service.onPaymentSucceeded(paymentEvent);

        assertThat(result.statusChanged()).isTrue();
        assertThat(result.tableStatus().tableStatus()).isEqualTo(TableStatus.AVAILABLE);
        assertThat(result.tableStatus().guestSessionId()).isNull();

        ArgumentCaptor<TableStatusEvent> captor = ArgumentCaptor.forClass(TableStatusEvent.class);
        verify(publisher).publish(captor.capture());
        assertThat(captor.getValue().eventType()).isEqualTo(TableStatusEventType.TABLE_AVAILABLE);
        assertThat(captor.getValue().trigger()).isEqualTo(TableStatusTrigger.PAYMENT_SUCCEEDED);
    }

    @Test
    void doesNotEmitEventWhenDatabaseUpdateFails() {
        Branch branch = branch(true);
        Room room = room(true);
        Table current = table(true, true, null);
        var openSession = new TableSessions.OpenSession(SESSION_ID, TABLE_ID, BRANCH_ID, 0.0, Instant.now());

        when(mongo.findOne(any(Query.class), eq(Branch.class))).thenReturn(branch);
        when(mongo.findOne(any(Query.class), eq(Table.class))).thenReturn(current);
        when(mongo.findOne(any(Query.class), eq(Room.class))).thenReturn(room);
        when(sessions.openSession(current)).thenReturn(Optional.empty());
        when(sessions.openIfAbsent(current)).thenReturn(new TableSessions.OpenResult(openSession, true));
        when(tables.update(eq(current), any(Update.class)))
                .thenThrow(ApiException.notFound("TABLE_NOT_FOUND", "Table disappeared."));

        assertThatThrownBy(() -> service.openGuestSessionForTable(RESTAURANT_ID, BRANCH_ID, TABLE_ID))
                .isInstanceOf(ApiException.class);
        verifyNoInteractions(publisher);
    }

    private static Branch branch(boolean active) {
        Branch b = new Branch();
        b.setId(BRANCH_ID);
        b.setRestaurantId(RESTAURANT_ID);
        b.setName("Branch 1");
        b.setIsActive(active);
        b.setIsDeleted(false);
        return b;
    }

    private static Room room(boolean active) {
        Room r = new Room();
        r.setId(ROOM_ID);
        r.setRestaurantId(RESTAURANT_ID);
        r.setBranchId(BRANCH_ID);
        r.setName("Main Hall");
        r.setIsActive(active);
        return r;
    }

    private static Table table(boolean active, boolean available, Boolean deleted) {
        Table t = new Table();
        t.setId(TABLE_ID);
        t.setRestaurantId(RESTAURANT_ID);
        t.setBranchId(BRANCH_ID);
        t.setRoomId(ROOM_ID);
        t.setName("T01");
        t.setCapacity(4);
        t.setIsActive(active);
        t.setIsAvailable(available);
        t.setIsDeleted(deleted);
        return t;
    }
}
