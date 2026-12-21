import { authenticatedRequest, type AdminSession } from "@/shared/auth";

export interface Ingredient {
  id: string; name: string; baseUnit: string; purchaseUnit: string; purchaseFactor: number; minStock: number;
}
type ArchivedIngredient = Pick<Ingredient, "id" | "name" | "baseUnit" | "purchaseUnit">;

export function inventoryNames(items: Ingredient[], archived: ArchivedIngredient[] = []) {
  const names = new Map(items.map(item => [item.id, item.name + " (" + item.baseUnit + ")"]));
  for (const item of archived) names.set(item.id, item.name + " (" + item.baseUnit + ") · Đã xóa");
  return names;
}

export function ticketName(data: Data, id: string, purchase: boolean, savedUnit?: string) {
  const active = data.items.find(item => item.id === id);
  const item = active ?? data.archived?.find(entry => entry.id === id);
  if (!item) return "Nguyên liệu không còn trong danh mục · " + id;
  const unit = savedUnit || (purchase ? item.purchaseUnit : item.baseUnit);
  return item.name + " (" + unit + ")" + (active ? "" : " · Đã xóa");
}

export interface Supplier { id: string; name: string; phone: string; address: string }
export interface Location { id: string; name: string; accessible: boolean }
export interface Line {
  ingredientId: string; quantity?: number; unitPrice?: number; expiryDate?: string;
  bookQty?: number; receivedQty?: number; purchaseFactor?: number; unit?: string;
}
export interface Ticket {
  id: string; status: string; branchId: string; supplierId?: string; toBranchId?: string;
  startedAt: string; reason?: string; lines: Line[];
}
export interface Dish { id: string; name: string; price: number; cost?: number; margin?: number }
export interface Movement { refId?: string; id: string; createdAt: string; type: string; quantity: number; unitCost: number; reason?: string }
interface Stock { ingredientId: string; quantity: number; avgCost?: number; low: boolean }

export const stockFilters = ["Tất cả", "Hết hàng", "Tồn thấp", "Âm kho", "Đủ hàng"] as const;
export type StockFilterName = typeof stockFilters[number];

export function stockStatus(row: Stock) {
  if (row.quantity < 0) return "Âm kho";
  if (row.quantity === 0) return "Hết hàng";
  return row.low ? "Tồn thấp" : "Đủ hàng";
}

export function matchesStock(row: Stock, name: string, search: string, status: StockFilterName = "Tất cả") {
  return (status === "Tất cả" || stockStatus(row) === status)
    && name.toLowerCase().includes(search.trim().toLowerCase());
}
interface Stocks { rows: Stock[]; portions: Record<string, number> }
export type Report = Record<string, Record<string, number>>;
export const labels = {
  stocks: "Tồn kho", ingredients: "Nguyên liệu", suppliers: "Nhà cung cấp", recipes: "Định lượng & giá vốn",
  opening: "Tồn đầu kỳ", receipts: "Nhập hàng", wastes: "Hủy hàng", counts: "Kiểm kê",
  transfers: "Chuyển kho", report: "Báo cáo", history: "Thẻ kho",
};
export type Tab = keyof typeof labels;
export const movementLabels: Record<string, string> = {
  begin: "Tồn đầu", OPENING: "Khởi tạo", IMPORT: "Nhập", CONSUME: "Xuất cho món", RETURN: "Cộng trả", WASTE: "Hao hụt",
  ADJUST: "Điều chỉnh", TRANSFER_IN: "Nhận", TRANSFER_OUT: "Chuyển", end: "Tồn cuối",
};
export const statuses: Record<string, string> = {
  DRAFT: "Nháp", CONFIRMED: "Đã xác nhận", IN_TRANSIT: "Đang chuyển", PENDING_APPROVAL: "Chờ duyệt",
  CANCELLED: "Đã hủy", RECEIVED: "Đã nhận",
};
export const number = (n?: number) => n == null ? "—" : n.toLocaleString("vi-VN");
export const date = (s: string) => new Date(s).toLocaleString("vi-VN");
export const recipePath = (id: string) => "/default-menu-items/" + id + "/recipe";
export const base = (id: string) => "/branches/" + id;
export const manageable = (role?: string) => role === "OWNER" || role === "MANAGER";

export function tabs(role?: string) {
  const result: Tab[] = ["stocks"];
  if (role === "KDS") result.push("wastes");
  if (!manageable(role)) return result;
  if (role === "OWNER") result.push("ingredients");
  result.push("suppliers", "recipes", "opening", "receipts", "wastes", "counts", "transfers", "report", "history");
  return result;
}

export const ingredientPageSize = 10;

export function ingredientPage(total: number, requested = 1) {
  const pages = Math.max(1, Math.ceil(total / ingredientPageSize));
  const page = Math.min(pages, Math.max(1, requested));
  const start = (page - 1) * ingredientPageSize;
  return { page, pages, start, end: Math.min(start + ingredientPageSize, total), total };
}

export function inventoryRoute(params: URLSearchParams, role: string, assigned: string, locations: Location[]) {
  const tab = tabs(role).find(t => t === params.get("tab")) ?? "stocks";
  if (!manageable(role)) return { tab, branch: assigned };
  const allowed = locations.filter(location => location.accessible);
  const selected = allowed.find(location => location.id === params.get("branch"));
  return { tab, branch: selected?.id ?? allowed[0]?.id ?? "" };
}

export function inventoryParams(params: URLSearchParams, tab: Tab, branch: string) {
  const next = new URLSearchParams(params);
  next.set("tab", tab);
  if (branch) next.set("branch", branch);
  else next.delete("branch");
  return next;
}

export async function request<T>(token: string, path: string, method = "GET", body?: unknown): Promise<T> {
  const response = await authenticatedRequest("/api" + path, token, { method, body: JSON.stringify(body) });
  const json = await response.json();
  if (!response.ok) {
    const error = new Error(json.message || "Không thể cập nhật kho.");
    error.name = json.errorCode || "Error";
    throw error;
  }
  return json.data;
}

export async function load(session: AdminSession, branch: string, tab: Tab, compare: Location[] = []) {
  const token = session.accessToken;
  const root = base(branch);
  const manage = manageable(session.profile.role);
  const needsArchive = manage && ["counts", "receipts", "transfers", "history", "report"].includes(tab);
  const [items, stocks, suppliers, dishes, tickets, archived] = await Promise.all([
    request<Ingredient[]>(token, "/ingredients"),
    request<Stocks>(token, root + "/stocks"),
    manage ? request<Supplier[]>(token, "/suppliers") : [],
    tab === "recipes" ? request<Dish[]>(token, "/inventory/menu-costs?branchId=" + branch) : [],
    ["receipts", "counts", "transfers"].includes(tab) ? request<Ticket[]>(token, root + "/stock-" + tab) : [],
    needsArchive ? request<ArchivedIngredient[]>(token, "/ingredients/archived") : [],
  ]);
  const branches = compare.filter(location => location.accessible && manage && tab === "recipes");
  const availability = await Promise.all(branches.map(async location => {
    try {
      const stock = location.id === branch ? stocks : await request<Stocks>(token, base(location.id) + "/stocks");
      return { location, portions: stock.portions };
    } catch {
      return { location, portions: null };
    }
  }));
  return { items, archived, stocks, suppliers, dishes, tickets: tickets.reverse(), availability };
}

export type Data = Awaited<ReturnType<typeof load>>;
export interface Draft {
  id?: string; lines: Line[]; reason?: string; supplierId?: string; toBranchId?: string;
}
export const blank = (): Draft => ({ lines: [{ ingredientId: "" }] });

export function action(tab: Tab, branch: string, draft: Draft, form: FormData) {
  const root = base(branch);
  const suffix = draft.id ? "/" + draft.id : "";
  const body = Object.fromEntries(form.entries());
  const method = draft.id ? "PUT" : "POST";
  if (tab === "ingredients" || tab === "suppliers") return { path: "/" + tab + suffix, method, body };
  if (tab === "recipes") return { path: recipePath(draft.id!), method: "PUT", body: draft };
  if (tab === "counts" && draft.id) {
    const lines = draft.lines.map(line => ({ ...line, quantity: line.quantity ?? line.bookQty }));
    return { path: root + "/stock-counts" + suffix, method, body: { ...draft, ...body, lines } };
  }
  if (tab === "transfers" && draft.id) return { path: "/stock-transfers/" + draft.id + "/receive", method: "POST", body: draft };
  const path = tab === "opening" ? "/stocks/opening" : "/stock-" + tab;
  return { path: root + path + suffix, method, body: { ...draft, ...body } };
}
