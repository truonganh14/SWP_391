import { useEffect } from "react";

import type { CustomerSession } from "../context/home-feature.context";
import { useHomeFeature } from "../context/home-feature.context";

export const useSyncHomeSession = (session: CustomerSession) => {
  const { syncSession } = useHomeFeature();

  useEffect(() => {
    syncSession(session);
  }, [session, syncSession]);
};
