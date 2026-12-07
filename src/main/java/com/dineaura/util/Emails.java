package com.dineaura.util;

import java.util.Locale;

public final class Emails {
    private Emails() {
    }

    /** Email luon luu va tra cuu dang chu thuong, bo khoang trang dau/cuoi. */
    public static String normalize(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
