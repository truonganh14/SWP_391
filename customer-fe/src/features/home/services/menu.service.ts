import { apiClient } from "@/services/api";
import { CATEGORY_LABELS, DISH_IMAGE_FALLBACK, FALLBACK_MENU_ITEMS } from "../constants/menu.constants";
import type { MenuFilters, MenuItem } from "../types/menu.type";

interface MenuApiItem {
  _id?: string;
  id?: string;
  itemId?: string;
  name?: string;
  title?: string;
  menuItemName?: string;
  label?: string;
  description?: string;
  price?: number | string;
  basePrice?: number | string;
  effectivePrice?: number | string;
  image?: string;
  images?: string[];
  imageUrl?: string;
  thumbnail?: string;
  category?: string | { _id?: string; id?: string; name?: string; title?: string };
  categoryId?: string;
  categoryName?: string;
  isVegetarian?: boolean;
  tags?: string[];
  ingredients?: string[];
  taxRate?: number | string;
  hidden?: boolean;
  effectiveHidden?: boolean;
  isSoldOut?: boolean | string;
  soldOut?: boolean | string;
  isOutOfStock?: boolean | string;
  isFeatured?: boolean;
  featured?: boolean;
  order?: number;
}

interface MenuApiEnvelope {
  data?: { items?: MenuApiItem[] } | MenuApiItem[];
  items?: MenuApiItem[];
}

interface AiSuggestEnvelope {
  message?: string;
  data?: unknown;
  items?: unknown;
  suggestions?: unknown;
  dishes?: unknown;
  menuItems?: unknown;
  result?: unknown;
}

export interface AiSuggestionResult {
  message: string;
  items: MenuItem[];
}

const toText = (...values: unknown[]) => {
  for (const value of values) {
    if (typeof value === "string" && value.trim()) return value.trim();
  }
  return "";
};

const toNumber = (value: unknown) => {
  if (typeof value === "number") return value;
  if (typeof value === "string") {
    const parsed = Number(value);
    return Number.isFinite(parsed) ? parsed : 0;
  }
  return 0;
};

const toSoldOut = (...values: unknown[]) => (
  values.some((value) => (
    value === true ||
    String(value ?? "").toLowerCase() === "true"
  ))
);

const toCategory = (value: MenuApiItem["category"], fallback?: string) => {
  const raw = typeof value === "object" && value !== null
    ? toText(value.name, value.title)
    : toText(value, fallback);
  const key = raw.toLowerCase();

  return CATEGORY_LABELS[key] ?? raw ?? "Starters";
};

const extractItems = (payload: MenuApiEnvelope | MenuApiItem[]) => {
  if (Array.isArray(payload)) return payload;
  if (Array.isArray(payload.data)) return payload.data;
  if (Array.isArray(payload.data?.items)) return payload.data.items;
  if (Array.isArray(payload.items)) return payload.items;
  return [];
};

const extractSuggestionMessage = (payload: unknown) => {
  if (!payload || typeof payload !== "object") return "";
  return toText((payload as AiSuggestEnvelope).message);
};

const extractSuggestionCandidates = (payload: unknown): unknown[] => {
  if (Array.isArray(payload)) return payload;
  if (!payload || typeof payload !== "object") return [];

  const record = payload as Record<string, unknown>;
  const candidateKeys = ["items", "suggestions", "dishes", "menuItems", "result", "data"];

  for (const key of candidateKeys) {
    const value = record[key];
    const candidates = extractSuggestionCandidates(value);
    if (candidates.length > 0) return candidates;
  }

  return [];
};

const findExistingMenuItem = (items: MenuItem[], ...values: unknown[]) => {
  const lookup = values
    .map((value) => toText(value).toLowerCase())
    .find(Boolean);

  if (!lookup) return undefined;

  return items.find((item) => (
    item.id.toLowerCase() === lookup ||
    item.name.toLowerCase() === lookup
  ));
};

const hasMenuItemShape = (value: Record<string, unknown>) => (
  Boolean(toText(value.name, value.title, value.menuItemName, value.label)) ||
  value.price !== undefined ||
  value.basePrice !== undefined ||
  value.description !== undefined ||
  value.category !== undefined ||
  value.image !== undefined ||
  value.imageUrl !== undefined ||
  value.thumbnail !== undefined
);

const normalizeSuggestionCandidate = (
  candidate: unknown,
  index: number,
  currentMenuItems: MenuItem[],
): MenuItem | null => {
  if (typeof candidate === "string") {
    const matched = findExistingMenuItem(currentMenuItems, candidate);
    return matched && !matched.isSoldOut ? matched : null;
  }

  if (!candidate || typeof candidate !== "object") return null;

  const record = candidate as Record<string, unknown>;
  if (record.hidden === true || record.effectiveHidden === true) return null;
  if (toSoldOut(record.isSoldOut, record.soldOut, record.isOutOfStock)) return null;

  const nestedItem = record.menuItem ?? record.item ?? record.dish;
  if (nestedItem && typeof nestedItem === "object") {
    return normalizeSuggestionCandidate(nestedItem, index, currentMenuItems);
  }

  const existingItem = findExistingMenuItem(
    currentMenuItems,
    record.menuItemId,
    record.itemId,
    record.id,
    record._id,
    record.name,
    record.title,
    record.menuItemName,
    record.label,
  );
  if (existingItem) {
    return existingItem.isSoldOut ? null : existingItem;
  }

  if (!hasMenuItemShape(record)) return null;

  const normalized = normalizeMenuItem(record as MenuApiItem, index);
  return normalized.isSoldOut ? null : normalized;
};

const normalizeMenuItem = (item: MenuApiItem, index: number): MenuItem => {
  const category = toCategory(item.category, item.categoryName);
  const categoryId = typeof item.category === "object" && item.category !== null
    ? toText(item.category._id, item.category.id, item.categoryId)
    : toText(item.categoryId);

  return {
    id: toText(item.id, item._id, item.itemId) || "menu-item-" + index,
    name: toText(item.name, item.title, item.menuItemName, item.label) || FALLBACK_MENU_ITEMS[index]?.name || "Chef Special",
    description: toText(item.description) || FALLBACK_MENU_ITEMS[index]?.description || "A freshly prepared signature dish from our kitchen.",
    price: toNumber(item.effectivePrice ?? item.price ?? item.basePrice),
    image: toText(item.image, item.imageUrl, item.thumbnail, item.images?.[0]) || DISH_IMAGE_FALLBACK,
    category,
    categoryId,
    isVegetarian: item.isVegetarian,
    tags: Array.isArray(item.tags) ? item.tags.filter(Boolean) : [],
    ingredients: Array.isArray(item.ingredients) ? item.ingredients.filter(Boolean) : [],
    taxRate: toNumber(item.taxRate),
    isFeatured: Boolean(item.isFeatured ?? item.featured),
    isSoldOut: toSoldOut(item.isSoldOut, item.soldOut, item.isOutOfStock),
    order: item.order ?? index + 1,
  };
};

const toQueryParams = (filters?: MenuFilters) => {
  if (!filters) return undefined;

  const params: Record<string, string> = {};
  if (filters.search.trim()) params.search = filters.search.trim();
  if (filters.categoryId) params.categoryId = filters.categoryId;
  if (filters.isVegetarian !== null) params.isVegetarian = String(filters.isVegetarian);
  if (filters.minPrice) params.minPrice = filters.minPrice;
  if (filters.maxPrice) params.maxPrice = filters.maxPrice;
  return params;
};

export const getMenu = async (
  restaurantId: string,
  branchId: string,
  filters?: MenuFilters,
): Promise<MenuItem[]> => {
  try {
    const response = await apiClient.get<MenuApiEnvelope | MenuApiItem[]>(
      `/customer/menu/${restaurantId}/${branchId}`,
      { params: toQueryParams(filters) },
    );
    const items = extractItems(response.data)
      .filter((item) => !item.hidden && !item.effectiveHidden)
      .map(normalizeMenuItem);

    if (filters) return items;
    return items.length > 0 ? items : FALLBACK_MENU_ITEMS;
  } catch (error) {
    console.warn("Failed to fetch menu from API", error);
    return filters ? [] : FALLBACK_MENU_ITEMS;
  }
};

export const suggestMenu = async (
  restaurantId: string,
  branchId: string,
  prompt: string,
  currentMenuItems: MenuItem[] = [],
): Promise<AiSuggestionResult> => {
  const response = await apiClient.post<unknown>("/customer/ai/suggest/", {
    restaurantId,
    branchId,
    prompt,
  });

  const uniqueItems = new Map<string, MenuItem>();
  extractSuggestionCandidates(response.data).forEach((candidate, index) => {
    const item = normalizeSuggestionCandidate(candidate, index, currentMenuItems);
    if (item && !uniqueItems.has(item.id)) {
      uniqueItems.set(item.id, item);
    }
  });

  return {
    message: extractSuggestionMessage(response.data),
    items: Array.from(uniqueItems.values()),
  };
};
