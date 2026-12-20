package com.dineaura.inventory;

import com.dineaura.common.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import static com.dineaura.inventory.TicketService.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class InventoryController {
    private static final String OWNER = "hasRole('OWNER')";
    private static final String MANAGEMENT = "hasAnyRole('OWNER','MANAGER')";
    private static final String KITCHEN = "hasAnyRole('OWNER','MANAGER','KDS')";
    private static final String TEAM = "hasAnyRole('OWNER','MANAGER','KDS','STAFF')";
    private final CatalogService catalog;
    private final TicketService tickets;
    private final StockReports reports;

    @GetMapping("/ingredients")
    @PreAuthorize(TEAM)
    public Object ingredients() {
        return ApiResponse.ok(catalog.ingredients());
    }

    @GetMapping("/ingredients/archived")
    @PreAuthorize(MANAGEMENT)
    public Object archivedIngredients() {
        return ApiResponse.ok(catalog.archivedIngredients());
    }

    @PostMapping("/ingredients")
    @PreAuthorize(OWNER)
    public Object createIngredient(@RequestBody Ingredient input) {
        return ApiResponse.ok(catalog.saveIngredient(null, input));
    }

    @PutMapping("/ingredients/{id}")
    @PreAuthorize(OWNER)
    public Object editIngredient(@PathVariable String id, @RequestBody Ingredient input) {
        return ApiResponse.ok(catalog.saveIngredient(id, input));
    }

    record UnitChange(String fromUnit, String toUnit) {}

    @PostMapping("/ingredients/{id}/convert-unit")
    @PreAuthorize(OWNER)
    public Object convertUnit(@PathVariable String id, @RequestBody UnitChange input) {
        return ApiResponse.ok(catalog.convertUnit(id, input.fromUnit(), input.toUnit()));
    }

    @DeleteMapping("/ingredients/{id}")
    @PreAuthorize(OWNER)
    public Object removeIngredient(@PathVariable String id) {
        return ApiResponse.ok(catalog.removeIngredient(id));
    }

    @GetMapping("/suppliers")
    @PreAuthorize(MANAGEMENT)
    public Object suppliers() {
        return ApiResponse.ok(catalog.suppliers());
    }

    @PostMapping("/suppliers")
    @PreAuthorize(OWNER)
    public Object createSupplier(@RequestBody Supplier input) {
        return ApiResponse.ok(catalog.saveSupplier(null, input));
    }

    @PutMapping("/suppliers/{id}")
    @PreAuthorize(OWNER)
    public Object editSupplier(@PathVariable String id, @RequestBody Supplier input) {
        return ApiResponse.ok(catalog.saveSupplier(id, input));
    }

    @DeleteMapping("/suppliers/{id}")
    @PreAuthorize(OWNER)
    public Object removeSupplier(@PathVariable String id) {
        return ApiResponse.ok(catalog.removeSupplier(id));
    }

    @GetMapping("/default-menu-items/{id}/recipe")
    @PreAuthorize(KITCHEN)
    public Object recipe(@PathVariable String id) {
        return ApiResponse.ok(catalog.recipe(id));
    }

    @PutMapping("/default-menu-items/{id}/recipe")
    @PreAuthorize(OWNER)
    public Object saveRecipe(@PathVariable String id, @RequestBody Recipe input) {
        return ApiResponse.ok(catalog.saveRecipe(id, input));
    }

    @GetMapping("/inventory/locations")
    @PreAuthorize(MANAGEMENT)
    public Object locations() {
        return ApiResponse.ok(reports.locations());
    }

    @GetMapping("/branches/{branch}/stocks")
    @PreAuthorize(TEAM)
    public Object stocks(@PathVariable String branch, @RequestParam(defaultValue = "false") boolean lowOnly) {
        return ApiResponse.ok(reports.stocks(branch, lowOnly));
    }

    @GetMapping("/branches/{branch}/stocks/{id}/movements")
    @PreAuthorize(MANAGEMENT)
    public Object movements(@PathVariable String branch, @PathVariable String id, @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return ApiResponse.ok(reports.movements(branch, id, from, to));
    }

    @PostMapping("/branches/{branch}/stocks/opening")
    @PreAuthorize(MANAGEMENT)
    public Object opening(@PathVariable String branch, @RequestBody Ticket input) {
        return ApiResponse.ok(tickets.opening(branch, input));
    }

    @PostMapping("/branches/{branch}/stock-wastes")
    @PreAuthorize(KITCHEN)
    public Object waste(@PathVariable String branch, @RequestBody Ticket input) {
        return ApiResponse.ok(tickets.waste(branch, input));
    }

    @GetMapping("/branches/{branch}/stock-receipts")
    @PreAuthorize(MANAGEMENT)
    public Object receipts(@PathVariable String branch) {
        return ApiResponse.ok(tickets.list(branch, RECEIPTS));
    }

    @GetMapping("/branches/{branch}/stock-counts")
    @PreAuthorize(MANAGEMENT)
    public Object counts(@PathVariable String branch) {
        return ApiResponse.ok(tickets.list(branch, COUNTS));
    }

    @GetMapping("/branches/{branch}/stock-transfers")
    @PreAuthorize(MANAGEMENT)
    public Object transfers(@PathVariable String branch) {
        return ApiResponse.ok(tickets.list(branch, TRANSFERS));
    }

    @PostMapping("/branches/{branch}/stock-receipts")
    @PreAuthorize(MANAGEMENT)
    public Object createReceipt(@PathVariable String branch, @RequestBody Ticket input) {
        return ApiResponse.ok(tickets.receipt(branch, null, input));
    }

    @PutMapping("/branches/{branch}/stock-receipts/{id}")
    @PreAuthorize(MANAGEMENT)
    public Object editReceipt(@PathVariable String branch, @PathVariable String id, @RequestBody Ticket input) {
        return ApiResponse.ok(tickets.receipt(branch, id, input));
    }

    @PostMapping("/branches/{branch}/stock-receipts/{id}/confirm")
    @PreAuthorize(MANAGEMENT)
    public Object confirm(@PathVariable String branch, @PathVariable String id) {
        return ApiResponse.ok(tickets.finishReceipt(branch, id, true));
    }

    @PostMapping("/branches/{branch}/stock-receipts/{id}/cancel")
    @PreAuthorize(MANAGEMENT)
    public Object cancel(@PathVariable String branch, @PathVariable String id) {
        return ApiResponse.ok(tickets.finishReceipt(branch, id, false));
    }

    @PostMapping("/branches/{branch}/stock-counts")
    @PreAuthorize(MANAGEMENT)
    public Object start(@PathVariable String branch) {
        return ApiResponse.ok(tickets.start(branch));
    }

    @PutMapping("/branches/{branch}/stock-counts/{id}")
    @PreAuthorize(MANAGEMENT)
    public Object count(@PathVariable String branch, @PathVariable String id, @RequestBody Ticket input) {
        return ApiResponse.ok(tickets.count(branch, id, input));
    }

    @PostMapping("/branches/{branch}/stock-counts/{id}/cancel")
    @PreAuthorize(MANAGEMENT)
    public Object cancelCount(@PathVariable String branch, @PathVariable String id) {
        return ApiResponse.ok(tickets.cancelCount(branch, id));
    }

    @PostMapping("/branches/{branch}/stock-counts/{id}/submit")
    @PreAuthorize(MANAGEMENT)
    public Object submit(@PathVariable String branch, @PathVariable String id) {
        Ticket ticket = tickets.submit(branch, id, false);
        if ("PENDING_APPROVAL".equals(ticket.status)) {
            throw com.dineaura.common.ApiException.conflict("STOCK_COUNT_NEEDS_APPROVAL", "Cần chủ nhà hàng duyệt kiểm kê.");
        }
        return ApiResponse.ok(ticket);
    }

    @PostMapping("/branches/{branch}/stock-counts/{id}/approve")
    @PreAuthorize(OWNER)
    public Object approve(@PathVariable String branch, @PathVariable String id) {
        return ApiResponse.ok(tickets.submit(branch, id, true));
    }

    @PostMapping("/branches/{branch}/stock-transfers")
    @PreAuthorize(MANAGEMENT)
    public Object transfer(@PathVariable String branch, @RequestBody Ticket input) {
        return ApiResponse.ok(tickets.transfer(branch, input));
    }

    @PostMapping("/stock-transfers/{id}/receive")
    @PreAuthorize(MANAGEMENT)
    public Object receive(@PathVariable String id, @RequestBody Ticket input) {
        return ApiResponse.ok(tickets.receive(id, input, false));
    }

    @PostMapping("/stock-transfers/{id}/cancel")
    @PreAuthorize(MANAGEMENT)
    public Object cancelTransfer(@PathVariable String id) {
        return ApiResponse.ok(tickets.receive(id, null, true));
    }

    @GetMapping("/inventory/menu-costs")
    @PreAuthorize(MANAGEMENT)
    public Object costs(@RequestParam String branchId) {
        return ApiResponse.ok(reports.costs(branchId));
    }

    @GetMapping("/branches/{branch}/inventory/report")
    @PreAuthorize(MANAGEMENT)
    public Object report(@PathVariable String branch, @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return ApiResponse.ok(reports.report(branch, from, to));
    }

    @GetMapping("/inventory/report")
    @PreAuthorize(OWNER)
    public Object chain(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return ApiResponse.ok(reports.report(null, from, to));
    }
}
