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
const { data: table2 } = await api("POST", "/api/tables/", { branchId: branch1.id, roomId: lilyRoom.id, name: "Bàn 02", capacity: 6 }, 201, accessToken);

const browser = await chromium.launch({ executablePath: process.env.DINEAURA_CHROMIUM });
const page = await browser.newPage({ viewport: { width: 1440, height: 900 } });
try {
  page.setDefaultTimeout(12_000);
  const errors = [];
  page.on("pageerror", (error) => errors.push(error.message));
  const snapshotPath = `/api/branches/${branch1.id}/table-status`;
  const roomsPath = `/api/rooms/${branch1.id}`;
  const requests = [];
  page.on("request", (request) => requests.push(new URL(request.url()).pathname));
  const count = (path) => requests.filter((request) => request === path).length;
  const roomTab = (target, name) => target.getByRole("navigation", { name: "Lọc theo phòng" }).getByRole("button", { name });
  let socket;
  let dropEventFor;
  await page.routeWebSocket("**/ws/table-status", (route) => {
    socket = route;
    const server = route.connectToServer();
    server.onMessage((message) => {
      if (dropEventFor && typeof message === "string" && message.startsWith("MESSAGE") && message.includes(dropEventFor)) {
        dropEventFor = undefined;
      } else {
        route.send(message);
      }
    });
  });

  await page.goto(`${frontend}/login`);
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Mật khẩu").fill(password);
  await page.getByRole("button", { name: "Đăng nhập", exact: true }).click();
  await page.waitForURL(/\/dashboard$/);

  await page.goto(`${frontend}/${restaurant.slug}/dashboard/tables`);
  await page.waitForURL(new RegExp(`/${restaurant.slug}/dashboard/tables$`));
  await page.getByRole("heading", { name: "Sơ Đồ Trạng Thái Bàn", exact: true }).waitFor();
  await page.getByRole("status").getByText("Đang hoạt động", { exact: true }).waitFor();

  // TEST 01-04: Initial snapshot, rooms, and empty detail panel
  await page.getByText("Chọn bàn để xem thông tin", { exact: true }).waitFor();
  await roomTab(page, /Daisy Room/).waitFor();
  await roomTab(page, /Lily Room/).waitFor();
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
  await page.getByRole("group", { name: "Thống kê trạng thái bàn toàn chi nhánh" }).getByRole("button", { name: /Có khách/ }).click();
  await page.getByRole("article", { name: "Bàn 01, Có khách" }).waitFor();
  assert.equal(await page.getByRole("article", { name: "Bàn 02, Trống" }).count(), 0);
  await page.getByRole("button", { name: "Xóa bộ lọc", exact: true }).click();
  await page.getByRole("searchbox", { name: "Tìm bàn" }).fill("lily");
  await page.getByRole("article", { name: "Bàn 02, Trống" }).waitFor();
  await page.getByRole("button", { name: "Xóa tìm kiếm", exact: true }).click();

  const snapshotsBeforeGap = count(snapshotPath);
  const roomsBeforeGap = count(roomsPath);
  dropEventFor = table2.id;
  await api("PUT", `/api/tables/${table2.id}`, { name: "Bàn 02 cập nhật qua snapshot" }, 200, accessToken);
  await api("PUT", `/api/tables/${table1.id}`, { capacity: 5 }, 200, accessToken);
  await page.getByRole("article", { name: "Bàn 02 cập nhật qua snapshot, Trống" }).waitFor();
  assert.equal(dropEventFor, undefined);
  assert.equal(count(snapshotPath) - snapshotsBeforeGap, 1);
  assert.equal(count(roomsPath) - roomsBeforeGap, 0);

  // A reconnect revalidates rooms too, since creating an empty room does not publish a table event.
  const snapshotsBeforeReconnect = count(snapshotPath);
  const roomsBeforeReconnect = count(roomsPath);
  await api("POST", "/api/rooms/", { branchId: branch1.id, name: "Empty room after reconnect" }, 200, accessToken);
  await socket.close({ code: 1012, reason: "Test reconnect" });
  await roomTab(page, /Empty room after reconnect/).waitFor();
  await page.getByRole("status").getByText("Đang hoạt động", { exact: true }).waitFor();
  assert.equal(count(snapshotPath) - snapshotsBeforeReconnect, 1);
  assert.equal(count(roomsPath) - roomsBeforeReconnect, 1);

  // Switch branch while both REST requests for the previous branch are outstanding.
  let releaseResponses;
  const heldResponses = new Promise((resolve) => { releaseResponses = resolve; });
  const heldPaths = (url) => url.pathname === snapshotPath || url.pathname === roomsPath;
  const holdResponse = async (route) => {
    await heldResponses;
    await route.continue().catch(() => {});
  };
  await page.route(heldPaths, holdResponse);
  try {
    await Promise.all([
      page.waitForRequest((request) => new URL(request.url()).pathname === snapshotPath),
      page.waitForRequest((request) => new URL(request.url()).pathname === roomsPath),
      page.getByRole("button", { name: "Làm mới", exact: true }).click(),
    ]);
    await page.getByLabel("Chọn chi nhánh").selectOption(branch2.id);
    await page.getByText("Chưa có phòng hoặc bàn.", { exact: true }).waitFor();
    await page.getByText("Chọn bàn để xem thông tin", { exact: true }).waitFor();
  } finally {
    releaseResponses();
    await page.unrouteAll({ behavior: "wait" });
  }
  assert.equal(await roomTab(page, /Daisy Room/).count(), 0);
  console.log("Revision gap: 1 snapshot / 0 rooms. Reconnect: 1 snapshot / 1 rooms. Branch-switch requests stayed scoped.");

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

  const manager = { email: `diagram-manager-${run}@example.test`, password: `Test-${randomUUID()}-1` };
  await api("POST", `/api/branches/${branch1.id}/staff`, {
    ...manager, fullName: "Diagram Manager", role: "MANAGER",
  }, 201, accessToken);
  const managerLogin = await api("POST", "/auth/login", manager, 200);
  const newPassword = `Updated-${randomUUID()}-1`;
  await api("PUT", "/api/users/me/password", { currentPassword: manager.password, newPassword }, 200, managerLogin.accessToken);
  const managerPage = await browser.newPage();
  try {
    await managerPage.goto(`${frontend}/login`);
    await managerPage.getByLabel("Email").fill(manager.email);
    await managerPage.getByLabel("Mật khẩu").fill(newPassword);
    await managerPage.getByRole("button", { name: "Đăng nhập", exact: true }).click();
    await managerPage.waitForURL((url) => url.pathname !== "/login");
    await managerPage.goto(`${frontend}/dashboard/tables`);
    await roomTab(managerPage, /Daisy Room/).waitFor();
    await managerPage.getByRole("button", { name: "Xem QR Bàn 01" }).waitFor();
    assert.equal(await managerPage.getByRole("option", { name: "Chi nhánh 2" }).count(), 0);
  } finally {
    await managerPage.close();
  }

  assert.deepEqual(errors, []);
  console.log("Table Status Diagram flow passed against live WF2-10 STOMP + Snapshot API across 5 viewports.");
} finally {
  await browser.close();
}
