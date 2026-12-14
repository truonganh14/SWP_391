import { useCallback, useEffect, useState } from "react";
import { io } from "socket.io-client";
import { MenuApiError, menuService, menuSocketUrl } from "../menuService";
import type { BranchMenuFilter, BranchMenuItemView, DefaultMenuItem, MenuCategory } from "../menuService";

interface UseBranchMenuParams {
  token: string;
  branchId: string;
  onExpired?: () => void;
  onNotice?: (message: string) => void;
}

export function useBranchMenu({ token, branchId, onExpired, onNotice }: UseBranchMenuParams) {
  const [categories, setCategories] = useState<MenuCategory[]>([]);
  const [items, setItems] = useState<BranchMenuItemView[]>([]);
  const [unassignedItems, setUnassignedItems] = useState<DefaultMenuItem[]>([]);
  const [filter, setFilter] = useState<BranchMenuFilter>({ search: "", categoryId: "", isVegetarian: "" });
  const [loading, setLoading] = useState(true);
  const [unassignedLoading, setUnassignedLoading] = useState(false);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [error, setError] = useState("");

  const handleError = useCallback((err: unknown) => {
    if (err instanceof DOMException && err.name === "AbortError") return;
    if (err instanceof DOMException && err.name === "TimeoutError") {
      setError("Yêu cầu menu quá thời gian chờ. Vui lòng thử lại.");
      return;
    }
    if (err instanceof MenuApiError && err.status === 401) {
      onExpired?.();
      return;
    }
    setError(err instanceof Error ? err.message : "Không thể tải thực đơn chi nhánh.");
  }, [onExpired]);

  const loadData = useCallback(async (signal?: AbortSignal) => {
    if (!branchId) {
      setItems([]);
      setLoading(false);
      return;
    }
    setLoading(true);
    setError("");
    try {
      const [cats, branchItems] = await Promise.all([
        menuService.listCategories(token, signal),
        menuService.listBranchMenu(token, branchId, filter, signal),
      ]);
      setCategories(cats);
      setItems(branchItems);
    } catch (err) {
      handleError(err);
    } finally {
      if (!signal?.aborted) setLoading(false);
    }
  }, [branchId, filter, handleError, token]);

  const loadUnassignedItems = useCallback(async () => {
    if (!branchId) return;
    setUnassignedLoading(true);
    setError("");
    try {
      setUnassignedItems(await menuService.listUnassignedBranchMenu(token, branchId));
    } catch (err) {
      handleError(err);
    } finally {
      setUnassignedLoading(false);
    }
  }, [branchId, handleError, token]);

  useEffect(() => {
    const controller = new AbortController();
    void loadData(controller.signal);
    return () => controller.abort();
  }, [loadData]);

  // Realtime KDS / Branch sold-out synchronization (khop SocketEvents.MENU_ITEM_SOLD_OUT)
  useEffect(() => {
    if (!token || !branchId) return;
    const socket = io(menuSocketUrl, { auth: { token } });
    socket.on("menuItem:soldOut", (payload?: { branchId?: string }) => {
      if (!payload?.branchId || payload.branchId === branchId) {
        void loadData();
      }
    });
    return () => {
      socket.disconnect();
    };
  }, [branchId, loadData, token]);

  const runMutation = async (menuItemId: string, action: () => Promise<void>, successMessage: string) => {
    setBusyId(menuItemId);
    setError("");
    try {
      await action();
      await loadData();
      onNotice?.(successMessage);
      return true;
    } catch (err) {
      handleError(err);
      return false;
    } finally {
      setBusyId(null);
    }
  };

  const updatePrice = (menuItemId: string, customPrice: number) =>
    runMutation(
      menuItemId,
      () => menuService.updateBranchPrice(token, branchId, menuItemId, customPrice),
      "Đã cập nhật giá riêng cho chi nhánh.",
    );

  const assignItem = async (menuItemId: string, customPrice: number) => {
    const ok = await runMutation(
      menuItemId,
      () => menuService.assignBranchMenuItem(token, branchId, menuItemId, customPrice),
      "Đã thêm món vào menu chi nhánh.",
    );
    if (ok) await loadUnassignedItems();
    return ok;
  };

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
    unassignedItems,
    filter,
    setFilter,
    loading,
    unassignedLoading,
    busyId,
    error,
    clearError: () => setError(""),
    refresh: () => void loadData(),
    loadUnassignedItems,
    assignItem,
    updatePrice,
    resetPrice,
    toggleHidden,
    toggleSoldOut,
  };
}
