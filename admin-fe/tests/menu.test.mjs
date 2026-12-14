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

async function loadCloudinaryService(fetch = globalThis.fetch, env = {
  VITE_CLOUDINARY_CLOUD_NAME: "mduv7xkx",
  VITE_CLOUDINARY_UPLOAD_PRESET: "menu-report",
}) {
  const context = createContext({
    AbortSignal,
    DOMException,
    FormData,
    File,
    Blob,
    fetch,
    encodeURIComponent,
  });
  const source = await readFile(new URL("../src/features/menu/cloudinaryService.ts", import.meta.url), "utf8");
  const { outputText } = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
  });
  const mod = new SourceTextModule(outputText, {
    context,
    initializeImportMeta(meta) {
      meta.env = env;
    },
  });
  await mod.link(() => {
    throw new Error("cloudinaryService should stay self-contained without external imports");
  });
  await mod.evaluate();
  return mod.namespace;
}

test("cloudinaryService validates MIME type and 5MB size limit before uploading", async () => {
  const { validateImageFile } = await loadCloudinaryService();

  assert.equal(validateImageFile({ name: "pho.jpg", type: "image/jpeg", size: 120_000 }), null);
  assert.match(
    validateImageFile({ name: "script.svg", type: "image/svg+xml", size: 1024 }),
    /không đúng định dạng ảnh/,
  );
  assert.match(
    validateImageFile({ name: "huge.png", type: "image/png", size: 6 * 1024 * 1024 }),
    /vượt quá giới hạn 5 MB/,
  );
  assert.match(
    validateImageFile({ name: "empty.png", type: "image/png", size: 0 }),
    /rỗng/,
  );
});

test("cloudinaryService uploads image via unsigned preset and returns HTTPS secureUrl", async () => {
  const calls = [];
  const { uploadMenuImageToCloudinary } = await loadCloudinaryService(async (url, init) => {
    calls.push({
      url,
      method: init.method,
      preset: init.body.get("upload_preset"),
      fileName: init.body.get("file").name,
    });
    return {
      ok: true,
      status: 200,
      json: async () => ({
        secure_url: "https://res.cloudinary.com/mduv7xkx/image/upload/v1/pho.png",
        public_id: "pho",
        width: 800,
        height: 600,
        bytes: 42_000,
      }),
    };
  });

  const file = new File([new Uint8Array([137, 80, 78, 71])], "pho.png", { type: "image/png" });
  const uploaded = await uploadMenuImageToCloudinary(file);

  assert.equal(calls.length, 1);
  assert.equal(calls[0].url, "https://api.cloudinary.com/v1_1/mduv7xkx/image/upload");
  assert.equal(calls[0].method, "POST");
  assert.equal(calls[0].preset, "menu-report");
  assert.equal(calls[0].fileName, "pho.png");
  assert.equal(uploaded.secureUrl, "https://res.cloudinary.com/mduv7xkx/image/upload/v1/pho.png");
  assert.equal(uploaded.publicId, "pho");
});

test("cloudinaryService rejects missing config and propagates Cloudinary error messages", async () => {
  const unconfigured = await loadCloudinaryService(globalThis.fetch, {});
  const file = new File([new Uint8Array([1, 2, 3])], "bun.jpg", { type: "image/jpeg" });
  await assert.rejects(
    () => unconfigured.uploadMenuImageToCloudinary(file),
    /Chưa cấu hình Cloudinary/,
  );

  const failing = await loadCloudinaryService(async () => ({
    ok: false,
    status: 400,
    json: async () => ({ error: { message: "Upload preset not found" } }),
  }));
  await assert.rejects(
    () => failing.uploadMenuImageToCloudinary(file),
    /Upload preset not found/,
  );
});

test("saveDishThenUploadImages skips Cloudinary when dish creation fails and uploads only after success", async () => {
  const { saveDishThenUploadImages } = await loadCloudinaryService();
  const sampleFile = new File([new Uint8Array([1, 2, 3])], "pho.jpg", { type: "image/jpeg" });

  // Case 1: Dish creation fails -> Cloudinary upload MUST NOT run
  let uploadCalls = 0;
  let attachCalls = 0;
  await assert.rejects(
    () => saveDishThenUploadImages({
      existingUrls: [],
      pendingFiles: [sampleFile],
      saveDish: async () => {
        throw new Error("Duplicate dish name.");
      },
      uploadFile: async () => {
        uploadCalls++;
        return { secureUrl: "https://res.cloudinary.com/mduv7xkx/image/upload/v1/pho.jpg", publicId: "pho" };
      },
      attachImages: async () => {
        attachCalls++;
      },
    }),
    /Duplicate dish name/,
  );
  assert.equal(uploadCalls, 0);
  assert.equal(attachCalls, 0);

  // Case 2: Dish creation succeeds -> uploads to Cloudinary then attaches URLs to the created dish
  const order = [];
  let attachedPayload = null;
  const result = await saveDishThenUploadImages({
    existingUrls: ["https://res.cloudinary.com/mduv7xkx/image/upload/v1/old.jpg"],
    pendingFiles: [sampleFile],
    saveDish: async () => {
      order.push("saveDish");
      return { _id: "dish-123", name: "Phở bò" };
    },
    uploadFile: async () => {
      order.push("uploadFile");
      return { secureUrl: "https://res.cloudinary.com/mduv7xkx/image/upload/v1/new.jpg", publicId: "new" };
    },
    attachImages: async (dishId, finalUrls) => {
      order.push("attachImages");
      attachedPayload = { dishId, finalUrls };
    },
  });

  assert.deepEqual(order, ["saveDish", "uploadFile", "attachImages"]);
  assert.equal(result.uploadedCount, 1);
  assert.equal(result.uploadError, undefined);
  assert.equal(attachedPayload.dishId, "dish-123");
  assert.deepEqual(Array.from(attachedPayload.finalUrls), [
    "https://res.cloudinary.com/mduv7xkx/image/upload/v1/old.jpg",
    "https://res.cloudinary.com/mduv7xkx/image/upload/v1/new.jpg",
  ]);
});
