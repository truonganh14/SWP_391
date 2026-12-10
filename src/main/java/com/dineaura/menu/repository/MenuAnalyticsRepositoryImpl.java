package com.dineaura.menu.repository;

import com.dineaura.order.Order;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class MenuAnalyticsRepositoryImpl implements MenuAnalyticsRepository {
    private final MongoTemplate mongoTemplate;

    @Override
    public List<String> findPaidOrderIdsInRange(String restaurantId, String branchId, Instant start, Instant end) {
        List<Criteria> filters = new ArrayList<>();
        filters.add(Criteria.where("restaurantId").is(new ObjectId(restaurantId)));
        filters.add(Criteria.where("isPaid").is(true));
        if (branchId != null) {
            filters.add(Criteria.where("branchId").is(new ObjectId(branchId)));
        }
        filters.add(Criteria.where("createdAt").gte(start).lt(end));

        Query query = Query.query(new Criteria().andOperator(filters));
        return mongoTemplate.find(query, Order.class).stream()
                .map(Order::getId)
                .toList();
    }
}
