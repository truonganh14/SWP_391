package com.dineaura.menu;

import com.dineaura.activity.AuditLog;
import com.dineaura.activity.AuditLogWriter;
import com.dineaura.branch.Branch;
import com.dineaura.branch.BranchMutationLock;
import com.dineaura.common.tenant.TenantContext;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.menu.service.MenuAvailabilityService;
import com.dineaura.menu.service.MenuRealtimePublisher;
import com.dineaura.menu.service.impl.BranchMenuItemServiceImpl;
import com.dineaura.security.AuthUser;
import com.dineaura.user.Role;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** WF3 - BR3-14 (T303): doi cau hinh menu chi nhanh thi ghi nhat ky truoc/sau; khong doi gia tri thi khong ghi. */
class BranchMenuAuditLogTest {
    private static final String REST_ID = "65f000000000000000000001";
    private static final String BRANCH_ID = "65f000000000000000000002";
    private static final String ITEM_ID = "65f000000000000000000020";
    private static final String OWNER_ID = "65f000000000000000000077";

    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final DefaultMenuItemRepository defaults = mock(DefaultMenuItemRepository.class);
    private final BranchMenuItemRepository branchItems = mock(BranchMenuItemRepository.class);
    private final BranchMenuItemSoldOutRepository soldOuts = mock(BranchMenuItemSoldOutRepository.class);
    private final TenantService tenants = mock(TenantService.class);
    private final BranchMutationLock mutations = mock(BranchMutationLock.class);
    private final BranchMenuItemServiceImpl service = new BranchMenuItemServiceImpl(
            mock(MenuAvailabilityService.class), defaults, branchItems, soldOuts, tenants,
            mock(MenuRealtimePublisher.class), mutations, new AuditLogWriter(mongo));
    private final BranchMenuItem assigned = new BranchMenuItem();

    @BeforeEach
    void setUp() {
        AuthUser owner = new AuthUser(OWNER_ID, "owner@x.test", "Owner", Role.OWNER, REST_ID, null);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(owner, null, List.of()));
        Branch branch = new Branch();
        branch.setId(BRANCH_ID);
        branch.setRestaurantId(REST_ID);
        DefaultMenuItem pho = new DefaultMenuItem();
        pho.setId(ITEM_ID);
        pho.setRestaurantId(REST_ID);
        pho.setName("Phở bò");
        pho.setIsActive(true);
        when(tenants.currentContext()).thenReturn(new TenantContext(OWNER_ID, Role.OWNER,
                TenantContext.Scope.RESTAURANT, REST_ID, Set.of(BRANCH_ID)));
        when(tenants.requireBranch(BRANCH_ID)).thenReturn(branch);
        when(tenants.requireBranchForUser(owner, BRANCH_ID)).thenReturn(branch);
        var lease = mock(BranchMutationLock.Lease.class);
        when(mutations.acquire(REST_ID)).thenReturn(lease);
        when(defaults.findByIdAndRestaurantIdAndIsDeletedNot(ITEM_ID, REST_ID, true)).thenReturn(Optional.of(pho));
        when(branchItems.findByRestaurantIdAndBranchIdAndDefaultMenuItemId(REST_ID, BRANCH_ID, ITEM_ID))
                .thenReturn(Optional.of(assigned));
        when(branchItems.save(any())).thenAnswer(call -> call.getArgument(0));
        when(branchItems.insert(any(BranchMenuItem.class))).thenAnswer(call -> call.getArgument(0));
        when(soldOuts.saveAll(any())).thenAnswer(call -> call.getArgument(0));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private AuditLog onlyLog() {
        var log = ArgumentCaptor.forClass(AuditLog.class);
        verify(mongo, times(1)).insert(log.capture());
        assertThat(log.getValue().getBranchId()).isEqualTo(BRANCH_ID);
        assertThat(log.getValue().getRestaurantId()).isEqualTo(REST_ID);
        assertThat(log.getValue().getActorName()).isEqualTo("Owner");
        return log.getValue();
    }

    @Test
    void assigningAnItemIsLogged() {
        when(branchItems.findByRestaurantIdAndBranchIdAndDefaultMenuItemId(REST_ID, BRANCH_ID, ITEM_ID))
                .thenReturn(Optional.empty());
        service.assignItem(BRANCH_ID, ITEM_ID, 60000d);
        AuditLog log = onlyLog();
        assertThat(log.getAction()).isEqualTo("MENU_ITEM_ASSIGNED");
        assertThat(log.getAfter()).containsEntry("Giá riêng", 60000d);
    }

    @Test
    void priceChangeIsLoggedOnceWithBeforeAndAfter() {
        assigned.setCustomPrice(50000d);
        service.updateCustomPrice(BRANCH_ID, ITEM_ID, 60000d);
        service.updateCustomPrice(BRANCH_ID, ITEM_ID, 60000d);
        AuditLog log = onlyLog();
        assertThat(log.getBefore()).containsEntry("Giá riêng", 50000d);
        assertThat(log.getAfter()).containsEntry("Giá riêng", 60000d);
    }

    @Test
    void visibilityChangeIsLoggedOnce() {
        assigned.setHidden(false);
        service.updateHidden(BRANCH_ID, ITEM_ID, true);
        service.updateHidden(BRANCH_ID, ITEM_ID, true);
        assertThat(onlyLog().getBefore()).containsEntry("Ẩn khỏi menu", false);
    }

    @Test
    void soldOutChangeIsLoggedOnce() {
        BranchMenuItemSoldOut today = new BranchMenuItemSoldOut();
        today.setIsSoldOut(false);
        when(soldOuts.findAllForDay(any(ObjectId.class), any(ObjectId.class), any(), any())).thenReturn(List.of(today));
        service.updateSoldOut(BRANCH_ID, ITEM_ID, true);
        service.updateSoldOut(BRANCH_ID, ITEM_ID, true);
        AuditLog log = onlyLog();
        assertThat(log.getBefore()).containsEntry("Hết món", false);
        assertThat(log.getAfter()).containsEntry("Hết món", true);
    }
}
