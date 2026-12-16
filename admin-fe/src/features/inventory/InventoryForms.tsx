import { blank, date, number, statuses } from "./inventory";
import type { Inventory } from "./useInventory";

export function Catalog({ vm }: { vm: Inventory }) {
  const { tab, data, draft, items, owner, run, setDraft, submit } = vm;
  const ingredients = tab === "ingredients";
  const list = ingredients ? items : data!.suppliers;
  const current = list.find(row => row.id === draft.id);
  const item = items.find(row => row.id === draft.id);
  const supplier = data!.suppliers.find(row => row.id === draft.id);
  return <>
    {owner && <form key={tab + draft.id + vm.version} onSubmit={submit}>
      <label>Tên<input name="name" required defaultValue={current?.name} /></label>
      {ingredients ? <>
        <label>Đơn vị gốc<input name="baseUnit" required placeholder="g" defaultValue={item?.baseUnit} /></label>
        <label>Đơn vị mua<input name="purchaseUnit" required placeholder="kg" defaultValue={item?.purchaseUnit} /></label>
        <label>Hệ số quy đổi<input name="purchaseFactor" type="number" min=".001" step=".001" required defaultValue={item?.purchaseFactor ?? 1} /></label>
        <label>Tồn tối thiểu<input name="minStock" type="number" min="0" step=".001" required defaultValue={item?.minStock ?? 0} /></label>
      </> : <>
        <label>Điện thoại<input name="phone" type="tel" defaultValue={supplier?.phone} /></label>
        <label>Địa chỉ<input name="address" defaultValue={supplier?.address} /></label>
      </>}
      <button className="primary">{current ? "Lưu thay đổi" : "Thêm mới"}</button>
      {current && <button type="button" onClick={() => setDraft(blank())}>Bỏ sửa</button>}
    </form>}
    <table><thead><tr><th>Tên</th><th>{ingredients ? "Quy đổi" : "Điện thoại"}</th>
      <th>{ingredients ? "Tồn tối thiểu" : "Địa chỉ"}</th><th /></tr></thead>
      <tbody>{list.map(row => <tr key={row.id}><td>{row.name}</td>
        {"baseUnit" in row ? <><td>1 {row.purchaseUnit} = {row.purchaseFactor} {row.baseUnit}</td><td>{number(row.minStock)}</td></>
          : <><td>{row.phone}</td><td>{row.address}</td></>}
        <td>{owner && <>
          <button onClick={() => setDraft({ id: row.id, lines: [] })}>Sửa</button>
          <button onClick={() => window.confirm("Xóa " + row.name + "?") && run("/" + tab + "/" + row.id, "DELETE")}>Xóa</button>
        </>}</td></tr>)}</tbody></table>
  </>;
}

export function Editor({ vm }: { vm: Inventory }) {
  const { tab, draft, locations, items, data, setDraft, edit, submit, branch, upload } = vm;
  const receipt = tab === "receipts";
  const count = tab === "counts";
  const opening = tab === "opening";
  const receiving = tab === "transfers" && !!draft.id;
  if (count && !draft.id) return <button className="primary" onClick={() => vm.run(vm.root)}>Bắt đầu kiểm kê</button>;
  if (tab === "recipes" && (!draft.id || !vm.owner)) return null;
  return <form key={tab + draft.id + vm.version} onSubmit={submit}>
    {receipt && <label>Nhà cung cấp<select required name="supplierId" defaultValue={draft.supplierId ?? ""}>
      <option value="">Chọn nhà cung cấp</option>
      {data!.suppliers.map(s => <option key={s.id} value={s.id}>{s.name}</option>)}
    </select></label>}
    {tab === "transfers" && !receiving && <label>Nơi nhận<select required name="toBranchId" defaultValue="">
      <option value="">Chọn chi nhánh</option>
      {locations.filter(l => l.id !== branch).map(l => <option key={l.id} value={l.id}>{l.name}</option>)}
    </select></label>}
    {(count || tab === "wastes") && <label>Lý do<input required name="reason" defaultValue={draft.reason} /></label>}
    {opening && <label>Excel có tiêu đề, 3 cột theo thứ tự tên nguyên liệu, số lượng gốc, đơn giá gốc
      <input type="file" accept=".xlsx" onChange={e => upload(e.target.files?.[0])} /></label>}
    {draft.lines.map((line, i) => <div className="inv-line" key={i}>
      <label>Nguyên liệu<select required disabled={count || receiving} value={line.ingredientId}
        onChange={e => edit(i, { ingredientId: e.target.value })}>
        <option value="">Chọn nguyên liệu</option>
        {items.map(a => <option key={a.id} value={a.id}>{a.name} ({receipt ? a.purchaseUnit : a.baseUnit})</option>)}
      </select></label>
      <label>{count ? "Thực đếm · sổ " + number(line.bookQty) : receiving ? "Thực nhận" : "Số lượng"}
        <input type="number" required min={count || receiving ? 0 : .001} step=".001" value={line.quantity ?? ""}
          onChange={e => edit(i, { quantity: e.target.value === "" ? undefined : +e.target.value })} /></label>
      {(opening || receipt) && <label>Đơn giá (₫)<input type="number" min="0" required value={line.unitPrice ?? ""}
        onChange={e => edit(i, { unitPrice: e.target.value === "" ? undefined : +e.target.value })} /></label>}
      {receipt && <label>Hạn dùng<input type="date" value={line.expiryDate ?? ""}
        onChange={e => edit(i, { expiryDate: e.target.value || undefined })} /></label>}
      {!count && !receiving && <button type="button" disabled={draft.lines.length === 1 && tab !== "recipes"}
        onClick={() => setDraft({ ...draft, lines: draft.lines.filter((_, index) => i !== index) })}>Bỏ dòng</button>}
    </div>)}
    {!count && !receiving && <button type="button" onClick={() => setDraft({ ...draft, lines: [...draft.lines, { ingredientId: "" }] })}>+ Thêm dòng</button>}
    <button className="primary">{receiving ? "Xác nhận nhận hàng" : receipt ? "Lưu nháp" : count ? "Lưu số đếm" :
      tab === "transfers" ? "Gửi hàng" : tab === "wastes" ? "Ghi hủy" : tab === "recipes" ? "Lưu định lượng" : "Ghi tồn đầu kỳ"}</button>
    {draft.id && <button type="button" onClick={() => setDraft(blank())}>Đóng</button>}
  </form>;
}

export function Tickets({ vm }: { vm: Inventory }) {
  const { data, tab, branch, root, names, locations, run, setDraft } = vm;
  return <>{data!.tickets.map(t => <article key={t.id}>
    <div><strong>{statuses[t.status]}</strong> · {date(t.startedAt)}
      {t.toBranchId && <p>{locations.find(l => l.id === t.branchId)?.name} → {locations.find(l => l.id === t.toBranchId)?.name}</p>}
      {t.supplierId && <p>{data!.suppliers.find(s => s.id === t.supplierId)?.name}</p>}
      <p>{t.reason}</p>
      {t.lines.map(line => <div key={line.ingredientId}>{tab === "receipts"
        ? data!.items.find(i => i.id === line.ingredientId)?.name + " · " + data!.items.find(i => i.id === line.ingredientId)?.purchaseUnit
        : names.get(line.ingredientId)} × {number(line.quantity)}
        {line.receivedQty != null && " · nhận " + number(line.receivedQty)}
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
