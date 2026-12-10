package com.dineaura.menu.controller;

import com.dineaura.common.ApiResponse;
import com.dineaura.common.PageResult;
import com.dineaura.menu.dto.CreateDefaultMenuItemRequest;
import com.dineaura.menu.dto.DefaultMenuItemFilter;
import com.dineaura.menu.dto.DefaultMenuItemResponse;
import com.dineaura.menu.dto.DeleteDefaultMenuItemsRequest;
import com.dineaura.menu.dto.UpdateDefaultMenuItemRequest;
import com.dineaura.menu.service.DefaultMenuItemService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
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

@Tag(name = "WF3 Default Menu Item")
@RestController
@RequestMapping("/api/default-menu-items")
@RequiredArgsConstructor
public class DefaultMenuItemController {
    private final DefaultMenuItemService menuItemService;

    @Operation(summary = "Get all default menu items of restaurant")
    @GetMapping
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','KDS')")
    public ResponseEntity<Map<String, Object>> list(@RequestParam(required = false) String search,
                                                    @RequestParam(required = false) String categoryId,
                                                    @RequestParam(required = false) Double minPrice,
                                                    @RequestParam(required = false) Double maxPrice,
                                                    @RequestParam(required = false) Boolean isVegetarian,
                                                    @RequestParam(required = false) Boolean isActive,
                                                    @RequestParam(defaultValue = "1") int page,
                                                    @RequestParam(defaultValue = "50") int limit) {
        PageResult<DefaultMenuItemResponse> result = menuItemService.list(
                new DefaultMenuItemFilter(search, categoryId, minPrice, maxPrice, isVegetarian, isActive, page, limit));
        return ApiResponse.page(result);
    }

    @Operation(summary = "Get default menu item by id")
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','KDS')")
    public ResponseEntity<Map<String, Object>> getOne(@PathVariable String id) {
        return ApiResponse.ok(menuItemService.getById(id));
    }

    @Operation(summary = "Create default menu item (R002, BR-17)")
    @PostMapping
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<Map<String, Object>> create(@Valid @RequestBody CreateDefaultMenuItemRequest req) {
        return ApiResponse.of(HttpStatus.CREATED, "Default menu item created successfully",
                menuItemService.create(req));
    }

    @Operation(summary = "Update default menu item (R002a)")
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<Map<String, Object>> update(@PathVariable String id,
                                                      @Valid @RequestBody UpdateDefaultMenuItemRequest req) {
        return ApiResponse.ok(menuItemService.update(id, req), "Default menu item updated successfully");
    }

    @Operation(summary = "Deactivate default menu item (R002b)")
    @PutMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<Map<String, Object>> deactivate(@PathVariable String id) {
        menuItemService.setActive(id, false);
        return ApiResponse.message("Default menu item deactivated successfully");
    }

    @Operation(summary = "Activate default menu item (R002b)")
    @PutMapping("/{id}/activate")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<Map<String, Object>> activate(@PathVariable String id) {
        menuItemService.setActive(id, true);
        return ApiResponse.message("Default menu item activated successfully");
    }

    @Operation(summary = "Soft-delete default menu item (R002c)")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<Map<String, Object>> delete(@PathVariable String id) {
        menuItemService.delete(id);
        return ApiResponse.message("Default menu item deleted successfully");
    }

    @Operation(summary = "Soft-delete many default menu items")
    @DeleteMapping
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<Map<String, Object>> deleteMany(@Valid @RequestBody DeleteDefaultMenuItemsRequest req) {
        menuItemService.deleteMany(req.ids());
        return ApiResponse.message("Default menu items deleted successfully");
    }
}
