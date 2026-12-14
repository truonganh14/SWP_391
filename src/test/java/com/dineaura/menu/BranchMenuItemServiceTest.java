package com.dineaura.menu;

import com.dineaura.branch.Branch;
import com.dineaura.branch.BranchMutationLock;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.customer.GuestSession;
import com.dineaura.customer.GuestSessionRepository;
import com.dineaura.menu.service.MenuAvailabilityService;
import com.dineaura.menu.service.MenuRealtimePublisher;
import com.dineaura.menu.service.impl.BranchMenuItemServiceImpl;
import com.dineaura.menu.service.impl.MenuRealtimePublisherImpl;
import com.dineaura.realtime.RealtimeNotifier;
import com.dineaura.realtime.SocketEvents;
import com.dineaura.security.AuthUser;
import com.dineaura.user.Role;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BranchMenuItemServiceTest {
    @Mock MenuAvailabilityService menuAvailabilityService;
    @Mock DefaultMenuItemRepository defaultMenuItemRepository;
    @Mock BranchMenuItemRepository branchMenuItemRepository;
    @Mock BranchMenuItemSoldOutRepository soldOutRepository;
    @Mock GuestSessionRepository guestSessionRepository;
    @Mock TenantService tenantService;
    @Mock RealtimeNotifier notifier;
    @Mock BranchMutationLock mutations;
    @Mock BranchMutationLock.Lease lease;

    private BranchMenuItemServiceImpl service;

    private static final String REST_ID = "65f000000000000000000001";
    private static final String BRANCH_ID = "65f000000000000000000002";
    private static final String ITEM_ID = "65f000000000000000000020";

    @BeforeEach
    void setUp() {
        MenuRealtimePublisher realtimePublisher = new MenuRealtimePublisherImpl(guestSessionRepository, notifier);
        service = new BranchMenuItemServiceImpl(
                menuAvailabilityService,
                defaultMenuItemRepository,
                branchMenuItemRepository,
                soldOutRepository,
                tenantService,
                realtimePublisher,
                mutations
        );
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void soldOutAllowsKdsUserAndEmitsRealtimeToKdsStaffManagerOwnerAndOpenSessions_KDS03() {
        AuthUser kdsUser = new AuthUser("65f000000000000000000077", "kds@test.com", "Kitchen", Role.KDS, REST_ID, BRANCH_ID);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(kdsUser, null, List.of()));

        Branch branch = new Branch();
        branch.setId(BRANCH_ID);
        branch.setRestaurantId(REST_ID);

        DefaultMenuItem item = new DefaultMenuItem();
        item.setId(ITEM_ID);
        item.setRestaurantId(REST_ID);
        item.setName("Cơm tấm");

        GuestSession session = new GuestSession();
        session.setId("65f000000000000000000099");
        session.setBranchId(BRANCH_ID);

        when(tenantService.requireBranchForUser(kdsUser, BRANCH_ID)).thenReturn(branch);
        when(mutations.acquire(REST_ID)).thenReturn(lease);
        when(defaultMenuItemRepository.findByIdAndRestaurantIdAndIsDeletedNot(ITEM_ID, REST_ID, true))
                .thenReturn(Optional.of(item));
        when(branchMenuItemRepository.findByRestaurantIdAndBranchIdAndDefaultMenuItemId(REST_ID, BRANCH_ID, ITEM_ID))
                .thenReturn(Optional.of(new BranchMenuItem()));
        when(soldOutRepository.findAllForDay(any(ObjectId.class), any(ObjectId.class), any(), any()))
                .thenReturn(List.of());
        when(soldOutRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(guestSessionRepository.findByBranchIdAndEndedAtIsNull(BRANCH_ID)).thenReturn(List.of(session));

        BranchMenuItemSoldOut saved = service.updateSoldOut(BRANCH_ID, ITEM_ID, true);
        assertThat(saved.getIsSoldOut()).isTrue();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<String>> roomsCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(notifier).emit(eq(SocketEvents.MENU_ITEM_SOLD_OUT), any(), roomsCaptor.capture());
        Collection<String> rooms = roomsCaptor.getValue();
        assertThat(rooms).contains(
                "branch:KDS:" + BRANCH_ID,
                "branch:STAFF:" + BRANCH_ID,
                "branch:MANAGER:" + BRANCH_ID,
                "restaurant:OWNER:" + REST_ID,
                "session:" + session.getId()
        );
    }

    @Test
    void updateCustomPriceAndResetToDefaultPrice_BM02() {
        Branch branch = new Branch();
        branch.setId(BRANCH_ID);
        branch.setRestaurantId(REST_ID);

        DefaultMenuItem item = new DefaultMenuItem();
        item.setId(ITEM_ID);
        item.setRestaurantId(REST_ID);
        item.setBasePrice(50000d);

        BranchMenuItem existing = new BranchMenuItem();
        existing.setRestaurantId(REST_ID);
        existing.setBranchId(BRANCH_ID);
        existing.setDefaultMenuItemId(ITEM_ID);

        when(tenantService.requireBranch(BRANCH_ID)).thenReturn(branch);
        when(mutations.acquire(REST_ID)).thenReturn(lease);
        when(defaultMenuItemRepository.findByIdAndRestaurantIdAndIsDeletedNot(ITEM_ID, REST_ID, true))
                .thenReturn(Optional.of(item));
        when(branchMenuItemRepository.findByRestaurantIdAndBranchIdAndDefaultMenuItemId(REST_ID, BRANCH_ID, ITEM_ID))
                .thenReturn(Optional.of(existing));
        when(branchMenuItemRepository.save(any(BranchMenuItem.class))).thenAnswer(inv -> inv.getArgument(0));

        BranchMenuItem updated = service.updateCustomPrice(BRANCH_ID, ITEM_ID, 68000d);
        assertThat(updated.getCustomPrice()).isEqualTo(68000d);

        BranchMenuItem reset = service.resetCustomPrice(BRANCH_ID, ITEM_ID);
        assertThat(reset.getCustomPrice()).isNull();
    }

    @Test
    void assignsAnActiveItemWithTheSelectedPriceAndRejectsARepeat() {
        var branch = new Branch();
        branch.setId(BRANCH_ID);
        branch.setRestaurantId(REST_ID);
        var item = new DefaultMenuItem();
        item.setId(ITEM_ID);
        item.setRestaurantId(REST_ID);
        item.setName("Pho");
        item.setBasePrice(55000d);

        when(tenantService.requireBranch(BRANCH_ID)).thenReturn(branch);
        when(mutations.acquire(REST_ID)).thenReturn(lease);
        when(defaultMenuItemRepository.findByIdAndRestaurantIdAndIsDeletedNot(ITEM_ID, REST_ID, true))
                .thenReturn(Optional.of(item));
        when(branchMenuItemRepository.insert(any(BranchMenuItem.class))).thenAnswer(inv -> inv.getArgument(0));

        BranchMenuItem assigned = service.assignItem(BRANCH_ID, ITEM_ID, 60000d);
        assertThat(assigned.getDefaultMenuItemId()).isEqualTo(ITEM_ID);
        assertThat(assigned.getCustomPrice()).isEqualTo(60000d);
        assertThat(assigned.getHidden()).isFalse();

        when(branchMenuItemRepository.findByRestaurantIdAndBranchIdAndDefaultMenuItemId(REST_ID, BRANCH_ID, ITEM_ID))
                .thenReturn(Optional.of(assigned));
        assertThatThrownBy(() -> service.assignItem(BRANCH_ID, ITEM_ID, 65000d))
                .isInstanceOf(com.dineaura.common.ApiException.class)
                .hasMessageContaining("đã được gán");
    }
}
