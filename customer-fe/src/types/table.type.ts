export type Table = {
  tableId: string;
  tableName: string;
  capacity: number;
  isAvailable: boolean;
  roomId: string;
  roomName: string;
};

export type Room = {
  roomId: string;
  roomName: string;
  tables: Omit<Table, "roomId" | "roomName">[];
};
