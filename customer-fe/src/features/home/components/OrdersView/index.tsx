// WF4 - Trang "Don hang" cua khach: theo doi trang thai tung mon (realtime), sua don, mo thanh toan.
// Du lieu va cac ham goi API duoc truyen tu features/orders/index.tsx.
import { AlertTriangle, ArrowRight, Check, ChevronDown, ClipboardList, CreditCard, Loader2, Pencil, ReceiptText, RefreshCw, UserRound } from "lucide-react";
import { useState } from "react";
import toast from "react-hot-toast";
import { useTranslation } from "react-i18next";

import Header from "@/components/Header";
import { getOrderStatusLabel } from "@/i18n/menuLabels";
import type { Table } from "@/types/table.type";
import { callStaff, getCallStaffRetryAfter } from "../../services/customer-auth.service";
import { startCallStaffCooldown } from "../../hooks/useCallStaffCooldown";
import { markOrderItemReceived, type UpdateOrderPayload } from "../../services/order.service";
import type { VietQrPaymentQr } from "../../services/payment.service";
import type { CustomerRestaurantBranch } from "../../services/restaurant.service";
import type { ActiveOrderGuest, CustomerOrder } from "../../types/menu.type";
import { canCheckoutOrders, canEditCustomerOrder, formatCurrency, getOrdersMoneySummary, getStatusClasses } from "../../utils/order.utils";
import BillDialog from "../BillDialog";
import CheckoutDialog, { type PaymentMethod } from "./CheckoutDialog";
import EditOrderDialog from "./EditOrderDialog";

interface OrdersViewProps {
  table: Table;
  orders: CustomerOrder[];
  activeOrderGuests: ActiveOrderGuest[];
  ordersLoading: boolean;
  onRefresh: () => void;
  // Sua don (WF4)
  updatingOrderId: string | null;
  deletingOrderItemId: string | null;
  updatedBy: string;
  onUpdateOrder: (orderId: string, payload: UpdateOrderPayload) => Promise<boolean>;
  onDeleteOrderItem: (orderId: string, orderItemId: string, updatedBy: string) => Promise<boolean>;
  // Thanh toan (WF5)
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

export default function OrdersView(props: OrdersViewProps) {
  const { table, orders, activeOrderGuests, ordersLoading, onRefresh, restaurant } = props;
  const { t, i18n } = useTranslation();
  const [editingOrderId, setEditingOrderId] = useState<string | null>(null);
  const [expandedOrderId, setExpandedOrderId] = useState<string | null>(null);
  const [checkoutOpen, setCheckoutOpen] = useState(false);
  const [billOpen, setBillOpen] = useState(false);
  const [busyItemId, setBusyItemId] = useState<string | null>(null);

  // BR4-21: khach bam "Da nhan" mon da mang ra; trang thai mon khong doi, chi ghi gio nhan.
  const confirmReceived = async (itemId: string) => {
    setBusyItemId(itemId);
    try {
      await markOrderItemReceived(itemId);
      toast.success(t("orders.receivedSuccess"));
      onRefresh();
    } catch {
      toast.error(t("orders.receivedError"));
    } finally {
      setBusyItemId(null);
    }
  };

  // BR4-22: bao mon sai = goi nhan vien (GENERAL_ASSISTANCE) kem ten mon; chung gioi han 60 giay.
  const reportWrongItem = async (itemId: string, itemName: string) => {
    setBusyItemId(itemId);
    try {
      const result = await callStaff("GENERAL_ASSISTANCE", t("orders.wrongItemNote", { name: itemName }));
      startCallStaffCooldown(result.cooldownSeconds);
      toast.success(t("orders.wrongItemSent"));
    } catch (error) {
      const retryAfter = getCallStaffRetryAfter(error);
      if (retryAfter !== null) {
        startCallStaffCooldown(retryAfter);
        toast.error(t("staff.tooManyRequests", { seconds: retryAfter }));
      } else {
        toast.error(t("staff.callError"));
      }
    } finally {
      setBusyItemId(null);
    }
  };

  const itemsCount = orders.reduce((sum, order) => sum + order.orderItems.length, 0);
  const totalDue = getOrdersMoneySummary(orders).total;
  const canCheckout = canCheckoutOrders(orders);
  const editingOrder = orders.find((order) => order.id === editingOrderId && canEditCustomerOrder(order));
  const locale = (i18n.resolvedLanguage || i18n.language).startsWith("vi") ? "vi-VN" : "en-US";
  const formatTime = (value?: string) => (value
    ? new Intl.DateTimeFormat(locale, { day: "2-digit", month: "2-digit", year: "numeric", hour: "2-digit", minute: "2-digit" }).format(new Date(value))
    : "");

  const openCheckout = () => {
    props.onClearCheckoutPayment();
    setCheckoutOpen(true);
  };

  return (
    <div className="flex flex-1 flex-col">
      <Header table={table} />

      {/* Tong quan: so don, so mon, tong tien + nut Xem hoa don / Tai lai */}
      <section className="mt-16 px-4 pb-4 pt-5">
        <div className="rounded-[8px] border border-primary/15 bg-white shadow-[0_14px_36px_rgba(28,25,23,0.07)]">
          <div className="flex items-start justify-between gap-4 border-b border-border/70 p-4">
            <div className="min-w-0">
              <p className="text-[11px] font-bold uppercase tracking-[0.16em] text-primary/70">{t("orders.kitchenTracker")}</p>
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
            <Stat label={t("orders.orders")} value={orders.length} />
            <Stat label={t("orders.items")} value={itemsCount} />
            <Stat label={t("orders.due")} value={formatCurrency(totalDue)} highlight />
          </div>
        </div>

        {/* Ai cung ban dang chon mon (dong bo gio chung) */}
        {activeOrderGuests.length > 0 && (
          <div className="mt-3 flex gap-2 overflow-x-auto pb-1 scrollbar-none" aria-live="polite">
            {activeOrderGuests.map((guest) => (
              <div key={guest.name} className="flex w-full items-center gap-2.5 rounded-[8px] border border-primary/20 bg-white px-4 py-4 shadow-[0_8px_20px_rgba(180,83,9,0.08)]">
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

      {/* Danh sach don, moi don mo ra thay tung mon va trang thai */}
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
            <p className="mt-2 max-w-[240px] text-xs leading-relaxed text-stone-500">{t("orders.emptyDescription")}</p>
          </div>
        ) : (
          orders.map((order) => {
            const isExpanded = expandedOrderId === order.id;
            return (
              <details key={order.id} open={isExpanded} className="group overflow-hidden rounded-[8px] border border-border/70 bg-white shadow-[0_12px_30px_rgba(28,25,23,0.07)]">
                <summary
                  className="grid cursor-pointer list-none grid-cols-[1fr_auto] gap-3 bg-linear-to-r from-white to-app-soft p-4 marker:hidden"
                  onClick={(event) => {
                    event.preventDefault();
                    setExpandedOrderId(isExpanded ? null : order.id);
                  }}
                >
                  <div className="flex min-w-0 items-center gap-2.5">
                    <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-[8px] bg-primary/10 text-primary">
                      <ReceiptText className="h-4 w-4" />
                    </span>
                    <div className="min-w-0">
                      <h3 className="truncate text-[15px] font-black leading-tight text-stone-950">
                        {order.createdBy || t("orders.orderNumber", { id: order.id.slice(-6).toUpperCase() })}
                      </h3>
                      <p className="mt-1 text-[11px] font-semibold text-stone-500">
                        {t("orders.updatedAt", { time: formatTime(order.updatedAt || order.createdAt) })}
                      </p>
                    </div>
                  </div>
                  <div className="flex shrink-0 items-start gap-2">
                    <div className="flex flex-col items-end gap-1.5">
                      <span className={"rounded-full px-2.5 py-1 text-[10px] font-extrabold uppercase ring-1 " + (order.isPaid ? "bg-emerald-50 text-emerald-700 ring-emerald-100" : "bg-amber-50 text-amber-700 ring-amber-100")}>
                        {order.isPaid ? t("orders.paid") : t("orders.unpaid")}
                      </span>
                      <span className="text-sm font-black text-primary">{formatCurrency(order.total)}</span>
                    </div>
                    <ChevronDown className="mt-1 h-4 w-4 shrink-0 text-stone-400 transition group-open:rotate-180" />
                  </div>
                </summary>

                <div className="border-t border-border/70 px-4 pb-4">
                  {/* Nut "Sua don": chi hien khi con mon chua nau */}
                  {canEditCustomerOrder(order) && (
                    <div className="flex justify-end pt-3">
                      <button type="button" onClick={() => setEditingOrderId(order.id)} className="inline-flex items-center gap-2 rounded-full bg-primary/10 px-3 py-2 text-xs font-bold text-primary">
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
                    {order.orderItems.map((item) => (
                      <div key={item.id} className="grid grid-cols-[1fr_auto] gap-3 rounded-[8px] border border-border/60 p-3">
                        <div className="min-w-0">
                          <div className="flex items-start gap-2">
                            <span className="flex h-6 min-w-6 items-center justify-center rounded-full bg-primary/10 text-[11px] font-extrabold text-primary">x{item.quantity}</span>
                            <div className="min-w-0">
                              <p className="line-clamp-2 text-xs font-extrabold leading-snug text-stone-900">{item.name}</p>
                              <p className="mt-1 text-[11px] font-semibold text-stone-500">
                                {formatCurrency(item.price)} {t("orders.each")}
                                {item.taxRate ? " - " + t("orders.itemTax", { rate: item.taxRate }) : ""}
                              </p>
                            </div>
                          </div>
                          {item.note && <p className="mt-2 rounded-[6px] bg-app-muted px-2 py-1 text-[11px] font-medium text-stone-600">{item.note}</p>}
                        </div>
                        <div className="flex shrink-0 flex-col items-end justify-between gap-2">
                          {/* Nhan trang thai mon: tu doi khi bep / nhan vien cap nhat (socket) */}
                          <span className={"rounded-full px-2 py-1 text-[10px] font-extrabold uppercase ring-1 " + getStatusClasses(item.status)}>
                            {getOrderStatusLabel(t, item.status)}
                          </span>
                          <span className="text-xs font-extrabold text-primary">{formatCurrency(item.price * item.quantity)}</span>
                        </div>
                        {/* Mon da mang ra: khach xac nhan da nhan hoac bao mon sai (BR4-21, BR4-22) */}
                        {item.status === "served" && (
                          <div className="col-span-2 flex flex-wrap items-center justify-end gap-2 border-t border-dashed border-border/70 pt-2">
                            {item.receivedAt ? (
                              <span className="inline-flex items-center gap-1 text-[11px] font-bold text-emerald-700">
                                <Check className="h-3.5 w-3.5" />
                                {t("orders.receivedAt", { time: formatTime(item.receivedAt) })}
                              </span>
                            ) : (
                              <>
                                <button type="button" disabled={busyItemId === item.id}
                                  onClick={() => reportWrongItem(item.id, item.name)}
                                  className="inline-flex items-center gap-1 rounded-full bg-red-50 px-3 py-1.5 text-[11px] font-bold text-red-700 ring-1 ring-red-100 disabled:opacity-50">
                                  <AlertTriangle className="h-3.5 w-3.5" />
                                  {t("orders.reportWrongItem")}
                                </button>
                                <button type="button" disabled={busyItemId === item.id}
                                  onClick={() => confirmReceived(item.id)}
                                  className="inline-flex items-center gap-1 rounded-full bg-emerald-600 px-3 py-1.5 text-[11px] font-bold text-white disabled:opacity-50">
                                  <Check className="h-3.5 w-3.5" />
                                  {t("orders.markReceived")}
                                </button>
                              </>
                            )}
                          </div>
                        )}
                      </div>
                    ))}
                  </div>

                  <div className="mt-4 flex flex-col gap-2 border-t border-dashed border-border pt-3 text-xs font-semibold text-stone-500">
                    <MoneyRow label={t("common.subtotal")} value={order.subtotal} />
                    <MoneyRow label={t("common.tax")} value={order.taxAmount} />
                    <div className="flex justify-between gap-4 border-t border-border/70 pt-3 text-base font-extrabold text-stone-950">
                      <span>{t("common.total")}</span>
                      <span>{formatCurrency(order.total)}</span>
                    </div>
                  </div>
                </div>
              </details>
            );
          })
        )}
      </section>

      {/* Nut "Thanh toan": chi hien khi moi mon da nau xong / da mang ra */}
      {canCheckout && (
        <div className="fixed inset-x-0 bottom-[86px] z-40 mx-auto w-full max-w-md px-4">
          <button
            type="button"
            onClick={openCheckout}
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
            openCheckout();
          }}
        />
      )}

      {(checkoutOpen || props.paymentSucceeded) && (
        <CheckoutDialog
          totalDue={totalDue}
          ordersCount={orders.filter((order) => !order.isPaid).length}
          itemsCount={itemsCount}
          tableName={table.tableName}
          checkoutQr={props.checkoutQr}
          paymentPaidMessage={props.paymentPaidMessage}
          paymentSucceeded={props.paymentSucceeded}
          paymentPaidAmount={props.paymentPaidAmount}
          payingMethod={props.payingMethod}
          onClose={() => {
            setCheckoutOpen(false);
            props.onClearCheckoutPayment();
          }}
          onRequestCashPayment={async () => {
            if (await props.onRequestCashPayment()) setCheckoutOpen(false);
          }}
          onRequestOnlinePayment={props.onRequestOnlinePayment}
          restaurant={restaurant}
          onGoHome={props.onGoHome}
        />
      )}

      {editingOrder && (
        <EditOrderDialog
          order={editingOrder}
          saving={props.updatingOrderId === editingOrder.id}
          deletingOrderItemId={props.deletingOrderItemId}
          updatedBy={props.updatedBy}
          onClose={() => setEditingOrderId(null)}
          onDeleteItem={props.onDeleteOrderItem}
          onSave={async (payload) => {
            if (await props.onUpdateOrder(editingOrder.id, payload)) setEditingOrderId(null);
          }}
        />
      )}
    </div>
  );
}

function Stat({ label, value, highlight }: { label: string; value: string | number; highlight?: boolean }) {
  return (
    <div className="px-2 py-3.5">
      <p className="text-[10px] font-extrabold uppercase text-stone-400">{label}</p>
      <p className={"mt-1 font-black " + (highlight ? "text-sm text-primary" : "text-lg text-stone-950")}>{value}</p>
    </div>
  );
}

function MoneyRow({ label, value }: { label: string; value: number }) {
  return (
    <div className="flex justify-between gap-4">
      <span>{label}</span>
      <span className="text-stone-800">{formatCurrency(value)}</span>
    </div>
  );
}
