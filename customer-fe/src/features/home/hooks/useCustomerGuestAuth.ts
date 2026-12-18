import { useCallback, useEffect, useState } from "react";

import {
  clearCustomerAuthSession,
  createCustomerGuest,
  isCustomerAuthForTable,
  readCustomerAuthSession,
  saveCustomerAuthSession,
  type CustomerAuthSession,
} from "../services/customer-auth.service";

interface AuthenticateGuestParams {
  restaurantId: string;
  branchId: string;
  tableId: string;
  name: string;
}

export const CUSTOMER_AUTH_CHANGED_EVENT = "dineaura:customer-auth-changed";

export const useCustomerGuestAuth = () => {
  const [session, setSession] = useState<CustomerAuthSession | null>(() => readCustomerAuthSession());
  const [authenticating, setAuthenticating] = useState(false);

  const refreshGuestAuth = useCallback(() => {
    setSession(readCustomerAuthSession());
  }, []);

  const clearGuestAuth = useCallback(() => {
    clearCustomerAuthSession();
    setSession(null);
    window.dispatchEvent(new Event(CUSTOMER_AUTH_CHANGED_EVENT));
  }, []);

  /** Phien duoc nhan vien chuyen ban: giu nguyen token, chi doi ban (BR4-30). */
  const moveToTable = useCallback((tableId: string) => {
    const current = readCustomerAuthSession();
    if (!current || current.tableId === tableId) return;
    const moved = { ...current, tableId };
    saveCustomerAuthSession(moved);
    setSession(moved);
    window.dispatchEvent(new Event(CUSTOMER_AUTH_CHANGED_EVENT));
  }, []);

  const authenticateGuest = useCallback(async ({
    restaurantId,
    branchId,
    tableId,
    name,
  }: AuthenticateGuestParams) => {
    setAuthenticating(true);
    try {
      const nextSession = await createCustomerGuest(restaurantId, branchId, tableId, {
        name: name.trim(),
      });
      saveCustomerAuthSession(nextSession);
      setSession(nextSession);
      window.dispatchEvent(new Event(CUSTOMER_AUTH_CHANGED_EVENT));
      return nextSession;
    } finally {
      setAuthenticating(false);
    }
  }, []);

  useEffect(() => {
    const syncAuth = () => refreshGuestAuth();
    window.addEventListener(CUSTOMER_AUTH_CHANGED_EVENT, syncAuth);
    window.addEventListener("storage", syncAuth);

    return () => {
      window.removeEventListener(CUSTOMER_AUTH_CHANGED_EVENT, syncAuth);
      window.removeEventListener("storage", syncAuth);
    };
  }, [refreshGuestAuth]);

  const isAuthenticatedFor = useCallback((
    restaurantId: string,
    branchId: string,
    tableId: string,
  ) => isCustomerAuthForTable(session, restaurantId, branchId, tableId), [session]);

  return {
    session,
    authenticating,
    authenticateGuest,
    clearGuestAuth,
    moveToTable,
    refreshGuestAuth,
    isAuthenticatedFor,
  };
};
