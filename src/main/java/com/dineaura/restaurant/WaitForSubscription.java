package com.dineaura.restaurant;

import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

@Getter
@Setter
public class WaitForSubscription {
    @Field(name = "id", targetType = FieldType.OBJECT_ID)
    private String id;

    private Integer numberOfMonths;
}
