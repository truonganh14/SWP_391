import { Plus, Users } from "lucide-react";
import { useCallback, useEffect, useEffectEvent, useRef, useState } from "react";
import type { AdminProfile } from "../../../shared/api/auth";
import type { Branch } from "../../branches/api/branch";
import {
  BranchStaffApiError,
  branchStaffErrorMessage,
  branchStaffService,
  canManageMember,
  canRemoveMemberAssignment,
  isBranchStaffNetworkError,
} from "../api/branchStaffService";
import type {
  BranchStaffMember,
  BranchStaffPageResult,
  BranchStaffStats,
  CreateBranchStaffPayload,
  OperationalRole,
  StaffAccountStatusFilter,
  StaffAssignmentFilter,
  StaffRoleFilter,
} from "../types";
import AddBranchUserDialog from "./AddBranchUserDialog";
import AssignBranchManagerDialog from "./AssignBranchManagerDialog";
import AssignBranchStaffDialog from "./AssignBranchStaffDialog";
import BranchKdsSection from "./BranchKdsSection";
import BranchManagerCard from "./BranchManagerCard";
import BranchStaffFilters from "./BranchStaffFilters";
import {
  ManagerCardSkeleton,
  StaffTableSkeleton,
} from "./BranchStaffSkeleton";
import BranchStaffTable from "./BranchStaffTable";
import BranchUserDetailSheet from "./BranchUserDetailSheet";
import EditBranchUserDialog from "./EditBranchUserDialog";
import type { EditBranchUserSubmission } from "./EditBranchUserDialog";
import LockBranchUserDialog from "./LockBranchUserDialog";
import RemoveAssignmentDialog from "./RemoveAssignmentDialog";
import TablePagination from "./TablePagination";
import "../branchStaff.css";

interface Props {
  branch: Branch;
  token: string;
  role: AdminProfile["role"];
  isOwner: boolean;
  currentUserId?: string;
  onExpired: () => void;
  onNotice: (message: string) => void;
}

const dateFormatter = new Intl.DateTimeFormat("vi-VN", {
  day: "2-digit",
  month: "2-digit",
  year: "numeric",
  timeZone: "Asia/Ho_Chi_Minh",
});

const dateTimeFormatter = new Intl.DateTimeFormat("vi-VN", {
  dateStyle: "medium",
  timeStyle: "short",
  timeZone: "Asia/Ho_Chi_Minh",
});

function formatDate(iso: string | null): string {
  if (!iso) return "—";
  const parsed = new Date(iso);
  return Number.isFinite(parsed.getTime()) ? dateFormatter.format(parsed) : "—";
}

function formatDateTime(iso: string | null): string {
  if (!iso) return "—";
  const parsed = new Date(iso);
  return Number.isFinite(parsed.getTime()) ? dateTimeFormatter.format(parsed) : "—";
}

type ModalState =
  | { kind: "create"; role: OperationalRole }
  | { kind: "assignManager"; mode: "assign" | "change"; currentManager?: BranchStaffMember }
  | { kind: "assignExisting"; role: "STAFF" | "KDS" }
  | { kind: "edit"; member: BranchStaffMember }
  | { kind: "lock"; member: BranchStaffMember }
  | { kind: "remove"; member: BranchStaffMember };

export default function BranchStaffPageClient({
  branch,
  token,
  role,
  isOwner,
  currentUserId,
  onExpired,
  onNotice,
}: Props) {
  const [reloadTick, setReloadTick] = useState(0);
  const [kdsReloadTick, setKdsReloadTick] = useState(0);

  // Statistics + Managers (independent of table search/page)
  const [stats, setStats] = useState<BranchStaffStats>();
  const [statsError, setStatsError] = useState("");
  const [removedManagers, setRemovedManagers] = useState<BranchStaffMember[]>([]);

  // Shared Search & Filters
  const [searchInput, setSearchInput] = useState("");
  const [debouncedSearch, setDebouncedSearch] = useState("");
  const [roleFilter, setRoleFilter] = useState<StaffRoleFilter>("ALL");
  const [statusFilter, setStatusFilter] = useState<StaffAccountStatusFilter>("ALL");
  const [assignmentFilter, setAssignmentFilter] = useState<StaffAssignmentFilter>("ACTIVE");

  // Staff Table State
  const [staffPage, setStaffPage] = useState(1);
  const [staffLimit, setStaffLimit] = useState(10);
  const [staffResult, setStaffResult] = useState<BranchStaffPageResult>();
  const [staffLoading, setStaffLoading] = useState(true);
  const [staffError, setStaffError] = useState("");

  // KDS Grid State
  const [kdsPage, setKdsPage] = useState(1);
  const [kdsLimit, setKdsLimit] = useState(10);
  const [kdsResult, setKdsResult] = useState<BranchStaffPageResult>();
  const [kdsLoading, setKdsLoading] = useState(true);
  const [kdsError, setKdsError] = useState("");
  const [kdsIsNetworkError, setKdsIsNetworkError] = useState(false);

  // Detail Sheet & Modals
  const [detailMember, setDetailMember] = useState<BranchStaffMember>();
  const [detailActionError, setDetailActionError] = useState("");
  const [modal, setModal] = useState<ModalState>();
  const [modalBusy, setModalBusy] = useState(false);
  const [modalError, setModalError] = useState<unknown>();
  const [busyUserId, setBusyUserId] = useState<string>();

  const mutationRef = useRef<AbortController>(null);
  const activeSummary = useRef<Promise<BranchStaffPageResult>>(null);
  const expire = useEffectEvent(() => onExpired());

  const showStaffSection = roleFilter === "ALL" || roleFilter === "STAFF";
  const showKdsSection = roleFilter === "ALL" || roleFilter === "KDS";
  const canCreateOperational = canManageMember(role, "STAFF");
  // Role filter only toggles section visibility; "no match" messaging depends on search/status only.
  const hasSearchOrStatusFilter = Boolean(debouncedSearch || statusFilter !== "ALL");

  // Reset pagination & branch-scoped data when branch changes (prevents cross-branch leakage)
  useEffect(() => {
    setStats(undefined);
    setStatsError("");
    setRemovedManagers([]);
    setStaffResult(undefined);
    setStaffError("");
    setKdsResult(undefined);
    setKdsError("");
    setKdsIsNetworkError(false);
    setStaffPage(1);
    setKdsPage(1);
    setDetailMember(undefined);
    setDetailActionError("");
    setModal(undefined);
    setModalError(undefined);
  }, [branch.id]);

  // Debounce search by 300ms and reset pagination
  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedSearch((prev) => {
        const next = searchInput.trim();
        if (prev !== next) {
          setStaffPage(1);
          setKdsPage(1);
        }
        return next;
      });
    }, 300);
    return () => window.clearTimeout(timer);
  }, [searchInput]);

  useEffect(() => () => mutationRef.current?.abort(), []);

  // Load Stats & Managers
  useEffect(() => {
    const controller = new AbortController();
    setStatsError("");
    const { firstPage, stats: pendingStats } = branchStaffService.loadBranchStats(token, controller.signal, branch.id);
    activeSummary.current = firstPage;
    const clearSummary = () => {
      if (activeSummary.current === firstPage) activeSummary.current = null;
    };
    void firstPage.then(clearSummary, clearSummary);
    void pendingStats
      .then((result) => {
        if (controller.signal.aborted) return;
        setStats(result);
      })
      .catch((failure: unknown) => {
        if (controller.signal.aborted) return;
        if (failure instanceof BranchStaffApiError && failure.status === 401) {
          expire();
          return;
        }
        setStatsError(branchStaffErrorMessage(failure));
      });
    return () => {
      clearSummary();
      controller.abort();
    };
  }, [token, branch.id, reloadTick]);

  // Load Removed Managers when viewing REMOVED assignments
  useEffect(() => {
    if (assignmentFilter !== "REMOVED") {
      setRemovedManagers([]);
      return;
    }
    const controller = new AbortController();
    void branchStaffService
      .listStaff(token, controller.signal, branch.id, {
        role: "MANAGER",
        accountStatus: statusFilter === "ALL" ? undefined : statusFilter,
        assignmentStatus: "REMOVED",
        search: debouncedSearch || undefined,
        page: 1,
        limit: 50,
      })
      .then((result) => {
        if (controller.signal.aborted) return;
        setRemovedManagers(result.items);
      })
      .catch((failure: unknown) => {
        if (controller.signal.aborted) return;
        if (failure instanceof BranchStaffApiError && failure.status === 401) {
          expire();
        }
      });
    return () => controller.abort();
  }, [token, branch.id, assignmentFilter, statusFilter, debouncedSearch, reloadTick]);

  // Load Staff List
  useEffect(() => {
    if (!showStaffSection) {
      setStaffLoading(false);
      return;
    }
    const controller = new AbortController();
    setStaffLoading(true);
    setStaffError("");
    void branchStaffService
      .listStaff(token, controller.signal, branch.id, {
        role: "STAFF",
        accountStatus: statusFilter === "ALL" ? undefined : statusFilter,
        assignmentStatus: assignmentFilter,
        search: debouncedSearch || undefined,
        page: staffPage,
        limit: staffLimit,
      }, activeSummary.current ?? undefined)
      .then((result) => {
        if (controller.signal.aborted) return;
        if (staffPage > 1 && result.items.length === 0 && result.pagination.total > 0) {
          setStaffPage(Math.max(1, result.pagination.totalPages));
          return;
        }
        setStaffResult(result);
        setStaffLoading(false);
      })
      .catch((failure: unknown) => {
        if (controller.signal.aborted) return;
        if (failure instanceof BranchStaffApiError && failure.status === 401) {
          expire();
          return;
        }
        setStaffError(branchStaffErrorMessage(failure));
        setStaffLoading(false);
      });
    return () => controller.abort();
  }, [
    token,
    branch.id,
    showStaffSection,
    statusFilter,
    assignmentFilter,
    debouncedSearch,
    staffPage,
    staffLimit,
    reloadTick,
  ]);

  // Load KDS List
  useEffect(() => {
    if (!showKdsSection) {
      setKdsLoading(false);
      return;
    }
    const controller = new AbortController();
    setKdsLoading(true);
    setKdsError("");
    setKdsIsNetworkError(false);
    void branchStaffService
      .listStaff(token, controller.signal, branch.id, {
        role: "KDS",
        accountStatus: statusFilter === "ALL" ? undefined : statusFilter,
        assignmentStatus: assignmentFilter,
        search: debouncedSearch || undefined,
        page: kdsPage,
        limit: kdsLimit,
      }, activeSummary.current ?? undefined)
      .then((result) => {
        if (controller.signal.aborted) return;
        if (kdsPage > 1 && result.items.length === 0 && result.pagination.total > 0) {
          setKdsPage(Math.max(1, result.pagination.totalPages));
          return;
        }
        setKdsResult(result);
        setKdsError("");
        setKdsIsNetworkError(false);
        setKdsLoading(false);
      })
      .catch((failure: unknown) => {
        if (controller.signal.aborted) return;
        if (failure instanceof BranchStaffApiError && failure.status === 401) {
          expire();
          return;
        }
        // Keep previously loaded KDS cards on network failures; never replace with a fake empty list.
        setKdsIsNetworkError(isBranchStaffNetworkError(failure));
        setKdsError(branchStaffErrorMessage(failure));
        setKdsLoading(false);
      });
    return () => controller.abort();
  }, [
    token,
    branch.id,
    showKdsSection,
    statusFilter,
    assignmentFilter,
    debouncedSearch,
    kdsPage,
    kdsLimit,
    reloadTick,
    kdsReloadTick,
  ]);

  const refreshAll = useCallback(() => {
    setReloadTick((prev) => prev + 1);
  }, []);

  const retryKds = useCallback(() => {
    setKdsReloadTick((prev) => prev + 1);
  }, []);

  function openDetail(member: BranchStaffMember) {
    setDetailActionError("");
    setDetailMember(member);
  }

  function handleRoleFilterChange(next: StaffRoleFilter) {
    setRoleFilter(next);
    setStaffPage(1);
    setKdsPage(1);
  }

  function handleStatusFilterChange(next: StaffAccountStatusFilter) {
    setStatusFilter(next);
    setStaffPage(1);
    setKdsPage(1);
  }

  function handleAssignmentFilterChange(next: StaffAssignmentFilter) {
    setAssignmentFilter(next);
    setStaffPage(1);
    setKdsPage(1);
  }

  function closeModal() {
    if (modalBusy) return;
    setModal(undefined);
    setModalError(undefined);
  }

  function openModal(next: ModalState) {
    if (modalBusy || mutationRef.current) return;
    setModalError(undefined);
    setModal(next);
  }

  async function handleCreateSubmit(payload: CreateBranchStaffPayload) {
    if (mutationRef.current) return;
    const controller = new AbortController();
    mutationRef.current = controller;
    setModalBusy(true);
    setModalError(undefined);
    try {
      const created = await branchStaffService.createStaff(token, controller.signal, branch.id, payload);
      if (controller.signal.aborted) return;
      setModal(undefined);
      refreshAll();
      onNotice(
        payload.role === "KDS"
          ? "Đã thêm màn hình KDS."
          : `Đã tạo tài khoản ${created.fullName} thành công.`,
      );
    } catch (failure) {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchStaffApiError && failure.status === 401) expire();
      else setModalError(failure);
    } finally {
      mutationRef.current = null;
      if (!controller.signal.aborted) setModalBusy(false);
    }
  }

  async function handleAssignManagerConfirm(managerId: string, replaceOldManagerId?: string) {
    if (mutationRef.current) return;
    const controller = new AbortController();
    mutationRef.current = controller;
    setModalBusy(true);
    setModalError(undefined);
    try {
      const assigned = await branchStaffService.assignManager(token, controller.signal, branch.id, managerId);
      if (controller.signal.aborted) return;
      if (replaceOldManagerId && replaceOldManagerId !== managerId) {
        try {
          await branchStaffService.removeAssignment(token, controller.signal, branch.id, replaceOldManagerId);
        } catch (removeFailure) {
          if (controller.signal.aborted) return;
          refreshAll();
          setModal(undefined);
          onNotice(
            `Đã gán quản lý ${assigned.fullName}, nhưng chưa thể gỡ quản lý cũ: ${branchStaffErrorMessage(removeFailure)}`,
          );
          return;
        }
      }
      setModal(undefined);
      refreshAll();
      onNotice(
        replaceOldManagerId
          ? `Đã đổi quản lý chi nhánh sang ${assigned.fullName}.`
          : `Đã gán quản lý ${assigned.fullName} vào chi nhánh.`,
      );
    } catch (failure) {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchStaffApiError && failure.status === 401) expire();
      else setModalError(failure);
    } finally {
      mutationRef.current = null;
      if (!controller.signal.aborted) setModalBusy(false);
    }
  }

  async function handleAssignExistingStaffConfirm(
    userId: string,
    targetRole: "STAFF" | "KDS",
    transfer: boolean,
  ) {
    if (mutationRef.current) return;
    const controller = new AbortController();
    mutationRef.current = controller;
    setModalBusy(true);
    setModalError(undefined);
    try {
      const assigned = await branchStaffService.assignStaff(token, controller.signal, branch.id, userId, {
        role: targetRole,
        transfer,
      });
      if (controller.signal.aborted) return;
      setModal(undefined);
      refreshAll();
      onNotice(`Đã phân công ${assigned.fullName} vào chi nhánh.`);
    } catch (failure) {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchStaffApiError && failure.status === 401) expire();
      else setModalError(failure);
    } finally {
      mutationRef.current = null;
      if (!controller.signal.aborted) setModalBusy(false);
    }
  }

  async function handleEditSubmit(member: BranchStaffMember, submission: EditBranchUserSubmission) {
    if (mutationRef.current) return;
    if (!submission.profilePayload && !submission.targetAccountStatus) return;
    const controller = new AbortController();
    mutationRef.current = controller;
    setModalBusy(true);
    setBusyUserId(member.userId);
    setModalError(undefined);
    let latest: BranchStaffMember | undefined;
    try {
      // PUT /api/branches/{branchId}/staff/{userId} (BranchStaffRequest.Update) — only changed fields
      if (submission.profilePayload) {
        latest = await branchStaffService.updateStaff(
          token,
          controller.signal,
          branch.id,
          member.userId,
          submission.profilePayload,
        );
      }
      if (controller.signal.aborted) return;
      // PATCH /api/branches/{branchId}/staff/{userId}/status (BranchStaffRequest.StatusUpdate)
      if (submission.targetAccountStatus) {
        latest = await branchStaffService.updateAccountStatus(
          token,
          controller.signal,
          branch.id,
          member.userId,
          { accountStatus: submission.targetAccountStatus },
        );
      }
      if (controller.signal.aborted) return;
      const updated = latest ?? member;
      setModal(undefined);
      setDetailActionError("");
      setDetailMember((prev) => (prev?.userId === updated.userId ? updated : prev));
      refreshAll();
      if (!submission.profilePayload && submission.targetAccountStatus) {
        onNotice(
          submission.targetAccountStatus === "ACTIVE"
            ? "Đã kích hoạt tài khoản."
            : `Đã tạm khóa tài khoản ${updated.fullName}.`,
        );
      } else {
        onNotice(`Đã cập nhật thông tin ${updated.fullName}.`);
      }
    } catch (failure) {
      if (controller.signal.aborted) return;
      if (latest) {
        const partial = latest;
        setDetailMember((prev) => (prev?.userId === partial.userId ? partial : prev));
        setModal((prev) => (prev?.kind === "edit" && prev.member.userId === partial.userId ? { ...prev, member: partial } : prev));
        refreshAll();
      }
      if (failure instanceof BranchStaffApiError && failure.status === 401) {
        expire();
      } else if (
        failure instanceof BranchStaffApiError
        && failure.code === "MULTI_BRANCH_MANAGER_LOCK_REQUIRES_CONFIRMATION"
      ) {
        setModal({ kind: "lock", member: latest ?? member });
        setModalError(failure);
      } else {
        setModalError(failure);
      }
    } finally {
      mutationRef.current = null;
      if (!controller.signal.aborted) {
        setModalBusy(false);
        setBusyUserId(undefined);
      }
    }
  }

  async function handleLockConfirm(member: BranchStaffMember, confirmMultiBranch: boolean) {
    if (mutationRef.current) return;
    const controller = new AbortController();
    mutationRef.current = controller;
    setModalBusy(true);
    setBusyUserId(member.userId);
    setModalError(undefined);
    try {
      const updated = await branchStaffService.updateAccountStatus(
        token,
        controller.signal,
        branch.id,
        member.userId,
        {
          accountStatus: "INACTIVE",
          ...(confirmMultiBranch ? { confirmMultiBranch: true } : {}),
        },
      );
      if (controller.signal.aborted) return;
      setModal(undefined);
      setDetailActionError("");
      setDetailMember((prev) => (prev?.userId === updated.userId ? updated : prev));
      refreshAll();
      onNotice(`Đã tạm khóa tài khoản ${updated.fullName}.`);
    } catch (failure) {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchStaffApiError && failure.status === 401) expire();
      else setModalError(failure);
    } finally {
      mutationRef.current = null;
      if (!controller.signal.aborted) {
        setModalBusy(false);
        setBusyUserId(undefined);
      }
    }
  }

  async function handleUnlockDirect(member: BranchStaffMember) {
    if (mutationRef.current || member.accountStatus !== "INACTIVE") return;
    const controller = new AbortController();
    mutationRef.current = controller;
    setBusyUserId(member.userId);
    setDetailActionError("");
    try {
      const updated = await branchStaffService.updateAccountStatus(
        token,
        controller.signal,
        branch.id,
        member.userId,
        { accountStatus: "ACTIVE" },
      );
      if (controller.signal.aborted) return;
      setDetailMember((prev) => (prev?.userId === updated.userId ? updated : prev));
      refreshAll();
      onNotice("Đã kích hoạt tài khoản.");
    } catch (failure) {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchStaffApiError && failure.status === 401) expire();
      else {
        // Switch keeps the previous state because we never optimistically mutate the list.
        const message = branchStaffErrorMessage(failure);
        if (detailMember?.userId === member.userId) setDetailActionError(message);
        onNotice(message);
      }
    } finally {
      mutationRef.current = null;
      if (!controller.signal.aborted) setBusyUserId(undefined);
    }
  }

  async function handleRemoveConfirm(member: BranchStaffMember) {
    if (mutationRef.current) return;
    const controller = new AbortController();
    mutationRef.current = controller;
    setModalBusy(true);
    setBusyUserId(member.userId);
    setModalError(undefined);
    try {
      await branchStaffService.removeAssignment(token, controller.signal, branch.id, member.userId);
      if (controller.signal.aborted) return;
      setModal(undefined);
      setDetailMember((prev) => (prev?.userId === member.userId ? undefined : prev));
      refreshAll();
      onNotice(`Đã gỡ phân công ${member.fullName} khỏi chi nhánh.`);
    } catch (failure) {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchStaffApiError && failure.status === 401) expire();
      else setModalError(failure);
    } finally {
      mutationRef.current = null;
      if (!controller.signal.aborted) {
        setModalBusy(false);
        setBusyUserId(undefined);
      }
    }
  }

  async function handleReassignRemoved(member: BranchStaffMember) {
    if (mutationRef.current || member.accountStatus !== "ACTIVE") return;
    const controller = new AbortController();
    mutationRef.current = controller;
    setBusyUserId(member.userId);
    try {
      const assigned = member.role === "MANAGER"
        ? await branchStaffService.assignManager(token, controller.signal, branch.id, member.userId)
        : await branchStaffService.assignStaff(token, controller.signal, branch.id, member.userId, {
            role: member.role,
            transfer: false,
          });
      if (controller.signal.aborted) return;
      refreshAll();
      onNotice(`Đã gán lại ${assigned.fullName} vào chi nhánh.`);
    } catch (failure) {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchStaffApiError && failure.status === 401) expire();
      else onNotice(branchStaffErrorMessage(failure));
    } finally {
      mutationRef.current = null;
      if (!controller.signal.aborted) setBusyUserId(undefined);
    }
  }

  return (
    <div className="bs-page">
      {/* 1. Branch Manager Card (top card, matching reference layout) */}
      {statsError ? (
        <div className="bs-error-box" role="alert">
          <span>Không thể tải thông tin quản lý chi nhánh. {statsError}</span>
          <button type="button" className="button button-small" onClick={refreshAll}>
            Thử lại
          </button>
        </div>
      ) : stats ? (
        <BranchManagerCard
          managers={stats.managers}
          removedManagers={removedManagers}
          statusFilter={statusFilter}
          assignmentFilter={assignmentFilter}
          isOwner={isOwner}
          actorRole={role}
          currentUserId={currentUserId}
          busyUserId={busyUserId}
          onAssignManager={() => openModal({ kind: "assignManager", mode: "assign" })}
          onChangeManager={(existing) =>
            openModal({ kind: "assignManager", mode: "change", currentManager: existing })
          }
          onCreateManager={() => openModal({ kind: "create", role: "MANAGER" })}
          onViewDetail={openDetail}
          onEdit={(member) => openModal({ kind: "edit", member })}
          onRequestLock={(member) => openModal({ kind: "lock", member })}
          onRequestUnlock={(member) => void handleUnlockDirect(member)}
          onRequestRemove={(member) => openModal({ kind: "remove", member })}
          onRequestReassign={(member) => void handleReassignRemoved(member)}
        />
      ) : (
        <ManagerCardSkeleton />
      )}

      {/* Standalone Filter Bar only when Staff POS section is hidden (KDS-only filter) */}
      {!showStaffSection && (
        <div className="bs-filter-card bs-form-grid">
          <BranchStaffFilters
            embedded
            searchInput={searchInput}
            roleFilter={roleFilter}
            statusFilter={statusFilter}
            onSearchChange={setSearchInput}
            onRoleFilterChange={handleRoleFilterChange}
            onStatusFilterChange={handleStatusFilterChange}
          />
          <div className="bs-removed-bar">
            {assignmentFilter === "REMOVED" ? (
              <>
                <span>Đang xem tài khoản đã gỡ phân công. Chọn <strong>Gán lại chi nhánh</strong> trong menu thao tác để khôi phục.</span>
                <button
                  type="button"
                  className="bs-text-action"
                  onClick={() => handleAssignmentFilterChange("ACTIVE")}
                >
                  Quay lại đang phân công
                </button>
              </>
            ) : (
              <button
                type="button"
                className="bs-text-action bs-text-action-muted"
                onClick={() => handleAssignmentFilterChange("REMOVED")}
              >
                Xem nhân sự đã gỡ phân công
              </button>
            )}
          </div>
        </div>
      )}

      {/* 2. Staff POS Card (exact reference layout) */}
      {showStaffSection && (
        <section className="bs-card bs-pos-card" aria-labelledby="bs-staff-heading">
          <div className="bs-pos-top">
            <div className="bs-card-head">
              <div className="bs-section-heading">
                <h3 id="bs-staff-heading" className="bs-inline-title">
                  <Users size={18} className="bs-title-icon-orange" aria-hidden="true" />
                  <span>Nhân viên POS</span>
                </h3>
                <p>
                  Tài khoản đăng nhập app gọi món / POS. Dùng <strong>Tạm khóa</strong> để vô hiệu hóa tài khoản (không xóa vĩnh viễn).
                </p>
              </div>

              {canCreateOperational && (
                <div className="bs-card-actions">
                  <button
                    type="button"
                    className="button bs-btn-assign-pos"
                    onClick={() => openModal({ kind: "assignExisting", role: "STAFF" })}
                  >
                    Gán có sẵn
                  </button>
                  <button
                    type="button"
                    className="button primary"
                    onClick={() => openModal({ kind: "create", role: "STAFF" })}
                  >
                    <Plus size={15} aria-hidden="true" /> Thêm tài khoản Staff
                  </button>
                </div>
              )}
            </div>

            <BranchStaffFilters
              embedded
              searchInput={searchInput}
              roleFilter={roleFilter}
              statusFilter={statusFilter}
              onSearchChange={setSearchInput}
              onRoleFilterChange={handleRoleFilterChange}
              onStatusFilterChange={handleStatusFilterChange}
            />

            <div className="bs-removed-bar">
              {assignmentFilter === "REMOVED" ? (
                <>
                  <span>Đang xem tài khoản đã gỡ phân công. Chọn <strong>Gán lại chi nhánh</strong> trong menu thao tác để khôi phục.</span>
                  <button
                    type="button"
                    className="bs-text-action"
                    onClick={() => handleAssignmentFilterChange("ACTIVE")}
                  >
                    Quay lại đang phân công
                  </button>
                </>
              ) : (
                <button
                  type="button"
                  className="bs-text-action bs-text-action-muted"
                  onClick={() => handleAssignmentFilterChange("REMOVED")}
                >
                  Xem nhân sự đã gỡ phân công
                </button>
              )}
            </div>
          </div>

          <div className="bs-pos-body">
            {staffError ? (
              <div className="bs-error-inline" role="alert">
                <span>Không thể tải danh sách nhân sự. {staffError}</span>
                <button type="button" className="button button-small" onClick={refreshAll}>
                  Thử lại
                </button>
              </div>
            ) : staffLoading && !staffResult ? (
              <StaffTableSkeleton />
            ) : staffResult && staffResult.items.length > 0 ? (
              <>
                <BranchStaffTable
                  items={staffResult.items}
                  actorRole={role}
                  currentUserId={currentUserId}
                  busyUserId={busyUserId}
                  formatDate={formatDate}
                  onViewDetail={openDetail}
                  onEdit={(member) => openModal({ kind: "edit", member })}
                  onRequestLock={(member) => openModal({ kind: "lock", member })}
                  onRequestUnlock={(member) => void handleUnlockDirect(member)}
                  onRequestRemove={(member) => openModal({ kind: "remove", member })}
                  onRequestReassign={(member) => void handleReassignRemoved(member)}
                />

                <TablePagination
                  pagination={staffResult.pagination}
                  itemLabel="nhân viên"
                  loading={staffLoading}
                  onPageChange={setStaffPage}
                  onLimitChange={(nextLimit) => {
                    setStaffLimit(nextLimit);
                    setStaffPage(1);
                  }}
                />
              </>
            ) : (
              <div className="bs-empty-inline">
                <p>
                  {assignmentFilter === "REMOVED"
                    ? "Không có nhân viên nào đã gỡ phân công."
                    : hasSearchOrStatusFilter
                      ? "Không tìm thấy nhân viên phù hợp."
                      : "Chưa có nhân viên nào."}
                </p>
                {assignmentFilter === "ACTIVE" && !hasSearchOrStatusFilter && canCreateOperational && (
                  <button
                    type="button"
                    className="button primary"
                    onClick={() => openModal({ kind: "create", role: "STAFF" })}
                  >
                    <Plus size={15} aria-hidden="true" /> Thêm tài khoản Staff
                  </button>
                )}
              </div>
            )}
          </div>
        </section>
      )}

      {/* 3. KDS Card */}
      {showKdsSection && (
        <BranchKdsSection
          items={kdsResult?.items}
          pagination={kdsResult?.pagination}
          loading={kdsLoading}
          creating={modalBusy && modal?.kind === "create" && modal.role === "KDS"}
          error={kdsError}
          isNetworkError={kdsIsNetworkError}
          hasActiveFilters={hasSearchOrStatusFilter}
          assignmentFilter={assignmentFilter}
          canCreate={canCreateOperational}
          actorRole={role}
          currentUserId={currentUserId}
          busyUserId={busyUserId}
          formatDate={formatDate}
          onRetry={retryKds}
          onAddKds={() => openModal({ kind: "create", role: "KDS" })}
          onAssignExistingKds={() => openModal({ kind: "assignExisting", role: "KDS" })}
          onViewDetail={openDetail}
          onEdit={(member) => openModal({ kind: "edit", member })}
          onRequestLock={(member) => openModal({ kind: "lock", member })}
          onRequestUnlock={(member) => void handleUnlockDirect(member)}
          onRequestRemove={(member) => openModal({ kind: "remove", member })}
          onRequestReassign={(member) => void handleReassignRemoved(member)}
          onPageChange={setKdsPage}
          onLimitChange={(nextLimit) => {
            setKdsLimit(nextLimit);
            setKdsPage(1);
          }}
        />
      )}

      {/* Create Account Dialog */}
      {modal?.kind === "create" && (
        <AddBranchUserDialog
          role={modal.role}
          branchName={branch.name}
          busy={modalBusy}
          error={modalError}
          onClose={closeModal}
          onSubmit={handleCreateSubmit}
        />
      )}

      {/* Assign / Change Manager Dialog (Owner only) */}
      {modal?.kind === "assignManager" && isOwner && (
        <AssignBranchManagerDialog
          token={token}
          branchId={branch.id}
          branchName={branch.name}
          mode={modal.mode}
          currentManager={modal.currentManager}
          busy={modalBusy}
          submitError={modalError}
          onExpired={expire}
          onClose={closeModal}
          onConfirm={handleAssignManagerConfirm}
        />
      )}

      {/* Assign Existing Staff / KDS Dialog */}
      {modal?.kind === "assignExisting" && (
        <AssignBranchStaffDialog
          token={token}
          branchId={branch.id}
          branchName={branch.name}
          targetRole={modal.role}
          busy={modalBusy}
          submitError={modalError}
          onExpired={expire}
          onClose={closeModal}
          onConfirm={handleAssignExistingStaffConfirm}
        />
      )}

      {/* Edit Account Dialog */}
      {modal?.kind === "edit" && (
        <EditBranchUserDialog
          member={modal.member}
          actorRole={role}
          currentUserId={currentUserId}
          isOwner={isOwner}
          busy={modalBusy}
          error={modalError}
          onClose={closeModal}
          onSubmit={(submission) => handleEditSubmit(modal.member, submission)}
        />
      )}

      {/* Lock Confirmation Dialog */}
      {modal?.kind === "lock" && (
        <LockBranchUserDialog
          member={modal.member}
          branchName={branch.name}
          busy={modalBusy}
          error={modalError}
          canRemoveAssignment={canRemoveMemberAssignment(role, currentUserId, modal.member)}
          onClose={closeModal}
          onConfirm={(confirmMultiBranch) => handleLockConfirm(modal.member, confirmMultiBranch)}
          onSwitchToRemoveAssignment={() => {
            setModalError(undefined);
            setModal({ kind: "remove", member: modal.member });
          }}
        />
      )}

      {/* Remove Assignment Dialog */}
      {modal?.kind === "remove" && (
        <RemoveAssignmentDialog
          member={modal.member}
          branchName={branch.name}
          busy={modalBusy}
          error={modalError}
          onClose={closeModal}
          onConfirm={() => handleRemoveConfirm(modal.member)}
        />
      )}

      {/* Account Detail Sheet */}
      {detailMember && (
        <BranchUserDetailSheet
          token={token}
          branchId={branch.id}
          branchName={branch.name}
          initialMember={detailMember}
          actorRole={role}
          currentUserId={currentUserId}
          busyUserId={busyUserId}
          actionError={detailActionError}
          formatDateTime={formatDateTime}
          onExpired={expire}
          onClose={() => {
            setDetailActionError("");
            setDetailMember(undefined);
          }}
          onEdit={(member) => openModal({ kind: "edit", member })}
          onRequestLock={(member) => openModal({ kind: "lock", member })}
          onRequestUnlock={(member) => void handleUnlockDirect(member)}
          onRequestRemove={(member) => openModal({ kind: "remove", member })}
        />
      )}
    </div>
  );
}
