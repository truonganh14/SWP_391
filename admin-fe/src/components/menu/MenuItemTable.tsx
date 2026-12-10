import { Eye, EyeOff, ImageOff, Pencil, Search, Trash2 } from "lucide-react";
import { useState } from "react";
import { formatVnd } from "../../services/menuService";
import type { DefaultMenuFilter, DefaultMenuItem, MenuPagination } from "../../services/menuService";

interface MenuItemTableProps {
  items: DefaultMenuItem[];
  pagination: MenuPagination;
  filter: DefaultMenuFilter;
  loading: boolean;
  busy: boolean;
  onFilterChange: (updater: (prev: DefaultMenuFilter) => DefaultMenuFilter) => void;
  onEdit: (item: DefaultMenuItem) => void;
  onToggleActive: (item: DefaultMenuItem) => Promise<boolean>;
  onDelete: (id: string) => Promise<boolean>;
  onDeleteMany: (ids: string[]) => Promise<boolean>;
}

export default function MenuItemTable({
  items,
  pagination,
  filter,
  loading,
  busy,
  onFilterChange,
  onEdit,
  onToggleActive,
  onDelete,
  onDeleteMany,
}: MenuItemTableProps) {
  const [selectedIds, setSelectedIds] = useState<string[]>([]);
  const [confirmDeleteId, setConfirmDeleteId] = useState<string | null>(null);

  const toggleSelect = (id: string) => {
    setSelectedIds((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));
  };

  const handleBulkDelete = async () => {
    if (selectedIds.length === 0 || busy) return;
    const ok = await onDeleteMany(selectedIds);
    if (ok) setSelectedIds([]);
  };

  return (
    <section className="surface menu-panel" aria-label="Danh sách món ăn gốc">
      <div className="menu-toolbar">
        <div className="menu-search-wrap">
          <Search size={15} aria-hidden="true" />
          <input
            className="menu-input"
            type="search"
            value={filter.search ?? ""}
            onChange={(e) => onFilterChange((prev) => ({ ...prev, search: e.target.value, page: 1 }))}
            placeholder="Tìm theo tên hoặc mô tả món..."
            aria-label="Tìm món ăn"
          />
        </div>

        <select
          className="menu-select"
          value={filter.isActive ?? ""}
          onChange={(e) =>
            onFilterChange((prev) => ({ ...prev, isActive: e.target.value as "" | "true" | "false", page: 1 }))
          }
          aria-label="Lọc trạng thái mở bán"
        >
          <option value="">Tất cả trạng thái</option>
          <option value="true">Đang bán</option>
          <option value="false">Ngưng bán</option>
        </select>

        <select
          className="menu-select"
          value={filter.isVegetarian ?? ""}
          onChange={(e) =>
            onFilterChange((prev) => ({ ...prev, isVegetarian: e.target.value as "" | "true" | "false", page: 1 }))
          }
          aria-label="Lọc món chay"
        >
          <option value="">Tất cả loại món</option>
          <option value="true">Chỉ món chay</option>
          <option value="false">Món mặn</option>
        </select>

        {selectedIds.length > 0 && (
          <button type="button" className="button menu-danger" disabled={busy} onClick={() => void handleBulkDelete()}>
            <Trash2 size={14} aria-hidden="true" />
            Xóa đã chọn ({selectedIds.length})
          </button>
        )}
      </div>

      {loading ? (
        <p className="menu-empty" role="status">Đang tải thực đơn gốc...</p>
      ) : items.length === 0 ? (
        <p className="menu-empty">Không tìm thấy món ăn phù hợp.</p>
      ) : (
        <div className="menu-table-wrap">
          <table className="menu-table">
            <thead>
              <tr>
                <th style={{ width: 30 }} aria-label="Chọn" />
                <th>Ảnh</th>
                <th>Món ăn</th>
                <th>Danh mục</th>
                <th>Giá gốc</th>
                <th>Thuế riêng</th>
                <th>Trạng thái</th>
                <th>Thao tác</th>
              </tr>
            </thead>
            <tbody>
              {items.map((item) => {
                const thumb = item.images?.[0];
                const isConfirming = confirmDeleteId === item._id;
                return (
                  <tr key={item._id}>
                    <td>
                      <input
                        type="checkbox"
                        checked={selectedIds.includes(item._id)}
                        onChange={() => toggleSelect(item._id)}
                        aria-label={`Chọn ${item.name}`}
                      />
                    </td>
                    <td>
                      {thumb ? (
                        <img className="menu-thumb" src={thumb} alt={item.name} loading="lazy" />
                      ) : (
                        <span className="menu-thumb-empty" aria-hidden="true">
                          <ImageOff size={16} />
                        </span>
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
                    <td><strong>{formatVnd(item.basePrice)}</strong></td>
                    <td>
                      {item.customTaxRate != null ? (
                        <span>{item.customTaxRate}%</span>
                      ) : (
                        <span style={{ color: "var(--muted)" }}>Mặc định</span>
                      )}
                    </td>
                    <td>
                      <span className={`menu-badge ${item.isActive ? "active" : "inactive"}`}>
                        {item.isActive ? "Đang bán" : "Ngưng bán"}
                      </span>
                    </td>
                    <td>
                      {isConfirming ? (
                        <div className="menu-row-actions">
                          <button
                            type="button"
                            className="button button-small menu-danger"
                            disabled={busy}
                            onClick={async () => {
                              await onDelete(item._id);
                              setConfirmDeleteId(null);
                              setSelectedIds((prev) => prev.filter((id) => id !== item._id));
                            }}
                          >
                            Xác nhận xóa
                          </button>
                          <button
                            type="button"
                            className="button button-small"
                            onClick={() => setConfirmDeleteId(null)}
                          >
                            Hủy
                          </button>
                        </div>
                      ) : (
                        <div className="menu-row-actions">
                          <button
                            type="button"
                            className="button button-small"
                            disabled={busy}
                            onClick={() => void onToggleActive(item)}
                          >
                            {item.isActive ? <EyeOff size={13} /> : <Eye size={13} />}
                            {item.isActive ? "Ngưng bán" : "Mở bán"}
                          </button>
                          <button
                            type="button"
                            className="button button-small"
                            disabled={busy}
                            onClick={() => onEdit(item)}
                          >
                            <Pencil size={13} /> Sửa
                          </button>
                          <button
                            type="button"
                            className="button button-small menu-danger"
                            disabled={busy}
                            onClick={() => setConfirmDeleteId(item._id)}
                          >
                            <Trash2 size={13} /> Xóa
                          </button>
                        </div>
                      )}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      {pagination.totalPages > 1 && (
        <div className="menu-pagination">
          <span>
            Tổng {pagination.total} món · Trang {pagination.page}/{pagination.totalPages}
          </span>
          <div className="menu-row-actions">
            <button
              type="button"
              className="button button-small"
              disabled={pagination.page <= 1 || loading}
              onClick={() => onFilterChange((prev) => ({ ...prev, page: (prev.page ?? 1) - 1 }))}
            >
              Trang trước
            </button>
            <button
              type="button"
              className="button button-small"
              disabled={pagination.page >= pagination.totalPages || loading}
              onClick={() => onFilterChange((prev) => ({ ...prev, page: (prev.page ?? 1) + 1 }))}
            >
              Trang sau
            </button>
          </div>
        </div>
      )}
    </section>
  );
}
