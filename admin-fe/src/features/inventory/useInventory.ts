import { useEffect, useState, type FormEvent } from "react";
import { useSearchParams } from "react-router-dom";
import type { AdminSession } from "@/shared/auth";
import {
  action, base, blank, excel, load, manageable, recipePath, request,
  type Data, type Draft, type Line, type Location, type Movement, type Report, type Tab,
} from "./inventory";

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
  const [branch, setBranch] = useState(session.profile.branchId || "");
  const [params] = useSearchParams();
  const first = params.get("tab");
  const initial = first === "recipes" && owner ? "recipes" : first === "wastes" && role !== "STAFF" ? "wastes" : "stocks";
  const [tab, setTab] = useState<Tab>(initial);
  const [data, setData] = useState<Data>();
  const [draft, setDraft] = useState<Draft>(blank);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [busy, setBusy] = useState(false);
  const [version, refresh] = useState(0);
  const [report, setReport] = useState<Report>();
  const [history, setHistory] = useState<Movement[]>();
  const [search, setSearch] = useState("");
  const [low, setLow] = useState(false);

  useEffect(() => {
    if (!manageable(role)) return;
    let active = true;
    request<Location[]>(token, "/inventory/locations").then(list => {
      if (!active) return;
      setLocations(list);
      const requested = list.find(l => l.accessible && l.id === params.get("branch"));
      setBranch(requested?.id || list.find(l => l.accessible)?.id || "");
    }).catch(e => setError(message(e)));
    return () => { active = false; };
  }, [token, role, params]);

  useEffect(() => {
    if (!branch) return;
    let active = true;
    load(session, branch, tab).then(result => {
      if (active) setData(result);
    }).catch(e => { if (active) setError(message(e)); });
    return () => { active = false; };
  }, [branch, session, tab, version]);

  function navigate(next: Tab, id = branch) {
    setTab(next);
    setBranch(id);
    setData(undefined);
    setDraft(blank());
    setReport(undefined);
    setHistory(undefined);
    setNotice("");
    setError("");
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
      await request(token, path, method, body);
      setDraft(blank());
      setNotice("Đã cập nhật kho.");
    } catch (e) {
      setError(message(e));
    } finally {
      refresh(version + 1);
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
    const command = action(tab, branch, draft, form);
    void run(command.path, command.method, command.body);
  }

  async function query(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const dates = "?from=" + form.get("from") + "&to=" + form.get("to");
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
    if (!file || !data) return;
    setError("");
    setBusy(true);
    try {
      setDraft({ lines: await excel(file, data.items) });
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
  const root = base(branch) + "/stock-" + tab;
  return { role, owner, locations, branch, tab, data, draft, setDraft, error, notice, busy, report,
    history, search, setSearch, low, setLow, navigate, run, chooseRecipe, submit, query, upload, edit,
    items, names, balances, alerts, rows, root, version };
}

export type Inventory = ReturnType<typeof useInventory>;
