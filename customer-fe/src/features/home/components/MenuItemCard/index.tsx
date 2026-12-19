import { Plus } from "lucide-react";
import { useTranslation } from "react-i18next";
import { Link, useLocation } from "react-router-dom";

import { DISH_IMAGE_FALLBACK } from "../../constants/menu.constants";
import { useHomeFeature } from "../../context/home-feature.context";
import type { MenuItem } from "../../types/menu.type";
import { getSessionSearch } from "../../utils/navigation.utils";
import { formatCurrency } from "../../utils/order.utils";

/** Mot mon trong thuc don: bam vao mon de xem chi tiet, bam "+" de them vao gio. */
export default function MenuItemCard({ item }: { item: MenuItem }) {
  const { t } = useTranslation();
  const location = useLocation();
  const { cart, session } = useHomeFeature();

  return (
    <article className={"flex items-center gap-3 rounded-[14px] border border-border/70 bg-card p-3 " + (item.isSoldOut ? "opacity-60" : "")}>
      <Link
        to={{
          pathname: `/customer/menu/${session.restaurantId}/${session.branchId}/item/${item.id}`,
          search: getSessionSearch(session, location.search),
        }}
        aria-label={t("menu.viewDetailsFor", { name: item.name })}
        className="flex min-w-0 flex-1 items-center gap-3"
      >
        <img
          src={item.image}
          alt={item.name}
          onError={(event) => { event.currentTarget.onerror = null; event.currentTarget.src = DISH_IMAGE_FALLBACK; }}
          className="h-20 w-20 shrink-0 rounded-[8px] object-cover"
        />
        <div className="min-w-0">
          <h3 className="line-clamp-2 text-[15px] font-extrabold leading-tight text-stone-950">{item.name}</h3>
          <p className="mt-1 line-clamp-1 text-[11px] text-stone-500">{item.description}</p>
          <p className="mt-1.5 text-[15px] font-extrabold text-primary">
            {item.isSoldOut ? t("menu.soldOut") : formatCurrency(item.price)}
          </p>
        </div>
      </Link>

      <button
        type="button"
        onClick={() => cart.addToCart(item)}
        disabled={item.isSoldOut}
        className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-primary text-primary-foreground active:scale-95 disabled:bg-stone-300"
        aria-label={t("cart.addItemToOrder", { name: item.name })}
      >
        <Plus className="h-5 w-5" />
      </button>
    </article>
  );
}
