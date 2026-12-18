import { Leaf, Plus, RefreshCw, Search, UtensilsCrossed, X } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { useBranchDetail } from "@/features/branches/useBranchDetail";
import { BranchApiError, branchErrorMessage, branchService } from "@/features/branches/branch";
import BranchMenuTable from "./components/BranchMenuTable";
import { useBranchMenu } from "./hooks/useBranchMenu";
import { formatVnd } from "./menuService";
import "./menu.css";

export default function BranchMenuPage() {
  const { branch, branchId, token, onExpired, onNotice, updateBranchState } = useBranchDetail();
  const {
    categories,
    items,
    unassignedItems,
    filter,
    setFilter,
    loading,
    unassignedLoading,
    busyId,
    error,
    clearError,
    refresh,
    loadUnassignedItems,
    assignItem,
    updatePrice,
    resetPrice,
    toggleHidden,
    toggleSoldOut,
    updateQuota,
  } = useBranchMenu({
    token,
    branchId,
    onExpired,
    onNotice,
  });

  const [visibilityFilter, setVisibilityFilter] = useState<"all" | "visible" | "hidden">("all");
  const [addDialogOpen, setAddDialogOpen] = useState(false);
  const [candidateSearch, setCandidateSearch] = useState("");
  const [selectedCandidateIds, setSelectedCandidateIds] = useState<Set<string>>(new Set());
  const [autoSyncBusy, setAutoSyncBusy] = useState(false);
  const [autoSyncError, setAutoSyncError] = useState("");
  const autoSyncRequest = useRef<AbortController | null>(null);

  useEffect(() => () => autoSyncRequest.current?.abort(), []);

  const toggleAutoSync = async (enabled: boolean) => {
    autoSyncRequest.current?.abort();
    const controller = new AbortController();
    autoSyncRequest.current = controller;
    const previous = branch.autoAssignNewMenuItems === true;
    updateBranchState({ ...branch, autoAssignNewMenuItems: enabled });
    setAutoSyncBusy(true);
    setAutoSyncError("");
    try {
      const updated = await branchService.update(token, controller.signal, branchId,
        { autoAssignNewMenuItems: enabled });
      if (controller.signal.aborted) return;
      if (updated.autoAssignNewMenuItems !== enabled) {
        throw new BranchApiError(502, "BRANCH_AUTO_ASSIGN_NOT_PERSISTED");
      }
      updateBranchState(updated);
      onNotice(`Đã ${enabled ? "bật" : "tắt"} tự động thêm món mới vào thực đơn chi nhánh.`);
    } catch (failure) {
      if (controller.signal.aborted) return;
      updateBranchState({ ...branch, autoAssignNewMenuItems: previous });
      if (failure instanceof BranchApiError && failure.status === 401) onExpired();
      else setAutoSyncError(branchErrorMessage(failure));
    } finally {
      if (autoSyncRequest.current === controller) {
        autoSyncRequest.current = null;
        setAutoSyncBusy(false);
      }
    }
  };

  const getCandidateCategoryName = (item: (typeof unassignedItems)[number]) =>
    item.category?.name
      ?? categories.find((category) => category._id === item.categoryId || category.id === item.categoryId)?.name
      ?? "Chưa phân loại";

  const openAddDialog = () => {
    setCandidateSearch("");
    setSelectedCandidateIds(new Set());
    setAddDialogOpen(true);
    void loadUnassignedItems();
  };

  const submitAssignment = async () => {
    const selectedCandidates = unassignedItems.filter((candidate) => selectedCandidateIds.has(candidate._id));
    for (const candidate of selectedCandidates) {
      if (!(await assignItem(candidate._id, candidate.basePrice))) return;
      setSelectedCandidateIds((current) => {
        const next = new Set(current);
        next.delete(candidate._id);
        return next;
      });
    }
    setAddDialogOpen(false);
  };

  const availableCandidates = unassignedItems.filter((item) =>
    `${item.name} ${getCandidateCategoryName(item)}`.toLocaleLowerCase("vi").includes(candidateSearch.trim().toLocaleLowerCase("vi")),
  );

  const filteredItems = items.filter((item) => {
    if (visibilityFilter === "visible" && item.hidden) return false;
    if (visibilityFilter === "hidden" && !item.hidden) return false;
    return true;
  });

  return (
    <section className="surface bd-module-card menu-page branch-menu" aria-labelledby="bd-menu-title">
      <div className="bd-module-head">
        <div className="bd-module-title">
          <span className="branch-symbol"><UtensilsCrossed size={20} aria-hidden="true" /></span>
          <div>
            <h2 id="bd-menu-title">Thực đơn chi nhánh · {branch.name}</h2>
            <p>
              Tùy chỉnh giá bán riêng, ẩn/hiện món hoặc báo hết hàng trong ngày cho chi nhánh này.
            </p>
            <label className="branch-menu-auto-sync">
              <input type="checkbox" checked={branch.autoAssignNewMenuItems === true} disabled={autoSyncBusy}
                onChange={(event) => void toggleAutoSync(event.currentTarget.checked)} />
              <span>
                <strong>Tự động thêm món mới từ thực đơn gốc</strong>
                <small>Khi bật, món mới đang bán sẽ được thêm với giá gốc. Món đã có trước đó không được thêm tự động.</small>
              </span>
            </label>
            {autoSyncError && <p className="menu-alert" role="alert">{autoSyncError}</p>}
          </div>
        </div>
        <div className="menu-header-actions">
          <button type="button" className="button" disabled={loading || busyId !== null} onClick={refresh}>
            <RefreshCw size={15} aria-hidden="true" />
            Làm mới
          </button>
          <button type="button" className="button menu-primary" disabled={busyId !== null} onClick={openAddDialog}>
            <Plus size={16} aria-hidden="true" />
            Gán món vào chi nhánh
          </button>
        </div>
      </div>

      {error && (
        <div className="menu-alert" role="alert">
          <span>{error}</span>
          <button type="button" className="button button-small" onClick={clearError}>
            Đóng
          </button>
        </div>
      )}

      {addDialogOpen && (
        <div className="menu-dialog-backdrop" role="presentation" onMouseDown={(event) => {
          if (event.target === event.currentTarget && busyId === null) setAddDialogOpen(false);
        }}>
          <section
            className="surface menu-dialog"
            role="dialog"
            aria-modal="true"
            aria-labelledby="branch-menu-add-title"
            onKeyDown={(event) => {
              if (event.key === "Escape" && busyId === null) setAddDialogOpen(false);
            }}
          >
            <div className="menu-dialog-head">
              <h2 id="branch-menu-add-title">Gán món vào chi nhánh</h2>
              <button type="button" className="menu-icon-btn" disabled={busyId !== null} onClick={() => setAddDialogOpen(false)} aria-label="Đóng">
                <X size={16} />
              </button>
            </div>
            <p>Chọn món chưa được gán cho chi nhánh.</p>
            <div className="menu-search-wrap">
              <Search size={15} aria-hidden="true" />
              <input
                className="menu-input"
                type="search"
                autoFocus
                value={candidateSearch}
                onChange={(event) => setCandidateSearch(event.target.value)}
                placeholder="Tìm món trong menu gốc..."
                aria-label="Tìm món trong menu gốc"
              />
            </div>
            {unassignedLoading ? (
              <p className="menu-empty" role="status">Đang tải món chưa gán...</p>
            ) : availableCandidates.length === 0 ? (
              <p className="menu-empty">{unassignedItems.length === 0 ? "Tất cả món đang bán đã được gán cho chi nhánh." : "Không tìm thấy món phù hợp."}</p>
            ) : (
              <>
                <div className="branch-menu-selection-actions">
                  <span>Đã chọn {selectedCandidateIds.size}/{unassignedItems.length} món</span>
                  <button
                    type="button"
                    className="button button-small"
                    onClick={() => setSelectedCandidateIds((current) => {
                      const next = new Set(current);
                      if (availableCandidates.every((candidate) => current.has(candidate._id))) {
                        availableCandidates.forEach((candidate) => next.delete(candidate._id));
                      } else {
                        availableCandidates.forEach((candidate) => next.add(candidate._id));
                      }
                      return next;
                    })}
                  >
                    {availableCandidates.every((candidate) => selectedCandidateIds.has(candidate._id)) ? "Bỏ chọn tất cả" : "Chọn tất cả"}
                  </button>
                </div>
                <div className="branch-menu-candidates" aria-label="Chọn món cần thêm">
                  {availableCandidates.map((candidate) => (
                    <label className="branch-menu-option" key={candidate._id}>
                      <input
                        type="checkbox"
                        value={candidate._id}
                        checked={selectedCandidateIds.has(candidate._id)}
                        onChange={(event) => setSelectedCandidateIds((current) => {
                          const next = new Set(current);
                          if (event.target.checked) next.add(candidate._id);
                          else next.delete(candidate._id);
                          return next;
                        })}
                      />
                      <strong>{candidate.name}</strong>
                      <span>{getCandidateCategoryName(candidate)} · {formatVnd(candidate.basePrice)}</span>
                    </label>
                  ))}
                </div>
              </>
            )}
            <div className="menu-dialog-foot">
              <button type="button" className="button" disabled={busyId !== null} onClick={() => setAddDialogOpen(false)}>Hủy</button>
              <button type="button" className="button menu-primary" disabled={!selectedCandidateIds.size || busyId !== null || unassignedLoading} onClick={() => void submitAssignment()}>
                {busyId !== null ? "Đang thêm..." : `Thêm ${selectedCandidateIds.size} món vào chi nhánh`}
              </button>
            </div>
          </section>
        </div>
      )}

      <div className="branch-menu-toolbar">
        <div className="menu-search-wrap branch-menu-search">
          <Search size={15} aria-hidden="true" />
          <input
            className="menu-input"
            type="search"
            value={filter.search ?? ""}
            onChange={(e) => setFilter((prev) => ({ ...prev, search: e.target.value }))}
            placeholder="Tìm món ăn trong thực đơn chi nhánh..."
            aria-label="Tìm món ăn chi nhánh"
          />
        </div>

        <div className="branch-menu-filter-groups">
          <div className="branch-menu-filter-group" role="group" aria-label="Lọc trạng thái món">
            {([
              ["all", "Tất cả"],
              ["visible", "Đang hiển thị"],
              ["hidden", "Đang ẩn"],
            ] as const).map(([value, label]) => (
              <button
                key={value}
                type="button"
                className={`branch-menu-filter-button${visibilityFilter === value ? " is-selected" : ""}`}
                aria-pressed={visibilityFilter === value}
                onClick={() => setVisibilityFilter(value)}
              >
                {label}
              </button>
            ))}
          </div>

          <button
            type="button"
            className={`branch-menu-filter-button branch-menu-diet-button${filter.isVegetarian === "true" ? " is-selected" : ""}`}
            aria-pressed={filter.isVegetarian === "true"}
            onClick={() => setFilter((prev) => ({ ...prev, isVegetarian: prev.isVegetarian === "true" ? "" : "true" }))}
          >
            <Leaf size={16} aria-hidden="true" />
            Chay
          </button>

          <div className="branch-menu-filter-group branch-menu-category-group" role="group" aria-label="Lọc theo danh mục">
            <button
              type="button"
              className={`branch-menu-filter-button${!filter.categoryId ? " is-selected" : ""}`}
              aria-pressed={!filter.categoryId}
              onClick={() => setFilter((prev) => ({ ...prev, categoryId: "" }))}
            >
              Mọi danh mục
            </button>
            {categories.map((cat) => (
              <button
                key={cat._id}
                type="button"
                className={`branch-menu-filter-button${filter.categoryId === cat._id ? " is-selected" : ""}`}
                aria-pressed={filter.categoryId === cat._id}
                onClick={() => setFilter((prev) => ({ ...prev, categoryId: cat._id }))}
              >
                {cat.name}
              </button>
            ))}
          </div>
        </div>
      </div>

      {loading ? (
        <p className="menu-empty" role="status">Đang tải thực đơn chi nhánh...</p>
      ) : items.length === 0 ? (
        <p className="menu-empty">{filter.search || filter.categoryId || filter.isVegetarian ? "Không tìm thấy món ăn phù hợp." : "Chưa có món ăn nào áp dụng cho chi nhánh này."}</p>
      ) : filteredItems.length === 0 ? (
        <p className="menu-empty">Không có món nào ở trạng thái này.</p>
      ) : (
        <BranchMenuTable
          items={filteredItems}
          busyId={busyId}
          onUpdatePrice={updatePrice}
          onResetPrice={resetPrice}
          onToggleHidden={toggleHidden}
          onToggleSoldOut={toggleSoldOut}
          onUpdateQuota={updateQuota}
        />
      )}
    </section>
  );
}
