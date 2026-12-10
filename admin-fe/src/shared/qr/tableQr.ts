import type { AdminProfile } from "../api/auth";
import type { Branch } from "../../features/branches/api/branch";
import type { RestaurantProfile } from "../../features/restaurant/api/restaurant";
import type { RoomWithTables, Table } from "../../features/room-tables/api/roomTable";

export type QrScope = { roomId?: string; tableId?: string };
export type QrMode = "table" | "room" | "branch";
export type QrRestaurant = Pick<RestaurantProfile, "id" | "name" | "logoLink" | "status">;

export type QrPrintPageSize = "A4" | "A5" | "A6";
export type QrPrintOrientation = "portrait" | "landscape";
export type QrPrintColumns = 1 | 2 | 3 | 4;
export type QrPrintSize = "small" | "medium" | "large";

export interface QrPrintSettings {
  pageSize: QrPrintPageSize;
  orientation: QrPrintOrientation;
  columns: QrPrintColumns;
  qrSize: QrPrintSize;
  showLogo: boolean;
  showRestaurantName: boolean;
  showBranchName: boolean;
  showRoomName: boolean;
  showCapacity: boolean;
  showUrl: boolean;
  showInstruction: boolean;
}

export interface QrPrintMetrics {
  pageSize: QrPrintPageSize;
  orientation: QrPrintOrientation;
  columns: QrPrintColumns;
  qrMm: number;
  pageMarginMm: number;
  cardGapMm: number;
  fontSizePt: number;
  pageCssRule: string;
}

export interface TableQrEntry {
  table: Table;
  room: RoomWithTables;
  url: string;
  filename: string;
  svgFilename: string;
}

export interface QrScopeAnalysis {
  mode: QrMode;
  entries: TableQrEntry[];
  totalInScope: number;
  excludedInactive: number;
  excludedDeleted: number;
  excludedInvalid: number;
  unavailableReason: string;
}

const objectId = /^[a-f0-9]{24}$/i;

export function isValidObjectId(value: string | undefined | null): value is string {
  return typeof value === "string" && objectId.test(value);
}

export function customerQrBase(raw: string | undefined, production: boolean, adminOrigin: string) {
  try {
    const base = new URL(raw?.trim() ?? "");
    const host = base.hostname.replace(/\.$/, "");
    const loopback = /^(?:localhost|.*\.localhost|127\..*|0\.0\.0\.0|\[::1\])$/i.test(host);
    if (!["http:", "https:"].includes(base.protocol) || base.username || base.password || base.search || base.hash
      || base.origin === adminOrigin || (production && (base.protocol !== "https:" || loopback))) return undefined;
    base.pathname = `${base.pathname.replace(/\/+$/, "")}/`;
    return base.href;
  } catch {
    return undefined;
  }
}

export function qrFilename(branch: string, room: string, table: string, ext: "png" | "svg" = "png") {
  const clean = (value: string) => Array.from(value.normalize("NFC")
    .replace(/[<>:"/\\|?*\u0000-\u001f\u007f]/g, "_").replace(/^[ .]+|[ .]+$/g, ""))
    .slice(0, 32).join("").replace(/[ .]+$/g, "") || "_";
  return `DineAura_${[branch, room, table].map(clean).join("_")}.${ext}`;
}

export function resolveQrRestaurant(
  role: AdminProfile["role"] | undefined,
  restaurant: QrRestaurant | undefined,
  branch: Pick<Branch<unknown>, "restaurantId" | "isDeleted"> | undefined,
  userRestaurantId?: string | null,
): QrRestaurant | undefined {
  if (!branch || branch.isDeleted === true || !isValidObjectId(branch.restaurantId)) return undefined;
  if (role === "OWNER") {
    if (!restaurant || !isValidObjectId(restaurant.id) || branch.restaurantId !== restaurant.id) return undefined;
    return restaurant;
  }
  if (role === "MANAGER") {
    if (userRestaurantId && userRestaurantId !== branch.restaurantId) return undefined;
    return { id: branch.restaurantId, name: "", logoLink: null, status: "active" };
  }
  return undefined;
}

export function tableQrEntries(
  base: string,
  restaurant: QrRestaurant,
  branch: Branch<unknown>,
  rooms: RoomWithTables[],
  scope: QrScope,
): TableQrEntry[] {
  const entries = new Map<string, TableQrEntry>();
  if (branch.restaurantId !== restaurant.id || branch.isDeleted === true || branch.isActive !== true
    || restaurant.status === "inactive") return [];
  for (const room of rooms) {
    if (room.isActive !== true || room.restaurantId !== restaurant.id || room.branchId !== branch.id
      || (scope.roomId && room.id !== scope.roomId)) continue;
    for (const table of room.tables) {
      if (table.isActive !== true || table.isDeleted === true || table.restaurantId !== restaurant.id
        || table.branchId !== branch.id || table.roomId !== room.id || entries.has(table.id)
        || (scope.tableId && table.id !== scope.tableId)) continue;
      const ids = { restaurantId: restaurant.id, branchId: branch.id, roomId: room.id, tableId: table.id };
      if (!Object.values(ids).every((id) => objectId.test(id))) continue;
      const url = new URL(base);
      url.search = new URLSearchParams(ids).toString();
      entries.set(table.id, {
        table,
        room,
        url: url.href,
        filename: qrFilename(branch.name, room.name, table.name, "png"),
        svgFilename: qrFilename(branch.name, room.name, table.name, "svg"),
      });
    }
  }
  return [...entries.values()];
}

export function analyzeQrScope(
  base: string | undefined,
  restaurant: QrRestaurant | undefined,
  branch: Branch<unknown>,
  rooms: RoomWithTables[],
  scope: QrScope,
): QrScopeAnalysis {
  const mode: QrMode = scope.tableId ? "table" : scope.roomId ? "room" : "branch";
  const empty = (unavailableReason: string, counts?: Partial<QrScopeAnalysis>): QrScopeAnalysis => ({
    mode,
    entries: [],
    totalInScope: counts?.totalInScope ?? 0,
    excludedInactive: counts?.excludedInactive ?? 0,
    excludedDeleted: counts?.excludedDeleted ?? 0,
    excludedInvalid: counts?.excludedInvalid ?? 0,
    unavailableReason,
  });

  if (!base) return empty("Chưa cấu hình địa chỉ Customer Frontend hợp lệ để tạo mã QR.");
  if (!restaurant || branch.restaurantId !== restaurant.id) {
    return empty("Chi nhánh không thuộc phạm vi nhà hàng hiện tại.");
  }
  if (restaurant.status === "inactive") {
    return empty("Nhà hàng đang ngừng hoạt động nên không thể tạo mã QR.");
  }
  if (branch.isDeleted === true) {
    return empty("Chi nhánh đã bị xóa nên không thể tạo hoặc in mã QR.");
  }
  if (branch.isActive !== true) {
    return empty(mode === "table"
      ? "Bàn này hiện chưa đủ điều kiện tạo mã QR."
      : "Chi nhánh đang vô hiệu hóa nên không thể in mã QR.");
  }

  let totalInScope = 0;
  let excludedInactive = 0;
  let excludedDeleted = 0;
  let excludedInvalid = 0;
  let matchedRoom: RoomWithTables | undefined;
  let matchedTable: Table | undefined;

  for (const room of rooms) {
    if (scope.roomId && room.id !== scope.roomId) continue;
    if (room.restaurantId !== restaurant.id || room.branchId !== branch.id) {
      excludedInvalid += room.tables.length;
      continue;
    }
    matchedRoom = room;
    for (const table of room.tables) {
      if (scope.tableId && table.id !== scope.tableId) continue;
      matchedTable = table;
      totalInScope += 1;
      if (table.isDeleted === true) {
        excludedDeleted += 1;
      } else if (room.isActive !== true || table.isActive !== true) {
        excludedInactive += 1;
      } else if (
        table.restaurantId !== restaurant.id
        || table.branchId !== branch.id
        || table.roomId !== room.id
        || ![restaurant.id, branch.id, room.id, table.id].every((id) => objectId.test(id))
      ) {
        excludedInvalid += 1;
      }
    }
  }

  const entries = tableQrEntries(base, restaurant, branch, rooms, scope);
  if (entries.length > 0) {
    return {
      mode,
      entries,
      totalInScope,
      excludedInactive,
      excludedDeleted,
      excludedInvalid,
      unavailableReason: "",
    };
  }

  const counts = { totalInScope, excludedInactive, excludedDeleted, excludedInvalid };
  if (mode === "table") {
    if (matchedTable?.isDeleted === true) {
      return empty("Bàn đã bị xóa mềm và không thể tạo hoặc in mã QR.", counts);
    }
    return empty("Bàn này hiện chưa đủ điều kiện tạo mã QR.", counts);
  }
  if (mode === "room") {
    if (!matchedRoom) return empty("Không tìm thấy khu vực trong chi nhánh hiện tại.", counts);
    if (matchedRoom.isActive !== true) return empty("Khu vực đang ẩn nên không thể in mã QR.", counts);
    if (totalInScope === 0) return empty("Khu vực này chưa có bàn nào để in mã QR.", counts);
    return empty("Không có bàn đang hoạt động đủ điều kiện tạo mã QR.", counts);
  }
  if (totalInScope === 0) return empty("Chi nhánh này chưa có bàn nào để in mã QR.", counts);
  return empty("Không có bàn đang hoạt động đủ điều kiện tạo mã QR.", counts);
}

export function defaultPrintSettings(mode: QrMode): QrPrintSettings {
  return {
    pageSize: "A4",
    orientation: "portrait",
    columns: mode === "table" ? 1 : 2,
    qrSize: "medium",
    showLogo: true,
    showRestaurantName: true,
    showBranchName: true,
    showRoomName: true,
    showCapacity: true,
    showUrl: false,
    showInstruction: true,
  };
}

export function allowedColumnsForPage(
  pageSize: QrPrintPageSize,
  orientation: QrPrintOrientation,
  mode: QrMode,
): QrPrintColumns[] {
  if (mode === "table") return [1];
  if (pageSize === "A6") return orientation === "landscape" ? [1, 2] : [1];
  if (pageSize === "A5") return orientation === "landscape" ? [2, 3] : [2];
  return [2, 3, 4];
}

export function computePrintMetrics(settings: QrPrintSettings, mode: QrMode): QrPrintMetrics {
  const allowed = allowedColumnsForPage(settings.pageSize, settings.orientation, mode);
  const columns = allowed.includes(settings.columns) ? settings.columns : allowed[0];

  const sizeIndex = settings.qrSize === "small" ? 0 : settings.qrSize === "large" ? 2 : 1;
  let qrMm = 45;
  let pageMarginMm = 12;
  let cardGapMm = 4;
  let fontSizePt = 10;

  if (mode === "table") {
    if (settings.pageSize === "A6") {
      qrMm = [42, 50, 58][sizeIndex];
      pageMarginMm = 8;
      fontSizePt = 9.5;
    } else if (settings.pageSize === "A5") {
      qrMm = [48, 58, 68][sizeIndex];
      pageMarginMm = 10;
      fontSizePt = 10.5;
    } else {
      qrMm = [48, 58, 72][sizeIndex];
      pageMarginMm = 12;
      fontSizePt = 11;
    }
  } else if (columns === 1) {
    qrMm = [40, 48, 56][sizeIndex];
    pageMarginMm = 8;
    cardGapMm = 4;
    fontSizePt = 9.5;
  } else if (columns === 2) {
    if (settings.pageSize === "A6") {
      qrMm = [28, 33, 38][sizeIndex];
      pageMarginMm = 7;
      cardGapMm = 3;
      fontSizePt = 8.5;
    } else if (settings.pageSize === "A5") {
      qrMm = [32, 38, 44][sizeIndex];
      pageMarginMm = 10;
      cardGapMm = 3.5;
      fontSizePt = 9;
    } else {
      qrMm = [38, 45, 54][sizeIndex];
      pageMarginMm = 12;
      cardGapMm = 4.5;
      fontSizePt = 10;
    }
  } else if (columns === 3) {
    if (settings.pageSize === "A5") {
      qrMm = [30, 35, 40][sizeIndex];
      pageMarginMm = 8;
      cardGapMm = 3;
      fontSizePt = 8.5;
    } else {
      qrMm = [32, 38, 44][sizeIndex];
      pageMarginMm = 10;
      cardGapMm = 3.5;
      fontSizePt = 9;
    }
  } else {
    // 4 columns on A4
    if (settings.orientation === "landscape") {
      qrMm = [34, 40, 46][sizeIndex];
      pageMarginMm = 10;
      cardGapMm = 3.5;
      fontSizePt = 9;
    } else {
      qrMm = [27, 31, 35][sizeIndex];
      pageMarginMm = 9;
      cardGapMm = 3;
      fontSizePt = 8;
    }
  }

  // CSS Paged Media keywords cover A4 and A5 universally; A6 uses explicit mm dimensions for cross-browser fidelity.
  const pageSizeSpec = settings.pageSize === "A6"
    ? (settings.orientation === "landscape" ? "148mm 105mm" : "105mm 148mm")
    : `${settings.pageSize} ${settings.orientation}`;
  const pageCssRule = `@page tableQr { size: ${pageSizeSpec}; margin: ${pageMarginMm}mm; }`;

  return {
    pageSize: settings.pageSize,
    orientation: settings.orientation,
    columns,
    qrMm,
    pageMarginMm,
    cardGapMm,
    fontSizePt,
    pageCssRule,
  };
}
