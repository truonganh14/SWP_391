package com.dineaura.menu;

import com.dineaura.common.BaseDocument;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.time.Instant;

/** Danh dau mon het hang trong mot ngay kinh doanh (businessDay = 00:00 cua ngay). */
@Getter
@Setter
@Document("branchmenuitemsoldouts")
public class BranchMenuItemSoldOut extends BaseDocument {
    @Field(targetType = FieldType.OBJECT_ID)
    private String defaultMenuItemId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String branchId;

    private Boolean isSoldOut = true;
    private String source;
    private Instant businessDay;
    private Boolean isSeed;
}
