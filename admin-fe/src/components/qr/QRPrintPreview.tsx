import { ChevronDown, ChevronUp, SlidersHorizontal } from "lucide-react";
import { useEffect, useState } from "react";
import type { CSSProperties, RefObject } from "react";
import { createPortal } from "react-dom";
import { allowedColumnsForPage, computePrintMetrics } from "../../tableQr";
import type {
  QrMode, QrPrintColumns, QrPrintOrientation, QrPrintPageSize, QrPrintSettings,
  QrPrintSize, QrRestaurant, QrRoomGroup,
} from "../../types/tableQr";
import QRPrintCard from "./QRPrintCard";

const PRINT_PAGE_STYLE_ID = "dineaura-qr-dynamic-page-style";

const printDateFormatter = new Intl.DateTimeFormat("vi-VN", {
  day: "2-digit",
  month: "2-digit",
  year: "numeric",
  hour: "2-digit",
  minute: "2-digit",
});

interface Props {
  mode: QrMode;
  settings: QrPrintSettings;
  onSettingsChange: (next: QrPrintSettings) => void;
  selectedGroups: QrRoomGroup[];
  restaurant: QrRestaurant;
  branchName: string;
  totalSelectedCount: number;
  printSurfaceRef: RefObject<HTMLDivElement | null>;
  defaultExpanded?: boolean;
}

export default function QRPrintPreview({
  mode,
  settings,
  onSettingsChange,
  selectedGroups,
  restaurant,
  branchName,
  totalSelectedCount,
  printSurfaceRef,
  defaultExpanded = false,
}: Props) {
  const [expanded, setExpanded] = useState(defaultExpanded);
  const metrics = computePrintMetrics(settings, mode);
  const allowedCols = allowedColumnsForPage(settings.pageSize, settings.orientation, mode);
  const hasValidLogo = Boolean(restaurant.logoLink && /^https?:\/\//i.test(restaurant.logoLink));
  const printedAt = printDateFormatter.format(new Date());

  // Sync dynamic @page CSS rule so Browser Print / Save as PDF respects A4/A5/A6 and Portrait/Landscape.
  useEffect(() => {
    let styleEl = document.getElementById(PRINT_PAGE_STYLE_ID) as HTMLStyleElement | null;
    if (!styleEl) {
      styleEl = document.createElement("style");
      styleEl.id = PRINT_PAGE_STYLE_ID;
      document.head.appendChild(styleEl);
    }
    styleEl.textContent = metrics.pageCssRule;
    return () => {
      styleEl?.remove();
    };
  }, [metrics.pageCssRule]);

  function update<K extends keyof QrPrintSettings>(key: K, value: QrPrintSettings[K]) {
    const next = { ...settings, [key]: value };
    const nextAllowed = allowedColumnsForPage(next.pageSize, next.orientation, mode);
    if (!nextAllowed.includes(next.columns)) {
      next.columns = nextAllowed[0];
    }
    onSettingsChange(next);
  }

  const sizeLabels: Record<QrPrintSize, string> = {
    small: "Nhỏ",
    medium: "Vừa",
    large: "Lớn",
  };

  const summaryText = `${metrics.pageSize} · ${metrics.orientation === "portrait" ? "Dọc" : "Ngang"}${
    mode === "table" ? "" : ` · ${metrics.columns} QR/hàng`
  } · QR ${sizeLabels[settings.qrSize]} (${metrics.qrMm}mm)`;

  const printStyleVars = {
    "--qr-print-mm": `${metrics.qrMm}mm`,
    "--qr-print-gap": `${metrics.cardGapMm}mm`,
    "--qr-print-font": `${metrics.fontSizePt}pt`,
  } as CSSProperties;

  return (
    <>
      <section className="table-qr-settings" aria-label="Tùy chỉnh bố cục bản in">
        <button
          type="button"
          className="table-qr-settings-toggle"
          aria-expanded={expanded}
          onClick={() => setExpanded((value) => !value)}
        >
          <SlidersHorizontal size={15} aria-hidden="true" />
          <span>Tùy chỉnh bản in</span>
          <span className="table-qr-settings-summary">{summaryText}</span>
          {expanded ? <ChevronUp size={16} aria-hidden="true" /> : <ChevronDown size={16} aria-hidden="true" />}
        </button>

        {expanded && (
          <div className="table-qr-settings-panel">
            <div className="table-qr-settings-grid">
              <label className="table-qr-setting-field">
                Khổ giấy
                <select
                  aria-label="Khổ giấy"
                  value={settings.pageSize}
                  onChange={(event) => update("pageSize", event.target.value as QrPrintPageSize)}
                >
                  <option value="A4">A4 (210 × 297 mm)</option>
                  <option value="A5">A5 (148 × 210 mm)</option>
                  <option value="A6">A6 (105 × 148 mm)</option>
                </select>
              </label>

              <label className="table-qr-setting-field">
                Hướng giấy
                <select
                  aria-label="Hướng giấy"
                  value={settings.orientation}
                  onChange={(event) => update("orientation", event.target.value as QrPrintOrientation)}
                >
                  <option value="portrait">Dọc (Portrait)</option>
                  <option value="landscape">Ngang (Landscape)</option>
                </select>
              </label>

              {mode !== "table" && (
                <label className="table-qr-setting-field">
                  Số QR mỗi hàng
                  <select
                    aria-label="Số QR mỗi hàng"
                    value={metrics.columns}
                    onChange={(event) => update("columns", Number(event.target.value) as QrPrintColumns)}
                  >
                    {allowedCols.map((col) => (
                      <option key={col} value={col}>
                        {col} QR / hàng
                      </option>
                    ))}
                  </select>
                </label>
              )}

              <label className="table-qr-setting-field">
                Kích thước mã QR
                <select
                  aria-label="Kích thước mã QR"
                  value={settings.qrSize}
                  onChange={(event) => update("qrSize", event.target.value as QrPrintSize)}
                >
                  <option value="small">Nhỏ</option>
                  <option value="medium">Vừa (Khuyên dùng)</option>
                  <option value="large">Lớn</option>
                </select>
              </label>
            </div>

            <div className="table-qr-toggles" role="group" aria-label="Nội dung hiển thị trên bản in">
              <label>
                <input
                  type="checkbox"
                  checked={settings.showLogo}
                  onChange={(event) => update("showLogo", event.target.checked)}
                />
                Hiển thị Logo
              </label>
              {restaurant.name && (
                <label>
                  <input
                    type="checkbox"
                    checked={settings.showRestaurantName}
                    onChange={(event) => update("showRestaurantName", event.target.checked)}
                  />
                  Tên nhà hàng
                </label>
              )}
              <label>
                <input
                  type="checkbox"
                  checked={settings.showBranchName}
                  onChange={(event) => update("showBranchName", event.target.checked)}
                />
                Tên chi nhánh
              </label>
              <label>
                <input
                  type="checkbox"
                  checked={settings.showRoomName}
                  onChange={(event) => update("showRoomName", event.target.checked)}
                />
                Tên khu vực
              </label>
              <label>
                <input
                  type="checkbox"
                  checked={settings.showCapacity}
                  onChange={(event) => update("showCapacity", event.target.checked)}
                />
                Sức chứa
              </label>
              <label>
                <input
                  type="checkbox"
                  checked={settings.showUrl}
                  onChange={(event) => update("showUrl", event.target.checked)}
                />
                Đường link
              </label>
              <label>
                <input
                  type="checkbox"
                  checked={settings.showInstruction}
                  onChange={(event) => update("showInstruction", event.target.checked)}
                />
                Hướng dẫn quét
              </label>
            </div>
          </div>
        )}
      </section>

      {totalSelectedCount > 0 && createPortal(
        <div
          ref={printSurfaceRef}
          className={`table-qr-print table-qr-print-cols-${metrics.columns}${
            mode === "table" ? " table-qr-print-single" : ""
          }`}
          style={printStyleVars}
          aria-hidden="true"
        >
          {mode === "branch" && (
            <header className="table-qr-print-header">
              <div className="table-qr-print-header-brand">
                {settings.showLogo && (
                  <div className="table-qr-brand-row" style={{ justifyContent: "flex-start" }}>
                    {hasValidLogo && (
                      <img
                        className="table-qr-logo"
                        src={restaurant.logoLink!}
                        alt=""
                        referrerPolicy="no-referrer"
                      />
                    )}
                    <span className="table-qr-wordmark">DineAura</span>
                  </div>
                )}
                <h1 className="table-qr-print-header-title">CHI NHÁNH: {branchName}</h1>
                {settings.showRestaurantName && restaurant.name && (
                  <span className="table-qr-print-header-sub">Nhà hàng: {restaurant.name}</span>
                )}
              </div>
              <div className="table-qr-print-header-meta">
                <div>Ngày in: {printedAt}</div>
                <div>Tổng số khu vực: {selectedGroups.length}</div>
                <div>Tổng số bàn: {totalSelectedCount}</div>
              </div>
            </header>
          )}

          {mode === "room" && selectedGroups[0] && (
            <header className="table-qr-print-header">
              <div className="table-qr-print-header-brand">
                {settings.showLogo && <span className="table-qr-wordmark">DineAura</span>}
                <h1 className="table-qr-print-header-title">KHU VỰC: {selectedGroups[0].roomName}</h1>
                <span className="table-qr-print-header-sub">
                  {restaurant.name ? `${restaurant.name} · ` : ""}Chi nhánh {branchName}
                </span>
              </div>
              <div className="table-qr-print-header-meta">
                <div>Ngày in: {printedAt}</div>
                <div>Tổng số bàn: {totalSelectedCount}</div>
              </div>
            </header>
          )}

          {mode === "branch" ? (
            selectedGroups.map((group) => (
              <section className="table-qr-print-room" key={group.roomId}>
                <h2 className="table-qr-print-room-title">
                  {group.roomName} ({group.items.length} bàn)
                </h2>
                <div className="table-qr-print-grid">
                  {group.items.map((item) => item.pngDataUrl && (
                    <QRPrintCard
                      key={item.entry.table.id}
                      entry={item.entry}
                      pngDataUrl={item.pngDataUrl}
                      restaurant={restaurant}
                      branchName={branchName}
                      settings={settings}
                      mode={mode}
                      forPrint
                    />
                  ))}
                </div>
              </section>
            ))
          ) : (
            <div className="table-qr-print-grid">
              {selectedGroups.flatMap((group) => group.items).map((item) => item.pngDataUrl && (
                <QRPrintCard
                  key={item.entry.table.id}
                  entry={item.entry}
                  pngDataUrl={item.pngDataUrl}
                  restaurant={restaurant}
                  branchName={branchName}
                  settings={settings}
                  mode={mode}
                  forPrint
                />
              ))}
            </div>
          )}
        </div>,
        document.body,
      )}
    </>
  );
}
