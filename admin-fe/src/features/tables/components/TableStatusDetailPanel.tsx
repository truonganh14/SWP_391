import {
  ArrowRightLeft, Check, CheckCircle2, Clock3, Copy, CreditCard, Info, LayoutGrid, Printer,
  QrCode, RotateCcw, ShoppingBag, UsersRound, X,
} from "lucide-react";
import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { money, orderService, statusLabels, useOrderEvents } from "@/features/orders/orderService";
import type { OrderCard } from "@/features/orders/orderService";
import { canReleaseTable, tableStatusLabels } from "../tableStatus";
import type { TableStatusItem } from "../tableStatus";
import { buildTableOrderSummary, tableSessionPaymentService } from "../tableSessionPayment";
import type { SessionInvoiceView, SessionPaymentRecord } from "../tableSessionPayment";
import TablePaymentDialog from "./TablePaymentDialog";

const timeFormat = new Intl.DateTimeFormat("vi-VN", {
  hour: "2-digit", minute: "2-digit", day: "2-digit", month: "2-digit", timeZone: "Asia/Ho_Chi_Minh",
});

function formatDateTime(iso: string | null) {
  if (!iso) return "—";
  const parsed = new Date(iso);
  return Number.isFinite(parsed.getTime()) ? timeFormat.format(parsed) : "—";
}

function formatDuration(openedAt: string | null, nowMs: number) {
  if (!openedAt) return "—";
  const started = new Date(openedAt).getTime();
  if (!Number.isFinite(started)) return "—";
  const minutes = Math.max(0, Math.floor((nowMs - started) / 60_000));
  if (minutes < 60) return `${minutes} phút`;
  const hours = Math.floor(minutes / 60);
  const rem = minutes % 60;
  return rem ? `${hours} giờ ${rem} phút` : `${hours} giờ`;
}

function printTableInvoice() {
  if (typeof window.print !== "function") return;
  document.body.classList.add("ts-receipt-print");
  window.addEventListener("afterprint", () => document.body.classList.remove("ts-receipt-print"), { once: true });
  window.print();
}

interface Props {
  token: string;
  branchId: string;
  restaurantName?: string;
  table?: TableStatusItem;
  branchName: string;
  branchActive: boolean;
  canViewQr: boolean;
  canManageOrdersAndPayment: boolean;
  qrUrl?: string;
  canReleaseUnavailable: boolean;
  onClose: () => void;
  onOpenQr: (table: TableStatusItem) => void;
  onRequestRelease: (table: TableStatusItem) => void;
  onRequestTransfer: (table: TableStatusItem) => void;
  onPaymentCompleted?: () => void;
  onNotice?: (message: string) => void;
}

export default function TableStatusDetailPanel({
  token, branchId, restaurantName, table, branchName, branchActive, canViewQr,
  canManageOrdersAndPayment, qrUrl, canReleaseUnavailable, onClose, onOpenQr,
  onRequestRelease, onRequestTransfer, onPaymentCompleted, onNotice,
}: Props) {
  const [copied, setCopied] = useState(false);
  const [nowMs, setNowMs] = useState(() => Date.now());
  const [activeOrders, setActiveOrders] = useState<OrderCard[]>([]);
  const [invoiceView, setInvoiceView] = useState<SessionInvoiceView | null>(null);
  const [transfers, setTransfers] = useState<SessionPaymentRecord[]>([]);
  const [ordersLoading, setOrdersLoading] = useState(false);
  const [ordersError, setOrdersError] = useState("");
  const [paymentOpen, setPaymentOpen] = useState(false);
  // Keep paid invoice visible on the same table right after payment closes the session, so staff can print it.
  const [paidSession, setPaidSession] = useState<{ tableId: string; sessionId: string; view: SessionInvoiceView } | null>(null);
  const requestRef = useRef<AbortController | null>(null);

  const tableId = table?.tableId ?? "";
  const openSessionId = table?.guestSessionOpen ? table.guestSessionId : null;
  const retainedPaid = paidSession?.tableId === tableId ? paidSession : null;
  const sessionId = openSessionId || retainedPaid?.sessionId || null;

  useEffect(() => {
    setCopied(false);
    setPaymentOpen(false);
    setOrdersError("");
    setActiveOrders([]);
    setInvoiceView(null);
    setTransfers([]);
    setPaidSession((cur) => (cur?.tableId === tableId ? cur : null));
  }, [tableId]);

  useEffect(() => {
    if (!table?.guestSessionOpen) return;
    setNowMs(Date.now());
    const timer = window.setInterval(() => setNowMs(Date.now()), 30_000);
    return () => window.clearInterval(timer);
  }, [table?.guestSessionOpen, table?.guestSessionOpenedAt]);

  const loadOrderData = useCallback(async (targetSessionId: string, silent = false) => {
    if (!canManageOrdersAndPayment || !branchId || !targetSessionId) return;
    requestRef.current?.abort();
    const controller = new AbortController();
    requestRef.current = controller;
    if (!silent) setOrdersLoading(true);
    setOrdersError("");
    try {
      const [ordersList, nextView, nextTransfers] = await Promise.all([
        orderService.active(token, branchId),
        tableSessionPaymentService.invoice(token, targetSessionId, controller.signal),
        tableSessionPaymentService.transfers(token, targetSessionId, controller.signal),
      ]);
      if (controller.signal.aborted) return;
      setActiveOrders(ordersList);
      setInvoiceView(nextView);
      setTransfers(nextTransfers);
      if (nextView.payment?.paymentSuccess) {
        setPaidSession({ tableId, sessionId: targetSessionId, view: nextView });
      }
    } catch (failure) {
      if (!controller.signal.aborted) {
        setOrdersError(failure instanceof Error ? failure.message : "Không thể tải danh sách món và hóa đơn.");
      }
    } finally {
      if (requestRef.current === controller) requestRef.current = null;
      if (!controller.signal.aborted) setOrdersLoading(false);
    }
  }, [branchId, canManageOrdersAndPayment, tableId, token]);

  useEffect(() => {
    if (!canManageOrdersAndPayment || !openSessionId) {
      requestRef.current?.abort();
      setOrdersLoading(false);
      return;
    }
    void loadOrderData(openSessionId);
    return () => requestRef.current?.abort();
  }, [canManageOrdersAndPayment, openSessionId, loadOrderData]);

  useOrderEvents(token, (event, data) => {
    if (!canManageOrdersAndPayment || !sessionId) return;
    const payload = data as { sessionId?: string; isSuccess?: boolean };
    if (event === "order:paid" && payload.sessionId === sessionId && payload.isSuccess) {
      void loadOrderData(sessionId, true);
      onPaymentCompleted?.();
    } else if (openSessionId) {
      void loadOrderData(openSessionId, true);
    }
  });

  const summary = useMemo(
    () => buildTableOrderSummary(activeOrders, tableId, invoiceView ?? retainedPaid?.view ?? null),
    [activeOrders, tableId, invoiceView, retainedPaid],
  );

  async function copyQrLink() {
    if (!qrUrl || !navigator.clipboard) return;
    try {
      await navigator.clipboard.writeText(qrUrl);
      setCopied(true);
      onNotice?.("Đã sao chép đường link QR.");
      window.setTimeout(() => setCopied(false), 2500);
    } catch {
      // Clipboard may be blocked in non-secure contexts.
    }
  }

  function handlePaid(settled: SessionPaymentRecord) {
    if (!sessionId || !table) return;
    const nextView: SessionInvoiceView = { invoice: settled.invoice ?? summary.invoice, payment: settled };
    setInvoiceView(nextView);
    setPaidSession({ tableId: table.tableId, sessionId, view: nextView });
    setTransfers([]);
    onNotice?.(`Đã thanh toán ${money(settled.amount)} cho ${table.tableName}.`);
    onPaymentCompleted?.();
  }

  if (!table) {
    return (
      <aside className="surface ts-detail-panel ts-detail-empty" aria-label="Chi tiết bàn">
        <span className="branch-symbol"><LayoutGrid size={22} aria-hidden="true" /></span>
        <h2>Chọn bàn để xem thông tin</h2>
        <p>Chọn bàn trên sơ đồ bên trái để xem chi tiết.</p>
      </aside>
    );
  }

  const tone = table.tableStatus.toLowerCase();
  const releasable = canReleaseUnavailable && canReleaseTable(table, {
    loaded: Boolean(invoiceView) && !ordersLoading && !ordersError,
    activeItemCount: summary.activeItemCount,
  });
  const statusLabel = tableStatusLabels[table.tableStatus];

  return (
    <>
      <aside className="surface ts-detail-panel" aria-label={`Chi tiết ${table.tableName}`}>
        <header className="ts-detail-header">
          <div className="ts-detail-heading">
            <div className="ts-detail-title-row">
              <h2>{table.tableName}</h2>
              <span className={`ts-status-pill ts-pill-${tone}`}>{statusLabel}</span>
            </div>
            <p>{branchName} · {table.roomName ?? "Chưa rõ khu vực"}</p>
          </div>
          <button type="button" className="branch-icon-button" aria-label="Đóng chi tiết bàn" onClick={onClose}>
            <X size={18} aria-hidden="true" />
          </button>
        </header>

        <div className="ts-detail-body">
          <section className="ts-detail-section" aria-labelledby="ts-info-heading">
            <h3 id="ts-info-heading">Thông tin bàn</h3>
            <dl className="ts-dl">
              <div><dt>Khu vực</dt><dd>{table.roomName ?? "—"}</dd></div>
              <div><dt>Sức chứa</dt><dd>{table.capacity == null ? "Chưa rõ" : `${table.capacity} người`}</dd></div>
              <div><dt>Trạng thái hiệu lực</dt><dd>{statusLabel}</dd></div>
              <div><dt>Hoạt động</dt><dd>{table.isActive && table.roomActive && branchActive ? "Đang hoạt động" : "Đang tắt / ẩn"}</dd></div>
              <div><dt>Cờ khả dụng</dt><dd>{table.isAvailable ? "Sẵn sàng" : "Đang giữ"}</dd></div>
              <div><dt>Đồng bộ</dt><dd>v{table.version} · {formatDateTime(table.updatedAt)}</dd></div>
            </dl>
          </section>

          <section className="ts-detail-section" aria-labelledby="ts-session-heading">
            <h3 id="ts-session-heading"><UsersRound size={16} aria-hidden="true" /> Phiên khách (GuestSession)</h3>
            {table.guestSessionOpen ? (
              <>
                <dl className="ts-dl">
                  <div><dt>Trạng thái phiên</dt><dd>Đang mở</dd></div>
                  <div><dt>Mã phiên</dt><dd className="ts-mono">{table.guestSessionId ?? "—"}</dd></div>
                  <div><dt>Bắt đầu lúc</dt><dd>{formatDateTime(table.guestSessionOpenedAt)}</dd></div>
                  <div><dt>Thời lượng</dt><dd><Clock3 size={13} aria-hidden="true" /> {formatDuration(table.guestSessionOpenedAt, nowMs)}</dd></div>
                  <div><dt>Độ ưu tiên</dt><dd>{table.priority}</dd></div>
                  <div><dt>Số món</dt><dd>{summary.activeItemCount} món</dd></div>
                </dl>
                <p className="ts-note">
                  <Info size={15} aria-hidden="true" />
                  <span>
                    {releasable
                      ? "Khách chưa có món nào. Nếu khách đã rời đi hoặc đổi bàn, bấm Giải phóng bàn để đóng phiên."
                      : "Bàn đang có phiên khách mở. Phiên tự đóng sau khi thanh toán xong."}
                  </span>
                </p>
              </>
            ) : (
              <p className="ts-muted">Bàn hiện không có phiên khách đang mở.</p>
            )}
          </section>

          <section className="ts-detail-section" aria-labelledby="ts-order-section-heading">
            <h3 id="ts-order-section-heading"><ShoppingBag size={15} aria-hidden="true" /> Món đã đặt &amp; Thanh toán</h3>

            {!canManageOrdersAndPayment ? (
              <p className="ts-muted">Chỉ Chủ nhà hàng, Quản lý hoặc Nhân viên mới xem và thanh toán hóa đơn bàn.</p>
            ) : !sessionId ? (
              <p className="ts-muted">Chưa có phiên gọi món đang mở tại bàn này.</p>
            ) : ordersLoading && !summary.items.length ? (
              <p className="ts-muted" role="status">Đang tải danh sách món và hóa đơn…</p>
            ) : ordersError ? (
              <div className="ts-order-error" role="alert">
                <span>{ordersError}</span>
                <button type="button" className="button" onClick={() => void loadOrderData(sessionId)}>Thử lại</button>
              </div>
            ) : !summary.items.length ? (
              <p className="ts-muted">Khách chưa đặt món nào trong phiên này.</p>
            ) : (
              <>
                {summary.isPaid && summary.payment && (
                  <p className="ts-paid-banner" role="status">
                    <CheckCircle2 size={16} aria-hidden="true" />
                    <span>
                      Đã thanh toán {money(summary.payment.amount)}
                      {summary.payment.method === "cash" ? ` · Tiền thừa ${money(summary.payment.change ?? 0)}` : ""}
                    </span>
                  </p>
                )}

                <ul className="ts-order-list" aria-label="Danh sách món đã đặt">
                  {summary.items.map((item) => (
                    <li key={item.id} className={`ts-order-item${item.cancelled ? " ts-order-item-cancelled" : ""}`}>
                      <div className="ts-order-item-main">
                        <span className="ts-order-item-name"><strong>{item.quantity}×</strong> {item.name}</span>
                        <span className="ts-order-item-price">{item.cancelled ? "Đã hủy" : money(item.lineTotal)}</span>
                      </div>
                      {(item.status || item.note) && (
                        <div className="ts-order-item-sub">
                          {item.status && <span className={`ts-item-status ts-item-status-${item.status}`}>{statusLabels[item.status]}</span>}
                          {item.note && <span className="ts-order-item-note">Ghi chú: {item.note}</span>}
                        </div>
                      )}
                    </li>
                  ))}
                </ul>

                <dl className="ts-bill-summary">
                  <div><dt>Tạm tính</dt><dd>{money(summary.subtotal)}</dd></div>
                  <div><dt>Thuế</dt><dd>{money(summary.tax)}</dd></div>
                  <div className="ts-bill-total"><dt>Tổng cộng</dt><dd>{money(summary.total)}</dd></div>
                </dl>

                {!summary.isPaid && summary.invoice && !summary.invoice.payable && (
                  <p className="ts-note">
                    <Info size={15} aria-hidden="true" />
                    <span>
                      {summary.pendingItemCount > 0
                        ? `Còn ${summary.pendingItemCount} món chưa hoàn tất (Đã xong / Đã phục vụ) trước khi thanh toán.`
                        : "Cần hoàn tất các món trước khi thanh toán."}
                    </span>
                  </p>
                )}

                <div className="ts-order-actions">
                  {!summary.isPaid && (
                    <button type="button" className="button primary" disabled={!summary.canPay} onClick={() => setPaymentOpen(true)}>
                      <CreditCard size={16} aria-hidden="true" /> Thanh toán
                    </button>
                  )}
                  <button type="button" className="button" disabled={!summary.canPrintInvoice} onClick={printTableInvoice}>
                    <Printer size={16} aria-hidden="true" /> In hóa đơn
                  </button>
                </div>
              </>
            )}
          </section>
        </div>

        <footer className="ts-detail-footer">
          {canViewQr && (
            <button type="button" className="button primary" onClick={() => onOpenQr(table)}>
              <QrCode size={16} aria-hidden="true" /> Xem QR gọi món
            </button>
          )}
          {canViewQr && qrUrl && (
            <button type="button" className="button" onClick={() => void copyQrLink()}>
              {copied ? <Check size={16} aria-hidden="true" /> : <Copy size={16} aria-hidden="true" />}
              {copied ? "Đã sao chép link" : "Sao chép link QR"}
            </button>
          )}
          {canReleaseUnavailable && openSessionId && !summary.isPaid && (
            <button type="button" className="button" onClick={() => onRequestTransfer(table)}>
              <ArrowRightLeft size={16} aria-hidden="true" /> Chuyển bàn
            </button>
          )}
          {releasable && (
            <button type="button" className="button" onClick={() => onRequestRelease(table)}>
              <RotateCcw size={16} aria-hidden="true" /> {table.guestSessionOpen ? "Giải phóng bàn" : "Đánh dấu trống"}
            </button>
          )}
        </footer>
      </aside>

      {paymentOpen && sessionId && (
        <TablePaymentDialog
          token={token}
          sessionId={sessionId}
          tableName={table.tableName}
          invoice={summary.invoice}
          payment={summary.payment}
          transfers={transfers}
          onRefresh={() => loadOrderData(sessionId)}
          onPaid={handlePaid}
          onPrintInvoice={printTableInvoice}
          onClose={() => setPaymentOpen(false)}
        />
      )}

      {summary.canPrintInvoice && summary.invoice && createPortal(
        <article className="ts-receipt-print-root" aria-hidden="true">
          <header className="ts-receipt-head">
            {restaurantName && <strong>{restaurantName}</strong>}
            <div>{branchName}</div>
            <h1>{summary.isPaid ? "HÓA ĐƠN THANH TOÁN" : "HÓA ĐƠN TẠM TÍNH"}</h1>
          </header>
          <p className="ts-receipt-meta">
            Bàn {summary.invoice.tableName || table.tableName}{table.roomName ? ` (${table.roomName})` : ""} ·{" "}
            {formatDateTime(summary.payment?.paidAt ?? new Date().toISOString())}
            {summary.payment?.id ? ` · ${summary.payment.id}` : ""}
          </p>
          <table className="ts-receipt-table">
            <thead><tr><th>Món</th><th>SL</th><th>T.Tiền</th></tr></thead>
            <tbody>
              {summary.invoice.lines.map((l) => (
                <tr key={l.orderItemId}><td>{l.name}</td><td>{l.quantity}</td><td>{money(l.total)}</td></tr>
              ))}
            </tbody>
          </table>
          <div className="ts-receipt-totals">
            <div><span>Tạm tính</span><span>{money(summary.invoice.subtotal)}</span></div>
            <div><span>Thuế</span><span>{money(summary.invoice.tax)}</span></div>
            <div className="ts-receipt-grand"><span>Tổng cộng</span><strong>{money(summary.invoice.total)}</strong></div>
            {summary.payment?.method === "cash" && summary.payment.cashReceived != null && (
              <>
                <div><span>Khách đưa</span><span>{money(summary.payment.cashReceived)}</span></div>
                <div><span>Tiền thừa</span><span>{money(summary.payment.change ?? 0)}</span></div>
              </>
            )}
          </div>
          <p className="ts-receipt-foot">{summary.isPaid ? "Đã thanh toán · Cảm ơn quý khách!" : "Phiếu tạm tính · Chưa thanh toán"}</p>
        </article>,
        document.body,
      )}
    </>
  );
}
