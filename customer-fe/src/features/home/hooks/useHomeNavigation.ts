import { useLocation, useNavigate } from "react-router-dom";

import { TABS } from "@/constants/tab";
import URL from "@/constants/url";
import { useHomeFeature } from "../context/home-feature.context";
import type { HomeTab } from "../types/menu.type";
import { getSessionSearch } from "../utils/navigation.utils";

/** Chuyen giua 3 trang cua khach. */
export const useHomeNavigation = () => {
  const navigate = useNavigate();
  const location = useLocation();
  const { session } = useHomeFeature();

  return (tab: HomeTab) => navigate({
    pathname: {
      [TABS.MENU]: `/customer/menu/${session.restaurantId}/${session.branchId}`,
      [TABS.ORDER]: URL.Orders,
      [TABS.CART]: URL.Cart,
    }[tab],
    search: getSessionSearch(session, location.search),
  });
};
