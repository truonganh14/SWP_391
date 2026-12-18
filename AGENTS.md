# AGENTS.md: quy tắc cho mọi AI agent làm việc trên DineAura

Nguồn sự thật chung cho mọi công cụ AI (Claude Code, Cursor, Copilot, Codex…). Bối cảnh chi tiết cho Claude: [`CLAUDE.md`](CLAUDE.md). Đổi quy tắc thì sửa file này trước, qua PR có ít nhất một người review.

## 1. Dự án

Đồ án SWP391: quản lý nhà hàng nhiều chi nhánh, khách gọi món bằng QR. Backend Spring Boot (`src/`, cổng 3800, MongoDB), `admin-fe/` (cổng 3001), `customer-fe/` (cổng 5173). Năm workflow WF1–WF5, mỗi WF một người phụ trách; WF3 gồm thực đơn và thanh toán, WF5 là quản lý kho (đã có code, chờ nghiệm thu).

## 2. Đọc trước khi làm

1. [`.sdd/global/constitution.md`](.sdd/global/constitution.md): luật bất biến, thắng mọi thứ khác.
2. [`.sdd/global/system-arch.md`](.sdd/global/system-arch.md): quy ước API, phân quyền, dữ liệu, realtime.
3. `.sdd/specs/<wf>/SPEC.md` của WF liên quan, và `TASKS.md` nếu task nằm trong đó.

**Spec có trước, code theo spec:** việc chưa có mã `BR` trong spec thì viết yêu cầu và tiêu chí nghiệm thu trước, chờ người dùng đồng ý rồi mới code. Code khác spec thì sửa code; không tự sửa spec cho khớp code.

## 3. Được làm

- Sửa code trong `src/`, `admin-fe/`, `customer-fe/`, `scripts/`; tài liệu trong `.sdd/`, `docs/`.
- Thêm test cho luật trong spec.
- Chạy test, build, lint ở máy.

## 4. Phải hỏi trước

- Đổi hợp đồng: API, trường dữ liệu, mã lỗi, sự kiện realtime, phân quyền (phải sửa spec trước, cùng PR).
- Thêm dependency, đổi cấu trúc thư mục, quyết định kiến trúc mới (ghi ADR trong `.sdd/rfcs/`).
- Ghi, xoá dữ liệu trên MongoDB Atlas dùng chung.
- Commit, push, mở hoặc merge PR.

## 5. Cấm

- Ghi secret vào code, file commit, log hay chat. `.env*` không commit.
- Làm tính năng ở mục Ngoài phạm vi (`system-arch.md` mục 2.2).
- Viết lại luật đã có chỗ khác (trạng thái món, thanh toán, phân quyền trang): gọi code sẵn có.
- Sửa spec đã APPROVED trong sprint: ghi `SPEC_addendum.md`.
- Tắt tiến trình không do agent bật.

## 6. Xong là khi

Đủ 4 lớp Definition of Done ở `system-arch.md` mục 14: test tự động qua (backend chạy với `DINEAURA_TEST_MONGOD`), khớp spec, không vi phạm constitution, nghiệm thu tay các tiêu chí ✋. Báo số test qua/rớt thật, nói rõ phần chưa kiểm.
