package com.dineaura.activity;

import com.dineaura.branch.Branch;
import com.dineaura.common.ApiException;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.restaurant.RestaurantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.security.access.prepost.PreAuthorize;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditLogServiceTest {
    private static final String BRANCH_ID = "65a000000000000000000001";
    private static final String RESTAURANT_ID = "65a000000000000000000002";

    @Mock TenantService tenants;
    @Mock MongoTemplate mongo;
    @Mock RestaurantRepository restaurants;

    private AuditLogService service;
    private Branch branch;

    @BeforeEach
    void setUp() {
        service = new AuditLogService(tenants, mongo, restaurants);
        branch = new Branch();
        branch.setId(BRANCH_ID);
        branch.setRestaurantId(RESTAURANT_ID);
    }

    @Test
    void listsOnlyTheRequestedBranchWithFiltersAndPageMetadata() {
        AuditLog log = logWithSensitiveSnapshot();
        stubBranch();
        when(restaurants.findById(RESTAURANT_ID)).thenReturn(Optional.empty());
        when(mongo.count(any(Query.class), eq(AuditLog.class))).thenReturn(24L, 12L);
        when(mongo.find(any(Query.class), eq(AuditLog.class))).thenReturn(List.of(log));

        var result = service.list(BRANCH_ID, "price", "menu", "OWNER",
                LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-15"), 2, 10);

        assertEquals(1, result.items().size());
        assertEquals(24, result.totalUnfiltered());
        assertEquals(12, result.pagination().total());
        assertEquals(2, result.pagination().page());
        assertEquals(11, result.supportedCategories().size());
        assertTrue(result.detailSupported());
        assertFalse(result.items().get(0).getBefore().containsKey("cassoToken"));
        assertFalse(result.items().get(0).getChanges().stream().anyMatch(change -> "password".equals(change.get("field"))));

        ArgumentCaptor<Query> queryCaptor = ArgumentCaptor.forClass(Query.class);
        verify(mongo).find(queryCaptor.capture(), eq(AuditLog.class));
        String query = queryCaptor.getValue().getQueryObject().toString();
        assertTrue(query.contains(BRANCH_ID));
        assertTrue(query.contains(RESTAURANT_ID));
        assertTrue(query.contains("price"));
    }

    @Test
    void rejectsDetailOutsideTheRequestedBranch() {
        stubBranch();
        when(mongo.findOne(any(Query.class), eq(AuditLog.class))).thenReturn(null);

        ApiException failure = assertThrows(ApiException.class,
                () -> service.detail(BRANCH_ID, "65a000000000000000000099"));

        assertEquals("AUDIT_LOG_NOT_FOUND", failure.getErrorCode());
        verify(mongo).findOne(any(Query.class), eq(AuditLog.class));
    }

    @Test
    void rejectsDateRangesLongerThanOneYearBeforeReadingLogs() {
        stubBranch();
        ApiException failure = assertThrows(ApiException.class,
                () -> service.list(BRANCH_ID, null, null, null,
                        LocalDate.parse("2025-12-01"), LocalDate.parse("2026-12-02"), 1, 10));

        assertEquals("INVALID_AUDIT_LOG_RANGE", failure.getErrorCode());
        verifyNoInteractions(mongo);
    }

    @Test
    void apiIsRestrictedToOwnerAndManager() {
        PreAuthorize guard = AuditLogController.class.getAnnotation(PreAuthorize.class);

        assertEquals("hasAnyRole('OWNER','MANAGER')", guard.value());
    }

    private static AuditLog logWithSensitiveSnapshot() {
        AuditLog log = new AuditLog();
        log.setBefore(new LinkedHashMap<>(Map.of("price", 39000, "cassoToken", "must-not-leak")));
        log.setAfter(Map.of("price", 42000));
        Map<String, Object> secret = new LinkedHashMap<>();
        secret.put("field", "password");
        secret.put("before", "hash-a");
        secret.put("after", "hash-b");
        Map<String, Object> safe = new LinkedHashMap<>();
        safe.put("field", "price");
        safe.put("before", 39000);
        safe.put("after", 42000);
        log.setChanges(new ArrayList<>(List.of(secret, safe)));
        return log;
    }

    private void stubBranch() {
        when(tenants.requireBranch(BRANCH_ID)).thenReturn(branch);
    }
}
