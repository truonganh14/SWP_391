import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const { chromium } = require(process.env.DINEAURA_PLAYWRIGHT_MODULE || "playwright");
const frontend = process.env.DINEAURA_TEST_FRONTEND || "http://localhost:3001";
const backend = process.env.DINEAURA_TEST_BACKEND;
assert.ok(backend && ["localhost", "127.0.0.1"].includes(new URL(backend).hostname),
  "Set DINEAURA_TEST_BACKEND to a local Spring Boot instance using a disposable database.");
const run = randomUUID().slice(0, 12);

async function provision(label) {
  const email = `room-table-${randomUUID()}@example.test`;
  const password = `Test-${randomUUID()}-1`;
  async function post(path, body, expectedStatus, token) {
    const headers = { "Content-Type": "application/json" };
    if (token) headers.Authorization = `Bearer ${token}`;
    const response = await fetch(`${backend}${path}`, { method: "POST", headers, body: JSON.stringify(body) });
    assert.equal(response.status, expectedStatus, path);
    return response.json();
  }
  await post("/auth/signup", { email, password, name: "Room/Table test owner" }, 201);
  const { accessToken } = await post("/auth/login", { email, password }, 200);
  const { data: restaurant } = await post("/api/restaurants/", { name: `Nhà hàng ${label} ${run}` }, 201, accessToken);
  const branchName = `Chi nhánh ${label}`;
  const { data: branch } = await post("/api/branches/", {
    name: branchName, address: "Đường Nguyễn Huệ", phone: "0901234567",
    openningHours: [{ dayOfWeek: "Monday", openTime: "09:00", closeTime: "18:00" }],
  }, 201, accessToken);
  return { email, password, restaurant, branch };
}

const owner = await provision("Chính");
const other = await provision("Khác");
const browser = await chromium.launch({ executablePath: process.env.DINEAURA_CHROMIUM });
const page = await browser.newPage({ viewport: { width: 1440, height: 900 } });
const failedResponses = [];
page.on("response", (response) => {
  if (response.url().startsWith(backend) && response.status() >= 400) {
    failedResponses.push(`${response.request().method()} ${new URL(response.url()).pathname} ${response.status()}`);
  }
});
try {
  page.setDefaultTimeout(12_000);
  const errors = [];
  page.on("pageerror", (error) => errors.push(error.message));
  const button = (name, root = page) => root.getByRole("button", { name, exact: true });
  const dialog = page.getByRole("dialog");
  const area = (label) => page.getByRole("article", { name: label, exact: true });
  const card = (label, root = page) => root.locator(".rt-table-card").filter({ has: page.getByRole("heading", { name: label, exact: true }) });
  const heading = (label, root = page) => root.getByRole("heading", { name: label, exact: true });
  const stat = (label) => page.locator(".branch-stat").filter({ has: heading(label) }).locator("strong");

  async function menu(label, action, root = page) {
    await button(`Thao tác ${label}`, root).click();
    await button(action, root).click();
  }

  async function addRoom(name) {
    await button("Thêm Khu Vực").click();
    await dialog.getByLabel("Tên khu vực").fill(name);
    await button("Tạo khu vực", dialog).click();
    await area(name).waitFor();
  }

  async function addTable(room, name) {
    await button("Thêm Bàn", area(room)).click();
    await dialog.getByLabel("Tên bàn").fill(name);
    await button("Tạo bàn", dialog).click();
    await card(name, area(room)).waitFor();
  }

  await page.goto(`${frontend}/login`);
  await page.getByLabel("Email").fill(owner.email);
  await page.getByLabel("Mật khẩu").fill(owner.password);
  await button("Đăng nhập").click();
  await page.waitForURL(/\/dashboard$/);
  await page.getByRole("link", { name: "Chi Nhánh", exact: true }).click();
  await button(`Quản lý ${owner.branch.name}`).click();
  await dialog.getByRole("link", { name: "Quản lý phòng/bàn" }).click();
  await page.waitForURL(/\/rooms-tables$/);
  await page.getByRole("heading", { name: owner.branch.name, level: 1, exact: true }).waitFor();
  const roomUrl = page.url();
  assert.match(roomUrl, new RegExp(`/dashboard/branches/${owner.branch.id}/rooms-tables$`));
  await page.getByText("Chi nhánh chưa có khu vực nào.").waitFor();

  await button("Thêm khu vực đầu tiên").click();
  await dialog.getByLabel("Tên khu vực").fill("   ");
  await button("Tạo khu vực", dialog).click();
  await dialog.getByText("Vui lòng nhập tên.").waitFor();
  await dialog.getByLabel("Tên khu vực").fill("Khu Máy Lạnh");
  await button("Tạo khu vực", dialog).click();
  await area("Khu Máy Lạnh").waitFor();
  await addRoom("Sân thượng");
  await menu("Sân thượng", "Sửa khu vực");
  await dialog.getByLabel("Tên khu vực").fill("Sân vườn");
  await button("Lưu", dialog).click();
  await area("Sân vườn").waitFor();

  await button("Thêm Bàn", area("Khu Máy Lạnh")).click();
  await dialog.getByLabel("Tên bàn").fill("Bàn 01");
  await dialog.getByLabel("Sức chứa (người)").fill("2.5");
  await button("Tạo bàn", dialog).click();
  await dialog.getByText(/Sức chứa phải là số nguyên/).waitFor();
  await dialog.getByLabel("Sức chứa (người)").fill("4");
  await button("Tạo bàn", dialog).dblclick();
  await card("Bàn 01").waitFor();
  assert.equal(await card("Bàn 01").count(), 1);
  await addTable("Khu Máy Lạnh", "Bàn 02");
  await stat("Tổng số bàn").filter({ hasText: /^2$/ }).waitFor();
  assert.equal(await stat("Đang trống").textContent(), "2");
  assert.equal(await stat("Đang có khách").textContent(), "—");
  assert.equal(await stat("Đã đặt trước").textContent(), "—");
  await card("Bàn 01").getByText("Chưa tạo mã QR").waitFor();

  await menu("Bàn 01", "Chỉnh sửa bàn");
  assert.equal(await dialog.getByLabel("Sức chứa (người)").inputValue(), "4");
  await dialog.getByLabel("Sức chứa (người)").fill("6");
  await button("Lưu", dialog).click();
  await card("Bàn 01").getByText("6 người").waitFor();
  await menu("Bàn 01", "Giữ bàn");
  await button("Xác nhận giữ bàn", dialog).click();
  await card("Bàn 01").getByText("Đang giữ").waitFor();
  await button("Trống").click();
  await card("Bàn 01").waitFor({ state: "hidden" });
  await card("Bàn 02").waitFor();
  await button("Tất cả").click();
  await menu("Bàn 01", "Giải phóng bàn");
  await button("Xác nhận giải phóng bàn", dialog).click();
  await card("Bàn 01").getByText("Trống", { exact: true }).waitFor();

  await menu("Khu Máy Lạnh", "Chuyển bàn");
  await dialog.getByLabel("Bàn 01", { exact: true }).check();
  await dialog.getByLabel("Bàn 02", { exact: true }).check();
  await dialog.getByLabel("Khu vực đích").selectOption({ label: "Sân vườn" });
  await button("Xác nhận chuyển bàn", dialog).click();
  await card("Bàn 01", area("Sân vườn")).waitFor();
  await card("Bàn 02", area("Sân vườn")).waitFor();
  await area("Khu Máy Lạnh").getByText("0 bàn · 0 trống").waitFor();
  await area("Sân vườn").getByText("2 bàn · 2 trống").waitFor();

  const showHidden = page.getByLabel("Hiển thị khu vực / bàn đã ẩn");
  await menu("Bàn 01", "Vô hiệu hóa bàn");
  await button("Xác nhận vô hiệu hóa bàn", dialog).click();
  await card("Bàn 01").waitFor({ state: "hidden" });
  await card("Bàn 02").waitFor();
  await showHidden.check();
  await card("Bàn 01").getByText("Đã ẩn", { exact: true }).waitFor();
  await menu("Bàn 01", "Kích hoạt bàn");
  await button("Xác nhận kích hoạt bàn", dialog).click();
  await card("Bàn 01").getByText("Trống", { exact: true }).waitFor();
  await menu("Sân vườn", "Ẩn khu vực");
  await button("Xác nhận ẩn khu vực", dialog).click();
  await heading("Đã ẩn").waitFor();
  await card("Bàn 02").getByText("Khu vực đã ẩn").waitFor();
  await area("Sân vườn").getByText("2 bàn · 0 trống").waitFor();
  await showHidden.uncheck();
  await area("Sân vườn").waitFor({ state: "hidden" });
  await showHidden.check();
  await button("Kích hoạt khu vực", area("Sân vườn")).click();
  await button("Xác nhận kích hoạt khu vực", dialog).click();
  await area("Sân vườn").getByText("2 bàn · 2 trống").waitFor();

  for (const width of [1440, 1280, 1024, 768, 390]) {
    await page.setViewportSize({ width, height: 850 });
    await button("Thao tác Bàn 01").click();
    const popup = await button("Chỉnh sửa bàn").boundingBox();
    assert.ok(popup && popup.x >= 0 && popup.x + popup.width <= width + 1, `Action menu overflow at ${width}px`);
    await button("Chỉnh sửa bàn").click();
    const overflow = await dialog.evaluate((element) => ({
      modal: element.scrollWidth - element.clientWidth,
      main: document.querySelector("main").scrollWidth - document.querySelector("main").clientWidth,
    }));
    assert.ok(overflow.main <= 1 && overflow.modal <= 1, `Horizontal overflow at ${width}px`);
    await button("Hủy", dialog).click();
  }

  const roomEndpoint = `${backend}/api/rooms/${owner.branch.id}`;
  let disconnect;
  const waitingForNetwork = new Promise((resolve) => { disconnect = resolve; });
  const failRoomsRead = async (route) => {
    await waitingForNetwork;
    await route.abort();
  };
  await page.route(roomEndpoint, failRoomsRead);
  await page.reload({ waitUntil: "domcontentloaded" });
  await page.getByRole("status", { name: "Đang tải khu vực và bàn" }).waitFor();
  disconnect();
  await page.getByRole("alert").filter({ hasText: "Không thể kết nối máy chủ" }).waitFor();
  await page.unroute(roomEndpoint, failRoomsRead);
  await button("Thử lại").click();
  await card("Bàn 02", area("Sân vườn")).waitFor();
  assert.equal(page.url(), roomUrl);

  const createEndpoint = `${backend}/api/rooms/`;
  const offlineWrite = (route) => route.request().method() === "POST" ? route.abort() : route.continue();
  await page.route(createEndpoint, offlineWrite);
  await button("Thêm Khu Vực").click();
  await dialog.getByLabel("Tên khu vực").fill("Khu chưa đồng bộ");
  await button("Tạo khu vực", dialog).click();
  await dialog.getByRole("alert").filter({ hasText: "Không thể kết nối máy chủ" }).waitFor();
  assert.equal(await dialog.getByLabel("Tên khu vực").inputValue(), "Khu chưa đồng bộ");
  assert.equal(await button("Tạo khu vực", dialog).isDisabled(), true);
  await page.unroute(createEndpoint, offlineWrite);
  await button("Đóng và tải lại", dialog).click();
  await card("Bàn 02", area("Sân vườn")).waitFor();
  assert.equal(await area("Khu chưa đồng bộ").count(), 0);

  await page.goto(roomUrl.replace(owner.branch.id, "invalid"));
  await heading("Mã chi nhánh không hợp lệ").waitFor();
  await page.goto(roomUrl.replace(owner.branch.id, other.branch.id));
  await page.getByRole("alert").filter({ hasText: "Không tìm thấy chi nhánh trong phạm vi truy cập." }).waitFor();
  assert.equal(await heading(other.branch.name).count(), 0);
  await page.goto(roomUrl.replace(owner.restaurant.slug, other.restaurant.slug));
  await heading("Không tìm thấy trang").waitFor();
  assert.deepEqual(errors, []);
  console.log("Room/Table flow passed against Spring Boot and MongoDB at 1440, 1280, 1024, 768 and 390 px.");
} catch (error) {
  console.error("Browser page", new URL(page.url()).pathname);
  console.error("Alerts", await page.getByRole("alert").allTextContents());
  console.error("HTTP errors", failedResponses);
  throw error;
} finally {
  await browser.close();
}
