package com.dineaura.customer;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface SessionCartRepository extends MongoRepository<SessionCart, String> {
}
