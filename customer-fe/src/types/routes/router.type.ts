import type { ReactElement } from "react";

export type ItemRouteType = {
  key: string;
  element: ReactElement;
  layout: string;
  roles?: string[];
  children?: ItemRouteType[];
};
