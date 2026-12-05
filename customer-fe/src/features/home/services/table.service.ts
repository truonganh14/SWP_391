import { apiClient } from "@/services/api";
import type { Room, Table } from "@/types/table.type";

interface CustomerTablesEnvelope {
  data?: {
    rooms?: Room[];
  };
}

export const getCustomerTables = async (branchId: string): Promise<Room[]> => {
  const response = await apiClient.get<CustomerTablesEnvelope>(
    `/customer/tables/${branchId}`,
  );

  return Array.isArray(response.data.data?.rooms) ? response.data.data.rooms : [];
};

export const findCustomerTable = (
  rooms: Room[],
  roomId: string,
  tableId: string,
): Table | null => {
  const selectedRoom = rooms.find((room) => room.roomId === roomId);
  const roomWithTable = selectedRoom?.tables.some((table) => table.tableId === tableId)
    ? selectedRoom
    : rooms.find((room) => room.tables.some((table) => table.tableId === tableId));
  const table = roomWithTable?.tables.find((entry) => entry.tableId === tableId);

  if (!roomWithTable || !table) return null;

  return {
    ...table,
    roomId: roomWithTable.roomId,
    roomName: roomWithTable.roomName,
  };
};
