package com.yubi.bond;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Term sheet of a fixed-rate bullet bond. Prices are always quoted per 100 of nominal.
 * A zero-coupon bond is couponRate == 0 (frequency then only defines the compounding convention).
 */
public record Bond(String id, double couponRate, int frequency, LocalDate issue, LocalDate maturity,
                   DayCount dayCount, BusinessDayConvention bdc, HolidayCalendar calendar, double redemption) {

    public Bond {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(issue, "issue");
        Objects.requireNonNull(maturity, "maturity");
        Objects.requireNonNull(dayCount, "dayCount");
        Objects.requireNonNull(bdc, "bdc");
        Objects.requireNonNull(calendar, "calendar");
        if (!(couponRate >= 0.0 && couponRate <= 1.0)) throw new IllegalArgumentException("coupon must be in [0,1]: " + couponRate);
        if (frequency != 1 && frequency != 2 && frequency != 4 && frequency != 12)
            throw new IllegalArgumentException("frequency must be 1,2,4 or 12: " + frequency);
        if (!maturity.isAfter(issue)) throw new IllegalArgumentException("maturity must be after issue");
        if (!(redemption > 0.0 && Double.isFinite(redemption))) throw new IllegalArgumentException("redemption must be > 0");
    }

    public static Bond of(String id, double coupon, int freq, LocalDate issue, LocalDate maturity, DayCount dc) {
        return new Bond(id, coupon, freq, issue, maturity, dc,
                BusinessDayConvention.MODIFIED_FOLLOWING, HolidayCalendar.WEEKENDS, 100.0);
    }
}
