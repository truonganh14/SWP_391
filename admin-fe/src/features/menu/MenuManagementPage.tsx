import { Link } from "react-router-dom";
import { Plus, RefreshCw } from "lucide-react";
import { useState } from "react";
import CategorySidebar from "./components/CategorySidebar";
import MenuItemDialog from "./components/MenuItemDialog";
import MenuItemTable from "./components/MenuItemTable";
import { useMenuManagement } from "./hooks/useMenuManagement";
import type { DefaultMenuItem, DefaultMenuPayload } from "./types";
import "./menu.css";

interface MenuManagementPageProps {
  token: string;
  restaurantName: string;
  onExpired: () => void;
  onNotice: (message: string) => void;
}

export default function MenuManagementPage({
  token,
  restaurantName,
  onExpired,
  onNotice,
}: MenuManagementPageProps) {
  const {
    categories,
    items,
    pagination,
    filter,
    setFilter,
    loading,
    busy,
    error,
    clearError,
    refreshAll,
    createCategory,
    updateCategory,
    toggleCategoryActive,
    deleteCategory,
    createMenuItem,
    updateMenuItem,
    toggleMenuItemActive,
    deleteMenuItem,
    deleteManyMenuItems,
  } = useMenuManagement({ token, onExpired, onNotice });

  const [dialogOpen, setDialogOpen] = useState(false);
  const [editingItem, setEditingItem] = useState<DefaultMenuItem | null>(null);

  const handleSaveItem = async (payload: DefaultMenuPayload, pendingFiles: File[], editingId?: string) => {
    if (editingId) {
      return updateMenuItem(editingId, payload, pendingFiles);
    }
    return createMenuItem(payload, pendingFiles);
  };

  return (
    <section className="menu-page">
      <header className="menu-header">
        <div>
          <h1>Thực đơn gốc &amp; Danh mục</h1>
          <p>
            Quản lý danh mục và thực đơn dùng chung cho toàn chuỗi nhà hàng <strong>{restaurantName}</strong>.
          </p>
        </div>
        <div className="menu-header-actions">
          <Link to="/inventory?tab=recipes">Định lượng món</Link>
          <button
            type="button"
            className="button"
            disabled={loading || busy}
            onClick={() => void refreshAll()}
          >
            <RefreshCw size={15} aria-hidden="true" />
            Làm mới
          </button>
          <button
            type="button"
            className="button menu-primary"
            disabled={categories.length === 0 || busy}
            onClick={() => {
              setEditingItem(null);
              setDialogOpen(true);
            }}
            title={categories.length === 0 ? "Hãy tạo ít nhất 1 danh mục trước" : "Thêm món mới"}
          >
            <Plus size={16} aria-hidden="true" />
            Thêm món mới
          </button>
        </div>
      </header>

      {error && (
        <div className="menu-alert" role="alert">
          <span>{error}</span>
          <button type="button" className="button button-small" onClick={clearError}>
            Đóng
          </button>
        </div>
      )}

      <div className="menu-workspace">
        <CategorySidebar
          categories={categories}
          selectedCategoryId={filter.categoryId ?? ""}
          busy={busy}
          onSelectCategory={(categoryId) =>
            setFilter((prev) => ({ ...prev, categoryId, page: 1 }))
          }
          onCreate={createCategory}
          onUpdate={updateCategory}
          onToggleActive={toggleCategoryActive}
          onDelete={deleteCategory}
        />

        <MenuItemTable
          items={items}
          pagination={pagination}
          filter={filter}
          loading={loading}
          busy={busy}
          onFilterChange={setFilter}
          onEdit={(item) => {
            setEditingItem(item);
            setDialogOpen(true);
          }}
          onToggleActive={toggleMenuItemActive}
          onDelete={deleteMenuItem}
          onDeleteMany={deleteManyMenuItems}
        />
      </div>

      <MenuItemDialog
        open={dialogOpen}
        editingItem={editingItem}
        categories={categories}
        defaultCategoryId={filter.categoryId}
        busy={busy}
        onClose={() => {
          setDialogOpen(false);
          setEditingItem(null);
        }}
        onSubmit={handleSaveItem}
      />
    </section>
  );
}
