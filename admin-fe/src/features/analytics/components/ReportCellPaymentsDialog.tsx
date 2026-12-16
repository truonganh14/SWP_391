import { AlertTriangle, LoaderCircle, ReceiptText, RefreshCw, X } from "lucide-react";
import { formatCurrency, HEATMAP_DAYS } from "../analytics";
import type { CellPaymentDetail, HeatmapCell } from "../analytics";

interface Props {
  cell: HeatmapCell | null;
  currency: string;
  timezone: string;
  payments?: readonly CellPaymentDetail[];
  loading?: boolean;
  error?: string;
  onRetry?: () => void;
  onClose: () => void;
}

function methodLabel(method: string): string {
  const normalized = (method || "").toUpperCase();
  if (normalized === "CASH") return "Tiền mặt";
  if (normalized === "TRANSFER" || normalized === "ONLINE") return "Chuyển khoản";
  return method || "—";
}

function formatPaidAt(iso: string, timezone: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  try {
    return new Intl.DateTimeFormat("vi-VN", {
      timeZone: timezone,
      day: "2-digit",
      month: "2-digit",
      year: "numeric",
      hour: "2-digit",
      minute: "2-digit",
    }).format(date);
  } catch {
    return date.toLocaleString("vi-VN");
  }
}

export default function ReportCellPaymentsDialog({
  cell,
  currency,
  timezone,
  payments: loadedPayments,
  loading = false,
  error = "",
  onRetry,
  onClose,
}: Props) {
  if (!cell) return null;
  const dayLabel = HEATMAP_DAYS[cell.dayIndex] ?? `Ngày ${cell.dayIndex + 1}`;
  const hourLabel = `${String(cell.hour).padStart(2, "0")}:00 - ${String(cell.hour + 1).padStart(2, "0")}:00`;
  const payments = loadedPayments ?? cell.payments ?? [];

  return (
    <div className="an-dialog-backdrop" role="presentation" onClick={onClose}>
      <div
        className="an-dialog an-dialog-lg"
        role="dialog"
        aria-modal="true"
        aria-labelledby="an-cell-payments-title"
        onClick={(event) => event.stopPropagation()}
      >
        <div className="an-dialog-head">
          <div>
            <h3 id="an-cell-payments-title">
              <ReceiptText size={18} aria-hidden="true" /> Chi tiết hóa đơn · {dayLabel} ({hourLabel})
            </h3>
            <p className="an-subtitle">
              Tổng doanh thu: <strong>{formatCurrency(cell.revenue, currency)}</strong> · {cell.orders} hóa đơn · Múi giờ {timezone}
            </p>
          </div>
          <button type="button" className="an-dialog-close" aria-label="Đóng hộp thoại" onClick={onClose}>
            <X size={17} />
          </button>
        </div>

        {loading ? (
          <div className="an-state-box">
            <strong><LoaderCircle size={15} className="an-spin" aria-hidden="true" /> Đang tải danh sách hóa đơn...</strong>
            <span>Đang lấy dữ liệu giao dịch đã thanh toán trong khung giờ này.</span>
          </div>
        ) : error ? (
          <div className="an-state-box an-state-error" role="alert">
            <strong><AlertTriangle size={15} aria-hidden="true" /> Không thể tải chi tiết hóa đơn</strong>
            <span>{error}</span>
            {onRetry && (
              <button type="button" className="an-btn" onClick={onRetry}>
                <RefreshCw size={13} aria-hidden="true" /> Thử lại
              </button>
            )}
          </div>
        ) : payments.length === 0 ? (
          <div className="an-state-box">
            <strong>Không có hóa đơn nào trong khung giờ này</strong>
            <span>Chưa ghi nhận giao dịch đã thanh toán khớp bộ lọc hiện tại.</span>
          </div>
        ) : (
          <div style={{ overflowX: "auto" }}>
            <table className="an-branch-table">
              <thead>
                <tr>
                  <th>Thời gian thanh toán</th>
                  <th>Bàn</th>
                  <th>Chi nhánh</th>
                  <th>Phương thức</th>
                  <th>Số tiền</th>
                  <th>Thu ngân</th>
                  <th>Mã chuyển khoản</th>
                </tr>
              </thead>
              <tbody>
                {payments.map((payment) => (
                  <tr key={payment.id}>
                    <td>{formatPaidAt(payment.paidAt, timezone)}</td>
                    <td>{payment.tableName || "—"}</td>
                    <td>{payment.branchName || "—"}</td>
                    <td>{methodLabel(payment.paymentMethod)}</td>
                    <td><strong>{formatCurrency(payment.amount, currency)}</strong></td>
                    <td>{payment.cashierName || "—"}</td>
                    <td>{payment.transferReference || "—"}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        <div className="an-dialog-actions">
          <button type="button" className="an-btn" onClick={onClose}>Đóng</button>
        </div>
      </div>
    </div>
  );
}
