import { History, Info, Lock, Shield } from "lucide-react";
import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { useBranchDetail } from "../components/BranchDetailLayout";
import AuditLogDetailSheet from "../components/activity/AuditLogDetailSheet";
import AuditTrailFilters from "../components/activity/AuditTrailFilters";
import AuditTrailTable from "../components/activity/AuditTrailTable";
import TablePagination from "../components/branch-staff/TablePagination";
import {
  ActivityApiError,
  activityErrorMessage,
  activityService,
  AUDIT_LOG_API_ENABLED,
  canAccessBranchActivity,
  computeActivityDateRange,
  DEFAULT_ACTIVITY_PAGE_SIZE,
  validateActivityDateRange,
} from "../services/activityService";
import type {
  AuditLogItem,
  AuditLogPagination,
  AuditTimePreset,
} from "../types/activity";
import "../branchStaff.css";
import "../activity.css";

const SEARCH_DEBOUNCE_MS = 350;

const EMPTY_PAGINATION: AuditLogPagination = {
  page: 1,
  limit: DEFAULT_ACTIVITY_PAGE_SIZE,
  total: 0,
  totalPages: 1,
};

export default function BranchActivityPage() {
  const { branch, branchId, token, role, restaurant, onExpired } = useBranchDetail();
  const timezone = restaurant?.settings?.timezone;

  const [searchInput, setSearchInput] = useState("");
  const [debouncedSearch, setDebouncedSearch] = useState("");
  const [category, setCategory] = useState("ALL");
  const [roleFilter, setRoleFilter] = useState("ALL");
  const [timePreset, setTimePreset] = useState<AuditTimePreset>("all");
  const [customFrom, setCustomFrom] = useState("");
  const [customTo, setCustomTo] = useState("");
  const [page, setPage] = useState(1);
  const [limit, setLimit] = useState<number>(DEFAULT_ACTIVITY_PAGE_SIZE);
  const [reloadTick, setReloadTick] = useState(0);

  const [items, setItems] = useState<AuditLogItem[]>([]);
  const [pagination, setPagination] = useState<AuditLogPagination>(EMPTY_PAGINATION);
  const [totalUnfiltered, setTotalUnfiltered] = useState(0);
  const [supportedCategories, setSupportedCategories] = useState<string[]>([]);
  const [supportedRoles, setSupportedRoles] = useState<string[]>([]);
  const [detailSupported, setDetailSupported] = useState(true);
  const [loading, setLoading] = useState(false);
  const [errorMessage, setErrorMessage] = useState("");

  const [selectedItem, setSelectedItem] = useState<AuditLogItem | null>(null);
  const [loadingDetail, setLoadingDetail] = useState(false);

  const onExpiredRef = useRef(onExpired);
  onExpiredRef.current = onExpired;

  // Debounce search input and reset page to 1 when search query commits
  useEffect(() => {
    const trimmed = searchInput.trim();
    if (trimmed === debouncedSearch) return;
    const timer = window.setTimeout(() => {
      setDebouncedSearch(trimmed);
      setPage(1);
    }, SEARCH_DEBOUNCE_MS);
    return () => window.clearTimeout(timer);
  }, [searchInput, debouncedSearch]);

  // Compute effective date range for query
  const dateState = useMemo(() => {
    if (timePreset === "all") {
      return { from: undefined, to: undefined, error: undefined, valid: true };
    }
    if (timePreset === "custom") {
      if (!customFrom && !customTo) {
        return { from: undefined, to: undefined, error: undefined, valid: true };
      }
      const validation = validateActivityDateRange(customFrom, customTo);
      if (!validation.valid) {
        return { from: undefined, to: undefined, error: validation.error, valid: false };
      }
      return { from: customFrom, to: customTo, error: undefined, valid: true };
    }
    const range = computeActivityDateRange(timePreset, timezone);
    return { from: range.from, to: range.to, error: undefined, valid: true };
  }, [timePreset, customFrom, customTo, timezone]);

  const hasActiveFilters = Boolean(
    searchInput.trim()
    || category !== "ALL"
    || roleFilter !== "ALL"
    || timePreset !== "all",
  );

  // Fetch server-side paginated audit logs when Backend Audit Log API is enabled
  useEffect(() => {
    if (!canAccessBranchActivity(role)) return;
    if (!AUDIT_LOG_API_ENABLED) {
      setItems([]);
      setPagination({ page: 1, limit, total: 0, totalPages: 1 });
      setTotalUnfiltered(0);
      setSupportedCategories([]);
      setSupportedRoles([]);
      setErrorMessage("");
      setLoading(false);
      return;
    }
    if (!dateState.valid) return;

    const controller = new AbortController();
    setLoading(true);
    setErrorMessage("");

    void activityService
      .listBranchActivity(
        token,
        controller.signal,
        branchId,
        {
          search: debouncedSearch || undefined,
          category: category !== "ALL" ? category : undefined,
          role: roleFilter !== "ALL" ? roleFilter : undefined,
          from: dateState.from,
          to: dateState.to,
          page,
          limit,
        },
        restaurant?.id,
      )
      .then((result) => {
        if (controller.signal.aborted) return;
        setItems(result.items);
        setPagination(result.pagination);
        setTotalUnfiltered(result.totalUnfiltered);
        setSupportedCategories(result.supportedCategories);
        setSupportedRoles(result.supportedRoles);
        setDetailSupported(result.detailSupported);
        setLoading(false);
      })
      .catch((failure: unknown) => {
        if (controller.signal.aborted) return;
        if (failure instanceof ActivityApiError && failure.status === 401) {
          onExpiredRef.current();
          return;
        }
        setItems([]);
        setPagination({ page, limit, total: 0, totalPages: 1 });
        setErrorMessage(activityErrorMessage(failure));
        setLoading(false);
      });

    return () => controller.abort();
  }, [
    role,
    token,
    branchId,
    restaurant?.id,
    debouncedSearch,
    category,
    roleFilter,
    dateState.from,
    dateState.to,
    dateState.valid,
    page,
    limit,
    reloadTick,
  ]);

  // Fetch detail when an item is selected (if Backend API is enabled)
  const handleSelectItem = useCallback(
    (item: AuditLogItem) => {
      setSelectedItem(item);
      if (!AUDIT_LOG_API_ENABLED || !detailSupported) return;

      const controller = new AbortController();
      setLoadingDetail(true);
      void activityService
        .getBranchActivityDetail(token, controller.signal, branchId, item.id, restaurant?.id)
        .then((fresh) => {
          if (controller.signal.aborted) return;
          setSelectedItem((current) => (current?.id === fresh.id ? fresh : current));
          setLoadingDetail(false);
        })
        .catch((failure: unknown) => {
          if (controller.signal.aborted) return;
          if (failure instanceof ActivityApiError && failure.status === 401) {
            onExpiredRef.current();
            return;
          }
          setLoadingDetail(false);
        });
    },
    [token, branchId, restaurant?.id, detailSupported],
  );

  const handleResetFilters = useCallback(() => {
    setSearchInput("");
    setDebouncedSearch("");
    setCategory("ALL");
    setRoleFilter("ALL");
    setTimePreset("all");
    setCustomFrom("");
    setCustomTo("");
    setPage(1);
  }, []);

  if (!canAccessBranchActivity(role)) {
    return (
      <section className="act-table-card" role="alert">
        <div className="act-state-box act-state-error">
          <h3>Không có quyền truy cập</h3>
          <p>
            Chỉ Chủ nhà hàng (Owner) và Quản lý chi nhánh (Manager) được phân công mới có quyền
            xem lịch sử hoạt động.
          </p>
        </div>
      </section>
    );
  }

  return (
    <section className="act-page" aria-labelledby="act-page-title">
      <header className="act-header-card">
        <div className="act-header-main">
          <span className="act-header-icon">
            <History size={21} aria-hidden="true" />
          </span>
          <div className="act-header-text">
            <div className="act-header-title-row">
              <h2 id="act-page-title">Lịch sử hoạt động</h2>
            </div>
            <p>
              Audit Trail tại chi nhánh <strong>{branch.name}</strong> — Theo dõi toàn bộ thay đổi
              vận hành theo thời gian thực.
            </p>
          </div>
        </div>

        <div className="act-header-badges">
          <span className="act-shield-badge">
            <Shield size={14} aria-hidden="true" /> Audit Trail
          </span>
          <span className="act-readonly-badge">
            <Lock size={13} aria-hidden="true" /> Chỉ đọc
          </span>
        </div>
      </header>

      <AuditTrailFilters
        searchInput={searchInput}
        category={category}
        role={roleFilter}
        timePreset={timePreset}
        customFrom={customFrom}
        customTo={customTo}
        dateError={dateState.error}
        supportedCategories={supportedCategories}
        supportedRoles={supportedRoles}
        totalUnfiltered={totalUnfiltered}
        filteredTotal={pagination.total}
        hasActiveFilters={hasActiveFilters}
        disabled={loading}
        onSearchChange={setSearchInput}
        onCategoryChange={(next) => {
          setCategory(next);
          setPage(1);
        }}
        onRoleChange={(next) => {
          setRoleFilter(next);
          setPage(1);
        }}
        onTimePresetChange={(next) => {
          setTimePreset(next);
          if (next === "custom" && !customFrom && !customTo) {
            const defaultRange = computeActivityDateRange("7d", timezone);
            setCustomFrom(defaultRange.from);
            setCustomTo(defaultRange.to);
          }
          setPage(1);
        }}
        onCustomFromChange={(next) => {
          setCustomFrom(next);
          setPage(1);
        }}
        onCustomToChange={(next) => {
          setCustomTo(next);
          setPage(1);
        }}
        onResetFilters={handleResetFilters}
      />

      {!AUDIT_LOG_API_ENABLED && (
        <div className="act-backend-notice" role="status">
          <Info size={17} style={{ flexShrink: 0, marginTop: 2 }} aria-hidden="true" />
          <span>
            Backend hiện chưa triển khai API Audit Log (<code>GET /api/branches/{branchId}/audit-logs</code>{" "}
            và <code>GET /api/branches/{branchId}/audit-logs/&#123;logId&#125;</code>). Giao diện giữ
            trạng thái rỗng minh bạch và không tạo dữ liệu giả.
          </span>
        </div>
      )}

      <div className="act-table-card">
        <AuditTrailTable
          items={items}
          loading={loading}
          errorMessage={errorMessage || undefined}
          hasActiveFilters={hasActiveFilters}
          backendAvailable={AUDIT_LOG_API_ENABLED}
          detailSupported={detailSupported}
          timezone={timezone}
          onRetry={() => setReloadTick((tick) => tick + 1)}
          onSelectItem={handleSelectItem}
        />

        {!errorMessage && (
          <TablePagination
            pagination={pagination}
            itemLabel="bản ghi"
            loading={loading}
            onPageChange={(nextPage) => setPage(nextPage)}
            onLimitChange={(nextLimit) => {
              setLimit(nextLimit);
              setPage(1);
            }}
          />
        )}
      </div>

      {selectedItem && (
        <AuditLogDetailSheet
          item={selectedItem}
          timezone={timezone}
          loadingDetail={loadingDetail}
          onClose={() => {
            setSelectedItem(null);
            setLoadingDetail(false);
          }}
        />
      )}
    </section>
  );
}
