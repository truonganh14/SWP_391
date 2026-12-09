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
