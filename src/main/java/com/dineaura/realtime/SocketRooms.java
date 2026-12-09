package com.dineaura.realtime;

import com.dineaura.model.enums.Role;

/**
 * Ten phong Socket.IO (giong backend cu):
 * - user:{userId}                       gui rieng 1 nguoi
 * - restaurant:{ROLE}:{restaurantId}    1 role trong ca nha hang (vd OWNER)
 * - branch:{ROLE}:{branchId}            1 role trong 1 chi nhanh (STAFF, KDS, MANAGER...)
 * - session:{sessionId}                 tat ca khach dang ngoi 1 ban
 */
public final class SocketRooms {
    private SocketRooms() {
    }

    public static String user(String userId) {
        return "user:" + userId;
    }

    public static String restaurantRole(Role role, String restaurantId) {
        return "restaurant:" + role.name() + ":" + restaurantId;
    }

    public static String branchRole(Role role, String branchId) {
        return "branch:" + role.name() + ":" + branchId;
    }

    public static String session(String sessionId) {
        return "session:" + sessionId;
    }
}
