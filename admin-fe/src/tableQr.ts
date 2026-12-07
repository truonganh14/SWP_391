import type { Branch } from "./branch";
import type { RestaurantProfile } from "./restaurant";
import type { RoomWithTables, Table } from "./roomTable";

export type QrScope = { roomId?: string; tableId?: string };
export type QrRestaurant = Pick<RestaurantProfile, "id" | "name" | "logoLink" | "status">;

export interface TableQrEntry {
  table: Table;
  room: RoomWithTables;
  url: string;
  filename: string;
}

const objectId = /^[a-f0-9]{24}$/i;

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

function safeFilename(branch: string, room: string, table: string) {
  const clean = (value: string) => Array.from(value.normalize("NFC")
    .replace(/[<>:"/\\|?*\u0000-\u001f\u007f]/g, "_").replace(/^[ .]+|[ .]+$/g, ""))
    .slice(0, 32).join("").replace(/[ .]+$/g, "") || "_";
  return `DineAura_${[branch, room, table].map(clean).join("_")}.png`;
}

export function tableQrEntries(base: string, restaurant: QrRestaurant, branch: Branch, rooms: RoomWithTables[], scope: QrScope) {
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
      entries.set(table.id, { table, room, url: url.href, filename: safeFilename(branch.name, room.name, table.name) });
    }
  }
  return [...entries.values()];
}
