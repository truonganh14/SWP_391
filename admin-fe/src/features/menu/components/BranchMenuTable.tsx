import { Check, Eye, EyeOff, Flame, ImageOff, Pencil, RotateCcw, X } from "lucide-react";
import { useState } from "react";
import { formatVnd } from "../menuValidation";
import type { BranchMenuItemView, BranchMenuQuotaPayload } from "../types";

interface BranchMenuTableProps {
  items: BranchMenuItemView[];
  busyId: string | null;
  onUpdatePrice: (menuItemId: string, customPrice: number) => Promise<boolean>;
  onResetPrice: (menuItemId: string) => Promise<boolean>;
  onToggleHidden: (item: BranchMenuItemView) => Promise<boolean>;
  onToggleSoldOut: (item: BranchMenuItemView) => Promise<boolean>;
  onUpdateQuota: (menuItemId: string, payload: BranchMenuQuotaPayload) => Promise<boolean>;
}

function parseOptionalQuota(raw: string): number | null | "invalid" {
  const trimmed = raw.trim();
  if (!trimmed) return null;
  const num = Number(trimmed);
  if (!Number.isInteger(num) || num <= 0) return "invalid";
  return num;
}

export default function BranchMenuTable({
  items,
  busyId,
  onUpdatePrice,
  onResetPrice,
  onToggleHidden,
  onToggleSoldOut,
  onUpdateQuota,
}: BranchMenuTableProps) {
  const [editingPriceId, setEditingPriceId] = useState<string | null>(null);
  const [priceDraft, setPriceDraft] = useState("");
  const [priceError, setPriceError] = useState("");

  const [editingQuotaId, setEditingQuotaId] = useState<string | null>(null);
  const [dailyDraft, setDailyDraft] = useState("");
  const [weeklyDraft, setWeeklyDraft] = useState("");
  const [monthlyDraft, setMonthlyDraft] = useState("");
  const [quotaError, setQuotaError] = useState("");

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

  const startEditQuota = (item: BranchMenuItemView) => {
    setEditingQuotaId(item._id);
    setDailyDraft(item.dailyQuota != null ? String(item.dailyQuota) : "");
    setWeeklyDraft(item.weeklyQuota != null ? String(item.weeklyQuota) : "");
    setMonthlyDraft(item.monthlyQuota != null ? String(item.monthlyQuota) : "");
    setQuotaError("");
  };

  const cancelEditQuota = () => {
    setEditingQuotaId(null);
    setQuotaError("");
  };

  const saveQuota = async (menuItemId: string) => {
    const daily = parseOptionalQuota(dailyDraft);
    const weekly = parseOptionalQuota(weeklyDraft);
    const monthly = parseOptionalQuota(monthlyDraft);
    if (daily === "invalid" || weekly === "invalid" || monthly === "invalid") {
      setQuotaError("Định mức suất phải là số nguyên > 0 (hoặc để trống).");
      return;
    }
    if (daily != null && weekly != null && daily > weekly) {
      setQuotaError("Định mức ngày không được lớn hơn tuần.");
      return;
    }
    if (weekly != null && monthly != null && weekly > monthly) {
      setQuotaError("Định mức tuần không được lớn hơn tháng.");
      return;
    }
    if (daily != null && monthly != null && daily > monthly) {
      setQuotaError("Định mức ngày không được lớn hơn tháng.");
      return;
    }
    const ok = await onUpdateQuota(menuItemId, {
      dailyQuota: daily,
      weeklyQuota: weekly,
      monthlyQuota: monthly,
    });
    if (ok) {
      cancelEditQuota();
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
            <th>Định mức suất (Ngày/Tuần/Tháng)</th>
            <th>Hiển thị</th>
            <th>Kho bếp hôm nay</th>
          </tr>
        </thead>
        <tbody>
          {items.map((item) => {
            const thumb = item.images?.[0];
            const hasCustomPrice = item.price !== item.basePrice;
            const isEditing = editingPriceId === item._id;
            const isEditingQuota = editingQuotaId === item._id;
            const rowBusy = busyId === item._id;
            const hasAnyQuota = item.dailyQuota != null || item.weeklyQuota != null || item.monthlyQuota != null;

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
                  {isEditingQuota ? (
                    <div className="menu-price-cell" style={{ minWidth: 210 }}>
                      <div style={{ display: "grid", gridTemplateColumns: "repeat(3, 60px) auto auto", gap: 4, alignItems: "center" }}>
                        <input
                          className="menu-input"
                          type="number"
                          min="1"
                          placeholder="Ngày"
                          value={dailyDraft}
                          onChange={(e) => setDailyDraft(e.target.value)}
                          aria-label={`Định mức ngày cho ${item.name}`}
                          style={{ padding: "5px 6px", fontSize: 12 }}
                        />
                        <input
                          className="menu-input"
                          type="number"
                          min="1"
                          placeholder="Tuần"
                          value={weeklyDraft}
                          onChange={(e) => setWeeklyDraft(e.target.value)}
                          aria-label={`Định mức tuần cho ${item.name}`}
                          style={{ padding: "5px 6px", fontSize: 12 }}
                        />
                        <input
                          className="menu-input"
                          type="number"
                          min="1"
                          placeholder="Tháng"
                          value={monthlyDraft}
                          onChange={(e) => setMonthlyDraft(e.target.value)}
                          aria-label={`Định mức tháng cho ${item.name}`}
                          style={{ padding: "5px 6px", fontSize: 12 }}
                        />
                        <button
                          type="button"
                          className="menu-icon-btn"
                          disabled={rowBusy}
                          onClick={() => void saveQuota(item._id)}
                          aria-label="Lưu định mức suất"
                        >
                          <Check size={14} />
                        </button>
                        <button
                          type="button"
                          className="menu-icon-btn"
                          onClick={cancelEditQuota}
                          aria-label="Hủy sửa định mức suất"
                        >
                          <X size={14} />
                        </button>
                      </div>
                      {quotaError && <span className="menu-field-error">{quotaError}</span>}
                    </div>
                  ) : (
                    <div style={{ display: "grid", gap: 3 }}>
                      <div className="menu-row-actions menu-row-center">
                        {hasAnyQuota ? (
                          <>
                            <strong style={{ fontSize: 12 }}>
                              Còn {item.remainingServings ?? 0} suất
                            </strong>
                            {item.quotaExhausted && (
                              <span className="menu-badge danger">Hết suất · Tự ẩn</span>
                            )}
                          </>
                        ) : (
                          <span style={{ color: "var(--muted)", fontSize: 12 }}>Không giới hạn</span>
                        )}
                        <button
                          type="button"
                          className="menu-icon-btn"
                          disabled={rowBusy}
                          onClick={() => startEditQuota(item)}
                          title="Chỉnh định mức suất ngày/tuần/tháng"
                          aria-label={`Định mức suất ${item.name}`}
                        >
                          <Pencil size={13} />
                        </button>
                      </div>
                      {hasAnyQuota && (
                        <small style={{ color: "var(--muted)", fontSize: 11 }}>
                          {[
                            item.dailyQuota != null ? `N: ${item.soldToday ?? 0}/${item.dailyQuota}` : null,
                            item.weeklyQuota != null ? `Tu: ${item.soldThisWeek ?? 0}/${item.weeklyQuota}` : null,
                            item.monthlyQuota != null ? `Th: ${item.soldThisMonth ?? 0}/${item.monthlyQuota}` : null,
                          ].filter(Boolean).join(" · ")}
                        </small>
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
