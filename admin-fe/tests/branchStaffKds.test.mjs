import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { createContext, SourceTextModule } from "node:vm";
import ts from "typescript";

// WF2-15 · KDS Management unit tests (service-level helpers + WF2-14 contract mapping).

async function load(fetch = globalThis.fetch) {
  const context = createContext({ AbortSignal, URLSearchParams, TextEncoder, fetch, TypeError, Error });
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
  return { ...serviceMod.namespace, context };
}

const plain = (value) => JSON.parse(JSON.stringify(value));
const branchId = "6748762d9758a962e4dfbd81";
const kdsId = "6748762d9758a962e4dfbd95";

const kds = (overrides = {}) => ({
  userId: kdsId,
  id: kdsId,
  _id: kdsId,
  fullName: "Màn hình Bếp Chính",
  name: "Màn hình Bếp Chính",
  email: "kds@restaurant.vn",
  phone: null,
  avatar: null,
  role: "KDS",
  accountStatus: "ACTIVE",
  assignmentStatus: "ACTIVE",
  branchId,
  restaurantId: "6748762d9758a962e4dfbd80",
  isVerified: true,
  isFirstLogin: true,
  assignedAt: "2026-12-08T07:00:00Z",
  removedAt: null,
  createdAt: "2026-12-08T07:00:00Z",
  updatedAt: "2026-12-08T07:00:00Z",
  ...overrides,
});

test("KDS card station name: prefers stationName, falls back to parsing, never mutates source", async () => {
  const { extractKdsStationName } = await load();
  const original = kds();
  assert.equal(extractKdsStationName(original), "Chính");
  assert.equal(original.fullName, "Màn hình Bếp Chính");

  assert.equal(extractKdsStationName(kds({ fullName: "Màn hình Bếp Nóng" })), "Nóng");
  assert.equal(extractKdsStationName(kds({ fullName: "Màn hình KDS Bếp Lạnh" })), "Lạnh");
  assert.equal(extractKdsStationName(kds({ fullName: "Bếp Nướng" })), "Nướng");
  assert.equal(extractKdsStationName(kds({ fullName: "KDS - Quầy Bar" })), "Quầy Bar");
  assert.equal(extractKdsStationName(kds({ fullName: "Trạm bếp: Dim Sum" })), "Dim Sum");
  assert.equal(extractKdsStationName(kds({ fullName: "Quầy Bar" })), "Quầy Bar");
  // No descriptive suffix → default label
  assert.equal(extractKdsStationName(kds({ fullName: "Màn hình KDS" })), "Trạm bếp");
  assert.equal(extractKdsStationName(kds({ fullName: "Màn hình Bếp" })), "Trạm bếp");
  assert.equal(extractKdsStationName(kds({ fullName: "   " })), "Trạm bếp");
  // Explicit backend stationName wins when present
  assert.equal(extractKdsStationName(kds({ stationName: "  Bếp Âu  " })), "Bếp Âu");
  assert.equal(extractKdsStationName(kds({ stationName: "" })), "Chính");
});

test("KDS stats: excludes REMOVED assignments, counts ACTIVE accounts only, never double-counts a user", async () => {
  const { computeBranchStaffStats } = await load();
  const stats = computeBranchStaffStats([
    kds({ userId: "k1", accountStatus: "ACTIVE" }),
    kds({ userId: "k1", accountStatus: "ACTIVE" }), // duplicate row (page overlap)
    kds({ userId: "k2", accountStatus: "INACTIVE" }),
    kds({ userId: "k3", accountStatus: "BANNED" }),
    kds({ userId: "k4", accountStatus: "ACTIVE", assignmentStatus: "REMOVED" }),
    kds({ userId: "s1", role: "STAFF" }),
  ]);
  assert.equal(stats.kdsTotal, 3);
  assert.equal(stats.kdsActive, 1);
  assert.equal(stats.staffTotal, 1);
});

test("Create KDS validation: required trimmed name, valid email, optional phone, role fixed to KDS", async () => {
  const { prepareCreateStaff } = await load();

  const emptyName = prepareCreateStaff({ fullName: "   ", email: "kds@restaurant.vn", password: "KdsPass1", phone: "" }, "KDS");
  assert.equal(emptyName.valid, false);
  assert.equal(emptyName.errors.fullName, "Vui lòng nhập tên màn hình KDS.");

  const emptyEmail = prepareCreateStaff({ fullName: "Màn hình Bếp Chính", email: "  ", password: "KdsPass1", phone: "" }, "KDS");
  assert.equal(emptyEmail.valid, false);
  assert.ok(emptyEmail.errors.email);

  const badEmail = prepareCreateStaff({ fullName: "Màn hình Bếp Chính", email: "kds@restaurant", password: "KdsPass1", phone: "" }, "KDS");
  assert.equal(badEmail.errors.email, "Email không đúng định dạng.");

  const badPhone = prepareCreateStaff({ fullName: "Màn hình Bếp Chính", email: "kds@restaurant.vn", password: "KdsPass1", phone: "09ab" }, "KDS");
  assert.ok(badPhone.errors.phone);

  const noPhone = prepareCreateStaff({ fullName: "  Màn hình Bếp Chính ", email: " KDS@Restaurant.VN ", password: "KdsPass1", phone: "  " }, "KDS");
  assert.equal(noPhone.valid, true);
  assert.deepEqual(plain(noPhone.payload), {
    fullName: "Màn hình Bếp Chính",
    email: "kds@restaurant.vn",
    password: "KdsPass1",
    role: "KDS",
  });

  const withPhone = prepareCreateStaff({ fullName: "Màn hình Bếp Chính", email: "kds@restaurant.vn", password: "KdsPass1", phone: "0901 234 567" }, "KDS");
  assert.equal(withPhone.payload.phone, "0901 234 567");
});

test("KDS RBAC: OWNER & MANAGER manage KDS; STAFF/KDS/ADMIN cannot; BANNED/REMOVED/self guarded", async () => {
  const { canManageMember, canToggleMemberStatus, canEditMember, canRemoveMemberAssignment } = await load();
  assert.equal(canManageMember("OWNER", "KDS"), true);
  assert.equal(canManageMember("MANAGER", "KDS"), true);
  assert.equal(canManageMember("STAFF", "KDS"), false);
  assert.equal(canManageMember("KDS", "KDS"), false);
  assert.equal(canManageMember("ADMIN", "KDS"), false);

  assert.equal(canToggleMemberStatus("MANAGER", "mgr", kds()), true);
  assert.equal(canToggleMemberStatus("KDS", "other", kds()), false);
  assert.equal(canToggleMemberStatus("OWNER", "owner", kds({ accountStatus: "BANNED" })), false);
  assert.equal(canEditMember("OWNER", kds({ accountStatus: "BANNED" })), false);
  assert.equal(canToggleMemberStatus("OWNER", "owner", kds({ assignmentStatus: "REMOVED" })), false);
  assert.equal(canRemoveMemberAssignment("OWNER", "owner", kds({ assignmentStatus: "REMOVED" })), false);
  assert.equal(canToggleMemberStatus("MANAGER", kdsId, kds()), false); // self
});

test("KDS API mapping uses only WF2-14 branch-scoped endpoints (no /api/users)", async () => {
  const calls = [];
  const { branchStaffService } = await load(async (url, { method = "GET", body }) => {
    const rel = url.replace("http://test.example", "");
    calls.push([method, rel, body ? JSON.parse(body) : undefined]);
    if (method === "GET" && rel.includes("/staff?")) {
      return {
        ok: true,
        json: async () => ({ success: true, data: [kds()], pagination: { page: 1, limit: 10, total: 1, totalPages: 1 }, total: 1 }),
      };
    }
    return { ok: true, json: async () => ({ success: true, data: kds() }) };
  });

  const signal = new AbortController().signal;
  await branchStaffService.listStaff("tok", signal, branchId, {
    role: "KDS", accountStatus: "ACTIVE", assignmentStatus: "ACTIVE", search: "bếp", page: 1, limit: 10,
  });
  await branchStaffService.createStaff("tok", signal, branchId, {
    fullName: "Màn hình Bếp Chính", email: "kds@restaurant.vn", password: "KdsPass1", role: "KDS",
  });
  await branchStaffService.getStaffDetail("tok", signal, branchId, kdsId);
  await branchStaffService.updateAccountStatus("tok", signal, branchId, kdsId, { accountStatus: "INACTIVE" });
  await branchStaffService.updateAccountStatus("tok", signal, branchId, kdsId, { accountStatus: "ACTIVE" });
  await branchStaffService.updateStaff("tok", signal, branchId, kdsId, { fullName: "Màn hình Bếp Nóng" });
  await branchStaffService.removeAssignment("tok", signal, branchId, kdsId);

  assert.deepEqual(calls, [
    ["GET", `/api/branches/${branchId}/staff?role=KDS&accountStatus=ACTIVE&assignmentStatus=ACTIVE&search=b%E1%BA%BFp&page=1&limit=10`, undefined],
    ["POST", `/api/branches/${branchId}/staff`, { fullName: "Màn hình Bếp Chính", email: "kds@restaurant.vn", password: "KdsPass1", role: "KDS" }],
    ["GET", `/api/branches/${branchId}/staff/${kdsId}`, undefined],
    ["PATCH", `/api/branches/${branchId}/staff/${kdsId}/status`, { accountStatus: "INACTIVE" }],
    ["PATCH", `/api/branches/${branchId}/staff/${kdsId}/status`, { accountStatus: "ACTIVE" }],
    ["PUT", `/api/branches/${branchId}/staff/${kdsId}`, { fullName: "Màn hình Bếp Nóng" }],
    ["DELETE", `/api/branches/${branchId}/staff/${kdsId}/assignment`, undefined],
  ]);
  assert.ok(calls.every(([, rel]) => !rel.startsWith("/api/users")));
});

test("KDS error mapping: duplicate email, permission, banned, and network failures", async () => {
  const respond = (status, errorCode) => async () => ({
    ok: false,
    status,
    json: async () => ({ success: false, errorCode }),
  });

  const dup = await load(respond(409, "DUPLICATE_EMAIL"));
  await assert.rejects(
    dup.branchStaffService.createStaff("tok", new AbortController().signal, branchId, {
      fullName: "Màn hình Bếp Chính", email: "kds@restaurant.vn", password: "KdsPass1", role: "KDS",
    }),
    (error) => error.code === "DUPLICATE_EMAIL" && dup.branchStaffErrorMessage(error) === "Email đã được sử dụng."
      && dup.isBranchStaffNetworkError(error) === false,
  );

  const forbidden = await load(respond(403, "FORBIDDEN"));
  await assert.rejects(
    forbidden.branchStaffService.listStaff("tok", new AbortController().signal, branchId, { role: "KDS" }),
    (error) => error.status === 403
      && forbidden.branchStaffErrorMessage(error) === "Bạn không có quyền thực hiện thao tác này.",
  );

  const banned = await load(respond(403, "ACCOUNT_BANNED_BY_ADMIN"));
  await assert.rejects(
    banned.branchStaffService.updateAccountStatus("tok", new AbortController().signal, branchId, kdsId, { accountStatus: "ACTIVE" }),
    (error) => error.code === "ACCOUNT_BANNED_BY_ADMIN" && banned.branchStaffErrorMessage(error).includes("BANNED"),
  );

  const crossTenant = await load(respond(404, "BRANCH_NOT_FOUND"));
  await assert.rejects(
    crossTenant.branchStaffService.listStaff("tok", new AbortController().signal, branchId, { role: "KDS" }),
    (error) => error.status === 404 && error.code === "BRANCH_NOT_FOUND",
  );

  const offline = await load(async () => {
    throw new TypeError("Failed to fetch");
  });
  await assert.rejects(
    offline.branchStaffService.listStaff("tok", new AbortController().signal, branchId, { role: "KDS" }),
    (error) => offline.isBranchStaffNetworkError(error)
      && offline.branchStaffErrorMessage(error) === "Không thể kết nối máy chủ. Vui lòng thử lại.",
  );
});

test("Create response never exposes password material to the UI layer", async () => {
  const { branchStaffService } = await load(async () => ({
    ok: true,
    json: async () => ({ success: true, data: kds() }),
  }));
  const created = await branchStaffService.createStaff("tok", new AbortController().signal, branchId, {
    fullName: "Màn hình Bếp Chính", email: "kds@restaurant.vn", password: "KdsPass1", role: "KDS",
  });
  const keys = Object.keys(created);
  for (const forbidden of ["password", "passwordHash", "accessToken", "refreshToken", "secret"]) {
    assert.equal(keys.includes(forbidden), false);
  }
});
