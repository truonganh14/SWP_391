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

async function api(method, path, body, expectedStatus, token) {
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body !== undefined) headers["Content-Type"] = "application/json";
  const response = await fetch(`${backend}${path}`, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  assert.equal(response.status, expectedStatus, `${method} ${path}`);
  return response.json();
}

const email = `table-status-${randomUUID()}@example.test`;
const password = `Test-${randomUUID()}-1`;
await api("POST", "/auth/signup", { email, password, name: "Diagram Owner" }, 201);
const { accessToken } = await api("POST", "/auth/login", { email, password }, 200);
const { data: restaurant } = await api("POST", "/api/restaurants/", { name: `Diagram Rest ${run}` }, 201, accessToken);
const { data: branch1 } = await api("POST", "/api/branches/", {
  name: "Chi nhánh 1", address: "18 Nguyễn Huệ", phone: "0901234567",
  openningHours: [{ dayOfWeek: "Monday", openTime: "09:00", closeTime: "18:00" }],
}, 201, accessToken);
const { data: branch2 } = await api("POST", "/api/branches/", {
  name: "Chi nhánh 2", address: "22 Lê Lợi", phone: "0907654321",
  openningHours: [{ dayOfWeek: "Monday", openTime: "09:00", closeTime: "18:00" }],
}, 201, accessToken);

const { data: daisyRoom } = await api("POST", "/api/rooms/", { branchId: branch1.id, name: "Daisy Room" }, 200, accessToken);
const { data: lilyRoom } = await api("POST", "/api/rooms/", { branchId: branch1.id, name: "Lily Room" }, 200, accessToken);
const { data: table1 } = await api("POST", "/api/tables/", { branchId: branch1.id, roomId: daisyRoom.id, name: "Bàn 01", capacity: 4 }, 201, accessToken);
await api("POST", "/api/tables/", { branchId: branch1.id, roomId: lilyRoom.id, name: "Bàn 02", capacity: 6 }, 201, accessToken);

const browser = await chromium.launch({ executablePath: process.env.DINEAURA_CHROMIUM });
const page = await browser.newPage({ viewport: { width: 1440, height: 900 } });
try {
  page.setDefaultTimeout(12_000);
  const errors = [];
  page.on("pageerror", (error) => errors.push(error.message));

  await page.goto(`${frontend}/login`);
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Mật khẩu").fill(password);
  await page.getByRole("button", { name: "Đăng nhập", exact: true }).click();
  await page.waitForURL(/\/dashboard$/);

  // Navigate to Bàn & Đơn Hàng -> Table Status Diagram
  await page.getByRole("link", { name: "Bàn & Đơn Hàng", exact: true }).click();
  await page.waitForURL(new RegExp(`/${restaurant.slug}/dashboard/tables$`));
  await page.getByRole("heading", { name: "Sơ Đồ Trạng Thái Bàn", exact: true }).waitFor();
  await page.getByText("Đang hoạt động", { exact: true }).waitFor();

  // TEST 01-04: Initial snapshot, rooms, and empty detail panel
  await page.getByText("Chọn bàn để xem thông tin", { exact: true }).waitFor();
  await page.getByRole("button", { name: /Daisy Room/ }).waitFor();
  await page.getByRole("button", { name: /Lily Room/ }).waitFor();
  await page.getByRole("article", { name: "Bàn 01, Trống" }).waitFor();
  await page.getByRole("article", { name: "Bàn 02, Trống" }).waitFor();

  // TEST 12-15: Select table -> detail panel opens
  await page.getByRole("article", { name: "Bàn 01, Trống" }).locator(".ts-card-select").click();
  await page.getByRole("complementary", { name: "Chi tiết Bàn 01" }).waitFor();

  // TEST 17-20: Backend mutation broadcasts STOMP event -> UI updates WITHOUT refresh!
  await api("PUT", "/api/tables/change-availability", { tableId: table1.id, isAvailable: false }, 200, accessToken);
  await page.getByRole("article", { name: "Bàn 01, Có khách" }).waitFor();
  await page.getByRole("complementary", { name: "Chi tiết Bàn 01" }).getByText("Đang mở", { exact: true }).waitFor();

  // TEST 06-11: Filter by status, room, and search
  await page.getByRole("button", { name: /Có khách/ }).click();
  await page.getByRole("article", { name: "Bàn 01, Có khách" }).waitFor();
  assert.equal(await page.getByRole("article", { name: "Bàn 02, Trống" }).count(), 0);
  await page.getByRole("button", { name: "Xóa bộ lọc", exact: true }).click();
  await page.getByRole("searchbox", { name: "Tìm bàn" }).fill("lily");
  await page.getByRole("article", { name: "Bàn 02, Trống" }).waitFor();
  await page.getByRole("button", { name: "Xóa tìm kiếm", exact: true }).click();

  // TEST 16 & 25: Switch branch clears selection and switches subscription
  await page.getByLabel("Chọn chi nhánh").selectOption(branch2.id);
  await page.getByText("Chưa có phòng hoặc bàn.", { exact: true }).waitFor();
  await page.getByText("Chọn bàn để xem thông tin", { exact: true }).waitFor();

  // Switch back to branch1 and verify responsive layouts at 5 breakpoints
  await page.getByLabel("Chọn chi nhánh").selectOption(branch1.id);
  await page.getByRole("article", { name: "Bàn 01, Có khách" }).waitFor();
  for (const width of [1440, 1280, 1024, 768, 390]) {
    await page.setViewportSize({ width, height: 850 });
    const overflow = await page.evaluate(() => ({
      doc: document.documentElement.scrollWidth - document.documentElement.clientWidth,
      main: document.querySelector("main").scrollWidth - document.querySelector("main").clientWidth,
    }));
    assert.ok(overflow.doc <= 1 && overflow.main <= 1, `Horizontal overflow at ${width}px: ${JSON.stringify(overflow)}`);
  }

  // TEST 32: Cross-tenant slug returns 404
  await page.goto(`${frontend}/foreign-tenant/dashboard/tables`);
  await page.getByRole("heading", { name: "Không tìm thấy trang" }).waitFor();

  assert.deepEqual(errors, []);
  console.log("Table Status Diagram flow passed against live WF2-10 STOMP + Snapshot API across 5 viewports.");
} finally {
  await browser.close();
}
