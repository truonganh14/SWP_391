import { Check, Eye, EyeOff, Flame, ImageOff, Leaf, Pencil, Plus, RefreshCw, RotateCcw, Search, UtensilsCrossed, X } from "lucide-react";
import { useState } from "react";
import { useBranchDetail } from "@/features/branches/useBranchDetail";
import { useBranchMenu } from "./hooks/useBranchMenu";
import { formatVnd } from "./menuService";
import "./menu.css";

export default function BranchMenuPage() {
  const { branch, branchId, token, onExpired, onNotice } = useBranchDetail();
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
  } = useBranchMenu({
    token,
    branchId,
    onExpired,
    onNotice,
  });

  const [editingPriceId, setEditingPriceId] = useState<string | null>(null);
  const [priceDraft, setPriceDraft] = useState("");
  const [priceError, setPriceError] = useState("");
  const [visibilityFilter, setVisibilityFilter] = useState<"all" | "visible" | "hidden">("all");
  const [addDialogOpen, setAddDialogOpen] = useState(false);
  const [candidateSearch, setCandidateSearch] = useState("");
  const [selectedCandidateId, setSelectedCandidateId] = useState("");
  const [assignmentPrice, setAssignmentPrice] = useState("");
  const [assignmentPriceError, setAssignmentPriceError] = useState("");

  const openAddDialog = () => {
    setCandidateSearch("");
    setSelectedCandidateId("");
    setAssignmentPrice("");
    setAssignmentPriceError("");
    setAddDialogOpen(true);
    void loadUnassignedItems();
  };

  const submitAssignment = async () => {
    const price = Number(assignmentPrice.trim());
    if (!Number.isInteger(price) || price <= 0) {
      setAssignmentPriceError("Giá bán phải là số nguyên lớn hơn 0.");
      return;
    }
    if (await assignItem(selectedCandidateId, price)) setAddDialogOpen(false);
  };

  const availableCandidates = unassignedItems.filter((item) =>
    `${item.name} ${item.category?.name ?? ""}`.toLocaleLowerCase("vi").includes(candidateSearch.trim().toLocaleLowerCase("vi")),
  );

  const filteredItems = items.filter((item) => {
    if (visibilityFilter === "visible" && item.hidden) return false;
    if (visibilityFilter === "hidden" && !item.hidden) return false;
    return true;
  });

  const startEditPrice = (menuItemId: string, currentPrice: number) => {
    setEditingPriceId(menuItemId);
    setPriceDraft(String(currentPrice));
    setPriceError("");
  };

  const savePrice = async (menuItemId: string) => {
    const num = Number(priceDraft.trim());
    if (!Number.isInteger(num) || num <= 0) {
      setPriceError("Giá món phải là số nguyên lớn hơn 0.");
      return;
    }
    const ok = await updatePrice(menuItemId, num);
    if (ok) {
      setEditingPriceId(null);
      setPriceError("");
    }
  };

  return (
    <section className="surface bd-module-card menu-page branch-menu" aria-labelledby="bd-menu-title">
      <div className="bd-module-head">
        <div className="bd-module-title">
          <span className="branch-symbol"><UtensilsCrossed size={20} aria-hidden="true" /></span>
          <div>
            <h2 id="bd-menu-title">Thực đơn chi nhánh · {branch.name}</h2>
            <p>
              Tùy chỉnh giá bán riêng, ẩn/hiện món hoặc báo hết hàng trong ngày cho chi nhánh này (R011, BM02).
            </p>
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
            <p>Chọn món chưa được gán cho chi nhánh và xác nhận giá bán.</p>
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
              <div className="branch-menu-candidates" role="radiogroup" aria-label="Chọn món cần thêm">
                {availableCandidates.map((candidate) => (
                  <label className="branch-menu-option" key={candidate._id}>
                    <input
                      type="radio"
                      name="branch-menu-candidate"
                      value={candidate._id}
                      checked={selectedCandidateId === candidate._id}
                      onChange={() => {
                        setSelectedCandidateId(candidate._id);
                        setAssignmentPrice(String(candidate.basePrice));
                        setAssignmentPriceError("");
                      }}
                    />
                    <strong>{candidate.name}</strong>
                    <span>{candidate.category?.name ?? "Chưa phân loại"} · {formatVnd(candidate.basePrice)}</span>
                  </label>
                ))}
              </div>
            )}
            <div className="menu-field">
              <label htmlFor="branch-menu-assignment-price">Giá bán tại chi nhánh (VNĐ) *</label>
              <input
                id="branch-menu-assignment-price"
                className="menu-input"
                type="number"
                min="1"
                step="1"
                value={assignmentPrice}
                onChange={(event) => {
                  setAssignmentPrice(event.target.value);
                  setAssignmentPriceError("");
                }}
                disabled={!selectedCandidateId || busyId !== null}
              />
              {assignmentPriceError && <span className="menu-field-error">{assignmentPriceError}</span>}
            </div>
            <div className="menu-dialog-foot">
              <button type="button" className="button" disabled={busyId !== null} onClick={() => setAddDialogOpen(false)}>Hủy</button>
              <button type="button" className="button menu-primary" disabled={!selectedCandidateId || busyId !== null || unassignedLoading} onClick={() => void submitAssignment()}>
                {busyId !== null ? "Đang thêm..." : "Thêm vào chi nhánh"}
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
        <div className="menu-table-wrap">
          <table className="menu-table">
            <thead>
              <tr>
                <th>Ảnh</th>
                <th>Món ăn</th>
                <th>Danh mục</th>
                <th>Giá gốc</th>
                <th>Giá chi nhánh</th>
                <th>Hiển thị</th>
                <th>Kho bếp hôm nay</th>
              </tr>
            </thead>
            <tbody>
              {filteredItems.map((item) => {
                const thumb = item.images?.[0];
                const hasCustomPrice = item.price !== item.basePrice;
                const isEditing = editingPriceId === item._id;
                const rowBusy = busyId === item._id;

                return (
                  <tr key={item._id}>
                    <td>
                      {thumb ? (
                        <img className="menu-thumb" src={thumb} alt={item.name} loading="lazy" />
                      ) : (
                        <span className="menu-thumb-empty" aria-hidden="true"><ImageOff size={16} /></span>
                      )}
                    </td>
                    <td>
                      <div className="menu-item-title">
                        <strong>
                          {item.name}{" "}
                          {item.isVegetarian && <span className="menu-badge veg">Chay</span>}
                        </strong>
                        {item.description && <small>{item.description}</small>}
                      </div>
                    </td>
                    <td>{item.category?.name ?? "—"}</td>
                    <td>{formatVnd(item.basePrice)}</td>
                    <td>
                      {isEditing ? (
                        <div style={{ display: "grid", gap: 4 }}>
                          <div className="branch-price-editor">
                            <input
                              className="menu-input"
                              type="number"
                              min="1"
                              step="1"
                              value={priceDraft}
                              onChange={(e) => setPriceDraft(e.target.value)}
                              aria-label={`Giá riêng cho ${item.name}`}
                            />
                            <button
                              type="button"
                              className="menu-icon-btn"
                              disabled={rowBusy}
                              onClick={() => void savePrice(item._id)}
                              aria-label="Lưu giá chi nhánh"
                            >
                              <Check size={14} />
                            </button>
                            <button
                              type="button"
                              className="menu-icon-btn"
                              onClick={() => {
                                setEditingPriceId(null);
                                setPriceError("");
                              }}
                              aria-label="Hủy sửa giá"
                            >
                              <X size={14} />
                            </button>
                          </div>
                          {priceError && <span className="menu-field-error">{priceError}</span>}
                        </div>
                      ) : (
                        <div className="menu-row-actions" style={{ alignItems: "center" }}>
                          <strong>{formatVnd(item.price)}</strong>
                          {hasCustomPrice && <span className="menu-badge warning">Giá riêng</span>}
                          <button
                            type="button"
                            className="menu-icon-btn"
                            disabled={rowBusy}
                            onClick={() => startEditPrice(item._id, item.price)}
                            title="Sửa giá riêng"
                            aria-label={`Đổi giá ${item.name}`}
                          >
                            <Pencil size={13} />
                          </button>
                          {hasCustomPrice && (
                            <button
                              type="button"
                              className="menu-icon-btn"
                              disabled={rowBusy}
                              onClick={() => void resetPrice(item._id)}
                              title="Khôi phục về giá gốc"
                              aria-label={`Khôi phục giá gốc ${item.name}`}
                            >
                              <RotateCcw size={13} />
                            </button>
                          )}
                        </div>
                      )}
                    </td>
                    <td>
                      <button
                        type="button"
                        className={`button button-small ${item.hidden ? "" : "menu-primary"}`}
                        disabled={rowBusy}
                        onClick={() => void toggleHidden(item)}
                      >
                        {item.hidden ? <EyeOff size={13} /> : <Eye size={13} />}
                        {item.hidden ? "Đang ẩn" : "Đang hiện"}
                      </button>
                    </td>
                    <td>
                      <button
                        type="button"
                        className={`button button-small ${item.isSoldOut ? "menu-danger" : ""}`}
                        disabled={rowBusy}
                        onClick={() => void toggleSoldOut(item)}
                      >
                        <Flame size={13} />
                        {item.isSoldOut ? "Đã hết món" : "Còn hàng"}
                      </button>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
