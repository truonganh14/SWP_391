import { apiClient } from "@/shared/api";

const CUSTOMER_AUTH_STORAGE_KEY = "dineaura.customerAuth";

export interface CustomerAuthSession {
  name: string;
  accessToken: string;
  restaurantId: string;
  branchId: string;
  tableId: string;
  sessionId: string;
}

// Doc phien khach (ten + token) da luu trong may
export const readCustomerAuthSession = (): CustomerAuthSession | null => {
  try {
    const session = JSON.parse(localStorage.getItem(CUSTOMER_AUTH_STORAGE_KEY) || "null") as CustomerAuthSession | null;
    return session?.accessToken ? session : null;
  } catch {
    return null;
  }
};

// Luu phien khach vao may
export const saveCustomerAuthSession = (session: CustomerAuthSession) => {
  localStorage.setItem(CUSTOMER_AUTH_STORAGE_KEY, JSON.stringify(session));
};

// Xoa phien khach (het han hoac ra ban)
export const clearCustomerAuthSession = () => {
  localStorage.removeItem(CUSTOMER_AUTH_STORAGE_KEY);
};

/** POST /customer/auth/{restaurantId}/{branchId}/{tableId} - nhap ten de vao phien ban, nhan guest token. */
export const createCustomerGuest = async (
  restaurantId: string,
  branchId: string,
  tableId: string,
  name: string,
): Promise<CustomerAuthSession> => {
  const response = await apiClient.post<{ data: { guestToken: string; session: { id: string } } }>(
    `/customer/auth/${restaurantId}/${branchId}/${tableId}`,
    { name },
  );
  const { guestToken, session } = response.data.data;
  return { name, accessToken: guestToken, restaurantId, branchId, tableId, sessionId: session.id };
};
