# SPEC WF4: Gọi món và bếp

| Mục | Nội dung |
|---|---|
| Phiên bản | **1.3.0** |
| Trạng thái | **DRAFT**: chờ người phụ trách ký mục 5. Đủ chữ ký thì đổi thành **APPROVED**, gắn tag git `spec/wf4-ordering/v1.2.0` |
| Phụ trách | Trường Anh |
| Căn cứ | Code `main` commit `282d662` (sau PR #13) |
| Phần chung | [`system-arch.md`](../../global/system-arch.md): vai trò, quy ước API, phân quyền, dữ liệu, realtime, máy trạng thái, mã lỗi. [`constitution.md`](../../global/constitution.md): luật bất biến |

> Spec đã APPROVED thì **không sửa trong sprint**. Phát sinh thì ghi `SPEC_addendum.md` trong thư mục này, gộp vào bản sau. Đổi hợp đồng theo [system-arch mục 15](../../global/system-arch.md).

Ký hiệu loại yêu cầu (EARS) `[U] [E] [S] [O] [X]` và cột Quyền (O, M, S, K, A, G): xem đầu [`system-arch.md`](../../global/system-arch.md).

## 1. Yêu cầu

**Phía khách (`guestToken`, trừ API vào bàn):**

| Method | Đường dẫn | Chức năng |
|---|---|---|
| POST | `/api/customer/auth/{restaurantId}/{branchId}/{tableId}` | Khách nhập tên (`{ "name" }`, tối đa 50 ký tự), nhận `guestToken`; mở phiên nếu bàn chưa có |
| GET | `/api/customer/restaurants/{restaurantId}/{branchId}?tableId=` | Thông tin nhà hàng, chi nhánh; có `tableId` thì kèm `table` (tên bàn, tên phòng của khách) |
| GET | `/api/customer/menu/{restaurantId}/{branchId}` | Menu cho khách (BR3-1, BR3-2) |
| GET / DELETE | `/api/customer/cart` | Xem / xoá giỏ chung |
| POST | `/api/customer/cart/items` | Thêm món vào giỏ chung |
| PUT | `/api/customer/cart/items/{menuItemId}` | Đặt số lượng (0 = bỏ) |
| POST | `/api/customer/orders/{restaurantId}/{branchId}` | Đặt đơn: `{ tableId, note, orderItems: [{ menuItemId, quantity≥1, note, createdBy }] }` |
| GET | `/api/customer/orders/{tableId}` | Các đơn của phiên hiện tại |
| PUT | `/api/customer/orders/items/{orderItemId}/received` | Khách xác nhận đã nhận món `served` (BR4-21) |
| PUT | `/api/customer/orders/{orderId}` | Sửa món chưa nấu: `{ orderItems: [{ orderItemId, quantity≥0, note, updatedBy }] }`; `quantity = 0` là huỷ món (BR4-18) |
| POST | `/api/customer/call-staff` | Gọi nhân viên: `{ requestType, note }` |

**Phía nhân viên (`/api/branches/{branchId}`):**

| Method | Đường dẫn | Quyền | Chức năng |
|---|---|---|---|
| GET | `/orders/active` | O, M, S | Đơn chưa thanh toán của chi nhánh |
| PUT | `/orders/{orderId}/confirm` | O, M, S | Duyệt: mọi món `pending` → `confirmed` |
| PUT | `/orders/items/{itemId}` | O, M, S | Sửa số lượng / ghi chú món chưa nấu |
| PUT | `/orders/items/{itemId}/cancel` | O, M, S | Huỷ món chưa nấu |
| GET | `/orders?date=yyyy-MM-dd&tableId=&paid=&guest=` | O, M, S | Lịch sử đơn theo ngày (mặc định hôm nay); lọc thêm theo bàn, đã/chưa thanh toán, tên khách (BR4-20) |
| GET | `/orders/{orderId}` | O, M, S | Chi tiết một đơn: món, người đặt, người sửa, giờ, tiền trước thuế, thuế, tổng (BR4-20) |
| GET | `/kitchen/items` | O, M, S, K | Hàng đợi bếp: món `confirmed`/`cooking`/`ready`, đặt trước lên trước |
| PUT | `/kitchen/items/{itemId}/status` | O, M, S, K | `{ "status": "cooking" \| "ready" \| "served" }` |

- **BR4-1 [E]:** WHEN khách nhập tên ở bàn chưa có phiên mở, THE hệ thống SHALL mở phiên bàn mới và cấp `guestToken` hạn **12 giờ**; nếu bàn đã có phiên mở thì cho khách vào phiên đó.
- **BR4-2 [X]:** IF bàn, chi nhánh hoặc nhà hàng đang tắt, hoặc bàn không thuộc chi nhánh trong link, THEN THE hệ thống SHALL từ chối khách vào bàn.
- **BR4-3 [U]:** THE giỏ hàng SHALL dùng chung cho mọi khách cùng phiên bàn.
- **BR4-4 [E]:** WHEN giỏ chung thay đổi, THE hệ thống SHALL phát `cart:updated` tới mọi khách cùng phiên.
- **BR4-5 [X]:** IF hai khách sửa giỏ cùng lúc và bản giỏ đã cũ, THEN THE hệ thống SHALL trả `CART_CONFLICT` (409) thay vì ghi đè.
- **BR4-6 [U]:** THE trạng thái món SHALL đi đúng thứ tự `pending → confirmed → cooking → ready → served`, mỗi lần **một bước** ([system-arch mục 10.1](../../global/system-arch.md)).
- **BR4-7 [X]:** IF yêu cầu đổi trạng thái món nhảy cóc hoặc lùi bước, THEN THE hệ thống SHALL từ chối.
- **BR4-8 [S]:** WHILE món ở `pending` hoặc `confirmed`, THE hệ thống SHALL cho khách và nhân viên sửa số lượng, ghi chú, hoặc huỷ món (luật chung `OrderItem.requireEditable()`).
- **BR4-9 [X]:** IF sửa hoặc huỷ món đã `cooking`, `ready` hoặc `served`, THEN THE hệ thống SHALL trả `NOT_ALLOW_UPDATE`.
- **BR4-10 [U]:** THE món `cancelled` SHALL vẫn nằm trong đơn để tra cứu nhưng không tính tiền (INV-4).
- **BR4-11 [X]:** IF phiên bàn đã thanh toán, THEN THE hệ thống SHALL từ chối mọi thao tác thêm, sửa, xoá món với `NOT_ALLOW_UPDATE` hoặc `ORDER_PAID`.
- **BR4-18 [E]:** WHEN khách đặt số lượng một món chưa nấu về 0, THE hệ thống SHALL chuyển món sang `cancelled` (xoá mềm, giữ số lượng gốc), tính lại tổng đơn và phát `order:update`; không xoá món hay đơn khỏi cơ sở dữ liệu.
- **BR4-19 [U]:** THE API cho khách SHALL chỉ trả bàn của chính khách (qua `?tableId=`), không trả danh sách mọi bàn của chi nhánh.
- **BR4-20 [O]:** WHERE nhân viên xem lịch sử đơn có truyền `tableId`, `paid` hoặc `guest`, THE hệ thống SHALL chỉ trả đơn trong ngày đã chọn khớp **mọi** điều kiện; `guest` khớp khi tên người đặt một món chứa chuỗi đó (không phân biệt hoa thường). Đơn ngoài chi nhánh trả `ORDER_NOT_FOUND` (404).
- **BR4-21 [E]:** WHEN khách bấm "Đã nhận" ở món `served` của phiên mình, THE hệ thống SHALL ghi `receivedAt` cho món (bấm lại không đổi giờ đã ghi), **không** đổi trạng thái món, và phát `order:update`. IF món chưa `served`, THEN trả `ITEM_NOT_SERVED` (400).
- **BR4-22 [U]:** THE nút "Báo món sai" của khách SHALL dùng lại API gọi nhân viên (`GENERAL_ASSISTANCE`, ghi chú kèm tên món), chịu cùng giới hạn 60 giây ở BR4-15.
- **BR4-23 [U]:** THE màn "Đơn theo bàn" SHALL cho lọc theo bàn và chỉ đơn còn món chờ duyệt; màn bếp SHALL cho gom món cùng tên và ghi chú trong mỗi cột (lọc, gom ở giao diện, không thêm API).
- **BR4-12 [E]:** WHEN nhân viên duyệt đơn, THE hệ thống SHALL chuyển mọi món `pending` của đơn sang `confirmed` và phát `order:confirm`.
- **BR4-13 [U]:** THE hàng đợi bếp SHALL gồm món `confirmed`, `cooking`, `ready` của chi nhánh, món đặt trước đứng trước.
- **BR4-14 [U]:** THE hệ thống SHALL phát mọi sự kiện đơn hàng qua **một chỗ duy nhất** là `OrderEvents.send` ([system-arch mục 9.1](../../global/system-arch.md)).
- **BR4-15 [X]:** IF một phiên gọi nhân viên lần nữa trong vòng **60 giây**, THEN THE hệ thống SHALL từ chối (429). Loại yêu cầu hợp lệ: `WET_TISSUES`, `REFILL_WATER`, `GENERAL_ASSISTANCE`, `CASH_PAYMENT`.
- **BR4-16 [E]:** WHEN khách gọi nhân viên, THE hệ thống SHALL tạo thông báo và phát `staff:call` tới Staff của chi nhánh và Owner.
- **BR4-17 [X]:** IF khách dùng `guestToken` của phiên khác hoặc đã hết hạn, THEN THE hệ thống SHALL trả 401 và không trả dữ liệu đơn.

## 2. Tiêu chí nghiệm thu (Given–When–Then)

Tiêu chí có dấu ✋ kiểm bằng tay; còn lại có test tự động (mục 3).

- **AC4-1** (BR4-4) ✋: **Given** hai điện thoại cùng bàn, **When** máy 1 thêm món, **Then** giỏ máy 2 cập nhật trong 2 giây.
- **AC4-2** (BR4-6, BR4-7): **Given** món `confirmed`, **When** bếp đặt thẳng `ready`, **Then** bị từ chối; đặt `cooking` thì được.
- **AC4-3** (BR4-9): **Given** món `cooking`, **When** khách sửa số lượng, **Then** nhận `NOT_ALLOW_UPDATE`.
- **AC4-4** (BR4-10, INV-4): **Given** đơn 2 món 100.000đ và 50.000đ, thuế 10%, **When** huỷ món 50.000đ, **Then** tổng đơn là 110.000đ.
- **AC4-5** (BR4-11): **Given** phiên đã thanh toán, **When** khách đặt thêm món, **Then** bị từ chối.
- **AC4-7** (BR4-20): **Given** hôm nay bàn A có 1 đơn chưa trả, bàn B có 1 đơn đã trả, **When** lọc `paid=false`, **Then** chỉ thấy đơn bàn A.
- **AC4-8** (BR4-21): **Given** món đang `ready`, **When** khách bấm "Đã nhận", **Then** nhận `ITEM_NOT_SERVED`; khi món `served` thì được và trạng thái vẫn là `served`.
- **AC4-6** (BR4-15): **Given** khách vừa gọi nhân viên, **When** gọi lần nữa sau 30 giây, **Then** nhận 429.

## 3. Truy vết (yêu cầu → test)

Đường dẫn test tính từ `src/test/java/com/dineaura/`. **CHƯA CÓ TEST** là khoảng trống: việc bổ sung nằm trong [`TASKS.md`](TASKS.md).

| Yêu cầu | Test tự động |
|---|---|
| BR4-1, BR4-2 | **CHƯA CÓ TEST** (khách vào bàn) |
| BR4-3, BR4-4, BR4-5 | **CHƯA CÓ TEST** (giỏ chung) |
| BR4-6, BR4-7 | `order/OrderRulesTest#itemMovesForwardOneStepAtATime`, `#itemCannotSkipStepsOrGoBack` |
| BR4-8, BR4-9 | `order/OrderRulesTest#onlyItemsNotYetCookingCanBeEdited` |
| BR4-18 | `customer/CustomerOrderCancelTest#quantityZeroCancelsTheItemInsteadOfDeletingIt` |
| BR4-19 | **CHƯA CÓ TEST** ✋ (mở trang khách, xem tên bàn) |
| BR4-10 | `order/OrderRulesTest#orderTotalSkipsCancelledItemsAndAddsTax` |
| BR4-11 | **CHƯA CÓ TEST** |
| BR4-12, BR4-13, BR4-14 | **CHƯA CÓ TEST** (`OrderService`) |
| BR4-15, BR4-16 | **CHƯA CÓ TEST** (`CallStaffThrottle`) |
| BR4-20 | `order/OrderHistoryFilterTest` |
| BR4-21 | `customer/CustomerOrderReceivedTest` |
| BR4-22, BR4-23 | **CHƯA CÓ TEST** ✋ (giao diện) |
| BR4-17 | `customer/GuestTokenServiceTest` (ký và kiểm token), `payment/GuestPaymentStatusTest` |

## 4. Lịch sử

Xem [`CHANGELOG.md`](CHANGELOG.md).

## 5. Xác nhận

| Vai trò | Người | Đồng ý (ký / ngày) |
|---|---|---|
| Phụ trách WF4 | Trường Anh | |
| Trưởng nhóm | Trường Anh | |
