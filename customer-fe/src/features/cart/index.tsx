// Trang Gio hang: gio chung cua ca ban, doi so luong, ghi chu, bam "Dat mon".
import { Loader2, Minus, Plus } from "lucide-react";
import { useState } from "react";
import { useTranslation } from "react-i18next";

import Header from "@/components/Header";
import { TABS } from "@/constants/tab";
import { DISH_IMAGE_FALLBACK } from "@/features/home/constants/menu.constants";
import { useHomeFeature } from "@/features/home/context/home-feature.context";
import { usePlaceOrder } from "@/features/home/hooks/usePlaceOrder";
import HomeShell from "@/features/home/layouts/HomeShell";
import { formatCurrency } from "@/features/home/utils/order.utils";

export default function CartPage() {
  const { t } = useTranslation();
  const { cart: { cart, totalPrice, updateQuantity, clearCart } } = useHomeFeature();
  const { placingOrder, placeOrder } = usePlaceOrder();
  const [note, setNote] = useState("");

  return (
    <HomeShell activeTab={TABS.CART}>
      <Header />
      <main className="mt-[73px] flex flex-col gap-3 p-4">
        <h2 className="text-xl font-extrabold text-stone-950">{t("cart.yourOrder")}</h2>
        {cart.length === 0 && <p className="py-20 text-center text-sm text-stone-500">{t("cart.empty")}</p>}

        {cart.map(({ item, quantity }) => (
          <article key={item.id} className="flex items-center gap-3 rounded-[8px] border border-border/60 bg-card p-3">
            <img
              src={item.image}
              alt={item.name}
              onError={(event) => { event.currentTarget.onerror = null; event.currentTarget.src = DISH_IMAGE_FALLBACK; }}
              className="h-16 w-16 rounded-[8px] object-cover"
            />
            <div className="min-w-0 flex-1">
              <h3 className="line-clamp-2 text-sm font-extrabold text-stone-950">{item.name}</h3>
              <p className="mt-1 text-xs font-extrabold text-primary">{formatCurrency(item.price)}</p>
            </div>
            <div className="flex items-center gap-2 rounded-full bg-app-muted p-1">
              <button type="button" onClick={() => updateQuantity(item.id, -1)} aria-label={t("cart.removeOne", { name: item.name })} className="flex h-8 w-8 items-center justify-center rounded-full bg-white">
                <Minus className="h-3.5 w-3.5" />
              </button>
              <span className="min-w-5 text-center text-xs font-extrabold">{quantity}</span>
              <button type="button" onClick={() => updateQuantity(item.id, 1)} aria-label={t("cart.addOne", { name: item.name })} className="flex h-8 w-8 items-center justify-center rounded-full bg-white">
                <Plus className="h-3.5 w-3.5" />
              </button>
            </div>
          </article>
        ))}

        {cart.length > 0 && (
          <>
            <textarea
              value={note}
              onChange={(event) => setNote(event.target.value)}
              rows={2}
              maxLength={300}
              aria-label={t("cart.orderNote")}
              placeholder={t("cart.notePlaceholder")}
              className="resize-none rounded-[8px] border border-border bg-white p-3 text-sm outline-none focus:border-primary"
            />
            <button
              type="button"
              onClick={() => placeOrder(note)}
              disabled={placingOrder}
              className="flex h-12 items-center justify-center gap-2 rounded-full bg-primary text-sm font-bold text-primary-foreground disabled:opacity-70"
            >
              {placingOrder && <Loader2 className="h-4 w-4 animate-spin" />}
              {placingOrder ? t("cart.placingOrder") : t("cart.placeOrder", { total: formatCurrency(totalPrice) })}
            </button>
            <button type="button" onClick={clearCart} disabled={placingOrder} className="py-2 text-sm font-bold text-stone-500 disabled:opacity-60">
              {t("cart.cancelOrder")}
            </button>
          </>
        )}
      </main>
    </HomeShell>
  );
}
