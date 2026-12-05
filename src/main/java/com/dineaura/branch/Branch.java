package com.dineaura.branch;

import com.dineaura.common.BaseDocument;
import com.dineaura.restaurant.BankAccount;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Document("branches")
public class Branch extends BaseDocument {
    @Field(targetType = FieldType.OBJECT_ID)
    private String restaurantId;

    @Field(targetType = FieldType.OBJECT_ID)
    private List<String> managerIds = new ArrayList<>();

    private String name;
    private String address;
    private String phone;
    private BankAccount customBankAccount;

    /** DB cu luu sai chinh ta "openningHours"; JSON tra ra "openingHours". */
    @Field("openningHours")
    @JsonProperty("openingHours")
    private List<OpeningHour> openingHours = new ArrayList<>();

    private Boolean isActive = true;
    private Boolean isDeleted = false;
    private Boolean isSeed;

    public boolean active() {
        return Boolean.TRUE.equals(isActive) && !Boolean.TRUE.equals(isDeleted);
    }

    @Getter
    @Setter
    public static class OpeningHour {
        private String dayOfWeek;
        private String openTime;
        private String closeTime;
    }
}
