# Danh mục kiểm tra (Checklist) chất lượng spec: WF1 Tài khoản, phân quyền, quản trị

**Mục đích (Purpose)**: Kiểm câu chữ của yêu cầu đã đủ, rõ, nhất quán và đo được chưa. Không kiểm code.
**Ngày tạo (Created)**: 2026-12-18
**Tính năng (Feature)**: [SPEC.md](../SPEC.md)

**Người duyệt (Review Ownership)**: phụ trách WF1 (chưa ghi). AI tạo danh mục và không tự đánh dấu.
**Ý nghĩa dấu (Marker Semantics)**: `[x]` nghĩa là yêu cầu viết đã đạt, không phải code đã xong.

## Đầy đủ

- [ ] CHK001 Có nêu thời hạn access token và refresh token không? [Thiếu]
- [ ] CHK002 Mọi luật BR1-1 → BR1-20 có ít nhất một tiêu chí AC không? [Đầy đủ, SPEC mục 2]
- [ ] CHK003 Có yêu cầu cho trường hợp xác thực email khi tài khoản đã xác thực không? [Trường hợp biên]

## Rõ ràng

- [ ] CHK004 BR1-16 → BR1-18 có tách thành các câu kiểm được từng phần không? [Rõ ràng, SPEC mục 1]
- [ ] CHK005 "API quản lý" ở BR1-19, BR1-20 có danh sách đường dẫn loại trừ đủ rõ không? [Rõ ràng]

## Nhất quán

- [ ] CHK006 Thời gian khoá, số lần sai ở BR1-5, BR1-8 có khớp NFR-6 trong system-arch không? [Nhất quán]
- [ ] CHK007 Mã lỗi trong BR có đủ trong Phụ lục A của system-arch không? [Nhất quán]

## Bảo mật

- [ ] CHK008 Yêu cầu có nói rõ không lộ email nào có tài khoản ở mọi luồng (đăng ký, quên mật khẩu, gửi lại OTP) không? [Bao phủ, BR1-12, BR1-13]
- [ ] CHK009 Có yêu cầu ghi nhật ký khi Admin khoá tài khoản, nhà hàng không? [Thiếu]

## Ghi chú (Notes)

- Mục chưa đạt thì để trống, ghi nhận xét ngay dưới mục rồi sửa SPEC
- Mã CHK đánh số liên tiếp, không dùng lại
