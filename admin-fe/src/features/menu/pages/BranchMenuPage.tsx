import { Check, ChevronLeft, ChevronRight, Eye, EyeOff, ImageOff, Leaf, PackageCheck, PackageX, Pencil, Plus, RotateCcw, Search, UtensilsCrossed, X } from "lucide-react";
import { useState } from "react";
import { useBranchDetail } from "../../../app/layouts/BranchDetailLayout";
import BranchMenuAddDialog from "../components/BranchMenuAddDialog";
import { useBranchMenu } from "../hooks/useBranchMenu";
import { formatVnd } from "../api/menuService";
import "../menu.css";

export default function BranchMenuPage() {
  const { branch, branchId, token, onExpired, onNotice } = useBranchDetail();
  const {
    categories,
    items,
    loading,
    busyId,
    error,
    clearError,
    refresh,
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
  const [addOpen, setAddOpen] = useState(false);
  const [query, setQuery] = useState("");
  const [categoryId, setCategoryId] = useState("");
  const [visibility, setVisibility] = useState("");
  const [diet, setDiet] = useState("");
  const [requestedPage, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(10);

  const visibleCount = items.filter((item) => !item.hidden).length;
  const hiddenCount = items.length - visibleCount;
  const search = query.trim().toLocaleLowerCase("vi");
  const filtered = items.filter((item) => (
    (!categoryId || item.category?._id === categoryId)
    && (!visibility || item.hidden === (visibility === "hidden"))
    && (!diet || item.isVegetarian === (diet === "vegetarian"))
    && (!search || [item.name, ...(item.tags ?? [])].some((value) => value.toLocaleLowerCase("vi").includes(search)))
  ));
  const totalPages = Math.max(1, Math.ceil(filtered.length / pageSize));
  const page = Math.min(requestedPage, totalPages);
  const offset = (page - 1) * pageSize;
  const statistics = [
    { label: "Món đã gán", count: items.length, icon: UtensilsCrossed },
    { label: "Đang hiển thị", count: visibleCount, icon: Eye },
    { label: "Đang ẩn", count: hiddenCount, icon: EyeOff },
  ];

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
    <section className="surface bd-module-card menu-page branch-menu" aria-labelledby="bd-menu-title">
      <div className="bd-module-head">
        <div className="bd-module-title">
          <span className="branch-symbol"><UtensilsCrossed size={20} aria-hidden="true" /></span>
          <div>
            <h2 id="bd-menu-title">Quản lý menu</h2>
            <p>{branch.name}</p>
          </div>
        </div>
        <button type="button" className="button menu-primary" disabled={busyId !== null}
          onClick={() => { clearError(); setAddOpen(true); }}>
          <Plus size={17} aria-hidden="true" />
          Thêm món từ menu gốc
        </button>
      </div>

      {error && !addOpen && (
        <div className="menu-alert" role="alert">
          <span>{error}</span>
          <button type="button" className="button button-small" onClick={() => { clearError(); refresh(); }}>
            Tải lại
          </button>
        </div>
      )}

      <dl className="branch-menu-stats">
        {statistics.map(({ label, count, icon: Icon }) => (
          <div key={label}>
            <dt><Icon size={17} aria-hidden="true" /> {label}</dt>
            <dd>{loading && !items.length ? "—" : count}</dd>
          </div>
        ))}
      </dl>

      <div className="branch-menu-toolbar">
        <div className="menu-search-wrap branch-menu-search">
          <Search size={15} aria-hidden="true" />
          <input
            className="menu-input"
            type="search"
            value={query}
            onChange={(e) => { setQuery(e.target.value); setPage(1); }}
            placeholder="Tìm theo tên món hoặc tag"
            aria-label="Tìm theo tên món hoặc tag"
          />
        </div>

        <div className="branch-menu-filter-groups" aria-label="Bộ lọc món">
          <div className="branch-menu-filter-group" role="group" aria-label="Lọc trạng thái hiển thị">
            {[["", "Tất cả"], ["visible", "Đang hiển thị"], ["hidden", "Đang ẩn"]].map(([value, label]) => (
              <button key={value} type="button" className={`branch-menu-filter-button${visibility === value ? " is-selected" : ""}`}
                aria-pressed={visibility === value} onClick={() => { setVisibility(value); setPage(1); }}>
                {label}
              </button>
            ))}
          </div>
          <button type="button" className={`branch-menu-filter-button branch-menu-diet-button${diet === "vegetarian" ? " is-selected" : ""}`}
            aria-pressed={diet === "vegetarian"} onClick={() => { setDiet(diet === "vegetarian" ? "" : "vegetarian"); setPage(1); }}>
            <Leaf size={15} aria-hidden="true" /> Chay
          </button>
          <div className="branch-menu-filter-group branch-menu-category-group" role="group" aria-label="Lọc theo danh mục">
            {[{ _id: "", name: "Mọi danh mục" }, ...categories].map((cat) => (
              <button key={cat._id || "all"} type="button" className={`branch-menu-filter-button${categoryId === cat._id ? " is-selected" : ""}`}
                aria-pressed={categoryId === cat._id} onClick={() => { setCategoryId(cat._id); setPage(1); }}>
                {cat.name}
              </button>
            ))}
          </div>
        </div>
      </div>

      {loading && !items.length ? (
        <p className="menu-empty" role="status">Đang tải thực đơn chi nhánh...</p>
      ) : filtered.length === 0 ? (
        <p className="menu-empty">
          {items.length || search || categoryId || visibility || diet
            ? "Không có món nào khớp bộ lọc."
            : "Chi nhánh chưa được gán món nào. Hãy thêm món từ menu gốc."}
        </p>
      ) : (
        <>
          <div className="menu-table-wrap" tabIndex={0} role="region" aria-label="Danh sách món đã gán">
            <table className="menu-table">
              <thead>
                <tr>
                  <th>Món ăn</th>
                  <th>Danh mục</th>
                  <th>Giá gốc</th>
                  <th>Giá chi nhánh</th>
                  <th>Hiển thị</th>
                  <th>Tình trạng hôm nay</th>
                </tr>
              </thead>
              <tbody>
                {filtered.slice(offset, offset + pageSize).map((item) => {
                  const thumb = item.images?.[0];
                const hasCustomPrice = item.hasCustomPrice ?? item.price !== item.basePrice;
                  const isEditing = editingPriceId === item._id;
                  const rowBusy = busyId !== null;

                  return (
                    <tr key={item._id}>
                      <td><div className="branch-menu-dish">
                        {thumb ? (
                          <img className="menu-thumb" src={thumb} alt="" loading="lazy" />
                        ) : (
                          <span className="menu-thumb-empty" aria-hidden="true"><ImageOff size={16} /></span>
                        )}
                        <div className="menu-item-title">
                          <strong>
                            {item.name}{" "}
                            {item.isVegetarian && <span className="menu-badge veg">Chay</span>}
                          </strong>
                          {item.description && <small>{item.description}</small>}
                        </div>
                      </div></td>
                      <td>{item.category?.name ?? "—"}</td>
                      <td>{formatVnd(item.basePrice)}</td>
                      <td>
                        {isEditing ? (
                          <div className="branch-menu-price">
                            <form className="branch-price-editor" onSubmit={(event) => {
                              event.preventDefault();
                              void savePrice(item._id);
                            }}>
                              <input
                                className="menu-input"
                                type="number"
                                step="any"
                                autoFocus
                                value={priceDraft}
                                onChange={(e) => setPriceDraft(e.target.value)}
                                aria-label={`Giá riêng cho ${item.name}`}
                              />
                              <button
                                type="submit"
                                className="menu-icon-btn"
                                disabled={rowBusy}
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
                            </form>
                            {priceError && <span className="menu-field-error" role="alert">{priceError}</span>}
                          </div>
                        ) : (
                          <div className="menu-row-actions">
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
                          aria-label={item.hidden ? `Hiển thị ${item.name}` : `Ẩn ${item.name}`}
                          title={item.hidden ? "Hiển thị món" : "Ẩn món"}
                          disabled={rowBusy}
                          onClick={() => void toggleHidden(item)}
                        >
                          {item.hidden ? <EyeOff size={13} /> : <Eye size={13} />}
                          {item.hidden ? "Đang ẩn" : "Đang hiển thị"}
                        </button>
                      </td>
                      <td>
                        <div className="branch-menu-stock">
                          <span className={`menu-badge ${item.isSoldOut ? "warning" : "active"}`}>
                            {item.isSoldOut ? <PackageX size={13} aria-hidden="true" /> : <PackageCheck size={13} aria-hidden="true" />}
                            {item.isSoldOut ? "Hết hàng" : "Còn hàng"}
                          </span>
                          <button type="button" className="button button-small"
                            disabled={rowBusy} onClick={() => void toggleSoldOut(item)}>
                            {item.isSoldOut ? "Mở bán lại" : "Báo hết hàng"}
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
          <div className="menu-pagination">
            <span>Hiển thị {offset + 1}–{Math.min(offset + pageSize, filtered.length)} / {filtered.length} món</span>
            <div className="branch-menu-pagination-controls">
              <label>Mỗi trang <select className="menu-select" value={pageSize}
                onChange={(event) => { setPageSize(Number(event.target.value)); setPage(1); }}>
                {[10, 20, 50].map((size) => <option key={size}>{size}</option>)}
              </select></label>
              <button type="button" className="button button-small" disabled={page === 1}
                aria-label="Trang trước" onClick={() => setPage(page - 1)}><ChevronLeft size={16} /></button>
              <span>Trang {page}/{totalPages}</span>
              <button type="button" className="button button-small" disabled={page === totalPages}
                aria-label="Trang sau" onClick={() => setPage(page + 1)}><ChevronRight size={16} /></button>
            </div>
          </div>
        </>
      )}
      {addOpen && (
        <BranchMenuAddDialog token={token} branchId={branchId} busy={busyId !== null} error={error}
          onExpired={onExpired} onClose={() => { clearError(); setAddOpen(false); }}
          onAssign={async (id, price) => {
            if (await assignItem(id, price)) {
              setQuery("");
              setCategoryId("");
              setVisibility("");
              setDiet("");
              setPage(1);
              setAddOpen(false);
            }
          }} />
      )}
    </section>
  );
}
