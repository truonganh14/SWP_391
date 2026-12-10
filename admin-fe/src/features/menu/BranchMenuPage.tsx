import { Check, Eye, EyeOff, Flame, ImageOff, Pencil, RefreshCw, RotateCcw, Search, UtensilsCrossed, X } from "lucide-react";
import { useState } from "react";
import { useBranchDetail } from "@/features/branches/components/BranchDetailLayout";
import { useBranchMenu } from "./hooks/useBranchMenu";
import { formatVnd } from "./menuService";
import "./menu.css";

export default function BranchMenuPage() {
  const { branch, branchId, token, onExpired, onNotice } = useBranchDetail();
  const {
    categories,
    items,
    filter,
    setFilter,
    loading,
    busyId,
    error,
    clearError,
    refresh,
    updatePrice,
    resetPrice,
    toggleHidden,
    toggleSoldOut,
  } = useBranchMenu({
    token,
    branchId,
    onExpired: () => onExpired(),
    onNotice,
  });

  const [editingPriceId, setEditingPriceId] = useState<string | null>(null);
  const [priceDraft, setPriceDraft] = useState("");
  const [priceError, setPriceError] = useState("");

  const startEditPrice = (menuItemId: string, currentPrice: number) => {
    setEditingPriceId(menuItemId);
    setPriceDraft(String(currentPrice));
    setPriceError("");
  };

  const savePrice = async (menuItemId: string) => {
    const num = Number(priceDraft.trim());
    if (!Number.isFinite(num) || num <= 0) {
      setPriceError("Giá món phải lớn hơn 0.");
      return;
    }
    const ok = await updatePrice(menuItemId, num);
    if (ok) {
      setEditingPriceId(null);
      setPriceError("");
    }
  };

  return (
    <section className="surface bd-module-card menu-page" aria-labelledby="bd-menu-title">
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
        <button type="button" className="button" disabled={loading} onClick={refresh}>
          <RefreshCw size={15} aria-hidden="true" />
          Làm mới
        </button>
      </div>

      {error && (
        <div className="menu-alert" role="alert">
          <span>{error}</span>
          <button type="button" className="button button-small" onClick={clearError}>
            Đóng
          </button>
        </div>
      )}

      <div className="menu-toolbar">
        <div className="menu-search-wrap">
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

        <select
          className="menu-select"
          value={filter.categoryId ?? ""}
          onChange={(e) => setFilter((prev) => ({ ...prev, categoryId: e.target.value }))}
          aria-label="Lọc theo danh mục"
        >
          <option value="">Tất cả danh mục</option>
          {categories.map((cat) => (
            <option key={cat._id} value={cat._id}>{cat.name}</option>
          ))}
        </select>

        <select
          className="menu-select"
          value={filter.isVegetarian ?? ""}
          onChange={(e) => setFilter((prev) => ({ ...prev, isVegetarian: e.target.value as "" | "true" | "false" }))}
          aria-label="Lọc món chay"
        >
          <option value="">Tất cả loại món</option>
          <option value="true">Chỉ món chay</option>
          <option value="false">Món mặn</option>
        </select>
      </div>

      {loading ? (
        <p className="menu-empty" role="status">Đang tải thực đơn chi nhánh...</p>
      ) : items.length === 0 ? (
        <p className="menu-empty">Chưa có món ăn nào áp dụng cho chi nhánh này.</p>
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
              {items.map((item) => {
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
                              step="1000"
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
