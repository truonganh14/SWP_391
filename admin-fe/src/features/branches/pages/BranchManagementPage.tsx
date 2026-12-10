import { Building2, ChevronRight, CircleOff, CreditCard, MapPin, Monitor, Plus, Search, UsersRound, X } from "lucide-react";
import { useCallback, useEffect, useEffectEvent, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { BranchApiError, branchErrorMessage, branchService } from "../api/branch";
import type { Branch, BranchManager } from "../api/branch";
import { branchDetailPath } from "../../../app/routes/branchDetail";
import { filterBranches } from "../branchForm";
import type { BranchFilter } from "../branchForm";
import BranchDialog from "../components/BranchDialog";
import BranchForm from "../components/BranchForm";
import type { BranchRecovery } from "../components/BranchForm";
import { getOwnedRestaurant, RestaurantApiError } from "../../restaurant/api/restaurant";
import type { RestaurantProfile } from "../../restaurant/api/restaurant";
import { BranchStaffApiError, branchStaffService } from "../../staff/api/branchStaffService";
import type { BranchStaffStats } from "../../staff/types";
import "../branch.css";

type ListState = { items: Branch<BranchManager>[] } | { error: unknown };
type StaffSummary = Pick<BranchStaffStats, "staffTotal" | "kdsTotal">;

const filters: [BranchFilter, string][] = [["all", "Tất cả"], ["active", "Hoạt động"], ["inactive", "Vô hiệu hóa"]];
const date = new Intl.DateTimeFormat("vi-VN", { dateStyle: "medium", timeZone: "Asia/Ho_Chi_Minh" });
const starterPlanId = "67486cb965a7200c63f47ac8";

function StatusBadge({ active }: { active: boolean | null }) {
  return <span className={`branch-badge ${active ? "branch-active" : ""}`}>{active ? "Hoạt động" : "Vô hiệu hóa"}</span>;
}

function Summary({ items, staffStats, statsUnavailable }: {
  items: Branch<BranchManager>[];
  staffStats?: StaffSummary;
  statsUnavailable: boolean;
}) {
  const active = items.filter((branch) => branch.isActive === true).length;
  const cards = [
    { label: "Chi nhánh hoạt động", icon: Building2, value: active },
    { label: "Vô hiệu hóa", icon: CircleOff, value: items.length - active },
    { label: "Tổng nhân viên", icon: UsersRound, value: staffStats?.staffTotal },
    { label: "Màn hình KDS", icon: Monitor, value: staffStats?.kdsTotal },
  ];
  return <div className="branch-summary">
    {cards.map(({ label, icon: Icon, value }) => <section className="surface branch-stat" key={label}>
      <span className="branch-symbol"><Icon size={19} aria-hidden="true" /></span>
      <h2>{label}</h2>
      <strong>{value ?? "—"}</strong>
      {value === undefined && <small>{statsUnavailable ? "Không thể tải dữ liệu" : "Đang tải dữ liệu…"}</small>}
    </section>)}
  </div>;
}

function ManagerNames({ managers }: { managers: BranchManager[] }) {
  return <>{managers.length ? managers.map(({ name }) => name).join(", ") : "Chưa có quản lý hiển thị"}</>;
}

export default function BranchManagementPage({ token, profile, dashboardPath, recovery, onRecoveryReady, onExpired, onNotice }: {
  token: string;
  profile?: RestaurantProfile;
  dashboardPath: string;
  recovery?: BranchRecovery;
  onRecoveryReady: () => void;
  onExpired: (draft?: BranchRecovery) => void;
  onNotice: (message: string) => void;
}) {
  const owner = Boolean(profile);
  const [list, setList] = useState<ListState>();
  const [staffStats, setStaffStats] = useState<StaffSummary>();
  const [statsUnavailable, setStatsUnavailable] = useState(false);
  const [listAttempt, setListAttempt] = useState(0);
  const [quota, setQuota] = useState(profile);
  const [quotaError, setQuotaError] = useState("");
  const [query, setQuery] = useState("");
  const [filter, setFilter] = useState<BranchFilter>("all");
  const [restored, setRestored] = useState(recovery);
  const [creating, setCreating] = useState(() => Boolean(recovery && !recovery.id));
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const mutation = useRef<AbortController>(null);
  const liveDraft = useRef<BranchRecovery>(undefined);
  const onDraftChange = useCallback((draft?: BranchRecovery) => { liveDraft.current = draft; }, []);
  const expire = useEffectEvent(() => onExpired(liveDraft.current ?? restored));
  const consumeRecovery = useEffectEvent(onRecoveryReady);
  const items = list && "items" in list ? list.items : undefined;
  const listError = list && "error" in list ? list.error : undefined;
  const matching = items && filterBranches(items, query, filter);

  useEffect(() => { consumeRecovery(); }, []);
  useEffect(() => () => mutation.current?.abort(), []);

  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    void (async () => {
      try {
        const result = await branchService.list(token, signal);
        if (signal.aborted) return;
        if (!Array.isArray(result)) throw new BranchApiError(502);
        setList({ items: result });
        setStaffStats(undefined);
        setStatsUnavailable(false);
        try {
          const summaries = await Promise.all(result.map(async (branch) => {
            const { stats } = branchStaffService.loadBranchStats(token, signal, branch.id);
            const { staffTotal, kdsTotal } = await stats;
            return { staffTotal, kdsTotal };
          }));
          if (signal.aborted) return;
          setStaffStats(summaries.reduce<StaffSummary>((total, summary) => ({
            staffTotal: total.staffTotal + summary.staffTotal,
            kdsTotal: total.kdsTotal + summary.kdsTotal,
          }), { staffTotal: 0, kdsTotal: 0 }));
        } catch (failure) {
          if (signal.aborted) return;
          if (failure instanceof BranchStaffApiError && failure.status === 401) { expire(); return; }
          setStatsUnavailable(true);
        }
      } catch (failure) {
        if (signal.aborted) return;
        if (failure instanceof BranchApiError && failure.status === 401) { expire(); return; }
        setList({ error: failure });
      }

      if (!owner) return;
      try {
        const result = await getOwnedRestaurant(token, signal);
        if (signal.aborted) return;
        setQuota(result ?? undefined);
        setQuotaError(result ? "" : "Hồ sơ nhà hàng hiện không khả dụng.");
      } catch (failure) {
        if (signal.aborted) return;
        if (failure instanceof RestaurantApiError && failure.status === 401) expire();
        else {
          setQuota(undefined);
          setQuotaError(branchErrorMessage(failure));
        }
      }
    })();
    return () => controller.abort();
  }, [token, owner, listAttempt]);

  function refresh() {
    setList(undefined);
    setStaffStats(undefined);
    setStatsUnavailable(false);
    setQuotaError("");
    if (owner) setQuota(undefined);
    setListAttempt((attempt) => attempt + 1);
  }

  function openCreate() {
    if (mutation.current) return;
    setRestored(undefined);
    setError("");
    setCreating(true);
  }

  function closeCreate() {
    if (mutation.current) return;
    setRestored(undefined);
    setError("");
    setCreating(false);
  }

  async function createBranch(changes: Parameters<typeof branchService.create>[2], draft?: BranchRecovery) {
    if (mutation.current) return;
    const controller = new AbortController();
    mutation.current = controller;
    setError("");
    setBusy(true);
    try {
      await branchService.create(token, controller.signal, changes);
      if (controller.signal.aborted) return;
      setCreating(false);
      setRestored(undefined);
      refresh();
      onNotice("Đã tạo chi nhánh.");
    } catch (failure) {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchApiError && failure.status === 401) onExpired(draft);
      else setError(branchErrorMessage(failure));
    } finally {
      mutation.current = null;
      if (!controller.signal.aborted) setBusy(false);
    }
  }

  const expiry = quota?.subscriptionExpireTime ? new Date(quota.subscriptionExpireTime) : undefined;
  const expired = expiry && expiry.getTime() <= Date.now();
  const createBlocked = Boolean(expired || quota?.status === "inactive"
    || (listError instanceof BranchApiError && (listError.status === 403 || listError.code?.startsWith("SUBSCRIPTION_"))));

  return <section className="branch-page">
    <nav className="branch-breadcrumb" aria-label="Đường dẫn">
      <Link to={dashboardPath}>Dashboard</Link><ChevronRight size={14} /><span aria-current="page">Chi Nhánh</span>
    </nav>
    <header className="branch-page-header">
      <div><p className="branch-eyebrow">Hệ thống</p><h1>Quản Lý Chi Nhánh</h1>
        <p>Tổng quan trạng thái, nhân sự và thiết bị của toàn hệ thống chi nhánh.</p></div>
      {owner && <button type="button" className="button primary" disabled={createBlocked} onClick={openCreate}>
        <Plus size={18} /> Thêm Chi Nhánh
      </button>}
    </header>
    {items && <Summary items={items} staffStats={staffStats} statsUnavailable={statsUnavailable} />}
    {!list && <div className="branch-summary" role="status" aria-label="Đang tải danh sách chi nhánh">
      {filters.map(([key]) => <div key={key} className="surface branch-skeleton" aria-hidden="true" />)}
      <div className="surface branch-skeleton" aria-hidden="true" />
    </div>}
    {owner && <section className="surface branch-quota">
      <span className="branch-symbol"><CreditCard size={19} aria-hidden="true" /></span>
      <div><h2>Gói dịch vụ</h2>
        {quota ? <>
          <p>{quota.numberOfBranches === undefined ? "Chưa có số suất đã dùng" : <><strong>{quota.numberOfBranches}</strong>{quota.branchLimit == null ? " suất chi nhánh đã dùng" : <> / <strong>{quota.branchLimit}</strong> suất chi nhánh đã dùng</>}</>}</p>
          {quota.subscriptionId === starterPlanId && <p>DineAura Starter Trial</p>}
          <small>{expiry && Number.isFinite(expiry.getTime()) && `Hết hạn ${date.format(expiry)}`}{quota.branchLimit == null && " · Gói chưa có giới hạn chi nhánh được cấu hình"}</small>
        </> : <p>{quotaError || "Đang tải thông tin gói…"}</p>}
        {expired && <p className="branch-issue">Gói dịch vụ đã hết hạn (SUBSCRIPTION_EXPIRED).</p>}
      </div>
      {quotaError && <button type="button" className="button" onClick={refresh}>Thử lại</button>}
    </section>}
    <div className="branch-toolbar">
      <div className="branch-search">
        <Search size={18} aria-hidden="true" />
        <input type="search" aria-label="Tìm chi nhánh" placeholder="Tìm theo tên hoặc địa chỉ..."
          value={query} onChange={(event) => setQuery(event.target.value)} />
        {query && <button className="branch-icon-button" type="button" aria-label="Xóa tìm kiếm" onClick={() => setQuery("")}><X size={16} /></button>}
      </div>
      <div className="branch-filters" role="group" aria-label="Lọc trạng thái">
        {filters.map(([key, label]) => <button type="button" key={key} aria-pressed={filter === key}
          onClick={() => setFilter(key)}>{label}</button>)}
      </div>
    </div>
    {listError ? <div className="surface branch-empty"><p role="alert">{branchErrorMessage(listError)}</p>
      <button className="button" type="button" onClick={refresh}>Thử lại</button></div>
      : matching?.length ? <ul className="branch-list">
        {matching.map((branch) => <li className="surface branch-card" key={branch.id}>
          <span className="branch-symbol"><Building2 size={22} aria-hidden="true" /></span>
          <div className="branch-card-info">
            <div><h2>{branch.name}</h2><StatusBadge active={branch.isActive} /></div>
            {branch.address && <p><MapPin size={15} aria-hidden="true" />{branch.address}</p>}
            {branch.managerIds.length > 0 && <p><UsersRound size={15} aria-hidden="true" /><ManagerNames managers={branch.managerIds} /></p>}
          </div>
          <Link className="button" to={branchDetailPath(dashboardPath, branch.id)} aria-label={`Quản lý ${branch.name}`}>
            Quản lý <ChevronRight size={16} />
          </Link>
        </li>)}
      </ul> : matching && <div className="surface branch-empty">
        <p>{items?.length ? "Không tìm thấy chi nhánh phù hợp." : owner
          ? "Nhà hàng chưa có chi nhánh nào." : "Bạn chưa được phân công chi nhánh nào."}</p>
        {!items?.length && owner && <button className="button primary" type="button" disabled={createBlocked} onClick={openCreate}>Tạo chi nhánh đầu tiên</button>}
      </div>}
    {creating && <BranchDialog title="Thêm Chi Nhánh Mới" busy={busy} onClose={closeCreate}>
      <BranchForm owner={owner} recovery={restored} busy={busy} error={error} onCancel={closeCreate} onDraftChange={onDraftChange}
        onSubmit={(changes, draft) => void createBranch(changes, draft)} />
    </BranchDialog>}
  </section>;
}
