import { Check, Copy, Download, Printer } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { toDataURL } from "qrcode";
import BranchDialog from "./BranchDialog";
import type { QrRestaurant, TableQrEntry } from "../tableQr";
import "../tableQr.css";

type QrImage = { entry: TableQrEntry; src: string };

function QrCard({ image, restaurant, branchName }: {
  image: QrImage; restaurant: QrRestaurant; branchName: string;
}) {
  const { entry, src } = image;
  return <article className="table-qr-card">
    {restaurant.logoLink && /^https?:\/\//i.test(restaurant.logoLink) &&
      <img className="table-qr-logo" src={restaurant.logoLink} alt="" referrerPolicy="no-referrer"
        onError={(event) => { event.currentTarget.hidden = true; }} />}
    <strong>{restaurant.name}</strong>
    <span>Chi nhánh {branchName}</span>
    <span>Khu vực {entry.room.name}</span>
    <img className="table-qr-image" src={src} alt={`Mã QR của ${entry.table.name}`} width={768} height={768} />
    <strong>{entry.table.name}</strong>
    {entry.table.capacity != null && <span>{entry.table.capacity} người</span>}
  </article>;
}

export default function TableQrDialog({ title, mode, entries, unavailable, restaurant, branchName, onClose }: {
  title: string; mode: "table" | "room" | "branch"; entries: TableQrEntry[]; unavailable: string;
  restaurant: QrRestaurant; branchName: string; onClose: () => void;
}) {
  const [images, setImages] = useState<QrImage[]>();
  const [failed, setFailed] = useState(false);
  const [printError, setPrintError] = useState(false);
  const [copiedId, setCopiedId] = useState<string>();
  const [attempt, setAttempt] = useState(0);
  const [omitted, setOmitted] = useState(new Set<string>());
  const printSurface = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (unavailable || !entries.length) return;
    let current = true;
    void (async () => {
      const result: QrImage[] = [];
      // Generate in display order and yield between images for large branches.
      for (const entry of entries) {
        const src = await toDataURL(entry.url, { width: 768, margin: 4, errorCorrectionLevel: "M" });
        const preview = new Image();
        preview.src = src;
        await preview.decode();
        result.push({ entry, src });
        await new Promise((resolve) => setTimeout(resolve, 0));
        if (!current) return;
      }
      setImages(result);
    })().catch(() => { if (current) setFailed(true); });
    return () => { current = false; };
  }, [entries, unavailable, attempt]);

  const selected = images?.filter(({ entry }) => !omitted.has(entry.table.id)) ?? [];
  const rooms = new Map<string, QrImage[]>();
  for (const image of images ?? []) {
    const roomId = image.entry.room.id;
    const group = rooms.get(roomId) ?? [];
    group.push(image);
    rooms.set(roomId, group);
  }

  function choose(group: QrImage[], checked: boolean) {
    setOmitted((previous) => {
      const next = new Set(previous);
      for (const { entry } of group) {
        if (checked) next.delete(entry.table.id);
        else next.add(entry.table.id);
      }
      return next;
    });
  }

  async function print() {
    setPrintError(false);
    try {
      const pane = printSurface.current;
      if (!pane || typeof window.print !== "function") throw new Error();
      await Promise.all(Array.from(pane.querySelectorAll<HTMLImageElement>(".table-qr-image"), (image) => image.decode()));
      if (pane.isConnected) window.print();
    } catch {
      setPrintError(true);
    }
  }

  return <BranchDialog title={title} busy={false} onClose={onClose} className="table-qr-dialog">
    <div className="table-qr-dialog-body">
      {unavailable ? <p role="status">{unavailable}</p> : failed ? <>
        <p role="alert">Không thể tạo ảnh mã QR. Vui lòng thử lại.</p>
        <button className="button" type="button" onClick={() => { setFailed(false); setAttempt((value) => value + 1); }}>Thử lại</button>
      </> : !images ? <p role="status">Đang tạo ảnh QR…</p> : <>
        {mode === "table" && <p className="table-qr-status">Sẵn sàng in</p>}
        {[...rooms.entries()].map(([id, group]) => <fieldset className="table-qr-group" key={id}>
          {mode === "branch" && <legend><label>
            <input type="checkbox" checked={group.every(({ entry }) => !omitted.has(entry.table.id))}
              onChange={(event) => choose(group, event.target.checked)} /> {group[0].entry.room.name}
          </label></legend>}
          <div className={`table-qr-grid${mode === "table" ? " table-qr-single" : ""}`}>
            {group.map((image) => <div className="table-qr-item" key={image.entry.table.id}>
              {mode === "branch" && <label className="table-qr-choice">
                <input type="checkbox" checked={!omitted.has(image.entry.table.id)}
                  onChange={(event) => choose([image], event.target.checked)} /> In {image.entry.table.name}
              </label>}
              <QrCard image={image} restaurant={restaurant} branchName={branchName} />
              <a className="button" href={image.src} download={image.entry.filename}>
                <Download size={16} aria-hidden="true" /> Tải PNG
              </a>
              {mode === "table" && (
                <>
                  <button
                    type="button"
                    className="button"
                    onClick={() => {
                      if (!navigator.clipboard) return;
                      void navigator.clipboard.writeText(image.entry.url).then(() => {
                        setCopiedId(image.entry.table.id);
                        window.setTimeout(() => setCopiedId(undefined), 2500);
                      }).catch(() => {});
                    }}
                  >
                    {copiedId === image.entry.table.id ? <Check size={15} aria-hidden="true" /> : <Copy size={15} aria-hidden="true" />}
                    {copiedId === image.entry.table.id ? "Đã sao chép" : "Sao chép link"}
                  </button>
                  <a className="table-qr-link" href={image.entry.url} target="_blank" rel="noreferrer">Mở trang khách</a>
                </>
              )}
            </div>)}
          </div>
        </fieldset>)}
        <div className="table-qr-footer">
          {mode !== "table" && <p role="status">{selected.length} mã QR sẽ in</p>}
          <button className="button primary" type="button" disabled={!selected.length} onClick={() => void print()}>
            <Printer size={16} aria-hidden="true" /> {mode === "table" ? "In QR" : "In toàn bộ mã đã chọn"}
          </button>
        </div>
        {printError && <p role="alert">Không thể mở bản xem trước khi in. Vui lòng thử lại.</p>}
      </>}
    </div>
    {selected.length > 0 && createPortal(<div ref={printSurface} className={`table-qr-print${mode === "table" ? " table-qr-print-single" : ""}`} aria-hidden="true">
      {selected.map((image) => <QrCard key={image.entry.table.id} image={image} restaurant={restaurant} branchName={branchName} />)}
    </div>, document.body)}
  </BranchDialog>;
}
