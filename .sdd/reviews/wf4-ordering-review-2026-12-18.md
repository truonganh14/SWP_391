# Kết quả soát WF4: Gọi món và bếp

| Mục | Nội dung |
|---|---|
| Ngày | 2026-12-18 |
| Bước | `/speckit-analyze` trên SPEC v1.5.0, PLAN, TASKS và constitution |
| Người soát | Claude (AI). Cần Trường Anh và trưởng nhóm xem lại |
| Kết quả | 6 vấn đề, đã xử lý 3, còn mở 3 |

## Vấn đề

| # | Mức | Loại | Nội dung | Tình trạng |
|---|---|---|---|---|
| A1 | NGHIÊM TRỌNG | Code khác spec | Luồng vào bàn bằng QR không giữ bàn và có thể mở hai phiên (BR4-1, INV-1) | Đã sửa (T207 của WF2) |
| A2 | CAO | Thiếu test | BR4-11 liên quan tiền mà chưa có test | Đã thêm (T403) |
| A3 | CAO | Thiếu test | BR4-1 → BR4-5, BR4-12 → BR4-16 chưa có test | Đã thêm (T401, T402, T404, T405) |
| A4 | TRUNG BÌNH | Mơ hồ | BR4-5 không nhắc việc tự thử lại | Còn mở (T408) |
| A5 | THẤP | Thiếu yêu cầu | BR4-2 không nhắc phòng tắt | Còn mở (T409) |
| A6 | THẤP | Chưa nghiệm thu | BR4-22, BR4-23, AC4-1 phải chạy tay | Còn mở (T407) |

## Độ phủ

Bảng yêu cầu và test ở [SPEC.md](../specs/wf4-ordering/SPEC.md), mục Truy vết. Việc còn lại ở [TASKS.md](../specs/wf4-ordering/TASKS.md), phần Convergence.

## Kết luận

Spec vẫn ở **DRAFT**. Trước khi ký cần xử lý các vấn đề còn mở ở trên, trả lời mục "Còn mở" trong Clarifications và đánh dấu [danh mục kiểm tra](../specs/wf4-ordering/checklists/chat-luong-spec.md).
