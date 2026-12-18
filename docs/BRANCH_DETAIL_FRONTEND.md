# Giao diện quản lý chi tiết chi nhánh (WF2)

Tài liệu kỹ thuật cho không gian quản trị chi tiết từng chi nhánh (**Branch Detail Management**) trên `admin-fe/`, nhánh `feature/wf2-restaurant-table`.

---

## 1. Tổng quan trang chi tiết chi nhánh

Khi **Owner** (hoặc **Manager** được phân công) nhấn nút **Quản lý** trên một chi nhánh tại `BranchManagementPage` (ID 10), ứng dụng điều hướng vào không gian quản trị riêng của chi nhánh đó, sử dụng chung khung `BranchDetailLayout` lồng trong `AdminLayout` (ID 8).

Không gian Branch Detail tổ chức 6 module vận hành với URL riêng biệt:

1. **Quản lý menu** (`menu`) — ranh giới tích hợp WF3.
2. **Quản lý phòng/bàn** (`rooms-tables`) — tái sử dụng toàn bộ ID 11 và ID 12.
3. **Quản lý nhân sự** (`staff`) — phạm vi WF2 (hiển thị Manager hiện có từ ID 6, chờ API WF2-14/WF2-15).
4. **Báo cáo & thống kê** (`reports`) — ranh giới tích hợp WF4 & WF5.
5. **Lịch sử hoạt động** (`activity`) — ranh giới tích hợp Backend/WF1 Audit Log.
6. **Cài đặt chi nhánh** (`settings`) — tái sử dụng API ID 6 và ID 14.

---

## 2. Định tuyến

Định nghĩa tập trung tại `admin-fe/src/features/branches/branchDetail.ts` và khai báo nested route tại `admin-fe/src/app/App.tsx`:

| Vai trò | Đường dẫn gốc | Đường dẫn 6 module |
| --- | --- | --- |
| `OWNER` | `/:slug/dashboard/branches/:branchId` | `/:slug/dashboard/branches/:branchId/menu`<br>`/:slug/dashboard/branches/:branchId/rooms-tables`<br>`/:slug/dashboard/branches/:branchId/staff`<br>`/:slug/dashboard/branches/:branchId/reports`<br>`/:slug/dashboard/branches/:branchId/activity`<br>`/:slug/dashboard/branches/:branchId/settings` |
| `MANAGER` | `/branches/:branchId` | `/branches/:branchId/menu`<br>`/branches/:branchId/rooms-tables`<br>`/branches/:branchId/staff`<br>`/branches/:branchId/reports`<br>`/branches/:branchId/activity`<br>`/branches/:branchId/settings` |

Quy tắc định tuyến:

- Truy cập route gốc `/:slug/dashboard/branches/:branchId` (hoặc `/branches/:branchId`) tự động chuyển hướng `<Navigate to="rooms-tables" replace />` tới module mặc định có sẵn nghiệp vụ đầy đủ.
- `branchId` luôn nằm trong URL, không phụ thuộc state bộ nhớ dễ mất khi refresh.
- `slug` của Owner luôn đối chiếu với `restaurant.slug` đã xác minh từ `GET /api/restaurants/owned`. Nếu `slug` không khớp, ứng dụng hiển thị trang 404 **Không tìm thấy trang** mà không gọi Branch API.
- Nếu Owner truy cập đường dẫn không có slug (`/branches/:branchId/...`), `App.tsx` tự động chuẩn hóa về `/:slug/dashboard/branches/:branchId/...` và giữ nguyên tab đang mở.
- Nếu `branchId` không đúng định dạng MongoDB ObjectId 24 ký tự hex (`validBranchId`), ứng dụng hiển thị trạng thái **Mã chi nhánh không hợp lệ**.
- Nếu `branchId` hợp lệ nhưng không tồn tại, đã xóa mềm hoặc thuộc Tenant khác, Backend trả `404 BRANCH_NOT_FOUND` và `BranchDetailLayout` hiển thị trạng thái 404 an toàn, không render tab hoặc dữ liệu chi nhánh khác.
- Khi phiên hết hạn (HTTP 401), người dùng được đưa về `/login` kèm `state.from`; sau khi đăng nhập lại sẽ quay đúng `branchId` và tab trước đó.

---

## 3. Ngữ cảnh chi nhánh

`BranchDetailLayout` (`admin-fe/src/features/branches/components/BranchDetailLayout.tsx`) là nguồn dữ liệu chi nhánh duy nhất (Single Source of Truth) cho cả 6 module thông qua React Router `<Outlet context={...} />` và hook `useBranchDetail()` (`admin-fe/src/features/branches/useBranchDetail.ts`):

- Gọi `GET /api/branches/{branchId}` một lần cho mỗi `(token, branchId)` và kiểm tra `result.id === branchId`, `result.isDeleted !== true`, và với Owner kiểm tra thêm `result.restaurantId === restaurant.id`.
- Chuyển đổi giữa 6 tab không unmount `BranchDetailLayout` nên **không gọi lại** `GET /api/branches/{branchId}` một cách dư thừa.
- Lưu tạm bản nháp chưa lưu của form **Cài đặt chi nhánh** (`settingsDraft`) theo `branchId` trong `BranchDetailLayout`, giúp chuyển sang tab khác rồi quay lại vẫn giữ nguyên dữ liệu đang chỉnh sửa.
- Khi lỗi xảy ra ở một module con (ví dụ Room/Table hoặc Bank Account API), thông báo lỗi và nút **Thử lại** chỉ hiển thị trong vùng nội dung module — không làm mất `BranchDetailLayout`.

---

## 4. Đường dẫn điều hướng (breadcrumb)

Hiển thị cố định ở đầu `BranchDetailLayout`:

```text
Dashboard > Chi Nhánh > [Tên chi nhánh]
```

- `Dashboard` liên kết về `dashboardPath` (`/:slug/dashboard` với Owner, `/dashboard` với Manager).
- `Chi Nhánh` liên kết về `branchesPath` (`/:slug/dashboard/branches` với Owner, `/branches` với Manager).
- Phần tử cuối lấy trực tiếp từ `branch.name` của Branch API (`aria-current="page"`).
- Nút **Quay lại danh sách chi nhánh** điều hướng về `branchesPath` mà không thay đổi dữ liệu.

---

## 5. Các tab điều hướng của chi nhánh

Thanh điều hướng 6 tab dùng `<NavLink end>` của React Router, điều hướng theo URL thực tế:

1. **Quản lý menu** → `.../menu`
2. **Quản lý phòng/bàn** → `.../rooms-tables`
3. **Quản lý nhân sự** → `.../staff`
4. **Báo cáo & thống kê** → `.../reports`
5. **Lịch sử hoạt động** → `.../activity`
6. **Cài đặt chi nhánh** → `.../settings`

Thiết kế theo bảng màu Cream & Terracotta của DineAura:

- Khung thanh tab nền `#FBF1E4`, viền `#EEE5DC`, bo góc `12px`.
- Tab đang chọn: nền `#FFFFFF`, chữ Terracotta `#C14618` đậm, viền `#EED4C4` và đổ bóng nhẹ.
- Tab chưa chọn: chữ nâu ấm `#5B483B`, hover nền trắng mờ `#FFFFFF99`.
- Trên thiết bị hẹp, thanh tab hỗ trợ cuộn ngang độc lập (`overflow-x: auto`) mà không gây tràn trang.

---

## 6. Tab thực đơn (`BranchMenuPage.tsx`)

- **Route:** `/{slug}/dashboard/branches/{branchId}/menu` (Manager: `/branches/{branchId}/menu`)
- `useBranchMenu` tải danh mục và menu chi nhánh, quản lý tìm kiếm/lọc, gán món từ menu gốc, giá riêng, ẩn món và trạng thái hết món qua API WF3 hiện có.
- Trang bếp tái sử dụng hook cho thao tác báo hết món nhưng bỏ request danh mục vì màn hình đó không lọc theo danh mục.
- Cả hai consumer dùng cùng Socket.IO event `menuItem:soldOut`. Khi event trùng món với mutation đang chạy, hook chờ lượt tải lại sau mutation; event của món khác vẫn đồng bộ danh sách. API endpoint và event contract không đổi.

---

## 7. Tab phòng và bàn (`BranchRoomTablePage.tsx`)

- **Route:** `/{slug}/dashboard/branches/{branchId}/rooms-tables` (Manager: `/branches/{branchId}/rooms-tables`)
- **Tái sử dụng:** Giữ nguyên toàn bộ nghiệp vụ ID 11 (Room/Table CRUD, ẩn/kích hoạt, giữ/giải phóng bàn, chuyển bàn giữa các phòng cùng chi nhánh, tìm kiếm tiếng Việt không dấu, lọc bàn trống, xem mục đã ẩn, thống kê theo Backend) và ID 12 (xem, tải PNG, in QR đơn/khu vực/toàn chi nhánh).
- Đã loại bỏ phần Breadcrumb, tiêu đề và thanh tab tĩnh cũ để dùng chung hoàn toàn với `BranchDetailLayout`, nhận trực tiếp `branch` đã xác minh từ `useBranchDetail()`.

---

## 8. Tab nhân sự (`BranchStaffPage.tsx`)

- **Route:** `/{slug}/dashboard/branches/{branchId}/staff` (Manager: `/branches/{branchId}/staff`)
- **Dữ liệu thật hiện có (ID 6):** Tải `GET /api/branches/` và đối chiếu đúng `branch.id` & `branch.restaurantId` để hiển thị danh sách Manager đang được phân công (`Branch.managerIds`: tên, số điện thoại, vai trò `MANAGER`).
- **Trạng thái chờ WF2-14 & WF2-15:** Backend hiện chỉ có `/api/users/me` và `POST /api/branches/managers` (cần `managerId`). Chưa có API liệt kê nhân sự theo chi nhánh (`User.branchId`), tìm kiếm ứng viên, gán Staff/KDS, thu hồi phân công hoặc cập nhật trạng thái hoạt động. Giao diện ghi rõ các API đang chờ và không tạo dữ liệu nhân sự giả hay cấp quyền phía Frontend.

---

## 9. Tab báo cáo (`BranchReportsPage.tsx`)

- **Route:** `/{slug}/dashboard/branches/{branchId}/reports` (Manager: `/branches/{branchId}/reports`)
- **Trạng thái hiện tại:** Backend `com.dineaura.order` (WF4) và `com.dineaura.payment` (WF5) chưa có API báo cáo/doanh thu.
- **Triển khai WF2:** Hiển thị trạng thái rỗng minh bạch với các thẻ tổng quan ở trạng thái `—` (không hiển thị số liệu giả, không tự tính doanh thu từ số lượng bàn), ghi rõ phân chia trách nhiệm WF2 / WF4 / WF5.

---

## 10. Tab nhật ký hoạt động (`BranchActivityPage.tsx`)

- **Route:** `/{slug}/dashboard/branches/{branchId}/activity` (Manager: `/branches/{branchId}/activity`)
- **Trạng thái hiện tại:** Chưa có API Activity Log / Audit Log trên Backend/WF1.
- **Triển khai WF2:** Hiển thị trạng thái rỗng **Chưa có dữ liệu lịch sử**, ghi rõ các loại sự kiện dự kiến (chi nhánh, phòng/bàn, nhân sự, GuestSession) và phụ thuộc vào module Audit Log của Backend/WF1. Không tạo lịch sử giả từ timestamp hiện có.

---

## 11. Tab thiết lập chi nhánh (`BranchSettingsPage.tsx`)

- **Route:** `/{slug}/dashboard/branches/{branchId}/settings` (Manager: `/branches/{branchId}/settings`)
- Tái sử dụng hoàn toàn API **ID 6** và **ID 14**, chỉ chứa cấu hình cấp chi nhánh (không chứa cài đặt nhà hàng, không sửa `defaultBankAccount`, không sửa Subscription, không đổi tenant/owner):
  1. **Thông tin chi nhánh & Giờ mở cửa (ID 6 · Owner & Manager):** Sửa `name`, `phone`, `address`, `openningHours` bằng partial `PUT /api/branches/{id}` và bộ kiểm tra `branchForm.ts`. Tự động đồng bộ tên/địa chỉ lên header của `BranchDetailLayout` sau khi lưu.
  2. **Tài khoản ngân hàng riêng của chi nhánh (ID 14 · Owner ghi / Owner & Manager đọc):**
     - `GET /api/branches/{branchId}/bank-account`: hiển thị nguồn hiệu lực (`CUSTOM` / `INHERITED` / `NONE`), tóm tắt tài khoản hiệu lực đã che số (`****3210`), `bankPin`, cờ `cassoConfigured` và hộp chỉ đọc cho tài khoản mặc định nhà hàng.
     - `PUT /api/branches/{branchId}/bank-account` (Owner): thiết lập/cập nhật tài khoản riêng với kiểm tra `accountNumber` 6–20 chữ số, `bankPin` 6 chữ số (tùy chọn), `cassoSecretToken` write-only (tùy chọn, mã hóa AES-256-GCM phía Backend).
     - `DELETE /api/branches/{branchId}/bank-account` (Owner): xác nhận gỡ tài khoản riêng để quay về kế thừa tài khoản mặc định của nhà hàng.
     - Sau khi ghi thành công, trang cập nhật cấu hình ngân hàng từ response của endpoint và không tải lại Branch detail vì các trường vận hành của chi nhánh không đổi.
  3. **Trạng thái hoạt động & Xóa mềm (ID 6 · Owner):** Khóa/mở khóa chi nhánh (`PUT /api/branches/{id}/status`) và xóa mềm chi nhánh (`DELETE /api/branches/{id}`) kèm hộp thoại xác nhận và xử lý `BRANCH_HAS_DEPENDENCIES`.

---

## 12. Đối chiếu giao diện với API

| Module | Endpoint | Method | Role | Ghi chú |
| --- | --- | --- | --- | --- |
| Layout | `/api/branches/{id}` | `GET` | OWNER, MANAGER | Xác minh chi nhánh & tải Branch Context |
| Room/Table | `/api/rooms/{branchId}` | `GET` | OWNER, MANAGER | Danh sách khu vực (ID 7) |
| Room/Table | `/api/tables/?branchId={branchId}` | `GET` | OWNER, MANAGER | Danh sách bàn nhóm theo phòng (ID 7) |
| Room/Table | `/api/rooms/...`, `/api/tables/...` | `POST`, `PUT` | OWNER, MANAGER | CRUD, ẩn/hiện, giữ/giải phóng, chuyển bàn (ID 7) |
| Staff | `/api/branches/` | `GET` | OWNER, MANAGER | Đọc danh sách Manager đang gán (`Branch.managerIds`) |
| Settings | `/api/branches/{id}` | `PUT` | OWNER, MANAGER | Cập nhật thông tin cơ bản & `openningHours` (ID 6) |
| Settings | `/api/branches/{id}/status` | `PUT` | OWNER | Khóa / mở khóa chi nhánh (ID 6) |
| Settings | `/api/branches/{id}` | `DELETE` | OWNER | Xóa mềm chi nhánh (ID 6) |
| Settings | `/api/branches/{branchId}/bank-account` | `GET` | OWNER, MANAGER | Đọc cấu hình ngân hàng che số (ID 14) |
| Settings | `/api/branches/{branchId}/bank-account` | `PUT`, `DELETE` | OWNER | Cấu hình / gỡ tài khoản ngân hàng riêng (ID 14) |

---

## 13. Cách ly dữ liệu nhà hàng (tenant isolation)

- Mọi request dùng `authenticatedRequest` gửi `Authorization: Bearer <accessToken>` mà không tin `restaurantId` hay `ownerId` từ Client.
- Owner bắt buộc có `:slug` trong URL khớp `restaurant.slug` đã xác minh; sai slug chặn ngay với 404.
- Backend xác minh chuỗi `Restaurant → Branch → Room/Table/BankAccount` qua `TenantService` (ID 4). Thay đổi `branchId` sang chi nhánh thuộc Tenant khác trả `404 BRANCH_NOT_FOUND`.
- Frontend đối chiếu thêm `branch.restaurantId === restaurant.id` (với Owner) và `room/table.branchId === branch.id` trước khi render.

---

## 14. Quyền theo vai trò

| Role | Phạm vi truy cập Branch Detail |
| --- | --- |
| `OWNER` | Truy cập tất cả chi nhánh thuộc nhà hàng sở hữu tại `/{slug}/dashboard/branches/{branchId}/*`. Toàn quyền cài đặt chi nhánh, ngân hàng riêng, khóa/mở khóa, xóa mềm, Room/Table và QR. |
| `MANAGER` | Truy cập các chi nhánh có trong `Branch.managerIds` tại `/branches/{branchId}/*`. Quản lý Room/Table, chỉnh sửa thông tin vận hành & giờ mở cửa, xem chỉ đọc ngân hàng che số và trạng thái chi nhánh. Mọi thao tác chỉ dành cho Owner đều bị Backend chặn `403 FORBIDDEN`. |
| `STAFF` / `KDS` / `ADMIN` | Không có quyền vào route quản lý chi nhánh trên Admin Frontend; Backend tiếp tục xác minh quyền qua `@PreAuthorize` và `TenantService`. |

---

## 15. Hiển thị theo cỡ màn hình (responsive)

Sử dụng design token thống nhất (`#FAF7F2`, `#FBF1E4`, `#1A1410`, `#C14618`, `#FFFFFF`, `#EEE5DC`):

- **Desktop (1440px, 1280px, 1024px):** `AdminLayout` giữ Sidebar trái và Header trên; nội dung chi nhánh hiển thị Breadcrumb, nút quay lại, tiêu đề, 6 tab ngang và lưới 2–4 cột.
- **Tablet (768px):** Lưới thống kê và thẻ ngân hàng/hợp đồng co gọn còn 1–2 cột, thanh tab cuộn ngang mượt khi không gian giảm.
- **Mobile (390px):** Sidebar chuyển sang mobile drawer hiện có của `AdminLayout`, Breadcrumb tự xuống dòng gọn, nút quay lại dễ thao tác, thanh 6 tab cuộn ngang trong vùng riêng không gây tràn ngang toàn trang.

---

## 16. Các phần phụ thuộc WF1, WF3, WF4, WF5

| Module | Luồng phụ thuộc | Hợp đồng cần bàn giao |
| --- | --- | --- |
| Quản lý menu | **WF3** | API đọc & quản lý menu theo chi nhánh (`branchId`), đồng bộ thực đơn gốc, bật/tắt món hết hàng |
| Quản lý nhân sự | **WF2-14 / WF2-15** | API liệt kê/tìm kiếm nhân sự theo chi nhánh & vai trò, tìm ứng viên, gán/thu hồi Manager/Staff/KDS, bật/tắt hoạt động |
| Báo cáo & thống kê | **WF4 & WF5** | API tổng hợp đơn hàng, món bán chạy (WF4) và doanh thu, thanh toán theo ngày/tháng (WF5) lọc theo `branchId` |
| Lịch sử hoạt động | **Backend / WF1** | API Audit Log / Activity Log lọc theo `restaurantId`, `branchId`, thời gian và loại hành động |

---

## 17. Kiểm thử

- **Kiểm thử đơn vị (`admin-fe/tests/branchDetail.test.mjs`):** Kiểm tra danh sách 6 module, builder route cho Owner/Manager, bộ khớp route `matchBranchDetailPath`, kiểm tra hợp lệ DTO tài khoản ngân hàng ID 14 (`prepareBranchBankAccount`) và client `branchBankAccountService` (`GET/PUT/DELETE` + mã lỗi + không tự retry khi ghi).
- **Kiểm thử đơn vị hồi quy:** `auth.test.mjs`, `branch.test.mjs`, `restaurantForm.test.mjs`, `roomTable.test.mjs`, `tableQr.test.mjs`.
- **Kiểm thử trên trình duyệt:**
  - `admin-fe/browser-tests/branch-detail-flow.mjs`: Kiểm tra TEST 01–TEST 18, TEST 21 (chuyển 6 tab, URL, refresh, giữ bản nháp khi đổi tab, lưu thông tin chi nhánh, ID 14 ngân hàng riêng, cách ly nhà hàng, 401 quay lại đúng tab, và responsive tại 1440/1280/1024/768/390px).
  - `admin-fe/browser-tests/branch-flow.mjs` & `admin-fe/browser-tests/room-table-flow.mjs`: Đã cập nhật thao tác nhấn liên kết **Quản lý** điều hướng thẳng sang Branch Detail.

---

## 18. Hướng dẫn chạy

### Chạy frontend, kiểm thử đơn vị và build

```powershell
cd admin-fe
npm ci
$env:VITE_API_BASE_URL = 'http://localhost:3800'
npm run dev
```

Build và chạy toàn bộ kiểm thử đơn vị:

```powershell
cd admin-fe
npm run build
npm test
```

### Chạy kiểm thử trên trình duyệt (khi backend và MongoDB kiểm thử đang chạy)

```powershell
cd admin-fe
npm install --no-save --package-lock=false playwright
npx playwright install chromium
$env:DINEAURA_TEST_BACKEND = 'http://localhost:3800'
$env:DINEAURA_TEST_FRONTEND = 'http://localhost:3001'
node browser-tests/branch-detail-flow.mjs
node browser-tests/branch-flow.mjs
node browser-tests/room-table-flow.mjs
```
