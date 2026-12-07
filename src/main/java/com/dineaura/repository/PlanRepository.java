package com.dineaura.repository;

import com.dineaura.model.Plan;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface PlanRepository extends MongoRepository<Plan, String> {
    Optional<Plan> findByIdAndIsDeletedFalse(String id);

    List<Plan> findByIsDeletedFalse(Sort sort);

    List<Plan> findByIsDeletedFalseAndIsActiveTrue(Sort sort);

    boolean existsByNameIgnoreCaseAndIsDeletedFalse(String name);

    boolean existsByNameIgnoreCaseAndIsDeletedFalseAndIdNot(String name, String id);
}
