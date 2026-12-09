import { toDataURL, toString as toQrString } from "qrcode";
import type { QrGeneratedItem, TableQrEntry } from "../types/tableQr";

const QR_PNG_OPTIONS = {
  width: 768,
  margin: 4,
  errorCorrectionLevel: "M" as const,
  color: {
    dark: "#000000",
    light: "#ffffff",
  },
};

const QR_SVG_OPTIONS = {
  type: "svg" as const,
  margin: 4,
  errorCorrectionLevel: "M" as const,
  color: {
    dark: "#000000",
    light: "#ffffff",
  },
};

export function svgStringToDataUrl(svg: string): string {
  return `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}`;
}

async function verifyImageDecodes(dataUrl: string): Promise<void> {
  const image = new Image();
  image.src = dataUrl;
  await image.decode();
}

export async function generateTableQrAsset(entry: TableQrEntry): Promise<QrGeneratedItem> {
  try {
    // Validate URL before encoding so we never encode invalid or placeholder content.
    const parsed = new URL(entry.url);
    if (!["http:", "https:"].includes(parsed.protocol)) {
      throw new Error("URL QR không hợp lệ.");
    }

    const [pngDataUrl, svgMarkup] = await Promise.all([
      toDataURL(entry.url, QR_PNG_OPTIONS),
      toQrString(entry.url, QR_SVG_OPTIONS),
    ]);

    await verifyImageDecodes(pngDataUrl);

    return {
      entry,
      status: "ready",
      pngDataUrl,
      svgDataUrl: svgStringToDataUrl(svgMarkup),
    };
  } catch {
    return {
      entry,
      status: "error",
      errorMessage: "Không thể tạo mã QR cho bàn này.",
    };
  }
}

export async function generateTableQrBatch(
  entries: TableQrEntry[],
  isCancelled: () => boolean,
): Promise<QrGeneratedItem[]> {
  const items: QrGeneratedItem[] = [];
  for (const entry of entries) {
    if (isCancelled()) return items;
    const generated = await generateTableQrAsset(entry);
    if (isCancelled()) return items;
    items.push(generated);
    // Yield between items so large branches stay responsive.
    await new Promise((resolve) => window.setTimeout(resolve, 0));
  }
  return items;
}

function fallbackCopy(text: string): boolean {
  try {
    const host = document.querySelector("dialog[open]") ?? document.body;
    const area = document.createElement("textarea");
    area.value = text;
    area.setAttribute("readonly", "");
    area.style.position = "fixed";
    area.style.top = "0";
    area.style.left = "0";
    area.style.opacity = "0";
    host.appendChild(area);
    area.focus();
    area.select();
    const ok = document.execCommand("copy");
    host.removeChild(area);
    return ok;
  } catch {
    return false;
  }
}

export async function copyTextToClipboard(text: string): Promise<boolean> {
  if (typeof navigator !== "undefined" && window.isSecureContext && navigator.clipboard?.writeText) {
    try {
      await navigator.clipboard.writeText(text);
      return true;
    } catch {
      return fallbackCopy(text);
    }
  }
  return fallbackCopy(text);
}

export function triggerFileDownload(href: string, filename: string): void {
  const link = document.createElement("a");
  link.href = href;
  link.download = filename;
  link.rel = "noopener";
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
}

export async function downloadTableQrPng(entry: TableQrEntry): Promise<boolean> {
  const generated = await generateTableQrAsset(entry);
  if (generated.status !== "ready" || !generated.pngDataUrl) return false;
  triggerFileDownload(generated.pngDataUrl, entry.filename);
  return true;
}

export async function prepareAndPrintSurface(surface: HTMLDivElement | null): Promise<void> {
  if (!surface || typeof window.print !== "function") {
    throw new Error("Trình duyệt không hỗ trợ chức năng in.");
  }
  const images = Array.from(surface.querySelectorAll<HTMLImageElement>(".table-qr-image"));
  if (!images.length) {
    throw new Error("Không có mã QR hợp lệ để in.");
  }
  await Promise.all(images.map((img) => img.decode()));
  if (!surface.isConnected) {
    throw new Error("Vùng in chưa sẵn sàng.");
  }
  window.print();
}
