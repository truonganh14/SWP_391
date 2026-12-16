import {
  AlertTriangle, Building2, CalendarDays, CheckCircle2, Download, FileSpreadsheet,
  Image as ImageIcon, Layers, LayoutGrid, LoaderCircle, Upload, Utensils, X,
} from "lucide-react";
import { useEffect, useEffectEvent, useMemo, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { branchListPath, BranchApiError } from "@/features/branches/branch";
import { formatCurrency } from "@/features/analytics/analytics";
import { isCloudinaryConfigured, validateImageFile } from "@/features/menu/cloudinaryService";
import { MenuApiError } from "@/features/menu/menuService";
import type { RestaurantProfile } from "@/features/restaurant/restaurant";
import {
  executeRestaurantImport,
  MAX_IMPORT_FILE_SIZE_BYTES,
  parseRestaurantWorkbook,
  TEMPLATE_DOWNLOAD_URL,
  validateMenuItemRow,
} from "./restaurantImport";
import type { ImportMenuItemRow, ImportProgress, ImportSummary, ParsedRestaurantSeed } from "./restaurantImport";
import { parseXlsxBuffer, XlsxParseError } from "./xlsxParser";
import "./restaurantImport.css";

interface Props {
  token: string;
  restaurant: RestaurantProfile;
  dashboardPath: string;
  onExpired: () => void;
  onNotice?: (message: string) => void;
}

type PreviewTab = "menu" | "quotas" | "rooms" | "branches";

const dateFormatter = new Intl.DateTimeFormat("vi-VN", { dateStyle: "full" });

function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

export default function RestaurantImportPage({ token, restaurant, dashboardPath, onExpired, onNotice }: Props) {
  const [selectedFile, setSelectedFile] = useState<{ name: string; size: number } | null>(null);
  const [dragging, setDragging] = useState(false);
  const [parsing, setParsing] = useState(false);
  const [parseError, setParseError] = useState("");
  const [seed, setSeed] = useState<ParsedRestaurantSeed | null>(null);
  const [activeTab, setActiveTab] = useState<PreviewTab>("menu");
  const [fallbackToExistingBranch, setFallbackToExistingBranch] = useState(true);

  const [importing, setImporting] = useState(false);
  const [progress, setProgress] = useState<ImportProgress | null>(null);
  const [summary, setSummary] = useState<ImportSummary | null>(null);
  const [importError, setImportError] = useState("");

  const importAbortRef = useRef<AbortController | null>(null);
  const previewUrlsRef = useRef<string[]>([]);
  const cloudinaryReady = isCloudinaryConfigured();
  const currency = restaurant.settings?.currency?.trim() || "VND";

  const expire = useEffectEvent(onExpired);

  useEffect(() => {
    document.title = `Nhập dữ liệu đầu vào · ${restaurant.name} | DineAura`;
  }, [restaurant.name]);

  useEffect(() => () => {
    importAbortRef.current?.abort();
    for (const url of previewUrlsRef.current) URL.revokeObjectURL(url);
    previewUrlsRef.current = [];
  }, []);

  function clearPreviewUrls() {
    for (const url of previewUrlsRef.current) URL.revokeObjectURL(url);
    previewUrlsRef.current = [];
  }

  async function handleSelectFile(file?: File) {
    if (!file) return;
    setParseError("");
    setImportError("");
    setSummary(null);

    const lower = file.name.toLowerCase();
    if (!lower.endsWith(".xlsx")) {
      setParseError("Vui lòng chọn file Excel định dạng .xlsx (bạn có thể tải file mẫu ở góc trên phải).");
      return;
    }
    if (!file.size || file.size > MAX_IMPORT_FILE_SIZE_BYTES) {
      setParseError("File Excel phải có dung lượng lớn hơn 0 và tối đa 25 MB.");
      return;
    }

    setParsing(true);
    clearPreviewUrls();
    try {
      const buffer = await file.arrayBuffer();
      const workbook = await parseXlsxBuffer(buffer);
      const parsed = parseRestaurantWorkbook(workbook);
      // Create preview ObjectURLs for images embedded directly inside the Excel file
      const hydratedMenuItems = parsed.menuItems.map((item) => {
        if (!item.pendingImageFile) return item;
        const previewUrl = URL.createObjectURL(item.pendingImageFile);
        previewUrlsRef.current.push(previewUrl);
        return { ...item, pendingImagePreview: previewUrl };
      });
      setSelectedFile({ name: file.name, size: file.size });
      setSeed({ ...parsed, menuItems: hydratedMenuItems });
      if (parsed.menuItems.length > 0) setActiveTab("menu");
      else if (parsed.roomsTables.length > 0) setActiveTab("rooms");
      else setActiveTab("branches");
    } catch (failure) {
      setSelectedFile(null);
      setSeed(null);
      setParseError(
        failure instanceof XlsxParseError
          ? failure.message
          : "Không thể đọc file Excel này. Hãy kiểm tra lại định dạng .xlsx hoặc dùng file mẫu.",
      );
    } finally {
      setParsing(false);
    }
  }

  function handleReset() {
    importAbortRef.current?.abort();
    clearPreviewUrls();
    setSelectedFile(null);
    setSeed(null);
    setParseError("");
    setImportError("");
    setSummary(null);
    setProgress(null);
  }

  function updateMenuItemImageUrl(itemId: string, nextUrl: string) {
    setSeed((current) => {
      if (!current) return current;
      const seen = new Set<string>();
      const updatedItems = current.menuItems.map((item) => {
        const key = item.name.trim().toLowerCase();
        const isDup = Boolean(key) && seen.has(key);
        if (key) seen.add(key);
        if (item.id !== itemId) return item;
        const next: ImportMenuItemRow = {
          ...item,
          imageUrl: nextUrl,
          pendingImageFile: nextUrl.trim() ? null : item.pendingImageFile,
          pendingImagePreview: nextUrl.trim() ? null : item.pendingImagePreview,
        };
        next.errors = validateMenuItemRow(next, isDup);
        return next;
      });
      const totalErrors =
        current.branches.reduce((acc, r) => acc + r.errors.length, 0)
        + current.roomsTables.reduce((acc, r) => acc + r.errors.length, 0)
        + updatedItems.reduce((acc, r) => acc + r.errors.length, 0)
        + current.quotas.reduce((acc, r) => acc + r.errors.length, 0);
      return { ...current, menuItems: updatedItems, totalErrors };
    });
  }

  function attachLocalImage(itemId: string, file?: File) {
    if (!file) return;
    const err = validateImageFile(file);
    if (err) {
      setImportError(err);
      return;
    }
    setImportError("");
    const previewUrl = URL.createObjectURL(file);
    previewUrlsRef.current.push(previewUrl);
    setSeed((current) => {
      if (!current) return current;
      const updatedItems = current.menuItems.map((item) =>
        item.id === itemId
          ? { ...item, pendingImageFile: file, pendingImagePreview: previewUrl, imageUrl: "" }
          : item,
      );
      return { ...current, menuItems: updatedItems };
    });
  }

  async function handleRunImport() {
    if (!seed || seed.totalErrors > 0 || importing) return;
    setImportError("");
    setSummary(null);
    setImporting(true);
    const controller = new AbortController();
    importAbortRef.current = controller;

    try {
      const result = await executeRestaurantImport({
        token,
        restaurantId: restaurant.id,
        seed,
        fallbackToExistingBranch,
        signal: controller.signal,
        onProgress: setProgress,
      });
      setSummary(result);
      onNotice?.(
        `Đã nạp dữ liệu quán: ${result.branchesCreated} chi nhánh, ${result.roomsCreated} phòng, ${result.tablesCreated} bàn, ${result.menuItemsCreated} món, ${result.quotasApplied} định mức suất.`,
      );
    } catch (failure) {
      if (controller.signal.aborted) return;
      if (
        (failure instanceof BranchApiError && failure.status === 401)
        || (failure instanceof MenuApiError && failure.status === 401)
      ) {
        expire();
        return;
      }
      setImportError(failure instanceof Error ? failure.message : "Không thể hoàn tất nạp dữ liệu đầu vào.");
    } finally {
      if (importAbortRef.current === controller) importAbortRef.current = null;
      setImporting(false);
    }
  }

  const uniqueRoomsCount = useMemo(() => {
    if (!seed) return 0;
    const set = new Set(seed.roomsTables.map((r) => `${r.branchName.trim().toLowerCase()}|${r.roomName.trim().toLowerCase()}`));
    return set.size;
  }, [seed]);

  const progressPct = progress && progress.total > 0
    ? Math.round((progress.completed / progress.total) * 100)
    : 0;

  return (
    <div className="seed-page">
      <header className="seed-header">
        <div>
          <h1>Nhập dữ liệu đầu vào cho quán</h1>
          <p className="seed-header-meta">
            <CalendarDays size={15} aria-hidden="true" />
            {dateFormatter.format(new Date())} · Nhà hàng: <strong>{restaurant.name}</strong>
          </p>
        </div>

        <div className="seed-header-actions">
          <a
            href={TEMPLATE_DOWNLOAD_URL}
            download="dineaura-restaurant-seed-template.xlsx"
            className="button"
          >
            <Download size={15} aria-hidden="true" /> Tải file Excel mẫu (.xlsx)
          </a>
          {seed && (
            <button
              type="button"
              className="button seed-btn-primary"
              disabled={importing || seed.totalErrors > 0 || (seed.branches.length + seed.roomsTables.length + seed.menuItems.length + seed.quotas.length === 0)}
              onClick={() => void handleRunImport()}
            >
              {importing ? <LoaderCircle size={15} className="seed-spin" aria-hidden="true" /> : <Upload size={15} aria-hidden="true" />}
              {importing ? "Đang nạp dữ liệu..." : "Nạp dữ liệu vào quán"}
            </button>
          )}
        </div>
      </header>

      {/* UPLOAD CARD — matching Cài Đặt Hệ Thống dropzone UI */}
      <section className="surface seed-card" aria-labelledby="seed-upload-title">
        <div className="seed-card-head">
          <span className="tile-icon"><FileSpreadsheet size={20} aria-hidden="true" /></span>
          <div>
            <h2 id="seed-upload-title">File Excel khởi tạo nhà hàng</h2>
            <p>Nạp đồng loạt chi nhánh, sơ đồ phòng/bàn, danh mục và toàn bộ thực đơn kèm ảnh món ăn trong một lần.</p>
          </div>
        </div>

        <div className="seed-upload-row">
          <div className={`seed-file-badge${selectedFile ? " loaded" : ""}`}>
            <FileSpreadsheet size={28} aria-hidden="true" />
            {selectedFile ? (
              <>
                <strong title={selectedFile.name}>{selectedFile.name}</strong>
                <span>{formatFileSize(selectedFile.size)}</span>
              </>
            ) : (
              <span>Chưa chọn file</span>
            )}
          </div>

          <div className="seed-upload-controls">
            <label
              className={`seed-dropzone${dragging ? " seed-dropzone-active" : ""}`}
              onDragOver={(event) => {
                event.preventDefault();
                setDragging(true);
              }}
              onDragLeave={(event) => {
                if (!event.currentTarget.contains(event.relatedTarget as Node | null)) setDragging(false);
              }}
              onDrop={(event) => {
                event.preventDefault();
                setDragging(false);
                void handleSelectFile(event.dataTransfer.files[0]);
              }}
            >
              <input
                type="file"
                accept=".xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                aria-label="Chọn file Excel nhập dữ liệu đầu vào"
                disabled={parsing || importing}
                onChange={(event) => {
                  void handleSelectFile(event.target.files?.[0]);
                  event.target.value = "";
                }}
              />
              {parsing ? (
                <LoaderCircle className="seed-spin" size={22} aria-hidden="true" />
              ) : (
                <Upload size={22} aria-hidden="true" />
              )}
              <strong>{parsing ? "Đang đọc file Excel..." : "Chọn file Excel hoặc kéo thả vào đây"}</strong>
              <span>XLSX · Tối đa 25 MB (hỗ trợ ảnh chèn trực tiếp trong ô Excel)</span>
            </label>

            <p className="seed-note">
              Tải file Excel mẫu có sẵn dữ liệu giả lập, chèn ảnh món ăn trực tiếp vào cột <code>anh_mon_an</code> (Insert → Picture) hoặc dán link ảnh, rồi kéo thả vào khung trên.
            </p>

            {selectedFile && !importing && (
              <div>
                <button type="button" className="button button-small" onClick={handleReset}>
                  <X size={14} aria-hidden="true" /> Bỏ file đã chọn
                </button>
              </div>
            )}
          </div>
        </div>

        {parseError && (
          <div className="seed-error" role="alert">
            <AlertTriangle size={16} aria-hidden="true" />
            <span>{parseError}</span>
          </div>
        )}

        {importError && (
          <div className="seed-error" role="alert">
            <AlertTriangle size={16} aria-hidden="true" />
            <span>{importError}</span>
          </div>
        )}

        {importing && progress && (
          <div className="seed-progress" role="status">
            <div style={{ display: "flex", justifyContent: "space-between", fontSize: 13 }}>
              <span>{progress.step}</span>
              <strong>{progressPct}%</strong>
            </div>
            <div className="seed-progress-track">
              <div className="seed-progress-fill" style={{ width: `${progressPct}%` }} />
            </div>
          </div>
        )}

        {summary && (
          <div className="seed-success" role="status">
            <div style={{ display: "flex", alignItems: "center", gap: 8, fontWeight: 700 }}>
              <CheckCircle2 size={18} aria-hidden="true" />
              <span>Hoàn tất nạp dữ liệu đầu vào cho quán!</span>
            </div>

            <div className="seed-summary-grid">
              <div className="seed-summary-item">
                <span>Chi nhánh</span>
                <strong>+{summary.branchesCreated} mới ({summary.branchesReused} sẵn có)</strong>
              </div>
              <div className="seed-summary-item">
                <span>Phòng / Khu vực</span>
                <strong>+{summary.roomsCreated} mới ({summary.roomsReused} sẵn có)</strong>
              </div>
              <div className="seed-summary-item">
                <span>Bàn</span>
                <strong>+{summary.tablesCreated} mới ({summary.tablesSkipped} bỏ qua)</strong>
              </div>
              <div className="seed-summary-item">
                <span>Thực đơn &amp; Định mức</span>
                <strong>+{summary.menuItemsCreated} món · {summary.quotasApplied} định mức ({summary.imagesUploaded} ảnh)</strong>
              </div>
            </div>

            {summary.warnings.length > 0 && (
              <div className="seed-warning">
                <AlertTriangle size={16} aria-hidden="true" style={{ flexShrink: 0, marginTop: 2 }} />
                <div>
                  <strong>Lưu ý ({summary.warnings.length}):</strong>
                  <ul style={{ margin: "4px 0 0 18px" }}>
                    {summary.warnings.map((w, idx) => <li key={idx}>{w}</li>)}
                  </ul>
                </div>
              </div>
            )}

            {summary.failures.length > 0 && (
              <div className="seed-error" style={{ alignItems: "flex-start" }}>
                <AlertTriangle size={16} aria-hidden="true" style={{ flexShrink: 0, marginTop: 2 }} />
                <div>
                  <strong>Một số dòng chưa nạp được ({summary.failures.length}):</strong>
                  <ul style={{ margin: "4px 0 0 18px" }}>
                    {summary.failures.map((f, idx) => <li key={idx}>{f}</li>)}
                  </ul>
                </div>
              </div>
            )}

            <div className="seed-summary-links">
              <Link to={branchListPath(dashboardPath)} className="button button-small">
                <Building2 size={14} /> Xem danh sách Chi nhánh
              </Link>
              <Link to="/menu" className="button button-small">
                <Utensils size={14} /> Xem Thực đơn gốc
              </Link>
            </div>
          </div>
        )}
      </section>

      {/* PREVIEW & EDITABLE DISH IMAGES */}
      {seed && (
        <section className="surface seed-card" aria-label="Xem trước dữ liệu từ file Excel">
          <div className="seed-stats">
            <div className="seed-stat">
              <span>Chi nhánh</span>
              <strong>{seed.branches.length}</strong>
            </div>
            <div className="seed-stat">
              <span>Phòng / Khu vực</span>
              <strong>{uniqueRoomsCount}</strong>
            </div>
            <div className="seed-stat">
              <span>Số bàn</span>
              <strong>{seed.roomsTables.length}</strong>
            </div>
            <div className="seed-stat">
              <span>Món ăn ({seed.categories.length} nhóm)</span>
              <strong>{seed.menuItems.length}</strong>
            </div>
            <div className="seed-stat">
              <span>Định mức suất</span>
              <strong>{seed.quotas.length}</strong>
            </div>
          </div>

          {seed.embeddedImagesCount > 0 && (
            <div className={cloudinaryReady ? "seed-note" : "seed-warning"}>
              {!cloudinaryReady && <AlertTriangle size={16} aria-hidden="true" />}
              <span>
                {cloudinaryReady
                  ? `Đã trích xuất tự động ${seed.embeddedImagesCount} ảnh nhúng từ file Excel — ảnh sẽ được tải lên Cloudinary khi bạn bấm "Nạp dữ liệu vào quán".`
                  : `Đã trích xuất ${seed.embeddedImagesCount} ảnh nhúng từ file Excel, nhưng chưa cấu hình Cloudinary (VITE_CLOUDINARY_CLOUD_NAME / VITE_CLOUDINARY_UPLOAD_PRESET) nên ảnh chưa thể tự tải lên.`}
              </span>
            </div>
          )}

          {seed.warnings.map((warning, idx) => (
            <div key={idx} className="seed-warning">
              <AlertTriangle size={16} aria-hidden="true" />
              <span>{warning}</span>
            </div>
          ))}

          {seed.totalErrors > 0 && (
            <div className="seed-error" role="alert">
              <AlertTriangle size={16} aria-hidden="true" />
              <span>Phát hiện {seed.totalErrors} lỗi dữ liệu trong file Excel. Vui lòng sửa lại file hoặc cập nhật ô ảnh không hợp lệ trước khi nạp.</span>
            </div>
          )}

          <div className="seed-tabs">
            <div className="seed-tab-group" role="tablist">
              <button
                type="button"
                role="tab"
                aria-selected={activeTab === "menu"}
                className={`seed-tab${activeTab === "menu" ? " active" : ""}`}
                onClick={() => setActiveTab("menu")}
              >
                <Utensils size={14} /> Thực đơn ({seed.menuItems.length})
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={activeTab === "quotas"}
                className={`seed-tab${activeTab === "quotas" ? " active" : ""}`}
                onClick={() => setActiveTab("quotas")}
              >
                <Layers size={14} /> Định mức suất ({seed.quotas.length})
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={activeTab === "rooms"}
                className={`seed-tab${activeTab === "rooms" ? " active" : ""}`}
                onClick={() => setActiveTab("rooms")}
              >
                <LayoutGrid size={14} /> Phòng &amp; Bàn ({seed.roomsTables.length})
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={activeTab === "branches"}
                className={`seed-tab${activeTab === "branches" ? " active" : ""}`}
                onClick={() => setActiveTab("branches")}
              >
                <Building2 size={14} /> Chi nhánh ({seed.branches.length})
              </button>
            </div>

            <label className="seed-checkbox">
              <input
                type="checkbox"
                checked={fallbackToExistingBranch}
                onChange={(event) => setFallbackToExistingBranch(event.target.checked)}
              />
              <span>Nếu vượt giới hạn gói chi nhánh, nạp phòng/bàn vào chi nhánh hiện có</span>
            </label>
          </div>

          {activeTab === "menu" && (
            <div className="seed-table-wrap">
              <table className="seed-table">
                <thead>
                  <tr>
                    <th>Dòng</th>
                    <th>Ảnh món ăn (URL / Chọn ảnh)</th>
                    <th>Danh mục</th>
                    <th>Tên món &amp; Mô tả</th>
                    <th>Giá gốc</th>
                    <th>Món chay</th>
                    <th>Thuế</th>
                    <th>Trạng thái</th>
                  </tr>
                </thead>
                <tbody>
                  {seed.menuItems.length === 0 ? (
                    <tr><td colSpan={8} style={{ textAlign: "center", color: "var(--muted)" }}>Chưa có dòng món ăn nào trong sheet Thuc_Don.</td></tr>
                  ) : seed.menuItems.map((item) => {
                    const thumbSrc = item.pendingImagePreview || (item.imageUrl && /^https?:\/\//i.test(item.imageUrl) ? item.imageUrl : "");
                    return (
                      <tr key={item.id}>
                        <td>{item.rowNumber}</td>
                        <td>
                          <div className="seed-img-cell">
                            <span className="seed-img-thumb">
                              {thumbSrc ? (
                                <img src={thumbSrc} alt={item.name} referrerPolicy="no-referrer" />
                              ) : (
                                <ImageIcon size={16} aria-hidden="true" />
                              )}
                            </span>
                            <input
                              type="url"
                              className="seed-img-input"
                              placeholder="Chèn trong Excel hoặc dán URL..."
                              value={
                                item.pendingImageFile
                                  ? `${item.embeddedImage ? "[Ảnh Excel]" : "[Ảnh máy]"} ${item.pendingImageFile.name}`
                                  : item.imageUrl
                              }
                              readOnly={Boolean(item.pendingImageFile)}
                              onChange={(event) => updateMenuItemImageUrl(item.id, event.target.value)}
                            />
                            {item.pendingImageFile && (
                              <button
                                type="button"
                                className="seed-img-pick"
                                title="Bỏ ảnh đính kèm"
                                onClick={() => setSeed((current) => current ? {
                                  ...current,
                                  menuItems: current.menuItems.map((m) =>
                                    m.id === item.id
                                      ? { ...m, embeddedImage: null, pendingImageFile: null, pendingImagePreview: null }
                                      : m,
                                  ),
                                } : current)}
                              >
                                <X size={13} aria-hidden="true" />
                              </button>
                            )}
                            {cloudinaryReady && (
                              <label className="seed-img-pick" title="Chọn ảnh từ máy (tải lên Cloudinary khi nạp)">
                                <Upload size={14} aria-hidden="true" />
                                <input
                                  type="file"
                                  accept="image/jpeg,image/png,image/webp,image/gif"
                                  onChange={(event) => {
                                    attachLocalImage(item.id, event.target.files?.[0]);
                                    event.target.value = "";
                                  }}
                                />
                              </label>
                            )}
                          </div>
                        </td>
                        <td>{item.categoryName || "—"}</td>
                        <td>
                          <strong>{item.name || "—"}</strong>
                          {item.description && <div className="seed-note">{item.description}</div>}
                          {(item.tags.length > 0 || item.ingredients.length > 0) && (
                            <div className="seed-tag-list">
                              {item.tags.map((tag) => <span key={tag} className="seed-tag">#{tag}</span>)}
                            </div>
                          )}
                        </td>
                        <td><strong>{Number.isFinite(item.basePrice) ? formatCurrency(item.basePrice, currency) : "—"}</strong></td>
                        <td>{item.isVegetarian ? <span className="seed-pill seed-pill-veg">Chay</span> : "Thường"}</td>
                        <td>{item.customTaxRate != null && Number.isFinite(item.customTaxRate) ? `${item.customTaxRate}%` : "Mặc định"}</td>
                        <td>
                          {item.errors.length === 0 ? (
                            <span className="seed-pill seed-pill-ok">Hợp lệ</span>
                          ) : (
                            <span className="seed-pill seed-pill-err" title={item.errors.join(" ")}>
                              {item.errors[0]}
                            </span>
                          )}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}

          {activeTab === "quotas" && (
            <div className="seed-table-wrap">
              <table className="seed-table">
                <thead>
                  <tr>
                    <th>Dòng</th>
                    <th>Chi nhánh</th>
                    <th>Tên món</th>
                    <th>Suất / Ngày</th>
                    <th>Suất / Tuần</th>
                    <th>Suất / Tháng</th>
                    <th>Giá chi nhánh</th>
                    <th>Trạng thái</th>
                  </tr>
                </thead>
                <tbody>
                  {seed.quotas.length === 0 ? (
                    <tr><td colSpan={8} style={{ textAlign: "center", color: "var(--muted)" }}>Chưa có dữ liệu định mức trong sheet Dinh_Muc_Suat.</td></tr>
                  ) : seed.quotas.map((row) => (
                    <tr key={row.id}>
                      <td>{row.rowNumber}</td>
                      <td><strong>{row.branchName || "—"}</strong></td>
                      <td>{row.menuItemName || "—"}</td>
                      <td>{row.dailyQuota != null ? `${row.dailyQuota} suất` : "Không giới hạn"}</td>
                      <td>{row.weeklyQuota != null ? `${row.weeklyQuota} suất` : "Không giới hạn"}</td>
                      <td>{row.monthlyQuota != null ? `${row.monthlyQuota} suất` : "Không giới hạn"}</td>
                      <td>{row.customPrice != null ? formatCurrency(row.customPrice, currency) : "Theo giá gốc"}</td>
                      <td>
                        {row.errors.length === 0 ? (
                          <span className="seed-pill seed-pill-ok">Hợp lệ</span>
                        ) : (
                          <span className="seed-pill seed-pill-err" title={row.errors.join(" ")}>
                            {row.errors[0]}
                          </span>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {activeTab === "rooms" && (
            <div className="seed-table-wrap">
              <table className="seed-table">
                <thead>
                  <tr>
                    <th>Dòng</th>
                    <th>Chi nhánh</th>
                    <th>Phòng / Khu vực</th>
                    <th>Tên bàn</th>
                    <th>Sức chứa</th>
                    <th>Trạng thái</th>
                  </tr>
                </thead>
                <tbody>
                  {seed.roomsTables.length === 0 ? (
                    <tr><td colSpan={6} style={{ textAlign: "center", color: "var(--muted)" }}>Chưa có dữ liệu phòng/bàn trong sheet Phong_Ban.</td></tr>
                  ) : seed.roomsTables.map((row) => (
                    <tr key={row.id}>
                      <td>{row.rowNumber}</td>
                      <td><strong>{row.branchName || "—"}</strong></td>
                      <td>{row.roomName || "—"}</td>
                      <td>{row.tableName || "—"}</td>
                      <td>{row.capacity > 0 ? `${row.capacity} người` : "—"}</td>
                      <td>
                        {row.errors.length === 0 ? (
                          <span className="seed-pill seed-pill-ok">Hợp lệ</span>
                        ) : (
                          <span className="seed-pill seed-pill-err" title={row.errors.join(" ")}>
                            {row.errors[0]}
                          </span>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {activeTab === "branches" && (
            <div className="seed-table-wrap">
              <table className="seed-table">
                <thead>
                  <tr>
                    <th>Dòng</th>
                    <th>Tên chi nhánh</th>
                    <th>Địa chỉ</th>
                    <th>Số điện thoại</th>
                    <th>Giờ hoạt động</th>
                    <th>Trạng thái</th>
                  </tr>
                </thead>
                <tbody>
                  {seed.branches.length === 0 ? (
                    <tr><td colSpan={6} style={{ textAlign: "center", color: "var(--muted)" }}>Chưa có dữ liệu chi nhánh trong sheet Chi_Nhanh.</td></tr>
                  ) : seed.branches.map((row) => (
                    <tr key={row.id}>
                      <td>{row.rowNumber}</td>
                      <td><strong>{row.name || "—"}</strong></td>
                      <td>{row.address || "—"}</td>
                      <td>{row.phone || "—"}</td>
                      <td>{row.openTime && row.closeTime ? `${row.openTime} – ${row.closeTime}` : "Mặc định"}</td>
                      <td>
                        {row.errors.length === 0 ? (
                          <span className="seed-pill seed-pill-ok">Hợp lệ</span>
                        ) : (
                          <span className="seed-pill seed-pill-err" title={row.errors.join(" ")}>
                            {row.errors[0]}
                          </span>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}
    </div>
  );
}
