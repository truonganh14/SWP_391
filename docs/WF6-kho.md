# Kho nguyên liệu (WF5)

Code đã có trên `main`. Xem [spec WF5](../.sdd/specs/wf5-inventory/SPEC.md). Tài liệu Word và nhánh `feature/wf6` gọi phần này là WF6.

## Chạy cục bộ

Dùng MongoDB replica set riêng cho phát triển. Với cơ sở dữ liệu mới, chọn đúng database trong mongosh rồi chạy [script tạo index](../scripts/inventory-indexes.js). Xem [ADR-006](../.sdd/rfcs/ADR-006-inventory.md) về giao dịch và xử lý khi kho mất kết nối. Không chạy script trên Atlas dùng chung nếu chưa được phép.

Khởi động backend và admin theo hướng dẫn dự án. Đăng nhập admin tại cổng 3001, chọn **Kho nguyên liệu** hoặc mở `/inventory`. OWNER và MANAGER chọn chi nhánh có quyền quản lý. KDS và STAFF dùng chi nhánh đã gán.

## Xuất Excel

Chọn **Xuất dữ liệu Excel** để tải dữ liệu đã lưu. Tồn kho giữ bộ lọc tên và tồn thấp. Với báo cáo và thẻ kho, bấm **Xem dữ liệu** trước để áp dụng kỳ cần xuất. OWNER có thể xuất các kho được cấp quyền trong cùng một file. Phiếu chuyển xuất toàn chuỗi chỉ xuất hiện một lần. Giá trị tồn cuối kỳ là ước tính theo giá vốn hiện tại tại từng kho.

Trong **Định lượng & giá vốn**, chọn **Xuất định lượng Excel** để lấy các công thức đã lưu. Chọn một chi nhánh để xuất giá vốn hoặc chọn tất cả để xuất số phần còn nấu được. Nguyên liệu, nhà cung cấp và định lượng dùng đúng cột mẫu để nhập lại. Mỗi lần nhập tối đa 500 dòng, giữ các dòng của cùng một món trong cùng tệp.

Phiếu, lịch sử và tồn đầu kỳ chỉ dùng để đối chiếu. Tồn đầu kỳ và hủy hàng đọc các biến động OPENING và WASTE từ thẻ kho, có thể mất thêm thời gian với danh mục lớn. Quyền xem giá vốn và thẻ kho áp dụng cả khi xuất.

## Nhập Excel

Mở màn hình cần nhập, chọn **Tải Excel mẫu**, thay các dòng ví dụ bằng dữ liệu cần nhập rồi chọn **Nhập Excel**. Giữ hàng tiêu đề và thứ tự cột ở trang tính đầu tiên. Giới hạn 5 MB và 500 dòng. Không tải lại mẫu nguyên liệu hoặc tồn đầu kỳ nguyên trạng nếu kho đã có dữ liệu đó.

- OWNER có thể chọn **Ghi đè các dòng trùng tên trong danh mục** khi nhập nguyên liệu hoặc nhà cung cấp. Kiểm tra giá trị cũ và số dòng cập nhật trước khi xác nhận. Tên mới được thêm, tên đã có giữ ID và thay các trường trong mẫu, kể cả ô liên hệ trống. Giữ nguyên đơn vị gốc. Muốn sửa số lượng đã ghi sổ, dùng kiểm kê. Hệ thống gửi từng dòng theo thứ tự. Nếu có lỗi khi lưu, các dòng đã thành công vẫn được giữ lại.
- Định lượng dùng chung cho tất cả chi nhánh. Để **Nhập Excel nhiều món** và tải mẫu ba cột, hoặc chọn một món để dùng mẫu hai cột. Mỗi món trong tệp sẽ được thay toàn bộ công thức sau khi xác nhận. Nếu lưu lỗi, chỉ các món chưa lưu còn trong bảng. Chọn **Tất cả chi nhánh** để so sánh số phần theo từng kho được phép xem. Chọn riêng một chi nhánh để xem giá vốn và lãi gộp. Lựa chọn này chỉ lọc báo cáo, công thức vẫn áp dụng cho toàn chuỗi. Kiểm kê yêu cầu mở phiếu. Nhận hàng yêu cầu chọn phiếu đang chuyển. Với kiểm kê và nhận hàng, ghi đủ nguyên liệu kể cả dòng có số lượng 0.
- Tồn đầu kỳ, định lượng, kiểm kê, hủy hàng và chuyển kho dùng đơn vị gốc. Phiếu nhập dùng đơn vị mua, hạn dùng tùy chọn theo YYYY-MM-DD.
- Sau khi chọn tệp, bấm trực tiếp vào từng ô để sửa số liệu, thêm hoặc bỏ dòng. Hệ thống kiểm tra lại dữ liệu khi sửa. Nếu tên cột sai, cần sửa tệp theo mẫu. Nếu dữ liệu trong dòng sai, có thể sửa trên màn hình rồi lưu. Hủy nhập sẽ trở về phiếu đang soạn.
- Khi nhập phiếu, chọn nhà cung cấp, chi nhánh hoặc ghi lý do theo từng loại phiếu rồi bấm lưu. Không tự xác nhận phiếu nhập. Nếu lưu danh mục bị gián đoạn, bảng chỉ giữ lại những dòng chưa nhận được xác nhận thành công. Kiểm tra danh mục trước khi thử lại.
- Sau khi lưu, dùng **Sửa** cho danh mục và phiếu nhập nháp. Muốn sửa số lượng đã ghi sổ, OWNER hoặc MANAGER chọn **Tồn kho → Tạo phiếu kiểm kê** trên dòng cần điều chỉnh. Nhập số thực tế vào dòng đầu tiên. Các dòng khác được điền theo số tồn sổ không âm. Kiểm tra số đếm, lý do, lưu và gửi kiểm kê. Nếu vượt ngưỡng, chờ OWNER duyệt. Phiếu đã xác nhận và lịch sử giao dịch được giữ nguyên.

## Kịch bản nghiệm thu cục bộ

1. OWNER tạo nguyên liệu thịt bò, đơn vị gốc g, đơn vị mua kg, hệ số 1000, tồn tối thiểu 500. Thêm nhà cung cấp và chọn Định lượng món từ Thực đơn gốc. Gán 80 g cho một phần phở đã bán tại chi nhánh.
2. Nhập tồn đầu kỳ 160 g, đơn giá 200 ₫ mỗi g. Có thể dùng tệp xlsx với ba cột bên dưới. Kiểm tra đúng chi nhánh trước khi ghi. Tồn đầu kỳ chỉ ghi một lần cho mỗi nguyên liệu.
3. Khách đặt hai phần. Trước khi nhân viên duyệt, máy khách khác chỉ thêm được tối đa số phần còn lại. Nhân viên bấm Duyệt: thẻ kho có tổng xuất 160 g ngay lúc duyệt, tồn bằng 0, khách thấy hết món mà không tải lại trang; bếp bấm Bắt đầu nấu không trừ thêm. Huỷ một phần trước khi nấu thì thẻ kho có dòng cộng trả 80 g.
4. Tạo phiếu nhập 1 kg giá 260.000 ₫ rồi xác nhận. Kiểm tra tồn 1.000 g, giá vốn 260 ₫ mỗi g, số phần còn nấu được là 12. Nếu Manager đã chủ động báo hết thì việc nhập hàng phải giữ nguyên lựa chọn đó.
5. Bắt đầu kiểm kê. Ghi hủy 10 g sau thời điểm bắt đầu. Nhập số đếm tại thời điểm bắt đầu là 900 g. Gửi kiểm kê, kiểm tra tồn vẫn là 990 g khi chờ duyệt. OWNER duyệt xong thì tồn là 890 g.
6. Chuyển 100 g sang chi nhánh khác, xác nhận nhận 95 g. Chi nhánh gửi còn 790 g, nơi nhận tăng 95 g. Thẻ kho nơi gửi ghi hao hụt 5 g, số tồn không bị trừ lần hai.

| Tên nguyên liệu | Số lượng theo đơn vị gốc | Đơn giá theo đơn vị gốc |
|---|---:|---:|
| Thịt bò | 160 | 200 |

## Kiểm thử

- Backend dùng biến DINEAURA_TEST_MONGOD trỏ tới mongod.exe. Chạy `./mvnw.cmd test "-Dtest=InventoryIntegrationTest,OrderStockServiceTest"`. Test tích hợp khởi tạo replica set cục bộ, giữ thư mục dữ liệu tạm theo cách của bộ test trên Windows.
- Trong admin-fe chạy `node --experimental-vm-modules --test tests/inventory.test.mjs tests/inventoryViews.test.mjs`. Test render React dùng dữ liệu mẫu và không kiểm tra bố cục bằng trình duyệt.

Trên Windows, nhiều test MongoDB giữ thư mục tạm sau mỗi lần chạy. Có thể chuyển tệp tạm vào target trong phiên PowerShell dành riêng cho test để tránh làm đầy ổ hệ thống.

```powershell
$tempRoot = (New-Item -ItemType Directory -Path target/wf6-test-temp -Force).FullName
$env:TEMP = $tempRoot
$env:TMP = $tempRoot
./mvnw.cmd test "-Djava.io.tmpdir=$tempRoot"
```
