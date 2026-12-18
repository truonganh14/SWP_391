import { authenticatedRequest } from "@/shared/auth";
import { BranchApiError } from "@/features/branches/branch";
import type { Branch } from "@/features/branches/branch";

export interface Room {
  id: string;
  _id: string;
  restaurantId: string;
  branchId: string;
  name: string;
  numberOfTable: number;
  isActive: boolean | null;
  isSeed: boolean | null;
  createdAt: string | null;
  updatedAt: string | null;
}

export interface Table extends Omit<Room, "numberOfTable"> {
  roomId: string;
  capacity: number | null;
  isAvailable: boolean | null;
  isDeleted?: boolean;
  priority?: number;
}

interface TableGroup {
  id: string;
  roomName: string;
  numberOfTable: number;
  tables: Table[];
}

export interface RoomWithTables extends Room {
  tables: Table[];
}

interface BulkChange {
  matchedCount: number;
  modifiedCount: number;
}

export type RoomImportArea = {
  name: string;
  tables: { name: string; capacity: number }[];
};

export const ownerRoomTableRoute = "/:slug/dashboard/branches/:branchId/rooms-tables";
export const managerRoomTableRoute = "/branches/:branchId/rooms-tables";
export const validBranchId = (id: string) => /^[a-f\d]{24}$/i.test(id);

const messages: Record<string, string> = {
  ROOM_NOT_FOUND: "Không tìm thấy khu vực trong phạm vi truy cập.",
  TABLE_NOT_FOUND: "Không tìm thấy bàn trong phạm vi truy cập.",
  BRANCH_INACTIVE: "Chi nhánh đang vô hiệu hóa.",
  ROOM_INACTIVE: "Khu vực đang ẩn. Hãy kích hoạt khu vực trước.",
  TABLE_INACTIVE: "Bàn đang vô hiệu hóa. Hãy kích hoạt bàn trước.",
  ROOM_BRANCH_MISMATCH: "Chỉ có thể chuyển bàn giữa các khu vực trong cùng chi nhánh.",
  TABLE_BRANCH_MISMATCH: "Chỉ có thể chuyển khách trong cùng chi nhánh.",
  SAME_TABLE: "Hãy chọn một bàn khác.",
  SESSION_NOT_OPEN: "Khách không còn ở bàn này. Hãy đóng hộp thoại và xem lại sơ đồ.",
  SESSION_ALREADY_PAID: "Phiên này đã thanh toán, không thể chuyển bàn.",
  TARGET_TABLE_OCCUPIED: "Bàn muốn chuyển tới đã có món. Hãy chọn bàn khác.",
  NOT_PAYMENT_YET: "Bàn còn món chưa được hủy. Chưa thể giải phóng bàn.",
  DUPLICATE_IDS: "Danh sách đã chọn chứa ID trùng.",
  INVALID_ID: "Mã tài nguyên không hợp lệ.",
  ROOM_IMPORT_LIMIT_EXCEEDED: "File vượt quá số lượng khu vực hoặc bàn cho phép.",
  DUPLICATE_ROOM_NAME_IN_IMPORT: "File có tên khu vực bị trùng.",
  DUPLICATE_TABLE_NAME_IN_IMPORT: "Trong một khu vực có tên bàn bị trùng.",
};

export class RoomTableApiError extends BranchApiError {
  constructor(status: number, code?: string) {
    super(status, code);
    if (code && Object.hasOwn(messages, code)) this.message = messages[code];
    else if (status === 400) this.message = "Dữ liệu khu vực hoặc bàn chưa hợp lệ. Vui lòng kiểm tra và thử lại.";
    else if (status === 404 && code !== "BRANCH_NOT_FOUND") this.message = "Không tìm thấy tài nguyên trong phạm vi truy cập.";
    else if (status === 409 && !code) this.message = "Dữ liệu đã thay đổi. Vui lòng đối chiếu và thử lại.";
  }
}

export class PartialTableBatchCreationError extends RoomTableApiError {
  constructor() {
    super(503);
    this.message = "Một phần bàn đã được tạo nhưng thao tác chưa hoàn tất. Hãy đóng hộp thoại để tải lại và kiểm tra trước khi thêm tiếp.";
  }
}

export function mutationNeedsReload(error: unknown) {
  // A lost mutation lease can be reported after the first write has committed.
  return !(error instanceof BranchApiError) || error.status >= 500 || error.code === "BRANCH_MUTATION_BUSY";
}

async function request<T>(token: string, signal: AbortSignal, path: string, method = "GET", body?: object, timeoutMs = 12_000): Promise<T> {
  const requestSignal = AbortSignal.any([signal, AbortSignal.timeout(timeoutMs)]);
  const response = await authenticatedRequest(path, token, { method, signal: requestSignal, body: body && JSON.stringify(body) });
  const payload = await response.json().catch(() => {
    requestSignal.throwIfAborted();
    return null;
  });
  if (!response.ok || payload?.success !== true || !Object.hasOwn(payload, "data")) {
    throw new RoomTableApiError(response.ok ? 502 : response.status, payload?.errorCode);
  }
  return payload.data;
}

export function roomTableService(token: string, signal: AbortSignal) {
  const send = <T>(path: string, method?: "GET" | "POST" | "PUT", body?: object) =>
    request<T>(token, signal, `/api/${path}`, method, body);
  const id = encodeURIComponent;
  const status = (active: boolean) => active ? "active" : "deactive";
  return {
    rooms: (branchId: string) => send<Room[]>(`rooms/${id(branchId)}`),
    tables: (branchId: string) => send<TableGroup[]>(`tables/?branchId=${id(branchId)}`),
    createRoom: (branchId: string, name: string) => send<Room>("rooms/", "POST", { branchId, name }),
    importRooms: (branchId: string, areas: RoomImportArea[]) =>
      request<Room[]>(token, signal, "/api/rooms/import", "POST", { branchId, areas }, 30_000),
    renameRoom: (roomId: string, name: string) => send<Room>(`rooms/${id(roomId)}`, "PUT", { name }),
    roomStatus: (roomId: string, active: boolean) => send<Room>(`rooms/${id(roomId)}/${status(active)}`, "PUT"),
    createTable: (branchId: string, roomId: string, name: string, capacity: number) =>
      send<Table>("tables/", "POST", { branchId, roomId, name, capacity }),
    updateTable: (tableId: string, name: string, capacity: number) =>
      send<Table>(`tables/${id(tableId)}`, "PUT", { name, capacity }),
    tableStatus: (tableId: string, active: boolean) => send<Table>(`tables/${id(tableId)}/${status(active)}`, "PUT"),
    availability: (tableId: string, isAvailable: boolean) =>
      send<Table>("tables/change-availability", "PUT", { tableId, isAvailable }),
    transferSession: (tableId: string, guestSessionId: string, targetTableId: string) =>
      send<{ sessionId: string; fromTableId: string; tableId: string; tableName: string }>(
        "tables/transfer-session", "PUT", { tableId, guestSessionId, targetTableId }),
    move: (roomId: string, tableIds: string[]) =>
      send<BulkChange>("tables/change-room", "PUT", { roomId, tableIds }),
  };
}

export function joinRoomTables(branch: Branch, rooms: Room[], groups: TableGroup[]): RoomWithTables[] {
  const byRoom = new Map(groups.map((group) => [group.id, group.tables]));
  const inBranch = (item: Room | Table) => item.branchId === branch.id && item.restaurantId === branch.restaurantId;
  return rooms.filter(inBranch).map((room) => ({
    ...room,
    tables: (byRoom.get(room.id) ?? []).filter((table) => inBranch(table) && table.roomId === room.id),
  }));
}

export function tableOperates(room: Room, table: Table, branchActive: boolean) {
  return branchActive && room.isActive === true && table.isActive === true;
}

export function tableIsFree(room: Room, table: Table, branchActive: boolean) {
  return tableOperates(room, table, branchActive) && table.isAvailable === true;
}

export function moveDestinations(rooms: Room[], source: Room) {
  return rooms.filter((room) => room.id !== source.id && room.isActive === true
    && room.branchId === source.branchId && room.restaurantId === source.restaurantId);
}

export function validateRoomTableName(value: string) {
  return value.trim() ? "" : "Vui lòng nhập tên.";
}

export function hasDuplicateRoomTableNames(
  names: string[],
  existing: Pick<Table, "id" | "name">[],
  excludedId?: string,
) {
  const seen = new Set(existing.filter((table) => table.id !== excludedId)
    .map((table) => table.name.trim().toLowerCase()));
  for (const name of names) {
    const normalized = name.trim().toLowerCase();
    if (normalized && seen.has(normalized)) return true;
    if (normalized) seen.add(normalized);
  }
  return false;
}

export function hasDuplicateRoomNames(
  names: string[],
  existing: Pick<Room, "id" | "name">[],
  excludedId?: string,
) {
  const seen = new Set(existing.filter((room) => room.id !== excludedId)
    .map((room) => room.name.trim().toLowerCase()));
  for (const name of names) {
    const normalized = name.trim().toLowerCase();
    if (normalized && seen.has(normalized)) return true;
    if (normalized) seen.add(normalized);
  }
  return false;
}

export function validateCapacity(value: string) {
  const capacity = Number(value);
  return /^\d+$/.test(value.trim()) && Number.isInteger(capacity) && capacity > 0 && capacity <= 2_147_483_647
    ? "" : "Sức chứa phải là số nguyên từ 1 đến 2.147.483.647.";
}
