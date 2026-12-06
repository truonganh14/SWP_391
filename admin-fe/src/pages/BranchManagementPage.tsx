import { Building2, ChevronRight, CircleOff, CreditCard, MapPin, Monitor, Plus, Search, UsersRound, X } from "lucide-react";
import { useCallback, useEffect, useEffectEvent, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { branchListPath } from "../roomTable";
import { BranchApiError, branchErrorMessage, branchService, days } from "../branch";
import type { Branch, BranchManager } from "../branch";
import { filterBranches } from "../branchForm";
import type { BranchFilter } from "../branchForm";
import BranchDialog, { BusyLabel } from "../components/BranchDialog";
import BranchForm from "../components/BranchForm";
import type { BranchRecovery } from "../components/BranchForm";
import { getOwnedRestaurant, RestaurantApiError } from "../restaurant";
import type { RestaurantProfile } from "../restaurant";
import "../branch.css";

type Screen = { mode: "create" } | { mode: "detail" | "edit" | "status" | "delete" | "managers"; id: string };
type ListState = { items: Branch<BranchManager>[] } | { error: unknown };

const filters: [BranchFilter, string][] = [["all", "Tất cả"], ["active", "Hoạt động"], ["inactive", "Vô hiệu hóa"]];
const date = new Intl.DateTimeFormat("vi-VN", { dateStyle: "medium", timeZone: "Asia/Ho_Chi_Minh" });
const starterPlanId = "67486cb965a7200c63f47ac8";

function StatusBadge({ active }: { active: boolean | null }) {
  return <span className={`branch-badge ${active ? "branch-active" : ""}`}>{active ? "Hoạt động" : "Vô hiệu hóa"}</span>;
}

function Summary({ items }: { items: Branch<BranchManager>[] }) {
  const active = items.filter((branch) => branch.isActive === true).length;
  const cards = [
    { label: "Chi nhánh hoạt động", icon: Building2, value: active },
    { label: "Vô hiệu hóa", icon: CircleOff, value: items.length - active },
    { label: "Tổng nhân viên", icon: UsersRound },
    { label: "Màn hình KDS", icon: Monitor },
  ];
  return <div className="branch-summary">
    {cards.map(({ label, icon: Icon, value }) => <section className="surface branch-stat" key={label}>
      <span className="branch-symbol"><Icon size={19} aria-hidden="true" /></span>
      <h2>{label}</h2>
      <strong>{value ?? "—"}</strong>
      {value === undefined && <small>Chưa có dữ liệu</small>}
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
  const [listAttempt, setListAttempt] = useState(0);
  const [quota, setQuota] = useState(profile);
  const [quotaError, setQuotaError] = useState("");
  const [query, setQuery] = useState("");
  const [filter, setFilter] = useState<BranchFilter>("all");
  const [restored, setRestored] = useState(recovery);
  const [screen, setScreen] = useState<Screen | undefined>(() => recovery
    ? recovery.id ? { mode: "edit", id: recovery.id } : { mode: "create" } : undefined);
  const [detail, setDetail] = useState<Branch>();
  const [detailError, setDetailError] = useState("");
  const [detailAttempt, setDetailAttempt] = useState(0);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const mutation = useRef<AbortController>(null);
  const liveDraft = useRef<BranchRecovery>(undefined);
  const onDraftChange = useCallback((draft?: BranchRecovery) => { liveDraft.current = draft; }, []);
  const selectedId = screen && "id" in screen ? screen.id : undefined;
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

  useEffect(() => {
    if (!selectedId) return;
    const controller = new AbortController();
    void branchService.detail(token, controller.signal, selectedId).then((result) => {
      if (!controller.signal.aborted) setDetail(result);
    }).catch((failure: unknown) => {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchApiError && failure.status === 401) expire();
      else setDetailError(branchErrorMessage(failure));
    });
    return () => controller.abort();
  }, [token, selectedId, detailAttempt]);

  function refresh() {
    setList(undefined);
    setQuotaError("");
    if (owner) setQuota(undefined);
    setListAttempt((attempt) => attempt + 1);
  }

  function open(next?: Screen) {
    if (mutation.current) return;
    const nextId = next && "id" in next ? next.id : undefined;
    if (nextId !== selectedId) {
      setDetail(undefined);
      setDetailError("");
    }
    setRestored(undefined);
    setError("");
    setScreen(next);
  }

  async function mutate(action: (signal: AbortSignal) => Promise<unknown>, notice: string, draft?: BranchRecovery) {
    if (mutation.current) return;
    const controller = new AbortController();
    mutation.current = controller;
    setError("");
    setBusy(true);
    try {
      await action(controller.signal);
      if (controller.signal.aborted) return;
      setScreen(undefined);
      setDetail(undefined);
      setRestored(undefined);
      refresh();
      onNotice(notice);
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
  const add = () => open({ mode: "create" });
  const managers = items?.find(({ id }) => id === selectedId)?.managerIds ?? [];
  const statusAction = detail?.isActive ? "Khóa chi nhánh" : "Mở khóa chi nhánh";
  const title = screen?.mode === "create" ? "Thêm Chi Nhánh Mới" : screen?.mode === "edit" ? "Chỉnh sửa chi nhánh"
    : screen?.mode === "delete" ? "Xóa chi nhánh" : screen?.mode === "status" ? statusAction
      : screen?.mode === "managers" ? "Phân công Manager" : "Chi tiết chi nhánh";

  return <section className="branch-page">
    <nav className="branch-breadcrumb" aria-label="Đường dẫn">
      <Link to={dashboardPath}>Dashboard</Link><ChevronRight size={14} /><span aria-current="page">Chi Nhánh</span>
    </nav>
    <header className="branch-page-header">
      <div><p className="branch-eyebrow">Hệ thống</p><h1>Quản Lý Chi Nhánh</h1>
        <p>Tổng quan trạng thái, nhân sự và thiết bị của toàn hệ thống chi nhánh.</p></div>
      {owner && <button type="button" className="button primary" disabled={createBlocked} onClick={add}>
        <Plus size={18} /> Thêm Chi Nhánh
      </button>}
    </header>
    {items && <Summary items={items} />}
    {!list && <div className="branch-summary" role="status" aria-label="Đang tải danh sách chi nhánh">
      {filters.map(([key]) => <div key={key} className="surface branch-skeleton" aria-hidden="true" />)}
      <div className="surface branch-skeleton" aria-hidden="true" />
    </div>}
    {owner && <section className="surface branch-quota">
      <span className="branch-symbol"><CreditCard size={19} aria-hidden="true" /></span>
      <div><h2>Gói dịch vụ</h2>
        {quota ? <>
          <p>{quota.numberOfBranches === undefined ? "Chưa có số suất đã dùng" : <><strong>{quota.numberOfBranches}</strong> suất chi nhánh đã dùng</>}</p>
          {quota.subscriptionId === starterPlanId && <p>DineAura Starter Trial</p>}
          <small>{expiry && Number.isFinite(expiry.getTime()) && `Hết hạn ${date.format(expiry)} · `}Chưa có dữ liệu hạn mức</small>
        </> : <p>{quotaError || "Đang tải thông tin gói…"}</p>}
        {expired && <p className="branch-issue">Gói dịch vụ đã hết hạn (SUBSCRIPTION_EXPIRED).</p>}
      </div>
      {quotaError && <button type="button" className="button" onClick={refresh}>Thử lại</button>}
    </section>}
    <div className="branch-toolbar">
      <div className="branch-search">
        <Search size={18} aria-hidden="true" />
        <input type="search" aria-label="Tìm chi nhánh" placeholder="Tìm theo tên, địa chỉ hoặc mã..."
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
          <button className="button" type="button" aria-label={`Quản lý ${branch.name}`} onClick={() => open({ mode: "detail", id: branch.id })}>
            Quản lý <ChevronRight size={16} />
          </button>
        </li>)}
      </ul> : matching && <div className="surface branch-empty">
        <p>{items?.length ? "Không tìm thấy chi nhánh phù hợp." : owner
          ? "Nhà hàng chưa có chi nhánh nào." : "Bạn chưa được phân công chi nhánh nào."}</p>
        {!items?.length && owner && <button className="button primary" type="button" disabled={createBlocked} onClick={add}>Tạo chi nhánh đầu tiên</button>}
      </div>}
    {screen && <BranchDialog title={title} busy={busy} onClose={() => open()}>
      {screen.mode === "create" ? <BranchForm owner={owner} recovery={restored} busy={busy} error={error} onCancel={() => open()} onDraftChange={onDraftChange}
        onSubmit={(changes, draft) => void mutate((signal) => branchService.create(token, signal, changes), "Đã tạo chi nhánh.", draft)} />
      : !detail ? <div className="branch-dialog-body">
        {detailError ? <><p role="alert">{detailError}</p><button className="button" type="button"
          onClick={() => { setDetailError(""); setDetailAttempt((attempt) => attempt + 1); }}>Thử lại</button></>
          : <p role="status">Đang tải chi tiết chi nhánh…</p>}
      </div> : screen.mode === "edit" ? <BranchForm branch={detail} owner={owner} recovery={restored} busy={busy} error={error}
        onCancel={() => open({ mode: "detail", id: detail.id })} onDraftChange={onDraftChange}
        onSubmit={(changes, draft) => void mutate((signal) => branchService.update(token, signal, detail.id, changes), "Đã lưu chi nhánh.", draft)} />
      : screen.mode === "detail" ? <>
        <div className="branch-dialog-body">
          <div className="branch-detail-heading"><h3>{detail.name}</h3><StatusBadge active={detail.isActive} /></div>
          <dl className="branch-details">
            <div><dt>Địa chỉ</dt><dd>{detail.address || "—"}</dd></div>
            <div><dt>Số điện thoại</dt><dd>{detail.phone || "—"}</dd></div>
            <div><dt>Manager</dt><dd><ManagerNames managers={managers} /></dd></div>
            <div><dt>Tài khoản ngân hàng</dt><dd>{[detail.customBankAccount?.bankName, detail.customBankAccount?.accountName]
              .filter(Boolean).join(" · ") || "Chưa có thông tin"}</dd></div>
          </dl>
          <h3>Giờ mở cửa</h3>
          <dl className="branch-details branch-detail-hours">{days.map(([day, label]) => {
            const hour = detail.openningHours?.find(({ dayOfWeek }) => dayOfWeek === day);
            return <div key={day}><dt>{label}</dt><dd>{hour ? `${hour.openTime} – ${hour.closeTime}` : "Đóng cửa"}</dd></div>;
          })}</dl>
        </div>
        <footer className="branch-dialog-footer">
          <Link className="button" to={`${branchListPath(dashboardPath)}/${encodeURIComponent(detail.id)}/rooms-tables`}>Quản lý phòng/bàn</Link>
          {owner && <>
            <button className="button branch-danger" type="button" onClick={() => open({ mode: "delete", id: detail.id })}>Xóa</button>
            <button className="button" type="button" onClick={() => open({ mode: "status", id: detail.id })}>{statusAction}</button>
            <button className="button" type="button" onClick={() => open({ mode: "managers", id: detail.id })}>Phân công Manager</button>
          </>}
          <button className="button primary" type="button" onClick={() => open({ mode: "edit", id: detail.id })}>Chỉnh sửa</button>
        </footer>
      </> : screen.mode === "managers" ? <>
        <div className="branch-dialog-body"><h3>{detail.name}</h3>
          <p>Manager hiện tại · <ManagerNames managers={managers} /></p>
          <p>Để chọn Manager mới, cần API tìm kiếm tài khoản đủ điều kiện trong nhà hàng. API hiện tại hỗ trợ ghi nhận phân công khi có tài khoản hợp lệ.</p>
        </div>
        <footer className="branch-dialog-footer"><button type="button" className="button"
          onClick={() => open({ mode: "detail", id: detail.id })}>Quay lại</button></footer>
      </> : <>
        <div className="branch-dialog-body">
          <p><strong>{detail.name}</strong></p>
          <p>{screen.mode === "delete" ? "Chi nhánh sẽ được xóa mềm và biến mất khỏi danh sách. Backend sẽ kiểm tra dữ liệu liên quan trước khi xóa."
            : detail.isActive ? "Chi nhánh sẽ chuyển sang trạng thái vô hiệu hóa." : "Chi nhánh sẽ trở lại trạng thái hoạt động nếu gói dịch vụ cho phép."}</p>
          {error && <p className="branch-issue" role="alert">{error}</p>}
        </div>
        <footer className="branch-dialog-footer">
          <button className="button" type="button" disabled={busy} onClick={() => open({ mode: "detail", id: detail.id })}>Hủy</button>
          <button className="button primary" type="button" disabled={busy} onClick={() => {
            if (screen.mode === "delete") void mutate((signal) => branchService.remove(token, signal, detail.id), "Đã xóa chi nhánh.");
            else void mutate((signal) => branchService.status(token, signal, detail.id, !detail.isActive),
              detail.isActive ? "Đã khóa chi nhánh." : "Đã mở khóa chi nhánh.");
          }}><BusyLabel busy={busy}>{screen.mode === "delete" ? "Xác nhận xóa" : statusAction}</BusyLabel></button>
        </footer>
      </>}
    </BranchDialog>}
  </section>;
}
