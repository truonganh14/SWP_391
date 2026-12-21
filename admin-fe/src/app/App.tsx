import { AlertTriangle, ArrowLeft, Check, Construction, LoaderCircle, X } from "lucide-react";
import { useCallback, useEffect, useEffectEvent, useLayoutEffect, useRef, useState } from "react";
import type { ReactNode } from "react";
import { Link, matchPath, Navigate, Route, Routes, useBlocker, useLocation, useNavigate } from "react-router-dom";
import { InvalidAdminSessionError, readAccessToken, signOut, storeAccessToken, verifyAdminSession } from "@/shared/auth";
import type { AdminSession } from "@/shared/auth";
import AdminLayout from "./AdminLayout";
import BranchDetailLayout from "@/features/branches/components/BranchDetailLayout";
import UnsavedSettingsDialog from "@/features/restaurant/components/UnsavedSettingsDialog";
import { pages } from "./navigation";
import { canAccessPage, homePathFor } from "./roleAccess";
import DashboardPage from "@/features/dashboard/DashboardPage";
import LoginPage from "@/features/auth/LoginPage";
import RegisterPage from "@/features/auth/RegisterPage";
import VerifyEmailPage from "@/features/auth/VerifyEmailPage";
import ForgotPasswordPage from "@/features/auth/ForgotPasswordPage";
import ChangePasswordPage from "@/features/auth/ChangePasswordPage";
import AdminDashboardPage from "@/features/admin/AdminDashboardPage";
import AdminRestaurantsPage from "@/features/admin/AdminRestaurantsPage";
import AdminUsersPage from "@/features/admin/AdminUsersPage";
import AdminPlansPage from "@/features/admin/AdminPlansPage";
import AdminTransactionsPage from "@/features/admin/AdminTransactionsPage";
import AdminBillingPage from "@/features/admin/AdminBillingPage";
import CreateRestaurantPage from "@/features/restaurant/CreateRestaurantPage";
import BranchManagementPage from "@/features/branches/BranchManagementPage";
import BranchMenuPage from "@/features/menu/BranchMenuPage";
import MenuManagementPage from "@/features/menu/MenuManagementPage";
import RestaurantImportPage from "@/features/seed/RestaurantImportPage";
import BranchRoomTablePage from "@/features/tables/BranchRoomTablePage";
import BranchStaffPage from "@/features/branch-staff/BranchStaffPage";
import BranchReportsPage from "@/features/analytics/BranchReportsPage";
import AnalyticsPage from "@/features/analytics/AnalyticsPage";
import BranchAnalyticsPage from "@/features/analytics/BranchAnalyticsPage";
import { chainAnalyticsPath } from "@/features/analytics/analytics";
import BranchActivityPage from "@/features/activity/BranchActivityPage";
import BranchSettingsPage from "@/features/branches/BranchSettingsPage";
import TableStatusDiagramPage from "@/features/tables/TableStatusDiagramPage";
import StaffOrdersPage from "@/features/orders/StaffOrdersPage";
import StaffCallAlerts from "@/features/notifications/StaffCallAlerts";
import { useNotifications } from "@/features/notifications/useNotifications";
import KitchenPage from "@/features/orders/KitchenPage";
import InventoryPage from "@/features/inventory/InventoryPage";
import OrderHistoryPage from "@/features/orders/OrderHistoryPage";
import PaymentsPage from "@/features/payments/PaymentsPage.js";
import OwnerSubscriptionPage from "@/features/restaurant/OwnerSubscriptionPage";
import { tablesDiagramPath } from "@/features/tables/tableStatus";
import {
  branchDetailPath, defaultBranchModule, managerBranchDetailRoute,
  matchBranchDetailPath, ownerBranchDetailRoute,
} from "@/features/branches/branchDetail";
import { validBranchId } from "@/features/tables/roomTable";
import { branchListPath } from "@/features/branches/branch";
import type { BranchRecovery } from "@/features/branches/components/BranchForm";
import RestaurantSettingsPage, { SettingsLoading } from "@/features/restaurant/RestaurantSettingsPage";
import { getOwnedRestaurant, RestaurantApiError, restaurantDashboard, restaurantErrorMessage } from "@/features/restaurant/restaurant";
import type { RestaurantProfile } from "@/features/restaurant/restaurant";
import { changedDraftFields } from "@/features/restaurant/restaurantForm";
import type { SettingsDraft } from "@/features/restaurant/restaurantForm";
import "../features/restaurant/restaurant.css";

function StatusPage({ title, message, dashboardPath = "/dashboard" }: {
  title: string; message: string; dashboardPath?: string;
}) {
  return (
    <section className="surface status-page">
      <span className="tile-icon"><Construction size={23} /></span>
      <h1>{title}</h1>
      <p>{message}</p>
      <Link className="button" to={dashboardPath}><ArrowLeft size={16} /> Về Dashboard</Link>
    </section>
  );
}

export default function App() {
  const [session, setSession] = useState<AdminSession>();
  const [restoringToken, setRestoringToken] = useState(readAccessToken);
  const [restoreError, setRestoreError] = useState("");
  const [restoreAttempt, setRestoreAttempt] = useState(0);
  const [restaurant, setRestaurant] = useState<RestaurantProfile | null>();
  const [lookup, setLookup] = useState<{ status: "loading" | "complete" | "error"; error?: string }>({ status: "loading" });
  const [notice, setNotice] = useState("");
  const [sessionExit, setSessionExit] = useState<"logout" | "expired">();
  const [confirmLogout, setConfirmLogout] = useState(false);
  const request = useRef<AbortController>(null);
  const previousVisit = useRef<{ token: string; settings: boolean }>(null);
  const recovery = useRef<{ ownerId: string; restaurantId: string; fields: Partial<SettingsDraft> }>(null);
  const branchRecovery = useRef<{ userId: string; restaurantId?: string; draft: BranchRecovery }>(null);
  const settingsDirty = useRef(false);
  const setSettingsDirty = useCallback((dirty: boolean) => { settingsDirty.current = dirty; }, []);
  const clearRecovery = useCallback(() => { recovery.current = null; }, []);
  const blocker = useBlocker(({ currentLocation, nextLocation }) => settingsDirty.current
    && (currentLocation.pathname !== nextLocation.pathname || currentLocation.search !== nextLocation.search));
  const navigate = useNavigate();
  const { pathname, state } = useLocation();
  const settingsRoute = matchPath("/:slug/dashboard/settings", pathname);
  const dashboardRoute = matchPath("/:slug/dashboard", pathname);
  const branchRoute = matchPath("/:slug/dashboard/branches", pathname);
  const tablesRoute = matchPath("/:slug/dashboard/tables", pathname);
  const analyticsRoute = matchPath("/:slug/dashboard/analytics", pathname);
  const branchDetailMatch = matchBranchDetailPath(pathname);
  const inSettings = Boolean(settingsRoute || matchPath("/settings", pathname));
  const onLoginPage = Boolean(matchPath("/login", pathname));
  const receivesNotifs = !!session && ["OWNER", "MANAGER", "STAFF"].includes(session.profile.role);
  const notifications = useNotifications(receivesNotifs ? session.accessToken : undefined);
  const token = session?.profile.role === "OWNER" ? session.accessToken : undefined;
  const dashboardPath = restaurant ? restaurantDashboard(restaurant.slug) : "/dashboard";
  const from = typeof state?.from === "string" ? state.from : "";
  const fromBranchDetail = matchBranchDetailPath(from);
  const canReturn = ["/create-restaurant", "/settings", "/branches", "/dashboard/tables", "/rooms-tables", "/analytics", "/reports", "/menu"].includes(from)
    || Boolean(matchPath("/:slug/dashboard", from) || matchPath("/:slug/dashboard/settings", from)
      || matchPath("/:slug/dashboard/branches", from) || matchPath("/:slug/dashboard/tables", from)
      || matchPath("/:slug/dashboard/analytics", from) || fromBranchDetail);
  const canReturnAsManager = ["/branches", "/dashboard/tables", "/rooms-tables"].includes(from)
    || fromBranchDetail?.scope === "manager";
  const canReturnAsStaff = ["/dashboard/tables", "/rooms-tables"].includes(from);
  const isAdmin = session?.profile.role === "ADMIN";
  const homePath = isAdmin ? "/admin/dashboard" : "/dashboard";

  useEffect(() => {
    if (!restoringToken) return;
    const controller = new AbortController();
    setRestoreError("");
    void verifyAdminSession(restoringToken, controller.signal).then((verified) => {
      if (controller.signal.aborted) return;
      setSession(verified);
      setRestoringToken(undefined);
    }).catch((error: unknown) => {
      if (controller.signal.aborted) return;
      if (error instanceof InvalidAdminSessionError) {
        storeAccessToken();
        setSessionExit("expired");
        setRestoringToken(undefined);
      } else {
        setRestoreError("Không thể xác minh phiên đăng nhập. Vui lòng thử lại.");
      }
    });
    return () => controller.abort();
  }, [restoringToken, restoreAttempt]);

  useEffect(() => {
    if (!notice) return;
    const timeout = window.setTimeout(() => setNotice(""), 4500);
    return () => window.clearTimeout(timeout);
  }, [notice]);

  useLayoutEffect(() => () => {
    request.current?.abort();
    request.current = null;
    previousVisit.current = null;
  }, [token]);

  const checkOwnedOnVisit = useEffectEvent(() => { if (token) void loadOwned(token); });
  useLayoutEffect(() => {
    if (!token || onLoginPage) return;
    if (previousVisit.current?.token !== token || (inSettings && !previousVisit.current.settings)) {
      checkOwnedOnVisit();
    }
    previousVisit.current = { token, settings: inSettings };
  }, [token, inSettings, onLoginPage]);

  function clearSession() {
    allowLeavingSettings();
    storeAccessToken();
    request.current?.abort();
    request.current = null;
    setSession(undefined);
    setRestaurant(undefined);
    setLookup({ status: "loading" });
    setNotice("");
  }

  function expired() {
    clearSession();
    setSessionExit("expired");
  }

  async function loadOwned(accessToken: string) {
    if (request.current) return;
    const controller = new AbortController();
    request.current = controller;
    setLookup({ status: "loading" });
    try {
      const profile = await getOwnedRestaurant(accessToken, controller.signal);
      if (controller.signal.aborted) return;
      setRestaurant(profile);
      setLookup({ status: "complete" });
    } catch (failure) {
      if (controller.signal.aborted) return;
      if (failure instanceof RestaurantApiError && failure.status === 401) expired();
      else setLookup({ status: "error", error: restaurantErrorMessage(failure) });
    } finally {
      if (request.current === controller) request.current = null;
    }
  }

  function login(next: AdminSession) {
    if (recovery.current?.ownerId !== next.profile.id || next.profile.role !== "OWNER") clearRecovery();
    if (branchRecovery.current?.userId !== next.profile.id) branchRecovery.current = null;
    storeAccessToken(next.accessToken);
    setSessionExit(undefined);
    setSession(next);
  }

  function loginRoute() {
    if (!session) return <LoginPage onLogin={login}
      message={sessionExit === "expired" ? "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại." : undefined} />;
    const returnToPage = from === "/change-password"
      || (["/payments", "/payment-settings", "/subscriptions"].includes(from) && canAccessPage(from, session.profile.role))
      || (isAdmin ? from.startsWith("/admin/")
      : token ? canReturn
      : session.profile.role === "MANAGER" ? canReturnAsManager
      : session.profile.role === "STAFF" && canReturnAsStaff);
    return <Navigate to={returnToPage ? from : homePath} replace />;
  }

  function allowLeavingSettings() {
    setSettingsDirty(false);
    setConfirmLogout(false);
    if (blocker.state === "blocked") blocker.reset();
  }

  function logout() {
    if (!session) return;
    clearRecovery();
    branchRecovery.current = null;
    void signOut(session.accessToken).catch(() => {
      // Server thu hoi token (WF1); loi mang thi van dang xuat o may nay.
    });
    clearSession();
    setSessionExit("logout");
  }

  function acceptProfile(profile: RestaurantProfile) {
    setRestaurant(profile);
    setLookup({ status: "complete" });
  }

  function afterCreate(profile: RestaurantProfile, created: boolean) {
    acceptProfile(profile);
    if (created) setNotice("Đã tạo nhà hàng.");
    navigate(restaurantDashboard(profile.slug), { replace: true });
  }

  const toLogin = <Navigate to="/login" replace state={{ from: pathname }} />;
  const forbidden = <StatusPage title="Không có quyền truy cập"
    message="Chỉ chủ nhà hàng mới có quyền quản lý hồ sơ." dashboardPath={dashboardPath} />;
  const notFound = <StatusPage title="Không tìm thấy trang"
    message="Đường dẫn này không có trong trang quản trị." dashboardPath={dashboardPath} />;
  const dashboard = (
    <DashboardPage
      name={session?.profile.name}
      token={token}
      restaurant={restaurant ?? undefined}
      dashboardPath={dashboardPath}
      onExpired={expired}
    />
  );
  const retry = () => { if (token) void loadOwned(token); };
  const ownerStatus = (
    <section className="surface status-page">
      {lookup.error ? <><p role="alert">{lookup.error}</p>
        <button className="button" type="button" onClick={retry}>Thử lại</button></>
        : <p role="status"><LoaderCircle className="restaurant-spin" size={17} /> Đang kiểm tra nhà hàng...</p>}
    </section>
  );

  /** WF1 - Trang chi danh cho ADMIN (quan tri he thong). */
  function adminOnly(render: (accessToken: string) => ReactNode) {
    if (!session) return toLogin;
    if (!isAdmin) return <StatusPage title="Không có quyền truy cập"
      message="Chỉ quản trị viên hệ thống mới vào được trang này." dashboardPath={dashboardPath} />;
    return render(session.accessToken);
  }

  function changePassword() {
    if (!session) return toLogin;
    return <ChangePasswordPage token={session.accessToken} onExpired={expired}
      onTokenChanged={(accessToken) => {
        storeAccessToken(accessToken);
        setSession({ ...session, accessToken });
      }} />;
  }

  /** Trang cong khai (dang ky, xac thuc email, quen mat khau): da dang nhap thi ve trang chu. */
  const publicOnly = (page: ReactNode) => (session ? <Navigate to={homePath} replace /> : page);

  // WF1 - Nhac chu nha hang khi nha hang bi khoa hoac goi het han / sap het han (7 ngay).
  const planBanner = (() => {
    if (!token || !restaurant) return null;
    if (restaurant.status === "inactive") return <p className="plan-notice danger" role="alert"><AlertTriangle size={17} />
      Nhà hàng đang bị khoá. Liên hệ quản trị viên DineAura để mở lại.</p>;
    if (!restaurant.subscriptionId && (session?.profile.role === "OWNER" || session?.profile.role === "MANAGER")) {
      return <p className="plan-notice danger" role="alert"><AlertTriangle size={17} />
        Nhà hàng chưa có gói dịch vụ. Hãy vào mục Gói dịch vụ để mua gói hoặc kích hoạt gói dùng thử trước khi sử dụng các chức năng quản lý.</p>;
    }
    if (!restaurant.subscriptionExpireTime) return null;
    const daysLeft = Math.ceil((Date.parse(restaurant.subscriptionExpireTime) - Date.now()) / 86_400_000);
    if (daysLeft <= 0) return <p className="plan-notice danger" role="alert"><AlertTriangle size={17} />
      Gói dịch vụ đã hết hạn: các chức năng quản lý bị tạm khoá. Liên hệ quản trị viên để gia hạn.</p>;
    if (daysLeft <= 7) return <p className="plan-notice" role="status"><AlertTriangle size={17} />
      Gói dịch vụ sẽ hết hạn sau {daysLeft} ngày. Liên hệ quản trị viên để gia hạn.</p>;
    return null;
  })();

  function ownerDashboard(scoped: boolean) {
    if (isAdmin && !scoped) return <Navigate to="/admin/dashboard" replace />;
    if (!token) {
      if (scoped) return session ? forbidden : toLogin;
      const home = homePathFor(session?.profile.role);
      return home === "/dashboard" ? dashboard : <Navigate to={home} replace />;
    }
    if (restaurant === undefined) return ownerStatus;
    if (!restaurant) return <Navigate to="/create-restaurant" replace />;
    if (!scoped) return <Navigate to={dashboardPath} replace />;
    return dashboardRoute?.params.slug === restaurant.slug ? dashboard : notFound;
  }

  function ownerMenu() {
    if (!token) return session ? forbidden : toLogin;
    if (lookup.status !== "complete") return ownerStatus;
    if (!restaurant) return <Navigate to="/create-restaurant" replace />;
    return (
      <MenuManagementPage
        key={restaurant.id}
        token={token}
        restaurantName={restaurant.name}
        onExpired={expired}
        onNotice={setNotice}
      />
    );
  }

  function ownerSeedImport() {
    if (!token) return session ? forbidden : toLogin;
    if (lookup.status !== "complete") return ownerStatus;
    if (!restaurant) return <Navigate to="/create-restaurant" replace />;
    return (
      <RestaurantImportPage
        key={restaurant.id}
        token={token}
        restaurant={restaurant}
        dashboardPath={dashboardPath}
        onExpired={expired}
        onNotice={setNotice}
      />
    );
  }

  function settings() {
    if (!token || !session) return session ? forbidden : toLogin;
    if (lookup.status !== "complete") return <SettingsLoading error={lookup.error} onRetry={retry} />;
    if (!restaurant) return <Navigate to="/create-restaurant" replace />;
    if (!settingsRoute) return <Navigate to={`${dashboardPath}/settings`} replace />;
    if (settingsRoute.params.slug !== restaurant.slug) return notFound;
    const ownerId = session.profile.id;
    const restoredDraft = recovery.current?.ownerId === ownerId && recovery.current.restaurantId === restaurant.id
      ? recovery.current.fields : undefined;
    return <RestaurantSettingsPage key={restaurant.id} profile={restaurant} token={token}
      restoredDraft={restoredDraft} onDraftReady={clearRecovery} onDirtyChange={setSettingsDirty}
      onExpired={(draft, saved) => {
        recovery.current = { ownerId, restaurantId: restaurant.id, fields: changedDraftFields(saved, draft) };
        expired();
      }}
      onSaved={(profile) => {
        allowLeavingSettings();
        acceptProfile(profile);
        setNotice("Đã lưu cài đặt nhà hàng.");
        if (profile.slug !== restaurant.slug) navigate(`${restaurantDashboard(profile.slug)}/settings`, { replace: true });
      }} />;
  }

  function onboarding() {
    if (!token) return session ? <Navigate to="/dashboard" replace /> : toLogin;
    if (restaurant) return <Navigate to={dashboardPath} replace />;
    if (lookup.status !== "complete") return <main className="login-page">{ownerStatus}</main>;
    return <CreateRestaurantPage token={token} onExpired={expired}
      onCreated={(profile) => afterCreate(profile, true)} onExisting={(profile) => afterCreate(profile, false)} />;
  }

  function branches() {
    if (!session) return toLogin;
    const owner = session.profile.role === "OWNER";
    if (!owner && session.profile.role !== "MANAGER") return <StatusPage title="Không có quyền truy cập"
      message="Tài khoản này không có quyền quản lý chi nhánh." dashboardPath={dashboardPath} />;
    if (owner && lookup.status !== "complete") return ownerStatus;
    if (owner && !restaurant) return <Navigate to="/create-restaurant" replace />;
    if (owner && !branchRoute) return <Navigate to={`${dashboardPath}/branches`} replace />;
    if (branchRoute && (!owner || branchRoute.params.slug !== restaurant?.slug)) return notFound;
    const profile = owner ? restaurant ?? undefined : undefined;
    const userId = session.profile.id;
    const restored = branchRecovery.current?.userId === userId
      && branchRecovery.current.restaurantId === profile?.id
      && !branchRecovery.current.draft.id
      ? branchRecovery.current.draft : undefined;
    return <BranchManagementPage key={`${userId}/${profile?.id ?? ""}`} token={session.accessToken}
      profile={profile} dashboardPath={dashboardPath} recovery={restored}
      onRecoveryReady={() => { branchRecovery.current = null; }}
      onExpired={(draft) => {
        branchRecovery.current = draft ? { userId, restaurantId: profile?.id, draft } : null;
        expired();
      }} onNotice={setNotice} />;
  }

  function branchDetail(scoped: boolean) {
    if (!session) return toLogin;
    const owner = session.profile.role === "OWNER";
    if (!owner && session.profile.role !== "MANAGER") return <StatusPage title="Không có quyền truy cập"
      message="Tài khoản này không có quyền quản lý chi nhánh." dashboardPath={dashboardPath} />;
    if (owner && lookup.status !== "complete") return ownerStatus;
    if (owner && !restaurant) return <Navigate to="/create-restaurant" replace />;
    if (!branchDetailMatch) return notFound;
    if (scoped && (!owner || branchDetailMatch.slug !== restaurant?.slug)) return notFound;
    if (!scoped && owner) {
      return <Navigate to={branchDetailPath(dashboardPath, branchDetailMatch.branchId, branchDetailMatch.module)} replace />;
    }
    const branchId = branchDetailMatch.branchId;
    if (!validBranchId(branchId)) {
      return <StatusPage title="Mã chi nhánh không hợp lệ"
        message="Hãy chọn chi nhánh từ danh sách quản lý." dashboardPath={dashboardPath} />;
    }
    const normalizedBranchId = branchId.toLowerCase();
    const profile = owner ? restaurant ?? undefined : undefined;
    const userId = session.profile.id;
    const restored = branchRecovery.current?.userId === userId
      && branchRecovery.current.restaurantId === profile?.id
      && branchRecovery.current.draft.id === normalizedBranchId
      ? branchRecovery.current.draft : undefined;
    return (
      <BranchDetailLayout
        key={`${userId}/${normalizedBranchId}`}
        branchId={normalizedBranchId}
        token={session.accessToken}
        role={session.profile.role}
        currentUserId={userId}
        userRestaurantId={session.profile.restaurantId ?? undefined}
        restaurant={profile}
        dashboardPath={dashboardPath}
        branchesPath={branchListPath(dashboardPath)}
        recovery={restored}
        onRecoveryReady={() => { branchRecovery.current = null; }}
        onExpired={(draft) => {
          branchRecovery.current = draft ? { userId, restaurantId: profile?.id, draft } : null;
          expired();
        }}
        onNotice={setNotice}
      />
    );
  }

  // WF4: man don hang / bep. Backend van kiem tra role va chi nhanh o moi API.
  function orderPage(Page: typeof StaffOrdersPage, path: string) {
    if (!session) return toLogin;
    if (!canAccessPage(path, session.profile.role)) return <StatusPage title="Không có quyền truy cập"
      dashboardPath={dashboardPath} message="Vai trò của tài khoản này không được dùng tính năng này." />;
    return <Page key={session.profile.id} session={session} />;
  }

  function subscriptions() {
    if (!session) return toLogin;
    if (!canAccessPage("/subscriptions", session.profile.role)) return forbidden;
    if (lookup.status !== "complete") return ownerStatus;
    if (!restaurant) return <StatusPage title="Gói dịch vụ" dashboardPath={dashboardPath}
      message="Hãy hoàn tất hồ sơ nhà hàng để xem gói dịch vụ." />;
    return <OwnerSubscriptionPage key={restaurant.id} profile={restaurant}
      token={session.accessToken} onActivated={setRestaurant} />;
  }

  function tableStatusDiagram(scoped: boolean) {
    if (!session) return toLogin;
    const role = session.profile.role;
    const owner = role === "OWNER";
    if (!canAccessPage("/dashboard/tables", role)) {
      return <StatusPage title="Không có quyền truy cập"
        message="Tài khoản này không có quyền theo dõi sơ đồ trạng thái bàn." dashboardPath={dashboardPath} />;
    }
    if (owner && lookup.status !== "complete") return ownerStatus;
    if (owner && !restaurant) return <Navigate to="/create-restaurant" replace />;
    if (owner && !scoped) return <Navigate to={tablesDiagramPath(dashboardPath)} replace />;
    if (scoped && (!owner || tablesRoute?.params.slug !== restaurant?.slug)) return notFound;
    return (
      <TableStatusDiagramPage
        key={`${session.profile.id}/${restaurant?.id ?? ""}`}
        token={session.accessToken}
        profile={session.profile}
        restaurant={owner ? restaurant ?? undefined : undefined}
        dashboardPath={dashboardPath}
        onExpired={expired}
        onNotice={setNotice}
      />
    );
  }

  function chainAnalytics(scoped: boolean) {
    if (!session) return toLogin;
    if (!token) {
      return <StatusPage title="Không có quyền truy cập"
        message="Chỉ chủ nhà hàng mới có quyền xem báo cáo toàn chuỗi." dashboardPath={dashboardPath} />;
    }
    if (lookup.status !== "complete") return ownerStatus;
    if (!restaurant) return <Navigate to="/create-restaurant" replace />;
    if (!scoped) return <Navigate to={chainAnalyticsPath(dashboardPath)} replace />;
    if (analyticsRoute?.params.slug !== restaurant.slug) return notFound;
    return (
      <AnalyticsPage
        key={`${session.profile.id}/${restaurant.id}`}
        token={token}
        profile={session.profile}
        restaurant={restaurant}
        onExpired={expired}
        onNotice={setNotice}
      />
    );
  }

  const branchDetailChildRoutes = (
    <>
      <Route index element={<Navigate to={defaultBranchModule} replace />} />
      <Route path="menu" element={<BranchMenuPage />} />
      <Route path="rooms-tables" element={<BranchRoomTablePage />} />
      <Route path="staff" element={<BranchStaffPage />} />
      <Route path="analytics" element={<BranchAnalyticsPage />} />
      <Route path="reports" element={<BranchReportsPage />} />
      <Route path="activity" element={<BranchActivityPage />} />
      <Route path="settings" element={<BranchSettingsPage />} />
      <Route path="*" element={notFound} />
    </>
  );

  if (restoringToken) {
    return <main className="login-page"><section className="surface status-page">
      {restoreError ? <>
        <p role="alert">{restoreError}</p>
        <button type="button" className="button" onClick={() => setRestoreAttempt((attempt) => attempt + 1)}>Thử lại</button>
        <button type="button" className="button" onClick={() => {
          storeAccessToken();
          setRestoringToken(undefined);
          setSessionExit("expired");
        }}>Đăng nhập lại</button>
      </> : <p role="status"><LoaderCircle className="restaurant-spin" size={17} /> Đang xác minh phiên đăng nhập...</p>}
    </section></main>;
  }

  if (sessionExit && !onLoginPage) {
    return <Navigate to="/login" replace state={sessionExit === "expired" ? { from: pathname } : undefined} />;
  }

  return (
    <>
      <Routes>
        <Route path="/login" element={loginRoute()} />
        <Route path="/register" element={publicOnly(<RegisterPage />)} />
        <Route path="/verify-email" element={publicOnly(<VerifyEmailPage />)} />
        <Route path="/forgot-password" element={publicOnly(<ForgotPasswordPage />)} />
        <Route path="/create-restaurant" element={onboarding()} />
        <Route element={<AdminLayout profile={session?.profile} dashboardPath={isAdmin ? homePath : dashboardPath}
          banner={planBanner} notifications={notifications}
          onLogout={() => { if (settingsDirty.current) setConfirmLogout(true); else logout(); }} />}>
          <Route index element={<Navigate to={homePath} replace />} />
          <Route path="/admin" element={<Navigate to="/admin/dashboard" replace />} />
          <Route path="/admin/dashboard" element={adminOnly((t) => <AdminDashboardPage token={t} onExpired={expired} />)} />
          <Route path="/admin/restaurants" element={adminOnly((t) =>
            <AdminRestaurantsPage token={t} onExpired={expired} onNotice={setNotice} />)} />
          <Route path="/admin/users" element={adminOnly((t) =>
            <AdminUsersPage token={t} currentUserId={session!.profile.id} onExpired={expired} onNotice={setNotice} />)} />
          <Route path="/admin/transactions" element={adminOnly((t) =>
            <AdminTransactionsPage token={t} onExpired={expired} onNotice={setNotice} />)} />
          <Route path="/admin/billing" element={adminOnly((t) =>
            <AdminBillingPage token={t} onExpired={expired} onNotice={setNotice} />)} />
          <Route path="/admin/plans" element={adminOnly((t) => <AdminPlansPage token={t} onExpired={expired} onNotice={setNotice} />)} />
          <Route path="/change-password" element={changePassword()} />
          <Route path="/dashboard" element={ownerDashboard(false)} />
          <Route path="/:slug/dashboard" element={ownerDashboard(true)} />
          <Route path="/settings" element={settings()} />
          <Route path="/:slug/dashboard/settings" element={settings()} />
          <Route path="/branches" element={branches()} />
          <Route path="/:slug/dashboard/branches" element={branches()} />
          <Route path={ownerBranchDetailRoute} element={branchDetail(true)}>
            {branchDetailChildRoutes}
          </Route>
          <Route path={managerBranchDetailRoute} element={branchDetail(false)}>
            {branchDetailChildRoutes}
          </Route>
          <Route path="/dashboard/tables" element={tableStatusDiagram(false)} />
          <Route path="/:slug/dashboard/tables" element={tableStatusDiagram(true)} />
          <Route path="/analytics" element={chainAnalytics(false)} />
          <Route path="/reports" element={chainAnalytics(false)} />
          <Route path="/:slug/dashboard/analytics" element={chainAnalytics(true)} />
          <Route path="/orders" element={orderPage(StaffOrdersPage, "/orders")} />
          <Route path="/payments" element={session?.profile.role === "OWNER"
            ? <Navigate to="/payment-settings" replace /> : orderPage(PaymentsPage, "/payments")} />
          <Route path="/payment-settings" element={orderPage(PaymentsPage, "/payment-settings")} />
          <Route path="/subscriptions" element={subscriptions()} />
          <Route path="/kds" element={orderPage(KitchenPage, "/kds")} />
          <Route path="/inventory" element={orderPage(InventoryPage, "/inventory")} />
          <Route path="/order-history" element={orderPage(OrderHistoryPage, "/order-history")} />
          <Route path="/menu" element={ownerMenu()} />
          <Route path="/seed" element={ownerSeedImport()} />
          <Route path="/rooms-tables" element={<Navigate to={tablesDiagramPath(dashboardPath)} replace />} />
          <Route path="/dashboard/staff" element={<Navigate to={branchListPath(dashboardPath)} replace />} />
          <Route path="/dashboard/workers" element={<Navigate to={branchListPath(dashboardPath)} replace />} />
          {pages.filter(({ path }) => !["/dashboard", "/settings", "/branches", "/dashboard/tables", "/reports", "/change-password", "/orders", "/payments", "/payment-settings", "/subscriptions", "/kds", "/order-history", "/menu", "/inventory", "/seed"].includes(path)).map(({ path, label }) => (
            <Route key={path} path={path} element={session && !canAccessPage(path, session.profile.role)
              ? <StatusPage title="Không có quyền truy cập" dashboardPath={dashboardPath}
                message="Vai trò của tài khoản này không được dùng tính năng này." />
              : <StatusPage title={label} dashboardPath={dashboardPath} message="Tính năng này sẽ được triển khai ở các nhiệm vụ tiếp theo." />
            } />
          ))}
          <Route path="*" element={notFound} />
        </Route>
      </Routes>
      {(confirmLogout || blocker.state === "blocked") && <UnsavedSettingsDialog logout={confirmLogout}
        onStay={() => {
          setConfirmLogout(false);
          if (blocker.state === "blocked") blocker.reset();
        }}
        onLeave={() => {
          if (confirmLogout) logout();
          else if (blocker.state === "blocked") {
            setSettingsDirty(false);
            blocker.proceed();
          }
        }} />}
      {session?.profile.role === "STAFF" && <StaffCallAlerts notifications={notifications} />}
      {notice && <div className="restaurant-toast" role="status"><Check size={18} aria-hidden="true" /> {notice}
        <button type="button" aria-label="Đóng thông báo" onClick={() => setNotice("")}><X size={17} /></button>
      </div>}
    </>
  );
}
