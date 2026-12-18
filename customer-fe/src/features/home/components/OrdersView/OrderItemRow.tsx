// WF4 - Mot mon trong don: trang thai, nut "Da nhan" va "Bao mon sai".
import { AlertTriangle, Check } from "lucide-react";
import { useState } from "react";
import toast from "react-hot-toast";
import { useTranslation } from "react-i18next";

import { getOrderStatusLabel } from "@/i18n/menuLabels";
import { useCallStaffRequest } from "../../hooks/useCallStaffRequest";
import { markOrderItemReceived } from "../../services/order.service";
import type { CustomerOrder } from "../../types/menu.type";
import { formatCurrency, formatOrderTime, getStatusClasses } from "../../utils/order.utils";

interface OrderItemRowProps {
  item: CustomerOrder["orderItems"][number];
  onRefresh: () => void;
}

export default function OrderItemRow({ item, onRefresh }: OrderItemRowProps) {
  const { t, i18n } = useTranslation();
  const requestStaff = useCallStaffRequest();
  const [busy, setBusy] = useState(false);

  // BR4-21: khach bam "Da nhan" mon da mang ra; trang thai mon khong doi, chi ghi gio nhan.
  const confirmReceived = async () => {
    setBusy(true);
    try {
      await markOrderItemReceived(item.id);
      toast.success(t("orders.receivedSuccess"));
      onRefresh();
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
    <div className="grid grid-cols-[1fr_auto] gap-3 rounded-[8px] border border-border/60 p-3">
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
              {t("orders.receivedAt", { time: formatOrderTime(i18n.resolvedLanguage || i18n.language, item.receivedAt) })}
            </span>
          ) : (
            <>
              <button type="button" disabled={busy}
                onClick={reportWrongItem}
                className="inline-flex items-center gap-1 rounded-full bg-red-50 px-3 py-1.5 text-[11px] font-bold text-red-700 ring-1 ring-red-100 disabled:opacity-50">
                <AlertTriangle className="h-3.5 w-3.5" />
                {t("orders.reportWrongItem")}
              </button>
              <button type="button" disabled={busy}
                onClick={confirmReceived}
                className="inline-flex items-center gap-1 rounded-full bg-emerald-600 px-3 py-1.5 text-[11px] font-bold text-white disabled:opacity-50">
                <Check className="h-3.5 w-3.5" />
                {t("orders.markReceived")}
              </button>
            </>
          )}
        </div>
      )}
    </div>
  );
}
