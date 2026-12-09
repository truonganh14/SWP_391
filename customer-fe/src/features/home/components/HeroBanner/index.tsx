import { Heart, Plus, Share2 } from "lucide-react";
import { type KeyboardEvent, type MouseEvent } from "react";
import { useTranslation } from "react-i18next";
import { type To, useNavigate } from "react-router-dom";

import type { MenuItem } from "../../types/menu.type";
import { formatCurrency } from "../../utils/order.utils";
import { DISH_IMAGE_FALLBACK } from "../../constants/menu.constants";
import { getCategoryLabel } from "@/i18n/menuLabels";

interface HeroBannerProps {
  item: MenuItem;
  detailTarget: To;
  onAddToCart: (item: MenuItem) => void;
}

export default function HeroBanner({
  item,
  detailTarget,
  onAddToCart,
}: HeroBannerProps) {
  const navigate = useNavigate();
  const { t } = useTranslation();
  const soldOut = Boolean(item.isSoldOut);
  const highlight = item.tags[0] || item.category;
  const openDetails = () => navigate(detailTarget);
  const handleKeyDown = (event: KeyboardEvent<HTMLElement>) => {
    if (event.key === "Enter" || event.key === " ") {
      event.preventDefault();
      openDetails();
    }
  };
  const stopInteraction = (event: MouseEvent<HTMLButtonElement>) => {
    event.stopPropagation();
  };
  const handleAddToCart = (event: MouseEvent<HTMLButtonElement>) => {
    event.stopPropagation();
    if (soldOut) return;
    onAddToCart(item);
  };

  return (
    <section
      role="link"
      tabIndex={0}
      onClick={openDetails}
      onKeyDown={handleKeyDown}
      aria-label={t("menu.viewDetailsFor", { name: item.name })}
      className="group relative h-[320px] w-full cursor-pointer overflow-hidden bg-stone-950 focus-visible:outline-2 focus-visible:outline-offset-[-3px] focus-visible:outline-white"
    >
      <img
        src={item.image}
        alt={item.name}
        onError={(event) => { event.currentTarget.onerror = null; event.currentTarget.src = DISH_IMAGE_FALLBACK; }}
        className={`h-full w-full object-cover transition duration-700 group-hover:scale-[1.025] ${soldOut ? "opacity-70 grayscale" : ""}`}
      />

      <div className="absolute inset-0 bg-linear-to-t from-stone-950 via-stone-950/70 to-stone-950/10" />

      <div className="absolute right-4 top-4 flex gap-2">
        <button
          type="button"
          onClick={stopInteraction}
          className="flex h-9 w-9 items-center justify-center rounded-full bg-white/16 text-white backdrop-blur transition active:scale-[0.98]"
          aria-label={t("menu.favoriteItem")}
        >
          <Heart className="h-4 w-4" />
        </button>
        <button
          type="button"
          onClick={stopInteraction}
          className="flex h-9 w-9 items-center justify-center rounded-full bg-white/16 text-white backdrop-blur transition active:scale-[0.98]"
          aria-label={t("menu.shareItem")}
        >
          <Share2 className="h-4 w-4" />
        </button>
      </div>

      <div className="absolute inset-x-0 bottom-0 flex flex-col items-start px-4 pb-4 text-white">
        <div className="flex flex-wrap items-center gap-2">
          <span className="rounded-full bg-primary px-3 py-2 text-[10px] font-bold leading-none text-primary-foreground shadow-md">
            {t("menu.featuredDaily")}
          </span>
          {soldOut && (
            <span className="rounded-full bg-white px-3 py-2 text-[10px] font-extrabold leading-none uppercase tracking-wide text-stone-900 shadow-md">
              {t("menu.soldOut")}
            </span>
          )}
          {highlight && (
            <span className="inline-flex items-center gap-1 rounded-full bg-white/15 px-3 py-2 text-[10px] font-bold text-white backdrop-blur">
              {getCategoryLabel(t, highlight)}
            </span>
          )}
        </div>

        <h2 className="mt-2 max-w-[340px] text-[24px] font-extrabold leading-[1.08]">
          {item.name}
        </h2>

        <p className="mt-2 line-clamp-2 max-w-[340px] text-[12px] leading-normal text-stone-200">
          {item.description}
        </p>

        <div className="mt-4 flex w-full items-center justify-between gap-4">
          <span className="text-2xl font-extrabold leading-none">
            {formatCurrency(item.price)}
          </span>
          <button
            type="button"
            onClick={handleAddToCart}
            disabled={soldOut}
            className={`flex h-10 items-center justify-center gap-2 rounded-full px-4 text-[12px] font-extrabold shadow-lg shadow-black/15 transition active:scale-[0.98] ${
              soldOut
                ? "cursor-not-allowed bg-white/40 text-white/70"
                : "bg-white text-primary"
            }`}
          >
            {soldOut ? (
              t("menu.soldOut")
            ) : (
              <>
                <Plus className="h-3.5 w-3.5" />
                {t("cart.addToOrder")}
              </>
            )}
          </button>
        </div>
      </div>
    </section>
  );
}
