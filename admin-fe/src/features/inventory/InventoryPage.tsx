import type { AdminSession } from "@/shared/auth";
import { date, labels, manageable, movementLabels, number, tabs } from "./inventory";
import { useInventory, type Inventory } from "./useInventory";
import { Catalog, Editor, Tickets } from "./InventoryForms";
import "./inventory.css";

function StockTable({ vm }: { vm: Inventory }) {
  return <>
    <form onSubmit={e => e.preventDefault()}>
      <label>Tìm nguyên liệu<input type="search" placeholder="Tên nguyên liệu" value={vm.search} onChange={e => vm.setSearch(e.target.value)} /></label>
      <label><span><input type="checkbox" checked={vm.low} onChange={e => vm.setLow(e.target.checked)} /> Chỉ hiện tồn thấp</span></label>
    </form>
    <table><thead><tr><th>Nguyên liệu</th><th>Tồn thực tế</th><th>Tối thiểu</th>
      {manageable(vm.role) && <th>Giá vốn / đơn vị</th>}<th>Trạng thái</th></tr></thead>
      <tbody>{vm.rows.map(row => <tr key={row.ingredientId}><td>{vm.names.get(row.ingredientId)}</td>
        <td>{number(row.quantity)}</td><td>{number(vm.items.find(i => i.id === row.ingredientId)?.minStock)}</td>
        {manageable(vm.role) && <td>{number(row.avgCost)} ₫</td>}
        <td><strong className={row.low ? "warn" : ""}>{row.quantity < 0 ? "Âm kho" : row.low ? "Tồn thấp" : "Đủ hàng"}</strong></td></tr>)}</tbody>
    </table>
    {!vm.rows.length && <p>Không có nguyên liệu phù hợp.{vm.owner && " Mở Nguyên liệu để thêm mới."}</p>}
  </>;
}

function Reports({ vm }: { vm: Inventory }) {
  const today = new Date().toLocaleDateString("sv-SE");
  const summary = vm.tab === "report";
  return <>
    <form onSubmit={vm.query}>
      {!summary && <label>Nguyên liệu<select name="ingredient" required>{vm.items.map(i =>
        <option key={i.id} value={i.id}>{vm.names.get(i.id)}</option>)}</select></label>}
      <label>Từ ngày<input required name="from" type="date" defaultValue={today.slice(0, 8) + "01"} /></label>
      <label>Đến ngày<input required name="to" type="date" defaultValue={today} /></label>
      {summary && vm.owner && <label><span><input type="checkbox" name="chain" /> Toàn chuỗi</span></label>}
      <button className="primary">Xem dữ liệu</button>
    </form>
    {vm.report && <>
      <p>Sắp xếp theo số lượng hao hụt giảm dần. Số âm là xuất kho.</p>
      <table><thead><tr><th>Nguyên liệu</th>{Object.values(movementLabels).map(label => <th key={label}>{label}</th>)}</tr></thead>
        <tbody>{Object.entries(vm.report).sort((a, b) => (a[1].WASTE || 0) - (b[1].WASTE || 0)).map(([id, row]) =>
          <tr key={id}><td>{vm.names.get(id) || id}</td>{Object.keys(movementLabels).map(k => <td key={k}>{number(row[k] || 0)}</td>)}</tr>)}</tbody></table>
    </>}
    {vm.history && <table><thead><tr><th>Thời điểm</th><th>Loại</th><th>Số lượng</th><th>Giá vốn</th><th>Ghi chú</th></tr></thead>
      <tbody>{vm.history.map(row => <tr key={row.id}><td>{date(row.createdAt)}</td><td>{movementLabels[row.type]}</td>
        <td>{number(row.quantity)}</td><td>{number(row.unitCost)} ₫</td><td>{row.reason}</td></tr>)}</tbody></table>}
    {(vm.history?.length === 0 || (vm.report && !Object.keys(vm.report).length)) && <p>Không có giao dịch.</p>}
  </>;
}

function Dishes({ vm }: { vm: Inventory }) {
  return <>
    {vm.owner && <label>Món cần định lượng<select value={vm.draft.id || ""} onChange={e => vm.chooseRecipe(e.target.value)}>
      <option value="">Chọn món</option>{vm.data!.dishes.map(d => <option key={d.id} value={d.id}>{d.name}</option>)}
    </select></label>}
    <Editor vm={vm} />
    <table><thead><tr><th>Món ăn</th><th>Còn nấu được</th><th>Giá bán (₫)</th><th>Giá vốn (₫)</th><th>Lãi gộp (₫)</th></tr></thead>
      <tbody>{vm.data!.dishes.map(d => <tr key={d.id}><td>{d.name}</td><td>{number(vm.data!.stocks.portions[d.id])}</td>
        <td>{number(d.price)}</td><td>{d.cost == null ? "Chưa định lượng" : number(d.cost)}</td><td>{number(d.margin)}</td></tr>)}</tbody></table>
  </>;
}

export default function InventoryPage({ session }: { session: AdminSession }) {
  const vm = useInventory(session);
  const { tab, data, navigate, branch, busy } = vm;
  return <section className="inventory">
    <header><div><h1>Kho nguyên liệu</h1><p>Quản lý theo chi nhánh</p></div>
      {vm.locations.length > 0 && <select aria-label="Chi nhánh" disabled={busy} value={branch} onChange={e => navigate(tab, e.target.value)}>
        {vm.locations.filter(l => l.accessible).map(l => <option key={l.id} value={l.id}>{l.name}</option>)}
      </select>}
      <button disabled={busy} onClick={() => navigate(tab)}>Làm mới</button>
    </header>
    <nav>{tabs(vm.role).map(t => <button key={t} disabled={busy} aria-pressed={t === tab} onClick={() => navigate(t)}>
      {labels[t]}{t === "stocks" && vm.alerts > 0 && <b> {vm.alerts}</b>}</button>)}</nav>
    {vm.error && <p role="alert">{vm.error}</p>}
    {vm.notice && <p role="status">{vm.notice}</p>}
    {!branch && <p>Chưa chọn được chi nhánh.</p>}
    {branch && !data && !vm.error && <p>Đang tải dữ liệu…</p>}
    {data && <fieldset disabled={busy}>
      <h2>{labels[tab]}</h2>
      {tab === "stocks" ? <StockTable vm={vm} /> :
        tab === "ingredients" || tab === "suppliers" ? <Catalog vm={vm} /> :
        tab === "recipes" ? <Dishes vm={vm} /> :
        tab === "history" || tab === "report" ? <Reports vm={vm} /> :
        <><Editor vm={vm} /><Tickets vm={vm} /></>}
    </fieldset>}
  </section>;
}
