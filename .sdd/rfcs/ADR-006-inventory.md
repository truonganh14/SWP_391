# ADR-006 — Tính nhất quán của sổ kho

Trạng thái đề xuất, đã có code trên `main`, chờ duyệt cùng WF5. Tài liệu Word gọi kho là WF6. Dự án dùng số WF5 sau khi gộp thanh toán vào WF3.

## Quyết định

Giữ Spring Boot, MongoTemplate, TenantService và cấu trúc theo tính năng. Các thao tác ghi phiếu, sổ, số dư và nhật ký dùng MongoTransactionManager. Dùng MongoDB replica set hoặc cluster hỗ trợ transaction. MongoDB standalone không đáp ứng yêu cầu này.

Khi bắt đầu nấu, WF4 lưu yêu cầu trừ kho kèm trạng thái OrderItem nếu có định lượng. WF5 ghi sổ trong giao dịch riêng. Chỉ xóa cờ chờ khi giao dịch thành công. Một tác vụ chạy mỗi 30 giây lấy tối đa 50 mục, đọc lại tài khoản và kiểm tra lại quyền chi nhánh trước khi thử lại. Dùng khóa dòng sổ để loại trùng kể cả khi đã commit nhưng chưa kịp xóa cờ. Nếu lần đầu đọc công thức lỗi, dùng bản định lượng tại lần đọc thành công đầu tiên. Nếu tài khoản bị khóa hoặc mất quyền, yêu cầu sẽ còn chờ.

Mỗi số dư dùng khóa ghép chi nhánh và nguyên liệu. Mỗi dòng sổ dùng khóa ghép loại, mã tham chiếu và nguyên liệu. Tạo các index trong `scripts/inventory-indexes.js` bằng mongosh trên database đã chọn trước triển khai. Không tự chạy migration khi khởi động ứng dụng. Với Atlas dùng chung cần được phép riêng.

Sau commit, InventoryService gọi TaskNotifService và cập nhật trạng thái bán qua BranchMenuItemService. Bản ghi báo hết trong ngày có thêm source MANUAL hoặc INVENTORY. Trạng thái cũ thiếu source được bảo toàn như thao tác tay. Giữ sự kiện WF3 và quyền WF4 hiện hữu. Không thay đổi OrderItemStatus.

## Hệ quả

Xung đột ghi đồng thời có thể yêu cầu tải lại phiếu. Listener sau commit chạy đồng bộ, chưa có hàng đợi phát lại nếu realtime gián đoạn. Kiểm tra bằng MongoDB cục bộ qua DINEAURA_TEST_MONGOD, test tự tạo replica set một node trên loopback.
