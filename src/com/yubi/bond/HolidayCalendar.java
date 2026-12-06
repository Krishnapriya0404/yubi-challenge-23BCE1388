package com.yubi.bond;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;

/** Immutable business-day calendar: optional weekend skipping plus an explicit holiday set. */
public final class HolidayCalendar {
    public static final HolidayCalendar NONE = new HolidayCalendar(false, Set.of());
    public static final HolidayCalendar WEEKENDS = new HolidayCalendar(true, Set.of());

    private final boolean skipWeekends;
    private final Set<LocalDate> holidays;

    private HolidayCalendar(boolean skipWeekends, Set<LocalDate> holidays) {
        this.skipWeekends = skipWeekends;
        this.holidays = holidays;
    }

    public static HolidayCalendar withHolidays(Set<LocalDate> holidays) {
        return new HolidayCalendar(true, Set.copyOf(holidays));
    }

    public static HolidayCalendar byName(String name) {
        switch (name.trim().toUpperCase(Locale.ROOT)) {
            case "NONE": return NONE;
            case "WEEKENDS": return WEEKENDS;
            default: throw new IllegalArgumentException("Unknown calendar: " + name);
        }
    }

    public boolean isBusinessDay(LocalDate d) {
        if (skipWeekends) {
            DayOfWeek w = d.getDayOfWeek();
            if (w == DayOfWeek.SATURDAY || w == DayOfWeek.SUNDAY) return false;
        }
        return !holidays.contains(d);
    }

    public LocalDate following(LocalDate d) {
        while (!isBusinessDay(d)) d = d.plusDays(1);
        return d;
    }

    public LocalDate preceding(LocalDate d) {
        while (!isBusinessDay(d)) d = d.minusDays(1);
        return d;
    }

    /** Moves n business days (n may be negative). Used for T+n settlement. */
    public LocalDate addBusinessDays(LocalDate d, int n) {
        int step = n >= 0 ? 1 : -1;
        int left = Math.abs(n);
        while (left > 0) {
            d = d.plusDays(step);
            if (isBusinessDay(d)) left--;
        }
        return d;
    }
}
