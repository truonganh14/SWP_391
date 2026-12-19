import type { ReactNode } from "react";

import BottomNav from "@/components/BottomNav";
import CallStaffButton from "../../components/CallStaffButton";
import GuestAuthScreen from "../../components/GuestAuthScreen";
import { useHomeFeature } from "../../context/home-feature.context";
import { useCustomerSession } from "../../hooks/useCustomerSession";
import { useSyncHomeSession } from "../../hooks/useSyncHomeSession";
import type { HomeTab } from "../../types/menu.type";

interface HomeShellProps {
  children: ReactNode;
  activeTab: HomeTab;
  /** Day nut goi nhan vien len khi trang co nut noi o duoi. */
  liftStaffButton?: boolean;
}

/** Khung chung: doc ban tu URL, chua nhap ten thi hien man nhap ten, co roi thi hien trang. */
export default function HomeShell({ children, activeTab, liftStaffButton }: HomeShellProps) {
  const session = useCustomerSession();
  useSyncHomeSession(session);
  const { guest } = useHomeFeature();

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
