import { useCallback, useEffect, useMemo, useRef, useState } from "react";

import { useSocketListener } from "@/hooks/useSocket";
import { CUSTOMER_SOCKET_EVENTS } from "../services/customer-socket.service";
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

type MenuSoldOutSocketPayload = {
  branchId?: string;
};

export const useMenuCatalog = (restaurantId: string, branchId: string, enabled = true) => {
  const [items, setItems] = useState<MenuItem[]>([]);
  const [filteredItems, setFilteredItems] = useState<MenuItem[]>([]);
  const [loading, setLoading] = useState(false);
  const [filterLoading, setFilterLoading] = useState(false);
  const [filters, setFilters] = useState<MenuFilters>(DEFAULT_MENU_FILTERS);
  const filtersRef = useRef<MenuFilters>(filters);

  useEffect(() => {
    filtersRef.current = filters;
  }, [filters]);

  const reloadCatalog = useCallback(async () => {
    if (!enabled) return;
    const currentFilters = filtersRef.current;
    const [fullMenu, nextFiltered] = await Promise.all([
      getMenu(restaurantId, branchId),
      getMenu(restaurantId, branchId, currentFilters),
    ]);
    setItems(sortMenuItems(fullMenu));
    setFilteredItems(sortMenuItems(nextFiltered));
  }, [branchId, enabled, restaurantId]);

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

  // AC3-2 / BR3-6 / BR6-2: KDS or Manager marks sold-out/hidden -> reload customer menu via REST without F5.
  useSocketListener<MenuSoldOutSocketPayload>(CUSTOMER_SOCKET_EVENTS.menuItemSoldOut, (payload) => {
    if (!enabled) return;
    if (payload?.branchId && payload.branchId !== branchId) return;
    void reloadCatalog();
  });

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
