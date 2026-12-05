package com.dineaura.table;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface TableRepository extends MongoRepository<Table, String> {
    List<Table> findByBranchIdAndIsActiveTrue(String branchId);
}
