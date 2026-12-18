# ADR-001: Hai kênh realtime: Socket.IO cho đơn hàng, STOMP cho trạng thái bàn

| Mục | Nội dung |
|---|---|
| Trạng thái | **Accepted** (ghi lại quyết định đã có trong code `282d662`) |
| Ngày | 2026-12-10 |
| Liên quan | `system-arch.md` mục 9, 10; WF2, WF4, WF5 |

## Bối cảnh

Màn nhân viên, bếp, khách và thu ngân cần thấy thay đổi ngay, không phải F5: món mới, đổi trạng thái món, thanh toán xong, bàn đổi trạng thái.

## Quyết định

- **Đơn hàng, món, gọi nhân viên, thanh toán:** Socket.IO (`io.socket:socket.io-server`, chạy trong Tomcat, chung cổng 3800, đường `/socket.io/`), client là `socket.io-client` v4 ở cả `admin-fe` và `customer-fe`. Mọi sự kiện đơn hàng phát từ **một chỗ**: `order/OrderEvents.send`.
- **Trạng thái bàn (sơ đồ bàn WF2):** STOMP qua `spring-boot-starter-websocket`, điểm nối `/ws/table-status`, có số phiên bản sự kiện để client bù sự kiện bị lỡ.

## Hệ quả

- Hai kênh, hai cách xác thực (token trong handshake Socket.IO; token trong khung CONNECT của STOMP): test bảo mật cho cả hai (`realtime/TableStatusRealtimeSecurityTest`; Socket.IO: `customer/GuestFlowIntegrationTest#socketIoAcceptsOnlyValidTokens`).
- Thêm sự kiện mới: ghi vào `system-arch.md` mục 9 trước, rồi mới phát.
- Khi dev qua tunnel, proxy của `customer-fe` phải chuyển cả `/socket.io` (xem ADR-003).

## Việc cần bổ sung

Lý do ban đầu chọn hai thư viện thay vì một chưa được ghi lại: người phụ trách WF2 và WF4 bổ sung mục "Phương án đã cân nhắc".
