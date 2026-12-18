# Kế hoạch thực hiện (Implementation Plan): WF1 Tài khoản, phân quyền, quản trị

**Ngày (Date)**: 2026-12-18 | **Đặc tả (Spec)**: [SPEC.md](./SPEC.md) v1.4.0

> Kế hoạch này lập ngày 2026-12-18, khi phần lớn code đã có trên `main` `8ecd22e`. Nó ghi lại thiết kế đang chạy để đối chiếu với spec và lên việc còn lại, không phải bản kế hoạch viết trước khi code.

## Tóm tắt (Summary)

Đăng ký chủ nhà hàng bằng OTP, đăng nhập bằng JWT, phân quyền theo vai trò, khoá tài khoản và nhà hàng, gói dịch vụ. Cách làm: Spring Security với JWT, mật khẩu băm bcrypt, OTP lưu dạng băm, `PlanGuardInterceptor` chặn nhà hàng bị khoá hoặc hết hạn gói.

## Bối cảnh kỹ thuật (Technical Context)

- **Ngôn ngữ (Language/Version)**: Java 17 (backend), TypeScript (frontend)
- **Thư viện chính (Primary Dependencies)**: Spring Boot 3.3, Spring Data MongoDB, Spring Security; React + Vite; Socket.IO, STOMP
- **Lưu trữ (Storage)**: MongoDB. Collection: `users`, `otps`, `restaurants`, `subscriptions`, `payments` (gói). Trường và ràng buộc ở [system-arch mục 8](../../global/system-arch.md)
- **Kiểm thử (Testing)**: JUnit 5, Mockito, `mongod` tạm trên máy; `node --test` cho admin-fe
- **Mục tiêu hiệu năng (Performance Goals)**: Không có chỉ tiêu riêng trong spec
- **Ràng buộc (Constraints)**: Giới hạn tần suất lưu trong bộ nhớ nên chỉ đúng với một instance backend
- **Quy mô (Scale/Scope)**: Các API ở SPEC mục 1; màn đăng nhập, đăng ký, đổi mật khẩu, quản trị hệ thống, gói dịch vụ

## Kiểm tra constitution (Constitution Check)

Luật gốc: [`constitution.md`](../../global/constitution.md). AI đối chiếu ngày 2026-12-18, người soát PR xác nhận lại.

| Nhóm luật | Kết quả | Ghi chú |
|---|---|---|
| SEC-01 → SEC-06 | Đạt | Hôm nay thêm `@PreAuthorize` cho 8 API của `RestaurantController`, `UserController` (trước đó chỉ chặn bằng route trong `SecurityConfig`) |
| DATA, PAY-01 | Đạt | Tài khoản vừa tạo bị xoá cứng khi gửi OTP lỗi: chưa có dữ liệu nghiệp vụ nên không trái DATA-01 |
| ARCH-01 → ARCH-07 | Đạt |  |
| ENG-01 → ENG-06 | Một phần | BR1-16 → BR1-18 chưa viết theo EARS, chưa có AC (T106) |
| Ngoài phạm vi (mục 2.2) | Đạt |  |

## Quyết định kỹ thuật (Research)

| Quyết định | Lý do |
|---|---|
| Thu hồi token bằng mốc `tokensValidAfter` trên tài khoản | Không cần lưu danh sách token; đổi mật khẩu hay khoá là mọi token cũ hết hiệu lực (BR1-11) |
| OTP lưu dạng băm, hết hạn bằng TTL index | Lộ DB cũng không đọc được mã (SEC-02, BR1-3) |
| Chặn khoá nhà hàng và hết hạn gói ở interceptor chung | Một chỗ áp dụng cho mọi API quản lý (BR1-19, BR1-20) |
| Thanh toán gói bằng VietQR, Casso báo về | [ADR-005](../../rfcs/ADR-005-thanh-toan-goi-vietqr.md) |

## Thay đổi hợp đồng

Không đổi API, trường dữ liệu hay tên sự kiện. Hợp đồng hiện hành: bảng API trong [SPEC.md](./SPEC.md).

## Cấu trúc mã nguồn (Project Structure)

```text
src/main/java/com/dineaura/{auth,user,security,admin,plan,mail,ratelimit}/
src/main/java/com/dineaura/restaurant/   # gói của nhà hàng, thanh toán gói
src/test/java/com/dineaura/{auth,user,security,admin,plan,mail}/
admin-fe/src/features/{auth,admin}/
admin-fe/src/app/roleAccess.ts
```

## Rủi ro

| Rủi ro | Cách xử lý |
|---|---|
| Chạy nhiều instance thì giới hạn tần suất sai | Giữ một instance; muốn mở rộng thì chuyển sang kho dùng chung |

## Chạy thử nhanh (Quickstart)

Test tự động (cần biến `DINEAURA_TEST_MONGOD`, xem [README](../../../README.md)):

```powershell
.\mvnw.cmd test "-Dtest=AuthServiceTest,OtpServiceTest,PlanGuardInterceptorTest,ApiGuardTest"
```

Chạy tay:

1. Đăng ký bằng email mới, nhập OTP, đăng nhập
2. Nhập sai mật khẩu 5 lần: lần thứ 5 bị khoá tạm
3. Admin khoá nhà hàng: chủ bị chặn; mở khoá thì dùng lại ngay
