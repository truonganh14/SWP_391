import { useLocation, useNavigate } from "react-router-dom";

import { TABS, URL } from "./constants";
import { useGuestApp } from "./useGuestApp";
import type { HomeTab } from "./types";
import { getSessionSearch } from "./utils";

/** Chuyen giua 3 trang cua khach. */
export const useGuestNavigation = () => {
  const navigate = useNavigate();
  const location = useLocation();
  const { session } = useGuestApp();

  return (tab: HomeTab) => navigate({
    pathname: {
      [TABS.MENU]: `/customer/menu/${session.restaurantId}/${session.branchId}`,
      [TABS.ORDER]: URL.Orders,
      [TABS.CART]: URL.Cart,
    }[tab],
    search: getSessionSearch(session, location.search),
  });
};
