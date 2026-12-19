# customer-fe: giao diện gọi món cho khách

Ứng dụng web khách mở bằng cách quét QR tại bàn: nhập tên, xem thực đơn, thêm món vào giỏ chung của bàn, đặt món, theo dõi món, gọi nhân viên và thanh toán. Khách không cần tài khoản; backend cấp `guestToken` gắn với phiên bàn.

Quy ước tổ chức thư mục cho cả hai frontend: [`docs/FRONTEND_STRUCTURE.md`](../docs/FRONTEND_STRUCTURE.md).

## Công nghệ

React 19, TypeScript, Vite 7, React Router 7, Axios, Socket.IO Client, i18next (tiếng Việt, tiếng Anh), Tailwind CSS 4, Radix UI, Lucide, react-hot-toast. Yêu cầu Node.js `20.19+` hoặc `22.12+`.

## Chạy

```powershell
npm install
npm run dev      # http://localhost:5173
npm run lint
npm run build
```

Backend phải chạy ở `http://localhost:3800`. Dev server tự chuyển `/api` và `/socket.io` sang backend (xem `server.proxy` trong `vite.config.ts`; đổi địa chỉ backend bằng biến `BACKEND_URL`). Quét QR bằng điện thoại khi dev: chạy `scripts\qr-tunnel.ps1` ở gốc repo.

## Biến môi trường

Copy `.env.example` thành `.env`:

| Biến | Mặc định | Ý nghĩa |
|---|---|---|
| `VITE_APP_API` | `/api` | Gốc REST API; để `/api` thì đi qua proxy của dev server |
| `VITE_APP_SOCKET_URL` | (trống) | Địa chỉ Socket.IO; để trống thì dùng cùng origin |
| `VITE_APP_ENV` | `development` | Môi trường chạy |

## Cấu trúc thư mục

Chia theo **việc khách làm**. Mỗi thư mục trong `features/` có đủ giao diện, hook và file gọi API của việc đó.

```text
src/
├─ main.tsx                 Khởi động app
├─ App.tsx                  Khai báo trang nào ứng với đường dẫn nào
├─ features/
│  ├─ guest/                Quét QR, nhập tên, vào phiên bàn
│  ├─ menu/                 Trang thực đơn, trang chi tiết món
│  ├─ cart/                 Trang giỏ hàng chung, đặt món
│  ├─ orders/               Trang đơn hàng: theo dõi, sửa, đã nhận, báo món sai
│  ├─ payment/              Xem hoá đơn, thanh toán tiền mặt / QR
│  └─ call-staff/           Nút gọi nhân viên
├─ shared/                  Dùng chung: khung trang (HomeShell, Header, BottomNav),
│                           api.ts, socket.ts, kho chung (HomeFeatureContext, useHomeFeature),
│                           constants.ts, types.ts, utils.ts
├─ i18n/                    Câu chữ tiếng Việt, tiếng Anh
└─ styles/                  index.css (Tailwind)
```

**Đọc tên file là biết loại:**

| Tên file | Là gì |
|---|---|
| `...Page.tsx` | Một trang |
| `...Dialog.tsx`, `...Card.tsx`, `...Button.tsx`, `...Row.tsx` | Một mảnh giao diện |
| `use....ts` | Hook: xử lý khi bấm nút |
| `....service.ts` | Gọi API xuống backend |

Thứ tự chạy khi bấm nút: **giao diện → `use...` → `...service` → backend**.

**Nút nào mở file nào:**

| Nút | Giao diện | Hook | Gọi API |
|---|---|---|---|
| Nhập tên vào bàn | `guest/GuestAuthScreen` | `guest/useCustomerGuestAuth` | `guest/customer-auth.service` |
| **+** thêm món | `menu/MenuItemCard` | `cart/useCart` | `cart/cart.service` |
| Đặt món | `cart/CartPage` | `cart/usePlaceOrder` | `orders/order.service` |
| Sửa đơn, xoá món | `orders/EditOrderDialog` | `orders/useOrderEdit` | `orders/order.service` |
| Đã nhận | `orders/OrderItemRow` | (gọi thẳng service) | `orders/order.service` |
| Báo món sai, gọi nhân viên | `orders/OrderItemRow`, `call-staff/CallStaffButton` | `call-staff/useCallStaffRequest` | `call-staff/call-staff.service` |
| Hoá đơn | `payment/BillDialog` | (gọi thẳng service) | `payment/bill.service` |
| Thanh toán | `payment/CheckoutDialog` | `payment/useOrderPayment` | `payment/payment.service` |

Import: cùng thư mục dùng `./`, khác thư mục dùng `@/` (ví dụ `@/shared/api`).
