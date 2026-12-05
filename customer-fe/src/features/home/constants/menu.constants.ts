import type { MenuItem } from "../types/menu.type";

export const DEFAULT_RESTAURANT_ID = "6a1fe7b8ca06f1d99c1805f3";
export const DEFAULT_BRANCH_ID = "6a252a99d0458a236146122e";
export const DEFAULT_ROOM_ID = "6a2bc8a52253e4cfef1143c5";
export const DEFAULT_TABLE_ID = "6a2baba8e4da5b49b8eae6f6";

export const DISH_IMAGE_FALLBACK = "https://i.ibb.co/dsscBGf2/Thi-t-k-ch-a-c-t-n.png";
export const PREFERRED_CATEGORY_ORDER = ["Starters", "Steaks", "Pasta", "Cocktails"];

export const CATEGORY_LABELS: Record<string, string> = {
  all: "All",
  starters: "Starters",
  starter: "Starters",
  steaks: "Steaks",
  steak: "Steaks",
  pasta: "Pasta",
  cocktails: "Cocktails",
  drinks: "Drinks",
};

export const FALLBACK_MENU_ITEMS: MenuItem[] = [
  {
    id: "ribeye-featured",
    name: "Herb-Crusted Ribeye",
    description: "Dry-aged for 28 days, served with truffle mash and seasonal charred greens.",
    price: 42,
    image: "/images/ribeye.png",
    category: "Steaks",
    tags: ["Signature", "Dry-aged"],
    ingredients: ["Ribeye", "Truffle Mash", "Charred Greens"],
    taxRate: 10,
    isFeatured: true,
    order: 1,
  },
  {
    id: "scallops",
    name: "Pan-Seared Scallops",
    description: "Hokkaido scallops, sweet pea puree, pancetta soil, and lemon-infused oil drizzle.",
    price: 18.5,
    image: "/images/scallops.png",
    category: "Starters",
    tags: ["Seafood", "Starter"],
    ingredients: ["Scallops", "Sweet Pea", "Lemon Oil"],
    taxRate: 10,
    order: 2,
  },
  {
    id: "pappardelle",
    name: "Wild Boar Pappardelle",
    description: "Hand-cut pasta, 12-hour braised ragu, pecorino toscano, and fresh herbs.",
    price: 26,
    image: "/images/pappardelle.png",
    category: "Pasta",
    tags: ["Pasta", "Slow Cooked"],
    ingredients: ["Pappardelle", "Braised Ragu", "Pecorino"],
    taxRate: 10,
    order: 3,
  },
  {
    id: "old-fashioned",
    name: "Signature Old Fashioned",
    description: "Small-batch bourbon, house-made maple bitters, and luxardo cherry.",
    price: 16,
    image: "/images/old-fashioned.png",
    category: "Cocktails",
    tags: ["Cocktail", "House"],
    ingredients: ["Bourbon", "Maple Bitters", "Cherry"],
    taxRate: 0,
    order: 4,
  },
];
