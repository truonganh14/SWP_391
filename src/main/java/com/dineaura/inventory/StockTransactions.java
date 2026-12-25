package com.dineaura.inventory;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.MongoTransactionManager;

@Configuration
class StockTransactions {
    // Cấu hình transaction manager của MongoDB cho các thao tác ghi kho
    @Bean
    MongoTransactionManager stockTransactionManager(MongoDatabaseFactory factory) {
        return new MongoTransactionManager(factory);
    }
}
