# ADR-002: Cách ly dữ liệu giữa các nhà hàng (tenant) ở tầng service

| Mục | Nội dung |
|---|---|
| Trạng thái | **Accepted** (ghi lại quyết định đã có) |
| Ngày | 2026-12-10 |
| Liên quan | `constitution.md` SEC-03/SEC-04, `system-arch.md` mục 7, `docs/TENANT_ISOLATION.md` |

## Bối cảnh

Nhiều nhà hàng dùng chung một database. Một lỗi lọc dữ liệu là lộ đơn, doanh thu, nhân sự của nhà hàng khác.

## Quyết định

- Hai lớp kiểm tra: `@PreAuthorize` theo vai trò trên controller, **và** `TenantService` / `TenantAccessChecker` (`common/tenant`) xác minh nhà hàng, chi nhánh của người gọi trong service.
- Quyền đọc từ MongoDB ở mỗi request (không tin claim trong JWT), nên khoá tài khoản hay đổi phân công có hiệu lực ngay.
- Truy cập tài nguyên của nhà hàng khác trả **404** (không lộ là tài nguyên có tồn tại).

## Hệ quả

- Mọi API mới đụng dữ liệu nhà hàng phải đi qua `TenantService`; review kiểm điều này.
- Test: `common/tenant/TenantIsolationIntegrationTest`, `TenantResolverTest`.
