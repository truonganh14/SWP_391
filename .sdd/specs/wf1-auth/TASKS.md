# Danh sách công việc (Tasks): WF1 Tài khoản, phân quyền, quản trị

**Đầu vào (Input)**: [SPEC.md](./SPEC.md), [PLAN.md](./PLAN.md)

Dấu `[x]`: code và test tự động đã có trong repo. Mã task không dùng lại. Đường dẫn test backend tính từ `src/test/java/com/dineaura/`, code từ `src/main/java/com/dineaura/`.

## Giai đoạn 1 (Phase 1): Đã có trước 2026-12-18

- [x] T101 Test BR1-3, BR1-4, BR1-5 trong `auth/otp/OtpServiceTest.java`
- [x] T102 Test BR1-7, BR1-8, BR1-9 trong `auth/AuthServiceTest.java`, `admin/AdminUserServiceTest.java`
- [x] T103 Test BR1-11 → BR1-14 trong `auth/AuthServiceTest.java`, `security/JwtAuthFilterTest.java`, `mail/EmailServiceTest.java`

## Giai đoạn 2 (Phase 2): Làm ngày 2026-12-18

- [x] T104 Test BR1-20 trong `plan/PlanGuardInterceptorTest.java`
- [x] T105 Thêm `@PreAuthorize` cho 8 API trong `restaurant/RestaurantController.java`, `user/UserController.java`; test quét mọi controller ở `security/ApiGuardTest.java` (SEC-03, BR0-4)
- [x] T108 Tắt gửi email thật khi chạy test bằng `src/test/resources/config/application.yml`

## Phase 3: Convergence

Việc còn lệch sau khi so code với spec và plan (`/speckit-converge`, 2026-12-18).

- [ ] T106 Viết BR1-16, BR1-17, BR1-18 theo EARS và thêm tiêu chí nghiệm thu theo BR1-16 → BR1-18 (`partial`: làm một phần)
- [ ] T107 Quyết định gắn `@RequirePlan` vào controller hay xoá theo Ghi chú cuối SPEC mục 1 (`unrequested`: không có trong spec)
