import { ChevronDown, ChevronUp, Flame, Search } from "lucide-react";
import { useState } from "react";
import { useBranchMenu } from "../../hooks/useBranchMenu";
import { formatVnd } from "../../services/menuService";
import "../../menu.css";

interface KitchenSoldOutPanelProps {
  token: string;
  branchId: string;
}

/**
 * WF3-13 (KDS03): Bang bao het mon nhanh gan trong man bep WF4.
 */
export default function KitchenSoldOutPanel({ token, branchId }: KitchenSoldOutPanelProps) {
  const [expanded, setExpanded] = useState(true);
  const { items, filter, setFilter, loading, busyId, error, clearError, toggleSoldOut } = useBranchMenu({
    token,
    branchId,
    includeCategories: false,
  });

  if (!branchId) return null;

  const visibleItems = items.filter((item) => !item.hidden);
  const soldOutCount = visibleItems.filter((item) => item.isSoldOut).length;

  return (
    <section className="surface kds-soldout-panel" aria-labelledby="kds-soldout-heading">
      <div className="kds-soldout-head">
        <div>
          <h2 id="kds-soldout-heading">
            Báo hết món nhanh tại bếp{" "}
            <span className={`menu-badge ${soldOutCount > 0 ? "warning" : "active"}`}>
              {soldOutCount} món hết hôm nay
            </span>
          </h2>
        </div>
        <div className="menu-row-actions" style={{ alignItems: "center" }}>
          {expanded && (
            <div className="menu-search-wrap" style={{ minWidth: 200 }}>
              <Search size={14} aria-hidden="true" />
              <input
                className="menu-input"
                type="search"
                value={filter.search ?? ""}
                onChange={(e) => setFilter((prev) => ({ ...prev, search: e.target.value }))}
                placeholder="Tìm nhanh món để báo hết..."
                aria-label="Tìm món báo hết trong bếp"
              />
            </div>
          )}
          <button
            type="button"
            className="button button-small"
            onClick={() => setExpanded((prev) => !prev)}
            aria-expanded={expanded}
          >
            {expanded ? <ChevronUp size={14} /> : <ChevronDown size={14} />}
            {expanded ? "Thu gọn" : "Mở danh sách món"}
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

      {expanded && (
        loading ? (
          <p className="menu-empty" role="status">Đang tải danh sách món chi nhánh...</p>
        ) : visibleItems.length === 0 ? (
          <p className="menu-empty">Không có món ăn nào đang hiển thị ở chi nhánh này.</p>
        ) : (
          <div className="kds-soldout-grid">
            {visibleItems.map((item) => (
              <div
                key={item._id}
                className={`kds-soldout-card ${item.isSoldOut ? "is-soldout" : ""}`}
              >
                <div className="kds-soldout-info">
                  <strong title={item.name}>{item.name}</strong>
                  <small>
                    {item.category?.name ?? "Món lẻ"} · {formatVnd(item.price)}
                  </small>
                </div>
                <button
                  type="button"
                  className={`button button-small ${item.isSoldOut ? "menu-primary" : "menu-danger"}`}
                  disabled={busyId === item._id}
                  onClick={() => void toggleSoldOut(item)}
                >
                  <Flame size={13} aria-hidden="true" />
                  {item.isSoldOut ? "Mở bán lại" : "Báo hết"}
                </button>
              </div>
            ))}
          </div>
        )
      )}
    </section>
  );
}
