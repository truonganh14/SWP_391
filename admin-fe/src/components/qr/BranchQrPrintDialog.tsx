import { AlertTriangle, Check, Printer, RefreshCw } from "lucide-react";
import { useEffect, useMemo, useRef, useState } from "react";
import { computePrintMetrics, defaultPrintSettings } from "../../tableQr";
import { generateTableQrAsset, generateTableQrBatch, prepareAndPrintSurface } from "../../services/tableQrService";
import type {
  QrGeneratedItem, QrPrintSettings, QrRestaurant, QrRoomGroup, TableQrEntry,
} from "../../types/tableQr";
import BranchDialog from "../BranchDialog";
import QRDownloadActions from "./QRDownloadActions";
import QRPrintCard from "./QRPrintCard";
import QRPrintPreview from "./QRPrintPreview";
import "./qr-print.css";

interface Props {
  title?: string;
  entries: TableQrEntry[];
  excludedCount?: number;
  unavailable: string;
  restaurant: QrRestaurant;
  branchName: string;
  onNotice?: (message: string) => void;
  onClose: () => void;
}

export default function BranchQrPrintDialog({
  title,
  entries,
  excludedCount = 0,
  unavailable,
  restaurant,
  branchName,
  onNotice,
  onClose,
}: Props) {
  const [items, setItems] = useState<QrGeneratedItem[]>();
  const [retrying, setRetrying] = useState(false);
  const [omitted, setOmitted] = useState<Set<string>>(() => new Set());
  const [printError, setPrintError] = useState("");
  const [toast, setToast] = useState("");
  const [settings, setSettings] = useState<QrPrintSettings>(() => defaultPrintSettings("branch"));
  const printSurfaceRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!toast) return;
    const timer = window.setTimeout(() => setToast(""), 3000);
    return () => window.clearTimeout(timer);
  }, [toast]);

  function handleNotice(message: string) {
    setToast(message);
    onNotice?.(message);
  }

  useEffect(() => {
    if (unavailable || !entries.length) {
      setItems(undefined);
      return;
    }
    let cancelled = false;
    setItems(undefined);
    setOmitted(new Set());
    void generateTableQrBatch(entries, () => cancelled).then((generated) => {
      if (!cancelled) setItems(generated);
    });
    return () => {
      cancelled = true;
    };
  }, [entries, unavailable]);

  const roomGroups = useMemo<QrRoomGroup[]>(() => {
    const map = new Map<string, QrRoomGroup>();
    for (const item of items ?? []) {
      const existing = map.get(item.entry.room.id);
      if (existing) {
        existing.items.push(item);
      } else {
        map.set(item.entry.room.id, {
          roomId: item.entry.room.id,
          roomName: item.entry.room.name,
          items: [item],
        });
      }
    }
    return [...map.values()];
  }, [items]);

  const readyItems = useMemo(
    () => (items ?? []).filter((item) => item.status === "ready"),
    [items],
  );
  const failedItems = useMemo(
    () => (items ?? []).filter((item) => item.status === "error"),
    [items],
  );
  const selectedReadyItems = useMemo(
    () => readyItems.filter((item) => !omitted.has(item.entry.table.id)),
    [readyItems, omitted],
  );

  const selectedGroups = useMemo<QrRoomGroup[]>(() => (
    roomGroups
      .map((group) => ({
        ...group,
        items: group.items.filter((item) => item.status === "ready" && !omitted.has(item.entry.table.id)),
      }))
      .filter((group) => group.items.length > 0)
  ), [roomGroups, omitted]);

  const metrics = computePrintMetrics(settings, "branch");

  function chooseGroup(groupItems: QrGeneratedItem[], checked: boolean) {
    setOmitted((previous) => {
      const next = new Set(previous);
      for (const item of groupItems) {
        if (item.status !== "ready") continue;
        if (checked) next.delete(item.entry.table.id);
        else next.add(item.entry.table.id);
      }
      return next;
    });
  }

  function selectAll(checked: boolean) {
    if (checked) {
      setOmitted(new Set());
    } else {
      setOmitted(new Set(readyItems.map((item) => item.entry.table.id)));
    }
  }

  async function retryFailed() {
    if (!items || !failedItems.length || retrying) return;
    setRetrying(true);
    try {
      const refreshed = new Map<string, QrGeneratedItem>();
      for (const failed of failedItems) {
        refreshed.set(failed.entry.table.id, await generateTableQrAsset(failed.entry));
      }
      setItems((previous) => previous?.map((item) => refreshed.get(item.entry.table.id) ?? item));
    } finally {
      setRetrying(false);
    }
  }

  async function handlePrint() {
    setPrintError("");
    try {
      await prepareAndPrintSurface(printSurfaceRef.current);
    } catch {
      setPrintError("Không thể mở bản xem trước khi in. Vui lòng thử lại.");
    }
  }

  const dialogTitle = title || `In toàn bộ QR chi nhánh – ${branchName}`;

  return (
    <BranchDialog title={dialogTitle} busy={false} onClose={onClose} className="table-qr-dialog">
      <div className="table-qr-dialog-body">
        <div className="table-qr-meta-bar">
          {restaurant.name && <span>Nhà hàng: <strong>{restaurant.name}</strong></span>}
          <span>Chi nhánh: <strong>{branchName}</strong></span>
          <span>Tổng khu vực: <strong>{roomGroups.length || new Set(entries.map((e) => e.room.id)).size}</strong></span>
          <span>Tổng bàn hợp lệ: <strong>{entries.length}</strong></span>
        </div>

        {unavailable || !entries.length ? (
          <div className="table-qr-empty-state">
            <p role="status">{unavailable || "Chi nhánh hiện chưa có bàn hợp lệ để in mã QR."}</p>
          </div>
        ) : !items ? (
          <p role="status" className="table-qr-status">Đang tạo {entries.length} mã QR cho toàn chi nhánh…</p>
        ) : (
          <>
            <div
              className={`table-qr-readiness${failedItems.length > 0 ? " table-qr-readiness-warn" : ""}`}
              role={failedItems.length > 0 ? "alert" : "status"}
            >
              <div className="table-qr-readiness-stats">
                {failedItems.length > 0 && <AlertTriangle size={16} aria-hidden="true" />}
                <span>Tổng số bàn hợp lệ: <strong>{entries.length}</strong></span>
                <span>Tổng số QR sẵn sàng: <strong>{readyItems.length}</strong></span>
                {failedItems.length > 0 && (
                  <span>Bàn lỗi QR: <strong>{failedItems.length}</strong></span>
                )}
                {excludedCount > 0 && (
                  <span className="table-qr-excluded-note">
                    (Đã bỏ qua {excludedCount} bàn không hoạt động / đã xóa mềm)
                  </span>
                )}
              </div>
              {failedItems.length > 0 && (
                <button
                  type="button"
                  className="button button-small"
                  disabled={retrying}
                  onClick={() => void retryFailed()}
                >
                  <RefreshCw size={14} className={retrying ? "restaurant-spin" : undefined} aria-hidden="true" />
                  Thử tải lại mã lỗi
                </button>
              )}
            </div>

            <div className="table-qr-select-bar">
              <div className="table-qr-select-buttons">
                <button
                  type="button"
                  className="button button-small"
                  disabled={selectedReadyItems.length === readyItems.length}
                  onClick={() => selectAll(true)}
                >
                  Chọn tất cả
                </button>
                <button
                  type="button"
                  className="button button-small"
                  disabled={selectedReadyItems.length === 0}
                  onClick={() => selectAll(false)}
                >
                  Bỏ chọn tất cả
                </button>
              </div>
              <span className="table-qr-select-count">
                Đã chọn {selectedReadyItems.length}/{readyItems.length} bàn ({selectedGroups.length}/{roomGroups.length} khu vực)
              </span>
            </div>

            <QRPrintPreview
              mode="branch"
              settings={settings}
              onSettingsChange={setSettings}
              selectedGroups={selectedGroups}
              restaurant={restaurant}
              branchName={branchName}
              totalSelectedCount={selectedReadyItems.length}
              printSurfaceRef={printSurfaceRef}
              defaultExpanded
            />

            {roomGroups.map((group) => {
              const groupReady = group.items.filter((item) => item.status === "ready");
              const allChecked = groupReady.length > 0
                && groupReady.every((item) => !omitted.has(item.entry.table.id));
              return (
                <fieldset className="table-qr-group" key={group.roomId}>
                  <legend>
                    <label>
                      <input
                        type="checkbox"
                        checked={allChecked}
                        disabled={groupReady.length === 0}
                        onChange={(event) => chooseGroup(group.items, event.target.checked)}
                      />
                      {group.roomName}
                    </label>
                  </legend>
                  <div className={`table-qr-grid table-qr-grid-cols-${Math.min(Math.max(metrics.columns, 2), 4)}`}>
                    {group.items.map((item) => {
                      const isReady = item.status === "ready" && Boolean(item.pngDataUrl);
                      const isSelected = isReady && !omitted.has(item.entry.table.id);
                      return (
                        <div
                          className={`table-qr-item${isReady && !isSelected ? " table-qr-item-omitted" : ""}`}
                          key={item.entry.table.id}
                        >
                          {isReady && item.pngDataUrl ? (
                            <>
                              <label className="table-qr-choice">
                                <input
                                  type="checkbox"
                                  checked={isSelected}
                                  onChange={(event) => chooseGroup([item], event.target.checked)}
                                />
                                In {item.entry.table.name}
                              </label>
                              <QRPrintCard
                                entry={item.entry}
                                pngDataUrl={item.pngDataUrl}
                                restaurant={restaurant}
                                branchName={branchName}
                                settings={settings}
                                mode="branch"
                              />
                              <QRDownloadActions item={item} compact onNotice={handleNotice} />
                            </>
                          ) : (
                            <div className="table-qr-item-error">
                              <strong>{item.entry.table.name}</strong>
                              <span>{item.errorMessage || "Lỗi tạo QR — không thể in."}</span>
                            </div>
                          )}
                        </div>
                      );
                    })}
                  </div>
                </fieldset>
              );
            })}

            {toast && (
              <div className="table-qr-toast" role="status" aria-live="polite">
                <Check size={16} aria-hidden="true" />
                <span>{toast}</span>
              </div>
            )}

            {printError && <p className="table-qr-alert" role="alert">{printError}</p>}
          </>
        )}

        <div className="table-qr-footer">
          <div className="table-qr-footer-status">
            {items && <p role="status">{selectedReadyItems.length} mã QR sẽ in</p>}
          </div>
          <div className="table-qr-footer-actions">
            <button type="button" className="button" onClick={onClose}>
              Hủy
            </button>
            <button
              type="button"
              className="button primary"
              disabled={!selectedReadyItems.length}
              onClick={() => void handlePrint()}
            >
              <Printer size={16} aria-hidden="true" /> In toàn bộ mã đã chọn
            </button>
          </div>
        </div>
      </div>
    </BranchDialog>
  );
}
