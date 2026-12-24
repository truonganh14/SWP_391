import { base, ticketName, date, labels, manageable, movementLabels, recipePath, request, statuses, tabs,
  type Data, type Dish, type Draft, type Location, type Movement, type Report, type Tab, type Ticket } from "./inventory";
import { matchesStock, stockStatus, type StockFilterName } from "./inventory";
import { columns } from "./inventoryExcel";
import { download, type Table, type Cell } from "./inventoryWorkbook";

export type ExportMode = "current" | "chain" | "formulas";
type Context = {
  token: string; role?: string; branch: string; tab: Tab; locations: Location[]; data: Data;
  names: Map<string, string>; stockFilter: StockFilterName; search: string; allBranches: boolean;
  report?: Report; history?: Movement[]; filter?: { dates: string; ingredient: string; chain: boolean };
};
type Stocks = Data["stocks"];
// Lấy ngày hiện tại theo múi giờ Việt Nam định dạng yyyy-MM-dd
const today = () => new Date().toLocaleDateString("sv-SE", { timeZone: "Asia/Ho_Chi_Minh" });
// Tìm tên hiển thị của chi nhánh theo id
const branchName = (ctx: Context, id: string) => ctx.locations.find(l => l.id === id)?.name ?? id;

// Gọi bất đồng bộ theo từng nhóm 4 phần tử và gộp tất cả các dòng kết quả
async function collect<T>(values: T[], read: (value: T) => Promise<Cell[][]>) {
  const rows: Cell[][] = [];
  for (let i = 0; i < values.length; i += 4) {
    const chunk = await Promise.all(values.slice(i, i + 4).map(read));
    for (const group of chunk) for (const row of group) rows.push(row);
  }
  return rows;
}

// Tạo bảng dữ liệu xuất Excel cho công thức định lượng của các món ăn
async function formulas(ctx: Context): Promise<Table> {
  const dishes = ctx.data.dishes.filter(d => d.cost != null);
  const rows = await collect(dishes, async dish => {
    const recipe = await request<Draft>(ctx.token, recipePath(dish.id));
    return recipe.lines.map(line => {
      const item = ctx.data.items.find(i => i.id === line.ingredientId);
      if (!item) throw new Error("Thiếu nguyên liệu trong công thức " + dish.name);
      return [dish.name, item.name, line.quantity];
    });
  });
  return { headers: columns.menuRecipes, rows };
}

// Tạo bảng số phần món ăn còn nấu được tại từng chi nhánh để xuất Excel
function availability(ctx: Context): Table {
  const list = ctx.data.availability;
  if (!list.length || list.some(a => !a.portions)) throw new Error("Chưa tải đủ tồn kho. Hãy làm mới trước khi xuất.");
  return {
    headers: ["Món ăn", ...list.map(a => a.location.name), "Tổng số phần"],
    rows: ctx.data.dishes.map(dish => {
      const counts = list.map(a => a.portions?.[dish.id]);
      const sum = counts.reduce<number>((total, n) => total + (n ?? 0), 0);
      return [dish.name, ...counts, dish.cost == null ? "Chưa định lượng" : counts.every(n => n != null) ? sum : "Thiếu dữ liệu"];
    }),
  };
}

// Lấy dữ liệu tồn kho của một chi nhánh từ cache hiện tại hoặc gọi API
async function stocks(ctx: Context, id: string) {
  if (id === ctx.branch) return ctx.data.stocks;
  return request<Stocks>(ctx.token, base(id) + "/stocks");
}

// Tạo bảng tồn kho đã lọc kèm giá vốn và giá trị tồn để xuất Excel
function balances(ctx: Context, stock: Stocks): Table {
  const financial = manageable(ctx.role);
  const headers = ["Nguyên liệu", "Tồn thực tế", "Tối thiểu", "Trạng thái"];
  if (financial) headers.push("Giá vốn / đơn vị (₫)", "Giá trị tồn (₫)");
  const rows: Cell[][] = [];
  for (const row of stock.rows) {
    const name = ctx.names.get(row.ingredientId) ?? row.ingredientId;
    if (!matchesStock(row, name, ctx.search, ctx.stockFilter)) continue;
    const item = ctx.data.items.find(i => i.id === row.ingredientId);
    const cells: Cell[] = [name, row.quantity, item?.minStock, stockStatus(row)];
    if (financial) cells.push(row.avgCost, row.avgCost == null ? null : Math.round(row.avgCost * row.quantity));
    rows.push(cells);
  }
  return { headers, rows };
}

// Tạo bảng giá vốn và lãi gộp các món ăn tại một chi nhánh để xuất Excel
async function costs(ctx: Context, id: string): Promise<Table> {
  const dishes = id === ctx.branch ? ctx.data.dishes :
    await request<Dish[]>(ctx.token, "/inventory/menu-costs?branchId=" + id);
  const stock = await stocks(ctx, id);
  return {
    headers: ["Món ăn", "Còn nấu được", "Giá bán (₫)", "Giá vốn (₫)", "Lãi gộp (₫)"],
    rows: dishes.map(d => [d.name, stock.portions[d.id], d.price, d.cost ?? "Chưa định lượng", d.margin]),
  };
}

// Tạo bảng chi tiết các phiếu nhập, kiểm kê hoặc chuyển kho để xuất Excel
async function tickets(ctx: Context, id: string, seen: Set<string>): Promise<Table> {
  const list = id === ctx.branch ? ctx.data.tickets :
    await request<Ticket[]>(ctx.token, base(id) + "/stock-" + ctx.tab);
  const rows: Cell[][] = [];
  const headers = ["Mã phiếu", "Ngày tạo", "Trạng thái", "Nguyên liệu"];
  if (ctx.tab === "receipts") headers.push("Nhà cung cấp", "Số lượng mua", "Đơn giá mua (₫)", "Hạn dùng");
  if (ctx.tab === "counts") headers.push("Tồn sổ", "Thực đếm", "Chênh lệch", "Lý do");
  if (ctx.tab === "transfers") headers.push("Kho gửi", "Kho nhận", "Số gửi", "Số nhận");
  for (const t of list) {
    if (seen.has(t.id)) continue;
    seen.add(t.id);
    for (const l of t.lines) {
      const name = ticketName(ctx.data, l.ingredientId, ctx.tab === "receipts", l.unit);
      const row: Cell[] = [t.id, date(t.startedAt), statuses[t.status] ?? t.status, name];
      if (ctx.tab === "receipts") row.push(ctx.data.suppliers.find(s => s.id === t.supplierId)?.name ?? t.supplierId,
        l.quantity, l.unitPrice, l.expiryDate);
      if (ctx.tab === "counts") row.push(l.bookQty, l.quantity,
        l.quantity == null || l.bookQty == null ? null : Number((l.quantity - l.bookQty).toFixed(3)), t.reason);
      if (ctx.tab === "transfers") row.push(branchName(ctx, t.branchId), branchName(ctx, t.toBranchId ?? ""), l.quantity, l.receivedQty);
      rows.push(row);
    }
  }
  return { headers, rows };
}

// Tạo bảng lịch sử biến động thẻ kho hoặc phát sinh tồn đầu, hủy hàng để xuất Excel
async function ledger(ctx: Context, id: string): Promise<Table> {
  const history = ctx.tab === "history";
  const type = ctx.tab === "opening" ? "OPENING" : "WASTE";
  const ids = history ? [ctx.filter!.ingredient] : ctx.data.items.map(i => i.id);
  const dates = history ? ctx.filter!.dates : "?from=1970-01-01&to=" + today();
  const rows = await collect(ids, async ingredient => {
    const path = base(id) + "/stocks/" + ingredient + "/movements" + dates;
    const entries = history && id === ctx.branch ? ctx.history! : await request<Movement[]>(ctx.token, path);
    return entries.filter(e => history || e.type === type).map(e => [
      date(e.createdAt), ctx.names.get(ingredient) ?? ingredient, movementLabels[e.type] ?? e.type,
      history ? e.quantity : Math.abs(e.quantity), e.unitCost, e.reason, e.refId ?? e.id,
    ]);
  });
  return { headers: ["Thời điểm", "Nguyên liệu", "Loại", "Số lượng", "Đơn giá gốc (₫)", "Lý do", "Mã tham chiếu"], rows };
}

// Tạo bảng tổng hợp báo cáo nhập xuất tồn của một chi nhánh để xuất Excel
async function summary(ctx: Context, id: string): Promise<Table> {
  const current = id === ctx.branch && !ctx.filter?.chain;
  const totals = current ? ctx.report! : await request<Report>(ctx.token, base(id) + "/inventory/report" + ctx.filter!.dates);
  const stock = await stocks(ctx, id);
  const rows = Object.entries(totals).sort((a, b) => (a[1].WASTE || 0) - (b[1].WASTE || 0)).map(([key, row]) => {
    const cost = stock.rows.find(r => r.ingredientId === key)?.avgCost;
    return [ctx.names.get(key) ?? key, ...Object.keys(movementLabels).map(k => row[k] ?? 0),
      cost, cost == null ? null : Math.round((row.end ?? 0) * cost)];
  });
  return { headers: ["Nguyên liệu", ...Object.values(movementLabels), "Giá vốn hiện tại (₫)", "Ước tính tồn cuối theo giá hiện tại (₫)"], rows };
}

// Chọn hàm tạo bảng dữ liệu xuất Excel tương ứng với tab kho đang chọn
async function branchTable(ctx: Context, id: string, seen: Set<string>) {
  switch (ctx.tab) {
    case "stocks": return balances(ctx, await stocks(ctx, id));
    case "recipes": return costs(ctx, id);
    case "opening": case "wastes": case "history": return ledger(ctx, id);
    case "report": return summary(ctx, id);
    default: return tickets(ctx, id, seen);
  }
}

// Tổng hợp bảng dữ liệu xuất Excel theo tab và chế độ xuất chi nhánh hoặc toàn chuỗi
export async function exportTable(ctx: Context, mode: ExportMode): Promise<Table> {
  if (!tabs(ctx.role).includes(ctx.tab) || (ctx.tab === "wastes" && !manageable(ctx.role))) throw new Error("Không có quyền xuất.");
  if (ctx.tab === "ingredients") return { headers: columns.ingredients,
    rows: ctx.data.items.map(i => [i.name, i.baseUnit, i.purchaseUnit, i.purchaseFactor, i.minStock]) };
  if (ctx.tab === "suppliers") return { headers: columns.suppliers,
    rows: ctx.data.suppliers.map(s => [s.name, s.phone, s.address]) };
  if (ctx.tab === "recipes" && mode === "formulas") return formulas(ctx);
  if (ctx.tab === "recipes" && ctx.allBranches && mode === "current") return availability(ctx);
  if ((ctx.tab === "history" && !ctx.history) || (ctx.tab === "report" && !ctx.report)) throw new Error("Chọn kỳ và xem dữ liệu trước khi xuất.");
  if (ctx.tab === "report" && ctx.filter?.chain && mode === "current") {
    if (ctx.role !== "OWNER") throw new Error("Không có quyền xuất toàn chuỗi.");
    const totals = Object.entries(ctx.report!).sort((a, b) => (a[1].WASTE || 0) - (b[1].WASTE || 0));
    const values = new Map<string, number>();
    const missing = new Set<string>();
    for (const location of ctx.locations.filter(l => l.accessible)) {
      const report = await request<Report>(ctx.token, base(location.id) + "/inventory/report" + ctx.filter.dates);
      const stock = await stocks(ctx, location.id);
      for (const [key, row] of Object.entries(report)) {
        const cost = stock.rows.find(r => r.ingredientId === key)?.avgCost;
        if (cost == null) missing.add(key);
        else values.set(key, (values.get(key) ?? 0) + (row.end ?? 0) * cost);
      }
    }
    return {
      headers: ["Nguyên liệu", ...Object.values(movementLabels), "Ước tính tồn cuối theo giá hiện tại (₫)"],
      rows: totals.map(([key, row]) => [ctx.names.get(key) ?? key, ...Object.keys(movementLabels).map(k => row[k] ?? 0),
        missing.has(key) || !values.has(key) ? null : Math.round(values.get(key)!)]),
    };
  }
  const chain = mode === "chain";
  if (chain && ctx.role !== "OWNER") throw new Error("Không có quyền xuất toàn chuỗi.");
  const ids = chain ? ctx.locations.filter(l => l.accessible).map(l => l.id) : [ctx.branch];
  const seen = new Set<string>();
  const result: Table = { headers: [], rows: [] };
  for (const id of ids) {
    const table = await branchTable(ctx, id, seen);
    result.headers = ["Chi nhánh", ...table.headers];
    for (const row of table.rows) result.rows.push([branchName(ctx, id), ...row]);
  }
  return result;
}

// Tạo tệp Excel theo dữ liệu kho đã chọn và kích hoạt tải về trình duyệt
export async function exportExcel(ctx: Context, mode: ExportMode) {
  const table = await exportTable(ctx, mode);
  if (!table.rows.length) throw new Error("Không có dữ liệu để xuất.");
  const shared = mode === "formulas" || ctx.tab === "ingredients" || ctx.tab === "suppliers";
  const chain = mode === "chain" || ctx.allBranches || (ctx.tab === "report" && ctx.filter?.chain);
  const scope = shared ? "Menu-chung" : chain ? "Toan-chuoi" : branchName(ctx, ctx.branch);
  const name = ctx.tab !== "recipes" ? labels[ctx.tab] : mode === "formulas" ? "Dinh-luong" :
    ctx.allBranches && mode === "current" ? "Kha-nang-phuc-vu" : "Gia-von";
  const range = ctx.tab === "history" || ctx.tab === "report" ? ctx.filter?.dates.replace("?from=", "").replace("&to=", "_") : "";
  download(table, [name, scope, range, today()].filter(Boolean).join("_"));
  return table.rows.length;
}
