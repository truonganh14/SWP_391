import { LoaderCircle, X } from "lucide-react";
import { useEffect, useId, useRef } from "react";
import type { ReactNode } from "react";

export function BusyLabel({ busy, children }: { busy: boolean; children: ReactNode }) {
  return busy ? <><LoaderCircle className="restaurant-spin" size={16} aria-hidden="true" /> Đang xử lý…</> : children;
}

export default function BranchDialog({ title, busy, onClose, children, className = "" }: {
  title: string; busy: boolean; onClose: () => void; children: ReactNode; className?: string;
}) {
  const dialog = useRef<HTMLDialogElement>(null);
  const titleId = useId();
  useEffect(() => {
    const element = dialog.current;
    const previouslyFocused = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    element?.showModal();
    return () => {
      element?.close();
      if (previouslyFocused && previouslyFocused.isConnected) {
        previouslyFocused.focus();
      }
    };
  }, []);

  return <dialog ref={dialog} className={`surface branch-dialog ${className}`} aria-labelledby={titleId}
    onCancel={(event) => { event.preventDefault(); if (!busy) onClose(); }}>
    <header className="branch-dialog-header">
      <h2 id={titleId}>{title}</h2>
      <button type="button" className="branch-icon-button" aria-label="Đóng" disabled={busy} onClick={onClose}><X size={20} /></button>
    </header>
    {children}
  </dialog>;
}
