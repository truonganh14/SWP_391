package com.dineaura.plan;

import com.dineaura.common.BaseDocument;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/** WF1 - Lich su kich hoat goi (chi them, khong sua, khong xoa). Collection "plan_activations". */
@Getter
@Setter
@Document("plan_activations")
public class PlanActivation extends BaseDocument {
    public static final String MANUAL = "MANUAL";
    public static final String REQUEST = "REQUEST";

    private String restaurantId;
    private String restaurantName;
    private PlanSnapshot plan;
    private String activatedBy;
    /** MANUAL: ADMIN kich hoat truc tiep. REQUEST: ADMIN duyet yeu cau cua OWNER. */
    private String source;
    private String requestId;
    private Instant previousExpireTime;
    private Instant newExpireTime;
}
