import { apiClient } from "@/services/api";
import type { Table } from "@/types/table.type";

interface CustomerTableEnvelope {
  data?: {
    table?: Table;
  };
}

/** GET /customer/restaurants/{restaurantId}/{branchId}?tableId= - ten ban va phong cua khach. */
export const getCustomerTable = async (
  restaurantId: string,
  branchId: string,
  tableId: string,
): Promise<Table | null> => {
  const response = await apiClient.get<CustomerTableEnvelope>(
    `/customer/restaurants/${restaurantId}/${branchId}`,
    { params: { tableId } },
  );

  return response.data.data?.table ?? null;
};
