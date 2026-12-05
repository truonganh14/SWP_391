import { Leaf, RotateCcw, Search, SlidersHorizontal } from "lucide-react";
import { useTranslation } from "react-i18next";

import type { MenuFilters as MenuFiltersValue, MenuItem } from "../../types/menu.type";
import { formatCurrency } from "../../utils/order.utils";

interface MenuFiltersProps {
  items: MenuItem[];
  filters: MenuFiltersValue;
  filterLoading: boolean;
  onSearchChange: (search: string) => void;
  onVegetarianChange: (isVegetarian: boolean | null) => void;
  onPriceChange: (field: "minPrice" | "maxPrice", value: string) => void;
  onReset: () => void;
}

const getPriceStep = (items: MenuItem[]) => {
  const highestPrice = Math.max(0, ...items.map((item) => item.price));
  return highestPrice >= 1000 ? 1000 : 1;
};

const getPriceLimit = (items: MenuItem[]) => {
  const step = getPriceStep(items);
  const highestPrice = Math.max(0, ...items.map((item) => item.price));
  return Math.max(step, Math.ceil(highestPrice / step) * step);
};

const toNumber = (value: string, fallback: number) => {
  if (!value.trim()) return fallback;

  const parsed = Number(value);
  return Number.isFinite(parsed) ? parsed : fallback;
};

export default function MenuFilters({
  items,
  filters,
  filterLoading,
  onSearchChange,
  onVegetarianChange,
  onPriceChange,
  onReset,
}: MenuFiltersProps) {
  const { t } = useTranslation();
  const priceStep = getPriceStep(items);
  const priceLimit = getPriceLimit(items);
  const selectedMin = Math.min(toNumber(filters.minPrice, 0), priceLimit);
  const selectedMax = Math.max(
    selectedMin,
    Math.min(toNumber(filters.maxPrice, priceLimit), priceLimit),
  );
  const minPercent = priceLimit > 0 ? (selectedMin / priceLimit) * 100 : 0;
  const maxPercent = priceLimit > 0 ? (selectedMax / priceLimit) * 100 : 100;
  const hasFilters = Boolean(
    filters.search.trim() ||
    filters.categoryId ||
    filters.isVegetarian !== null ||
    filters.minPrice ||
    filters.maxPrice,
  );

  const updateMinPrice = (value: string) => {
    const nextValue = Math.min(Number(value), selectedMax);
    onPriceChange("minPrice", nextValue <= 0 ? "" : String(nextValue));
  };

  const updateMaxPrice = (value: string) => {
    const nextValue = Math.max(Number(value), selectedMin);
    onPriceChange("maxPrice", nextValue >= priceLimit ? "" : String(nextValue));
  };

  return (
    <section className="px-4 pt-4 animate-in fade-in slide-in-from-top-2">
      <div className="rounded-[14px] border border-border/70 bg-white p-3.5 shadow-[0_12px_30px_rgba(28,25,23,0.06)]">
        <div className="flex items-center justify-between gap-3">
          <div className="flex min-w-0 items-center gap-2">
            <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-[8px] bg-app-soft text-primary">
              <SlidersHorizontal className="h-4.5 w-4.5" />
            </span>
            <div className="min-w-0">
              <h2 className="text-[14px] font-extrabold leading-tight text-stone-950">
                {t("filters.title")}
              </h2>
              <p className="mt-0.5 text-[10px] font-semibold text-stone-400">
                {t("filters.subtitle")}
              </p>
            </div>
          </div>

          <button
            type="button"
            onClick={onReset}
            disabled={!hasFilters}
            className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-app-muted text-stone-500 transition hover:text-primary active:scale-[0.96] disabled:cursor-not-allowed disabled:opacity-40"
            aria-label={t("filters.reset")}
          >
            <RotateCcw className="h-4 w-4" />
          </button>
        </div>

        <label className="relative mt-3 block">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-stone-400" />
          <input
            value={filters.search}
            onChange={(event) => onSearchChange(event.target.value)}
            placeholder={t("filters.searchPlaceholder")}
            className="h-11 w-full rounded-[8px] border border-border bg-app-surface pl-9 pr-3 text-sm font-semibold text-stone-900 outline-none transition placeholder:text-stone-400 focus:border-primary focus:bg-white focus:ring-2 focus:ring-primary/10"
          />
        </label>

        <div className="mt-3 grid gap-3 sm:grid-cols-[170px_1fr]">
          <div className="grid grid-cols-2 overflow-hidden rounded-[8px] border border-border bg-app-surface p-1">
            <button
              type="button"
              onClick={() => onVegetarianChange(null)}
              className={
                "h-9 rounded-[6px] text-xs font-extrabold transition " +
                (filters.isVegetarian === null
                  ? "bg-white text-primary shadow-sm"
                  : "text-stone-500")
              }
            >
              {t("common.all")}
            </button>
            <button
              type="button"
              onClick={() => onVegetarianChange(true)}
              className={
                "flex h-9 items-center justify-center gap-1.5 rounded-[6px] text-xs font-extrabold transition " +
                (filters.isVegetarian === true
                  ? "bg-primary text-white shadow-sm"
                  : "text-stone-500")
              }
            >
              <Leaf className="h-3.5 w-3.5" />
              {t("filters.vegetarian")}
            </button>
          </div>

          <div className="rounded-[8px] border border-border bg-app-surface px-4 py-3">
            <div className="flex items-center justify-between gap-3 text-[11px] font-extrabold text-stone-500">
              <span>{formatCurrency(selectedMin)}</span>
              <span className="text-primary">{formatCurrency(selectedMax)}</span>
            </div>

            <div className="relative mt-3 h-9">
              <div className="absolute left-0 right-0 top-1/2 h-2 -translate-y-1/2 rounded-full bg-app-muted" />
              <div
                className="absolute top-1/2 h-2 -translate-y-1/2 rounded-full bg-primary"
                style={{ left: `${minPercent}%`, right: `${100 - maxPercent}%` }}
              />
              <input
                type="range"
                min={0}
                max={priceLimit}
                step={priceStep}
                value={selectedMin}
                onChange={(event) => updateMinPrice(event.target.value)}
                className="price-range-input absolute inset-x-0 top-1/2 z-20 h-2 -translate-y-1/2 appearance-none bg-transparent"
                aria-label={t("filters.minPrice")}
              />
              <input
                type="range"
                min={0}
                max={priceLimit}
                step={priceStep}
                value={selectedMax}
                onChange={(event) => updateMaxPrice(event.target.value)}
                className="price-range-input absolute inset-x-0 top-1/2 z-30 h-2 -translate-y-1/2 appearance-none bg-transparent"
                aria-label={t("filters.maxPrice")}
              />
            </div>
          </div>
        </div>

        {filterLoading && (
          <div className="mt-3 h-1 overflow-hidden rounded-full bg-app-muted">
            <div className="h-full w-1/2 animate-pulse rounded-full bg-primary/70" />
          </div>
        )}
      </div>
    </section>
  );
}
