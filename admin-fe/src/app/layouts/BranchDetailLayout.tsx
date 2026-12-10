import {
  ArrowLeft, ChartNoAxesCombined, ChevronRight, History, LayoutGrid, MapPin, Phone,
  Settings, UsersRound, UtensilsCrossed,
} from "lucide-react";
import { useCallback, useEffect, useEffectEvent, useMemo, useRef, useState } from "react";
import { Link, NavLink, Outlet, useLocation, useOutletContext } from "react-router-dom";
import type { AdminProfile } from "../../shared/api/auth";
import { BranchApiError, branchErrorMessage, branchService } from "../../features/branches/api/branch";
import type { Branch } from "../../features/branches/api/branch";
import {
  branchDetailModules, branchDetailPath, branchModuleLabel, matchBranchDetailPath,
} from "../routes/branchDetail";
import type { BranchModuleKey } from "../routes/branchDetail";
import type { BranchRecovery } from "../../features/branches/components/BranchForm";
import type { RestaurantProfile } from "../../features/restaurant/api/restaurant";
import "../../features/branches/branch.css";
import "./branchDetail.css";

const tabIcons: Record<BranchModuleKey, typeof LayoutGrid> = {
  menu: UtensilsCrossed,
  "rooms-tables": LayoutGrid,
  staff: UsersRound,
  reports: ChartNoAxesCombined,
  activity: History,
  settings: Settings,
};

export interface BranchDetailContextValue {
  branch: Branch;
  branchId: string;
  token: string;
  role: AdminProfile["role"];
  currentUserId?: string;
  userRestaurantId?: string;
  isOwner: boolean;
  restaurant?: RestaurantProfile;
  dashboardPath: string;
  branchesPath: string;
  settingsDraft?: BranchRecovery;
  setSettingsDraft: (draft?: BranchRecovery) => void;
  refreshBranch: () => void;
  updateBranchState: (next: Branch) => void;
  onExpired: (draft?: BranchRecovery) => void;
  onNotice: (message: string) => void;
}

export function useBranchDetail() {
  return useOutletContext<BranchDetailContextValue>();
}

interface Props {
  branchId: string;
  token: string;
  role: AdminProfile["role"];
  currentUserId?: string;
  userRestaurantId?: string;
  restaurant?: RestaurantProfile;
  dashboardPath: string;
  branchesPath: string;
  recovery?: BranchRecovery;
  onRecoveryReady: () => void;
  onExpired: (draft?: BranchRecovery) => void;
  onNotice: (message: string) => void;
}

export default function BranchDetailLayout({
  branchId, token, role, currentUserId, userRestaurantId, restaurant, dashboardPath, branchesPath,
  recovery, onRecoveryReady, onExpired, onNotice,
}: Props) {
  const isOwner = role === "OWNER";
  const { pathname } = useLocation();
  const [branch, setBranch] = useState<Branch>();
  const [loadError, setLoadError] = useState<{ status?: number; message: string }>();
  const [attempt, setAttempt] = useState(0);
  const [settingsDraft, setSettingsDraftState] = useState<BranchRecovery | undefined>(() =>
    recovery && recovery.id === branchId ? recovery : undefined);
  const liveDraft = useRef<BranchRecovery | undefined>(settingsDraft);
  const consumeRecovery = useEffectEvent(onRecoveryReady);
  const expire = useEffectEvent((draft?: BranchRecovery) => onExpired(draft ?? liveDraft.current));
  const activeMatch = matchBranchDetailPath(pathname);
  const activeModule = activeMatch?.module;

  const setSettingsDraft = useCallback((draft?: BranchRecovery) => {
    liveDraft.current = draft;
    setSettingsDraftState(draft);
  }, []);

  useEffect(() => {
    if (recovery && recovery.id === branchId) consumeRecovery();
  }, [branchId, recovery]);

  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    setLoadError(undefined);
    void branchService.detail(token, signal, branchId).then((result) => {
      if (signal.aborted) return;
      if (!result || result.id !== branchId || result.isDeleted === true
        || (isOwner && restaurant && result.restaurantId !== restaurant.id)) {
        throw new BranchApiError(404, "BRANCH_NOT_FOUND");
      }
      setBranch(result);
    }).catch((failure: unknown) => {
      if (signal.aborted) return;
      if (failure instanceof BranchApiError && failure.status === 401) {
        expire();
        return;
      }
      setBranch(undefined);
      setLoadError({
        status: failure instanceof BranchApiError ? failure.status : undefined,
        message: branchErrorMessage(failure),
      });
    });
    return () => controller.abort();
  }, [token, branchId, isOwner, restaurant, attempt]);

  useEffect(() => {
    if (!branch) return;
    document.title = `${branch.name} · ${branchModuleLabel(activeModule)} | DineAura`;
  }, [branch, activeModule]);

  const refreshBranch = useCallback(() => {
    setLoadError(undefined);
    setAttempt((value) => value + 1);
  }, []);

  const updateBranchState = useCallback((next: Branch) => {
    setBranch(next);
  }, []);

  const contextValue = useMemo<BranchDetailContextValue | undefined>(() => branch ? {
    branch,
    branchId: branch.id,
    token,
    role,
    currentUserId,
    userRestaurantId,
    isOwner,
    restaurant,
    dashboardPath,
    branchesPath,
    settingsDraft,
    setSettingsDraft,
    refreshBranch,
    updateBranchState,
    onExpired: expire,
    onNotice,
  } : undefined, [
    branch, token, role, currentUserId, userRestaurantId, isOwner, restaurant, dashboardPath, branchesPath,
    settingsDraft, setSettingsDraft, refreshBranch, updateBranchState, onNotice,
  ]);

  const breadcrumbLabel = branch?.name ?? (loadError?.status === 404 ? "Không tìm thấy chi nhánh" : "Chi tiết chi nhánh");

  return (
    <section className="branch-page branch-detail-page">
      <nav className="branch-breadcrumb bd-breadcrumb" aria-label="Đường dẫn">
        <Link to={dashboardPath}>Dashboard</Link>
        <ChevronRight size={14} aria-hidden="true" />
        <Link to={branchesPath}>Chi Nhánh</Link>
        <ChevronRight size={14} aria-hidden="true" />
        <span aria-current="page">{breadcrumbLabel}</span>
      </nav>

      <header className="bd-header">
        <Link className="button bd-back" to={branchesPath}>
          <ArrowLeft size={16} aria-hidden="true" /> Quay lại danh sách chi nhánh
        </Link>
        {branch && (
          <div className="bd-title-block">
            <div className="bd-title-row">
              <h1>{branch.name}</h1>
              <span className={`branch-badge ${branch.isActive === true ? "branch-active" : ""}`}>
                {branch.isActive === true ? "Hoạt động" : "Vô hiệu hóa"}
              </span>
            </div>
            {(branch.address || branch.phone) && (
              <div className="bd-meta">
                {branch.address && (
                  <span><MapPin size={15} aria-hidden="true" /> {branch.address}</span>
                )}
                {branch.phone && (
                  <span><Phone size={15} aria-hidden="true" /> {branch.phone}</span>
                )}
              </div>
            )}
          </div>
        )}
      </header>

      {loadError ? (
        <div className="surface branch-empty bd-error-card">
          {loadError.status === 404 && <h2>Không tìm thấy chi nhánh</h2>}
          {loadError.status === 403 && <h2>Không có quyền truy cập</h2>}
          <p role="alert">{loadError.message}</p>
          <div className="bd-error-actions">
            <Link className="button" to={branchesPath}>
              <ArrowLeft size={16} aria-hidden="true" /> Về danh sách chi nhánh
            </Link>
            <button type="button" className="button primary" onClick={refreshBranch}>
              Thử lại
            </button>
          </div>
        </div>
      ) : !branch || !contextValue ? (
        <div className="bd-loading" role="status" aria-label="Đang tải thông tin chi nhánh">
          <div className="surface branch-skeleton bd-skeleton-header" aria-hidden="true" />
          <div className="surface branch-skeleton bd-skeleton-body" aria-hidden="true" />
        </div>
      ) : (
        <>
          <nav className="bd-tabs" aria-label="Chức năng chi nhánh">
            {branchDetailModules.map(({ key, label }) => {
              const Icon = tabIcons[key];
              return (
                <NavLink
                  key={key}
                  to={branchDetailPath(dashboardPath, branch.id, key === "reports" ? "analytics" : key)}
                  end
                  className={({ isActive }) => `bd-tab${isActive || (key === "reports" && (activeModule === "reports" || activeModule === "analytics")) ? " bd-tab-active" : ""}`}
                >
                  <Icon size={16} aria-hidden="true" />
                  <span>{label}</span>
                </NavLink>
              );
            })}
          </nav>

          <div className="bd-content">
            <Outlet context={contextValue} />
          </div>
        </>
      )}
    </section>
  );
}
