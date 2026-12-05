import { Navigate } from "react-router-dom";
import { useAppSelector } from "@/store";
import URL from "@/constants/url";
import type { ReactNode } from "react";

interface PublicRouteProps {
  children: ReactNode;
}

export default function PublicRoute({ children }: PublicRouteProps) {
  const { isAuthenticated } = useAppSelector((state) => state.auth);

  if (isAuthenticated) {
    return <Navigate to={URL.Home} replace />;
  }

  return <>{children}</>;
}
