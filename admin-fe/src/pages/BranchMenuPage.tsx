import { Info, UtensilsCrossed } from "lucide-react";
import { useBranchDetail } from "../components/BranchDetailLayout";

export default function BranchMenuPage() {
  const { branch, restaurant, isOwner } = useBranchDetail();
  const routePattern = isOwner && restaurant
    ? `/${restaurant.slug}/dashboard/branches/${branch.id}/menu`
    : `/branches/${branch.id}/menu`;

  return (
    <section className="surface bd-module-card" aria-labelledby="bd-menu-title">
      <div className="bd-module-head">
        <div className="bd-module-title">
          <span className="branch-symbol"><UtensilsCrossed size={20} aria-hidden="true" /></span>
          <div>
            <h2 id="bd-menu-title">Quản lý menu chi nhánh</h2>
            <p>
              Chức năng đang được triển khai bởi luồng nghiệp vụ WF3 (Menu &amp; Product Lifecycle).
              Khung điều hướng và phạm vi chi nhánh đã sẵn sàng để tích hợp trực tiếp.
            </p>
          </div>
        </div>
        <span className="bd-tag">Chức năng đang được triển khai · WF3</span>
      </div>

      <dl className="bd-contract-grid">
        <div>
          <dt>Route tích hợp hiện tại</dt>
          <dd><code>{routePattern}</code></dd>
        </div>
        <div>
          <dt>Ngữ cảnh chi nhánh đã xác minh</dt>
          <dd>
            <strong>{branch.name}</strong> · Trạng thái:{" "}
            {branch.isActive === true ? "Hoạt động" : "Vô hiệu hóa"}
          </dd>
        </div>
        <div>
          <dt>Phạm vi WF2 đã bàn giao</dt>
          <dd>
            Cung cấp route độc lập, Branch Context xác thực từ Backend, Restaurant Context và lớp
            <code>BranchDetailLayout</code> xuyên suốt cho module WF3.
          </dd>
        </div>
        <div>
          <dt>API Contract chờ WF3 bàn giao</dt>
          <dd>
            <ul className="bd-contract-list">
              <li><code>GET /api/branches/{"{branchId}"}/menu</code> — Danh mục và món ăn áp dụng tại chi nhánh</li>
              <li><code>POST / PUT / PATCH</code> — Đồng bộ thực đơn gốc, cập nhật giá/trạng thái còn món theo chi nhánh</li>
              <li>Bảo mật: JWT + <code>TenantService.requireBranch(branchId)</code></li>
            </ul>
          </dd>
        </div>
      </dl>

      <div className="bd-note">
        <Info size={17} aria-hidden="true" />
        <span>
          Trang này không hiển thị danh mục hay món ăn giả. Khi WF3 hoàn tất module Menu và API
          tương ứng, thành phần Menu của WF3 sẽ được gắn trực tiếp vào route này.
        </span>
      </div>
    </section>
  );
}
