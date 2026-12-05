package com.dineaura.room;

import com.dineaura.common.BaseDocument;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

@Getter
@Setter
@Document(collection = "rooms")
public class Room extends BaseDocument {
    @Field(targetType = FieldType.OBJECT_ID)
    private String restaurantId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String branchId;

    @NotEmpty
    private String name;

    private Number numberOfTable = 0;
    private Boolean isActive = true;
    private Boolean isSeed;

    @JsonIgnore
    @Field("__v")
    private Number mongooseVersion;
}
