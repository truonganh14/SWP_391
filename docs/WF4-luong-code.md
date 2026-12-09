# WF4 – Order & Kitchen Fulfillment: nút nào → code nào

Tài liệu để trả lời nhanh khi hội đồng chỉ vào một nút và hỏi "code chạy từ đâu đến đâu".
Mỗi dòng đi theo đúng thứ tự: **Giao diện → hàm gọi API → Controller → Service → Socket báo cho ai**.

## 1. Vòng đời một món

```
Khách đặt         Nhân viên duyệt     Bếp bấm            Bếp bấm         Nhân viên bấm
  pending  ────────▶  confirmed  ────────▶  cooking  ────────▶  ready  ────────▶  served
     │                    │
     └──── Hủy món ───────┴──▶ cancelled   (chỉ khi món chưa nấu)
```

- Quy tắc nằm ở **một chỗ duy nhất**: `src/main/java/com/dineaura/order/OrderItemStatus.java`
  - `canMove(from, to)`: chỉ cho đi đúng 1 bước kế tiếp, không nhảy cóc, không quay lui.
  - `editableByCustomer(status)`: chỉ món `pending`/`confirmed` mới được sửa hoặc hủy.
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
| **Place Order** (giỏ hàng) | `customer-fe/src/features/cart/index.tsx` → `features/home/hooks/usePlaceOrder.ts` → `features/home/services/order.service.ts` | `POST /api/customer/orders/{restaurantId}/{branchId}` | `CustomerController` → `CustomerOrderService.create` → socket `order:create` |
| **Theo dõi trạng thái món** (tab Orders) | `customer-fe/src/features/orders/index.tsx` → `features/home/components/OrdersView/index.tsx` | `GET /api/customer/orders/{tableId}` | `CustomerOrderService.ordersOfTable` |
| **Sửa đơn** → nút **−** / ghi chú → **Lưu** | `OrdersView/EditOrderDialog.tsx` | `PUT /api/customer/orders/{orderId}` (chỉ gửi món có thay đổi, chỉ được giảm số lượng) | `CustomerOrderService.updateItems` → socket `order:update` |
| **Sửa đơn** → nút thùng rác | `OrdersView/EditOrderDialog.tsx` | `DELETE /api/customer/orders/orderItem/{id}` | `CustomerOrderService.deleteItem` → socket `order-item:deleted` |
| **Thanh toán** (phần WF5) | `OrdersView/CheckoutDialog.tsx` | xem WF5 | |
| Tự cập nhật không cần F5 | `features/home/hooks/useCustomerOrders.ts` nghe danh sách `ORDER_CHANGED_EVENTS` (`customer-socket.service.ts`) | Socket.IO | `OrderEvents.send` gửi vào phòng của phiên khách |

Kiểu dữ liệu đơn ở FE khớp đúng backend: `features/home/services/order.service.ts` (ánh xạ `nameSnapshot`, `priceSnapshot`...). Tổng tiền lấy thẳng `subtotal / taxAmount / total` backend đã tính.

## 3. Phía nhân viên (admin-fe)

Menu trái → **Đơn Theo Bàn** (`/orders`) – file `admin-fe/src/pages/StaffOrdersPage.tsx`

| Nút | Hàm gọi (`admin-fe/src/services/orderService.ts`) | API | Backend |
|---|---|---|---|
| (mở trang) | `orderService.active` | `GET /api/branches/{branchId}/orders/active` | `OrderController.active` → `OrderService.activeOrders` |
| **Duyệt đơn** | `orderService.confirm` | `PUT /api/branches/{branchId}/orders/{orderId}/confirm` | `OrderService.confirm` → socket `order:confirm` |
| **− / +** (số lượng) | `orderService.updateItem` | `PUT /api/branches/{branchId}/orders/items/{itemId}` | `OrderService.updateItem` → socket `order:update` |
| **Hủy món** | `orderService.cancelItem` | `PUT /api/branches/{branchId}/orders/items/{itemId}/cancel` | `OrderService.cancelItem` → socket `order:cancel` |
| **Đã mang ra** | `orderService.moveStatus(..., "served")` | `PUT /api/branches/{branchId}/kitchen/items/{itemId}/status` | `OrderService.moveStatus` → socket `order:status` |

Chọn chi nhánh (chủ nhà hàng) + `useWorkingBranch`: `admin-fe/src/components/orders/BranchPicker.tsx`.

Menu trái → **Lịch Sử Đơn** (`/order-history`) – file `admin-fe/src/pages/OrderHistoryPage.tsx`

| Thao tác | Hàm gọi | API | Backend |
|---|---|---|---|
| Chọn ngày / Trang trước / Trang sau | `orderService.history` | `GET /api/branches/{branchId}/orders?date=yyyy-MM-dd&page=1&limit=20` | `OrderController.history` → `OrderService.history` |

## 4. Màn hình bếp (admin-fe)

Menu trái → **Màn Hình Bếp** (`/kds`) – file `admin-fe/src/pages/KitchenPage.tsx`. Ba cột: Món mới / Đang nấu / Chờ mang ra.

| Nút | Hàm gọi | API | Backend |
|---|---|---|---|
| (mở trang) | `orderService.kitchenQueue` | `GET /api/branches/{branchId}/kitchen/items` | `OrderController.kitchenQueue` → `OrderService.kitchenQueue` (món đặt trước nằm trên) |
| **Bắt đầu nấu** | `orderService.moveStatus(..., "cooking")` | `PUT /api/branches/{branchId}/kitchen/items/{itemId}/status` | `OrderService.moveStatus` → socket `order:status` |
| **Nấu xong** | `orderService.moveStatus(..., "ready")` | như trên | `OrderService.moveStatus` → socket `order:status` + thông báo "Order ready" cho nhân viên |

## 5. Realtime và chuông báo

- Kết nối socket + chuông: cuối file `admin-fe/src/services/orderService.ts`
  - `useOrderEvents(token, onEvent)`: có sự kiện đơn hàng thì trang tải lại danh sách.
  - `playBell()`: chuông 2 tiếng bằng Web Audio. Màn nhân viên reo khi có đơn mới hoặc món xong. Màn bếp reo khi có đơn vừa được duyệt.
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
- **Món đang nấu có hủy được không?** Không. `OrderService.changeItem` kiểm tra `editableByCustomer` → 400.
- **Giá lấy ở đâu?** Lấy từ menu chi nhánh lúc đặt và lưu lại (`priceSnapshot`), không tin giá client gửi lên.
- **Sao nhân viên chi nhánh A không xem được đơn chi nhánh B?** `BranchAccess.check` → 403.
