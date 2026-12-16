// mongosh, on the intended DineAura database only. Run before enabling stock writes.
db.ingredients.createIndex({ restaurantId: 1, key: 1 }, {
  unique: true, partialFilterExpression: { isDeleted: false },
});
db.recipes.createIndex({ restaurantId: 1, menuItemId: 1 }, { unique: true });
db.recipes.createIndex({ restaurantId: 1, "lines.ingredientId": 1 });
db.branch_stocks.createIndex({ branchId: 1, ingredientId: 1 }, { unique: true });
db.stock_movements.createIndex({ refType: 1, refId: 1, type: 1, ingredientId: 1 }, { unique: true });
db.stock_movements.createIndex({ restaurantId: 1, branchId: 1, createdAt: 1 });
db.stock_movements.createIndex({ branchId: 1, ingredientId: 1, createdAt: 1 });
db.stock_counts.createIndex({ restaurantId: 1, branchId: 1 });
db.stock_receipts.createIndex({ restaurantId: 1, branchId: 1 });
db.stock_transfers.createIndex({ restaurantId: 1, branchId: 1 });
db.stock_transfers.createIndex({ restaurantId: 1, toBranchId: 1 });
db.orderitems.createIndex({ stockPendingBranch: 1 }, { sparse: true });
