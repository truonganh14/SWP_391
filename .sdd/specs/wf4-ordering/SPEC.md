# SPEC WF4: Gọi món và bếp

| Mục | Nội dung |
|---|---|
| Phiên bản | **1.9.1** |
| Trạng thái | **DRAFT**: chờ người phụ trách ký mục 5. Đủ chữ ký thì đổi thành **APPROVED**, gắn tag git `spec/wf4-ordering/v1.7.0` |
| Phụ trách | Trường Anh |
| Căn cứ | Đối chiếu API, mã yêu cầu và test với code `main` `8ecd22e` (2026-12-18), cộng các thay đổi ghi ở CHANGELOG cùng ngày |
| Phần chung | [`system-arch.md`](../../global/system-arch.md): vai trò, quy ước API, phân quyền, dữ liệu, realtime, máy trạng thái, mã lỗi. [`constitution.md`](../../global/constitution.md): luật bất biến |

> Spec đã APPROVED thì **không sửa trong sprint**. Phát sinh thì ghi `SPEC_addendum.md` trong thư mục này, gộp vào bản sau. Đổi hợp đồng theo [system-arch mục 15](../../global/system-arch.md).

Ký hiệu loại yêu cầu (EARS) `[U] [E] [S] [O] [X]` và cột Quyền (O, M, S, K, A, G): xem đầu [`system-arch.md`](../../global/system-arch.md).

## Clarifications

Ghi theo bước `/speckit-clarify`. Câu đã trả lời lấy từ spec và code hiện có, người phụ trách WF xác nhận lại khi ký. Câu còn mở chưa được tự quyết.

### Session 2026-12-18

- Q: Phòng của bàn đang tắt thì khách vào được không? → A: Không, trả 409 `ROOM_INACTIVE`. BR4-2 mới nhắc bàn, chi nhánh, nhà hàng; phòng tắt làm bàn thành `DISABLED` theo system-arch 10.2.
- Q: Khi nào trả `NOT_ALLOW_UPDATE`, khi nào trả `ORDER_PAID` (BR4-11)? → A: Khách nhận `NOT_ALLOW_UPDATE`, nhân viên nhận `ORDER_PAID`.
- Q: Khách gọi nhân viên thất bại có bị tính lượt 60 giây không? → A: Không, lượt được hoàn lại (BR4-15).

**Còn mở, chờ người quyết:**

- BR4-5 ghi trả `CART_CONFLICT` ngay khi giỏ cũ. Code tự thử lại tới 5 lần rồi mới trả lỗi. Giữ cách này và sửa câu chữ BR4-5? (Người quyết: Trường Anh)
- Có thêm phòng tắt vào BR4-2 không? (Người quyết: Trường Anh)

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

**Thông báo cho nhân viên (`/api/task-notifs`):**

| Method | Đường dẫn | Quyền | Chức năng |
|---|---|---|---|
| GET | `/api/task-notifs` | O, M, S | Thông báo 24 giờ gần nhất của các chi nhánh được phép xem, mới nhất trước, tối đa 100 (BR4-27) |
| PUT | `/api/task-notifs/{id}/take` | O, M, S | Nhận một thông báo (BR4-28) |

- **BR4-1 [E]:** WHEN khách nhập tên ở bàn chưa có phiên mở, THE hệ thống SHALL mở phiên bàn mới và cấp `guestToken` hạn **12 giờ**; nếu bàn đã có phiên mở thì cho khách vào phiên đó. Lúc này bàn mới được giữ (`UNAVAILABLE`), chưa phải `OCCUPIED` (BR2-10).
- **BR4-24 [E]:** WHEN khách đặt đơn đầu tiên của phiên, THE hệ thống SHALL đánh dấu phiên `hasOrder = true` và chuyển bàn sang `OCCUPIED`.
- **BR4-25 [E]:** WHEN nhân viên duyệt món, hoặc món đã duyệt bị đổi số lượng hay huỷ, THE hệ thống SHALL gọi WF5 ghi sổ kho theo định lượng (BR5-9, BR5-40). IF ghi sổ lỗi, THEN trạng thái món SHALL vẫn được giữ và hệ thống SHALL thử lại mỗi 30 giây.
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
- **BR4-31 [X]:** IF khách thêm giỏ hoặc đặt món vượt số phần kho còn đặt được, hoặc nhân viên duyệt món mà kho không đủ, THEN THE hệ thống SHALL trả `MENU_ITEM_INSUFFICIENT_STOCK` (BR5-38, BR5-39). Máy khách SHALL khoá nút "+" khi số trong giỏ bằng số phần còn lại và báo "Món X chỉ còn N phần".
- **BR4-13 [U]:** THE hàng đợi bếp SHALL gồm món `confirmed`, `cooking`, `ready` của chi nhánh, món đặt trước đứng trước.
- **BR4-14 [U]:** THE hệ thống SHALL phát mọi sự kiện đơn hàng qua **một chỗ duy nhất** là `OrderEvents.send`, trừ `order:paid` do `PaymentLifecycleService` (WF3) phát sau khi thanh toán ([system-arch mục 9.1](../../global/system-arch.md)).
- **BR4-15 [X]:** IF một phiên gọi nhân viên lần nữa trong vòng **60 giây**, THEN THE hệ thống SHALL từ chối (429). Loại yêu cầu hợp lệ: `WET_TISSUES`, `REFILL_WATER`, `GENERAL_ASSISTANCE`, `CASH_PAYMENT`.
- **BR4-16 [E]:** WHEN khách gọi nhân viên, THE hệ thống SHALL tạo thông báo và phát `staff:call` tới Staff của chi nhánh và Owner.
- **BR4-26 [E]:** WHEN có khách gọi, THE màn admin-fe của Staff SHALL rung chuông và hiện thông báo gồm tên bàn, loại yêu cầu, ghi chú và giờ gọi ở **mọi trang**, giữ tới khi có người nhận hoặc quá 60 phút. Yêu cầu `CASH_PAYMENT` có thêm nút mở trang Thanh Toán. Cùng bàn gọi lại cùng yêu cầu thì gộp thành một dòng.
- **BR4-27 [U]:** THE nút chuông của Owner, Manager, Staff SHALL hiện thông báo thật lấy từ API: khách gọi, đơn mới, món nấu xong, tồn kho thấp; chỉ của chi nhánh mình được phép, và Staff SHALL không thấy tồn kho thấp. Số trên chuông là số thông báo chưa ai nhận. Khách gọi, đơn mới và món nấu xong SHALL kêu chuông ở mọi trang (BR6-3).
- **BR4-28 [E]:** WHEN một người nhận thông báo, THE hệ thống SHALL ghi người nhận và phát `task-notif:taken` để các máy khác cập nhật. IF người khác đã nhận trước, THEN trả `TASK_ALREADY_TAKEN` (409); cùng người bấm lại thì trả kết quả cũ. IF thông báo ngoài phạm vi, THEN trả 404.
- **BR4-29 [E]:** WHEN đơn được duyệt hoặc món được mang ra, THE hệ thống SHALL tự đánh dấu đã nhận cho thông báo "Đơn mới" hoặc "Món đã xong" tương ứng.
- **BR4-30 [E]:** WHEN phiên được chuyển bàn (BR2-23), THE hệ thống SHALL phát `session:moved` tới khách; máy đang mở SHALL tự sang bàn mới, giữ tên, giỏ và đơn, không phải quét lại QR. Máy lỡ sự kiện SHALL tự sang bàn mới khi kết nối lại, dựa vào `tableId` trong `GET /api/customer/cart`. Khách của phiên trống bị đóng ở bàn đích SHALL được mời nhập lại tên để vào phiên vừa chuyển tới. Màn nhân viên và bếp SHALL hiện tên bàn mới không cần F5.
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
- **AC4-9** (BR4-1, BR4-24): **Given** bàn trống, **When** nhiều khách cùng quét QR và nhập tên, **Then** mọi khách vào cùng một phiên, bàn ở `UNAVAILABLE`; **When** có đơn đầu tiên, **Then** bàn chuyển `OCCUPIED`.
- **AC4-10** (BR4-16, BR4-26): **Given** Staff đang mở admin-fe ở trang bất kỳ, **When** khách chọn trả tiền mặt và bấm "Gọi nhân viên", **Then** màn Staff hiện tên bàn, yêu cầu tiền mặt và nút mở trang Thanh Toán; tải lại trang vẫn còn; bấm "Đã xử lý" thì thông báo mất.
- **AC4-11** (BR4-27, BR4-28): **Given** hai Staff cùng chi nhánh thấy một thông báo, **When** người thứ nhất nhận, **Then** người thứ hai bấm nhận thì có 409 `TASK_ALREADY_TAKEN`; Staff chi nhánh khác không thấy thông báo và nhận 404.
- **AC4-12** (BR4-29): **Given** có thông báo "Đơn mới", **When** Staff duyệt đơn đó, **Then** thông báo thành đã nhận.
- **AC4-14** (BR4-31): **Given** Phở bò còn đặt được 5 phần, **When** khách đặt 6 phần, **Then** bị từ chối, không có đơn mới; **When** nhân viên duyệt đơn mà kho đã hết, **Then** bị từ chối và món vẫn `pending`.
- **AC4-13** (BR4-30) ✋: **Given** điện thoại đang mở ở bàn 1 có đơn, **When** Staff chuyển sang bàn 2, **Then** điện thoại tự hiện bàn 2 với đúng đơn và giỏ; màn nhân viên và bếp hiện bàn 2; **When** máy khác quét QR bàn 2 và nhập tên, **Then** vào cùng phiên đó.

## 3. Truy vết (yêu cầu → test)

Đường dẫn test tính từ `src/test/java/com/dineaura/`. **CHƯA CÓ TEST** là khoảng trống: việc bổ sung nằm trong [`TASKS.md`](TASKS.md).

| Yêu cầu | Test tự động |
|---|---|
| BR4-1 | `customer/GuestFlowIntegrationTest#guestsScanningTheSameTableTogetherShareOneSessionAndHoldTheTable` (AC4-9), `#legacyOpenSessionIsCompletedInsteadOfOpeningAnother` |
| BR4-2 | `customer/GuestFlowIntegrationTest#rejectsGuestsWhenTheTableBranchOrRestaurantIsNotUsable` |
| BR4-3 | `customer/GuestFlowIntegrationTest#guestsShareOneCartOrderOccupiesTheTableAndAPaidSessionIsClosedForChanges` |
| BR4-4, BR4-5 | `customer/SessionCartServiceTest` (3 test) |
| BR4-6, BR4-7 | `order/OrderRulesTest#itemMovesForwardOneStepAtATime`, `#itemCannotSkipStepsOrGoBack` |
| BR4-8, BR4-9 | `order/OrderRulesTest#onlyItemsNotYetCookingCanBeEdited` |
| BR4-18 | `customer/CustomerOrderCancelTest#quantityZeroCancelsTheItemInsteadOfDeletingIt` |
| BR4-19 | `table/RoomTableIntegrationTest#customerTableLookupReturnsOnlyTheirTableAndScopesRoomNames` |
| BR4-10 | `order/OrderRulesTest#orderTotalSkipsCancelledItemsAndAddsTax` |
| BR4-11 | `customer/GuestFlowIntegrationTest#guestsShareOneCartOrderOccupiesTheTableAndAPaidSessionIsClosedForChanges` (khách, AC4-5), `order/OrderServiceTest#paidOrderCannotBeChangedByStaff` (nhân viên) |
| BR4-12 | `order/OrderServiceTest#confirmMovesEveryPendingItemAndLeavesTheRest` |
| BR4-13 | `order/OrderServiceTest#kitchenQueueKeepsOnlyKitchenStatusesOldestFirst` |
| BR4-14 | `order/OrderServiceTest#orderEventsAreEmittedFromOnePlaceOnly` |
| BR4-15, BR4-16 | `customer/CallStaffTest` (3 test) |
| BR4-20 | `order/OrderHistoryFilterTest` |
| BR4-21 | `customer/CustomerOrderReceivedTest` |
| BR4-22, BR4-23 | ✋ (giao diện, T407) |
| BR4-24 | `customer/GuestFlowIntegrationTest#guestsShareOneCartOrderOccupiesTheTableAndAPaidSessionIsClosedForChanges` (đặt đơn đầu tiên), `table/TableSessionsTest`, `table/TableStatusServiceTest` |
| BR4-26, BR4-27 (giao diện) | `admin-fe/tests/taskNotif.test.mjs` |
| BR4-27, BR4-28, BR4-29 | `tasknotif/TaskNotifIntegrationTest` (AC4-11, AC4-12) |
| BR4-25 | `order/OrderStockServiceTest#kitchenStatusSurvivesStockFailureAndRetryUsesOriginalRecipe` |
| BR4-31 | `inventory/InventoryIntegrationTest#guestsCannotOrderMorePortionsThanStockLeftAfterPendingOrders`, `#confirmDeductsStockOnceRejectsShortageAndCancelReturnsIt` (AC4-14); khoá nút "+" ✋ |
| BR4-30 | `customer/GuestFlowIntegrationTest#staffMovesAGuestSessionWithItsOrdersToAnotherTable` (API, `tableId` trong giỏ); giao diện khách ✋ (AC4-13) |
| BR4-17 | `customer/GuestTokenServiceTest` (ký và kiểm token), `payment/GuestPaymentStatusTest` |

## 4. Lịch sử

Xem [`CHANGELOG.md`](CHANGELOG.md).

## 5. Xác nhận

| Vai trò | Người | Đồng ý (ký / ngày) |
|---|---|---|
| Phụ trách WF4 | Trường Anh | |
| Trưởng nhóm | Trường Anh | |
