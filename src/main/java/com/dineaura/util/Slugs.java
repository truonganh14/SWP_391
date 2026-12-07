package com.dineaura.util;

import java.text.Normalizer;
import java.util.Locale;

public final class Slugs {
    private Slugs() {
    }

    /** "Quan Pho Ha Noi" (co dau tieng Viet) -> "quan-pho-ha-noi". Chi giu a-z, 0-9 va dau gach ngang. */
    public static String of(String text) {
        String s = Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replace('đ', 'd').replace('Đ', 'D')
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        return s.isEmpty() ? "restaurant" : s;
    }
}
