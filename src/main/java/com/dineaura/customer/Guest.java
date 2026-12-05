package com.dineaura.customer;

import com.dineaura.common.BaseDocument;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

/** Khach tai ban (khong co tai khoan), gan voi mot phien ngoi ban. */
@Getter
@Setter
@Document("guests")
public class Guest extends BaseDocument {
    @Field(targetType = FieldType.OBJECT_ID)
    private String sessionId;

    private String name;
}
