import { ArrowLeft, ArrowRight, Banknote, CheckCircle2, ChevronDown, ClipboardList, CreditCard, Loader2, Minus, Pencil, Plus, ReceiptText, RefreshCw, Save, Trash2, UserRound, Utensils, WalletCards, X } from "lucide-react";
import { useMemo, useState } from "react";
import { useTranslation } from "react-i18next";

import Header from "../../../../components/Header";
import type { ActiveOrderGuest, CustomerOrder, CustomerOrderItem, MenuItem } from "../../types/menu.type";
import { canCheckoutOrders, canEditCustomerOrder, formatCurrency, getEffectiveOrderItemStatus, getOrderMoneySummary, getOrdersMoneySummary, getStatusClasses, getVisibleOrderItems } from "../../utils/order.utils";
import type { Table } from "@/types/table.type";
import type { UpdateOrderPayload } from "../../services/order.service";
import type { VietQrPaymentQr } from "../../services/payment.service";
import { getOrderStatusLabel } from "@/i18n/menuLabels";
import { DISH_IMAGE_FALLBACK } from "../../constants/menu.constants";
import type { CustomerRestaurantBranch } from "../../services/restaurant.service";
import BillDialog from "../BillDialog";

interface CreateOrderItemRequest {
  orderItemId: string;
  menuItemId: string;
  name: string;
  image?: string;
  note?: string;
  quantity: number;
}

type PaymentMethod = "online" | "cash";

interface OrdersViewProps {
  table: Table;
  orders: CustomerOrder[];
  menuItems: MenuItem[];
  activeOrderGuests: ActiveOrderGuest[];
  ordersLoading: boolean;
  onRefresh: () => void;
  updatingOrderId: string | null;
  deletingOrderItemId: string | null;
  creatingOrderItemId: string | null;
  updatedBy: string;
  onUpdateOrder: (orderId: string, payload: UpdateOrderPayload) => Promise<boolean>;
  onDeleteOrderItem: (orderItemId: string) => Promise<boolean>;
  onCreateOrderItem: (payload: CreateOrderItemRequest) => Promise<boolean>;
  checkoutQr: VietQrPaymentQr | null;
  paymentPaidMessage: string;
  paymentSucceeded: boolean;
  paymentPaidAmount: number;
  payingMethod: PaymentMethod | null;
  onRequestCashPayment: () => Promise<boolean>;
  onRequestOnlinePayment: () => Promise<boolean>;
  onClearCheckoutPayment: () => void;
  restaurant: CustomerRestaurantBranch;
  onGoHome: () => Promise<void>;
}

export default function OrdersView({
  table,
  orders,
  menuItems,
  activeOrderGuests,
  ordersLoading,
  onRefresh,
  updatingOrderId,
  deletingOrderItemId,
  creatingOrderItemId,
  updatedBy,
  onUpdateOrder,
  onDeleteOrderItem,
  onCreateOrderItem,
  checkoutQr,
  paymentPaidMessage,
  paymentSucceeded,
  paymentPaidAmount,
  payingMethod,
  onRequestCashPayment,
  onRequestOnlinePayment,
  onClearCheckoutPayment,
  restaurant,
  onGoHome,
}: OrdersViewProps) {
  const { t, i18n } = useTranslation();
  const [editingOrderId, setEditingOrderId] = useState<string | null>(null);
  const [expandedOrderId, setExpandedOrderId] = useState<string | null>(null);
  const [checkoutOpen, setCheckoutOpen] = useState(false);
  const [billOpen, setBillOpen] = useState(false);
  const itemsCount = orders.reduce((sum, order) => sum + getVisibleOrderItems(order).length, 0);
  const checkoutSummary = useMemo(() => getOrdersMoneySummary(orders), [orders]);
  const totalDue = checkoutSummary.total;
  const canCheckout = useMemo(() => canCheckoutOrders(orders), [orders]);
  const editingOrder = editingOrderId
    ? orders.find((order) => order.id === editingOrderId && canEditOrder(order)) ?? null
    : null;

  return (
    <div className="flex flex-1 flex-col">
      <Header table={table} />

      <section className="mt-16 px-4 pb-4 pt-5">
        <div className="rounded-[8px] border border-primary/15 bg-white shadow-[0_14px_36px_rgba(28,25,23,0.07)]">
          <div className="flex items-start justify-between gap-4 border-b border-border/70 p-4">
            <div className="min-w-0">
              <p className="text-[11px] font-bold uppercase tracking-[0.16em] text-primary/70">
                {t("orders.kitchenTracker")}
              </p>
              <h2 className="mt-1 text-[22px] font-black leading-tight text-stone-950">{t("orders.currentOrders")}</h2>
              <p className="mt-1 truncate text-xs font-semibold text-stone-500">{table.tableName}</p>
            </div>
            <div className="flex shrink-0 gap-2">
              <button
                type="button"
                onClick={() => setBillOpen(true)}
                disabled={orders.length === 0}
                className="flex h-11 items-center gap-1.5 rounded-full bg-primary/8 px-3.5 text-xs font-extrabold text-primary shadow-sm ring-1 ring-primary/15 transition active:scale-[0.98] disabled:opacity-50"
              >
                <ReceiptText className="h-4 w-4" />
                {t("bill.view")}
              </button>
              <button
                type="button"
                onClick={onRefresh}
                disabled={ordersLoading}
                className="flex h-11 w-11 shrink-0 items-center justify-center rounded-full bg-app-soft text-stone-700 shadow-sm ring-1 ring-border/70 transition active:scale-[0.98] disabled:opacity-60"
                aria-label={t("orders.refresh")}
              >
                <RefreshCw className={"h-4 w-4 " + (ordersLoading ? "animate-spin" : "")} />
              </button>
            </div>
          </div>

          <div className="grid grid-cols-3 divide-x divide-border/70 text-center">
            <div className="px-2 py-3.5">
              <p className="text-[10px] font-extrabold uppercase text-stone-400">{t("orders.orders")}</p>
              <p className="mt-1 text-lg font-black text-stone-950">{orders.length}</p>
            </div>
            <div className="px-2 py-3.5">
              <p className="text-[10px] font-extrabold uppercase text-stone-400">{t("orders.items")}</p>
              <p className="mt-1 text-lg font-black text-stone-950">{itemsCount}</p>
            </div>
            <div className="px-2 py-3.5">
              <p className="text-[10px] font-extrabold uppercase text-stone-400">{t("orders.due")}</p>
              <p className="mt-1 text-sm font-black text-primary">{formatCurrency(totalDue)}</p>
            </div>
          </div>
        </div>

        {activeOrderGuests.length > 0 && (
          <div className="mt-3 flex gap-2 overflow-x-auto pb-1 scrollbar-none" aria-live="polite">
            {activeOrderGuests.map((guest) => (
              <div key={guest.name} className="flex py-4 px-4 w-full items-center gap-2.5 rounded-[8px] border border-primary/20 bg-white shadow-[0_8px_20px_rgba(180,83,9,0.08)]">
                <span className="relative flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-primary text-white">
                  <span className="absolute inset-0 animate-ping rounded-full bg-primary/15" />
                  <UserRound className="relative h-4 w-4" />
                </span>
                <div className="min-w-0">
                  <p className="truncate text-sm font-extrabold text-stone-950">{guest.name}</p>
                  <p className="truncate text-[11px] font-bold text-amber-700">{t("orders.orderingNow")}</p>
                </div>
              </div>
            ))}
          </div>
        )}
      </section>

      <section className="flex flex-1 flex-col gap-3 px-4 pb-5">
        {ordersLoading && orders.length === 0 ? (
          <div className="flex flex-1 flex-col items-center justify-center gap-3 text-stone-500">
            <Loader2 className="h-7 w-7 animate-spin text-primary" />
            <span className="text-sm font-semibold">{t("orders.loading")}</span>
          </div>
        ) : orders.length === 0 ? (
          <div className="flex flex-1 flex-col items-center justify-center px-8 text-center">
            <div className="mb-4 flex h-16 w-16 items-center justify-center rounded-full bg-white text-stone-400 ring-1 ring-border/70">
              <ClipboardList className="h-7 w-7" />
            </div>
            <h3 className="text-base font-extrabold text-stone-900">{t("orders.emptyTitle")}</h3>
            <p className="mt-2 max-w-[240px] text-xs leading-relaxed text-stone-500">
              {t("orders.emptyDescription")}
            </p>
          </div>
        ) : (
          orders.map((order) => {
            const moneySummary = getOrderMoneySummary(order);
            const subtotal = moneySummary.subtotal;
            const taxAmount = moneySummary.taxAmount;
            const orderTotal = moneySummary.total;
            const visibleOrderItems = getVisibleOrderItems(order);
            const shortOrderId = order.id.slice(-6).toUpperCase();
            const orderTitle = order.createdBy || t("orders.orderNumber", { id: shortOrderId });
            const createdAt = formatOrderDateTime(order.createdAt, i18n.resolvedLanguage || i18n.language);
            const updatedAt = formatOrderDateTime(order.updatedAt, i18n.resolvedLanguage || i18n.language);

            const isExpanded = expandedOrderId === order.id;

            return (
              <details
                key={order.id}
                open={isExpanded}
                className="group overflow-hidden rounded-[8px] border border-border/70 bg-white shadow-[0_12px_30px_rgba(28,25,23,0.07)]"
              >
                <summary
                  className="grid cursor-pointer list-none grid-cols-[1fr_auto] gap-3 bg-linear-to-r from-white to-app-soft p-4 marker:hidden"
                  onClick={(event) => {
                    event.preventDefault();
                    setExpandedOrderId(isExpanded ? null : order.id);
                  }}
                >
                  <div className="min-w-0">
                    <div className="flex min-w-0 items-center gap-2.5">
                      <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-[8px] bg-primary/10 text-primary">
                        <ReceiptText className="h-4 w-4" />
                      </span>
                      <div className="min-w-0">
                        <h3 className="truncate text-[15px] font-black leading-tight text-stone-950">
                          {orderTitle}
                        </h3>
                        <p className="mt-1 flex min-w-0 items-center gap-1.5 text-[11px] font-semibold text-stone-500">
                          <span className="">{t("orders.updatedAt", { time: updatedAt || createdAt })}</span>
                        </p>
                      </div>
                    </div>
                  </div>

                  <div className="flex shrink-0 items-start gap-2">
                    <div className="flex flex-col items-end gap-1.5">
                      <span className={"rounded-full px-2.5 py-1 text-[10px] font-extrabold uppercase ring-1 " + (order.isPaid ? "bg-emerald-50 text-emerald-700 ring-emerald-100" : "bg-amber-50 text-amber-700 ring-amber-100")}>
                        {order.isPaid ? t("orders.paid") : t("orders.unpaid")}
                      </span>
                      <span className="text-sm font-black text-primary">{formatCurrency(orderTotal)}</span>
                    </div>
                    <ChevronDown className="mt-1 h-4 w-4 shrink-0 text-stone-400 transition group-open:rotate-180" />
                  </div>
                </summary>
                <div className="border-t border-border/70 px-4 pb-4">
                  {canEditOrder(order) && (
                    <div className="flex justify-end pt-3">
                      <button
                        type="button"
                        onClick={() => setEditingOrderId(order.id)}
                        className="inline-flex items-center gap-2 rounded-full bg-primary/10 px-3 py-2 text-xs font-bold text-primary"
                      >
                        <Pencil className="h-3.5 w-3.5" />
                        {t("orders.editOrder")}
                      </button>
                    </div>
                  )}

                  {order.note && (
                    <div className="mt-3 rounded-[8px] bg-app-soft px-3 py-2 text-[11px] font-semibold text-stone-600">
                      <span className="font-extrabold text-stone-800">{t("orders.orderNote")}</span> {order.note}
                    </div>
                  )}

                  <div className="mt-4 flex flex-col gap-3">
                    {visibleOrderItems.map((item) => {
                      const effectiveStatus = getOrderItemStatus(item, order);

                      return (
                      <div key={item.id} className="grid grid-cols-[1fr_auto] gap-3 rounded-[8px] border border-border/60 p-3">
                        <div className="min-w-0">
                          <div className="flex items-start gap-2">
                            <span className="flex h-6 min-w-6 items-center justify-center rounded-full bg-primary/10 text-[11px] font-extrabold text-primary">
                              x{item.quantity}
                            </span>
                            <div className="min-w-0">
                              <p className="line-clamp-2 text-xs font-extrabold leading-snug text-stone-900">{item.name}</p>
                              <p className="mt-1 text-[11px] font-semibold text-stone-500">
                                {formatCurrency(item.price)} {t("orders.each")}
                                {item.taxRate ? " - " + t("orders.itemTax", { rate: item.taxRate }) : ""}
                              </p>
                            </div>
                          </div>
                          {item.note && (
                            <p className="mt-2 rounded-[6px] bg-app-muted px-2 py-1 text-[11px] font-medium text-stone-600">
                              {item.note}
                            </p>
                          )}
                        </div>

                        <div className="flex shrink-0 flex-col items-end justify-between gap-2">
                          <span className={"rounded-full px-2 py-1 text-[10px] font-extrabold uppercase ring-1 " + getStatusClasses(effectiveStatus)}>
                            {getOrderStatusLabel(t, effectiveStatus)}
                          </span>
                          <span className="text-xs font-extrabold text-primary">
                            {formatCurrency(item.price * item.quantity)}
                          </span>
                        </div>
                      </div>
                      );
                    })}
                  </div>

                  <div className="mt-4 flex flex-col gap-2 border-t border-dashed border-border pt-3 text-xs font-semibold text-stone-500">
                    <div className="flex justify-between gap-4">
                      <span>{t("common.subtotal")}</span>
                      <span className="text-stone-800">{formatCurrency(subtotal)}</span>
                    </div>
                    <div className="flex justify-between gap-4">
                      <span className="inline-flex items-center gap-1">
                        <ReceiptText className="h-3.5 w-3.5" />
                        {t("common.tax")}
                      </span>
                      <span className="text-stone-800">{formatCurrency(taxAmount)}</span>
                    </div>
                    <div className="flex justify-between gap-4 border-t border-border/70 pt-3 text-base font-extrabold text-stone-950">
                      <span>{t("common.total")}</span>
                      <span>{formatCurrency(orderTotal)}</span>
                    </div>
                  </div>
                </div>
              </details>
            );
          })
        )}
      </section>

      {canCheckout && (
        <div className="fixed inset-x-0 bottom-[86px] z-40 mx-auto w-full max-w-md px-4">
          <button
            type="button"
            onClick={() => {
              onClearCheckoutPayment();
              setCheckoutOpen(true);
            }}
            className="group relative grid min-h-[76px] w-full grid-cols-[auto_1fr_auto] items-center gap-3 overflow-hidden rounded-[22px] border-2 border-primary bg-white p-3 text-left shadow-[0_22px_48px_rgba(67,20,7,0.22)] ring-1 ring-white/80 transition hover:-translate-y-0.5 active:translate-y-0 active:scale-[0.985]"
          >
            <span className="flex h-12 w-12 items-center justify-center rounded-[16px] bg-primary text-white transition group-hover:scale-[1.03]">
              <CreditCard className="h-5 w-5" strokeWidth={2.35} />
            </span>
            <span className="min-w-0">
              <span className="block text-base font-black leading-tight text-stone-950">{t("orders.checkoutPay")}</span>
              <span className="mt-1 block truncate text-xs font-bold text-stone-500">{t("orders.checkoutReady")}</span>
            </span>
            <span className="flex shrink-0 items-center gap-2 rounded-full bg-primary/8 py-1 pl-3 pr-1 text-primary ring-1 ring-primary/12">
              <span className="text-right text-sm font-black leading-none">{formatCurrency(totalDue)}</span>
              <span className="flex h-9 w-9 items-center justify-center rounded-full bg-primary text-white shadow-[0_8px_18px_rgba(180,63,8,0.25)] transition group-hover:translate-x-0.5">
                <ArrowRight className="h-4 w-4" strokeWidth={2.5} />
              </span>
            </span>
          </button>
        </div>
      )}



      {billOpen && (
        <BillDialog
          restaurant={restaurant}
          refreshKey={orders.map((order) => order.id + ":" + order.updatedAt + ":" + order.total).join("|")}
          canCheckout={canCheckout}
          onClose={() => setBillOpen(false)}
          onCheckout={() => {
            setBillOpen(false);
            onClearCheckoutPayment();
            setCheckoutOpen(true);
          }}
        />
      )}

      {(checkoutOpen || paymentSucceeded) && (
        <CheckoutPaymentDialog
          totalDue={totalDue}
          ordersCount={orders.filter((order) => !order.isPaid).length}
          itemsCount={itemsCount}
          tableName={table.tableName}
          checkoutQr={checkoutQr}
          paymentPaidMessage={paymentPaidMessage}
          paymentSucceeded={paymentSucceeded}
          paymentPaidAmount={paymentPaidAmount}
          payingMethod={payingMethod}
          onClose={() => {
            setCheckoutOpen(false);
            onClearCheckoutPayment();
          }}
          onRequestCashPayment={async () => {
            const requested = await onRequestCashPayment();
            if (requested) setCheckoutOpen(false);
          }}
          onRequestOnlinePayment={onRequestOnlinePayment}
          restaurant={restaurant}
          onGoHome={onGoHome}
        />
      )}

      {editingOrder && (
        <EditOrderDialog
          order={editingOrder}
          menuItems={menuItems}
          saving={updatingOrderId === editingOrder.id}
          deletingOrderItemId={deletingOrderItemId}
          creatingOrderItemId={creatingOrderItemId}
          updatedBy={updatedBy}
          onClose={() => setEditingOrderId(null)}
          onDeleteItem={onDeleteOrderItem}
          onCreateItem={onCreateOrderItem}
          onSave={async (payload) => {
            const updated = await onUpdateOrder(editingOrder.id, payload);
            if (updated) setEditingOrderId(null);
          }}
        />
      )}
    </div>
  );
}

const formatOrderDateTime = (value: string | undefined, language: string) => {
  if (!value) return "";

  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "";

  return new Intl.DateTimeFormat(language.startsWith("vi") ? "vi-VN" : "en-US", {
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  }).format(date);
};

const getOrderItemStatus = (item: CustomerOrderItem, order: CustomerOrder) => (
  getEffectiveOrderItemStatus(item, order)
);

const canMutateOrderItem = (item: CustomerOrderItem, order: CustomerOrder) => (
  canEditCustomerOrder(order) && !["cooking", "ready", "served", "completed", "delivered"].includes(getOrderItemStatus(item, order))
);

const canEditOrder = canEditCustomerOrder;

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

function CheckoutPaymentDialog({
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


interface CreateOrderDraft extends CreateOrderItemRequest {
  note: string;
}

interface EditOrderDialogProps {
  order: CustomerOrder;
  menuItems: MenuItem[];
  saving: boolean;
  deletingOrderItemId: string | null;
  creatingOrderItemId: string | null;
  updatedBy: string;
  onClose: () => void;
  onSave: (payload: UpdateOrderPayload) => Promise<void>;
  onDeleteItem: (orderItemId: string) => Promise<boolean>;
  onCreateItem: (payload: CreateOrderItemRequest) => Promise<boolean>;
}

function EditOrderDialog({
  order,
  menuItems,
  saving,
  deletingOrderItemId,
  creatingOrderItemId,
  updatedBy,
  onClose,
  onSave,
  onDeleteItem,
  onCreateItem,
}: EditOrderDialogProps) {
  const { t } = useTranslation();
  const menuItemImageById = useMemo(() => (
    new Map(menuItems.map((item) => [item.id, item.image]))
  ), [menuItems]);
  const menuItemImageByName = useMemo(() => (
    new Map(menuItems.map((item) => [item.name.toLowerCase(), item.image]))
  ), [menuItems]);
  const [items, setItems] = useState(() => getVisibleOrderItems(order).map((item) => ({
    orderItemId: item.id,
    menuItemId: item.menuItemId,
    name: item.name,
    image: item.image || menuItemImageById.get(item.menuItemId) || menuItemImageByName.get(item.name.toLowerCase()),
    quantity: item.quantity,
    originalQuantity: item.quantity,
    note: item.note || "",
    status: getOrderItemStatus(item, order),
    canEdit: canMutateOrderItem(item, order),
  })));
  const [createDraft, setCreateDraft] = useState<CreateOrderDraft | null>(null);
  const shortOrderId = order.id.slice(-6).toUpperCase();
  const editableItems = items.filter((item) => item.canEdit);

  const decreaseItem = (orderItemId: string) => {
    setItems((current) => current.map((item) => (
      item.orderItemId === orderItemId && item.canEdit
        ? { ...item, quantity: Math.max(1, item.quantity - 1) }
        : item
    )));
  };

  const updateItemNote = (orderItemId: string, note: string) => {
    setItems((current) => current.map((item) => (
      item.orderItemId === orderItemId && item.canEdit
        ? { ...item, note }
        : item
    )));
  };

  const deleteItem = async (orderItemId: string) => {
    const deleted = await onDeleteItem(orderItemId);
    if (!deleted) return;

    if (editableItems.length <= 1) {
      onClose();
      return;
    }

    setItems((current) => current.filter((item) => item.orderItemId !== orderItemId));
  };

  const openCreateOrderConfirm = (item: (typeof items)[number]) => {
    if (!item.canEdit || !item.menuItemId) return;

    setCreateDraft({
      orderItemId: item.orderItemId,
      menuItemId: item.menuItemId,
      name: item.name,
      image: item.image,
      note: item.note,
      quantity: 1,
    });
  };

  const confirmCreateOrderItem = async () => {
    if (!createDraft) return;

    const created = await onCreateItem(createDraft);
    if (created) setCreateDraft(null);
  };

  const saveChanges = () => {
    onSave({
      orderItems: editableItems.map(({ orderItemId, quantity, note }) => {
        const trimmedNote = note.trim();

        return {
          orderItemId,
          quantity,
          note: trimmedNote,
          updatedBy,
        };
      }),
    });
  };

  return (
    <div className="fixed inset-0 z-80 flex items-end justify-center bg-stone-950/45 p-3 backdrop-blur-sm sm:items-center">
      <section role="dialog" aria-modal="true" aria-labelledby="edit-order-title" className="max-h-[88vh] w-full max-w-md overflow-y-auto rounded-[18px] bg-white p-5 shadow-2xl">
        <div className="flex items-start justify-between gap-4">
          <div>
            <p className="text-[10px] font-extrabold uppercase tracking-[0.16em] text-primary/70">{t("orders.pendingOrder")}</p>
            <h2 id="edit-order-title" className="mt-1 text-xl font-extrabold text-stone-950">
              {t("orders.editOrderTitle", { id: shortOrderId })}
            </h2>
          </div>
          <button type="button" onClick={onClose} disabled={saving} className="flex h-9 w-9 items-center justify-center rounded-full bg-app-soft text-stone-600" aria-label={t("orders.closeEditOrder")}>
            <X className="h-4 w-4" />
          </button>
        </div>

        <p className="mt-3 rounded-[8px] bg-amber-50 px-3 py-2 text-xs font-semibold leading-relaxed text-amber-800">
          {t("orders.editHint")}
        </p>

        <div className="mt-4 flex flex-col gap-3">
          {items.map((item) => {
            const isDeleting = deletingOrderItemId === item.orderItemId;
            const isCreating = creatingOrderItemId === item.orderItemId;
            const controlsDisabled = saving || isDeleting || isCreating || !item.canEdit;

            return (
              <article key={item.orderItemId} className="rounded-[12px] border border-border/70 p-4">
                <div className="flex items-start justify-between gap-3">
                  <div className="min-w-0">
                    <h3 className="truncate text-sm font-extrabold text-stone-900">{item.name}</h3>
                    <p className="mt-1 text-[11px] font-semibold text-stone-500">{t("orders.originally", { count: item.originalQuantity })}</p>
                  </div>
                  <div className="flex shrink-0 items-center gap-2">
                    <span className={"rounded-full px-2 py-1 text-[10px] font-extrabold uppercase ring-1 " + getStatusClasses(item.status)}>
                      {getOrderStatusLabel(t, item.status)}
                    </span>
                    {item.canEdit && (
                      <button
                        type="button"
                        onClick={() => deleteItem(item.orderItemId)}
                        disabled={saving || isDeleting}
                        title={t("orders.deleteItem")}
                        className="flex h-9 w-9 items-center justify-center rounded-full bg-red-50 text-red-600 disabled:opacity-50"
                        aria-label={t("orders.deleteItemLabel", { name: item.name })}
                      >
                        {isDeleting ? <Loader2 className="h-4 w-4 animate-spin" /> : <Trash2 className="h-4 w-4" />}
                      </button>
                    )}
                  </div>
                </div>

                <div className="mt-3 flex h-9 w-max items-center overflow-hidden rounded-full border border-primary/20 bg-app-soft">
                  <button type="button" onClick={() => decreaseItem(item.orderItemId)} disabled={controlsDisabled || item.quantity <= 1} className="flex h-full w-9 items-center justify-center text-primary disabled:opacity-30" aria-label={t("orders.decreaseItem", { name: item.name })}>
                    <Minus className="h-3.5 w-3.5" />
                  </button>
                  <span className="min-w-9 text-center text-xs font-extrabold text-stone-800">{item.quantity}</span>
                  <button type="button" onClick={() => openCreateOrderConfirm(item)} disabled={controlsDisabled || !item.menuItemId} className="flex h-full w-9 items-center justify-center text-primary disabled:opacity-30" aria-label={t("orders.createNewOrderForItem", { name: item.name })}>
                    {isCreating ? <Loader2 className="h-3.5 w-3.5 animate-spin" /> : <Plus className="h-3.5 w-3.5" />}
                  </button>
                </div>

                <label className="mt-3 block text-[11px] font-extrabold text-stone-700" htmlFor={"order-item-note-" + item.orderItemId}>{t("orders.itemNote")}</label>
                <textarea
                  id={"order-item-note-" + item.orderItemId}
                  value={item.note}
                  onChange={(event) => updateItemNote(item.orderItemId, event.target.value)}
                  rows={2}
                  maxLength={300}
                  disabled={controlsDisabled}
                  placeholder={t("orders.itemNotePlaceholder")}
                  className="mt-2 w-full resize-none rounded-[8px] border border-border bg-app-soft px-3 py-2 text-xs text-stone-700 outline-none focus:border-primary/40 disabled:opacity-60"
                />
              </article>
            );
          })}
        </div>

        <div className="mt-5 grid grid-cols-2 gap-3">
          <button type="button" onClick={onClose} disabled={saving} className="h-11 rounded-full bg-app-soft text-sm font-bold text-stone-600 disabled:opacity-60">{t("common.cancel")}</button>
          <button type="button" disabled={saving || editableItems.length === 0} onClick={saveChanges} className="flex h-11 items-center justify-center gap-2 rounded-full bg-primary text-sm font-bold text-white disabled:opacity-60">
            {saving ? <Loader2 className="h-4 w-4 animate-spin" /> : <Save className="h-4 w-4" />}
            {saving ? t("orders.saving") : t("orders.saveChanges")}
          </button>
        </div>

        {createDraft && (
          <div className="fixed inset-0 z-90 flex items-end justify-center bg-stone-950/45 p-3 backdrop-blur-sm sm:items-center">
            <section role="alertdialog" aria-modal="true" aria-labelledby="create-order-title" className="w-full max-w-sm rounded-[18px] bg-white p-5 shadow-2xl">
              <h3 id="create-order-title" className="text-base font-extrabold text-stone-950">{t("orders.createNewOrderTitle")}</h3>
              <p className="mt-2 text-xs font-semibold leading-relaxed text-stone-600">
                {t("orders.createNewOrderDescription", { count: createDraft.quantity, name: createDraft.name })}
              </p>

              <div className="mt-4 rounded-[12px] border border-border/70 p-3">
                <div className="flex items-center justify-between gap-3">
                  <div className="flex min-w-0 items-center gap-3">
                    <div className="h-14 w-14 shrink-0 overflow-hidden rounded-[8px] bg-stone-100">
                      <img
                        src={createDraft.image || DISH_IMAGE_FALLBACK}
                        alt={createDraft.name}
                        onError={(event) => { event.currentTarget.onerror = null; event.currentTarget.src = DISH_IMAGE_FALLBACK; }}
                        className="h-full w-full object-cover"
                      />
                    </div>
                    <div className="min-w-0">
                      <p className="truncate text-sm font-extrabold text-stone-900">{createDraft.name}</p>
                      <p className="mt-1 text-[11px] font-semibold text-stone-500">{t("orders.newOrderQuantity", { count: createDraft.quantity })}</p>
                    </div>
                  </div>
                  <div className="flex h-9 shrink-0 items-center overflow-hidden rounded-full border border-primary/20 bg-app-soft">
                    <button
                      type="button"
                      onClick={() => setCreateDraft((current) => (
                        current ? { ...current, quantity: Math.max(1, current.quantity - 1) } : current
                      ))}
                      disabled={creatingOrderItemId === createDraft.orderItemId || createDraft.quantity <= 1}
                      className="flex h-full w-9 items-center justify-center text-primary disabled:opacity-30"
                      aria-label={t("orders.decreaseItem", { name: createDraft.name })}
                    >
                      <Minus className="h-3.5 w-3.5" />
                    </button>
                    <span className="min-w-9 text-center text-xs font-extrabold text-stone-800">{createDraft.quantity}</span>
                    <button
                      type="button"
                      onClick={() => setCreateDraft((current) => (
                        current ? { ...current, quantity: current.quantity + 1 } : current
                      ))}
                      disabled={creatingOrderItemId === createDraft.orderItemId}
                      className="flex h-full w-9 items-center justify-center text-primary disabled:opacity-30"
                      aria-label={t("orders.increaseItem", { name: createDraft.name })}
                    >
                      <Plus className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
              </div>

              <label className="mt-4 block text-[11px] font-extrabold text-stone-700" htmlFor="new-order-item-note">{t("orders.newOrderNote")}</label>
              <textarea
                id="new-order-item-note"
                value={createDraft.note}
                onChange={(event) => setCreateDraft((current) => (
                  current ? { ...current, note: event.target.value } : current
                ))}
                rows={3}
                maxLength={300}
                disabled={creatingOrderItemId === createDraft.orderItemId}
                placeholder={t("orders.itemNotePlaceholder")}
                className="mt-2 w-full resize-none rounded-[8px] border border-border bg-app-soft px-3 py-2 text-xs text-stone-700 outline-none focus:border-primary/40 disabled:opacity-60"
              />

              <div className="mt-5 grid grid-cols-2 gap-3">
                <button type="button" onClick={() => setCreateDraft(null)} disabled={creatingOrderItemId === createDraft.orderItemId} className="h-11 rounded-full bg-app-soft text-sm font-bold text-stone-600 disabled:opacity-60">{t("common.cancel")}</button>
                <button type="button" onClick={confirmCreateOrderItem} disabled={creatingOrderItemId === createDraft.orderItemId} className="flex h-11 items-center justify-center gap-2 rounded-full bg-primary text-sm font-bold text-white disabled:opacity-60">
                  {creatingOrderItemId === createDraft.orderItemId && <Loader2 className="h-4 w-4 animate-spin" />}
                  {t("orders.confirmCreateNewOrder")}
                </button>
              </div>
            </section>
          </div>
        )}
      </section>
    </div>
  );
}
