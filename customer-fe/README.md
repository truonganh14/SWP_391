# fe-base

Base frontend được xây dựng bằng React, TypeScript và Vite. Project cung cấp sẵn phần khung thường dùng cho một ứng dụng web: routing công khai/bảo vệ, quản lý trạng thái đăng nhập bằng Redux Toolkit, cấu hình Axios, kết nối Socket.IO, i18n đa ngôn ngữ và Tailwind CSS.

## Công nghệ chính

- React 19 + TypeScript
- Vite 7
- React Router DOM 7
- Redux Toolkit + React Redux
- Axios
- Socket.IO Client
- i18next + react-i18next
- Tailwind CSS 4
- shadcn/ui configuration, Radix UI, Lucide React
- ESLint + Prettier

## Yêu cầu môi trường

- Node.js `20.19+` hoặc `22.12+`
- npm

## Chức năng nền tảng

- Route công khai cho trang đăng nhập.
- Route bảo vệ cho các trang cần đăng nhập.
- Kiểm tra JWT hết hạn ở `authSlice` và `ProtectedRoute`.
- Lưu token và role trong `localStorage`.
- Axios instance tự gắn Bearer token vào request.
- Xử lý lỗi 401/403 và điều hướng về `/login`.
- Hỗ trợ refresh token trong `src/utils/request.ts`.
- Socket provider tự kết nối khi người dùng đã xác thực.
- Hook tiện ích để listen/emit Socket.IO event.
- Cấu hình đa ngôn ngữ tiếng Việt và tiếng Anh.
- Alias import `@` trỏ tới thư mục `src`.

## Cấu trúc thư mục

```text
fe-base/
|-- public/                     # Static assets public
|-- src/
|   |-- assets/                 # Tài nguyên tĩnh dùng trong source
|   |-- components/             # Component dùng lại trong UI
|   |-- constants/              # Hằng số chung: URL, ENV
|   |-- contexts/               # React Context, hiện có SocketContext
|   |-- hooks/                  # Custom hooks
|   |-- i18n/                   # Cấu hình và file ngôn ngữ
|   |   `-- locales/
|   |       |-- en/
|   |       `-- vi/
|   |-- layouts/                # Layout dùng cho route/page
|   |-- lib/                    # Helper dùng chung
|   |-- pages/                  # Các màn hình chính của ứng dụng
|   |   |-- home/
|   |   `-- login/
|   |-- routes/                 # Khai báo route và route guard
|   |-- services/               # Service API, Socket.IO
|   |-- store/                  # Redux store và slices
|   |-- styles/                 # CSS global, Tailwind theme
|   |-- types/                  # TypeScript types dùng chung
|   |-- utils/                  # Utility logic, request wrapper
|   `-- main.tsx                # Entry point React
|-- components.json             # Cấu hình shadcn/ui
|-- eslint.config.js            # Cấu hình ESLint
|-- index.html                  # HTML entry của Vite
|-- package.json                # Scripts và dependencies
|-- tsconfig*.json              # Cấu hình TypeScript
`-- vite.config.ts              # Cấu hình Vite, React, Tailwind, alias
```

## Luồng ứng dụng

`src/main.tsx` khởi tạo ứng dụng với `Provider` của Redux, `SocketProvider`, `BrowserRouter`, router chính và `Toaster`.

`src/routes/index.tsx` chia route thành hai nhóm:

- `publicRoutes`: dùng cho màn hình chỉ truy cập khi chưa đăng nhập, ví dụ `/login`.
- `protectedRoutes`: dùng cho màn hình cần đăng nhập, ví dụ `/`.

`PublicRoute` tự chuyển người dùng đã đăng nhập về trang home. `ProtectedRoute` kiểm tra trạng thái đăng nhập và token; nếu chưa đăng nhập hoặc token hết hạn thì chuyển về trang login.

## Biến môi trường

Tạo file `.env` ở thư mục gốc nếu cần cấu hình API, Socket hoặc môi trường chạy:

```env
VITE_APP_API=http://localhost:3000/api
VITE_APP_SOCKET_URL=http://localhost:3000
VITE_APP_ENV=development
```

## Cài đặt và chạy project

Cài dependencies:

```bash
npm install
```

Chạy môi trường development:

```bash
npm run dev
```

Build production:

```bash
npm run build
```

Preview bản build:

```bash
npm run preview
```

Kiểm tra lint:

```bash
npm run lint
```

## Gợi ý phát triển tiếp

- Thêm UI thật cho `src/pages/login` và `src/pages/home`.
- Bổ sung layout chính trong `src/layouts/DefaultLayout.tsx`, ví dụ navbar, sidebar hoặc container.
- Tách API theo từng domain trong `src/services`.
- Chuẩn hóa kiểu dữ liệu response/request trong `src/types`.
- Hoàn thiện nội dung dịch trong `src/i18n/locales`.
