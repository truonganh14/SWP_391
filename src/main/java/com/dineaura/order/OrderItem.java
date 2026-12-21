package com.dineaura.order;

import com.dineaura.common.BaseDocument;
import com.dineaura.common.ApiException;
import lombok.Getter;
import java.time.Instant;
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
    /** Luc khach bam "Da nhan" mon da mang ra (BR4-21); null = chua xac nhan. */
    private Instant receivedAt;
    private Boolean isSeed;

    @com.fasterxml.jackson.annotation.JsonIgnore
    private String stockPendingBranch;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private String stockPendingBy;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private java.util.Map<String, java.math.BigDecimal> stockPlan;

    /** Chan sua/huy/xoa mon da vao bep (dung chung cho khach va nhan vien). */
    public void requireEditable() {
        if (!OrderItemStatus.editable(status)) {
            throw ApiException.badRequest("NOT_ALLOW_UPDATE",
                    "Mon '" + nameSnapshot + "' dang o trang thai " + status + ", khong the sua hoac huy.");
        }
    }

    // Thanh tien 1 mon (gia x so luong)
    public double lineSubtotal() {
        return (priceSnapshot == null ? 0 : priceSnapshot) * (quantity == null ? 0 : quantity);
    }

    // Tien thue 1 mon
    public double lineTax() {
        return lineSubtotal() * ((taxRateSnapshot == null ? 0 : taxRateSnapshot) / 100);
    }
}
