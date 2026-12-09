import { useTranslation } from "react-i18next";

import type { HomeTab } from "../../features/home/types/menu.type";
import { TABS_LIST } from "@/constants/tab";

interface BottomNavProps {
  activeTab: HomeTab;
  setActiveTab: (tab: HomeTab) => void;
  cartCount: number;
}

export default function BottomNav({
  activeTab,
  setActiveTab,
  cartCount,
}: BottomNavProps) {
  const { t } = useTranslation();

  return (
    <nav className="fixed inset-x-0 bottom-0 z-40 mx-auto flex h-[68px] w-full items-center justify-between border-t border-border/70 bg-white/95 px-5 shadow-[0_-10px_28px_rgba(28,25,23,0.08)] backdrop-blur">
      {TABS_LIST.map((tab) => {
        const Icon = tab.icon;
        const isActive = activeTab === tab.value;
        const itemClassName = isActive
          ? "bg-primary text-primary-foreground shadow-md shadow-primary/20"
          : "text-stone-500 hover:text-stone-900";

        return (
          <button
            key={tab.id}
            type="button"
            onClick={() => setActiveTab(tab.value as HomeTab)}
            className={"relative flex min-w-24 flex-col items-center justify-center gap-1 rounded-xl px-3 py-2 transition active:scale-[0.98] " + itemClassName}
          >
            <Icon className="h-[18px] w-[18px]" strokeWidth={2.2} />
            <span className="text-[10px] font-bold leading-none">
              {t(`nav.${tab.value}`, { defaultValue: tab.label })}
            </span>

            {tab.badge && cartCount > 0 && !isActive && (
              <span className="absolute right-4 top-1 flex h-4 min-w-4 items-center justify-center rounded-full bg-primary px-1 text-[10px] font-extrabold leading-none text-primary-foreground ring-2 ring-white">
                {cartCount}
              </span>
            )}
          </button>
        );
      })}
    </nav>
  );
}
