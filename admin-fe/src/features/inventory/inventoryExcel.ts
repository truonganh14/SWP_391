import type { Data, Draft, Ingredient, Line, Supplier, Tab } from "./inventory";

export const columns = {
  ingredients: ["Tên nguyên liệu", "Đơn vị gốc", "Đơn vị mua", "Hệ số quy đổi", "Tồn tối thiểu"],
  suppliers: ["Tên nhà cung cấp", "Điện thoại", "Địa chỉ"],
  menuRecipes: ["Tên món", "Tên nguyên liệu", "Định lượng mỗi phần"],
  recipes: ["Tên nguyên liệu", "Định lượng mỗi phần"],
  opening: ["Tên nguyên liệu", "Số lượng gốc", "Đơn giá gốc (₫)"],
  receipts: ["Tên nguyên liệu", "Số lượng mua", "Đơn giá mua (₫)", "Hạn dùng"],
  wastes: ["Tên nguyên liệu", "Số lượng hủy"],
  counts: ["Tên nguyên liệu", "Số lượng thực đếm"],
  transfers: ["Tên nguyên liệu", "Số lượng gửi"],
  receive: ["Tên nguyên liệu", "Số lượng thực nhận"],
};
export type Sheet = keyof typeof columns;
export type CatalogRow = Omit<Ingredient, "id"> | Omit<Supplier, "id">;
export type Batch = { sheet: Sheet; rows: string[][]; overwrite?: boolean };
type Result = { sheet: "ingredients" | "suppliers"; records: CatalogRow[]; targets: (Ingredient | Supplier | undefined)[] } | { sheet: "lines"; lines: Line[] };

// Xác định loại mẫu Excel tương ứng với tab và trạng thái phiếu hiện tại
export function sheetFor(tab: Tab, draft: Draft): Sheet {
  if (tab === "recipes" && !draft.id) return "menuRecipes";
  if (tab === "transfers" && draft.id) return "receive";
  if (tab === "stocks" || tab === "report" || tab === "history") throw new Error("Không có mẫu nhập.");
  return tab;
}

export const hints: Record<Sheet, string> = {
  ingredients: "Hệ số quy đổi là số đơn vị gốc trong một đơn vị mua.",
  suppliers: "Để cột điện thoại ở dạng văn bản để giữ số 0 đầu.",
  opening: "Dùng đơn vị gốc. Chỉ nhập nguyên liệu chưa từng phát sinh giao dịch tại chi nhánh.",
  receipts: "Nhập số lượng và đơn giá theo đơn vị mua. Hạn dùng để trống hoặc nhập YYYY-MM-DD. Chọn nhà cung cấp trên phiếu.",
  menuRecipes: "Mỗi dòng ghi tên món, tên nguyên liệu và lượng cho một phần theo đơn vị gốc. Nhập đủ công thức của từng món.",
  recipes: "Định lượng theo đơn vị gốc cho một phần món đã chọn. Lưu sẽ thay toàn bộ công thức.",
  counts: "Giữ đủ các dòng. Để trống nếu đúng số sổ lúc bắt đầu kiểm kê. Nhập 0 nếu đã hết. Nếu sổ âm, cần nhập số đếm thực tế.",
  transfers: "Dùng đơn vị gốc. Số lượng gửi không được vượt tồn kho của chi nhánh gửi.",
  receive: "Điền đủ các nguyên liệu trên phiếu. Số thực nhận từ 0 đến số đã gửi.",
  wastes: "Dùng đơn vị gốc. Điền lý do hủy trên phiếu.",
};

// Chuyển giá trị ô Excel sang chuỗi đã cắt khoảng trắng hai đầu
const text = (v: unknown) => String(v ?? "").trim();
// Chuẩn hóa chuỗi để so khớp tên không phân biệt hoa thường và chuẩn Unicode
const key = (v: unknown) => text(v).normalize("NFC").toLowerCase();

// Kiểm tra và chuyển đổi giá trị số từ ô Excel theo giới hạn và số lẻ cho phép
function numeric(value: unknown, label: string, min: number, integer = false) {
  const raw = text(value).replace(",", ".");
  const n = Number(raw);
  const format = integer ? /^\d+$/ : /^\d+(\.\d{1,3})?$/;
  if (!format.test(raw) || n < min || n > Number.MAX_SAFE_INTEGER) {
    throw new Error(label + (integer ? " phải là số nguyên không âm." :
      " phải từ " + min + " trở lên, tối đa 3 chữ số thập phân."));
  }
  return n;
}

// Kiểm tra và chuẩn hóa hạn sử dụng từ ô Excel về định dạng YYYY-MM-DD
function expiry(value: unknown) {
  if (!text(value)) return undefined;
  if (value instanceof Date) return value.toISOString().slice(0, 10);
  const raw = text(value);
  const parsed = new Date(raw + "T00:00:00Z");
  if (!/^\d{4}-\d{2}-\d{2}$/.test(raw) || isNaN(parsed.getTime()) || parsed.toISOString().slice(0, 10) !== raw) {
    throw new Error("Hạn dùng không hợp lệ. Dùng YYYY-MM-DD.");
  }
  return raw;
}

// Chuyển một dòng Excel thành đối tượng nguyên liệu hoặc nhà cung cấp
function catalogRow(sheet: Sheet, row: unknown[]): CatalogRow {
  const name = text(row[0]);

  if (sheet === "suppliers") return { name, phone: text(row[1]), address: text(row[2]) };
  const baseUnit = text(row[1]);
  const purchaseUnit = text(row[2]);
  if (!baseUnit || !purchaseUnit) throw new Error("Thiếu đơn vị gốc hoặc đơn vị mua.");
  return { name, baseUnit, purchaseUnit,
    purchaseFactor: numeric(row[3], "Hệ số quy đổi", 0.001), minStock: numeric(row[4], "Tồn tối thiểu", 0) };
}

// Kiểm tra số lượng nhân hệ số quy đổi có giữ tối đa 3 chữ số thập phân không
export function validConversion(quantity: number, factor: number) {
  const scaled = quantity * factor * 1000;
  return Math.abs(scaled - Math.round(scaled)) <= 1e-7;
}

// Phân tích một dòng Excel thành dòng dữ liệu cho phiếu kho
function parseLine(sheet: Sheet, row: unknown[], item?: Ingredient): Line {
  if (!item) throw new Error("Chưa có nguyên liệu trong danh mục: " + text(row[0]));
  if (sheet === "counts" && !text(row[1])) return { ingredientId: item.id };
  const quantity = numeric(row[1], columns[sheet][1], sheet === "counts" || sheet === "receive" ? 0 : 0.001);
  const line: Line = { ingredientId: item.id, quantity };
  if (sheet === "receipts" || sheet === "opening") line.unitPrice = numeric(row[2], "Đơn giá", 0, true);
  if (sheet === "receipts") {
    line.expiryDate = expiry(row[3]);
    if (!validConversion(quantity, item.purchaseFactor)) throw new Error("Sau quy đổi phải có tối đa 3 chữ số thập phân.");
  }
  return line;
}

// Đối chiếu các dòng Excel nhập vào với danh sách nguyên liệu gốc của phiếu kiểm kê hoặc nhận hàng
function matchTicket(lines: Line[], draft: Draft, sheet: Sheet, items: Ingredient[]) {
  const input = new Map(lines.map(line => [line.ingredientId, line.quantity]));
  if (!draft.id || lines.length !== draft.lines.length) throw new Error("Cần nhập đúng và đủ các nguyên liệu trên phiếu.");
  return draft.lines.map(original => {
    let quantity = input.get(original.ingredientId);
    const name = items.find(i => i.id === original.ingredientId)?.name;
    if (sheet === "counts" && input.has(original.ingredientId) && quantity == null) {
      quantity = original.bookQty;
      if (quantity == null || quantity < 0) throw new Error(name + ": cần nhập số đếm thực tế.");
    }
    if (quantity == null) throw new Error("Thiếu nguyên liệu trên phiếu: " + name);
    if (sheet === "receive" && quantity > original.quantity!) throw new Error(name + ": thực nhận vượt số đã gửi.");
    return { ...original, quantity };
  });
}

// Kiểm tra hàng tiêu đề và giới hạn số dòng của tệp Excel nhập vào
function checkHeader(rows: unknown[][], sheet: Sheet) {
  const header = columns[sheet];
  if (!rows.length || header.some((s, i) => key(rows[0][i]) !== key(s)) || rows[0].slice(header.length).some(text)) {
    throw new Error("Sai mẫu. Hàng đầu cần có các cột: " + header.join(", "));
  }
  if (rows.length > 501) throw new Error("Mỗi tệp được nhập tối đa 500 dòng.");
}

export type RecipeGroup = { id: string; name: string; lines: Line[]; existing: boolean };

// Gom các dòng Excel định lượng thành nhóm công thức theo từng món ăn
export function groupRecipes(batch: Batch, data: Data) {
  const groups = new Map<string, RecipeGroup>();
  for (const [i, row] of batch.rows.entries()) {
    const prefix = "Dòng " + (i + 2) + ": ";
    const dishes = data.dishes.filter(d => key(d.name) === key(row[0]));
    if (!dishes.length) throw new Error(prefix + "Không tìm thấy món trong menu gốc.");
    if (dishes.length > 1) throw new Error(prefix + "Tên món bị trùng. Hãy nhập riêng từng món.");
    const dish = dishes[0];
    const group: RecipeGroup = groups.get(dish.id) ?? {
      id: dish.id, name: dish.name, lines: [], existing: dish.cost != null,
    };
    const item = data.items.find(it => key(it.name) === key(row[1]));
    if (!item) throw new Error(prefix + "Không tìm thấy nguyên liệu trong danh mục.");
    if (group.lines.some(line => line.ingredientId === item.id)) {
      throw new Error(prefix + "Trùng nguyên liệu trong món " + dish.name);
    }
    group.lines.push({ ingredientId: item.id, quantity: numeric(row[2], prefix + "Định lượng", 0.001) });
    groups.set(dish.id, group);
  }
  return [...groups.values()];
}

// Loại bỏ các dòng định lượng thuộc những món ăn đã lưu thành công
export function unsavedRecipes(batch: Batch, saved: RecipeGroup[]) {
  const names = new Set(saved.map(group => key(group.name)));
  return { ...batch, rows: batch.rows.filter(row => !names.has(key(row[0]))) };
}

// Kiểm tra và chuyển đổi toàn bộ bảng dữ liệu Excel thành danh sách bản ghi hoặc dòng phiếu
export function parseRows(rows: unknown[][], sheet: Sheet, data: Data, draft: Draft, overwrite = false): Result {
  checkHeader(rows, sheet);
  const byName = new Map(data.items.map(item => [key(item.name), item]));
  const catalog = sheet === "suppliers" ? data.suppliers : data.items;
  const targets: (Ingredient | Supplier | undefined)[] = [];
  const seen = new Set<string>();
  const records: CatalogRow[] = [];
  const lines: Line[] = [];
  for (let index = 1; index < rows.length; index++) {
    const row = rows[index];
    if (!row.some(text)) continue;
    const name = key(row[0]);
    try {
      if (!name) throw new Error("Thiếu tên.");
      if (row.slice(columns[sheet].length).some(text)) throw new Error("Thừa cột dữ liệu.");
      if (seen.has(name)) throw new Error("Trùng tên trong tệp: " + text(row[0]));
      seen.add(name);
      if (sheet === "ingredients" || sheet === "suppliers") {
        const matches = catalog.filter(item => key(item.name) === name);
        if (matches.length > 1) throw new Error("Nhiều bản ghi cùng tên. Hãy sửa riêng từng bản ghi.");
        const current = matches[0];
        if (current && !overwrite) throw new Error("Đã có trong danh mục. Chọn ghi đè hoặc bỏ dòng này.");
        const record = catalogRow(sheet, row);
        if (current && "baseUnit" in current && "baseUnit" in record && record.baseUnit !== current.baseUnit) {
          throw new Error("Giữ đơn vị gốc hiện tại là " + current.baseUnit + " để tránh sai số tồn kho.");
        }
        targets.push(current);
        records.push(record);
      }
      else {
        const item = byName.get(name);
        const saved = sheet === "receipts" && draft.id && draft.lines.find(l => l.ingredientId === item?.id);
        const line = parseLine(sheet, row, saved && saved.purchaseFactor && item
          ? { ...item, purchaseFactor: saved.purchaseFactor } : item);
        if ((sheet === "transfers" || sheet === "wastes") && item) {
          const available = data.stocks.rows.find(stock => stock.ingredientId === item.id)?.quantity ?? 0;
          if (available <= 0) throw new Error(item.name + (sheet === "wastes" ? ": không còn hàng để hủy." : ": không còn hàng để chuyển."));
          if (line.quantity != null && line.quantity > available) {
            throw new Error(item.name + ": chỉ còn " + available + " " + item.baseUnit + " trong kho.");
          }
        }
        lines.push(line);
      }
    } catch (error) {
      throw new Error("Dòng " + (index + 1) + ": " + (error instanceof Error ? error.message : "Dữ liệu sai."));
    }
  }
  if (!seen.size) throw new Error("Không có dữ liệu dưới hàng tiêu đề.");
  if (sheet === "ingredients" || sheet === "suppliers") return { sheet, records, targets };
  if (sheet === "counts" || sheet === "receive") return { sheet: "lines", lines: matchTicket(lines, draft, sheet, data.items) };
  return { sheet: "lines", lines };
}

// Tạo dữ liệu xem trước dạng chuỗi từ các dòng đọc được trong tệp Excel
export function previewRows(rows: unknown[][], sheet: Sheet): Batch {
  checkHeader(rows, sheet);
  const width = columns[sheet].length;
  const result: string[][] = [];
  for (const [i, row] of rows.slice(1).entries()) {
    if (!row.some(text)) continue;
    if (row.slice(width).some(text)) throw new Error("Dòng " + (i + 2) + ": Thừa cột dữ liệu.");
    const cells = columns[sheet].map((_, k) => {
      const value = row[k];
      if (sheet === "receipts" && k === 3 && value instanceof Date) return value.toISOString().slice(0, 10);
      return text(value);
    });
    result.push(cells);
  }
  if (!result.length) throw new Error("Không có dữ liệu dưới hàng tiêu đề.");
  return { sheet, rows: result };
}

// Cập nhật giá trị một ô trong bảng xem trước Excel mà không làm biến đổi mảng gốc
export function editCell(batch: Batch, row: number, col: number, value: string): Batch {
  const rows = batch.rows.slice();
  rows[row] = rows[row].slice();
  rows[row][col] = value;
  return { ...batch, rows };
}

// Kiểm tra lại toàn bộ dữ liệu đang xem trước trước khi gửi lên máy chủ
export function validateBatch(batch: Batch, data: Data, draft: Draft) {
  const empty = batch.rows.findIndex(row => !row.some(text));
  if (empty !== -1) throw new Error("Dòng " + (empty + 2) + ": Điền dữ liệu hoặc bỏ dòng trống.");
  const original = data.tickets.find(ticket => ticket.id === draft.id) ?? draft;
  return parseRows([columns[batch.sheet], ...batch.rows], batch.sheet, data, original, batch.overwrite);
}

// Trả về phần dữ liệu xem trước còn lại sau khi đã lưu được một số dòng
export function remainingRows(batch: Batch, saved: number): Batch {
  return { ...batch, rows: batch.rows.slice(saved) };
}

// Đọc tệp Excel .xlsx từ trình duyệt và tạo bảng xem trước dữ liệu nhập kho
export async function readInventory(file: File, sheet: Sheet) {
  if (!/\.xlsx$/i.test(file.name) || file.size > 5 * 1024 * 1024) throw new Error("Chọn tệp .xlsx tối đa 5 MB.");
  const { readSheet } = await import("read-excel-file/browser");
  let rows: unknown[][];
  try {
    rows = await readSheet(file);
  } catch {
    throw new Error("Không đọc được Excel. Hãy kiểm tra tệp hoặc tải lại mẫu.");
  }
  return previewRows(rows, sheet);
}
