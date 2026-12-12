import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { createContext, SourceTextModule } from "node:vm";
import ts from "typescript";

async function loadMenuService(fetch = globalThis.fetch) {
  const context = createContext({ AbortSignal, URL, URLSearchParams, fetch });
  const modules = new Map();

  for (const [key, relPath] of [
    ["@/shared/auth", "../src/shared/auth.ts"],
    ["./menuValidation", "../src/features/menu/menuValidation.ts"],
    ["./menuService", "../src/features/menu/menuService.ts"],
  ]) {
    const source = await readFile(new URL(relPath, import.meta.url), "utf8");
    const { outputText } = ts.transpileModule(source, {
      compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
    });
    modules.set(
      key,
      new SourceTextModule(outputText, {
        context,
        initializeImportMeta(meta) {
          meta.env = { VITE_API_BASE_URL: "http://test.example/" };
        },
      }),
    );
  }

  const menuModule = modules.get("./menuService");
  await menuModule.link((specifier) => modules.get(specifier));
  await menuModule.evaluate();
  return menuModule.namespace;
}

test("validateImageUrls accepts valid http/https links, trims whitespace and deduplicates (WF3-4)", async () => {
  const { validateImageUrls } = await loadMenuService();
  const result = validateImageUrls([
    "  https://cdn.example.com/pho.jpg ",
    "",
    "http://img.example.com/bun.png",
    "https://cdn.example.com/pho.jpg",
  ]);
  assert.equal(result.error, undefined);
  assert.deepEqual(Array.from(result.urls), [
    "https://cdn.example.com/pho.jpg",
    "http://img.example.com/bun.png",
  ]);
});

test("validateImageUrls rejects non-http protocols and malformed URLs", async () => {
  const { validateImageUrls } = await loadMenuService();
  const badProto = validateImageUrls(["ftp://files.example.com/a.jpg"]);
  assert.match(badProto.error, /http:\/\/ hoặc https:\/\//);

  const malformed = validateImageUrls(["not a url"]);
  assert.match(malformed.error, /không hợp lệ/);
});

test("validateMenuItemInput enforces basePrice > 0, optional tax 0..100, and valid URLs", async () => {
  const { validateMenuItemInput } = await loadMenuService();

  const invalid = validateMenuItemInput({
    name: "   ",
    categoryId: "",
    basePrice: 0,
    customTaxRate: 150,
    images: ["invalid-url"],
  });
  assert.equal(invalid.valid, false);
  assert.deepEqual(Object.keys(invalid.errors).sort(), [
    "basePrice",
    "categoryId",
    "customTaxRate",
    "images",
    "name",
  ]);

  const valid = validateMenuItemInput({
    name: " Phở bò ",
    categoryId: "cat1",
    basePrice: "55000",
    customTaxRate: "",
    images: ["https://cdn.example.com/pho.jpg"],
  });
  assert.equal(valid.valid, true);
  assert.equal(valid.payload.name, "Phở bò");
  assert.equal(valid.payload.basePrice, 55000);
  assert.equal(valid.payload.customTaxRate, null);
});

test("menuService calls expected WF3 backend endpoints cleanly", async () => {
  const calls = [];
  const { menuService } = await loadMenuService(async (url, init) => {
    calls.push({ url, method: init.method, body: init.body ? JSON.parse(init.body) : undefined });
    return {
      ok: true,
      status: 200,
      json: async () => ({ code: 200, success: true, data: [] }),
    };
  });

  await menuService.listCategories("tok");
  await menuService.updateBranchSoldOut("tok", "b1", "m1", true);

  assert.equal(calls[0].url, "http://test.example/api/categories");
  assert.equal(calls[0].method, "GET");
  assert.equal(calls[1].url, "http://test.example/api/branches/b1/menu/m1/sold-out");
  assert.equal(calls[1].method, "PUT");
  assert.deepEqual(calls[1].body, { isSoldOut: true });
});

test("menuService branch menu price, reset, hidden and query helpers work cleanly (WF3-9, WF3-13)", async () => {
  const calls = [];
  const { menuService, buildBranchMenuQuery } = await loadMenuService(async (url, init) => {
    calls.push({ url, method: init.method, body: init.body ? JSON.parse(init.body) : undefined });
    return {
      ok: true,
      status: 200,
      json: async () => ({ code: 200, success: true, data: [] }),
    };
  });

  assert.equal(
    buildBranchMenuQuery({ search: " phở ", categoryId: "c1", isVegetarian: "true" }),
    "?search=ph%E1%BB%9F&categoryId=c1&isVegetarian=true",
  );

  await menuService.listBranchMenu("tok", "b1", { search: "bun" });
  await menuService.updateBranchPrice("tok", "b1", "m1", 65000);
  await menuService.resetBranchPrice("tok", "b1", "m1");
  await menuService.updateBranchHidden("tok", "b1", "m1", true);

  assert.equal(calls[0].url, "http://test.example/api/branches/b1/menu?search=bun");
  assert.equal(calls[1].url, "http://test.example/api/branches/b1/menu/m1/price");
  assert.equal(calls[1].method, "PUT");
  assert.deepEqual(calls[1].body, { customPrice: 65000 });
  assert.equal(calls[2].url, "http://test.example/api/branches/b1/menu/m1/price");
  assert.equal(calls[2].method, "DELETE");
  assert.equal(calls[3].url, "http://test.example/api/branches/b1/menu/m1/hidden");
  assert.deepEqual(calls[3].body, { hidden: true });

  await menuService.updateDefaultMenuItem("tok", "m1", {
    name: "Phở bò",
    customTaxRate: null,
    clearCustomTaxRate: true,
  });
  assert.equal(calls[4].url, "http://test.example/api/default-menu-items/m1");
  assert.equal(calls[4].method, "PUT");
  assert.equal(calls[4].body.clearCustomTaxRate, true);

  const hookSource = await readFile(new URL("../src/features/menu/hooks/useBranchMenu.ts", import.meta.url), "utf8");
  assert.match(hookSource, /socket\.on\("menuItem:soldOut"/);
  assert.match(hookSource, /\}, \[branchId, token\]\);/);
});

test("menuService.getTopSellingItems routes branch and chain analytics queries cleanly (WF3-14)", async () => {
  const calls = [];
  const { menuService, buildTopItemsQuery } = await loadMenuService(async (url, init) => {
    calls.push({ url, method: init.method });
    return {
      ok: true,
      status: 200,
      json: async () => ({
        code: 200,
        success: true,
        data: { scope: "branch", branchId: "b1", timezone: "Asia/Ho_Chi_Minh", from: "2026-12-01", to: "2026-12-07", items: [] },
      }),
    };
  });

  assert.equal(
    buildTopItemsQuery({ branchId: "b1", from: "2026-12-01", to: "2026-12-07", limit: 10 }, false),
    "?from=2026-12-01&to=2026-12-07&limit=10",
  );

  await menuService.getTopSellingItems("tok", { branchId: "b1", from: "2026-12-01", to: "2026-12-07", limit: 10 });
  await menuService.getTopSellingItems("tok", { from: "2026-12-01", to: "2026-12-07", limit: 10 });

  assert.equal(calls[0].url, "http://test.example/api/branches/b1/menu/top-items?from=2026-12-01&to=2026-12-07&limit=10");
  assert.equal(calls[0].method, "GET");
  assert.equal(calls[1].url, "http://test.example/api/menu/top-items?from=2026-12-01&to=2026-12-07&limit=10");
  assert.equal(calls[1].method, "GET");
});
