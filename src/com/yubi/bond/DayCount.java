package com.yubi.bond;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/** Day-count conventions. All arithmetic is pure integer-day counting followed by one division. */
public enum DayCount {
    ACT_360("ACT/360"),
    ACT_365F("ACT/365F"),
    /** ISDA 30/360 "Bond Basis" (a.k.a. 30/360 US for bonds). */
    THIRTY_360_BOND("30/360"),
    THIRTY_E_360("30E/360"),
    ACT_ACT_ISDA("ACT/ACT ISDA"),
    /** Needs a reference (coupon) period; fraction of the period is actual/actual-in-period / frequency. */
    ACT_ACT_ICMA("ACT/ACT ICMA");

    private final String label;

    DayCount(String label) { this.label = label; }

    public String label() { return label; }

    public static DayCount parse(String s) {
        String t = s.trim();
        for (DayCount d : values()) {
            if (d.label.equalsIgnoreCase(t) || d.name().equalsIgnoreCase(t)) return d;
        }
        throw new IllegalArgumentException("Unknown day count: " + s);
    }

    /**
     * Year fraction from s to e. refStart/refEnd/freq are only used by ACT/ACT ICMA
     * (s and e must lie inside the reference period).
     */
    public double yearFraction(LocalDate s, LocalDate e, LocalDate refStart, LocalDate refEnd, int freq) {
        if (e.isBefore(s)) throw new IllegalArgumentException("end before start: " + s + " > " + e);
        switch (this) {
            case ACT_360:  return act(s, e) / 360.0;
            case ACT_365F: return act(s, e) / 365.0;
            case THIRTY_360_BOND: return days360(s, e, true) / 360.0;
            case THIRTY_E_360:    return days360(s, e, false) / 360.0;
            case ACT_ACT_ISDA: return isda(s, e);
            case ACT_ACT_ICMA: {
                if (refStart == null || refEnd == null) throw new IllegalArgumentException("ICMA needs a reference period");
                return act(s, e) / (act(refStart, refEnd) * (double) freq);
            }
            default: throw new IllegalStateException();
        }
    }

    public double yearFraction(LocalDate s, LocalDate e) { return yearFraction(s, e, null, null, 0); }

    static long act(LocalDate s, LocalDate e) { return ChronoUnit.DAYS.between(s, e); }

    static int days360(LocalDate s, LocalDate e, boolean bondBasis) {
        int d1 = s.getDayOfMonth(), d2 = e.getDayOfMonth();
        if (bondBasis) {
            if (d1 == 31) d1 = 30;
            if (d2 == 31 && d1 == 30) d2 = 30;
        } else {
            d1 = Math.min(d1, 30);
            d2 = Math.min(d2, 30);
        }
        return 360 * (e.getYear() - s.getYear()) + 30 * (e.getMonthValue() - s.getMonthValue()) + (d2 - d1);
    }

    private static double isda(LocalDate s, LocalDate e) {
        int sy = s.getYear(), ey = e.getYear();
        if (sy == ey) return act(s, e) / (double) s.lengthOfYear();
        double first = act(s, LocalDate.of(sy + 1, 1, 1)) / (double) s.lengthOfYear();
        double last = act(LocalDate.of(ey, 1, 1), e) / (double) e.lengthOfYear();
        return first + (ey - sy - 1) + last;
    }
}
