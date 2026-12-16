package com.dineaura.menu;

import com.dineaura.common.BaseDocument;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

@Getter
@Setter
@Document("branchmenuitems")
public class BranchMenuItem extends BaseDocument {
    @Field(targetType = FieldType.OBJECT_ID)
    private String restaurantId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String branchId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String defaultMenuItemId;

    private Double customPrice;
    private Boolean hidden = false;
    private Integer dailyQuota;
    private Integer weeklyQuota;
    private Integer monthlyQuota;
    private Boolean isSeed;
}
