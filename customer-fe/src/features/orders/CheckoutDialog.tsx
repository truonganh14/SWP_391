// Hop thoai thanh toan (WF3): chon tien mat / chuyen khoan, hien QR, man "Cam on".
// Logic goi API nam o features/home/hooks/useOrderPayment.ts.
import { CheckCircle2, Loader2, X } from "lucide-react";
import { useState } from "react";
import { useTranslation } from "react-i18next";

import { useHomeFeature } from "@/features/home/context/home-feature.context";
import type { OrderPayment } from "@/features/home/hooks/useOrderPayment";
import { formatCurrency } from "@/features/home/utils/order.utils";

interface CheckoutDialogProps {
  payment: OrderPayment;
  totalDue: number;
  onClose: () => void;
  /** Da goi nhan vien toi thu tien mat. */
  onCashRequested: () => void;
  onGoHome: () => Promise<void>;
}

const PRIMARY_BUTTON = "mt-5 flex h-12 w-full items-center justify-center gap-2 rounded-full bg-primary text-sm font-extrabold text-white disabled:opacity-60";

export default function CheckoutDialog({ payment, totalDue, onClose, onCashRequested, onGoHome }: CheckoutDialogProps) {
  const { t } = useTranslation();
  const { restaurant: { data: { bankAccount } } } = useHomeFeature();
  const { checkoutQr, paidMessage, succeeded, paidAmount, payingMethod } = payment;
  const [method, setMethod] = useState<"online" | "cash">("online");
  const [showQr, setShowQr] = useState(false);
  const isLoading = payingMethod !== null;

  const handleContinue = async () => {
    if (isLoading) return;
    if (method === "cash") {
      if (await payment.requestCashPayment()) onCashRequested();
    } else if (await payment.requestOnlinePayment()) {
      setShowQr(true);
    }
  };

  const bankRows = checkoutQr ? [
    [t("orders.bankName"), checkoutQr.paymentInfo.bankCode || bankAccount.bankName],
    [t("orders.accountNumber"), checkoutQr.paymentInfo.accountNo || bankAccount.accountNumber],
    [t("orders.accountName"), checkoutQr.paymentInfo.accountName || bankAccount.accountName],
    [t("orders.transferContent"), checkoutQr.paymentInfo.addInfo],
  ].filter(([, value]) => value) : [];

  return (
    <div className="fixed inset-0 z-80 flex items-end justify-center bg-stone-950/45 p-3 sm:items-center">
      <section role="dialog" aria-modal="true" aria-labelledby="checkout-title" className="max-h-[92vh] w-full max-w-md overflow-y-auto rounded-[18px] bg-white p-5">
        {succeeded ? (
          <div className="text-center">
            <CheckCircle2 className="mx-auto h-16 w-16 text-emerald-600" />
            <h2 id="checkout-title" className="mt-4 text-2xl font-black text-stone-950">{t("orders.thankYouTitle")}</h2>
            <p className="mt-2 text-sm text-stone-500">{t("orders.thankYouDescription")}</p>
            <p className="mt-4 text-3xl font-black text-primary">{formatCurrency(paidAmount || totalDue)}</p>
            <button type="button" onClick={onGoHome} className={PRIMARY_BUTTON}>{t("orders.goHome")}</button>
          </div>
        ) : (
          <>
            <div className="flex items-center justify-between">
              <h2 id="checkout-title" className="text-lg font-extrabold text-stone-950">{t("orders.paymentMethod")}</h2>
              <button type="button" onClick={onClose} disabled={isLoading} aria-label={t("orders.closePayment")} className="p-2 text-stone-600">
                <X className="h-5 w-5" />
              </button>
            </div>
            <p className="my-3 text-center text-3xl font-black text-primary">{formatCurrency(totalDue)}</p>

            {showQr && checkoutQr && (
              <div className="text-center">
                <img src={checkoutQr.qrImage} alt={t("orders.paymentQrAlt")} className="mx-auto h-60 w-60 object-contain" />
                {!paidMessage && <p className="mt-2 text-xs font-semibold text-stone-500">{t("orders.waitingPayment")}</p>}
                <dl className="mt-3 grid gap-1 rounded-[8px] bg-app-soft p-3 text-left text-xs">
                  {bankRows.map(([label, value]) => (
                    <div key={label} className="flex justify-between gap-3"><dt>{label}</dt><dd className="text-right font-extrabold wrap-anywhere">{value}</dd></div>
                  ))}
                </dl>
              </div>
            )}
            {showQr && !checkoutQr && <Loader2 className="mx-auto my-16 h-7 w-7 animate-spin text-primary" />}

            {!showQr && (
              <div className="grid grid-cols-2 gap-3">
                {(["online", "cash"] as const).map((value) => (
                  <button
                    key={value}
                    type="button"
                    onClick={() => setMethod(value)}
                    disabled={isLoading}
                    aria-pressed={method === value}
                    className={"rounded-xl border p-4 text-sm font-bold " + (method === value ? "border-primary bg-primary/5 text-primary" : "border-border text-stone-700")}
                  >
                    {t(value === "online" ? "orders.onlinePayment" : "orders.cashPayment")}
                  </button>
                ))}
              </div>
            )}
            {paidMessage && <p role="status" className="mt-3 text-center text-sm font-bold text-stone-700">{paidMessage}</p>}

            {showQr ? (
              <button type="button" onClick={() => setShowQr(false)} className="mt-4 h-10 w-full text-sm font-bold text-stone-500">{t("common.back")}</button>
            ) : (
              <button type="button" onClick={handleContinue} disabled={isLoading || Boolean(paidMessage)} className={PRIMARY_BUTTON}>
                {isLoading && <Loader2 className="h-4 w-4 animate-spin" />}
                {isLoading ? t("orders.processingPayment") : t(method === "online" ? "orders.continueToPayment" : "orders.callStaffForCash")}
              </button>
            )}
          </>
        )}
      </section>
    </div>
  );
}
