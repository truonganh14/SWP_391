import { apiClient } from "@/services/api";
import { DISH_IMAGE_FALLBACK } from "../constants/menu.constants";
import type { MenuItem } from "../types/menu.type";

/** Dang du lieu backend tra ve (MenuItemView.java). */
interface ApiMenuItem {
  _id: string;
  name: string;
  description?: string | null;
  price: number;
  taxRate: number;
  images?: string[] | null;
  ingredients?: string[] | null;
  category?: { _id: string; name: string } | null;
  hidden: boolean;
  isSoldOut: boolean;
  quotaExhausted: boolean;
  remainingServings?: number | null;
}

/** GET /customer/menu/{restaurantId}/{branchId} - bo mon bi an va mon het suat. */
export const getMenu = async (restaurantId: string, branchId: string): Promise<MenuItem[]> => {
  const response = await apiClient.get<{ data: ApiMenuItem[] }>(`/customer/menu/${restaurantId}/${branchId}`);
  return response.data.data
    .filter((item) => !item.hidden && !item.quotaExhausted && (item.remainingServings ?? 1) > 0)
    .map((item) => ({
      id: item._id,
      name: item.name,
      description: item.description ?? "",
      price: item.price,
      taxRate: item.taxRate,
      image: item.images?.[0] || DISH_IMAGE_FALLBACK,
      ingredients: item.ingredients ?? [],
      categoryId: item.category?._id ?? "",
      category: item.category?.name ?? "",
      isSoldOut: item.isSoldOut,
    }));
};
