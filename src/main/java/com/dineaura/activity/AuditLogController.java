package com.dineaura.activity;

import com.dineaura.common.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/branches/{branchId}/audit-logs")
@PreAuthorize("hasAnyRole('OWNER','MANAGER')")
@RequiredArgsConstructor
class AuditLogController {
    private final AuditLogService logs;

    @GetMapping
    Object list(@PathVariable String branchId,
                @RequestParam(required = false) String search,
                @RequestParam(required = false) String category,
                @RequestParam(required = false) String role,
                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                @RequestParam(required = false) Integer page,
                @RequestParam(required = false) Integer limit) {
        return ApiResponse.ok(logs.list(branchId, search, category, role, from, to, page, limit));
    }

    @GetMapping("/{logId}")
    Object detail(@PathVariable String branchId, @PathVariable String logId) {
        return ApiResponse.ok(logs.detail(branchId, logId));
    }
}
