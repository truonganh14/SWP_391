import { ClipboardList, ShoppingCart, UtensilsCrossed } from "lucide-react";

const TABS = {
  MENU: "menu",
  ORDER: "orders",
  CART: "cart",
};

const TABS_LIST = [
  {
    id: 1,
    value: TABS.MENU,
    label: "Menu",
    icon: UtensilsCrossed,
    badge: false
  },
  {
    id: 2,
    value: TABS.ORDER,
    label: "Orders",
    icon: ClipboardList,
    badge: false
  },
  {
    id: 3,
    value: TABS.CART,
    label: "Cart",
    icon: ShoppingCart,
    badge: true
  },
];

export { TABS, TABS_LIST };
