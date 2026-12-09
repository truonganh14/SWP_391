import { X } from "lucide-react";
import { useEffect, useRef } from "react";
import type { ReactNode } from "react";

/** Hop thoai modal dung chung cho cac trang admin (the <dialog> cua trinh duyet). */
export default function AdminDialog({ title, onClose, children, wide = false }: {
  title: string; onClose: () => void; children: ReactNode; wide?: boolean;
}) {
  const dialog = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    const element = dialog.current;
    element?.showModal();
    return () => element?.close();
  }, []);

  return (
    <dialog ref={dialog} className={`wf1-dialog ${wide ? "wide" : ""}`} aria-label={title}
      onCancel={(event) => { event.preventDefault(); onClose(); }}>
      <header>
        <h2>{title}</h2>
        <button type="button" className="icon-button" aria-label="Đóng" onClick={onClose}><X size={18} /></button>
      </header>
      <div className="wf1-dialog-body">{children}</div>
    </dialog>
  );
}

/** Hop thoai xac nhan thao tac (khoa tai khoan, xoa goi...). */
export function ConfirmDialog({ title, message, confirmLabel, danger, busy, error, onConfirm, onClose }: {
  title: string; message: string; confirmLabel: string; danger?: boolean; busy?: boolean; error?: string;
  onConfirm: () => void; onClose: () => void;
}) {
  return (
    <AdminDialog title={title} onClose={onClose}>
      <p>{message}</p>
      {error && <p className="login-error" role="alert">{error}</p>}
      <div className="wf1-actions">
        <button type="button" className="button" onClick={onClose} disabled={busy}>Huỷ</button>
        <button type="button" className={`button ${danger ? "danger" : "primary"}`} onClick={onConfirm} disabled={busy}>
          {busy ? "Đang xử lý…" : confirmLabel}
        </button>
      </div>
    </AdminDialog>
  );
}
