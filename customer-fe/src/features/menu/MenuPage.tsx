// Trang Thuc don: tim mon, chon danh muc, bam "+" de them vao gio.
import { ArrowRight, Loader2, Search, ShoppingCart } from "lucide-react";
import { useTranslation } from "react-i18next";

import Header from "@/shared/Header";
import { TABS } from "@/shared/constants";
import { useGuestApp } from "@/shared/useGuestApp";
import { useGuestNavigation } from "@/shared/useGuestNavigation";
import GuestLayout from "@/shared/GuestLayout";
import { formatCurrency } from "@/shared/utils";
import MenuItemCard from "./MenuItemCard";

// Trang Thuc don: o tim mon, nut danh muc, danh sach the mon
export default function MenuPage() {
  const { t } = useTranslation();
  const { menu, cart } = useGuestApp();
  const navigateTab = useGuestNavigation();

  return (
    <GuestLayout activeTab={TABS.MENU} liftStaffButton={cart.totalCount > 0}>
      <Header />
      <main className="mt-[73px] flex flex-col gap-3.5 p-4 pb-20">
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

      {/* Gio co mon thi hien nut sang trang Gio hang de dat mon */}
      {cart.totalCount > 0 && (
        <button
          type="button"
          onClick={() => navigateTab(TABS.CART)}
          className="fixed inset-x-4 bottom-[82px] z-40 mx-auto flex h-[60px] max-w-sm items-center gap-3 rounded-2xl bg-primary pl-4 pr-2.5 text-white shadow-[0_12px_28px_rgba(162,58,4,0.35)] transition hover:bg-brand-deep active:scale-[0.98]"
        >
          <span className="relative">
            <ShoppingCart className="h-6 w-6" />
            <span className="absolute -right-2 -top-2 flex h-[18px] min-w-[18px] items-center justify-center rounded-full bg-white px-1 text-[10px] font-black text-primary">
              {cart.totalCount}
            </span>
          </span>
          <span className="ml-1 flex-1 text-left text-sm font-bold">{t("cart.viewCart")}</span>
          <span className="text-base font-extrabold">{formatCurrency(cart.totalPrice)}</span>
          <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-white/15"><ArrowRight className="h-5 w-5" /></span>
        </button>
      )}
    </GuestLayout>
  );
}
