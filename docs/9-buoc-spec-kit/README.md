# 9 bước Spec Kit của DineAura

Mở lần lượt từ bước 1 đến bước 9. Mỗi file có nội dung thật của cả 5 WF, lấy từ spec và code trong repo này.

| Bước | Trong file có gì |
|---|---|
| [1. Constitution](1-constitution.md) | 9 luật cứng, mỗi luật có ví dụ và hậu quả nếu vi phạm |
| [2. Specify](2-specify.md) | Tình huống có số liệu, toàn bộ luật, AC và API của 5 WF |
| [3. Clarify](3-clarify.md) | Câu đã rõ, câu còn mở và lựa chọn |
| [4. Plan](4-plan.md) | Luồng chính của mỗi WF: màn hình → class → collection |
| [5. Checklist](5-checklist.md) | 45 câu hỏi và nhận xét spec đang thế nào |
| [6. Tasks](6-tasks.md) | Một việc mẫu và cả danh sách của mỗi WF |
| [7. Analyze](7-analyze.md) | Vấn đề lớn nhất của mỗi WF, code QR trước và sau khi sửa |
| [8. Implement](8-implement.md) | Code thật, số liệu chạy thử và code test |
| [9. Converge](9-converge.md) | 12 việc còn mở: hiện tại, xong khi nào, ai chốt |

Dòng có mũi tên ▸ là phần gập lại, bấm vào để mở.

## Năm luật đi từ yêu cầu tới code

Mỗi người nói một dòng: mở bước 2 chỉ vào luật, rồi mở bước 8 chỉ vào code và test.

| WF | Người nói | Luật | Code |
|---|---|---|---|
| WF1 Tài khoản | (nhóm điền) | BR1-8: Nhập sai mật khẩu 5 lần thì khoá 15 phút | [AuthService.java](../../src/main/java/com/dineaura/auth/AuthService.java) |
| WF2 Nhà hàng, bàn | Đức | BR2-10: Nhiều khách quét một QR chỉ mở một phiên | [TableStatusService.java](../../src/main/java/com/dineaura/table/TableStatusService.java) |
| WF3 Thực đơn, thanh toán | Tùng | BR3-21: Một phiên bàn chỉ trả tiền một lần | [PaymentLifecycleService.java](../../src/main/java/com/dineaura/payment/PaymentLifecycleService.java) |
| WF4 Gọi món, bếp | Trường Anh | BR4-7: Trạng thái món không được nhảy cóc | [OrderItemStatus.java](../../src/main/java/com/dineaura/order/OrderItemStatus.java) |
| WF5 Kho | Linh | BR5-10: Mỗi món chỉ trừ kho một lần | [StockLedger.java](../../src/main/java/com/dineaura/inventory/StockLedger.java) |

## Cách nói trong 5 phút

1. Bước 1: đọc ba luật SEC-04, DATA-02, PAY-01.
2. Bước 4: chọn một luồng, ví dụ từ đặt món tới lúc mang ra.
3. Bước 2 và bước 8: năm luật ở bảng trên.
4. Bước 7, phần WF2: code quét QR trước và sau khi sửa.
5. Bước 9: nói việc còn mở.

Bước 3, 5, 6 chỉ mở lướt, hội đồng hỏi thì vào chi tiết.

> "Nhóm em áp dụng đủ 9 bước cho 5 phần ngày 18/12, khi phần lớn code đã có. Nhờ so lại code với spec, nhóm em tìm ra và sửa được lỗi mở hai phiên cho một bàn."

Đừng nói là làm đủ 9 bước trước khi code: lịch sử git cho thấy code nền có từ 05/12.

## Lưu ý

- Các file ở đây là **bản trình bày**. Bản gốc nằm trong [`.sdd/`](../../.sdd/README.md); hai nơi khác nhau thì bản gốc đúng.
- Đổi bản gốc hoặc code thì cập nhật lại đoạn trích ở đây.
- Bài nói 20 phút cho cả dự án: [HUONG_DAN_TRINH_BAY.md](../HUONG_DAN_TRINH_BAY.md).
