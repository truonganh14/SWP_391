export type RoomImportArea = {
  name: string;
  tables: { name: string; capacity: number }[];
};

export type RoomExcelParseResult = {
  areas: RoomImportArea[];
  errors: string[];
};

export type TableExcelParseResult = {
  tables: { name: string; capacity: number }[];
  errors: string[];
};

const MAX_FILE_SIZE = 5 * 1024 * 1024;
const MAX_AREAS = 50;
const MAX_TABLES = 500;
const MAX_TABLES_PER_AREA = 100;

function normalize(value: string) {
  return value.normalize("NFD").replace(/\p{M}/gu, "").replaceAll("đ", "d").toLocaleLowerCase("vi").trim();
}

// BR2-17, BR2-19: tên chỉ bỏ qua hoa/thường. Không bỏ dấu, vì "Sân" và "Sàn" là hai tên khác nhau.
function nameKey(value: string) {
  return value.trim().toLocaleLowerCase("vi");
}

function parseCsv(text: string): unknown[][] {
  const rows: unknown[][] = [];
  let row: string[] = [];
  let cell = "";
  let quoted = false;
  const input = text.replace(/^\uFEFF/, "");
  let commaCount = 0;
  let semicolonCount = 0;
  let firstLineQuoted = false;
  for (const character of input) {
    if (character === '"') firstLineQuoted = !firstLineQuoted;
    else if (!firstLineQuoted && character === ",") commaCount += 1;
    else if (!firstLineQuoted && character === ";") semicolonCount += 1;
    else if (character === "\n" || character === "\r") break;
  }
  const delimiter = semicolonCount > commaCount ? ";" : ",";
  for (let index = 0; index < input.length; index += 1) {
    const character = input[index];
    if (character === '"') {
      if (quoted && input[index + 1] === '"') { cell += '"'; index += 1; }
      else quoted = !quoted;
    } else if (!quoted && character === delimiter) {
      row.push(cell); cell = "";
    } else if (!quoted && (character === "\n" || character === "\r")) {
      if (character === "\r" && input[index + 1] === "\n") index += 1;
      row.push(cell); rows.push(row); row = []; cell = "";
    } else cell += character;
  }
  row.push(cell);
  if (row.some((value) => value.trim()) || rows.length === 0) rows.push(row);
  return rows;
}

function parseRows(rows: unknown[][]): RoomExcelParseResult {
  const errors: string[] = [];
  const headerIndex = rows.findIndex((row) => row.some((cell) => String(cell ?? "").trim()));
  if (headerIndex < 0) return { areas: [], errors: ["File chưa có dữ liệu."] };
  const headers = rows[headerIndex].map((cell) => normalize(String(cell ?? "")));
  const areaColumn = headers.findIndex((header) => ["ten khu vuc", "khu vuc"].includes(header));
  const tableColumn = headers.findIndex((header) => ["ten ban", "ban"].includes(header));
  const capacityColumn = headers.findIndex((header) => ["so nguoi", "suc chua", "suc chua nguoi"].includes(header));
  if ([areaColumn, tableColumn, capacityColumn].some((column) => column < 0)) {
    return { areas: [], errors: ["Cần có đủ cột: Tên khu vực, Tên bàn, Số người."] };
  }

  const areas: RoomImportArea[] = [];
  const byName = new Map<string, RoomImportArea>();
  const tableNames = new Map<string, Set<string>>();
  let currentArea = "";
  let totalTables = 0;
  for (let index = headerIndex + 1; index < rows.length; index += 1) {
    const row = rows[index];
    if (!row.some((cell) => String(cell ?? "").trim())) continue;
    const rowNumber = index + 1;
    const nameCell = String(row[areaColumn] ?? "").trim();
    if (nameCell) currentArea = nameCell;
    if (!currentArea) {
      errors.push(`Dòng ${rowNumber}: thiếu tên khu vực.`);
      continue;
    }
    const tableName = String(row[tableColumn] ?? "").trim();
    if (tableName.length > 120) errors.push("Dòng " + rowNumber + ": tên bàn không được vượt quá 120 ký tự.");
    if (currentArea.length > 120) errors.push("Dòng " + rowNumber + ": tên khu vực không được vượt quá 120 ký tự.");
    const capacityValue = row[capacityColumn];
    const capacityText = String(capacityValue ?? "").trim();
    const capacity = typeof capacityValue === "number" ? capacityValue : Number(capacityText);
    if (!tableName) errors.push(`Dòng ${rowNumber}: thiếu tên bàn.`);
    if (!capacityText || !Number.isInteger(capacity) || capacity <= 0) errors.push(`Dòng ${rowNumber}: số người phải là số nguyên lớn hơn 0.`);
    if (!tableName || !capacityText || !Number.isInteger(capacity) || capacity <= 0) continue;

    const key = nameKey(currentArea);
    let area = byName.get(key);
    if (!area) {
      area = { name: currentArea, tables: [] };
      byName.set(key, area);
      tableNames.set(key, new Set());
      areas.push(area);
    }
    const normalizedTableName = nameKey(tableName);
    const seen = tableNames.get(key)!;
    if (seen.has(normalizedTableName)) {
      errors.push(`Dòng ${rowNumber}: tên bàn “${tableName}” bị trùng trong khu vực “${currentArea}”.`);
      continue;
    }
    seen.add(normalizedTableName);
    area.tables.push({ name: tableName, capacity });
    totalTables += 1;
  }

  if (!totalTables && !errors.length) errors.push("File chưa có dòng bàn nào để nhập.");
  if (areas.length > MAX_AREAS) errors.push(`File chỉ được có tối đa ${MAX_AREAS} khu vực.`);
  if (totalTables > MAX_TABLES) errors.push(`File chỉ được có tối đa ${MAX_TABLES} bàn.`);
  for (const area of areas) {
    if (area.tables.length > MAX_TABLES_PER_AREA) errors.push(`Khu vực “${area.name}” vượt quá ${MAX_TABLES_PER_AREA} bàn.`);
  }
  return { areas, errors };
}

export async function parseRoomExcelFile(file: File): Promise<RoomExcelParseResult> {
  if (file.size > MAX_FILE_SIZE) return { areas: [], errors: ["File không được vượt quá 5 MB."] };
  const extension = file.name.toLocaleLowerCase("vi").split(".").pop();
  try {
    if (extension === "csv") return parseRows(parseCsv(await file.text()));
    if (extension !== "xlsx") return { areas: [], errors: ["Chỉ hỗ trợ file .xlsx hoặc .csv được lưu từ Excel."] };
    const { readSheet } = await import("read-excel-file/browser");
    const rows = await readSheet(file);
    return parseRows(rows as unknown[][]);
  } catch {
    return { areas: [], errors: ["Không đọc được file. Hãy kiểm tra định dạng .xlsx hoặc .csv rồi thử lại."] };
  }
}

export async function parseTableExcelFile(file: File): Promise<TableExcelParseResult> {
  if (file.size > MAX_FILE_SIZE) return { tables: [], errors: ["File không được vượt quá 5 MB."] };
  const extension = file.name.toLocaleLowerCase("vi").split(".").pop();
  try {
    let rows: unknown[][];
    if (extension === "csv") rows = parseCsv(await file.text());
    else if (extension === "xlsx") {
      const { readSheet } = await import("read-excel-file/browser");
      rows = await readSheet(file) as unknown[][];
    } else return { tables: [], errors: ["Chỉ hỗ trợ file .xlsx hoặc .csv được lưu từ Excel."] };

    const headerIndex = rows.findIndex((row) => row.some((cell) => String(cell ?? "").trim()));
    if (headerIndex < 0) return { tables: [], errors: ["File chưa có dữ liệu."] };
    const headers = rows[headerIndex].map((cell) => normalize(String(cell ?? "")));
    const tableColumn = headers.findIndex((header) => ["ten ban", "ban"].includes(header));
    const capacityColumn = headers.findIndex((header) => ["so nguoi", "suc chua", "suc chua nguoi"].includes(header));
    if (tableColumn < 0 || capacityColumn < 0) {
      return { tables: [], errors: ["Cần có đủ cột: Tên bàn, Số người."] };
    }

    const tables: { name: string; capacity: number }[] = [];
    const errors: string[] = [];
    const names = new Set<string>();
    for (let index = headerIndex + 1; index < rows.length; index += 1) {
      const row = rows[index];
      if (!row.some((cell) => String(cell ?? "").trim())) continue;
      const rowNumber = index + 1;
      const name = String(row[tableColumn] ?? "").trim();
      const capacityValue = row[capacityColumn];
      const capacityText = String(capacityValue ?? "").trim();
      const capacity = typeof capacityValue === "number" ? capacityValue : Number(capacityText);
      if (!name) errors.push("Dòng " + rowNumber + ": thiếu tên bàn.");
      else if (name.length > 120) errors.push("Dòng " + rowNumber + ": tên bàn không được vượt quá 120 ký tự.");
      if (!capacityText || !Number.isInteger(capacity) || capacity <= 0) {
        errors.push("Dòng " + rowNumber + ": số người phải là số nguyên lớn hơn 0.");
      }
      if (!name || name.length > 120 || !capacityText || !Number.isInteger(capacity) || capacity <= 0) continue;
      const normalizedName = nameKey(name);
      if (names.has(normalizedName)) {
        errors.push("Dòng " + rowNumber + ": tên bàn “" + name + "” bị trùng trong file.");
        continue;
      }
      names.add(normalizedName);
      tables.push({ name, capacity });
    }
    if (!tables.length && !errors.length) errors.push("File chưa có bàn nào để nhập.");
    if (tables.length > MAX_TABLES_PER_AREA) errors.push("Mỗi lần chỉ được nhập tối đa 100 bàn.");
    return { tables, errors };
  } catch {
    return { tables: [], errors: ["Không đọc được file. Hãy kiểm tra định dạng .xlsx hoặc .csv rồi thử lại."] };
  }
}

export function downloadRoomImportTemplate() {
  const csv = "\uFEFFTên khu vực,Tên bàn,Số người\r\nKhu vực trong nhà,Bàn 01,4\r\n,Bàn 02,2\r\nSân vườn,Bàn 01,6\r\n";
  const url = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8" }));
  const link = document.createElement("a");
  link.href = url;
  link.download = "mau-nhap-khu-vuc-ban.csv";
  link.click();
  URL.revokeObjectURL(url);
}

export function downloadTableImportTemplate() {
  const csv = "\uFEFFTên bàn,Số người\r\nBàn 01,4\r\nBàn 02,2\r\n";
  const url = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8" }));
  const link = document.createElement("a");
  link.href = url;
  link.download = "mau-nhap-ban.csv";
  link.click();
  URL.revokeObjectURL(url);
}
