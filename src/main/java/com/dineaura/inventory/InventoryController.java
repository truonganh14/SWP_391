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

    // Lấy danh sách nguyên liệu đang sử dụng của nhà hàng
    @GetMapping("/ingredients")
    @PreAuthorize(TEAM)
    public Object ingredients() {
        return ApiResponse.ok(catalog.ingredients());
    }

    // Lấy danh sách nguyên liệu đã xóa mềm để hiển thị lịch sử
    @GetMapping("/ingredients/archived")
    @PreAuthorize(MANAGEMENT)
    public Object archivedIngredients() {
        return ApiResponse.ok(catalog.archivedIngredients());
    }

    // Tạo mới nguyên liệu trong danh mục nhà hàng
    @PostMapping("/ingredients")
    @PreAuthorize(OWNER)
    public Object createIngredient(@RequestBody Ingredient input) {
        return ApiResponse.ok(catalog.saveIngredient(null, input));
    }

    // Cập nhật thông tin nguyên liệu theo id
    @PutMapping("/ingredients/{id}")
    @PreAuthorize(OWNER)
    public Object editIngredient(@PathVariable String id, @RequestBody Ingredient input) {
        return ApiResponse.ok(catalog.saveIngredient(id, input));
    }

    record UnitChange(String fromUnit, String toUnit) {}

    // Quy đổi đơn vị gốc cho nguyên liệu trên toàn nhà hàng
    @PostMapping("/ingredients/{id}/convert-unit")
    @PreAuthorize(OWNER)
    public Object convertUnit(@PathVariable String id, @RequestBody UnitChange input) {
        return ApiResponse.ok(catalog.convertUnit(id, input.fromUnit(), input.toUnit()));
    }

    // Xóa mềm nguyên liệu khỏi danh mục đang sử dụng
    @DeleteMapping("/ingredients/{id}")
    @PreAuthorize(OWNER)
    public Object removeIngredient(@PathVariable String id) {
        return ApiResponse.ok(catalog.removeIngredient(id));
    }

    // Lấy danh sách nhà cung cấp đang hoạt động
    @GetMapping("/suppliers")
    @PreAuthorize(MANAGEMENT)
    public Object suppliers() {
        return ApiResponse.ok(catalog.suppliers());
    }

    // Tạo mới nhà cung cấp
    @PostMapping("/suppliers")
    @PreAuthorize(OWNER)
    public Object createSupplier(@RequestBody Supplier input) {
        return ApiResponse.ok(catalog.saveSupplier(null, input));
    }

    // Cập nhật thông tin nhà cung cấp theo id
    @PutMapping("/suppliers/{id}")
    @PreAuthorize(OWNER)
    public Object editSupplier(@PathVariable String id, @RequestBody Supplier input) {
        return ApiResponse.ok(catalog.saveSupplier(id, input));
    }

    // Xóa mềm nhà cung cấp theo id
    @DeleteMapping("/suppliers/{id}")
    @PreAuthorize(OWNER)
    public Object removeSupplier(@PathVariable String id) {
        return ApiResponse.ok(catalog.removeSupplier(id));
    }

    // Lấy định lượng nguyên liệu của một món ăn
    @GetMapping("/default-menu-items/{id}/recipe")
    @PreAuthorize(KITCHEN)
    public Object recipe(@PathVariable String id) {
        return ApiResponse.ok(catalog.recipe(id));
    }

    // Lưu hoặc cập nhật định lượng nguyên liệu cho món ăn
    @PutMapping("/default-menu-items/{id}/recipe")
    @PreAuthorize(OWNER)
    public Object saveRecipe(@PathVariable String id, @RequestBody Recipe input) {
        return ApiResponse.ok(catalog.saveRecipe(id, input));
    }

    // Lấy danh sách chi nhánh của nhà hàng kèm quyền truy cập
    @GetMapping("/inventory/locations")
    @PreAuthorize(MANAGEMENT)
    public Object locations() {
        return ApiResponse.ok(reports.locations());
    }

    // Lấy tồn kho hiện tại và số phần món còn nấu được tại chi nhánh
    @GetMapping("/branches/{branch}/stocks")
    @PreAuthorize(TEAM)
    public Object stocks(@PathVariable String branch, @RequestParam(defaultValue = "false") boolean lowOnly) {
        return ApiResponse.ok(reports.stocks(branch, lowOnly));
    }

    // Lấy thẻ kho lịch sử biến động nguyên liệu theo khoảng ngày
    @GetMapping("/branches/{branch}/stocks/{id}/movements")
    @PreAuthorize(MANAGEMENT)
    public Object movements(@PathVariable String branch, @PathVariable String id, @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return ApiResponse.ok(reports.movements(branch, id, from, to));
    }

    // Ghi nhận tồn đầu kỳ cho các nguyên liệu tại chi nhánh
    @PostMapping("/branches/{branch}/stocks/opening")
    @PreAuthorize(MANAGEMENT)
    public Object opening(@PathVariable String branch, @RequestBody Ticket input) {
        return ApiResponse.ok(tickets.opening(branch, input));
    }

    // Ghi phiếu hủy hàng nguyên liệu tại chi nhánh
    @PostMapping("/branches/{branch}/stock-wastes")
    @PreAuthorize(KITCHEN)
    public Object waste(@PathVariable String branch, @RequestBody Ticket input) {
        return ApiResponse.ok(tickets.waste(branch, input));
    }

    // Lấy danh sách phiếu nhập kho của chi nhánh
    @GetMapping("/branches/{branch}/stock-receipts")
    @PreAuthorize(MANAGEMENT)
    public Object receipts(@PathVariable String branch) {
        return ApiResponse.ok(tickets.list(branch, RECEIPTS));
    }

    // Lấy danh sách phiếu kiểm kê kho của chi nhánh
    @GetMapping("/branches/{branch}/stock-counts")
    @PreAuthorize(MANAGEMENT)
    public Object counts(@PathVariable String branch) {
        return ApiResponse.ok(tickets.list(branch, COUNTS));
    }

    // Lấy danh sách phiếu chuyển kho đi và đến của chi nhánh
    @GetMapping("/branches/{branch}/stock-transfers")
    @PreAuthorize(MANAGEMENT)
    public Object transfers(@PathVariable String branch) {
        return ApiResponse.ok(tickets.list(branch, TRANSFERS));
    }

    // Tạo phiếu nhập kho nháp mới cho chi nhánh
    @PostMapping("/branches/{branch}/stock-receipts")
    @PreAuthorize(MANAGEMENT)
    public Object createReceipt(@PathVariable String branch, @RequestBody Ticket input) {
        return ApiResponse.ok(tickets.receipt(branch, null, input));
    }

    // Sửa nội dung phiếu nhập kho đang ở trạng thái nháp
    @PutMapping("/branches/{branch}/stock-receipts/{id}")
    @PreAuthorize(MANAGEMENT)
    public Object editReceipt(@PathVariable String branch, @PathVariable String id, @RequestBody Ticket input) {
        return ApiResponse.ok(tickets.receipt(branch, id, input));
    }

    // Xác nhận phiếu nhập kho và cộng tồn vào sổ kho
    @PostMapping("/branches/{branch}/stock-receipts/{id}/confirm")
    @PreAuthorize(MANAGEMENT)
    public Object confirm(@PathVariable String branch, @PathVariable String id) {
        return ApiResponse.ok(tickets.finishReceipt(branch, id, true));
    }

    // Hủy phiếu nhập kho đang ở trạng thái nháp
    @PostMapping("/branches/{branch}/stock-receipts/{id}/cancel")
    @PreAuthorize(MANAGEMENT)
    public Object cancel(@PathVariable String branch, @PathVariable String id) {
        return ApiResponse.ok(tickets.finishReceipt(branch, id, false));
    }

    // Mở phiếu kiểm kê kho mới cho chi nhánh
    @PostMapping("/branches/{branch}/stock-counts")
    @PreAuthorize(MANAGEMENT)
    public Object start(@PathVariable String branch) {
        return ApiResponse.ok(tickets.start(branch));
    }

    // Cập nhật số lượng thực đếm và lý do cho phiếu kiểm kê nháp
    @PutMapping("/branches/{branch}/stock-counts/{id}")
    @PreAuthorize(MANAGEMENT)
    public Object count(@PathVariable String branch, @PathVariable String id, @RequestBody Ticket input) {
        return ApiResponse.ok(tickets.count(branch, id, input));
    }

    // Hủy phiếu kiểm kê nháp mà không làm thay đổi tồn kho
    @PostMapping("/branches/{branch}/stock-counts/{id}/cancel")
    @PreAuthorize(MANAGEMENT)
    public Object cancelCount(@PathVariable String branch, @PathVariable String id) {
        return ApiResponse.ok(tickets.cancelCount(branch, id));
    }

    // Gửi phiếu kiểm kê để chốt tồn hoặc chuyển chờ duyệt nếu lệch lớn
    @PostMapping("/branches/{branch}/stock-counts/{id}/submit")
    @PreAuthorize(MANAGEMENT)
    public Object submit(@PathVariable String branch, @PathVariable String id) {
        Ticket ticket = tickets.submit(branch, id, false);
        if ("PENDING_APPROVAL".equals(ticket.status)) {
            throw com.dineaura.common.ApiException.conflict("STOCK_COUNT_NEEDS_APPROVAL", "Cần chủ nhà hàng duyệt kiểm kê.");
        }
        return ApiResponse.ok(ticket);
    }

    // Chủ nhà hàng duyệt phiếu kiểm kê có chênh lệch lớn
    @PostMapping("/branches/{branch}/stock-counts/{id}/approve")
    @PreAuthorize(OWNER)
    public Object approve(@PathVariable String branch, @PathVariable String id) {
        return ApiResponse.ok(tickets.submit(branch, id, true));
    }

    // Tạo phiếu chuyển kho từ chi nhánh gửi sang chi nhánh nhận
    @PostMapping("/branches/{branch}/stock-transfers")
    @PreAuthorize(MANAGEMENT)
    public Object transfer(@PathVariable String branch, @RequestBody Ticket input) {
        return ApiResponse.ok(tickets.transfer(branch, input));
    }

    // Xác nhận nhận hàng từ phiếu chuyển kho
    @PostMapping("/stock-transfers/{id}/receive")
    @PreAuthorize(MANAGEMENT)
    public Object receive(@PathVariable String id, @RequestBody Ticket input) {
        return ApiResponse.ok(tickets.receive(id, input, false));
    }

    // Hủy phiếu chuyển kho đang vận chuyển và hoàn tồn cho nơi gửi
    @PostMapping("/stock-transfers/{id}/cancel")
    @PreAuthorize(MANAGEMENT)
    public Object cancelTransfer(@PathVariable String id) {
        return ApiResponse.ok(tickets.receive(id, null, true));
    }

    // Tính giá vốn và lãi gộp từng món ăn tại chi nhánh
    @GetMapping("/inventory/menu-costs")
    @PreAuthorize(MANAGEMENT)
    public Object costs(@RequestParam String branchId) {
        return ApiResponse.ok(reports.costs(branchId));
    }

    // Xem báo cáo nhập xuất tồn hao hụt của một chi nhánh theo ngày
    @GetMapping("/branches/{branch}/inventory/report")
    @PreAuthorize(MANAGEMENT)
    public Object report(@PathVariable String branch, @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return ApiResponse.ok(reports.report(branch, from, to));
    }

    // Xem báo cáo nhập xuất tồn tổng hợp toàn chuỗi theo ngày
    @GetMapping("/inventory/report")
    @PreAuthorize(OWNER)
    public Object chain(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return ApiResponse.ok(reports.report(null, from, to));
    }
}
