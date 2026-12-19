// WF4 - Mot mon trong don: trang thai, nut "Da nhan" va "Bao mon sai".
import { useState } from "react";
import toast from "react-hot-toast";
import { useTranslation } from "react-i18next";

import { useHomeFeature } from "@/features/home/context/home-feature.context";
import { useCallStaffRequest } from "@/features/home/hooks/useCallStaffRequest";
import { markOrderItemReceived } from "@/features/home/services/order.service";
import type { CustomerOrderItem } from "@/features/home/types/menu.type";
import { formatCurrency, formatOrderTime, getStatusClasses } from "@/features/home/utils/order.utils";

export default function OrderItemRow({ item }: { item: CustomerOrderItem }) {
  const { t, i18n } = useTranslation();
  const { orders } = useHomeFeature();
  const requestStaff = useCallStaffRequest();
  const [busy, setBusy] = useState(false);

  // BR4-21: khach bam "Da nhan" mon da mang ra; trang thai mon khong doi, chi ghi gio nhan.
  const confirmReceived = async () => {
    setBusy(true);
    try {
      await markOrderItemReceived(item.id);
      toast.success(t("orders.receivedSuccess"));
      void orders.loadOrders();
    } catch {
      toast.error(t("orders.receivedError"));
    } finally {
      setBusy(false);
    }
  };

  // BR4-22: bao mon sai = goi nhan vien (GENERAL_ASSISTANCE) kem ten mon; chung gioi han 60 giay.
  const reportWrongItem = async () => {
    setBusy(true);
    const outcome = await requestStaff("GENERAL_ASSISTANCE", t("orders.wrongItemNote", { name: item.name }));
    setBusy(false);
    if (outcome.status === "sent") toast.success(t("orders.wrongItemSent"));
  };

  return (
    <div className="border-b border-border/50 pb-3">
      <div className="flex items-start gap-3">
        <div className="min-w-0 flex-1">
          <p className="text-sm font-bold text-stone-900">{item.quantity} × {item.name}</p>
          {item.note && <p className="mt-0.5 text-[11px] text-stone-500">{item.note}</p>}
        </div>
        <div className="flex flex-col items-end gap-1">
          <span className={"rounded-full px-2 py-1 text-[10px] font-extrabold ring-1 " + getStatusClasses(item.status)}>
            {t("orders.status." + item.status)}
          </span>
          <span className="text-xs font-bold text-stone-700">{formatCurrency(item.price * item.quantity)}</span>
        </div>
      </div>

      {item.status === "served" && (item.receivedAt ? (
        <p className="mt-2 text-right text-[11px] font-bold text-emerald-700">
          {t("orders.receivedAt", { time: formatOrderTime(i18n.language, item.receivedAt) })}
        </p>
      ) : (
        <div className="mt-2 flex justify-end gap-2 text-[11px] font-bold">
          <button type="button" disabled={busy} onClick={reportWrongItem} className="rounded-full bg-red-50 px-3 py-2 text-red-700 disabled:opacity-50">
            {t("orders.reportWrongItem")}
          </button>
          <button type="button" disabled={busy} onClick={confirmReceived} className="rounded-full bg-emerald-600 px-3 py-2 text-white disabled:opacity-50">
            {t("orders.markReceived")}
          </button>
        </div>
      ))}
    </div>
  );
}
