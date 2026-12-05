import { useEffect, useMemo, useState } from "react";

import { getMenu } from "../services/menu.service";
import type { MenuFilters, MenuItem } from "../types/menu.type";
import { getFeaturedItem, getFilteredMenuItems, getMenuCategories, sortMenuItems } from "../utils/menu.utils";

export const DEFAULT_MENU_FILTERS: MenuFilters = {
  search: "",
  categoryId: "",
  isVegetarian: null,
  minPrice: "",
  maxPrice: "",
};

const sanitizePrice = (value: string) => value.replace(/[^0-9]/g, "");
const EMPTY_MENU_ITEMS: MenuItem[] = [];

export const useMenuCatalog = (restaurantId: string, branchId: string, enabled = true) => {
  const [items, setItems] = useState<MenuItem[]>([]);
  const [filteredItems, setFilteredItems] = useState<MenuItem[]>([]);
  const [loading, setLoading] = useState(false);
  const [filterLoading, setFilterLoading] = useState(false);
  const [filters, setFilters] = useState<MenuFilters>(DEFAULT_MENU_FILTERS);

  useEffect(() => {
    if (!enabled) return;

    let mounted = true;

    const fetchMenu = async () => {
      setLoading(true);
      const data = sortMenuItems(await getMenu(restaurantId, branchId));
      if (mounted) {
        setItems(data);
        setFilteredItems(data);
        setFilters(DEFAULT_MENU_FILTERS);
        setLoading(false);
      }
    };

    void fetchMenu();

    return () => {
      mounted = false;
    };
  }, [restaurantId, branchId, enabled]);

  useEffect(() => {
    if (!enabled || loading) return;
    let mounted = true;
    const requestTimer = window.setTimeout(() => {
      setFilterLoading(true);
      getMenu(restaurantId, branchId, filters)
        .then((data) => {
          if (mounted) setFilteredItems(sortMenuItems(data));
        })
        .finally(() => {
          if (mounted) setFilterLoading(false);
        });
    }, 320);

    return () => {
      mounted = false;
      window.clearTimeout(requestTimer);
    };
  }, [branchId, enabled, filters, loading, restaurantId]);

  const activeItems = enabled ? items : EMPTY_MENU_ITEMS;
  const activeFilteredItems = enabled ? filteredItems : EMPTY_MENU_ITEMS;
  const featuredItem = useMemo(() => getFeaturedItem(activeItems), [activeItems]);
  const categories = useMemo(() => getMenuCategories(activeItems), [activeItems]);
  const selectedCategory = enabled ? filters.categoryId || "All" : "All";

  const setSearch = (search: string) => {
    setFilters((current) => ({ ...current, search }));
  };

  const setSelectedCategory = (categoryId: string) => {
    setFilters((current) => ({ ...current, categoryId: categoryId === "All" ? "" : categoryId }));
  };

  const setVegetarianFilter = (isVegetarian: boolean | null) => {
    setFilters((current) => ({ ...current, isVegetarian }));
  };

  const setPriceFilter = (field: "minPrice" | "maxPrice", value: string) => {
    setFilters((current) => ({ ...current, [field]: sanitizePrice(value) }));
  };

  const resetFilters = () => setFilters(DEFAULT_MENU_FILTERS);

  return {
    items: activeItems,
    loading: enabled ? loading : false,
    filterLoading: enabled ? filterLoading : false,
    featuredItem,
    categories,
    selectedCategory,
    filteredItems: enabled ? getFilteredMenuItems(activeFilteredItems, "All") : [],
    filters,
    setSearch,
    setSelectedCategory,
    setVegetarianFilter,
    setPriceFilter,
    resetFilters,
  };
};
