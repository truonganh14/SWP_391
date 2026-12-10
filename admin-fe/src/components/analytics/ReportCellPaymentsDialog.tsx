import { ReceiptText, X } from "lucide-react";
import { useEffect, useRef } from "react";
import { formatCurrency, HEATMAP_DAYS } from "../../analytics";
import type { CellPaymentDetail, HeatmapCell } from "../../analytics";
import type { BranchCellPayment } from "../../branchAnalytics";

interface Props {
  cell: HeatmapCell | null;
  currency: string;
  timezone: string;
  branchDetails?: { payments?: BranchCellPayment[]; error: string };
  onClose: () => void;
}

function methodLabel(method: string | null): string {
  if (method?.toLowerCase() === "cash") return "Tiền mặt";
  if (method && ["online", "transfer"].includes(method.toLowerCase())) return "Chuyển khoản";
  return method ?? "—";
}

export default function ReportCellPaymentsDialog({ cell, currency, timezone, branchDetails, onClose }: Props) {
  const dialog = useRef<HTMLDialogElement>(null);
  const open = cell !== null;
  useEffect(() => {
    const element = dialog.current;
    if (!open || !element) return;
    element.showModal();
    return () => element.close();
  }, [open]);

  if (!cell) return null;
  const dayLabel = HEATMAP_DAYS[cell.dayIndex] ?? `Ngày ${cell.dayIndex + 1}`;
  const hourLabel = `${String(cell.hour).padStart(2, "0")}:00 - ${String(cell.hour + 1).padStart(2, "0")}:00`;
  const payments: (BranchCellPayment | CellPaymentDetail)[] = branchDetails
    ? branchDetails.payments ?? [] : cell.payments ?? [];
  const dateTime = new Intl.DateTimeFormat("vi-VN", { timeZone: timezone, dateStyle: "short", timeStyle: "short" });

  return (
      <dialog
        ref={dialog}
        className="an-dialog an-dialog-lg"
        aria-labelledby="an-cell-payments-title"
        onCancel={(event) => {
          event.preventDefault();
          onClose();
        }}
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

        {branchDetails?.error ? (
          <p className="an-state-box an-state-error" role="alert">{branchDetails.error}</p>
        ) : branchDetails && !branchDetails.payments ? (
          <p className="an-state-box" role="status">Đang tải giao dịch…</p>
        ) : payments.length === 0 ? (
          <div className="an-state-box">
            <strong>Không có giao dịch trong khung giờ này.</strong>
          </div>
        ) : (
          <div style={{ overflowX: "auto" }}>
            <table className="an-branch-table">
              <thead>
                <tr>
                  <th>Thời gian thanh toán</th>
                  <th>Bàn</th>
                  {!branchDetails && <th>Chi nhánh</th>}
                  <th>Phương thức</th>
                  <th>Số tiền</th>
                  {!branchDetails && <><th>Thu ngân</th><th>Mã chuyển khoản</th></>}
                </tr>
              </thead>
              <tbody>
                {payments.map((payment) => (
                  <tr key={payment.id}>
                    <td>{dateTime.format(new Date(payment.paidAt))}</td>
                    <td>{payment.tableName || "—"}</td>
                    {"branchName" in payment && <td>{payment.branchName}</td>}
                    <td>{methodLabel(payment.paymentMethod)}</td>
                    <td><strong>{formatCurrency(payment.amount, currency)}</strong></td>
                    {"branchName" in payment && <><td>{payment.cashierName || "—"}</td><td>{payment.transferReference || "—"}</td></>}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        <div className="an-dialog-actions">
          <button type="button" className="an-btn" onClick={onClose}>Đóng</button>
        </div>
      </dialog>
  );
}
