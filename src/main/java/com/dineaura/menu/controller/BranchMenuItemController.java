package com.dineaura.menu.controller;

import com.dineaura.common.ApiResponse;
import com.dineaura.common.Ids;
import com.dineaura.menu.dto.BranchMenuHiddenRequest;
import com.dineaura.menu.dto.BranchMenuPriceRequest;
import com.dineaura.menu.dto.BranchMenuQuotaRequest;
import com.dineaura.menu.dto.BranchMenuSoldOutRequest;
import com.dineaura.menu.dto.MenuFilter;
import com.dineaura.menu.service.BranchMenuItemService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * WF3-8 & WF3-10: Branch menu customization & realtime sold-out API.
 * Follows the exact route contract handed over by WF2 BranchMenuPage (/api/branches/{branchId}/menu).
 */
@Tag(name = "WF3 Branch Menu")
@RestController
@RequestMapping("/api/branches/{branchId}/menu")
@RequiredArgsConstructor
public class BranchMenuItemController {
    private final BranchMenuItemService branchMenuItemService;

    @Operation(summary = "Get branch menu items with effective pricing and sold-out status (R011, BM02)")
    @GetMapping
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','KDS','STAFF')")
    public ResponseEntity<Map<String, Object>> list(@PathVariable String branchId,
                                                    @RequestParam(required = false) String search,
                                                    @RequestParam(required = false) String categoryId,
                                                    @RequestParam(required = false) Double minPrice,
                                                    @RequestParam(required = false) Double maxPrice,
                                                    @RequestParam(required = false) Boolean isVegetarian) {
        String catId = Ids.blank(categoryId) ? null : Ids.require(categoryId, "categoryId");
        var filter = new MenuFilter(search, catId, isVegetarian, minPrice, maxPrice);
        return ApiResponse.ok(branchMenuItemService.listBranchMenu(branchId, filter));
    }

    @GetMapping("/unassigned")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ResponseEntity<Map<String, Object>> listUnassigned(@PathVariable String branchId) {
        return ApiResponse.ok(branchMenuItemService.listUnassigned(branchId));
    }

    @PostMapping("/{defaultMenuItemId}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ResponseEntity<Map<String, Object>> assign(@PathVariable String branchId,
                                                       @PathVariable String defaultMenuItemId,
                                                       @Valid @RequestBody BranchMenuPriceRequest req) {
        return ApiResponse.ok(branchMenuItemService.assignItem(branchId, defaultMenuItemId, req.customPrice()),
                "Menu item added to branch");
    }

    @Operation(summary = "Set custom branch price for a menu item (BM02)")
    @PutMapping("/{defaultMenuItemId}/price")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ResponseEntity<Map<String, Object>> updatePrice(@PathVariable String branchId,
                                                           @PathVariable String defaultMenuItemId,
                                                           @Valid @RequestBody BranchMenuPriceRequest req) {
        var updated = branchMenuItemService.updateCustomPrice(branchId, defaultMenuItemId, req.customPrice());
        return ApiResponse.ok(updated, "Branch menu price updated successfully");
    }

    @Operation(summary = "Reset custom branch price back to restaurant base price (BM02)")
    @DeleteMapping("/{defaultMenuItemId}/price")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ResponseEntity<Map<String, Object>> resetPrice(@PathVariable String branchId,
                                                          @PathVariable String defaultMenuItemId) {
        var updated = branchMenuItemService.resetCustomPrice(branchId, defaultMenuItemId);
        return ApiResponse.ok(updated, "Branch menu price reset successfully");
    }

    @Operation(summary = "Hide or show menu item at branch (R011, BM02)")
    @PutMapping("/{defaultMenuItemId}/hidden")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','KDS')")
    public ResponseEntity<Map<String, Object>> updateHidden(@PathVariable String branchId,
                                                            @PathVariable String defaultMenuItemId,
                                                            @Valid @RequestBody BranchMenuHiddenRequest req) {
        var updated = branchMenuItemService.updateHidden(branchId, defaultMenuItemId, req.hidden());
        return ApiResponse.ok(updated, "Menu item hidden status updated");
    }

    @Operation(summary = "Mark menu item sold out / available for today with realtime event (KDS03, BR-16)")
    @PutMapping("/{defaultMenuItemId}/sold-out")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','KDS')")
    public ResponseEntity<Map<String, Object>> updateSoldOut(@PathVariable String branchId,
                                                             @PathVariable String defaultMenuItemId,
                                                             @Valid @RequestBody BranchMenuSoldOutRequest req) {
        var updated = branchMenuItemService.updateSoldOut(branchId, defaultMenuItemId, req.isSoldOut());
        return ApiResponse.ok(updated, "Menu item sold-out status updated");
    }

    @Operation(summary = "Set daily/weekly/monthly serving quota for a branch menu item")
    @PutMapping("/{defaultMenuItemId}/quota")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ResponseEntity<Map<String, Object>> updateQuota(@PathVariable String branchId,
                                                           @PathVariable String defaultMenuItemId,
                                                           @Valid @RequestBody BranchMenuQuotaRequest req) {
        var updated = branchMenuItemService.updateQuota(
                branchId, defaultMenuItemId, req.dailyQuota(), req.weeklyQuota(), req.monthlyQuota());
        return ApiResponse.ok(updated, "Branch menu serving quota updated");
    }
}
