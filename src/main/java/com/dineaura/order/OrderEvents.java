package com.dineaura.order;

import com.dineaura.realtime.RealtimeNotifier;
import com.dineaura.realtime.SocketRooms;
import com.dineaura.user.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Noi DUY NHAT phat su kien socket khi don thay doi (khach dat/sua/xoa, nhan vien duyet/huy, bep doi trang thai).
 * Gui toi: nhan vien, bep, quan ly chi nhanh, chu nha hang va khach dang ngoi ban do.
 * Payload: { tableId, orderId, orderItemId?, status? } - frontend nhan duoc thi tai lai danh sach.
 */
@Component
@RequiredArgsConstructor
public class OrderEvents {
    private final RealtimeNotifier notifier;

    // Phat su kien don hang (socket) cho nhan vien, bep, quan ly, chu va khach cung ban
    public void send(String event, Order order) {
        send(event, order, null, null);
    }

    // Phat su kien don hang kem id mon va trang thai moi
    public void send(String event, Order order, String orderItemId, String status) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("tableId", order.getTableId());
        payload.put("orderId", order.getId());
        if (orderItemId != null) payload.put("orderItemId", orderItemId);
        if (status != null) payload.put("status", status);

        notifier.emit(event, payload, List.of(
                SocketRooms.branchRole(Role.STAFF, order.getBranchId()),
                SocketRooms.branchRole(Role.KDS, order.getBranchId()),
                SocketRooms.branchRole(Role.MANAGER, order.getBranchId()),
                SocketRooms.restaurantRole(Role.OWNER, order.getRestaurantId()),
                SocketRooms.session(order.getGuestSessionId())));
    }
}
