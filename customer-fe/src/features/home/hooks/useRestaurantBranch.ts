import { useEffect, useState } from "react";

import { getCustomerRestaurantBranch, type CustomerRestaurantBranch } from "../services/restaurant.service";

const EMPTY: CustomerRestaurantBranch = {
  restaurantName: "",
  logoUrl: "",
  branchName: "",
  address: "",
  bankAccount: { bankName: "", accountName: "", accountNumber: "" },
};

/** Ten, logo, chi nhanh va ngan hang cua nha hang khach dang ngoi. */
export const useRestaurantBranch = (restaurantId: string, branchId: string, enabled: boolean) => {
  const scope = restaurantId + "/" + branchId;
  const [loaded, setLoaded] = useState({ scope: "", data: EMPTY });

  useEffect(() => {
    if (!enabled) return;
    let mounted = true;
    getCustomerRestaurantBranch(restaurantId, branchId)
      .then((data) => { if (mounted) setLoaded({ scope, data }); })
      .catch((error) => console.warn("Failed to load restaurant", error));
    return () => { mounted = false; };
  }, [branchId, enabled, restaurantId, scope]);

  return { data: enabled && loaded.scope === scope ? loaded.data : EMPTY };
};
