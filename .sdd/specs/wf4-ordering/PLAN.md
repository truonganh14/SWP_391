# Kế hoạch thực hiện (Implementation Plan): WF4 Gọi món và bếp

**Ngày (Date)**: 2026-12-18 | **Đặc tả (Spec)**: [SPEC.md](./SPEC.md) v1.5.0

> Kế hoạch này lập ngày 2026-12-18, khi phần lớn code đã có trên `main` `8ecd22e`. Nó ghi lại thiết kế đang chạy để đối chiếu với spec và lên việc còn lại, không phải bản kế hoạch viết trước khi code.

## Tóm tắt (Summary)

Khách quét QR vào bàn, giỏ chung, đặt món, nhân viên duyệt, bếp nấu, gọi nhân viên. Cách làm: khách dùng `guestToken` gắn với phiên bàn, trạng thái món kiểm ở `OrderItemStatus.canMove`, mọi sự kiện đơn phát từ `OrderEvents.send`.

## Bối cảnh kỹ thuật (Technical Context)

- **Ngôn ngữ (Language/Version)**: Java 17 (backend), TypeScript (frontend)
- **Thư viện chính (Primary Dependencies)**: Spring Boot 3.3, Spring Data MongoDB, Spring Security; React + Vite; Socket.IO, STOMP
- **Lưu trữ (Storage)**: MongoDB. Collection: `guestsessions`, `guests`, `sessioncarts`, `orders`, `orderitems`, `tasknotifs`. Trường và ràng buộc ở [system-arch mục 8](../../global/system-arch.md)
- **Kiểm thử (Testing)**: JUnit 5, Mockito, `mongod` tạm trên máy; `node --test` cho admin-fe
- **Mục tiêu hiệu năng (Performance Goals)**: Đơn mới, trạng thái món hiện ở màn khác dưới 2 giây trong LAN (NFR-3)
- **Ràng buộc (Constraints)**: Giới hạn gọi nhân viên lưu trong bộ nhớ: khởi động lại backend thì tính lại từ đầu
- **Quy mô (Scale/Scope)**: 12 API phía khách, 8 API phía nhân viên; màn khách, đơn theo bàn, lịch sử đơn, màn bếp

## Kiểm tra constitution (Constitution Check)

Luật gốc: [`constitution.md`](../../global/constitution.md). AI đối chiếu ngày 2026-12-18, người soát PR xác nhận lại.

| Nhóm luật | Kết quả | Ghi chú |
|---|---|---|
| SEC-01 → SEC-06 | Đạt | API khách dùng `guestToken` qua `GuestAuthInterceptor`, không dùng `@PreAuthorize` |
| DATA, PAY-01 | Đạt |  |
| ARCH-01 → ARCH-07 | Đạt | Có test quét code cho ARCH-03 (chỉ `OrderEvents` phát sự kiện đơn) |
| ENG-01 → ENG-06 | Đạt | Mọi luật có test hoặc dấu ✋ |
| Ngoài phạm vi (mục 2.2) | Đạt |  |

## Quyết định kỹ thuật (Research)

| Quyết định | Lý do |
|---|---|
| Socket.IO cho đơn hàng | [ADR-001](../../rfcs/ADR-001-realtime-socketio-va-stomp.md) |
| Giỏ chung có `version`, ghi lỗi thì đọc lại rồi thử tiếp | Hai khách thêm món cùng lúc không mất món của nhau (BR4-5) |
| Huỷ món là đổi trạng thái, không xoá | Giữ lịch sử để đối chiếu (BR4-10, BR4-18) |
| Trừ kho lỗi không chặn bếp | Lưu việc còn nợ vào món, thử lại mỗi 30 giây (BR4-25, [ADR-006](../../rfcs/ADR-006-inventory.md)) |

## Thay đổi hợp đồng

Không đổi API, trường dữ liệu hay tên sự kiện. Hợp đồng hiện hành: bảng API trong [SPEC.md](./SPEC.md), sự kiện ở [system-arch mục 9](../../global/system-arch.md).

Hành vi đổi cho đúng spec: khách quét QR thì bàn chuyển `UNAVAILABLE` ngay và màn Sơ đồ bàn nhận `TABLE_STATUS_CHANGED`; phòng đang tắt trả 409 `ROOM_INACTIVE`.

## Cấu trúc mã nguồn (Project Structure)

```text
src/main/java/com/dineaura/{customer,order,tasknotif,realtime}/
src/test/java/com/dineaura/{customer,order}/
customer-fe/src/
admin-fe/src/features/orders/
```

## Rủi ro

| Rủi ro | Cách xử lý |
|---|---|
| Nhiều khách cùng quét phải chờ khoá của nhà hàng | Khoá chỉ dùng khi bàn chưa có phiên; khách vào sau đọc thẳng phiên đang mở |
| Điện thoại khách mất mạng | Vào lại bằng token còn hạn, tải lại giỏ và đơn qua REST (BR6-2) |

## Chạy thử nhanh (Quickstart)

Test tự động (cần biến `DINEAURA_TEST_MONGOD`, xem [README](../../../README.md)):

```powershell
.\mvnw.cmd test "-Dtest=GuestFlowIntegrationTest,SessionCartServiceTest,CallStaffTest,OrderServiceTest,OrderRulesTest"
```

Chạy tay:

1. Hai điện thoại quét cùng QR, thêm món: giỏ hai máy giống nhau
2. Đặt đơn, duyệt, nấu, mang ra; thử sửa món đang nấu
3. Gọi nhân viên hai lần trong 60 giây: lần hai bị từ chối
