// WF4 - Trang "Don hang" cua khach: theo doi trang thai tung mon (realtime), sua don, mo thanh toan.
// Du lieu va cac ham goi API duoc truyen tu features/orders/index.tsx. Tung don: OrderCard, tung mon: OrderItemRow.
import { ArrowRight, ClipboardList, CreditCard, Loader2, ReceiptText, RefreshCw, UserRound } from "lucide-react";
import { useState } from "react";
import { useTranslation } from "react-i18next";

import Header from "@/components/Header";
import type { Table } from "@/types/table.type";
import type { OrderEdit } from "../../hooks/useOrderEdit";
import type { OrderPayment } from "../../hooks/useOrderPayment";
import type { CustomerRestaurantBranch } from "../../services/restaurant.service";
import type { ActiveOrderGuest, CustomerOrder } from "../../types/menu.type";
import { canCheckoutOrders, canEditCustomerOrder, formatCurrency, getOrdersMoneySummary } from "../../utils/order.utils";
import BillDialog from "../BillDialog";
import CheckoutDialog from "./CheckoutDialog";
import EditOrderDialog from "./EditOrderDialog";
import OrderCard from "./OrderCard";

interface OrdersViewProps {
  table: Table;
  orders: CustomerOrder[];
  activeOrderGuests: ActiveOrderGuest[];
  ordersLoading: boolean;
  onRefresh: () => void;
  updatedBy: string;
  edit: OrderEdit; // sua don (WF4)
  payment: OrderPayment; // thanh toan (WF3)
  restaurant: CustomerRestaurantBranch;
  onGoHome: () => Promise<void>;
}

export default function OrdersView(props: OrdersViewProps) {
  const { table, orders, activeOrderGuests, ordersLoading, onRefresh, updatedBy, edit, payment, restaurant, onGoHome } = props;
  const { t } = useTranslation();
  const [editingOrderId, setEditingOrderId] = useState<string | null>(null);
  const [expandedOrderId, setExpandedOrderId] = useState<string | null>(null);
  const [checkoutOpen, setCheckoutOpen] = useState(false);
  const [billOpen, setBillOpen] = useState(false);

  const itemsCount = orders.reduce((sum, order) => sum + order.orderItems.length, 0);
  const totalDue = getOrdersMoneySummary(orders).total;
  const canCheckout = canCheckoutOrders(orders);
  const editingOrder = orders.find((order) => order.id === editingOrderId && canEditCustomerOrder(order));
  const openCheckout = () => {
    payment.clearCheckout();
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
          orders.map((order) => (
            <OrderCard
              key={order.id}
              order={order}
              expanded={expandedOrderId === order.id}
              onToggle={() => setExpandedOrderId(expandedOrderId === order.id ? null : order.id)}
              onEdit={() => setEditingOrderId(order.id)}
              onRefresh={onRefresh}
            />
          ))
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

      {(checkoutOpen || payment.succeeded) && (
        <CheckoutDialog
          totalDue={totalDue}
          ordersCount={orders.filter((order) => !order.isPaid).length}
          itemsCount={itemsCount}
          tableName={table.tableName}
          checkoutQr={payment.checkoutQr}
          paymentPaidMessage={payment.paidMessage}
          paymentSucceeded={payment.succeeded}
          paymentPaidAmount={payment.paidAmount}
          payingMethod={payment.payingMethod}
          onClose={() => {
            setCheckoutOpen(false);
            payment.clearCheckout();
          }}
          onRequestCashPayment={async () => {
            if (await payment.requestCashPayment()) setCheckoutOpen(false);
          }}
          onRequestOnlinePayment={payment.requestOnlinePayment}
          restaurant={restaurant}
          onGoHome={onGoHome}
        />
      )}

      {editingOrder && (
        <EditOrderDialog
          order={editingOrder}
          saving={edit.updatingOrderId === editingOrder.id}
          deletingOrderItemId={edit.deletingOrderItemId}
          updatedBy={updatedBy}
          onClose={() => setEditingOrderId(null)}
          onDeleteItem={edit.deleteOrderItem}
          onSave={async (payload) => {
            if (await edit.updateOrder(editingOrder.id, payload)) setEditingOrderId(null);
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
