# CONSTITUTION: LUẬT BẤT BIẾN CỦA DINEAURA

| Mục | Nội dung |
|---|---|
| Phiên bản | 1.0.0 |
| Trạng thái | DRAFT, duyệt cùng [`system-arch.md`](system-arch.md) (mục 16) |
| Chủ sở hữu | Trưởng nhóm (Trường Anh) |
| Áp dụng cho | Mọi code, spec, PR của backend, `admin-fe`, `customer-fe`, kể cả code do AI sinh |

Constitution là luật **đứng trên** mọi spec tính năng. Spec, kế hoạch hay code mâu thuẫn với file này thì file này thắng. Muốn đổi luật thì làm theo mục 5.

## 1. Lớp 1: Luật cứng (vi phạm là không merge)

| Mã | Luật | Cách kiểm |
|---|---|---|
| SEC-01 | THE code SHALL NOT chứa mật khẩu, khoá API, JWT secret, App password, chuỗi kết nối DB có mật khẩu. Giá trị thật chỉ nằm trong biến môi trường; file mẫu (`.env.example`) để trống | Review PR, `git diff` trước khi commit |
| SEC-02 | THE mật khẩu người dùng SHALL được băm bằng bcrypt; OTP lưu dạng băm | `UserServiceTest` |
| SEC-03 | THE mọi API trừ nhóm công khai (`/auth/**`, vào bàn của khách, webhook Casso có chữ ký) SHALL có `@PreAuthorize` theo bảng phân quyền `system-arch.md` mục 7 | `Wf3MenuApiIntegrationTest#allWf3ControllersDeclarePreAuthorizeGuards`, review |
| SEC-04 | THE mọi truy vấn dữ liệu của nhân viên SHALL lọc theo nhà hàng / chi nhánh lấy từ DB, không tin `restaurantId`/`branchId` gửi từ client hay claim trong JWT | `TenantIsolationIntegrationTest` |
| SEC-05 | THE phản hồi lỗi SHALL NOT chứa stack trace, câu SQL/Mongo, hay thông tin driver | `GlobalExceptionHandlerTest` |
| SEC-06 | THE khoá Casso và số tài khoản đầy đủ SHALL NOT xuất hiện trong log hay phản hồi API (ngoài số tài khoản nhận tiền cho khách chuyển khoản) | `CassoTokenEncryptionServiceTest`, `GuestTokenServiceTest` |
| DATA-01 | THE chi nhánh, bàn, món, đơn SHALL được xoá mềm (`isDeleted`, `isActive`, `endedAt`); không xoá cứng bản ghi đã có đơn | Review |
| DATA-02 | THE giá, tên, thuế của món trong đơn SHALL là ảnh chụp lúc đặt (SPEC INV-3) | `OrderRulesTest` |
| PAY-01 | THE mỗi phiên bàn SHALL có tối đa một payment thành công; mọi đường thanh toán đi qua `PaymentLifecycleService` | `PaymentLifecycleServiceTest` |

## 2. Lớp 2: Ràng buộc kiến trúc (muốn khác phải được trưởng nhóm duyệt)

| Mã | Luật |
|---|---|
| ARCH-01 | Phân tầng `Controller → Service → Repository/MongoTemplate`. Controller không gọi thẳng repository; service không phụ thuộc controller (kiểm bằng `MenuArchitectureLayeringTest` cho WF3) |
| ARCH-02 | Mọi phản hồi REST dùng khung `ApiResponse` (`code`, `success`, `message`, `data`, `errorCode`); lỗi nghiệp vụ ném `ApiException` với `errorCode` IN_HOA |
| ARCH-03 | Sự kiện đơn hàng chỉ phát qua `OrderEvents.send`; trạng thái bàn chỉ phát sau khi ghi DB thành công |
| ARCH-04 | Luật trạng thái món nằm ở `OrderItemStatus.canMove` và `OrderItem.requireEditable()`; không viết lại ở chỗ khác |
| ARCH-05 | Module của WF này không sửa collection thuộc WF khác trừ qua service công khai của WF đó |
| ARCH-06 | Frontend gọi API qua lớp service có sẵn (`admin-fe/src/shared/auth.ts` `authenticatedRequest`, `customer-fe/src/services/api.ts`); không `fetch` rải rác trong component |
| ARCH-07 | Không thêm thư viện mới vào `pom.xml` / `package.json` khi chưa ghi lý do trong PR và được trưởng nhóm đồng ý |

## 3. Lớp 3: Tiêu chuẩn kỹ thuật (bỏ qua được nếu ghi lý do trong PR)

| Mã | Luật |
|---|---|
| ENG-01 | Thêm hoặc đổi luật nghiệp vụ thì thêm test và cập nhật mục Truy vết của spec WF (`.sdd/specs/<wf>/SPEC.md`) |
| ENG-02 | Tiền là VND số nguyên; thời gian lưu UTC, trả ISO-8601 |
| ENG-03 | Nhánh theo dạng `feature/…`, `fix/…`, `refactor/…`, `docs/…`, `chore/…`; không commit thẳng vào `main` |
| ENG-04 | Commit theo Conventional Commits (`feat(wf4): …`, `fix(admin-fe): …`) |
| ENG-05 | PR có mô tả (thay đổi gì, kiểm tra thế nào), ít nhất một người khác xem; người viết không tự merge PR làm vỡ hợp đồng |
| ENG-06 | Code mới viết bằng tiếng Anh (tên biến, hàm); thông báo cho người dùng bằng tiếng Việt |

## 4. Quy tắc cho AI agent (Claude Code, Cursor, Copilot…)

**Được làm:** đọc toàn repo; sửa code trong `src/`, `admin-fe/src/`, `customer-fe/src/`, test và `docs/`; chạy test, lint, build.

**Không được làm khi chưa có người xác nhận trong chat:**
- `git push`, mở/merge PR, commit vào `main`.
- Xoá file, đổi tên collection/trường/API/sự kiện, sửa file này hoặc bảng phân quyền.
- Thêm dependency, đổi `pom.xml`/`package.json` ngoài việc người dùng yêu cầu.
- Ghi vào DB dùng chung (Atlas) hoặc xoá dữ liệu.
- Đọc, in hay ghi secret (`.env`, biến `MAIL_PASSWORD`, `MONGODB_URI`…) vào file hoặc log.

**Bắt buộc:**
- Trước task mới: đọc `AGENTS.md`, `CLAUDE.md`, `.sdd/global/system-arch.md`, spec của WF liên quan và file này; nêu kế hoạch (file sẽ sửa, test sẽ chạy) trước khi sửa nhiều file.
- Gặp chỗ spec không nói rõ: hỏi, không tự đoán; ghi lại câu trả lời vào spec.
- Báo kết quả test thật (số qua/rớt), không nói "xong" khi chưa chạy.
- Lặp cùng một lỗi quá 3 lần thì dừng lại báo người dùng.

## 5. Sửa constitution

1. Mở PR chỉ sửa file này, ghi: lý do, luật cũ, luật mới, rủi ro.
2. Cần trưởng nhóm và ít nhất một người phụ trách WF khác đồng ý.
3. Tăng phiên bản và ghi lịch sử dưới đây.

| Phiên bản | Ngày | Nội dung |
|---|---|---|
| 1.0.0 | 2026-12-10 | Bản đầu, rút từ quy ước đang dùng trong code `main` `282d662` |
