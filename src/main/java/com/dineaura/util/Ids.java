package com.dineaura.util;

import com.dineaura.exception.ApiException;
import org.bson.types.ObjectId;

public final class Ids {
    private Ids() {
    }

    public static boolean isValid(String id) {
        return id != null && ObjectId.isValid(id.trim());
    }

    /** Kiem tra id dang ObjectId, sai thi tra 400. */
    public static String require(String id, String field) {
        if (!isValid(id)) {
            throw ApiException.badRequest("INVALID_ID", field + " khong hop le.");
        }
        return id.trim();
    }

    public static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
