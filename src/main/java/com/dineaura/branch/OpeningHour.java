package com.dineaura.branch;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.mapping.FieldType;
import org.springframework.data.mongodb.core.mapping.MongoId;

@Getter
@Setter
public class OpeningHour {
    @MongoId(FieldType.OBJECT_ID)
    @JsonProperty("_id")
    private String id = new ObjectId().toHexString();

    private DayOfWeek dayOfWeek;
    private String openTime;
    private String closeTime;
}
