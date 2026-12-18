import OrdersView from "@/features/home/components/OrdersView";
import { useHomeFeature } from "@/features/home/context/home-feature.context";
import HomeShell from "@/features/home/layouts/HomeShell";
import { TABS } from "@/constants/tab";
import URL from "@/constants/url";
import { useCustomerSession } from "@/features/home/hooks/useCustomerSession";
import { useSyncHomeSession } from "@/features/home/hooks/useSyncHomeSession";
import { deleteCustomerOrderItem, updateCustomerOrder, type UpdateOrderPayload } from "@/features/home/services/order.service";
import { createCustomerOnlinePayment, createVietQrPaymentQr, pollCustomerPayment, type VietQrPaymentQr } from "@/features/home/services/payment.service";
import { CUSTOMER_SOCKET_EVENTS, getSocketPaymentResult, isPayloadForTable, type CustomerPaymentSocketPayload } from "@/features/home/services/customer-socket.service";
import { canCheckoutOrders, getOrdersMoneySummary } from "@/features/home/utils/order.utils";
import { useSocketListener } from "@/hooks/useSocket";
import { callStaff, getCallStaffRetryAfter } from "@/features/home/services/customer-auth.service";
import { startCallStaffCooldown } from "@/features/home/hooks/useCallStaffCooldown";
import toast from "react-hot-toast";
import { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { useLocation, useNavigate } from "react-router-dom";

export default function OrdersPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const location = useLocation();
  const routeSession = useCustomerSession();
  useSyncHomeSession(routeSession);
  const { session, orders, cart, guest, restaurant, menu } = useHomeFeature();
  const [updatingOrderId, setUpdatingOrderId] = useState<string | null>(null);
  const [deletingOrderItemId, setDeletingOrderItemId] = useState<string | null>(null);
  const [payingMethod, setPayingMethod] = useState<"online" | "cash" | null>(null);
  const [onlinePaymentQr, setOnlinePaymentQr] = useState<VietQrPaymentQr | null>(null);
  const [paymentPaidMessage, setPaymentPaidMessage] = useState("");
  const [paymentSucceeded, setPaymentSucceeded] = useState(false);
  const [paymentPaidAmount, setPaymentPaidAmount] = useState(0);
  const actorName = guest.session?.name || "Guest";

  const paymentId = onlinePaymentQr?.paymentInfo.paymentId;
  useEffect(() => {
    if (!paymentId || paymentSucceeded) return;
    const controller = new AbortController();
    void pollCustomerPayment(paymentId, controller.signal, result => {
      if (result.paymentSuccess) {
        setPaymentPaidAmount(result.amount);
        setPaymentPaidMessage(t("orders.paymentSuccess"));
        setPaymentSucceeded(true);
        setOnlinePaymentQr(null);
      } else if (result.lastFailure) {
        setPaymentPaidMessage(t("orders.paymentFailed"));
      }
    });
    return () => controller.abort();
  }, [paymentId, paymentSucceeded, t]);

  useSocketListener<CustomerPaymentSocketPayload>(CUSTOMER_SOCKET_EVENTS.orderPaid, (payload) => {
    if (!isPayloadForTable(payload, session.tableId)) return;

    const result = getSocketPaymentResult(payload);
    const message = result.message || (result.isSuccess ? t("orders.paymentSuccess") : t("orders.paymentFailed"));
    setPaymentPaidMessage(message);
    setPaymentSucceeded(result.isSuccess);
    if (result.isSuccess) {
      setPaymentPaidAmount(result.amount || getOrdersMoneySummary(orders.orders).total);
    }

    if (result.isSuccess) {
      setOnlinePaymentQr(null);
      toast.success(message);
    } else {
      toast.error(message);
    }
  });


  // ---- Sua don (WF4): nut "Luu" va nut thung rac trong EditOrderDialog ----

  /** Chay 1 thao tac sua don: chan bam 2 lan, tai lai don, bao toast. */
  const runOrderEdit = async (
    setBusy: (id: string | null) => void,
    busyId: string,
    action: () => Promise<void>,
    successKey: string,
    errorKey: string,
  ) => {
    setBusy(busyId);
    try {
      await action();
      menu.refresh();
      await orders.loadOrders();
      toast.success(t(successKey));
      return true;
    } catch (error) {
      console.warn(errorKey, error);
      toast.error(t(errorKey));
      return false;
    } finally {
      setBusy(null);
    }
  };

  const handleUpdateOrder = (orderId: string, payload: UpdateOrderPayload) => (
    updatingOrderId ? Promise.resolve(false) : runOrderEdit(setUpdatingOrderId, orderId,
      () => updateCustomerOrder(orderId, payload), "orders.updateSuccess", "orders.updateError")
  );

  const handleDeleteOrderItem = (orderId: string, orderItemId: string, updatedBy: string) => (
    deletingOrderItemId ? Promise.resolve(false) : runOrderEdit(setDeletingOrderItemId, orderItemId,
      () => deleteCustomerOrderItem(orderId, orderItemId, updatedBy), "orders.deleteItemSuccess", "orders.deleteItemError")
  );

  // ---- Thanh toan (WF5) ----

  const handleRequestCashPayment = async () => {
    if (payingMethod) return false;

    setPayingMethod("cash");
    try {
      // Goi API (backend day "staff:call" realtime cho nhan vien), khong tu phat socket tu client.
      const result = await callStaff("CASH_PAYMENT", actorName);
      startCallStaffCooldown(result.cooldownSeconds);
      toast.success(t("orders.cashPaymentRequested"));
      return true;
    } catch (error) {
      const retryAfter = getCallStaffRetryAfter(error);
      if (retryAfter !== null) {
        startCallStaffCooldown(retryAfter);
        toast.error(t("staff.tooManyRequests", { seconds: retryAfter }));
      } else {
        console.warn("Failed to request cash payment", error);
        toast.error(t("staff.callError"));
      }
      return false;
    } finally {
      setPayingMethod(null);
    }
  };

  const handleRequestOnlinePayment = async () => {
    if (payingMethod) return false;

    setPayingMethod("online");
    setPaymentPaidMessage("");
    setPaymentSucceeded(false);
    setPaymentPaidAmount(0);
    try {
      const paymentInfo = await createCustomerOnlinePayment({
        restaurantId: session.restaurantId,
        branchId: session.branchId,
        tableId: session.tableId,
      });
      if (paymentInfo.paymentSuccess) {
        setPaymentPaidMessage(t("orders.paymentSuccess"));
        setPaymentSucceeded(true);
        setPaymentPaidAmount(paymentInfo.amount);
        return true;
      }
      const totalDue = getOrdersMoneySummary(orders.orders).total;
      const qr = await createVietQrPaymentQr({
        ...paymentInfo,
        accountNo: paymentInfo.accountNo || restaurant.data.bankAccount.accountNumber,
        accountName: paymentInfo.accountName || restaurant.data.bankAccount.accountName,
        bankCode: paymentInfo.bankCode || restaurant.data.bankAccount.bankName,
        amount: paymentInfo.amount || totalDue,
      });

      setOnlinePaymentQr(qr);
      return true;
    } catch (error) {
      console.warn("Failed to create online payment", error);
      toast.error(t("orders.onlinePaymentError"));
      return false;
    } finally {
      setPayingMethod(null);
    }
  };

  const handleClearCheckoutPayment = () => {
    setOnlinePaymentQr(null);
    setPaymentPaidMessage("");
    setPaymentSucceeded(false);
    setPaymentPaidAmount(0);
  };

  const handleGoHomeAfterPayment = async () => {
    await orders.loadOrders();
    guest.clearGuestAuth();
    navigate({ pathname: URL.Home, search: location.search });
  };

  return (
    <HomeShell
      activeTab={TABS.ORDER}
      cartCount={cart.totalCount}
      cartTotal={cart.totalPrice}
      customerSession={routeSession}
      liftStaffButton={canCheckoutOrders(orders.orders)}
    >
      <OrdersView
        table={session.table}
        orders={orders.orders}
        activeOrderGuests={cart.activeOrderGuests}
        ordersLoading={orders.ordersLoading}
        onRefresh={orders.loadOrders}
        updatingOrderId={updatingOrderId}
        deletingOrderItemId={deletingOrderItemId}
        updatedBy={actorName}
        onUpdateOrder={handleUpdateOrder}
        onDeleteOrderItem={handleDeleteOrderItem}
        checkoutQr={onlinePaymentQr}
        paymentPaidMessage={paymentPaidMessage}
        paymentSucceeded={paymentSucceeded}
        paymentPaidAmount={paymentPaidAmount}
        payingMethod={payingMethod}
        onRequestCashPayment={handleRequestCashPayment}
        onRequestOnlinePayment={handleRequestOnlinePayment}
        onClearCheckoutPayment={handleClearCheckoutPayment}
        restaurant={restaurant.data}
        onGoHome={handleGoHomeAfterPayment}
      />
    </HomeShell>
  );
}
