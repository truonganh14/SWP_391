package com.dineaura.model;

import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.time.Instant;

/**
 * WF1 buoc 4: goi dang hoat dong cua nha hang ("Subscription information"), do he thong tao
 * khi Super Admin duyet yeu cau dang ky. Chi so huu ban chup goi nen khong doi khi Admin sua goi.
 */
@Getter
@Setter
@Document("subscriptions")
public class Subscription extends BaseDocument {
    public static final String STATUS_ACTIVE = "active";
    /** Het han (endDate da qua). */
    public static final String STATUS_EXPIRED = "expired";
    /** Bi thay bang subscription moi (nang cap / gia han). */
    public static final String STATUS_REPLACED = "replaced";

    @Indexed
    @Field(targetType = FieldType.OBJECT_ID)
    private String restaurantId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String ownerId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String registrationId;

    private PlanSnapshot plan;
    private Instant startDate;
    private Instant endDate;
    private String status = STATUS_ACTIVE;

    /** Dang co hieu luc: chua bi thay the va chua qua endDate. */
    public boolean currentlyActive(Instant now) {
        return STATUS_ACTIVE.equals(status) && endDate != null && endDate.isAfter(now);
    }

    /** Trang thai thuc te: ban ghi "active" nhung da qua han thi coi la "expired" (khong can job quet). */
    public String effectiveStatus(Instant now) {
        if (STATUS_ACTIVE.equals(status) && (endDate == null || !endDate.isAfter(now))) {
            return STATUS_EXPIRED;
        }
        return status;
    }
}
