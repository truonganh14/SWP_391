import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { createContext, SourceTextModule } from "node:vm";
import ts from "typescript";

// WF2-15 · Staff POS detail sheet & row action tests (real WF2-14 contract mapping).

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
  return serviceMod.namespace;
}

const plain = (value) => JSON.parse(JSON.stringify(value));
const branchId = "6748762d9758a962e4dfbd81";
const staffId = "6748762d9758a962e4dfbd90";

const staff = (overrides = {}) => ({
  userId: staffId,
  id: staffId,
  _id: staffId,
  fullName: "Nguyễn Thị Lan",
  name: "Nguyễn Thị Lan",
  email: "lan.pos@dineaura.vn",
  phone: "0909123456",
  avatar: null,
  role: "STAFF",
  accountStatus: "ACTIVE",
  assignmentStatus: "ACTIVE",
  branchId,
  restaurantId: "6748762d9758a962e4dfbd80",
  isVerified: true,
  isFirstLogin: false,
  assignedAt: "2026-12-08T07:00:00Z",
  removedAt: null,
  createdAt: "2026-12-08T07:00:00Z",
  updatedAt: "2026-12-08T07:00:00Z",
  ...overrides,
});

test("Staff POS detail: fetches exact branch-scoped staff member and formats display fields without secrets", async () => {
  const calls = [];
  const {
    branchStaffService,
    memberInitials,
    roleLabel,
    accountStatusLabel,
    assignmentStatusLabel,
    displayUsername,
  } = await load(async (url, { method = "GET", headers }) => {
    calls.push([method, url.replace("http://test.example", ""), headers.Authorization]);
    return {
      ok: true,
      json: async () => ({ success: true, data: staff() }),
    };
  });

  const detail = await branchStaffService.getStaffDetail("tok-owner", new AbortController().signal, branchId, staffId);
  assert.deepEqual(calls, [["GET", `/api/branches/${branchId}/staff/${staffId}`, "Bearer tok-owner"]]);
  assert.equal(detail.userId, staffId);
  assert.equal(memberInitials(detail.fullName), "NL");
  assert.equal(roleLabel(detail.role), "Nhân viên");
  assert.equal(accountStatusLabel(detail.accountStatus), "Hoạt động");
  assert.equal(assignmentStatusLabel(detail.assignmentStatus), "Đang phân công");
  assert.equal(displayUsername(detail), "lan.pos@dineaura.vn");

  for (const sensitive of ["password", "passwordHash", "accessToken", "refreshToken", "secret"]) {
    assert.equal(Object.hasOwn(detail, sensitive), false);
  }
});

test("Staff POS edit: sends only changed backend-supported fields and respects Owner vs Manager role rules", async () => {
  const calls = [];
  const original = staff({ fullName: "Nguyễn Thị Lan", phone: "0909123456", avatar: "https://cdn.example/a.png" });
  const { prepareUpdateStaff, branchStaffService } = await load(async (url, { method, body }) => {
    calls.push([method, url.replace("http://test.example", ""), JSON.parse(body)]);
    return {
      ok: true,
      json: async () => ({
        success: true,
        data: staff({ fullName: "Nguyễn Lan Anh", phone: null, avatar: null }),
      }),
    };
  });

  // Invalid inputs rejected before calling backend
  const invalid = prepareUpdateStaff(original, {
    fullName: "   ",
    phone: "not-a-phone",
    avatar: "x".repeat(501),
    role: "STAFF",
  }, true);
  assert.equal(invalid.valid, false);
  assert.deepEqual(Object.keys(invalid.errors).sort(), ["avatar", "fullName", "phone"]);

  // Manager can edit profile fields but role switch STAFF -> KDS is ignored
  const managerDraft = prepareUpdateStaff(original, {
    fullName: "Nguyễn Lan Anh",
    phone: "",
    avatar: "",
    role: "KDS",
  }, false);
  assert.equal(managerDraft.valid, true);
  assert.equal(managerDraft.hasChanges, true);
  assert.deepEqual(plain(managerDraft.payload), {
    fullName: "Nguyễn Lan Anh",
    phone: "",
    avatar: "",
  });

  const updated = await branchStaffService.updateStaff(
    "tok-mgr",
    new AbortController().signal,
    branchId,
    staffId,
    managerDraft.payload,
  );
  assert.equal(updated.fullName, "Nguyễn Lan Anh");
  assert.deepEqual(calls, [
    ["PUT", `/api/branches/${branchId}/staff/${staffId}`, { fullName: "Nguyễn Lan Anh", phone: "", avatar: "" }],
  ]);
  // Never leaks restaurantId or ownerId in payload
  assert.equal(Object.hasOwn(calls[0][2], "restaurantId"), false);
  assert.equal(Object.hasOwn(calls[0][2], "ownerId"), false);
});

test("Staff POS lock & unlock: toggles ACTIVE <-> INACTIVE via PATCH status and recalculates stats accurately", async () => {
  const calls = [];
  const { branchStaffService, computeBranchStaffStats } = await load(async (url, { method, body }) => {
    const parsed = JSON.parse(body);
    calls.push([method, url.replace("http://test.example", ""), parsed]);
    return {
      ok: true,
      json: async () => ({
        success: true,
        data: staff({ accountStatus: parsed.accountStatus }),
      }),
    };
  });

  const locked = await branchStaffService.updateAccountStatus(
    "tok-mgr",
    new AbortController().signal,
    branchId,
    staffId,
    { accountStatus: "INACTIVE" },
  );
  assert.equal(locked.accountStatus, "INACTIVE");
  assert.equal(locked.assignmentStatus, "ACTIVE");

  const statsAfterLock = computeBranchStaffStats([
    locked,
    staff({ userId: "stf-2", accountStatus: "ACTIVE" }),
  ]);
  assert.equal(statsAfterLock.staffTotal, 2);
  assert.equal(statsAfterLock.staffActive, 1);

  const unlocked = await branchStaffService.updateAccountStatus(
    "tok-mgr",
    new AbortController().signal,
    branchId,
    staffId,
    { accountStatus: "ACTIVE" },
  );
  assert.equal(unlocked.accountStatus, "ACTIVE");
  assert.equal(unlocked.assignmentStatus, "ACTIVE");

  const statsAfterUnlock = computeBranchStaffStats([
    unlocked,
    staff({ userId: "stf-2", accountStatus: "ACTIVE" }),
  ]);
  assert.equal(statsAfterUnlock.staffTotal, 2);
  assert.equal(statsAfterUnlock.staffActive, 2);

  assert.deepEqual(calls, [
    ["PATCH", `/api/branches/${branchId}/staff/${staffId}/status`, { accountStatus: "INACTIVE" }],
    ["PATCH", `/api/branches/${branchId}/staff/${staffId}/status`, { accountStatus: "ACTIVE" }],
  ]);
});

test("Staff POS remove assignment: revokes branch assignment without deleting or locking user account", async () => {
  const calls = [];
  const { branchStaffService, computeBranchStaffStats, accountStatusLabel, assignmentStatusLabel } = await load(
    async (url, { method, headers }) => {
      calls.push([method, url.replace("http://test.example", ""), headers.Authorization]);
      return {
        ok: true,
        json: async () => ({
          success: true,
          data: staff({
            accountStatus: "ACTIVE",
            assignmentStatus: "REMOVED",
            branchId: null,
            removedAt: "2026-12-09T05:00:00Z",
          }),
        }),
      };
    },
  );

  const removed = await branchStaffService.removeAssignment("tok-owner", new AbortController().signal, branchId, staffId);
  assert.deepEqual(calls, [["DELETE", `/api/branches/${branchId}/staff/${staffId}/assignment`, "Bearer tok-owner"]]);
  // User remains ACTIVE, only branch assignment becomes REMOVED
  assert.equal(removed.accountStatus, "ACTIVE");
  assert.equal(removed.assignmentStatus, "REMOVED");
  assert.equal(accountStatusLabel(removed.accountStatus), "Hoạt động");
  assert.equal(assignmentStatusLabel(removed.assignmentStatus), "Đã gỡ phân công");

  // Removed assignment is excluded from active branch stats
  const stats = computeBranchStaffStats([removed, staff({ userId: "stf-2", accountStatus: "ACTIVE" })]);
  assert.equal(stats.staffTotal, 1);
  assert.equal(stats.staffActive, 1);
});

test("Staff POS RBAC, tenant isolation, and error recovery preserve state on API failures", async () => {
  const respond = (status, errorCode) => async () => ({
    ok: false,
    status,
    json: async () => ({ success: false, errorCode }),
  });

  const base = await load();
  const activeStaff = staff();
  const bannedStaff = staff({ accountStatus: "BANNED" });
  const removedStaff = staff({ assignmentStatus: "REMOVED" });

  // Owner & Manager can edit, toggle, and remove STAFF; STAFF/KDS/ADMIN cannot
  for (const allowedRole of ["OWNER", "MANAGER"]) {
    assert.equal(base.canEditMember(allowedRole, activeStaff), true);
    assert.equal(base.canToggleMemberStatus(allowedRole, "actor-1", activeStaff), true);
    assert.equal(base.canRemoveMemberAssignment(allowedRole, "actor-1", activeStaff), true);
    // BANNED & REMOVED & self guards
    assert.equal(base.canEditMember(allowedRole, bannedStaff), false);
    assert.equal(base.canToggleMemberStatus(allowedRole, "actor-1", bannedStaff), false);
    assert.equal(base.canEditMember(allowedRole, removedStaff), false);
    assert.equal(base.canToggleMemberStatus(allowedRole, "actor-1", removedStaff), false);
    assert.equal(base.canRemoveMemberAssignment(allowedRole, "actor-1", removedStaff), false);
    assert.equal(base.canToggleMemberStatus(allowedRole, staffId, activeStaff), false);
    assert.equal(base.canRemoveMemberAssignment(allowedRole, staffId, activeStaff), false);
  }
  for (const deniedRole of ["STAFF", "KDS", "ADMIN"]) {
    assert.equal(base.canEditMember(deniedRole, activeStaff), false);
    assert.equal(base.canToggleMemberStatus(deniedRole, "actor-1", activeStaff), false);
    assert.equal(base.canRemoveMemberAssignment(deniedRole, "actor-1", activeStaff), false);
  }

  // Tenant isolation & error mapping
  const otherBranch = await load(respond(404, "BRANCH_NOT_FOUND"));
  await assert.rejects(
    otherBranch.branchStaffService.getStaffDetail("tok", new AbortController().signal, "other-branch", staffId),
    (err) => err.status === 404 && err.code === "BRANCH_NOT_FOUND",
  );

  const selfModify = await load(respond(400, "CANNOT_MODIFY_SELF"));
  await assert.rejects(
    selfModify.branchStaffService.updateAccountStatus("tok", new AbortController().signal, branchId, staffId, {
      accountStatus: "INACTIVE",
    }),
    (err) => err.status === 400 && err.code === "CANNOT_MODIFY_SELF",
  );

  const busy = await load(respond(409, "BRANCH_MUTATION_BUSY"));
  await assert.rejects(
    busy.branchStaffService.removeAssignment("tok", new AbortController().signal, branchId, staffId),
    (err) => err.status === 409 && err.code === "BRANCH_MUTATION_BUSY",
  );

  const expired = await load(respond(401, "UNAUTHORIZED"));
  await assert.rejects(
    expired.branchStaffService.updateAccountStatus("tok", new AbortController().signal, branchId, staffId, {
      accountStatus: "ACTIVE",
    }),
    (err) => err.status === 401,
  );

  // Source object remains intact after failed API call
  assert.equal(activeStaff.accountStatus, "ACTIVE");
  assert.equal(activeStaff.assignmentStatus, "ACTIVE");
});
