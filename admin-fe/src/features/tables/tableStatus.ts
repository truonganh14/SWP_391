import { requestEnvelope } from "@/shared/auth";
import { BranchApiError } from "@/features/branches/branch";
import type { Branch } from "@/features/branches/branch";
import type { Room, RoomWithTables, Table } from "./roomTable";
import { tableQrEntries } from "./qr/tableQr";
import type { QrRestaurant, TableQrEntry } from "./qr/tableQr";

export type TableStatus = "AVAILABLE" | "OCCUPIED" | "UNAVAILABLE" | "DISABLED";

export type TableStatusEventType =
  | "TABLE_CREATED"
  | "TABLE_OCCUPIED"
  | "TABLE_AVAILABLE"
  | "TABLE_DISABLED"
  | "TABLE_ENABLED"
  | "TABLE_STATUS_CHANGED";

export type TableStatusTrigger =
  | "TABLE_CREATED"
  | "TABLE_UPDATED"
  | "TABLE_ACTIVATED"
  | "TABLE_DEACTIVATED"
  | "TABLE_MOVED"
  | "TABLE_AVAILABILITY_CHANGED"
  | "TABLE_PRIORITY_CHANGED"
  | "ROOM_STATUS_CHANGED"
  | "BRANCH_STATUS_CHANGED"
  | "GUEST_SESSION_OPENED"
  | "GUEST_SESSION_CLOSED"
  | "GUEST_SESSION_MOVED"
  | "PAYMENT_SUCCEEDED";

export interface TableStatusItem {
  restaurantId: string;
  branchId: string;
  roomId: string;
  roomName: string | null;
  roomActive: boolean;
  tableId: string;
  tableName: string;
  capacity: number | null;
  tableStatus: TableStatus;
  isActive: boolean;
  isAvailable: boolean;
  guestSessionId: string | null;
  guestSessionOpen: boolean;
  guestSessionOpenedAt: string | null;
  priority: number;
  version: number;
  updatedAt: string | null;
}

export interface TableStatusSummary {
  totalTables: number;
  available: number;
  occupied: number;
  unavailable: number;
  disabled: number;
}

export interface TableStatusSnapshot {
  restaurantId: string;
  branchId: string;
  branchActive: boolean;
  branchRevision: number;
  snapshotAt: string;
  summary: TableStatusSummary;
  tables: TableStatusItem[];
}

export interface TableStatusEvent {
  eventId: string;
  eventType: TableStatusEventType;
  restaurantId: string;
  branchId: string;
  roomId: string;
  roomName: string | null;
  roomActive: boolean;
  branchActive: boolean;
  tableId: string;
  tableName: string;
  capacity: number | null;
  tableStatus: TableStatus;
  previousStatus: TableStatus | null;
  isActive: boolean;
  isAvailable: boolean;
  guestSessionId: string | null;
  guestSessionOpen: boolean;
  priority: number;
  version: number;
  branchRevision: number;
  trigger: TableStatusTrigger;
  occurredAt: string;
}

export interface TableStatusState {
  restaurantId: string;
  branchId: string;
  branchActive: boolean;
  branchRevision: number;
  snapshotAt: string;
  tables: TableStatusItem[];
  summary: TableStatusSummary;
  seenEventIds: string[];
}

export interface RoomSummaryOption {
  id: string;
  name: string;
  isActive: boolean;
  totalTables: number;
  occupiedTables: number;
  availableTables: number;
}

export type StatusFilter = "ALL" | TableStatus;

export const tableStatusLabels: Record<TableStatus, string> = {
  AVAILABLE: "Trống",
  OCCUPIED: "Có khách",
  UNAVAILABLE: "Không khả dụng",
  DISABLED: "Vô hiệu hóa",
};

/** BR2-22: có phiên mở thì chỉ giải phóng được khi đã tải đơn và không còn món nào chưa huỷ. */
export function canReleaseTable(
  table: Pick<TableStatusItem, "tableStatus" | "guestSessionOpen">,
  orders: { loaded: boolean; activeItemCount: number },
) {
  if (table.tableStatus === "DISABLED") return false;
  if (!table.guestSessionOpen) return table.tableStatus === "UNAVAILABLE";
  return orders.loaded && orders.activeItemCount === 0;
}

/** BR2-23: bàn có thể nhận khách chuyển tới; bàn trống đứng trước. Backend kiểm tra lại món ở bàn đích. */
export function transferTargets(tables: TableStatusItem[], sourceTableId: string) {
  const rank = (table: TableStatusItem) => Number(table.guestSessionOpen) + Number(!table.isAvailable);
  return tables
    .filter((table) => table.tableId !== sourceTableId
      && (table.tableStatus === "AVAILABLE" || table.tableStatus === "UNAVAILABLE"))
    .sort((a, b) => rank(a) - rank(b) || a.tableName.localeCompare(b.tableName, "vi", { numeric: true }));
}

const MAX_SEEN_EVENT_IDS = 500;

export function tablesDiagramPath(dashboardPath: string) {
  return dashboardPath === "/dashboard" ? "/dashboard/tables" : `${dashboardPath}/tables`;
}

export function computeStatusSummary(tables: readonly TableStatusItem[]): TableStatusSummary {
  let available = 0;
  let occupied = 0;
  let unavailable = 0;
  let disabled = 0;
  for (const item of tables) {
    if (item.tableStatus === "AVAILABLE") available++;
    else if (item.tableStatus === "OCCUPIED") occupied++;
    else if (item.tableStatus === "UNAVAILABLE") unavailable++;
    else disabled++;
  }
  return { totalTables: tables.length, available, occupied, unavailable, disabled };
}

function sortTableItems(items: TableStatusItem[]) {
  return [...items].sort((a, b) =>
    (a.roomName ?? "").localeCompare(b.roomName ?? "", "vi", { sensitivity: "base" })
    || a.tableName.localeCompare(b.tableName, "vi", { sensitivity: "base", numeric: true })
    || a.tableId.localeCompare(b.tableId));
}

function appendSeenEventId(seen: readonly string[], eventId: string) {
  const next = [...seen, eventId];
  return next.length > MAX_SEEN_EVENT_IDS ? next.slice(next.length - MAX_SEEN_EVENT_IDS) : next;
}

function itemFromEvent(event: TableStatusEvent, existing?: TableStatusItem): TableStatusItem {
  let guestSessionOpenedAt: string | null = null;
  if (event.guestSessionOpen) {
    if (existing?.guestSessionOpen && existing.guestSessionId === event.guestSessionId && existing.guestSessionOpenedAt) {
      guestSessionOpenedAt = existing.guestSessionOpenedAt;
    } else {
      guestSessionOpenedAt = event.occurredAt;
    }
  }
  return {
    restaurantId: event.restaurantId,
    branchId: event.branchId,
    roomId: event.roomId,
    roomName: event.roomName,
    roomActive: event.roomActive,
    tableId: event.tableId,
    tableName: event.tableName,
    capacity: event.capacity,
    tableStatus: event.tableStatus,
    isActive: event.isActive,
    isAvailable: event.isAvailable,
    guestSessionId: event.guestSessionOpen ? event.guestSessionId : null,
    guestSessionOpen: event.guestSessionOpen,
    guestSessionOpenedAt,
    priority: event.priority,
    version: event.version,
    updatedAt: event.occurredAt,
  };
}

export interface ApplyEventResult {
  state: TableStatusState;
  applied: boolean;
  reason?: "wrong-branch" | "duplicate" | "stale";
  needsReconciliation: boolean;
}

export function applyTableStatusEvent(state: TableStatusState, event: TableStatusEvent): ApplyEventResult {
  if (event.branchId !== state.branchId || event.restaurantId !== state.restaurantId) {
    return { state, applied: false, reason: "wrong-branch", needsReconciliation: false };
  }
  if (!event.eventId || state.seenEventIds.includes(event.eventId)) {
    return { state, applied: false, reason: "duplicate", needsReconciliation: false };
  }

  const index = state.tables.findIndex((item) => item.tableId === event.tableId);
  const existing = index >= 0 ? state.tables[index] : undefined;
  const seenEventIds = appendSeenEventId(state.seenEventIds, event.eventId);

  if (existing && event.version <= existing.version) {
    return {
      state: { ...state, seenEventIds },
      applied: false,
      reason: "stale",
      needsReconciliation: false,
    };
  }

  const needsReconciliation = event.branchRevision > state.branchRevision + 1;
  const updatedItem = itemFromEvent(event, existing);
  let nextTables: TableStatusItem[];
  if (index >= 0) {
    nextTables = state.tables.slice();
    nextTables[index] = updatedItem;
    if (existing && (existing.roomId !== updatedItem.roomId || existing.tableName !== updatedItem.tableName)) {
      nextTables = sortTableItems(nextTables);
    }
  } else {
    nextTables = sortTableItems([...state.tables, updatedItem]);
  }

  return {
    state: {
      ...state,
      branchActive: event.branchActive,
      branchRevision: Math.max(state.branchRevision, event.branchRevision),
      tables: nextTables,
      summary: computeStatusSummary(nextTables),
      seenEventIds,
    },
    applied: true,
    needsReconciliation,
  };
}

export function reconcileSnapshot(
  current: TableStatusState | undefined,
  snapshot: TableStatusSnapshot,
  bufferedEvents: readonly TableStatusEvent[] = [],
) {
  const validTables = sortTableItems(
    snapshot.tables.filter((item) => item.branchId === snapshot.branchId && item.restaurantId === snapshot.restaurantId),
  );
  const bufferedIds = new Set(bufferedEvents.map((event) => event.eventId));
  let next: TableStatusState = {
    restaurantId: snapshot.restaurantId,
    branchId: snapshot.branchId,
    branchActive: snapshot.branchActive,
    branchRevision: snapshot.branchRevision,
    snapshotAt: snapshot.snapshotAt,
    tables: validTables,
    summary: computeStatusSummary(validTables),
    seenEventIds: current?.branchId === snapshot.branchId && current.restaurantId === snapshot.restaurantId
      ? current.seenEventIds.filter((id) => !bufferedIds.has(id)) : [],
  };
  let needsReconciliation = false;
  for (const event of [...bufferedEvents].sort((a, b) => a.branchRevision - b.branchRevision)) {
    const result = applyTableStatusEvent(next, event);
    next = result.state;
    needsReconciliation ||= result.needsReconciliation;
  }
  return { state: next, needsReconciliation };
}

export function buildRoomTabs(
  tables: readonly TableStatusItem[],
  branchRooms: readonly Room[] = [],
  branchId?: string,
): RoomSummaryOption[] {
  const map = new Map<string, RoomSummaryOption>();
  for (const room of branchRooms) {
    if (branchId && room.branchId !== branchId) continue;
    map.set(room.id, {
      id: room.id,
      name: room.name,
      isActive: room.isActive === true,
      totalTables: 0,
      occupiedTables: 0,
      availableTables: 0,
    });
  }
  for (const table of tables) {
    const existing = map.get(table.roomId) ?? {
      id: table.roomId,
      name: table.roomName ?? "Chưa rõ khu vực",
      isActive: table.roomActive,
      totalTables: 0,
      occupiedTables: 0,
      availableTables: 0,
    };
    if (existing.totalTables === 0) {
      existing.name = table.roomName ?? existing.name;
      existing.isActive = table.roomActive;
    }
    existing.totalTables += 1;
    if (table.tableStatus === "OCCUPIED") existing.occupiedTables += 1;
    if (table.tableStatus === "AVAILABLE") existing.availableTables += 1;
    map.set(table.roomId, existing);
  }
  return [...map.values()].sort((a, b) => a.name.localeCompare(b.name, "vi", { sensitivity: "base" }));
}

const searchKey = (value: string) =>
  value.normalize("NFD").replace(/\p{M}/gu, "").toLowerCase().replaceAll("đ", "d");

export function filterTableStatusItems(
  tables: readonly TableStatusItem[],
  options: { roomId: string; status: StatusFilter; query: string },
) {
  const needle = searchKey(options.query.trim());
  return tables.filter((item) => {
    if (options.roomId !== "ALL" && item.roomId !== options.roomId) return false;
    if (options.status !== "ALL" && item.tableStatus !== options.status) return false;
    if (!needle) return true;
    return [item.tableName, item.tableId, item.roomName ?? ""]
      .some((value) => searchKey(value).includes(needle));
  });
}

export function qrEntryForTableStatus(
  base: string,
  restaurant: QrRestaurant,
  branch: Branch<unknown>,
  item: TableStatusItem,
): TableQrEntry[] {
  const roomTable: Table = {
    id: item.tableId,
    _id: item.tableId,
    restaurantId: item.restaurantId,
    branchId: item.branchId,
    roomId: item.roomId,
    name: item.tableName,
    capacity: item.capacity,
    isActive: item.isActive,
    isAvailable: item.isAvailable,
    isSeed: false,
    createdAt: null,
    updatedAt: item.updatedAt,
    priority: item.priority,
  };
  const room: RoomWithTables = {
    id: item.roomId,
    _id: item.roomId,
    restaurantId: item.restaurantId,
    branchId: item.branchId,
    name: item.roomName ?? "",
    numberOfTable: 1,
    isActive: item.roomActive,
    isSeed: false,
    createdAt: null,
    updatedAt: null,
    tables: [roomTable],
  };
  const qrBranch: Branch = {
    ...branch,
    managerIds: [],
  };
  return tableQrEntries(base, restaurant, qrBranch, [room], { roomId: item.roomId, tableId: item.tableId });
}

async function request<T>(token: string, signal: AbortSignal, path: string): Promise<T> {
  return requestEnvelope<T>(path, token, signal, BranchApiError, "GET");
}

export const tableStatusService = {
  snapshot: (token: string, signal: AbortSignal, branchId: string) =>
    request<TableStatusSnapshot>(token, signal, `/api/branches/${encodeURIComponent(branchId)}/table-status`),
  singleTable: (token: string, signal: AbortSignal, branchId: string, tableId: string) =>
    request<TableStatusItem>(
      token,
      signal,
      `/api/branches/${encodeURIComponent(branchId)}/table-status/${encodeURIComponent(tableId)}`,
    ),
};
