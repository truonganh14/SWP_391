package com.dineaura.service;

import com.dineaura.model.GuestSession;
import com.dineaura.repository.GuestSessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Mo / tim phien ngoi ban. Mot ban chi co mot phien dang mo; khach sau quet QR vao chung phien. */
@Service
@RequiredArgsConstructor
public class GuestSessionService {
    private final GuestSessionRepository sessionRepository;

    public GuestSession openOrGet(String restaurantId, String branchId, String tableId) {
        var exact = sessionRepository
                .findFirstByRestaurantIdAndBranchIdAndTableIdAndEndedAtIsNull(restaurantId, branchId, tableId);
        if (exact.isPresent()) {
            return exact.get();
        }
        // Du lieu cu co the co phien thieu restaurantId/branchId: dung lai va bo sung.
        var legacy = sessionRepository.findFirstByTableIdAndEndedAtIsNullOrderByCreatedAtDesc(tableId);
        if (legacy.isPresent()) {
            GuestSession s = legacy.get();
            boolean dirty = false;
            if (s.getRestaurantId() == null) {
                s.setRestaurantId(restaurantId);
                dirty = true;
            }
            if (s.getBranchId() == null) {
                s.setBranchId(branchId);
                dirty = true;
            }
            return dirty ? sessionRepository.save(s) : s;
        }
        GuestSession s = new GuestSession();
        s.setRestaurantId(restaurantId);
        s.setBranchId(branchId);
        s.setTableId(tableId);
        return sessionRepository.save(s);
    }
}
