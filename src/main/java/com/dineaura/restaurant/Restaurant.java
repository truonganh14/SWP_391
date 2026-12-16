package com.dineaura.restaurant;

import com.dineaura.common.BaseDocument;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.time.Instant;
import java.util.List;

@Getter
@Setter
@Document(collection = "restaurants")
public class Restaurant extends BaseDocument {
    public static final String STATUS_ACTIVE = "active";
    public static final String STATUS_INACTIVE = "inactive";

    private String name;
    private String slug;
    private String logoLink = "https://static.vecteezy.com/system/resources/thumbnails/009/292/244/small/default-avatar-icon-of-social-media-user-vector.jpg";

    @Field(targetType = FieldType.OBJECT_ID)
    private String ownerId;

    private WaitForSubscription waitForSubscription;

    @Field(targetType = FieldType.OBJECT_ID)
    private String subscriptionId;

    private Instant subscriptionExpireTime;
    private Instant subscriptionPurchasedDate;
    @JsonIgnore
    private SubscriptionBilling.Pending subscriptionCheckout;
    @JsonIgnore
    private List<SubscriptionBilling.Paid> subscriptionPayments;
    private DefaultBankAccount defaultBankAccount;
    private RestaurantStatus status = RestaurantStatus.active;
    private RestaurantSettings settings = new RestaurantSettings();
    private Boolean usedTrial = false;
    private Integer numberOfBranches = 0;

    public boolean active() {
        return status == RestaurantStatus.active;
    }

    /** Thue mac dinh cua nha hang (%), mac dinh 10 nhu backend cu. */
    public double defaultTaxRate() {
        return settings != null && settings.getTaxRate() != null ? settings.getTaxRate().doubleValue() : 10;
    }
}
