import { apiClient } from "@/services/api";
import { DISH_IMAGE_FALLBACK } from "../constants/menu.constants";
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
  quotaExhausted?: boolean;
  remainingServings?: number | null;
  isSoldOut?: boolean | string;
  soldOut?: boolean | string;
  isOutOfStock?: boolean | string;
  order?: number;
}

interface MenuApiEnvelope {
  data?: { items?: MenuApiItem[] } | MenuApiItem[];
  items?: MenuApiItem[];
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
  return raw;
};

const extractItems = (payload: MenuApiEnvelope | MenuApiItem[]) => {
  if (Array.isArray(payload)) return payload;
  if (Array.isArray(payload.data)) return payload.data;
  if (Array.isArray(payload.data?.items)) return payload.data.items;
  if (Array.isArray(payload.items)) return payload.items;
  return [];
};

const normalizeMenuItem = (item: MenuApiItem, index: number): MenuItem => {
  const category = toCategory(item.category, item.categoryName);
  const categoryId = typeof item.category === "object" && item.category !== null
    ? toText(item.category._id, item.category.id, item.categoryId)
    : toText(item.categoryId);

  return {
    id: toText(item.id, item._id, item.itemId),
    name: toText(item.name, item.title, item.menuItemName, item.label),
    description: toText(item.description),
    price: toNumber(item.effectivePrice ?? item.price ?? item.basePrice),
    image: toText(item.image, item.imageUrl, item.thumbnail, item.images?.[0]) || DISH_IMAGE_FALLBACK,
    category,
    categoryId,
    isVegetarian: item.isVegetarian,
    tags: Array.isArray(item.tags) ? item.tags.filter(Boolean) : [],
    ingredients: Array.isArray(item.ingredients) ? item.ingredients.filter(Boolean) : [],
    taxRate: toNumber(item.taxRate),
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
      .filter((item) => !item.hidden && !item.effectiveHidden
        && !item.quotaExhausted && (item.remainingServings == null || item.remainingServings > 0)
        && toText(item.id, item._id, item.itemId)
        && toText(item.name, item.title, item.menuItemName, item.label))
      .map(normalizeMenuItem);

    return items;
  } catch {
    console.warn("Failed to fetch menu from API.");
    return [];
  }
};
