package com.dineaura.security;

import com.dineaura.user.Role;
import com.dineaura.user.User;

/** Nguoi dung dang dang nhap (gan vao SecurityContext moi request). */
public record AuthUser(String id, String email, String name, Role role, String restaurantId, String branchId) {

    public static AuthUser of(User u) {
        return new AuthUser(u.getId(), u.getEmail(), u.getName(), u.getRole(), u.getRestaurantId(), u.getBranchId());
    }

    public boolean is(Role... roles) {
        for (Role r : roles) {
            if (r == role) return true;
        }
        return false;
    }
}
