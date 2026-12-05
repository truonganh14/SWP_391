package com.dineaura.order;

import com.dineaura.common.BaseDocument;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

/** Mon trong don; ten/gia/thue duoc chup lai (snapshot) tai thoi diem dat. */
@Getter
@Setter
@Document("orderitems")
public class OrderItem extends BaseDocument {
    @Field(targetType = FieldType.OBJECT_ID)
    private String orderId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String menuItemId;

    private String nameSnapshot;
    private Double priceSnapshot;
    private Double taxRateSnapshot;
    private Integer quantity;
    private String note;
    private String status = OrderItemStatus.PENDING;
    private String createdBy;
    private String updatedBy;
    private Boolean isSeed;

    public double lineSubtotal() {
        return (priceSnapshot == null ? 0 : priceSnapshot) * (quantity == null ? 0 : quantity);
    }

    public double lineTax() {
        return lineSubtotal() * ((taxRateSnapshot == null ? 0 : taxRateSnapshot) / 100);
    }
}
