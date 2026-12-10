import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { createContext, SourceTextModule } from "node:vm";
import ts from "typescript";
import { byFileName, srcUrl } from "./srcFiles.mjs";

async function load(fetch = globalThis.fetch) {
  const context = createContext({ AbortSignal, fetch });
  const modules = new Map();
  for (const name of ["branchDetail", "roomTable", "branch", "auth", "restaurant"]) {
    const source = await readFile(srcUrl(name), "utf8");
    const { outputText } = ts.transpileModule(source, {
      compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
    });
    modules.set(`./${name}`, new SourceTextModule(outputText, {
      context,
      initializeImportMeta(meta) { meta.env = { VITE_API_BASE_URL: "http://test.example" }; },
    }));
  }
  const module = modules.get("./branchDetail");
  await module.link(byFileName(modules));
  await module.evaluate();
  return { ...module.namespace, ...modules.get("./branch").namespace };
}

const plain = (value) => JSON.parse(JSON.stringify(value));

test("defines all six branch modules and builds owner and manager routes", async () => {
  const { branchDetailModules, branchDetailPath, defaultBranchModule } = await load();
  assert.deepEqual(
    plain(branchDetailModules.map(({ key }) => key)),
    ["menu", "rooms-tables", "staff", "reports", "activity", "settings"],
  );
  assert.equal(defaultBranchModule, "rooms-tables");
  assert.equal(branchDetailPath("/pho-vn/dashboard", "6748762d9758a962e4dfbd81"),
    "/pho-vn/dashboard/branches/6748762d9758a962e4dfbd81");
  assert.equal(branchDetailPath("/pho-vn/dashboard", "6748762d9758a962e4dfbd81", "settings"),
    "/pho-vn/dashboard/branches/6748762d9758a962e4dfbd81/settings");
  assert.equal(branchDetailPath("/dashboard", "6748762d9758a962e4dfbd81", "menu"),
    "/branches/6748762d9758a962e4dfbd81/menu");
});

test("matches base and module paths for owner and manager and rejects unknown tabs", async () => {
  const { matchBranchDetailPath, branchDetailModules } = await load();
  const id = "6748762d9758a962e4dfbd81";
  assert.deepEqual(plain(matchBranchDetailPath(`/nha-hang/dashboard/branches/${id}`)), {
    scope: "owner", slug: "nha-hang", branchId: id,
  });
  for (const { key } of branchDetailModules) {
    assert.deepEqual(plain(matchBranchDetailPath(`/nha-hang/dashboard/branches/${id}/${key}`)), {
      scope: "owner", slug: "nha-hang", branchId: id, module: key,
    });
    assert.deepEqual(plain(matchBranchDetailPath(`/branches/${id}/${key}`)), {
      scope: "manager", branchId: id, module: key,
    });
  }
  assert.equal(matchBranchDetailPath(`/nha-hang/dashboard/branches/${id}/unknown`), null);
  assert.equal(matchBranchDetailPath("/nha-hang/dashboard/branches"), null);
  assert.equal(matchBranchDetailPath("/branches"), null);
});

test("validates branch bank account fields according to ID 14 contract", async () => {
  const { branchBankAccountDraft, prepareBranchBankAccount } = await load();
  const empty = prepareBranchBankAccount(branchBankAccountDraft());
  assert.equal(empty.valid, false);
  assert.deepEqual(Object.keys(empty.errors), ["bankName", "accountName", "accountNumber"]);

  const invalid = prepareBranchBankAccount({
    bankName: " VietinBank ",
    accountName: "A",
    accountNumber: "12345",
    bankPin: "9704",
    cassoSecretToken: "   ",
  });
  assert.equal(invalid.valid, false);
  assert.deepEqual(Object.keys(invalid.errors), ["accountName", "accountNumber", "bankPin", "cassoSecretToken"]);

  const controlChar = prepareBranchBankAccount({
    bankName: "VietinBank",
    accountName: "NGUYEN VAN B",
    accountNumber: "009876543210",
    bankPin: "",
    cassoSecretToken: "token\nnewline",
  });
  assert.equal(controlChar.valid, false);
  assert.deepEqual(Object.keys(controlChar.errors), ["cassoSecretToken"]);

  const validMinimal = prepareBranchBankAccount({
    bankName: " VietinBank ",
    accountName: " NGUYEN VAN B ",
    accountNumber: " 009876543210 ",
    bankPin: "",
    cassoSecretToken: "",
  });
  assert.equal(validMinimal.valid, true);
  assert.deepEqual(plain(validMinimal.payload), {
    bankName: "VietinBank",
    accountName: "NGUYEN VAN B",
    accountNumber: "009876543210",
  });
  assert.equal(Object.hasOwn(validMinimal.payload, "bankPin"), false);
  assert.equal(Object.hasOwn(validMinimal.payload, "cassoSecretToken"), false);

  const validFull = prepareBranchBankAccount({
    bankName: "VietinBank",
    accountName: "NGUYEN VAN B",
    accountNumber: "009876543210",
    bankPin: "970415",
    cassoSecretToken: "secret-casso-key",
  });
  assert.equal(validFull.valid, true);
  assert.deepEqual(plain(validFull.payload), {
    bankName: "VietinBank",
    accountName: "NGUYEN VAN B",
    accountNumber: "009876543210",
    bankPin: "970415",
    cassoSecretToken: "secret-casso-key",
  });
});

test("sends authenticated ID 14 bank account GET, PUT and DELETE requests and maps error codes", async () => {
  const calls = [];
  const { branchBankAccountService } = await load(async (url, { method, headers, body }) => {
    calls.push([method, url.replace("http://test.example", ""), body ? JSON.parse(body) : undefined, headers.Authorization]);
    return { ok: true, json: async () => ({ success: true, data: { source: "CUSTOM" } }) };
  });
  const signal = new AbortController().signal;
  await branchBankAccountService.get("unit-token", signal, "6748762d9758a962e4dfbd81");
  await branchBankAccountService.update("unit-token", signal, "6748762d9758a962e4dfbd81", {
    bankName: "VietinBank", accountName: "NGUYEN VAN B", accountNumber: "009876543210", bankPin: "970415",
  });
  await branchBankAccountService.clear("unit-token", signal, "6748762d9758a962e4dfbd81");
  assert.deepEqual(calls, [
    ["GET", "/api/branches/6748762d9758a962e4dfbd81/bank-account", undefined, "Bearer unit-token"],
    ["PUT", "/api/branches/6748762d9758a962e4dfbd81/bank-account", {
      bankName: "VietinBank", accountName: "NGUYEN VAN B", accountNumber: "009876543210", bankPin: "970415",
    }, "Bearer unit-token"],
    ["DELETE", "/api/branches/6748762d9758a962e4dfbd81/bank-account", undefined, "Bearer unit-token"],
  ]);

  let attempts = 0;
  const failing = await load(async () => {
    attempts++;
    return { ok: false, status: 503, json: async () => ({ success: false, errorCode: "CASSO_KEY_UNAVAILABLE" }) };
  });
  await assert.rejects(
    failing.branchBankAccountService.update("unit-token", signal, "6748762d9758a962e4dfbd81", {
      bankName: "Bank", accountName: "Owner", accountNumber: "009876543210", cassoSecretToken: "secret",
    }),
    (error) => error.status === 503 && failing.branchErrorMessage(error).includes("CASSO_MASTER_KEY"),
  );
  assert.equal(attempts, 1);
});
