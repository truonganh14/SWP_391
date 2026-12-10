import { useCallback, useEffect, useLayoutEffect, useRef, useState } from "react";
import { MenuApiError, menuService } from "../services/menuService";
import type {
  DefaultMenuFilter,
  DefaultMenuItem,
  DefaultMenuPayload,
  MenuCategory,
  MenuPagination,
} from "../services/menuService";

interface UseMenuManagementParams {
  token: string;
  onExpired: () => void;
  onNotice: (message: string) => void;
}

export function useMenuManagement({ token, onExpired, onNotice }: UseMenuManagementParams) {
  const [categories, setCategories] = useState<MenuCategory[]>([]);
  const [items, setItems] = useState<DefaultMenuItem[]>([]);
  const [pagination, setPagination] = useState<MenuPagination>({ page: 1, limit: 20, total: 0, totalPages: 1 });
  const [filter, setFilter] = useState<DefaultMenuFilter>({
    search: "",
    categoryId: "",
    isActive: "",
    isVegetarian: "",
    page: 1,
    limit: 20,
  });
  const filterRef = useRef(filter);
  const observedFilter = useRef(filter);
  const skipFilterReload = useRef(false);
  useLayoutEffect(() => {
    filterRef.current = filter;
  }, [filter]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const handleError = useCallback((err: unknown) => {
    if (err instanceof DOMException && err.name === "AbortError") return;
    if (err instanceof MenuApiError && err.status === 401) {
      onExpired();
      return;
    }
    setError(err instanceof Error ? err.message : "Không thể tải dữ liệu thực đơn.");
  }, [onExpired]);

  const loadCategories = useCallback(async (signal?: AbortSignal) => {
    const list = await menuService.listCategories(token, signal);
    setCategories(list);
  }, [token]);

  const loadItems = useCallback(async (nextFilter: DefaultMenuFilter, signal?: AbortSignal) => {
    const result = await menuService.listDefaultMenuItems(token, nextFilter, signal);
    setItems(result.items);
    setPagination(result.pagination);
  }, [token]);

  const refreshAll = useCallback(async (signal?: AbortSignal) => {
    setLoading(true);
    setError("");
    try {
      await Promise.all([loadCategories(signal), loadItems(filterRef.current, signal)]);
    } catch (err) {
      handleError(err);
    } finally {
      if (!signal?.aborted) setLoading(false);
    }
  }, [handleError, loadCategories, loadItems]);

  useEffect(() => {
    if (observedFilter.current === filter) return;
    observedFilter.current = filter;
    if (skipFilterReload.current) {
      skipFilterReload.current = false;
      return;
    }
    const controller = new AbortController();
    setLoading(true);
    setError("");
    void loadItems(filter, controller.signal).catch(handleError).finally(() => {
      if (!controller.signal.aborted) setLoading(false);
    });
    return () => controller.abort();
  }, [filter, handleError, loadItems]);

  useEffect(() => {
    const controller = new AbortController();
    void refreshAll(controller.signal);
    return () => controller.abort();
  }, [refreshAll]);

  const runAction = async (
    action: () => Promise<void>,
    successMessage: string,
    filterAfterSuccess?: (current: DefaultMenuFilter) => DefaultMenuFilter,
  ) => {
    setBusy(true);
    setError("");
    try {
      await action();
      const refreshFilter = filterAfterSuccess?.(filterRef.current);
      if (refreshFilter) {
        filterRef.current = refreshFilter;
        skipFilterReload.current = true;
        setFilter(refreshFilter);
      }
      await Promise.all([loadCategories(), loadItems(refreshFilter ?? filterRef.current)]);
      onNotice(successMessage);
      return true;
    } catch (err) {
      handleError(err);
      return false;
    } finally {
      setBusy(false);
    }
  };

  const createCategory = (name: string) =>
    runAction(async () => {
      await menuService.createCategory(token, { name: name.trim(), isActive: true });
    }, "Đã thêm danh mục mới.");

  const updateCategory = (id: string, name: string) =>
    runAction(async () => {
      await menuService.updateCategory(token, id, { name: name.trim() });
    }, "Đã cập nhật tên danh mục.");

  const toggleCategoryActive = (cat: MenuCategory) =>
    runAction(async () => {
      await menuService.setCategoryActive(token, cat._id, !cat.isActive);
    }, cat.isActive ? "Đã tạm ẩn danh mục." : "Đã kích hoạt danh mục.");

  const deleteCategory = (id: string) =>
    runAction(async () => {
      await menuService.deleteCategory(token, id);
    }, "Đã xóa danh mục.", (current) => current.categoryId === id
      ? { ...current, categoryId: "", page: 1 }
      : { ...current });

  const createMenuItem = (payload: DefaultMenuPayload) =>
    runAction(async () => {
      await menuService.createDefaultMenuItem(token, payload);
    }, "Đã thêm món ăn mới.");

  const updateMenuItem = (id: string, payload: DefaultMenuPayload) =>
    runAction(async () => {
      await menuService.updateDefaultMenuItem(token, id, {
        ...payload,
        clearCustomTaxRate: payload.customTaxRate === null,
      });
    }, "Đã cập nhật thông tin món ăn.");

  const toggleMenuItemActive = (item: DefaultMenuItem) =>
    runAction(async () => {
      await menuService.setDefaultMenuItemActive(token, item._id, !item.isActive);
    }, item.isActive ? "Đã ngưng bán món ăn." : "Đã mở bán lại món ăn.");

  const deleteMenuItem = (id: string) =>
    runAction(async () => {
      await menuService.deleteDefaultMenuItem(token, id);
    }, "Đã xóa món ăn.");

  const deleteManyMenuItems = (ids: string[]) =>
    runAction(async () => {
      await menuService.deleteDefaultMenuItems(token, ids);
    }, `Đã xóa ${ids.length} món ăn.`);

  return {
    categories,
    items,
    pagination,
    filter,
    setFilter,
    loading,
    busy,
    error,
    clearError: () => setError(""),
    refreshAll,
    createCategory,
    updateCategory,
    toggleCategoryActive,
    deleteCategory,
    createMenuItem,
    updateMenuItem,
    toggleMenuItemActive,
    deleteMenuItem,
    deleteManyMenuItems,
  };
}
