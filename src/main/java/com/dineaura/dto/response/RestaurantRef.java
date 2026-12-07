package com.dineaura.dto.response;

import com.dineaura.model.Restaurant;

/** Tham chieu gon toi nha hang, nhung vao view cua branch / yeu cau dang ky. */
public record RestaurantRef(String id, String name, String status) {
    public static RestaurantRef from(Restaurant r) {
        return r == null ? null : new RestaurantRef(r.getId(), r.getName(), r.getStatus());
    }
}
