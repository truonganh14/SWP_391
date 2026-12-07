package com.dineaura.security;

/** Khach dang dung token guest (gan vao request boi GuestAuthInterceptor). */
public record GuestPrincipal(String guestId, String guestName, String sessionId, boolean seeding) {
    public static final String REQUEST_ATTR = "guestPrincipal";
}
