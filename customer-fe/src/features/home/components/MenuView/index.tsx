import CategorySlider from "../CategorySlider";
import Header from "../../../../components/Header";
import HeroBanner from "../HeroBanner";
import MenuFilters from "../MenuFilters";
import MenuItemCard from "../MenuItemCard";
import { useLocation, useParams } from "react-router-dom";
import { useTranslation } from "react-i18next";

import URL from "@/constants/url";
import type { MenuCategory, MenuFilters as MenuFiltersValue, MenuItem } from "../../types/menu.type";
import AISuggestionBanner from "../AISuggestionBanner";
import type { Table } from "@/types/table.type";
import { useState } from "react";

interface MenuViewProps {
  table: Table;
  loading: boolean;
  filterLoading: boolean;
  featuredItem?: MenuItem;
  items: MenuItem[];
  categories: MenuCategory[];
  selectedCategory: string;
  filteredItems: MenuItem[];
  filters: MenuFiltersValue;
  onSelectCategory: (category: string) => void;
  onSearchChange: (search: string) => void;
  onVegetarianChange: (isVegetarian: boolean | null) => void;
  onPriceChange: (field: "minPrice" | "maxPrice", value: string) => void;
  onResetFilters: () => void;
  onAddToCart: (item: MenuItem) => void;
}

export default function MenuView({
  table,
  loading,
  filterLoading,
  featuredItem,
  items,
  categories,
  selectedCategory,
  filteredItems,
  filters,
  onSelectCategory,
  onSearchChange,
  onVegetarianChange,
  onPriceChange,
  onResetFilters,
  onAddToCart,
}: MenuViewProps) {
  const location = useLocation();
  const { t } = useTranslation();
  const [isFilterBoxOpen, setIsFilterBoxOpen] = useState(false);
  const { restaurantId, branchId } = useParams<{
    restaurantId?: string;
    branchId?: string;
  }>();
  const routeSearchParams = new URLSearchParams(location.search);
  if (restaurantId) routeSearchParams.set("restaurantId", restaurantId);
  if (branchId) routeSearchParams.set("branchId", branchId);
  routeSearchParams.set("roomId", table.roomId);
  routeSearchParams.set("tableId", table.tableId);
  const routeSearch = `?${routeSearchParams.toString()}`;
  const aiSuggestionTarget = { pathname: URL.AiSuggestion, search: routeSearch };
  const getItemDetailTarget = (itemId: string) => ({
    pathname: restaurantId && branchId
      ? `/customer/menu/${restaurantId}/${branchId}/item/${itemId}`
      : `/menu/${itemId}`,
    search: routeSearch,
  });

  const handleOpenFilterBox = () => {
    setIsFilterBoxOpen(!isFilterBoxOpen);
  };

  return (
    <>
      <Header table={table} />

      {loading ? (
        <div className="flex flex-1 flex-col items-center justify-center gap-3 py-20">
          <div className="h-8 w-8 animate-spin rounded-full border-4 border-primary border-t-transparent" />
          <span className="text-sm font-semibold text-stone-500">{t("menu.loading")}</span>
        </div>
      ) : (
        <main className="flex flex-1 flex-col mt-16">
          {featuredItem && (
            <HeroBanner
              item={featuredItem}
              detailTarget={getItemDetailTarget(featuredItem.id)}
              onAddToCart={onAddToCart}
            />
          )}

          <CategorySlider
            categories={categories}
            selectedCategory={selectedCategory}
            onSelectCategory={onSelectCategory}
            isFilterOpen={isFilterBoxOpen}
            onToggleFilters={handleOpenFilterBox}
          />

          {isFilterBoxOpen && (
            <MenuFilters
              items={items}
              filters={filters}
              filterLoading={filterLoading}
              onSearchChange={onSearchChange}
              onVegetarianChange={onVegetarianChange}
              onPriceChange={onPriceChange}
              onReset={onResetFilters}
            />
          )}

          <AISuggestionBanner aiSuggestionTarget={aiSuggestionTarget} />

          <section className="flex flex-col gap-3.5 px-4 pb-5 pt-5">
            <div className="flex items-end justify-between gap-4">
              <div>
                <p className="text-[11px] font-bold uppercase tracking-[0.16em] text-primary/70">
                  {t("menu.curated")}
                </p>
                <h2 className="mt-1 text-xl font-extrabold leading-tight text-stone-950">
                  {t("menu.foodMenu")}
                </h2>
              </div>
              <span className="rounded-full bg-white px-3 py-1 text-[11px] font-bold text-stone-500 ring-1 ring-border/70">
                {t("menu.itemCount", { count: filteredItems.length })}
              </span>
            </div>

            {filteredItems.map((item) => (
              <MenuItemCard
                key={item.id}
                item={item}
                detailTarget={getItemDetailTarget(item.id)}
                onAddToCart={onAddToCart}
              />
            ))}

            {filteredItems.length === 0 && (
              <div className="rounded-[8px] bg-card px-5 py-10 text-center text-sm font-medium text-stone-400 ring-1 ring-border/70">
                {t("menu.noItems")}
              </div>
            )}
          </section>
        </main>
      )}
    </>
  );
}
