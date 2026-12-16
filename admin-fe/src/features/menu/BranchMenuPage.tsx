import { RefreshCw, Search, UtensilsCrossed } from "lucide-react";
import { useBranchDetail } from "@/features/branches/useBranchDetail";
import BranchMenuTable from "./components/BranchMenuTable";
import { useBranchMenu } from "./hooks/useBranchMenu";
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
    updateQuota,
  } = useBranchMenu({
    token,
    branchId,
    onExpired: () => onExpired(),
    onNotice,
  });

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
        <BranchMenuTable
          items={items}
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
