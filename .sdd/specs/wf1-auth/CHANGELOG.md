# CHANGELOG WF1

| Phiên bản | Ngày | Người sửa | Nội dung |
|---|---|---|---|
| 1.0 | 2026-12-10 | Trường Anh | Bản đầu, nằm trong spec hệ thống chung (`doc/SPEC.md`) |
| 1.1.0 | 2026-12-10 | Trường Anh | Viết lại theo EARS, thêm nghiệm thu Given–When–Then và truy vết; tách ra `.sdd/specs/wf1-auth/` |
| 1.1.1 | 2026-12-14 | (người phụ trách WF1) | Bổ sung test cho BR1-3 → BR1-9, BR1-11 → BR1-15 và cập nhật mục Truy vết (T101–T103). Không đổi hợp đồng |
| 1.2.0 | 2026-12-14 | (người phụ trách WF1) | Thêm `GET /api/plans` cho OWNER (BR1-16, AC1-6), chỉ thêm, không phá hợp đồng cũ |
| 1.3.0 | 2026-12-14 | (người phụ trách WF1) | Thêm yêu cầu mua/gia hạn gói của OWNER, ADMIN duyệt/từ chối, lịch sử kích hoạt (BR1-17 → BR1-22, AC1-7 → AC1-9; RFC-004 phương án A, không landing, không tự động gia hạn). Chỉ thêm, không phá hợp đồng cũ |
| 1.4.0 | 2026-12-14 | (người phụ trách WF1) | Thêm BR1-23: nhà hàng bị khoá thì chặn cả phiên khách đang ngồi bàn (trước đây chỉ chặn khách mới vào). Dashboard admin thêm `users.active`, `users.inactive`. Sửa `BranchAccess` để MANAGER (gán qua `managerIds`) vào được đơn hàng và màn bếp của chi nhánh mình |
