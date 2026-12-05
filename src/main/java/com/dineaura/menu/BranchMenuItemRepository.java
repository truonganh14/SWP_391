package com.dineaura.menu;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface BranchMenuItemRepository extends MongoRepository<BranchMenuItem, String> {
    List<BranchMenuItem> findByBranchId(String branchId);
}
