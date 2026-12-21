// WF4 - Hop thoai "Sua don" cua khach: giam so luong, sua ghi chu, xoa mon chua nau.
// Muon them mon thi dat tiep tu thuc don (backend chi cho giam so luong).
import { Loader2, Minus, Save, Trash2, X } from "lucide-react";
import { useState } from "react";
import { useTranslation } from "react-i18next";

import { useGuestApp } from "@/shared/useGuestApp";
import type { CustomerOrder } from "@/shared/types";
import { getStatusClasses, isEditableItemStatus } from "@/shared/utils";
import { useOrderEdit } from "./useOrderEdit";

interface EditOrderDialogProps {
  order: CustomerOrder;
  onClose: () => void;
}

// Hop thoai Sua don: doi so luong, ghi chu, xoa mon chua nau, nut Luu
export default function EditOrderDialog({ order, onClose }: EditOrderDialogProps) {
  const { t } = useTranslation();
  const { guest } = useGuestApp();
  const { updatingOrderId, deletingOrderItemId, updateOrder, deleteOrderItem } = useOrderEdit();
  const saving = updatingOrderId === order.id;
  const updatedBy = guest.session?.name || "Guest";
  // Ban nhap: chi nhung mon chua nau (pending / confirmed).
  const [items, setItems] = useState(() => order.orderItems
    .filter((item) => isEditableItemStatus(item.status))
    .map((item) => ({ ...item, originalQuantity: item.quantity })));

  // Sua tam so luong / ghi chu 1 mon trong hop thoai
  const change = (id: string, patch: { quantity?: number; note?: string }) => {
    setItems((current) => current.map((item) => (item.id === id ? { ...item, ...patch } : item)));
  };

  // Nut thung rac: huy 1 mon chua nau
  const deleteItem = async (id: string) => {
    if (!(await deleteOrderItem(order.id, id, updatedBy))) return;
    if (items.length <= 1) onClose();
    else setItems((current) => current.filter((item) => item.id !== id));
  };

  // Chi gui mon co thay doi; so luong chi gui khi da giam (backend tu choi neu khong giam).
  const save = async () => {
    const changed = items
      .map((item) => {
        const original = order.orderItems.find((o) => o.id === item.id);
        return {
          orderItemId: item.id,
          quantity: item.quantity < item.originalQuantity ? item.quantity : undefined,
          note: item.note.trim() !== (original?.note ?? "") ? item.note.trim() : undefined,
          updatedBy,
        };
      })
      .filter((item) => item.quantity !== undefined || item.note !== undefined);
    if (changed.length === 0) return onClose();
    if (await updateOrder(order.id, { orderItems: changed })) onClose();
  };

  return (
    <div className="fixed inset-0 z-80 flex items-end justify-center bg-stone-950/45 p-3 backdrop-blur-sm sm:items-center">
      <section role="dialog" aria-modal="true" aria-labelledby="edit-order-title" className="max-h-[88vh] w-full max-w-md overflow-y-auto rounded-[18px] bg-white p-5 shadow-2xl">
        <div className="flex items-start justify-between gap-4">
          <h2 id="edit-order-title" className="text-xl font-extrabold text-stone-950">{t("orders.editOrder")}</h2>
          <button type="button" onClick={onClose} disabled={saving} className="flex h-9 w-9 items-center justify-center rounded-full bg-app-soft text-stone-600" aria-label={t("orders.closeEditOrder")}>
            <X className="h-4 w-4" />
          </button>
        </div>

        <p className="mt-3 rounded-[8px] bg-amber-50 px-3 py-2 text-xs font-semibold leading-relaxed text-amber-800">
          {t("orders.editHint")}
        </p>

        <div className="mt-4 flex flex-col gap-3">
          {items.map((item) => {
            const deleting = deletingOrderItemId === item.id;
            const disabled = saving || deleting;

            return (
              <article key={item.id} className="rounded-[12px] border border-border/70 p-4">
                <div className="flex items-start justify-between gap-3">
                  <div className="min-w-0">
                    <h3 className="truncate text-sm font-extrabold text-stone-900">{item.name}</h3>
                    <p className="mt-1 text-[11px] font-semibold text-stone-500">{t("orders.originally", { count: item.originalQuantity })}</p>
                  </div>
                  <div className="flex shrink-0 items-center gap-2">
                    <span className={"rounded-full px-2 py-1 text-[10px] font-extrabold uppercase ring-1 " + getStatusClasses(item.status)}>
                      {t("orders.status." + item.status)}
                    </span>
                    {/* Nut xoa mon -> PUT /customer/orders/{orderId} so luong 0 (huy mem) */}
                    <button
                      type="button"
                      onClick={() => deleteItem(item.id)}
                      disabled={disabled}
                      title={t("orders.deleteItem")}
                      className="flex h-9 w-9 items-center justify-center rounded-full bg-red-50 text-red-600 disabled:opacity-50"
                      aria-label={t("orders.deleteItemLabel", { name: item.name })}
                    >
                      {deleting ? <Loader2 className="h-4 w-4 animate-spin" /> : <Trash2 className="h-4 w-4" />}
                    </button>
                  </div>
                </div>

                {/* Nut "-": chi giam, toi thieu 1 */}
                <div className="mt-3 flex h-9 w-max items-center overflow-hidden rounded-full border border-primary/20 bg-app-soft">
                  <button type="button" onClick={() => change(item.id, { quantity: item.quantity - 1 })} disabled={disabled || item.quantity <= 1} className="flex h-full w-9 items-center justify-center text-primary disabled:opacity-30" aria-label={t("orders.decreaseItem", { name: item.name })}>
                    <Minus className="h-3.5 w-3.5" />
                  </button>
                  <span className="min-w-9 pr-3 text-center text-xs font-extrabold text-stone-800">{item.quantity}</span>
                </div>

                <label className="mt-3 block text-[11px] font-extrabold text-stone-700" htmlFor={"order-item-note-" + item.id}>{t("orders.itemNote")}</label>
                <textarea
                  id={"order-item-note-" + item.id}
                  value={item.note}
                  onChange={(event) => change(item.id, { note: event.target.value })}
                  rows={2}
                  maxLength={300}
                  disabled={disabled}
                  placeholder={t("orders.itemNotePlaceholder")}
                  className="mt-2 w-full resize-none rounded-[8px] border border-border bg-app-soft px-3 py-2 text-xs text-stone-700 outline-none focus:border-primary/40 disabled:opacity-60"
                />
              </article>
            );
          })}
        </div>

        {/* Nut "Luu" -> PUT /customer/orders/{orderId} */}
        <div className="mt-5 grid grid-cols-2 gap-3">
          <button type="button" onClick={onClose} disabled={saving} className="h-11 rounded-full bg-app-soft text-sm font-bold text-stone-600 disabled:opacity-60">{t("common.cancel")}</button>
          <button type="button" disabled={saving || items.length === 0} onClick={save} className="flex h-11 items-center justify-center gap-2 rounded-full bg-primary text-sm font-bold text-white disabled:opacity-60">
            {saving ? <Loader2 className="h-4 w-4 animate-spin" /> : <Save className="h-4 w-4" />}
            {saving ? t("orders.saving") : t("orders.saveChanges")}
          </button>
        </div>
      </section>
    </div>
  );
}
