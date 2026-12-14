package com.dineaura.plan;

import com.dineaura.common.BaseDocument;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/** WF1 - Yeu cau mua / gia han goi cua OWNER, cho ADMIN duyet. Collection "plan_requests". */
@Getter
@Setter
@Document("plan_requests")
@CompoundIndex(name = "uq_one_pending_per_restaurant", def = "{'restaurantId': 1}", unique = true,
        partialFilter = "{'status': 'PENDING'}")
public class PlanPurchaseRequest extends BaseDocument {
    public static final String PENDING = "PENDING";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";

    private String restaurantId;
    private String restaurantName;
    private PlanSnapshot plan;
    private String status = PENDING;
    private String requestedBy;
    private String note;
    private String decidedBy;
    private Instant decidedAt;
    private String rejectReason;
}
