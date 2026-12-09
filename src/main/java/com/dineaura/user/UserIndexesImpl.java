package com.dineaura.user;

import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.MongoPersistentEntityIndexResolver;

@RequiredArgsConstructor
class UserIndexesImpl implements UserIndexes {
    private final MongoTemplate mongoTemplate;

    @Override
    public void ensureIndexes() {
        // Provision before signup so an unavailable database cannot block application startup.
        var resolver = new MongoPersistentEntityIndexResolver(mongoTemplate.getConverter().getMappingContext());
        var indexes = mongoTemplate.indexOps(User.class);
        resolver.resolveIndexFor(User.class).forEach(indexes::ensureIndex);
    }
}
