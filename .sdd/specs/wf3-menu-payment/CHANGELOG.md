# CHANGELOG WF3

| Phiên bản | Ngày | Người sửa | Nội dung |
|---|---|---|---|
| 1.0 | 2026-12-10 | Trường Anh | Bản đầu, nằm trong spec hệ thống chung (`doc/SPEC.md`) |
| 1.1.0 | 2026-12-10 | Trường Anh | Viết lại theo EARS, thêm nghiệm thu Given–When–Then và truy vết; tách ra `.sdd/specs/wf3-menu/` |
| 1.2.0 | 2026-12-14 | Codex | Ghi rõ món gốc phải được gán riêng cho từng chi nhánh; bổ sung API gán món vào spec |
| 1.3.0 | 2026-12-16 | Codex | Ghi nhật ký các thay đổi cấu hình thực đơn theo chi nhánh |
| 2.0.0 | 2026-12-16 | Trường Anh | Gộp spec WF5 thanh toán (bản 1.1.0) vào WF3; đổi thư mục thành `wf3-menu-payment/`; luật thanh toán đổi số `BR5-1…17` → `BR3-17…33`, `AC5-1…7` → `AC3-6…12` (bảng ở SPEC mục 5). WF5 từ nay là Quản lý kho |
| 2.1.0 | 2026-12-17 | Codex | Tự động gán món gốc mới đang bán vào các chi nhánh bật `autoAssignNewMenuItems` (`BR3-12`, `BR3-34`, `AC3-13`) |
| 2.2.0 | 2026-12-18 | Trường Anh | Đối chiếu với code `8ecd22e`: ghi BR3-35 (nguồn báo hết món `MANUAL` / `INVENTORY`) và mã lỗi khi hết định mức (BR3-16). Không đổi code |

## Lịch sử của phần thanh toán (spec WF5 cũ)

| Phiên bản | Ngày | Người sửa | Nội dung |
|---|---|---|---|
| 1.0 | 2026-12-10 | Trường Anh | Bản đầu, nằm trong spec hệ thống chung (`doc/SPEC.md`) |
| 1.1.0 | 2026-12-10 | Trường Anh | Viết lại theo EARS, thêm nghiệm thu Given–When–Then và truy vết; tách ra `.sdd/specs/wf5-payment/` |
| 2.3.0 | 2026-12-18 | Trường Anh (Claude hỗ trợ) | Clarify, PLAN, checklist, analyze và converge theo Spec Kit; thêm test BR3-14. Không đổi code |
| 2.4.0 | 2026-12-19 | Trường Anh (Claude hỗ trợ) | Thêm BR3-36, AC3-14: hoá đơn và việc trả bàn theo bàn hiện tại của phiên; QR tạo trước khi chuyển bàn vẫn dùng được |
