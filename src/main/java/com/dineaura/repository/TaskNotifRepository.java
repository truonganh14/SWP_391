package com.dineaura.repository;

import com.dineaura.model.TaskNotif;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface TaskNotifRepository extends MongoRepository<TaskNotif, String> {
}
