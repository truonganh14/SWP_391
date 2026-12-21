package com.dineaura.customer;

import org.springframework.data.mongodb.repository.MongoRepository;

/** Doc / ghi collection `sessioncarts`: gio chung cua ban, id = id phien ban. */
public interface SessionCartRepository extends MongoRepository<SessionCart, String> {
}
