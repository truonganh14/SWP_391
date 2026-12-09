package com.dineaura.controller;

import com.dineaura.dto.request.AiSuggestRequest;
import com.dineaura.dto.request.CallStaffRequest;
import com.dineaura.dto.request.CartItemRequest;
import com.dineaura.dto.request.CartQuantityRequest;
import com.dineaura.dto.request.CreateGuestRequest;
import com.dineaura.dto.request.CreateOrderRequest;
import com.dineaura.dto.request.PayOnlineRequest;
import com.dineaura.dto.request.UpdateOrderItemsRequest;
import com.dineaura.dto.response.ApiResponse;
import com.dineaura.security.GuestPrincipal;
import com.dineaura.service.CustomerBillService;
import com.dineaura.service.CustomerAiService;
import com.dineaura.service.CustomerGuard;
import com.dineaura.service.CustomerMenuService;
import com.dineaura.service.CustomerOrderService;
import com.dineaura.service.CustomerPaymentService;
import com.dineaura.service.CustomerService;
import com.dineaura.service.SessionCartService;
import com.dineaura.util.Ids;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * WF4 - API cho khach tai ban (quet QR, khong dang nhap).
 * Cong khai: auth, restaurants, tables, menu. Can token guest: cart, orders, call-staff, bill, payment.
 */
@Tag(name = "Customer")
@RestController
@RequestMapping("/api/customer")
@RequiredArgsConstructor
public class CustomerController {
    private final CustomerGuard guard;
    private final CustomerService customerService;
    private final CustomerMenuService menuService;
    private final CustomerAiService aiService;
    private final CustomerOrderService orderService;
    private final CustomerPaymentService paymentService;
    private final CustomerBillService billService;
    private final SessionCartService cartService;

    @Operation(summary = "Create new guest (khach nhap ten sau khi quet QR ban), tra ve guestToken")
    @PostMapping("/auth/{restaurantId}/{branchId}/{tableId}")
    public ResponseEntity<Map<String, Object>> createGuest(@PathVariable String restaurantId,
                                                           @PathVariable String branchId,
                                                           @PathVariable String tableId,
                                                           @Valid @RequestBody CreateGuestRequest req) {
        return ApiResponse.of(HttpStatus.CREATED, "Create guest successfully!",
                customerService.createGuest(Ids.require(restaurantId, "restaurantId"),
                        Ids.require(branchId, "branchId"), Ids.require(tableId, "tableId"), req.name()));
    }

    @Operation(summary = "Get current restaurant and branch for customer")
    @GetMapping("/restaurants/{restaurantId}/{branchId}")
    public ResponseEntity<Map<String, Object>> restaurant(@PathVariable String restaurantId,
                                                          @PathVariable String branchId) {
        return ApiResponse.ok(customerService.restaurantAndBranch(Ids.require(restaurantId, "restaurantId"),
                Ids.require(branchId, "branchId")), "Restaurant fetched successfully");
    }

    @Operation(summary = "Get tables for customer (nhom theo phong)")
    @GetMapping("/tables/{branchId}")
    public ResponseEntity<Map<String, Object>> tables(@PathVariable String branchId) {
        return ApiResponse.ok(customerService.tablesByRoom(Ids.require(branchId, "branchId")));
    }

    @Operation(summary = "Get menu for customer")
    @GetMapping("/menu/{restaurantId}/{branchId}")
    public ResponseEntity<Map<String, Object>> menu(@PathVariable String restaurantId,
                                                    @PathVariable String branchId,
                                                    @RequestParam(required = false) String search,
                                                    @RequestParam(required = false) String categoryId,
                                                    @RequestParam(required = false) Boolean isVegetarian,
                                                    @RequestParam(required = false) Double minPrice,
                                                    @RequestParam(required = false) Double maxPrice) {
        String rId = Ids.require(restaurantId, "restaurantId");
        String bId = Ids.require(branchId, "branchId");
        guard.activeBranchOf(rId, bId);
        var filter = new CustomerMenuService.Filter(search,
                Ids.blank(categoryId) ? null : Ids.require(categoryId, "categoryId"), isVegetarian, minPrice, maxPrice);
        return ApiResponse.ok(menuService.branchMenu(rId, bId, true, filter), "Menu fetched successfully");
    }

    @Operation(summary = "Suggest dishes from today's menu (keyword based; no AI service needed). Tra ve data = danh sach mon")
    @PostMapping({"/ai/suggest", "/ai/suggest/"})
    public ResponseEntity<Map<String, Object>> aiSuggest(@Valid @RequestBody AiSuggestRequest req) {
        CustomerAiService.Suggestion s = aiService.suggest(Ids.require(req.restaurantId(), "restaurantId"),
                Ids.require(req.branchId(), "branchId"), req.prompt());
        return ApiResponse.ok(s.items(), s.message());
    }

    @Operation(summary = "Get shared cart of the table (gio hang chung cua phien)")
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/cart")
    public ResponseEntity<Map<String, Object>> cart(@Parameter(hidden = true)
                                                    @RequestAttribute(GuestPrincipal.REQUEST_ATTR) GuestPrincipal guest) {
        return ApiResponse.ok(cartService.get(guest), "Cart fetched successfully");
    }

    @Operation(summary = "Add item to shared cart (cong them quantity, mac dinh 1); phat cart:updated cho ca ban")
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/cart/items")
    public ResponseEntity<Map<String, Object>> addCartItem(@Parameter(hidden = true)
                                                           @RequestAttribute(GuestPrincipal.REQUEST_ATTR) GuestPrincipal guest,
                                                           @Valid @RequestBody CartItemRequest req) {
        return ApiResponse.ok(cartService.add(guest, Ids.require(req.menuItemId(), "menuItemId"), req.quantity()),
                "Cart updated successfully");
    }

    @Operation(summary = "Set quantity of an item in shared cart (0 = remove)")
    @SecurityRequirement(name = "bearerAuth")
    @PutMapping("/cart/items/{menuItemId}")
    public ResponseEntity<Map<String, Object>> setCartItem(@Parameter(hidden = true)
                                                           @RequestAttribute(GuestPrincipal.REQUEST_ATTR) GuestPrincipal guest,
                                                           @PathVariable String menuItemId,
                                                           @Valid @RequestBody CartQuantityRequest req) {
        return ApiResponse.ok(cartService.setQuantity(guest, Ids.require(menuItemId, "menuItemId"), req.quantity()),
                "Cart updated successfully");
    }

    @Operation(summary = "Clear shared cart")
    @SecurityRequirement(name = "bearerAuth")
    @DeleteMapping("/cart")
    public ResponseEntity<Map<String, Object>> clearCart(@Parameter(hidden = true)
                                                         @RequestAttribute(GuestPrincipal.REQUEST_ATTR) GuestPrincipal guest) {
        return ApiResponse.ok(cartService.clear(guest), "Cart cleared successfully");
    }

    @Operation(summary = "Create new order (muon tang so luong mon thi cung dat don moi)")
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/orders/{restaurantId}/{branchId}")
    public ResponseEntity<Map<String, Object>> createOrder(@Parameter(hidden = true)
                                                           @RequestAttribute(GuestPrincipal.REQUEST_ATTR) GuestPrincipal guest,
                                                           @PathVariable String restaurantId,
                                                           @PathVariable String branchId,
                                                           @Valid @RequestBody CreateOrderRequest req) {
        return ApiResponse.ok(orderService.create(guest, Ids.require(restaurantId, "restaurantId"),
                Ids.require(branchId, "branchId"), req), "Order created successfully");
    }

    @Operation(summary = "Get order items of table at current session")
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/orders/{tableId}")
    public ResponseEntity<Map<String, Object>> ordersOfTable(@Parameter(hidden = true)
                                                             @RequestAttribute(GuestPrincipal.REQUEST_ATTR) GuestPrincipal guest,
                                                             @PathVariable String tableId) {
        Map<String, Object> data = orderService.ordersOfTable(guest, Ids.require(tableId, "tableId"));
        return data == null ? ApiResponse.ok(null, "No order found")
                : ApiResponse.ok(data, "Order items fetched successfully");
    }

    @Operation(summary = "Update order items (chi giam so luong / sua ghi chu mon chua nau)")
    @SecurityRequirement(name = "bearerAuth")
    @PutMapping("/orders/{orderId}")
    public ResponseEntity<Map<String, Object>> updateOrder(@Parameter(hidden = true)
                                                           @RequestAttribute(GuestPrincipal.REQUEST_ATTR) GuestPrincipal guest,
                                                           @PathVariable String orderId,
                                                           @Valid @RequestBody UpdateOrderItemsRequest req) {
        return ApiResponse.ok(orderService.updateItems(guest, Ids.require(orderId, "orderId"), req),
                "Order items updated successfully");
    }

    @Operation(summary = "Delete order item")
    @SecurityRequirement(name = "bearerAuth")
    @DeleteMapping("/orders/orderItem/{orderItemId}")
    public ResponseEntity<Map<String, Object>> deleteOrderItem(@Parameter(hidden = true)
                                                               @RequestAttribute(GuestPrincipal.REQUEST_ATTR) GuestPrincipal guest,
                                                               @PathVariable String orderItemId) {
        orderService.deleteItem(guest, Ids.require(orderItemId, "orderItemId"));
        return ApiResponse.message("Order item deleted successfully");
    }

    @Operation(summary = "Call staff (requestType: WET_TISSUES | REFILL_WATER | GENERAL_ASSISTANCE | CASH_PAYMENT; 1 lan / 60s)")
    @SecurityRequirement(name = "bearerAuth")
    // FE cu goi "/call-staff/" (co dau / cuoi) - Spring Boot 3 khong tu khop nen khai bao ca hai.
    @PostMapping({"/call-staff", "/call-staff/"})
    public ResponseEntity<Map<String, Object>> callStaff(@Parameter(hidden = true)
                                                         @RequestAttribute(GuestPrincipal.REQUEST_ATTR) GuestPrincipal guest,
                                                         @Valid @RequestBody(required = false) CallStaffRequest req) {
        Map<String, Object> data = customerService.callStaff(guest,
                req == null ? null : req.requestType(), req == null ? null : req.note());
        return ApiResponse.ok(data, "Staff has been called to Table " + data.get("tableName")
                + ". Please wait a moment.");
    }

    @Operation(summary = "View bill: hoa don tam tinh cua phien hien tai (mon da xac nhan / dang cho, thue, tong)")
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/bill")
    public ResponseEntity<Map<String, Object>> bill(@Parameter(hidden = true)
                                                    @RequestAttribute(GuestPrincipal.REQUEST_ATTR) GuestPrincipal guest) {
        return ApiResponse.ok(billService.currentBill(guest), "Bill fetched successfully");
    }

    @Operation(summary = "Create payment online (tra ve du lieu tao QR VietQR)")
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/payment/pay-online")
    public ResponseEntity<Map<String, Object>> payOnline(@Parameter(hidden = true)
                                                         @RequestAttribute(GuestPrincipal.REQUEST_ATTR) GuestPrincipal guest,
                                                         @Valid @RequestBody PayOnlineRequest req) {
        Ids.require(req.restaurantId(), "restaurantId");
        Ids.require(req.branchId(), "branchId");
        Ids.require(req.tableId(), "tableId");
        return ApiResponse.ok(paymentService.payOnline(guest, req), "Payment created successfully");
    }
}
