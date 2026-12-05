import { SlidersHorizontal } from "lucide-react";
import { useTranslation } from "react-i18next";

import type { MenuCategory } from "../../types/menu.type";
import { getCategoryLabel } from "@/i18n/menuLabels";

interface CategorySliderProps {
  categories: MenuCategory[];
  selectedCategory: string;
  onSelectCategory: (category: string) => void;
  isFilterOpen?: boolean;
  onToggleFilters?: () => void;
}

export default function CategorySlider({
  categories,
  selectedCategory,
  onSelectCategory,
  isFilterOpen = false,
  onToggleFilters,
}: CategorySliderProps) {
  const { t } = useTranslation();

  return (
    <div className="flex w-full items-center gap-3 bg-app-surface/95 px-4 pt-4 backdrop-blur">
      <div className="flex min-w-0 flex-1 gap-2.5 overflow-x-auto pr-1 scrollbar-none">
        {categories.map((category) => {
          const isActive = selectedCategory === category.id;
          const buttonClassName = isActive
            ? "bg-primary text-primary-foreground shadow-md shadow-primary/10"
            : "bg-white text-stone-600 ring-1 ring-border/70";

          return (
            <button
              key={category.id}
              type="button"
              onClick={() => onSelectCategory(category.id)}
              className={"h-10 shrink-0 rounded-full px-5 text-sm font-extrabold transition active:scale-[0.98] " + buttonClassName}
            >
              {getCategoryLabel(t, category.label)}
            </button>
          );
        })}
      </div>

      {onToggleFilters && (
        <button
          type="button"
          onClick={onToggleFilters}
          className={
            "flex h-10 w-10 shrink-0 items-center justify-center rounded-full shadow-sm transition active:scale-[0.96] " +
            (isFilterOpen
              ? "bg-primary text-primary-foreground shadow-primary/15"
              : "bg-white text-primary ring-1 ring-border/70")
          }
          aria-label={t("filters.open")}
        >
          <SlidersHorizontal className="h-4.5 w-4.5" />
        </button>
      )}
    </div>
  );
}
