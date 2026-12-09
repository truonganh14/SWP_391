# WF2-14 · API Quản Lý Nhân Sự Chi Nhánh (Manager, Staff, KDS)

Tài liệu kỹ thuật và hợp đồng API (API Contract) cho **WF2-14** trên nhánh `feature/wf2-restaurant-table`, phục vụ bàn giao trực tiếp cho **WF2-15 (Admin Frontend — Branch Staff Management)** và phối hợp liên luồng với **WF1 (Identity, Auth & RBAC)**.

- **Backend mặc định:** `http://localhost:3800`
- **Swagger UI:** `http://localhost:3800/swagger-ui/index.html` (nhóm tag **Branch Staff**)
- **OpenAPI JSON:** `http://localhost:3800/api-docs`
- **Trạng thái tài liệu R001d / BM03:** Không tìm thấy file đặc tả `R001d` hoặc `BM03` trong repository `SWP_391`. Các quy tắc nghiệp vụ được triển khai nhất quán với mã nguồn và tài liệu hiện hành (`User`, `Role`, `JwtAuthFilter`, `AuthService`, `TenantService`, `Branch`, `docs/TENANT_ISOLATION.md`, `docs/BRANCH_API.md`, `docs/BRANCH_DETAIL_FRONTEND.md`).

---

## 1. Kiến trúc & Ranh giới WF1 ↔ WF2

WF2-14 **không** tạo User Model thứ hai, **không** tạo Authentication thứ hai, và **không** tạo RBAC thứ hai:

| Thành phần | Chủ sở hữu | Vai trò trong WF2-14 |
| --- | --- | --- |
| `users` (`com.dineaura.user.User`) | **WF1** | Nguồn định danh duy nhất cho mọi tài khoản (`email` unique index, `password` BCrypt, `name`, `phone`, `avatar`, `role`, `status`, `isVerified`, `isFirstLogin`, `restaurantId`, `branchId`). |
| `UserService` | **WF1** | Thực hiện tạo tài khoản vận hành, hash mật khẩu BCrypt, cập nhật hồ sơ/vai trò cho phép, gán/gỡ `User.branchId` cho `STAFF`/`KDS`, và bật/tắt trạng thái tài khoản (`active` ↔ `inactive`). |
| `JwtAuthFilter`, `JwtService`, `AuthService`, `SecurityConfig` | **WF1** | Xác thực JWT, nạp lại `User` từ MongoDB trên mỗi request (khóa tài khoản có hiệu lực tức thì với JWT đang sống và `/auth/login`, `/auth/refresh`), kiểm tra `@PreAuthorize`. |
| `TenantService`, `TenantResolver`, `TenantAccessChecker` | **ID 4** | Xác minh `Restaurant → Branch` theo JWT principal từ MongoDB; mọi `ownerId`/`restaurantId` từ client đều bị bỏ qua. |
| `branches.managerIds` (`Branch`) | **WF2** | Nguồn chân lý (Single Source of Truth) cho phân công **Manager** (hỗ trợ **nhiều chi nhánh** cho một Manager, `User.branchId = null`). |
| `users.branchId` (`User`) | **WF1 / WF2** | Nguồn chân lý cho phân công **đơn chi nhánh** của **STAFF** và **KDS**. |
| `branch_staff_assignments` (`BranchStaffAssignment`) | **WF2** | Bảng metadata quan hệ phân công (`restaurantId`, `branchId`, `userId`, `role`, `status`: `ACTIVE`/`REMOVED`, `assignedAt`, `assignedBy`, `removedAt`, `removedBy`) với unique compound index `uq_branch_staff_assignment (restaurantId, branchId, userId)`. **Không** lưu mật khẩu, email hay trạng thái tài khoản. |

---

## 2. Quy tắc nghiệp vụ cốt lõi

1. **Vai trò vận hành hợp lệ:** Chỉ chấp nhận `MANAGER`, `STAFF`, `KDS`. Không bao giờ cho phép tạo, gán, sửa hoặc leo thang lên `OWNER` hay `ADMIN` qua API này.
2. **Phân công Manager vs Staff/KDS:**
   - **MANAGER:** Lưu trong `Branch.managerIds`, hỗ trợ quản lý nhiều chi nhánh trong cùng nhà hàng (`User.branchId` giữ `null`). Không ghi đè Manager khác của chi nhánh.
   - **STAFF / KDS:** Phân công đơn chi nhánh qua `User.branchId`. Nếu nhân sự đã thuộc chi nhánh khác, `POST .../assignment` trả `409 ASSIGNMENT_CONFLICT` (không ghi đè âm thầm) trừ khi gửi tường minh `transfer: true` bởi tác nhân có quyền trên cả hai chi nhánh.
3. **Tách biệt Gỡ phân công (`DELETE .../assignment`) và Khóa tài khoản (`PATCH .../status`):**
   - **Gỡ phân công** chỉ thu hồi liên kết với chi nhánh (`$pull` khỏi `Branch.managerIds` với Manager, `$unset User.branchId` với Staff/KDS) và ghi `assignmentStatus = REMOVED`. **Không xóa `User`**, **không khóa `User.status`**. Với Manager quản lý nhiều chi nhánh, gỡ ở chi nhánh A giữ nguyên phân công ở các chi nhánh khác.
   - **Khóa / Mở khóa tài khoản** chỉ thay đổi `User.status` (`active` ↔ `inactive`) thông qua WF1 `UserService`, **giữ nguyên** liên kết phân công chi nhánh để khi mở khóa có thể hoạt động lại ngay.
4. **Phân biệt trạng thái tài khoản theo WF1 (`User.status`):**
   - WF1 `User` (`com.dineaura.user.User`) chỉ định nghĩa đúng 3 trạng thái: `active`, `inactive`, `banned` (**không** có trạng thái `locked` riêng trong model).
   - Response chuẩn hóa `accountStatus` thành `ACTIVE`, `INACTIVE`, hoặc `BANNED` tương ứng 1-1 với `User.status`.
   - Query filter `?status=` / `?accountStatus=` chỉ chấp nhận đúng `ACTIVE`, `INACTIVE`, hoặc `BANNED` (khớp chính xác 1-1; **không** gộp `BANNED` vào `LOCKED`; gửi `LOCKED` trả `400 INVALID_STATUS`).
   - `PATCH .../status` chỉ chấp nhận `accountStatus: "ACTIVE" | "INACTIVE"` (hoặc `isActive: true | false`); gửi `LOCKED` hoặc `BANNED` trả `400 INVALID_STATUS`.
   - Tài khoản bị Super Admin khóa cứng (`BANNED`) được bảo vệ ở cả `BranchStaffService` lẫn truy vấn nguyên tử của `UserService`: **không thể** mở khóa, khóa đè, sửa hồ sơ hay phân công qua API WF2-14 (`403 ACCOUNT_BANNED_BY_ADMIN`).
5. **Chống leo thang đặc quyền (Role Escalation Policy):**
   - `POST .../staff`, `PUT .../staff/{userId}`, `POST .../assignment` không bao giờ cho phép gán hoặc đổi sang `OWNER`/`ADMIN` (`400 INVALID_ROLE`).
   - Chuyển đổi vai trò liên quan `MANAGER` (`STAFF`/`KDS` ↔ `MANAGER`) bị chặn ở cả `BranchStaffService` lẫn `UserService.updateOperationalAccountProfile()` (`409 ROLE_CONFLICT`).
   - Đổi vai trò ngang hàng `STAFF ↔ KDS` qua `PUT .../staff/{userId}` **chỉ cho phép `OWNER`** thực hiện; `MANAGER` không được đổi vai trò của bất kỳ nhân sự nào (`403 FORBIDDEN`) do chưa có tài liệu `BM03` xác nhận quyền đổi role cho Manager.
6. **Chống khóa nhầm phạm vi với Multi-Branch Manager:**
   - Khóa `User.status = inactive` có hiệu lực ở cấp tài khoản (toàn bộ chi nhánh Manager đang quản lý).
   - Khi `OWNER` gọi `PATCH /api/branches/{branchId}/staff/{managerId}/status` để khóa một `MANAGER` đang được phân công ở **nhiều hơn 1 chi nhánh**, hệ thống trả `409 MULTI_BRANCH_MANAGER_LOCK_REQUIRES_CONFIRMATION` trừ khi request gửi kèm `"confirmMultiBranch": true`. Nếu chỉ muốn thu hồi quyền ở chi nhánh hiện tại, dùng `DELETE /api/branches/{branchId}/staff/{managerId}/assignment`.
7. **Chính sách mật khẩu khởi tạo (`createOperationalAccount`):**
   - `password` là **bắt buộc** khi tạo tài khoản (`6–72` ký tự, tối đa `72` byte UTF-8 theo giới hạn BCrypt).
   - Hệ thống **không** tự sinh Temporary Password rồi bỏ mất (vì WF1 trên nhánh này chưa có dịch vụ gửi email mời / đặt lại mật khẩu), **không** trả mật khẩu plaintext trong response và **không** ghi mật khẩu vào log.
   - Mật khẩu được hash bằng `PasswordEncoder` (BCrypt) của WF1 và gắn cờ `isFirstLogin = true` để phối hợp với luồng đổi mật khẩu lần đầu của WF1.

---

## 3. Danh sách Endpoints

Mọi endpoint đều yêu cầu header `Authorization: Bearer <accessToken>`. Các request có body yêu cầu `Content-Type: application/json`.

| Method | Endpoint | Roles | Mục đích |
| --- | --- | --- | --- |
| `GET` | `/api/branches/{branchId}/staff` | `OWNER`, `MANAGER` (được gán) | Liệt kê nhân sự chi nhánh (lọc theo role, accountStatus, assignmentStatus, search, phân trang) |
| `GET` | `/api/branches/{branchId}/staff/candidates` | `OWNER`, `MANAGER` (được gán) | Liệt kê tài khoản vận hành đang `ACTIVE` cùng nhà hàng có thể phân công vào chi nhánh |
| `GET` | `/api/branches/{branchId}/staff/{userId}` | `OWNER`, `MANAGER` (được gán) | Xem chi tiết một nhân sự đang được phân công tại chi nhánh |
| `POST` | `/api/branches/{branchId}/staff` | `OWNER` (`MANAGER`/`STAFF`/`KDS`), `MANAGER` (`STAFF`/`KDS`) | Tạo tài khoản vận hành qua WF1 và phân công vào chi nhánh |
| `PUT` | `/api/branches/{branchId}/staff/{userId}` | `OWNER` (`MANAGER`/`STAFF`/`KDS`), `MANAGER` (`STAFF`/`KDS` — chỉ hồ sơ/chuyển chi nhánh quản lý) | Cập nhật hồ sơ; chỉ `OWNER` được đổi vai trò `STAFF ↔ KDS`; chuyển chi nhánh cho `STAFF`/`KDS` đang `ACTIVE` |
| `PUT` | `/api/branches/{branchId}/manager` | `OWNER` | Phân công một `MANAGER` hiện có (cùng nhà hàng, đang `ACTIVE`) vào chi nhánh |
| `POST` | `/api/branches/{branchId}/staff/{userId}/assignment` | `OWNER` (`MANAGER`/`STAFF`/`KDS`), `MANAGER` (`STAFF`/`KDS`) | Phân công (hoặc chuyển với `transfer=true`) một tài khoản hiện có vào chi nhánh |
| `DELETE` | `/api/branches/{branchId}/staff/{userId}/assignment` | `OWNER` (`MANAGER`/`STAFF`/`KDS`), `MANAGER` (`STAFF`/`KDS`) | Gỡ phân công khỏi chi nhánh (không xóa user, không khóa tài khoản) |
| `PATCH` | `/api/branches/{branchId}/staff/{userId}/status` | `OWNER` (`MANAGER`/`STAFF`/`KDS`), `MANAGER` (`STAFF`/`KDS`) | Khóa / mở khóa tài khoản (`ACTIVE` ↔ `INACTIVE`) theo chính sách WF1 |

> **Lưu ý tương thích:** Endpoint ID 6 cũ `POST /api/branches/managers` vẫn được giữ nguyên; cả hai cùng ghi vào `Branch.managerIds`.

---

## 4. Ma trận phân quyền (RBAC & Tenant Isolation)

| Hành động | `OWNER` | `MANAGER` (chi nhánh được gán) | `MANAGER` (chi nhánh khác) | `STAFF` / `KDS` / `ADMIN` | Tenant khác |
| --- | :---: | :---: | :---: | :---: | :---: |
| Xem danh sách / chi tiết nhân sự chi nhánh | ✅ | ✅ | ❌ `404 BRANCH_NOT_FOUND` | ❌ `403 FORBIDDEN` | ❌ `404 BRANCH_NOT_FOUND` |
| Xem ứng viên phân công (`candidates`) | ✅ (`MANAGER`/`STAFF`/`KDS`) | ✅ (`STAFF`/`KDS` chưa gán hoặc thuộc chi nhánh mình quản lý) | ❌ `404` | ❌ `403` | ❌ `404` |
| Tạo / gán / gỡ / sửa / khóa `MANAGER` | ✅ | ❌ `403 FORBIDDEN` | ❌ `404` / `403` | ❌ `403` | ❌ `404` |
| Tạo / gán / gỡ / sửa / khóa `STAFF` & `KDS` | ✅ | ✅ (trong phạm vi chi nhánh quản lý) | ❌ `404` / `403` | ❌ `403` | ❌ `404` |
| Tự gỡ phân công / tự khóa chính mình | ❌ `400 CANNOT_MODIFY_SELF` | ❌ `400 CANNOT_MODIFY_SELF` | — | ❌ `403` | — |
| Đổi vai trò ngang hàng `STAFF ↔ KDS` | ✅ | ❌ `403 FORBIDDEN` | ❌ `404` | ❌ `403` | ❌ `404` |
| Đổi vai trò sang/từ `MANAGER`, `OWNER`, `ADMIN` | ❌ `409 ROLE_CONFLICT` / `400 INVALID_ROLE` | ❌ `403` / `400` | — | ❌ `403` | — |

---

## 5. Chi tiết Request & Response Contract (Cho WF2-15)

### 5.1 Response DTO (`BranchStaffResponse`)

Không bao giờ trả `password`, `passwordHash`, hay token.

```json
{
  "userId": "6748762d9758a962e4dfbd90",
  "id": "6748762d9758a962e4dfbd90",
  "_id": "6748762d9758a962e4dfbd90",
  "fullName": "Nguyen Van A",
  "name": "Nguyen Van A",
  "email": "staff.a@dineaura.vn",
  "phone": "0901234567",
  "avatar": null,
  "role": "STAFF",
  "accountStatus": "ACTIVE",
  "assignmentStatus": "ACTIVE",
  "branchId": "6748762d9758a962e4dfbd81",
  "restaurantId": "6748762d9758a962e4dfbd80",
  "isVerified": true,
  "isFirstLogin": true,
  "assignedAt": "2026-12-08T07:00:00Z",
  "removedAt": null,
  "createdAt": "2026-12-08T07:00:00Z",
  "updatedAt": "2026-12-08T07:00:00Z"
}
```

- `accountStatus`: `ACTIVE` | `INACTIVE` | `BANNED`
- `assignmentStatus`: `ACTIVE` | `REMOVED` (và `UNASSIGNED` riêng trong `/staff/candidates` khi ứng viên chưa gán chi nhánh nào)

### 5.2 `GET /api/branches/{branchId}/staff`

**Query parameters:**
- `role`: `MANAGER` | `STAFF` | `KDS` (tùy chọn)
- `status` hoặc `accountStatus`: `ACTIVE` | `INACTIVE` | `BANNED` (tùy chọn, khớp 1-1 `User.status`; gửi `LOCKED` trả `400 INVALID_STATUS`; gửi cả 2 giá trị mâu thuẫn → `400 INVALID_REQUEST`)
- `assignmentStatus`: `ACTIVE` (mặc định) | `REMOVED` | `ALL`
- `search` hoặc `keyword`: tìm kiếm không phân biệt hoa thường theo `fullName`, `email`, `phone`
- `page`: mặc định `1`
- `limit`: mặc định `20`, tối đa `200`

**Response `200 OK`:**
```json
{
  "code": 200,
  "success": true,
  "message": "Success",
  "data": [ /* BranchStaffResponse[] */ ],
  "pagination": { "page": 1, "limit": 20, "total": 1, "totalPages": 1 },
  "total": 1
}
```

### 5.3 `GET /api/branches/{branchId}/staff/candidates`

**Query parameters:** `role`, `search` / `keyword`, `page`, `limit`.  
Chỉ trả tài khoản `accountStatus == ACTIVE` trong cùng nhà hàng chưa thuộc `{branchId}` (Manager không thể truyền `role=MANAGER` → `403 FORBIDDEN`).

### 5.4 `POST /api/branches/{branchId}/staff`

**Request body (`BranchStaffRequest.Create`):**
```json
{
  "fullName": "Nguyen Van A",
  "email": "staff.a@dineaura.vn",
  "password": "StaffPass123",
  "phone": "0901234567",
  "avatar": null,
  "role": "STAFF"
}
```

| Trường | Bắt buộc | Quy tắc kiểm tra |
| --- | :-: | --- |
| `fullName` (alias `name`) | Có | Chuỗi không trắng, tối đa 100 ký tự |
| `email` | Có | Email hợp lệ, tối đa 150 ký tự, chuẩn hóa lowercase + unique toàn hệ thống |
| `password` | **Có** | `6–72` ký tự, không trắng, tối đa `72` byte UTF-8 (`WRITE_ONLY`) |
| `phone` | Không | Tối đa 20 ký tự, định dạng số điện thoại (`\+?[0-9](?:[0-9 .()-]*[0-9])?`); bỏ qua hoặc `null` nếu không có |
| `avatar` | Không | Tối đa 500 ký tự |
| `role` | Có | `MANAGER`, `STAFF`, hoặc `KDS` |

**Response `201 Created`:** `{ code: 201, success: true, message: "Tao tai khoan nhan su thanh cong.", data: BranchStaffResponse }`

### 5.5 `PUT /api/branches/{branchId}/staff/{userId}`

**Request body (`BranchStaffRequest.Update`):** Cần ít nhất 1 trường khác `null`.
```json
{
  "fullName": "Nguyen Van B",
  "phone": "0912345678",
  "avatar": "",
  "role": "KDS",
  "targetBranchId": "6748762d9758a962e4dfbd82"
}
```
- `phone: ""` hoặc `avatar: ""` xóa trường tương ứng (`$unset`).
- `role`: chỉ `OWNER` được đổi ngang hàng giữa `STAFF ↔ KDS`; `MANAGER` đổi vai trò trả `403 FORBIDDEN`; mọi chuyển đổi liên quan `MANAGER`/`OWNER`/`ADMIN` bị chặn.
- `targetBranchId`: chỉ áp dụng cho `STAFF`/`KDS` đang `ACTIVE`; đích phải nằm trong phạm vi truy cập của tác nhân.
- Thực thi hồ sơ + vai trò + chuyển chi nhánh trong **một lệnh `findAndModify` nguyên tử duy nhất** trên `User`.

### 5.6 `PUT /api/branches/{branchId}/manager`

**Request body (`BranchStaffRequest.AssignManager`):**
```json
{ "managerId": "6748762d9758a962e4dfbd90" }
```
(Hỗ trợ alias `"userId"`). Chỉ `OWNER`. Trả `200 OK` hoặc `409 USER_ALREADY_ASSIGNED` / `409 ROLE_CONFLICT` / `409 ACCOUNT_INACTIVE` / `403 ACCOUNT_BANNED_BY_ADMIN`.

### 5.7 `POST /api/branches/{branchId}/staff/{userId}/assignment`

**Request body (`BranchStaffRequest.AssignStaff`, tùy chọn):**
```json
{ "role": "STAFF", "transfer": false }
```
- Nếu `role` được gửi phải khớp WF1 `User.role` (sai → `409 ROLE_CONFLICT`).
- Với `STAFF`/`KDS` đang thuộc chi nhánh khác: `transfer: false` (hoặc bỏ qua) → `409 ASSIGNMENT_CONFLICT`; `transfer: true` → chuyển chi nhánh nguyên tử (Manager chỉ được chuyển từ chi nhánh mình cũng quản lý).

### 5.8 `DELETE /api/branches/{branchId}/staff/{userId}/assignment`

Không cần body. Trả `200 OK` với `assignmentStatus: "REMOVED"`, `removedAt != null`, và `accountStatus` giữ nguyên.

### 5.9 `PATCH /api/branches/{branchId}/staff/{userId}/status`

**Request body (`BranchStaffRequest.StatusUpdate`):**
```json
{
  "accountStatus": "INACTIVE",
  "confirmMultiBranch": false
}
```
- Chấp nhận `accountStatus` (alias `status`: chỉ `ACTIVE` hoặc `INACTIVE`) và/hoặc `isActive` (`true`/`false`). Gửi `LOCKED` hoặc `BANNED` → `400 INVALID_STATUS`. Nếu gửi cả hai nhưng mâu thuẫn → `400 INVALID_REQUEST`.
- `confirmMultiBranch` (`boolean`, tùy chọn): bắt buộc `true` khi khóa (`INACTIVE`/`isActive: false`) một `MANAGER` đang quản lý hơn 1 chi nhánh.

---

## 6. Tính nhất quán dữ liệu trên MongoDB Standalone

Hệ thống **không** giả định MongoDB standalone hỗ trợ multi-document transactions. Tính nhất quán được đảm bảo bởi:

1. **Khóa tuần tự theo nhà hàng (`BranchMutationLock`):** Mọi thao tác ghi (`create`, `update`, `assignManager`, `assignStaff`, `removeAssignment`, `updateAccountStatus`) lấy lease trên `branch_mutation_locks` theo `restaurantId` và gọi `lease.checkpoint()` trước bước ghi quyết định.
2. **Thao tác đơn document nguyên tử (Single-Document Atomicity):**
   - Tạo `STAFF`/`KDS`: 1 lệnh `insert` chứa sẵn `restaurantId` và `branchId`.
   - Sửa hồ sơ + đổi `STAFF ↔ KDS` + chuyển chi nhánh (`update`): gộp vào **1 lệnh `findAndModify` duy nhất** có đầy đủ điều kiện phạm vi (`id`, `restaurantId`, `role`, `branchId`, `status`).
   - Gán / gỡ `MANAGER`: 1 lệnh `updateFirst` có điều kiện (`$addToSet` / `$pull` trên `Branch.managerIds`).
   - Gán / chuyển / gỡ `STAFF`/`KDS`: 1 lệnh `findAndModify` có điều kiện `expectedCurrentBranchId` và `status == active`.
   - Khóa / mở khóa: 1 lệnh `findAndModify` loại trừ `status == banned` (case-insensitive).
3. **Bù trừ tường minh (Explicit Compensation) cho mọi luồng đa bước trên MongoDB Standalone:**
   - **Create `MANAGER`:** Nếu gắn `Branch.managerIds` hoặc ghi `BranchStaffAssignment` thất bại (sau 1 lần retry `DuplicateKeyException`) → bù trừ `$pull Branch.managerIds` + `userService.rollbackUnassignedNewManager(...)` rồi ném lỗi (`503 DATABASE_UNAVAILABLE`).
   - **Create `STAFF`/`KDS`:** Nếu ghi `BranchStaffAssignment` thất bại → bù trừ `userService.rollbackNewlyCreatedOperationalUser(...)` rồi ném lỗi.
   - **Assign `MANAGER`:** Nếu ghi `BranchStaffAssignment` thất bại → bù trừ `$pull Branch.managerIds` rồi ném lỗi.
   - **Assign `STAFF`/`KDS` (mới):** Nếu ghi `BranchStaffAssignment` thất bại → bù trừ `userService.clearSingleBranch(...)` rồi ném lỗi.
   - **Transfer Branch (`assignStaff` với `transfer=true` hoặc `update` với `targetBranchId`):** Lưu snapshot trạng thái cũ trước khi ghi; nếu `markAssignmentRemoved(oldBranch)` hoặc `upsertActiveAssignment(newBranch)` thất bại → khôi phục `BranchStaffAssignment` chi nhánh cũ về `ACTIVE` (nếu đã đánh dấu `REMOVED`) và khôi phục `User` về chi nhánh/hồ sơ/vai trò cũ (`restoreOperationalAccountSnapshot` / `assignSingleBranch`) rồi ném lỗi.
   - **Update đổi vai trò `STAFF ↔ KDS` không chuyển chi nhánh:** Nếu đồng bộ `BranchStaffAssignment.role` thất bại → khôi phục snapshot `User` cũ rồi ném lỗi.
   - **Remove Assignment:** Nếu `markAssignmentRemoved` thất bại → bù trừ gắn lại `Branch.managerIds` (với `MANAGER`) hoặc `User.branchId` (với `STAFF`/`KDS`) rồi ném lỗi.
   - **Update Account Status:** Chỉ ghi 1 document duy nhất (`users.status`), nguyên tử tuyệt đối, không cần bù trừ đa bảng.
4. **Lớp tự phục hồi khi đọc (Read-side Self-Healing):** Trong trường hợp hiếm gặp JVM dừng đột ngột giữa lúc bù trừ, các luồng đọc (`list`, `getDetail`, `TenantResolver`) luôn lấy `Branch.managerIds` và `User.branchId` làm nguồn chân lý cho quyền truy cập thực tế và chỉ sử dụng `assignedAt` từ metadata `branch_staff_assignments` khi `status == ACTIVE` (không bao giờ đọc nhầm bản ghi `REMOVED` cũ).

---

## 7. Bảng mã lỗi (Error Codes)

| HTTP | `errorCode` | Tình huống |
| --- | --- | --- |
| `400` | `BAD_REQUEST` | JSON lỗi cú pháp hoặc sai kiểu dữ liệu (StrictText / StrictBoolean) |
| `400` | `VALIDATION_ERROR` | Thiếu trường bắt buộc (`password`, `email`, `fullName`, `role`...) hoặc sai định dạng |
| `400` | `PASSWORD_REQUIRED` / `INVALID_PASSWORD` | Mật khẩu khởi tạo rỗng hoặc ngoài khoảng `6` ký tự – `72` byte UTF-8 |
| `400` | `INVALID_ID` | `branchId`, `userId`, `managerId`, `targetBranchId` không phải ObjectId 24 hex |
| `400` | `INVALID_ROLE` | Vai trò không thuộc `{MANAGER, STAFF, KDS}` |
| `400` | `INVALID_STATUS` | Trạng thái lọc hoặc trạng thái mục tiêu không hợp lệ |
| `400` | `INVALID_REQUEST` | Thiếu trường cập nhật, tham số alias mâu thuẫn (`status` vs `accountStatus`, `accountStatus` vs `isActive`) |
| `400` | `CANNOT_MODIFY_SELF` | Tự gỡ phân công hoặc tự khóa/mở khóa chính mình |
| `401` | `NOT_LOGGED_IN`, `INVALID_TOKEN`, `TOKEN_EXPIRED`, `USER_NOT_FOUND` | Thiếu, sai hoặc hết hạn JWT |
| `403` | `FORBIDDEN` | Không đủ vai trò (`MANAGER` thao tác lên `MANAGER` hoặc chi nhánh ngoài phạm vi; `STAFF`/`KDS`/`ADMIN` gọi API) |
| `403` | `ACCOUNT_BANNED` | Tài khoản gọi API đã bị khóa (`inactive`/`banned`) — do WF1 `JwtAuthFilter` chặn |
| `403` | `ACCOUNT_BANNED_BY_ADMIN` | Cố sửa, phân công, khóa hoặc mở khóa tài khoản đang bị Super Admin `BANNED` |
| `404` | `BRANCH_NOT_FOUND` | Chi nhánh không tồn tại, đã xóa mềm hoặc ngoài phạm vi tenant/phân công |
| `404` | `RESTAURANT_NOT_FOUND` | Không tìm thấy nhà hàng |
| `404` | `USER_NOT_FOUND` | Không tìm thấy nhân sự trong phạm vi nhà hàng/chi nhánh |
| `404` | `ASSIGNMENT_NOT_FOUND` | Nhân sự không có phân công hiện tại tại chi nhánh khi gọi gỡ phân công |
| `409` | `DUPLICATE_EMAIL` | Email đã tồn tại trong hệ thống (không phân biệt hoa thường, toàn cục) |
| `409` | `USER_ALREADY_ASSIGNED` | Nhân sự hoặc Manager đã được phân công tại chi nhánh này |
| `409` | `ASSIGNMENT_CONFLICT` | `STAFF`/`KDS` đang thuộc chi nhánh khác (thiếu `transfer=true`) hoặc trạng thái thay đổi đồng thời |
| `409` | `ROLE_CONFLICT` | Sai vai trò đích (ví dụ gán `STAFF` qua endpoint `manager`, hoặc leo thang/hạ cấp liên quan `MANAGER`) |
| `409` | `ACCOUNT_INACTIVE` | Cố phân công hoặc chuyển chi nhánh một tài khoản đang `INACTIVE` |
| `409` | `MULTI_BRANCH_MANAGER_LOCK_REQUIRES_CONFIRMATION` | Khóa `MANAGER` đang quản lý nhiều chi nhánh mà thiếu `confirmMultiBranch: true` |
| `409` | `RESTAURANT_INACTIVE`, `SUBSCRIPTION_EXPIRED`, `SUBSCRIPTION_NOT_FOUND`, `BRANCH_MUTATION_BUSY` | Trạng thái nhà hàng, gói dịch vụ hoặc khóa đồng thời đang bận |
| `503` | `DATABASE_UNAVAILABLE` | MongoDB tạm thời không khả dụng |

---

## 8. Điểm cần phối hợp với WF1

1. **Email mời & Temporary Password tự sinh:** Hiện WF1 chưa có SMTP/Email service và chưa có luồng invite-token / forgot-password. Do đó WF2-14 yêu cầu mật khẩu khởi tạo tường minh (không tự sinh mật khẩu rồi làm mất). Khi WF1 bổ sung dịch vụ gửi email mời / đặt lại mật khẩu, hai bên có thể mở rộng `UserService.createOperationalAccount` sang luồng invite token an toàn.
2. **Buộc đổi mật khẩu lần đầu (`isFirstLogin`):** WF2-14 luôn đặt `isFirstLogin = true` cho tài khoản mới tạo và WF1 `/auth/login` đã trả trường `isFirstLogin`. Cần WF1 hoàn thiện endpoint đổi mật khẩu lần đầu (ví dụ `POST /auth/change-password`) và chính sách ép đổi nếu yêu cầu nghiệp vụ R001d quy định.
3. **Phân biệt `INACTIVE` vs `LOCKED` vs `BANNED`:** WF1 `User` model hiện chỉ có `active`, `inactive`, `banned` (chưa có trường/giá trị `locked` riêng). WF2-14 phản ánh đúng 3 giá trị này và từ chối `LOCKED` (`400 INVALID_STATUS`) thay vì gộp `BANNED` vào `LOCKED`. **Lưu ý bàn giao WF2-15:** Nếu frontend `admin-fe` đang dùng bộ lọc `LOCKED`, cần cập nhật sang lọc riêng `INACTIVE` và `BANNED` theo đúng contract WF1. Ngoài ra, `AuthService` và `JwtAuthFilter` hiện cùng trả `403 ACCOUNT_BANNED` cho mọi `!user.accountActive()` — WF2 giữ nguyên không sửa `AuthService`/`JwtAuthFilter`.
4. **Quyền đổi vai trò của Manager (BM03 chưa có trong repo):** Do chưa có đặc tả `BM03` xác nhận liệu `MANAGER` có được chuyển `STAFF ↔ KDS` hay không, WF2-14 đang áp dụng nguyên tắc an toàn tối thiểu (chỉ `OWNER` được chuyển `STAFF ↔ KDS`; `MANAGER` nhận `403 FORBIDDEN`).
5. **Hạn mức nhân sự theo gói (nếu có trong BM03):** Hiện bảng `subscriptions` chỉ có `numberOfBranch` và `allowedRightKeys` (`manage_branch`). Nếu BM03 có giới hạn số lượng nhân sự theo gói, cần WF1/Subscription bổ sung trường quota chuẩn.
6. **Audit Log:** Hiện hệ thống chưa có module Audit Log dùng chung. `BranchStaffAssignment` đã lưu `assignedBy`/`assignedAt`/`removedBy`/`removedAt`; khi WF1 bổ sung Audit Log tập trung, có thể gắn hook ghi sự kiện tạo/sửa/khóa/phân công nhân sự.

---

## 9. Kiểm thử

```powershell
$env:DINEAURA_TEST_MONGOD = 'C:\path\to\mongod.exe'
.\mvnw.cmd test "-Dtest=BranchStaffServiceTest,UserServiceTest,BranchStaffIntegrationTest"
```

- `BranchStaffIntegrationTest` tự khởi chạy tiến trình `mongod` độc lập trên cổng ngẫu nhiên với database kiểm thử riêng `dineaura_branch_staff_test` (không chạm dữ liệu thật hay Atlas).
- Bao phủ: danh sách/lọc/tìm kiếm, tạo Manager/Staff/KDS, từ chối thiếu mật khẩu, kiểm tra đăng nhập WF1 `/auth/login`, trùng email cùng/khác tenant, phân công đa chi nhánh cho Manager, chuyển chi nhánh, tách biệt gỡ phân công vs khóa tài khoản, bảo vệ `BANNED` của Super Admin, xác nhận khóa multi-branch Manager, JWT thiếu/hết hạn, RBAC đầy đủ, Tenant Isolation, đồng thời (race conditions) và OpenAPI `/api-docs`.
