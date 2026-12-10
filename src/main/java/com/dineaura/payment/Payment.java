package com.dineaura.payment;

import com.dineaura.common.BaseDocument;
import com.dineaura.restaurant.BankAccount;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.index.Indexed;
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

    private String onlineBankingDescription;
    private Invoice invoice;
    private Long cashReceived;
    private Long change;
    private String confirmation;
    private String lastFailure;

    @JsonIgnore
    private BankAccount receivingAccount;
    @JsonIgnore
    @Indexed(unique = true, sparse = true)
    private String settlementKey;
    @JsonIgnore
    @Indexed(unique = true, sparse = true)
    private String transactionKey;
    @JsonIgnore
    @Indexed(unique = true, sparse = true)
    private String gatewayKey;
    @JsonIgnore
    private Boolean handoffPending;
}
