# RFC-004: Mua gói online, lịch sử thanh toán gói và Landing page (WF1)

| Mục | Nội dung |
|---|---|
| Trạng thái | **Đã chọn phương án A** (2026-12-14): làm yêu cầu mua/gia hạn + ADMIN duyệt + lịch sử kích hoạt (SPEC WF1 v1.3.0, BR1-17 → BR1-22; mã BR trong RFC lệch 1 so với spec vì BR1-16 đã dùng cho `GET /api/plans`). **Không làm** landing page và tự động gia hạn. Chờ trưởng nhóm xác nhận chữ ký |
| Ngày | 2026-12-14 |
| Người đề xuất | Phụ trách WF1 |
| Xin ngoại lệ | [`system-arch.md` mục 2.2](../global/system-arch.md): "Thanh toán gói dịch vụ online: ADMIN kích hoạt gói thủ công"; mục 2.3: "Thêm tính năng ở mục 2.2 phải hỏi người phụ trách" |
| Liên quan | `specs/wf1-auth/SPEC.md`, bảng việc WF1 (mục 16, 22, 23, 24) |

## 1. Bối cảnh

Bảng việc của WF1 có 4 đầu việc mà spec hiện hành **không có**:

| # | Việc (Sprint 3) | Đối chiếu với spec |
|---|---|---|
| 16 | API và trang lịch sử thanh toán gói dịch vụ | Chưa có. Chỉ có `POST /api/admin/restaurants/{id}/plan` (kích hoạt/gia hạn thủ công), không lưu giao dịch |
| 22 | Landing page | Không nằm trong phạm vi 2.1 lẫn 2.2 |
| 23 | API mua gói online, kích hoạt và gia hạn | **Ngoài phạm vi 2.2** |
| 24 | Trang xem và mua gói dịch vụ | **Ngoài phạm vi 2.2** (phần "xem gói" thì không cấm) |

Lý do bị loại ở 2.2 là demo đồ án chưa cần nhận tiền thật cho gói, và WF5 đã tốn công cho thanh toán bữa ăn. Các thành viên nay muốn đưa lại để luồng SaaS đầy đủ hơn. Việc này đổi hợp đồng, nên cần quyết định có chủ ý thay vì thêm lặng lẽ.

## 2. Phương án

| | A. Giữ nguyên 2.2, làm phần nhẹ | B. Mua gói online đầy đủ |
|---|---|---|
| Mục 16 | Lịch sử **kích hoạt gói** do ADMIN ghi (ai, khi nào, gói nào, số tháng, số tiền ghi nhận) | Lịch sử giao dịch thanh toán gói |
| Mục 22 | Landing page tĩnh | Như A |
| Mục 23 | Owner **gửi yêu cầu** mua/gia hạn gói; ADMIN duyệt và kích hoạt (thanh toán ngoài hệ thống, vd chuyển khoản) | Owner thanh toán online (VietQR/Casso), hệ thống tự kích hoạt khi nhận tiền |
| Mục 24 | Trang xem gói, nút "Yêu cầu mua" | Trang xem gói, thanh toán, theo dõi trạng thái |
| Đổi 2.2 | Không phải bỏ dòng "Thanh toán gói online"; thêm tính năng "yêu cầu mua gói" vào 2.1 | Phải **bỏ** dòng đó khỏi 2.2 |
| Rủi ro | Thấp, không đụng tiền thật | Cao: webhook, chống trả trùng, hoàn tiền, trùng với `payment/` của WF5 |
| Ước lượng | Nhỏ: 1 collection, 4 API, 3 trang | Lớn: thêm máy trạng thái thanh toán và test tích hợp |

**Đề xuất: phương án A.** Đủ để demo luồng "Owner chọn gói → ADMIN duyệt → hệ thống kích hoạt → có lịch sử", đúng tinh thần 2.2 (ADMIN kích hoạt thủ công) mà vẫn có đủ 4 đầu việc ở mức chấp nhận được. Phương án B chỉ nên làm nếu hội đồng yêu cầu thanh toán thật cho gói.

Nhánh cũ `feature/wf1-account-admin` đã có code mua gói (`PlanRegistration`, `PlanPayment`, `PlanPaymentService`…) theo kiểu phương án B. **Không merge nguyên nhánh đó** (trùng package với `main`, không chạy được); chỉ tham khảo logic.

## 3. Nội dung đề xuất cho SPEC WF1 (nếu duyệt phương án A)

### 3.1 API mới

| Method | Đường dẫn | Quyền | Chức năng |
|---|---|---|---|
| GET | `/api/plans` | O (và công khai cho landing) | Xem danh sách gói đang bán (chỉ `isActive`) |
| POST | `/api/owner/plan-requests` | O | Gửi yêu cầu mua/gia hạn gói cho nhà hàng của mình |
| GET | `/api/owner/plan-requests` | O | Lịch sử yêu cầu và kích hoạt của nhà hàng mình |
| GET | `/api/admin/plan-requests` | A | Danh sách yêu cầu, lọc theo trạng thái / nhà hàng |
| POST | `/api/admin/plan-requests/{id}/approve` | A | Duyệt: kích hoạt/gia hạn gói và đóng yêu cầu |
| POST | `/api/admin/plan-requests/{id}/reject` | A | Từ chối, kèm lý do |
| GET | `/api/admin/plan-history` | A | Lịch sử kích hoạt gói toàn hệ thống (mục 16) |

`POST /api/admin/restaurants/{id}/plan` (đã có) cũng phải ghi một dòng lịch sử.

### 3.2 Yêu cầu (EARS)

- **BR1-16 [E]:** WHEN OWNER gửi yêu cầu mua gói, THE hệ thống SHALL lưu yêu cầu `PENDING` gắn với nhà hàng của OWNER; mỗi nhà hàng chỉ có **một** yêu cầu `PENDING` tại một thời điểm (trùng trả `PLAN_REQUEST_PENDING`, 409).
- **BR1-17 [X]:** IF gói được chọn không tồn tại hoặc `isActive = false`, THEN THE hệ thống SHALL trả `PLAN_NOT_AVAILABLE` (404).
- **BR1-18 [E]:** WHEN ADMIN duyệt yêu cầu, THE hệ thống SHALL kích hoạt gói bằng đúng quy tắc của `POST /api/admin/restaurants/{id}/plan` (gói còn hạn thì cộng dồn thời gian) và đặt yêu cầu thành `APPROVED`.
- **BR1-19 [X]:** IF yêu cầu không còn `PENDING`, THEN THE hệ thống SHALL từ chối duyệt/từ chối lần nữa bằng `PLAN_REQUEST_CLOSED` (409), để hai ADMIN bấm cùng lúc không cộng thời gian hai lần.
- **BR1-20 [U]:** THE hệ thống SHALL lưu mỗi lần kích hoạt gói (thủ công hoặc qua duyệt yêu cầu) một dòng lịch sử gồm: nhà hàng, gói (ảnh chụp tên, giá, số tháng), ADMIN thực hiện, thời điểm, hạn mới.
- **BR1-21 [X]:** IF OWNER truy vấn lịch sử, THEN THE hệ thống SHALL chỉ trả dữ liệu của nhà hàng mình; yêu cầu của nhà hàng khác trả 404 (ADR-002).
- **BR1-22 [U]:** THE landing page SHALL là trang công khai không cần đăng nhập, hiển thị giới thiệu sản phẩm, bảng gói (từ `GET /api/plans`) và nút Đăng ký / Đăng nhập.

### 3.3 Dữ liệu (mục 8 của `system-arch.md`)

| Collection | Trường chính | Ràng buộc |
|---|---|---|
| `plan_requests` | `restaurantId`, `planId`, `planSnapshot` (tên, giá, số tháng, số chi nhánh), `status` (`PENDING`/`APPROVED`/`REJECTED`), `requestedBy`, `note`, `decidedBy`, `decidedAt`, `rejectReason` | Duy nhất một `PENDING` mỗi `restaurantId` (partial unique index) |
| `plan_activations` | `restaurantId`, `planSnapshot`, `activatedBy`, `source` (`MANUAL`/`REQUEST`), `requestId`, `previousExpireTime`, `newExpireTime` | Chỉ thêm, không sửa, không xoá |

### 3.4 Phân quyền (mục 7)

Thêm 3 nhóm đường dẫn: `/api/owner/plan-requests/**` (OWNER), `/api/admin/plan-requests/**` và `/api/admin/plan-history` (ADMIN), `GET /api/plans` (công khai). Không thêm vai trò mới.

### 3.5 Giao diện admin-fe / trang công khai

- OWNER: trang **Gói dịch vụ** (xem gói hiện tại, hạn, các gói khác, nút Yêu cầu mua, lịch sử yêu cầu).
- ADMIN: trang **Yêu cầu gói** (duyệt/từ chối) và tab **Lịch sử kích hoạt** trong trang Gói.
- Landing page: route công khai `/` ngoài khu đăng nhập của admin-fe (không tạo dự án thứ ba). Thêm vào `roleAccess.ts` như trang công khai.

## 4. Nghiệm thu đề xuất

- **AC1-6** (BR1-16, BR1-18): **Given** OWNER chưa có yêu cầu nào, **When** gửi yêu cầu gói Pro rồi ADMIN duyệt, **Then** nhà hàng có gói Pro với hạn đúng và lịch sử có 1 dòng `REQUEST`.
- **AC1-7** (BR1-19): **Given** yêu cầu đã `APPROVED`, **When** ADMIN bấm duyệt lần nữa, **Then** nhận 409 và hạn gói không đổi.
- **AC1-8** (BR1-21): **Given** hai OWNER của hai nhà hàng, **When** OWNER A gọi lịch sử, **Then** không thấy dòng nào của B.
- **AC1-9** ✋ (BR1-22): mở `/` khi chưa đăng nhập thấy bảng gói và nút Đăng nhập.

## 5. Tác động và cách làm nếu được duyệt

1. Sửa `system-arch.md`: mục 2.1 (WF1 thêm "yêu cầu mua gói, lịch sử kích hoạt, landing"), mục 7, mục 8; giữ nguyên dòng 2.2 "Thanh toán gói online" (vì đây là phương án A). Phiên bản WF1 tăng **MINOR** (1.2.0) vì chỉ thêm.
2. Mã lỗi mới thêm vào Phụ lục A: `PLAN_REQUEST_PENDING`, `PLAN_NOT_AVAILABLE`, `PLAN_REQUEST_CLOSED`.
3. Việc (TASKS.md): T104 API + test đơn vị; T105 admin-fe trang OWNER/ADMIN; T106 landing; T107 ghi lịch sử ở API kích hoạt thủ công.
4. Không thêm thư viện mới.
5. Phương án A **không cần** thêm bước xin ngoại lệ constitution; nếu chọn B thì cần RFC riêng về xử lý tiền (idempotency, webhook) và duyệt của phụ trách WF5.

## 6. Quyết định cần có

| Câu hỏi | Người quyết |
|---|---|
| Chọn phương án A hay B? | Trưởng nhóm (Trường Anh) |
| Có cho landing page vào phạm vi WF1 không? | Trưởng nhóm |
| Ghi tên người phụ trách WF1 vào spec | Nhóm |

## 7. Chữ ký

| Vai trò | Người | Quyết định / ngày |
|---|---|---|
| Phụ trách WF1 | | |
| Trưởng nhóm | Trường Anh | |
