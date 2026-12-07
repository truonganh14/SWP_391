package com.dineaura.repository;

import com.dineaura.model.SessionCart;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface SessionCartRepository extends MongoRepository<SessionCart, String> {
}
