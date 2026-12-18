# CHANGELOG WF2

| Phiên bản | Ngày | Người sửa | Nội dung |
|---|---|---|---|
| 1.0 | 2026-12-10 | Trường Anh | Bản đầu, nằm trong spec hệ thống chung (`doc/SPEC.md`) |
| 1.1.0 | 2026-12-10 | Trường Anh | Viết lại theo EARS, thêm nghiệm thu Given–When–Then và truy vết; tách ra `.sdd/specs/wf2-restaurant/` |
| 1.2.0 | 2026-12-15 | Codex | Bổ sung API đọc nhật ký hoạt động có lọc, phân trang và chi tiết theo chi nhánh |
| 1.3.0 | 2026-12-15 | Codex | Bổ sung nhập khu vực và bàn từ file Excel/CSV có xem trước, kiểm tra dữ liệu và API nhập hàng loạt |
| 1.4.0 | 2026-12-16 | Codex | Bổ sung nhập danh sách bàn từ Excel/CSV vào khu vực đang chọn |
| 1.5.0 | 2026-12-16 | Codex | Ngăn tạo, đổi tên hoặc chuyển bàn trùng tên trong cùng khu vực |
| 1.6.0 | 2026-12-16 | Codex | Ghi lịch sử hoạt động khi giờ phục vụ chi nhánh thay đổi |
| 1.7.0 | 2026-12-16 | Codex | Ngăn tạo hoặc đổi tên khu vực trùng tên trong cùng chi nhánh |
| 1.7.0 | 2026-12-16 | Codex | Ghi lịch sử thay đổi thông tin chi nhánh, tài khoản ngân hàng, nhân sự, phòng và bàn |
| 1.8.0 | 2026-12-17 | Codex | Thêm cấu hình theo chi nhánh tự động gán món mới từ thực đơn gốc |
| 1.9.0 | 2026-12-18 | Trường Anh | Đối chiếu với code `8ecd22e`. **BR2-10, AC2-3 viết lại theo code** (từ `be57316`, 2026-12-11): quét QR chỉ giữ bàn, có đơn mới `OCCUPIED`. Đổi số hai mã bị trùng: `BR2-19` thứ hai (ghi nhật ký) → `BR2-21`, `AC2-11` thứ hai → `AC2-13`. Sửa tên test ở truy vết, bỏ bảng lịch sử lặp trong SPEC. Thêm T202–T206. Không đổi code |
| 1.10.0 | 2026-12-18 | Trường Anh (Claude hỗ trợ) | Clarify, PLAN, checklist, analyze và converge theo Spec Kit; truy vết đủ test. **Có đổi code theo spec:** quét QR mở phiên qua `TableStatusService` (BR2-10), khôi phục code admin-fe mất khi merge `925f4e6`, bộ nhập file không bỏ dấu khi so tên (BR2-17, BR2-19) |
| 1.11.0 | 2026-12-19 | Trường Anh (Claude hỗ trợ) | Thêm BR2-22, AC2-14: Staff, Manager, Owner giải phóng bàn có phiên mở nhưng không còn món ngay ở Sơ đồ bàn; API đóng được cả phiên còn mở ở bàn đang hiện trống |
| 1.12.0 | 2026-12-19 | Trường Anh (Claude hỗ trợ) | Thêm BR2-23, AC2-15: chuyển khách đang ngồi sang bàn khác cùng chi nhánh, API `PUT /api/tables/transfer-session`, mã lỗi `SESSION_NOT_OPEN`, `TARGET_TABLE_OCCUPIED` |
