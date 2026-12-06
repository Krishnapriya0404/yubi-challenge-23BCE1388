package com.yubi.bond;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Cash-flow schedule generation. Dates are generated BACKWARD from maturity (market standard),
 * with an end-of-month rule when maturity is a month-end. A short first stub arises naturally
 * when the issue date is not on the regular grid.
 */
public final class Schedule {
    private Schedule() {}

    /** Accrual period on unadjusted dates; payDate is the business-day-adjusted end. */
    public record Period(LocalDate start, LocalDate end, LocalDate refStart, LocalDate refEnd, LocalDate payDate) {}

    public static List<Period> generate(Bond b) {
        int step = 12 / b.frequency();
        LocalDate mat = b.maturity();
        boolean eom = mat.getDayOfMonth() == mat.lengthOfMonth();
        ArrayList<LocalDate> dates = new ArrayList<>();
        dates.add(mat);
        for (int k = 1; ; k++) {
            LocalDate c = mat.minusMonths((long) k * step);
            if (eom) c = c.withDayOfMonth(c.lengthOfMonth());
            dates.add(c);
            if (!c.isAfter(b.issue())) break;
        }
        Collections.reverse(dates);
        List<Period> out = new ArrayList<>(dates.size() - 1);
        for (int i = 0; i < dates.size() - 1; i++) {
            LocalDate rs = dates.get(i), re = dates.get(i + 1);
            LocalDate start = (i == 0) ? b.issue() : rs;
            out.add(new Period(start, re, rs, re, b.bdc().adjust(re, b.calendar())));
        }
        return out;
    }
}
