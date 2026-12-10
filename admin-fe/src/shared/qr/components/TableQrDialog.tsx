import { Check, Printer, RefreshCw } from "lucide-react";
import { useEffect, useMemo, useRef, useState } from "react";
import { defaultPrintSettings } from "../tableQr";
import { generateTableQrAsset, prepareAndPrintSurface } from "../tableQrService";
import type { QrGeneratedItem, QrPrintSettings, QrRestaurant, QrRoomGroup, TableQrEntry } from "../types";
import BranchDialog from "../../../features/branches/components/BranchDialog";
import QRDownloadActions from "./QRDownloadActions";
import QRPrintCard from "./QRPrintCard";
import QRPrintPreview from "./QRPrintPreview";
import "./qr-print.css";

interface Props {
  title?: string;
  entry?: TableQrEntry;
  unavailable: string;
  restaurant: QrRestaurant;
  branchName: string;
  onNotice?: (message: string) => void;
  onClose: () => void;
}

export default function SingleTableQrDialog({
  title,
  entry,
  unavailable,
  restaurant,
  branchName,
  onNotice,
  onClose,
}: Props) {
  const [item, setItem] = useState<QrGeneratedItem>();
  const [loading, setLoading] = useState(false);
  const [attempt, setAttempt] = useState(0);
  const [printError, setPrintError] = useState("");
  const [toast, setToast] = useState("");
  const [settings, setSettings] = useState<QrPrintSettings>(() => defaultPrintSettings("table"));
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
    if (unavailable || !entry) {
      setItem(undefined);
      setLoading(false);
      return;
    }
    let cancelled = false;
    setLoading(true);
    setItem(undefined);
    void generateTableQrAsset(entry).then((generated) => {
      if (cancelled) return;
      setItem(generated);
      setLoading(false);
    });
    return () => {
      cancelled = true;
    };
  }, [entry, unavailable, attempt]);

  const selectedGroups = useMemo<QrRoomGroup[]>(() => {
    if (!item || item.status !== "ready") return [];
    return [{
      roomId: item.entry.room.id,
      roomName: item.entry.room.name,
      items: [item],
    }];
  }, [item]);

  async function handlePrint() {
    setPrintError("");
    try {
      await prepareAndPrintSurface(printSurfaceRef.current);
    } catch {
      setPrintError("Không thể mở bản xem trước khi in. Vui lòng thử lại.");
    }
  }

  const dialogTitle = title || (entry ? `QR – ${entry.table.name}` : "QR gọi món theo bàn");

  return (
    <BranchDialog title={dialogTitle} busy={false} onClose={onClose} className="table-qr-dialog table-qr-dialog-single">
      <div className="table-qr-dialog-body">
        {unavailable || !entry ? (
          <div className="table-qr-empty-state">
            <p role="status">{unavailable || "Bàn này hiện chưa đủ điều kiện tạo mã QR."}</p>
          </div>
        ) : loading || !item ? (
          <p role="status" className="table-qr-status">Đang tạo mã QR…</p>
        ) : item.status === "error" || !item.pngDataUrl ? (
          <div className="table-qr-item-error">
            <p role="alert">{item.errorMessage || "Không thể tạo ảnh mã QR. Vui lòng thử lại."}</p>
            <button
              type="button"
              className="button"
              onClick={() => setAttempt((value) => value + 1)}
            >
              <RefreshCw size={15} aria-hidden="true" /> Thử lại
            </button>
          </div>
        ) : (
          <div className="table-qr-single-layout">
            <dl className="table-qr-single-info">
              {restaurant.name && (
                <div>
                  <dt>Nhà hàng</dt>
                  <dd>{restaurant.name}</dd>
                </div>
              )}
              <div>
                <dt>Chi nhánh</dt>
                <dd>{branchName}</dd>
              </div>
              <div>
                <dt>Khu vực / Phòng</dt>
                <dd>{entry.room.name}</dd>
              </div>
              <div>
                <dt>Bàn</dt>
                <dd>{entry.table.name}</dd>
              </div>
              <div>
                <dt>Sức chứa</dt>
                <dd>{entry.table.capacity == null ? "Chưa rõ" : `${entry.table.capacity} người`}</dd>
              </div>
            </dl>

            <div className="table-qr-single">
              <QRPrintCard
                entry={entry}
                pngDataUrl={item.pngDataUrl}
                restaurant={restaurant}
                branchName={branchName}
                settings={settings}
                mode="table"
              />
            </div>

            <div className="table-qr-url-box">
              <span className="table-qr-url-label">Đường link gọi món của bàn</span>
              <code className="table-qr-url-code" data-testid="table-qr-url">{entry.url}</code>
            </div>

            <QRDownloadActions item={item} onNotice={handleNotice} />

            {toast && (
              <div className="table-qr-toast" role="status" aria-live="polite">
                <Check size={16} aria-hidden="true" />
                <span>{toast}</span>
              </div>
            )}

            <div style={{ width: "100%" }}>
              <QRPrintPreview
                mode="table"
                settings={settings}
                onSettingsChange={setSettings}
                selectedGroups={selectedGroups}
                restaurant={restaurant}
                branchName={branchName}
                totalSelectedCount={1}
                printSurfaceRef={printSurfaceRef}
              />
            </div>

            {printError && <p className="table-qr-alert" role="alert">{printError}</p>}
          </div>
        )}

        <div className="table-qr-footer">
          <div className="table-qr-footer-status">
            {item?.status === "ready" && <span>Sẵn sàng in ({settings.pageSize})</span>}
          </div>
          <div className="table-qr-footer-actions">
            <button type="button" className="button" onClick={onClose}>
              Hủy
            </button>
            <button
              type="button"
              className="button primary"
              disabled={!item || item.status !== "ready"}
              onClick={() => void handlePrint()}
            >
              <Printer size={16} aria-hidden="true" /> In QR
            </button>
          </div>
        </div>
      </div>
    </BranchDialog>
  );
}
