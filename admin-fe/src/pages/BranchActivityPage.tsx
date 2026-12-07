import { History, Info } from "lucide-react";
import { useBranchDetail } from "../components/BranchDetailLayout";

export default function BranchActivityPage() {
  const { branch, restaurant, isOwner } = useBranchDetail();
  const routePattern = isOwner && restaurant
    ? `/${restaurant.slug}/dashboard/branches/${branch.id}/activity`
    : `/branches/${branch.id}/activity`;

  return (
    <section className="surface bd-module-card" aria-labelledby="bd-activity-title">
      <div className="bd-module-head">
        <div className="bd-module-title">
          <span className="branch-symbol"><History size={20} aria-hidden="true" /></span>
          <div>
            <h2 id="bd-activity-title">Lịch sử hoạt động chi nhánh</h2>
            <p>
              Chưa có dữ liệu lịch sử hoạt động cho chi nhánh <strong>{branch.name}</strong>.
              Hệ thống đang chờ API Nhật ký hoạt động / Audit Log từ Backend và WF1.
            </p>
          </div>
        </div>
        <span className="bd-tag">Chưa có dữ liệu · Chờ Backend / WF1</span>
      </div>

      <dl className="bd-contract-grid">
        <div>
          <dt>Route &amp; phạm vi lọc</dt>
          <dd>
            <code>{routePattern}</code> — Mọi truy vấn nhật ký sẽ ràng buộc theo
            <code>restaurantId</code> và <code>branchId</code> đã xác minh ở Backend.
          </dd>
        </div>
        <div>
          <dt>Loại hoạt động dự kiến ghi nhận</dt>
          <dd>
            <ul className="bd-contract-list">
              <li>Tạo, cập nhật, khóa/mở khóa chi nhánh</li>
              <li>Tạo, sửa, ẩn/kích hoạt khu vực &amp; bàn, chuyển bàn giữa các khu vực</li>
              <li>Phân công hoặc thu hồi nhân sự và sự kiện GuestSession (nếu được ghi nhận)</li>
            </ul>
          </dd>
        </div>
        <div>
          <dt>Trường dữ liệu API dự kiến</dt>
          <dd>
            Thời gian, người thực hiện, hành động, đối tượng liên quan và chi tiết thay đổi; hỗ trợ
            lọc theo thời gian, loại hành động và tìm kiếm.
          </dd>
        </div>
        <div>
          <dt>Ranh giới trách nhiệm</dt>
          <dd>
            Tái sử dụng module Audit Log / Activity Log thống nhất của Backend/WF1, không tự sinh
            lịch sử giả từ timestamp hiện tại của bản ghi chi nhánh.
          </dd>
        </div>
      </dl>

      <div className="bd-note">
        <Info size={17} aria-hidden="true" />
        <span>
          Chưa có API Audit Log trên máy chủ hiện tại. Khi Backend/WF1 cung cấp endpoint nhật ký hoạt động
          theo chi nhánh, danh sách sự kiện và bộ lọc sẽ được kết nối trực tiếp vào trang này.
        </span>
      </div>
    </section>
  );
}
