import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { createContext, SourceTextModule } from "node:vm";
import ts from "typescript";

async function load(fetch = globalThis.fetch) {
  const context = createContext({ AbortSignal, URLSearchParams, TextEncoder, fetch });
  const modules = new Map();

  async function compile(key, relPath) {
    const source = await readFile(new URL(relPath, import.meta.url), "utf8");
    const { outputText } = ts.transpileModule(source, {
      compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
    });
    modules.set(
      key,
      new SourceTextModule(outputText, {
        context,
        initializeImportMeta(meta) {
          meta.env = { VITE_API_BASE_URL: "http://test.example" };
        },
      }),
    );
  }

  await compile("auth", "../src/shared/auth.ts");
  await compile("restaurant", "../src/features/restaurant/restaurant.ts");
  await compile("branchStaffService", "../src/features/branch-staff/branchStaffService.ts");

  const resolver = (specifier) => {
    if (specifier === "@/shared/auth") return modules.get("auth");
    if (specifier === "@/features/restaurant/restaurant") return modules.get("restaurant");
    throw new Error(`Unexpected specifier: ${specifier}`);
  };

  const serviceMod = modules.get("branchStaffService");
  await serviceMod.link(resolver);
  await serviceMod.evaluate();
  return serviceMod.namespace;
}

const plain = (value) => JSON.parse(JSON.stringify(value));

const sampleMember = (overrides = {}) => ({
  userId: "6748762d9758a962e4dfbd90",
  id: "6748762d9758a962e4dfbd90",
  _id: "6748762d9758a962e4dfbd90",
  fullName: "Nguyễn Văn A",
  name: "Nguyễn Văn A",
  email: "staff.a@dineaura.vn",
  phone: "0901234567",
  avatar: null,
  role: "STAFF",
  accountStatus: "ACTIVE",
  assignmentStatus: "ACTIVE",
  branchId: "6748762d9758a962e4dfbd81",
  restaurantId: "6748762d9758a962e4dfbd80",
  isVerified: true,
  isFirstLogin: true,
  assignedAt: "2026-12-08T07:00:00Z",
  removedAt: null,
  createdAt: "2026-12-08T07:00:00Z",
  updatedAt: "2026-12-08T07:00:00Z",
  ...overrides,
});

test("computes accurate stats while separating accountStatus from assignmentStatus", async () => {
  const { computeBranchStaffStats } = await load();
  const stats = computeBranchStaffStats([
    sampleMember({ userId: "m1", role: "MANAGER", accountStatus: "ACTIVE", assignmentStatus: "ACTIVE" }),
    sampleMember({ userId: "s1", role: "STAFF", accountStatus: "ACTIVE", assignmentStatus: "ACTIVE" }),
    sampleMember({ userId: "s2", role: "STAFF", accountStatus: "INACTIVE", assignmentStatus: "ACTIVE" }),
    sampleMember({ userId: "s3", role: "STAFF", accountStatus: "BANNED", assignmentStatus: "ACTIVE" }),
    sampleMember({ userId: "s4", role: "STAFF", accountStatus: "ACTIVE", assignmentStatus: "REMOVED" }),
    sampleMember({ userId: "k1", role: "KDS", accountStatus: "ACTIVE", assignmentStatus: "ACTIVE" }),
    sampleMember({ userId: "k2", role: "KDS", accountStatus: "INACTIVE", assignmentStatus: "ACTIVE" }),
    sampleMember({ userId: "k3", role: "KDS", accountStatus: "ACTIVE", assignmentStatus: "REMOVED" }),
  ]);

  assert.equal(stats.staffTotal, 3);
  assert.equal(stats.staffActive, 1);
  assert.equal(stats.kdsTotal, 2);
  assert.equal(stats.kdsActive, 1);
  assert.equal(stats.managerCount, 1);
  assert.equal(stats.managers[0].userId, "m1");
});

test("enforces RBAC, self-modification, BANNED, and REMOVED guards", async () => {
  const {
    canManageMember,
    canToggleMemberStatus,
    canRemoveMemberAssignment,
    canEditMember,
  } = await load();

  const manager = sampleMember({ userId: "mgr1", role: "MANAGER" });
  const staff = sampleMember({ userId: "stf1", role: "STAFF" });
  const bannedStaff = sampleMember({ userId: "stf2", role: "STAFF", accountStatus: "BANNED" });
  const removedStaff = sampleMember({ userId: "stf3", role: "STAFF", assignmentStatus: "REMOVED" });

  assert.equal(canManageMember("OWNER", "MANAGER"), true);
  assert.equal(canManageMember("MANAGER", "MANAGER"), false);
  assert.equal(canManageMember("MANAGER", "STAFF"), true);
  assert.equal(canManageMember("MANAGER", "KDS"), true);
  assert.equal(canManageMember("STAFF", "STAFF"), false);
  assert.equal(canManageMember("KDS", "KDS"), false);

  // Self cannot toggle status or remove own assignment
  assert.equal(canToggleMemberStatus("MANAGER", "mgr1", manager), false);
  assert.equal(canToggleMemberStatus("OWNER", "mgr1", manager), false);
  assert.equal(canRemoveMemberAssignment("OWNER", "mgr1", manager), false);

  // Manager cannot toggle/edit/remove another Manager
  assert.equal(canToggleMemberStatus("MANAGER", "other-mgr", manager), false);
  assert.equal(canEditMember("MANAGER", manager), false);
  assert.equal(canRemoveMemberAssignment("MANAGER", "other-mgr", manager), false);

  // Owner can manage Manager & Staff, except BANNED and REMOVED
  assert.equal(canToggleMemberStatus("OWNER", "owner1", manager), true);
  assert.equal(canToggleMemberStatus("OWNER", "owner1", staff), true);
  assert.equal(canToggleMemberStatus("OWNER", "owner1", bannedStaff), false);
  assert.equal(canEditMember("OWNER", bannedStaff), false);
  assert.equal(canToggleMemberStatus("OWNER", "owner1", removedStaff), false);
  assert.equal(canEditMember("OWNER", removedStaff), false);
  assert.equal(canRemoveMemberAssignment("OWNER", "owner1", removedStaff), false);
});

test("validates create staff form including UTF-8 72-byte password limit and phone format", async () => {
  const { prepareCreateStaff } = await load();

  const empty = prepareCreateStaff({ fullName: "   ", email: "", password: "", phone: "" }, "STAFF");
  assert.equal(empty.valid, false);
  assert.deepEqual(Object.keys(empty.errors).sort(), ["email", "fullName", "password"]);

  const badInputs = prepareCreateStaff(
    {
      fullName: "Nguyen Van A",
      email: "not-an-email",
      password: "123",
      phone: "abc-invalid",
    },
    "STAFF",
  );
  assert.equal(badInputs.valid, false);
  assert.deepEqual(Object.keys(badInputs.errors).sort(), ["email", "password", "phone"]);

  // 25 Vietnamese 3-byte chars = 75 UTF-8 bytes (> 72 byte BCrypt limit)
  const longUtf8 = prepareCreateStaff(
    {
      fullName: "Bếp Nóng",
      email: "KDS.Hot@DineAura.vn",
      password: "ệ".repeat(25),
      phone: "",
    },
    "KDS",
  );
  assert.equal(longUtf8.valid, false);
  assert.deepEqual(Object.keys(longUtf8.errors), ["password"]);

  const valid = prepareCreateStaff(
    {
      fullName: "  Trần Thị B  ",
      email: "  Staff.B@DineAura.vn  ",
      password: "StaffPass123",
      phone: " 0901 234 567 ",
    },
    "STAFF",
  );
  assert.equal(valid.valid, true);
  assert.deepEqual(plain(valid.payload), {
    fullName: "Trần Thị B",
    email: "staff.b@dineaura.vn",
    password: "StaffPass123",
    phone: "0901 234 567",
    role: "STAFF",
  });
});

test("builds minimal partial update payload and prevents MANAGER role escalation", async () => {
  const { prepareUpdateStaff } = await load();
  const staff = sampleMember({ role: "STAFF", fullName: "Old Name", phone: "0901234567", avatar: "https://a/1.png" });

  const unchanged = prepareUpdateStaff(staff, {
    fullName: "Old Name",
    phone: "0901234567",
    avatar: "https://a/1.png",
    role: "STAFF",
  });
  assert.equal(unchanged.valid, true);
  assert.equal(unchanged.hasChanges, false);

  const changed = prepareUpdateStaff(staff, {
    fullName: "New Name",
    phone: "",
    avatar: "",
    role: "KDS",
  });
  assert.equal(changed.valid, true);
  assert.equal(changed.hasChanges, true);
  assert.deepEqual(plain(changed.payload), {
    fullName: "New Name",
    phone: "",
    avatar: "",
    role: "KDS",
  });

  // Attempting to escalate STAFF -> MANAGER is ignored in payload
  const escalationAttempt = prepareUpdateStaff(staff, {
    fullName: "Old Name",
    phone: "0901234567",
    avatar: "https://a/1.png",
    role: "MANAGER",
  }, true);
  assert.equal(escalationAttempt.hasChanges, false);
  assert.equal(Object.hasOwn(escalationAttempt.payload, "role"), false);

  // Manager cannot switch STAFF <-> KDS
  const managerRoleChange = prepareUpdateStaff(staff, {
    fullName: "Old Name",
    phone: "0901234567",
    avatar: "https://a/1.png",
    role: "KDS",
  }, false);
  assert.equal(managerRoleChange.hasChanges, false);
  assert.equal(Object.hasOwn(managerRoleChange.payload, "role"), false);
});

test("calls all 9 WF2-14 endpoints with exact paths, query params, headers, and payloads", async () => {
  const calls = [];
  const branchId = "6748762d9758a962e4dfbd81";
  const userId = "6748762d9758a962e4dfbd90";
  const single = sampleMember();

  const { branchStaffService } = await load(async (url, { method = "GET", headers, body }) => {
    const rel = url.replace("http://test.example", "");
    calls.push([method, rel, body ? JSON.parse(body) : undefined, headers.Authorization]);
    if (method === "GET" && (rel.includes("/staff?") || rel.endsWith("/staff") || rel.includes("/candidates"))) {
      return {
        ok: true,
        json: async () => ({
          success: true,
          data: [single],
          pagination: { page: 1, limit: 10, total: 1, totalPages: 1 },
          total: 1,
        }),
      };
    }
    return {
      ok: true,
      json: async () => ({ success: true, data: single }),
    };
  });

  const signal = new AbortController().signal;
  await branchStaffService.listStaff("tok", signal, branchId, {
    role: "STAFF",
    accountStatus: "INACTIVE",
    assignmentStatus: "ACTIVE",
    search: "nguyen",
    page: 2,
    limit: 10,
  });
  await branchStaffService.listCandidates("tok", signal, branchId, {
    role: "MANAGER",
    search: "an",
    page: 1,
    limit: 20,
  });
  await branchStaffService.getStaffDetail("tok", signal, branchId, userId);
  await branchStaffService.createStaff("tok", signal, branchId, {
    fullName: "Staff A",
    email: "a@dineaura.vn",
    password: "Password123",
    role: "STAFF",
  });
  await branchStaffService.updateStaff("tok", signal, branchId, userId, {
    fullName: "Staff B",
    role: "KDS",
  });
  await branchStaffService.assignManager("tok", signal, branchId, userId);
  await branchStaffService.assignStaff("tok", signal, branchId, userId, {
    role: "STAFF",
    transfer: true,
  });
  await branchStaffService.removeAssignment("tok", signal, branchId, userId);
  await branchStaffService.updateAccountStatus("tok", signal, branchId, userId, {
    accountStatus: "INACTIVE",
    confirmMultiBranch: true,
  });

  assert.deepEqual(calls, [
    [
      "GET",
      `/api/branches/${branchId}/staff?role=STAFF&accountStatus=INACTIVE&assignmentStatus=ACTIVE&search=nguyen&page=2&limit=10`,
      undefined,
      "Bearer tok",
    ],
    [
      "GET",
      `/api/branches/${branchId}/staff/candidates?role=MANAGER&search=an&page=1&limit=20`,
      undefined,
      "Bearer tok",
    ],
    ["GET", `/api/branches/${branchId}/staff/${userId}`, undefined, "Bearer tok"],
    [
      "POST",
      `/api/branches/${branchId}/staff`,
      { fullName: "Staff A", email: "a@dineaura.vn", password: "Password123", role: "STAFF" },
      "Bearer tok",
    ],
    [
      "PUT",
      `/api/branches/${branchId}/staff/${userId}`,
      { fullName: "Staff B", role: "KDS" },
      "Bearer tok",
    ],
    ["PUT", `/api/branches/${branchId}/manager`, { managerId: userId }, "Bearer tok"],
    [
      "POST",
      `/api/branches/${branchId}/staff/${userId}/assignment`,
      { role: "STAFF", transfer: true },
      "Bearer tok",
    ],
    ["DELETE", `/api/branches/${branchId}/staff/${userId}/assignment`, undefined, "Bearer tok"],
    [
      "PATCH",
      `/api/branches/${branchId}/staff/${userId}/status`,
      { accountStatus: "INACTIVE", confirmMultiBranch: true },
      "Bearer tok",
    ],
  ]);
});

test("uses one staff request for the summary and both unfiltered role lists", async () => {
  const branchId = "6748762d9758a962e4dfbd81";
  const calls = [];
  const items = [
    sampleMember({ userId: "manager", role: "MANAGER" }),
    sampleMember({ userId: "first-staff", role: "STAFF" }),
    sampleMember({ userId: "second-staff", role: "STAFF" }),
    sampleMember({ userId: "kds", role: "KDS" }),
  ];
  const { branchStaffService } = await load(async (url) => {
    calls.push(url);
    return { ok: true, json: async () => ({
      success: true, data: items, total: 4, pagination: { page: 1, limit: 200, total: 4, totalPages: 1 },
    }) };
  });
  const { signal } = new AbortController();
  const { firstPage, stats } = branchStaffService.loadBranchStats("tok", signal, branchId);
  const [summary, staff, kds] = await Promise.all([
    stats,
    branchStaffService.listStaff("tok", signal, branchId,
      { assignmentStatus: "ACTIVE", role: "STAFF", page: 2, limit: 1 }, firstPage),
    branchStaffService.listStaff("tok", signal, branchId,
      { assignmentStatus: "ACTIVE", role: "KDS", page: 1, limit: 10 }, firstPage),
  ]);
  assert.equal(calls.length, 1);
  assert.equal(summary.managerCount, 1);
  assert.equal(staff.items[0].userId, "second-staff");
  assert.equal(staff.pagination.totalPages, 2);
  assert.equal(kds.items[0].userId, "kds");
  assert.equal(kds.total, 1);
});

test("staff lists use the server for filters or an incomplete summary and skip cancelled fallbacks", async () => {
  const calls = [];
  const branchId = "6748762d9758a962e4dfbd81";
  const { branchStaffService } = await load(async (url) => {
    calls.push(url);
    return { ok: true, json: async () => ({ success: true, data: [] }) };
  });
  const { signal } = new AbortController();
  const params = { assignmentStatus: "ACTIVE", role: "STAFF", page: 1, limit: 10 };
  const partial = Promise.resolve({
    items: [], total: 1, pagination: { page: 1, limit: 200, total: 1, totalPages: 1 },
  });
  await branchStaffService.listStaff("tok", signal, branchId, params, partial);
  await branchStaffService.listStaff("tok", signal, branchId, { ...params, search: "an" },
    Promise.resolve({ items: [], total: 0, pagination: { page: 1, limit: 200, total: 0, totalPages: 0 } }));
  assert.equal(calls.length, 2);
  assert.match(calls[1], /search=an/);

  const cancelled = new AbortController();
  const pending = branchStaffService.listStaff("tok", cancelled.signal, branchId, params, partial);
  cancelled.abort();
  await assert.rejects(pending, { name: "AbortError" });
  assert.equal(calls.length, 2);
});

test("aggregates multi-page branch stats and maps WF2-14 error codes cleanly", async () => {
  const branchId = "6748762d9758a962e4dfbd81";
  const pageCalls = [];
  const { branchStaffService } = await load(async (url) => {
    pageCalls.push(url);
    if (url.includes("page=1")) {
      return {
        ok: true,
        json: async () => ({
          success: true,
          data: [sampleMember({ userId: "s1", role: "STAFF", accountStatus: "ACTIVE" })],
          pagination: { page: 1, limit: 200, total: 2, totalPages: 2 },
          total: 2,
        }),
      };
    }
    return {
      ok: true,
      json: async () => ({
        success: true,
        data: [sampleMember({ userId: "k1", role: "KDS", accountStatus: "INACTIVE" })],
        pagination: { page: 2, limit: 200, total: 2, totalPages: 2 },
        total: 2,
      }),
    };
  });

  const stats = await branchStaffService.loadBranchStats("tok", new AbortController().signal, branchId).stats;
  assert.equal(pageCalls.length, 2);
  assert.equal(stats.staffTotal, 1);
  assert.equal(stats.staffActive, 1);
  assert.equal(stats.kdsTotal, 1);
  assert.equal(stats.kdsActive, 0);

  const failing = await load(async () => ({
    ok: false,
    status: 409,
    json: async () => ({
      success: false,
      errorCode: "MULTI_BRANCH_MANAGER_LOCK_REQUIRES_CONFIRMATION",
      message: "Manager is assigned to multiple branches",
    }),
  }));

  await assert.rejects(
    failing.branchStaffService.updateAccountStatus("tok", new AbortController().signal, branchId, "u1", {
      accountStatus: "INACTIVE",
    }),
    (error) =>
      error.status === 409
      && error.code === "MULTI_BRANCH_MANAGER_LOCK_REQUIRES_CONFIRMATION"
      && error.serverMessage === "Manager is assigned to multiple branches"
      && failing.branchStaffErrorMessage(error).includes("nhiều chi nhánh"),
  );
});
