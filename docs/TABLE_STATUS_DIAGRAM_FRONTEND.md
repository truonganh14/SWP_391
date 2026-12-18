# WF2-11 · Sơ đồ trạng thái bàn realtime

Sprint 3 · Nhánh `feature/wf2-restaurant-table` · Admin Frontend `admin-fe/` (`http://localhost:3001`) · Backend `http://localhost:3800`

---

## 1. Tổng quan WF2-11

WF2-11 triển khai màn hình **Sơ Đồ Trạng Thái Bàn** cho phép **Owner**, **Manager**, **Staff** và **KDS** theo dõi trực quan trạng thái toàn bộ phòng/bàn của chi nhánh theo thời gian thực thông qua API WF2-10 (`Snapshot REST API` + `WebSocket/STOMP`), xem thông tin phiên khách `GuestSession`, lọc/tìm kiếm tức thời và mở mã QR gọi món (WF2-09) mà không cần tải lại trang.

---

## 2. Định tuyến

- **Sidebar:** Mục **Bàn & Đơn Hàng** (`admin-fe/src/app/navigation.ts`, `Sidebar.tsx`, `AdminLayout.tsx`).
- **Owner:** `/:slug/dashboard/tables` (truy cập `/dashboard/tables` hoặc `/rooms-tables` tự chuẩn hóa sang `/:slug/dashboard/tables`).
- **Manager / Staff:** `/dashboard/tables` (`/rooms-tables` chuyển hướng sang `/dashboard/tables`).
- **Breadcrumb:** `Dashboard > Bàn & Đơn Hàng`.
- Tái sử dụng hoàn toàn `AdminLayout` (ID 8), giữ nguyên Sidebar, Header và Auth Flow hiện tại.

---

## 3. Ngữ cảnh chi nhánh

- **Owner / Manager:** Tải danh sách chi nhánh được phép từ `GET /api/branches/` và chọn qua **Branch Selector** (tự chọn chi nhánh đang hoạt động đầu tiên hoặc chi nhánh duy nhất được phân công).
- **Staff / KDS:** Dùng trực tiếp `profile.branchId` xác minh từ `GET /api/users/me` (vì `GET /api/branches/` chỉ mở cho Owner/Manager) để gọi Snapshot API và subscribe topic chi nhánh của mình.
- **Đổi chi nhánh:** Xóa ngay lựa chọn bàn cũ (`selectedTableId`), đặt lại bộ lọc phòng/trạng thái, hủy subscription STOMP cũ (`UNSUBSCRIBE`), gọi Snapshot API chi nhánh mới và subscribe chi nhánh mới.
- **Không có chi nhánh:** Hiển thị trạng thái rỗng **Chưa có chi nhánh.** (Owner có nút chuyển nhanh tới Quản Lý Chi Nhánh).

---

## 4. Chuyển phòng

- Lấy danh sách phòng từ `GET /api/rooms/{branchId}` (Owner/Manager, bao gồm cả phòng trống) kết hợp các phòng trong Snapshot (`buildRoomTabs` trong `admin-fe/src/features/tables/tableStatus.ts`).
- Hiển thị tab **Tất cả** cùng từng phòng (kèm bộ đếm `đang có khách / tổng số bàn`).
- Thanh tab cuộn ngang mượt trên màn hình hẹp mà không gây tràn trang.

---

## 5. Lưới bàn

- Bố cục desktop chia 2 cột: **Trái (~60%)** hiển thị các tab phòng, thẻ tổng hợp trạng thái và lưới `TableStatusCard` (`React.memo`); **Phải (~40%)** hiển thị `TableStatusDetailPanel` cố định (`position: sticky`).
- Mỗi card hiển thị: tên bàn, khu vực (khi đang xem `Tất cả`), sức chứa, nhãn trạng thái có màu + chữ rõ ràng, chip `Phiên khách đang mở` (khi `OCCUPIED`) và nút **Xem QR**.
- Card đang chọn có viền cam đất (`#C14618`) và đổ bóng nhẹ.

---

## 6. Ý nghĩa và màu các trạng thái bàn

Bám sát 100% enum `TableStatus` của Backend WF2-10 (`docs/REALTIME_TABLE_STATUS_API.md`), không tự thêm trạng thái chưa được xác nhận như `RESERVED`:

| Trạng thái WF2-10 | Nhãn giao diện | Màu hiển thị | Ý nghĩa |
| --- | --- | --- | --- |
| `AVAILABLE` | **Trống** | Xanh lá nhạt (`#F2FAF4` / `#1A5C39`) | Bàn hoạt động, không có phiên mở, sẵn sàng phục vụ |
| `OCCUPIED` | **Có khách** | Đỏ nhạt (`#FEF3F2` / `#9E211C`) | Bàn hoạt động và có `GuestSession` đang mở (`endedAt == null`) |
| `UNAVAILABLE` | **Không khả dụng** | Cam/vàng nhạt (`#FEF8EE` / `#825012`) | `isAvailable = false` nhưng chưa có phiên mở — tách biệt rõ với `Có khách` |
| `DISABLED` | **Vô hiệu hóa** | Xám trung tính (`#F5F2EF` / `#544943`) | Bàn, phòng hoặc chi nhánh đang tắt / ẩn |

Thống kê 5 thẻ phía trên luôn phản ánh tổng toàn chi nhánh (`summary`), tách biệt rõ với dòng đếm bộ lọc (`Đang hiển thị X / Y bàn`).

---

## 7. API ảnh chụp trạng thái (snapshot)

- Client `tableStatusService` (`admin-fe/src/features/tables/tableStatus.ts`):
  - `GET /api/branches/{branchId}/table-status` — tải toàn bộ bàn, `summary`, `branchRevision` và `version` từng bàn.
  - `GET /api/branches/{branchId}/table-status/{tableId}` — truy vấn trạng thái 1 bàn cụ thể.
- Nút **Làm mới** gọi lại Snapshot API với spinner `Đang đồng bộ` mà **không** tạo kết nối WebSocket mới hay nhân đôi subscription.

---

## 8. Kết nối realtime

- Cài đặt tại `admin-fe/src/features/tables/tableStatusRealtime.ts` (`TableStatusRealtimeClient`): giao thức **STOMP 1.2** qua native `WebSocket` tới `ws://<API_HOST>/ws/table-status` (HTTPS tự chuyển `wss://`).
- Duy trì duy nhất **1 kết nối** cho mỗi phiên đăng nhập (`token`), gửi heartbeat mỗi 10 giây, đóng sạch kết nối và xóa toàn bộ timer khi rời trang, đăng xuất hoặc hết phiên.
- Hiển thị chỉ báo nhỏ gọn ở góc phải header: **Đang kết nối**, **Đang hoạt động**, **Đang đồng bộ**, **Đang kết nối lại**, **Mất kết nối**.

---

## 9. Kênh đăng ký nhận sự kiện

- Destination duy nhất theo hợp đồng WF2-10: `/topic/branches/{branchId}/table-status`.
- Chuyển chi nhánh gửi `UNSUBSCRIBE` cho subscription cũ rồi mới `SUBSCRIBE` chi nhánh mới; mọi event mang `branchId` khác chi nhánh đang mở đều bị loại bỏ ngay ở cả client lẫn state reducer.

---

## 10. Hợp đồng sự kiện

Nhận trực tiếp payload `TableStatusEvent` từ WF2-10:
- `eventId`, `eventType` (`TABLE_CREATED`, `TABLE_OCCUPIED`, `TABLE_AVAILABLE`, `TABLE_DISABLED`, `TABLE_ENABLED`, `TABLE_STATUS_CHANGED`)
- `restaurantId`, `branchId`, `roomId`, `roomName`, `roomActive`, `branchActive`
- `tableId`, `tableName`, `capacity`, `tableStatus`, `previousStatus`, `isActive`, `isAvailable`
- `guestSessionId`, `guestSessionOpen`, `priority`, `version`, `branchRevision`, `trigger`, `occurredAt`.

---

## 11. Chống trùng sự kiện

- Lưu tối đa 500 `eventId` gần nhất (`seenEventIds`) trong `TableStatusState`.
- Mọi event có `eventId` đã xử lý bị bỏ qua hoàn toàn trong `applyTableStatusEvent(...)`.

---

## 12. Thứ tự sự kiện

- Nếu `event.version <= existingTable.version`: bỏ qua event đến muộn, không ghi đè trạng thái mới hơn.
- Nếu `event.branchRevision > state.branchRevision + 1`: phát hiện khả năng mất gói → tự động gọi Snapshot API ở chế độ nền để đối chiếu.
- Cập nhật bất biến chỉ trên phần tử bàn bị thay đổi để giữ nguyên tham chiếu các bàn khác cho `React.memo`.

---

## 13. Kết nối lại

- Khi mất kết nối WebSocket, tự động thử kết nối lại theo exponential backoff (`1s → 2s → 4s → 8s → max 15s`) và hiển thị banner nhẹ *Đang mất kết nối realtime. Đang đồng bộ lại dữ liệu...*.
- Ngay khi `CONNECTED` lại sau reconnect: resubscribe đúng chi nhánh hiện tại, đệm các event đến trong lúc tải Snapshot, áp dụng Snapshot mới rồi replay các event có `version > snapshotTable.version`.

---

## 14. Khung phiên khách (`TableStatusDetailPanel.tsx`)

- Chưa chọn bàn: hiển thị **Chọn bàn để xem thông tin** / *Chọn bàn trên sơ đồ bên trái để xem chi tiết.*
- Khi chọn bàn: hiển thị chi tiết bàn, phiên bản đồng bộ `v{version}` và mục **Phiên khách (GuestSession)** (trạng thái `Đang mở`, `guestSessionId`, thời gian bắt đầu, thời lượng đã ngồi, `priority`).
- Không hiển thị `guestToken` hay dữ liệu nhạy cảm. Khi có realtime event đóng/mở phiên, panel tự đồng bộ tức thời.
- **Quy tắc thao tác thủ công (BR2-22):** OWNER, MANAGER, STAFF được **Giải phóng bàn** (`PUT /api/tables/change-availability`) khi phiên khách đang mở nhưng không còn món nào chưa huỷ, hoặc **Đánh dấu trống** khi bàn `UNAVAILABLE` không có phiên. Bàn còn món thì không có nút và backend trả `409 NOT_PAYMENT_YET`.
- **Chuyển bàn (BR2-23):** nút hiện khi bàn có phiên mở và chưa thanh toán. Hộp thoại chỉ liệt kê bàn đang hoạt động, không có món; bàn có khách vừa quét QR thì cảnh báo phiên đó sẽ đóng. Gọi `PUT /api/tables/transfer-session`.

---

## 15. Kết nối với QR (WF2-09)

- Tái sử dụng trực tiếp `customerQrBase`, `tableQrEntries` (`admin-fe/src/features/tables/qr/tableQr.ts`) và `TableQrDialog` (`admin-fe/src/features/tables/qr/TableQrDialog.tsx`).
- Nút **Xem QR** trên card và **Xem QR gọi món** + **Sao chép link QR** trong Detail Panel mở đúng mã QR gọi món của bàn (có nút **Sao chép link**, **Tải PNG**, **In QR**). Không tạo QR thanh toán và không lộ `guestToken`.

---

## 16. Ranh giới với WF4

- WF2-11 không tạo đơn, không thêm/sửa món và không hiển thị dữ liệu Order giả.
- Toolbar không có tab thực đơn: xem món ở **Thực Đơn Gốc** và thực đơn chi nhánh (WF3).
- Khu vực **Đơn hàng & Thanh toán (WF4 / WF5)** trong Detail Panel chỉ thông báo phạm vi chờ tích hợp API WF4.

---

## 17. Ranh giới với phần thanh toán (WF5 cũ)

- Không triển khai thanh toán, in hóa đơn, đóng Payment hay Casso Webhook trong WF2-11.
- Khi WF5 + WF2-23 đóng phiên sau thanh toán thành công, WF2-10 phát `TABLE_AVAILABLE` và sơ đồ WF2-11 tự động cập nhật bàn về **Trống**.

---

## 18. Phân quyền

- `OWNER`, `MANAGER`, `STAFF`, `KDS` được truy cập sơ đồ theo đúng quyền Backend (`TableStatusController`).
- `ADMIN` hoặc role không hợp lệ bị chặn với màn hình **Không có quyền truy cập**.
- HTTP `401` hoặc STOMP `ERROR` (`UNAUTHORIZED`/`TOKEN_EXPIRED`) ngắt kết nối realtime ngay lập tức và chuyển về màn hình đăng nhập hiện có, sau khi đăng nhập lại quay về đúng trang sơ đồ bàn.
- HTTP `403`/`404` hoặc STOMP access error dừng reconnect vô hạn và hiển thị thông báo quyền phù hợp.

---

## 19. Cách ly dữ liệu nhà hàng (tenant isolation)

- Owner bắt buộc khớp `:slug` với hồ sơ nhà hàng đã xác minh (`GET /api/restaurants/owned`); sai slug trả 404 mà không gọi API chi nhánh/bàn.
- Mọi request Snapshot và STOMP `CONNECT` dùng `Authorization: Bearer <accessToken>`; Backend xác minh `User`, `Role`, `Restaurant` và `Branch` trước khi trả dữ liệu hoặc cho phép subscribe.

---

## 20. Hiển thị theo cỡ màn hình (responsive)

- **1440px / 1280px:** Bố cục 2 cột (lưới bàn trái ~60%, Detail Panel cố định phải ~40%).
- **1024px / 768px:** Lưới bàn mở rộng toàn chiều rộng; Detail Panel chuyển sang Drawer trượt bên phải khi chọn bàn.
- **390px:** Toolbar xếp dọc, Branch Selector full-width, Room Tabs cuộn ngang, lưới bàn 2 cột (1 cột dưới 360px), không tràn ngang.

---

## 21. Kiểm thử

- **Kiểm thử đơn vị (`admin-fe/tests/tableStatus.test.mjs`):** Kiểm tra Snapshot/Single-table client, deduplication theo `eventId`, chặn event cũ theo `version`, chặn event khác chi nhánh, phát hiện gap `branchRevision`, snapshot reconciliation với event buffer, lọc/tìm kiếm tiếng Việt không dấu, QR adapter WF2-09, và toàn bộ lifecycle STOMP 1.2 client (CONNECT, SUBSCRIBE, chuyển chi nhánh UNSUBSCRIBE/SUBSCRIBE, ERROR 401).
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

Build và chạy toàn bộ kiểm thử đơn vị:

```powershell
cd admin-fe
npm run build
npm test
```

Chạy kiểm thử trên trình duyệt với Backend Spring Boot & MongoDB kiểm thử đang chạy:

```powershell
cd admin-fe
$env:DINEAURA_TEST_BACKEND = 'http://localhost:3800'
$env:DINEAURA_TEST_FRONTEND = 'http://localhost:3001'
node browser-tests/table-status-flow.mjs
```
