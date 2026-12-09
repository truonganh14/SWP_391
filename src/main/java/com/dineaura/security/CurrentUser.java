package com.dineaura.security;

import com.dineaura.common.ApiException;
import com.dineaura.user.Role;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

public final class CurrentUser {
    private CurrentUser() {
    }

    public static Optional<AuthUser> find() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof AuthUser user) {
            return Optional.of(user);
        }
        return Optional.empty();
    }

    public static AuthUser require() {
        return find().orElseThrow(() ->
                ApiException.unauthorized("NOT_LOGGED_IN", "Ban chua dang nhap."));
    }

    public static boolean hasRole(Role... roles) {
        return find().filter(user -> user.is(roles)).isPresent();
    }
}
