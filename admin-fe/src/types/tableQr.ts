export type {
  QrMode,
  QrPrintColumns,
  QrPrintMetrics,
  QrPrintOrientation,
  QrPrintPageSize,
  QrPrintSettings,
  QrPrintSize,
  QrRestaurant,
  QrScope,
  QrScopeAnalysis,
  TableQrEntry,
} from "../tableQr";

import type { TableQrEntry } from "../tableQr";

export type QrAssetStatus = "ready" | "error";

export interface QrGeneratedItem {
  entry: TableQrEntry;
  status: QrAssetStatus;
  pngDataUrl?: string;
  svgDataUrl?: string;
  errorMessage?: string;
}

export interface QrRoomGroup {
  roomId: string;
  roomName: string;
  items: QrGeneratedItem[];
}
