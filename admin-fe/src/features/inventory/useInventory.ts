import { matchesStock, stockFilters, stockStatus, type StockFilterName } from "./inventory";
import type { ExportMode } from "./inventoryExport";
import { useEffect, useState, type FormEvent } from "react";
import { useSearchParams } from "react-router-dom";
import type { AdminSession } from "@/shared/auth";
import {
  action, base, blank, ingredientPage, inventoryNames, inventoryParams, inventoryRoute, load, manageable, recipePath, request,
  type Data, type Draft, type Line, type Location, type Movement, type Report, type Tab,
} from "./inventory";
import { validConversion, groupRecipes, unsavedRecipes, type RecipeGroup, readInventory, remainingRows, sheetFor, validateBatch, type Batch } from "./inventoryExcel";

// Lấy thông báo lỗi dễ đọc từ đối tượng lỗi bắt được
const message = (error: unknown) => error instanceof Error ? error.message : "Không tải được kho.";

const lowStockEvent = "dineaura:inventory-balance";

// Theo dõi số lượng nguyên liệu cần cảnh báo tồn kho qua sự kiện cửa sổ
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

type StockFilter = { dates: string; ingredient: string; chain: boolean };

// Hook quản lý toàn bộ trạng thái, dữ liệu và thao tác nghiệp vụ của màn kho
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
  const [filter, setFilter] = useState<StockFilter>();
  const [report, setReport] = useState<Report>();
  const [history, setHistory] = useState<Movement[]>();
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(1);
  const [stockFilter, setStockFilter] = useState<StockFilterName>("Tất cả");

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
        setStockFilter(stockFilters.find(s => s === view.stockFilter) ?? "Tất cả");
        if (Number.isSafeInteger(view.page) && view.page > 0) setPage(view.page);
        const saved = view.filter;
        if ((tab === "history" || tab === "report") && typeof saved?.dates === "string"
          && /^\?from=\d{4}-\d{2}-\d{2}&to=\d{4}-\d{2}-\d{2}$/.test(saved.dates)
          && (tab === "report" || inventoryNames(data.items, data.archived).has(saved.ingredient))) {
          void loadPeriod({ dates: saved.dates, ingredient: saved.ingredient, chain: owner && saved.chain === true });
        }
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
        sessionStorage.setItem(key, JSON.stringify({ top: main?.scrollTop, search, stockFilter, page, filter }));
      } catch { /* Private browsing may disable storage. */ }
    };
    window.addEventListener("pagehide", save);
    return () => window.removeEventListener("pagehide", save);
  }, [branch, tab, session.profile.id, data, search, stockFilter, page, filter]);

  useEffect(() => {
    if (!branch) return;
    let active = true;
    load(session, branch, tab, allBranches ? locations : []).then(result => {
      if (active) setData(result);
    }).catch(e => { if (active) setError(message(e)); });
    return () => { active = false; };
  }, [branch, session, tab, version, allBranches, locations]);

  // Cập nhật bản nháp phiếu kho và xóa trạng thái xem trước Excel hiện tại
  function setDraft(next: Draft) {
    setBatch(undefined);
    updateDraft(next);
  }

  // Chuyển phạm vi xem giá vốn giữa một chi nhánh hoặc tất cả chi nhánh
  function selectScope(value: string) {
    const next = inventoryParams(params, "recipes", value === "all" ? branch : value);
    if (value === "all") next.set("scope", "all");
    else next.delete("scope");
    setError("");
    setNotice("");
    setData(undefined);
    setPage(1);
    setParams(next, { replace: true, preventScrollReset: true });
  }

  // Chuyển tab nghiệp vụ hoặc chi nhánh kho và đặt lại trạng thái tìm kiếm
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
    setStockFilter("Tất cả");
    refresh(version + 1);
  }

  // Thực thi lệnh cập nhật kho qua API và tải lại dữ liệu
  async function run(path: string, method = "POST", body?: unknown) {
    if (busy) return;
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const result = await request<Draft>(token, path, method, body);
      setDraft(tab === "counts" && path.endsWith("/stock-counts") ? result : blank());
      setNotice(tab === "counts" && path.endsWith("/cancel")
        ? "Đã xóa nháp kiểm kê. Tồn kho không thay đổi." : "Đã cập nhật kho.");
      refresh(version + 1);
    } catch (e) {
      setError(message(e));
      if (!batch && body === undefined) refresh(version + 1);
    } finally {
      setBusy(false);
    }
  }

  // Tải công thức định lượng của món ăn được chọn để chỉnh sửa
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

  // Kiểm tra dữ liệu form và gửi yêu cầu lưu danh mục hoặc phiếu kho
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
        const snapshot = data?.tickets.find(t => t.id === current.id)?.lines.find(l => l.ingredientId === line.ingredientId);
        if (item && line.quantity != null && !validConversion(line.quantity, snapshot?.purchaseFactor ?? item.purchaseFactor)) {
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

  // Lấy tham số bộ lọc từ form và gọi tải dữ liệu báo cáo hoặc thẻ kho
  function query(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const dates = "?from=" + form.get("from") + "&to=" + form.get("to");
    setPage(1);
    void loadPeriod({ dates, ingredient: String(form.get("ingredient") ?? ""), chain: form.has("chain") });
  }

  // Gọi API tải báo cáo nhập xuất tồn hoặc thẻ kho theo kỳ đã chọn
  async function loadPeriod(criteria: StockFilter) {
    const { dates, ingredient, chain } = criteria;
    setFilter(criteria);
    setBusy(true);
    setError("");
    setReport(undefined);
    setHistory(undefined);
    try {
      if (tab === "history") {
        const path = base(branch) + "/stocks/" + ingredient + "/movements";
        setHistory(await request<Movement[]>(token, path + dates));
      } else {
        const path = chain ? "" : base(branch);
        setReport(await request<Report>(token, path + "/inventory/report" + dates));
      }
    } catch (e) {
      setError(message(e));
    } finally {
      setBusy(false);
    }
  }

  // Đọc tệp Excel được tải lên và đưa vào bảng xem trước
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

  // Lưu hàng loạt công thức định lượng nhiều món ăn từ tệp Excel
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

  // Lưu hàng loạt danh mục nguyên liệu hoặc nhà cung cấp từ tệp Excel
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

  // Mở nhanh phiếu kiểm kê và ưu tiên đưa nguyên liệu đang chọn lên đầu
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
      if (e instanceof Error && e.name === "COUNT_ALREADY_OPEN") navigate("counts");
      setError(message(e));
    } finally {
      setBusy(false);
    }
  }

  // Cập nhật dữ liệu một dòng trong bản nháp phiếu kho
  function edit(index: number, patch: Partial<Line>) {
    const lines = draft.lines.slice();
    lines[index] = { ...lines[index], ...patch };
    setDraft({ ...draft, lines });
  }

  const items = data?.items ?? [];
  const names = inventoryNames(items, data?.archived);
  const balances = data?.stocks.rows ?? [];
  const alerts = balances.filter(row => stockStatus(row) !== "Đủ hàng").length;
  useEffect(() => {
    if (!data) return;
    const detail = { profileId: session.profile.id, count: alerts };
    window.dispatchEvent(new CustomEvent(lowStockEvent, { detail }));
  }, [data, alerts, session.profile.id]);
  const rows = balances.filter(row => matchesStock(row, names.get(row.ingredientId) ?? row.ingredientId, search, stockFilter));
  const total = tab === "history" ? history?.length
    : tab === "report" ? report && Object.keys(report).length
    : tab === "stocks" ? rows.length
    : tab === "ingredients" ? items.length
    : tab === "suppliers" ? data?.suppliers.length
    : tab === "recipes" ? data?.dishes.length
    : data?.tickets.length;
  const currentPage = total == null ? page : ingredientPage(total, page).page;
  useEffect(() => {
    if (data && page !== currentPage) setPage(currentPage);
  }, [data, page, currentPage]);

  // Xuất dữ liệu kho đang xem hoặc toàn chuỗi ra tệp Excel
  async function exportFile(mode: ExportMode) {
    if (busy || !data) return;
    setBusy(true);
    setError("");
    setNotice("Đang tạo tệp Excel…");
    try {
      const { exportExcel } = await import("./inventoryExport");
      const size = await exportExcel({ token, role, branch, tab, locations, data, names, stockFilter, search,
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
    history, search, setSearch, stockFilter, setStockFilter, navigate, run, chooseRecipe, submit, query, upload, edit,
    items, names, balances, alerts, rows, root, version, batch, setBatch, saveBatch, saveRecipes, groups, batchError, targets: validated?.sheet === "lines" ? undefined : validated?.targets, openAdjustment };
}

export type Inventory = ReturnType<typeof useInventory>;
