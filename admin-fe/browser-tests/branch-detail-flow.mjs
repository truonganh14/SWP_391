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
  const email = `branch-detail-${randomUUID()}@example.test`;
  const password = `Test-${randomUUID()}-1`;
  async function post(path, body, expectedStatus, token) {
    const headers = { "Content-Type": "application/json" };
    if (token) headers.Authorization = `Bearer ${token}`;
    const response = await fetch(`${backend}${path}`, { method: "POST", headers, body: JSON.stringify(body) });
    assert.equal(response.status, expectedStatus, path);
    return response.json();
  }
  await post("/auth/signup", { email, password, name: `Detail test ${label}` }, 201);
  const { accessToken } = await post("/auth/login", { email, password }, 200);
  const { data: restaurant } = await post("/api/restaurants/", { name: `Nhà hàng Detail ${label} ${run}` }, 201, accessToken);
  const { data: branch } = await post("/api/branches/", {
    name: `Chi nhánh ${label}`,
    address: "18 Nguyễn Huệ",
    phone: "0901234567",
    openningHours: [{ dayOfWeek: "Monday", openTime: "09:00", closeTime: "18:00" }],
  }, 201, accessToken);
  return { email, password, restaurant, branch, accessToken };
}

const owner = await provision("Một");
const other = await provision("Khác");
const browser = await chromium.launch({ executablePath: process.env.DINEAURA_CHROMIUM });
const page = await browser.newPage({ viewport: { width: 1440, height: 900 } });
try {
  page.setDefaultTimeout(12_000);
  const errors = [];
  page.on("pageerror", (error) => errors.push(error.message));
  const button = (name, root = page) => root.getByRole("button", { name, exact: true });
  const link = (name, root = page) => root.getByRole("link", { name, exact: true });
  const heading = (name, level) => page.getByRole("heading", { name, level, exact: true });

  // Login and navigate to Branch Management
  await page.goto(`${frontend}/login`);
  await page.getByLabel("Email").fill(owner.email);
  await page.getByLabel("Mật khẩu").fill(owner.password);
  await button("Đăng nhập").click();
  await page.waitForURL(/\/dashboard$/);
  await link("Chi Nhánh").click();
  await page.waitForURL(/\/dashboard\/branches$/);

  // TEST 01–04: Click "Quản lý" -> opens Branch Detail, displays title & breadcrumb
  const detailRequests = [];
  page.on("request", (req) => {
    if (req.url() === `${backend}/api/branches/${owner.branch.id}` && req.method() === "GET") {
      detailRequests.push(req.url());
    }
  });
  await link(`Quản lý ${owner.branch.name}`).click();
  await page.waitForURL(new RegExp(`/${owner.restaurant.slug}/dashboard/branches/${owner.branch.id}/rooms-tables$`));
  await heading(owner.branch.name, 1).waitFor();
  const breadcrumb = page.getByRole("navigation", { name: "Đường dẫn" });
  await breadcrumb.getByRole("link", { name: "Dashboard" }).waitFor();
  await breadcrumb.getByRole("link", { name: "Chi Nhánh" }).waitFor();
  await breadcrumb.getByText(owner.branch.name, { exact: true }).waitFor();

  // TEST 05–08 & TEST 11–16: Switch across all 6 tabs, check URL, verify no duplicate branch fetch, refresh keeps tab & branch
  const tabs = [
    { label: "Quản lý menu", slug: "menu", marker: "Quản lý menu chi nhánh" },
    { label: "Quản lý phòng/bàn", slug: "rooms-tables", marker: "Tổng số bàn" },
    { label: "Quản lý nhân sự", slug: "staff", marker: "Quản lý nhân sự chi nhánh" },
    { label: "Báo cáo & thống kê", slug: "reports", marker: "Báo cáo & thống kê chi nhánh" },
    { label: "Lịch sử hoạt động", slug: "activity", marker: "Lịch sử hoạt động chi nhánh" },
    { label: "Cài đặt chi nhánh", slug: "settings", marker: "Thông tin chi nhánh & giờ mở cửa" },
  ];
  const initialDetailFetches = detailRequests.length;
  for (const tab of tabs) {
    await link(tab.label).click();
    await page.waitForURL(new RegExp(`/${owner.restaurant.slug}/dashboard/branches/${owner.branch.id}/${tab.slug}$`));
    assert.equal(await link(tab.label).getAttribute("aria-current"), "page");
    await page.getByRole("heading", { name: tab.marker }).waitFor();
  }
  assert.equal(detailRequests.length, initialDetailFetches, "Switching tabs should not refetch GET /api/branches/{id}");

  // Refresh on Settings tab preserves branch and tab
  await page.reload();
  await page.waitForURL(new RegExp(`/${owner.restaurant.slug}/dashboard/branches/${owner.branch.id}/settings$`));
  await heading(owner.branch.name, 1).waitFor();
  await page.getByRole("heading", { name: "Thông tin chi nhánh & giờ mở cửa" }).waitFor();

  // Preserve unsaved form edits across tab switch (Section XIII)
  await page.getByLabel("Địa chỉ *").fill("Bến Bạch Đằng 99");
  await link("Quản lý menu").click();
  await page.waitForURL(/\/menu$/);
  await link("Cài đặt chi nhánh").click();
  await page.waitForURL(/\/settings$/);
  assert.equal(await page.getByLabel("Địa chỉ *").inputValue(), "Bến Bạch Đằng 99");
  await button("Lưu thay đổi").click();
  await page.getByText("Đã lưu thông tin chi nhánh.", { exact: true }).waitFor();
  await page.getByText("Bến Bạch Đằng 99").first().waitFor();

  // ID 14 Custom Bank Account configure and clear
  await button("Thiết lập tài khoản riêng").click();
  await page.getByLabel("Tên ngân hàng *").fill("VietinBank");
  await page.getByLabel("Tên chủ tài khoản *").fill("NGUYEN VAN B");
  await page.getByLabel("Số tài khoản (6–20 chữ số) *").fill("009876543210");
  await page.getByLabel("Mã BIN VietQR (6 chữ số, tùy chọn)").fill("970415");
  await button("Lưu tài khoản ngân hàng").click();
  await page.getByText("Đã lưu tài khoản ngân hàng riêng của chi nhánh.", { exact: true }).waitFor();
  await page.getByText("****3210").first().waitFor();
  assert.equal(await page.getByText("009876543210", { exact: true }).count(), 0);
  await button("Gỡ tài khoản riêng").click();
  await button("Xác nhận gỡ", page.getByRole("dialog")).click();
  await page.getByText("Đã gỡ tài khoản ngân hàng riêng của chi nhánh.", { exact: true }).waitFor();

  // Responsive checks across 1440, 1280, 1024, 768, 390px
  for (const width of [1440, 1280, 1024, 768, 390]) {
    await page.setViewportSize({ width, height: 850 });
    const overflow = await page.evaluate(() => ({
      doc: document.documentElement.scrollWidth - document.documentElement.clientWidth,
      main: document.querySelector("main").scrollWidth - document.querySelector("main").clientWidth,
    }));
    assert.ok(overflow.doc <= 1 && overflow.main <= 1, `Horizontal overflow at ${width}px: ${JSON.stringify(overflow)}`);
  }
  await page.setViewportSize({ width: 1440, height: 900 });

  // TEST 09: Back button returns to Branch Management
  await link("Quay lại danh sách chi nhánh").click();
  await page.waitForURL(new RegExp(`/${owner.restaurant.slug}/dashboard/branches$`));
  await link(`Quản lý ${owner.branch.name}`).waitFor();

  // TEST 10 & TEST 18: Missing/invalid branch ID and cross-tenant isolation
  await page.goto(`${frontend}/${owner.restaurant.slug}/dashboard/branches/invalid-id/settings`);
  await heading("Mã chi nhánh không hợp lệ").waitFor();

  await page.goto(`${frontend}/${owner.restaurant.slug}/dashboard/branches/${other.branch.id}/rooms-tables`);
  await page.getByRole("alert").filter({ hasText: "Không tìm thấy chi nhánh trong phạm vi truy cập." }).waitFor();
  assert.equal(await heading(other.branch.name, 1).count(), 0);

  await page.goto(`${frontend}/${other.restaurant.slug}/dashboard/branches/${owner.branch.id}/menu`);
  await heading("Không tìm thấy trang").waitFor();

  // TEST 21: 401 returns to login and redirects back after re-auth
  await page.goto(`${frontend}/${owner.restaurant.slug}/dashboard/branches/${owner.branch.id}/staff`);
  await page.getByRole("heading", { name: "Quản lý nhân sự chi nhánh" }).waitFor();
  const branchListEndpoint = `${backend}/api/branches/`;
  const rejectOnce = (route) => route.continue({
    headers: { ...route.request().headers(), authorization: "Bearer invalid-expired-token" },
  });
  await page.route(branchListEndpoint, rejectOnce);
  await page.reload();
  await page.waitForURL(/\/login$/);
  await page.unroute(branchListEndpoint, rejectOnce);
  await page.getByLabel("Email").fill(owner.email);
  await page.getByLabel("Mật khẩu").fill(owner.password);
  await button("Đăng nhập").click();
  await page.waitForURL(new RegExp(`/${owner.restaurant.slug}/dashboard/branches/${owner.branch.id}/staff$`));

  assert.deepEqual(errors, []);
  console.log("Branch Detail flow passed across all 6 tabs, ID 14 bank settings, tenant isolation, 401 recovery, and 5 responsive viewports.");
} finally {
  await browser.close();
}
