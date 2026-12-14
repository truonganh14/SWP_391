import { Image as ImageIcon, Upload, X } from "lucide-react";
import { useState } from "react";
import type { ChangeEvent, DragEvent } from "react";
import {
  ALLOWED_IMAGE_MIME_TYPES,
  isCloudinaryConfigured,
  MAX_MENU_IMAGES,
  validateImageFile,
} from "../cloudinaryService";
import type { PendingMenuImage } from "../types";

interface MenuImageUploaderProps {
  existingUrls: string[];
  pendingImages: PendingMenuImage[];
  disabled?: boolean;
  error?: string;
  onAddFiles: (files: File[]) => void;
  onRemoveExisting: (url: string) => void;
  onRemovePending: (id: string) => void;
}

export default function MenuImageUploader({
  existingUrls,
  pendingImages,
  disabled = false,
  error,
  onAddFiles,
  onRemoveExisting,
  onRemovePending,
}: MenuImageUploaderProps) {
  const [dragging, setDragging] = useState(false);
  const [localError, setLocalError] = useState("");
  const cloudinaryReady = isCloudinaryConfigured();

  const totalCount = existingUrls.length + pendingImages.length;
  const remainingSlots = Math.max(0, MAX_MENU_IMAGES - totalCount);
  const primaryPreview = pendingImages[0]?.previewUrl ?? existingUrls[0] ?? null;

  const acceptFiles = (rawFiles: File[]) => {
    if (disabled || rawFiles.length === 0) return;

    if (remainingSlots <= 0) {
      setLocalError(`Mỗi món chỉ hỗ trợ tối đa ${MAX_MENU_IMAGES} ảnh.`);
      return;
    }

    const candidates = rawFiles.slice(0, remainingSlots);
    const validFiles: File[] = [];
    for (const file of candidates) {
      const validationError = validateImageFile(file);
      if (validationError) {
        setLocalError(validationError);
        return;
      }
      validFiles.push(file);
    }

    if (rawFiles.length > remainingSlots) {
      setLocalError(`Chỉ chọn thêm được tối đa ${remainingSlots} ảnh (giới hạn ${MAX_MENU_IMAGES} ảnh/món).`);
    } else {
      setLocalError("");
    }

    onAddFiles(validFiles);
  };

  const handleFileChange = (event: ChangeEvent<HTMLInputElement>) => {
    const files = Array.from(event.target.files ?? []);
    event.target.value = "";
    acceptFiles(files);
  };

  const handleDragOver = (event: DragEvent<HTMLLabelElement>) => {
    event.preventDefault();
    if (!disabled) setDragging(true);
  };

  const handleDragLeave = (event: DragEvent<HTMLLabelElement>) => {
    if (!event.currentTarget.contains(event.relatedTarget as Node | null)) {
      setDragging(false);
    }
  };

  const handleDrop = (event: DragEvent<HTMLLabelElement>) => {
    event.preventDefault();
    setDragging(false);
    acceptFiles(Array.from(event.dataTransfer.files ?? []));
  };

  return (
    <div className="menu-field full">
      <label>Ảnh món ăn</label>

      <div className="menu-uploader">
        <div
          className="menu-uploader-preview"
          aria-label={primaryPreview ? "Ảnh xem trước món ăn" : "Chưa có ảnh"}
        >
          {primaryPreview ? (
            <img src={primaryPreview} alt="Xem trước ảnh món ăn" referrerPolicy="no-referrer" />
          ) : (
            <>
              <ImageIcon size={26} aria-hidden="true" />
              <span>Chưa có ảnh</span>
            </>
          )}
        </div>

        <div className="menu-uploader-controls">
          <label
            className={`menu-dropzone${dragging ? " menu-dropzone-active" : ""}${disabled || remainingSlots === 0 ? " menu-dropzone-disabled" : ""}`}
            onDragOver={handleDragOver}
            onDragLeave={handleDragLeave}
            onDrop={handleDrop}
          >
            <input
              type="file"
              accept={ALLOWED_IMAGE_MIME_TYPES.join(",")}
              multiple
              disabled={disabled || remainingSlots === 0}
              aria-label="Chọn ảnh món ăn hoặc kéo thả vào đây"
              aria-describedby="menu-image-note"
              onChange={handleFileChange}
            />
            <Upload size={20} aria-hidden="true" />
            <strong>Chọn ảnh hoặc kéo thả vào đây</strong>
            <span>JPG, PNG, WEBP, GIF · Tối đa 5 MB ({totalCount}/{MAX_MENU_IMAGES} ảnh)</span>
          </label>

          <p id="menu-image-note" className="menu-upload-hint">
            {cloudinaryReady
              ? "Ảnh chọn từ máy được xem trước tại đây và tự động tải lên Cloudinary sau khi tạo món thành công."
              : "Chưa cấu hình Cloudinary trong admin-fe/.env.local (cần khởi động lại npm run dev sau khi thêm biến môi trường)."}
          </p>

          {localError && <span className="menu-field-error" role="alert">{localError}</span>}
          {error && <span className="menu-field-error" role="alert">{error}</span>}
        </div>
      </div>

      {totalCount > 0 && (
        <div className="menu-url-preview" aria-label="Danh sách ảnh đã chọn">
          {existingUrls.map((src, i) => (
            <div key={`saved-${src}-${i}`} className="menu-preview-item">
              <img src={src} alt={`Ảnh đã lưu ${i + 1}`} loading="lazy" referrerPolicy="no-referrer" />
              <button
                type="button"
                className="menu-preview-remove"
                disabled={disabled}
                aria-label={`Bỏ ảnh đã lưu ${i + 1}`}
                onClick={() => onRemoveExisting(src)}
              >
                <X size={11} />
              </button>
            </div>
          ))}
          {pendingImages.map((img, i) => (
            <div key={img.id} className="menu-preview-item">
              <img src={img.previewUrl} alt={`Ảnh mới chọn ${i + 1}`} />
              <span className="menu-preview-badge">Chờ tải</span>
              <button
                type="button"
                className="menu-preview-remove"
                disabled={disabled}
                aria-label={`Bỏ ảnh mới ${img.file.name}`}
                onClick={() => onRemovePending(img.id)}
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
