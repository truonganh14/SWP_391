package com.dineaura.menu.service.impl;

import com.dineaura.customer.GuestSession;
import com.dineaura.customer.GuestSessionRepository;
import com.dineaura.menu.DefaultMenuItem;
import com.dineaura.menu.service.MenuRealtimePublisher;
import com.dineaura.realtime.RealtimeNotifier;
import com.dineaura.realtime.SocketEvents;
import com.dineaura.realtime.SocketRooms;
import com.dineaura.user.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Broadcasts menuItem:soldOut realtime events to branch roles, restaurant owner,
 * and every active guest session of the affected branch (BR3-6).
 */
@Service
@RequiredArgsConstructor
public class MenuRealtimePublisherImpl implements MenuRealtimePublisher {
    private final GuestSessionRepository guestSessionRepository;
    private final RealtimeNotifier notifier;

    @Override
    public void publishMenuStatusChange(String restaurantId, String branchId, DefaultMenuItem item,
                                        Boolean isSoldOut, Boolean isHidden) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("restaurantId", restaurantId);
        payload.put("branchId", branchId);
        payload.put("defaultMenuItemId", item.getId());
        payload.put("name", item.getName());
        if (isSoldOut != null) {
            payload.put("isSoldOut", isSoldOut);
        }
        if (isHidden != null) {
            payload.put("hidden", isHidden);
        }

        List<String> rooms = new ArrayList<>();
        rooms.add(SocketRooms.branchRole(Role.KDS, branchId));
        rooms.add(SocketRooms.branchRole(Role.STAFF, branchId));
        rooms.add(SocketRooms.branchRole(Role.MANAGER, branchId));
        rooms.add(SocketRooms.restaurantRole(Role.OWNER, restaurantId));
        for (GuestSession session : guestSessionRepository.findByBranchIdAndEndedAtIsNull(branchId)) {
            rooms.add(SocketRooms.session(session.getId()));
        }
        notifier.emit(SocketEvents.MENU_ITEM_SOLD_OUT, payload, rooms);
    }
}
