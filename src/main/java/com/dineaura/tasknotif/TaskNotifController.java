package com.dineaura.tasknotif;

import com.dineaura.common.ApiResponse;
import com.dineaura.security.AuthUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** WF4 - Nut chuong thong bao cua admin-fe (BR4-27, BR4-28). */
@Tag(name = "WF4 Task notifications")
@RestController
@RequestMapping("/api/task-notifs")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','STAFF')")
@RequiredArgsConstructor
public class TaskNotifController {
    private final TaskNotifInbox inbox;

    @Operation(summary = "Thong bao 24 gio gan nhat cua cac chi nhanh duoc phep xem")
    @GetMapping
    public ResponseEntity<Map<String, Object>> list() {
        return ApiResponse.ok(inbox.recent());
    }

    @Operation(summary = "Nhan mot thong bao")
    @PutMapping("/{id}/take")
    public ResponseEntity<Map<String, Object>> take(@AuthenticationPrincipal AuthUser me, @PathVariable String id) {
        return ApiResponse.ok(inbox.take(me, id));
    }
}
