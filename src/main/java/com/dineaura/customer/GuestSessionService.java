package com.dineaura.customer;

import com.dineaura.common.ApiException;
import com.dineaura.table.Table;
import com.dineaura.table.TableStatusService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Mo / tim phien ngoi ban. Mot ban chi co mot phien dang mo (INV-1); khach sau quet QR vao chung phien.
 * Phien moi di qua TableStatusService de mo duoi khoa nha hang, giu ban va bao so do ban (BR2-10, BR4-1).
 */
@Service
@RequiredArgsConstructor
public class GuestSessionService {
    private final GuestSessionRepository sessionRepository;
    private final TableStatusService tableStatus;

    // Mo phien ban moi khi khach dau tien quet QR, hoac lay phien dang mo
    public GuestSession openOrGet(String restaurantId, String branchId, Table table) {
        var exact = sessionRepository
                .findFirstByRestaurantIdAndBranchIdAndTableIdAndEndedAtIsNull(restaurantId, branchId, table.getId());
        if (exact.isPresent() && Boolean.FALSE.equals(table.getIsAvailable())) {
            return exact.get();
        }
        if (exact.isEmpty()) completeLegacySession(restaurantId, branchId, table.getId());
        String sessionId = tableStatus.openGuestSessionForTable(restaurantId, branchId, table.getId())
                .tableStatus().guestSessionId();
        return sessionRepository.findById(sessionId).orElseThrow(() ->
                ApiException.notFound("TABLE_NOT_FOUND", CustomerService.INVALID_TABLE_MESSAGE));
    }

    /** Du lieu cu co the co phien thieu restaurantId/branchId: bo sung de dung lai, khong mo phien thu hai. */
    private void completeLegacySession(String restaurantId, String branchId, String tableId) {
        sessionRepository.findFirstByTableIdAndEndedAtIsNullOrderByCreatedAtDesc(tableId)
                .filter(s -> s.getRestaurantId() == null || s.getBranchId() == null)
                .ifPresent(s -> {
                    if (s.getRestaurantId() == null) s.setRestaurantId(restaurantId);
                    if (s.getBranchId() == null) s.setBranchId(branchId);
                    sessionRepository.save(s);
                });
    }
}
