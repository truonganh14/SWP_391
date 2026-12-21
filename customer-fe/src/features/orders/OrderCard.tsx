// WF4 - Mot don cua ban: bam de mo ra thay tung mon, tong tien va nut "Sua don".
import { ChevronDown, Pencil } from "lucide-react";
import { useTranslation } from "react-i18next";

import type { CustomerOrder } from "@/shared/types";
import { canEditCustomerOrder, formatCurrency, formatOrderTime } from "@/shared/utils";
import OrderItemRow from "./OrderItemRow";

// The 1 don: bam mo ra xem mon, tong tien, nut Sua don
export default function OrderCard({ order, onEdit }: { order: CustomerOrder; onEdit: () => void }) {
  const { t, i18n } = useTranslation();

  return (
    <details open className="group rounded-[8px] border border-border/70 bg-white">
      <summary className="flex cursor-pointer list-none items-center gap-3 p-4">
        <div className="min-w-0 flex-1">
          <h3 className="truncate text-[15px] font-black text-stone-950">{order.createdBy}</h3>
          <p className="mt-0.5 text-[11px] text-stone-500">{formatOrderTime(i18n.language, order.createdAt)}</p>
        </div>
        <span className="text-sm font-black text-primary">{formatCurrency(order.total)}</span>
        <ChevronDown className="h-4 w-4 text-stone-400 transition group-open:rotate-180" />
      </summary>

      <div className="flex flex-col gap-3 border-t border-border/70 p-4">
        {order.note && <p className="text-xs text-stone-600"><strong>{t("orders.orderNote")}</strong> {order.note}</p>}
        {order.orderItems.map((item) => <OrderItemRow key={item.id} item={item} />)}
        <p className="flex justify-between text-xs text-stone-500">
          <span>{t("common.tax")}</span>
          <span>{formatCurrency(order.taxAmount)}</span>
        </p>
        {/* Chi hien khi con mon chua nau */}
        {canEditCustomerOrder(order) && (
          <button type="button" onClick={onEdit} className="flex h-10 items-center justify-center gap-2 rounded-full bg-primary/10 text-xs font-bold text-primary">
            <Pencil className="h-3.5 w-3.5" />
            {t("orders.editOrder")}
          </button>
        )}
      </div>
    </details>
  );
}
