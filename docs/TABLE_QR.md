# Quản lý, tải xuống và in mã QR theo bàn (WF2-09, WF2-11)

> Gộp từ `TABLE_QR_PRINTING.md` (bản đầy đủ) và `TABLE_QR_CODE.md` (bản ID12). Phần chỉ có ở bản ID12 nằm ở mục 16.

## 1. Tổng quan quản lý QR

Chức năng quản lý và in mã QR cho bàn trong **Admin Frontend (`admin-fe/`)** cho phép quản trị viên xem, sao chép đường link gọi món, tải mã QR ở định dạng ảnh vector/raster (**PNG** & **SVG**), tùy chỉnh bố cục bản in và in mã QR cho:

- **Từng bàn đơn lẻ** (từ trang Quản lý phòng/bàn và Sơ đồ trạng thái bàn WF2-11).
- **Toàn bộ hoặc một số bàn thuộc một khu vực/phòng** (*In QR khu vực*).
- **Toàn bộ hoặc một số khu vực/bàn của cả chi nhánh** (*In toàn bộ QR chi nhánh*), hỗ trợ phân nhóm theo khu vực và tự động chia nhiều trang A4/A5/A6.

Mọi mã QR đều được tạo cục bộ ngay trong trình duyệt từ dữ liệu API đã xác thực (thư viện `qrcode@1.5.4`), không gửi dữ liệu sang bên thứ ba và không tạo `GuestSession` khi xem hoặc in mã QR.

---

## 2. Kết nối với WF2-09

Luồng dữ liệu kết nối trực tiếp với hệ thống Backend WF2 (`http://localhost:3800`) và hợp đồng WF4 Customer Frontend (`origin/feature/wf4-customer`):

| Thành phần | Endpoint / Route | Vai trò |
| --- | --- | --- |
| Hồ sơ nhà hàng (Owner) | `GET /api/restaurants/owned` | Cung cấp `restaurantId`, tên nhà hàng, logo và trạng thái hoạt động |
| Chi tiết chi nhánh | `GET /api/branches/{branchId}` | Xác minh `branchId`, `restaurantId`, trạng thái hoạt động và cờ `isDeleted` theo tenant |
| Danh sách khu vực | `GET /api/rooms/{branchId}` | Lấy toàn bộ khu vực thuộc chi nhánh trong phạm vi quyền |
| Danh sách bàn theo khu vực | `GET /api/tables/?branchId={branchId}` | Lấy danh sách bàn, sức chứa, `isActive`, `isDeleted`, `roomId` |
| Sơ đồ trạng thái bàn (WF2-11) | `GET /api/branches/{branchId}/table-status` | Tái sử dụng chung `TableQrDialog` và `tableQrEntries` để xem/in QR từng bàn |
| Customer QR Entry (WF2-17 / WF4) | `GET /` trên Customer Frontend (`useCustomerSession.ts`) | Đọc 4 tham số định danh để nạp thông tin nhà hàng, chi nhánh, bàn và dẫn sang bước nhập tên khách (WF2-18) |

---

## 3. Nội dung mã QR

Payload được mã hóa vào mã QR chỉ gồm 4 MongoDB ObjectId 24 ký tự hex hợp lệ, đối chiếu từ dữ liệu backend đã xác thực:

- `restaurantId`: ID nhà hàng.
- `branchId`: ID chi nhánh.
- `roomId`: ID khu vực/phòng hiện tại của bàn.
- `tableId`: ID bàn (khóa định danh ổn định; nếu bàn được chuyển sang phòng khác, WF4 `findCustomerTable` vẫn tra cứu chính xác theo `tableId`, và mã QR mới sinh ra sẽ cập nhật `roomId` mới).

**Tuyệt đối không nhúng vào QR:** Access Token, Refresh Token, Guest Token, mật khẩu, Casso secret hay thông tin tài khoản ngân hàng.

---

## 4. Đường dẫn trong mã QR

Định dạng URL theo đúng hợp đồng WF2-09 / WF4:

```text
<VITE_CUSTOMER_BASE_URL>/?restaurantId=<restaurantId>&branchId=<branchId>&roomId=<roomId>&tableId=<tableId>
```

Cấu hình môi trường (`admin-fe/.env.example`):

```env
VITE_API_BASE_URL=http://localhost:3800
VITE_CUSTOMER_BASE_URL=http://localhost:5173
```

Quy tắc kiểm tra tính hợp lệ (`customerQrBase` trong `admin-fe/src/features/tables/qr/tableQr.ts`):

- Không hardcode `localhost` trong bản build production (`import.meta.env.PROD === true`).
- Bản production bắt buộc giao thức `https://`, từ chối địa chỉ loopback (`localhost`, `127.x.x.x`, `0.0.0.0`, `[::1]`), từ chối URL chứa thông tin đăng nhập (`user:pass@`), query/hash sẵn có hoặc trùng origin với Admin Frontend.
- Khi kiểm thử quét thực tế bằng điện thoại trong mạng LAN, cấu hình `VITE_CUSTOMER_BASE_URL` sang địa chỉ IP LAN hoặc tên miền HTTPS mà điện thoại truy cập được.

---

## 5. QR của một bàn

Component: `admin-fe/src/features/tables/qr/SingleTableQrDialog.tsx`, mở qua `components/qr/TableQrDialog.tsx` (tích hợp tại `BranchRoomTablePage.tsx` và `TableStatusDiagramPage.tsx`).

- Tại mỗi **Table Card** có nút **"Xem QR"** và menu thao tác nhanh (**Sao chép link QR**, **Tải QR (PNG)**, **In QR bàn**).
- Tiêu đề modal: **`QR – [Tên bàn]`**.
- Hiển thị đầy đủ thông tin nhận diện: Tên nhà hàng (khi Owner đăng nhập), Tên chi nhánh, Tên khu vực/phòng, Tên bàn, Sức chứa.
- Hiển thị mã QR tương phản cao (`#000000` trên nền `#FFFFFF`, kích thước 768 × 768 px, vùng trắng quiet zone 4 module, mức sửa lỗi `M`).
- Hiển thị hộp **đường link gọi món chính xác** có thể bôi đen/sao chép.
- Các nút thao tác: **Sao chép link** (kèm Toast `"Đã sao chép đường link QR."`), **Tải PNG**, **Tải SVG**, **Mở trang khách**, **In QR**, **Hủy** / **Đóng**.
- Hỗ trợ tùy chỉnh bản in trực tiếp (A4/A5/A6, dọc/ngang, kích thước QR và các trường hiển thị).

---

## 6. In QR theo phòng

Component: `admin-fe/src/features/tables/qr/RoomQrPrintDialog.tsx`.

- Tại mỗi **Room Card**, nút **"In QR khu vực"** mở hộp thoại xem trước và in cho khu vực đó.
- Hiển thị thanh thông tin: Tên nhà hàng, Tên chi nhánh, Tên khu vực, Số bàn hợp lệ.
- Hiển thị trạng thái kiểm tra trước khi in: **"Tổng số bàn hợp lệ: X"**, **"Tổng số QR sẵn sàng: Y"** và ghi chú số bàn đã loại bỏ (bàn ẩn/vô hiệu hóa hoặc đã xóa mềm).
- Chỉ lấy các bàn hợp lệ thuộc đúng khu vực và chi nhánh đang chọn; không bao gồm bàn của khu vực khác, chi nhánh khác hoặc bàn không hợp lệ.
- Hỗ trợ chọn in linh hoạt: **Chọn tất cả**, **Bỏ chọn tất cả**, tick chọn từng bàn (`In [Tên bàn]`), hiển thị bộ đếm **"Đã chọn X/Y bàn"** và **"[N] mã QR sẽ in"**.
- Nếu khu vực không có bàn hợp lệ: hiển thị trạng thái rỗng và vô hiệu hóa nút in.

Hai hộp thoại in phòng và chi nhánh tự quản lý vòng đời tạo batch, lựa chọn QR sẵn sàng và thử lại các mục lỗi (hook dùng chung `useQrPrintBatch.ts` trước đây đã bỏ vì không còn được dùng). Mỗi dialog giữ cách nhóm, cài đặt, bố cục xem trước và thao tác in riêng theo phạm vi hiện tại.

---

## 7. In QR cả chi nhánh

Component: `admin-fe/src/features/tables/qr/BranchQrPrintDialog.tsx`.

- Tại thanh công cụ trang Quản lý phòng/bàn, nút **"In toàn bộ QR chi nhánh"** mở hộp thoại xem trước toàn chi nhánh.
- Bản in có **Branch Print Header**: Logo/nhãn DineAura, Tên nhà hàng, `CHI NHÁNH: [Tên chi nhánh]`, Ngày in, Tổng số khu vực và Tổng số bàn sẽ in.
- Phân nhóm rõ ràng theo từng khu vực (kèm tiêu đề khu vực có `break-after: avoid` để không bị tách khỏi thẻ bàn đầu tiên).
- Hỗ trợ **Chọn tất cả**, **Bỏ chọn tất cả**, tick theo từng khu vực hoặc từng bàn, tự động loại trùng và không bỏ sót bàn hợp lệ.
- Tự động phân nhiều trang A4/A5/A6 mà không cắt thẻ QR.

---

## 8. Tải ảnh PNG

Service: `admin-fe/src/features/tables/qr/tableQrService.ts` & `QRDownloadActions.tsx`.

- Xuất PNG vuông **768 × 768 px**, `margin: 4` (quiet zone 4 module), `errorCorrectionLevel: "M"`, màu đen `#000000` trên nền trắng `#FFFFFF`.
- Xác minh ảnh giải mã thành công (`Image.decode()`) trước khi cho phép tải hoặc in.
- Quy tắc đặt tên file chuẩn hóa (`qrFilename` trong `tableQr.ts`):

```text
DineAura_[Branch]_[Room]_[Table].png
```

Mọi ký tự không hợp lệ cho hệ thống file (`<>:"/\|?*` và ký tự điều khiển) được chuẩn hóa an toàn, bảo toàn chữ tiếng Việt NFC và giới hạn độ dài từng đoạn (tối đa 32 ký tự).

---

## 9. Tải ảnh SVG

Thư viện `qrcode@1.5.4` đã có sẵn trong `admin-fe/package.json` hỗ trợ sinh vector SVG trực tiếp thông qua `toString(url, { type: "svg", margin: 4, errorCorrectionLevel: "M", color: { dark: "#000000", light: "#ffffff" } })`.

- Không cần thêm dependency mới.
- File tải xuống có tên theo quy tắc `DineAura_[Branch]_[Room]_[Table].svg`, giữ nguyên độ sắc nét vô hạn khi in khổ lớn hoặc đưa vào thiết kế in ấn chuyên nghiệp.

---

## 10. Xem trước khi in

Component: `admin-fe/src/features/tables/qr/QRPrintPreview.tsx`.

Hỗ trợ đầy đủ tùy chỉnh trước khi in hoặc lưu PDF qua Browser Print:

- **Khổ giấy (Page Size):** `A4` (210 × 297 mm), `A5` (148 × 210 mm), `A6` (105 × 148 mm).
- **Hướng giấy (Orientation):** Dọc (`Portrait`) và Ngang (`Landscape`).
- **Số QR mỗi hàng (Layout):** `2`, `3`, `4` QR mỗi hàng (tự động giới hạn an toàn trên khổ nhỏ như A6/A5 để kích thước QR vật lý luôn >= 27 mm và quét được).
- **Kích thước QR (QR Size):** `Nhỏ`, `Vừa` (khuyên dùng), `Lớn` — ánh xạ trực tiếp sang kích thước vật lý `mm` phù hợp từng khổ giấy và số cột.
- **Tùy chọn nội dung hiển thị:** Logo, Tên nhà hàng, Tên chi nhánh, Tên khu vực, Sức chứa, Đường link, Hướng dẫn quét mã.
- **Lưu PDF:** Người dùng chọn **"Save as PDF"** trong hộp thoại Browser Print; quy tắc `@page tableQr` động đảm bảo PDF xuất ra đúng khổ giấy và hướng giấy đã chọn.

---

## 11. Bố cục trang in

Stylesheet: `admin-fe/src/features/tables/qr/qr-print.css` (được import từ `admin-fe/src/features/tables/qr/tableQr.css`).

- Sử dụng `createPortal(..., document.body)` kết hợp quy tắc `@media print`:
  - `body:has(> .table-qr-print) > :not(.table-qr-print) { display: none !important; }` ẩn hoàn toàn Sidebar, Header, Toolbar, Dashboard và Dialog controls.
  - Quy tắc `@page tableQr` động hỗ trợ `A4 portrait`, `A4 landscape`, `A5 portrait`, `A5 landscape`, và kích thước vật lý tường minh `105mm 148mm` / `148mm 105mm` cho `A6` (tương thích đa trình duyệt Chromium/Edge/Firefox).
- Thiết kế thẻ in `QRPrintCard.tsx` theo bộ nhận diện DineAura:
  - Primary accent `#C14618` (chỉ ở thanh viền trên/nhãn thương hiệu, không đặt sau hay đè lên mã QR).
  - Nền in `#FFFFFF`, chữ `#1A1410`, khung QR nền trắng tuyệt đối.
  - Hướng dẫn: *"Quét mã QR để xem thực đơn và đặt món tại bàn."* (và *"Xin vui lòng giữ nguyên mã QR tại bàn."* trên bản in đơn).
  - Mỗi thẻ áp dụng `break-inside: avoid; page-break-inside: avoid;` cùng luồng `inline-flex` chống cắt thẻ khi sang trang.
- Sau khi in hoặc hủy hộp thoại in, giao diện Admin Dashboard trở lại trạng thái bình thường.

---

## 12. Bảo mật

- **Cách ly nhà hàng và chi nhánh:** Mọi dữ liệu bàn/phòng chỉ đọc từ API đã xác thực JWT (`Authorization: Bearer <token>`), đồng thời kiểm tra khớp `restaurantId`, `branchId`, `roomId` trước khi sinh URL.
- **Phân quyền (RBAC):**
  - **Owner:** Xem, tải và in mã QR cho các chi nhánh thuộc nhà hàng sở hữu (`GET /api/restaurants/owned` + `branch.restaurantId === restaurant.id`).
  - **Manager:** Xem, tải và in mã QR cho chi nhánh được phân công (`GET /api/branches/{branchId}` đã qua `TenantService` và đối chiếu `profile.restaurantId` khi có). Truy cập chi nhánh ngoài phạm vi bị Backend chặn `404/403` và không hiển thị QR.
  - **Staff / KDS:** Không có quyền sinh/in QR hàng loạt tại trang quản lý phòng/bàn.
- **Không lộ bí mật:** URL khách hoàn toàn công khai theo cơ chế WF2-09, không chứa JWT quản trị hay thông tin nhạy cảm.
- **Chặn bàn không hợp lệ:** Bàn bị xóa mềm (`isDeleted === true`) bị ẩn nút Xem QR và loại khỏi mọi luồng in; bàn/khu vực/chi nhánh vô hiệu hóa (`isActive !== true`) không cho tải hoặc in QR.

---

## 13. Xử lý lỗi

Xử lý rõ ràng tất cả các trạng thái lỗi mà không bao giờ tạo QR giả/placeholder:

- **Chưa cấu hình hoặc URL Customer Frontend không hợp lệ:** Hiển thị thông báo cụ thể và khóa nút in.
- **Nhà hàng / Chi nhánh / Khu vực / Bàn không hoạt động hoặc đã xóa mềm:** Hiển thị lý do cụ thể (`analyzeQrScope`) và vô hiệu hóa tải/in.
- **Khu vực hoặc chi nhánh trống bàn:** Hiển thị trạng thái rỗng và vô hiệu hóa nút in.
- **Lỗi API 401 / 403 / 404 / lỗi mạng:** Kế thừa cơ chế xử lý phiên và lỗi của `BranchDetailLayout` và `BranchRoomTablePage` (401 chuyển đăng nhập lại, 403/404 báo đúng phạm vi, lỗi mạng cho phép thử lại).
- **Lỗi sinh mã QR từng bàn trong danh sách hàng loạt:** Đánh dấu rõ từng bàn lỗi, không đưa vào vùng in, hiển thị cảnh báo khi `Tổng số bàn hợp lệ !== Tổng số QR sẵn sàng`, và cung cấp nút **"Thử tải lại mã lỗi"**.
- **Lỗi Clipboard API ở môi trường không bảo mật hoặc trong modal `<dialog>`:** Tự động fallback sao chép bên trong `<dialog[open]>` để tránh tình trạng `document.body` bị `inert`, và hiển thị thông báo phù hợp nếu bị chặn.
- **Lỗi giải mã ảnh trước khi in:** Hiển thị cảnh báo ngay trong hộp thoại và cho phép thử in lại.

---

## 14. Kiểm thử

Kết quả kiểm thử thực tế đã chạy trên nhánh `feature/wf2-restaurant-table`:

1. **Kiểm tra TypeScript và build production (`admin-fe`):**
   - `npm.cmd run build` (`tsc --noEmit && vite build`) — **PASS** (0 lỗi TypeScript, bundle thành công).
2. **Kiểm thử đơn vị frontend (`admin-fe/tests/tableQr.test.mjs` và toàn bộ suite):**
   - `npm.cmd test` — **40/40 PASS**, bao gồm:
     - Kiểm tra hợp lệ hóa URL production/dev (`customerQrBase`).
     - Lọc bàn hoạt động/ẩn/xóa mềm, khử trùng lặp, tên file PNG & SVG, di chuyển bàn sang phòng khác.
     - Sinh ảnh PNG 768×768 nền trắng và **giải mã ngược bằng `jsQR`** khớp 100% URL khách; xác minh SVG markup hợp lệ.
     - Kiểm tra `analyzeQrScope`, RBAC `resolveQrRestaurant` (Owner, Manager, Staff, KDS, khác tenant), và `computePrintMetrics` trên toàn bộ tổ hợp A4/A5/A6 × Portrait/Landscape × 1–4 cột × Small/Medium/Large.
     - Hồi quy toàn bộ test Auth, Branch, Branch Detail, Branch Staff, Restaurant Form, Room/Table và Table Status Diagram (WF2-11).
3. **Kiểm tra trên trình duyệt và file PDF (Headless Chrome CDP):**
   - Kiểm thử trực tiếp trên Chrome thực:
     - Single Table QR (`QR – Table 1`), URL hiển thị khớp hoàn toàn ảnh PNG giải mã bằng `jsQR` và mở đúng Customer Entry với đủ 4 tham số.
     - Tải PNG (`DineAura_Branch 1_Daisy Room_Table 1.png`) và tải SVG (`DineAura_Branch 1_Daisy Room_Table 1.svg`).
     - Sao chép link hiển thị Toast `"Đã sao chép đường link QR."` cả trong modal và cấp ứng dụng.
     - Bàn xóa mềm bị ẩn nút Xem QR; bàn vô hiệu hóa báo cảnh báo và khóa in; phòng trống hiển thị trạng thái rỗng và khóa in.
     - In khu vực (`Daisy Room` — 6 bàn hợp lệ, loại bỏ bàn ẩn/xóa mềm và không dính bàn của `Lily Room`), chọn/bỏ chọn từng bàn.
     - In toàn chi nhánh (12 bàn chia 2 nhóm `Daisy Room` & `Lily Room`): ẩn hoàn toàn `#root` khi `@media print`, thẻ có `break-inside: avoid`, xuất PDF thực tế qua `Page.printToPDF`:
       - **A4 Portrait**: `/MediaBox [0 0 595 842]`, tự chia **4 trang** không cắt thẻ.
       - **A4 Landscape (3 cột)**: `/MediaBox [0 0 842 595]`.
       - **A6 Portrait**: `/MediaBox [0 0 298.08 420]`.
     - Responsive không tràn ngang (`scrollWidth <= clientWidth + 1`) tại 5 mốc: `1440px`, `1280px`, `1024px`, `768px`, `390px`.
     - Hồi quy WF2-11 (`TableStatusDiagramPage`) và kiểm thử quyền **Manager** (xem/in QR chi nhánh được phân công, bị chặn 404 ở chi nhánh không thuộc phạm vi).
4. **Lưu ý kiểm thử quét bằng camera điện thoại thực tế:**
   - Trong môi trường CI/sandbox không có thiết bị di động vật lý, việc kiểm tra khả năng quét đã được xác minh bằng thuật toán giải mã QR thật (`jsQR`) trực tiếp từ ảnh PNG xuất ra trong DOM trình duyệt. Khi kiểm thử bằng điện thoại ngoài thực tế, đặt `VITE_CUSTOMER_BASE_URL` sang địa chỉ mạng (LAN IP hoặc HTTPS public) mà điện thoại truy cập được tới Customer Frontend WF4.

---

## 15. Hướng dẫn sử dụng

1. Đăng nhập tài khoản **Owner** hoặc **Manager** trên Admin Frontend.
2. Mở **Chi Nhánh → Quản lý [Tên chi nhánh] → Quản lý phòng/bàn** (hoặc mở **Bàn & Đơn Hàng** để xem nhanh QR từng bàn).
3. **Xem / Tải / In QR từng bàn:**
   - Nhấn **"Xem QR"** trên thẻ bàn (hoặc dùng menu `...` để **Sao chép link QR**, **Tải QR (PNG)**, **In QR bàn** nhanh).
   - Trong hộp thoại `QR – [Tên bàn]`, kiểm tra đường link, nhấn **Sao chép link**, **Tải PNG**, **Tải SVG**, hoặc mở rộng **Tùy chỉnh bản in** (chọn A6/A5/A4, kích thước, nội dung) rồi nhấn **In QR**.
4. **In QR theo khu vực:**
   - Nhấn **"In QR khu vực"** trên tiêu đề khu vực.
   - Chọn toàn bộ hoặc chọn lọc các bàn cần in, tùy chỉnh khổ giấy, số QR mỗi hàng và nội dung hiển thị, sau đó nhấn **"In toàn bộ mã đã chọn"**.
5. **In toàn bộ QR chi nhánh:**
   - Nhấn **"In toàn bộ QR chi nhánh"** trên thanh công cụ.
   - Kiểm tra số bàn hợp lệ / số QR sẵn sàng, chọn theo từng khu vực hoặc từng bàn, điều chỉnh bố cục bản in và nhấn **"In toàn bộ mã đã chọn"** (chọn máy in hoặc **Save as PDF** trong hộp thoại trình duyệt).

---

## 16. Luồng phía khách, giới hạn và kiểm thử tích hợp (từ bản ID12)

### Khách mở QR

| Bước | API hoặc route | Mục đích |
| --- | --- | --- |
| Khách mở QR | `/` trên Customer Frontend WF4 | Nhận bốn ID từ query string |
| WF4 tải thông tin | `GET /api/customer/restaurants/{restaurantId}/{branchId}?tableId=` | Tải nhà hàng, chi nhánh và tên bàn, tên phòng của khách |
| Khách nhập tên | `POST /api/customer/auth/{restaurantId}/{branchId}/{tableId}` với `{ "name": "…" }` | Backend WF4 mở hoặc lấy phiên đang hoạt động của bàn, tạo Guest và cấp guest token |

Admin không cấp guest token và không tạo phiên. Xem và in QR không gửi POST hay ghi MongoDB.

### Giới hạn của hợp đồng hiện tại

- `roomId` chỉ hỗ trợ định tuyến giao diện. WF4 khôi phục phòng từ danh sách bàn khi bàn đã chuyển khu vực. Việc xác minh lại toàn bộ chuỗi gồm Room và dấu xoá mềm từ phía public thuộc WF4.
- Không có mã công khai độc lập, hạn dùng, phát hành lại hay thu hồi từng mã. Mã giấy đã in dùng lại được nếu bàn được kích hoạt lại. Nếu cần hết hạn hoặc thu hồi, phải duyệt hợp đồng WF4 mới: định danh ngẫu nhiên do server lưu, resolver công khai chỉ trả thông tin định tuyến tối thiểu, thu hồi phía server và xác minh lại quan hệ trước khi mở phiên.
- Trạng thái giữ bàn không ảnh hưởng việc in. Bộ lọc, tìm kiếm trên màn phòng/bàn chỉ ảnh hưởng danh sách hiển thị; in hàng loạt lấy toàn bộ bàn đủ điều kiện.

### Kiểm thử tích hợp

- `RoomTableIntegrationTest` kiểm tra dấu xoá mềm với MongoDB tạm, xác minh bàn của tenant khác không truy cập được và thao tác tạo bàn không ghi cờ từ request.
- `admin-fe/browser-tests/room-table-flow.mjs` chạy với Admin, Spring Boot và MongoDB thử nghiệm. Đặt `DINEAURA_TEST_BACKEND`, `DINEAURA_TEST_FRONTEND` và `DINEAURA_TEST_CUSTOMER_BASE` (khớp `VITE_CUSTOMER_BASE_URL`). Dùng `DINEAURA_CHROMIUM` nếu không dùng browser do Playwright cài.
- Đặt thêm `DINEAURA_TEST_WF4_BACKEND` để kiểm tra mở QR, hiển thị đúng bàn, tạo hoặc dùng lại GuestSession và từ chối chi nhánh của nhà hàng khác. Hai backend thử nghiệm phải dùng chung một MongoDB tạm; bài test tạo dữ liệu thật trong database đó.
