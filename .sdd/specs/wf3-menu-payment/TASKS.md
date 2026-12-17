# TASKS WF3

Việc còn lại của spec này. Mỗi task: làm một PR, xong thì đổi trạng thái và cập nhật bảng truy vết ở `SPEC.md` mục 3.

| ID | Việc | Yêu cầu | Ưu tiên | Trạng thái | Xong khi |
|---|---|---|---|---|---|
| T301 | Viết test cho BR3-7, BR3-8 (chặn đặt món hết) | BR3-7, BR3-8 | Cao | Xong | `menu/SoldOutOrderBlockingTest` (5 test) qua trong `./mvnw test`, đã cập nhật truy vết ở `SPEC.md` mục 3 |
| T302 | Viết test cho BR3-24 (mã nội dung chuyển khoản; trước đây T501 / BR5-8) | BR3-24 | Thấp | Đã làm | `PaymentLifecycleServiceTest#generatesTransferCodeWithTheExpectedFormat`, truy vết tại SPEC mục 3 |
| T303 | Viết test cho BR3-14 (nhật ký thay đổi menu chi nhánh) | BR3-14 | Trung bình | Chưa làm | Có test tự động, truy vết ở SPEC mục 3 không còn "CHƯA CÓ TEST" |

Ưu tiên lấy từ bảng khoảng trống chung ở [system-arch mục 13.1](../../global/system-arch.md).
