import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const { chromium } = require(process.env.DINEAURA_PLAYWRIGHT_MODULE || "playwright");
const frontend = process.env.DINEAURA_TEST_FRONTEND || "http://localhost:3001";
const backend = process.env.DINEAURA_TEST_BACKEND;
assert.ok(backend, "Set DINEAURA_TEST_BACKEND to a Spring Boot instance using a disposable test database.");
assert.ok(new URL(backend).hostname === "127.0.0.1" || new URL(backend).hostname === "localhost",
  "The browser flow creates test records and requires a local test backend.");

const run = randomUUID().slice(0, 12);
const email = `branch-${run}@example.test`;
const password = `Test-${randomUUID()}-1`;
const signup = await fetch(`${backend}/auth/signup`, {
  method: "POST",
  headers: { "Content-Type": "application/json" },
  body: JSON.stringify({ email, password, name: "Branch test owner" }),
});
assert.equal(signup.status, 201);

const browser = await chromium.launch({ executablePath: process.env.DINEAURA_CHROMIUM });
try {
  const page = await browser.newPage({ viewport: { width: 1440, height: 900 } });
  page.setDefaultTimeout(10_000);
  const errors = [];
  page.on("pageerror", (error) => errors.push(error.message));
  const button = (name) => page.getByRole("button", { name, exact: true });
  const dialog = page.getByRole("dialog");
  const branchRequests = [];
  page.on("request", (request) => {
    if (request.url().startsWith(`${backend}/api/branches/`)) branchRequests.push(request.method());
  });

  await page.goto(`${frontend}/login`);
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Mật khẩu").fill(password);
  await button("Đăng nhập").click();
  await page.getByLabel("Tên nhà hàng").fill(`Nhà hàng ${run}`);
  await button("Tạo nhà hàng").click();
  await page.waitForURL(/\/dashboard$/);
  await page.getByRole("link", { name: "Chi Nhánh", exact: true }).click();
  await page.getByText("Nhà hàng chưa có chi nhánh nào.").waitFor();
  const branchUrl = page.url();
  assert.match(branchUrl, /\/dashboard\/branches$/);
  assert.equal(await page.getByRole("link", { name: "Chi Nhánh", exact: true }).getAttribute("aria-current"), "page");
  await page.getByText("DineAura Starter Trial", { exact: true }).waitFor();

  await button("Tạo chi nhánh đầu tiên").click();
  await button("Tạo chi nhánh").click();
  await dialog.getByText("Vui lòng nhập tên chi nhánh.").waitFor();
  await dialog.getByText("Vui lòng nhập địa chỉ.").waitFor();
  await dialog.getByLabel("Tên chi nhánh").fill("Hội An");
  await dialog.getByLabel("Địa chỉ").fill("Đường Nguyễn Huệ");
  await dialog.getByLabel("Số điện thoại").fill("abc");
  await button("Tạo chi nhánh").click();
  await dialog.getByText("Số điện thoại không đúng định dạng.").waitFor();
  await dialog.getByLabel("Số điện thoại").fill("+84 (90) 123-4567");
  await dialog.getByLabel("Giờ đóng cửa Thứ Hai").fill("07:00");
  await button("Tạo chi nhánh").click();
  await dialog.getByText(/Thứ Hai cần có giờ đóng cửa sau giờ mở cửa/).waitFor();
  await dialog.getByLabel("Giờ đóng cửa Thứ Hai").fill("19:00");
  await dialog.getByLabel("Thêm tài khoản ngân hàng riêng").check();
  await dialog.getByLabel("Tên ngân hàng").fill("Ngân hàng kiểm thử");
  await dialog.getByLabel("Tên chủ tài khoản").fill("DineAura");
  await dialog.getByLabel("Số tài khoản").fill("000001");
  const before = branchRequests.filter((method) => method === "POST").length;
  await button("Tạo chi nhánh").dblclick();
  await page.getByRole("link", { name: "Quản lý Hội An", exact: true }).waitFor();
  assert.equal(branchRequests.filter((method) => method === "POST").length, before + 1);
  assert.equal(await page.locator(".branch-stat").filter({ hasText: "Chi nhánh hoạt động" }).locator("strong").textContent(), "1");
  await page.getByText("Đã tạo chi nhánh.", { exact: true }).waitFor();

  await page.getByRole("searchbox", { name: "Tìm chi nhánh" }).fill("nguyen hue");
  await page.getByRole("link", { name: "Quản lý Hội An", exact: true }).waitFor();
  await button("Vô hiệu hóa").click();
  await page.getByText("Không tìm thấy chi nhánh phù hợp.").waitFor();
  await button("Hoạt động").click();
  await page.getByRole("link", { name: "Quản lý Hội An", exact: true }).waitFor();
  await button("Xóa tìm kiếm").click();
  await button("Tất cả").click();

  for (const width of [1440, 1280, 1024, 768, 390]) {
    await page.setViewportSize({ width, height: 850 });
    await button("Thêm Chi Nhánh").click();
    const geometry = await dialog.evaluate((element) => ({
      dialogWidth: element.getBoundingClientRect().width,
      dialogScroll: element.scrollWidth - element.clientWidth,
      pageScroll: document.querySelector("main").scrollWidth - document.querySelector("main").clientWidth,
    }));
    assert.ok(geometry.dialogWidth <= width && geometry.dialogScroll <= 1 && geometry.pageScroll <= 1,
      `Horizontal overflow at ${width}px: ${JSON.stringify(geometry)}`);
    await button("Hủy").click();
  }

  await button("Thêm Chi Nhánh").click();
  await dialog.getByLabel("Tên chi nhánh").fill("Hội An");
  await dialog.getByLabel("Địa chỉ").fill("Đường khác");
  await dialog.getByLabel("Số điện thoại").fill("0901234567");
  await button("Tạo chi nhánh").click();
  await dialog.getByText("Đã tồn tại chi nhánh có tên này trong nhà hàng.").waitFor();
  assert.equal(await dialog.getByLabel("Địa chỉ").inputValue(), "Đường khác");
  await dialog.getByLabel("Tên chi nhánh").fill("Đà Nẵng");
  await button("Tạo chi nhánh").click();
  await page.getByRole("link", { name: "Quản lý Đà Nẵng", exact: true }).waitFor();

  await page.getByRole("link", { name: "Quản lý Hội An", exact: true }).click();
  await page.waitForURL(/\/rooms-tables$/);
  await page.getByRole("link", { name: "Cài đặt chi nhánh", exact: true }).click();
  await page.waitForURL(/\/settings$/);
  await page.getByText("Ngân hàng kiểm thử").first().waitFor();
  assert.equal(await page.getByText("000001", { exact: true }).count(), 0);
  assert.equal(await button("Lưu thay đổi").isDisabled(), true);
  await page.getByLabel("Địa chỉ *").fill("Bến Bạch Đằng");
  await page.getByLabel("Giờ mở cửa Thứ Hai").fill("10:00");
  await button("Lưu thay đổi").click();
  await page.getByText("Đã lưu thông tin chi nhánh.", { exact: true }).waitFor();
  await page.getByText("Bến Bạch Đằng").first().waitFor();

  await button("Khóa chi nhánh").click();
  await button("Khóa chi nhánh", dialog).click();
  await page.getByText("Đã khóa chi nhánh.", { exact: true }).waitFor();
  await button("Mở khóa chi nhánh").click();
  await button("Mở khóa chi nhánh", dialog).click();
  await page.getByText("Đã mở khóa chi nhánh.", { exact: true }).waitFor();
  await button("Xóa chi nhánh").click();
  await button("Xác nhận xóa", dialog).click();
  await page.getByText("Đã xóa chi nhánh.", { exact: true }).waitFor();
  await page.waitForURL(/\/dashboard\/branches$/);
  await page.getByRole("link", { name: "Quản lý Đà Nẵng", exact: true }).waitFor();
  assert.equal(await page.getByRole("link", { name: "Quản lý Hội An", exact: true }).count(), 0);
  await page.getByText("2 suất chi nhánh đã dùng").waitFor();

  const wrongUrl = new URL("/different-tenant/dashboard/branches", frontend);
  const count = branchRequests.length;
  await page.goto(wrongUrl.href);
  await page.getByRole("heading", { name: "Không tìm thấy trang" }).waitFor();
  assert.equal(branchRequests.length, count);
  await page.goto(branchUrl);
  await page.getByRole("link", { name: "Quản lý Đà Nẵng", exact: true }).waitFor();

  const listEndpoint = `${backend}/api/branches/`;
  const disconnectList = (route) => route.request().method() === "GET" ? route.abort() : route.continue();
  await page.route(listEndpoint, disconnectList);
  await page.reload();
  await page.getByRole("alert").filter({ hasText: "Không thể kết nối máy chủ" }).waitFor();
  await page.unroute(listEndpoint, disconnectList);
  await button("Thử lại").click();
  await page.getByRole("link", { name: "Quản lý Đà Nẵng", exact: true }).waitFor();

  await button("Thêm Chi Nhánh").click();
  await dialog.getByLabel("Tên chi nhánh").fill("Chi nhánh khôi phục");
  await dialog.getByLabel("Địa chỉ").fill("Địa chỉ khôi phục");
  await dialog.getByLabel("Số điện thoại").fill("0901234567");
  const rejectSession = (route) => route.request().method() === "POST"
    ? route.continue({ headers: { ...route.request().headers(), authorization: "Bearer invalid-test-session" } })
    : route.continue();
  await page.route(listEndpoint, rejectSession);
  await button("Tạo chi nhánh").click();
  await page.waitForURL(/\/login$/);
  await page.unroute(listEndpoint, rejectSession);
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Mật khẩu").fill(password);
  await button("Đăng nhập").click();
  await dialog.getByRole("heading", { name: "Thêm Chi Nhánh Mới" }).waitFor();
  assert.equal(await dialog.getByLabel("Tên chi nhánh").inputValue(), "Chi nhánh khôi phục");
  assert.equal(await dialog.getByLabel("Địa chỉ").inputValue(), "Địa chỉ khôi phục");
  await button("Tạo chi nhánh").click();
  await page.getByRole("link", { name: "Quản lý Chi nhánh khôi phục", exact: true }).waitFor();

  await page.setViewportSize({ width: 1440, height: 900 });
  await page.getByRole("link", { name: "Cài Đặt Hệ Thống", exact: true }).click();
  await page.getByRole("heading", { name: "Cài Đặt Hệ Thống" }).waitFor();
  await page.getByRole("button", { name: /Thông báo, .* mục chờ xử lý/ }).click();
  await page.getByRole("heading", { name: "Thông báo", exact: true }).waitFor();
  await page.keyboard.press("Escape");
  await button("Hồ sơ người dùng").click();
  await button("Đăng xuất").click();
  await page.waitForURL(/\/login$/);
  assert.deepEqual(errors, []);
  console.log("Branch flow passed against Spring Boot and MongoDB at 1440, 1280, 1024, 768 and 390 px.");
} finally {
  await browser.close();
}
