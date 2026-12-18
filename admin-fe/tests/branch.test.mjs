import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { createContext, SourceTextModule } from "node:vm";
import ts from "typescript";
import { byFileName, srcUrl } from "./srcFiles.mjs";

async function loadBranch(fetch = globalThis.fetch) {
  const context = createContext({ AbortSignal, fetch });
  const modules = new Map();
  for (const name of ["branchForm", "branch", "auth", "restaurant"]) {
    const source = await readFile(srcUrl(name), "utf8");
    const { outputText } = ts.transpileModule(source, {
      compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
    });
    modules.set(`./${name}`, new SourceTextModule(outputText, {
      context,
      initializeImportMeta(meta) { meta.env = { VITE_API_BASE_URL: "http://test.example/" }; },
    }));
  }
  const form = modules.get("./branchForm");
  await form.link(byFileName(modules));
  await form.evaluate();
  return { ...form.namespace, ...modules.get("./branch").namespace };
}

const plain = (value) => JSON.parse(JSON.stringify(value));

test("create validates required text, phone and same-day hours and sends enabled days", async () => {
  const { branchDraft, prepareBranch } = await loadBranch();
  const draft = branchDraft();
  assert.deepEqual(Object.keys(prepareBranch(draft).errors), ["name", "phone", "provinceCode", "wardCode", "addressDetail"]);
  Object.assign(draft, {
    name: " Hội An ", addressDetail: " Đường Nguyễn Huệ ", phone: "abc",
    provinceCode: "48", provinceName: "Đà Nẵng", wardCode: "20194", wardName: "Phường Hải Châu",
  });
  draft.hours[0].closeTime = "08:00";
  assert.deepEqual(Object.keys(prepareBranch(draft).errors), ["phone", "hours"]);
  draft.phone = "+84 (90) 123-4567";
  draft.hours[0].closeTime = "18:00";
  let { changes, errors } = prepareBranch(draft);
  assert.deepEqual(Object.keys(errors), []);
  assert.equal(changes.name, "Hội An");
  assert.equal(changes.address, "Đường Nguyễn Huệ, Phường Hải Châu, Đà Nẵng");
  assert.equal(changes.openningHours.length, 6);
  assert.equal(changes.openningHours.some(({ dayOfWeek }) => dayOfWeek === "Sunday"), false);
  assert.equal(Object.hasOwn(changes, "customBankAccount"), false);
  draft.useBank = true;
  assert.deepEqual(Object.keys(prepareBranch(draft).errors), ["bankName", "accountName", "accountNumber"]);
  Object.assign(draft, { bankName: "Bank", accountName: "DineAura", accountNumber: "00123" });
  ({ changes, errors } = prepareBranch(draft));
  assert.deepEqual(Object.keys(errors), []);
  assert.equal(changes.customBankAccount.accountNumber, "00123");
});

test("update omits unchanged name, legacy values and write-only bank number", async () => {
  const { branchDraft, prepareBranch } = await loadBranch();
  const saved = branchDraft({
    name: "Hội An", address: null, phone: null, openningHours: null,
    customBankAccount: { bankName: "Bank", accountName: "DineAura" },
  });
  assert.equal(prepareBranch(saved, saved).dirty, false);
  const draft = { ...saved, useBank: true, accountName: " New name ", phone: "0901234567" };
  assert.deepEqual(plain(prepareBranch(draft, saved).changes), {
    phone: "0901234567", customBankAccount: { accountName: "New name" },
  });
  assert.deepEqual(plain(prepareBranch({ ...draft, useBank: false }, saved).changes), { phone: "0901234567" });
});

test("supports name and address search with Vietnamese accents and all status filters", async () => {
  const { filterBranches } = await loadBranch();
  const branches = [
    { name: "Hội An", address: "Nguyễn Huệ", isActive: true },
    { name: "Đà Nẵng", address: null, isActive: false },
  ];
  assert.equal(filterBranches(branches, "hoi an", "all")[0], branches[0]);
  assert.equal(filterBranches(branches, "nguyen hue", "active")[0], branches[0]);
  assert.equal(filterBranches(branches, "da nang", "inactive")[0], branches[1]);
  assert.equal(filterBranches(branches, "hoi an", "inactive").length, 0);
  assert.equal(filterBranches(branches, "", "all").length, 2);
});

test("branch service uses the seven authenticated routes and exact mutation bodies", async () => {
  const calls = [];
  const { branchService } = await loadBranch(async (url, options) => {
    calls.push([url.replace("http://test.example", ""), options.method,
      options.body ? JSON.parse(options.body) : undefined, options.headers.Authorization]);
    return { ok: true, json: async () => ({ success: true, data: null }) };
  });
  const token = "unit-only";
  const signal = new AbortController().signal;
  await branchService.list(token, signal);
  await branchService.create(token, signal, { name: "DineAura" });
  await branchService.detail(token, signal, "id");
  await branchService.update(token, signal, "id", { phone: "123" });
  await branchService.status(token, signal, "id", false);
  await branchService.remove(token, signal, "id");
  await branchService.assign(token, signal, "id", "manager");
  assert.deepEqual(calls.map((call) => call.slice(0, 3)), [
    ["/api/branches/", "GET", undefined],
    ["/api/branches/", "POST", { name: "DineAura" }],
    ["/api/branches/id", "GET", undefined],
    ["/api/branches/id", "PUT", { phone: "123" }],
    ["/api/branches/id/status", "PUT", { isActive: false }],
    ["/api/branches/id", "DELETE", undefined],
    ["/api/branches/managers", "POST", { branchId: "id", managerId: "manager" }],
  ]);
  assert.ok(calls.every((call) => call[3] === "Bearer unit-only"));
});

test("maps branch conflicts distinctly and never retries a write automatically", async () => {
  let calls = 0;
  const { branchService, branchErrorMessage } = await loadBranch(async () => {
    calls++;
    return { ok: false, status: 409, json: async () => ({ errorCode: "BRANCH_MUTATION_BUSY" }) };
  });
  await assert.rejects(branchService.create("unit-only", new AbortController().signal, { name: "Branch" }),
    (failure) => branchErrorMessage(failure) === "Chi nhánh đang được xử lý. Vui lòng thử lại sau.");
  assert.equal(calls, 1);
});
