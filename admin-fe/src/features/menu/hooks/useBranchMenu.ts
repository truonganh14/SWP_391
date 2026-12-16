import { useCallback, useEffect, useRef, useState } from "react";
import { io } from "socket.io-client";
import { MenuApiError, menuService, menuSocketUrl } from "../menuService";
import type { BranchMenuFilter, BranchMenuItemView, BranchMenuQuotaPayload, MenuCategory } from "../types";

interface UseBranchMenuParams {
  token: string;
  branchId: string;
  onExpired?: () => void;
  onNotice?: (message: string) => void;
}

export function useBranchMenu({ token, branchId, onExpired, onNotice }: UseBranchMenuParams) {
  const [categories, setCategories] = useState<MenuCategory[]>([]);
  const [items, setItems] = useState<BranchMenuItemView[]>([]);
  const [filter, setFilter] = useState<BranchMenuFilter>({ search: "", categoryId: "", isVegetarian: "" });
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [error, setError] = useState("");
  const onExpiredRef = useRef(onExpired);
  onExpiredRef.current = onExpired;

  const handleError = useCallback((err: unknown) => {
    if (err instanceof DOMException && err.name === "AbortError") return;
    if (err instanceof MenuApiError && err.status === 401) {
      onExpiredRef.current?.();
      return;
    }
    setError(err instanceof Error ? err.message : "Không thể tải thực đơn chi nhánh.");
  }, []);

  const loadCategories = useCallback(async (signal?: AbortSignal) => {
    try {
      const cats = await menuService.listCategories(token, signal);
      setCategories(cats);
    } catch (err) {
      handleError(err);
    }
  }, [handleError, token]);

  const loadItems = useCallback(async (signal?: AbortSignal) => {
    if (!branchId) {
      setItems([]);
      setLoading(false);
      return;
    }
    setLoading(true);
    setError("");
    try {
      const branchItems = await menuService.listBranchMenu(token, branchId, filter, signal);
      setItems(branchItems);
    } catch (err) {
      handleError(err);
    } finally {
      if (!signal?.aborted) setLoading(false);
    }
  }, [branchId, filter, handleError, token]);

  const loadItemsRef = useRef(loadItems);
  loadItemsRef.current = loadItems;

  useEffect(() => {
    const controller = new AbortController();
    void loadCategories(controller.signal);
    return () => controller.abort();
  }, [loadCategories]);

  useEffect(() => {
    const controller = new AbortController();
    void loadItems(controller.signal);
    return () => controller.abort();
  }, [loadItems]);

  // Realtime KDS / Branch sold-out synchronization (stable socket per token + branchId)
  useEffect(() => {
    if (!token || !branchId) return;
    const socket = io(menuSocketUrl, { auth: { token } });
    socket.on("menuItem:soldOut", (payload?: { branchId?: string }) => {
      if (!payload?.branchId || payload.branchId === branchId) {
        void loadItemsRef.current();
      }
    });
    return () => {
      socket.disconnect();
    };
  }, [branchId, token]);

  const runMutation = async (menuItemId: string, action: () => Promise<void>, successMessage: string) => {
    setBusyId(menuItemId);
    setError("");
    try {
      await action();
      await loadItems();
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

  const updateQuota = (menuItemId: string, payload: BranchMenuQuotaPayload) =>
    runMutation(
      menuItemId,
      () => menuService.updateBranchQuota(token, branchId, menuItemId, payload),
      "Đã cập nhật định mức suất bán (ngày/tuần/tháng).",
    );

  const refresh = () => {
    void Promise.all([loadCategories(), loadItems()]);
  };

  return {
    categories,
    items,
    filter,
    setFilter,
    loading,
    busyId,
    error,
    clearError: () => setError(""),
    refresh,
    updatePrice,
    resetPrice,
    toggleHidden,
    toggleSoldOut,
    updateQuota,
  };
}
