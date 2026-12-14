import { ImagePlus, Link2, LoaderCircle, Plus, Trash2, X } from "lucide-react";
import { useRef, useState } from "react";
import type { ChangeEvent } from "react";
import {
  ALLOWED_IMAGE_MIME_TYPES,
  isCloudinaryConfigured,
  MAX_MENU_IMAGES,
  uploadMenuImageToCloudinary,
  validateImageFile,
} from "../cloudinaryService";

interface MenuImageUploaderProps {
  imageUrls: string[];
  disabled?: boolean;
  error?: string;
  onChange: (nextUrls: string[]) => void;
  onUploadingChange?: (uploading: boolean) => void;
}

export default function MenuImageUploader({
  imageUrls,
  disabled = false,
  error,
  onChange,
  onUploadingChange,
}: MenuImageUploaderProps) {
  const fileInputRef = useRef<HTMLInputElement>(null);
  const [uploading, setUploading] = useState(false);
  const [uploadError, setUploadError] = useState("");
  const cloudinaryReady = isCloudinaryConfigured();

  const nonEmptyUrls = imageUrls.map((u) => u.trim()).filter(Boolean);
  const validPreviewUrls = nonEmptyUrls.filter((u) => /^https?:\/\/.+/i.test(u));

  const setUploadState = (active: boolean) => {
    setUploading(active);
    onUploadingChange?.(active);
  };

  const handleFileSelect = async (event: ChangeEvent<HTMLInputElement>) => {
    const files = Array.from(event.target.files ?? []);
    event.target.value = "";
    if (files.length === 0) return;

    const existing = imageUrls.map((u) => u.trim()).filter(Boolean);
    const remainingSlots = MAX_MENU_IMAGES - existing.length;
    if (remainingSlots <= 0) {
      setUploadError(`Mỗi món chỉ hỗ trợ tối đa ${MAX_MENU_IMAGES} ảnh.`);
      return;
    }

    const selected = files.slice(0, remainingSlots);
    for (const file of selected) {
      const validationError = validateImageFile(file);
      if (validationError) {
        setUploadError(validationError);
        return;
      }
    }

    setUploadError("");
    setUploadState(true);
    try {
      const uploadedUrls: string[] = [];
      for (const file of selected) {
        const result = await uploadMenuImageToCloudinary(file);
        uploadedUrls.push(result.secureUrl);
      }
      const merged = [...existing];
      for (const url of uploadedUrls) {
        if (!merged.includes(url)) merged.push(url);
      }
      onChange(merged.length > 0 ? merged : [""]);
      if (files.length > remainingSlots) {
        setUploadError(`Đã tải lên ${selected.length} ảnh (giới hạn tối đa ${MAX_MENU_IMAGES} ảnh/món).`);
      }
    } catch (err) {
      setUploadError(err instanceof Error ? err.message : "Tải ảnh lên Cloudinary thất bại.");
    } finally {
      setUploadState(false);
    }
  };

  const handleRemoveUrl = (targetIndex: number) => {
    const next = imageUrls.filter((_, idx) => idx !== targetIndex);
    onChange(next.length > 0 ? next : [""]);
  };

  const handleRemovePreview = (urlToRemove: string) => {
    const next = imageUrls.filter((u) => u.trim() !== urlToRemove);
    onChange(next.length > 0 ? next : [""]);
  };

  return (
    <div className="menu-field full">
      <div className="menu-field-head">
        <label className="menu-label-icon">
          <Link2 size={14} aria-hidden="true" />
          Ảnh món ăn (Cloudinary hoặc URL http/https)
        </label>
        <div className="menu-row-actions">
          <input
            ref={fileInputRef}
            type="file"
            accept={ALLOWED_IMAGE_MIME_TYPES.join(",")}
            multiple
            className="menu-file-input-hidden"
            aria-label="Chọn ảnh món ăn để tải lên Cloudinary"
            onChange={(e) => void handleFileSelect(e)}
            disabled={disabled || uploading || !cloudinaryReady}
          />
          <button
            type="button"
            className="button button-small menu-primary"
            disabled={disabled || uploading || !cloudinaryReady || nonEmptyUrls.length >= MAX_MENU_IMAGES}
            onClick={() => fileInputRef.current?.click()}
            title={
              cloudinaryReady
                ? "Chọn ảnh từ máy để tải trực tiếp lên Cloudinary"
                : "Chưa cấu hình VITE_CLOUDINARY_CLOUD_NAME / VITE_CLOUDINARY_UPLOAD_PRESET"
            }
          >
            {uploading ? (
              <LoaderCircle size={13} className="menu-spin" aria-hidden="true" />
            ) : (
              <ImagePlus size={13} aria-hidden="true" />
            )}
            {uploading ? "Đang tải ảnh..." : "Tải ảnh từ máy"}
          </button>
          <button
            type="button"
            className="button button-small"
            disabled={disabled || uploading || imageUrls.length >= MAX_MENU_IMAGES}
            onClick={() => onChange([...imageUrls, ""])}
          >
            <Plus size={13} aria-hidden="true" /> Thêm link ảnh
          </button>
        </div>
      </div>

      {!cloudinaryReady && (
        <span className="menu-upload-hint">
          Chưa cấu hình Cloudinary trong biến môi trường — bạn vẫn có thể dán URL ảnh http/https bên dưới.
        </span>
      )}

      <div className="menu-url-list">
        {imageUrls.map((url, idx) => (
          <div key={idx} className="menu-url-row">
            <input
              className="menu-input"
              type="url"
              value={url}
              disabled={disabled || uploading}
              onChange={(e) => {
                const val = e.target.value;
                onChange(imageUrls.map((item, i) => (i === idx ? val : item)));
              }}
              placeholder="https://res.cloudinary.com/... hoặc link ảnh http/https"
              aria-label={`Link ảnh món thứ ${idx + 1}`}
            />
            {imageUrls.length > 1 && (
              <button
                type="button"
                className="menu-icon-btn"
                disabled={disabled || uploading}
                aria-label={`Xóa link ảnh ${idx + 1}`}
                onClick={() => handleRemoveUrl(idx)}
              >
                <Trash2 size={14} />
              </button>
            )}
          </div>
        ))}
      </div>

      {uploadError && <span className="menu-field-error" role="alert">{uploadError}</span>}
      {error && <span className="menu-field-error" role="alert">{error}</span>}

      {validPreviewUrls.length > 0 && (
        <div className="menu-url-preview" aria-label="Xem trước ảnh món ăn">
          {validPreviewUrls.map((src, i) => (
            <div key={`${src}-${i}`} className="menu-preview-item">
              <img src={src} alt={`Xem trước ${i + 1}`} loading="lazy" />
              <button
                type="button"
                className="menu-preview-remove"
                disabled={disabled || uploading}
                aria-label={`Bỏ ảnh xem trước ${i + 1}`}
                onClick={() => handleRemovePreview(src)}
              >
                <X size={11} />
              </button>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
