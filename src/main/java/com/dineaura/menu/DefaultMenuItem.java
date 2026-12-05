package com.dineaura.menu;

import com.dineaura.common.BaseDocument;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.util.ArrayList;
import java.util.List;

/** Mon an goc cua nha hang; chi nhanh co the doi gia / an mon qua BranchMenuItem. */
@Getter
@Setter
@Document("defaultmenuitems")
public class DefaultMenuItem extends BaseDocument {
    @Field(targetType = FieldType.OBJECT_ID)
    private String restaurantId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String categoryId;

    private String name;
    private String description;
    private List<String> images = new ArrayList<>();
    private Double basePrice;
    private List<String> tags = new ArrayList<>();
    private List<String> ingredients = new ArrayList<>();
    private Boolean isActive = true;
    private Boolean isVegetarian = false;
    private Double customTaxRate;
    private Boolean isDeleted = false;
    private String searchableText;

    @JsonIgnore
    private List<Double> embedding;

    private Boolean isSeed;
}
