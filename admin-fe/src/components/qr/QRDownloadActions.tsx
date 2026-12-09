import { Check, Copy, Download, ExternalLink, FileCode2 } from "lucide-react";
import { useState } from "react";
import { copyTextToClipboard } from "../../services/tableQrService";
import type { QrGeneratedItem } from "../../types/tableQr";

interface Props {
  item: QrGeneratedItem;
  compact?: boolean;
  onNotice?: (message: string) => void;
}

export default function QRDownloadActions({ item, compact = false, onNotice }: Props) {
  const [copied, setCopied] = useState(false);

  if (item.status !== "ready" || !item.pngDataUrl) return null;

  async function handleCopy() {
    const ok = await copyTextToClipboard(item.entry.url);
    if (ok) {
      setCopied(true);
      onNotice?.("Đã sao chép đường link QR.");
      window.setTimeout(() => setCopied(false), 2500);
    } else {
      onNotice?.("Không thể tự động sao chép link. Vui lòng sao chép thủ công.");
    }
  }

  return (
    <div className={`table-qr-actions-row${compact ? " table-qr-actions-compact" : ""}`}>
      <button type="button" className="button" onClick={() => void handleCopy()}>
        {copied ? <Check size={15} aria-hidden="true" /> : <Copy size={15} aria-hidden="true" />}
        {copied ? "Đã sao chép" : "Sao chép link"}
      </button>
      <a className="button" href={item.pngDataUrl} download={item.entry.filename}>
        <Download size={15} aria-hidden="true" /> Tải PNG
      </a>
      {item.svgDataUrl && (
        <a className="button" href={item.svgDataUrl} download={item.entry.svgFilename}>
          <FileCode2 size={15} aria-hidden="true" /> Tải SVG
        </a>
      )}
      {!compact && (
        <a className="button table-qr-open-link" href={item.entry.url} target="_blank" rel="noreferrer">
          <ExternalLink size={15} aria-hidden="true" /> Mở trang khách
        </a>
      )}
    </div>
  );
}
