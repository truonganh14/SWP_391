import { Banknote, CheckCircle2, Printer, QrCode } from "lucide-react";
import { useState } from "react";
import type { FormEvent } from "react";
import { money } from "@/features/orders/orderService";
import BranchDialog, { BusyLabel } from "@/shared/BranchDialog";
import { tableSessionPaymentService } from "../tableSessionPayment";
import type { OnlineCheckoutResponse, SessionInvoice, SessionPaymentRecord } from "../tableSessionPayment";

interface Props {
  token: string;
  sessionId: string;
  tableName: string;
  invoice: SessionInvoice | null;
  payment: SessionPaymentRecord | null;
  transfers: SessionPaymentRecord[];
  onRefresh: () => Promise<void>;
  onPaid: (payment: SessionPaymentRecord) => void;
  onPrintInvoice: () => void;
  onClose: () => void;
}

export default function TablePaymentDialog({
  token, sessionId, tableName, invoice, payment, transfers, onRefresh, onPaid, onPrintInvoice, onClose,
}: Props) {
  const [method, setMethod] = useState<"cash" | "online">("cash");
  const [qrCheckout, setQrCheckout] = useState<OnlineCheckoutResponse | null>(null);
  const [selectedTransferId, setSelectedTransferId] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const activeTransferId = transfers.some((t) => t.id === selectedTransferId) ? selectedTransferId : (transfers[0]?.id ?? "");

  async function run(action: () => Promise<void>, fallbackError: string) {
    if (busy) return;
    setBusy(true);
    setError("");
    try {
      await action();
    } catch (failure) {
      setError(failure instanceof Error ? failure.message : fallbackError);
    } finally {
      setBusy(false);
    }
  }

  function handleCashSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!invoice) return;
    const received = Number(new FormData(event.currentTarget).get("received"));
    if (!Number.isInteger(received) || received < invoice.total) {
      setError("Tiền khách đưa phải là số nguyên lớn hơn hoặc bằng tổng hóa đơn.");
      return;
    }
    void run(async () => onPaid(await tableSessionPaymentService.payCash(token, sessionId, received, invoice.total)),
      "Không thể xác nhận thanh toán tiền mặt.");
  }

  function handleCreateQr() {
    void run(async () => {
      const result = await tableSessionPaymentService.createQr(token, sessionId);
      setQrCheckout(result);
      if (result.payment?.id) setSelectedTransferId(result.payment.id);
      await onRefresh();
    }, "Không thể tạo mã VietQR.");
  }

  function handleTransferConfirm(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!activeTransferId) return;
    const form = new FormData(event.currentTarget);
    const amount = Number(form.get("amount"));
    const bankReference = String(form.get("bankReference") ?? "").trim();
    if (!Number.isInteger(amount) || amount <= 0 || !bankReference) {
      setError("Vui lòng nhập số tiền hợp lệ và mã giao dịch ngân hàng.");
      return;
    }
    void run(async () => onPaid(await tableSessionPaymentService.confirmTransfer(token, activeTransferId, amount, bankReference)),
      "Không thể xác nhận chuyển khoản.");
  }

  return (
    <BranchDialog title={`Thanh toán · ${tableName}`} busy={busy} onClose={() => { if (!busy) onClose(); }} className="ts-payment-dialog">
      <div className="branch-dialog-body ts-pay-body">
        {invoice && (
          <div className="ts-pay-total-bar">
            <span>Tạm tính {money(invoice.subtotal)} · Thuế {money(invoice.tax)}</span>
            <strong>Tổng: {money(invoice.total)}</strong>
          </div>
        )}

        {error && <p className="branch-issue" role="alert">{error}</p>}

        {payment?.paymentSuccess ? (
          <p className="ts-paid-banner" role="status">
            <CheckCircle2 size={18} aria-hidden="true" />
            <span>
              Đã thanh toán {money(payment.amount)}
              {payment.method === "cash" ? ` · Tiền thừa ${money(payment.change ?? 0)}` : " · Chuyển khoản"}
            </span>
          </p>
        ) : !invoice?.lines.length || invoice.total <= 0 ? (
          <p className="ts-muted">Hóa đơn chưa có món hợp lệ để thanh toán.</p>
        ) : !invoice.payable ? (
          <p className="branch-issue" role="status">Cần hoàn tất các món (Đã xong / Đã phục vụ) trước khi thanh toán.</p>
        ) : (
          <>
            <div className="ts-mode-tabs ts-pay-tabs" role="tablist" aria-label="Phương thức thanh toán">
              <button type="button" role="tab" aria-selected={method === "cash"}
                className={`ts-mode-tab${method === "cash" ? " ts-mode-active" : ""}`}
                onClick={() => { setMethod("cash"); setError(""); }}>
                <Banknote size={15} aria-hidden="true" /> Tiền mặt
              </button>
              <button type="button" role="tab" aria-selected={method === "online"}
                className={`ts-mode-tab${method === "online" ? " ts-mode-active" : ""}`}
                onClick={() => { setMethod("online"); setError(""); }}>
                <QrCode size={15} aria-hidden="true" /> Chuyển khoản VietQR
              </button>
            </div>

            {method === "cash" ? (
              <form key={invoice.total} className="ts-pay-form" onSubmit={handleCashSubmit}>
                <label className="ts-pay-field">
                  <span>Tiền khách đưa (VND)</span>
                  <input name="received" type="number" min={invoice.total} step={1} required defaultValue={invoice.total} disabled={busy} />
                </label>
                <button type="submit" className="button primary" disabled={busy}>
                  <BusyLabel busy={busy}>Xác nhận thu tiền mặt</BusyLabel>
                </button>
              </form>
            ) : (
              <div className="ts-pay-form">
                <button type="button" className="button" disabled={busy} onClick={handleCreateQr}>
                  <QrCode size={15} aria-hidden="true" />
                  <BusyLabel busy={busy}>{qrCheckout ? "Tạo lại VietQR" : "Tạo mã VietQR"}</BusyLabel>
                </button>

                {qrCheckout?.qrUrl && (
                  <figure className="ts-pay-qr-box">
                    <img src={qrCheckout.qrUrl} width={220} height={220} alt="Mã VietQR thanh toán" />
                    <figcaption>
                      <strong>{money(qrCheckout.payment.amount)}</strong>
                      {qrCheckout.payment.onlineBankingDescription && (
                        <span>Nội dung: <code className="ts-mono">{qrCheckout.payment.onlineBankingDescription}</code></span>
                      )}
                      {qrCheckout.bankAccount?.accountNumber && (
                        <span>{qrCheckout.bankAccount.bankName || qrCheckout.bankAccount.bankPin} · {qrCheckout.bankAccount.accountNumber}</span>
                      )}
                    </figcaption>
                  </figure>
                )}

                {transfers.length > 0 && (
                  <form key={`${activeTransferId}-${invoice.total}`} className="ts-pay-form" onSubmit={handleTransferConfirm}>
                    <label className="ts-pay-field">
                      <span>Yêu cầu chuyển khoản</span>
                      <select value={activeTransferId} disabled={busy} onChange={(e) => setSelectedTransferId(e.target.value)}>
                        {transfers.map((t) => (
                          <option key={t.id} value={t.id}>
                            {(t.onlineBankingDescription || t.id)} · {money(t.amount)}{t.lastFailure ? " · Cần đối soát" : ""}
                          </option>
                        ))}
                      </select>
                    </label>
                    <label className="ts-pay-field">
                      <span>Số tiền thực nhận (VND)</span>
                      <input name="amount" type="number" min={1} step={1} required defaultValue={invoice.total} disabled={busy} />
                    </label>
                    <label className="ts-pay-field">
                      <span>Mã giao dịch ngân hàng</span>
                      <input name="bankReference" type="text" maxLength={120} required placeholder="VD: FT2435012345" disabled={busy} />
                    </label>
                    <button type="submit" className="button primary" disabled={busy || !activeTransferId}>
                      <BusyLabel busy={busy}>Xác nhận đã nhận tiền</BusyLabel>
                    </button>
                  </form>
                )}
              </div>
            )}
          </>
        )}
      </div>

      <footer className="branch-dialog-footer">
        {Boolean(invoice?.lines.length) && (
          <button type="button" className="button" disabled={busy} onClick={onPrintInvoice}>
            <Printer size={15} aria-hidden="true" /> In hóa đơn 80 mm
          </button>
        )}
        <button type="button" className="button" disabled={busy} onClick={onClose}>Đóng</button>
      </footer>
    </BranchDialog>
  );
}
