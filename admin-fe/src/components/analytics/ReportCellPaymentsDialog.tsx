import { ReceiptText, X } from "lucide-react";
import { formatCurrency, HEATMAP_DAYS } from "../../analytics";
import type { HeatmapCell } from "../../analytics";

interface Props {
  cell: HeatmapCell | null;
  currency: string;
  timezone: string;
  onClose: () => void;
}

function methodLabel(method: string): string {
  if (method === "CASH") return "Tiền mặt";
  if (method === "TRANSFER") return "Chuyển khoản";
  return method;
}

export default function ReportCellPaymentsDialog({ cell, currency, timezone, onClose }: Props) {
  if (!cell) return null;
  const dayLabel = HEATMAP_DAYS[cell.dayIndex] ?? `Ngày ${cell.dayIndex + 1}`;
  const hourLabel = `${String(cell.hour).padStart(2, "0")}:00 - ${String(cell.hour + 1).padStart(2, "0")}:00`;
  const payments = cell.payments ?? [];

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

        {payments.length === 0 ? (
          <div className="an-state-box">
            <strong>Chưa có danh sách hóa đơn chi tiết</strong>
            <span>API Backend chưa trả về chi tiết thanh toán cho khung giờ này.</span>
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
                    <td>{payment.paidAt}</td>
                    <td>{payment.tableName}</td>
                    <td>{payment.branchName}</td>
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
