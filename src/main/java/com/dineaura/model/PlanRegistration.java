package com.dineaura.model;

import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.time.Instant;

/**
 * WF1 buoc 3: yeu cau dang ky goi cua Owner ("Plan register information").
 * pending -> approved / rejected (do Super Admin) hoac cancelled (Owner tu huy).
 */
@Getter
@Setter
@Document("plan_registrations")
public class PlanRegistration extends BaseDocument {
    public static final String STATUS_PENDING = "pending";
    public static final String STATUS_APPROVED = "approved";
    public static final String STATUS_REJECTED = "rejected";
    public static final String STATUS_CANCELLED = "cancelled";

    @Indexed
    @Field(targetType = FieldType.OBJECT_ID)
    private String restaurantId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String ownerId;

    private PlanSnapshot plan;
    private String status = STATUS_PENDING;

    /** Ghi chu cua Owner khi gui yeu cau. */
    private String note;

    /** Ghi chu / ly do tu choi cua Super Admin. */
    private String reviewNote;

    @Field(targetType = FieldType.OBJECT_ID)
    private String reviewedBy;
    private Instant reviewedAt;

    /** Subscription duoc tao khi yeu cau duoc duyet. */
    @Field(targetType = FieldType.OBJECT_ID)
    private String subscriptionId;

    public boolean pending() {
        return STATUS_PENDING.equals(status);
    }
}
