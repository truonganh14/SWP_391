package com.dineaura.customer;

import com.dineaura.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Nut "Chuyen ban" o So do ban cua nhan vien (BR2-23). */
@RestController
@RequestMapping("/api/tables")
@RequiredArgsConstructor
@Tag(name = "Table")
@SecurityRequirement(name = "bearerAuth")
public class TableTransferController {
    private final TableTransferService transfers;

    // Than request chuyen ban: ban hien tai, phien ban, ban dich
    public record TransferRequest(@NotBlank String tableId, @NotBlank String guestSessionId,
                                  @NotBlank String targetTableId) {}

    // API nut Chuyen ban (Staff, So do ban)
    @Operation(summary = "Move an open guest session to another table",
            description = "Keeps the session, cart, orders and item statuses. The target must have no active order items.")
    @PutMapping("/transfer-session")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','STAFF')")
    public ResponseEntity<Map<String, Object>> transfer(@Valid @RequestBody TransferRequest request) {
        return ApiResponse.ok(transfers.transfer(request.tableId(), request.guestSessionId(), request.targetTableId()));
    }
}
