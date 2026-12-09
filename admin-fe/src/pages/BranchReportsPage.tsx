import { ChartNoAxesCombined, Info, ReceiptText, ShoppingBag, TrendingUp } from "lucide-react";
import { useBranchDetail } from "../components/BranchDetailLayout";

const metricPlaceholders = [
  { label: "Tổng doanh thu", icon: TrendingUp, note: "Đang chờ API doanh thu WF5" },
  { label: "Tổng số đơn hàng", icon: ShoppingBag, note: "Đang chờ API đơn hàng WF4" },
  { label: "Giá trị đơn trung bình", icon: ReceiptText, note: "Đang chờ dữ liệu WF4 / WF5" },
  { label: "Món bán chạy", icon: ChartNoAxesCombined, note: "Đang chờ thống kê món WF4" },
];

export default function BranchReportsPage() {
  const { branch, restaurant, isOwner } = useBranchDetail();
  const routePattern = isOwner && restaurant
    ? `/${restaurant.slug}/dashboard/branches/${branch.id}/reports`
    : `/branches/${branch.id}/reports`;

  return (
    <div className="bd-settings-grid">
      <div className="branch-summary">
        {metricPlaceholders.map(({ label, icon: Icon, note }) => (
          <section className="surface branch-stat" key={label}>
            <span className="branch-symbol"><Icon size={19} aria-hidden="true" /></span>
            <h2>{label}</h2>
            <strong>—</strong>
            <small>{note}</small>
          </section>
        ))}
      </div>

      <section className="surface bd-module-card" aria-labelledby="bd-reports-title">
        <div className="bd-module-head">
          <div className="bd-module-title">
            <span className="branch-symbol"><ChartNoAxesCombined size={20} aria-hidden="true" /></span>
            <div>
              <h2 id="bd-reports-title">Báo cáo &amp; thống kê chi nhánh</h2>
              <p>
                Chưa có dữ liệu báo cáo cho chi nhánh <strong>{branch.name}</strong>.
                Dữ liệu đơn hàng, thanh toán và biểu đồ doanh thu đang chờ bàn giao API từ WF4 và WF5.
              </p>
            </div>
          </div>
          <span className="bd-tag">Chưa có dữ liệu · Chờ WF4 / WF5</span>
        </div>

        <dl className="bd-contract-grid">
          <div>
            <dt>Phạm vi WF2 (đã sẵn sàng)</dt>
            <dd>
              Xác minh Branch Context tại <code>{routePattern}</code> và bảo đảm Tenant Isolation
              theo nhà hàng và chi nhánh hiện tại.
            </dd>
          </div>
          <div>
            <dt>Phụ thuộc WF4 &amp; WF5</dt>
            <dd>
              <ul className="bd-contract-list">
                <li><strong>WF4 (Order):</strong> Tổng số đơn, món bán chạy và thống kê đơn theo ngày/tháng của chi nhánh</li>
                <li><strong>WF5 (Payment &amp; Revenue):</strong> Doanh thu chi nhánh, giá trị đơn trung bình và chuỗi dữ liệu biểu đồ doanh thu</li>
              </ul>
            </dd>
          </div>
        </dl>

        <div className="bd-note">
          <Info size={17} aria-hidden="true" />
          <span>
            Giao diện không hiển thị doanh thu minh họa hoặc tự ước tính từ số lượng bàn. Khi API báo cáo
            của WF4/WF5 sẵn sàng, các thẻ tổng quan và biểu đồ sẽ nhận dữ liệu trực tiếp theo <code>branchId</code>.
          </span>
        </div>
      </section>
    </div>
  );
}
