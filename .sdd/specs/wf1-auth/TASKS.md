# TASKS WF1

Việc còn lại của spec này. Mỗi task: làm một PR, xong thì đổi trạng thái và cập nhật bảng truy vết ở `SPEC.md` mục 3.

| ID | Việc | Yêu cầu | Ưu tiên | Trạng thái | Xong khi |
|---|---|---|---|---|---|
| T101 | Viết test cho BR1-3, BR1-4, BR1-5 | BR1-3, BR1-4, BR1-5 | Cao | Xong | Test chạy trong `./mvnw test`, dòng truy vết ở SPEC mục 3 trỏ tới test |
| T102 | Viết test cho BR1-7, BR1-8, BR1-9 | BR1-7, BR1-8, BR1-9 | Cao | Xong | Test chạy trong `./mvnw test`, dòng truy vết ở SPEC mục 3 trỏ tới test |
| T103 | Viết test cho BR1-11, BR1-12, BR1-13, BR1-14 | BR1-11, BR1-12, BR1-13, BR1-14 | Cao | Xong | Test chạy trong `./mvnw test`, dòng truy vết ở SPEC mục 3 trỏ tới test |
| T104 | API yêu cầu mua/gia hạn gói, duyệt/từ chối, lịch sử kích hoạt + test đơn vị | BR1-17 → BR1-22 | Cao | Xong | `plan/PlanRequestServiceTest`, `PlanActivationServiceTest`, `PlanIndexesTest` qua |
| T105 | admin-fe: OWNER gửi yêu cầu và xem lịch sử; ADMIN trang Yêu cầu gói (duyệt/từ chối, lịch sử kích hoạt) | BR1-17 → BR1-22 | Cao | Xong | Các trang chạy với API thật; `npm run build` qua |

Ưu tiên lấy từ bảng khoảng trống chung ở [system-arch mục 13.1](../../global/system-arch.md).
