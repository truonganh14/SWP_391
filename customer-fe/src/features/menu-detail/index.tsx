// Trang Chi tiet mon: anh, mo ta, nguyen lieu (de khach di ung kiem tra) va nut them vao gio.
import { ArrowLeft, Loader2 } from "lucide-react";
import { useTranslation } from "react-i18next";
import { useNavigate, useParams } from "react-router-dom";

import { TABS } from "@/constants/tab";
import { DISH_IMAGE_FALLBACK } from "@/features/home/constants/menu.constants";
import { useHomeFeature } from "@/features/home/context/home-feature.context";
import { useHomeNavigation } from "@/features/home/hooks/useHomeNavigation";
import HomeShell from "@/features/home/layouts/HomeShell";
import { formatCurrency } from "@/features/home/utils/order.utils";

export default function MenuDetailPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const navigateTab = useHomeNavigation();
  const { itemId } = useParams();
  const { menu, cart } = useHomeFeature();
  const item = menu.items.find((menuItem) => menuItem.id === itemId);

  return (
    <HomeShell activeTab={TABS.MENU}>
      {menu.loading && <Loader2 className="mx-auto my-24 h-8 w-8 animate-spin text-primary" />}

      {!menu.loading && !item && (
        <main className="px-6 py-24 text-center">
          <h1 className="text-xl font-extrabold text-stone-950">{t("menu.dishNotFound")}</h1>
          <button type="button" onClick={() => navigateTab(TABS.MENU)} className="mt-6 rounded-full bg-primary px-5 py-3 text-sm font-bold text-white">
            {t("menu.backToMenu")}
          </button>
        </main>
      )}

      {item && (
        <main>
          <img
            src={item.image}
            alt={item.name}
            onError={(event) => { event.currentTarget.onerror = null; event.currentTarget.src = DISH_IMAGE_FALLBACK; }}
            className="h-72 w-full object-cover"
          />
          <button
            type="button"
            onClick={() => navigate(-1)}
            aria-label={t("menu.goBack")}
            className="absolute left-4 top-4 flex h-10 w-10 items-center justify-center rounded-full bg-white text-stone-900 shadow"
          >
            <ArrowLeft className="h-5 w-5" />
          </button>

          <section className="p-5">
            <h1 className="text-2xl font-black text-stone-950">{item.name}</h1>
            <p className="mt-2 text-xl font-extrabold text-primary">
              {formatCurrency(item.price)}
              {item.taxRate > 0 && <span className="ml-2 text-xs font-semibold text-stone-500">{t("menu.taxRate", { rate: item.taxRate })}</span>}
            </p>
            <p className="mt-3 text-sm leading-6 text-stone-600">{item.description}</p>
            {item.ingredients.length > 0 && (
              <p className="mt-3 text-sm text-stone-600"><strong>{t("menu.whatsInside")}:</strong> {item.ingredients.join(", ")}</p>
            )}
            <button
              type="button"
              onClick={() => cart.addToCart(item)}
              disabled={item.isSoldOut}
              className="mt-6 h-12 w-full rounded-full bg-primary text-sm font-extrabold text-white disabled:bg-stone-300"
            >
              {item.isSoldOut ? t("menu.soldOut") : t("cart.addToOrder")}
            </button>
          </section>
        </main>
      )}
    </HomeShell>
  );
}
