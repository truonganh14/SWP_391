package com.dineaura.menu;

import com.dineaura.branch.Branch;
import com.dineaura.branch.BranchService;
import com.dineaura.common.ApiException;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.menu.dto.CreateDefaultMenuItemRequest;
import com.dineaura.menu.service.BranchMenuItemService;
import com.dineaura.menu.service.impl.DefaultMenuItemServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DefaultMenuItemServiceTest {
    @Mock DefaultMenuItemRepository itemRepository;
    @Mock CategoryRepository categoryRepository;
    @Mock TenantService tenantService;

    @InjectMocks DefaultMenuItemServiceImpl service;

    private static final String REST_ID = "65f000000000000000000001";
    private static final String CAT_ID = "65f000000000000000000010";
    private static final String ITEM_ID = "65f000000000000000000020";

    @Test
    void createRejectsZeroOrNegativePrice_BR17() {
        when(tenantService.getCurrentRestaurantId()).thenReturn(REST_ID);
        var req = new CreateDefaultMenuItemRequest(
                "Phở bò", CAT_ID, "Ngon", List.of(), 0d, null, null, false, 10d);

        assertThatThrownBy(() -> service.create(req))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo("INVALID_FIELDS");
        verify(itemRepository, never()).save(any());
    }

    @Test
    void createValidatesImageUrlsAndAllowsOptionalTagsIngredients_WF3_4_15() {
        when(tenantService.getCurrentRestaurantId()).thenReturn(REST_ID);
        Category cat = new Category();
        cat.setId(CAT_ID);
        cat.setRestaurantId(REST_ID);
        cat.setName("Món nước");
        when(categoryRepository.findByIdAndRestaurantId(CAT_ID, REST_ID)).thenReturn(Optional.of(cat));

        var invalidUrlReq = new CreateDefaultMenuItemRequest(
                "Phở bò", CAT_ID, "Ngon", List.of("ftp://bad-host/pho.jpg"), 65000d, null, null, false, 8d);

        assertThatThrownBy(() -> service.create(invalidUrlReq))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo("INVALID_FIELDS");
        verify(itemRepository, never()).save(any());
    }

    @Test
    void createAndSoftDeleteSuccess() {
        Category cat = new Category();
        cat.setId(CAT_ID);
        cat.setRestaurantId(REST_ID);
        cat.setName("Món nước");

        when(tenantService.getCurrentRestaurantId()).thenReturn(REST_ID);
        when(categoryRepository.findByIdAndRestaurantId(CAT_ID, REST_ID)).thenReturn(Optional.of(cat));
        when(itemRepository.save(any(DefaultMenuItem.class))).thenAnswer(inv -> {
            DefaultMenuItem i = inv.getArgument(0);
            if (i.getId() == null) i.setId(ITEM_ID);
            return i;
        });

        var created = service.create(new CreateDefaultMenuItemRequest(
                "Phở bò", CAT_ID, "Phở truyền thống", List.of("https://img.test/pho.jpg"),
                65000d, null, null, false, 8d));

        assertThat(created.basePrice()).isEqualTo(65000d);
        assertThat(created.customTaxRate()).isEqualTo(8d);
        assertThat(created.isActive()).isTrue();
        assertThat(created.images()).containsExactly("https://img.test/pho.jpg");

        DefaultMenuItem stored = new DefaultMenuItem();
        stored.setId(ITEM_ID);
        stored.setRestaurantId(REST_ID);
        when(itemRepository.findByIdAndRestaurantIdAndIsDeletedNot(ITEM_ID, REST_ID, true))
                .thenReturn(Optional.of(stored));

        service.delete(ITEM_ID);
        assertThat(stored.getIsDeleted()).isTrue();
    }

    @Test
    void createRejectsDuplicateDishName_R002a() {
        Category cat = new Category();
        cat.setId(CAT_ID);
        cat.setRestaurantId(REST_ID);
        cat.setName("Món nước");

        when(tenantService.getCurrentRestaurantId()).thenReturn(REST_ID);
        when(categoryRepository.findByIdAndRestaurantId(CAT_ID, REST_ID)).thenReturn(Optional.of(cat));
        when(itemRepository.existsByRestaurantIdAndNameIgnoreCaseAndIsDeletedNot(REST_ID, "Phở bò", true))
                .thenReturn(true);

        var req = new CreateDefaultMenuItemRequest(
                "Phở bò", CAT_ID, "Ngon", List.of(), 65000d, null, null, false, 8d);

        assertThatThrownBy(() -> service.create(req))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo("DUPLICATE_DISH_NAME");
        verify(itemRepository, never()).save(any());
    }

    @Test
    void createAutoAssignsToEnabledBranchesAtBasePrice_BR3_15() {
        BranchService branches = mock(BranchService.class);
        BranchMenuItemService branchMenuItems = mock(BranchMenuItemService.class);
        var autoService = new DefaultMenuItemServiceImpl(itemRepository, categoryRepository, tenantService, branches, branchMenuItems);

        Category cat = new Category();
        cat.setId(CAT_ID);
        cat.setRestaurantId(REST_ID);
        cat.setName("Món nước");
        Branch enabled = new Branch();
        enabled.setId("65f000000000000000000031");

        when(tenantService.getCurrentRestaurantId()).thenReturn(REST_ID);
        when(categoryRepository.findByIdAndRestaurantId(CAT_ID, REST_ID)).thenReturn(Optional.of(cat));
        when(itemRepository.save(any(DefaultMenuItem.class))).thenAnswer(inv -> {
            DefaultMenuItem i = inv.getArgument(0);
            i.setId(ITEM_ID);
            return i;
        });
        when(branches.branchesWithAutoAssignedNewMenuItems()).thenReturn(List.of(enabled));

        autoService.create(new CreateDefaultMenuItemRequest(
                "Bún chả", CAT_ID, "", List.of(), 55000d, null, null, false, 8d));

        verify(branchMenuItems).assignItem("65f000000000000000000031", ITEM_ID, 55000d);
        verifyNoMoreInteractions(branchMenuItems);
    }
}
