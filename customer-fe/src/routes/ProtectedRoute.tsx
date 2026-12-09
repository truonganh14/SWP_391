import URL from "@/constants/url";
import { Navigate } from "react-router-dom";
import { useAppSelector, useAppDispatch } from "@/store";
import { logout } from "@/store/authSlice";
import { useEffect, type ReactNode } from "react";

function isTokenExpired(token: string): boolean {
  try {
    const payload = token.split(".")[1];
    if (!payload) return false;

    const decoded = JSON.parse(atob(payload));
    const exp = decoded.exp;

    if (!exp) return false;

    return Date.now() / 1000 > exp;
  } catch (e) {
    console.error("Token checking error:", e);
    return true;
  }
}

interface ProtectedRouteProps {
  children: ReactNode;
}

export default function ProtectedRoute({ children }: ProtectedRouteProps) {
  const { isAuthenticated, token } = useAppSelector((state) => state.auth);
  const dispatch = useAppDispatch();

  useEffect(() => {
    if (token && isTokenExpired(token)) {
      dispatch(logout());
    }
  }, [token, dispatch]);

  if (!isAuthenticated || (token && isTokenExpired(token))) {
    return <Navigate to={URL.Login} replace />;
  }

  return <>{children}</>;
}
