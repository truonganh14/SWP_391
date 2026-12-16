import { branchErrorMessage, branchService, days } from "@/features/branches/branch";
import type { Branch, OpeningHour } from "@/features/branches/branch";
import { uploadMenuImageToCloudinary } from "@/features/menu/cloudinaryService";
import { menuService } from "@/features/menu/menuService";
import { roomTableService } from "@/features/tables/roomTable";
import type { EmbeddedSheetImage, ParsedWorkbook } from "./xlsxParser";

export const MAX_IMPORT_FILE_SIZE_BYTES = 25 * 1024 * 1024;
export const TEMPLATE_DOWNLOAD_URL = "/templates/dineaura-restaurant-seed-template.xlsx";

export interface ImportBranchRow {
  id: string;
  rowNumber: number;
  name: string;
  address: string;
  phone: string;
  openTime: string;
  closeTime: string;
  errors: string[];
}

export interface ImportRoomTableRow {
  id: string;
  rowNumber: number;
  branchName: string;
  roomName: string;
  tableName: string;
  capacity: number;
  errors: string[];
}

export interface ImportMenuItemRow {
  id: string;
  rowNumber: number;
  categoryName: string;
  name: string;
  basePrice: number;
  description: string;
  ingredients: string[];
  tags: string[];
  isVegetarian: boolean;
  customTaxRate: number | null;
  imageUrl: string;
  embeddedImage?: EmbeddedSheetImage | null;
  pendingImageFile?: File | null;
  pendingImagePreview?: string | null;
  errors: string[];
}

export interface ImportQuotaRow {
  id: string;
  rowNumber: number;
  branchName: string;
  menuItemName: string;
  dailyQuota: number | null;
  weeklyQuota: number | null;
  monthlyQuota: number | null;
  customPrice: number | null;
  errors: string[];
}

export interface ParsedRestaurantSeed {
  branches: ImportBranchRow[];
  roomsTables: ImportRoomTableRow[];
  menuItems: ImportMenuItemRow[];
  quotas: ImportQuotaRow[];
  categories: string[];
  embeddedImagesCount: number;
  warnings: string[];
  totalErrors: number;
}

export interface ImportSummary {
  branchesCreated: number;
  branchesReused: number;
  roomsCreated: number;
  roomsReused: number;
  tablesCreated: number;
  tablesSkipped: number;
  categoriesCreated: number;
  categoriesReused: number;
  menuItemsCreated: number;
  menuItemsSkipped: number;
  quotasApplied: number;
  imagesUploaded: number;
  warnings: string[];
  failures: string[];
}

export interface ImportProgress {
  step: string;
  completed: number;
  total: number;
}

function normalizeKey(value: string): string {
  return value
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/đ/g, "d")
    .replace(/Đ/g, "D")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "_")
    .replace(/^_+|_+$/g, "");
}

function normalizeName(value: string): string {
  return value.trim().replace(/\s+/g, " ").toLowerCase();
}

interface MatchedSheet {
  rows: string[][];
  rowNumbers: number[];
  images: EmbeddedSheetImage[];
}

function findSheet(workbook: ParsedWorkbook, aliases: readonly string[]): MatchedSheet | null {
  const aliasSet = new Set(aliases.map(normalizeKey));
  for (const sheetName of workbook.sheetNames) {
    if (aliasSet.has(normalizeKey(sheetName))) {
      const rows = workbook.sheets[sheetName] ?? [];
      const rowNumbers = workbook.sheetRowNumbers?.[sheetName] ?? rows.map((_, i) => i + 1);
      const images = workbook.sheetImages?.[sheetName] ?? [];
      return { rows, rowNumbers, images };
    }
  }
  return null;
}

function findColIndex(headers: ReadonlyMap<string, number>, aliases: readonly string[]): number {
  for (const alias of aliases) {
    const idx = headers.get(normalizeKey(alias));
    if (idx != null) return idx;
  }
  return -1;
}

function embeddedImageToFile(img: EmbeddedSheetImage): File | null {
  if (typeof File === "undefined") return null;
  const copy = new Uint8Array(img.bytes.byteLength);
  copy.set(img.bytes);
  return new File([copy], img.fileName, { type: img.mimeType });
}

function indexHeaders(headerRow: readonly string[]): Map<string, number> {
  const map = new Map<string, number>();
  headerRow.forEach((cell, idx) => {
    const key = normalizeKey(cell);
    if (key && !map.has(key)) map.set(key, idx);
  });
  return map;
}

function readCol(row: readonly string[], headers: ReadonlyMap<string, number>, aliases: readonly string[]): string {
  for (const alias of aliases) {
    const idx = headers.get(normalizeKey(alias));
    if (idx != null && idx < row.length) {
      return (row[idx] ?? "").trim();
    }
  }
  return "";
}

function parseBool(value: string): boolean {
  const norm = normalizeKey(value);
  return norm === "co" || norm === "true" || norm === "1" || norm === "yes" || norm === "x";
}

function parseNumber(value: string): number {
  const cleaned = value.replace(/[₫đ\s]/gi, "").replace(/,/g, "");
  if (!cleaned) return Number.NaN;
  return Number(cleaned);
}

function splitCsvList(value: string): string[] {
  return value
    .split(/[,;|]/)
    .map((item) => item.trim())
    .filter(Boolean);
}

function isValidTime(value: string): boolean {
  return /^([01]\d|2[0-3]):[0-5]\d$/.test(value);
}

export function isValidImageUrl(value: string): boolean {
  if (!value.trim()) return true;
  return /^https?:\/\/.+/i.test(value.trim());
}

export function validateMenuItemRow(row: ImportMenuItemRow, duplicateName: boolean): string[] {
  const errors: string[] = [];
  if (!row.categoryName.trim()) errors.push("Thiếu danh mục món ăn.");
  if (!row.name.trim()) errors.push("Thiếu tên món ăn.");
  if (duplicateName) errors.push("Trùng tên món trong file.");
  if (!Number.isFinite(row.basePrice) || row.basePrice <= 0) {
    errors.push("Giá gốc phải lớn hơn 0.");
  }
  if (row.customTaxRate != null && (!Number.isFinite(row.customTaxRate) || row.customTaxRate < 0 || row.customTaxRate > 100)) {
    errors.push("Thuế suất phải từ 0 đến 100%.");
  }
  if (row.imageUrl && !isValidImageUrl(row.imageUrl)) {
    errors.push("Link ảnh phải bắt đầu bằng http:// hoặc https://.");
  }
  return errors;
}

export function parseRestaurantWorkbook(workbook: ParsedWorkbook): ParsedRestaurantSeed {
  const warnings: string[] = [];
  const branches: ImportBranchRow[] = [];
  const roomsTables: ImportRoomTableRow[] = [];
  const menuItems: ImportMenuItemRow[] = [];

  const branchSheet = findSheet(workbook, ["Chi_Nhanh", "Chi nhanh", "ChiNhanh", "Branches", "Branch"]);
  const roomSheet = findSheet(workbook, ["Phong_Ban", "Phong ban", "PhongBan", "Rooms_Tables", "Tables", "Rooms"]);
  const menuSheet = findSheet(workbook, ["Thuc_Don", "Thuc don", "ThucDon", "Menu", "Menu_Items", "Mon_An"]);
  const quotaSheet = findSheet(workbook, ["Dinh_Muc_Suat", "Dinh muc suat", "DinhMucSuat", "Dinh_Muc_Nguyen_Lieu", "Nguyen_Lieu", "Quotas", "Quota"]);

  if (!branchSheet && !roomSheet && !menuSheet && !quotaSheet) {
    warnings.push("Không tìm thấy sheet chuẩn (Chi_Nhanh, Phong_Ban, Thuc_Don, Dinh_Muc_Suat). Vui lòng dùng đúng file Excel mẫu.");
  }

  // 1. Parse branches
  const seenBranches = new Set<string>();
  if (branchSheet && branchSheet.rows.length > 1) {
    const headers = indexHeaders(branchSheet.rows[0]);
    for (let i = 1; i < branchSheet.rows.length; i++) {
      const row = branchSheet.rows[i];
      const rowNumber = branchSheet.rowNumbers[i] ?? i + 1;
      const name = readCol(row, headers, ["ten_chi_nhanh", "chi_nhanh", "name", "branch_name"]);
      const address = readCol(row, headers, ["dia_chi", "address"]);
      const phone = readCol(row, headers, ["so_dien_thoai", "dien_thoai", "phone"]);
      const openTime = readCol(row, headers, ["gio_mo_cua", "mo_cua", "open_time"]);
      const closeTime = readCol(row, headers, ["gio_dong_cua", "dong_cua", "close_time"]);
      if (!name && !address && !phone) continue;

      const errors: string[] = [];
      if (!name) errors.push("Thiếu tên chi nhánh.");
      else if (seenBranches.has(normalizeName(name))) errors.push("Trùng tên chi nhánh trong file.");
      else seenBranches.add(normalizeName(name));

      if (openTime && !isValidTime(openTime)) errors.push("Giờ mở cửa phải theo dạng HH:mm.");
      if (closeTime && !isValidTime(closeTime)) errors.push("Giờ đóng cửa phải theo dạng HH:mm.");

      branches.push({
        id: `branch-${i}`,
        rowNumber,
        name,
        address,
        phone,
        openTime,
        closeTime,
        errors,
      });
    }
  }

  // 2. Parse rooms & tables
  const seenRoomTables = new Set<string>();
  if (roomSheet && roomSheet.rows.length > 1) {
    const headers = indexHeaders(roomSheet.rows[0]);
    for (let i = 1; i < roomSheet.rows.length; i++) {
      const row = roomSheet.rows[i];
      const rowNumber = roomSheet.rowNumbers[i] ?? i + 1;
      const branchName = readCol(row, headers, ["ten_chi_nhanh", "chi_nhanh", "branch_name"]);
      const roomName = readCol(row, headers, ["ten_phong", "phong", "khu_vuc", "room_name", "room"]);
      const tableName = readCol(row, headers, ["ten_ban", "ban", "table_name", "table"]);
      const capRaw = readCol(row, headers, ["suc_chua", "so_ghe", "capacity"]);
      if (!branchName && !roomName && !tableName && !capRaw) continue;

      const capacity = parseNumber(capRaw);
      const errors: string[] = [];
      if (!branchName) errors.push("Thiếu tên chi nhánh.");
      if (!roomName) errors.push("Thiếu tên phòng / khu vực.");
      if (!tableName) errors.push("Thiếu tên bàn.");
      if (!Number.isInteger(capacity) || capacity <= 0) {
        errors.push("Sức chứa phải là số nguyên lớn hơn 0.");
      }

      const dupKey = `${normalizeName(branchName)}|${normalizeName(roomName)}|${normalizeName(tableName)}`;
      if (branchName && roomName && tableName) {
        if (seenRoomTables.has(dupKey)) errors.push("Trùng tên bàn trong cùng phòng.");
        else seenRoomTables.add(dupKey);
      }

      roomsTables.push({
        id: `rt-${i}`,
        rowNumber,
        branchName,
        roomName,
        tableName,
        capacity: Number.isFinite(capacity) ? capacity : 0,
        errors,
      });
    }
  }

  // 3. Parse menu items & categories (with embedded Excel images matched by row number)
  const seenMenuNames = new Set<string>();
  const categorySet = new Map<string, string>();
  let embeddedImagesCount = 0;

  if (menuSheet && menuSheet.rows.length > 1) {
    const headers = indexHeaders(menuSheet.rows[0]);
    const imageColIdx = findColIndex(headers, ["anh_mon_an", "anh", "hinh_anh", "image_url", "image"]);

    const imagesByRow = new Map<number, EmbeddedSheetImage>();
    for (const img of menuSheet.images) {
      const existing = imagesByRow.get(img.rowNumber);
      if (!existing || (imageColIdx >= 0 && img.colIndex === imageColIdx && existing.colIndex !== imageColIdx)) {
        imagesByRow.set(img.rowNumber, img);
      }
    }

    for (let i = 1; i < menuSheet.rows.length; i++) {
      const row = menuSheet.rows[i];
      const rowNumber = menuSheet.rowNumbers[i] ?? i + 1;
      const categoryName = readCol(row, headers, ["danh_muc", "category", "category_name", "nhom_mon"]);
      const name = readCol(row, headers, ["ten_mon", "mon_an", "name", "item_name"]);
      const priceRaw = readCol(row, headers, ["gia_goc", "gia_ban", "gia", "base_price", "price"]);
      const description = readCol(row, headers, ["mo_ta", "description"]);
      const ingredientsRaw = readCol(row, headers, ["nguyen_lieu", "ingredients"]);
      const tagsRaw = readCol(row, headers, ["tags", "the", "tag"]);
      const vegRaw = readCol(row, headers, ["mon_chay", "chay", "is_vegetarian", "vegetarian"]);
      const taxRaw = readCol(row, headers, ["thue_suat", "thue", "custom_tax_rate", "tax_rate"]);
      const imageUrl = readCol(row, headers, ["anh_mon_an", "anh", "hinh_anh", "image_url", "image"]);
      if (!categoryName && !name && !priceRaw && !description) continue;

      const basePrice = Math.round(parseNumber(priceRaw));
      const customTaxRate = taxRaw ? parseNumber(taxRaw) : null;
      const isDup = Boolean(name) && seenMenuNames.has(normalizeName(name));
      if (name) seenMenuNames.add(normalizeName(name));
      if (categoryName && !categorySet.has(normalizeName(categoryName))) {
        categorySet.set(normalizeName(categoryName), categoryName);
      }

      const embeddedImage = imagesByRow.get(rowNumber) ?? null;
      const pendingImageFile = embeddedImage ? embeddedImageToFile(embeddedImage) : null;
      if (embeddedImage) embeddedImagesCount += 1;

      const item: ImportMenuItemRow = {
        id: `menu-${i}`,
        rowNumber,
        categoryName,
        name,
        basePrice,
        description,
        ingredients: splitCsvList(ingredientsRaw),
        tags: splitCsvList(tagsRaw),
        isVegetarian: parseBool(vegRaw),
        customTaxRate: customTaxRate != null && Number.isFinite(customTaxRate) ? customTaxRate : (taxRaw ? Number.NaN : null),
        imageUrl: embeddedImage ? "" : imageUrl,
        embeddedImage,
        pendingImageFile,
        errors: [],
      };
      item.errors = validateMenuItemRow(item, isDup);
      menuItems.push(item);
    }
  }

  // 4. Parse serving quotas by branch + dish (day / week / month)
  const quotas: ImportQuotaRow[] = [];
  const seenQuotas = new Set<string>();
  if (quotaSheet && quotaSheet.rows.length > 1) {
    const headers = indexHeaders(quotaSheet.rows[0]);
    for (let i = 1; i < quotaSheet.rows.length; i++) {
      const row = quotaSheet.rows[i];
      const rowNumber = quotaSheet.rowNumbers[i] ?? i + 1;
      const branchName = readCol(row, headers, ["ten_chi_nhanh", "chi_nhanh", "branch_name"]);
      const menuItemName = readCol(row, headers, ["ten_mon", "mon_an", "menu_item", "item_name"]);
      const dailyRaw = readCol(row, headers, ["suat_ngay", "ngay", "daily_quota", "dinh_muc_ngay"]);
      const weeklyRaw = readCol(row, headers, ["suat_tuan", "tuan", "weekly_quota", "dinh_muc_tuan"]);
      const monthlyRaw = readCol(row, headers, ["suat_thang", "thang", "monthly_quota", "dinh_muc_thang"]);
      const priceRaw = readCol(row, headers, ["gia_chi_nhanh", "custom_price", "gia_ban"]);
      if (!branchName && !menuItemName && !dailyRaw && !weeklyRaw && !monthlyRaw && !priceRaw) continue;

      const parseOptInt = (raw: string): number | null => {
        if (!raw) return null;
        const n = parseNumber(raw);
        return Number.isInteger(n) && n > 0 ? n : Number.NaN;
      };
      const dailyQuota = parseOptInt(dailyRaw);
      const weeklyQuota = parseOptInt(weeklyRaw);
      const monthlyQuota = parseOptInt(monthlyRaw);
      const customPrice = priceRaw ? Math.round(parseNumber(priceRaw)) : null;

      const errors: string[] = [];
      if (!branchName) errors.push("Thiếu tên chi nhánh.");
      if (!menuItemName) errors.push("Thiếu tên món ăn.");
      if (dailyQuota != null && !Number.isFinite(dailyQuota)) errors.push("Suất ngày phải là số nguyên > 0.");
      if (weeklyQuota != null && !Number.isFinite(weeklyQuota)) errors.push("Suất tuần phải là số nguyên > 0.");
      if (monthlyQuota != null && !Number.isFinite(monthlyQuota)) errors.push("Suất tháng phải là số nguyên > 0.");
      if (customPrice != null && (!Number.isFinite(customPrice) || customPrice <= 0)) errors.push("Giá chi nhánh phải > 0.");
      if (dailyQuota != null && Number.isFinite(dailyQuota) && weeklyQuota != null && Number.isFinite(weeklyQuota) && dailyQuota > weeklyQuota) {
        errors.push("Suất ngày không được lớn hơn suất tuần.");
      }
      if (weeklyQuota != null && Number.isFinite(weeklyQuota) && monthlyQuota != null && Number.isFinite(monthlyQuota) && weeklyQuota > monthlyQuota) {
        errors.push("Suất tuần không được lớn hơn suất tháng.");
      }
      if (dailyQuota != null && Number.isFinite(dailyQuota) && monthlyQuota != null && Number.isFinite(monthlyQuota) && dailyQuota > monthlyQuota) {
        errors.push("Suất ngày không được lớn hơn suất tháng.");
      }

      const dupKey = `${normalizeName(branchName)}|${normalizeName(menuItemName)}`;
      if (branchName && menuItemName) {
        if (seenQuotas.has(dupKey)) errors.push("Trùng định mức món trong cùng chi nhánh.");
        else seenQuotas.add(dupKey);
      }

      quotas.push({
        id: `quota-${i}`,
        rowNumber,
        branchName,
        menuItemName,
        dailyQuota: dailyQuota != null && Number.isFinite(dailyQuota) ? dailyQuota : null,
        weeklyQuota: weeklyQuota != null && Number.isFinite(weeklyQuota) ? weeklyQuota : null,
        monthlyQuota: monthlyQuota != null && Number.isFinite(monthlyQuota) ? monthlyQuota : null,
        customPrice: customPrice != null && Number.isFinite(customPrice) ? customPrice : null,
        errors,
      });
    }
  }

  const totalErrors =
    branches.reduce((acc, row) => acc + row.errors.length, 0)
    + roomsTables.reduce((acc, row) => acc + row.errors.length, 0)
    + menuItems.reduce((acc, row) => acc + row.errors.length, 0)
    + quotas.reduce((acc, row) => acc + row.errors.length, 0);

  return {
    branches,
    roomsTables,
    menuItems,
    quotas,
    categories: [...categorySet.values()],
    embeddedImagesCount,
    warnings,
    totalErrors,
  };
}

function buildOpeningHours(openTime: string, closeTime: string): OpeningHour[] | undefined {
  if (!openTime || !closeTime || !isValidTime(openTime) || !isValidTime(closeTime)) return undefined;
  return days.map(([dayOfWeek]) => ({ dayOfWeek, openTime, closeTime }));
}

export async function executeRestaurantImport(params: {
  token: string;
  restaurantId?: string;
  seed: ParsedRestaurantSeed;
  fallbackToExistingBranch: boolean;
  signal: AbortSignal;
  onProgress?: (progress: ImportProgress) => void;
}): Promise<ImportSummary> {
  const { token, restaurantId, seed, fallbackToExistingBranch, signal, onProgress } = params;
  const summary: ImportSummary = {
    branchesCreated: 0,
    branchesReused: 0,
    roomsCreated: 0,
    roomsReused: 0,
    tablesCreated: 0,
    tablesSkipped: 0,
    categoriesCreated: 0,
    categoriesReused: 0,
    menuItemsCreated: 0,
    menuItemsSkipped: 0,
    quotasApplied: 0,
    imagesUploaded: 0,
    warnings: [],
    failures: [],
  };

  const totalUnits = Math.max(
    1,
    seed.branches.length + seed.roomsTables.length + seed.categories.length + seed.menuItems.length + seed.quotas.length,
  );
  let completed = 0;
  const tick = (step: string, delta = 1) => {
    completed = Math.min(totalUnits, completed + delta);
    onProgress?.({ step, completed, total: totalUnits });
  };

  // 1. Load & sync branches
  onProgress?.({ step: "Đang kiểm tra chi nhánh hiện có...", completed: 0, total: totalUnits });
  const existingBranches = (await branchService.list(token, signal)).filter((b) => {
    if (b.isDeleted === true) return false;
    if (restaurantId && b.restaurantId !== restaurantId) return false;
    return true;
  });

  const branchByKey = new Map<string, Branch<unknown>>();
  for (const b of existingBranches) {
    branchByKey.set(normalizeName(b.name), b);
  }

  for (const row of seed.branches) {
    const key = normalizeName(row.name);
    if (branchByKey.has(key)) {
      summary.branchesReused += 1;
      tick(`Tái sử dụng chi nhánh "${row.name}"`);
      continue;
    }
    try {
      const created = await branchService.create(token, signal, {
        name: row.name,
        address: row.address || undefined,
        phone: row.phone || undefined,
        openningHours: buildOpeningHours(row.openTime, row.closeTime),
      });
      branchByKey.set(key, created);
      summary.branchesCreated += 1;
      tick(`Đã tạo chi nhánh "${row.name}"`);
    } catch (failure) {
      const fallback = fallbackToExistingBranch
        ? existingBranches.find((b) => b.isActive === true) ?? [...branchByKey.values()][0]
        : undefined;
      if (fallback) {
        branchByKey.set(key, fallback);
        summary.warnings.push(
          `Không thể tạo chi nhánh "${row.name}" (${branchErrorMessage(failure)}). Đã chuyển phòng/bàn sang chi nhánh "${fallback.name}".`,
        );
      } else {
        summary.failures.push(`Chi nhánh "${row.name}" (dòng ${row.rowNumber}): ${branchErrorMessage(failure)}`);
      }
      tick(`Xử lý chi nhánh "${row.name}"`);
    }
  }

  // 2. Sync rooms & tables grouped by branch
  const rtApi = roomTableService(token, signal);
  const rowsByBranchId = new Map<string, ImportRoomTableRow[]>();
  for (const row of seed.roomsTables) {
    const targetBranch = branchByKey.get(normalizeName(row.branchName))
      ?? (fallbackToExistingBranch ? [...branchByKey.values()][0] : undefined);
    if (!targetBranch) {
      summary.failures.push(`Phòng/bàn dòng ${row.rowNumber}: không tìm thấy chi nhánh "${row.branchName}".`);
      tick(`Bỏ qua bàn "${row.tableName}"`);
      continue;
    }
    const list = rowsByBranchId.get(targetBranch.id) ?? [];
    list.push(row);
    rowsByBranchId.set(targetBranch.id, list);
  }

  for (const [branchId, rows] of rowsByBranchId.entries()) {
    const [existingRooms, existingTableGroups] = await Promise.all([
      rtApi.rooms(branchId),
      rtApi.tables(branchId),
    ]);

    const roomByName = new Map<string, string>();
    for (const room of existingRooms) {
      roomByName.set(normalizeName(room.name), room.id);
    }
    const existingTablesByRoom = new Map<string, Set<string>>();
    for (const group of existingTableGroups) {
      const set = new Set<string>();
      for (const t of group.tables) {
        if (t.isDeleted !== true) set.add(normalizeName(t.name));
      }
      existingTablesByRoom.set(group.id, set);
    }

    const countedRooms = new Set<string>();
    for (const row of rows) {
      const roomKey = normalizeName(row.roomName);
      let roomId = roomByName.get(roomKey);
      if (!roomId) {
        try {
          const createdRoom = await rtApi.createRoom(branchId, row.roomName);
          roomId = createdRoom.id;
          roomByName.set(roomKey, roomId);
          existingTablesByRoom.set(roomId, new Set());
          summary.roomsCreated += 1;
          countedRooms.add(roomKey);
        } catch (failure) {
          summary.failures.push(`Phòng "${row.roomName}" (dòng ${row.rowNumber}): ${branchErrorMessage(failure)}`);
          tick(`Lỗi tạo phòng "${row.roomName}"`);
          continue;
        }
      } else if (!countedRooms.has(roomKey)) {
        summary.roomsReused += 1;
        countedRooms.add(roomKey);
      }

      const tableSet = existingTablesByRoom.get(roomId) ?? new Set<string>();
      const tableKey = normalizeName(row.tableName);
      if (tableSet.has(tableKey)) {
        summary.tablesSkipped += 1;
        tick(`Đã có bàn "${row.tableName}"`);
        continue;
      }

      try {
        await rtApi.createTable(branchId, roomId, row.tableName, row.capacity);
        tableSet.add(tableKey);
        existingTablesByRoom.set(roomId, tableSet);
        summary.tablesCreated += 1;
        tick(`Đã tạo bàn "${row.tableName}"`);
      } catch (failure) {
        summary.failures.push(`Bàn "${row.tableName}" (dòng ${row.rowNumber}): ${branchErrorMessage(failure)}`);
        tick(`Lỗi tạo bàn "${row.tableName}"`);
      }
    }
  }

  // 3. Sync categories
  const existingCategories = await menuService.listCategories(token, signal);
  const categoryByKey = new Map<string, string>();
  for (const cat of existingCategories) {
    categoryByKey.set(normalizeName(cat.name), cat._id || cat.id || "");
  }

  for (const catName of seed.categories) {
    const key = normalizeName(catName);
    if (categoryByKey.has(key)) {
      summary.categoriesReused += 1;
      tick(`Tái sử dụng danh mục "${catName}"`);
      continue;
    }
    try {
      const created = await menuService.createCategory(token, { name: catName, isActive: true });
      categoryByKey.set(key, created._id || created.id || "");
      summary.categoriesCreated += 1;
      tick(`Đã tạo danh mục "${catName}"`);
    } catch (failure) {
      summary.failures.push(
        `Danh mục "${catName}": ${failure instanceof Error ? failure.message : "Không thể tạo danh mục."}`,
      );
      tick(`Lỗi danh mục "${catName}"`);
    }
  }

  // 4. Sync default menu items
  const existingItemByKey = new Map<string, { id: string; basePrice: number }>();
  const firstPage = await menuService.listDefaultMenuItems(token, { page: 1, limit: 100 }, signal);
  for (const item of firstPage.items) {
    existingItemByKey.set(normalizeName(item.name), { id: item._id || item.id || "", basePrice: item.basePrice });
  }
  for (let p = 2; p <= (firstPage.pagination?.totalPages ?? 1); p++) {
    const next = await menuService.listDefaultMenuItems(token, { page: p, limit: 100 }, signal);
    for (const item of next.items) {
      existingItemByKey.set(normalizeName(item.name), { id: item._id || item.id || "", basePrice: item.basePrice });
    }
  }

  for (const item of seed.menuItems) {
    const key = normalizeName(item.name);
    if (existingItemByKey.has(key)) {
      summary.menuItemsSkipped += 1;
      tick(`Bỏ qua món đã tồn tại "${item.name}"`);
      continue;
    }

    const categoryId = categoryByKey.get(normalizeName(item.categoryName));
    if (!categoryId) {
      summary.failures.push(`Món "${item.name}" (dòng ${item.rowNumber}): không tìm thấy danh mục "${item.categoryName}".`);
      tick(`Lỗi món "${item.name}"`);
      continue;
    }

    const images: string[] = [];
    if (item.pendingImageFile) {
      try {
        const uploaded = await uploadMenuImageToCloudinary(item.pendingImageFile, { signal });
        images.push(uploaded.secureUrl);
        summary.imagesUploaded += 1;
      } catch (failure) {
        summary.warnings.push(
          `Ảnh của món "${item.name}" chưa tải lên được (${failure instanceof Error ? failure.message : "lỗi upload"}); vẫn tiếp tục tạo món.`,
        );
      }
    } else if (item.imageUrl.trim()) {
      images.push(item.imageUrl.trim());
    }

    try {
      const created = await menuService.createDefaultMenuItem(token, {
        name: item.name,
        categoryId,
        basePrice: item.basePrice,
        description: item.description || undefined,
        ingredients: item.ingredients.length > 0 ? item.ingredients : undefined,
        tags: item.tags.length > 0 ? item.tags : undefined,
        isVegetarian: item.isVegetarian,
        customTaxRate: item.customTaxRate,
        images,
      });
      existingItemByKey.set(key, { id: created._id || created.id || "", basePrice: created.basePrice });
      summary.menuItemsCreated += 1;
      tick(`Đã nạp món "${item.name}"`);
    } catch (failure) {
      summary.failures.push(
        `Món "${item.name}" (dòng ${item.rowNumber}): ${failure instanceof Error ? failure.message : "Không thể tạo món."}`,
      );
      tick(`Lỗi món "${item.name}"`);
    }
  }

  // 5. Assign branch menu items & apply daily/weekly/monthly serving quotas
  const assignedByBranch = new Map<string, Set<string>>();
  for (const row of seed.quotas) {
    const targetBranch = branchByKey.get(normalizeName(row.branchName))
      ?? (fallbackToExistingBranch ? [...branchByKey.values()][0] : undefined);
    if (!targetBranch) {
      summary.failures.push(`Định mức dòng ${row.rowNumber}: không tìm thấy chi nhánh "${row.branchName}".`);
      tick(`Bỏ qua định mức "${row.menuItemName}"`);
      continue;
    }
    const itemRef = existingItemByKey.get(normalizeName(row.menuItemName));
    if (!itemRef || !itemRef.id) {
      summary.failures.push(`Định mức dòng ${row.rowNumber}: không tìm thấy món "${row.menuItemName}" trong thực đơn gốc.`);
      tick(`Bỏ qua định mức "${row.menuItemName}"`);
      continue;
    }

    let assignedSet = assignedByBranch.get(targetBranch.id);
    if (!assignedSet) {
      const currentBranchMenu = await menuService.listBranchMenu(token, targetBranch.id, {}, signal);
      assignedSet = new Set(currentBranchMenu.map((m) => m._id));
      assignedByBranch.set(targetBranch.id, assignedSet);
    }

    const effectivePrice = row.customPrice ?? itemRef.basePrice;
    try {
      if (!assignedSet.has(itemRef.id)) {
        await menuService.assignBranchMenuItem(token, targetBranch.id, itemRef.id, effectivePrice);
        assignedSet.add(itemRef.id);
      } else if (row.customPrice != null) {
        await menuService.updateBranchPrice(token, targetBranch.id, itemRef.id, row.customPrice);
      }
      await menuService.updateBranchQuota(token, targetBranch.id, itemRef.id, {
        dailyQuota: row.dailyQuota,
        weeklyQuota: row.weeklyQuota,
        monthlyQuota: row.monthlyQuota,
      });
      summary.quotasApplied += 1;
      tick(`Đã nạp định mức "${row.menuItemName}" (${targetBranch.name})`);
    } catch (failure) {
      summary.failures.push(
        `Định mức "${row.menuItemName}" tại "${targetBranch.name}" (dòng ${row.rowNumber}): ${failure instanceof Error ? failure.message : "Không thể cập nhật định mức."}`,
      );
      tick(`Lỗi định mức "${row.menuItemName}"`);
    }
  }

  return summary;
}
