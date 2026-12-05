import { PREFERRED_CATEGORY_ORDER } from "../constants/menu.constants";
import type { MenuCategory, MenuItem } from "../types/menu.type";

export const sortMenuItems = (items: MenuItem[]) => (
  [...items].sort((a, b) => (a.order ?? 0) - (b.order ?? 0))
);

export const getFeaturedItem = (items: MenuItem[]) => (
  items.find((item) => item.isFeatured && !item.isSoldOut)
  || items.find((item) => !item.isSoldOut)
  || items.find((item) => item.isFeatured)
  || items[0]
);

export const getMenuCategories = (items: MenuItem[]): MenuCategory[] => {
  const categoryMap = new Map<string, string>();
  items.forEach((item) => {
    const categoryId = item.categoryId || item.category;
    if (categoryId && item.category && !categoryMap.has(categoryId)) {
      categoryMap.set(categoryId, item.category);
    }
  });

  const categories = Array.from(categoryMap, ([id, label]) => ({ id, label }));
  const ordered = PREFERRED_CATEGORY_ORDER
    .map((preferredCategory) => categories.find((category) => category.label === preferredCategory))
    .filter((category): category is MenuCategory => Boolean(category));
  const remaining = categories.filter((category) => !ordered.some((item) => item.id === category.id));

  return [{ id: "All", label: "All" }, ...ordered, ...remaining];
};

export const getFilteredMenuItems = (
  items: MenuItem[],
  selectedCategory: string,
) => {
  if (selectedCategory === "All") {
    return items;
  }

  return items.filter((item) => item.category === selectedCategory || item.categoryId === selectedCategory);
};
