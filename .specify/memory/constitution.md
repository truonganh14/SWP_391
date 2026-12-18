# Luật bất biến của DineAura (Constitution, cầu nối cho Spec Kit)

> **Nguồn sự thật là [`.sdd/global/constitution.md`](../../.sdd/global/constitution.md).** File này chỉ để các skill `/speckit-*` tìm thấy luật. Trước khi viết spec, plan, tasks hay code, agent PHẢI (MUST) đọc toàn bộ file gốc và [`system-arch.md`](../../.sdd/global/system-arch.md). Hai nơi khác nhau thì file gốc thắng. Sửa luật thì sửa file gốc theo mục 5 của nó, rồi cập nhật tóm tắt ở đây; không dùng `/speckit-constitution` để đặt luật mới.

## Nguyên tắc cốt lõi (Core Principles)

### I. Bảo mật và cách ly nhà hàng (KHÔNG THOẢ HIỆP): SEC-01 → SEC-06
Không có secret trong code, file commit, log. API của nhân viên PHẢI có `@PreAuthorize` và PHẢI lọc theo nhà hàng / chi nhánh lấy từ DB, không tin ID do client gửi. Lỗi không lộ stack trace.

### II. Toàn vẹn dữ liệu và tiền (KHÔNG THOẢ HIỆP): DATA-01, DATA-02, PAY-01
Xoá mềm. Giá, tên, thuế trong đơn là ảnh chụp lúc đặt. Mỗi phiên bàn có tối đa một payment thành công, mọi đường thanh toán đi qua `PaymentLifecycleService`.

### III. Kiến trúc có sẵn: ARCH-01 → ARCH-07
`Controller → Service → Repository/MongoTemplate`; khung `ApiResponse`; luật trạng thái món và sự kiện chỉ ở một chỗ; không sửa collection của WF khác; không thêm thư viện khi trưởng nhóm chưa đồng ý.

### IV. Spec và test đi cùng code: ENG-01 → ENG-06
Luật mới PHẢI có mã `BR<wf>-<số>` viết theo EARS, có test và dòng Truy vết trong `.sdd/specs/<wf>/SPEC.md`. Tiền là VND số nguyên, thời gian UTC. Báo số test thật.

## Công nghệ (Technology Stack)

- Backend: **Java 17, Spring Boot 3.3**, MongoDB (giao dịch kho cần replica set hoặc Atlas). Không phải Node.js.
- Frontend: React + Vite + TypeScript (`admin-fe/`, `customer-fe/`). Node.js chỉ dùng để chạy và build hai phần này.
- Realtime: Socket.IO cho đơn hàng, STOMP cho trạng thái bàn.
- Test: `./mvnw test` với `DINEAURA_TEST_MONGOD`; `npm test` và `npm run build` ở admin-fe; `npm run lint` và `npm run build` ở customer-fe.

## Quy trình làm việc (Development Workflow)

- **Ngôn ngữ:** mọi tài liệu do `/speckit-*` tạo, câu hỏi và báo cáo trong chat PHẢI viết bằng tiếng Việt, kể cả khi hướng dẫn của skill là tiếng Anh. Giữ nguyên: tên mục tiếng Anh trong ngoặc, mã (`FR-001`, `T001`, `[P]`, `[US1]`), từ khoá EARS, Given/When/Then, `NEEDS CLARIFICATION`, tên file và tên trong code.
- `/speckit-specify` PHẢI dùng `SPECIFY_FEATURE_DIRECTORY=.sdd/specs/feature-<tên>`, không tạo thư mục `specs/` ở gốc repo.
- Spec tính năng ghi rõ WF bị ảnh hưởng và mã `BR` bị đổi. Làm xong thì gộp luật vào `SPEC.md` và `CHANGELOG.md` của WF trong cùng PR.
- **Spec có trước, code theo spec:** không chạy `/speckit-implement` khi `spec.md` chưa được người dùng đồng ý. Code khác spec thì sửa code.
- Không làm tính năng ở `system-arch.md` mục 2.2. Đổi hợp đồng theo mục 15. "Xong" là đủ Definition of Done ở mục 14.
- Commit, push, mở PR và ghi vào MongoDB Atlas dùng chung chỉ khi người dùng đồng ý.

## Quản trị (Governance)

File gốc đứng trên mọi spec và plan. Ngoại lệ cần RFC trong `.sdd/rfcs/` được trưởng nhóm duyệt. `/speckit-plan` và `/speckit-analyze` PHẢI kiểm theo mã luật ở trên.

**Phiên bản (Version)**: 1.0.0 (theo file gốc) | **Ngày duyệt (Ratified)**: chưa ký, file gốc đang DRAFT | **Sửa lần cuối (Last Amended)**: 2026-12-10
