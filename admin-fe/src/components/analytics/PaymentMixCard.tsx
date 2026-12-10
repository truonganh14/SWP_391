import { CreditCard } from "lucide-react";
import { formatCurrency } from "../../analytics";
import type { PaymentMixData, SectionStatus } from "../../analytics";
import AnalyticsSectionShell from "./AnalyticsSectionShell";

const formatShare = new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 1 });

interface Props {
  currency: string;
  status: SectionStatus;
  data?: PaymentMixData | null;
  errorMessage?: string;
  onRetry?: () => void;
}

export default function PaymentMixCard({ currency, status, data, errorMessage, onRetry }: Props) {
  const cashAngle = data ? Math.max(0, Math.min(100, data.cashPercent)) : 0;

  return (
    <AnalyticsSectionShell
      title="Cơ cấu thanh toán"
      subtitle="Phân bổ tổng tiền đã thu giữa tiền mặt và chuyển khoản"
      icon={<CreditCard size={17} aria-hidden="true" />}
      badge={
        status === "pending_backend"
          ? <span className="an-badge an-badge-pending">Chờ API WF5</span>
          : undefined
      }
      status={status}
      errorMessage={errorMessage}
      pendingTitle="Chưa có API cơ cấu thanh toán (WF5)"
      pendingMessage="Backend chưa có endpoint tổng hợp doanh thu đã thu theo phương thức thanh toán (Tiền mặt / Chuyển khoản). Không hiển thị tỷ lệ mẫu."
      onRetry={onRetry}
    >
      {data && (
        <div className="an-donut-layout">
          <svg width="150" height="150" viewBox="0 0 150 150" role="img" aria-label="Biểu đồ cơ cấu thanh toán">
            <circle cx="75" cy="75" r="54" fill="none" stroke={data.totalCollected > 0 ? "#3E6EA6" : "#eee5dc"} strokeWidth="22" />
            <circle
              cx="75"
              cy="75"
              r="54"
              fill="none"
              stroke="#C14618"
              strokeWidth="22"
              strokeDasharray={`${(cashAngle / 100) * 339.29} 339.29`}
              transform="rotate(-90 75 75)"
            />
            <text x="75" y="71" textAnchor="middle" fontSize="11" fill="#6E6258">Tổng đã thu</text>
            <text x="75" y="88" textAnchor="middle" fontSize="12" fontWeight="700" fill="#1A1410">
              {formatCurrency(data.totalCollected, currency)}
            </text>
          </svg>

          <ul className="an-legend-list">
            <li className="an-legend-row">
              <span><i className="an-dot" style={{ background: "#C14618" }} />Tiền mặt</span>
              <span>
                <strong>{formatCurrency(data.cashAmount, currency)}</strong> ({formatShare.format(data.cashPercent)}%)
              </span>
            </li>
            <li className="an-legend-row">
              <span><i className="an-dot" style={{ background: "#3E6EA6" }} />Chuyển khoản</span>
              <span>
                <strong>{formatCurrency(data.transferAmount, currency)}</strong> ({formatShare.format(data.transferPercent)}%)
              </span>
            </li>
          </ul>
        </div>
      )}
    </AnalyticsSectionShell>
  );
}
