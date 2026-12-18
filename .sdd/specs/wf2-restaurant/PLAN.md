# Kế hoạch thực hiện (Implementation Plan): WF2 Nhà hàng, chi nhánh, nhân sự, bàn

**Ngày (Date)**: 2026-12-18 | **Đặc tả (Spec)**: [SPEC.md](./SPEC.md) v1.10.0

> Kế hoạch này lập ngày 2026-12-18, khi phần lớn code đã có trên `main` `8ecd22e`. Nó ghi lại thiết kế đang chạy để đối chiếu với spec và lên việc còn lại, không phải bản kế hoạch viết trước khi code.

## Tóm tắt (Summary)

Hồ sơ nhà hàng, chi nhánh, nhân sự, phòng bàn, mã QR, trạng thái bàn realtime và nhật ký hoạt động. Cách làm: mọi truy vấn đi qua `TenantService`, thao tác ghi dùng khoá theo nhà hàng, trạng thái bàn tính ở một nơi và phát qua STOMP có số phiên bản.

## Bối cảnh kỹ thuật (Technical Context)

- **Ngôn ngữ (Language/Version)**: Java 17 (backend), TypeScript (frontend)
- **Thư viện chính (Primary Dependencies)**: Spring Boot 3.3, Spring Data MongoDB, Spring Security; React + Vite; Socket.IO, STOMP
- **Lưu trữ (Storage)**: MongoDB. Collection: `restaurants`, `branches`, `branch_staff_assignments`, `rooms`, `tables`, `guestsessions`, `audit_logs`, `branch_mutation_locks`, `table_status_revisions`. Trường và ràng buộc ở [system-arch mục 8](../../global/system-arch.md)
- **Kiểm thử (Testing)**: JUnit 5, Mockito, `mongod` tạm trên máy; `node --test` cho admin-fe
- **Mục tiêu hiệu năng (Performance Goals)**: Trạng thái bàn đổi trên màn khác dưới 2 giây trong LAN (NFR-3)
- **Ràng buộc (Constraints)**: Khoá ghi theo nhà hàng chờ tối đa 3 giây, quá thì 409 `BRANCH_MUTATION_BUSY`; STOMP dùng broker nội bộ
- **Quy mô (Scale/Scope)**: Tối đa 50 khu vực, 500 bàn mỗi lần nhập file; số chi nhánh theo gói

## Kiểm tra constitution (Constitution Check)

Luật gốc: [`constitution.md`](../../global/constitution.md). AI đối chiếu ngày 2026-12-18, người soát PR xác nhận lại.

| Nhóm luật | Kết quả | Ghi chú |
|---|---|---|
| SEC-01 → SEC-06 | Đạt | Số tài khoản trong nhật ký được che, có test |
| DATA, PAY-01 | Đạt | Nhập file lỗi giữa chừng thì xoá bản ghi vừa tạo, chưa có đơn nên không trái DATA-01 |
| ARCH-01 → ARCH-07 | Đạt | `branchCatalog.ts` gọi `fetch` tới danh mục công khai bên ngoài, không phải API của hệ thống |
| ENG-01 → ENG-06 | Đạt | Các luật BR2-13 → BR2-21 đã có test |
| Ngoài phạm vi (mục 2.2) | Đạt |  |

## Quyết định kỹ thuật (Research)

| Quyết định | Lý do |
|---|---|
| Cách ly nhà hàng ở service, lấy phạm vi từ DB | [ADR-002](../../rfcs/ADR-002-cach-ly-tenant.md) |
| STOMP riêng cho trạng thái bàn | [ADR-001](../../rfcs/ADR-001-realtime-socketio-va-stomp.md) |
| Mở phiên bàn chỉ qua `TableStatusService.openGuestSessionForTable` | Chạy trong khoá nên hai máy quét cùng lúc chỉ có một phiên, bàn được giữ và có sự kiện (BR2-10) |
| Đọc Excel ở trình duyệt, API kiểm lại toàn bộ | Người dùng thấy lỗi từng dòng trước khi gửi; API vẫn không tin dữ liệu gửi lên (BR2-13, BR2-14) |

## Thay đổi hợp đồng

Không đổi API, trường dữ liệu hay tên sự kiện. Hợp đồng hiện hành: bảng API trong [SPEC.md](./SPEC.md), sự kiện ở [system-arch mục 9](../../global/system-arch.md).

Hành vi đổi cho đúng spec: khách quét QR thì bàn chuyển `UNAVAILABLE` ngay và màn Sơ đồ bàn nhận `TABLE_STATUS_CHANGED`; phòng đang tắt trả 409 `ROOM_INACTIVE`.

## Cấu trúc mã nguồn (Project Structure)

```text
src/main/java/com/dineaura/{restaurant,branch,room,table,activity,realtime}/
src/main/java/com/dineaura/common/tenant/
src/test/java/com/dineaura/{restaurant,branch,table,activity,realtime}/
admin-fe/src/features/{restaurant,branches,branch-staff,tables,activity,seed}/
admin-fe/tests/
```

## Rủi ro

| Rủi ro | Cách xử lý |
|---|---|
| Khách quét QR rồi bỏ đi, bàn bị giữ mãi | Nhân viên nhả bàn ở Sơ đồ bàn; có tự nhả hay không chờ quyết định |
| Nhiều người ghi cùng lúc trong một nhà hàng phải chờ khoá | Giữ đoạn code trong khoá ngắn |

## Chạy thử nhanh (Quickstart)

Test tự động (cần biến `DINEAURA_TEST_MONGOD`, xem [README](../../../README.md)):

```powershell
.\mvnw.cmd test "-Dtest=RoomTableIntegrationTest,TableStatusServiceTest,TableStatusRealtimeIntegrationTest,BranchStaffIntegrationTest"
```

Chạy tay:

1. Tải mẫu Excel, sửa một dòng sai, xem trước báo đúng dòng
2. Nhập lại file đúng, khu vực và bàn hiện ra
3. Quét QR bằng hai điện thoại: bàn chuyển sang đang giữ; nhả bàn ở Sơ đồ bàn
