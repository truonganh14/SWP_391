package com.dineaura.customer;

import com.dineaura.activity.AuditLogWriter;
import com.dineaura.branch.Branch;
import com.dineaura.branch.BranchMutationLock;
import com.dineaura.common.ApiException;
import com.dineaura.common.Ids;
import com.dineaura.common.tenant.RoomTableAccess;
import com.dineaura.common.tenant.TenantContext;
import com.dineaura.order.Order;
import com.dineaura.order.OrderEvents;
import com.dineaura.order.OrderItem;
import com.dineaura.order.OrderItemStatus;
import com.dineaura.order.OrderRepository;
import com.dineaura.payment.PaymentRepository;
import com.dineaura.realtime.RealtimeNotifier;
import com.dineaura.realtime.SocketEvents;
import com.dineaura.realtime.SocketRooms;
import com.dineaura.table.Table;
import com.dineaura.table.TableStatusService;
import com.dineaura.table.TableStatusTrigger;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/**
 * Chuyen khach dang ngoi sang ban khac cung chi nhanh (BR2-23). Phien giu nguyen nen gio, don, gia va
 * trang thai mon khong doi; chi doi tableId cua phien va cua cac don chua thanh toan.
 */
@Service
@RequiredArgsConstructor
public class TableTransferService {
    private final RoomTableAccess access;
    private final BranchMutationLock mutations;
    private final GuestSessionRepository sessions;
    private final OrderRepository orders;
    private final PaymentRepository payments;
    private final MongoTemplate mongo;
    private final TableStatusService tableStatus;
    private final AuditLogWriter auditLogs;
    private final OrderEvents orderEvents;
    private final RealtimeNotifier realtime;

    // Ket qua chuyen ban gui cho khach (session:moved)
    public record Result(String sessionId, String fromTableId, String tableId, String tableName) {}

    // Chuyen ban: kiem tra quyen, ban dich trong, roi doi ban cua phien + don
    public Result transfer(String tableId, String guestSessionId, String targetTableId) {
        TenantContext tenant = access.context("manage_table");
        Table from = access.table(tableId);
        Table to = access.table(targetTableId);
        String sessionId = new ObjectId(Ids.require(guestSessionId, "guestSessionId")).toHexString();
        if (from.getId().equals(to.getId())) {
            throw ApiException.badRequest("SAME_TABLE", "Choose a different table.");
        }
        if (!from.getBranchId().equals(to.getBranchId())) {
            throw ApiException.conflict("TABLE_BRANCH_MISMATCH", "Guests can only move within their branch.");
        }
        List<String> waiting = openSessionIds(to);
        // Khoa ca phien o ban dich: khach o do co the dang dat don dau tien dung luc nay.
        return SessionMutationLock.within(sessionId, waiting.isEmpty() ? sessionId : waiting.get(0),
                () -> move(tenant, from.getId(), to.getId(), sessionId, waiting));
    }

    // Doi ban cua phien, don, dong phien trong o ban dich, cap nhat trang thai 2 ban
    private Result move(TenantContext tenant, String fromId, String toId, String sessionId, List<String> waiting) {
        try (var lease = mutations.acquire(tenant.restaurantId())) {
            // Doc lai sau khi giu khoa: nguoi khac co the vua doi ban hoac phien.
            Table from = access.table(fromId);
            Table to = access.table(toId);
            Branch branch = requireUsable(to);
            sessions.findById(sessionId).filter(GuestSession::open).filter(s -> fromId.equals(s.getTableId()))
                    .orElseThrow(() -> ApiException.conflict("SESSION_NOT_OPEN",
                            "The guest session is no longer open at this table."));
            if (payments.existsBySessionIdAndPaymentSuccessTrue(sessionId)) {
                throw ApiException.conflict("SESSION_ALREADY_PAID", "The guest session has been paid.");
            }
            List<String> replaced = openSessionIds(to);
            if (replaced.stream().anyMatch(this::hasActiveItems)) {
                throw ApiException.conflict("TARGET_TABLE_OCCUPIED", "The target table has active order items.");
            }
            if (!waiting.containsAll(replaced)) {
                throw ApiException.conflict("BRANCH_MUTATION_BUSY", "The target table has just changed. Retry shortly.");
            }

            var previous = tableStatus.captureTableStatuses(tenant.restaurantId(), branch.getId(), List.of(from, to));
            lease.checkpoint();
            replaced.forEach(this::close);
            // Don doi truoc, phien doi sau: neu dut giua chung thi bam chuyen lai la xong.
            mongo.updateMulti(query(where("guestSessionId").is(sessionId).and("isPaid").ne(true)),
                    Update.update("tableId", toId).currentDate("updatedAt"), Order.class);
            mongo.updateFirst(query(where("id").is(sessionId)),
                    Update.update("tableId", toId).currentDate("updatedAt"), GuestSession.class);
            setAvailable(toId, false);
            setAvailable(fromId, openSessionIds(from).isEmpty());

            auditLogs.record(tenant, branch, "table", "TABLE_SESSION_MOVED",
                    "Chuyển khách từ bàn " + from.getName() + " sang bàn " + to.getName() + ".",
                    "table", toId, to.getName(), Map.of("Bàn", from.getName()), Map.of("Bàn", to.getName()));
            tableStatus.publishTablesChanged(tenant.restaurantId(), branch.getId(), List.of(fromId, toId), previous,
                    TableStatusTrigger.GUEST_SESSION_MOVED, false);
            Result result = new Result(sessionId, fromId, toId, to.getName());
            realtime.emit(SocketEvents.SESSION_MOVED, result, Stream
                    .concat(Stream.of(sessionId), replaced.stream()).map(SocketRooms::session).toList());
            // Man nhan vien va bep tai lai de hien ten ban moi.
            orders.findByGuestSessionIdAndIsPaidFalse(sessionId)
                    .forEach(order -> orderEvents.send(SocketEvents.ORDER_UPDATE, order));
            return result;
        }
    }

    // Ban phai dang hoat dong va thuoc chi nhanh duoc phep
    private Branch requireUsable(Table table) {
        Branch branch = access.branch(table.getBranchId());
        if (!Boolean.TRUE.equals(branch.getIsActive())) {
            throw ApiException.conflict("BRANCH_INACTIVE", "The branch is inactive.");
        }
        if (!Boolean.TRUE.equals(access.room(table.getRoomId()).getIsActive())) {
            throw ApiException.conflict("ROOM_INACTIVE", "The room is inactive.");
        }
        if (Boolean.TRUE.equals(table.getIsDeleted()) || !Boolean.TRUE.equals(table.getIsActive())) {
            throw ApiException.conflict("TABLE_INACTIVE", "The table is inactive.");
        }
        return branch;
    }

    // Cac phien dang mo cua ban
    private List<String> openSessionIds(Table table) {
        return sessions.findByTableIdAndEndedAtIsNull(table.getId()).stream().map(GuestSession::getId).toList();
    }

    // Phien con mon chua huy (de biet ban dich co khach that hay khong)
    private boolean hasActiveItems(String sessionId) {
        List<String> orderIds = orders.findByGuestSessionIdOrderByCreatedAtAsc(sessionId).stream()
                .map(Order::getId).toList();
        return !orderIds.isEmpty() && mongo.exists(query(where("orderId").in(orderIds)
                .and("status").ne(OrderItemStatus.CANCELLED)), OrderItem.class);
    }

    // Dong phien ban (giai phong ban)
    private void close(String sessionId) {
        mongo.updateFirst(query(where("id").is(sessionId).and("endedAt").is(null)),
                Update.update("endedAt", Instant.now()).currentDate("updatedAt"), GuestSession.class);
    }

    // Dat ban trong / co khach
    private void setAvailable(String tableId, boolean available) {
        mongo.updateFirst(query(where("id").is(tableId)),
                Update.update("isAvailable", available).currentDate("updatedAt"), Table.class);
    }
}
