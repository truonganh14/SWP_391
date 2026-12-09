package com.dineaura.table;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

@Repository("tableRoomRepository")
public interface RoomRepository extends MongoRepository<Room, String> {
}
