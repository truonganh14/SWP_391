package com.dineaura.realtime;

import com.dineaura.user.Role;

import java.time.Instant;

/**
 * Ai dang ket noi socket. Nhan vien: role != null, sessionId = null.
 * Khach tai ban: role = null (CUSTOMER), sessionId = phien ngoi ban.
 */
public record SocketPrincipal(String userId, Role role, String restaurantId, String branchId,
                              String sessionId, Instant expiresAt) {
    public static final String CLIENT_KEY = "principal";

    public boolean isCustomer() {
        return role == null;
    }
}
