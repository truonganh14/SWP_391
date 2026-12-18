# Bước 1. Constitution: luật chung

**Để làm gì:** Bộ luật mọi spec và code phải theo. Trái luật thì luật thắng.

**Lời nói mẫu:**

> "Năm người cùng code và có dùng AI, nên nhóm em cần một bộ luật chung. Luật chia ba lớp: luật cứng, kiến trúc, tiêu chuẩn kỹ thuật."

## Chín luật cứng, giải thích bằng dự án

Vi phạm một trong chín luật này thì không được merge.

| Mã | Nói dễ hiểu | Trong DineAura | Nếu vi phạm |
|---|---|---|---|
| **SEC-01** | Không để lộ mật khẩu trong code | `JWT_SECRET`, `MAIL_PASSWORD`, `MONGODB_URI` đọc từ biến môi trường, không nằm trong repo | Người lạ đọc repo là vào được cơ sở dữ liệu |
| **SEC-02** | Mật khẩu và OTP phải băm | Collection `users`, `otps` chỉ lưu chuỗi băm | Lộ DB là lộ mật khẩu của mọi chủ nhà hàng |
| **SEC-03** | API quản lý phải khai báo quyền | `PUT /kitchen/items/{itemId}/status` chỉ cho O, M, S, K. `ApiGuardTest` quét mọi controller | Quên một API là ai đăng nhập cũng gọi được |
| **SEC-04** | Lọc theo nhà hàng lấy từ DB | Owner A gọi API chi nhánh của Owner B thì nhận 404 (AC2-4) | Sửa mã trên URL là xem được doanh thu nhà hàng khác |
| **SEC-05** | Lỗi không lộ chi tiết kỹ thuật | Trả `errorCode`, ví dụ `BILL_NOT_READY`, không trả stack trace | Kẻ xấu biết thư viện và cấu trúc hệ thống |
| **SEC-06** | Che khoá Casso và số tài khoản | Nhật ký đổi ngân hàng chỉ ghi số tài khoản đã che (BR2-21) | Lộ thông tin ngân hàng qua log |
| **DATA-01** | Xoá mềm | Khách bỏ món thì món thành `cancelled`, vẫn còn trong DB (BR4-18) | Mất lịch sử, không đối chiếu được hoá đơn |
| **DATA-02** | Chụp giá lúc đặt | `priceSnapshot`, `nameSnapshot`, `taxRateSnapshot` trong `orderitems` | Chủ tăng giá buổi chiều thì hoá đơn buổi trưa đổi theo |
| **PAY-01** | Một phiên trả tiền một lần | `settlementKey = order:<mã phiên>` là index duy nhất | Hai thu ngân cùng bấm là doanh thu bị ghi hai lần |

## Một ví dụ: PAY-01 đi vào dự án thế nào

1. **Luật:** mỗi phiên bàn có tối đa một thanh toán thành công.
2. **Spec WF3:** viết thành BR3-21, gửi lại yêu cầu thì trả kết quả cũ.
3. **Code:** `PaymentLifecycleService.payCash` khoá theo phiên, kiểm tra đã trả chưa rồi mới ghi.
4. **DB:** `settlementKey` là index duy nhất. Hai yêu cầu cùng lọt qua code thì DB vẫn chặn một.
5. **Test:** `PaymentLifecycleServiceTest#keepsAnExistingSettlementOnRetry`.

<details>
<summary>Nguyên văn Lớp 1: luật cứng</summary>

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

</details>

<details>
<summary>Nguyên văn Lớp 2: kiến trúc, muốn khác phải được trưởng nhóm duyệt</summary>

| Mã | Luật |
|---|---|
| ARCH-01 | Phân tầng `Controller → Service → Repository/MongoTemplate`. Controller không gọi thẳng repository; service không phụ thuộc controller (kiểm bằng `MenuArchitectureLayeringTest` cho WF3) |
| ARCH-02 | Mọi phản hồi REST dùng khung `ApiResponse` (`code`, `success`, `message`, `data`, `errorCode`); lỗi nghiệp vụ ném `ApiException` với `errorCode` IN_HOA |
| ARCH-03 | Sự kiện đơn hàng chỉ phát qua `OrderEvents.send`; trạng thái bàn chỉ phát sau khi ghi DB thành công |
| ARCH-04 | Luật trạng thái món nằm ở `OrderItemStatus.canMove` và `OrderItem.requireEditable()`; không viết lại ở chỗ khác |
| ARCH-05 | Module của WF này không sửa collection thuộc WF khác trừ qua service công khai của WF đó |
| ARCH-06 | Frontend gọi API qua lớp service có sẵn (`admin-fe/src/shared/auth.ts` `authenticatedRequest`, `customer-fe/src/services/api.ts`); không `fetch` rải rác trong component |
| ARCH-07 | Không thêm thư viện mới vào `pom.xml` / `package.json` khi chưa ghi lý do trong PR và được trưởng nhóm đồng ý |

</details>

<details>
<summary>Nguyên văn Lớp 3: tiêu chuẩn kỹ thuật</summary>

| Mã | Luật |
|---|---|
| ENG-01 | Thêm hoặc đổi luật nghiệp vụ thì thêm test và cập nhật mục Truy vết của spec WF (`.sdd/specs/<wf>/SPEC.md`) |
| ENG-02 | Tiền là VND số nguyên; thời gian lưu UTC, trả ISO-8601 |
| ENG-03 | Nhánh theo dạng `feature/…`, `fix/…`, `refactor/…`, `docs/…`, `chore/…`; không commit thẳng vào `main` |
| ENG-04 | Commit theo Conventional Commits (`feat(wf4): …`, `fix(admin-fe): …`) |
| ENG-05 | PR có mô tả (thay đổi gì, kiểm tra thế nào), ít nhất một người khác xem; người viết không tự merge PR làm vỡ hợp đồng |
| ENG-06 | Code mới viết bằng tiếng Anh (tên biến, hàm); thông báo cho người dùng bằng tiếng Việt |

</details>

Bản gốc: [constitution.md](../../.sdd/global/constitution.md)

---

[Mục lục](README.md) | [Bước 2 →](2-specify.md)
