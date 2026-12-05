package com.dineaura.tasknotif;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface TaskNotifRepository extends MongoRepository<TaskNotif, String> {
}
