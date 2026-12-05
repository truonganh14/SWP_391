import { useLocation, useNavigate } from "react-router-dom";

import type { HomeTab } from "../types/menu.type";
import { getPathByHomeTab } from "../utils/navigation.utils";
import { useHomeFeature } from "../context/home-feature.context";
import { TABS } from "@/constants/tab";

export const useHomeNavigation = () => {
  const navigate = useNavigate();
  const location = useLocation();
  const { session } = useHomeFeature();

  return (tab: HomeTab) => {
    const searchParams = new URLSearchParams(location.search);
    searchParams.set("restaurantId", session.restaurantId);
    searchParams.set("branchId", session.branchId);
    searchParams.set("roomId", session.roomId);
    searchParams.set("tableId", session.tableId);

    navigate({
      pathname: tab === TABS.MENU
        ? `/customer/menu/${session.restaurantId}/${session.branchId}`
        : getPathByHomeTab(tab),
      search: `?${searchParams.toString()}`,
    });
  };
};
