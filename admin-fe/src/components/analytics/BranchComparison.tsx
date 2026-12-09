import { Building2, Clock } from "lucide-react";
import { formatCurrency } from "../../analytics";
import type { BranchComparisonItem, SectionStatus } from "../../analytics";
import AnalyticsSectionShell from "./AnalyticsSectionShell";

interface Props {
  currency: string;
  status: SectionStatus;
  items: readonly BranchComparisonItem[];
  errorMessage?: string;
  onRetry?: () => void;
}

export default function BranchComparison({ currency, status, items, errorMessage, onRetry }: Props) {
  const hasRevenueData = items.some((item) => typeof item.revenue === "number");
  const maxRevenue = Math.max(1, ...items.map((item) => item.revenue ?? 0));
  const totalRevenue = items.reduce((acc, item) => acc + (item.revenue ?? 0), 0);

  let cumulativePercent = 0;

  return (
    <AnalyticsSectionShell
      title="So sánh chi nhánh"
      subtitle="Đối chiếu hoạt động và tỷ trọng doanh thu giữa các chi nhánh trong chuỗi"
      icon={<Building2 size={17} aria-hidden="true" />}
      badge={
        hasRevenueData
          ? <span className="an-badge">Toàn chuỗi</span>
          : <span className="an-badge an-badge-pending">Doanh thu chờ WF5 · Bàn realtime WF2</span>
      }
      status={status}
      errorMessage={errorMessage}
      emptyTitle="Chưa có chi nhánh nào để so sánh"
      emptyMessage="Tạo ít nhất một chi nhánh trong hệ thống để xem bảng so sánh."
      onRetry={onRetry}
    >
      {hasRevenueData ? (
        <div className="an-grid-equal">
          <div className="an-top-list">
            {items.map((item) => {
              const rev = item.revenue ?? 0;
              const widthPercent = Math.round((rev / maxRevenue) * 100);
              return (
                <div key={item.branchId} className="an-top-item" title={`${item.branchName}: ${formatCurrency(rev, currency)}`}>
                  <div className="an-top-row">
                    <span>
                      <i className="an-dot" style={{ background: item.color }} />
                      <strong>{item.branchName}</strong>
                    </span>
                    <span>{formatCurrency(rev, currency)}</span>
                  </div>
                  <div className="an-progress-track">
                    <div className="an-progress-fill" style={{ width: `${widthPercent}%`, background: item.color }} />
                  </div>
                </div>
              );
            })}
          </div>

          <div className="an-donut-layout">
            <svg width="160" height="160" viewBox="0 0 160 160" role="img" aria-label="Biểu đồ Donut tỷ trọng doanh thu theo chi nhánh">
              {items.map((item) => {
                const share = totalRevenue > 0 ? ((item.revenue ?? 0) / totalRevenue) * 100 : 0;
                const circumference = 2 * Math.PI * 56;
                const dash = (share / 100) * circumference;
                const offset = -(cumulativePercent / 100) * circumference;
                cumulativePercent += share;
                return (
                  <circle
                    key={item.branchId}
                    cx="80"
                    cy="80"
                    r="56"
                    fill="none"
                    stroke={item.color}
                    strokeWidth="22"
                    strokeDasharray={`${dash} ${circumference}`}
                    strokeDashoffset={offset}
                    transform="rotate(-90 80 80)"
                  >
                    <title>{`${item.branchName}: ${share.toFixed(1)}% (${formatCurrency(item.revenue, currency)})`}</title>
                  </circle>
                );
              })}
              <text x="80" y="76" textAnchor="middle" fontSize="11" fill="#6E6258">Tổng chuỗi</text>
              <text x="80" y="93" textAnchor="middle" fontSize="12" fontWeight="700" fill="#1A1410">
                {formatCurrency(totalRevenue, currency)}
              </text>
            </svg>

            <ul className="an-legend-list">
              {items.map((item) => (
                <li key={item.branchId} className="an-legend-row">
                  <span><i className="an-dot" style={{ background: item.color }} />{item.branchName}</span>
                  <strong>{item.sharePercent != null ? `${item.sharePercent.toFixed(1)}%` : "—"}</strong>
                </li>
              ))}
            </ul>
          </div>
        </div>
      ) : (
        <div style={{ display: "grid", gap: 14 }}>
          <div className="an-state-box">
            <strong><Clock size={14} aria-hidden="true" /> Biểu đồ doanh thu & Donut tỷ trọng đang chờ API WF5</strong>
            <span>
              Backend chưa cung cấp doanh thu theo chi nhánh. Bảng bên dưới hiển thị danh sách chi nhánh thật (`GET /api/branches/`) và trạng thái bàn hiện tại (`GET /api/branches/{"{branchId}"}/table-status`).
            </span>
          </div>

          <div style={{ overflowX: "auto" }}>
            <table className="an-branch-table">
              <thead>
                <tr>
                  <th>Chi nhánh</th>
                  <th>Trạng thái</th>
                  <th>Bàn đang phục vụ / Tổng bàn</th>
                  <th>Doanh thu (WF5)</th>
                  <th>Tỷ trọng</th>
                </tr>
              </thead>
              <tbody>
                {items.map((item) => (
                  <tr key={item.branchId}>
                    <td>
                      <i className="an-dot" style={{ background: item.color }} />
                      <strong>{item.branchName}</strong>
                    </td>
                    <td>{item.isActive ? "Hoạt động" : "Vô hiệu hóa"}</td>
                    <td>
                      {item.occupiedTables != null && item.totalTables != null
                        ? `${item.occupiedTables} / ${item.totalTables}`
                        : "—"}
                    </td>
                    <td>—</td>
                    <td>—</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </AnalyticsSectionShell>
  );
}
