import { Check, Eye, EyeOff, FolderPlus, Pencil, Trash2, X } from "lucide-react";
import { useState } from "react";
import type { FormEvent } from "react";
import type { MenuCategory } from "../../services/menuService";

interface CategorySidebarProps {
  categories: MenuCategory[];
  selectedCategoryId: string;
  busy: boolean;
  onSelectCategory: (categoryId: string) => void;
  onCreate: (name: string) => Promise<boolean>;
  onUpdate: (id: string, name: string) => Promise<boolean>;
  onToggleActive: (cat: MenuCategory) => Promise<boolean>;
  onDelete: (id: string) => Promise<boolean>;
}

export default function CategorySidebar({
  categories,
  selectedCategoryId,
  busy,
  onSelectCategory,
  onCreate,
  onUpdate,
  onToggleActive,
  onDelete,
}: CategorySidebarProps) {
  const [newName, setNewName] = useState("");
  const [editingId, setEditingId] = useState<string | null>(null);
  const [editingName, setEditingName] = useState("");
  const [confirmDeleteId, setConfirmDeleteId] = useState<string | null>(null);

  const handleCreate = async (e: FormEvent) => {
    e.preventDefault();
    if (!newName.trim() || busy) return;
    const ok = await onCreate(newName);
    if (ok) setNewName("");
  };

  const handleSaveEdit = async (id: string) => {
    if (!editingName.trim() || busy) return;
    const ok = await onUpdate(id, editingName);
    if (ok) {
      setEditingId(null);
      setEditingName("");
    }
  };

  return (
    <aside className="surface menu-sidebar" aria-label="Quản lý danh mục món ăn">
      <div className="menu-sidebar-head">
        <h2>Danh mục ({categories.length})</h2>
      </div>

      <form className="menu-inline-form" onSubmit={handleCreate}>
        <input
          className="menu-input"
          type="text"
          value={newName}
          onChange={(e) => setNewName(e.target.value)}
          placeholder="Tên danh mục mới..."
          aria-label="Tên danh mục mới"
          maxLength={80}
        />
        <button className="button menu-primary" type="submit" disabled={busy || !newName.trim()} title="Thêm danh mục">
          <FolderPlus size={16} aria-hidden="true" />
          Thêm
        </button>
      </form>

      <div className="menu-cat-list">
        <div className={`menu-cat-row ${selectedCategoryId === "" ? "is-selected" : ""}`}>
          <button
            type="button"
            className="menu-cat-select"
            onClick={() => onSelectCategory("")}
          >
            <span>Tất cả danh mục</span>
          </button>
        </div>

        {categories.length === 0 ? (
          <p className="menu-empty">Chưa có danh mục nào. Hãy tạo danh mục đầu tiên.</p>
        ) : (
          categories.map((cat) => {
            const isEditing = editingId === cat._id;
            const isConfirmingDelete = confirmDeleteId === cat._id;
            return (
              <div
                key={cat._id}
                className={`menu-cat-row ${selectedCategoryId === cat._id ? "is-selected" : ""}`}
              >
                {isEditing ? (
                  <>
                    <input
                      className="menu-input"
                      type="text"
                      value={editingName}
                      onChange={(e) => setEditingName(e.target.value)}
                      aria-label={`Sửa tên danh mục ${cat.name}`}
                      maxLength={80}
                    />
                    <div className="menu-cat-actions">
                      <button
                        type="button"
                        className="menu-icon-btn"
                        onClick={() => void handleSaveEdit(cat._id)}
                        disabled={busy || !editingName.trim()}
                        aria-label="Lưu tên danh mục"
                      >
                        <Check size={14} />
                      </button>
                      <button
                        type="button"
                        className="menu-icon-btn"
                        onClick={() => setEditingId(null)}
                        aria-label="Hủy sửa danh mục"
                      >
                        <X size={14} />
                      </button>
                    </div>
                  </>
                ) : isConfirmingDelete ? (
                  <>
                    <span className="menu-item-title">
                      <strong>Xóa “{cat.name}”?</strong>
                      <small>Không thể xóa nếu còn món</small>
                    </span>
                    <div className="menu-cat-actions">
                      <button
                        type="button"
                        className="button button-small menu-danger"
                        disabled={busy}
                        onClick={async () => {
                          await onDelete(cat._id);
                          setConfirmDeleteId(null);
                        }}
                      >
                        Xóa
                      </button>
                      <button
                        type="button"
                        className="button button-small"
                        onClick={() => setConfirmDeleteId(null)}
                      >
                        Hủy
                      </button>
                    </div>
                  </>
                ) : (
                  <>
                    <button
                      type="button"
                      className="menu-cat-select"
                      onClick={() => onSelectCategory(cat._id)}
                    >
                      <span>{cat.name}</span>
                      <span className={`menu-badge ${cat.isActive ? "active" : "inactive"}`}>
                        {cat.isActive ? "Hiện" : "Ẩn"}
                      </span>
                    </button>
                    <div className="menu-cat-actions">
                      <button
                        type="button"
                        className="menu-icon-btn"
                        disabled={busy}
                        title={cat.isActive ? "Tạm ẩn danh mục" : "Kích hoạt danh mục"}
                        aria-label={cat.isActive ? `Ẩn danh mục ${cat.name}` : `Hiện danh mục ${cat.name}`}
                        onClick={() => void onToggleActive(cat)}
                      >
                        {cat.isActive ? <Eye size={14} /> : <EyeOff size={14} />}
                      </button>
                      <button
                        type="button"
                        className="menu-icon-btn"
                        disabled={busy}
                        title="Đổi tên danh mục"
                        aria-label={`Sửa danh mục ${cat.name}`}
                        onClick={() => {
                          setConfirmDeleteId(null);
                          setEditingId(cat._id);
                          setEditingName(cat.name);
                        }}
                      >
                        <Pencil size={14} />
                      </button>
                      <button
                        type="button"
                        className="menu-icon-btn"
                        disabled={busy}
                        title="Xóa danh mục"
                        aria-label={`Xóa danh mục ${cat.name}`}
                        onClick={() => {
                          setEditingId(null);
                          setConfirmDeleteId(cat._id);
                        }}
                      >
                        <Trash2 size={14} />
                      </button>
                    </div>
                  </>
                )}
              </div>
            );
          })
        )}
      </div>
    </aside>
  );
}
