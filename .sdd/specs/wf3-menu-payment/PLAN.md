# Kế hoạch thực hiện (Implementation Plan): WF3 Thực đơn, thanh toán và doanh thu

**Ngày (Date)**: 2026-12-18 | **Đặc tả (Spec)**: [SPEC.md](./SPEC.md) v2.3.0

> Kế hoạch này lập ngày 2026-12-18, khi phần lớn code đã có trên `main` `8ecd22e`. Nó ghi lại thiết kế đang chạy để đối chiếu với spec và lên việc còn lại, không phải bản kế hoạch viết trước khi code.

## Tóm tắt (Summary)

Danh mục, món gốc, thực đơn theo chi nhánh, hết món, định mức suất, thu tiền mặt, chuyển khoản VietQR, báo cáo. Cách làm: giá hiệu lực tính ở một nơi, mọi đường thanh toán đi qua `PaymentLifecycleService` có khoá phiên và index duy nhất.

## Bối cảnh kỹ thuật (Technical Context)

- **Ngôn ngữ (Language/Version)**: Java 17 (backend), TypeScript (frontend)
- **Thư viện chính (Primary Dependencies)**: Spring Boot 3.3, Spring Data MongoDB, Spring Security; React + Vite; Socket.IO, STOMP
- **Lưu trữ (Storage)**: MongoDB. Collection: `categories`, `defaultmenuitems`, `branchmenuitems`, `branchmenuitemsoldouts`, `payments`. Trường và ràng buộc ở [system-arch mục 8](../../global/system-arch.md)
- **Kiểm thử (Testing)**: JUnit 5, Mockito, `mongod` tạm trên máy; `node --test` cho admin-fe
- **Mục tiêu hiệu năng (Performance Goals)**: Báo hết món hiện ở màn khách dưới 2 giây trong LAN (NFR-3)
- **Ràng buộc (Constraints)**: Casso tắt mặc định (`WF5_CASSO_ENABLED`); tắt thì nhân viên xác nhận chuyển khoản bằng tay
- **Quy mô (Scale/Scope)**: API ở SPEC mục 1.1, 1.2; màn thực đơn gốc, thực đơn chi nhánh, thanh toán, doanh thu, thống kê

## Kiểm tra constitution (Constitution Check)

Luật gốc: [`constitution.md`](../../global/constitution.md). AI đối chiếu ngày 2026-12-18, người soát PR xác nhận lại.

| Nhóm luật | Kết quả | Ghi chú |
|---|---|---|
| SEC-01 → SEC-06 | Đạt | Webhook Casso kiểm chữ ký HMAC; khoá Casso mã hoá AES-256 |
| DATA, PAY-01 | Đạt |  |
| ARCH-01 → ARCH-07 | Đạt | Tải ảnh gọi `fetch` thẳng tới Cloudinary, tra ngân hàng gọi danh mục công khai: không phải API của hệ thống |
| ENG-01 → ENG-06 | Một phần | ENG-02: giá món lưu kiểu `Double`, chưa phải số nguyên (T304) |
| Ngoài phạm vi (mục 2.2) | Đạt |  |

## Quyết định kỹ thuật (Research)

| Quyết định | Lý do |
|---|---|
| Món gốc dùng chung, chi nhánh chỉ lưu phần khác | Sửa món một lần cho cả chuỗi, chi nhánh vẫn có giá riêng (BR3-1, BR3-12) |
| Chặn trả tiền hai lần bằng khoá phiên và index duy nhất | DB là chốt cuối nếu hai yêu cầu tới cùng lúc (PAY-01, BR3-21) |
| Chụp tên, giá, thuế vào món lúc đặt | Đổi giá không làm đổi hoá đơn cũ (DATA-02, BR3-9) |
| Ghi nguồn hết món `MANUAL` / `INVENTORY` | Kho chỉ mở lại món do kho đóng (BR3-35) |

## Thay đổi hợp đồng

Không đổi API, trường dữ liệu hay tên sự kiện. Hợp đồng hiện hành: bảng API trong [SPEC.md](./SPEC.md), sự kiện ở [system-arch mục 9](../../global/system-arch.md).

## Cấu trúc mã nguồn (Project Structure)

```text
src/main/java/com/dineaura/{menu,payment}/
src/test/java/com/dineaura/{menu,payment}/
admin-fe/src/features/{menu,payments,analytics,dashboard}/
customer-fe/src/features/{home,menu-detail,orders}/
```

## Rủi ro

| Rủi ro | Cách xử lý |
|---|---|
| Casso chưa được chạy với tài khoản thật trong lần kiểm này | Có xác nhận chuyển khoản bằng tay (BR3-25) |
| Giá lẻ thập phân lọt vào DB | Xem T304 |

## Chạy thử nhanh (Quickstart)

Test tự động (cần biến `DINEAURA_TEST_MONGOD`, xem [README](../../../README.md)):

```powershell
.\mvnw.cmd test "-Dtest=BranchMenuAuditLogTest,MenuQuotaServiceTest,PaymentLifecycleServiceTest,CassoWebhookTest"
```

Chạy tay:

1. Đổi giá chi nhánh, xem màn khách và nhật ký hoạt động
2. KDS báo hết món: màn khách tự cập nhật
3. Thu tiền mặt thừa tiền, in hoá đơn 80 mm
