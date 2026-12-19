import type { Table } from "@/types/table.type";

/** "Tang 1 · Ban 5", hoac chu "dang tai" / "khong ro ban". */
export const getTableLabel = (table: Table, t: (key: string) => string) => {
  if (table.tableName === "Loading table...") return t("header.loadingTable");
  if (table.tableName === "Unknown table") return t("header.unknownTable");
  return [table.roomName, table.tableName].filter(Boolean).join(" · ");
};
