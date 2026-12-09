package com.dineaura.common;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;

import java.time.Instant;

/**
 * Lop cha cho moi document. Id duoc tra ve ca "_id" (giong Mongoose) lan "id"
 * de frontend hien tai doc duoc ma khong can sua.
 */
@Getter
@Setter
public abstract class BaseDocument {
    @Id
    @JsonProperty("_id")
    private String id;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    @JsonProperty(value = "id", access = JsonProperty.Access.READ_ONLY)
    public String getIdAlias() {
        return id;
    }
}
