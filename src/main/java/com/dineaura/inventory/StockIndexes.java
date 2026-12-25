package com.dineaura.inventory;

import com.mongodb.client.model.IndexOptions;
import org.bson.Document;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;
import java.util.List;

/** Explicit maintenance option only. Never change indexes during normal startup. */
@Component
@ConditionalOnProperty(name = "dineaura.inventory.create-indexes", havingValue = "true")
class StockIndexes implements ApplicationRunner {
    private final MongoTemplate db;

    StockIndexes(MongoTemplate db) {
        this.db = db;
    }

    // Tạo các chỉ mục duy nhất cho dữ liệu kho khi bật cờ tạo index
    public void run(ApplicationArguments args) {
        catalog("ingredients", "key");
        catalog("suppliers", "supplierKey");
        var open = new Document("status", new Document("$in", List.of("DRAFT", "PENDING_APPROVAL")));
        db.getCollection(TicketService.COUNTS).createIndex(new Document("restaurantId", 1).append("branchId", 1),
                new IndexOptions().name("one_open_stock_count").unique(true).partialFilterExpression(open));
    }

    // Tạo partial unique index theo nhà hàng cho bảng danh mục đang hoạt động
    private void catalog(String collection, String field) {
        var active = new Document("isDeleted", false).append(field, new Document("$type", "string"));
        db.getCollection(collection).createIndex(new Document("restaurantId", 1).append(field, 1),
                new IndexOptions().name("stock_unique_" + field).unique(true).partialFilterExpression(active));
    }
}
