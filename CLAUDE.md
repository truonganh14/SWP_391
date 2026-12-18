# CLAUDE.md: bối cảnh dự án DineAura cho AI agent

> Đọc file này đầu mỗi phiên, sau [`AGENTS.md`](AGENTS.md). Tài liệu SDD nằm trong [`.sdd/`](.sdd/README.md): phần chung ở [`.sdd/global/system-arch.md`](.sdd/global/system-arch.md), spec từng WF ở `.sdd/specs/<wf>/SPEC.md`, luật bất biến ở [`.sdd/global/constitution.md`](.sdd/global/constitution.md). Mâu thuẫn nhau thì constitution thắng, rồi tới spec.

## Tóm tắt

- DineAura (đồ án SWP391): quản lý nhà hàng nhiều chi nhánh, khách gọi món bằng QR tại bàn, bếp và thu ngân nhận realtime.
- 3 phần: backend `src/` (Spring Boot 3.3, Java 17, MongoDB, cổng 3800), `admin-fe/` (React 19 + Vite, cổng 3001, cho ADMIN/OWNER/MANAGER/STAFF/KDS), `customer-fe/` (React + Vite, cổng 5173, cho khách).
- 5 workflow: WF1 tài khoản, WF2 nhà hàng/chi nhánh/bàn, WF3 thực đơn và thanh toán, WF4 gọi món và bếp, WF5 quản lý kho (đã có code, chờ nghiệm thu). Code và tài liệu cũ ghi "WF5" (comment, CSS `wf5-…`, `WF5_CASSO_ENABLED`) là phần thanh toán, nay thuộc WF3. Mỗi WF một người phụ trách (`system-arch.md` mục 2.1).

## Lệnh hay dùng

| Việc | Lệnh |
|---|---|
| Chạy backend khi dev | `$env:SPRING_PROFILES_ACTIVE='dev'; ./mvnw spring-boot:run` |
| Test backend | `$env:DINEAURA_TEST_MONGOD='<đường dẫn mongod.exe>'; ./mvnw test`. **Thiếu biến này thì các test tích hợp bị bỏ qua**, số test sẽ thấp hơn 327 |
| admin-fe | `cd admin-fe; npm run dev` · `npm test` · `npm run build` |
| customer-fe | `cd customer-fe; npm run dev` · `npm run lint` · `npm run build` |
| Quét QR bằng điện thoại khi dev | `powershell -ExecutionPolicy Bypass -File scripts\qr-tunnel.ps1` |

## Kiến trúc và quy ước

- Backend chia theo module nghiệp vụ trong `src/main/java/com/dineaura/` (`auth`, `branch`, `table`, `menu`, `order`, `customer`, `payment`…). Mỗi module: `Controller → Service → Repository/MongoTemplate`.
- Phản hồi luôn là `ApiResponse` (`code`, `success`, `message`, `data`, `errorCode`). Lỗi nghiệp vụ: ném `ApiException` với `errorCode` IN_HOA.
- Phân quyền: `@PreAuthorize` trên controller **và** lọc tenant trong service (`common/tenant`). Sai tenant trả 404.
- Realtime: Socket.IO cho đơn hàng (chỉ phát qua `order/OrderEvents.send`), STOMP `/ws/table-status` cho trạng thái bàn.
- Trạng thái món: `order/OrderItemStatus.canMove` và `OrderItem.requireEditable()`. Đừng viết lại luật này chỗ khác.
- Thanh toán: chỉ đi qua `payment/PaymentLifecycleService`; có khoá theo phiên và index duy nhất chống trả tiền hai lần.
- admin-fe: quyền trang ở `admin-fe/src/app/roleAccess.ts`, gọi API qua `authenticatedRequest` trong `admin-fe/src/shared/auth.ts`; code chia theo `app/`, `shared/`, `features/<tính năng>/` (xem `docs/FRONTEND_STRUCTURE.md`).
- customer-fe: gọi API qua `customer-fe/src/services/api.ts`; dev server proxy `/api` và `/socket.io` về backend.
- Tiền VND số nguyên; thời gian UTC; xoá mềm, không xoá cứng.

## Cách làm việc

1. Task chạm vào API, sự kiện, trạng thái hay phân quyền: đọc `.sdd/specs/<wf>/SPEC.md` và phần liên quan của `system-arch.md` trước. Spec có trước, code theo spec: đổi hợp đồng hay thêm luật thì sửa spec trước, cùng PR; code khác spec thì sửa code, không tự sửa spec cho khớp.
2. Nêu kế hoạch ngắn (file sẽ sửa, test sẽ chạy) trước khi sửa nhiều file; chờ người dùng đồng ý nếu thay đổi lớn.
3. Thêm luật nghiệp vụ: viết `BR`/`AC` trong spec trước, rồi thêm test và cập nhật mục Truy vết trong spec của WF.
4. "Xong" = Definition of Done ở `system-arch.md` mục 14. Báo số test qua/rớt thật.
5. Làm trên nhánh riêng (`feature/…`, `fix/…`, `docs/…`). Không push, không mở PR, không merge khi người dùng chưa đồng ý.
6. Tính năng mới dùng GitHub Spec Kit (`/speckit-*`, xem [`docs/SPEC_KIT.md`](docs/SPEC_KIT.md)) với `SPECIFY_FEATURE_DIRECTORY=.sdd/specs/feature-<tên>`; không tạo `specs/` ở gốc repo. Tài liệu và câu trả lời của `/speckit-*` viết bằng tiếng Việt. `/speckit-checklist` dùng mẫu `.specify/templates/overrides/checklist-template.md`, không dùng mẫu gốc tiếng Anh.

## Cấm

- Ghi secret vào file, commit, log hay chat (mật khẩu, `MONGODB_URI` có mật khẩu, `MAIL_PASSWORD`, `JWT_SECRET`, khoá Casso). `.env*` không commit.
- Ghi hoặc xoá dữ liệu trên MongoDB Atlas dùng chung khi chưa hỏi; không đụng nhà hàng của thành viên khác.
- Tự thêm dependency, đổi tên trường/collection/API/sự kiện, làm tính năng ở `system-arch.md` mục 2.2.
- Tắt tiến trình mà agent không tự bật (backend, Vite, tunnel của người dùng).

## Bài học đã gặp

- Mỗi máy chạy MongoDB local riêng: tài khoản tạo máy này không đăng nhập được máy khác. Dùng chung thì đặt `MONGODB_URI` trỏ Atlas.
- Terminal mở trước khi đặt biến môi trường Windows (User) không thấy biến mới; phải nạp lại (`[Environment]::GetEnvironmentVariable(...)`).
- Thanh toán VietQR báo `BANK_NOT_CONFIGURED` khi nhà hàng chưa khai ngân hàng: khai ở admin-fe → Thanh Toán → Ngân hàng mặc định (OWNER).
- Cổng 3800 bị chiếm thì backend cũ còn chạy; tắt nó trước khi chạy lại.
