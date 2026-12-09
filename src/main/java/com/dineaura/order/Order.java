package com.dineaura.order;

import com.dineaura.common.BaseDocument;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.util.List;

@Getter
@Setter
@Document("orders")
public class Order extends BaseDocument {
    @Field(targetType = FieldType.OBJECT_ID)
    private String restaurantId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String branchId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String tableId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String guestSessionId;

    private Boolean isPaid = false;
    private Double total = 0d;
    private Double subtotal = 0d;
    private Double taxAmount = 0d;
    private String note;

    @Field(targetType = FieldType.OBJECT_ID)
    private String staffId;

    private Boolean isSeed;

    /** Tinh lai tien don tu cac mon (bo qua mon da huy). */
    public void recalculate(List<OrderItem> items) {
        double sub = 0;
        double tax = 0;
        for (OrderItem i : items) {
            if (OrderItemStatus.CANCELLED.equals(i.getStatus())) continue;
            sub += i.lineSubtotal();
            tax += i.lineTax();
        }
        this.subtotal = sub;
        this.taxAmount = tax;
        this.total = sub + tax;
    }
}
