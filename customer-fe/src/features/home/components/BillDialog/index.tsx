import { CreditCard, Loader2, Printer, ReceiptText, RefreshCw, X } from "lucide-react";
import { useCallback, useEffect, useState } from "react";
import { createPortal } from "react-dom";
import { useTranslation } from "react-i18next";

import { getOrderStatusLabel } from "@/i18n/menuLabels";
import { getCustomerBill, type CustomerBill, type CustomerBillLine } from "../../services/bill.service";
import type { CustomerRestaurantBranch } from "../../services/restaurant.service";
import { formatCurrency } from "../../utils/order.utils";

interface BillDialogProps {
  restaurant: CustomerRestaurantBranch;
  /** Doi gia tri nay (vd so don / tong tien) de tai lai hoa don khi co thay doi realtime. */
  refreshKey?: string | number;
  canCheckout: boolean;
  onClose: () => void;
  onCheckout: () => void;
}

const formatDateTime = (value: Date, language: string) => new Intl.DateTimeFormat(language === "en" ? "en-GB" : "vi-VN", {
  day: "2-digit",
  month: "2-digit",
  year: "numeric",
  hour: "2-digit",
  minute: "2-digit",
}).format(value);

/**
 * UC-C03 View Bill: hoa don tam tinh cua ban (mon da xac nhan / dang cho duyet, thue, tong),
 * co nut in hoa don kho 80mm va nut chuyen sang thanh toan.
 */
export default function BillDialog({ restaurant, refreshKey, canCheckout, onClose, onCheckout }: BillDialogProps) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage || i18n.language;
  const [bill, setBill] = useState<CustomerBill | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    setError(false);
    try {
      setBill(await getCustomerBill());
    } catch (err) {
      console.warn("Failed to load bill", err);
      setError(true);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load, refreshKey]);

  const handlePrint = () => {
    document.body.classList.add("printing-receipt");
    const cleanup = () => {
      document.body.classList.remove("printing-receipt");
      window.removeEventListener("afterprint", cleanup);
    };
    window.addEventListener("afterprint", cleanup);
    window.print();
  };

  return (
    <>
      <div className="fixed inset-0 z-80 flex items-end justify-center bg-stone-950/45 p-3 backdrop-blur-sm sm:items-center">
        <section role="dialog" aria-modal="true" aria-labelledby="bill-title" className="flex max-h-[92vh] w-full max-w-md flex-col overflow-hidden rounded-[18px] bg-white shadow-2xl">
          <header className="flex items-center justify-between gap-3 border-b border-border/70 p-4">
            <div className="flex min-w-0 items-center gap-2.5">
              <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-[10px] bg-primary/10 text-primary">
                <ReceiptText className="h-5 w-5" />
              </span>
              <div className="min-w-0">
                <h2 id="bill-title" className="text-lg font-black text-stone-950">{t("bill.title")}</h2>
                {bill?.table.name && <p className="truncate text-xs font-semibold text-stone-500">{t("bill.table", { table: bill.table.name })}</p>}
              </div>
            </div>
            <div className="flex gap-2">
              <button type="button" onClick={() => void load()} disabled={loading} className="flex h-9 w-9 items-center justify-center rounded-full bg-app-soft text-stone-700 ring-1 ring-border/70 disabled:opacity-60" aria-label={t("bill.refresh")}>
                <RefreshCw className={"h-4 w-4 " + (loading ? "animate-spin" : "")} />
              </button>
              <button type="button" onClick={onClose} className="flex h-9 w-9 items-center justify-center rounded-full bg-app-soft text-stone-700 ring-1 ring-border/70" aria-label={t("common.close")}>
                <X className="h-4 w-4" />
              </button>
            </div>
          </header>

          <div className="flex-1 overflow-y-auto p-4">
            {loading && !bill ? (
              <div className="flex min-h-48 flex-col items-center justify-center gap-3 text-stone-500">
                <Loader2 className="h-7 w-7 animate-spin text-primary" />
                <span className="text-sm font-semibold">{t("bill.loading")}</span>
              </div>
            ) : error ? (
              <p className="rounded-[10px] bg-red-50 px-3 py-4 text-center text-sm font-bold text-red-700">{t("bill.loadError")}</p>
            ) : !bill ? (
              <div className="flex min-h-48 flex-col items-center justify-center px-6 text-center">
                <ReceiptText className="h-8 w-8 text-stone-300" />
                <p className="mt-3 text-sm font-extrabold text-stone-900">{t("bill.emptyTitle")}</p>
                <p className="mt-1 text-xs text-stone-500">{t("bill.emptyDescription")}</p>
              </div>
            ) : (
              <>
                <BillSection title={t("bill.confirmedItems")} lines={bill.confirmedItems} emptyText={t("bill.noConfirmed")} />
                <BillSection title={t("bill.pendingItems")} lines={bill.pendingItems} emptyText={t("bill.noPending")} muted />

                <dl className="mt-4 grid gap-1.5 rounded-[12px] bg-app-soft p-3.5 text-sm">
                  <div className="flex justify-between font-semibold text-stone-600"><dt>{t("bill.subtotal")}</dt><dd>{formatCurrency(bill.subtotal)}</dd></div>
                  <div className="flex justify-between font-semibold text-stone-600"><dt>{t("bill.tax")}</dt><dd>{formatCurrency(bill.taxAmount)}</dd></div>
                  <div className="mt-1 flex justify-between border-t border-border/70 pt-2 text-base font-black text-stone-950"><dt>{t("bill.total")}</dt><dd className="text-primary">{formatCurrency(bill.total)}</dd></div>
                </dl>
                {bill.pendingItems.length > 0 && <p className="mt-2 text-[11px] font-semibold text-amber-700">{t("bill.pendingHint")}</p>}
              </>
            )}
          </div>

          {bill && (
            <footer className="grid grid-cols-2 gap-2.5 border-t border-border/70 p-4">
              <button type="button" onClick={handlePrint} className="flex h-12 items-center justify-center gap-2 rounded-full bg-app-soft px-4 text-sm font-extrabold text-stone-800 ring-1 ring-border/70">
                <Printer className="h-4 w-4" />
                {t("bill.print")}
              </button>
              <button type="button" onClick={onCheckout} disabled={!canCheckout} className="flex h-12 items-center justify-center gap-2 rounded-full bg-primary px-4 text-sm font-extrabold text-white shadow-[0_14px_24px_rgba(162,58,4,0.24)] disabled:opacity-50">
                <CreditCard className="h-4 w-4" />
                {t("bill.pay")}
              </button>
            </footer>
          )}
        </section>
      </div>

      {bill && createPortal(<PrintableReceipt bill={bill} restaurant={restaurant} language={language} />, document.body)}
    </>
  );
}

function BillSection({ title, lines, emptyText, muted = false }: {
  title: string;
  lines: CustomerBillLine[];
  emptyText: string;
  muted?: boolean;
}) {
  const { t } = useTranslation();
  return (
    <section className="mb-4">
      <h3 className="mb-2 text-[11px] font-extrabold uppercase tracking-wide text-stone-400">{title} ({lines.length})</h3>
      {lines.length === 0 ? (
        <p className="text-xs text-stone-400">{emptyText}</p>
      ) : (
        <ul className="divide-y divide-border/60 rounded-[12px] border border-border/70">
          {lines.map((line) => (
            <li key={line.orderItemId} className={"grid grid-cols-[1fr_auto] gap-2 p-3 " + (muted ? "bg-amber-50/40" : "")}>
              <div className="min-w-0">
                <p className="truncate text-sm font-extrabold text-stone-950">{line.quantity} × {line.name}</p>
                <p className="mt-0.5 text-[11px] font-semibold text-stone-500">
                  {formatCurrency(line.price)} • {getOrderStatusLabel(t, line.status)}
                  {line.createdBy ? " • " + line.createdBy : ""}
                </p>
                {line.note && <p className="mt-0.5 truncate text-[11px] italic text-stone-500">{line.note}</p>}
              </div>
              <p className="text-sm font-black text-stone-900">{formatCurrency(line.lineSubtotal)}</p>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

/** Ban in kho 80mm: chi hien khi body co class "printing-receipt" (xem styles/index.css). */
function PrintableReceipt({ bill, restaurant, language }: { bill: CustomerBill; restaurant: CustomerRestaurantBranch; language: string }) {
  const { t } = useTranslation();
  const lines = [...bill.confirmedItems, ...bill.pendingItems];

  return (
    <div className="receipt-80mm" aria-hidden="true">
      <div className="receipt-center">
        <p className="receipt-title">{restaurant.restaurantName || "DineAura"}</p>
        {restaurant.branchName && <p>{restaurant.branchName}</p>}
        {restaurant.address && <p>{restaurant.address}</p>}
        <p className="receipt-heading">{t("bill.provisionalTitle")}</p>
      </div>
      <p>{t("bill.table", { table: bill.table.name })}</p>
      <p>{t("bill.printedAt", { time: formatDateTime(new Date(), language) })}</p>
      <hr />
      <table>
        <thead>
          <tr><th className="receipt-left">{t("bill.item")}</th><th>{t("bill.qty")}</th><th className="receipt-right">{t("bill.amount")}</th></tr>
        </thead>
        <tbody>
          {lines.map((line) => (
            <tr key={line.orderItemId}>
              <td className="receipt-left">{line.name}<br /><span className="receipt-small">{formatCurrency(line.price)}</span></td>
              <td>{line.quantity}</td>
              <td className="receipt-right">{formatCurrency(line.lineSubtotal)}</td>
            </tr>
          ))}
        </tbody>
      </table>
      <hr />
      <p className="receipt-row"><span>{t("bill.subtotal")}</span><span>{formatCurrency(bill.subtotal)}</span></p>
      <p className="receipt-row"><span>{t("bill.tax")}</span><span>{formatCurrency(bill.taxAmount)}</span></p>
      <p className="receipt-row receipt-total"><span>{t("bill.total")}</span><span>{formatCurrency(bill.total)}</span></p>
      <hr />
      <p className="receipt-center">{t("bill.thankYou")}</p>
    </div>
  );
}
