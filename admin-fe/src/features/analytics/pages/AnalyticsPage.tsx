import { useEffect } from "react";
import type { AdminProfile } from "../../../shared/api/auth";
import { canAccessAnalytics } from "../analytics";
import AnalyticsWorkspace from "../components/AnalyticsWorkspace";
import type { RestaurantProfile } from "../../restaurant/api/restaurant";

interface Props {
  token: string;
  profile: AdminProfile;
  restaurant: RestaurantProfile;
  onExpired: () => void;
  onNotice?: (message: string) => void;
}

export default function AnalyticsPage({ token, profile, restaurant, onExpired, onNotice }: Props) {
  useEffect(() => {
    document.title = `Báo cáo & Thống kê · ${restaurant.name} | DineAura`;
  }, [restaurant.name]);

  const allowed = canAccessAnalytics(profile.role, "chain");

  return (
    <AnalyticsWorkspace
      scope="chain"
      token={token}
      canExport={allowed}
      restaurant={restaurant}
      onExpired={onExpired}
      onNotice={onNotice}
    />
  );
}
