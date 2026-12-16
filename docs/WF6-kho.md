# Kho nguyên liệu trên nhánh feature/wf6

Trong [spec của main](../.sdd/specs/wf5-inventory/SPEC.md), kho mang số WF5. Tên WF6 theo tài liệu Word được giữ ở tên nhánh.

## Chạy cục bộ

Dùng MongoDB replica set riêng cho phát triển. Với cơ sở dữ liệu mới, chọn đúng database trong mongosh rồi chạy [script tạo index](../scripts/inventory-indexes.js). Xem [ADR-006](../.sdd/rfcs/ADR-006-inventory.md) về giao dịch và xử lý khi kho mất kết nối. Không chạy script trên Atlas dùng chung nếu chưa được phép.

Khởi động backend và admin theo hướng dẫn dự án. Đăng nhập admin tại cổng 3001, chọn **Kho nguyên liệu** hoặc mở `/inventory`. OWNER và MANAGER chọn chi nhánh có quyền quản lý. KDS và STAFF dùng chi nhánh đã gán.

## Kịch bản nghiệm thu cục bộ

1. OWNER tạo nguyên liệu thịt bò, đơn vị gốc g, đơn vị mua kg, hệ số 1000, tồn tối thiểu 500. Thêm nhà cung cấp và chọn Định lượng món từ Thực đơn gốc. Gán 80 g cho một phần phở đã bán tại chi nhánh.
2. Nhập tồn đầu kỳ 160 g, đơn giá 200 ₫ mỗi g. Có thể dùng tệp xlsx với ba cột bên dưới. Kiểm tra đúng chi nhánh trước khi ghi. Tồn đầu kỳ chỉ ghi một lần cho mỗi nguyên liệu.
3. Khách đặt hai phần. Nhân viên xác nhận rồi bếp bấm Bắt đầu nấu. Kiểm tra thẻ kho có tổng xuất 160 g, tồn bằng 0, khách thấy hết món mà không tải lại trang.
4. Tạo phiếu nhập 1 kg giá 260.000 ₫ rồi xác nhận. Kiểm tra tồn 1.000 g, giá vốn 260 ₫ mỗi g, số phần còn nấu được là 12. Nếu Manager đã chủ động báo hết thì việc nhập hàng phải giữ nguyên lựa chọn đó.
5. Bắt đầu kiểm kê. Ghi hủy 10 g sau thời điểm bắt đầu. Nhập số đếm tại thời điểm bắt đầu là 900 g. Gửi kiểm kê, kiểm tra tồn vẫn là 990 g khi chờ duyệt. OWNER duyệt xong thì tồn là 890 g.
6. Chuyển 100 g sang chi nhánh khác, xác nhận nhận 95 g. Chi nhánh gửi còn 790 g, nơi nhận tăng 95 g. Thẻ kho nơi gửi ghi hao hụt 5 g, số tồn không bị trừ lần hai.

| Tên nguyên liệu | Số lượng theo đơn vị gốc | Đơn giá theo đơn vị gốc |
|---|---:|---:|
| Thịt bò | 160 | 200 |

## Kiểm thử

- Backend dùng biến DINEAURA_TEST_MONGOD trỏ tới mongod.exe. Chạy `./mvnw.cmd test "-Dtest=InventoryIntegrationTest,CookingServiceTest"`. Test tích hợp khởi tạo replica set cục bộ, giữ thư mục dữ liệu tạm theo cách của bộ test trên Windows.
- Trong admin-fe chạy `node --experimental-vm-modules --test tests/inventory.test.mjs tests/inventoryViews.test.mjs`. Test render React dùng dữ liệu mẫu và không kiểm tra bố cục bằng trình duyệt.

Trên Windows, nhiều test MongoDB giữ thư mục tạm sau mỗi lần chạy. Có thể chuyển tệp tạm vào target trong phiên PowerShell dành riêng cho test để tránh làm đầy ổ hệ thống.

```powershell
$tempRoot = (New-Item -ItemType Directory -Path target/wf6-test-temp -Force).FullName
$env:TEMP = $tempRoot
$env:TMP = $tempRoot
./mvnw.cmd test "-Djava.io.tmpdir=$tempRoot"
```
