package com.dineaura.menu;

import com.dineaura.common.BaseDocument;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

@Getter
@Setter
@Document("categories")
public class Category extends BaseDocument {
    @Field(targetType = FieldType.OBJECT_ID)
    private String restaurantId;

    private String name;
    private Boolean isActive = true;
    private Boolean isSeed;

    public boolean active() {
        return !Boolean.FALSE.equals(isActive);
    }
}
