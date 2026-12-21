// Trang Don hang: theo doi trang thai tung mon (realtime), sua don (WF4), xem hoa don va thanh toan (WF3).
import { CreditCard, Loader2, ReceiptText, RefreshCw } from "lucide-react";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { useLocation, useNavigate } from "react-router-dom";

import Header from "@/shared/Header";
import { TABS, URL } from "@/shared/constants";
import BillDialog from "@/features/payment/BillDialog";
import { useGuestApp } from "@/shared/useGuestApp";
import { useOrderPayment } from "@/features/payment/useOrderPayment";
import GuestLayout from "@/shared/GuestLayout";
import { canCheckoutOrders, canEditCustomerOrder, formatCurrency, getOrdersTotal } from "@/shared/utils";
import CheckoutDialog from "@/features/payment/CheckoutDialog";
import EditOrderDialog from "./EditOrderDialog";
import OrderCard from "./OrderCard";

// Trang Don hang cua khach: danh sach don, xem hoa don, thanh toan
export default function OrdersPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const location = useLocation();
  const { orders: { orders, ordersLoading, loadOrders }, guest, restaurant } = useGuestApp();
  const payment = useOrderPayment();
  const [editingOrderId, setEditingOrderId] = useState<string | null>(null);
  const [checkoutOpen, setCheckoutOpen] = useState(false);
  const [billOpen, setBillOpen] = useState(false);

  const canCheckout = canCheckoutOrders(orders);
  const editingOrder = orders.find((order) => order.id === editingOrderId && canEditCustomerOrder(order));

  // Nut Thanh toan: mo hop thoai chon cach tra tien
  const openCheckout = () => {
    payment.clearCheckout();
    setBillOpen(false);
    setCheckoutOpen(true);
  };
  // Tra tien xong: quay ve trang thuc don
  const goHomeAfterPayment = async () => {
    await loadOrders();
    guest.clearGuestAuth();
    navigate({ pathname: URL.Home, search: location.search });
  };

  return (
    <GuestLayout activeTab={TABS.ORDER} liftStaffButton={canCheckout}>
      <Header />
      <main className="mt-[73px] flex flex-col gap-3 p-4">
        <div className="flex items-center gap-2">
          <h2 className="flex-1 text-xl font-extrabold text-stone-950">{t("orders.currentOrders")}</h2>
          <button
            type="button"
            onClick={() => setBillOpen(true)}
            disabled={orders.length === 0}
            className="flex h-10 items-center gap-1.5 rounded-full bg-primary/10 px-3.5 text-xs font-extrabold text-primary disabled:opacity-50"
          >
            <ReceiptText className="h-4 w-4" />
            {t("bill.view")}
          </button>
          <button type="button" onClick={loadOrders} disabled={ordersLoading} aria-label={t("orders.refresh")} className="flex h-10 w-10 items-center justify-center rounded-full bg-white text-stone-700">
            <RefreshCw className={"h-4 w-4 " + (ordersLoading ? "animate-spin" : "")} />
          </button>
        </div>

        {orders.length === 0 && (ordersLoading
          ? <Loader2 className="mx-auto my-20 h-7 w-7 animate-spin text-primary" />
          : <p className="py-20 text-center text-sm text-stone-500">{t("orders.emptyTitle")}</p>)}
        {orders.map((order) => <OrderCard key={order.id} order={order} onEdit={() => setEditingOrderId(order.id)} />)}
      </main>

      {/* Chi hien khi moi mon da nau xong / da mang ra */}
      {canCheckout && (
        <button
          type="button"
          onClick={openCheckout}
          className="fixed inset-x-4 bottom-[82px] z-40 mx-auto flex h-[60px] max-w-sm items-center justify-center gap-2 rounded-2xl bg-primary font-extrabold text-white shadow-lg"
        >
          <CreditCard className="h-5 w-5" />
          {t("orders.checkoutPay")} · {formatCurrency(getOrdersTotal(orders))}
        </button>
      )}

      {billOpen && (
        <BillDialog
          restaurant={restaurant.data}
          refreshKey={orders.map((order) => order.id + ":" + order.updatedAt + ":" + order.total).join("|")}
          canCheckout={canCheckout}
          onClose={() => setBillOpen(false)}
          onCheckout={openCheckout}
        />
      )}
      {(checkoutOpen || payment.succeeded) && (
        <CheckoutDialog
          payment={payment}
          totalDue={getOrdersTotal(orders)}
          onClose={() => {
            setCheckoutOpen(false);
            payment.clearCheckout();
          }}
          onCashRequested={() => setCheckoutOpen(false)}
          onGoHome={goHomeAfterPayment}
        />
      )}
      {editingOrder && <EditOrderDialog order={editingOrder} onClose={() => setEditingOrderId(null)} />}
    </GuestLayout>
  );
}
