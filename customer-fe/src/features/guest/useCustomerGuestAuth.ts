import { useCallback, useEffect, useState } from "react";

import { clearCustomerAuthSession, createCustomerGuest, readCustomerAuthSession, saveCustomerAuthSession, type CustomerAuthSession } from "./customer-auth.service";

export const CUSTOMER_AUTH_CHANGED_EVENT = "dineaura:customer-auth-changed";

type TableRef = { restaurantId: string; branchId: string; tableId: string };

/** Phien cua khach (ten + guest token), luu trong localStorage; api.ts va socket.ts cung nghe su kien doi phien. */
export const useCustomerGuestAuth = () => {
  const [session, setSession] = useState<CustomerAuthSession | null>(readCustomerAuthSession);
  const [authenticating, setAuthenticating] = useState(false);

  // Doc lai phien khach khi tab khac doi
  const refreshGuestAuth = useCallback(() => setSession(readCustomerAuthSession()), []);

  // Luu phien moi va bao cho api / socket biet
  const changeSession = useCallback((next: CustomerAuthSession | null) => {
    if (next) saveCustomerAuthSession(next);
    else clearCustomerAuthSession();
    setSession(next);
    window.dispatchEvent(new Event(CUSTOMER_AUTH_CHANGED_EVENT));
  }, []);

  // Xoa phien khach, quay ve man nhap ten
  const clearGuestAuth = useCallback(() => changeSession(null), [changeSession]);

  /** Phien duoc nhan vien chuyen ban: giu nguyen token, chi doi ban (BR4-30). */
  const moveToTable = useCallback((tableId: string) => {
    const current = readCustomerAuthSession();
    if (current && current.tableId !== tableId) changeSession({ ...current, tableId });
  }, [changeSession]);

  // Nhap ten vao ban: goi API roi luu phien
  const authenticateGuest = async ({ restaurantId, branchId, tableId }: TableRef, name: string) => {
    setAuthenticating(true);
    try {
      changeSession(await createCustomerGuest(restaurantId, branchId, tableId, name));
    } finally {
      setAuthenticating(false);
    }
  };

  useEffect(() => {
    window.addEventListener(CUSTOMER_AUTH_CHANGED_EVENT, refreshGuestAuth);
    window.addEventListener("storage", refreshGuestAuth);
    return () => {
      window.removeEventListener(CUSTOMER_AUTH_CHANGED_EVENT, refreshGuestAuth);
      window.removeEventListener("storage", refreshGuestAuth);
    };
  }, [refreshGuestAuth]);

  // Phien dang luu co dung ban dang ngoi khong
  const isAuthenticatedFor = (restaurantId: string, branchId: string, tableId: string) => (
    session?.restaurantId === restaurantId && session.branchId === branchId && session.tableId === tableId
  );

  return { session, authenticating, authenticateGuest, clearGuestAuth, moveToTable, refreshGuestAuth, isAuthenticatedFor };
};
