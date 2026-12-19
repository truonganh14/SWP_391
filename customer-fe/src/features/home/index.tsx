// Trang Thuc don: tim mon, chon danh muc, bam "+" de them vao gio.
import { Loader2, Search } from "lucide-react";
import { useTranslation } from "react-i18next";

import Header from "@/components/Header";
import { TABS } from "@/constants/tab";
import MenuItemCard from "./components/MenuItemCard";
import { useHomeFeature } from "./context/home-feature.context";
import HomeShell from "./layouts/HomeShell";

export default function HomePage() {
  const { t } = useTranslation();
  const { menu } = useHomeFeature();

  return (
    <HomeShell activeTab={TABS.MENU}>
      <Header />
      <main className="mt-[73px] flex flex-col gap-3.5 p-4">
        <label className="relative block">
          <Search className="absolute left-3 top-3.5 h-4 w-4 text-stone-400" />
          <input
            value={menu.search}
            onChange={(event) => menu.setSearch(event.target.value)}
            placeholder={t("menu.searchPlaceholder")}
            className="h-11 w-full rounded-full border border-border bg-white pl-9 pr-4 text-sm outline-none focus:border-primary"
          />
        </label>

        <div className="-mx-4 flex gap-2 overflow-x-auto px-4 scrollbar-none">
          {menu.categories.map((category) => (
            <button
              key={category.id}
              type="button"
              onClick={() => menu.setSelectedCategory(category.id)}
              className={"h-9 shrink-0 rounded-full px-4 text-sm font-bold " + (menu.selectedCategory === category.id ? "bg-primary text-primary-foreground" : "bg-white text-stone-600 ring-1 ring-border/70")}
            >
              {category.label || t("common.all")}
            </button>
          ))}
        </div>

        {menu.loading && <Loader2 className="mx-auto my-16 h-8 w-8 animate-spin text-primary" />}
        {!menu.loading && menu.filteredItems.length === 0 && (
          <p className="py-16 text-center text-sm text-stone-500">{t("menu.noItems")}</p>
        )}
        {menu.filteredItems.map((item) => <MenuItemCard key={item.id} item={item} />)}
      </main>
    </HomeShell>
  );
}
