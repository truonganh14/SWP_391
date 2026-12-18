import { useEffect, useState } from "react";
import toast from "react-hot-toast";
import { useTranslation } from "react-i18next";

import { useSocketListener } from "@/hooks/useSocket";
import { CUSTOMER_SOCKET_EVENTS, getSocketPaymentResult, isPayloadForTable, type CustomerPaymentSocketPayload } from "../services/customer-socket.service";
import { createCustomerOnlinePayment, createVietQrPaymentQr, pollCustomerPayment, type VietQrPaymentQr } from "../services/payment.service";
import type { CustomerRestaurantBranch } from "../services/restaurant.service";
import type { CustomerOrder } from "../types/menu.type";
import { getOrdersMoneySummary } from "../utils/order.utils";
import { useCallStaffRequest } from "./useCallStaffRequest";

interface UseOrderPaymentParams {
  table: { restaurantId: string; branchId: string; tableId: string };
  orders: CustomerOrder[];
  restaurant: CustomerRestaurantBranch;
  actorName: string;
}

export type OrderPayment = ReturnType<typeof useOrderPayment>;

/** Thanh toan cua khach (WF3): goi nhan vien thu tien mat, tao QR chuyen khoan va theo doi ket qua. */
export function useOrderPayment({ table, orders, restaurant, actorName }: UseOrderPaymentParams) {
  const { t } = useTranslation();
  const requestStaff = useCallStaffRequest();
  const [payingMethod, setPayingMethod] = useState<"online" | "cash" | null>(null);
  const [onlinePaymentQr, setOnlinePaymentQr] = useState<VietQrPaymentQr | null>(null);
  const [paymentPaidMessage, setPaymentPaidMessage] = useState("");
  const [paymentSucceeded, setPaymentSucceeded] = useState(false);
  const [paymentPaidAmount, setPaymentPaidAmount] = useState(0);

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
    if (!isPayloadForTable(payload, table.tableId)) return;

    const result = getSocketPaymentResult(payload);
    const message = result.message || (result.isSuccess ? t("orders.paymentSuccess") : t("orders.paymentFailed"));
    setPaymentPaidMessage(message);
    setPaymentSucceeded(result.isSuccess);
    if (result.isSuccess) {
      setPaymentPaidAmount(result.amount || getOrdersMoneySummary(orders).total);
    }

    if (result.isSuccess) {
      setOnlinePaymentQr(null);
      toast.success(message);
    } else {
      toast.error(message);
    }
  });

  const requestCashPayment = async () => {
    if (payingMethod) return false;

    setPayingMethod("cash");
    const outcome = await requestStaff("CASH_PAYMENT", actorName);
    setPayingMethod(null);
    if (outcome.status !== "sent") return false;
    toast.success(t("orders.cashPaymentRequested"));
    return true;
  };

  const requestOnlinePayment = async () => {
    if (payingMethod) return false;

    setPayingMethod("online");
    setPaymentPaidMessage("");
    setPaymentSucceeded(false);
    setPaymentPaidAmount(0);
    try {
      const paymentInfo = await createCustomerOnlinePayment({
        restaurantId: table.restaurantId,
        branchId: table.branchId,
        tableId: table.tableId,
      });
      if (paymentInfo.paymentSuccess) {
        setPaymentPaidMessage(t("orders.paymentSuccess"));
        setPaymentSucceeded(true);
        setPaymentPaidAmount(paymentInfo.amount);
        return true;
      }
      const totalDue = getOrdersMoneySummary(orders).total;
      const qr = await createVietQrPaymentQr({
        ...paymentInfo,
        accountNo: paymentInfo.accountNo || restaurant.bankAccount.accountNumber,
        accountName: paymentInfo.accountName || restaurant.bankAccount.accountName,
        bankCode: paymentInfo.bankCode || restaurant.bankAccount.bankName,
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

  const clearCheckout = () => {
    setOnlinePaymentQr(null);
    setPaymentPaidMessage("");
    setPaymentSucceeded(false);
    setPaymentPaidAmount(0);
  };

  return {
    checkoutQr: onlinePaymentQr,
    paidMessage: paymentPaidMessage,
    succeeded: paymentSucceeded,
    paidAmount: paymentPaidAmount,
    payingMethod,
    requestCashPayment,
    requestOnlinePayment,
    clearCheckout,
  };
}
