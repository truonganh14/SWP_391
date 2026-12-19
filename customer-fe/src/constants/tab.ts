import { ClipboardList, ShoppingCart, UtensilsCrossed } from "lucide-react";

const TABS = {
  MENU: "menu",
  ORDER: "orders",
  CART: "cart",
} as const;

const TABS_LIST = [
  { value: TABS.MENU, icon: UtensilsCrossed },
  { value: TABS.ORDER, icon: ClipboardList },
  { value: TABS.CART, icon: ShoppingCart },
];

export { TABS, TABS_LIST };
