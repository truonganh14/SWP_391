# Hồ sơ và thiết lập nhà hàng

Sprint 1 · ID 9 · Admin Frontend

## Tạo nhà hàng và điều hướng

- Sau khi đăng nhập và xác minh vai trò qua `GET /api/users/me`, ứng dụng gọi `GET /api/restaurants/owned` cho Owner. Hồ sơ tồn tại mở `/{slug}/dashboard`. Mã `404 RESTAURANT_NOT_FOUND` mở `/create-restaurant`. Lỗi mạng, hết thời gian chờ và các mã lỗi khác có thông báo riêng.
- `/create-restaurant` dùng bố cục onboarding hai cột. Mobile hiển thị thương hiệu phía trên form. Form kiểm tra tên sau khi bỏ khoảng trắng đầu cuối, yêu cầu 2–100 ký tự. Khi đang tạo, nút có spinner và chỉ có một POST đang chờ.
- POST thành công dùng slug trả về để mở Dashboard và hiện thông báo. Với `409 ALREADY_OWNED_RESTAURANT`, ứng dụng đọc lại hồ sơ và mở Dashboard tương ứng. Các xung đột khác giữ tên đã nhập để Owner sửa hoặc thử lại.
- Trang Settings nằm tại `/{slug}/dashboard/settings` trong AdminLayout. Mở từ **Hồ sơ người dùng → Cài đặt hệ thống** hoặc Sidebar. Owner truy cập `/settings` được đưa đến URL chính thức. Khi Backend trả slug mới, ứng dụng thay thế mục hiện tại trong lịch sử điều hướng. URL cũ hoặc slug của tenant khác hiển thị trang không tìm thấy với liên kết tới Dashboard của Owner đang đăng nhập.
- Route tạo và route Settings yêu cầu đăng nhập và vai trò Owner. Vai trò lấy từ `GET /api/users/me`, còn Spring Security và cách ly nhà hàng áp dụng quyền cho từng request. `auth.ts` lưu access token trong `sessionStorage` để tải lại cùng tab và xác minh lại token qua Backend trước khi mở route quản trị. Nếu trình duyệt chặn lưu trữ, phiên chỉ tồn tại trong bộ nhớ. Đăng xuất và phiên hết hạn đều xóa token đã lưu. Khi PUT trả 401, các trường đang sửa được giữ trong bộ nhớ và khôi phục khi chính Owner đó đăng nhập lại vào cùng hồ sơ.

## API và ánh xạ trường

Admin Frontend tái sử dụng cấu hình `VITE_API_BASE_URL` và hàm gửi Bearer token trong `auth.ts`. Cả ba API trả hồ sơ trong `data` của envelope. POST trả 201, GET và PUT trả 200. Hợp đồng chi tiết được mô tả trong [Restaurant Management API](RESTAURANT_API.md).

| Trường giao diện | Trường API | Hành vi |
| --- | --- | --- |
| Tên nhà hàng | `name` | Trường duy nhất được gửi khi POST. PUT chỉ gửi khi tên thay đổi. Giao diện áp dụng giới hạn 2–100 ký tự, DTO giới hạn tối đa 120. |
| URL Dashboard | `slug` | Đọc từ phản hồi. Khi POST hoặc PUT có tên, Backend sinh slug từ tên nếu client bỏ qua slug. Slug dùng chữ thường ASCII, số và gạch nối, duy nhất trong MongoDB. |
| Logo | `logoLink` | Đọc URL HTTP(S) đã lưu. Ảnh mặc định của model hiển thị dưới dạng trạng thái “Chưa có logo”. DTO nhận URL hợp lệ, còn Controller chưa có endpoint multipart hoặc upload. |
| Thuế suất | `settings.taxRate` | PUT gửi số JSON từ 0 đến 100. Giao diện áp dụng bước 0,5 và chấp nhận dấu phẩy hoặc dấu chấm thập phân. |
| Tiền tệ | `settings.currency` | PUT hỗ trợ mã ISO 4217. Giao diện cung cấp VND và USD, đồng thời hiển thị mã đã lưu nếu khác danh sách này. |
| Múi giờ | `settings.timezone` | PUT hỗ trợ ID IANA. Giao diện cung cấp Asia/Ho_Chi_Minh, Asia/Bangkok và Asia/Singapore, đồng thời hiển thị giá trị cũ nếu khác danh sách. |
| Số chi nhánh | `visibleBranchCount` | Chỉ đọc. Backend đếm các chi nhánh cùng tenant có `isDeleted` khác `true`, gồm cả chi nhánh đang tạm ngừng. Trường quota `numberOfBranches` tiếp tục dùng theo hợp đồng cũ. |
| Tài khoản ngân hàng | `defaultBankAccount` | DTO có hỗ trợ. Dữ liệu ngân hàng nằm ngoài biểu mẫu ID 9. |
| Owner và trường hệ thống | `ownerId`, subscription, ID, timestamp, status, trial | Backend lấy Owner từ JWT đã xác thực và áp dụng tenant scope cho GET/PUT. Payload của ID 9 chỉ có các trường biểu mẫu được ghi ở trên. |

`POST /api/restaurants/` yêu cầu `name`. `GET /api/restaurants/owned` lấy hồ sơ theo Owner đang xác thực. `PUT /api/restaurants/` cập nhật từng trường được gửi, kể cả trường con của `settings`. Trường bị bỏ qua hoặc có giá trị `null` được Backend giữ nguyên. Ví dụ cập nhật riêng VAT thành 8,5%.

```json
{"settings":{"taxRate":8.5}}
```

## Biểu mẫu thiết lập

- Mỗi lần vào Settings, ứng dụng tải hồ sơ mới hoặc dùng yêu cầu GET đang chạy. Ba skeleton hiển thị trong lúc tải. Lỗi tải giữ nguyên AdminLayout và có nút **Thử lại**. Thiết lập cũ còn thiếu được hiển thị trống hoặc “Chưa cấu hình”.
- **Đã lưu** và **Có thay đổi chưa lưu** phản ánh trạng thái so với phản hồi gần nhất. **Hoàn tác** khôi phục dữ liệu đã tải hoặc đã lưu thành công. **Lưu cài đặt** khả dụng khi có thay đổi hợp lệ. PUT giữ bản nháp nếu thất bại. Khi thành công, phản hồi cập nhật bản đã lưu và URL Settings nếu Backend đổi slug.
- Điều hướng trong app, nút Quay lại và đăng xuất mở hộp thoại xác nhận khi có thay đổi chưa lưu. Tải lại hoặc đóng tab dùng hộp thoại mặc định khi trình duyệt hỗ trợ. Chọn **Ở lại** giữ nguyên bản nháp, còn xác nhận rời trang hoặc tải lại sẽ bỏ bản nháp cục bộ. Sau khi lưu hoặc Hoàn tác, form trở về trạng thái đã lưu.
- Hóa đơn mẫu tính VAT bằng `200.000 × thuế suất / 100`, làm tròn đến đồng. Khách trả bằng tiền hàng cộng VAT. Mức 10% cho tổng 220.000₫, mức 8,5% cho tổng 217.000₫. Mẫu và ngày trên giao diện dùng định dạng tiếng Việt. Thay đổi tiền tệ và múi giờ ở Settings cập nhật cấu hình nhà hàng trong Backend.
- Settings rộng tối đa 768 px. VAT và mẫu hóa đơn, tiền tệ và múi giờ nằm cạnh nhau khi đủ chỗ, rồi xếp dọc ở màn hình hẹp.

## Logo và lưu trữ ảnh

Ảnh từ `logoLink` hiển thị sau khi tải lại hoặc đăng nhập lại. Swagger và Controller hiện chỉ hỗ trợ trường URL. JPG, PNG, WEBP và GIF tối đa 5 MB chọn từ máy được kiểm tra khả năng giải mã và xem trước bằng object URL.

Phương án cần duyệt là lưu tệp trong Amazon S3 với bucket riêng. Backend xác thực Owner và tenant rồi cấp URL ký sẵn có thời hạn ngắn cho một object key duy nhất. Sau khi xác minh định dạng và kích thước upload, Backend trả URL HTTPS ổn định để dùng với `logoLink`. MongoDB chỉ lưu URL. URL ký tải lên và dữ liệu Base64 không đi vào hồ sơ nhà hàng. [Hướng dẫn URL ký sẵn của Amazon S3](https://docs.aws.amazon.com/AmazonS3/latest/userguide/PresignedUrlUploadObject.html)

## Chạy và kiểm thử

Khởi động MongoDB và Backend với profile `dev` để cho phép origin `http://localhost:3001`.

```powershell
./mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
```

Trong terminal riêng, chạy Admin Frontend.

```powershell
cd admin-fe
npm ci
$env:VITE_API_BASE_URL = 'http://localhost:3800'
npm run dev
npm run build
npm test
```

Nếu Windows chặn Vite dò các thư mục cha khi nạp config, thêm `-- --configLoader runner` vào lệnh `npm run dev` và `npm run build`. Admin Frontend hiện chưa có script lint.

Dùng hai tài khoản Owner trong database kiểm thử. Tạo một nhà hàng mới rồi đăng nhập lại để kiểm tra điều hướng. Từ Settings, sửa VAT, tên, tiền tệ và múi giờ, thử Hoàn tác, sau đó lưu và đối chiếu dữ liệu cùng slug qua Swagger hoặc tab Network. Thử chọn một ảnh hợp lệ, ảnh quá 5 MB và tệp sai định dạng. Kiểm tra tại 1440, 1280, 1024, 768 và 390 px. Để chạy bộ kiểm thử tích hợp Backend với MongoDB thật, đặt `DINEAURA_TEST_MONGOD` trỏ đến `mongod.exe` trước khi chạy `./mvnw.cmd test`.

### Kết quả xác minh

| Phạm vi | Kết quả |
| --- | --- |
| Admin Frontend | Build thành công với Vite config loader `runner`. `npm test` đạt 9/9 bài. |
| Backend | Maven đạt 81/81 bài với MongoDB thật. JVM kiểm thử Windows nạp sẵn Byte Buddy agent để Mockito khởi động. Kiểm thử hồ sơ bao gồm đếm chi nhánh chưa xóa, phân quyền và bỏ qua ID được gửi từ client. |
| Chrome với Backend thật | Kiểm tra tạo mới, GET/PUT, tên và thiết lập thuế, tiền tệ, múi giờ, slug mới sau tải lại và trang không tìm thấy cho slug cũ. URL logo đã lưu qua API hiển thị sau tải lại và đăng nhập lại. |
| Giao diện và phục hồi | Kiểm tra 1440, 1280, 1024, 768 và 390 px. Đã thử giữ hoặc bỏ chỉnh sửa khi điều hướng, Quay lại, tải lại và đăng xuất. Kịch bản mất kết nối và timeout dùng lỗi mạng do trình duyệt tạo. Kịch bản phiên hết hạn kiểm tra 401 từ Backend và khôi phục bản nháp sau khi đăng nhập lại. |

### Tệp thay đổi ở lượt hoàn thiện

- `admin-fe/src/main.tsx`, `app/App.tsx`, `shared/auth.ts` và `features/restaurant/components/UnsavedSettingsDialog.tsx` cho router, xác thực khi tải lại và xác nhận rời trang.
- `admin-fe/src/features/restaurant/RestaurantSettingsPage.tsx`, `restaurant.ts`, `restaurantForm.ts`, `restaurant.css` và `admin-fe/tests/restaurantForm.test.mjs` cho số chi nhánh, biểu mẫu, phục hồi bản nháp và kiểm thử.
- `RestaurantService.java`, `RestaurantResponse.java` và `RestaurantIntegrationTest.java` cho trường phản hồi và kiểm thử tích hợp Backend.
- `docs/RESTAURANT_API.md` và tài liệu này cho hợp đồng API, giới hạn upload và bước xác minh.
