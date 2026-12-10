import { Plus, Search, X } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { formatVnd, MenuApiError, menuService } from "../../services/menuService";
import type { DefaultMenuItem } from "../../services/menuService";

interface Props {
  token: string;
  branchId: string;
  busy: boolean;
  error: string;
  onExpired: () => void;
  onClose: () => void;
  onAssign: (id: string, price: number) => Promise<void>;
}

export default function BranchMenuAddDialog({ token, branchId, busy, error, onExpired, onClose, onAssign }: Props) {
  const dialog = useRef<HTMLDialogElement>(null);
  const [items, setItems] = useState<DefaultMenuItem[]>([]);
  const [query, setQuery] = useState("");
  const [selected, setSelected] = useState<DefaultMenuItem>();
  const [price, setPrice] = useState("");
  const [priceError, setPriceError] = useState("");
  const [loadError, setLoadError] = useState("");
  const [loading, setLoading] = useState(true);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const element = dialog.current;
    element?.showModal();
    return () => element?.close();
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setLoadError("");
    void menuService.listUnassignedBranchItems(token, branchId, controller.signal).then((result) => {
      if (!controller.signal.aborted) setItems(result);
    }).catch((failure: unknown) => {
      if (controller.signal.aborted) return;
      if (failure instanceof MenuApiError && failure.status === 401) {
        onExpired();
        return;
      }
      setLoadError(failure instanceof Error ? failure.message : "Không thể tải menu gốc.");
    }).finally(() => {
      if (!controller.signal.aborted) setLoading(false);
    });
    return () => controller.abort();
  }, [token, branchId, onExpired, attempt]);

  const search = query.trim().toLocaleLowerCase("vi");
  const matches = items.filter((item) =>
    [item.name, ...(item.tags ?? [])].some((value) => value.toLocaleLowerCase("vi").includes(search)));

  return (
    <dialog ref={dialog} className="surface menu-dialog branch-menu-add" aria-labelledby="branch-menu-add-title"
      onCancel={(event) => { event.preventDefault(); if (!busy) onClose(); }}>
      <header className="menu-dialog-head">
        <h3 id="branch-menu-add-title">Thêm món từ menu gốc</h3>
        <button type="button" className="menu-icon-btn" aria-label="Đóng hộp thoại" disabled={busy} onClick={onClose}>
          <X size={18} aria-hidden="true" />
        </button>
      </header>
      <form onSubmit={(event) => {
        event.preventDefault();
        if (!selected || busy) return;
        const amount = Number(price);
        if (!Number.isFinite(amount) || amount <= 0) {
          setPriceError("Giá món phải lớn hơn 0.");
          return;
        }
        void onAssign(selected._id, amount);
      }}>
        <div className="menu-search-wrap">
          <Search size={16} aria-hidden="true" />
          <input className="menu-input" type="search" autoFocus aria-label="Tìm món trong menu gốc"
            placeholder="Tìm theo tên món hoặc tag" value={query} disabled={busy}
            onChange={(event) => setQuery(event.target.value)} />
        </div>
        {loading ? <p role="status">Đang tải món từ menu gốc…</p> : loadError ? (
          <div className="menu-alert" role="alert">
            <span>{loadError}</span>
            <button type="button" className="button button-small" onClick={() => setAttempt(attempt + 1)}>Tải lại</button>
          </div>
        ) : matches.length ? (
          <fieldset className="branch-menu-candidates" aria-label="Món chưa gán">
            {matches.map((item) => (
              <label key={item._id} className="branch-menu-option">
                <input type="radio" name="branch-menu-candidate" checked={selected?._id === item._id}
                  disabled={busy} onChange={() => {
                    setSelected(item);
                    setPrice(String(item.basePrice));
                    setPriceError("");
                  }} />
                <strong>{item.name}</strong>
                <span>{formatVnd(item.basePrice)}</span>
              </label>
            ))}
          </fieldset>
        ) : <p className="menu-empty">{search ? "Không tìm thấy món phù hợp." : "Không còn món nào để thêm."}</p>}

        {selected && (
          <div className="menu-field">
            <label htmlFor="branch-menu-add-price">Giá bán tại chi nhánh · {selected.name}</label>
            <input className="menu-input" id="branch-menu-add-price" type="number" step="any" value={price}
              disabled={busy} aria-invalid={Boolean(priceError)} aria-describedby={priceError ? "branch-menu-add-price-error" : undefined}
              onChange={(event) => { setPrice(event.target.value); setPriceError(""); }} />
            {priceError && <span id="branch-menu-add-price-error" className="menu-field-error" role="alert">{priceError}</span>}
          </div>
        )}
        {error && <p className="menu-alert" role="alert">{error}</p>}
        <footer className="menu-dialog-foot">
          <button type="button" className="button" disabled={busy} onClick={onClose}>Hủy</button>
          <button type="submit" className="button menu-primary" disabled={!selected || busy}>
            <Plus size={16} aria-hidden="true" /> {busy ? "Đang thêm…" : "Thêm món"}
          </button>
        </footer>
      </form>
    </dialog>
  );
}
