# CHANGELOG phần chung (system-arch, constitution)

| Phiên bản | Ngày | Người sửa | Nội dung |
|---|---|---|---|
| 1.0 | 2026-12-10 | Trường Anh | Bản đầu, lập từ code `main` `282d662` |
| 1.1.0 | 2026-12-10 | Trường Anh | Theo playbook SDD: thêm bối cảnh và chỉ số thành công, lý do ngoài phạm vi và ranh giới không tự quyết, mô hình dữ liệu và bất biến, viết lại luật theo EARS, nghiệm thu Given–When–Then, ma trận truy vết tới test, Definition of Done 4 lớp |
| 1.2.0 | 2026-12-10 | Trường Anh | Sắp lại theo cấu trúc `.sdd/` của playbook: tách phần chung (`global/system-arch.md`) và 5 spec theo WF (`specs/wf*/SPEC.md`), mỗi WF có `TASKS.md` và `CHANGELOG.md`; đổi quy trình thay đổi hợp đồng (addendum, ADR) |
| 1.2.1 | 2026-12-10 | Trường Anh | Mục 9.1: bỏ sự kiện `order-item:deleted` (khách huỷ món giờ phát `order:update`, xem CHANGELOG WF4 1.2.0) |
| 1.3.0 | 2026-12-16 | Trường Anh | Gộp thanh toán vào WF3, WF5 thành Quản lý kho |
| 1.4.0 | 2026-12-18 | Trường Anh | Đối chiếu với code `8ecd22e`: bàn chỉ `OCCUPIED` khi phiên có đơn (10.2, AC-DEMO bước 4–5); kho đã có code (2.1, 7, 8); bỏ "so sánh doanh thu nhiều kỳ" khỏi mục Ngoài phạm vi vì BR3-33 đã làm; bổ sung quyền, trang, biến môi trường, sự kiện, mã lỗi, `audit_logs`; cập nhật số test. Cài GitHub Spec Kit (ADR-007). Ghi rõ nguyên tắc spec có trước, code theo spec (nguyên tắc 3, mục 15). Constitution không đổi |
| 1.5.0 | 2026-12-18 | Trường Anh (Claude hỗ trợ) | Chạy đủ 9 bước Spec Kit cho 5 WF: thêm Clarifications, `PLAN.md`, `checklists/`, báo cáo ở `reviews/`, phần Convergence trong `TASKS.md`. Mục 13.1 đổi từ khoảng trống test sang việc còn mở; truy vết BR0-4, BR6-1; số test mới. Constitution đã soát, không đổi |
| 1.6.0 | 2026-12-18 | Trường Anh (Claude hỗ trợ) | **Thêm, không vỡ hợp đồng:** sự kiện `task-notif:taken`, mã lỗi `TASK_ALREADY_TAKEN`, thêm trường `type`, `refId`, `takenByName` cho `tasknotifs` (WF4 SPEC 1.7.0). Mục 7.2: KDS không còn vào trang sơ đồ bàn (quyền API `/table-status` giữ nguyên) |
| 1.6.1 | 2026-12-18 | Trường Anh (Claude hỗ trợ) | Mục 9: bỏ phần chuyển tiếp `order-item:create` / `order-item:update` (và `order-item:created` / `order-item:updated`) giữ cho frontend cũ; admin-fe và customer-fe đều không gửi hay nghe. Giỏ chung dùng `cart:updated` |
| 1.7.0 | 2026-12-19 | Trường Anh (Claude hỗ trợ) | **Thêm, không vỡ hợp đồng:** chuyển bàn (WF2 BR2-23): sự kiện `session:moved`, mã lỗi `SESSION_NOT_OPEN`, `TARGET_TABLE_OCCUPIED`, dòng quyền ở mục 7.1, đổi bàn của phiên ở mục 10.3 |
| 1.7.1 | 2026-12-21 | Trường Anh (Claude hỗ trợ) | BR6-3: đơn mới và món nấu xong kêu chuông ở mọi trang admin-fe (trước đây chỉ ở trang Đơn hàng); mở âm thanh ở lần bấm đầu tiên vì trình duyệt chặn tự phát |
