import { MapPin, Utensils } from "lucide-react";
import { useTranslation } from "react-i18next";

import LanguageToggle from "@/components/LanguageToggle";
import { useHomeFeature } from "@/features/home/context/home-feature.context";
import { getTableLabel } from "@/features/home/utils/table.utils";

/** Dau trang: logo, ten nha hang, chi nhanh va ban dang ngoi. */
export default function Header() {
  const { t } = useTranslation();
  const { restaurant: { data }, session } = useHomeFeature();

  return (
    <header className="fixed inset-x-0 top-0 z-40 flex items-center justify-between gap-3 border-b border-border/70 bg-white px-4 py-3">
      <div className="flex min-w-0 items-center gap-2.5">
        <div className="flex h-12 w-12 shrink-0 items-center justify-center overflow-hidden rounded-xl bg-primary text-primary-foreground">
          {data.logoUrl ? <img src={data.logoUrl} alt="" className="h-full w-full object-cover" /> : <Utensils className="h-4.5 w-4.5" />}
        </div>
        <div className="min-w-0">
          <h1 className="truncate text-base font-extrabold leading-tight text-primary">{data.restaurantName || "Dineaura"}</h1>
          <p className="mt-0.5 flex items-center gap-1 text-[11px] font-semibold text-stone-500">
            <MapPin className="h-3 w-3 shrink-0" />
            <span className="truncate">{[data.branchName, getTableLabel(session.table, t)].filter(Boolean).join(" · ")}</span>
          </p>
        </div>
      </div>
      <LanguageToggle />
    </header>
  );
}
