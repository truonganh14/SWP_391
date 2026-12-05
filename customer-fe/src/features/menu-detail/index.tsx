import {
  ArrowLeft,
  Check,
  Plus,
  ReceiptText,
  ShoppingBasket,
} from "lucide-react";
import { useTranslation } from "react-i18next";
import { useLocation, useNavigate, useParams } from "react-router-dom";

import { TABS } from "@/constants/tab";
import { useHomeFeature } from "@/features/home/context/home-feature.context";
import { useCustomerSession } from "@/features/home/hooks/useCustomerSession";
import { useSyncHomeSession } from "@/features/home/hooks/useSyncHomeSession";
import HomeShell from "@/features/home/layouts/HomeShell";
import { formatCurrency } from "@/features/home/utils/order.utils";
import { DISH_IMAGE_FALLBACK } from "@/features/home/constants/menu.constants";
import { getCategoryLabel } from "@/i18n/menuLabels";

export default function MenuDetailPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const location = useLocation();
  const { itemId } = useParams<{ itemId: string }>();
  const routeSession = useCustomerSession();
  useSyncHomeSession(routeSession);

  const { menu, cart } = useHomeFeature();
  const item = menu.items.find((menuItem) => menuItem.id === itemId);
  const soldOut = Boolean(item?.isSoldOut);

  const goBackToMenu = () => {
    const isCustomerMenu = location.pathname.startsWith("/customer/menu/");
    const pathname = isCustomerMenu
      ? "/customer/menu/" + routeSession.restaurantId + "/" + routeSession.branchId
      : "/";

    navigate({ pathname, search: location.search });
  };

  if (menu.loading) {
    return (
      <HomeShell
        activeTab={TABS.MENU}
        cartCount={cart.totalCount}
        cartTotal={cart.totalPrice}
        customerSession={routeSession}
      >
        <div className="flex flex-1 flex-col items-center justify-center gap-3 py-24">
          <div className="h-8 w-8 animate-spin rounded-full border-4 border-primary border-t-transparent" />
          <span className="text-sm font-semibold text-stone-500">{t("menu.preparingDetails")}</span>
        </div>
      </HomeShell>
    );
  }

  if (!item) {
    return (
      <HomeShell
        activeTab={TABS.MENU}
        cartCount={cart.totalCount}
        cartTotal={cart.totalPrice}
        customerSession={routeSession}
      >
        <main className="flex flex-1 flex-col items-center justify-center px-6 py-24 text-center">
          <span className="flex h-14 w-14 items-center justify-center rounded-full bg-app-soft text-primary">
            <ShoppingBasket className="h-6 w-6" />
          </span>
          <h1 className="mt-4 text-xl font-extrabold text-stone-950">{t("menu.dishNotFound")}</h1>
          <p className="mt-2 text-sm text-stone-500">
            {t("menu.dishNotFoundDescription")}
          </p>
          <button
            type="button"
            onClick={goBackToMenu}
            className="mt-6 rounded-full bg-primary px-5 py-3 text-sm font-bold text-white"
          >
            {t("menu.backToMenu")}
          </button>
        </main>
      </HomeShell>
    );
  }

  return (
    <HomeShell
      activeTab={TABS.MENU}
      cartCount={cart.totalCount}
      cartTotal={cart.totalPrice}
      showCartSummary
      customerSession={routeSession}
    >
      <main className="flex flex-1 flex-col">
        <section className="relative h-72 overflow-hidden bg-stone-900">
          <img
            src={item.image}
            alt={item.name}
            onError={(event) => { event.currentTarget.onerror = null; event.currentTarget.src = DISH_IMAGE_FALLBACK; }}
            className={`h-full w-full object-cover ${soldOut ? "opacity-70 grayscale" : ""}`}
          />
          <div className="absolute inset-0 bg-linear-to-t from-stone-950/90 via-stone-950/40 to-stone-950/10" />

          <button
            type="button"
            onClick={() => navigate(-1)}
            className="absolute left-4 top-4 flex h-10 w-10 items-center justify-center rounded-full bg-white/90 text-stone-900 shadow-lg backdrop-blur transition active:scale-95"
            aria-label={t("menu.goBack")}
          >
            <ArrowLeft className="h-5 w-5" />
          </button>

          <div className="absolute inset-x-0 bottom-0 px-5 pb-5 text-white">
            <div className="flex flex-wrap items-center gap-2">
              <span className="inline-flex rounded-full bg-primary px-3 py-1.5 text-[10px] font-extrabold uppercase tracking-[0.12em]">
                {getCategoryLabel(t, item.category)}
              </span>
              {soldOut && (
                <span className="inline-flex rounded-full bg-white px-3 py-1.5 text-[10px] font-extrabold uppercase tracking-[0.12em] text-stone-900">
                  {t("menu.soldOut")}
                </span>
              )}
            </div>
            <h1 className="mt-3 max-w-[340px] text-[34px] font-black leading-[1.02] tracking-[-0.025em]">
              {item.name}
            </h1>
            <div className="mt-3 flex items-center gap-3">
              <span className="text-2xl font-extrabold">{formatCurrency(item.price)}</span>
              {Boolean(item.taxRate) && (
                <span className="flex items-center gap-1 text-xs font-semibold text-stone-200">
                  <ReceiptText className="h-3.5 w-3.5" />
                  {t("menu.taxRate", { rate: item.taxRate })}
                </span>
              )}
            </div>
          </div>
        </section>

        <section className="space-y-6 px-5 pb-7 pt-6">
          <div>
            <p className="text-[10px] font-extrabold uppercase tracking-[0.18em] text-primary">
              {t("menu.fromKitchen")}
            </p>
            <p className="mt-2 text-[14px] leading-7 text-stone-600">
              {item.description}
            </p>
          </div>

          {item.ingredients.length > 0 && (
            <div className="rounded-[18px] border border-border/80 bg-white p-4 shadow-[0_12px_30px_rgba(28,25,23,0.05)]">
              <div className="flex items-center gap-2">
                <span className="flex h-8 w-8 items-center justify-center rounded-full bg-app-soft text-primary">
                  <ShoppingBasket className="h-4 w-4" />
                </span>
                <h2 className="text-sm font-extrabold text-stone-900">{t("menu.whatsInside")}</h2>
              </div>
              <div className="mt-4 grid grid-cols-2 gap-3">
                {item.ingredients.map((ingredient) => (
                  <div
                    key={ingredient}
                    className="flex items-center gap-2 text-xs font-semibold text-stone-600"
                  >
                    <Check className="h-3.5 w-3.5 shrink-0 text-primary" />
                    {ingredient}
                  </div>
                ))}
              </div>
            </div>
          )}

          {item.tags.length > 0 && (
            <div className="flex flex-wrap gap-2">
              {item.tags.map((tag) => (
                <span
                  key={tag}
                  className="rounded-full bg-[#f3e5d8] px-3 py-2 text-[11px] font-bold text-primary"
                >
                  {getCategoryLabel(t, tag)}
                </span>
              ))}
            </div>
          )}

          <button
            type="button"
            onClick={() => cart.addToCart(item)}
            disabled={soldOut}
            className={`flex h-13 w-full items-center justify-center gap-2 rounded-full text-sm font-extrabold shadow-[0_12px_26px_rgba(162,58,4,0.24)] transition active:scale-[0.99] ${
              soldOut
                ? "cursor-not-allowed bg-stone-300 text-stone-500 shadow-none"
                : "bg-primary text-white hover:bg-brand-deep"
            }`}
          >
            {soldOut ? (
              t("menu.soldOut")
            ) : (
              <>
                <Plus className="h-4 w-4" />
                {t("cart.addToOrder")}
              </>
            )}
          </button>
        </section>
      </main>
    </HomeShell>
  );
}
