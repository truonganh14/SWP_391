# WF4: Gọi món và bếp, nút nào → code nào

Tài liệu để trả lời nhanh khi hội đồng chỉ vào một nút và hỏi "code chạy từ đâu đến đâu".
Mỗi dòng đi theo đúng thứ tự: **Giao diện → hàm gọi API → Controller → Service → Socket báo cho ai**.

Cần tìm nhanh một hàm theo việc nó làm (gõ tiếng Việt): xem [TIM-CODE.md](TIM-CODE.md).

## Các file cần biết để giải thích (theo thứ tự nên show)

Chỉ cần nắm 15 file này là giải thích được toàn bộ WF4. Các file khác trong `customer-fe` là giao diện (nút, thẻ món) hoặc phần thanh toán (nay thuộc WF3, trước là WF5).

**A. Luật nghiệp vụ (show đầu tiên, ngắn nhất)**
1. `src/main/java/com/dineaura/order/OrderItemStatus.java`: vòng đời món, `canMove` (chỉ đi 1 bước), `editable`.
2. `src/main/java/com/dineaura/order/OrderItem.java`: món trong đơn, giá/tên chụp lại lúc đặt, `requireEditable()`.
3. `src/main/java/com/dineaura/order/Order.java`: đơn, `recalculate()` tính tiền (bỏ món hủy, cộng thuế).
4. `src/test/java/com/dineaura/order/OrderRulesTest.java`: test chứng minh 3 file trên đúng.

**B. Phía khách đặt món**
5. `src/main/java/com/dineaura/customer/CustomerOrderService.java`: đặt món (giá lấy từ menu DB, bàn lấy từ phiên), sửa, xóa.
6. `src/main/java/com/dineaura/customer/SessionCartService.java`: giỏ hàng chung của bàn, đồng bộ qua `cart:updated`.
7. `customer-fe/src/features/orders/order.service.ts`: 4 hàm gọi API đơn của khách.
8. `customer-fe/src/features/orders/useCustomerOrders.ts`: tải đơn và tự tải lại khi có socket.
9. `customer-fe/src/features/orders/OrdersPage.tsx` + `OrderCard.tsx` (một đơn), `OrderItemRow.tsx` (một món, nút Đã nhận / Báo món sai), `EditOrderDialog.tsx`: màn theo dõi món, sửa đơn.

**C. Phía nhà hàng (nhân viên + bếp)**
10. `src/main/java/com/dineaura/order/OrderController.java`: toàn bộ API nhân viên (`/orders`) và bếp (`/kitchen`), phân quyền theo role.
11. `src/main/java/com/dineaura/order/OrderService.java`: duyệt, sửa, hủy, lịch sử, hàng đợi bếp, đổi trạng thái.
12. `src/main/java/com/dineaura/order/BranchAccess.java`: chỉ thao tác được chi nhánh của mình.
13. `admin-fe/src/features/orders/orderService.ts`: hàm gọi API + `useOrderEvents` (socket). Chuông nằm riêng ở `admin-fe/src/shared/bell.ts`.
14. `admin-fe/src/features/orders/StaffOrdersPage.tsx`, `KitchenPage.tsx`, `OrderHistoryPage.tsx`: 3 màn hình.

**D. Realtime**
15. `src/main/java/com/dineaura/order/OrderEvents.java`: nơi duy nhất phát socket khi đơn đổi, gửi cho nhân viên, bếp, quản lý, chủ và khách cùng bàn.

## 1. Vòng đời một món

```
Khách đặt         Nhân viên duyệt     Bếp bấm            Bếp bấm         Nhân viên bấm
  pending  ────────▶  confirmed  ────────▶  cooking  ────────▶  ready  ────────▶  served
     │                    │
     └──── Hủy món ───────┴──▶ cancelled   (chỉ khi món chưa nấu)
```

- Quy tắc nằm ở **một chỗ duy nhất**: `src/main/java/com/dineaura/order/OrderItemStatus.java`
  - `canMove(from, to)`: chỉ cho đi đúng 1 bước kế tiếp, không nhảy cóc, không quay lui.
  - `editable(status)`: chỉ món `pending`/`confirmed` mới được sửa hoặc hủy. Khách và nhân viên cùng gọi `OrderItem.requireEditable()`.
- Tiền đơn được tính lại ở `Order.recalculate(items)` (bỏ món đã hủy, cộng thuế).

## 0. Backend WF4 nằm ở đâu

| File | Làm gì |
|---|---|
| `order/OrderController.java` | Mọi API của nhân viên (`/orders/...`) và bếp (`/kitchen/...`) |
| `order/OrderService.java` | Xử lý nhân viên + bếp: xem, duyệt, sửa, hủy, lịch sử, hàng đợi bếp, đổi trạng thái |
| `order/OrderEvents.java` | Phát socket khi đơn thay đổi |
| `order/BranchAccess.java` | Kiểm tra người dùng có thuộc chi nhánh không |
| `order/OrderItemStatus.java` | Quy tắc chuyển trạng thái món |
| `customer/CustomerOrderService.java` | Khách đặt / sửa / xóa món |

## 2. Phía khách (customer-fe)

| Nút / màn hình | File giao diện | API | Backend |
|---|---|---|---|
| **Place Order** (giỏ hàng) | `customer-fe/src/features/cart/CartPage.tsx` → `features/cart/usePlaceOrder.ts` → `features/orders/order.service.ts` | `POST /api/customer/orders/{restaurantId}/{branchId}` | `CustomerController` → `CustomerOrderService.create` → socket `order:create` |
| **Theo dõi trạng thái món** (tab Orders) | `customer-fe/src/features/orders/OrdersPage.tsx` → `OrderCard.tsx` → `OrderItemRow.tsx` | `GET /api/customer/orders/{tableId}` | `CustomerOrderService.ordersOfTable` |
| **Sửa đơn** → nút **−** / ghi chú → **Lưu** | `features/orders/EditOrderDialog.tsx` → `features/orders/useOrderEdit.ts` | `PUT /api/customer/orders/{orderId}` (chỉ gửi món có thay đổi, chỉ được giảm số lượng) | `CustomerOrderService.updateItems` → socket `order:update` |
| **Sửa đơn** → nút thùng rác | `features/orders/EditOrderDialog.tsx` → `features/orders/useOrderEdit.ts` | `PUT /api/customer/orders/{orderId}` (số lượng 0) | `CustomerOrderService.updateItems` → món `cancelled` (xoá mềm) → socket `order:update` |
| **Thanh toán** (phần WF3, trước là WF5) | `features/payment/CheckoutDialog.tsx` → `features/payment/useOrderPayment.ts` | xem [`WF3-thanh-toan.md`](WF3-thanh-toan.md) | |
| Tự cập nhật không cần F5 | `features/orders/useCustomerOrders.ts` nghe danh sách `ORDER_CHANGED_EVENTS` (`shared/socket.ts`) | Socket.IO | `OrderEvents.send` gửi vào phòng của phiên khách |

Kiểu dữ liệu đơn ở FE khớp đúng backend: `features/orders/order.service.ts` (ánh xạ `nameSnapshot`, `priceSnapshot`...). Tổng tiền lấy thẳng `subtotal / taxAmount / total` backend đã tính.

## 3. Phía nhân viên (admin-fe)

Menu trái → **Đơn Theo Bàn** (`/orders`) – file `admin-fe/src/features/orders/StaffOrdersPage.tsx`

| Nút | Hàm gọi (`admin-fe/src/features/orders/orderService.ts`) | API | Backend |
|---|---|---|---|
| (mở trang) | `orderService.active` | `GET /api/branches/{branchId}/orders/active` | `OrderController.active` → `OrderService.activeOrders` |
| **Duyệt đơn** | `orderService.confirm` | `PUT /api/branches/{branchId}/orders/{orderId}/confirm` | `OrderService.confirm` → socket `order:confirm` |
| **− / +** (số lượng) | `orderService.updateItem` | `PUT /api/branches/{branchId}/orders/items/{itemId}` | `OrderService.updateItem` → socket `order:update` |
| **Hủy món** | `orderService.cancelItem` | `PUT /api/branches/{branchId}/orders/items/{itemId}/cancel` | `OrderService.cancelItem` → socket `order:cancel` |
| **Đã mang ra** | `orderService.moveStatus(..., "served")` | `PUT /api/branches/{branchId}/kitchen/items/{itemId}/status` | `OrderService.moveStatus` → socket `order:status` |

Chọn chi nhánh (chủ nhà hàng) + `useWorkingBranch`: `admin-fe/src/features/orders/components/BranchPicker.tsx`.

Menu trái → **Lịch Sử Đơn** (`/order-history`) – file `admin-fe/src/features/orders/OrderHistoryPage.tsx`

| Thao tác | Hàm gọi | API | Backend |
|---|---|---|---|
| Chọn ngày / Trang trước / Trang sau | `orderService.history` | `GET /api/branches/{branchId}/orders?date=yyyy-MM-dd&page=1&limit=20` | `OrderController.history` → `OrderService.history` |

## 4. Màn hình bếp (admin-fe)

Menu trái → **Màn Hình Bếp** (`/kds`) – file `admin-fe/src/features/orders/KitchenPage.tsx`. Ba cột: Món mới / Đang nấu / Chờ mang ra.

| Nút | Hàm gọi | API | Backend |
|---|---|---|---|
| (mở trang) | `orderService.kitchenQueue` | `GET /api/branches/{branchId}/kitchen/items` | `OrderController.kitchenQueue` → `OrderService.kitchenQueue` (món đặt trước nằm trên) |
| **Bắt đầu nấu** | `orderService.moveStatus(..., "cooking")` | `PUT /api/branches/{branchId}/kitchen/items/{itemId}/status` | `OrderService.moveStatus` → socket `order:status` |
| **Nấu xong** | `orderService.moveStatus(..., "ready")` | như trên | `OrderService.moveStatus` → socket `order:status` + thông báo "Order ready" cho nhân viên |

## 5. Realtime và chuông báo

- Kết nối socket: cuối file `admin-fe/src/features/orders/orderService.ts`; chuông: `admin-fe/src/shared/bell.ts`
  - `useOrderEvents(token, onEvent)`: có sự kiện đơn hàng thì trang tải lại danh sách.
  - `playBell()`: chuông 2 tiếng bằng Web Audio. Admin reo ở mọi trang khi có đơn mới, món xong hoặc khách gọi (`useNotifications.ts`); `unlockSound()` mở âm thanh ở lần bấm đầu. Màn bếp reo khi có đơn vừa được duyệt.
- **Chỗ duy nhất phát sự kiện đơn hàng**: `src/main/java/com/dineaura/order/OrderEvents.java` → `send(event, order, ...)`. Gửi tới nhân viên, bếp, quản lý chi nhánh, chủ nhà hàng và khách cùng bàn. Payload luôn là `{ tableId, orderId, orderItemId?, status? }`.
- Máy chủ socket: `src/main/java/com/dineaura/realtime/SocketServer.java` (cùng cổng API, đường dẫn `/socket.io/`).

## 6. Phân quyền

| API | Role được gọi | Kiểm tra chi nhánh |
|---|---|---|
| `/api/branches/{branchId}/orders/**` | OWNER, MANAGER, STAFF | `BranchAccess.check` |
| `/api/branches/{branchId}/kitchen/**` | OWNER, MANAGER, STAFF, KDS | `BranchAccess.check` |

`BranchAccess.check`: chủ nhà hàng chỉ thao tác được chi nhánh thuộc nhà hàng của mình. Các role khác chỉ thao tác được chi nhánh được gán.

## 7. Câu hỏi hay gặp

- **Sao không cho bếp nấu món chưa duyệt?** `OrderItemStatus.canMove("pending", "cooking")` trả về `false` → API trả 400.
- **Món đang nấu có hủy được không?** Không. `OrderItem.requireEditable()` (khách và nhân viên dùng chung) → 400 `NOT_ALLOW_UPDATE`.
- **Giá lấy ở đâu?** Lấy từ menu chi nhánh lúc đặt và lưu lại (`priceSnapshot`), không tin giá client gửi lên.
- **Sao nhân viên chi nhánh A không xem được đơn chi nhánh B?** `BranchAccess.check` → 403.
