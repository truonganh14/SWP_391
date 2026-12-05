import { FilePenLine, Loader2, Minus, Plus, ShoppingCart } from "lucide-react";
import { useState } from "react";
import { useTranslation } from "react-i18next";

import Header from "../../../../components/Header";
import type { CartItem, HomeTab } from "../../types/menu.type";
import { formatCurrency } from "../../utils/order.utils";
import { DISH_IMAGE_FALLBACK } from "../../constants/menu.constants";
import type { Table } from "@/types/table.type";

interface CartViewProps {
  table: Table;
  cart: CartItem[];
  totalPrice: number;
  placingOrder: boolean;
  onChangeTab: (tab: HomeTab) => void;
  onUpdateQuantity: (itemId: string, change: number) => void;
  onPlaceOrder: (note?: string) => void;
  onCancelOrder: () => void;
}

export default function CartView({
  table,
  cart,
  totalPrice,
  placingOrder,
  onChangeTab,
  onUpdateQuantity,
  onPlaceOrder,
  onCancelOrder,
}: CartViewProps) {
  const { t } = useTranslation();
  const [note, setNote] = useState("");

  return (
    <div className="flex flex-1 flex-col">
      <Header table={table} />

      <section className="flex-1 px-4 py-5 mt-16">
        <p className="text-[11px] font-bold uppercase tracking-[0.16em] text-primary/70">
          {t("cart.almostReady")}
        </p>
        <h2 className="mt-1 text-xl font-extrabold text-stone-950">{t("cart.yourOrder")}</h2>

        {cart.length === 0 ? (
          <div className="mt-5 flex flex-col items-center justify-center rounded-[8px] bg-card px-6 py-20 text-center ring-1 ring-border/70">
            <ShoppingCart className="mb-3 h-10 w-10 text-stone-300" />
            <p className="text-sm font-semibold text-stone-500">{t("cart.empty")}</p>
            <button
              type="button"
              onClick={() => onChangeTab("menu")}
              className="mt-4 rounded-full bg-primary px-5 py-2.5 text-xs font-bold text-primary-foreground shadow-sm shadow-primary/20"
            >
              {t("cart.goToMenu")}
            </button>
          </div>
        ) : (
          <div className="mt-4 flex flex-col gap-4">
            {cart.map((cartItem) => (
              <article
                key={cartItem.item.id}
                className="grid grid-cols-[72px_1fr_auto] items-center gap-3 rounded-[8px] border border-border/60 bg-card p-3 shadow-[0_8px_22px_rgba(28,25,23,0.04)]"
              >
                <img
                  src={cartItem.item.image}
                  alt={cartItem.item.name}
                  onError={(event) => { event.currentTarget.onerror = null; event.currentTarget.src = DISH_IMAGE_FALLBACK; }}
                  className="h-[72px] w-[72px] rounded-[8px] object-cover"
                />
                <div className="min-w-0">
                  <h4 className="line-clamp-2 text-sm font-extrabold leading-tight text-stone-950">
                    {cartItem.item.name}
                  </h4>
                  <span className="mt-1 block text-xs font-extrabold text-primary">
                    {formatCurrency(cartItem.item.price)}
                  </span>
                </div>

                <div className="flex flex-col items-center gap-1.5 rounded-full bg-app-muted px-1.5 py-2">
                  <button
                    type="button"
                    onClick={() => onUpdateQuantity(cartItem.item.id, 1)}
                    className="flex h-6 w-6 items-center justify-center rounded-full bg-white text-stone-700 shadow-sm"
                    aria-label={t("cart.addOne", { name: cartItem.item.name })}
                  >
                    <Plus className="h-3.5 w-3.5" />
                  </button>
                  <span className="min-w-5 text-center text-xs font-extrabold text-stone-800">
                    {cartItem.quantity}
                  </span>
                  <button
                    type="button"
                    onClick={() => onUpdateQuantity(cartItem.item.id, -1)}
                    className="flex h-6 w-6 items-center justify-center rounded-full bg-white text-stone-700 shadow-sm"
                    aria-label={t("cart.removeOne", { name: cartItem.item.name })}
                  >
                    <Minus className="h-3.5 w-3.5" />
                  </button>
                </div>
              </article>
            ))}

            <div className="mt-2 rounded-[8px] bg-card p-4 ring-1 ring-border/70">
              <div className="flex justify-between text-xs font-semibold text-stone-500">
                <span>{t("common.subtotal")}</span>
                <span>{formatCurrency(totalPrice)}</span>
              </div>
              <div className="mt-2 flex justify-between text-xs font-semibold text-stone-500">
                <span>{t("cart.serviceFee")}</span>
                <span>{formatCurrency(0)}</span>
              </div>
              <div className="mt-3 flex justify-between border-t border-dashed border-border pt-3 text-base font-extrabold text-stone-950">
                <span>{t("cart.totalAmount")}</span>
                <span>{formatCurrency(totalPrice)}</span>
              </div>
            </div>

            <div className="rounded-[8px] bg-card p-4 ring-1 ring-border/70">
              <div className="flex items-center gap-2 text-stone-800">
                <FilePenLine className="h-4 w-4 text-primary" />
                <h3 className="text-sm font-extrabold">{t("cart.orderNote")}</h3>
              </div>
              <textarea
                value={note}
                onChange={(event) => setNote(event.target.value)}
                rows={4}
                maxLength={300}
                placeholder={t("cart.notePlaceholder")}
                className="mt-3 w-full resize-none rounded-[8px] border border-border bg-app-soft px-3 py-3 text-xs leading-relaxed text-stone-700 outline-none placeholder:text-stone-400 focus:border-primary/40 focus:ring-2 focus:ring-primary/10"
              />
            </div>

            <button
              type="button"
              onClick={() => onPlaceOrder(note)}
              disabled={placingOrder}
              className="flex w-full items-center justify-center gap-2 rounded-full bg-primary py-3.5 text-sm font-bold text-primary-foreground shadow-[0_12px_24px_rgba(162,58,4,0.22)] transition hover:bg-brand-deep active:scale-[0.98] disabled:cursor-not-allowed disabled:opacity-70"
            >
              {placingOrder && <Loader2 className="h-4 w-4 animate-spin" />}
              {placingOrder ? t("cart.placingOrder") : t("cart.placeOrder", { total: formatCurrency(totalPrice) })}
            </button>

            <button
              type="button"
              onClick={onCancelOrder}
              disabled={placingOrder}
              className="w-full rounded-full bg-white py-3 text-sm font-bold text-[#8f3500] transition hover:bg-[#f9ddd0] active:scale-[0.98] disabled:opacity-60"
            >
              {t("cart.cancelOrder")}
            </button>
          </div>
        )}
      </section>
    </div>
  );
}
