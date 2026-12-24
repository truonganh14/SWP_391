import { InventoryPicker, searchKey } from "./InventoryPicker";
import { useState } from "react";
import { type Ticket, ticketName, manageable, ingredientPageSize, ingredientPage, blank, date, number, statuses } from "./inventory";
import type { Inventory } from "./useInventory";
import { columns, editCell, hints, sheetFor } from "./inventoryExcel";
import type { InvalidEvent, ClipboardEvent, DragEvent, KeyboardEvent } from "react";

const nonNegative = {
  // Chặn nhập dấu trừ, cộng hoặc ký tự e trên ô nhập số không âm
  onKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (["-", "−", "+", "e", "E"].includes(event.key)) event.preventDefault();
  },
  // Chặn dán chuỗi có chứa dấu âm, cộng hoặc ký tự e vào ô nhập số
  onPaste(event: ClipboardEvent<HTMLInputElement>) {
    if (/[-−+eE]/.test(event.clipboardData.getData("text"))) event.preventDefault();
  },
  // Chặn kéo thả chuỗi có chứa dấu âm, cộng hoặc ký tự e vào ô nhập số
  onDrop(event: DragEvent<HTMLInputElement>) {
    if (/[-−+eE]/.test(event.dataTransfer.getData("text"))) event.preventDefault();
  },
};

const numericColumns: Record<keyof typeof columns, number[]> = {
  ingredients: [3, 4], suppliers: [], menuRecipes: [2], recipes: [1], opening: [1, 2],
  receipts: [1, 2], wastes: [1], counts: [1], transfers: [1], receive: [1],
};

// Hiển thị số lượng tồn kho hiện có của nguyên liệu khi xem trước phiếu chuyển kho
function transferStock(vm: Inventory, name: string) {
  const item = vm.items.find(i => i.name.trim().normalize().toLowerCase() === name.trim().normalize().toLowerCase());
  if (!item) return null;
  const stock = vm.data!.stocks.rows.find(s => s.ingredientId === item.id);
  return <small>Hiện có: {number(stock?.quantity ?? 0)} {item.baseUnit}</small>;
}

// Hiển thị hành động thêm mới hoặc ghi đè cho một dòng danh mục từ Excel
function CatalogAction({ item }: { item?: import("./inventory").Ingredient | import("./inventory").Supplier }) {
  if (!item) return <>Thêm mới</>;
  return <><strong>Ghi đè</strong><br />{"minStock" in item
    ? "Tối thiểu cũ " + item.minStock + " " + item.baseUnit + " · 1 " + item.purchaseUnit + " = " + item.purchaseFactor + " " + item.baseUnit
    : [item.phone, item.address].filter(Boolean).join(" · ")}</>;
}

// Hiển thị bảng xem trước và cho phép sửa trực tiếp dữ liệu nhập từ Excel
function EditablePreview({ vm }: { vm: Inventory }) {
  const [page, setPage] = useState(1);
  const { batch, batchError, setBatch } = vm;
  if (!batch) return null;
  const range = ingredientPage(batch.rows.length, page);
  const headers = columns[batch.sheet];
  const preview = batch.rows.slice(range.start, range.end);
  const pageNames = new Set(preview.map(row => row[0].trim().normalize().toLowerCase()));
  const multi = batch.sheet === "menuRecipes";
  const catalog = batch.sheet === "ingredients" || batch.sheet === "suppliers";
  const invalidRow = Number(batchError?.match(/^Dòng (\d+)/)?.[1]);
  return <>
    <h3>Kiểm tra và sửa {batch.rows.length} dòng</h3>
    <p>Chọn ô để sửa. Dữ liệu chỉ được ghi khi bạn xác nhận.</p>
    {catalog && <label><input type="checkbox" checked={!!batch.overwrite} disabled={vm.busy}
      onChange={e => setBatch({ ...batch, overwrite: e.currentTarget.checked })} />
      Ghi đè các dòng trùng tên trong danh mục</label>}
    {catalog && batch.overwrite && <p>Thay toàn bộ trường trong mẫu, kể cả ô trống. Tên mới sẽ được thêm.</p>}
    {batchError && <p role="alert">{batchError}
      {invalidRow >= 2 && <button type="button" onClick={() => setPage(Math.ceil((invalidRow - 1) / ingredientPageSize))}>Đến dòng lỗi</button>}
    </p>}
    {multi && <datalist id="inv-dishes">{vm.data!.dishes.map(d => <option key={d.id} value={d.name} />)}</datalist>}
    {!catalog && <datalist id="inv-ingredient-names">
      {vm.items.map(item => <option key={item.id} value={item.name} />)}
    </datalist>}
    <div className="inv-preview">
      <table>
        <thead><tr><th>Dòng</th>{catalog && batch.overwrite && <th>Thao tác</th>}{headers.map(label => <th key={label}>{label}</th>)}{multi && <th>Đơn vị gốc</th>}<th /></tr></thead>
        <tbody>{preview.map((row, offset) => {
          const i = range.start + offset;
          return <tr key={i} className={invalidRow === i + 2 ? "inv-invalid" : ""}>
          <td>{i + 2}</td>
          {catalog && batch.overwrite && <td>{vm.targets ? <CatalogAction item={vm.targets[i]} /> : "Chờ kiểm tra"}</td>}
          {row.map((value, j) => <td key={j}>
            {batch.sheet === "transfers" && j === 1 && transferStock(vm, row[0])}
            <input aria-label={headers[j] + " dòng " + (i + 2)} value={value}
              list={multi && j === 0 ? "inv-dishes" : !catalog && j === (multi ? 1 : 0) ? "inv-ingredient-names" : undefined}
              onKeyDown={event => { if (event.key === "Enter") event.preventDefault(); }}
              onChange={e => {
                const next = e.currentTarget.value;
                if (numericColumns[batch.sheet].includes(j) && /[-−]/.test(next)) return;
                setBatch(editCell(batch, i, j, next));
              }} />
          </td>)}
          {multi && <td>{vm.items.find(item => item.name.trim().normalize().toLowerCase() === row[1].trim().normalize().toLowerCase())?.baseUnit ?? "—"}</td>}
          <td><button type="button" disabled={batch.rows.length === 1}
            onClick={() => setBatch({ ...batch, rows: batch.rows.filter((_, index) => index !== i) })}>Bỏ dòng</button></td>
        </tr>; })}</tbody>
      </table>
    </div>
    <IngredientPager range={range} onChange={setPage} label="dòng Excel" />
    <div className="inv-excel-actions">
      <button type="button" disabled={batch.rows.length >= 500}
        onClick={() => {
          setBatch({ ...batch, rows: [...batch.rows, headers.map(() => "")] });
          setPage(Math.ceil((batch.rows.length + 1) / ingredientPageSize));
        }}>+ Thêm dòng</button>
      {multi && !batchError && <>
        <div className="inv-recipe-tags">{vm.groups.filter(g => pageNames.has(g.name.trim().normalize().toLowerCase())).map(g => <span key={g.id} className={g.existing ? "replace" : ""}>
          {g.name} · {g.existing ? "Ghi đè" : "Mới"} · {g.lines.length} nguyên liệu
        </span>)}</div>
        <button type="button" className="primary" disabled={!vm.groups.length || vm.busy} onClick={vm.saveRecipes}>
          Lưu {vm.groups.length} món cho tất cả chi nhánh
        </button>
      </>}
      {catalog && <button type="button" className="primary" disabled={vm.busy || !!batchError} onClick={vm.saveBatch}>
        {batch.overwrite && vm.targets
          ? "Xác nhận ghi đè " + vm.targets.filter(Boolean).length + " và thêm " + vm.targets.filter(t => !t).length + " dòng"
          : "Xác nhận thêm " + batch.rows.length + " dòng"}
      </button>}
      <button type="button" onClick={() => setBatch(undefined)}>Hủy nhập</button>
    </div>
  </>;
}

// Hiển thị nút tải mẫu Excel, chọn tệp nhập và bảng xem trước
export function ExcelTools({ vm }: { vm: Inventory }) {
  const sheet = sheetFor(vm.tab, vm.draft);
  return <div className="inv-excel">
    <div className="inv-excel-actions">
      <a href={"/templates/wf6-" + sheet + ".xlsx"} download>Tải Excel mẫu</a>
      <label className="inv-file">Nhập Excel
        <input type="file" accept=".xlsx" onChange={event => {
          const file = event.currentTarget.files?.[0];
          event.currentTarget.value = "";
          void vm.upload(file);
        }} />
      </label>
      <small>.xlsx · Tối đa 5 MB và 500 dòng</small>
    </div>
    <p>{hints[sheet]} {!vm.batch && "Thay các dòng mẫu bằng dữ liệu của bạn trước khi nhập."}</p>
    {vm.batch && <EditablePreview vm={vm} />}
  </div>;
}

// Hiển thị thanh phân trang 10 dòng cho các bảng và danh sách kho
export function IngredientPager({ range, onChange, label = "nguyên liệu" }: {
  label?: string;
  range: ReturnType<typeof ingredientPage>;
  onChange: (page: number) => void;
}) {
  const { page, pages, start, end, total } = range;
  if (pages <= 1) return null;
  const first = Math.max(2, Math.min(page - 1, pages - 3));
  const last = Math.min(pages - 1, first + 2);
  const numbers = [1];
  for (let n = first; n <= last; n++) numbers.push(n);
  numbers.push(pages);
  return <div className="inv-pager" role="navigation" aria-label={`Phân trang ${label}`}>
    <span aria-live="polite">{start + 1}–{end} / {total} {label} · Trang {page}/{pages}</span>
    <button type="button" disabled={page === 1} onClick={() => onChange(page - 1)}>Trước</button>
    {numbers.map((n, i) => <span key={n}>
      {i > 0 && n - numbers[i - 1] > 1 && <span aria-hidden="true">… </span>}
      <button type="button" aria-label={`Trang ${n}`} aria-current={n === page ? "page" : undefined}
        className={n === page ? "primary" : undefined} onClick={() => onChange(n)}>{n}</button>
    </span>)}
    <button type="button" disabled={page === pages} onClick={() => onChange(page + 1)}>Sau</button>
  </div>;
}

const unitGroups = [
  { mg: 0.001, g: 1, kg: 1000, "tấn": 1000000 },
  { ml: 1, cl: 10, dl: 100, l: 1000 },
  { mm: 1, cm: 10, m: 1000 },
] as Record<string, number>[];

// Hiển thị biểu mẫu quy đổi đơn vị gốc cho nguyên liệu đang chọn sửa
function ConvertUnit({ vm, item }: { vm: Inventory; item: import("./inventory").Ingredient }) {
  const [unit, setUnit] = useState("");
  const from = item.baseUnit.trim().toLowerCase();
  const group = unitGroups.find(g => Object.prototype.hasOwnProperty.call(g, from));
  if (!group) return <p>Không tự đổi đơn vị đóng gói. Chỉ quy đổi khối lượng, thể tích hoặc chiều dài cùng nhóm.</p>;
  const ratio = group[from] / group[unit];
  const stock = vm.data!.stocks.rows.find(row => row.ingredientId === item.id);
  return <form className="inv-convert" onSubmit={event => {
    event.preventDefault();
    if (!unit || !window.confirm("Đổi " + item.name + " từ " + item.baseUnit + " sang " + unit +
      " tại tất cả chi nhánh? Tồn, giá vốn, định lượng, hệ số mua và ngưỡng sẽ đổi cùng nhau. Các sửa đổi khác chưa lưu sẽ bị bỏ qua.")) return;
    void vm.run("/ingredients/" + item.id + "/convert-unit", "POST", { fromUnit: item.baseUnit, toUnit: unit });
  }}>
    <label>Đổi đơn vị gốc · {item.baseUnit}
      <select required value={unit} onChange={e => setUnit(e.target.value)}>
        <option value="">Chọn đơn vị mới</option>
        {Object.keys(group).filter(x => x !== from).map(x => <option key={x}>{x}</option>)}
      </select>
    </label>
    {unit && <p>Kho đang xem · {number(stock?.quantity ?? 0)} {item.baseUnit} → {number((stock?.quantity ?? 0) * ratio)} {unit}
      {" · Giá vốn dự kiến "}{number((stock?.avgCost ?? 0) / ratio)} đ/{unit}
      {" · Tối thiểu "}{number(item.minStock * ratio)} {unit}</p>}
    <button disabled={!unit} type="submit">Đổi đơn vị</button>
    <small>Dùng dữ liệu đã lưu trên toàn nhà hàng. Cần đóng phiếu liên quan và quy đổi chính xác.</small>
  </form>;
}

// Hiển thị giao diện quản lý danh mục nguyên liệu hoặc nhà cung cấp
export function Catalog({ vm }: { vm: Inventory }) {
  const { tab, data, draft, items, owner, run, setDraft, submit } = vm;
  const ingredients = tab === "ingredients";
  const list = ingredients ? items : data!.suppliers;
  const range = ingredientPage(list.length, vm.page);
  const visible = list.slice(range.start, range.end);
  const current = list.find(row => row.id === draft.id);
  const item = items.find(row => row.id === draft.id);
  const supplier = data!.suppliers.find(row => row.id === draft.id);
  return <>
    {owner && !current && <ExcelTools vm={vm} />}
    {owner && !vm.batch && <form key={tab + draft.id + vm.version} onSubmit={submit}>
      <label>Tên<input name="name" required defaultValue={current?.name} /></label>
      {ingredients ? <>
        <label>Đơn vị gốc<input name="baseUnit" required placeholder="g" defaultValue={item?.baseUnit} /></label>
        <label>Đơn vị mua<input name="purchaseUnit" required placeholder="kg" defaultValue={item?.purchaseUnit} /></label>
      <label>Hệ số quy đổi<input {...nonNegative} name="purchaseFactor" type="number" min=".001" step=".001" required defaultValue={item?.purchaseFactor ?? 1} /></label>
      <label>Tồn tối thiểu<input {...nonNegative} name="minStock" type="number" min="0" step=".001" required defaultValue={item?.minStock ?? 0} /></label>
      </> : <>
        <label>Điện thoại<input name="phone" type="tel" defaultValue={supplier?.phone} /></label>
        <label>Địa chỉ<input name="address" defaultValue={supplier?.address} /></label>
      </>}
      <button className="primary">{current ? "Lưu thay đổi" : "Thêm mới"}</button>
      {current && <button type="button" onClick={() => setDraft(blank())}>Bỏ sửa</button>}
    </form>}
    {owner && ingredients && item && !vm.batch && <ConvertUnit key={item.id} vm={vm} item={item} />}
    <table><thead><tr><th>Tên</th><th>{ingredients ? "Quy đổi" : "Điện thoại"}</th>
      <th>{ingredients ? "Tồn tối thiểu" : "Địa chỉ"}</th><th /></tr></thead>
      <tbody>{visible.map(row => <tr key={row.id}><td>{row.name}</td>
        {"baseUnit" in row ? <><td>1 {row.purchaseUnit} = {row.purchaseFactor} {row.baseUnit}</td><td>{number(row.minStock)}</td></>
          : <><td>{row.phone}</td><td>{row.address}</td></>}
        <td>{owner && !vm.batch && <>
          <button onClick={() => setDraft({ id: row.id, lines: [] })}>Sửa</button>
          <button onClick={() => window.confirm("Xóa " + row.name + "?") && run("/" + tab + "/" + row.id, "DELETE")}>Xóa</button>
        </>}</td></tr>)}</tbody></table>
    <IngredientPager range={range} onChange={vm.setPage} label={ingredients ? "nguyên liệu" : "nhà cung cấp"} />
  </>;
}

// Bọc component nhập liệu phiếu kho với key reset theo tab và phiếu đang sửa
export function Editor({ vm }: { vm: Inventory }) {
  return <LineEditor key={vm.tab + vm.draft.id + vm.version} vm={vm} />;
}

// Hiển thị biểu mẫu nhập các dòng nguyên liệu cho định lượng và các loại phiếu kho
function LineEditor({ vm }: { vm: Inventory }) {
  const [page, setPage] = useState(1);
  const [filter, setFilter] = useState("");
  const { tab, draft, locations, items, data, setDraft, edit, submit, branch } = vm;
  const receipt = tab === "receipts";
  const count = tab === "counts";
  const term = count ? searchKey(filter) : "";
  const indices = draft.lines.map((_, i) => i).filter(i => !term ||
    searchKey(vm.names.get(draft.lines[i].ingredientId) ?? "").includes(term));
  const range = ingredientPage(indices.length, page);
  const visible = new Set(indices.slice(range.start, range.end));
  const used = new Set(draft.lines.map(line => line.ingredientId));
  const opening = tab === "opening";
  const receiving = tab === "transfers" && !!draft.id;
  const original = receiving ? data?.tickets.find(ticket => ticket.id === draft.id) : undefined;
  const sending = tab === "transfers" && !receiving;
  const active = count && data?.tickets.find(t => t.status === "DRAFT" || t.status === "PENDING_APPROVAL");
  if (count && !draft.id && active) return <div className="note">
    {active.status === "DRAFT"
      ? <button type="button" onClick={() => setDraft(active)}>Tiếp tục kiểm kê đang mở</button>
      : <p>Phiếu đang chờ chủ nhà hàng duyệt. Xem danh sách bên dưới.</p>}
  </div>;
  if (count && !draft.id) return <button className="primary" onClick={() => vm.run(vm.root)}>Bắt đầu kiểm kê</button>;
  if (tab === "recipes" && (!draft.id || !vm.owner)) return null;
  // Tự động mở trang chứa dòng lỗi đầu tiên khi trình duyệt kiểm tra hợp lệ form
  // Keep every field mounted for native validation, then reveal the first invalid line.
  function showInvalid(event: InvalidEvent<HTMLFormElement>) {
    const first = event.currentTarget.querySelector<HTMLElement>(":invalid");
    const index = first?.closest<HTMLElement>("[data-line]")?.dataset.line;
    if (!first || index == null || !first.closest("[hidden]")) return;
    event.preventDefault();
    if (event.target !== first) return;
    setFilter("");
    setPage(Math.floor(Number(index) / ingredientPageSize) + 1);
    requestAnimationFrame(() => {
      if (first.isConnected && !first.closest("[hidden]")) {
        first.focus();
        if (first instanceof HTMLInputElement || first instanceof HTMLSelectElement) first.reportValidity();
      }
    });
  }
  return <form onSubmit={submit} onInvalidCapture={showInvalid}>
    <ExcelTools vm={vm} />
    {receipt && draft.id && draft.lines.some(line => !line.purchaseFactor) &&
      <p role="status">Nháp thiếu hệ số đã lưu. Kiểm tra đơn vị và số lượng trước khi lưu lại theo hệ số hiện tại.</p>}
    {receipt && <label>Nhà cung cấp<InventoryPicker label="Nhà cung cấp" name="supplierId"
      value={draft.supplierId} options={data!.suppliers} /></label>}
    {sending && <label>Nơi nhận<InventoryPicker label="Chi nhánh nhận" name="toBranchId"
      options={locations.filter(l => l.id !== branch)} /></label>}
    {count && !vm.batch && <label>Tìm nguyên liệu kiểm kê<input type="search" value={filter}
      placeholder="Gõ tên nguyên liệu…" onChange={e => { setFilter(e.target.value); setPage(1); }}
      onKeyDown={e => { if (e.key === "Enter") e.preventDefault(); }} /></label>}
    {count && !vm.batch && !indices.length && <p role="status">Không tìm thấy nguyên liệu</p>}
    {(count || tab === "wastes") && <label>Lý do<input required name="reason" defaultValue={draft.reason} /></label>}
    {receiving && <p>Kiểm tra số lượng thực nhận trước khi xác nhận phiếu.</p>}
    {!vm.batch && draft.lines.map((line, i) => {
      const item = (sending || tab === "wastes") && items.find(a => a.id === line.ingredientId);
      const available = item ? data!.stocks.rows.find(s => s.ingredientId === item.id)?.quantity ?? 0 : undefined;
      const sent = original?.lines.find(sentLine => sentLine.ingredientId === line.ingredientId)?.quantity;
      const needsCount = count && (line.bookQty == null || line.bookQty < 0);
      return <div className="inv-line" key={i} data-line={i} hidden={!visible.has(i)}>
      <label>Nguyên liệu{count || receiving
        ? <input disabled value={vm.names.get(line.ingredientId) ?? "Không có tên"} />
        : <InventoryPicker label="Nguyên liệu" required value={line.ingredientId}
          onPick={ingredientId => edit(i, { ingredientId })}
          options={items.filter(a => a.id === line.ingredientId || !used.has(a.id))
            .map(a => ({ id: a.id, name: a.name + " (" + (receipt ? a.purchaseUnit : a.baseUnit) + ")" }))} />}</label>
      <label>{count ? "Thực đếm · sổ " + number(line.bookQty) : receiving ? "Thực nhận" : sending ? "Số lượng chuyển" : "Số lượng"}
        {sent != null && <strong>Đã gửi: {number(sent)}</strong>}
        {sent != null && (line.quantity ?? 0) > sent && <small role="alert">Thực nhận vượt số đã gửi.</small>}
        {receipt && line.ingredientId && <strong>Hệ số theo phiếu: {number(draft.id
          ? data!.tickets.find(t => t.id === draft.id)?.lines.find(l => l.ingredientId === line.ingredientId)?.purchaseFactor
            ?? items.find(a => a.id === line.ingredientId)?.purchaseFactor
          : items.find(a => a.id === line.ingredientId)?.purchaseFactor)}</strong>}
        {item && <strong>Hiện có: {number(available)} {item.baseUnit}</strong>}
        {needsCount && <small className="warn">Cần nhập số đếm thực tế</small>}
        <input {...nonNegative} type="number" required={!count || needsCount}
          placeholder={count && !needsCount ? "Giữ " + number(line.bookQty) : undefined}
          min={count || receiving ? 0 : .001} max={receiving ? sent : available == null ? undefined : Math.max(0, available)}
          step=".001" value={line.quantity ?? ""}
          onChange={e => edit(i, { quantity: e.target.value === "" ? undefined : +e.target.value })} /></label>
      {available != null && (available <= 0 || (line.quantity ?? 0) > available) &&
        <small role="alert" className="warn">{available <= 0 ? "Không còn hàng trong kho." : sending ? "Số lượng chuyển vượt tồn kho." : "Số lượng hủy vượt tồn kho."}</small>}
      {(opening || receipt) && <label>Đơn giá (₫)<input {...nonNegative} type="number" min="0" required value={line.unitPrice ?? ""}
        onChange={e => edit(i, { unitPrice: e.target.value === "" ? undefined : +e.target.value })} /></label>}
      {receipt && <label>Hạn dùng<input type="date" value={line.expiryDate ?? ""}
        onChange={e => edit(i, { expiryDate: e.target.value || undefined })} /></label>}
      {!count && !receiving && <button type="button" disabled={draft.lines.length === 1 && tab !== "recipes"}
        onClick={() => setDraft({ ...draft, lines: draft.lines.filter((_, index) => i !== index) })}>Bỏ dòng</button>}
      </div>;
    })}
    {!vm.batch && <IngredientPager range={range} onChange={setPage} label="dòng nhập" />}
    {!vm.batch && !count && !receiving && <button type="button" onClick={() => {
      setDraft({ ...draft, lines: [...draft.lines, { ingredientId: "" }] });
      setPage(Math.ceil((draft.lines.length + 1) / ingredientPageSize));
    }}>+ Thêm dòng</button>}
    <button className="primary" disabled={!!vm.batchError}>{receiving ? "Xác nhận nhận hàng" : receipt ? "Lưu nháp" : count ? "Lưu số đếm" :
      tab === "transfers" ? "Gửi hàng" : tab === "wastes" ? "Ghi hủy" : tab === "recipes" ? "Lưu định lượng" : "Ghi tồn đầu kỳ"}</button>
    {draft.id && <button type="button" onClick={() => setDraft(blank())}>Đóng</button>}
    {count && draft.id && !vm.batch && <CancelCount vm={vm} id={draft.id} />}
  </form>;
}

// Hiển thị danh sách dòng nguyên liệu đã phân trang bên trong một phiếu kho
function TicketLines({ vm, t }: { vm: Inventory; t: Ticket }) {
  const { data, tab } = vm;
  const [page, setPage] = useState(1);
  const range = ingredientPage(t.lines.length, page);
  return <>
      {t.lines.slice(range.start, range.end).map(line => <div key={line.ingredientId}>{ticketName(data!, line.ingredientId, tab === "receipts", line.unit)} × {number(line.quantity)}
        {line.receivedQty != null && t.status === "CANCELLED" && " · hoàn " + number(line.receivedQty)}
        {line.receivedQty != null && t.status !== "CANCELLED" && " · nhận " + number(line.receivedQty)}
        {tab === "receipts" && " · " + number(line.unitPrice) + " ₫ " + (line.expiryDate || "")}</div>)}
    <IngredientPager range={range} onChange={setPage} label="dòng phiếu" />
  </>;
}

// Hiển thị nút xóa nháp cho phiếu kiểm kê đang ở trạng thái nháp
function CancelCount({ vm, id }: { vm: Inventory; id: string }) {
  if (!manageable(vm.role)) return null;
  const otherOpen = !!vm.draft.id && vm.draft.id !== id;
  const ticket = vm.data?.tickets.find(entry => entry.id === id);
  if (ticket && ticket.status !== "DRAFT") return null;
  const label = ticket ? date(ticket.startedAt) : id;
  return <button type="button" className="inv-cancel-count" disabled={vm.busy || otherOpen}
    title={otherOpen ? "Đóng phiếu đang nhập trước khi xóa nháp khác" : undefined}
    onClick={() => {
      if (window.confirm("Xóa nháp kiểm kê " + label + "? Phiếu sẽ được lưu ở trạng thái đã hủy. Tồn kho không thay đổi.")) {
        void vm.run(vm.root + "/" + id + "/cancel");
      }
    }}>Xóa nháp</button>;
}

// Hiển thị danh sách các phiếu nhập, kiểm kê hoặc chuyển kho kèm nút thao tác
export function Tickets({ vm }: { vm: Inventory }) {
  const { data, tab, branch, root, locations, run, setDraft } = vm;
  const range = ingredientPage(data!.tickets.length, vm.page);
  return <>{data!.tickets.slice(range.start, range.end).map(t => <article key={t.id}>
    <div><strong>{statuses[t.status]}</strong> · {date(t.startedAt)}
      {t.toBranchId && <p>{locations.find(l => l.id === t.branchId)?.name ?? t.branchId} → {locations.find(l => l.id === t.toBranchId)?.name ?? t.toBranchId}</p>}
      {t.supplierId && <p>{data!.suppliers.find(s => s.id === t.supplierId)?.name ?? "Nhà cung cấp không còn trong danh mục · " + t.supplierId}</p>}
      <p>{t.reason}</p>
      {tab === "receipts" && t.status === "DRAFT" && t.lines.some(l => !l.purchaseFactor) &&
        <p>Nháp cũ chưa có hệ số. Bấm Sửa để kiểm tra và lưu lại.</p>}
      <TicketLines vm={vm} t={t} />
    </div>
    <div>{t.status === "DRAFT" && <>
      <button onClick={() => setDraft(t)}>{tab === "counts" ? "Nhập số đếm" : "Sửa"}</button>
      {tab === "receipts" && <><button disabled={t.lines.some(l => !l.purchaseFactor)} onClick={() => run(root + "/" + t.id + "/confirm")}>Xác nhận</button>
        <button onClick={() => run(root + "/" + t.id + "/cancel")}>Hủy phiếu</button></>}
      {tab === "counts" && <CancelCount vm={vm} id={t.id} />}
      {tab === "counts" && t.reason && <button onClick={() => run(root + "/" + t.id + "/submit")}>Gửi kiểm kê</button>}
    </>}
    {t.status === "PENDING_APPROVAL" && vm.owner && <button onClick={() => run(root + "/" + t.id + "/approve")}>Duyệt</button>}
    {t.status === "IN_TRANSIT" && (branch === t.toBranchId
      ? <button onClick={() => setDraft(t)}>Nhận hàng</button>
      : <button onClick={() => run("/stock-transfers/" + t.id + "/cancel")}>Hủy chuyển</button>)}</div>
  </article>)}
    <IngredientPager range={range} onChange={vm.setPage} label="phiếu" />
  </>;
}
