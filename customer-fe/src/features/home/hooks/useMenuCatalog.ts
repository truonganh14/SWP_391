import { useCallback, useEffect, useMemo, useState } from "react";

import { useSocketListener } from "@/hooks/useSocket";
import { useSocketContext } from "@/contexts/socket-ctx";
import { CUSTOMER_SOCKET_EVENTS } from "../services/customer-socket.service";
import { getMenu } from "../services/menu.service";
import type { MenuFilters, MenuItem } from "../types/menu.type";
import { getFilteredMenuItems, getMenuCategories, sortMenuItems } from "../utils/menu.utils";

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
  defaultMenuItemId?: string;
  hidden?: boolean;
};

export const useMenuCatalog = (restaurantId: string, branchId: string, enabled = true) => {
  const [items, setItems] = useState<MenuItem[]>([]);
  const [filteredItems, setFilteredItems] = useState<MenuItem[]>([]);
  const { isConnected } = useSocketContext();
  const scope = enabled ? restaurantId + "/" + branchId : "";
  const [catalogScope, setCatalogScope] = useState(scope);
  const [loading, setLoading] = useState(enabled);
  const [filterLoading, setFilterLoading] = useState(false);
  const [filters, setFilters] = useState<MenuFilters>(DEFAULT_MENU_FILTERS);
  const [revision, setRevision] = useState(0);
  const refresh = useCallback(() => setRevision((value) => value + 1), []);

  if (catalogScope !== scope) {
    setCatalogScope(scope);
    setItems([]);
    setFilteredItems([]);
    setLoading(enabled);
    setFilterLoading(false);
    setFilters(DEFAULT_MENU_FILTERS);
  }

  useEffect(() => {
    if (!enabled) return;

    let mounted = true;

    const fetchMenu = async () => {
      const data = sortMenuItems(await getMenu(restaurantId, branchId));
      if (mounted) {
        setItems(data);
        setLoading(false);
      }
    };

    void fetchMenu();

    return () => {
      mounted = false;
    };
  }, [restaurantId, branchId, enabled, revision]);

  // AC3-2 / BR3-6 / BR6-2: KDS or Manager marks sold-out/hidden -> reload customer menu via REST without F5.
  useSocketListener<MenuSoldOutSocketPayload>(CUSTOMER_SOCKET_EVENTS.menuItemSoldOut, (payload) => {
    if (!enabled) return;
    if (payload?.branchId && payload.branchId !== branchId) return;
    if (payload?.hidden && payload.defaultMenuItemId) {
      const keepVisible = (item: MenuItem) => item.id !== payload.defaultMenuItemId;
      setItems((current) => current.filter(keepVisible));
      setFilteredItems((current) => current.filter(keepVisible));
    }
    refresh();
  });

  useSocketListener("connect", refresh);

  useEffect(() => {
    if (!enabled || isConnected) return;
    const timer = window.setInterval(() => {
      if (document.visibilityState === "visible" && navigator.onLine) refresh();
    }, 15000);
    return () => window.clearInterval(timer);
  }, [enabled, isConnected, refresh]);

  useEffect(() => {
    if (!enabled) return;
    window.addEventListener("focus", refresh);
    return () => window.removeEventListener("focus", refresh);
  }, [enabled, refresh]);

  useEffect(() => {
    if (!enabled || loading || filters === DEFAULT_MENU_FILTERS) return;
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
  }, [branchId, enabled, filters, loading, restaurantId, revision]);

  const activeItems = enabled ? items : EMPTY_MENU_ITEMS;
  const activeFilteredItems = filters === DEFAULT_MENU_FILTERS ? activeItems : filteredItems;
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
    refresh,
    items: activeItems,
    loading: enabled ? loading : false,
    filterLoading: enabled && filters !== DEFAULT_MENU_FILTERS && filterLoading,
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
