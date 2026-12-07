package com.dineaura.repository;

import com.dineaura.model.BranchMenuItemSoldOut;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.time.Instant;
import java.util.List;

public interface BranchMenuItemSoldOutRepository extends MongoRepository<BranchMenuItemSoldOut, String> {
    /** Mon het hang trong khoang [from, to) - dung cho "hom nay". */
    @Query("{ 'branchId': ?0, 'isSoldOut': true, 'businessDay': { $gte: ?1, $lt: ?2 } }")
    List<BranchMenuItemSoldOut> findSoldOutBetween(ObjectId branchId, Instant from, Instant to);
}
