import type {
  BranchMenuFilter,
  DefaultMenuFilter,
  DefaultMenuPayload,
  TopMenuItemsQuery,
} from "./types";

export function validateImageUrls(rawUrls: readonly string[]): { urls: string[]; error?: string } {
  const cleaned: string[] = [];
  const seen = new Set<string>();

  for (const raw of rawUrls) {
    const trimmed = raw.trim();
    if (!trimmed) continue;
    try {
      const parsed = new URL(trimmed);
      if (parsed.protocol !== "http:" && parsed.protocol !== "https:") {
        return { urls: [], error: `Link ảnh phải bắt đầu bằng http:// hoặc https:// (${trimmed}).` };
      }
    } catch {
      return { urls: [], error: `Link ảnh không hợp lệ: ${trimmed}` };
    }
    if (!seen.has(trimmed)) {
      seen.add(trimmed);
      cleaned.push(trimmed);
    }
  }

  return { urls: cleaned };
}

export function validateMenuItemInput(input: {
  name: string;
  categoryId: string;
  basePrice: string | number;
  customTaxRate?: string | number | null;
  images: readonly string[];
}): { valid: boolean; errors: Record<string, string>; payload?: Omit<DefaultMenuPayload, "description" | "isVegetarian"> } {
  const errors: Record<string, string> = {};
  const trimmedName = input.name.trim();
  const trimmedCategory = input.categoryId.trim();

  if (!trimmedName) {
    errors.name = "Tên món ăn không được để trống.";
  }
  if (!trimmedCategory) {
    errors.categoryId = "Vui lòng chọn danh mục.";
  }

  const priceNum = typeof input.basePrice === "number" ? input.basePrice : Number(String(input.basePrice).trim());
  if (!Number.isFinite(priceNum) || priceNum <= 0) {
    errors.basePrice = "Giá món ăn phải là số lớn hơn 0.";
  }

  let taxValue: number | null = null;
  if (input.customTaxRate !== undefined && input.customTaxRate !== null && String(input.customTaxRate).trim() !== "") {
    const taxNum = typeof input.customTaxRate === "number"
      ? input.customTaxRate
      : Number(String(input.customTaxRate).trim());
    if (!Number.isFinite(taxNum) || taxNum < 0 || taxNum > 100) {
      errors.customTaxRate = "Thuế tùy chỉnh phải từ 0% đến 100%.";
    } else {
      taxValue = taxNum;
    }
  }

  const imageCheck = validateImageUrls(input.images);
  if (imageCheck.error) {
    errors.images = imageCheck.error;
  }

  if (Object.keys(errors).length > 0) {
    return { valid: false, errors };
  }

  return {
    valid: true,
    errors: {},
    payload: {
      name: trimmedName,
      categoryId: trimmedCategory,
      basePrice: priceNum,
      customTaxRate: taxValue,
      images: imageCheck.urls,
    },
  };
}

export function buildDefaultMenuQuery(filter: DefaultMenuFilter): string {
  const params = new URLSearchParams();
  if (filter.search?.trim()) params.set("search", filter.search.trim());
  if (filter.categoryId?.trim()) params.set("categoryId", filter.categoryId.trim());
  if (filter.isActive === "true" || filter.isActive === "false") params.set("isActive", filter.isActive);
  if (filter.isVegetarian === "true" || filter.isVegetarian === "false") params.set("isVegetarian", filter.isVegetarian);
  if (filter.page && filter.page > 0) params.set("page", String(filter.page));
  if (filter.limit && filter.limit > 0) params.set("limit", String(filter.limit));
  const qs = params.toString();
  return qs ? `?${qs}` : "";
}

export function buildBranchMenuQuery(filter: BranchMenuFilter): string {
  const params = new URLSearchParams();
  if (filter.search?.trim()) params.set("search", filter.search.trim());
  if (filter.categoryId?.trim()) params.set("categoryId", filter.categoryId.trim());
  if (filter.isVegetarian === "true" || filter.isVegetarian === "false") params.set("isVegetarian", filter.isVegetarian);
  const qs = params.toString();
  return qs ? `?${qs}` : "";
}

export function buildTopItemsQuery(query: TopMenuItemsQuery, includeBranchId = false): string {
  const params = new URLSearchParams();
  if (includeBranchId && query.branchId?.trim()) params.set("branchId", query.branchId.trim());
  if (query.from?.trim()) params.set("from", query.from.trim());
  if (query.to?.trim()) params.set("to", query.to.trim());
  if (query.period?.trim()) params.set("period", query.period.trim());
  if (query.limit && query.limit > 0) params.set("limit", String(query.limit));
  const qs = params.toString();
  return qs ? `?${qs}` : "";
}

export function formatVnd(amount: number | null | undefined): string {
  if (typeof amount !== "number" || !Number.isFinite(amount)) return "—";
  return `${Math.round(amount).toLocaleString("vi-VN")}đ`;
}
