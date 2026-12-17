package com.dineaura.branch;

import com.dineaura.common.BankAccount;
import com.dineaura.common.BaseDocument;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Document(collection = "branches")
public class Branch extends BaseDocument {
    @Field(targetType = FieldType.OBJECT_ID)
    private String restaurantId;

    @Field(targetType = FieldType.OBJECT_ID)
    private List<String> managerIds = new ArrayList<>();

    private String name;
    private String address;
    private String phone;
    private BankAccount customBankAccount;
    private List<OpeningHour> openningHours = new ArrayList<>();
    private Boolean isActive = true;
    private Boolean isDeleted = false;
    private Boolean isSeed;
    private Boolean autoAssignNewMenuItems = false;

    @JsonIgnore
    public List<OpeningHour> getOpeningHours() {
        return openningHours;
    }

    public boolean active() {
        return Boolean.TRUE.equals(isActive) && !Boolean.TRUE.equals(isDeleted);
    }
}
