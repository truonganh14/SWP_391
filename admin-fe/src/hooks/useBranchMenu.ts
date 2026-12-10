import { useCallback, useEffect, useEffectEvent, useRef, useState } from "react";
import { io } from "socket.io-client";
import { MenuApiError, menuService, menuSocketUrl } from "../services/menuService";
import type { BranchMenuFilter, BranchMenuItemView, MenuCategory } from "../services/menuService";

interface UseBranchMenuParams {
  token: string;
  branchId: string;
  includeCategories?: boolean;
  onExpired?: () => void;
  onNotice?: (message: string) => void;
}

export function useBranchMenu({ token, branchId, includeCategories = true, onExpired, onNotice }: UseBranchMenuParams) {
  const [categories, setCategories] = useState<MenuCategory[]>([]);
  const [items, setItems] = useState<BranchMenuItemView[]>([]);
  const [filter, setFilter] = useState<BranchMenuFilter>({ search: "", categoryId: "", isVegetarian: "" });
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [error, setError] = useState("");
  const activeLoad = useRef<AbortController | null>(null);
  const categoryScope = useRef<{ token: string; branchId: string } | null>(null);
  const mutating = useRef(false);
  const localMutationEvent = useRef<{ menuItemId: string; received: boolean } | null>(null);

  const handleError = useCallback((err: unknown) => {
    if (err instanceof DOMException && err.name === "AbortError") return;
    if (err instanceof MenuApiError && err.status === 401) {
      onExpired?.();
      return;
    }
    setError(err instanceof Error ? err.message : "Không thể tải thực đơn chi nhánh.");
  }, [onExpired]);

  const loadData = useCallback(async (refreshCategories = false) => {
    activeLoad.current?.abort();
    const needsCategories = categoryScope.current?.token !== token || categoryScope.current?.branchId !== branchId;
    const reloadCategories = includeCategories && (needsCategories || refreshCategories);
    if (reloadCategories) categoryScope.current = null;
    if (needsCategories) setCategories([]);
    if (!branchId) {
      setItems([]);
      setLoading(false);
      return;
    }
    const controller = new AbortController();
    activeLoad.current = controller;
    const { signal } = controller;
    setLoading(true);
    try {
      const [cats, branchItems] = await Promise.all([
        reloadCategories ? menuService.listCategories(token, signal) : undefined,
        menuService.listBranchMenu(token, branchId, filter, signal),
      ]);
      if (signal.aborted) return;
      if (cats) {
        setCategories(cats);
        categoryScope.current = { token, branchId };
      }
      setItems(branchItems);
    } catch (err) {
      if (!signal.aborted) handleError(err);
    } finally {
      if (!signal.aborted) setLoading(false);
    }
  }, [branchId, filter, handleError, includeCategories, token]);

  useEffect(() => {
    setItems([]);
    void loadData();
    return () => activeLoad.current?.abort();
  }, [loadData]);

  const onSoldOut = useEffectEvent((payload?: { branchId?: string; defaultMenuItemId?: string }) => {
    if (!payload?.branchId || payload.branchId === branchId) {
      const mutationEvent = localMutationEvent.current;
      if (mutationEvent && payload?.defaultMenuItemId === mutationEvent.menuItemId) {
        mutationEvent.received = true;
        return;
      }
      void loadData();
    }
  });

  // Realtime KDS / Branch sold-out synchronization (khop SocketEvents.MENU_ITEM_SOLD_OUT)
  useEffect(() => {
    if (!token || !branchId) return;
    const socket = io(menuSocketUrl, { auth: { token } });
    socket.on("menuItem:soldOut", onSoldOut);
    return () => {
      socket.disconnect();
    };
  }, [branchId, token]);

  const runMutation = async (menuItemId: string, action: () => Promise<void>, successMessage: string) => {
    if (mutating.current) return false;
    mutating.current = true;
    const event = { menuItemId, received: false };
    localMutationEvent.current = event;
    setBusyId(menuItemId);
    setError("");
    try {
      await action();
      await loadData();
      onNotice?.(successMessage);
      return true;
    } catch (err) {
      if (event.received) await loadData();
      handleError(err);
      return false;
    } finally {
      if (localMutationEvent.current === event) localMutationEvent.current = null;
      mutating.current = false;
      setBusyId(null);
    }
  };

  const updatePrice = (menuItemId: string, customPrice: number) =>
    runMutation(
      menuItemId,
      () => menuService.updateBranchPrice(token, branchId, menuItemId, customPrice),
      "Đã cập nhật giá riêng cho chi nhánh.",
    );

  const resetPrice = (menuItemId: string) =>
    runMutation(
      menuItemId,
      () => menuService.resetBranchPrice(token, branchId, menuItemId),
      "Đã khôi phục về giá gốc toàn chuỗi.",
    );

  const toggleHidden = (item: BranchMenuItemView) =>
    runMutation(
      item._id,
      () => menuService.updateBranchHidden(token, branchId, item._id, !item.hidden),
      item.hidden ? `Đã hiển thị lại "${item.name}".` : `Đã ẩn "${item.name}" tại chi nhánh.`,
    );

  const toggleSoldOut = (item: BranchMenuItemView) =>
    runMutation(
      item._id,
      () => menuService.updateBranchSoldOut(token, branchId, item._id, !item.isSoldOut),
      item.isSoldOut ? `Đã mở bán lại "${item.name}".` : `Đã báo hết món "${item.name}" trong ngày.`,
    );

  return {
    categories,
    items,
    filter,
    setFilter,
    loading,
    busyId,
    error,
    clearError: () => setError(""),
    refresh: () => void loadData(true),
    assignItem: (menuItemId: string, price: number) => runMutation(
      menuItemId,
      () => menuService.assignBranchItem(token, branchId, menuItemId, price),
      "Đã thêm món vào menu chi nhánh.",
    ),
    updatePrice,
    resetPrice,
    toggleHidden,
    toggleSoldOut,
  };
}
