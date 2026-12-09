import { Image, LoaderCircle, Upload, X } from "lucide-react";
import { useEffect, useRef, useState } from "react";

const types = ["image/jpeg", "image/png", "image/webp", "image/gif"];
const maxSize = 5 * 1024 * 1024;
const defaultLogo = "https://static.vecteezy.com/system/resources/thumbnails/009/292/244/small/default-avatar-icon-of-social-media-user-vector.jpg";

export default function RestaurantLogoPreview({ logoLink }: { logoLink: string | null }) {
  const [preview, setPreview] = useState<string>();
  const [brokenLink, setBrokenLink] = useState<string>();
  const [loading, setLoading] = useState(false);
  const [dragging, setDragging] = useState(false);
  const [error, setError] = useState("");
  const pending = useRef<string>(null);
  const savedLink = logoLink && logoLink !== defaultLogo && /^https?:\/\//i.test(logoLink) ? logoLink : undefined;
  const image = preview ?? (savedLink !== brokenLink ? savedLink : undefined);

  useEffect(() => () => { if (preview) URL.revokeObjectURL(preview); }, [preview]);
  useEffect(() => () => {
    if (pending.current) URL.revokeObjectURL(pending.current);
    pending.current = null;
  }, []);

  async function select(file?: File) {
    if (!file) return;
    if (pending.current) URL.revokeObjectURL(pending.current);
    pending.current = null;
    setLoading(false);
    setError("");
    if (!types.includes(file.type)) return setError("Chọn ảnh JPG, PNG, WEBP hoặc GIF.");
    if (!file.size || file.size > maxSize) return setError("Ảnh phải có dung lượng lớn hơn 0 và tối đa 5 MB.");

    const url = URL.createObjectURL(file);
    pending.current = url;
    setLoading(true);
    const candidate = new window.Image();
    candidate.src = url;
    try {
      await candidate.decode();
      if (pending.current === url) setPreview(url);
    } catch {
      URL.revokeObjectURL(url);
      if (pending.current === url) setError("Không thể đọc ảnh này. Vui lòng chọn tệp ảnh hợp lệ.");
    } finally {
      if (pending.current === url) {
        pending.current = null;
        setLoading(false);
      }
    }
  }

  return (
    <div className="restaurant-logo">
      <div className="restaurant-logo-image" aria-label={image ? undefined : "Chưa có logo"}>
        {image ? <img src={image} alt={preview ? "Logo xem trước" : "Logo nhà hàng"} referrerPolicy="no-referrer"
          onError={() => { if (!preview) setBrokenLink(image); }} />
          : <><Image size={26} aria-hidden="true" /><span>Chưa có logo</span></>}
      </div>
      <div className="restaurant-logo-controls">
        <label className={`restaurant-dropzone${dragging ? " restaurant-dropzone-active" : ""}`}
          onDragOver={(event) => { event.preventDefault(); setDragging(true); }}
          onDragLeave={(event) => {
            if (!event.currentTarget.contains(event.relatedTarget as Node | null)) setDragging(false);
          }}
          onDrop={(event) => {
            event.preventDefault();
            setDragging(false);
            void select(event.dataTransfer.files[0]);
          }}>
          <input type="file" accept={types.join(",")} aria-label="Chọn ảnh logo" aria-describedby="logo-note"
            onChange={(event) => {
              void select(event.target.files?.[0]);
              event.target.value = "";
            }} />
          {loading ? <LoaderCircle className="restaurant-spin" size={20} aria-hidden="true" /> : <Upload size={20} aria-hidden="true" />}
          <strong>{loading ? "Đang đọc ảnh..." : "Chọn ảnh hoặc kéo thả vào đây"}</strong>
          <span>JPG, PNG, WEBP, GIF · Tối đa 5 MB</span>
        </label>
        <p id="logo-note" className="restaurant-muted">Ảnh chọn từ máy chỉ dùng để xem trước. Tải ảnh lên sẽ cần dịch vụ lưu trữ.</p>
        {loading && <span className="restaurant-visually-hidden" role="status">Đang đọc ảnh</span>}
        {error && <p className="restaurant-error" role="alert">{error}</p>}
        {preview && <button type="button" className="button" onClick={() => {
          if (pending.current) URL.revokeObjectURL(pending.current);
          pending.current = null;
          setLoading(false);
          setPreview(undefined);
          setError("");
        }}><X size={15} aria-hidden="true" /> Bỏ ảnh xem trước</button>}
      </div>
    </div>
  );
}
