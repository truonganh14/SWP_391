package com.dineaura.menu.repository;

import com.dineaura.menu.DefaultMenuItem;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class DefaultMenuItemRepositoryCustomImpl implements DefaultMenuItemRepositoryCustom {
    private final MongoTemplate mongoTemplate;

    @Override
    public List<DefaultMenuItem> findNotDeletedByRestaurant(String restaurantId) {
        Query query = Query.query(new Criteria().andOperator(
                Criteria.where("restaurantId").is(new ObjectId(restaurantId)),
                Criteria.where("isDeleted").ne(true)
        ));
        return mongoTemplate.find(query, DefaultMenuItem.class);
    }
}
