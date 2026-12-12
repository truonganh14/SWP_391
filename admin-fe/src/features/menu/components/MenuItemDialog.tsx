import { X } from "lucide-react";
import { useEffect, useState } from "react";
import type { FormEvent } from "react";
import { validateMenuItemInput } from "../menuValidation";
import type { DefaultMenuItem, DefaultMenuPayload, MenuCategory } from "../types";
import MenuImageUploader from "./MenuImageUploader";

interface MenuItemDialogProps {
  open: boolean;
  editingItem: DefaultMenuItem | null;
  categories: MenuCategory[];
  defaultCategoryId?: string;
  busy: boolean;
  onClose: () => void;
  onSubmit: (payload: DefaultMenuPayload, editingId?: string) => Promise<boolean>;
}

export default function MenuItemDialog({
  open,
  editingItem,
  categories,
  defaultCategoryId,
  busy,
  onClose,
  onSubmit,
}: MenuItemDialogProps) {
  const [name, setName] = useState("");
  const [categoryId, setCategoryId] = useState("");
  const [basePrice, setBasePrice] = useState("");
  const [customTaxRate, setCustomTaxRate] = useState("");
  const [description, setDescription] = useState("");
  const [isVegetarian, setIsVegetarian] = useState(false);
  const [imageUrls, setImageUrls] = useState<string[]>([""]);
  const [uploadingImage, setUploadingImage] = useState(false);
  const [errors, setErrors] = useState<Record<string, string>>({});

  const fallbackCategoryId = defaultCategoryId || categories[0]?._id || "";

  useEffect(() => {
    if (!open) return;
    if (editingItem) {
      setName(editingItem.name ?? "");
      setCategoryId(editingItem.categoryId ?? editingItem.category?._id ?? "");
      setBasePrice(editingItem.basePrice != null ? String(editingItem.basePrice) : "");
      setCustomTaxRate(editingItem.customTaxRate != null ? String(editingItem.customTaxRate) : "");
      setDescription(editingItem.description ?? "");
      setIsVegetarian(Boolean(editingItem.isVegetarian));
      setImageUrls(editingItem.images && editingItem.images.length > 0 ? editingItem.images : [""]);
    } else {
      setName("");
      setCategoryId(fallbackCategoryId);
      setBasePrice("");
      setCustomTaxRate("");
      setDescription("");
      setIsVegetarian(false);
      setImageUrls([""]);
    }
    setErrors({});
  }, [open, editingItem, fallbackCategoryId]);

  if (!open) return null;

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (uploadingImage) return;
    const check = validateMenuItemInput({
      name,
      categoryId,
      basePrice,
      customTaxRate,
      images: imageUrls,
    });
    if (!check.valid || !check.payload) {
      setErrors(check.errors);
      return;
    }
    setErrors({});

    const payload: DefaultMenuPayload = {
      ...check.payload,
      description: description.trim() || undefined,
      isVegetarian,
    };

    const ok = await onSubmit(payload, editingItem?._id);
    if (ok) onClose();
  };

  return (
    <div className="menu-dialog-backdrop" role="dialog" aria-modal="true" aria-labelledby="menu-dialog-title">
      <form className="surface menu-dialog" onSubmit={handleSubmit}>
        <div className="menu-dialog-head">
          <h2 id="menu-dialog-title">{editingItem ? "Chỉnh sửa món ăn gốc" : "Thêm món ăn mới"}</h2>
          <button type="button" className="menu-icon-btn" onClick={onClose} aria-label="Đóng hộp thoại">
            <X size={16} />
          </button>
        </div>

        <div className="menu-form-grid">
          <div className="menu-field full">
            <label htmlFor="dish-name">Tên món ăn *</label>
            <input
              id="dish-name"
              className="menu-input"
              type="text"
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="Ví dụ: Phở bò đặc biệt"
              maxLength={120}
            />
            {errors.name && <span className="menu-field-error">{errors.name}</span>}
          </div>

          <div className="menu-field">
            <label htmlFor="dish-category">Danh mục *</label>
            <select
              id="dish-category"
              className="menu-select"
              value={categoryId}
              onChange={(e) => setCategoryId(e.target.value)}
            >
              <option value="">-- Chọn danh mục --</option>
              {categories.map((cat) => (
                <option key={cat._id} value={cat._id}>
                  {cat.name}{!cat.isActive ? " (Đang ẩn)" : ""}
                </option>
              ))}
            </select>
            {errors.categoryId && <span className="menu-field-error">{errors.categoryId}</span>}
          </div>

          <div className="menu-field">
            <label htmlFor="dish-price">Giá gốc (VNĐ, &gt; 0) *</label>
            <input
              id="dish-price"
              className="menu-input"
              type="number"
              min="1"
              step="1000"
              value={basePrice}
              onChange={(e) => setBasePrice(e.target.value)}
              placeholder="55000"
            />
            {errors.basePrice && <span className="menu-field-error">{errors.basePrice}</span>}
          </div>

          <div className="menu-field">
            <label htmlFor="dish-tax">Thuế VAT riêng (%, để trống = dùng mặc định)</label>
            <input
              id="dish-tax"
              className="menu-input"
              type="number"
              min="0"
              max="100"
              step="0.5"
              value={customTaxRate}
              onChange={(e) => setCustomTaxRate(e.target.value)}
              placeholder="Mặc định nhà hàng"
            />
            {errors.customTaxRate && <span className="menu-field-error">{errors.customTaxRate}</span>}
          </div>

          <div className="menu-field">
            <label htmlFor="dish-veg">Tùy chọn món chay</label>
            <label className="menu-inline-check">
              <input
                id="dish-veg"
                type="checkbox"
                checked={isVegetarian}
                onChange={(e) => setIsVegetarian(e.target.checked)}
              />
              Món ăn chay
            </label>
          </div>

          <div className="menu-field full">
            <label htmlFor="dish-desc">Mô tả món ăn</label>
            <textarea
              id="dish-desc"
              className="menu-textarea"
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Mô tả hương vị, khẩu phần hoặc lưu ý phục vụ..."
              maxLength={500}
            />
          </div>

          <MenuImageUploader
            imageUrls={imageUrls}
            disabled={busy}
            error={errors.images}
            onChange={setImageUrls}
            onUploadingChange={setUploadingImage}
          />
        </div>

        <div className="menu-dialog-foot">
          <button type="button" className="button" onClick={onClose} disabled={busy || uploadingImage}>
            Hủy
          </button>
          <button type="submit" className="button menu-primary" disabled={busy || uploadingImage}>
            {uploadingImage ? "Đang tải ảnh..." : busy ? "Đang lưu..." : editingItem ? "Lưu thay đổi" : "Tạo món ăn"}
          </button>
        </div>
      </form>
    </div>
  );
}
