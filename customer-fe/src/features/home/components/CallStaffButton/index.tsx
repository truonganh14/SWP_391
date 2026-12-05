import { Droplets, HandHelping, Loader2, PhoneCall, Sparkles, X } from "lucide-react";
import { useEffect, useRef, useState, type MouseEvent, type PointerEvent } from "react";
import toast from "react-hot-toast";
import { useTranslation } from "react-i18next";

import { useHomeFeature } from "../../context/home-feature.context";
import { startCallStaffCooldown, useCallStaffCooldown } from "../../hooks/useCallStaffCooldown";
import {
  CALL_STAFF_REQUEST_TYPES,
  callStaff,
  getCallStaffRetryAfter,
  type CallStaffRequestType,
} from "../../services/customer-auth.service";

const REQUEST_ICONS: Record<CallStaffRequestType, typeof PhoneCall> = {
  WET_TISSUES: Sparkles,
  REFILL_WATER: Droplets,
  GENERAL_ASSISTANCE: HandHelping,
  CASH_PAYMENT: HandHelping,
};

interface CallStaffButtonProps {
  lifted?: boolean;
}

const BUTTON_SIZE = 48;
const EDGE_PADDING = 12;

const getInitialPosition = (lifted: boolean) => {
  if (typeof window === "undefined") {
    return { x: 320, y: lifted ? 560 : 624 };
  }

  return {
    x: Math.max(EDGE_PADDING, window.innerWidth - BUTTON_SIZE - 16),
    y: Math.max(EDGE_PADDING, window.innerHeight - BUTTON_SIZE - (lifted ? 156 : 92)),
  };
};

const clampPosition = (position: { x: number; y: number }) => {
  if (typeof window === "undefined") return position;

  return {
    x: Math.min(Math.max(EDGE_PADDING, position.x), window.innerWidth - BUTTON_SIZE - EDGE_PADDING),
    y: Math.min(Math.max(EDGE_PADDING, position.y), window.innerHeight - BUTTON_SIZE - EDGE_PADDING),
  };
};

export default function CallStaffButton({ lifted = false }: CallStaffButtonProps) {
  const { t } = useTranslation();
  const { guest } = useHomeFeature();
  const [calling, setCalling] = useState(false);
  const [sheetOpen, setSheetOpen] = useState(false);
  const [requestType, setRequestType] = useState<CallStaffRequestType>("GENERAL_ASSISTANCE");
  const [note, setNote] = useState("");
  const cooldown = useCallStaffCooldown();
  const [position, setPosition] = useState(() => getInitialPosition(lifted));
  const userMovedRef = useRef(false);
  const dragRef = useRef({
    active: false,
    moved: false,
    pointerId: 0,
    startX: 0,
    startY: 0,
    originX: 0,
    originY: 0,
  });

  useEffect(() => {
    const handleResize = () => setPosition((current) => clampPosition(current));

    if (!userMovedRef.current) {
      setPosition(getInitialPosition(lifted));
    } else {
      handleResize();
    }
    window.addEventListener("resize", handleResize);
    return () => window.removeEventListener("resize", handleResize);
  }, [lifted]);

  const handleCallStaff = async () => {
    if (calling || cooldown > 0) return;

    setCalling(true);
    try {
      const result = await callStaff(requestType, note);
      startCallStaffCooldown(result.cooldownSeconds);
      toast.success(result.tableName
        ? t("staff.callSuccessTable", { table: result.tableName })
        : t("staff.callSuccess"));
      setSheetOpen(false);
      setNote("");
    } catch (error) {
      const retryAfter = getCallStaffRetryAfter(error);
      if (retryAfter !== null) {
        startCallStaffCooldown(retryAfter);
        toast.error(t("staff.tooManyRequests", { seconds: retryAfter }));
        setSheetOpen(false);
        return;
      }
      console.warn("Failed to call staff", error);
      toast.error(t("staff.callError"));
      guest.refreshGuestAuth();
    } finally {
      setCalling(false);
    }
  };

  const handlePointerDown = (event: PointerEvent<HTMLButtonElement>) => {
    if (calling) return;

    dragRef.current = {
      active: true,
      moved: false,
      pointerId: event.pointerId,
      startX: event.clientX,
      startY: event.clientY,
      originX: position.x,
      originY: position.y,
    };
    event.currentTarget.setPointerCapture(event.pointerId);
  };

  const handlePointerMove = (event: PointerEvent<HTMLButtonElement>) => {
    const drag = dragRef.current;
    if (!drag.active || drag.pointerId !== event.pointerId) return;

    const dx = event.clientX - drag.startX;
    const dy = event.clientY - drag.startY;
    if (Math.abs(dx) + Math.abs(dy) > 4) {
      drag.moved = true;
      userMovedRef.current = true;
    }

    setPosition(clampPosition({
      x: drag.originX + dx,
      y: drag.originY + dy,
    }));
  };

  const handlePointerEnd = (event: PointerEvent<HTMLButtonElement>) => {
    const drag = dragRef.current;
    if (drag.pointerId !== event.pointerId) return;

    drag.active = false;
    if (event.currentTarget.hasPointerCapture(event.pointerId)) {
      event.currentTarget.releasePointerCapture(event.pointerId);
    }
  };

  const handleClick = (event: MouseEvent<HTMLButtonElement>) => {
    if (dragRef.current.moved) {
      event.preventDefault();
      dragRef.current.moved = false;
      return;
    }

    if (cooldown > 0) {
      toast(t("staff.cooldown", { seconds: cooldown }));
      return;
    }
    setSheetOpen(true);
  };

  return (
    <>
    <button
      type="button"
      onClick={handleClick}
      onPointerDown={handlePointerDown}
      onPointerMove={handlePointerMove}
      onPointerUp={handlePointerEnd}
      onPointerCancel={handlePointerEnd}
      disabled={calling}
      style={{ left: position.x, top: position.y }}
      className={
        "group fixed -translate-y-4 z-50 flex h-12 w-12 touch-none items-center justify-center rounded-full bg-stone-950 text-white shadow-[0_12px_26px_rgba(28,25,23,0.28)] ring-1 ring-white/15 transition duration-200 hover:bg-primary active:scale-[0.96] disabled:cursor-wait " +
        (calling ? "bg-primary shadow-[0_14px_32px_rgba(162,58,4,0.34)]" : "")
      }
      aria-label={calling ? t("staff.calling") : t("staff.call")}
      aria-busy={calling}
      title={calling ? t("staff.calling") : t("staff.call")}
    >
      <span
        aria-hidden="true"
        className={
          "pointer-events-none absolute inset-0 rounded-full bg-primary/30 opacity-0 transition " +
          (calling ? "animate-call-staff-pulse opacity-100" : "group-hover:opacity-40")
        }
      />
      <span
        className={
          "relative flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-white/12 ring-1 ring-white/12 " +
          (calling ? "animate-phone-ring" : "transition group-hover:bg-white/16")
        }
      >
        <PhoneCall className="h-[18px] w-[18px]" strokeWidth={2.35} />
        {calling && <Loader2 className="absolute h-7 w-7 animate-spin text-white/35" strokeWidth={1.8} />}
      </span>
      {cooldown > 0 && !calling && (
        <span className="absolute -right-1 -top-1 flex h-6 min-w-6 items-center justify-center rounded-full bg-primary px-1 text-[10px] font-black text-white ring-2 ring-white">
          {cooldown}
        </span>
      )}
    </button>

    {sheetOpen && (
      <div className="fixed inset-0 z-80 flex items-end justify-center bg-stone-950/45 p-3 backdrop-blur-sm sm:items-center">
        <section
          role="dialog"
          aria-modal="true"
          aria-labelledby="call-staff-title"
          className="w-full max-w-md rounded-[18px] bg-white p-4 shadow-2xl"
        >
          <div className="flex items-center justify-between gap-3">
            <h2 id="call-staff-title" className="text-lg font-extrabold text-stone-950">{t("staff.chooseRequest")}</h2>
            <button
              type="button"
              onClick={() => setSheetOpen(false)}
              disabled={calling}
              className="flex h-9 w-9 items-center justify-center rounded-full bg-app-soft text-stone-700 ring-1 ring-border/70 disabled:opacity-60"
              aria-label={t("common.close")}
            >
              <X className="h-4 w-4" />
            </button>
          </div>

          <div className="mt-4 grid gap-2.5">
            {CALL_STAFF_REQUEST_TYPES.map((type) => {
              const Icon = REQUEST_ICONS[type];
              const selected = requestType === type;
              return (
                <button
                  key={type}
                  type="button"
                  onClick={() => setRequestType(type)}
                  disabled={calling}
                  className={"grid grid-cols-[auto_1fr_auto] items-center gap-3 rounded-xl border p-3.5 text-left transition disabled:opacity-60 " + (selected ? "border-primary bg-primary/5 ring-1 ring-primary" : "border-border bg-white")}
                >
                  <span className="flex h-10 w-10 items-center justify-center rounded-full bg-primary/10 text-primary">
                    <Icon className="h-5 w-5" />
                  </span>
                  <span className="text-sm font-extrabold text-stone-950">{t("staff.requestTypes." + type)}</span>
                  <span className={"flex h-5 w-5 items-center justify-center rounded-full border " + (selected ? "border-primary" : "border-stone-400")}>
                    {selected && <span className="h-2.5 w-2.5 rounded-full bg-primary" />}
                  </span>
                </button>
              );
            })}
          </div>

          <textarea
            value={note}
            onChange={(event) => setNote(event.target.value.slice(0, 200))}
            disabled={calling}
            rows={2}
            placeholder={t("staff.notePlaceholder")}
            className="mt-3 w-full resize-none rounded-xl border border-border bg-app-soft px-3 py-2.5 text-sm font-semibold text-stone-800 outline-none focus:border-primary"
          />

          <button
            type="button"
            onClick={() => void handleCallStaff()}
            disabled={calling}
            className="mt-4 flex h-12 w-full items-center justify-center gap-2 rounded-full bg-primary px-4 text-sm font-extrabold text-white shadow-[0_14px_24px_rgba(162,58,4,0.24)] disabled:opacity-60"
          >
            {calling ? <Loader2 className="h-4 w-4 animate-spin" /> : <PhoneCall className="h-4 w-4" />}
            {calling ? t("staff.calling") : t("staff.confirmCall")}
          </button>
        </section>
      </div>
    )}
    </>
  );
}
