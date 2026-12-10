# WF2-11 · Sơ Đồ Trạng Thái Bàn Thời Gian Thực (Real-time Table Status Diagram)

Sprint 3 · Nhánh `feature/wf2-restaurant-table` · Admin Frontend `admin-fe/` (`http://localhost:3001`) · Backend `http://localhost:3800`

---

## 1. Tổng quan WF2-11

WF2-11 triển khai màn hình **Sơ Đồ Trạng Thái Bàn** cho phép **Owner**, **Manager**, **Staff** và **KDS** theo dõi trực quan trạng thái toàn bộ phòng/bàn của chi nhánh theo thời gian thực thông qua API WF2-10 (`Snapshot REST API` + `WebSocket/STOMP`), xem thông tin phiên khách `GuestSession`, lọc/tìm kiếm tức thời và mở mã QR gọi món (WF2-09) mà không cần tải lại trang.

---

## 2. Routing

- **Sidebar:** Mục **Bàn & Đơn Hàng** (`admin-fe/src/navigation.ts`, `Sidebar.tsx`, `AdminLayout.tsx`).
- **Owner:** `/:slug/dashboard/tables` (truy cập `/dashboard/tables` hoặc `/rooms-tables` tự chuẩn hóa sang `/:slug/dashboard/tables`).
- **Manager / Staff / KDS:** `/dashboard/tables` (`/rooms-tables` chuyển hướng sang `/dashboard/tables`).
- **Breadcrumb:** `Dashboard > Bàn & Đơn Hàng`.
- Tái sử dụng hoàn toàn `AdminLayout` (ID 8), giữ nguyên Sidebar, Header và Auth Flow hiện tại.

---

## 3. Branch Context

- **Owner / Manager:** Tải danh sách chi nhánh được phép từ `GET /api/branches/` và chọn qua **Branch Selector** (tự chọn chi nhánh đang hoạt động đầu tiên hoặc chi nhánh duy nhất được phân công).
- **Staff / KDS:** Dùng trực tiếp `profile.branchId` xác minh từ `GET /api/users/me` (vì `GET /api/branches/` chỉ mở cho Owner/Manager) để gọi Snapshot API và subscribe topic chi nhánh của mình.
- **Đổi chi nhánh:** Xóa ngay lựa chọn bàn cũ (`selectedTableId`), đặt lại bộ lọc phòng/trạng thái, hủy subscription STOMP cũ (`UNSUBSCRIBE`), gọi Snapshot API chi nhánh mới và subscribe chi nhánh mới.
- **Không có chi nhánh:** Hiển thị Empty State **Chưa có chi nhánh.** (Owner có nút chuyển nhanh tới Quản Lý Chi Nhánh).

---

## 4. Room Navigation

- Lấy danh sách phòng từ `GET /api/rooms/{branchId}` (Owner/Manager, bao gồm cả phòng trống) kết hợp các phòng trong Snapshot (`buildRoomTabs` trong `admin-fe/src/tableStatus.ts`). Request metadata phòng có controller riêng với Snapshot: chỉ chạy cho Owner/Manager, không gửi thêm khi request phòng của chi nhánh đó đang chạy, bị hủy khi đổi chi nhánh, và bỏ qua response cũ.
- Hiển thị tab **Tất cả** cùng từng phòng (kèm bộ đếm `đang có khách / tổng số bàn`).
- Thanh tab cuộn ngang mượt trên màn hình hẹp mà không gây tràn trang.

---

## 5. Table Grid

- Bố cục desktop chia 2 cột: **Trái (~60%)** hiển thị Room Tabs, Status Summary Cards và lưới `TableStatusCard` (`React.memo`); **Phải (~40%)** hiển thị `TableStatusDetailPanel` cố định (`position: sticky`).
- Mỗi card hiển thị: tên bàn, khu vực (khi đang xem `Tất cả`), sức chứa, nhãn trạng thái có màu + chữ rõ ràng, chip `Phiên khách đang mở` (khi `OCCUPIED`) và nút **Xem QR**.
- Card đang chọn có viền cam đất (`#C14618`) và đổ bóng nhẹ.

---

## 6. Table Status Mapping

Bám sát 100% enum `TableStatus` của Backend WF2-10 (`docs/REALTIME_TABLE_STATUS_API.md`), không tự thêm trạng thái chưa được xác nhận như `RESERVED`:

| Trạng thái WF2-10 | Nhãn giao diện | Màu hiển thị | Ý nghĩa |
| --- | --- | --- | --- |
| `AVAILABLE` | **Trống** | Xanh lá nhạt (`#F2FAF4` / `#1A5C39`) | Bàn hoạt động, không có phiên mở, sẵn sàng phục vụ |
| `OCCUPIED` | **Có khách** | Đỏ nhạt (`#FEF3F2` / `#9E211C`) | Bàn hoạt động và có `GuestSession` đang mở (`endedAt == null`) |
| `UNAVAILABLE` | **Không khả dụng** | Cam/vàng nhạt (`#FEF8EE` / `#825012`) | `isAvailable = false` nhưng chưa có phiên mở — tách biệt rõ với `Có khách` |
| `DISABLED` | **Vô hiệu hóa** | Xám trung tính (`#F5F2EF` / `#544943`) | Bàn, phòng hoặc chi nhánh đang tắt / ẩn |

Thống kê 5 thẻ phía trên luôn phản ánh tổng toàn chi nhánh (`summary`), tách biệt rõ với dòng đếm bộ lọc (`Đang hiển thị X / Y bàn`).

---

## 7. Snapshot API

- Client `tableStatusService` (`admin-fe/src/tableStatus.ts`):
  - `GET /api/branches/{branchId}/table-status` — tải toàn bộ bàn, `summary`, `branchRevision` và `version` từng bàn.
  - `GET /api/branches/{branchId}/table-status/{tableId}` — truy vấn trạng thái 1 bàn cụ thể.
- Snapshot dùng helper envelope Fetch dùng chung trong `auth.ts`; URL, quyền, envelope và DTO vẫn thuộc adapter WF2-10.
- Nút **Làm mới** gọi Snapshot và (với Owner/Manager) metadata phòng mà **không** tạo kết nối WebSocket mới hay nhân đôi subscription. Reconnect cũng tải lại cả hai phần; event gap chỉ yêu cầu đối chiếu Snapshot.

---

## 8. Realtime Connection

- Cài đặt tại `admin-fe/src/tableStatusRealtime.ts` (`TableStatusRealtimeClient`): giao thức **STOMP 1.2** qua native `WebSocket` tới `ws://<API_HOST>/ws/table-status` (HTTPS tự chuyển `wss://`).
- Duy trì duy nhất **1 kết nối** cho mỗi phiên đăng nhập (`token`), gửi heartbeat mỗi 10 giây, đóng sạch kết nối và xóa toàn bộ timer khi rời trang, đăng xuất hoặc hết phiên.
- Hiển thị chỉ báo nhỏ gọn ở góc phải header: **Đang kết nối**, **Đang hoạt động**, **Đang đồng bộ**, **Đang kết nối lại**, **Mất kết nối**.

---

## 9. Subscribe Destination

- Destination duy nhất theo hợp đồng WF2-10: `/topic/branches/{branchId}/table-status`.
- Chuyển chi nhánh gửi `UNSUBSCRIBE` cho subscription cũ rồi mới `SUBSCRIBE` chi nhánh mới; mọi event mang `branchId` khác chi nhánh đang mở đều bị loại bỏ ngay ở cả client lẫn state reducer.

---

## 10. Event Contract

Nhận trực tiếp payload `TableStatusEvent` từ WF2-10:
- `eventId`, `eventType` (`TABLE_CREATED`, `TABLE_OCCUPIED`, `TABLE_AVAILABLE`, `TABLE_DISABLED`, `TABLE_ENABLED`, `TABLE_STATUS_CHANGED`)
- `restaurantId`, `branchId`, `roomId`, `roomName`, `roomActive`, `branchActive`
- `tableId`, `tableName`, `capacity`, `tableStatus`, `previousStatus`, `isActive`, `isAvailable`
- `guestSessionId`, `guestSessionOpen`, `priority`, `version`, `branchRevision`, `trigger`, `occurredAt`.

---

## 11. Event Deduplication

- Lưu tối đa 500 `eventId` gần nhất (`seenEventIds`) trong `TableStatusState`.
- Mọi event có `eventId` đã xử lý bị bỏ qua hoàn toàn trong `applyTableStatusEvent(...)`.

---

## 12. Event Ordering

- Nếu `event.version <= existingTable.version`: bỏ qua event đến muộn, không ghi đè trạng thái mới hơn.
- Nếu `event.branchRevision > state.branchRevision + 1`: phát hiện khả năng mất gói kể cả khi revision hiện tại là `0` → tự động gọi Snapshot API ở chế độ nền để đối chiếu. Event đến trong lúc Snapshot đang chạy được buffer và replay theo revision; nếu replay vẫn cho thấy gap, client yêu cầu thêm một Snapshot trước khi chốt state.
- Cập nhật bất biến chỉ trên phần tử bàn bị thay đổi để giữ nguyên tham chiếu các bàn khác cho `React.memo`.

---

## 13. Reconnect

- Khi mất kết nối WebSocket, tự động thử kết nối lại theo exponential backoff (`1s → 2s → 4s → 8s → max 15s`) và hiển thị banner nhẹ *Đang mất kết nối realtime. Đang đồng bộ lại dữ liệu...*.
- Ngay khi `CONNECTED` lại sau reconnect: resubscribe đúng chi nhánh hiện tại, tải Snapshot và metadata phòng, đệm event đến trong lúc tải Snapshot rồi replay theo revision/version. Khi đổi chi nhánh, request cũ bị hủy và mọi kết quả đến muộn bị bỏ qua.

---

## 14. GuestSession Panel (`TableStatusDetailPanel.tsx`)

- Chưa chọn bàn: hiển thị **Chọn bàn để xem thông tin** / *Chọn bàn trên sơ đồ bên trái để xem chi tiết.*
- Khi chọn bàn: hiển thị chi tiết bàn, phiên bản đồng bộ `v{version}` và mục **Phiên khách (GuestSession)** (trạng thái `Đang mở`, `guestSessionId`, thời gian bắt đầu, thời lượng đã ngồi, `priority`).
- Không hiển thị `guestToken` hay dữ liệu nhạy cảm. Khi có realtime event đóng/mở phiên, panel tự đồng bộ tức thời.
- **Quy tắc thao tác thủ công:** Không cho phép đánh dấu trống khi `guestSessionOpen === true` (không tự đóng phiên hoặc giả lập thanh toán). Chỉ cho phép xác nhận **Đánh dấu trống** (`PUT /api/tables/change-availability`) với bàn đang ở trạng thái `UNAVAILABLE` (không có phiên mở).

---

## 15. QR Integration (WF2-09)

- Tái sử dụng trực tiếp `customerQrBase`, `tableQrEntries` (`admin-fe/src/tableQr.ts`) và `TableQrDialog` (`admin-fe/src/components/TableQrDialog.tsx`).
- Nút **Xem QR** trên card và **Xem QR gọi món** + **Sao chép link QR** trong Detail Panel mở đúng mã QR gọi món của bàn (có nút **Sao chép link**, **Tải PNG**, **In QR**). Không tạo QR thanh toán và không lộ `guestToken`.

---

## 16. WF4 Boundary

- WF2-11 không tạo đơn, không thêm/sửa món và không hiển thị dữ liệu Order giả.
- Tab **Thực đơn (WF3)** trên toolbar được đánh dấu vô hiệu hóa rõ ràng cho đến khi module WF3 sẵn sàng.
- Khu vực **Đơn hàng & Thanh toán (WF4 / WF5)** trong Detail Panel chỉ thông báo phạm vi chờ tích hợp API WF4.

---

## 17. WF5 Boundary

- Không triển khai thanh toán, in hóa đơn, đóng Payment hay Casso Webhook trong WF2-11.
- Khi WF5 + WF2-23 đóng phiên sau thanh toán thành công, WF2-10 phát `TABLE_AVAILABLE` và sơ đồ WF2-11 tự động cập nhật bàn về **Trống**.

---

## 18. Authorization

- `OWNER`, `MANAGER`, `STAFF`, `KDS` được truy cập sơ đồ theo đúng quyền Backend (`TableStatusController`).
- `ADMIN` hoặc role không hợp lệ bị chặn với màn hình **Không có quyền truy cập**.
- HTTP `401` hoặc STOMP `ERROR` (`UNAUTHORIZED`/`TOKEN_EXPIRED`) ngắt kết nối realtime ngay lập tức và chuyển về màn hình đăng nhập hiện có, sau khi đăng nhập lại quay về đúng trang sơ đồ bàn.
- HTTP `403`/`404` hoặc STOMP access error dừng reconnect vô hạn và hiển thị thông báo quyền phù hợp.

---

## 19. Tenant Isolation

- Owner bắt buộc khớp `:slug` với hồ sơ nhà hàng đã xác minh (`GET /api/restaurants/owned`); sai slug trả 404 mà không gọi API chi nhánh/bàn.
- Mọi request Snapshot và STOMP `CONNECT` dùng `Authorization: Bearer <accessToken>`; Backend xác minh `User`, `Role`, `Restaurant` và `Branch` trước khi trả dữ liệu hoặc cho phép subscribe.

---

## 20. Responsive

- **1440px / 1280px:** Bố cục 2 cột (lưới bàn trái ~60%, Detail Panel cố định phải ~40%).
- **1024px / 768px:** Lưới bàn mở rộng toàn chiều rộng; Detail Panel chuyển sang Drawer trượt bên phải khi chọn bàn.
- **390px:** Toolbar xếp dọc, Branch Selector full-width, Room Tabs cuộn ngang, lưới bàn 2 cột (1 cột dưới 360px), không tràn ngang.

---

## 21. Testing

- **Unit tests (`admin-fe/tests/tableStatus.test.mjs`):** Kiểm tra Snapshot/Single-table client, deduplication theo `eventId`, chặn event cũ theo `version`, chặn event khác chi nhánh, phát hiện gap `branchRevision`, snapshot reconciliation với event buffer, lọc/tìm kiếm tiếng Việt không dấu, QR adapter WF2-09, và toàn bộ lifecycle STOMP 1.2 client (CONNECT, SUBSCRIBE, chuyển chi nhánh UNSUBSCRIBE/SUBSCRIBE, ERROR 401).
- **Browser E2E (`admin-fe/browser-tests/table-status-flow.mjs`):** Kiểm tra luồng thật với Backend WF2-10 + WebSocket/STOMP (cập nhật trạng thái bàn không cần F5, lọc/tìm kiếm, chuyển chi nhánh, cross-tenant slug 404 và responsive tại 1440, 1280, 1024, 768, 390px).

---

## 22. Hướng dẫn chạy

```powershell
cd admin-fe
npm ci
$env:VITE_API_BASE_URL = 'http://localhost:3800'
$env:VITE_CUSTOMER_BASE_URL = 'http://localhost:5173'
npm run dev
```

Build và chạy toàn bộ Unit Test:

```powershell
cd admin-fe
npm run build
npm test
```

Chạy Browser Test với Backend Spring Boot & MongoDB kiểm thử đang chạy:

```powershell
cd admin-fe
$env:DINEAURA_TEST_BACKEND = 'http://localhost:3800'
$env:DINEAURA_TEST_FRONTEND = 'http://localhost:3001'
node browser-tests/table-status-flow.mjs
```
