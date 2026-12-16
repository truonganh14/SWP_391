package com.dineaura.menu;

import com.dineaura.common.ApiException;
import com.dineaura.common.GlobalExceptionHandler;
import com.dineaura.common.PageResult;
import com.dineaura.customer.dto.MenuItemView;
import com.dineaura.menu.controller.BranchMenuItemController;
import com.dineaura.menu.controller.CategoryController;
import com.dineaura.menu.controller.DefaultMenuItemController;
import com.dineaura.menu.controller.MenuAnalyticsController;
import com.dineaura.menu.dto.DefaultMenuItemResponse;
import com.dineaura.menu.dto.TopMenuItemResponse;
import com.dineaura.menu.dto.TopMenuItemsReportResponse;
import com.dineaura.menu.service.BranchMenuItemService;
import com.dineaura.menu.service.CategoryService;
import com.dineaura.menu.service.DefaultMenuItemService;
import com.dineaura.menu.service.MenuAnalyticsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * WF3-11: Controller contract, validation, response envelope, and RBAC annotation checks.
 */
@ExtendWith(MockitoExtension.class)
class Wf3MenuApiIntegrationTest {
    @Mock CategoryService categoryService;
    @Mock DefaultMenuItemService defaultMenuItemService;
    @Mock BranchMenuItemService branchMenuItemService;
    @Mock MenuAnalyticsService menuAnalyticsService;

    private MockMvc mockMvc;

    private static final String BRANCH_ID = "65f000000000000000000002";
    private static final String ITEM_ID = "65f000000000000000000010";
    private static final String CAT_ID = "65f000000000000000000020";

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new CategoryController(categoryService),
                        new DefaultMenuItemController(defaultMenuItemService),
                        new BranchMenuItemController(branchMenuItemService),
                        new MenuAnalyticsController(menuAnalyticsService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void createCategoryReturns201EnvelopeAndRejectsBlankName() throws Exception {
        Category created = new Category();
        created.setId(CAT_ID);
        created.setName("Món nước");
        created.setIsActive(true);
        when(categoryService.create("Món nước", true)).thenReturn(created);

        mockMvc.perform(post("/api/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Món nước\",\"isActive\":true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.name").value("Món nước"));

        mockMvc.perform(post("/api/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }

    @Test
    void defaultMenuItemRejectsNonPositivePriceAndReturnsPagedResponse() throws Exception {
        mockMvc.perform(post("/api/default-menu-items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Phở\",\"categoryId\":\"" + CAT_ID + "\",\"basePrice\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        DefaultMenuItemResponse item = new DefaultMenuItemResponse(
                ITEM_ID, ITEM_ID, "r1", CAT_ID,
                new DefaultMenuItemResponse.CategoryRef(CAT_ID, CAT_ID, "Món nước"),
                "Phở bò", "Đặc biệt", List.of("https://example.com/pho.jpg"),
                55000d, null, null, true, false, null, Instant.now(), Instant.now()
        );
        when(defaultMenuItemService.list(any()))
                .thenReturn(new PageResult<>(List.of(item), 1, 1, 50));

        mockMvc.perform(get("/api/default-menu-items"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].name").value("Phở bò"))
                .andExpect(jsonPath("$.pagination.total").value(1));
    }

    @Test
    void branchMenuRejectsInvalidPriceAndSoldOutReturns200() throws Exception {
        mockMvc.perform(put("/api/branches/{branchId}/menu/{itemId}/price", BRANCH_ID, ITEM_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customPrice\":-1000}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        BranchMenuItemSoldOut soldOut = new BranchMenuItemSoldOut();
        soldOut.setId("so1");
        soldOut.setBranchId(BRANCH_ID);
        soldOut.setDefaultMenuItemId(ITEM_ID);
        soldOut.setIsSoldOut(true);
        soldOut.setBusinessDay(Instant.parse("2026-12-10T00:00:00Z"));
        when(branchMenuItemService.updateSoldOut(BRANCH_ID, ITEM_ID, true)).thenReturn(soldOut);

        mockMvc.perform(put("/api/branches/{branchId}/menu/{itemId}/sold-out", BRANCH_ID, ITEM_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isSoldOut\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.defaultMenuItemId").value(ITEM_ID));

        when(branchMenuItemService.listBranchMenu(eq(BRANCH_ID), any()))
                .thenReturn(List.of(new MenuItemView(
                        ITEM_ID, "r1", "Phở bò", null, List.of(), null, null,
                        false, 55000d, 60000d, 10d,
                        new MenuItemView.CategoryRef(CAT_ID, "Món nước"),
                        "bm1", true, false, true, Instant.now(), Instant.now())));

        mockMvc.perform(get("/api/branches/{branchId}/menu", BRANCH_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].isSoldOut").value(true))
                .andExpect(jsonPath("$.data[0].price").value(60000d));
    }

    @Test
    void branchMenuListsUnassignedItemsAndAssignsWithAValidPrice() throws Exception {
        var original = new DefaultMenuItem();
        original.setId(ITEM_ID);
        original.setName("Phở bò");
        original.setBasePrice(55000d);
        when(branchMenuItemService.listUnassigned(BRANCH_ID))
                .thenReturn(List.of(DefaultMenuItemResponse.from(original, null)));

        mockMvc.perform(get("/api/branches/{branchId}/menu/unassigned", BRANCH_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0]._id").value(ITEM_ID));

        var assigned = new BranchMenuItem();
        assigned.setDefaultMenuItemId(ITEM_ID);
        assigned.setCustomPrice(60000d);
        when(branchMenuItemService.assignItem(BRANCH_ID, ITEM_ID, 60000d)).thenReturn(assigned);

        mockMvc.perform(post("/api/branches/{branchId}/menu/{itemId}", BRANCH_ID, ITEM_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customPrice\":60000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.customPrice").value(60000));
        mockMvc.perform(post("/api/branches/{branchId}/menu/{itemId}", BRANCH_ID, ITEM_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customPrice\":0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void analyticsEndpointReturnsReportAndMapsApiException() throws Exception {
        var report = new TopMenuItemsReportResponse(
                "branch", BRANCH_ID, "Asia/Ho_Chi_Minh", "2026-12-04", "2026-12-10",
                List.of(new TopMenuItemResponse(ITEM_ID, ITEM_ID, "Phở bò", 12, 12, 660000, 660000))
        );
        when(menuAnalyticsService.topSellingByBranch(BRANCH_ID, null, null, null, 10)).thenReturn(report);

        mockMvc.perform(get("/api/branches/{branchId}/menu/top-items", BRANCH_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.scope").value("branch"))
                .andExpect(jsonPath("$.data.items[0].quantity").value(12));

        when(menuAnalyticsService.topSellingByBranch(BRANCH_ID, "2026-12-10", "2026-12-01", null, 10))
                .thenThrow(ApiException.badRequest("INVALID_FIELDS", "Invalid range"));

        mockMvc.perform(get("/api/branches/{branchId}/menu/top-items", BRANCH_ID)
                        .param("from", "2026-12-10")
                        .param("to", "2026-12-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_FIELDS"));
    }

    @Test
    void allWf3ControllersDeclarePreAuthorizeGuards() throws NoSuchMethodException {
        List<Class<?>> controllers = List.of(
                CategoryController.class,
                DefaultMenuItemController.class,
                BranchMenuItemController.class,
                MenuAnalyticsController.class
        );
        int checkedEndpoints = 0;
        for (Class<?> controller : controllers) {
            for (Method method : controller.getDeclaredMethods()) {
                boolean isEndpoint = method.isAnnotationPresent(GetMapping.class)
                        || method.isAnnotationPresent(PostMapping.class)
                        || method.isAnnotationPresent(PutMapping.class)
                        || method.isAnnotationPresent(DeleteMapping.class)
                        || method.isAnnotationPresent(PatchMapping.class)
                        || method.isAnnotationPresent(RequestMapping.class);
                if (isEndpoint) {
                    checkedEndpoints++;
                    PreAuthorize guard = method.getAnnotation(PreAuthorize.class);
                    assertThat(guard)
                            .as("WF3 endpoint %s#%s must declare @PreAuthorize (SEC-03)", controller.getSimpleName(), method.getName())
                            .isNotNull();
                    assertThat(guard.value()).isNotBlank();
                }
            }
        }
        assertThat(checkedEndpoints).isGreaterThanOrEqualTo(20);

        Method createCategory = CategoryController.class.getMethod("create",
                com.dineaura.menu.dto.CreateCategoryRequest.class);
        assertThat(createCategory.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasRole('OWNER')");

        Method soldOut = BranchMenuItemController.class.getMethod("updateSoldOut",
                String.class, String.class, com.dineaura.menu.dto.BranchMenuSoldOutRequest.class);
        assertThat(soldOut.getAnnotation(PreAuthorize.class).value()).contains("KDS");

        Method topByBranch = MenuAnalyticsController.class.getMethod("topByBranch",
                String.class, String.class, String.class, String.class, int.class);
        assertThat(topByBranch.getAnnotation(PreAuthorize.class).value()).contains("OWNER");
    }
}
