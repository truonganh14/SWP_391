package com.dineaura.activity;

import com.dineaura.common.BaseDocument;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.util.List;
import java.util.Map;

@Getter
@Setter
@Document(collection = "audit_logs")
public class AuditLog extends BaseDocument {
    @Field(targetType = FieldType.OBJECT_ID)
    private String restaurantId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String branchId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String actorId;

    private String actorName;
    private String actorEmail;
    private String actorRole;
    private String category;
    private String action;
    private String description;
    private String ipAddress;
    private String targetType;
    private String targetId;
    private String targetLabel;
    private List<Map<String, Object>> changes;
    private Map<String, Object> before;
    private Map<String, Object> after;
    @Field("isDemo")
    private Boolean demo;

    @JsonProperty("isDemo")
    public Boolean getDemo() {
        return demo;
    }
}
