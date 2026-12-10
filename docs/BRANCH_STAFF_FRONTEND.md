# WF2-15 · Giao Diện Quản Lý Nhân Sự Chi Nhánh (Branch Staff Management Frontend)

Tài liệu kỹ thuật triển khai và tích hợp cho **WF2-15** thuộc **DineAura (SWP_391)** trên nhánh `feature/wf2-restaurant-table`.

- **Owner:** Lương Trung Đức
- **Sprint:** Sprint 2
- **Requirements:** R001d, BM03
- **Backend Dependency:** WF2-14 (`BranchStaffController`, `BranchStaffService`, `docs/BRANCH_STAFF_API.md`) & WF1 (`User`, `Role`, `JwtAuthFilter`, `UserService`)
- **Admin Frontend:** `admin-fe/` (`http://localhost:3001`)
- **Backend API:** `http://localhost:3800` (Swagger: `http://localhost:3800/api-docs`)

---

## 1. Tổng quan WF2-15

WF2-15 xây dựng giao diện quản lý nhân sự vận hành (`MANAGER`, `STAFF`, `KDS`) theo từng chi nhánh bên trong **Branch Detail Layout**, kết nối trực tiếp toàn bộ 9 API thật của **WF2-14** mà không tạo dữ liệu giả, không tạo hệ thống User/Auth/RBAC thứ hai, và bảo toàn nguyên vẹn toàn bộ các module WF2 đã hoàn thành (`Admin Dashboard`, `Branch Management`, `Branch Detail Layout`, `Room & Table Management`, `Table Status Diagram`).

### Cấu trúc mã nguồn mới / cập nhật trong `admin-fe/src/`

- `types/branchStaff.ts` — Kiểu TypeScript khớp hoàn toàn `BranchStaffResponse` và các Request DTO của WF2-14.
- `services/branchStaffService.ts` — API adapter dùng HTTP helpers Fetch chung, hàm tổng hợp thống kê đa trang, bộ validate form tạo/sửa, bộ kiểm tra quyền RBAC và ánh xạ mã lỗi tiếng Việt.
- `branchStaff.css` — Style tuân thủ bộ DineAura Design Tokens (`#FAF7F2`, `#FBF1E4`, `#1A1410`, `#C14618`, `#FFFFFF`, `#EEE5DC`, Violet/Amber/Green/Red accents) và responsive tại 5 kích thước màn hình.
- `pages/BranchStaffPage.tsx` — Trang tab `staff` bên trong `BranchDetailLayout`, đọc Branch Context từ `useBranchDetail()`.
- `components/branch-staff/`:
  - `BranchStaffPageClient.tsx` — Điều phối trạng thái tải dữ liệu, debounce search, filter, phân trang, thao tác CRUD và đồng bộ Detail Sheet.
  - `BranchManagerCard.tsx` — Thẻ quản lý chi nhánh với thao tác gán/đổi/tạo/chi tiết/sửa/khóa/gỡ phân công (chỉ `OWNER`).
  - `BranchStaffFilters.tsx` — Khu vực tìm kiếm & bộ lọc dùng chung đặt phía trên cả bảng Staff và lưới KDS.
  - `BranchStaffTable.tsx` & `BranchStaffMobileList.tsx` — Bảng 7 cột cho Desktop/Tablet và danh sách thẻ gọn gàng cho Mobile (`390px`).
  - `BranchKdsSection.tsx` & `BranchKdsCard.tsx` — Khu vực màn hình KDS với lưới 2 cột (1 cột trên mobile) và dải tiêu đề xoay vòng 3 tông màu.
  - `BranchStaffSwitch.tsx` — Công tắc bật/tắt trạng thái tài khoản có spinner, vô hiệu hóa khi đang xử lý / tự khóa / tài khoản `BANNED` / đã gỡ phân công.
  - `BranchStaffUserMenu.tsx` — Trình đơn thao tác tái sử dụng `Dropdown`.
  - `TablePagination.tsx` — Phân trang dùng metadata từ Backend (`10 / 20 / 50` dòng mỗi trang).
  - `AddBranchUserDialog.tsx` — Hộp thoại tạo tài khoản `MANAGER` / `STAFF` / `KDS`.
  - `AssignBranchManagerDialog.tsx` — Hộp thoại tìm ứng viên `MANAGER` để gán hoặc đổi quản lý chi nhánh.
  - `AssignBranchStaffDialog.tsx` — Hộp thoại gán tài khoản `STAFF` / `KDS` đã tồn tại (hỗ trợ xác nhận chuyển chi nhánh `transfer: true`).
  - `EditBranchUserDialog.tsx` — Hộp thoại chỉnh sửa các trường Backend cho phép (`fullName`, `phone`, `avatar`, `STAFF ↔ KDS`).
  - `LockBranchUserDialog.tsx` — Hộp thoại xác nhận tạm khóa tài khoản (bao gồm bước xác nhận `confirmMultiBranch: true` cho Manager đa chi nhánh).
  - `RemoveAssignmentDialog.tsx` — Hộp thoại xác nhận gỡ phân công khỏi chi nhánh (không xóa user, không khóa tài khoản).
  - `BranchUserDetailSheet.tsx` — Bảng trượt chi tiết từ cạnh phải.
  - `BranchStaffSkeleton.tsx` — Skeleton loading độc lập cho từng khu vực.

---

## 2. Routing

- **Route chính (Owner):** `/:slug/dashboard/branches/:branchId/staff`
- **Route chính (Manager):** `/branches/:branchId/staff`
- **Route cũ được giữ chuyển hướng an toàn:**
  - `/dashboard/staff` → chuyển hướng về danh sách chi nhánh (`branchListPath(dashboardPath)`) để chọn Branch Context hợp lệ.
  - `/dashboard/workers` → chuyển hướng về danh sách chi nhánh (`branchListPath(dashboardPath)`).
- Nằm hoàn toàn trong `BranchDetailLayout` (có nút `← Quay lại danh sách chi nhánh`, tên chi nhánh, breadcrumb và 6 tab với tab **Quản lý nhân sự** active).
- Refresh trình duyệt bảo toàn nguyên `branchId` và xác minh lại quyền/tenant qua `GET /api/branches/{branchId}`.

---

## 3. Branch Context

- `BranchDetailLayout` nạp thông tin chi nhánh từ `GET /api/branches/{branchId}`, kiểm tra `branchId` ObjectId hợp lệ, kiểm tra không bị xóa mềm và khớp `restaurantId` của Owner.
- Truyền xuống `Outlet` context qua `useBranchDetail()`: `branch`, `branchId`, `token`, `role`, `currentUserId`, `isOwner`, `restaurant`, `dashboardPath`, `branchesPath`, `onExpired`, `onNotice`.
- Frontend **không** gửi `ownerId` hay `restaurantId` trong payload; mọi thao tác đều lấy `branchId` từ URL đã xác minh và để Backend kiểm tra tenant từ JWT.

---

## 4. API Mapping

| Thành phần giao diện | Method & Endpoint WF2-14 | Mục đích & Tham số |
| --- | --- | --- |
| Summary trong `BranchStaffPageClient` & `BranchManagerCard` | `GET /api/branches/{branchId}/staff` | `assignmentStatus=ACTIVE&limit=200&page=1..N` — tổng hợp thống kê đầy đủ và danh sách Manager đang phụ trách (không phụ thuộc trang hiện tại của bảng Staff/KDS). |
| `BranchStaffTable` + `TablePagination` | `GET /api/branches/{branchId}/staff` | `role=STAFF&accountStatus=...&assignmentStatus=...&search=...&page=...&limit=...` |
| `BranchKdsSection` + `BranchKdsCard` | `GET /api/branches/{branchId}/staff` | `role=KDS&accountStatus=...&assignmentStatus=...&search=...&page=...&limit=...` |
| `AssignBranchManagerDialog` | `GET /api/branches/{branchId}/staff/candidates` | `role=MANAGER&search=...&page=1&limit=50` |
| `AssignBranchManagerDialog` (Xác nhận) | `PUT /api/branches/{branchId}/manager` | Body `{ "managerId": "<userId>" }` (và tùy chọn gỡ Manager cũ qua `DELETE .../assignment` chỉ khi Owner xác nhận tường minh). |
| `AssignBranchStaffDialog` | `GET /api/branches/{branchId}/staff/candidates` + `POST /api/branches/{branchId}/staff/{userId}/assignment` | Tìm ứng viên `STAFF`/`KDS` cùng nhà hàng và phân công (`{ role, transfer }`). |
| `BranchUserDetailSheet` | `GET /api/branches/{branchId}/staff/{userId}` | Nạp dữ liệu chi tiết mới nhất của nhân sự đang phân công. |
| `AddBranchUserDialog` | `POST /api/branches/{branchId}/staff` | Body `{ fullName, email, password, phone?, role }` (`MANAGER`/`STAFF`/`KDS`). |
| `EditBranchUserDialog` | `PUT /api/branches/{branchId}/staff/{userId}` | Body partial `{ fullName?, phone?, avatar?, role? }` (chỉ gửi các trường thay đổi; `role` chỉ đổi giữa `STAFF ↔ KDS`). |
| `LockBranchUserDialog` / `BranchStaffSwitch` | `PATCH /api/branches/{branchId}/staff/{userId}/status` | Body `{ "accountStatus": "INACTIVE" | "ACTIVE", "confirmMultiBranch"?: true }`. |
| `RemoveAssignmentDialog` | `DELETE /api/branches/{branchId}/staff/{userId}/assignment` | Thu hồi phân công tại chi nhánh (`assignmentStatus = REMOVED`), không xóa/khóa User. |

---

## 5. Manager Management

- Thẻ `BranchManagerCard` hiển thị biểu tượng Shield màu Amber, danh sách Manager hiện tại (`Đang phụ trách: [Tên]`, email, SĐT, `ID: [managerId]`, trạng thái tài khoản) hoặc thông báo `Chưa cấp tài khoản quản lý cho chi nhánh này.`.
- **Chỉ `OWNER`** thấy các nút `Gán quản lý có sẵn`, `Đổi quản lý`, `Tạo tài khoản quản lý` và trình đơn thao tác trên Manager.
- Khi **Đổi quản lý**, vì `PUT /api/branches/{branchId}/manager` của WF2-14 dùng `$addToSet` (hỗ trợ multi-branch / nhiều quản lý, không thay thế nguyên tử), hộp thoại không âm thầm xóa quản lý cũ mà cung cấp tùy chọn xác nhận tường minh cho phép gỡ quản lý cũ sau khi gán mới thành công.

---

## 6. Staff Management

- SurfaceCard **Nhân viên POS** gồm tiêu đề, mô tả, ghi chú khóa tạm thời, nút `+ Gán Staff có sẵn` và `+ Thêm tài khoản Staff`.
- Bảng 7 cột: **Nhân viên** (avatar chữ viết tắt + họ tên, click mở Detail Sheet), **Vai trò** (`Nhân viên`), **Tên đăng nhập** (dùng `email` vì DTO WF1/WF2-14 không có username riêng), **Điện thoại** (hoặc `—`), **Ngày tạo** (định dạng `vi-VN`), **Trạng thái** (`BranchStaffSwitch` vô hiệu hóa các công tắc khác khi đang gửi request để chặn gửi liên tục), **Thao tác** (`BranchStaffUserMenu` dùng `Dropdown` với chế độ `portal` gắn lên `document.body` theo tọa độ `fixed` chống cắt tràn trong `.bs-table-scroll` và tự lật hướng theo viewport).
- Menu ba chấm (`⋯`) cho từng tài khoản Staff: **Xem chi tiết**, **Chỉnh sửa**, **Tạm khóa tài khoản** (có hộp thoại xác nhận), **Kích hoạt lại** (gọi `PATCH .../status` trực tiếp), **Gỡ phân công** (có hộp thoại xác nhận, gọi `DELETE .../assignment` không xóa User), và **Gán lại chi nhánh** khi đang xem bộ lọc `Đã gỡ phân công`.
- Tự động lùi về trang hợp lệ gần nhất nếu thao tác gỡ phân công hoặc tạm khóa làm trang hiện tại (> 1) trở nên trống.
- Tự động ẩn khi bộ lọc vai trò là `KDS`.

---

## 7. KDS Management

### 7.1 KDS List & 4 trạng thái (`BranchKdsSection.tsx`)
- SurfaceCard **Màn hình KDS** nằm riêng bên dưới khu vực Staff:
  - **Header trái:** Icon `Monitor` màu tím (`bs-tone-violet`), tiêu đề `Màn hình KDS`, mô tả `Màn hình bếp nhận và hiển thị order theo thời gian thực.`.
  - **Header phải:** Nút `+ Gán KDS có sẵn` (khi có quyền) và nút chính `+ Thêm màn hình KDS` màu **Violet 600** (`#7c3aed`, `.bs-btn-violet`, có icon `Plus`, hover, focus ring, trạng thái loading khi đang tạo, tự động `disabled` nếu người dùng không có quyền).
- Hỗ trợ đầy đủ 4 trạng thái độc lập với khu vực Staff:
  1. **Loading:** Hiển thị spinner kèm `Đang tải màn hình KDS...` trong SurfaceCard nền trắng (không làm biến mất bảng Staff).
  2. **API Error:** Hiển thị khung lỗi màu đỏ có icon cảnh báo `AlertTriangle`, nội dung `Không thể tải danh sách màn hình KDS.` + thông báo lỗi và nút `Thử lại` (gọi riêng `retryKds`). Khi lỗi mạng và đã có dữ liệu trước đó, giữ nguyên danh sách đã tải kèm banner lỗi + nút `Thử lại`; không thay thế bằng danh sách rỗng giả.
  3. **Empty State:** Phân biệt rõ hai tình huống:
     - Chưa từng có KDS (`assignmentStatus=ACTIVE`, không có search/status filter): icon `Monitor` xám nhạt, tiêu đề `Chưa có màn hình KDS.`, mô tả `Thêm tài khoản KDS để màn hình bếp có thể nhận order.` và nút `+ Thêm màn hình KDS` (Violet 600).
     - Đang tìm kiếm/lọc nhưng không khớp: icon `Monitor` xám nhạt và `Không tìm thấy màn hình KDS phù hợp.`.
  4. **Success State:** Lưới 2 cột trên desktop/tablet (`grid-template-columns: repeat(2, minmax(0, 1fr))`), 1 cột trên mobile (`< 768px`), kèm `TablePagination`.

### 7.2 KDS Card (`BranchKdsCard.tsx`)
- **Card Header:** Xoay vòng 3 màu nền chuẩn theo thứ tự: Cam (`#ffedd5` / `orange-100`), Tím (`#ede9fe` / `violet-100`), Xanh da trời (`#e0f2fe` / `sky-100`). Bên trái hiển thị icon `Monitor` và **tên trạm bếp** (ưu tiên `stationName` nếu Backend trả về; dự phòng tách nhãn bằng `extractKdsStationName` ví dụ `Màn hình Bếp Chính` → `Chính`, mặc định `Trạm bếp` khi không có phần mô tả, không thay đổi `fullName` gốc). Bên phải có nút `Chi tiết` và menu ba chấm (`BranchStaffUserMenu`, hỗ trợ điều hướng bàn phím `ArrowUp`/`ArrowDown`/`Home`/`End`/`Escape`, không bị cắt tràn bởi card).
- **Card Body:** Tên đầy đủ màn hình KDS, email/tên đăng nhập, số điện thoại (nếu có), ngày tạo (`Tạo DD/MM/YYYY`), và `BranchStaffSwitch` (`Đang bật` / `Đã tắt` / `Bị khóa hệ thống`) có spinner cạnh Switch khi đang gửi request và chặn nhấn liên tục.

### 7.3 Create KDS (`AddBranchUserDialog.tsx`)
- Tái sử dụng `AddBranchUserDialog` với vai trò cố định `KDS`, tiêu đề `Thêm màn hình KDS`, mô tả `Tạo tài khoản KDS để màn hình bếp nhận order theo thời gian thực.`.
- Các trường: `Tên màn hình *` (placeholder `Màn hình Bếp Chính`), `Email đăng nhập *` (placeholder `kds@restaurant.vn`), `Mật khẩu khởi tạo *` (bắt buộc theo hợp đồng WF2-14 `POST /api/branches/{branchId}/staff`, `6–72` ký tự / `<= 72` byte UTF-8, gắn cờ `isFirstLogin`, không lưu `localStorage`, không ghi log, không đưa vào Toast), `Điện thoại (tùy chọn)` (placeholder `0901 234 567`).
- Validate trước khi gửi, chặn double submit, giữ nguyên form khi lỗi (`DUPLICATE_EMAIL` → `Email đã được sử dụng.`). Thành công: đóng modal, làm mới KDS list + thống kê, hiển thị Toast `Đã thêm màn hình KDS.`.

### 7.4 KDS Detail Sheet (`BranchUserDetailSheet.tsx`)
- Mở từ nút `Chi tiết` hoặc menu `Xem chi tiết`, gọi API branch-scoped `GET /api/branches/{branchId}/staff/{userId}`.
- Có trạng thái loading `Đang tải...`, nút `Thử lại` khi lỗi, trap focus bàn phím, đóng bằng `Escape` (nhường cho modal con nếu đang mở dialog phía trên) và trả focus về nút mở khi đóng.
- Hiển thị Avatar 2 chữ cái đầu, tên màn hình, badge `Màn hình KDS`, badge trạng thái, 5 thông tin cốt lõi (Tên đăng nhập, Email, Điện thoại, Mã người dùng, Ngày tạo theo `vi-VN`), thông tin phân công chi nhánh (`Chi nhánh`, `Assignment Status`, `Assigned At`) và tuyệt đối không hiển thị mật khẩu/token.
- Footer có khung `Trạng thái tài khoản` gồm Switch (`Đang bật`/`Đã tắt`) và nút full-width (`Tạm khóa tài khoản` khi `ACTIVE`, `Kích hoạt lại` khi `INACTIVE`, hiển thị cảnh báo và vô hiệu hóa khi `BANNED`).

### 7.5 Edit KDS & Lock/Unlock (`EditBranchUserDialog.tsx`, `LockBranchUserDialog.tsx`)
- `EditBranchUserDialog` đối chiếu đúng DTO WF2-14: giữ `email` chỉ đọc; cho phép cập nhật `fullName`, `phone`, `avatar`, đổi vai trò ngang hàng `STAFF ↔ KDS` (chỉ `OWNER`) qua `PUT /api/branches/{branchId}/staff/{userId}`, và cập nhật `Trạng thái tài khoản` (`ACTIVE ↔ INACTIVE`) qua `PATCH /api/branches/{branchId}/staff/{userId}/status`. Nút `Lưu thay đổi` chỉ bật khi có thay đổi thực tế.
- Từ KDS Card hoặc Detail Sheet:
  - Chuyển `ACTIVE → INACTIVE` mở hộp thoại xác nhận `Tạm khóa tài khoản?` (`Hủy` / `Tạm khóa`).
  - Chuyển `INACTIVE → ACTIVE` gọi trực tiếp `PATCH .../status` với spinner cạnh Switch và Toast `Đã kích hoạt tài khoản.`.
  - Nếu API lỗi, giữ nguyên trạng thái cũ (không mutate lạc quan) và hiển thị thông báo lỗi.
- **Search / Role Filter / Status Filter / Statistics / RBAC:** Dùng chung thanh lọc phía trên cả Staff và KDS (`Mọi vai trò` / `Staff` / `KDS`, `Tất cả` / `Hoạt động` / `Tạm khóa`, search debounce `300ms`). Chọn `KDS` ẩn Staff và giữ nguyên thanh tìm kiếm/lọc; thẻ thống kê `MÀN HÌNH KDS` hiển thị tổng số KDS đang phân công (đã khử trùng lặp `userId`, loại trừ `REMOVED`) và số KDS `đang bật`.

---

## 8. Statistics

- Summary trong `BranchStaffPageClient` hiển thị 4 thẻ:
  1. **NHÂN VIÊN POS** (tổng `STAFF` đang phân công + ghi chú số đang hoạt động, icon `Users`, nền cam nhạt).
  2. **ĐANG HOẠT ĐỘNG** (số `STAFF` có `accountStatus === "ACTIVE"`, ghi chú `Tài khoản Staff`, icon `UserCheck`, nền xanh lá nhạt).
  3. **MÀN HÌNH KDS** (tổng `KDS` đang phân công — đã khử trùng lặp `userId` — + số `đang bật`, icon `Monitor`, nền tím nhạt).
  4. **QUẢN LÝ CHI NHÁNH** (số `MANAGER` đang phân công + trạng thái/tên quản lý, icon `Shield`, nền xám nhạt).
- Tính trực tiếp từ `loadBranchStats()` (duyệt toàn bộ trang `assignmentStatus=ACTIVE` với `limit=200`), không bao giờ cộng `REMOVED` và không bị sai lệch khi bảng Staff/KDS đang lọc hoặc phân trang. Request trang đầu của Summary được chia sẻ với bảng Staff/KDS khi đang lọc `assignmentStatus=ACTIVE`, không có tìm kiếm hay trạng thái tài khoản và dữ liệu summary chỉ có một trang. Các bộ lọc khác vẫn gọi endpoint theo query riêng để giữ đúng semantics phân trang từ Backend.

---

## 9. Search

- Ô tìm kiếm chung với placeholder `Tìm theo tên, email, SĐT...` và nút xóa nhanh (`X`).
- Debounce `300ms` để không gọi API theo từng ký tự.
- Khi từ khóa thay đổi, tự động reset `staffPage = 1` và `kdsPage = 1`.
- Gửi trực tiếp tham số `search` lên Backend (tìm kiếm không phân biệt hoa thường theo `fullName`, `email`, `phone`).

---

## 10. Filters

- Nằm ở thanh lọc chung phía trên cả hai khu vực Staff và KDS (`BranchStaffFilters`), không lặp lại và không biến mất khi chuyển sang vai trò `KDS`.
- **Vai trò:** `Mọi vai trò` (`ALL`) | `Staff` (`STAFF`) | `KDS` (`KDS`).
- **Trạng thái tài khoản (`accountStatus`):** `Tất cả` (`ALL`) | `Hoạt động` (`ACTIVE`) | `Tạm khóa` (`INACTIVE`, bám sát chính xác `User.status` của WF1).
- **Trạng thái phân công (`assignmentStatus`):** `Đang phân công` (`ACTIVE`, mặc định) | `Đã gỡ phân công` (`REMOVED`). Tách biệt hoàn toàn với `accountStatus`.

---

## 11. Pagination

- `TablePagination` hỗ trợ kích thước trang `10`, `20`, `50`.
- Hiển thị chính xác `Hiển thị X–Y / Z nhân viên` (hoặc `màn hình KDS`), nút `Trước`, `Trang A/B`, `Sau` dựa trên `pagination` từ Backend.
- Tự động reset về trang 1 khi đổi search, role filter, status filter, assignment filter, page size hoặc chuyển chi nhánh.

---

## 12. Create Account

- `AddBranchUserDialog` dùng chung cho `MANAGER`, `STAFF`, `KDS` (vai trò cố định theo nút mở, không cho chọn `OWNER`/`ADMIN`).
- Validate phía client khớp `BranchStaffRequest.Create`:
  - `fullName`: bắt buộc, trim không rỗng, tối đa 100 ký tự.
  - `email`: bắt buộc, định dạng email, tối đa 150 ký tự, chuẩn hóa lowercase.
  - `password`: bắt buộc theo WF2-14 (`6–72` ký tự và tối đa `72` byte UTF-8 theo giới hạn BCrypt), có nút ẩn/hiện mật khẩu, không lưu vào storage và không ghi log; thông báo rõ tài khoản gắn cờ `isFirstLogin`.
  - `phone`: tùy chọn, tối đa 20 ký tự, khớp regex số điện thoại Backend.
- Khi API trả lỗi (như `409 DUPLICATE_EMAIL`), giữ nguyên dữ liệu form và hiển thị thông báo lỗi đúng trường.

---

## 13. Assign Manager

- `AssignBranchManagerDialog` (chỉ `OWNER`) nạp ứng viên qua `GET /api/branches/{branchId}/staff/candidates?role=MANAGER` kèm tìm kiếm debounce `300ms`.
- Hiển thị avatar, họ tên, email, trạng thái `Hoạt động`; mục được chọn có viền Primary (`#C14618`) và nền nổi bật. Không yêu cầu nhập ObjectId thủ công.
- Gọi `PUT /api/branches/{branchId}/manager` với `{ managerId }`, xử lý đầy đủ `409`, `403`, `404`, lỗi mạng và làm mới Manager Card + Statistics khi thành công.

---

## 14. Edit Account

- `EditBranchUserDialog` đối chiếu đúng `BranchStaffRequest.Update`:
  - **Chỉ đọc:** `email`, và `role` đối với `MANAGER`.
  - **Cho phép chỉnh sửa:** `fullName`, `phone` (chuỗi rỗng xóa trường), `avatar` (chuỗi rỗng xóa trường), và đổi vai trò `STAFF ↔ KDS` (chỉ `OWNER`, không cho nâng lên `MANAGER`/`OWNER`/`ADMIN`).
  - Chỉ gửi các trường có thay đổi thực tế; vô hiệu hóa nút Lưu khi chưa thay đổi hoặc tài khoản đang `BANNED`.

---

## 15. Lock / Unlock

- Khi tắt Switch hoặc chọn `Tạm khóa tài khoản`: mở `LockBranchUserDialog` xác nhận (`Bạn có chắc chắn muốn tạm khóa tài khoản này?`), sau đó gọi `PATCH /api/branches/{branchId}/staff/{userId}/status` với `{ accountStatus: "INACTIVE" }`.
- Nếu Backend trả `409 MULTI_BRANCH_MANAGER_LOCK_REQUIRES_CONFIRMATION`, hiển thị cảnh báo đa chi nhánh rõ ràng cho phép chọn:
  - `Chỉ gỡ phân công chi nhánh này` (chuyển sang `RemoveAssignmentDialog`), hoặc
  - `Xác nhận khóa toàn nhà hàng` (gửi `{ accountStatus: "INACTIVE", confirmMultiBranch: true }`).
- Khi bật Switch / chọn `Kích hoạt lại` (chỉ cho `INACTIVE`): gọi trực tiếp `{ accountStatus: "ACTIVE" }`.
- Tài khoản `BANNED` (bị Super Admin khóa cứng): vô hiệu hóa Switch và các nút kích hoạt/chỉnh sửa, hiển thị nhãn `Bị khóa hệ thống`.

---

## 16. Remove Assignment

- `RemoveAssignmentDialog` gọi `DELETE /api/branches/{branchId}/staff/{userId}/assignment`.
- Giải thích rõ thao tác chỉ gỡ liên kết phân công tại chi nhánh hiện tại (`assignmentStatus = REMOVED`), giữ nguyên tài khoản WF1 và trạng thái hoạt động ở các chi nhánh khác (với Manager đa chi nhánh).
- Khi xem bộ lọc `Đã gỡ phân công`, nếu tài khoản vẫn `ACTIVE` và người dùng có quyền, menu hỗ trợ `Gán lại chi nhánh`.

---

## 17. Detail Sheet

- `BranchUserDetailSheet` trượt từ cạnh phải (full width trên `390px`), gọi `GET /api/branches/{branchId}/staff/{userId}` để lấy dữ liệu mới nhất.
- Gồm:
  - **Header:** Avatar lớn, họ tên, Role Badge, Account Status Badge, Assignment Status Badge (`Đã gỡ phân công` khi `assignmentStatus === "REMOVED"`), nút đóng.
  - **Thông tin tài khoản:** Tên đăng nhập (email), Email, Điện thoại, Mã người dùng, Ngày tạo, Trạng thái khởi tạo mật khẩu (`isFirstLogin`).
  - **Phân công chi nhánh:** Tên chi nhánh, Vai trò, Trạng thái phân công, Ngày phân công, Ngày gỡ phân công (nếu có).
  - **Footer (theo quyền):** Switch trạng thái, nút full-width `Tạm khóa tài khoản` / `Kích hoạt lại`, nút `Chỉnh sửa`, nút `Gỡ phân công khỏi chi nhánh`.
- Tuyệt đối không hiển thị password hash, JWT, refresh token hay dữ liệu bí mật.

---

## 18. Permissions

| Hành động | `OWNER` | `MANAGER` (đúng chi nhánh) | `STAFF` / `KDS` / `ADMIN` |
| --- | :---: | :---: | :---: |
| Truy cập trang Quản lý nhân sự chi nhánh | ✅ | ✅ | ❌ Bị chặn ở Router & Backend `403` |
| Xem Stats, Manager, Staff, KDS, Detail | ✅ | ✅ | ❌ |
| Tạo / Gán / Đổi / Sửa / Khóa / Gỡ `MANAGER` | ✅ | ❌ Ẩn trên UI & Backend `403` | ❌ |
| Tạo / Gán / Sửa / Khóa / Gỡ `STAFF` & `KDS` | ✅ | ✅ | ❌ |
| Tự khóa / Tự gỡ chính mình | ❌ Vô hiệu hóa & Backend `400` | ❌ Vô hiệu hóa & Backend `400` | ❌ |
| Sửa / Mở khóa tài khoản `BANNED` | ❌ Vô hiệu hóa & Backend `403` | ❌ Vô hiệu hóa & Backend `403` | ❌ |

---

## 19. Tenant Isolation

- Mọi request đều gắn `Authorization: Bearer <accessToken>` qua `authenticatedRequest` (không hardcode token).
- Không gửi `restaurantId` hay `ownerId` từ Frontend.
- `BranchDetailLayout` xác minh chi nhánh qua `GET /api/branches/{branchId}` và khớp `restaurantId` cho Owner; khi truy cập chi nhánh thuộc Tenant khác hoặc Manager ngoài chi nhánh, Backend trả `404 BRANCH_NOT_FOUND` và UI hiển thị màn hình lỗi an toàn.
- Khi phiên hết hạn (`401`), tự động kích hoạt `onExpired()` điều hướng về `/login` và quay lại đúng đường dẫn chi nhánh sau khi đăng nhập lại.

---

## 20. Responsive

Kiểm tra thiết kế cho 5 kích thước:
- **1440px / 1280px:** Stats 4 cột, Manager Card, thanh lọc ngang, bảng Staff 7 cột không tràn ngang, lưới KDS 2 cột, Detail Sheet `460px` bên phải.
- **1024px:** Stats 2 cột, bảng Staff có cuộn ngang an toàn trong khung bo góc, lưới KDS 2 cột.
- **768px:** Stats 2 cột, thanh lọc tự động wrap gọn gàng, dialog co giãn phù hợp Tablet.
- **390px:** Stats 1 cột, bảng Staff chuyển thành `BranchStaffMobileList` dạng thẻ (không tràn ngang), lưới KDS 1 cột, Dialog gần full-screen (`calc(100% - 16px)`), Detail Sheet `100vw`, các nút Switch dễ chạm.

---

## 21. Error Handling

- Các khu vực Stats/Manager, Staff Table và KDS Grid có trạng thái loading/error độc lập: lỗi một API không làm mất toàn bộ trang và luôn có nút `Thử lại`.
- Mọi mã lỗi WF2-14 (`DUPLICATE_EMAIL`, `USER_ALREADY_ASSIGNED`, `ASSIGNMENT_CONFLICT`, `ROLE_CONFLICT`, `ACCOUNT_INACTIVE`, `ACCOUNT_BANNED_BY_ADMIN`, `MULTI_BRANCH_MANAGER_LOCK_REQUIRES_CONFIRMATION`, `CANNOT_MODIFY_SELF`, `FORBIDDEN`, `BRANCH_NOT_FOUND`, `BRANCH_MUTATION_BUSY`, `SUBSCRIPTION_EXPIRED`...) đều được ánh xạ sang thông báo tiếng Việt rõ ràng trong `branchStaffService.ts`.
- Form tạo/sửa giữ nguyên dữ liệu người dùng đã nhập khi API thất bại.

---

## 22. Testing

- **Frontend Unit Tests (`admin-fe/tests/branchStaff.test.mjs`):**
  - Kiểm tra tổng hợp thống kê đa trang và phân biệt `accountStatus` vs `assignmentStatus`.
  - Kiểm tra ma trận quyền RBAC, chặn tự khóa/tự gỡ, chặn chỉnh sửa/kích hoạt `BANNED` và `REMOVED`.
  - Kiểm tra validation tạo mới (kể cả giới hạn `72` byte UTF-8 cho mật khẩu tiếng Việt).
  - Kiểm tra partial update và chống leo thang vai trò lên `MANAGER`.
  - Kiểm tra đầy đủ 9 endpoint WF2-14 (URL, query params, HTTP method, header `Authorization`, body) và ánh xạ mã lỗi `409`.
- **Frontend KDS Unit Tests (`admin-fe/tests/branchStaffKds.test.mjs`):**
  - Kiểm tra `extractKdsStationName` (ưu tiên `stationName`, tách tên trạm bếp dự phòng không sửa `fullName`, mặc định `Trạm bếp`).
  - Kiểm tra `computeBranchStaffStats` loại trừ `REMOVED` và khử trùng lặp `userId`.
  - Kiểm tra validation tạo KDS, RBAC cho `OWNER`/`MANAGER`/`STAFF`/`KDS`/`ADMIN`, bảo vệ `BANNED`/`REMOVED`/tự khóa.
  - Kiểm tra ánh xạ endpoint WF2-14 (không gọi `/api/users`), ánh xạ mã lỗi (`DUPLICATE_EMAIL`, `FORBIDDEN`, `ACCOUNT_BANNED_BY_ADMIN`, `BRANCH_NOT_FOUND`, lỗi mạng) và không lộ dữ liệu nhạy cảm.
- **Frontend Staff POS Action Tests (`admin-fe/tests/branchStaffPosActions.test.mjs`):**
  - Kiểm tra xem chi tiết Staff (`GET .../staff/{userId}`), định dạng hiển thị và không lộ mật khẩu/token.
  - Kiểm tra chỉnh sửa hồ sơ Staff (`PUT .../staff/{userId}`), quy tắc đổi vai trò `OWNER` vs `MANAGER`, không gửi `restaurantId`/`ownerId`.
  - Kiểm tra tạm khóa & kích hoạt lại (`PATCH .../status`), gỡ phân công (`DELETE .../assignment`) không xóa/khóa User và cập nhật thống kê chính xác.
  - Kiểm tra RBAC `OWNER`/`MANAGER`/`STAFF`/`KDS`/`ADMIN`, Tenant Isolation (`404 BRANCH_NOT_FOUND`), và khôi phục trạng thái khi API lỗi.
- **Frontend Regression Tests:** Toàn bộ **52/52 unit tests** trong `admin-fe/tests/` (`auth`, `branch`, `branchDetail`, `branchStaff`, `branchStaffKds`, `branchStaffPosActions`, `restaurantForm`, `roomTable`, `tableQr`, `tableStatus`).
- **Build Verification:** `tsc --noEmit && vite build` trong `admin-fe/` (đạt).
- **Backend Regression Tests:** `BranchStaffServiceTest`, `UserServiceTest` (và `BranchStaffIntegrationTest` khi có `mongod`).

---

## 23. Hướng dẫn chạy

### 1. Chạy Backend (Spring Boot — cổng `3800`)
```powershell
.\mvnw.cmd spring-boot:run
```
Swagger UI: `http://localhost:3800/swagger-ui/index.html`  
OpenAPI JSON: `http://localhost:3800/api-docs`

### 2. Chạy Admin Frontend (Vite — cổng `3001`)
```powershell
npm --prefix admin-fe run dev -- --port 3001
```
Truy cập: `http://localhost:3001` → Đăng nhập tài khoản `OWNER` hoặc `MANAGER` → **Chi Nhánh** → chọn chi nhánh → tab **Quản lý nhân sự** (`/{slug}/dashboard/branches/{branchId}/staff` hoặc `/branches/{branchId}/staff`).

### 3. Chạy Build & Tests
```powershell
npm --prefix admin-fe run build
npm --prefix admin-fe test
```
