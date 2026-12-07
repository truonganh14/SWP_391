package com.dineaura.repository;

import com.dineaura.model.Table;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface TableRepository extends MongoRepository<Table, String> {
    List<Table> findByBranchIdAndIsActiveTrue(String branchId);
}
