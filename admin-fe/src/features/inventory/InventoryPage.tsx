import { InventoryPicker } from "./InventoryPicker";
import type { AdminSession } from "@/shared/auth";
import { ingredientPage, date, labels, manageable, movementLabels, number, tabs, stockFilters, stockStatus } from "./inventory";
import { useInventory, type Inventory } from "./useInventory";
import { IngredientPager, Catalog, Editor, ExcelTools, Tickets } from "./InventoryForms";
import "./inventory.css";

// Hiển thị bảng tồn kho nguyên liệu kèm tìm kiếm, lọc trạng thái và tạo kiểm kê
function StockTable({ vm }: { vm: Inventory }) {
  const range = ingredientPage(vm.rows.length, vm.page);
  return <>
    <form onSubmit={e => e.preventDefault()}>
      <label>Tìm nguyên liệu<input type="search" placeholder="Tên nguyên liệu" value={vm.search} onChange={e => { vm.setSearch(e.target.value); vm.setPage(1); }} /></label>
      <label>Trạng thái<select value={vm.stockFilter} onChange={e => {
        vm.setStockFilter(stockFilters[e.target.selectedIndex]);
        vm.setPage(1);
      }}>
        {stockFilters.map(status => <option key={status}>{status}</option>)}
      </select></label>
    </form>
    <table><thead><tr><th>Nguyên liệu</th><th>Tồn thực tế</th><th>Tối thiểu</th>
      {manageable(vm.role) && <th>Giá vốn / đơn vị</th>}<th>Trạng thái</th>{manageable(vm.role) && <th>Điều chỉnh</th>}</tr></thead>
      <tbody>{vm.rows.slice(range.start, range.end).map(row => <tr key={row.ingredientId}><td>{vm.names.get(row.ingredientId)}</td>
        <td>{number(row.quantity)}</td><td>{number(vm.items.find(i => i.id === row.ingredientId)?.minStock)}</td>
        {manageable(vm.role) && <td>{number(row.avgCost)} ₫</td>}
        <td><strong className={row.quantity <= 0 ? "warn inv-empty" : row.low ? "warn" : ""}>{stockStatus(row)}</strong></td>
        {manageable(vm.role) && <td><button type="button" onClick={() => vm.openAdjustment(row.ingredientId)}>Tạo phiếu kiểm kê</button></td>}
      </tr>)}</tbody>
    </table>
    <IngredientPager range={range} onChange={vm.setPage} />
    {!vm.rows.length && <p>Không có nguyên liệu phù hợp.{vm.owner && " Mở Nguyên liệu để thêm mới."}</p>}
  </>;
}

// Hiển thị báo cáo nhập xuất tồn hoặc thẻ kho lịch sử biến động theo khoảng ngày
function Reports({ vm }: { vm: Inventory }) {
  const today = new Date().toLocaleDateString("sv-SE");
  const summary = vm.tab === "report";
  const dates = new URLSearchParams(vm.filter?.dates);
  const entries = Object.entries(vm.report ?? {}).sort((a, b) => (a[1].WASTE || 0) - (b[1].WASTE || 0));
  const range = ingredientPage(summary ? entries.length : vm.history?.length ?? 0, vm.page);
  return <>
    <form key={JSON.stringify(vm.filter)} onSubmit={vm.query}>
      {!summary && <label>Nguyên liệu<InventoryPicker label="Nguyên liệu" name="ingredient"
        value={vm.filter?.ingredient} options={Array.from(vm.names, ([id, name]) => ({ id, name }))} /></label>}
      <label>Từ ngày<input required name="from" type="date" defaultValue={dates.get("from") ?? today.slice(0, 8) + "01"} /></label>
      <label>Đến ngày<input required name="to" type="date" defaultValue={dates.get("to") ?? today} /></label>
      {summary && vm.owner && <label><span><input type="checkbox" name="chain" defaultChecked={vm.filter?.chain} /> Toàn chuỗi</span></label>}
      <button className="primary">Xem dữ liệu</button>
    </form>
    {vm.report && <>
      <p>Sắp xếp theo số lượng hao hụt giảm dần. Số âm là xuất kho.</p>
      <table><thead><tr><th>Nguyên liệu</th>{Object.values(movementLabels).map(label => <th key={label}>{label}</th>)}</tr></thead>
        <tbody>{entries.slice(range.start, range.end).map(([id, row]) =>
          <tr key={id}><td>{vm.names.get(id) || id}</td>{Object.keys(movementLabels).map(k => <td key={k}>{number(row[k] || 0)}</td>)}</tr>)}</tbody></table>
    </>}
    {vm.history && <table><thead><tr><th>Thời điểm</th><th>Loại</th><th>Số lượng</th><th>Giá vốn</th><th>Ghi chú</th></tr></thead>
      <tbody>{vm.history.slice(range.start, range.end).map(row => <tr key={row.id}><td>{date(row.createdAt)}</td><td>{movementLabels[row.type]}</td>
        <td>{number(row.quantity)}</td><td>{number(row.unitCost)} ₫</td><td>{row.reason}</td></tr>)}</tbody></table>}
    <IngredientPager range={range} onChange={vm.setPage} label={summary ? "nguyên liệu" : "giao dịch"} />
    {(vm.history?.length === 0 || (vm.report && !entries.length)) && <p>Không có giao dịch.</p>}
  </>;
}

// Hiển thị bảng so sánh số phần món còn nấu được giữa tất cả chi nhánh
function Availability({ vm }: { vm: Inventory }) {
  const { dishes, availability } = vm.data!;
  const range = ingredientPage(dishes.length, vm.page);
  return <div className="inv-costs">
    <p>Mỗi cột là số phần còn nấu được tại một chi nhánh. Các món có thể dùng chung nguyên liệu.</p>
    <table><thead><tr><th>Món ăn</th>
      {availability.map(({ location }) => <th key={location.id}>{location.name}</th>)}
      <th>Tổng số phần</th></tr></thead>
      <tbody>{dishes.slice(range.start, range.end).map(dish => {
        const counts = availability.map(a => a.portions?.[dish.id]);
        const complete = counts.every(n => n != null);
        return <tr key={dish.id}><td>{dish.name}</td>
          {availability.map(({ location, portions }, index) => <td key={location.id}>
            {!portions ? "Lỗi tải kho" : counts[index] == null ? "—" :
              <span className={counts[index] === 0 ? "warn" : "inv-profit"}>{number(counts[index])}</span>}
          </td>)}
          <td>{dish.cost == null ? <span className="inv-missing">Chưa định lượng</span>
            : complete ? number(counts.reduce<number>((total, n) => total + (n ?? 0), 0)) : "Thiếu dữ liệu"}</td>
        </tr>;
      })}</tbody>
    </table>
  </div>;
}

// Hiển thị khu vực định lượng món ăn, giá vốn và lãi gộp theo chi nhánh
function Dishes({ vm }: { vm: Inventory }) {
  const range = ingredientPage(vm.data!.dishes.length, vm.page);
  return <>
    <section className="inv-recipes">
      <div className="inv-scope"><h3>Định lượng món ăn</h3>
        <strong>Áp dụng cho tất cả chi nhánh</strong></div>
      {vm.owner && <p>Chọn một món để sửa riêng hoặc nhập Excel nhiều món. Lưu sẽ thay toàn bộ công thức của từng món trong tệp.</p>}
      {vm.owner && <label>Món cần định lượng<InventoryPicker label="Món cần định lượng" disabled={!!vm.batch}
        value={vm.draft.id || ""} onPick={vm.chooseRecipe}
        options={[{ id: "", name: "Nhập Excel nhiều món" }, ...vm.data!.dishes]} /></label>}
      {vm.owner && !vm.draft.id && <ExcelTools vm={vm} />}
      <Editor vm={vm} />
    </section>
    <header>
      <div><h3>{vm.allBranches ? "Khả năng phục vụ theo chi nhánh" : "Giá vốn chi nhánh"}</h3>
        <p>Chọn một chi nhánh để xem giá vốn và lãi gộp. Công thức vẫn dùng chung.</p></div>
      {vm.locations.length > 0 && <label>Chi nhánh xem tồn và giá vốn
        <InventoryPicker label="Chi nhánh xem tồn và giá vốn" value={vm.allBranches ? "all" : vm.branch}
          onPick={vm.selectScope} options={[{ id: "all", name: "Tất cả chi nhánh" }, ...vm.locations.filter(l => l.accessible)]} />
      </label>}
    </header>
    {vm.allBranches ? <Availability vm={vm} /> : <div className="inv-costs"><table><thead><tr><th>Món ăn</th><th>Còn nấu được</th><th>Giá bán (₫)</th><th>Giá vốn (₫)</th><th>Lãi gộp (₫)</th></tr></thead>
      <tbody>{vm.data!.dishes.slice(range.start, range.end).map(d => <tr key={d.id}><td>{d.name}</td><td>{number(vm.data!.stocks.portions[d.id])}</td>
        <td>{number(d.price)}</td><td>{d.cost == null ? <span className="inv-missing">Chưa định lượng</span> : number(d.cost)}</td><td>{d.margin == null ? "—" : <span className={d.margin < 0 ? "warn" : "inv-profit"}>{number(d.margin)}</span>}</td></tr>)}</tbody></table></div>}
    <IngredientPager range={range} onChange={vm.setPage} label="món" />
  </>;
}

// Hiển thị các nút xuất dữ liệu Excel theo tab và quyền người dùng
function ExportTools({ vm }: { vm: Inventory }) {
  const { tab, owner, allBranches, exportFile } = vm;
  if (tab === "wastes" && !manageable(vm.role)) return null;
  const shared = tab === "ingredients" || tab === "suppliers";
  const pending = (tab === "report" && !vm.report) || (tab === "history" && !vm.history);
  const aggregate = tab === "report" && vm.filter?.chain;
  const comparison = tab === "recipes" && allBranches;
  return <div className="inv-export">
    {tab === "recipes" && <button type="button" onClick={() => exportFile("formulas")}>Xuất định lượng Excel</button>}
    <button type="button" disabled={pending} onClick={() => exportFile("current")}>
      {comparison ? "Xuất số phần theo chi nhánh" : tab === "recipes" ? "Xuất giá vốn Excel" : "Xuất dữ liệu Excel"}
    </button>
    {owner && !shared && !aggregate && <button type="button" disabled={pending} onClick={() => exportFile("chain")}>
      {tab === "recipes" ? "Xuất giá vốn toàn chuỗi" : "Xuất Excel toàn chuỗi"}
    </button>}
    {pending ? <small>Chọn kỳ và bấm Xem dữ liệu trước khi xuất.</small> :
      vm.batch && <small>Chỉ xuất dữ liệu đã lưu.</small>}
  </div>;
}

// Trang chính quản lý kho nguyên liệu với thanh tab nghiệp vụ và bộ lọc chi nhánh
export default function InventoryPage({ session }: { session: AdminSession }) {
  const vm = useInventory(session);
  const { tab, data, navigate, branch, busy } = vm;
  return <section className="inventory">
    <header><div><h1>Kho nguyên liệu</h1><p>{tab === "recipes" ? "Menu gốc và giá vốn" : "Quản lý theo chi nhánh"}</p></div>
      {tab !== "recipes" && vm.locations.length > 0 && <InventoryPicker label="Chi nhánh" disabled={busy} value={branch}
        onPick={id => navigate(tab, id)} options={vm.locations.filter(l => l.accessible)} />}
      <button disabled={busy} onClick={() => navigate(tab)}>Làm mới</button>
    </header>
    <nav>{tabs(vm.role).map(t => <button key={t} disabled={busy} aria-pressed={t === tab} onClick={() => navigate(t)}>
      {labels[t]}{t === "stocks" && vm.alerts > 0 && <b> {vm.alerts}</b>}</button>)}</nav>
    {vm.error && <p role="alert">{vm.error}</p>}
    {vm.notice && <p role="status">{vm.notice}</p>}
    {!branch && <p>Chưa chọn được chi nhánh.</p>}
    {branch && !data && !vm.error && <p>Đang tải dữ liệu…</p>}
    {data && <fieldset disabled={busy}>
      <div className="inv-title"><h2>{labels[tab]}</h2><ExportTools vm={vm} /></div>
      {tab === "stocks" ? <StockTable vm={vm} /> :
        tab === "ingredients" || tab === "suppliers" ? <Catalog vm={vm} /> :
          tab === "recipes" ? <Dishes vm={vm} /> :
            tab === "history" || tab === "report" ? <Reports vm={vm} /> :
              <><Editor vm={vm} />{!vm.batch && <Tickets vm={vm} />}</>}
    </fieldset>}
  </section>;
}
