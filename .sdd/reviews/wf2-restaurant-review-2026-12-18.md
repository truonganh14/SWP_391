# Kết quả soát WF2: Nhà hàng, chi nhánh, nhân sự, bàn

| Mục | Nội dung |
|---|---|
| Ngày | 2026-12-18 |
| Bước | `/speckit-analyze` trên SPEC v1.10.0, PLAN, TASKS và constitution |
| Người soát | Claude (AI). Cần Đức và trưởng nhóm xem lại |
| Kết quả | 6 vấn đề, đã xử lý 4, còn mở 2 |

## Vấn đề

| # | Mức | Loại | Nội dung | Tình trạng |
|---|---|---|---|---|
| A1 | NGHIÊM TRỌNG | Code khác spec | Khách quét QR không đi qua chỗ mở phiên có khoá: hai máy quét cùng lúc tạo hai phiên, bàn không được giữ (BR2-10, INV-1) | Đã sửa (T207). Test mới rớt trên code cũ, qua trên code mới |
| A2 | CAO | Code bị mất | Merge `925f4e6` ghi đè code trạng thái bàn và nhân sự của commit `378c114`, làm rớt 7 test admin-fe | Đã khôi phục (T205) |
| A3 | TRUNG BÌNH | Code khác spec | Bộ nhập file bỏ dấu khi so tên nên gộp nhầm "Sân" và "Sàn" | Đã sửa (T208) |
| A4 | TRUNG BÌNH | Thiếu test | BR2-13 → BR2-19, BR2-21 chưa có test | Đã thêm (T202 → T204) |
| A5 | TRUNG BÌNH | Chưa chốt | BR2-10 bản 1.9.0 đổi sự kiện so với bản 1.8.0, người phụ trách chưa xác nhận | Còn mở (T209) |
| A6 | THẤP | Thiếu test | Chưa test đọc `.xlsx` thật | Còn mở (T210) |

## Độ phủ

Bảng yêu cầu và test ở [SPEC.md](../specs/wf2-restaurant/SPEC.md), mục Truy vết. Việc còn lại ở [TASKS.md](../specs/wf2-restaurant/TASKS.md), phần Convergence.

## Kết luận

Spec vẫn ở **DRAFT**. Trước khi ký cần xử lý các vấn đề còn mở ở trên, trả lời mục "Còn mở" trong Clarifications và đánh dấu [danh mục kiểm tra](../specs/wf2-restaurant/checklists/chat-luong-spec.md).
