import type { ExportMode } from "./inventoryExport";
import { useEffect, useState, type FormEvent } from "react";
import { useSearchParams } from "react-router-dom";
import type { AdminSession } from "@/shared/auth";
import {
  action, base, blank, ingredientPage, inventoryParams, inventoryRoute, load, manageable, recipePath, request,
  type Data, type Draft, type Line, type Location, type Movement, type Report, type Tab,
} from "./inventory";
import { validConversion, groupRecipes, unsavedRecipes, type RecipeGroup, readInventory, remainingRows, sheetFor, validateBatch, type Batch } from "./inventoryExcel";

const message = (error: unknown) => error instanceof Error ? error.message : "Không tải được kho.";

const lowStockEvent = "dineaura:inventory-balance";

export function useStockBadge(profileId?: string) {
  const [count, setCount] = useState(0);
  useEffect(() => {
    setCount(0);
    const update = (event: Event) => {
      const detail = (event as CustomEvent).detail;
      if (detail.profileId === profileId) setCount(detail.count);
    };
    window.addEventListener(lowStockEvent, update);
    return () => window.removeEventListener(lowStockEvent, update);
  }, [profileId]);
  return count;
}

export function useInventory(session: AdminSession) {
  const token = session.accessToken;
  const role = session.profile.role;
  const owner = role === "OWNER";
  const [locations, setLocations] = useState<Location[]>([]);
  const [params, setParams] = useSearchParams();
  const { branch, tab } = inventoryRoute(params, role, session.profile.branchId || "", locations);
  const allBranches = tab === "recipes" && params.get("scope") === "all";
  const [data, setData] = useState<Data>();
  const [draft, updateDraft] = useState<Draft>(blank);
  const [batch, setBatch] = useState<Batch>();
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [busy, setBusy] = useState(false);
  const [version, refresh] = useState(0);
  const [filter, setFilter] = useState<{ dates: string; ingredient: string; chain: boolean }>();
  const [report, setReport] = useState<Report>();
  const [history, setHistory] = useState<Movement[]>();
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(1);
  const [low, setLow] = useState(false);

  useEffect(() => {
    if (!manageable(role)) return;
    let active = true;
    request<Location[]>(token, "/inventory/locations").then(list => {
      if (!active) return;
      setLocations(list);
    }).catch(e => setError(message(e)));
    return () => { active = false; };
  }, [token, role]);

  useEffect(() => {
    if (branch && (tab !== params.get("tab") || branch !== params.get("branch"))) {
      setParams(inventoryParams(params, tab, branch), { replace: true, preventScrollReset: true });
    }
  }, [params, setParams, tab, branch]);

  useEffect(() => {
    if (!branch || !data) return;
    const key = "inventory-view:" + session.profile.id + ":" + branch + ":" + tab;
    const main = document.getElementById("main-content");
    const navigation = performance.getEntriesByType("navigation")[0] as PerformanceNavigationTiming | undefined;
    let frame = 0;
    try {
      const stored = sessionStorage.getItem(key);
      sessionStorage.removeItem(key);
      if (stored && navigation?.type === "reload") {
        const view = JSON.parse(stored);
        if (typeof view.search === "string") setSearch(view.search);
        setLow(view.low === true);
        if (Number.isSafeInteger(view.page) && view.page > 0) setPage(view.page);
        frame = requestAnimationFrame(() => main?.scrollTo(0, Number(view.top) || 0));
      }
    } catch { /* Storage can be disabled. The URL still identifies the selected view. */ }
    return () => cancelAnimationFrame(frame);
  }, [branch, tab, session.profile.id, data]);

  useEffect(() => {
    if (!branch || !data) return;
    const key = "inventory-view:" + session.profile.id + ":" + branch + ":" + tab;
    const main = document.getElementById("main-content");
    const save = () => {
      try {
        sessionStorage.setItem(key, JSON.stringify({ top: main?.scrollTop, search, low, page }));
      } catch { /* Private browsing may disable storage. */ }
    };
    window.addEventListener("pagehide", save);
    return () => window.removeEventListener("pagehide", save);
  }, [branch, tab, session.profile.id, data, search, low, page]);

  useEffect(() => {
    if (!branch) return;
    let active = true;
    load(session, branch, tab, allBranches ? locations : []).then(result => {
      if (active) setData(result);
    }).catch(e => { if (active) setError(message(e)); });
    return () => { active = false; };
  }, [branch, session, tab, version, allBranches, locations]);

  function setDraft(next: Draft) {
    setBatch(undefined);
    updateDraft(next);
  }

  function selectScope(value: string) {
    const next = inventoryParams(params, "recipes", value === "all" ? branch : value);
    if (value === "all") next.set("scope", "all");
    else next.delete("scope");
    setError("");
    setNotice("");
    setData(undefined);
    setParams(next, { replace: true, preventScrollReset: true });
  }

  function navigate(next: Tab, id = branch) {
    setParams(inventoryParams(params, next, id), { replace: true });
    setData(undefined);
    if (next !== "recipes" || tab !== "recipes" || id === branch) setDraft(blank());
    setFilter(undefined);
    setReport(undefined);
    setHistory(undefined);
    setNotice("");
    setError("");
    setPage(1);
    setSearch("");
    setLow(false);
    refresh(version + 1);
  }

  async function run(path: string, method = "POST", body?: unknown) {
    if (busy) return;
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const result = await request<Draft>(token, path, method, body);
      setDraft(tab === "counts" && path.endsWith("/stock-counts") ? result : blank());
      setNotice("Đã cập nhật kho.");
      refresh(version + 1);
    } catch (e) {
      setError(message(e));
      if (!batch && body === undefined) refresh(version + 1);
    } finally {
      setBusy(false);
    }
  }

  async function chooseRecipe(id: string) {
    setDraft(blank());
    if (!id) return;
    setBusy(true);
    setError("");
    try {
      const recipe = await request<Draft>(token, recipePath(id));
      setDraft({ id, lines: recipe.lines.length ? recipe.lines : blank().lines });
    } catch (e) {
      setError(message(e));
    } finally {
      setBusy(false);
    }
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    for (const field of ["name", "baseUnit", "purchaseUnit", "reason"]) {
      if (form.has(field) && !String(form.get(field)).trim()) {
        setNotice("");
        setError("Tên, đơn vị hoặc lý do không được chỉ chứa khoảng trắng.");
        return;
      }
    }
    if (batch && (!validated || validated.sheet !== "lines")) return;
    const current = validated?.sheet === "lines" ? { ...draft, lines: validated.lines } : draft;
    if (tab === "receipts" && !batch) {
      for (const line of current.lines) {
        const item = data?.items.find(row => row.id === line.ingredientId);
        if (item && line.quantity != null && !validConversion(line.quantity, item.purchaseFactor)) {
          setNotice("");
          setError(item.name + ": sau quy đổi phải có tối đa 3 chữ số thập phân.");
          return;
        }
      }
    }
    if (tab === "recipes") {
      const dish = data?.dishes.find(d => d.id === current.id);
      const change = current.lines.length ? "Thay toàn bộ định lượng" : "Gỡ định lượng";
      if (!owner || !dish || !window.confirm(change + " của " + dish.name + " cho tất cả chi nhánh?")) return;
    }
    const command = action(tab, branch, current, form);
    void run(command.path, command.method, command.body);
  }

  async function query(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const dates = "?from=" + form.get("from") + "&to=" + form.get("to");
    setFilter({ dates, ingredient: String(form.get("ingredient") ?? ""), chain: form.has("chain") });
    setBusy(true);
    setError("");
    setReport(undefined);
    setHistory(undefined);
    try {
      if (tab === "history") {
        const path = base(branch) + "/stocks/" + form.get("ingredient") + "/movements";
        setHistory(await request<Movement[]>(token, path + dates));
      } else {
        const path = form.has("chain") ? "" : base(branch);
        setReport(await request<Report>(token, path + "/inventory/report" + dates));
      }
    } catch (e) {
      setError(message(e));
    } finally {
      setBusy(false);
    }
  }

  async function upload(file?: File) {
    if (!file || !data || busy) return;
    setError("");
    setNotice("");
    setBusy(true);
    try {
      setBatch(await readInventory(file, sheetFor(tab, draft)));
    } catch (e) {
      setError(message(e));
    } finally {
      setBusy(false);
    }
  }

  let validated: ReturnType<typeof validateBatch> | undefined;
  let groups: RecipeGroup[] = [];
  let batchError = "";
  if (batch && data) {
    try {
      if (batch.sheet === "menuRecipes") groups = groupRecipes(batch, data);
      else validated = validateBatch(batch, data, draft);
    } catch (e) {
      batchError = message(e);
    }
  }

  async function saveRecipes() {
    if (!owner || busy || tab !== "recipes" || batch?.sheet !== "menuRecipes" || !groups.length) return;
    const count = groups.filter(group => group.existing).length;
    if (!window.confirm("Lưu " + groups.length + " món cho tất cả chi nhánh? Toàn bộ công thức của "
      + count + " món đã có định lượng sẽ bị thay thế. Các món ngoài tệp giữ nguyên.")) return;
    setBusy(true);
    setError("");
    setNotice("");
    let saved = 0;
    try {
      for (const group of groups) {
        await request(token, recipePath(group.id), "PUT", { lines: group.lines });
        saved++;
      }
      setBatch(undefined);
      setNotice("Đã lưu định lượng " + saved + " món cho tất cả chi nhánh.");
    } catch (error) {
      setBatch(unsavedRecipes(batch, groups.slice(0, saved)));
      setError("Đã lưu " + saved + "/" + groups.length + " món. Dừng tại " + groups[saved].name + ". " + message(error));
    } finally {
      setBusy(false);
      refresh(version + 1);
    }
  }

  async function saveBatch() {
    if (!owner || busy || !batch || !validated || validated.sheet === "lines" || validated.sheet !== tab) return;
    const records = validated.records;
    setBusy(true);
    setNotice("");
    setError("");
    let saved = 0;
    try {
      for (const record of records) {
        const target = validated.targets[saved];
        const path = "/" + batch.sheet + (target ? "/" + target.id : "");
        await request(token, path, target ? "PUT" : "POST", record);
        saved++;
      }
      setBatch(undefined);
      setNotice("Đã lưu " + saved + " dòng từ Excel.");
    } catch (e) {
      setBatch(remainingRows(batch, saved));
      setError("Đã lưu " + saved + "/" + records.length + " dòng. Dừng tại " + records[saved].name +
        ". " + message(e) + " Các dòng chưa lưu vẫn ở bảng bên dưới.");
    } finally {
      refresh(version + 1);
      setBusy(false);
    }
  }

  async function openAdjustment(id: string) {
    if (!manageable(role) || busy) return;
    setBusy(true);
    setError("");
    try {
      const ticket = await request<Draft>(token, base(branch) + "/stock-counts", "POST");
      const lines = ticket.lines.map(line => ({
        ...line, quantity: line.ingredientId === id || (line.bookQty ?? 0) < 0 ? undefined : line.bookQty,
      }));
      lines.sort((a, b) => Number(b.ingredientId === id) - Number(a.ingredientId === id));
      navigate("counts");
      setDraft({ ...ticket, lines, reason: "Kiểm kê từ màn hình tồn kho" });
      setNotice("Nhập số thực tế ở dòng đầu. Các dòng khác điền theo tồn sổ nếu không âm. Kiểm tra trước khi lưu và gửi kiểm kê.");
    } catch (e) {
      setError(message(e));
    } finally {
      setBusy(false);
    }
  }

  function edit(index: number, patch: Partial<Line>) {
    const lines = draft.lines.slice();
    lines[index] = { ...lines[index], ...patch };
    setDraft({ ...draft, lines });
  }

  const items = data?.items ?? [];
  const names = new Map(items.map(i => [i.id, i.name + " (" + i.baseUnit + ")"]));
  const balances = data?.stocks.rows ?? [];
  const alerts = balances.filter(row => row.low).length;
  useEffect(() => {
    if (!data) return;
    const detail = { profileId: session.profile.id, count: alerts };
    window.dispatchEvent(new CustomEvent(lowStockEvent, { detail }));
  }, [data, alerts, session.profile.id]);
  const rows = balances.filter(row => (!low || row.low) &&
    names.get(row.ingredientId)?.toLowerCase().includes(search.trim().toLowerCase()));
  const total = tab === "stocks" ? rows.length : items.length;
  const currentPage = ingredientPage(total, page).page;
  useEffect(() => {
    if (data && page !== currentPage) setPage(currentPage);
  }, [data, page, currentPage]);

  async function exportFile(mode: ExportMode) {
    if (busy || !data) return;
    setBusy(true);
    setError("");
    setNotice("Đang tạo tệp Excel…");
    try {
      const { exportExcel } = await import("./inventoryExport");
      const size = await exportExcel({ token, role, branch, tab, locations, data, names, low, search,
        allBranches, report, history, filter }, mode);
      setNotice("Đã xuất " + size + " dòng dữ liệu đã lưu.");
    } catch (error) {
      setNotice("");
      setError(message(error));
    } finally {
      setBusy(false);
    }
  }

  const root = base(branch) + "/stock-" + tab;
  return { page, setPage, exportFile, filter, role, owner, locations, branch, allBranches, selectScope, tab, data, draft, setDraft, error, notice, busy, report,
    history, search, setSearch, low, setLow, navigate, run, chooseRecipe, submit, query, upload, edit,
    items, names, balances, alerts, rows, root, version, batch, setBatch, saveBatch, saveRecipes, groups, batchError, targets: validated?.sheet === "lines" ? undefined : validated?.targets, openAdjustment };
}

export type Inventory = ReturnType<typeof useInventory>;
