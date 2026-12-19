import { useCallback, useEffect, useMemo, useState } from "react";

import { useSocketContext } from "@/contexts/socket-ctx";
import { useSocketListener } from "@/hooks/useSocket";
import { CUSTOMER_SOCKET_EVENTS } from "../services/customer-socket.service";
import { getMenu } from "../services/menu.service";
import type { MenuItem } from "../types/menu.type";

/** Bo dau tieng Viet de go "pho" van ra "Phở". */
const normalize = (text: string) => text.normalize("NFD").replace(/\p{M}/gu, "").replace(/[đĐ]/g, "d").toLowerCase();

/** Thuc don cua chi nhanh: tai, tu tai lai khi co mon het / hien lai, tim theo ten va loc theo danh muc. */
export const useMenuCatalog = (restaurantId: string, branchId: string, enabled: boolean) => {
  const { isConnected } = useSocketContext();
  const scope = restaurantId + "/" + branchId;
  const [loaded, setLoaded] = useState<{ scope: string; items: MenuItem[] } | null>(null);
  const [revision, setRevision] = useState(0);
  const [search, setSearch] = useState("");
  const [category, setSelectedCategory] = useState("");
  const refresh = useCallback(() => setRevision((value) => value + 1), []);

  useEffect(() => {
    if (!enabled) return;
    let mounted = true;
    getMenu(restaurantId, branchId)
      .then((items) => { if (mounted) setLoaded({ scope, items }); })
      .catch((error) => {
        console.warn("Failed to load menu", error);
        // Loi mang khi tai lai: giu thuc don dang co.
        if (mounted) setLoaded((current) => (current?.scope === scope ? current : { scope, items: [] }));
      });
    return () => { mounted = false; };
  }, [restaurantId, branchId, scope, enabled, revision]);

  // AC3-2 / BR3-6 / BR6-2: mon het hoac bi an -> tai lai thuc don, khong can F5.
  useSocketListener<{ branchId?: string }>(CUSTOMER_SOCKET_EVENTS.menuItemSoldOut, (payload) => {
    if (!payload?.branchId || payload.branchId === branchId) refresh();
  });
  useSocketListener("connect", refresh);

  // Mat socket thi 15 giay tai lai 1 lan; quay lai trang cung tai lai.
  useEffect(() => {
    if (!enabled) return;
    window.addEventListener("focus", refresh);
    const timer = isConnected ? undefined : window.setInterval(() => {
      if (document.visibilityState === "visible" && navigator.onLine) refresh();
    }, 15000);
    return () => {
      window.removeEventListener("focus", refresh);
      window.clearInterval(timer);
    };
  }, [enabled, isConnected, refresh]);

  const ready = enabled && loaded?.scope === scope;
  const items = useMemo(() => (ready && loaded ? loaded.items : []), [ready, loaded]);
  const categories = useMemo(() => [
    { id: "", label: "" }, // "Tat ca"
    ...new Map(items.filter((item) => item.categoryId).map((item) => [item.categoryId, { id: item.categoryId, label: item.category }])).values(),
  ], [items]);
  // Danh muc dang chon vua het mon thi quay ve "Tat ca".
  const selectedCategory = categories.some((c) => c.id === category) ? category : "";

  return {
    items,
    loading: enabled && !ready,
    categories,
    selectedCategory,
    setSelectedCategory,
    search,
    setSearch,
    filteredItems: items.filter((item) => (!selectedCategory || item.categoryId === selectedCategory)
      && normalize(item.name).includes(normalize(search.trim()))),
    refresh,
  };
};
