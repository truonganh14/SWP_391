// WF4 - Mot don cua ban: bam de mo ra thay tung mon, tong tien va nut "Sua don".
import { ChevronDown, Pencil, ReceiptText } from "lucide-react";
import { useTranslation } from "react-i18next";

import type { CustomerOrder } from "../../types/menu.type";
import { canEditCustomerOrder, formatCurrency, formatOrderTime } from "../../utils/order.utils";
import OrderItemRow from "./OrderItemRow";

interface OrderCardProps {
  order: CustomerOrder;
  expanded: boolean;
  onToggle: () => void;
  onEdit: () => void;
  onRefresh: () => void;
}

export default function OrderCard({ order, expanded, onToggle, onEdit, onRefresh }: OrderCardProps) {
  const { t, i18n } = useTranslation();

  return (
    <details open={expanded} className="group overflow-hidden rounded-[8px] border border-border/70 bg-white shadow-[0_12px_30px_rgba(28,25,23,0.07)]">
      <summary
        className="grid cursor-pointer list-none grid-cols-[1fr_auto] gap-3 bg-linear-to-r from-white to-app-soft p-4 marker:hidden"
        onClick={(event) => {
          event.preventDefault();
          onToggle();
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
              {t("orders.updatedAt", { time: formatOrderTime(i18n.resolvedLanguage || i18n.language, order.updatedAt || order.createdAt) })}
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
            <button type="button" onClick={onEdit} className="inline-flex items-center gap-2 rounded-full bg-primary/10 px-3 py-2 text-xs font-bold text-primary">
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
            <OrderItemRow key={item.id} item={item} onRefresh={onRefresh} />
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
}

function MoneyRow({ label, value }: { label: string; value: number }) {
  return (
    <div className="flex justify-between gap-4">
      <span>{label}</span>
      <span className="text-stone-800">{formatCurrency(value)}</span>
    </div>
  );
}
