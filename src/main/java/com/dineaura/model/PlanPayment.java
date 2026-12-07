package com.dineaura.model;

import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.time.Instant;
import java.util.Set;

/**
 * Lich su thanh toan goi dich vu: mot ban ghi cho moi lan Super Admin duyet yeu cau dang ky (da nhan tien).
 * Giu ban chup gia / ten goi luc thanh toan nen khong doi khi goi bi sua sau do.
 * Khong lien quan toi Payment cua don hang khach (wf4).
 */
@Getter
@Setter
@Document("plan_payments")
public class PlanPayment extends BaseDocument {
    public static final String STATUS_PAID = "paid";

    public static final String METHOD_BANK_TRANSFER = "bank_transfer";
    public static final String METHOD_CASH = "cash";
    public static final String METHOD_MOMO = "momo";
    public static final String METHOD_VNPAY = "vnpay";
    public static final String METHOD_OTHER = "other";
    /** Goi gia 0 dong: khong co giao dich thuc. */
    public static final String METHOD_FREE = "free";
    public static final Set<String> METHODS = Set.of(METHOD_BANK_TRANSFER, METHOD_CASH, METHOD_MOMO, METHOD_VNPAY,
            METHOD_OTHER, METHOD_FREE);

    @Indexed
    @Field(targetType = FieldType.OBJECT_ID)
    private String restaurantId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String ownerId;

    @Indexed(unique = true)
    @Field(targetType = FieldType.OBJECT_ID)
    private String registrationId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String subscriptionId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String planId;
    private String planName;
    private int durationDays;

    private long amount;
    private String currency;
    private String method;

    /** Ma giao dich / noi dung chuyen khoan do Admin nhap de doi soat. */
    private String reference;
    private String status = STATUS_PAID;
    private Instant paidAt;

    /** Ky su dung goi tuong ung voi lan thanh toan nay. */
    private Instant periodStart;
    private Instant periodEnd;

    /** Super Admin da xac nhan thanh toan. */
    @Field(targetType = FieldType.OBJECT_ID)
    private String recordedBy;
}
