package com.dineaura.menu.service;

import com.dineaura.menu.DefaultMenuItem;

/**
 * Publishes realtime branch menu availability updates (sold-out and visibility toggles)
 * to branch staff, KDS, owner, and open guest sessions (BR3-6).
 */
public interface MenuRealtimePublisher {
    void publishMenuStatusChange(String restaurantId, String branchId, DefaultMenuItem item,
                                 Boolean isSoldOut, Boolean isHidden);
}
