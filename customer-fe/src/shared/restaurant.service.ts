import { apiClient } from "./api";
import type { Table } from "./types";

export interface CustomerRestaurantBranch {
  restaurantName: string;
  logoUrl: string;
  branchName: string;
  address: string;
  bankAccount: { bankName: string; accountName: string; accountNumber: string };
}

interface ApiRestaurantBranch {
  restaurant: {
    name?: string | null;
    logoLink?: string | null;
    defaultBankAccount?: { bankName?: string | null; accountName?: string | null; accountNumber?: string | null } | null;
  };
  currentBranch: { name?: string | null; address?: string | null };
}

/** GET /customer/restaurants/{restaurantId}/{branchId} - ten, logo, chi nhanh, ngan hang. */
export const getCustomerRestaurantBranch = async (restaurantId: string, branchId: string): Promise<CustomerRestaurantBranch> => {
  const response = await apiClient.get<{ data: ApiRestaurantBranch }>(`/customer/restaurants/${restaurantId}/${branchId}`);
  const { restaurant, currentBranch } = response.data.data;
  const bank = restaurant.defaultBankAccount;
  return {
    restaurantName: restaurant.name ?? "",
    logoUrl: restaurant.logoLink ?? "",
    branchName: currentBranch.name ?? "",
    address: currentBranch.address ?? "",
    bankAccount: {
      bankName: bank?.bankName ?? "",
      accountName: bank?.accountName ?? "",
      accountNumber: bank?.accountNumber ?? "",
    },
  };
};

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
