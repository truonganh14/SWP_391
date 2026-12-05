import { apiClient } from "@/services/api";

export interface CustomerBankAccount {
  bankName: string;
  accountName: string;
  accountNumber: string;
}

export interface CustomerRestaurantBranch {
  restaurantName: string;
  logoUrl: string;
  branchName: string;
  address: string;
  bankAccount: CustomerBankAccount;
}

type UnknownRecord = Record<string, unknown>;

const asRecord = (value: unknown): UnknownRecord => (
  typeof value === "object" && value !== null ? value as UnknownRecord : {}
);

const toText = (...values: unknown[]) => {
  for (const value of values) {
    if (typeof value === "string" && value.trim()) return value.trim();
    if (typeof value === "number") return String(value);
  }
  return "";
};

const unwrapData = (payload: unknown) => {
  let current = asRecord(payload);

  for (let index = 0; index < 2; index += 1) {
    const nested = asRecord(current.data);
    if (Object.keys(nested).length === 0) break;
    current = nested;
  }

  return current;
};

const normalizeRestaurantBranch = (payload: unknown): CustomerRestaurantBranch => {
  const data = unwrapData(payload);
  const restaurant = asRecord(data.restaurant ?? data.currentRestaurant ?? data.restaurantId);
  const branch = asRecord(data.branch ?? data.currentBranch ?? data.branchId);
  const restaurantBank = asRecord(
    restaurant.defaultBankAccount ?? restaurant.bankAccount ?? data.defaultBankAccount,
  );
  const branchBank = asRecord(branch.defaultBankAccount ?? branch.bankAccount);

  return {
    restaurantName: toText(
      restaurant.name,
      restaurant.restaurantName,
      data.restaurantName,
      data.name,
    ),
    logoUrl: toText(
      restaurant.logoLink,
      restaurant.logoUrl,
      restaurant.logo,
      data.logoLink,
      data.logoUrl,
      data.logo,
    ),
    branchName: toText(branch.name, branch.branchName, data.branchName),
    address: toText(branch.address, branch.location, data.branchAddress, restaurant.address, data.address),
    bankAccount: {
      bankName: toText(branchBank.bankName, branchBank.bankCode, restaurantBank.bankName, restaurantBank.bankCode),
      accountName: toText(branchBank.accountName, branchBank.beneficiaryName, restaurantBank.accountName, restaurantBank.beneficiaryName),
      accountNumber: toText(branchBank.accountNumber, branchBank.accountNo, restaurantBank.accountNumber, restaurantBank.accountNo),
    },
  };
};

export const getCustomerRestaurantBranch = async (
  restaurantId: string,
  branchId: string,
): Promise<CustomerRestaurantBranch> => {
  const response = await apiClient.get<unknown>(
    `/customer/restaurants/${restaurantId}/${branchId}`,
  );

  return normalizeRestaurantBranch(response.data);
};
