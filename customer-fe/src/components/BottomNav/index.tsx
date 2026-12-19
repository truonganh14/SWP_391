import { useTranslation } from "react-i18next";

import { TABS, TABS_LIST } from "@/constants/tab";
import { useHomeFeature } from "@/features/home/context/home-feature.context";
import { useHomeNavigation } from "@/features/home/hooks/useHomeNavigation";
import type { HomeTab } from "@/features/home/types/menu.type";

/** Thanh duoi: Thuc don / Don hang / Gio hang (kem so mon trong gio). */
export default function BottomNav({ activeTab }: { activeTab: HomeTab }) {
  const { t } = useTranslation();
  const { cart } = useHomeFeature();
  const navigateTab = useHomeNavigation();

  return (
    <nav className="fixed inset-x-0 bottom-0 z-40 flex h-[68px] items-center justify-between border-t border-border/70 bg-white px-5">
      {TABS_LIST.map(({ value, icon: Icon }) => (
        <button
          key={value}
          type="button"
          onClick={() => navigateTab(value)}
          className={"relative flex min-w-24 flex-col items-center gap-1 rounded-xl px-3 py-2 " + (activeTab === value ? "bg-primary text-primary-foreground" : "text-stone-500")}
        >
          <Icon className="h-[18px] w-[18px]" />
          <span className="text-[10px] font-bold leading-none">{t("nav." + value)}</span>
          {value === TABS.CART && cart.totalCount > 0 && activeTab !== value && (
            <span className="absolute right-4 top-1 flex h-4 min-w-4 items-center justify-center rounded-full bg-primary px-1 text-[10px] font-extrabold text-primary-foreground">
              {cart.totalCount}
            </span>
          )}
        </button>
      ))}
    </nav>
  );
}
