import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { createContext, SourceTextModule } from "node:vm";
import ts from "typescript";
import { byFileName, srcUrl } from "./srcFiles.mjs";

async function load(fetch = globalThis.fetch) {
  const context = createContext({ AbortSignal, fetch, Intl, Date, Number, Math, Map, Set, Promise, Array, Object, String, Boolean, Error, URL, encodeURIComponent, decodeURIComponent });
  const modules = new Map();
  for (const name of ["analytics", "branchDetail", "tableStatus", "tableQr", "roomTable", "branch", "auth", "restaurant"]) {
    const source = await readFile(srcUrl(name), "utf8");
    const { outputText } = ts.transpileModule(source, {
      compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
    });
    modules.set(`./${name}`, new SourceTextModule(outputText, {
      context,
      initializeImportMeta(meta) { meta.env = { VITE_API_BASE_URL: "http://test.example" }; },
    }));
  }
  const module = modules.get("./analytics");
  await module.link(byFileName(modules));
  await module.evaluate();
  const branchDetail = modules.get("./branchDetail");
  await branchDetail.link(byFileName(modules));
  await branchDetail.evaluate();
  return { ...module.namespace, ...branchDetail.namespace };
}

const plain = (value) => JSON.parse(JSON.stringify(value));

test("builds chain and branch analytics routes and matches branch analytics paths", async () => {
  const { chainAnalyticsPath, branchAnalyticsPath, matchBranchDetailPath, branchModuleLabel } = await load();
  const id = "6748762d9758a962e4dfbd81";

  assert.equal(chainAnalyticsPath("/pho-vn/dashboard"), "/pho-vn/dashboard/analytics");
  assert.equal(chainAnalyticsPath("/dashboard"), "/analytics");
  assert.equal(branchAnalyticsPath("/pho-vn/dashboard", id), `/pho-vn/dashboard/branches/${id}/analytics`);
  assert.equal(branchAnalyticsPath("/dashboard", id), `/branches/${id}/analytics`);

  assert.deepEqual(plain(matchBranchDetailPath(`/pho-vn/dashboard/branches/${id}/analytics`)), {
    scope: "owner",
    slug: "pho-vn",
    branchId: id,
    module: "analytics",
  });
  assert.deepEqual(plain(matchBranchDetailPath(`/branches/${id}/analytics`)), {
    scope: "manager",
    branchId: id,
    module: "analytics",
  });
  assert.equal(branchModuleLabel("analytics"), "Báo cáo & thống kê");
});

test("enforces RBAC and manage_report permission for chain and branch analytics", async () => {
  const { canAccessAnalytics } = await load();

  assert.equal(canAccessAnalytics("OWNER", "chain"), true);
  assert.equal(canAccessAnalytics("OWNER", "branch"), true);
  assert.equal(canAccessAnalytics("MANAGER", "chain"), false);
  assert.equal(canAccessAnalytics("MANAGER", "branch"), true);
  assert.equal(canAccessAnalytics("STAFF", "branch"), false);
  assert.equal(canAccessAnalytics("KDS", "branch"), false);
  assert.equal(canAccessAnalytics(undefined, "branch"), false);

  assert.equal(canAccessAnalytics("OWNER", "chain", ["manage_branch", "manage_report"]), true);
  assert.equal(canAccessAnalytics("OWNER", "chain", ["manage_branch", "manage_table"]), false);
  assert.equal(canAccessAnalytics("MANAGER", "branch", ["manage_branch"]), false);
});

test("computes date presets in restaurant timezone and equal-length previous periods", async () => {
  const { computePresetDateRange, computePreviousDateRange, validateDateRange, resolveTimezone } = await load();

  assert.equal(resolveTimezone("Asia/Ho_Chi_Minh"), "Asia/Ho_Chi_Minh");
  assert.equal(resolveTimezone("Invalid/Timezone"), "Asia/Ho_Chi_Minh");

  // 2026-12-09T01:00:00Z is 2026-12-09 in Asia/Ho_Chi_Minh
  const fixedNow = new Date("2026-12-09T01:00:00Z");
  assert.deepEqual(plain(computePresetDateRange("7d", "Asia/Ho_Chi_Minh", fixedNow)), {
    from: "2026-12-03",
    to: "2026-12-09",
  });
  assert.deepEqual(plain(computePresetDateRange("30d", "Asia/Ho_Chi_Minh", fixedNow)), {
    from: "2026-11-10",
    to: "2026-12-09",
  });
  assert.deepEqual(plain(computePresetDateRange("this_month", "Asia/Ho_Chi_Minh", fixedNow)), {
    from: "2026-12-01",
    to: "2026-12-09",
  });

  // Equal-length previous period (7 days -> prior 7 days)
  assert.deepEqual(plain(computePreviousDateRange("2026-12-03", "2026-12-09")), {
    from: "2026-11-26",
    to: "2026-12-02",
  });

  assert.equal(validateDateRange("2026-12-10", "2026-12-09").valid, false);
  assert.equal(validateDateRange("2025-01-01", "2026-12-09").valid, false);
  assert.deepEqual(plain(validateDateRange("2026-12-01", "2026-12-09")), { valid: true, dayCount: 9 });
});

test("aggregates real WF2 branch and table snapshot metrics without fabricating missing seats", async () => {
  const { summarizeBranches, summarizeTableSnapshots, buildBranchComparisonItems } = await load();

  const branches = [
    { id: "b1", _id: "b1", restaurantId: "r1", name: "Chi nhánh 1", isActive: true, isDeleted: false },
    { id: "b2", _id: "b2", restaurantId: "r1", name: "Chi nhánh 2", isActive: false, isDeleted: false },
    { id: "b3", _id: "b3", restaurantId: "r1", name: "Đã xóa", isActive: true, isDeleted: true },
  ];
  assert.deepEqual(plain(summarizeBranches(branches)), {
    totalBranches: 2,
    activeBranches: 1,
    inactiveBranches: 1,
  });

  const completeSnapshot = {
    restaurantId: "r1",
    branchId: "b1",
    branchActive: true,
    branchRevision: 2,
    snapshotAt: "2026-12-09T05:00:00Z",
    summary: { totalTables: 2, available: 1, occupied: 1, unavailable: 0, disabled: 0 },
    tables: [
      { tableId: "t1", capacity: 4, guestSessionOpen: true },
      { tableId: "t2", capacity: 6, guestSessionOpen: false },
    ],
  };
  const complete = summarizeTableSnapshots([completeSnapshot]);
  assert.equal(complete.totalTables, 2);
  assert.equal(complete.occupiedTables, 1);
  assert.equal(complete.totalSeats, 10);
  assert.equal(complete.hasCompleteSeatData, true);
  assert.equal(complete.occupancyRate, 50);

  const incompleteSnapshot = {
    ...completeSnapshot,
    branchId: "b2",
    tables: [
      { tableId: "t3", capacity: 4, guestSessionOpen: false },
      { tableId: "t4", capacity: null, guestSessionOpen: false },
    ],
  };
  const incomplete = summarizeTableSnapshots([completeSnapshot, incompleteSnapshot]);
  assert.equal(incomplete.totalTables, 4);
  assert.equal(incomplete.totalSeats, null);
  assert.equal(incomplete.hasCompleteSeatData, false);

  const comparison = buildBranchComparisonItems(branches, new Map([["b1", completeSnapshot]]));
  assert.equal(comparison.length, 2);
  assert.equal(comparison[0].totalTables, 2);
  assert.equal(comparison[0].occupiedTables, 1);
  assert.equal(comparison[0].revenue, null);
  assert.equal(comparison[1].totalTables, null);
});

test("isolates per-branch snapshot errors and builds safe operational CSV", async () => {
  const { fetchScopeTableSnapshots, buildOperationalCsv } = await load(async (url) => {
    if (url.includes("b2")) {
      return { ok: false, status: 503, json: async () => ({ success: false, errorCode: "DATABASE_UNAVAILABLE" }) };
    }
    return {
      ok: true,
      json: async () => ({
        success: true,
        data: {
          restaurantId: "r1",
          branchId: "b1",
          branchActive: true,
          branchRevision: 1,
          snapshotAt: "2026-12-09T05:00:00Z",
          summary: { totalTables: 3, available: 2, occupied: 1, unavailable: 0, disabled: 0 },
          tables: [
            { tableId: "t1", capacity: 4, guestSessionOpen: true },
            { tableId: "t2", capacity: 4, guestSessionOpen: false },
            { tableId: "t3", capacity: 2, guestSessionOpen: false },
          ],
        },
      }),
    };
  });

  const result = await fetchScopeTableSnapshots("unit-token", new AbortController().signal, ["b1", "b2"]);
  assert.equal(result.unauthorized, false);
  assert.equal(result.snapshots.length, 1);
  assert.deepEqual(plain(result.failedBranchIds), ["b2"]);

  const csv = buildOperationalCsv({
    scopeLabel: "Toàn chuỗi nhà hàng",
    dateRange: { from: "2026-12-03", to: "2026-12-09" },
    groupBy: "day",
    timezone: "Asia/Ho_Chi_Minh",
    currency: "VND",
    branchSummary: { totalBranches: 2, activeBranches: 1, inactiveBranches: 1 },
    tableSummary: {
      totalTables: 3,
      occupiedTables: 1,
      availableTables: 2,
      unavailableTables: 0,
      disabledTables: 0,
      totalSeats: 10,
      hasCompleteSeatData: true,
      occupancyRate: 33.3,
      activeSessionsCount: 1,
      latestSnapshotAt: "2026-12-09T05:00:00Z",
    },
  });
  assert.equal(csv.startsWith("\uFEFF"), true);
  assert.match(csv, /03\/12\/2026 - 09\/12\/2026/);
  assert.match(csv, /Tổng số bàn,3/);
  assert.match(csv, /Tổng chỗ ngồi,10/);
  assert.match(csv, /Chưa có API báo cáo WF4\/WF5/);
});

test("computes financial KPI deltas, heatmap peak, payment mix, branch revenue share, and financial CSV", async () => {
  const {
    computePercentChange,
    buildHeatmapData,
    buildPaymentMix,
    buildRevenueTrendData,
    buildBranchComparisonItems,
    buildOperationalCsv,
  } = await load();

  assert.equal(computePercentChange(200_000, 100_000), 100);
  assert.equal(computePercentChange(50_000, 100_000), -50);
  assert.equal(computePercentChange(0, 0), 0);
  assert.equal(computePercentChange(100_000, 0), null);

  const heatmap = buildHeatmapData(
    [
      { dayIndex: 0, hour: 12, revenue: 120_000, orders: 2 },
      { dayIndex: 4, hour: 19, revenue: 450_000, orders: 6 },
    ],
    "Asia/Ho_Chi_Minh",
  );
  assert.equal(heatmap.maxRevenue, 450_000);
  assert.equal(heatmap.peakRevenue, 450_000);
  assert.equal(heatmap.peakLabel, "T6 · 19:00–20:00");

  const mix = buildPaymentMix({ revenue: 500_000, cash: 200_000, online: 300_000 });
  assert.equal(mix.totalCollected, 500_000);
  assert.equal(mix.cashPercent, 40);
  assert.equal(mix.transferPercent, 60);

  const trend = buildRevenueTrendData({
    totals: { revenue: 300_000, payments: 3 },
    previousTotals: { revenue: 200_000, payments: 2 },
    points: [{ key: "2026-12-09", label: "09/12", revenue: 300_000, orders: 3 }],
  });
  assert.equal(trend.averageOrderValue, 100_000);
  assert.equal(trend.changePercent, 50);

  const branches = [
    { id: "b1", _id: "b1", restaurantId: "r1", name: "Chi nhánh 1", isActive: true, isDeleted: false },
    { id: "b2", _id: "b2", restaurantId: "r1", name: "Chi nhánh 2", isActive: true, isDeleted: false },
  ];
  const revMap = new Map([
    ["b1", { revenue: 300_000, payments: 3 }],
    ["b2", { revenue: 100_000, payments: 1 }],
  ]);
  const comparison = buildBranchComparisonItems(branches, new Map(), revMap);
  assert.equal(comparison[0].revenue, 300_000);
  assert.equal(comparison[0].orders, 3);
  assert.equal(comparison[0].sharePercent, 75);
  assert.equal(comparison[1].sharePercent, 25);

  const csv = buildOperationalCsv({
    scopeLabel: "Toàn chuỗi nhà hàng",
    dateRange: { from: "2026-12-03", to: "2026-12-09" },
    groupBy: "day",
    timezone: "Asia/Ho_Chi_Minh",
    currency: "VND",
    revenueTrend: trend,
    paymentMix: mix,
    branchItems: comparison,
  });
  assert.match(csv, /DineAura - Báo cáo doanh thu & vận hành/);
  assert.match(csv, /Số hóa đơn đã thanh toán,3/);
  assert.match(csv, /75\.0%/);
});

test("ranks today branch revenue items for dashboard and filters deleted branches", async () => {
  const { buildTodayBranchRevenueItems } = await load();
  const branches = [
    { id: "b1", _id: "b1", restaurantId: "r1", name: "No 2", isActive: true, isDeleted: false },
    { id: "b2", _id: "b2", restaurantId: "r1", name: "No 3", isActive: true, isDeleted: false },
    { id: "b3", _id: "b3", restaurantId: "r1", name: "No 4", isActive: false, isDeleted: false },
    { id: "b4", _id: "b4", restaurantId: "r1", name: "Deleted", isActive: true, isDeleted: true },
  ];
  const ranked = buildTodayBranchRevenueItems(branches, [
    { branchId: "b1", totals: { revenue: 150_000, payments: 2 } },
    { branchId: "b2", totals: { revenue: 450_000, payments: 5 } },
  ]);

  assert.equal(ranked.length, 3);
  assert.equal(ranked[0].branchId, "b2");
  assert.equal(ranked[0].revenue, 450_000);
  assert.equal(ranked[0].orders, 5);
  assert.equal(ranked[0].sharePercent, 75);
  assert.equal(ranked[1].branchId, "b1");
  assert.equal(ranked[1].sharePercent, 25);
  assert.equal(ranked[2].branchId, "b3");
  assert.equal(ranked[2].revenue, 0);
});
