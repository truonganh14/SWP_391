package com.dineaura.inventory;

import org.springframework.data.mongodb.core.mapping.MongoId;
import org.springframework.data.mongodb.core.mapping.Document;
import java.math.BigDecimal;
import java.time.*;

class Entry {
    @MongoId public String id;
    public String restaurantId;
}

@Document("ingredients")
class Ingredient extends Entry {
    public String originalUnit;
    public String name, baseUnit, purchaseUnit, key;
    public BigDecimal purchaseFactor, minStock;
    public boolean isDeleted;
    public boolean isActive = true;
}

@Document("suppliers")
class Supplier extends Entry {
    public String supplierKey;
    public String name, phone, address;
    public boolean isDeleted;
}

class Line {
    public String ingredientId;
    public BigDecimal quantity, bookQty, receivedQty;
    public Long unitPrice;
    public LocalDate expiryDate;
    public BigDecimal purchaseFactor;
    public String unit;
}

@Document("recipes")
class Recipe extends Entry {
    public String menuItemId;
    public java.util.List<Line> lines;
}

@Document("branch_stocks")
class Balance extends Entry {
    public String branchId, ingredientId;
    public BigDecimal quantity = BigDecimal.ZERO;
    public long avgCost;
    public boolean lowStockNotified;
}

@Document("stock_movements")
class Movement extends Entry {
    public String branchId, ingredientId, type, refType, refId, reason, createdBy;
    public Instant createdAt;
    public BigDecimal quantity;
    public long unitCost;
    public String unit;
}

class Ticket extends Entry {
    public String branchId, toBranchId, supplierId, reason, approvedBy, status;
    public Instant startedAt, confirmedAt;
    public java.util.List<Line> lines;
}
