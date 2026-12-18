# Danh mục kiểm tra (Checklist) chất lượng spec: WF3 Thực đơn, thanh toán và doanh thu

**Mục đích (Purpose)**: Kiểm câu chữ của yêu cầu đã đủ, rõ, nhất quán và đo được chưa. Không kiểm code.
**Ngày tạo (Created)**: 2026-12-18
**Tính năng (Feature)**: [SPEC.md](../SPEC.md)

**Người duyệt (Review Ownership)**: Tùng. AI tạo danh mục và không tự đánh dấu.
**Ý nghĩa dấu (Marker Semantics)**: `[x]` nghĩa là yêu cầu viết đã đạt, không phải code đã xong.

## Đầy đủ

- [ ] CHK001 Có yêu cầu khi khách chuyển thừa hoặc thiếu tiền qua Casso không? [Trường hợp biên, BR3-26]
- [ ] CHK002 Có yêu cầu hoàn tiền, hoặc ghi rõ là ngoài phạm vi không? [Thiếu]
- [ ] CHK003 BR3-14 có phủ đủ mọi cấu hình menu chi nhánh, gồm định mức suất không? [Đầy đủ]

## Rõ ràng

- [ ] CHK004 Phân biệt "hết món" và "hết suất" có rõ với người đọc không? [Rõ ràng, BR3-7, BR3-16]
- [ ] CHK005 "Ngày kinh doanh" có định nghĩa giờ bắt đầu và múi giờ không? [Rõ ràng, BR3-7]

## Nhất quán

- [ ] CHK006 Kiểu tiền trong spec có khớp ENG-02 không? [Nhất quán]
- [ ] CHK007 Nguồn hết món ở BR3-35 có khớp BR5-13, BR5-14 không? [Nhất quán]

## Tiền

- [ ] CHK008 Thứ tự thuế, làm tròn và tổng hoá đơn có viết đủ để tính tay ra cùng số không? [Đo được, INV-4]
- [ ] CHK009 Mọi đường thanh toán có nêu hành vi khi gửi lại yêu cầu không? [Bao phủ, BR3-21]

## Ghi chú (Notes)

- Mục chưa đạt thì để trống, ghi nhận xét ngay dưới mục rồi sửa SPEC
- Mã CHK đánh số liên tiếp, không dùng lại
