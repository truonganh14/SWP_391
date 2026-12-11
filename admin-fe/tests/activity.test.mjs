import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { createContext, SourceTextModule } from "node:vm";
import ts from "typescript";

async function load(fetchImpl = globalThis.fetch, env = {}) {
  const context = createContext({
    AbortSignal,
    fetch: fetchImpl,
    Intl,
    Date,
    Number,
    Math,
    Map,
    Set,
    Promise,
    Array,
    Object,
    String,
    Boolean,
    Error,
    RegExp,
    URL,
    URLSearchParams,
    JSON,
    encodeURIComponent,
    decodeURIComponent,
  });

  const files = [
    { key: "@/shared/auth", path: "../src/shared/auth.ts" },
    { key: "./activityService", path: "../src/features/activity/activityService.ts" },
  ];
  const modules = new Map();

  for (const { key, path } of files) {
    const source = await readFile(new URL(path, import.meta.url), "utf8");
    const { outputText } = ts.transpileModule(source, {
      compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
    });
    modules.set(
      key,
      new SourceTextModule(outputText, {
        context,
        initializeImportMeta(meta) {
          meta.env = { VITE_API_BASE_URL: "http://test.example", ...env };
        },
      }),
    );
  }

  const activityModule = modules.get("./activityService");
  await activityModule.link((specifier) => modules.get(specifier));
  await activityModule.evaluate();
  return activityModule.namespace;
}

const plain = (value) => JSON.parse(JSON.stringify(value));

test("enforces RBAC for branch activity: Owner and Manager allowed, Staff/KDS/unknown blocked", async () => {
  const { canAccessBranchActivity } = await load();

  assert.equal(canAccessBranchActivity("OWNER"), true);
  assert.equal(canAccessBranchActivity("MANAGER"), true);
  assert.equal(canAccessBranchActivity("STAFF"), false);
  assert.equal(canAccessBranchActivity("KDS"), false);
  assert.equal(canAccessBranchActivity("ADMIN"), false);
  assert.equal(canAccessBranchActivity(undefined), false);
});

test("computes time presets in restaurant timezone and validates custom date ranges", async () => {
  const { computeActivityDateRange, validateActivityDateRange, formatAuditTimestamp, formatIpAddress } = await load();

  const fixedNow = new Date("2026-12-09T03:00:00Z"); // 10:00 in Asia/Ho_Chi_Minh
  assert.deepEqual(plain(computeActivityDateRange("today", "Asia/Ho_Chi_Minh", fixedNow)), {
    from: "2026-12-09",
    to: "2026-12-09",
  });
  assert.deepEqual(plain(computeActivityDateRange("7d", "Asia/Ho_Chi_Minh", fixedNow)), {
    from: "2026-12-03",
    to: "2026-12-09",
  });
  assert.deepEqual(plain(computeActivityDateRange("30d", "Asia/Ho_Chi_Minh", fixedNow)), {
    from: "2026-11-10",
    to: "2026-12-09",
  });

  assert.equal(validateActivityDateRange("2026-12-10", "2026-12-09").valid, false);
  assert.equal(validateActivityDateRange("2025-01-01", "2026-12-09").valid, false);
  assert.deepEqual(plain(validateActivityDateRange("2026-12-01", "2026-12-09")), {
    valid: true,
    dayCount: 9,
  });

  const formatted = formatAuditTimestamp("2026-12-09T03:15:30Z", "Asia/Ho_Chi_Minh");
  assert.match(formatted, /09\/12\/2026/);
  assert.match(formatted, /10:15:30/);
  assert.equal(formatAuditTimestamp("invalid"), "—");
  assert.equal(formatIpAddress("  192.168.1.24  "), "192.168.1.24");
  assert.equal(formatIpAddress(""), "—");
});

test("redacts passwords, tokens, secrets, and pins from audit snapshots and changes", async () => {
  const { sanitizeAuditSnapshot, sanitizeAuditChanges } = await load();

  const snapshot = sanitizeAuditSnapshot({
    bankName: "Vietcombank",
    cassoSecretToken: "super-secret-casso-value",
    bankPin: "970436",
    nested: {
      passwordHash: "$2a$10$secret",
      accessToken: "jwt-token-123",
      safeField: "visible",
    },
  });

  assert.equal(snapshot.bankName, "Vietcombank");
  assert.equal(snapshot.cassoSecretToken, "[Đã ẩn vì bảo mật]");
  assert.equal(snapshot.bankPin, "[Đã ẩn vì bảo mật]");
  assert.equal(snapshot.nested.passwordHash, "[Đã ẩn vì bảo mật]");
  assert.equal(snapshot.nested.accessToken, "[Đã ẩn vì bảo mật]");
  assert.equal(snapshot.nested.safeField, "visible");

  const changes = sanitizeAuditChanges([
    { field: "name", before: "Bàn 1", after: "Bàn VIP 1" },
    { field: "password", before: "oldpass", after: "newpass" },
    { field: "refreshToken", before: "tok1", after: "tok2" },
  ]);

  assert.deepEqual(plain(changes), [
    { field: "name", before: "Bàn 1", after: "Bàn VIP 1" },
    { field: "password", before: "[Đã ẩn vì bảo mật]", after: "[Đã ẩn vì bảo mật]" },
    { field: "refreshToken", before: "[Đã ẩn vì bảo mật]", after: "[Đã ẩn vì bảo mật]" },
  ]);
});

test("builds server-side query params and enforces read-only GET service with tenant isolation", async () => {
  const calls = [];
  const branchId = "6748762d9758a962e4dfbd81";
  const restaurantId = "6748762d9758a962e4dfbd01";

  const mockFetch = async (url, init) => {
    calls.push({ url: String(url), method: init?.method, auth: init?.headers?.Authorization });
    if (String(url).includes("/audit-logs/log-1")) {
      return {
        ok: true,
        status: 200,
        async json() {
          return {
            success: true,
            data: {
              id: "log-1",
              timestamp: "2026-12-09T04:00:00Z",
              actorName: "Nguyễn Văn A",
              actorEmail: "owner@dineaura.vn",
              actorRole: "OWNER",
              category: "table",
              action: "TABLE_UPDATED",
              description: "Cập nhật sức chứa Bàn 05",
              ipAddress: "10.0.0.15",
              targetType: "Table",
              targetLabel: "Bàn 05",
              branchId,
              restaurantId,
              changes: [{ field: "capacity", before: 4, after: 6 }],
            },
          };
        },
      };
    }
    return {
      ok: true,
      status: 200,
      async json() {
        return {
          success: true,
          data: {
            items: [
              {
                id: "log-1",
                timestamp: "2026-12-09T04:00:00Z",
                actorName: "Nguyễn Văn A",
                actorEmail: "owner@dineaura.vn",
                actorRole: "OWNER",
                category: "table",
                action: "TABLE_UPDATED",
                description: "Cập nhật sức chứa Bàn 05",
                ipAddress: "10.0.0.15",
                branchId,
                restaurantId,
              },
              {
                // Cross-tenant/cross-branch record must be filtered out by defense-in-depth guard
                id: "log-foreign",
                timestamp: "2026-12-09T04:05:00Z",
                actorName: "Foreign User",
                actorRole: "OWNER",
                category: "branch",
                action: "BRANCH_UPDATED",
                description: "Should not appear",
                branchId: "6748762d9758a962e4dfbd99",
                restaurantId: "6748762d9758a962e4dfbd98",
              },
            ],
            pagination: { page: 2, limit: 20, total: 25, totalPages: 2 },
            totalUnfiltered: 120,
            supportedCategories: ["branch", "room", "table"],
            supportedRoles: ["OWNER", "MANAGER", "STAFF"],
            detailSupported: true,
          },
        };
      },
    };
  };

  const { activityService, buildAuditLogQueryString } = await load(mockFetch);

  // Read-only invariant: only GET methods exist
  assert.deepEqual(Object.keys(activityService).sort(), ["getBranchActivityDetail", "listBranchActivity"]);
  assert.equal(Object.isFrozen(activityService), true);

  const qs = buildAuditLogQueryString({
    search: "Bàn 05",
    category: "table",
    role: "OWNER",
    from: "2026-12-01",
    to: "2026-12-09",
    page: 2,
    limit: 20,
  });
  assert.match(qs, /page=2/);
  assert.match(qs, /limit=20/);
  assert.match(qs, /category=table/);
  assert.match(qs, /role=OWNER/);
  assert.match(qs, /from=2026-12-01/);
  assert.match(qs, /to=2026-12-09/);

  const pageResult = await activityService.listBranchActivity(
    "token-abc",
    new AbortController().signal,
    branchId,
    { search: "Bàn 05", category: "table", role: "OWNER", page: 2, limit: 20 },
    restaurantId,
  );

  assert.equal(calls[0].method, "GET");
  assert.equal(calls[0].auth, "Bearer token-abc");
  assert.equal(pageResult.items.length, 1);
  assert.equal(pageResult.items[0].id, "log-1");
  assert.equal(pageResult.totalUnfiltered, 120);
  assert.equal(pageResult.pagination.total, 25);
  assert.deepEqual(plain(pageResult.supportedCategories), ["branch", "room", "table"]);

  const detail = await activityService.getBranchActivityDetail(
    "token-abc",
    new AbortController().signal,
    branchId,
    "log-1",
    restaurantId,
  );
  assert.equal(calls[1].method, "GET");
  assert.deepEqual(plain(detail.changes), [{ field: "capacity", before: 4, after: 6 }]);
});

test("maps API errors cleanly without fabricating fallback audit logs", async () => {
  const failingFetch = async () => ({
    ok: false,
    status: 500,
    async json() {
      return { success: false, errorCode: "INTERNAL_ERROR", message: "Server error" };
    },
  });

  const { activityService, ActivityApiError, activityErrorMessage } = await load(failingFetch);

  await assert.rejects(
    () =>
      activityService.listBranchActivity(
        "token-abc",
        new AbortController().signal,
        "6748762d9758a962e4dfbd81",
        { page: 1, limit: 10 },
      ),
    (error) => {
      assert.ok(error instanceof ActivityApiError);
      assert.equal(error.status, 500);
      assert.equal(error.code, "INTERNAL_ERROR");
      assert.equal(error.serverMessage, "Server error");
      assert.equal(activityErrorMessage(error), "Không thể tải lịch sử hoạt động.");
      return true;
    },
  );
});
