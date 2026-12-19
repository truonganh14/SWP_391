import { ingredientPage, blank, date, number, statuses } from "./inventory";
import type { Inventory } from "./useInventory";
import { columns, editCell, hints, sheetFor } from "./inventoryExcel";
import type { ClipboardEvent, DragEvent, KeyboardEvent } from "react";

const nonNegative = {
  onKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (["-", "−", "+", "e", "E"].includes(event.key)) event.preventDefault();
  },
  onPaste(event: ClipboardEvent<HTMLInputElement>) {
    if (/[-−+eE]/.test(event.clipboardData.getData("text"))) event.preventDefault();
  },
  onDrop(event: DragEvent<HTMLInputElement>) {
    if (/[-−+eE]/.test(event.dataTransfer.getData("text"))) event.preventDefault();
  },
};

const numericColumns: Record<keyof typeof columns, number[]> = {
  ingredients: [3, 4], suppliers: [], menuRecipes: [2], recipes: [1], opening: [1, 2],
  receipts: [1, 2], wastes: [1], counts: [1], transfers: [1], receive: [1],
};

function transferStock(vm: Inventory, name: string) {
  const item = vm.items.find(i => i.name.trim().normalize().toLowerCase() === name.trim().normalize().toLowerCase());
  if (!item) return null;
  const stock = vm.data!.stocks.rows.find(s => s.ingredientId === item.id);
  return <small>Hiện có: {number(stock?.quantity ?? 0)} {item.baseUnit}</small>;
}

function CatalogAction({ item }: { item?: import("./inventory").Ingredient | import("./inventory").Supplier }) {
  if (!item) return <>Thêm mới</>;
  return <><strong>Ghi đè</strong><br />{"minStock" in item
    ? "Tối thiểu cũ " + item.minStock + " " + item.baseUnit + " · 1 " + item.purchaseUnit + " = " + item.purchaseFactor + " " + item.baseUnit
    : [item.phone, item.address].filter(Boolean).join(" · ")}</>;
}

function EditablePreview({ vm }: { vm: Inventory }) {
  const { batch, batchError, setBatch } = vm;
  if (!batch) return null;
  const headers = columns[batch.sheet];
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
    {batchError && <p role="alert">{batchError}</p>}
    {multi && <datalist id="inv-dishes">{vm.data!.dishes.map(d => <option key={d.id} value={d.name} />)}</datalist>}
    {!catalog && <datalist id="inv-ingredient-names">
      {vm.items.map(item => <option key={item.id} value={item.name} />)}
    </datalist>}
    <div className="inv-preview">
      <table>
        <thead><tr><th>Dòng</th>{catalog && batch.overwrite && <th>Thao tác</th>}{headers.map(label => <th key={label}>{label}</th>)}{multi && <th>Đơn vị gốc</th>}<th /></tr></thead>
        <tbody>{batch.rows.map((row, i) => <tr key={i} className={invalidRow === i + 2 ? "inv-invalid" : ""}>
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
        </tr>)}</tbody>
      </table>
    </div>
    <div className="inv-excel-actions">
      <button type="button" disabled={batch.rows.length >= 500}
        onClick={() => setBatch({ ...batch, rows: [...batch.rows, headers.map(() => "")] })}>+ Thêm dòng</button>
      {multi && !batchError && <>
        <div className="inv-recipe-tags">{vm.groups.map(g => <span key={g.id} className={g.existing ? "replace" : ""}>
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
    <EditablePreview vm={vm} />
  </div>;
}

export function IngredientPager({ range, onChange }: {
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
  return <div className="inv-pager" role="navigation" aria-label="Phân trang nguyên liệu">
    <span aria-live="polite">{start + 1}–{end} / {total} nguyên liệu · Trang {page}/{pages}</span>
    <button type="button" disabled={page === 1} onClick={() => onChange(page - 1)}>Trước</button>
    {numbers.map((n, i) => <span key={n}>
      {i > 0 && n - numbers[i - 1] > 1 && <span aria-hidden="true">… </span>}
      <button type="button" aria-label={`Trang ${n}`} aria-current={n === page ? "page" : undefined}
        className={n === page ? "primary" : undefined} onClick={() => onChange(n)}>{n}</button>
    </span>)}
    <button type="button" disabled={page === pages} onClick={() => onChange(page + 1)}>Sau</button>
  </div>;
}

export function Catalog({ vm }: { vm: Inventory }) {
  const { tab, data, draft, items, owner, run, setDraft, submit } = vm;
  const ingredients = tab === "ingredients";
  const list = ingredients ? items : data!.suppliers;
  const range = ingredientPage(list.length, vm.page);
  const visible = ingredients ? list.slice(range.start, range.end) : list;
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
    <table><thead><tr><th>Tên</th><th>{ingredients ? "Quy đổi" : "Điện thoại"}</th>
      <th>{ingredients ? "Tồn tối thiểu" : "Địa chỉ"}</th><th /></tr></thead>
      <tbody>{visible.map(row => <tr key={row.id}><td>{row.name}</td>
        {"baseUnit" in row ? <><td>1 {row.purchaseUnit} = {row.purchaseFactor} {row.baseUnit}</td><td>{number(row.minStock)}</td></>
          : <><td>{row.phone}</td><td>{row.address}</td></>}
        <td>{owner && !vm.batch && <>
          <button onClick={() => setDraft({ id: row.id, lines: [] })}>Sửa</button>
          <button onClick={() => window.confirm("Xóa " + row.name + "?") && run("/" + tab + "/" + row.id, "DELETE")}>Xóa</button>
        </>}</td></tr>)}</tbody></table>
    {ingredients && <IngredientPager range={range} onChange={vm.setPage} />}
  </>;
}

export function Editor({ vm }: { vm: Inventory }) {
  const { tab, draft, locations, items, data, setDraft, edit, submit, branch } = vm;
  const receipt = tab === "receipts";
  const count = tab === "counts";
  const opening = tab === "opening";
  const receiving = tab === "transfers" && !!draft.id;
  const original = receiving ? data?.tickets.find(ticket => ticket.id === draft.id) : undefined;
  const sending = tab === "transfers" && !receiving;
  if (count && !draft.id) return <button className="primary" onClick={() => vm.run(vm.root)}>Bắt đầu kiểm kê</button>;
  if (tab === "recipes" && (!draft.id || !vm.owner)) return null;
  return <form key={tab + draft.id + vm.version} onSubmit={submit}>
    <ExcelTools vm={vm} />
    {receipt && <label>Nhà cung cấp<select required name="supplierId" defaultValue={draft.supplierId ?? ""}>
      <option value="">Chọn nhà cung cấp</option>
      {data!.suppliers.map(s => <option key={s.id} value={s.id}>{s.name}</option>)}
    </select></label>}
    {sending && <label>Nơi nhận<select required name="toBranchId" defaultValue="">
      <option value="">Chọn chi nhánh</option>
      {locations.filter(l => l.id !== branch).map(l => <option key={l.id} value={l.id}>{l.name}</option>)}
    </select></label>}
    {(count || tab === "wastes") && <label>Lý do<input required name="reason" defaultValue={draft.reason} /></label>}
    {receiving && <p>Kiểm tra số lượng thực nhận trước khi xác nhận phiếu.</p>}
    {!vm.batch && draft.lines.map((line, i) => {
      const item = sending && items.find(a => a.id === line.ingredientId);
      const available = item ? data!.stocks.rows.find(s => s.ingredientId === item.id)?.quantity ?? 0 : undefined;
      const sent = original?.lines.find(sentLine => sentLine.ingredientId === line.ingredientId)?.quantity;
      const needsCount = count && (line.bookQty == null || line.bookQty < 0);
      return <div className="inv-line" key={i}>
      <label>Nguyên liệu<select required disabled={count || receiving} value={line.ingredientId}
        onChange={e => edit(i, { ingredientId: e.target.value })}>
        <option value="">Chọn nguyên liệu</option>
        {items.map(a => <option key={a.id} value={a.id}
          disabled={draft.lines.some((other, index) => index !== i && other.ingredientId === a.id)}>{a.name} ({receipt ? a.purchaseUnit : a.baseUnit})</option>)}
      </select></label>
      <label>{count ? "Thực đếm · sổ " + number(line.bookQty) : receiving ? "Thực nhận" : sending ? "Số lượng chuyển" : "Số lượng"}
        {sent != null && <strong>Đã gửi: {number(sent)}</strong>}
        {sent != null && (line.quantity ?? 0) > sent && <small role="alert">Thực nhận vượt số đã gửi.</small>}
        {item && <strong>Hiện có: {number(available)} {item.baseUnit}</strong>}
        {needsCount && <small className="warn">Cần nhập số đếm thực tế</small>}
        <input {...nonNegative} type="number" required={!count || needsCount}
          placeholder={count && !needsCount ? "Giữ " + number(line.bookQty) : undefined}
          min={count || receiving ? 0 : .001} max={receiving ? sent : available == null ? undefined : Math.max(0, available)}
          step=".001" value={line.quantity ?? ""}
          onChange={e => edit(i, { quantity: e.target.value === "" ? undefined : +e.target.value })} /></label>
      {available != null && (available <= 0 || (line.quantity ?? 0) > available) &&
        <small role="alert" className="warn">{available <= 0 ? "Không còn hàng để chuyển." : "Số lượng chuyển vượt tồn kho."}</small>}
      {(opening || receipt) && <label>Đơn giá (₫)<input {...nonNegative} type="number" min="0" required value={line.unitPrice ?? ""}
        onChange={e => edit(i, { unitPrice: e.target.value === "" ? undefined : +e.target.value })} /></label>}
      {receipt && <label>Hạn dùng<input type="date" value={line.expiryDate ?? ""}
        onChange={e => edit(i, { expiryDate: e.target.value || undefined })} /></label>}
      {!count && !receiving && <button type="button" disabled={draft.lines.length === 1 && tab !== "recipes"}
        onClick={() => setDraft({ ...draft, lines: draft.lines.filter((_, index) => i !== index) })}>Bỏ dòng</button>}
      </div>;
    })}
    {!vm.batch && !count && !receiving && <button type="button" onClick={() => setDraft({ ...draft, lines: [...draft.lines, { ingredientId: "" }] })}>+ Thêm dòng</button>}
    <button className="primary" disabled={!!vm.batchError}>{receiving ? "Xác nhận nhận hàng" : receipt ? "Lưu nháp" : count ? "Lưu số đếm" :
      tab === "transfers" ? "Gửi hàng" : tab === "wastes" ? "Ghi hủy" : tab === "recipes" ? "Lưu định lượng" : "Ghi tồn đầu kỳ"}</button>
    {draft.id && <button type="button" onClick={() => setDraft(blank())}>Đóng</button>}
  </form>;
}

function ticketLabel(items: Inventory["items"], id: string, purchase: boolean) {
  const item = items.find(entry => entry.id === id);
  if (!item) return "Nguyên liệu không còn trong danh mục · " + id;
  return purchase ? item.name + " · " + item.purchaseUnit : item.name + " (" + item.baseUnit + ")";
}

export function Tickets({ vm }: { vm: Inventory }) {
  const { data, tab, branch, root, locations, run, setDraft } = vm;
  return <>{data!.tickets.map(t => <article key={t.id}>
    <div><strong>{statuses[t.status]}</strong> · {date(t.startedAt)}
      {t.toBranchId && <p>{locations.find(l => l.id === t.branchId)?.name ?? t.branchId} → {locations.find(l => l.id === t.toBranchId)?.name ?? t.toBranchId}</p>}
      {t.supplierId && <p>{data!.suppliers.find(s => s.id === t.supplierId)?.name ?? "Nhà cung cấp không còn trong danh mục · " + t.supplierId}</p>}
      <p>{t.reason}</p>
      {t.lines.map(line => <div key={line.ingredientId}>{ticketLabel(data!.items, line.ingredientId, tab === "receipts")} × {number(line.quantity)}
        {line.receivedQty != null && t.status === "CANCELLED" && " · hoàn " + number(line.receivedQty)}
        {line.receivedQty != null && t.status !== "CANCELLED" && " · nhận " + number(line.receivedQty)}
        {tab === "receipts" && " · " + number(line.unitPrice) + " ₫ " + (line.expiryDate || "")}</div>)}
    </div>
    <div>{t.status === "DRAFT" && <>
      <button onClick={() => setDraft(t)}>{tab === "counts" ? "Nhập số đếm" : "Sửa"}</button>
      {tab === "receipts" && <><button onClick={() => run(root + "/" + t.id + "/confirm")}>Xác nhận</button>
        <button onClick={() => run(root + "/" + t.id + "/cancel")}>Hủy phiếu</button></>}
      {tab === "counts" && t.reason && <button onClick={() => run(root + "/" + t.id + "/submit")}>Gửi kiểm kê</button>}
    </>}
    {t.status === "PENDING_APPROVAL" && vm.owner && <button onClick={() => run(root + "/" + t.id + "/approve")}>Duyệt</button>}
    {t.status === "IN_TRANSIT" && (branch === t.toBranchId
      ? <button onClick={() => setDraft(t)}>Nhận hàng</button>
      : <button onClick={() => run("/stock-transfers/" + t.id + "/cancel")}>Hủy chuyển</button>)}</div>
  </article>)}</>;
}
