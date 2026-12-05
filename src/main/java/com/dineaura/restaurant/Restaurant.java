package com.dineaura.restaurant;

import com.dineaura.common.BaseDocument;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

@Getter
@Setter
@Document("restaurants")
public class Restaurant extends BaseDocument {
    public static final String STATUS_ACTIVE = "active";
    public static final String STATUS_INACTIVE = "inactive";

    private String name;
    private String slug;
    private String logoLink;

    @Field(targetType = FieldType.OBJECT_ID)
    private String ownerId;

    private BankAccount defaultBankAccount;
    private String status = STATUS_ACTIVE;
    private Settings settings;

    public boolean active() {
        return STATUS_ACTIVE.equals(status);
    }

    /** Thue mac dinh cua nha hang (%), mac dinh 10 nhu backend cu. */
    public double defaultTaxRate() {
        return settings != null && settings.getTaxRate() != null ? settings.getTaxRate() : 10;
    }

    @Getter
    @Setter
    public static class Settings {
        private String currency;
        private String timezone;
        private Double taxRate;
    }
}
