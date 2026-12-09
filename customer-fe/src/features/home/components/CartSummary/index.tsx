import { useTranslation } from "react-i18next";

import { formatCurrency } from "../../utils/order.utils";
import { ArrowRight } from "lucide-react";

interface CartSummaryProps {
  totalCount: number;
  totalPrice: number;
  onViewCart: () => void;
}

export default function CartSummary({
  totalCount,
  totalPrice,
  onViewCart,
}: CartSummaryProps) {
  const { t } = useTranslation();

  if (totalCount === 0) return null;

  return (
    <div className="fixed inset-x-0 bottom-[78px] z-40 px-4 animate-fade-in-up">
      <button
        type="button"
        onClick={onViewCart}
        className="mx-auto flex h-[58px] w-full max-w-[310px] items-center justify-between rounded-full bg-brand-deep px-5 text-white shadow-[0_14px_26px_rgba(84,28,2,0.32)] transition hover:bg-brand-darker active:scale-[0.98]"
      >
        <div className="flex min-w-0 items-center gap-3">
          <span className="flex h-7 min-w-7 items-center justify-center rounded-full bg-white/16 px-2 text-[11px] font-extrabold">
            {totalCount}
          </span>
          <span className="truncate text-[12px] font-extrabold">{t("cart.viewCart")}</span>
        </div>

        <div className="flex h-7 shrink-0 items-center gap-3 border-l border-white/25 pl-4">
          <span className="text-[14px] font-extrabold">{formatCurrency(totalPrice)}</span>
          <ArrowRight className="h-[18px] w-[18px]" strokeWidth={2.8} />
        </div>
      </button>
    </div>
  );
}
