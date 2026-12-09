package com.dineaura.payment;

import com.dineaura.common.BaseDocument;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.time.Instant;

@Getter
@Setter
@Document("payments")
public class Payment extends BaseDocument {
    public static final String TYPE_ORDER = "order";
    public static final String TYPE_SUBSCRIPTION = "subscription";
    public static final String METHOD_CASH = "cash";
    public static final String METHOD_ONLINE = "online";

    private String paymentType = TYPE_ORDER;

    @Field(targetType = FieldType.OBJECT_ID)
    private String restaurantId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String branchId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String sessionId;

    private String method;
    private Boolean paymentSuccess = false;
    private Double amount;
    private Instant paidAt;

    @Field(targetType = FieldType.OBJECT_ID)
    private String staffId;

    /** Noi dung chuyen khoan (vd DA1A2B3C4D5E) de doi soat qua Casso. */
    private String onlineBankingDescription;
}
