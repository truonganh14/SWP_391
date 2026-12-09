package com.dineaura.tasknotif;

import com.dineaura.common.BaseDocument;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

/** Viec can nhan vien xu ly (khach goi, don moi can xac nhan...). */
@Getter
@Setter
@Document("tasknotifs")
public class TaskNotif extends BaseDocument {
    @Field(targetType = FieldType.OBJECT_ID)
    private String restaurantId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String branchId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String takenById;

    private String title;
    private String description;
    private Boolean isTaken = false;
    private String link;
    private Boolean isSeed;
}
