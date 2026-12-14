package com.dineaura.menu.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Shared business-day clock helper for WF3 menu availability and daily sold-out resets.
 */
public final class MenuBusinessDay {
    public static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private MenuBusinessDay() {
    }

    public record Window(Instant start, Instant end) {
    }

    public static Window today() {
        return forDate(LocalDate.now(DEFAULT_ZONE), DEFAULT_ZONE);
    }

    public static Window forDate(LocalDate date, ZoneId zone) {
        Instant start = date.atStartOfDay(zone).toInstant();
        Instant end = date.plusDays(1).atStartOfDay(zone).toInstant();
        return new Window(start, end);
    }
}
