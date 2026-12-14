import { X } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import type { FormEvent } from "react";
import { isCloudinaryConfigured } from "../cloudinaryService";
import { validateMenuItemInput } from "../menuValidation";
import type { DefaultMenuItem, DefaultMenuPayload, MenuCategory, PendingMenuImage } from "../types";
import MenuImageUploader from "./MenuImageUploader";

interface MenuItemDialogProps {
  open: boolean;
  editingItem: DefaultMenuItem | null;
  categories: MenuCategory[];
  defaultCategoryId?: string;
  busy: boolean;
  onClose: () => void;
  onSubmit: (payload: DefaultMenuPayload, pendingFiles: File[], editingId?: string) => Promise<boolean>;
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
  const [existingImageUrls, setExistingImageUrls] = useState<string[]>([]);
  const [pendingImages, setPendingImages] = useState<PendingMenuImage[]>([]);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const pendingRef = useRef<PendingMenuImage[]>([]);
  pendingRef.current = pendingImages;

  const fallbackCategoryId = defaultCategoryId || categories[0]?._id || "";

  const revokeAllPending = (list: PendingMenuImage[]) => {
    for (const item of list) {
      URL.revokeObjectURL(item.previewUrl);
    }
  };

  useEffect(() => {
    if (!open) {
      if (pendingRef.current.length > 0) {
        revokeAllPending(pendingRef.current);
        setPendingImages([]);
      }
      return;
    }
    if (pendingRef.current.length > 0) {
      revokeAllPending(pendingRef.current);
      setPendingImages([]);
    }
    if (editingItem) {
      setName(editingItem.name ?? "");
      setCategoryId(editingItem.categoryId ?? editingItem.category?._id ?? "");
      setBasePrice(editingItem.basePrice != null ? String(editingItem.basePrice) : "");
      setCustomTaxRate(editingItem.customTaxRate != null ? String(editingItem.customTaxRate) : "");
      setDescription(editingItem.description ?? "");
      setIsVegetarian(Boolean(editingItem.isVegetarian));
      setExistingImageUrls(editingItem.images ? [...editingItem.images] : []);
    } else {
      setName("");
      setCategoryId(fallbackCategoryId);
      setBasePrice("");
      setCustomTaxRate("");
      setDescription("");
      setIsVegetarian(false);
      setExistingImageUrls([]);
    }
    setErrors({});
  }, [open, editingItem, fallbackCategoryId]);

  useEffect(() => () => {
    revokeAllPending(pendingRef.current);
  }, []);

  if (!open) return null;

  const handleAddFiles = (files: File[]) => {
    const added: PendingMenuImage[] = files.map((file, idx) => ({
      id: `${Date.now()}-${idx}-${file.name}`,
      file,
      previewUrl: URL.createObjectURL(file),
    }));
    setPendingImages((prev) => [...prev, ...added]);
    setErrors((prev) => {
      if (!prev.images) return prev;
      const next = { ...prev };
      delete next.images;
      return next;
    });
  };

  const handleRemoveExisting = (url: string) => {
    setExistingImageUrls((prev) => prev.filter((item) => item !== url));
  };

  const handleRemovePending = (id: string) => {
    setPendingImages((prev) => {
      const target = prev.find((item) => item.id === id);
      if (target) URL.revokeObjectURL(target.previewUrl);
      return prev.filter((item) => item.id !== id);
    });
  };

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    const check = validateMenuItemInput({
      name,
      categoryId,
      basePrice,
      customTaxRate,
      images: existingImageUrls,
    });
    const nextErrors = { ...check.errors };
    if (pendingImages.length > 0 && !isCloudinaryConfigured()) {
      nextErrors.images = "Chưa cấu hình Cloudinary trong admin-fe/.env.local. Hãy kiểm tra và khởi động lại npm run dev.";
    }
    if (Object.keys(nextErrors).length > 0 || !check.payload) {
      setErrors(nextErrors);
      return;
    }
    setErrors({});

    const payload: DefaultMenuPayload = {
      ...check.payload,
      description: description.trim() || undefined,
      isVegetarian,
    };

    const ok = await onSubmit(
      payload,
      pendingImages.map((item) => item.file),
      editingItem?._id,
    );
    if (ok) onClose();
  };

  return (
    <div className="menu-dialog-backdrop" role="dialog" aria-modal="true" aria-labelledby="menu-dialog-title">
      <form className="surface menu-dialog" onSubmit={handleSubmit}>
        <div className="menu-dialog-head">
          <h2 id="menu-dialog-title">{editingItem ? "Chỉnh sửa món ăn gốc" : "Thêm món ăn mới"}</h2>
          <button type="button" className="menu-icon-btn" onClick={onClose} disabled={busy} aria-label="Đóng hộp thoại">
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
            existingUrls={existingImageUrls}
            pendingImages={pendingImages}
            disabled={busy}
            error={errors.images}
            onAddFiles={handleAddFiles}
            onRemoveExisting={handleRemoveExisting}
            onRemovePending={handleRemovePending}
          />
        </div>

        <div className="menu-dialog-foot">
          <button type="button" className="button" onClick={onClose} disabled={busy}>
            Hủy
          </button>
          <button type="submit" className="button menu-primary" disabled={busy}>
            {busy
              ? (pendingImages.length > 0 ? "Đang lưu & tải ảnh..." : "Đang lưu...")
              : editingItem ? "Lưu thay đổi" : "Tạo món ăn"}
          </button>
        </div>
      </form>
    </div>
  );
}
