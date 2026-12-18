# WF2-10 · API trạng thái bàn realtime (BM04b, ST07)

Sprint 2 · Nhánh `feature/wf2-restaurant-table` · Backend mặc định `http://localhost:3800` · Swagger `/api-docs`

---

## 1. Tổng quan WF2-10

WF2-10 cung cấp hệ thống **Snapshot REST API** và **Realtime WebSocket/STOMP** theo chi nhánh để theo dõi trạng thái bàn theo thời gian thực mà không cần tải lại trang:

- Truy vấn snapshot toàn bộ trạng thái bàn theo chi nhánh (`GET /api/branches/{branchId}/table-status`) và từng bàn (`GET /api/branches/{branchId}/table-status/{tableId}`).
- Kênh realtime **Spring WebSocket + STOMP** tại `/ws/table-status`, topic theo chi nhánh `/topic/branches/{branchId}/table-status`.
- Đồng bộ chặt giữa `Table`, `Room`, `Branch` và `guestsessions` dưới khóa phân tán hiện có `BranchMutationLock`.
- Phát event **chỉ sau khi MongoDB commit thành công** (Database First), có `eventId` duy nhất và bộ đếm `version` / `branchRevision` tăng đơn điệu (atomic `$inc` trong `table_status_revisions`).
- Bảo vệ đa tenant bằng JWT + truy vấn lại `User` từ MongoDB + `TenantService` / `TableStatusAccess`.

---

## 2. Đối chiếu BM04b và ST07

- **Trạng thái tài liệu trong repository `SWP_391`:** Không tìm thấy văn bản nghiệp vụ `BM04b` hoặc `ST07` trong repository hiện tại.
- **Phần đã đối chiếu trực tiếp từ mã nguồn thực tế:**
  - `Table` (`tables`): `restaurantId`, `branchId`, `roomId`, `name`, `capacity`, `isActive`, `isAvailable`, `isDeleted`.
  - `Room` (`rooms`) & `Branch` (`branches`): cờ `isActive` quyết định bàn có đang vận hành hiệu lực hay không.
  - `TableSessions` (`guestsessions`) trên `feature/wf2-restaurant-table` và `GuestSession` trên `origin/feature/wf4-customer`: phiên mở khi `endedAt == null`, đóng khi `endedAt != null`; kiểm tra `orderitems.status != "cancelled"` trước khi giải phóng bàn (`409 NOT_PAYMENT_YET`).
  - `TenantService` (ID 4), `BranchMutationLock` (ID 6), `RoomTableAccess` (ID 7).
- **Các giả định chờ xác nhận nếu BM04b / ST07 có quy định bổ sung:**
  - Trạng thái đặt bàn trước (`RESERVED`) chưa được tạo ra vì chưa có model/collection đặt bàn trong hệ thống.
  - Tác động khi vô hiệu hóa bàn/phòng đang có `GuestSession` mở: giữ nguyên hành vi ID 7 (`isActive` lưu độc lập, trạng thái hiệu lực chuyển sang `DISABLED`, không tự ý đóng phiên đang mở).
  - Quyền subscription cho `KDS`: hiện cho phép KDS theo dõi `branchId` được gán (`User.branchId`) tương tự Staff.

---

## 3. Mô hình trạng thái bàn (`TableStatus`)

Không thêm trường trùng chức năng vào collection `tables` hay `guestsessions`. Trạng thái nghiệp vụ được suy diễn tất định từ dữ liệu đã xác minh (`TableStatus.resolve(...)`):

| Business State (`tableStatus`) | Điều kiện dữ liệu nguồn đã xác minh | Ghi chú nghiệp vụ |
| --- | --- | --- |
| `DISABLED` | `table.isDeleted == true` HOẶC `table.isActive != true` HOẶC `room.isActive != true` HOẶC `branch.isActive != true` | Không bao giờ báo `AVAILABLE` hay `OCCUPIED` khi bàn/phòng/chi nhánh đang tắt |
| `OCCUPIED` | Hiệu lực đang hoạt động VÀ tồn tại bản ghi `guestsessions` đang mở (`endedAt == null`) | Xác nhận có phiên khách hợp lệ trên bàn |
| `UNAVAILABLE` | Hiệu lực đang hoạt động, **không** có phiên khách mở VÀ `table.isAvailable == false` | Phân biệt rõ với `OCCUPIED` — không suy diễn sai `isAvailable=false` là đang có khách |
| `AVAILABLE` | Hiệu lực đang hoạt động, **không** có phiên khách mở VÀ `table.isAvailable == true` | Bàn sẵn sàng phục vụ |

Các trạng thái thuộc WF4/WF5 (`ORDER_PENDING`, `PAID`, `COMPLETED`) không được suy diễn từ `GuestSession` hay `isAvailable`.

---

## 4. Chuyển trạng thái

| Nguồn thay đổi | Transition Trigger | Trạng thái trước → sau | Event Type phát ra |
| --- | --- | --- | --- |
| Tạo bàn (`POST /api/tables/`) | `TABLE_CREATED` | `null` → `AVAILABLE` | `TABLE_CREATED` |
| Khách quét QR, mở phiên (`openGuestSessionForTable`) hoặc nhân viên giữ bàn (`change-availability(false)`) | `GUEST_SESSION_OPENED` / `TABLE_AVAILABILITY_CHANGED` | `AVAILABLE` → `UNAVAILABLE` | `TABLE_STATUS_CHANGED` |
| Phiên có đơn đầu tiên (BR4-24) | `ORDER_CREATED` | `UNAVAILABLE` → `OCCUPIED` | `TABLE_OCCUPIED` |
| Đóng phiên & trả bàn (`closeGuestSessionForTable` / `onPaymentSucceeded` / `change-availability(true)`) | `GUEST_SESSION_CLOSED` / `PAYMENT_SUCCEEDED` / `TABLE_AVAILABILITY_CHANGED` | `OCCUPIED` → `AVAILABLE` (nếu bàn còn hoạt động) | `TABLE_AVAILABLE` |
| Đóng phiên khi bàn/phòng/chi nhánh đang tắt | `GUEST_SESSION_CLOSED` / `PAYMENT_SUCCEEDED` | `DISABLED` → `DISABLED` | `TABLE_STATUS_CHANGED` (không bao giờ phát `TABLE_AVAILABLE`) |
| Vô hiệu hóa bàn / phòng / chi nhánh | `TABLE_DEACTIVATED` / `ROOM_STATUS_CHANGED` / `BRANCH_STATUS_CHANGED` | `!= DISABLED` → `DISABLED` | `TABLE_DISABLED` |
| Kích hoạt lại bàn / phòng / chi nhánh | `TABLE_ACTIVATED` / `ROOM_STATUS_CHANGED` / `BRANCH_STATUS_CHANGED` | `DISABLED` → `AVAILABLE` / `UNAVAILABLE` (hoặc `OCCUPIED` nếu còn phiên mở) | `TABLE_ENABLED` (hoặc `TABLE_OCCUPIED`) |
| Chuyển bàn giữa các phòng cùng chi nhánh (`change-room` / `PUT /api/tables/{id}`) | `TABLE_MOVED` | Giữ nguyên status, đổi `roomId`/`roomName` | `TABLE_STATUS_CHANGED` |
| Chuyển khách sang bàn khác (`transfer-session`, BR2-23) | `GUEST_SESSION_MOVED` | Bàn cũ → `AVAILABLE`; bàn mới → `OCCUPIED` (phiên có đơn) hoặc `UNAVAILABLE` | `TABLE_AVAILABLE` / `TABLE_OCCUPIED` / `TABLE_STATUS_CHANGED` |
| Đổi tên / sức chứa / `priority` | `TABLE_UPDATED` / `TABLE_PRIORITY_CHANGED` | Giữ nguyên (hoặc sang `OCCUPIED` nếu priority mở phiên mới) | `TABLE_STATUS_CHANGED` / `TABLE_OCCUPIED` |
| Request không làm đổi dữ liệu (no-op) hoặc lỗi DB / `409` | — | Không đổi | **Không phát event** |

---

## 5. API ảnh chụp trạng thái (snapshot)

`TableStatusController` — mọi phản hồi đặt `Cache-Control: no-store` và bọc trong envelope `ApiResponse`:

| Method | Endpoint | Roles | Mục đích |
| --- | --- | --- | --- |
| `GET` | `/api/branches/{branchId}/table-status` | `OWNER`, `MANAGER`, `STAFF`, `KDS` | Lấy snapshot toàn bộ bàn, bộ đếm tổng quan, `branchRevision` và `version` từng bàn |
| `GET` | `/api/branches/{branchId}/table-status/{tableId}` | `OWNER`, `MANAGER`, `STAFF`, `KDS` | Lấy trạng thái hiện tại của một bàn cụ thể trong chi nhánh |

Ví dụ phản hồi `GET /api/branches/{branchId}/table-status`:

```json
{
  "code": 200,
  "success": true,
  "message": "Success",
  "data": {
    "restaurantId": "6748762d9758a962e4dfbd80",
    "branchId": "6748762d9758a962e4dfbd81",
    "branchActive": true,
    "branchRevision": 12,
    "snapshotAt": "2026-12-08T01:20:00Z",
    "summary": {
      "totalTables": 1,
      "available": 0,
      "occupied": 1,
      "unavailable": 0,
      "disabled": 0
    },
    "tables": [
      {
        "restaurantId": "6748762d9758a962e4dfbd80",
        "branchId": "6748762d9758a962e4dfbd81",
        "roomId": "6748762d9758a962e4dfbd82",
        "roomName": "Main Hall",
        "roomActive": true,
        "tableId": "6748762d9758a962e4dfbd83",
        "tableName": "T01",
        "capacity": 4,
        "tableStatus": "OCCUPIED",
        "isActive": true,
        "isAvailable": false,
        "guestSessionId": "6748762d9758a962e4dfbd90",
        "guestSessionOpen": true,
        "guestSessionOpenedAt": "2026-12-08T01:15:00Z",
        "priority": 0.0,
        "version": 4,
        "updatedAt": "2026-12-08T01:15:00Z"
      }
    ]
  }
}
```

Không trả `guestToken`, `accessToken`, mật khẩu hay thông tin tenant khác.

---

## 6. Giao thức realtime

- **Công nghệ chọn:** **Spring WebSocket + STOMP** (`spring-boot-starter-websocket` 3.3.5).
- **Lý do lựa chọn:**
  - Trên nhánh `feature/wf2-restaurant-table` chưa có hạ tầng realtime (package `com.dineaura.realtime` trống).
  - STOMP cho phép truyền `Authorization: Bearer <accessToken>` trong frame `CONNECT` thay vì đặt JWT lên query string URL (như hạn chế của `EventSource` SSE trên trình duyệt).
  - Hỗ trợ native topic theo từng chi nhánh (`/topic/branches/{branchId}/table-status`), heartbeat 10s/10s, chuyển đổi chi nhánh bằng `UNSUBSCRIBE` + `SUBSCRIBE` trên cùng kết nối mà không cần thêm Redis ở Sprint 2.
- **Endpoint WebSocket:** `ws://<host>:3800/ws/table-status` (production dùng `wss://`), áp dụng `app.cors.allowed-origins`.
- **Destination Subscribe:** `/topic/branches/{branchId}/table-status` (`branchId` bắt buộc đúng 24 ký tự hex ObjectId).

---

## 7. Vòng đời kết nối

1. Client mở WebSocket tới `/ws/table-status`.
2. Client gửi STOMP `CONNECT` kèm native header `Authorization: Bearer <accessToken>`.
3. Server xác thực JWT, tải lại `User` từ MongoDB, lưu `Principal` và thời điểm hết hạn token (`tokenExpiresAt`) vào session.
4. Client gửi STOMP `SUBSCRIBE` tới `/topic/branches/{branchId}/table-status` và đồng thời tải Snapshot API để khởi tạo trạng thái đồng bộ.
5. Khi chuyển chi nhánh: Client gửi `UNSUBSCRIBE` cho subscription cũ rồi `SUBSCRIBE` chi nhánh mới. `TableStatusSubscriptionRegistry` hủy ngay subscription cũ.
6. Khi đăng xuất hoặc đóng tab: Client gọi `deactivate()` / `DISCONNECT`. `SessionDisconnectEvent` xóa sạch toàn bộ subscription khỏi registry.
7. Khi JWT hết hạn: các thao tác `SUBSCRIBE` mới bị từ chối `UNAUTHORIZED:TOKEN_EXPIRED`; Client phải đăng nhập/làm mới phiên theo Auth Flow hiện tại trước khi kết nối lại.

---

## 8. Xác thực

Tái sử dụng hoàn toàn `JwtService` và `UserRepository` của WF1:

- **REST Snapshot API:** Đi qua `JwtAuthFilter` (`Authorization: Bearer <accessToken>`) + `@PreAuthorize("hasAnyRole('OWNER','MANAGER','STAFF','KDS')")`.
- **STOMP `CONNECT`:** `TableStatusStompAuthInterceptor` đọc header `Authorization: Bearer <token>`, gọi `JwtService.parse(token, JwtService.TYPE_ACCESS)` và tải lại `User` đang `active` từ MongoDB. Token thiếu, sai chữ ký, sai loại hoặc hết hạn đều bị từ chối trước khi gửi `CONNECTED`.
- **STOMP `SUBSCRIBE`:** Kiểm tra lại `tokenExpiresAt`, tải lại `User` mới nhất từ MongoDB để bảo đảm việc khóa tài khoản hoặc thu hồi phân công có hiệu lực tức thì.
- **STOMP `SEND`:** Từ chối mọi frame `SEND` từ client (`FORBIDDEN`) — Client tuyệt đối không thể tự giả mạo event trạng thái bàn.

---

## 9. Cách ly dữ liệu nhà hàng (tenant isolation)

- `TableStatusAccess` dùng chung `TenantService` (ID 4) cho cả REST và WebSocket/STOMP:
  - **OWNER:** Chỉ truy cập/subscribe các `branchId` thuộc nhà hàng sở hữu (`Restaurant.ownerId == userId`, `Branch.isDeleted != true`) và còn quyền gói `manage_table`.
  - **MANAGER:** Chỉ truy cập/subscribe các `branchId` nằm trong `Branch.managerIds` thuộc đúng `User.restaurantId` và còn quyền gói `manage_table`.
  - **STAFF / KDS:** Chỉ truy cập/subscribe đúng `User.branchId` còn tồn tại trong `User.restaurantId`.
  - **ADMIN / role khác:** Bị từ chối trên kênh vận hành tenant.
- `branchId` trong destination `/topic/branches/{branchId}/table-status` được kiểm tra bằng regex nghiêm ngặt `^/topic/branches/([a-fA-F0-9]{24})/table-status$` (chặn wildcard `*`, `..`, hoặc topic toàn cục).
- Branch thuộc tenant khác hoặc ngoài phân công trả `404 BRANCH_NOT_FOUND` (trên REST và STOMP `ERROR`), không rò rỉ sự tồn tại ID.

---

## 10. Cấu trúc sự kiện (`TableStatusEvent`)

```json
{
  "eventId": "f47ac10b-58cc-4372-a567-0e02b2c3d479",
  "eventType": "TABLE_OCCUPIED",
  "restaurantId": "6748762d9758a962e4dfbd80",
  "branchId": "6748762d9758a962e4dfbd81",
  "roomId": "6748762d9758a962e4dfbd82",
  "roomName": "Main Hall",
  "roomActive": true,
  "branchActive": true,
  "tableId": "6748762d9758a962e4dfbd83",
  "tableName": "T01",
  "capacity": 4,
  "tableStatus": "OCCUPIED",
  "previousStatus": "UNAVAILABLE",
  "isActive": true,
  "isAvailable": false,
  "guestSessionId": "6748762d9758a962e4dfbd90",
  "guestSessionOpen": true,
  "priority": 0.0,
  "version": 4,
  "branchRevision": 12,
  "trigger": "ORDER_CREATED",
  "occurredAt": "2026-12-08T01:20:00Z"
}
```

---

## 11. Các loại sự kiện

- `TABLE_CREATED`: Bàn mới được tạo trong chi nhánh.
- `TABLE_OCCUPIED`: Bàn chuyển sang `OCCUPIED` khi phiên đang mở có đơn đầu tiên.
- `TABLE_AVAILABLE`: Bàn chuyển sang `AVAILABLE` sau khi phiên đóng và bàn đang hoạt động.
- `TABLE_DISABLED`: Bàn chuyển sang `DISABLED` (vô hiệu hóa bàn/phòng/chi nhánh).
- `TABLE_ENABLED`: Bàn thoát khỏi `DISABLED` khi kích hoạt lại bàn/phòng/chi nhánh.
- `TABLE_STATUS_CHANGED`: Thay đổi hợp lệ khác (chuyển phòng, cập nhật tên/sức chứa, chuyển sang `UNAVAILABLE`, thay đổi `priority`).

---

## 12. Thứ tự sự kiện

- `TableStatusRevisionRepository` cấp phát cặp `(version, branchRevision)` bằng lệnh nguyên tử `findAndModify($inc: { revision: 1 })` trên collection `table_status_revisions` (an toàn khi đồng thời và giữa nhiều instance JVM).
- **Quy tắc phía Client:**
  - Nếu `event.version <= currentTable.version`: bỏ qua event đến muộn, không ghi đè trạng thái mới hơn.
  - Nếu `event.branchRevision > lastBranchRevision + 1`: phát hiện khả năng mất gói trong quá trình mạng chập chờn → gọi lại Snapshot API để đồng bộ.

---

## 13. Chống trùng sự kiện

- Mỗi event được cấp `eventId` (UUID v4) duy nhất tại thời điểm tạo sau commit.
- Backend ngăn tạo trùng subscription cùng một chi nhánh trên một phiên WebSocket (`CONFLICT:DUPLICATE_SUBSCRIPTION`) và không phát event cho thao tác idempotent/no-op (ví dụ quét QR lần 2 vào bàn đã có phiên mở, hoặc tắt bàn đã tắt).
- Client duy trì tập `seenEventIds` giới hạn kích thước (ví dụ LRU 500 phần tử) + kiểm tra `event.version <= localVersion` để bỏ qua mọi event trùng lặp.

---

## 14. Kết nối lại

1. Khi mất kết nối WebSocket, Client dùng backoff tăng dần (ví dụ `1s → 2s → 4s → max 15s`) để kết nối lại với JWT còn hạn.
2. Ngay khi `onConnect` thành công sau reconnect:
   - `SUBSCRIBE` lại `/topic/branches/{branchId}/table-status`.
   - Đệm (buffer) các event đến trong lúc tải lại `GET /api/branches/{branchId}/table-status`.
   - Áp dụng snapshot mới nhất, sau đó replay những event trong bộ đệm có `version > snapshotTable.version`.

---

## 15. Kết nối với phiên khách (WF2-16)

- `TableStatusService.openGuestSessionForTable(restaurantId, branchId, tableId)`: chạy dưới `BranchMutationLock`, xác minh Branch/Room/Table đang hoạt động, mở mới hoặc tái sử dụng duy nhất 1 phiên đang mở (`endedAt == null`), đồng bộ `Table.isAvailable = false`, và chỉ phát `TABLE_STATUS_CHANGED` khi trạng thái thực sự thay đổi. Bàn chỉ chuyển `OCCUPIED` khi phiên có đơn đầu tiên.
- `TableStatusService.closeGuestSessionForTable(restaurantId, branchId, tableId, guestSessionId, trigger)`: chạy dưới `BranchMutationLock`, kiểm tra điều kiện đóng phiên qua `TableSessions.closeOpenSession` (chặn `409 NOT_PAYMENT_YET` nếu còn `orderitems` chưa `cancelled`), đặt `endedAt = now`, cập nhật `Table.isAvailable = true`, rồi phát `TABLE_AVAILABLE` (hoặc `TABLE_STATUS_CHANGED` nếu bàn đang tắt).

---

## 16. Kết nối với luồng vào bàn bằng QR (WF2-17)

- `POST /api/customer/auth/{restaurantId}/{branchId}/{tableId}` mở phiên qua `GuestSessionService` → `TableStatusService.openGuestSessionForTable(restaurantId, branchId, tableId)`: đồng bộ `guestsessions` + `Table.isAvailable` và phát event `TABLE_STATUS_CHANGED` cho màn hình quản lý chi nhánh (nối từ 2026-12-18).
- Hai khách quét QR cùng lúc được tuần tự hóa qua `BranchMutationLock` và kiểm tra phiên đang mở → chỉ tạo 1 phiên và phát đúng 1 event `TABLE_STATUS_CHANGED`.

---

## 17. Ranh giới tích hợp với WF4

- WF4 sở hữu `Order` và `OrderItem`.
- WF2-10 **không** ghi vào collection `orders`/`orderitems` và không suy diễn trạng thái đơn hàng vào `TableStatus`. (Chỉ giữ điều kiện đọc kiểm tra `orderitems.status != "cancelled"` kế thừa từ `TableSessions` của ID 7 khi giải phóng bàn.)
- Nếu nghiệp vụ WF4 sau này cần ảnh hưởng trạng thái bàn, WF4 phải gọi qua contract service/event do WF2 cung cấp.

---

## 18. Ranh giới tích hợp với phần thanh toán (WF5 cũ)

- WF5 sở hữu `Payment` và phát sự kiện thanh toán thành công (`PaymentSucceeded`).
- WF2-10 cung cấp hợp đồng đầu vào `TableStatusService.onPaymentSucceeded(PaymentSucceededContract)` gồm `(paymentId, restaurantId, branchId, tableId, guestSessionId, paidAt)`.
- WF2-10 **không** đọc/ghi trực tiếp collection `payments`. Luồng đóng phiên trọn vẹn sau thanh toán tiếp tục được hoàn thiện ở **WF2-23** trên chính contract này.

---

## 19. Xử lý lỗi

- **Database First:** Mọi thao tác ghi MongoDB hoàn tất trước khi cấp revision và gọi `TableStatusEventPublisher.publish(...)`. Lỗi nghiệp vụ (`400`, `403`, `404`, `409 NOT_PAYMENT_YET`, `409 TABLE_INACTIVE`, `409 BRANCH_MUTATION_BUSY`) không bao giờ phát event.
- **Lỗi phát broker sau khi DB đã commit:** `TableStatusEventPublisher` **không** ném ngoại lệ ngược để rollback giả tạo dữ liệu đã commit. Publisher ghi log cảnh báo và tự động thử lại bất đồng bộ tối đa 3 lần theo backoff (`150ms`, `300ms`). Nếu vẫn thất bại, bộ đếm `failedDeliveries` tăng, lỗi được log rõ `eventId`/`version`, và Client tự đồng bộ chính xác qua Snapshot API (`branchRevision`).
- **Phân tích Outbox:** Ở quy mô single-instance Sprint 2, cơ chế retry bất đồng bộ + Snapshot Reconciliation đáp ứng yêu cầu mà không cần thêm worker Outbox. Khi triển khai multi-instance production, cần bổ sung STOMP Broker Relay (RabbitMQ/ActiveMQ) hoặc Redis Pub/Sub kết hợp Transactional Outbox (trên MongoDB Replica Set) để bảo đảm at-least-once delivery qua các node.

---

## 20. Kiểm thử

- **Kiểm thử đơn vị (`TableStatusServiceTest`):** Kiểm tra 4 trạng thái `TableStatus.resolve`, ánh xạ `TableStatusEventType`, đồng bộ mở/đóng GuestSession, idempotency không phát event trùng, chặn `TABLE_INACTIVE` / `NOT_PAYMENT_YET`, xử lý `PaymentSucceededContract`, và đảm bảo DB-first khi ghi thất bại.
- **Kiểm thử bảo mật và gửi sự kiện (`TableStatusRealtimeSecurityTest`):** Kiểm tra STOMP `CONNECT` (JWT hợp lệ/thiếu/sai/hết hạn), `SUBSCRIBE` (Owner/Manager/cross-tenant/wildcard/duplicate/expired token), chặn client `SEND`, dọn dẹp `UNSUBSCRIBE`/`DISCONNECT`, và cơ chế retry + recovery của `TableStatusEventPublisher`.
- **Kiểm thử tích hợp (`TableStatusRealtimeIntegrationTest`):** Khởi động Spring Boot thật + Embedded Tomcat WebSocket/STOMP + MongoDB độc lập (`dineaura_table_status_realtime_test`), kiểm tra Snapshot API theo đủ 4 role + tenant khác, kết nối STOMP thật, nhận event đồng thời trên 2 client, chặn cross-tenant subscribe, phát event thật khi mở/đóng phiên, tạo/tắt/bật/chuyển phòng bàn, reconnect + snapshot reconciliation và đồng thời 2 khách quét cùng 1 bàn.

Chạy unit/security & regression (offline, không dùng `clean` để bảo toàn dữ liệu trong `target/`):

```powershell
.\mvnw.cmd -o test
```

Chạy kiểm thử tích hợp với MongoDB cục bộ riêng:

```powershell
$env:DINEAURA_TEST_MONGOD = 'C:\path\to\mongod.exe'
.\mvnw.cmd "-Dtest=TableStatusRealtimeIntegrationTest,RoomTableIntegrationTest,TenantIsolationIntegrationTest" test
```

---

## 21. Bàn giao cho giao diện WF2-11

| Hạng mục | Hợp đồng cho WF2-11 |
| --- | --- |
| Snapshot API | `GET /api/branches/{branchId}/table-status` (và `/{tableId}`) với header `Authorization: Bearer <accessToken>` |
| Giao thức realtime | WebSocket + STOMP (`@stomp/stompjs`) |
| WebSocket URL | `ws://<API_HOST>/ws/table-status` (HTTPS dùng `wss://`) |
| Subscribe Destination | `/topic/branches/{branchId}/table-status` |
| Truyền JWT | STOMP `connectHeaders: { Authorization: "Bearer " + accessToken }` |
| Event Payload | `TableStatusEvent` (`eventId`, `eventType`, `branchId`, `roomId`, `tableId`, `tableStatus`, `isActive`, `isAvailable`, `guestSessionId`, `version`, `branchRevision`, `trigger`, `occurredAt`...) |
| Chống trùng | Bỏ qua nếu `seenEventIds.has(event.eventId)` |
| Chống cũ / sai thứ tự | Bỏ qua nếu `event.version <= localTable.version`; nếu `event.branchRevision > lastBranchRevision + 1` thì gọi lại Snapshot API |
| Kết nối lại và đồng bộ | Tự reconnect với backoff; trong `onConnect` subscribe lại branch và gọi lại Snapshot API để reconcile |
| Xử lý `401` / `403` | `401` (hoặc STOMP ERROR chứa `UNAUTHORIZED`/`TOKEN_EXPIRED`) → dừng reconnect và chuyển về Auth Flow đăng nhập; `403`/`404` → hiển thị lỗi quyền/phạm vi, không retry vô hạn |
| Đổi Branch / Logout | Đổi branch: `sub.unsubscribe()` trước khi subscribe branch mới. Logout: `client.deactivate()` |

Ví dụ luồng tích hợp mẫu (`@stomp/stompjs`):

```ts
const client = new Client({
  brokerURL: `${wsBaseUrl}/ws/table-status`,
  connectHeaders: { Authorization: `Bearer ${accessToken}` },
  reconnectDelay: 2000,
  onConnect: async () => {
    const sub = client.subscribe(`/topic/branches/${branchId}/table-status`, (frame) => {
      const event: TableStatusEvent = JSON.parse(frame.body);
      applyTableStatusEvent(event); // check eventId, version, branchRevision
    });
    const snapshot = await fetchTableStatusSnapshot(branchId, accessToken);
    reconcileSnapshot(snapshot);
  },
  onStompError: (frame) => {
    const message = frame.headers["message"] ?? "";
    if (message.includes("UNAUTHORIZED") || message.includes("TOKEN_EXPIRED")) {
      void client.deactivate();
      onSessionExpired();
    }
  },
});
client.activate();
```

---

## 22. Các giới hạn còn tồn tại

- **Chưa có bản đặc tả chính thức `BM04b` / `ST07` trong repo:** Các trạng thái mở rộng như `RESERVED` chưa được đưa vào để tránh suy diễn sai.
- **Simple Broker nội bộ (Single-node):** `enableSimpleBroker("/topic")` phát event trong cùng JVM. Khi scale nhiều instance Backend, cần nâng cấp lên STOMP Broker Relay hoặc Redis Pub/Sub.
- **Kiểm thử MongoDB cục bộ:** Các bài kiểm thử tích hợp cần biến môi trường `DINEAURA_TEST_MONGOD` trỏ tới binary `mongod` cục bộ.
