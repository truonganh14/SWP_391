# CHANGELOG phần chung (system-arch, constitution)

| Phiên bản | Ngày | Người sửa | Nội dung |
|---|---|---|---|
| 1.0 | 2026-12-10 | Trường Anh | Bản đầu, lập từ code `main` `282d662` |
| 1.1.0 | 2026-12-10 | Trường Anh | Theo playbook SDD: thêm bối cảnh và chỉ số thành công, lý do ngoài phạm vi và ranh giới không tự quyết, mô hình dữ liệu và bất biến, viết lại luật theo EARS, nghiệm thu Given–When–Then, ma trận truy vết tới test, Definition of Done 4 lớp |
| 1.2.0 | 2026-12-10 | Trường Anh | Sắp lại theo cấu trúc `.sdd/` của playbook: tách phần chung (`global/system-arch.md`) và 5 spec theo WF (`specs/wf*/SPEC.md`), mỗi WF có `TASKS.md` và `CHANGELOG.md`; đổi quy trình thay đổi hợp đồng (addendum, ADR) |
| 1.2.1 | 2026-12-10 | Trường Anh | Mục 9.1: bỏ sự kiện `order-item:deleted` (khách huỷ món giờ phát `order:update`, xem CHANGELOG WF4 1.2.0) |
