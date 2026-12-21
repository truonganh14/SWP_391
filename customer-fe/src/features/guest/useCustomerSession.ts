import { useEffect, useMemo, useState } from "react";
import { useParams, useSearchParams } from "react-router-dom";

import type { Table } from "@/shared/types";
import { DEFAULT_BRANCH_ID, DEFAULT_RESTAURANT_ID, DEFAULT_ROOM_ID, DEFAULT_TABLE_ID } from "@/shared/constants";
import type { CustomerSession } from "@/shared/useGuestApp";
import { getCustomerTable } from "@/shared/restaurant.service";

// Doc nha hang, chi nhanh, phong, ban tu link QR (URL) roi tai thong tin ban; trong luc tai hien ban tam.

// Ban tam hien trong luc tai ten ban that
const createFallbackTable = (roomId: string, tableId: string): Table => ({
  roomId,
  roomName: "Loading room...",
  tableId,
  tableName: "Loading table...",
  capacity: 0,
  isAvailable: false,
});

// Doc nha hang / chi nhanh / ban tu link QR roi tai ten ban
export const useCustomerSession = (): CustomerSession => {
  const params = useParams<{ restaurantId?: string; branchId?: string }>();
  const [searchParams] = useSearchParams();
  const restaurantId = params.restaurantId || searchParams.get("restaurantId") || DEFAULT_RESTAURANT_ID;
  const branchId = params.branchId || searchParams.get("branchId") || DEFAULT_BRANCH_ID;
  const roomId = searchParams.get("roomId") || searchParams.get("room") || DEFAULT_ROOM_ID;
  const tableId = searchParams.get("tableId") || searchParams.get("table") || DEFAULT_TABLE_ID;
  const requestKey = `${restaurantId}:${branchId}:${roomId}:${tableId}`;
  const [tableState, setTableState] = useState<{
    requestKey: string;
    table: Table;
  }>(() => ({
    requestKey,
    table: createFallbackTable(roomId, tableId),
  }));
  const table = tableState.requestKey === requestKey
    ? tableState.table
    : createFallbackTable(roomId, tableId);
  const tableLoading = tableState.requestKey !== requestKey || table.roomName === "Loading room...";

  useEffect(() => {
    let mounted = true;

    getCustomerTable(restaurantId, branchId, tableId)
      .then((matchedTable) => {
        if (!mounted) return;

        setTableState({
          requestKey,
          table: matchedTable ?? {
            ...createFallbackTable(roomId, tableId),
            roomName: "Unknown room",
            tableName: "Unknown table",
          },
        });
      })
      .catch((error) => {
        console.warn("Failed to load customer table metadata", error);
        if (mounted) {
          setTableState({
            requestKey,
            table: {
              ...createFallbackTable(roomId, tableId),
              roomName: "Unknown room",
              tableName: "Unknown table",
            },
          });
        }
      });

    return () => {
      mounted = false;
    };
  }, [restaurantId, branchId, requestKey, roomId, tableId]);

  return useMemo(() => ({
    restaurantId,
    branchId,
    roomId: table.roomId,
    tableId: table.tableId,
    table,
    tableLoading,
  }), [restaurantId, branchId, table, tableLoading]);
};
