# Kết quả soát WF3: Thực đơn, thanh toán và doanh thu

| Mục | Nội dung |
|---|---|
| Ngày | 2026-12-18 |
| Bước | `/speckit-analyze` trên SPEC v2.3.0, PLAN, TASKS và constitution |
| Người soát | Claude (AI). Cần Tùng và trưởng nhóm xem lại |
| Kết quả | 4 vấn đề, đã xử lý 1, còn mở 3 |

## Vấn đề

| # | Mức | Loại | Nội dung | Tình trạng |
|---|---|---|---|---|
| A1 | TRUNG BÌNH | Thiếu test | BR3-14 chưa có test | Đã thêm (T303) |
| A2 | TRUNG BÌNH | Constitution | ENG-02 yêu cầu VND số nguyên, giá món lưu `Double` | Còn mở (T304), cần chủ WF chốt vì đụng dữ liệu đã có |
| A3 | THẤP | Thiếu yêu cầu | Đổi định mức suất không ghi nhật ký, BR3-14 không nhắc | Còn mở (T305) |
| A4 | THẤP | Chưa nghiệm thu | Casso chưa chạy với tài khoản thật trong lần kiểm này | Còn mở (T306) |

## Độ phủ

Bảng yêu cầu và test ở [SPEC.md](../specs/wf3-menu-payment/SPEC.md), mục Truy vết. Việc còn lại ở [TASKS.md](../specs/wf3-menu-payment/TASKS.md), phần Convergence.

## Kết luận

Spec vẫn ở **DRAFT**. Trước khi ký cần xử lý các vấn đề còn mở ở trên, trả lời mục "Còn mở" trong Clarifications và đánh dấu [danh mục kiểm tra](../specs/wf3-menu-payment/checklists/chat-luong-spec.md).
