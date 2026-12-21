import { useEffect, type ReactNode } from "react";

import CallStaffButton from "@/features/call-staff/CallStaffButton";
import GuestAuthScreen from "@/features/guest/GuestAuthScreen";
import { useCustomerSession } from "@/features/guest/useCustomerSession";
import BottomNav from "./BottomNav";
import { useGuestApp } from "./useGuestApp";
import type { HomeTab } from "./types";

interface GuestLayoutProps {
  children: ReactNode;
  activeTab: HomeTab;
  /** Day nut goi nhan vien len khi trang co nut noi o duoi. */
  liftStaffButton?: boolean;
}

/** Khung chung: doc ban tu URL, chua nhap ten thi hien man nhap ten, co roi thi hien trang. */
export default function GuestLayout({ children, activeTab, liftStaffButton }: GuestLayoutProps) {
  const session = useCustomerSession();
  const { guest, syncSession } = useGuestApp();

  useEffect(() => {
    syncSession(session);
  }, [session, syncSession]);

  return (
    <div className="relative flex min-h-screen flex-col bg-app-surface pb-[86px]">
      {guest.isAuthenticatedFor(session.restaurantId, session.branchId, session.tableId) ? (
        <>
          {children}
          <CallStaffButton lifted={liftStaffButton} />
          <BottomNav activeTab={activeTab} />
        </>
      ) : <GuestAuthScreen session={session} />}
    </div>
  );
}
