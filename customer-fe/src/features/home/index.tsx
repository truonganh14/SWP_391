import MenuView from "./components/MenuView";
import { useHomeFeature } from "./context/home-feature.context";
import { useSyncHomeSession } from "./hooks/useSyncHomeSession";
import { useCustomerSession } from "./hooks/useCustomerSession";
import HomeShell from "./layouts/HomeShell";
import { TABS } from "@/constants/tab";

export default function HomePage() {
  const routeSession = useCustomerSession();
  useSyncHomeSession(routeSession);
  const { menu, cart } = useHomeFeature();

  return (
    <HomeShell
      activeTab={TABS.MENU}
      cartCount={cart.totalCount}
      cartTotal={cart.totalPrice}
      showCartSummary
      customerSession={routeSession}
    >
      <MenuView
        table={routeSession.table}
        loading={menu.loading}
        filterLoading={menu.filterLoading}
        featuredItem={menu.featuredItem}
        items={menu.items}
        categories={menu.categories}
        selectedCategory={menu.selectedCategory}
        filteredItems={menu.filteredItems}
        filters={menu.filters}
        onSelectCategory={menu.setSelectedCategory}
        onSearchChange={menu.setSearch}
        onVegetarianChange={menu.setVegetarianFilter}
        onPriceChange={menu.setPriceFilter}
        onResetFilters={menu.resetFilters}
        onAddToCart={cart.addToCart}
      />
    </HomeShell>
  );
}
