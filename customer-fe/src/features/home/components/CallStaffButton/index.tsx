import { Loader2, PhoneCall, X } from "lucide-react";
import { useState } from "react";
import toast from "react-hot-toast";
import { useTranslation } from "react-i18next";

import { useHomeFeature } from "../../context/home-feature.context";
import { useCallStaffCooldown } from "../../hooks/useCallStaffCooldown";
import { useCallStaffRequest } from "../../hooks/useCallStaffRequest";
import { CALL_STAFF_REQUEST_TYPES, type CallStaffRequestType } from "../../services/customer-auth.service";

/** Nut tron "Goi nhan vien": chon ly do roi gui; gui xong dem nguoc 60 giay (BR4-15). */
export default function CallStaffButton({ lifted }: { lifted?: boolean }) {
  const { t } = useTranslation();
  const { guest } = useHomeFeature();
  const requestStaff = useCallStaffRequest();
  const cooldown = useCallStaffCooldown();
  const [open, setOpen] = useState(false);
  const [calling, setCalling] = useState(false);
  const [requestType, setRequestType] = useState<CallStaffRequestType>("GENERAL_ASSISTANCE");
  const [note, setNote] = useState("");

  const handleCallStaff = async () => {
    if (calling || cooldown > 0) return;

    setCalling(true);
    const outcome = await requestStaff(requestType, note);
    setCalling(false);
    if (outcome.status === "failed") {
      guest.refreshGuestAuth();
      return;
    }
    setOpen(false);
    if (outcome.status === "sent") {
      toast.success(t("staff.callSuccessTable", { table: outcome.tableName }));
      setNote("");
    }
  };

  return (
    <>
      <button
        type="button"
        onClick={() => (cooldown > 0 ? toast(t("staff.cooldown", { seconds: cooldown })) : setOpen(true))}
        aria-label={t("staff.call")}
        className={"fixed right-4 z-50 flex h-12 w-12 items-center justify-center rounded-full bg-stone-950 text-sm font-black text-white shadow-lg " + (lifted ? "bottom-[156px]" : "bottom-[84px]")}
      >
        {cooldown > 0 ? cooldown : <PhoneCall className="h-5 w-5" />}
      </button>

      {open && (
        <div className="fixed inset-0 z-80 flex items-end justify-center bg-stone-950/45 p-3 sm:items-center">
          <section role="dialog" aria-modal="true" aria-labelledby="call-staff-title" className="w-full max-w-md rounded-[18px] bg-white p-4">
            <div className="flex items-center justify-between gap-3">
              <h2 id="call-staff-title" className="text-lg font-extrabold text-stone-950">{t("staff.chooseRequest")}</h2>
              <button type="button" onClick={() => setOpen(false)} disabled={calling} aria-label={t("common.close")} className="p-2 text-stone-600">
                <X className="h-5 w-5" />
              </button>
            </div>

            <div className="mt-3 grid gap-2">
              {CALL_STAFF_REQUEST_TYPES.map((type) => (
                <button
                  key={type}
                  type="button"
                  onClick={() => setRequestType(type)}
                  disabled={calling}
                  aria-pressed={requestType === type}
                  className={"rounded-xl border p-3.5 text-left text-sm font-bold " + (requestType === type ? "border-primary bg-primary/5 text-primary" : "border-border text-stone-800")}
                >
                  {t("staff.requestTypes." + type)}
                </button>
              ))}
            </div>

            <textarea
              value={note}
              onChange={(event) => setNote(event.target.value)}
              maxLength={200}
              disabled={calling}
              rows={2}
              aria-label={t("staff.notePlaceholder")}
              placeholder={t("staff.notePlaceholder")}
              className="mt-3 w-full resize-none rounded-xl border border-border px-3 py-2.5 text-sm outline-none focus:border-primary"
            />
            <button
              type="button"
              onClick={() => void handleCallStaff()}
              disabled={calling}
              className="mt-3 flex h-12 w-full items-center justify-center gap-2 rounded-full bg-primary text-sm font-extrabold text-white disabled:opacity-60"
            >
              {calling && <Loader2 className="h-4 w-4 animate-spin" />}
              {calling ? t("staff.calling") : t("staff.confirmCall")}
            </button>
          </section>
        </div>
      )}
    </>
  );
}
