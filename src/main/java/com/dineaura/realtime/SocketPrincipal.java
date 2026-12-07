package com.dineaura.realtime;

import com.dineaura.model.enums.Role;

import java.time.Instant;

/**
 * Ai dang ket noi socket. Nhan vien: role != null, sessionId = null.
 * Khach tai ban: role = null (CUSTOMER), sessionId = phien ngoi ban.
 */
public record SocketPrincipal(String userId, Role role, String restaurantId, String branchId,
                              String sessionId, Instant expiresAt) {

    public boolean isCustomer() {
        return role == null;
    }
}
