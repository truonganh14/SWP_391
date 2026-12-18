// Vi tri file nguon cho cac test nap module theo ten ngan (src/ chia theo features/).
const paths = {
  analytics: "features/analytics/analytics.ts",
  auth: "shared/auth.ts",
  branch: "features/branches/branch.ts",
  branchDetail: "features/branches/branchDetail.ts",
  branchForm: "features/branches/branchForm.ts",
  cloudinaryService: "features/menu/cloudinaryService.ts",
  menuService: "features/menu/menuService.ts",
  menuValidation: "features/menu/menuValidation.ts",
  restaurant: "features/restaurant/restaurant.ts",
  restaurantImport: "features/seed/restaurantImport.ts",
  roomExcelImport: "features/tables/roomExcelImport.ts",
  roomTable: "features/tables/roomTable.ts",
  tableQr: "features/tables/qr/tableQr.ts",
  tableStatus: "features/tables/tableStatus.ts",
  tableStatusRealtime: "features/tables/tableStatusRealtime.ts",
  xlsxParser: "features/seed/xlsxParser.ts",
};

export const srcUrl = (name) => new URL(`../src/${paths[name]}`, import.meta.url);

// Import trong src co the la "./branch", "../branches/branch" hoac "@/shared/auth": khop theo ten file.
export const byFileName = (modules) => (specifier) => modules.get(`./${specifier.split("/").pop()}`);
