import { Check, Eye, EyeOff, Flame, ImageOff, Pencil, RotateCcw, X } from "lucide-react";
import { useState } from "react";
import { formatVnd } from "../menuValidation";
import type { BranchMenuItemView } from "../types";

interface BranchMenuTableProps {
  items: BranchMenuItemView[];
  busyId: string | null;
  onUpdatePrice: (menuItemId: string, customPrice: number) => Promise<boolean>;
  onResetPrice: (menuItemId: string) => Promise<boolean>;
  onToggleHidden: (item: BranchMenuItemView) => Promise<boolean>;
  onToggleSoldOut: (item: BranchMenuItemView) => Promise<boolean>;
}

export default function BranchMenuTable({
  items,
  busyId,
  onUpdatePrice,
  onResetPrice,
  onToggleHidden,
  onToggleSoldOut,
}: BranchMenuTableProps) {
  const [editingPriceId, setEditingPriceId] = useState<string | null>(null);
  const [priceDraft, setPriceDraft] = useState("");
  const [priceError, setPriceError] = useState("");

  const startEditPrice = (menuItemId: string, currentPrice: number) => {
    setEditingPriceId(menuItemId);
    setPriceDraft(String(currentPrice));
    setPriceError("");
  };

  const cancelEditPrice = () => {
    setEditingPriceId(null);
    setPriceError("");
  };

  const savePrice = async (menuItemId: string) => {
    const num = Number(priceDraft.trim());
    if (!Number.isFinite(num) || num <= 0) {
      setPriceError("Giá món phải lớn hơn 0.");
      return;
    }
    const ok = await onUpdatePrice(menuItemId, num);
    if (ok) {
      cancelEditPrice();
    }
  };

  return (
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
                    <div className="menu-price-cell">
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
                          onClick={cancelEditPrice}
                          aria-label="Hủy sửa giá"
                        >
                          <X size={14} />
                        </button>
                      </div>
                      {priceError && <span className="menu-field-error">{priceError}</span>}
                    </div>
                  ) : (
                    <div className="menu-row-actions menu-row-center">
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
                          onClick={() => void onResetPrice(item._id)}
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
                    onClick={() => void onToggleHidden(item)}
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
                    onClick={() => void onToggleSoldOut(item)}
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
  );
}
