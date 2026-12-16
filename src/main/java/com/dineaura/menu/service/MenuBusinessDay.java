package com.dineaura.menu.service;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;

/**
 * Shared business-day, week, and month clock helper for WF3 menu availability, daily sold-out resets, and serving quotas.
 */
public final class MenuBusinessDay {
    public static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private MenuBusinessDay() {
    }

    public record Window(Instant start, Instant end) {
    }

    public static Window today() {
        return today(DEFAULT_ZONE);
    }

    public static Window today(ZoneId zone) {
        ZoneId resolved = zone == null ? DEFAULT_ZONE : zone;
        return forDate(LocalDate.now(resolved), resolved);
    }

    public static Window currentWeek(ZoneId zone) {
        ZoneId resolved = zone == null ? DEFAULT_ZONE : zone;
        LocalDate monday = LocalDate.now(resolved).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return new Window(monday.atStartOfDay(resolved).toInstant(), monday.plusWeeks(1).atStartOfDay(resolved).toInstant());
    }

    public static Window currentMonth(ZoneId zone) {
        ZoneId resolved = zone == null ? DEFAULT_ZONE : zone;
        LocalDate first = LocalDate.now(resolved).withDayOfMonth(1);
        return new Window(first.atStartOfDay(resolved).toInstant(), first.plusMonths(1).atStartOfDay(resolved).toInstant());
    }

    public static Window forDate(LocalDate date, ZoneId zone) {
        Instant start = date.atStartOfDay(zone).toInstant();
        Instant end = date.plusDays(1).atStartOfDay(zone).toInstant();
        return new Window(start, end);
    }
}
