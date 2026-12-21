import { ClipboardList, ShoppingCart, UtensilsCrossed } from "lucide-react";

export const DEFAULT_RESTAURANT_ID = "6a1fe7b8ca06f1d99c1805f3";
export const DEFAULT_BRANCH_ID = "6a252a99d0458a236146122e";
export const DEFAULT_ROOM_ID = "6a2bc8a52253e4cfef1143c5";
export const DEFAULT_TABLE_ID = "6a2baba8e4da5b49b8eae6f6";

export const DISH_IMAGE_FALLBACK = "https://i.ibb.co/dsscBGf2/Thi-t-k-ch-a-c-t-n.png";

/** 3 tab o thanh duoi. */
export const TABS = {
  MENU: "menu",
  ORDER: "orders",
  CART: "cart",
} as const;

export const TABS_LIST = [
  { value: TABS.MENU, icon: UtensilsCrossed },
  { value: TABS.ORDER, icon: ClipboardList },
  { value: TABS.CART, icon: ShoppingCart },
];

/** Duong dan cac trang (App.tsx khai bao trang nao ung voi duong dan nao). */
export const URL = {
  Home: "/",
  Orders: "/orders",
  Cart: "/cart",
  MenuDetail: "/menu/:itemId",

  CustomerMenu: "/customer/menu/:restaurantId/:branchId",
  CustomerMenuDetail: "/customer/menu/:restaurantId/:branchId/item/:itemId",

  NotFound: "*",
};
