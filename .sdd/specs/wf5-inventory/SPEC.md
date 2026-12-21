# SPEC WF5: Quản lý kho nguyên liệu

| Mục | Nội dung |
|---|---|
| Phiên bản | **0.4.0** |
| Trạng thái | **DRAFT**. **Đã có code trên `main`** (backend `inventory/`, admin-fe `features/inventory/`); chờ nghiệm thu mục 7 và chữ ký mục 9 để chuyển APPROVED. Nhánh `feature/wf6` và tài liệu Word gọi phần này là WF6. |
| Căn cứ | Đối chiếu API, mã lỗi, trạng thái phiếu với code `main` `8ecd22e` (2026-12-18), cộng các thay đổi ghi ở CHANGELOG cùng ngày |
| Phụ trách | Linh |
| Mức độ | Detailed (phần giá vốn đụng tiền: Formal) |
| Phần chung | [`system-arch.md`](../../global/system-arch.md), [`constitution.md`](../../global/constitution.md) |

> Từ 2026-12-16, **WF5 là Quản lý kho**. Phần thanh toán và doanh thu (WF5 cũ) đã gộp vào [WF3](../wf3-menu-payment/SPEC.md). Code cũ ghi "WF5" (comment, class CSS `wf5-…`, biến `WF5_CASSO_ENABLED`) là phần thanh toán, không phải kho.

Ký hiệu loại yêu cầu (EARS) `[U] [E] [S] [O] [X]` và cột Quyền (O, M, S, K, A, G): xem đầu [`system-arch.md`](../../global/system-arch.md).

## Clarifications

Ghi theo bước `/speckit-clarify`. Câu đã trả lời lấy từ spec và code hiện có, người phụ trách WF xác nhận lại khi ký. Câu còn mở chưa được tự quyết.

### Session 2026-12-18

- Q: Kiểm kê lệch đúng 5% thì có cần duyệt không? → A: Không, chỉ khi **vượt** 5% (BR5-20).
- Q: Tồn đang âm mà nhập hàng thì giá vốn tính sao? → A: Coi lượng cũ bằng 0, giá vốn lấy theo lần nhập đó (`StockRules.average`).
- Q: Phiếu chuyển bị huỷ thì ghi sổ thế nào? → A: Cộng đủ lại cho nơi gửi bằng `TRANSFER_IN` (SPEC mục 5, quy ước triển khai).

**Còn mở, chờ người quyết:**

- Báo cáo tính ngày theo múi giờ nào? BR5-24 ghi múi giờ nhà hàng, quy ước ở mục 5 và code ghi giờ Việt Nam. (Người quyết: Linh)
- Lỗi xung đột trạng thái trả 400 hay 409 (T509)? (Người quyết: Linh)
- BR5-18 giữ hay bỏ, vì WF4 không cho huỷ món đã nấu? (Người quyết: Linh, Trường Anh)

## 1. Bối cảnh và mục tiêu

Nhà hàng chưa biết mỗi chi nhánh còn bao nhiêu nguyên liệu, món nào sắp không nấu được và mỗi món tốn bao nhiêu tiền vốn. WF5 theo dõi tồn kho nguyên liệu theo chi nhánh, trừ kho khi nhân viên duyệt món, không cho khách đặt quá số phần còn nấu được, tự báo hết món khi thiếu nguyên liệu và tính giá vốn, lãi gộp từng món.

Đo thành công:
- Tồn trên hệ thống khớp sổ kho 100% (test đối soát, mục 8).
- Bếp bấm "Bắt đầu nấu" thì tồn đổi trong ≤ 2 giây; hết nguyên liệu thì khách thấy "Hết món" không cần F5.
- Kiểm kê một chi nhánh 50 nguyên liệu xong trong ≤ 15 phút.

## 2. Phạm vi

- **Trong phạm vi (đợt 1, đủ để demo):** danh mục nguyên liệu, nhà cung cấp, định lượng món, tồn đầu kỳ, phiếu nhập, tự trừ kho khi nấu, tự báo hết món, báo cáo tồn.
- **Trong phạm vi (đợt 2):** cảnh báo tồn thấp, hủy hàng, kiểm kê, giá vốn và lãi gộp món.
- **Trong phạm vi (đợt 3, tuỳ chọn):** chuyển kho giữa chi nhánh.
- **Ngoài phạm vi (và lý do):** đặt hàng tự động với nhà cung cấp, công nợ nhà cung cấp, quản lý theo lô và FIFO theo hạn dùng (chỉ lưu hạn dùng để xem), mã vạch, nhà cung cấp đăng nhập hệ thống. Lý do: vượt khối lượng đồ án; giá vốn dùng bình quân gia quyền là đủ.
- **Không được tự quyết (người hoặc AI):** đổi luật trạng thái món WF4 (`OrderItemStatus.canMove`), đổi sự kiện `menuItem:soldOut` của WF3, thêm vai trò. Móc vào WF3/WF4 theo hợp đồng mục 4.3, đổi thì hỏi người phụ trách WF đó.

## 3. Vai trò và quyền

Không thêm vai trò mới.

| Vai trò | Được làm |
|---|---|
| OWNER | Khai báo nguyên liệu, nhà cung cấp, định lượng món; mọi thao tác kho ở mọi chi nhánh; duyệt kiểm kê lệch lớn; xem báo cáo toàn chuỗi |
| MANAGER | Tồn đầu kỳ, phiếu nhập, hủy hàng, kiểm kê, chuyển kho, báo cáo ở chi nhánh được gán |
| KDS | Xem tồn, ghi hủy hàng ở chi nhánh được gán |
| STAFF | Xem tồn ở chi nhánh được gán |

## 4. Dữ liệu

### 4.1 Collection mới

| Collection | Trường chính | Ghi chú |
|---|---|---|
| `ingredients` | `restaurantId`, `name`, `baseUnit` (g, ml, cái), `purchaseUnit`, `purchaseFactor`, `minStock`, `isActive`, `isDeleted` | Dùng chung cả nhà hàng; tên duy nhất trong nhà hàng |
| `suppliers` | `restaurantId`, `name`, `phone`, `address`, `isDeleted` | Chỉ là dữ liệu |
| `recipes` | `restaurantId`, `menuItemId`, `lines[{ingredientId, quantity}]`, `updatedAt` | Định lượng cho 1 phần, theo `baseUnit` |
| `branch_stocks` | `branchId`, `ingredientId`, `quantity`, `avgCost` (VND / `baseUnit`), `lowStockNotified` | Bản tính sẵn để đọc nhanh; duy nhất theo (`branchId`, `ingredientId`) |
| `stock_movements` | `restaurantId`, `branchId`, `ingredientId`, `type`, `quantity` (±), `unitCost`, `refType`, `refId`, `reason`, `createdBy`, `createdAt` (UTC) | **Sổ kho, nguồn sự thật.** `type` ∈ `OPENING`, `IMPORT`, `CONSUME`, `RETURN`, `WASTE`, `ADJUST`, `TRANSFER_OUT`, `TRANSFER_IN`. `RETURN` (+) là phần cộng trả khi món đã duyệt bị giảm hoặc huỷ trước khi nấu |
| `stock_receipts` | `branchId`, `supplierId`, `status`, `lines[{ingredientId, quantity, unitPrice, expiryDate}]`, `confirmedAt` | Phiếu nhập |
| `stock_counts` | `branchId`, `status`, `startedAt`, `lines[{ingredientId, bookQty, quantity, unitPrice}]`, `reason`, `approvedBy` | Phiếu kiểm kê; `quantity` là số thực đếm |
| `stock_transfers` | `branchId` (nơi gửi), `toBranchId`, `status`, `lines[{ingredientId, quantity, receivedQty}]` | Phiếu chuyển kho |

### 4.2 Bất biến

- **INV5-1:** Với mọi (`branchId`, `ingredientId`): `branch_stocks.quantity` = tổng `stock_movements.quantity`.
- **INV5-2:** Với mỗi món trong đơn, tổng các dòng `CONSUME` và `RETURN` có `refId` là món đó luôn bằng −(định lượng × số lượng) khi món đã duyệt, và bằng 0 khi món bị huỷ trước khi nấu. Ghi lại nhiều lần không ghi thêm. Dòng `CONSUME` đầu tiên có `_id` `CONSUME:refId:ingredientId`; các dòng điều chỉnh sau có thêm hậu tố `@n`.
- **INV5-3:** Dòng `stock_movements` không sửa, không xoá; sai thì ghi dòng điều chỉnh.
- **INV5-4:** Số lượng lưu theo `baseUnit`, tối đa 3 chữ số thập phân; tiền là VND số nguyên (làm tròn half-up).

### 4.3 Hợp đồng với WF khác

| Điểm móc | WF | Cách dùng |
|---|---|---|
| Món chuyển `confirmed` → `cooking` | WF4 | Sau khi đổi trạng thái thành công (không viết lại `OrderItemStatus.canMove`), gọi `InventoryService.consumeFor(orderItem)` |
| Báo hết / còn món | WF3 | Gọi cơ chế báo hết món sẵn có, phát `menuItem:soldOut`; ghi nguồn `INVENTORY` để chỉ tự mở lại món do kho đóng |
| Thông báo | chung | Dùng `tasknotifs` sẵn có cho cảnh báo tồn thấp |
| Nhật ký | chung | Ghi `audit_logs` của chi nhánh |

### 4.4 Máy trạng thái phiếu

- Phiếu nhập: `DRAFT` → `CONFIRMED`; `DRAFT` → `CANCELLED`.
- Kiểm kê: `DRAFT` → `CONFIRMED` khi lệch trong ngưỡng; `DRAFT` → `PENDING_APPROVAL` → `CONFIRMED` khi lệch lớn và OWNER duyệt.
- Chuyển kho: `IN_TRANSIT` → `RECEIVED`; `IN_TRANSIT` → `CANCELLED` (hoàn lại bên gửi).

## 5. Yêu cầu

| Method | Đường dẫn | Quyền | Chức năng |
|---|---|---|---|
| GET | `/api/ingredients` | O, M, S, K | Danh sách nguyên liệu |
| POST / PUT / DELETE | `/api/ingredients/**` | O | Quản lý nguyên liệu (xoá mềm) |
| GET / POST / PUT / DELETE | `/api/suppliers/**` | O (GET: O, M) | Nhà cung cấp |
| GET / PUT | `/api/default-menu-items/{id}/recipe` | GET: O, M, K · PUT: O | Định lượng món |
| GET | `/api/branches/{branchId}/stocks?lowOnly=` | O, M, S, K | Tồn chi nhánh, số phần còn nấu được |
| POST | `/api/branches/{branchId}/stocks/opening` | O, M | Tồn đầu kỳ (một lần cho mỗi nguyên liệu) |
| GET | `/api/branches/{branchId}/stocks/{ingredientId}/movements?from=&to=` | O, M | Thẻ kho |
| GET / POST | `/api/branches/{branchId}/stock-receipts` | O, M | Danh sách / tạo phiếu nhập nháp |
| PUT | `/api/branches/{branchId}/stock-receipts/{id}` | O, M | Sửa phiếu nháp |
| POST | `/api/branches/{branchId}/stock-receipts/{id}/confirm`, `/cancel` | O, M | Xác nhận / huỷ phiếu nhập |
| POST | `/api/branches/{branchId}/stock-wastes` | O, M, K | Ghi hủy hàng |
| POST | `/api/branches/{branchId}/stock-counts` | O, M | Bắt đầu kiểm kê |
| PUT | `/api/branches/{branchId}/stock-counts/{id}` | O, M | Nhập số đếm |
| POST | `/api/branches/{branchId}/stock-counts/{id}/submit` | O, M | Gửi kiểm kê |
| POST | `/api/branches/{branchId}/stock-counts/{id}/approve` | O | Duyệt kiểm kê lệch lớn |
| POST | `/api/branches/{branchId}/stock-transfers` | O, M | Tạo phiếu chuyển kho |
| POST | `/api/stock-transfers/{id}/receive`, `/cancel` | O, M | Nhận / huỷ phiếu chuyển |
| GET | `/api/branches/{branchId}/inventory/report?from=&to=`, `/api/inventory/report?from=&to=` | O, M (chuỗi: O) | Nhập, xuất, tồn, hao hụt |
| GET | `/api/inventory/menu-costs?branchId=` | O, M | Giá vốn và lãi gộp từng món |
| GET | `/api/inventory/locations` | O, M | Mã và tên điểm nhận cùng nhà hàng, cờ accessible xác định nơi được thao tác |
| GET | `/api/branches/{branchId}/stock-counts`, `/api/branches/{branchId}/stock-transfers` | O, M | Phiếu kiểm kê, chuyển đi và đến |

Quy ước triển khai theo [ADR-006](../../rfcs/ADR-006-inventory.md)

- Màn hình admin `/inventory` dành cho OWNER, MANAGER, STAFF, KDS. Ẩn giá vốn với STAFF và KDS. Quyền từng thao tác theo bảng trên. Dùng lại tasknotifs và sự kiện WF3 hiện có.
- Các phiếu gửi `lines[{ingredientId, quantity}]`. Tồn đầu kỳ thêm unitPrice theo đơn vị gốc. Phiếu nhập thêm supplierId, unitPrice theo đơn vị mua và expiryDate tùy chọn. Dùng ngày ISO. Không lặp nguyên liệu trong phiếu. Excel tồn đầu kỳ dùng ba cột tên, số lượng, đơn giá với hàng tiêu đề.
- Kiểm kê ghi bookQty và giá vốn tại thời điểm mở phiếu. quantity của dòng kiểm kê là số thực đếm. Khi duyệt, cộng đúng chênh lệch vào tồn hiện tại. Trả 409 STOCK_COUNT_NEEDS_APPROVAL sau khi lưu trạng thái chờ duyệt.
- Phiếu chuyển lưu branchId là nơi gửi, toBranchId là nơi nhận, quantity là lượng gửi. Nhận hàng gửi quantity thực nhận, lưu receivedQty. Khi nhận thiếu, hoàn phần thiếu bằng ADJUST rồi ghi WASTE tại nơi gửi. Hủy phiếu đang chuyển hoàn đủ bằng TRANSFER_IN ở nơi gửi.
- Tồn trả rows và portions theo mã món. Báo cáo tính từ đầu ngày from đến hết ngày to theo giờ Việt Nam, lượng xuất mang dấu âm. Định lượng rỗng gỡ công thức. Báo hết món có source MANUAL hoặc INVENTORY.
- Lỗi dữ liệu kho bổ sung gồm STOCK_NOT_FOUND (404), INGREDIENT_DUPLICATE và COUNT_CLOSED (400). Phần kho trả 400 cho mọi vi phạm luật, 404 khi không tìm thấy, 409 chỉ cho STOCK_COUNT_NEEDS_APPROVAL.
- WF4 giữ ba trường nội bộ trên OrderItem khi trừ kho chưa hoàn tất, gồm stockPendingBranch, stockPendingBy và stockPlan (định lượng theo mã nguyên liệu). Các trường này không trả qua JSON. Lịch thử lại và điều kiện xử lý theo ADR-006.

### 5.1 Thiết lập

- **BR5-1 [U]:** THE mọi dữ liệu kho SHALL thuộc đúng nhà hàng và chi nhánh của người dùng; truy cập sai tenant trả 404 như các WF khác.
- **BR5-2 [X]:** IF tên nguyên liệu trùng trong cùng nhà hàng, hoặc `purchaseFactor` ≤ 0, hoặc `minStock` < 0, THEN THE hệ thống SHALL từ chối với `400`.
- **BR5-3 [X]:** IF định lượng có nguyên liệu không thuộc nhà hàng, trùng nguyên liệu, hoặc `quantity` ≤ 0, THEN THE hệ thống SHALL trả `RECIPE_INVALID`.
- **BR5-4 [X]:** IF xoá nguyên liệu còn tồn khác 0 ở bất kỳ chi nhánh nào hoặc đang nằm trong định lượng món, THEN THE hệ thống SHALL trả `INGREDIENT_IN_USE`.
- **BR5-5 [X]:** IF nhập tồn đầu kỳ cho nguyên liệu đã có dòng sổ kho ở chi nhánh, THEN THE hệ thống SHALL trả `OPENING_ALREADY_SET`.

### 5.2 Nhập hàng

- **BR5-6 [E]:** WHEN phiếu nhập được xác nhận, THE hệ thống SHALL ghi một dòng `IMPORT` cho mỗi dòng phiếu, cộng tồn và cập nhật `avgCost` theo bình quân gia quyền, trong cùng một giao dịch.
- **BR5-7 [X]:** IF sửa, xác nhận lại hoặc huỷ phiếu đã `CONFIRMED`, THEN THE hệ thống SHALL trả `RECEIPT_ALREADY_CONFIRMED`.
- **BR5-8 [X]:** IF dòng phiếu có `quantity` ≤ 0 hoặc `unitPrice` < 0, THEN THE hệ thống SHALL từ chối với `400`.

### 5.3 Bán hàng và hết món

- **BR5-9 [E]:** WHEN nhân viên duyệt món (`pending` → `confirmed`), THE hệ thống SHALL ghi `CONSUME` = định lượng × số lượng món cho từng nguyên liệu và trừ tồn ngay, vì món đã duyệt là món sẽ nấu. Món được duyệt trước bản 0.4.0 mà chưa trừ kho thì trừ khi chuyển sang `cooking`.
- **BR5-10 [U]:** THE hệ thống SHALL trừ kho tối đa một lần cho mỗi món trong đơn (INV5-2), kể cả khi yêu cầu bị gửi lại hoặc bếp gom nhiều món một lần bấm.
- **BR5-11 [O]:** WHERE món chưa có định lượng, THE hệ thống SHALL không trừ kho và đánh dấu món "chưa định lượng" trong báo cáo.
- **BR5-12 [S]:** WHILE tồn âm (do nhập liệu sai hoặc món cũ trừ kho muộn), THE hệ thống SHALL hiện cảnh báo và không chặn bếp; khách và nhân viên vẫn bị giới hạn theo BR5-27, BR5-28.
- **BR5-13 [E]:** WHEN số phần còn nấu được của món tại chi nhánh (min của tồn ÷ định lượng) về 0, THE hệ thống SHALL báo hết món qua cơ chế WF3 với nguồn `INVENTORY`.
- **BR5-14 [E]:** WHEN tồn tăng làm số phần còn nấu được > 0, THE hệ thống SHALL tự mở lại món chỉ khi món đang hết do nguồn `INVENTORY`; món hết do người bấm tay giữ nguyên.
- **BR5-15 [U]:** THE thay đổi định lượng SHALL chỉ áp dụng cho các lần trừ kho sau thời điểm lưu.

### 5.4 Kiểm soát

- **BR5-16 [E]:** WHEN tồn xuống dưới `minStock`, THE hệ thống SHALL gửi một thông báo cho Manager của chi nhánh và Owner; không gửi lại cho tới khi tồn lên lại trên ngưỡng.
- **BR5-17 [X]:** IF ghi hủy hàng không có lý do hoặc `quantity` ≤ 0, THEN THE hệ thống SHALL từ chối với `400`; hợp lệ thì ghi `WASTE`.
- **BR5-18 [U]:** THE báo cáo hao hụt SHALL tính cả món bị huỷ sau khi đã `cooking` (nguyên liệu đã trừ ở BR5-9, tồn không đổi thêm).
- **BR5-19 [E]:** WHEN gửi kiểm kê, THE hệ thống SHALL cộng `ADJUST` = số đếm − tồn sổ tại `startedAt` vào tồn hiện tại để giữ các phát sinh sau thời điểm mở phiếu. Trên giao diện và Excel, ô trống dùng số sổ lúc mở phiếu, còn 0 là số đếm thực tế. Nếu sổ âm, người dùng phải nhập số đếm không âm.
- **BR5-20 [X]:** IF tổng giá trị chênh lệch kiểm kê vượt 5% giá trị tồn sổ, THEN THE hệ thống SHALL chuyển phiếu sang `PENDING_APPROVAL`, trả `STOCK_COUNT_NEEDS_APPROVAL`, và chỉ ghi `ADJUST` khi OWNER duyệt.
- **BR5-21 [E]:** WHEN chọn nguyên liệu chuyển, THE hệ thống SHALL hiển thị số dư chi nhánh gửi theo đơn vị gốc. Khi gửi, kiểm tra lại từng dòng, từ chối toàn bộ phiếu với `INVALID_FIELDS` nếu lượng gửi không dương hoặc vượt tồn hiện tại. Phiếu hợp lệ ghi `TRANSFER_OUT` ở chi nhánh gửi. Khi nhận, ghi `TRANSFER_IN` theo số thực nhận và ghi phần thiếu là `WASTE` ở chi nhánh gửi.
- **BR5-22 [X]:** IF nhận hoặc huỷ phiếu chuyển không ở `IN_TRANSIT`, hoặc hai chi nhánh khác nhà hàng, THEN THE hệ thống SHALL trả `TRANSFER_NOT_IN_TRANSIT` / 404.
- **BR5-23 [E]:** WHEN có thao tác ghi kho thành công, THE hệ thống SHALL ghi `audit_logs` của chi nhánh với người làm và giá trị trước/sau.
- **BR5-27 [X]:** IF khách thêm giỏ hoặc đặt món, hoặc nhân viên tăng số lượng món chờ duyệt, vượt số phần còn đặt được, THEN THE hệ thống SHALL trả `400 MENU_ITEM_INSUFFICIENT_STOCK` với tên món và số phần còn lại. Số phần còn đặt được của món = min theo nguyên liệu của ⌊(tồn − nguyên liệu của các món `pending` chưa thanh toán ở chi nhánh) ÷ định lượng⌋. Khi đặt nhiều món dùng chung nguyên liệu, kiểm tra tổng theo nguyên liệu. Các lần đặt của cùng chi nhánh chạy lần lượt để không cùng lấy một phần. Số này về 0 thì menu khách hiện món "Hết món". Món chưa có định lượng không bị giới hạn (BR5-11).
- **BR5-28 [X]:** IF nhân viên duyệt đơn hoặc tăng số lượng món đã duyệt mà tồn không đủ cho phần đó, THEN THE hệ thống SHALL trả `400 MENU_ITEM_INSUFFICIENT_STOCK`, không đổi trạng thái món và không trừ kho; nhân viên giảm hoặc huỷ món rồi duyệt lại.
- **BR5-29 [E]:** WHEN món đã duyệt mà chưa nấu bị giảm số lượng hoặc huỷ (bởi khách hoặc nhân viên), THE hệ thống SHALL ghi `RETURN` cộng trả đúng phần nguyên liệu đã trừ cho phần bị bỏ. Báo cáo gộp `RETURN` vào cột xuất (`CONSUME`); món huỷ thì cả `CONSUME` và `RETURN` gộp vào hao hụt nên hao hụt bằng 0.

### 5.5 Báo cáo

- **BR5-24 [U]:** THE báo cáo kho SHALL cho tồn đầu kỳ, nhập, xuất (`CONSUME`), hao hụt (`WASTE`), điều chỉnh và tồn cuối kỳ theo khoảng ngày và múi giờ nhà hàng.
- **BR5-25 [U]:** THE giá vốn món SHALL bằng Σ (định lượng × `avgCost`) làm tròn VND; lãi gộp = giá hiệu lực của món (BR3-1) − giá vốn.
- **BR5-26 [X]:** IF khoảng ngày sai định dạng hoặc ngày bắt đầu sau ngày kết thúc, THEN THE hệ thống SHALL trả 400.

### 5.6 Mã lỗi mới

> Bản 0.1.0 đề xuất 409 cho các lỗi xung đột trạng thái; code đang trả 400. Bảng dưới ghi theo code. Muốn đổi thành 409 cho khớp quy ước ở system-arch mục 6.2 thì làm task T509.

| Mã | HTTP | Khi nào |
|---|---|---|
| `STOCK_NOT_FOUND` | 404 | Nguyên liệu, nhà cung cấp, món hoặc phiếu không có hoặc khác nhà hàng |
| `INGREDIENT_DUPLICATE` | 400 | BR5-2, trùng tên |
| `COUNT_CLOSED` | 400 | Nhập số đếm, gửi hoặc duyệt phiếu kiểm kê không còn ở trạng thái cho phép |
| `INGREDIENT_IN_USE` | 400 | BR5-4 |
| `RECIPE_INVALID` | 400 | BR5-3 |
| `OPENING_ALREADY_SET` | 400 | BR5-5 |
| `RECEIPT_ALREADY_CONFIRMED` | 400 | BR5-7 |
| `STOCK_COUNT_NEEDS_APPROVAL` | 409 | BR5-20; phiếu đã được lưu ở `PENDING_APPROVAL` |
| `TRANSFER_NOT_IN_TRANSIT` | 400 | BR5-22 |

## 6. Yêu cầu phi chức năng

- Trừ kho khi duyệt không làm chậm thao tác duyệt đơn quá 200 ms (p95).
- Ghi sổ lỗi khi duyệt, huỷ hoặc nấu (ví dụ mất kết nối DB) SHALL NOT làm hỏng việc đổi trạng thái món; ghi vào hàng đợi thử lại, giống cách `retryHandoffs` của thanh toán.
- Báo cáo kho 30 ngày của một chi nhánh trả về trong ≤ 2 giây.

## 7. Tiêu chí nghiệm thu (Given–When–Then)

- **AC5-1** (BR5-6): **Given** thịt bò tồn 1 kg giá vốn 200.000đ/kg, **When** xác nhận phiếu nhập 1 kg giá 260.000đ/kg, **Then** tồn 2 kg, giá vốn 230.000đ/kg.
- **AC5-2** (BR5-9, BR5-10): **Given** Phở bò định lượng 80 g thịt bò, bàn gọi 2 phần, **When** nhân viên duyệt đơn rồi bếp bấm "Bắt đầu nấu", **Then** tồn thịt bò giảm đúng 160 g ngay lúc duyệt và không giảm thêm khi nấu.
- **AC5-3** (BR5-13, BR5-14): **Given** thịt bò còn 100 g, **When** bếp nấu 1 phần Phở bò (80 g), **Then** Phở bò hiện "Hết món" trên màn khách không cần F5; **When** nhập thêm 1 kg, **Then** món tự mở lại.
- **AC5-4** (BR5-14): **Given** Manager tự bấm hết món Phở bò, **When** nhập thêm thịt bò, **Then** món vẫn hết.
- **AC5-5** (BR5-16): **Given** `minStock` 500 g, **When** tồn rơi từ 600 g xuống 400 g rồi 300 g, **Then** Manager nhận đúng 1 thông báo.
- **AC5-6** (BR5-20): **Given** tồn sổ trị giá 10.000.000đ, **When** gửi kiểm kê lệch 800.000đ, **Then** nhận `STOCK_COUNT_NEEDS_APPROVAL`, tồn chưa đổi cho tới khi OWNER duyệt.
- **AC5-7** (BR5-25): **Given** món giá 65.000đ, giá vốn nguyên liệu 24.000đ, **When** xem báo cáo giá vốn, **Then** lãi gộp 41.000đ.
- **AC5-8** (BR5-1): **Given** hai OWNER của hai nhà hàng, **When** OWNER A đọc tồn chi nhánh của B, **Then** nhận 404.
- **AC5-10** (BR5-27): **Given** thịt bò đủ nấu 20 phần Phở bò, bàn 1 đã đặt 15 phần chưa duyệt, **When** bàn 2 đặt 6 phần, **Then** nhận `MENU_ITEM_INSUFFICIENT_STOCK` "còn 5 phần"; đặt 5 phần thì được, sau đó menu hiện Phở bò "Hết món".
- **AC5-11** (BR5-28, BR5-29): **Given** thịt bò còn 160 g, Phở bò 80 g/phần, **When** duyệt đơn 2 phần, **Then** tồn về 0; **When** khách huỷ 1 phần trước khi nấu, **Then** tồn lên 80 g; **When** tồn bị ghi hao hụt về 0 rồi duyệt đơn 1 phần khác, **Then** bị từ chối và món vẫn `pending`.

## 8. Truy vết

Test backend ở `src/test/java/com/dineaura/inventory/InventoryIntegrationTest.java` (bảng dưới chỉ ghi tên test) và `order/CookingServiceTest`. Test giao diện và quyền thao tác ở `admin-fe/tests/inventory.test.mjs`, `inventoryViews.test.mjs`. Xem [kịch bản nghiệm thu](../../../docs/WF6-kho.md).

| Yêu cầu | Test |
|---|---|
| INV5-1 | `openingImportAndCookingReconcile`, `rollbackRemovesBothBalanceAndLedger` |
| INV5-2, BR5-10 | `openingImportAndCookingReconcile` (trừ kho hai lần cho cùng một món) |
| BR5-1 | `hidesOtherRestaurants` |
| BR5-2 → BR5-5 | `setupRulesReturnTheDocumentedErrorCodes`, `rejectsInvalidOrDuplicateData` |
| BR5-6 | `openingImportAndCookingReconcile` |
| BR5-7, BR5-8 | `receiptIsFrozenOnceConfirmedAndRejectsBadLines` |
| BR5-9, BR5-13, BR5-14 | `ownerCanRecordOpeningAndReadStockThroughHttp` (gồm AC5-4); thử lại khi lỗi: `CookingServiceTest#kitchenStatusSurvivesStockFailureAndRetryUsesOriginalRecipe` |
| BR5-11, BR5-12, BR5-15 | `cookingAllowsNegativeStockSkipsDishesWithoutRecipeAndUsesTheNewRecipeOnlyLater` (nhãn "chưa định lượng" và cảnh báo trên màn hình ✋) |
| BR5-16, BR5-17, BR5-23 | `lowStockAlertsOncePerDropAndEveryWriteIsAudited` (AC5-5) |
| BR5-18 | **CHƯA CÓ TEST** (T513) |
| BR5-27 | `InventoryIntegrationTest#guestsCannotOrderMorePortionsThanStockLeftAfterPendingOrders` (AC5-10) |
| BR5-28, BR5-29, INV5-2 | `InventoryIntegrationTest#confirmDeductsStockOnceRejectsShortageAndCancelReturnsIt` (AC5-11), `order/CookingServiceTest` |
| BR5-19, BR5-20 | `countWithinFivePercentIsConfirmedWithoutApproval`, `countingPreservesConcurrentSalesAndNeedsApproval` (AC5-6) |
| BR5-21, BR5-22 | `transferChecksCurrentBalanceAndAllowsExactlyWhatRemains`, `transferDoesNotDeductShortageTwice`, `cancelledTransferReturnsEverythingAndForeignTargetIsNotFound` |
| BR5-24 → BR5-26 | `ownerCanRecordOpeningAndReadStockThroughHttp` (tồn cuối, giá vốn, lãi gộp, khoảng ngày đảo); múi giờ chờ T511 |

### Kiểm thử nhập Excel trên admin-fe

Bảng xem trước cho phép sửa ô, thêm và bỏ dòng trước khi lưu. Kiểm tra lại tất cả các dòng sau khi chỉnh sửa. Khi lưu danh mục bị gián đoạn, bỏ khỏi bảng các dòng đã được API xác nhận thành công. Điều chỉnh số lượng sau khi ghi sổ dùng phiếu kiểm kê hiện hữu theo BR5-19 và BR5-20. Test sửa ô, nhập lại sau lỗi và quyền tạo phiếu ở `inventoryExcel.test.mjs` và `inventoryViews.test.mjs`.

`inventoryExcel.test.mjs` kiểm tra 10 mẫu tải xuống, nhóm định lượng theo món trong menu gốc, thử lại các món chưa lưu, trùng tên, số lượng, đơn giá, hạn dùng, đối chiếu kiểm kê và nhận chuyển kho. `inventoryViews.test.mjs` kiểm tra quyền hiển thị và xem trước danh mục. Dùng lại các API ở mục 5. Xem [hướng dẫn nhập](../../../docs/WF6-kho.md).

## 9. Xác nhận

| Vai trò | Người | Đồng ý (ký / ngày) |
|---|---|---|
| Phụ trách WF5 | Linh | |
| Phụ trách WF3 (hết món, giá hiệu lực) | Tùng | |
| Phụ trách WF4 (điểm móc trạng thái món) | Trường Anh | |
| Trưởng nhóm | Trường Anh | |
