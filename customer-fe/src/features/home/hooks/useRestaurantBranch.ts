import { useEffect, useState } from "react";

import {
  getCustomerRestaurantBranch,
  type CustomerRestaurantBranch,
} from "../services/restaurant.service";

const EMPTY_RESTAURANT_BRANCH: CustomerRestaurantBranch = {
  restaurantName: "",
  logoUrl: "",
  branchName: "",
  address: "",
  bankAccount: {
    bankName: "",
    accountName: "",
    accountNumber: "",
  },
};

export const useRestaurantBranch = (restaurantId: string, branchId: string, enabled = true) => {
  const requestKey = `${restaurantId}:${branchId}`;
  const [state, setState] = useState<{
    requestKey: string;
    data: CustomerRestaurantBranch;
    loading: boolean;
  }>(() => ({ requestKey, data: EMPTY_RESTAURANT_BRANCH, loading: true }));

  useEffect(() => {
    let mounted = true;

    if (!enabled) {
      return () => {
        mounted = false;
      };
    }

    getCustomerRestaurantBranch(restaurantId, branchId)
      .then((data) => {
        if (mounted) setState({ requestKey, data, loading: false });
      })
      .catch((error) => {
        console.warn("Failed to load customer restaurant metadata", error);
        if (mounted) setState({ requestKey, data: EMPTY_RESTAURANT_BRANCH, loading: false });
      });

    return () => {
      mounted = false;
    };
  }, [branchId, enabled, requestKey, restaurantId]);

  if (!enabled) {
    return { data: EMPTY_RESTAURANT_BRANCH, loading: false };
  }

  if (state.requestKey !== requestKey) {
    return { data: EMPTY_RESTAURANT_BRANCH, loading: true };
  }

  return { data: state.data, loading: state.loading };
};
