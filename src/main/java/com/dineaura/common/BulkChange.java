package com.dineaura.common;

import com.mongodb.client.result.UpdateResult;
import io.swagger.v3.oas.annotations.media.Schema;

public record BulkChange(@Schema(example = "2") long matchedCount, @Schema(example = "2") long modifiedCount) {
    public static BulkChange from(UpdateResult result) {
        return new BulkChange(result.getMatchedCount(), result.getModifiedCount());
    }
}
