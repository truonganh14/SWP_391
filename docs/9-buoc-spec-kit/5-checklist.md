# Bước 5. Checklist: soát chất lượng spec

**Để làm gì:** Kiểm câu chữ của yêu cầu đã đủ, rõ và đo được chưa. Không kiểm code.

**Lời nói mẫu:**

> "Đây là bài kiểm tra cho bản đặc tả. AI tạo câu hỏi, người phụ trách mới là người đánh dấu."

## Khác gì với test?

| | Checklist | Test |
|---|---|---|
| Kiểm cái gì | Câu chữ trong spec | Code |
| Ví dụ | "Spec có nói phòng tắt thì sao không?" | "Phòng tắt có trả 409 không?" |
| Ai kết luận | Người phụ trách WF | Máy |

Cột "Spec đang thế nào" là nhận xét ban đầu của AI ngày 2026-12-18. Người phụ trách đọc lại rồi mới đánh dấu. Trong 45 câu, có **10 câu** spec đã đạt theo nhận xét này; phần còn lại cần bổ sung hoặc chốt.

## WF1 Tài khoản

| Mã | Câu hỏi | Spec đang thế nào | Duyệt |
|---|---|---|---|
| CHK001 | Có nêu thời hạn access token và refresh token không? | **Thiếu.** Spec không ghi. Code đang để access 24 giờ, refresh 30 ngày | ☐ |
| CHK002 | Mọi luật BR1-1 → BR1-20 có ít nhất một tiêu chí AC không? | **Chưa.** 7 AC phủ BR1-4, 6, 8, 11, 13, 19, 20 | ☐ |
| CHK003 | Có yêu cầu cho trường hợp xác thực email khi tài khoản đã xác thực không? | **Thiếu.** Spec không nói | ☐ |
| CHK004 | BR1-16 → BR1-18 có tách thành các câu kiểm được từng phần không? | **Chưa.** Ba luật này là đoạn văn dài (T106) | ☐ |
| CHK005 | "API quản lý" ở BR1-19, BR1-20 có danh sách đường dẫn loại trừ đủ rõ không? | **Có.** `/api/users/me`, `/api/restaurants/owned/**` | ☐ |
| CHK006 | Thời gian khoá, số lần sai ở BR1-5, BR1-8 có khớp NFR-6 trong system-arch không? | **Khớp.** OTP 60 giây, 5 lần mỗi giờ; sai 5 lần khoá 15 phút | ☐ |
| CHK007 | Mã lỗi trong BR có đủ trong Phụ lục A của system-arch không? | **Chưa đủ.** Phụ lục A thiếu `TRIAL_NOT_AVAILABLE` | ☐ |
| CHK008 | Yêu cầu có nói rõ không lộ email nào có tài khoản ở mọi luồng (đăng ký, quên mật khẩu, gửi lại OTP) không? | **Chưa đủ.** Quên mật khẩu không lộ, nhưng đăng ký trả `EMAIL_EXISTS` | ☐ |
| CHK009 | Có yêu cầu ghi nhật ký khi Admin khoá tài khoản, nhà hàng không? | **Thiếu.** Spec không yêu cầu ghi nhật ký | ☐ |

Người duyệt: (nhóm điền). Đánh dấu ở [chat-luong-spec.md](../../.sdd/specs/wf1-auth/checklists/chat-luong-spec.md)

## WF2 Nhà hàng, bàn

| Mã | Câu hỏi | Spec đang thế nào | Duyệt |
|---|---|---|---|
| CHK001 | Có yêu cầu cho việc khách quét QR rồi bỏ đi không? | **Mới có trong Clarifications**, chưa thành luật | ☐ |
| CHK002 | Giới hạn dung lượng file nhập có được ghi không? | **Thiếu.** Code chặn 5 MB | ☐ |
| CHK003 | Có nêu điều gì xảy ra với bàn, nhân sự khi xoá mềm chi nhánh không? | **Thiếu.** Spec không nói | ☐ |
| CHK004 | "Trùng tên" được định nghĩa giống nhau ở BR2-3, BR2-17, BR2-19 không? | **Chưa đủ.** BR2-17, BR2-19 nói rõ hoa/thường, BR2-3 thì chưa | ☐ |
| CHK005 | "Món chưa xong" ở BR2-7 có chỉ rõ trạng thái nào không? | **Chưa rõ.** AC2-2 chỉ nêu ví dụ món `cooking` | ☐ |
| CHK006 | BR2-10 có khớp BR4-1, BR4-24 và bảng trạng thái bàn ở system-arch 10.2 không? | **Khớp.** Đều là quét thì `UNAVAILABLE`, có đơn thì `OCCUPIED` | ☐ |
| CHK007 | Giới hạn ở BR2-14, BR2-15, BR2-16 có khớp nhau không? | **Khớp.** 50 khu vực, 500 bàn một file, 100 bàn một khu vực | ☐ |
| CHK008 | Mỗi luật nhật ký (BR2-18, BR2-21) có nêu trường nào phải có, trường nào cấm ghi không? | **Có.** Ghi người làm, trước/sau; cấm số tài khoản đầy đủ, PIN, Casso | ☐ |
| CHK009 | Thời gian chờ khi có nhiều người ghi cùng lúc có được nêu không? | **Thiếu.** Code chờ 3 giây rồi trả 409 | ☐ |

Người duyệt: Đức. Đánh dấu ở [chat-luong-spec.md](../../.sdd/specs/wf2-restaurant/checklists/chat-luong-spec.md)

## WF3 Thực đơn, thanh toán

| Mã | Câu hỏi | Spec đang thế nào | Duyệt |
|---|---|---|---|
| CHK001 | Có yêu cầu khi khách chuyển thừa hoặc thiếu tiền qua Casso không? | **Thiếu.** BR3-26 chỉ nói trường hợp khớp | ☐ |
| CHK002 | Có yêu cầu hoàn tiền, hoặc ghi rõ là ngoài phạm vi không? | **Thiếu.** Không có trong yêu cầu và cũng không ghi là ngoài phạm vi | ☐ |
| CHK003 | BR3-14 có phủ đủ mọi cấu hình menu chi nhánh, gồm định mức suất không? | **Chưa.** Không nhắc định mức suất (T305) | ☐ |
| CHK004 | Phân biệt "hết món" và "hết suất" có rõ với người đọc không? | **Rõ.** Hết món vẫn hiện (BR3-7), hết suất thì ẩn (BR3-16) | ☐ |
| CHK005 | "Ngày kinh doanh" có định nghĩa giờ bắt đầu và múi giờ không? | **Chưa rõ.** Chưa ghi giờ bắt đầu ngày | ☐ |
| CHK006 | Kiểu tiền trong spec có khớp ENG-02 không? | **Mâu thuẫn.** Luật ghi số nguyên, code dùng `Double` (T304) | ☐ |
| CHK007 | Nguồn hết món ở BR3-35 có khớp BR5-13, BR5-14 không? | **Khớp.** Cùng dùng `MANUAL` và `INVENTORY` | ☐ |
| CHK008 | Thứ tự thuế, làm tròn và tổng hoá đơn có viết đủ để tính tay ra cùng số không? | **Chưa đủ.** INV-4 có công thức, chưa nói cách làm tròn thuế | ☐ |
| CHK009 | Mọi đường thanh toán có nêu hành vi khi gửi lại yêu cầu không? | **Một phần.** BR3-21 nói về phiên đã trả, chưa nói riêng cho tạo QR lại | ☐ |

Người duyệt: Tùng. Đánh dấu ở [chat-luong-spec.md](../../.sdd/specs/wf3-menu-payment/checklists/chat-luong-spec.md)

## WF4 Gọi món, bếp

| Mã | Câu hỏi | Spec đang thế nào | Duyệt |
|---|---|---|---|
| CHK001 | BR4-2 có nêu đủ mọi lý do từ chối khách, gồm phòng tắt không? | **Chưa.** Thiếu trường hợp phòng tắt (T409) | ☐ |
| CHK002 | Có yêu cầu khi `guestToken` hết hạn giữa bữa ăn không? | **Một phần.** BR4-17 trả 401, chưa nói khách vào lại thế nào | ☐ |
| CHK003 | Có giới hạn số lượng mỗi món, số món mỗi đơn không? | **Thiếu.** Code chặn tối đa 99 phần mỗi món trong giỏ, spec không ghi | ☐ |
| CHK004 | BR4-5 có nói rõ hệ thống tự thử lại hay trả lỗi ngay không? | **Chưa.** Code thử lại 5 lần mà spec không nói (T408) | ☐ |
| CHK005 | BR4-11 có nói ai nhận mã lỗi nào không? | **Chưa trong luật**, đã ghi ở Clarifications | ☐ |
| CHK006 | BR4-1, BR4-24 có khớp BR2-10 và AC-DEMO bước 4, 5 không? | **Khớp** với BR2-10 | ☐ |
| CHK007 | Tên sự kiện trong BR có khớp bảng system-arch 9.1 không? | **Khớp.** `cart:updated`, `order:create`, `order:update`, `order:confirm`, `staff:call` | ☐ |
| CHK008 | Mỗi luật giao diện (BR4-22, BR4-23) có tiêu chí để người kiểm tay kết luận đạt hay không? | **Chưa.** Hai luật này chưa có AC | ☐ |
| CHK009 | Yêu cầu "cập nhật trong 2 giây" có nêu điều kiện mạng không? | **Chưa.** AC4-1 ghi 2 giây; điều kiện mạng LAN nằm ở NFR-3 | ☐ |

Người duyệt: Trường Anh. Đánh dấu ở [chat-luong-spec.md](../../.sdd/specs/wf4-ordering/checklists/chat-luong-spec.md)

## WF5 Kho

| Mã | Câu hỏi | Spec đang thế nào | Duyệt |
|---|---|---|---|
| CHK001 | Có yêu cầu khi đổi `purchaseFactor` của nguyên liệu đã có phiếu nhập không? | **Thiếu.** Spec không nói | ☐ |
| CHK002 | Có yêu cầu khi hai người cùng kiểm kê một chi nhánh không? | **Thiếu.** Spec không nói | ☐ |
| CHK003 | Mỗi nhóm luật BR5-1 → BR5-26 có tiêu chí AC không? | **Chưa.** 8 AC, chưa có AC cho chuyển kho, hủy hàng | ☐ |
| CHK004 | Ngưỡng 5% có nêu rõ cách tính khi tồn sổ bằng 0 không? | **Chưa.** Code: tồn sổ 0 mà có lệch thì cần duyệt | ☐ |
| CHK005 | Cách làm tròn giá vốn có viết đủ để tính tay ra cùng số không? | **Rõ.** Làm tròn VND, half-up (BR5-25, INV5-4) | ☐ |
| CHK006 | Múi giờ ở BR5-24 có khớp quy ước triển khai ở mục 5 không? | **Mâu thuẫn.** Nhà hàng hay Việt Nam (T511) | ☐ |
| CHK007 | Mã HTTP ở mục 5.6 có khớp quy ước system-arch 6.2 không? | **Mâu thuẫn.** 400 hay 409 (T509) | ☐ |
| CHK008 | Chỉ tiêu 200 ms và 2 giây có nêu điều kiện đo (số nguyên liệu, số dòng sổ) không? | **Chưa.** Không nêu số nguyên liệu, số dòng sổ | ☐ |
| CHK009 | Yêu cầu hạ tầng replica set có được ghi trong spec không? | **Chưa có trong spec WF5**, chỉ có ở system-arch | ☐ |

Người duyệt: Linh. Đánh dấu ở [chat-luong-spec.md](../../.sdd/specs/wf5-inventory/checklists/chat-luong-spec.md)

---

[← Bước 4](4-plan.md) | [Mục lục](README.md) | [Bước 6 →](6-tasks.md)
