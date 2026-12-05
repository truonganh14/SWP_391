import { Plus, ReceiptText, ShoppingBasket } from "lucide-react";
import { type KeyboardEvent, type MouseEvent } from "react";
import { useTranslation } from "react-i18next";
import { type To, useNavigate } from "react-router-dom";

import type { MenuItem } from "../../types/menu.type";
import { formatCurrency } from "../../utils/order.utils";
import { DISH_IMAGE_FALLBACK } from "../../constants/menu.constants";
import { getCategoryLabel } from "@/i18n/menuLabels";

interface MenuItemCardProps {
  item: MenuItem;
  detailTarget: To;
  onAddToCart: (item: MenuItem) => void;
}

export default function MenuItemCard({
  item,
  detailTarget,
  onAddToCart,
}: MenuItemCardProps) {
  const navigate = useNavigate();
  const { t } = useTranslation();
  const soldOut = Boolean(item.isSoldOut);
  const visibleTags = item.tags.slice(0, 2);
  const visibleIngredients = item.ingredients.slice(0, 2);
  const openDetails = () => navigate(detailTarget);
  const handleKeyDown = (event: KeyboardEvent<HTMLElement>) => {
    if (event.key === "Enter" || event.key === " ") {
      event.preventDefault();
      openDetails();
    }
  };
  const handleAddToCart = (event: MouseEvent<HTMLButtonElement>) => {
    event.stopPropagation();
    if (soldOut) return;
    onAddToCart(item);
  };

  return (
    <article
      role="link"
      tabIndex={0}
      onClick={openDetails}
      onKeyDown={handleKeyDown}
      aria-label={t("menu.viewDetailsFor", { name: item.name })}
      className="group relative overflow-hidden grid cursor-pointer grid-cols-[96px_1fr_auto] items-center gap-3 rounded-[14px] border border-border/70 bg-card px-3 py-3 shadow-[0_10px_28px_rgba(28,25,23,0.06)] transition duration-300 hover:-translate-y-0.5 hover:border-primary/20 hover:shadow-[0_16px_34px_rgba(71,38,20,0.10)] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary"
    >
      <div className="relative h-24 w-24 overflow-hidden rounded-[8px] bg-stone-100">
        <img
          src={item.image}
          alt={item.name}
          onError={(event) => { event.currentTarget.onerror = null; event.currentTarget.src = DISH_IMAGE_FALLBACK; }}
          className={`h-full w-full object-cover transition duration-500 group-hover:scale-105 ${soldOut ? "opacity-55 grayscale" : ""}`}
        />
        {soldOut && (
          <span className="absolute inset-x-1 bottom-1 rounded bg-stone-950/85 px-1.5 py-0.5 text-center text-[9px] font-extrabold uppercase tracking-wide text-white">
            {t("menu.soldOut")}
          </span>
        )}
      </div>

      <div className="absolute -left-6 top-3 -rotate-45 truncate bg-primary px-3 py-1 text-[10px] font-extrabold text-white shadow-md w-24 text-center">
        {getCategoryLabel(t, item.category)}
      </div>

      <div className="min-w-0 self-stretch py-0.5">
        <div className="flex min-h-16 flex-col">
          <div className="flex flex-wrap items-center gap-1.5">
            <h3 className="line-clamp-2 text-[15px] font-extrabold leading-tight text-stone-950">
              {item.name}
            </h3>
            {soldOut && (
              <span className="shrink-0 rounded bg-stone-200 px-1.5 py-0.5 text-[9px] font-extrabold uppercase tracking-wide text-stone-600">
                {t("menu.soldOut")}
              </span>
            )}
          </div>

          <p className="mt-1 line-clamp-2 text-[11px] leading-[1.45] text-stone-500">
            {item.description}
          </p>

          <div className="mt-auto flex min-w-0 items-center gap-1.5 pt-2 text-[10px] font-semibold text-stone-500">
            {visibleIngredients.length > 0 ? (
              <>
                <ShoppingBasket className="h-3.5 w-3.5 shrink-0 text-primary" />
                <span className="truncate">{visibleIngredients.join(", ")}</span>
              </>
            ) : (
              <span>{t("menu.freshlyPrepared")}</span>
            )}
          </div>
        </div>

        {visibleTags.length > 0 && (
          <div className="mt-2 flex gap-1.5 overflow-hidden">
            {visibleTags.map((tag) => (
              <span
                key={tag}
                className="inline-flex h-5 max-w-[86px] items-center truncate rounded-full bg-app-soft px-2 text-[10px] font-bold text-primary"
              >
                  {getCategoryLabel(t, tag)}
                </span>
            ))}
          </div>
        )}
      </div>

      <div className="flex h-full shrink-0 flex-col items-end justify-between gap-2 py-0.5">
        <div className="text-right">
          <span className={`block text-[15px] font-extrabold leading-tight ${soldOut ? "text-stone-400" : "text-primary"}`}>
            {formatCurrency(item.price)}
          </span>
          {Boolean(item.taxRate) && (
            <span className="mt-1 flex items-center justify-end gap-1 text-[10px] font-bold text-stone-400">
              <ReceiptText className="h-3 w-3" />
              {item.taxRate}%
            </span>
          )}
        </div>

        <button
          type="button"
          onClick={handleAddToCart}
          disabled={soldOut}
          className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-full shadow-[0_8px_18px_rgba(162,58,4,0.22)] transition active:scale-[0.96] ${
            soldOut
              ? "cursor-not-allowed bg-stone-200 text-stone-400 shadow-none"
              : "bg-primary text-primary-foreground hover:bg-brand-deep"
          }`}
          aria-label={
            soldOut
              ? t("menu.soldOutCannotOrder", { name: item.name })
              : t("cart.addItemToOrder", { name: item.name })
          }
        >
          <Plus className="h-4.5 w-4.5" />
        </button>
      </div>
    </article>
  );
}
