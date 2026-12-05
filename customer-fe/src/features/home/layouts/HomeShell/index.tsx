import type { ReactNode } from "react";

import BottomNav from "../../../../components/BottomNav";
import CallStaffButton from "../../components/CallStaffButton";
import CartSummary from "../../components/CartSummary";
import GuestAuthScreen from "../../components/GuestAuthScreen";
import { useHomeFeature, type CustomerSession } from "../../context/home-feature.context";
import { useHomeNavigation } from "../../hooks/useHomeNavigation";
import type { HomeTab } from "../../types/menu.type";
import { TABS } from "@/constants/tab";

interface HomeShellProps {
  children: ReactNode;
  activeTab: HomeTab;
  cartCount: number;
  cartTotal: number;
  showCartSummary?: boolean;
  liftStaffButton?: boolean;
  customerSession?: CustomerSession;
}

export default function HomeShell({
  children,
  activeTab,
  cartCount,
  cartTotal,
  showCartSummary = false,
  liftStaffButton = false,
  customerSession,
}: HomeShellProps) {
  const navigateTab = useHomeNavigation();
  const { guest, session } = useHomeFeature();
  const activeSession = customerSession ?? session;
  const hasGuestAuth = guest.isAuthenticatedFor(
    activeSession.restaurantId,
    activeSession.branchId,
    activeSession.tableId,
  );
  const showLiftedStaffButton = liftStaffButton || (showCartSummary && cartCount > 0);

  return (
    <div className="min-h-screen bg-app-shell md:flex md:items-center md:justify-center">
      <div className="relative mx-auto flex min-h-screen w-full flex-col overflow-y-auto bg-app-surface pb-[86px] shadow-2xl scrollbar-none md:rounded-[30px] md:ring-8 md:ring-stone-900/80">
        {!hasGuestAuth ? (
          <GuestAuthScreen session={activeSession} />
        ) : (
          <>
            {children}

            <CallStaffButton lifted={showLiftedStaffButton} />

            {showCartSummary && (
              <CartSummary
                totalCount={cartCount}
                totalPrice={cartTotal}
                onViewCart={() => navigateTab(TABS.CART)}
              />
            )}

            <BottomNav
              activeTab={activeTab}
              setActiveTab={navigateTab}
              cartCount={cartCount}
            />
          </>
        )}
      </div>
    </div>
  );
}
