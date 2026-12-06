package com.yubi.bond;

import java.time.LocalDate;

public enum BusinessDayConvention {
    UNADJUSTED, FOLLOWING, MODIFIED_FOLLOWING, PRECEDING;

    public LocalDate adjust(LocalDate d, HolidayCalendar cal) {
        switch (this) {
            case UNADJUSTED: return d;
            case FOLLOWING: return cal.following(d);
            case PRECEDING: return cal.preceding(d);
            case MODIFIED_FOLLOWING: {
                LocalDate f = cal.following(d);
                return f.getMonth() != d.getMonth() ? cal.preceding(d) : f;
            }
            default: throw new IllegalStateException();
        }
    }
}
