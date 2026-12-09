// Hop thoai thanh toan (phan cua WF5): chon tien mat / chuyen khoan, hien QR, man "Cam on".
// Duoc mo tu trang Don hang (OrdersView). Logic goi API nam o features/orders/index.tsx.
import { ArrowLeft, ArrowRight, Banknote, CheckCircle2, CreditCard, Loader2, Utensils, WalletCards, X } from "lucide-react";
import { useState } from "react";
import { useTranslation } from "react-i18next";

import type { VietQrPaymentQr } from "../../services/payment.service";
import type { CustomerRestaurantBranch } from "../../services/restaurant.service";
import { formatCurrency } from "../../utils/order.utils";

export type PaymentMethod = "online" | "cash";

interface CheckoutPaymentDialogProps {
  totalDue: number;
  ordersCount: number;
  itemsCount: number;
  tableName: string;
  checkoutQr: VietQrPaymentQr | null;
  paymentPaidMessage: string;
  paymentSucceeded: boolean;
  paymentPaidAmount: number;
  payingMethod: PaymentMethod | null;
  onClose: () => void;
  onRequestCashPayment: () => Promise<void>;
  onRequestOnlinePayment: () => Promise<boolean>;
  restaurant: CustomerRestaurantBranch;
  onGoHome: () => Promise<void>;
}

function RestaurantIdentity({ restaurant }: { restaurant: CustomerRestaurantBranch }) {
  const location = [restaurant.branchName, restaurant.address].filter(Boolean).join(" · ");

  return (
    <div className="flex items-center justify-center gap-3 text-left">
      <span className="flex h-11 w-11 shrink-0 items-center justify-center overflow-hidden rounded-[10px] bg-primary text-white shadow-sm">
        {restaurant.logoUrl ? (
          <img src={restaurant.logoUrl} alt="" className="h-full w-full object-cover" />
        ) : (
          <Utensils className="h-5 w-5" />
        )}
      </span>
      <span className="min-w-0">
        <span className="block truncate text-sm font-black text-stone-950">{restaurant.restaurantName || "Dineaura"}</span>
        {location && <span className="mt-1 block truncate text-[11px] font-semibold text-stone-500">{location}</span>}
      </span>
    </div>
  );
}

export default function CheckoutDialog({
  totalDue,
  ordersCount,
  itemsCount,
  tableName,
  checkoutQr,
  paymentPaidMessage,
  paymentSucceeded,
  paymentPaidAmount,
  payingMethod,
  onClose,
  onRequestCashPayment,
  onRequestOnlinePayment,
  restaurant,
  onGoHome,
}: CheckoutPaymentDialogProps) {
  const { t } = useTranslation();
  const [selectedMethod, setSelectedMethod] = useState<PaymentMethod>("online");
  const [paymentStep, setPaymentStep] = useState<"method" | "qr">("method");
  const isCashSelected = selectedMethod === "cash";
  const isOnlineSelected = selectedMethod === "online";
  const isLoading = payingMethod !== null;

  const handleContinue = async () => {
    if (isLoading) return;
    if (isCashSelected) {
      await onRequestCashPayment();
      return;
    }

    const created = await onRequestOnlinePayment();
    if (created) setPaymentStep("qr");
  };


  if (paymentSucceeded) {
    return (
      <div className="fixed inset-0 z-80 flex items-end justify-center bg-stone-950/45 p-3 backdrop-blur-sm sm:items-center">
        <section role="dialog" aria-modal="true" aria-labelledby="payment-thank-you-title" className="w-full max-w-md overflow-hidden rounded-[24px] bg-white shadow-2xl">
          <div className="bg-linear-to-br from-primary/10 via-white to-amber-50 px-6 pb-7 pt-8 text-center">
            <RestaurantIdentity restaurant={restaurant} />
            <div className="mx-auto mt-8 flex h-20 w-20 items-center justify-center rounded-full bg-emerald-100 text-emerald-600 ring-8 ring-emerald-50">
              <CheckCircle2 className="h-10 w-10" strokeWidth={2.4} />
            </div>
            <h2 id="payment-thank-you-title" className="mt-6 text-2xl font-black text-stone-950">{t("orders.thankYouTitle")}</h2>
            <p className="mx-auto mt-2 max-w-xs text-sm font-semibold leading-relaxed text-stone-500">{t("orders.thankYouDescription")}</p>
            <div className="mt-5 rounded-[14px] bg-white px-4 py-4 shadow-sm ring-1 ring-border/70">
              <p className="text-[11px] font-extrabold uppercase tracking-wide text-stone-400">{t("orders.paidAmount")}</p>
              <p className="mt-1 text-3xl font-black text-primary">{formatCurrency(paymentPaidAmount || totalDue)}</p>
              {paymentPaidMessage && <p className="mt-2 text-xs font-bold text-emerald-700">{paymentPaidMessage}</p>}
            </div>
            <button type="button" onClick={onGoHome} className="mt-7 flex h-12 w-full items-center justify-center gap-2 rounded-full bg-primary px-5 text-sm font-extrabold text-white shadow-[0_14px_24px_rgba(162,58,4,0.24)]">
              {t("orders.goHome")}
              <ArrowRight className="h-4 w-4" />
            </button>
          </div>
        </section>
      </div>
    );
  }

  return (
    <div className="fixed inset-0 z-80 flex items-end justify-center bg-stone-950/45 p-3 backdrop-blur-sm sm:items-center">
      <section role="dialog" aria-modal="true" aria-labelledby="checkout-payment-title" className="max-h-[92vh] w-full max-w-md overflow-y-auto rounded-[18px] bg-white shadow-2xl">
        <div className="relative h-32 overflow-hidden rounded-t-[18px] bg-stone-200">
          <img
            src="https://images.unsplash.com/photo-1555396273-367ea4eb4db5?auto=format&fit=crop&w=900&q=80"
            alt=""
            className="h-full w-full object-cover opacity-75"
          />
          <button type="button" onClick={onClose} disabled={isLoading} className="absolute left-3 top-3 flex h-9 w-9 items-center justify-center rounded-full bg-white/90 text-stone-700 shadow-sm disabled:opacity-60" aria-label={t("orders.closePayment")}> 
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="px-4 pb-5">
          <div className="-mt-10 rounded-[8px] bg-white p-4 text-center shadow-[0_14px_36px_rgba(28,25,23,0.12)] ring-1 ring-border/70 backdrop-blur-sm">
            <RestaurantIdentity restaurant={restaurant} />
            <div className="my-4 border-t border-border/70" />
            <p className="text-[11px] font-extrabold uppercase text-stone-950">{t("orders.totalToPay")}</p>
            <p className="mt-1 text-4xl font-black text-primary">{formatCurrency(totalDue)}</p>
            <p className="mt-2 text-xs font-semibold text-stone-700">
              {t("orders.checkoutSummary", { orders: ordersCount, items: itemsCount, table: tableName })}
            </p>
          </div>

          {paymentStep === "method" ? (
            <>
              <h2 id="checkout-payment-title" className="mt-6 text-lg font-extrabold text-stone-950">{t("orders.paymentMethod")}</h2>

              <div className="mt-3 grid gap-3">
                <button
                  type="button"
                  onClick={() => setSelectedMethod("online")}
                  disabled={isLoading}
                  className={"grid grid-cols-[auto_1fr_auto] items-center gap-3 rounded-xl border p-4 text-left transition disabled:opacity-60 " + (isOnlineSelected ? "border-primary bg-primary/5 ring-1 ring-primary" : "border-border bg-white")}
                >
                  <span className="flex h-11 w-11 items-center justify-center rounded-full bg-primary/10 text-primary"><CreditCard className="h-5 w-5" /></span>
                  <span className="min-w-0">
                    <span className="block text-sm font-extrabold text-stone-950">{t("orders.onlinePayment")}</span>
                    <span className="mt-1 block text-xs font-semibold text-stone-500">{t("orders.onlinePaymentHint")}</span>
                  </span>
                  <span className={"flex h-5 w-5 items-center justify-center rounded-full border " + (isOnlineSelected ? "border-primary" : "border-stone-400")}>
                    {isOnlineSelected && <span className="h-2.5 w-2.5 rounded-full bg-primary" />}
                  </span>
                </button>

                <button
                  type="button"
                  onClick={() => setSelectedMethod("cash")}
                  disabled={isLoading}
                  className={"grid grid-cols-[auto_1fr_auto] items-center gap-3 rounded-xl border p-4 text-left transition disabled:opacity-60 " + (isCashSelected ? "border-primary bg-primary/5 ring-1 ring-primary" : "border-border bg-white")}
                >
                  <span className="flex h-11 w-11 items-center justify-center rounded-full bg-stone-100 text-stone-700"><Banknote className="h-5 w-5" /></span>
                  <span className="min-w-0">
                    <span className="block text-sm font-extrabold text-stone-950">{t("orders.cashPayment")}</span>
                    <span className="mt-1 block text-xs font-semibold text-stone-500">{t("orders.cashPaymentHint")}</span>
                  </span>
                  <span className={"flex h-5 w-5 items-center justify-center rounded-full border " + (isCashSelected ? "border-primary" : "border-stone-400")}>
                    {isCashSelected && <span className="h-2.5 w-2.5 rounded-full bg-primary" />}
                  </span>
                </button>
              </div>

              {paymentPaidMessage && (
                <div className="mt-4 flex items-start gap-2 rounded-[8px] bg-emerald-50 px-3 py-3 text-sm font-bold text-emerald-700 ring-1 ring-emerald-100">
                  <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0" />
                  <span>{paymentPaidMessage}</span>
                </div>
              )}

              {!paymentPaidMessage && (
                <p className="mt-4 flex items-start gap-2 rounded-[8px] bg-amber-50 px-3 py-3 text-xs font-semibold leading-relaxed text-amber-800 ring-1 ring-amber-100">
                  <WalletCards className="h-4 w-4 shrink-0" />
                  <span>{t("orders.paymentTip")}</span>
                </p>
              )}

              <button
                type="button"
                onClick={handleContinue}
                disabled={isLoading || Boolean(paymentPaidMessage)}
                className="mt-5 flex h-12 w-full items-center justify-center gap-2 rounded-full bg-primary px-4 text-sm font-extrabold text-white shadow-[0_14px_24px_rgba(162,58,4,0.24)] disabled:opacity-60"
              >
                {isLoading ? <Loader2 className="h-4 w-4 animate-spin" /> : isOnlineSelected ? <CreditCard className="h-4 w-4" /> : <Banknote className="h-4 w-4" />}
                {isLoading ? t("orders.processingPayment") : isOnlineSelected ? t("orders.continueToPayment") : t("orders.callStaffForCash")}
              </button>
            </>
          ) : (
            <>
              <div className="mt-6 flex items-center justify-between gap-3">
                <button
                  type="button"
                  onClick={() => setPaymentStep("method")}
                  disabled={isLoading}
                  className="inline-flex h-10 items-center gap-2 rounded-full bg-app-soft px-3 text-xs font-extrabold text-stone-700 ring-1 ring-border/70 disabled:opacity-60"
                >
                  <ArrowLeft className="h-4 w-4" />
                  {t("common.back")}
                </button>
                <span className="rounded-full bg-primary/8 px-3 py-1 text-[11px] font-extrabold text-primary ring-1 ring-primary/12">{t("orders.onlinePayment")}</span>
              </div>

              <div className="mt-4 rounded-[12px] border border-primary/20 bg-white p-4 text-center shadow-sm">
                {checkoutQr ? (
                  <>
                    <img src={checkoutQr.qrImage} alt={t("orders.paymentQrAlt")} className="mx-auto h-60 w-60 rounded-[8px] object-contain" />
                    <p className="mt-3 text-sm font-extrabold text-stone-950">{t("orders.scanToPay")}</p>
                    <p className="mt-1 text-xs font-semibold text-stone-500">{t("orders.waitingPayment")}</p>
                    {(checkoutQr.paymentInfo.bankCode || restaurant.bankAccount.bankName) && (
                      <div className="mt-3 grid gap-1 rounded-[8px] bg-app-soft px-3 py-2 text-left text-[11px] text-stone-600">
                        <p><span className="font-semibold">{t("orders.bankName")}:</span> <span className="font-extrabold text-stone-900">{checkoutQr.paymentInfo.bankCode || restaurant.bankAccount.bankName}</span></p>
                        {(checkoutQr.paymentInfo.accountNo || restaurant.bankAccount.accountNumber) && <p><span className="font-semibold">{t("orders.accountNumber")}:</span> <span className="font-extrabold text-stone-900">{checkoutQr.paymentInfo.accountNo || restaurant.bankAccount.accountNumber}</span></p>}
                        {(checkoutQr.paymentInfo.accountName || restaurant.bankAccount.accountName) && <p><span className="font-semibold">{t("orders.accountName")}:</span> <span className="font-extrabold text-stone-900">{checkoutQr.paymentInfo.accountName || restaurant.bankAccount.accountName}</span></p>}
                      </div>
                    )}
                    {checkoutQr.paymentInfo.addInfo && (
                      <p className="mt-3 wrap-break-word rounded-[8px] bg-app-soft px-3 py-2 text-[11px] font-bold text-stone-600">{checkoutQr.paymentInfo.addInfo}</p>
                    )}
                  </>
                ) : (
                  <div className="flex min-h-64 flex-col items-center justify-center gap-3 text-stone-500">
                    <Loader2 className="h-7 w-7 animate-spin text-primary" />
                    <span className="text-sm font-bold">{t("orders.processingPayment")}</span>
                  </div>
                )}
              </div>

              {paymentPaidMessage && (
                <div className="mt-4 flex items-start gap-2 rounded-[8px] bg-emerald-50 px-3 py-3 text-sm font-bold text-emerald-700 ring-1 ring-emerald-100">
                  <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0" />
                  <span>{paymentPaidMessage}</span>
                </div>
              )}
            </>
          )}
        </div>
      </section>
    </div>
  );
}
