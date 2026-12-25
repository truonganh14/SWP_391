import { useId, useState } from "react";

type Choice = { id: string; name: string };
type Props = {
  label: string;
  options: Choice[];
  value?: string;
  name?: string;
  required?: boolean;
  disabled?: boolean;
  onPick?: (id: string) => void;
};

// Chuẩn hóa chuỗi tìm kiếm thành chữ thường không dấu để so khớp gợi ý
export function searchKey(text: string) {
  return text.toLowerCase().normalize("NFD").replace(/[\u0300-\u036f]/g, "")
    .replace(/đ/g, "d").trim().replace(/\s+/g, " ");
}

// Ô chọn gợi ý có tìm kiếm bằng chữ có dấu hoặc không dấu và điều hướng bàn phím
export function InventoryPicker({ label, options, value, name, required = !!name, disabled, onPick }: Props) {
  const list = useId();
  const [local, setLocal] = useState(value ?? "");
  const [query, setQuery] = useState<string>();
  const [open, setOpen] = useState(false);
  const [index, setIndex] = useState(0);
  const [above, setAbove] = useState(false);
  const selected = options.find(o => o.id === (onPick ? value : local));
  const term = searchKey(query ?? "");
  const matches = open ? options.filter(o => searchKey(o.name).includes(term)) : [];
  const active = matches[index];
  const valid = query === undefined && !!selected;

  // Chọn một mục từ danh sách gợi ý và đóng hộp chọn
  function pick(option: Choice) {
    setLocal(option.id);
    setQuery(undefined);
    setOpen(false);
    onPick?.(option.id);
  }

  // Di chuyển chỉ số mục đang chọn và cuộn mục đó vào vùng nhìn thấy
  function move(next: number) {
    setIndex(next);
    requestAnimationFrame(() => document.getElementById(list + "-" + next)?.scrollIntoView({ block: "nearest" }));
  }

  return <span className="inv-picker">
    <input role="combobox" autoComplete="off" aria-label={label} aria-expanded={open}
      aria-controls={open ? list : undefined} aria-autocomplete="list"
      aria-activedescendant={active ? list + "-" + index : undefined}
      placeholder={"Tìm " + label.toLowerCase() + "…"} disabled={disabled} required={required}
      value={query ?? selected?.name ?? ""}
      ref={node => { node?.setCustomValidity(required && !valid ? "Chọn " + label.toLowerCase() + " trong danh sách." : ""); }}
      onFocus={e => { e.target.select(); setOpen(true); setIndex(0);
        const rect = e.target.getBoundingClientRect();
        setAbove(window.innerHeight - rect.bottom < 240 && rect.top > 240);
      }}
      onClick={e => { if (query === undefined) e.currentTarget.select(); setOpen(true); }}
      onBlur={() => { setOpen(false); if (!required) setQuery(undefined); }}
      onChange={e => { setQuery(e.target.value); setOpen(true); setIndex(0); }}
      onKeyDown={e => {
        if (e.nativeEvent.isComposing) return;
        if (e.key === "Escape") {
          e.preventDefault(); setOpen(false); setQuery(undefined);
        } else if (e.key === "ArrowDown" || e.key === "ArrowUp") {
          e.preventDefault(); setOpen(true);
          move(!open ? 0 : Math.max(0, Math.min(matches.length - 1, index + (e.key === "ArrowDown" ? 1 : -1))));
        } else if (e.key === "Enter" && open) {
          e.preventDefault();
          if (active) pick(active);
        }
      }} />
    {name && <input type="hidden" name={name} value={valid ? selected.id : ""} />}
    {open && <span className={"inv-options" + (above ? " above" : "")} role="listbox" id={list} aria-label={label}>
      {!matches.length && <span role="status">Không tìm thấy kết quả</span>}
      {matches.map((o, i) => <span key={o.id} id={list + "-" + i} role="option"
        aria-selected={index === i} onMouseDown={e => e.preventDefault()}
        onClick={e => { e.preventDefault(); pick(o); }}>{o.name}</span>)}
    </span>}
  </span>;
}
