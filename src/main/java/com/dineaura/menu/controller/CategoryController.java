package com.dineaura.menu.controller;

import com.dineaura.common.ApiResponse;
import com.dineaura.menu.dto.CreateCategoryRequest;
import com.dineaura.menu.dto.DeleteCategoriesRequest;
import com.dineaura.menu.dto.UpdateCategoryRequest;
import com.dineaura.menu.service.CategoryService;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "WF3 Category")
@RestController
@RequestMapping("/api/categories")
@RequiredArgsConstructor
public class CategoryController {
    private final CategoryService categoryService;

    @Operation(summary = "Get all categories of current restaurant")
    @GetMapping
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','KDS','STAFF')")
    public ResponseEntity<Map<String, Object>> list() {
        return ApiResponse.ok(categoryService.list());
    }

    @Operation(summary = "Create new category (R003)")
    @PostMapping
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<Map<String, Object>> create(@Valid @RequestBody CreateCategoryRequest req) {
        return ApiResponse.of(HttpStatus.CREATED, "Category created successfully",
                categoryService.create(req.name(), req.isActive()));
    }

    @Operation(summary = "Update category by id (R003a)")
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<Map<String, Object>> update(@PathVariable String id,
                                                      @Valid @RequestBody UpdateCategoryRequest req) {
        return ApiResponse.ok(categoryService.update(id, req.name(), req.isActive()));
    }

    @Operation(summary = "Activate category (R003c)")
    @PutMapping("/{id}/activate")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<Map<String, Object>> activate(@PathVariable String id) {
        return ApiResponse.ok(categoryService.setActive(id, true), "Category activated successfully");
    }

    @Operation(summary = "Deactivate category (R003c)")
    @PutMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<Map<String, Object>> deactivate(@PathVariable String id) {
        return ApiResponse.ok(categoryService.setActive(id, false), "Category deactivated successfully");
    }

    @Operation(summary = "Delete category by id (R003b)")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<Map<String, Object>> delete(@PathVariable String id) {
        return ApiResponse.ok(categoryService.delete(id), "Deleted successfully");
    }

    @Operation(summary = "Delete many categories")
    @DeleteMapping
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<Map<String, Object>> deleteMany(@Valid @RequestBody DeleteCategoriesRequest req) {
        categoryService.deleteMany(req.categoryIds());
        return ApiResponse.message("Deleted successfully");
    }
}
