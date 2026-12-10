package com.dineaura.payment;

import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.MongoPersistentEntityIndexResolver;

@RequiredArgsConstructor
class PaymentIndexesImpl implements PaymentIndexes {
    private final MongoTemplate mongo;

    @Override
    public void ensureIndexes() {
        // Main không tự tạo index khi khởi động. Tạo trước khi ghi giao dịch thành công.
        var resolver = new MongoPersistentEntityIndexResolver(mongo.getConverter().getMappingContext());
        var indexes = mongo.indexOps(Payment.class);
        resolver.resolveIndexFor(Payment.class).forEach(indexes::ensureIndex);
    }
}
