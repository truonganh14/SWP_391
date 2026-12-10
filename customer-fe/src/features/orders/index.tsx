import OrdersView from "@/features/home/components/OrdersView";
import { useHomeFeature } from "@/features/home/context/home-feature.context";
import HomeShell from "@/features/home/layouts/HomeShell";
import { TABS } from "@/constants/tab";
import URL from "@/constants/url";
import { useCustomerSession } from "@/features/home/hooks/useCustomerSession";
import { useSyncHomeSession } from "@/features/home/hooks/useSyncHomeSession";
import { createCustomerOrder, deleteCustomerOrderItem, updateCustomerOrder, type UpdateOrderPayload } from "@/features/home/services/order.service";
import { createCustomerOnlinePayment, createVietQrPaymentQr, pollCustomerPayment, type VietQrPaymentQr } from "@/features/home/services/payment.service";
import { CUSTOMER_SOCKET_EVENTS, getSocketPaymentResult, isPayloadForTable, type CustomerPaymentSocketPayload } from "@/features/home/services/customer-socket.service";
import { canCheckoutOrders, canEditCustomerOrder, getOrdersMoneySummary } from "@/features/home/utils/order.utils";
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
  const { session, menu, orders, cart, guest, restaurant } = useHomeFeature();
  const [updatingOrderId, setUpdatingOrderId] = useState<string | null>(null);
  const [deletingOrderItemId, setDeletingOrderItemId] = useState<string | null>(null);
  const [creatingOrderItemId, setCreatingOrderItemId] = useState<string | null>(null);
  const [payingMethod, setPayingMethod] = useState<"online" | "cash" | null>(null);
  const [onlinePaymentQr, setOnlinePaymentQr] = useState<VietQrPaymentQr | null>(null);
  const [paymentPaidMessage, setPaymentPaidMessage] = useState("");
  const [paymentSucceeded, setPaymentSucceeded] = useState(false);
  const [paymentPaidAmount, setPaymentPaidAmount] = useState(0);
  const actorName = guest.session?.name || "Guest";
  const updatedBy = actorName;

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


  const handleUpdateOrder = async (
    orderId: string,
    payload: UpdateOrderPayload,
  ) => {
    if (updatingOrderId) return false;
    const currentOrder = orders.orders.find((order) => order.id === orderId);
    if (!currentOrder || !canEditCustomerOrder(currentOrder)) {
      toast.error(t("orders.editUnavailable"));
      return false;
    }

    setUpdatingOrderId(orderId);
    try {
      await updateCustomerOrder(orderId, payload);
      await orders.loadOrders();
      toast.success(t("orders.updateSuccess"));
      return true;
    } catch (error) {
      console.warn("Failed to update customer order", error);
      toast.error(t("orders.updateError"));
      return false;
    } finally {
      setUpdatingOrderId(null);
    }
  };

  const handleDeleteOrderItem = async (orderItemId: string) => {
    if (deletingOrderItemId) return false;
    const currentOrder = orders.orders.find((order) => (
      order.orderItems.some((item) => item.id === orderItemId)
    ));
    if (!currentOrder || !canEditCustomerOrder(currentOrder)) {
      toast.error(t("orders.editUnavailable"));
      return false;
    }

    setDeletingOrderItemId(orderItemId);
    try {
      await deleteCustomerOrderItem(orderItemId);
      await orders.loadOrders();
      toast.success(t("orders.deleteItemSuccess"));
      return true;
    } catch (error) {
      console.warn("Failed to delete customer order item", error);
      toast.error(t("orders.deleteItemError"));
      return false;
    } finally {
      setDeletingOrderItemId(null);
    }
  };

  const handleCreateOrderItem = async ({
    orderItemId,
    menuItemId,
    name,
    note,
    quantity,
  }: {
    orderItemId: string;
    menuItemId: string;
    name: string;
    note?: string;
    quantity: number;
  }) => {
    if (creatingOrderItemId) return false;
    const currentOrder = orders.orders.find((order) => (
      order.orderItems.some((item) => item.id === orderItemId)
    ));
    if (!currentOrder || !canEditCustomerOrder(currentOrder)) {
      toast.error(t("orders.editUnavailable"));
      return false;
    }

    const orderNote = note?.trim() || undefined;
    setCreatingOrderItemId(orderItemId);
    try {
      await createCustomerOrder(session.restaurantId, session.branchId, {
        tableId: session.tableId,
        note: orderNote,
        orderItems: [{
          menuItemId,
          quantity,
          note: orderNote,
          createdBy: actorName,
        }],
      });
      await orders.loadOrders();
      toast.success(t("orders.createItemSuccess", { name }));
      return true;
    } catch (error) {
      console.warn("Failed to create customer order item", error);
      toast.error(t("orders.createItemError"));
      return false;
    } finally {
      setCreatingOrderItemId(null);
    }
  };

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
        menuItems={menu.items}
        activeOrderGuests={cart.activeOrderGuests}
        ordersLoading={orders.ordersLoading}
        onRefresh={orders.loadOrders}
        updatingOrderId={updatingOrderId}
        deletingOrderItemId={deletingOrderItemId}
        creatingOrderItemId={creatingOrderItemId}
        updatedBy={updatedBy}
        onUpdateOrder={handleUpdateOrder}
        onDeleteOrderItem={handleDeleteOrderItem}
        onCreateOrderItem={handleCreateOrderItem}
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
