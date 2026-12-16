import type { MenuCategory, MenuItem } from "../types/menu.type";

export const sortMenuItems = (items: MenuItem[]) => (
  [...items].sort((a, b) => (a.order ?? 0) - (b.order ?? 0))
);

export const getMenuCategories = (items: MenuItem[]): MenuCategory[] => {
  const categoryMap = new Map<string, string>();
  items.forEach((item) => {
    const categoryId = item.categoryId || item.category;
    if (categoryId && item.category && !categoryMap.has(categoryId)) {
      categoryMap.set(categoryId, item.category);
    }
  });

  return [
    { id: "All", label: "All" },
    ...Array.from(categoryMap, ([id, label]) => ({ id, label })),
  ];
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
