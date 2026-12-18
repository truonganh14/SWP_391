# Danh mục kiểm tra (Checklist) chất lượng spec: WF2 Nhà hàng, chi nhánh, nhân sự, bàn

**Mục đích (Purpose)**: Kiểm câu chữ của yêu cầu đã đủ, rõ, nhất quán và đo được chưa. Không kiểm code.
**Ngày tạo (Created)**: 2026-12-18
**Tính năng (Feature)**: [SPEC.md](../SPEC.md)

**Người duyệt (Review Ownership)**: Đức. AI tạo danh mục và không tự đánh dấu.
**Ý nghĩa dấu (Marker Semantics)**: `[x]` nghĩa là yêu cầu viết đã đạt, không phải code đã xong.

## Đầy đủ

- [ ] CHK001 Có yêu cầu cho việc khách quét QR rồi bỏ đi không? [Thiếu, BR2-10]
- [ ] CHK002 Giới hạn dung lượng file nhập có được ghi không? [Thiếu, BR2-13]
- [ ] CHK003 Có nêu điều gì xảy ra với bàn, nhân sự khi xoá mềm chi nhánh không? [Thiếu]

## Rõ ràng

- [ ] CHK004 "Trùng tên" được định nghĩa giống nhau ở BR2-3, BR2-17, BR2-19 không? [Rõ ràng]
- [ ] CHK005 "Món chưa xong" ở BR2-7 có chỉ rõ trạng thái nào không? [Rõ ràng]

## Nhất quán

- [ ] CHK006 BR2-10 có khớp BR4-1, BR4-24 và bảng trạng thái bàn ở system-arch 10.2 không? [Nhất quán]
- [ ] CHK007 Giới hạn ở BR2-14, BR2-15, BR2-16 có khớp nhau không? [Nhất quán]

## Đo được

- [ ] CHK008 Mỗi luật nhật ký (BR2-18, BR2-21) có nêu trường nào phải có, trường nào cấm ghi không? [Đo được]
- [ ] CHK009 Thời gian chờ khi có nhiều người ghi cùng lúc có được nêu không? [Thiếu]

## Ghi chú (Notes)

- Mục chưa đạt thì để trống, ghi nhận xét ngay dưới mục rồi sửa SPEC
- Mã CHK đánh số liên tiếp, không dùng lại
