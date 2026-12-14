import { Award } from "lucide-react";
import { formatCurrency } from "../analytics";
import type { SectionStatus, TopSellingItem } from "../analytics";
import AnalyticsSectionShell from "./AnalyticsSectionShell";

interface Props {
  currency: string;
  status: SectionStatus;
  items?: readonly TopSellingItem[];
  errorMessage?: string;
  onRetry?: () => void;
  branchView?: boolean;
}

export default function TopItemsList({ currency, status, items = [], errorMessage, onRetry, branchView = false }: Props) {
  const topItems = items.slice(0, 10);
  const maxQuantity = Math.max(1, ...topItems.map((item) => item.quantity));

  return (
    <AnalyticsSectionShell
      title="Top món bán chạy"
      subtitle={branchView ? undefined : "Tối đa 10 món có sản lượng cao nhất trong kỳ"}
      icon={branchView ? undefined : <Award size={17} aria-hidden="true" />}
      badge={branchView ? undefined :
        status === "pending_backend"
          ? <span className="an-badge an-badge-pending">Chờ API</span>
          : <span className="an-badge">Top 10</span>
      }
      status={status}
      errorMessage={errorMessage}
      emptyTitle="Chưa có món bán ra trong kỳ"
      emptyMessage="Không có đơn hàng đã thanh toán nào trong khoảng thời gian đã chọn."
      pendingTitle="Chưa có dữ liệu món bán chạy"
      pendingMessage="Không thể tải danh sách món bán chạy từ máy chủ."
      onRetry={onRetry}
    >
      {topItems.length === 0 ? <p className="an-top-empty">Chưa có dữ liệu món bán chạy trong kỳ này.</p> :
      <ol className="an-top-list">
        {topItems.map((item, index) => {
          const percent = Math.round((item.quantity / maxQuantity) * 100);
          return (
            <li key={item.itemId ?? item.name} className="an-top-item">
              <div className="an-top-row">
                <span className="an-top-name">
                  <span className="an-rank">#{index + 1}</span>
                  <span>{item.name}</span>
                </span>
                <span className="an-top-metrics">
                  <span>{item.quantity.toLocaleString("vi-VN")} phần</span>
                  <strong>{formatCurrency(item.revenue, currency)}</strong>
                </span>
              </div>
              <div className="an-progress-track" aria-hidden="true">
                <div className="an-progress-fill" style={{ width: `${percent}%` }} />
              </div>
            </li>
          );
        })}
      </ol>}
    </AnalyticsSectionShell>
  );
}
