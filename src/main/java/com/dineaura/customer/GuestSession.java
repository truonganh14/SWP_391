package com.dineaura.customer;

import com.dineaura.common.BaseDocument;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.time.Instant;

/** Phien ngoi ban: mo khi khach dau tien quet QR, dong (endedAt) khi thanh toan xong. */
@Getter
@Setter
@Document("guestsessions")
public class GuestSession extends BaseDocument {
    @Field(targetType = FieldType.OBJECT_ID)
    private String restaurantId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String branchId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String tableId;

    private Integer priority;
    private Boolean hasOrder = false;
    private Instant endedAt;

    // Phien ban con mo (chua thanh toan xong)
    public boolean open() {
        return endedAt == null;
    }
}
