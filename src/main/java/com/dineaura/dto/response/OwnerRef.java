package com.dineaura.dto.response;

import com.dineaura.model.User;

public record OwnerRef(String id, String name, String email, String phone) {
    public static OwnerRef from(User u) {
        return u == null ? null : new OwnerRef(u.getId(), u.getName(), u.getEmail(), u.getPhone());
    }
}
