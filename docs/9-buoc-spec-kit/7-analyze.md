# Bước 7. Analyze: soát chéo

**Để làm gì:** So spec, plan, tasks, luật chung và code để tìm chỗ lệch hoặc thiếu.

**Lời nói mẫu:**

> "Bước này có giá trị nhất với nhóm em. Nó chỉ ra lỗi thật: hai khách quét cùng một QR có thể mở hai phiên bàn."

## Cách soát

Lấy từng luật trong spec, tìm code thực hiện và test kiểm nó. Thiếu một trong ba, hoặc ba bên nói khác nhau, thì ghi thành vấn đề.

## WF1 Tài khoản

### Vấn đề đáng nói nhất: API thiếu khai báo quyền

| Mục | Nội dung |
|---|---|
| Spec, luật nói | SEC-03: mọi API trừ nhóm công khai phải có `@PreAuthorize` |
| Code thì | 8 API chỉ được chặn ở `SecurityConfig` theo đường dẫn |
| Hậu quả | Đổi đường dẫn mà quên sửa cấu hình là mất chặn |
| Xử lý | Thêm `@PreAuthorize`. Quyền thực tế không đổi |

### Tất cả vấn đề

| # | Mức | Loại | Nội dung | Tình trạng |
|---|---|---|---|---|
| A1 | CAO | Constitution | SEC-03 yêu cầu `@PreAuthorize`; 6 API của `RestaurantController` và 2 API của `UserController` chỉ chặn bằng route | Đã sửa hôm nay (T105) |
| A2 | TRUNG BÌNH | Thiếu test | BR1-20 chưa có test ở interceptor | Đã thêm (T104) |
| A3 | TRUNG BÌNH | Mơ hồ | BR1-16 → BR1-18 là đoạn văn, không theo EARS, không có AC | Còn mở (T106) |
| A4 | THẤP | Thừa | `@RequirePlan` có code nhưng không API nào dùng | Còn mở (T107) |
| A5 | THẤP | Thiếu thông tin | Chưa ghi người phụ trách | Chờ trưởng nhóm |

Bản gốc: [Báo cáo soát](../../.sdd/reviews/wf1-auth-review-2026-12-18.md)

## WF2 Nhà hàng, bàn

### Vấn đề đáng nói nhất: Một bàn mở hai phiên

| Mục | Nội dung |
|---|---|
| Spec, luật nói | BR2-10: hai khách quét cùng lúc chỉ mở một phiên và giữ bàn |
| Code thì | Kiểm "chưa có phiên" rồi mới lưu, không có khoá |
| Hậu quả | Hai khách cùng bàn có hai giỏ, hai hoá đơn; sơ đồ vẫn báo bàn trống |
| Xử lý | Mở phiên trong khoá qua `TableStatusService` |

**Trước khi sửa** (`GuestSessionService`, rút gọn):

```java
// Hai máy cùng thấy "chưa có phiên" thì cả hai cùng lưu
var exact = sessionRepository
        .findFirstByRestaurantIdAndBranchIdAndTableIdAndEndedAtIsNull(restaurantId, branchId, tableId);
if (exact.isPresent()) return exact.get();
GuestSession s = new GuestSession();
...
return sessionRepository.save(s);
```

**Sau khi sửa:**

```java
String sessionId = tableStatus.openGuestSessionForTable(restaurantId, branchId, table.getId())
        .tableStatus().guestSessionId();
```

| Lúc | Máy 1 | Máy 2 | Trước | Sau |
|---|---|---|---|---|
| 1 | Tìm phiên: không có | Tìm phiên: không có | Cả hai đi tiếp | Cả hai xin khoá |
| 2 | Lưu phiên A | Lưu phiên B | **Hai phiên** | Máy 1 mở phiên A, máy 2 chờ |
| 3 | | | Bàn vẫn trống | Máy 2 thấy phiên A, vào chung |

### Tất cả vấn đề

| # | Mức | Loại | Nội dung | Tình trạng |
|---|---|---|---|---|
| A1 | NGHIÊM TRỌNG | Code khác spec | Khách quét QR không đi qua chỗ mở phiên có khoá: hai máy quét cùng lúc tạo hai phiên, bàn không được giữ (BR2-10, INV-1) | Đã sửa (T207). Test mới rớt trên code cũ, qua trên code mới |
| A2 | CAO | Code bị mất | Merge `925f4e6` ghi đè code trạng thái bàn và nhân sự của commit `378c114`, làm rớt 7 test admin-fe | Đã khôi phục (T205) |
| A3 | TRUNG BÌNH | Code khác spec | Bộ nhập file bỏ dấu khi so tên nên gộp nhầm "Sân" và "Sàn" | Đã sửa (T208) |
| A4 | TRUNG BÌNH | Thiếu test | BR2-13 → BR2-19, BR2-21 chưa có test | Đã thêm (T202 → T204) |
| A5 | TRUNG BÌNH | Chưa chốt | BR2-10 bản 1.9.0 đổi sự kiện so với bản 1.8.0, người phụ trách chưa xác nhận | Còn mở (T209) |
| A6 | THẤP | Thiếu test | Chưa test đọc `.xlsx` thật | Còn mở (T210) |

Bản gốc: [Báo cáo soát](../../.sdd/reviews/wf2-restaurant-review-2026-12-18.md)

## WF3 Thực đơn, thanh toán

### Vấn đề đáng nói nhất: Giá món có thể lẻ

| Mục | Nội dung |
|---|---|
| Spec, luật nói | ENG-02: tiền là VND số nguyên |
| Code thì | Giá món lưu kiểu `Double` |
| Hậu quả | Giá 45.000,5đ vẫn lưu được, tổng tiền có thể lệch |
| Xử lý | Chưa sửa. Chờ Tùng chốt vì đụng dữ liệu cũ (T304) |

### Tất cả vấn đề

| # | Mức | Loại | Nội dung | Tình trạng |
|---|---|---|---|---|
| A1 | TRUNG BÌNH | Thiếu test | BR3-14 chưa có test | Đã thêm (T303) |
| A2 | TRUNG BÌNH | Constitution | ENG-02 yêu cầu VND số nguyên, giá món lưu `Double` | Còn mở (T304), cần chủ WF chốt vì đụng dữ liệu đã có |
| A3 | THẤP | Thiếu yêu cầu | Đổi định mức suất không ghi nhật ký, BR3-14 không nhắc | Còn mở (T305) |
| A4 | THẤP | Chưa nghiệm thu | Casso chưa chạy với tài khoản thật trong lần kiểm này | Còn mở (T306) |

Bản gốc: [Báo cáo soát](../../.sdd/reviews/wf3-menu-payment-review-2026-12-18.md)

## WF4 Gọi món, bếp

### Vấn đề đáng nói nhất: Spec không nhắc việc tự thử lại

| Mục | Nội dung |
|---|---|
| Spec, luật nói | BR4-5: giỏ cũ thì trả `CART_CONFLICT` |
| Code thì | Code đọc lại giỏ và thử tới 5 lần trước khi báo lỗi |
| Hậu quả | Không mất món của khách, nhưng người đọc spec hiểu sai cách chạy |
| Xử lý | Chưa sửa. Chờ Trường Anh chốt câu chữ (T408) |

### Tất cả vấn đề

| # | Mức | Loại | Nội dung | Tình trạng |
|---|---|---|---|---|
| A1 | NGHIÊM TRỌNG | Code khác spec | Luồng vào bàn bằng QR không giữ bàn và có thể mở hai phiên (BR4-1, INV-1) | Đã sửa (T207 của WF2) |
| A2 | CAO | Thiếu test | BR4-11 liên quan tiền mà chưa có test | Đã thêm (T403) |
| A3 | CAO | Thiếu test | BR4-1 → BR4-5, BR4-12 → BR4-16 chưa có test | Đã thêm (T401, T402, T404, T405) |
| A4 | TRUNG BÌNH | Mơ hồ | BR4-5 không nhắc việc tự thử lại | Còn mở (T408) |
| A5 | THẤP | Thiếu yêu cầu | BR4-2 không nhắc phòng tắt | Còn mở (T409) |
| A6 | THẤP | Chưa nghiệm thu | BR4-22, BR4-23, AC4-1 phải chạy tay | Còn mở (T407) |

Bản gốc: [Báo cáo soát](../../.sdd/reviews/wf4-ordering-review-2026-12-18.md)

## WF5 Kho

### Vấn đề đáng nói nhất: Hai nơi ghi hai múi giờ

| Mục | Nội dung |
|---|---|
| Spec, luật nói | BR5-24: báo cáo theo múi giờ nhà hàng |
| Code thì | Mục 5 của spec và code dùng giờ Việt Nam |
| Hậu quả | Nhà hàng khác múi giờ xem sai ngày |
| Xử lý | Chưa sửa. Chờ Linh chốt (T511) |

### Tất cả vấn đề

| # | Mức | Loại | Nội dung | Tình trạng |
|---|---|---|---|---|
| A1 | CAO | Mâu thuẫn trong spec | BR5-24 ghi múi giờ nhà hàng, quy ước ở mục 5 ghi giờ Việt Nam; code theo giờ Việt Nam | Còn mở (T511), Linh chốt |
| A2 | CAO | Thiếu test | Nhiều mã lỗi và luật BR5 không có test riêng | Đã thêm (T510) |
| A3 | TRUNG BÌNH | Chưa đo | Chỉ tiêu hiệu năng mục 6 chưa được đo | Còn mở (T512) |
| A4 | TRUNG BÌNH | Lệch quy ước | Lỗi xung đột trả 400, quy ước chung là 409 | Còn mở (T509), Linh chốt |
| A5 | THẤP | Luật chưa dùng tới | BR5-18 chỉ có tác dụng nếu cho huỷ món đã nấu | Còn mở (T513) |
| A6 | THẤP | Chưa nghiệm thu | T502 → T508 chưa chạy tay | Chờ người |

Bản gốc: [Báo cáo soát](../../.sdd/reviews/wf5-inventory-review-2026-12-18.md)

---

[← Bước 6](6-tasks.md) | [Mục lục](README.md) | [Bước 8 →](8-implement.md)
