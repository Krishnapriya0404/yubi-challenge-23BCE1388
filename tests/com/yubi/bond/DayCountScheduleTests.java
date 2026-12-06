package com.yubi.bond;

import static com.yubi.bond.TestRunner.*;
import java.time.LocalDate;
import java.util.List;

final class DayCountScheduleTests {
    private DayCountScheduleTests() {}
    static LocalDate d(String s) { return LocalDate.parse(s); }

    static void run() {
        suite("Day counts & schedules");

        test("30/360 bond basis: Jan-31 -> Feb-28 is 28 days", () ->
                near(28 / 360.0, DayCount.THIRTY_360_BOND.yearFraction(d("2007-01-31"), d("2007-02-28")), 1e-15, "30/360"));
        test("30/360 bond basis: Jan-30 -> Mar-31 rolls D2 to 30", () ->
                near(60 / 360.0, DayCount.THIRTY_360_BOND.yearFraction(d("2007-01-30"), d("2007-03-31")), 1e-15, "30/360 d2"));
        test("30E/360 caps both days at 30", () ->
                near(60 / 360.0, DayCount.THIRTY_E_360.yearFraction(d("2007-01-31"), d("2007-03-31")), 1e-15, "30E"));
        test("ACT/ACT ISDA across leap boundary = 0.497724 (ISDA reference)", () ->
                near(0.497724, DayCount.ACT_ACT_ISDA.yearFraction(d("2003-11-01"), d("2004-05-01")), 1e-6, "ISDA"));
        test("ACT/ACT ICMA full period is exactly 1/f", () ->
                near(0.25, DayCount.ACT_ACT_ICMA.yearFraction(d("2024-01-31"), d("2024-04-30"), d("2024-01-31"), d("2024-04-30"), 4), 1e-15, "ICMA"));
        test("ACT/360 and ACT/365F simple ratios", () -> {
            near(181 / 360.0, DayCount.ACT_360.yearFraction(d("2024-01-01"), d("2024-06-30")), 1e-15, "360");
            near(181 / 365.0, DayCount.ACT_365F.yearFraction(d("2024-01-01"), d("2024-06-30")), 1e-15, "365F");
        });
        test("reversed dates are rejected", () ->
                rejects(() -> DayCount.ACT_360.yearFraction(d("2024-02-01"), d("2024-01-01")), "reverse"));

        test("schedule: backward generation, 10y semi gives 20 periods ending at maturity", () -> {
            Bond b = Bond.of("T", 0.05, 2, d("2024-06-15"), d("2034-06-15"), DayCount.THIRTY_360_BOND);
            List<Schedule.Period> p = Schedule.generate(b);
            check(p.size() == 20, "period count " + p.size());
            check(p.get(19).end().equals(d("2034-06-15")), "last end");
            check(p.get(0).start().equals(d("2024-06-15")), "first start");
            for (int i = 1; i < p.size(); i++) check(p.get(i).start().equals(p.get(i - 1).end()), "contiguity at " + i);
        });
        test("schedule: short first stub when issue is off-grid", () -> {
            Bond b = Bond.of("S", 0.05, 2, d("2026-10-15"), d("2031-06-29"), DayCount.ACT_ACT_ICMA);
            Schedule.Period first = Schedule.generate(b).get(0);
            check(first.start().equals(d("2026-10-15")) && first.end().equals(d("2026-12-29")), "stub " + first);
            check(first.refStart().equals(d("2026-06-29")), "stub ref start " + first.refStart());
        });
        test("schedule: month-end maturity (Jun-30) puts the stub coupon on Dec-31, not Dec-30", () -> {
            Bond b = Bond.of("S", 0.05, 2, d("2026-10-15"), d("2031-06-30"), DayCount.ACT_ACT_ICMA);
            check(Schedule.generate(b).get(0).end().equals(d("2026-12-31")), "EOM stub");
        });
        test("schedule: end-of-month maturity sticks to month-ends", () -> {
            Bond b = Bond.of("E", 0.05, 2, d("2024-02-29"), d("2026-02-28"), DayCount.THIRTY_360_BOND);
            List<Schedule.Period> p = Schedule.generate(b);
            check(p.get(0).end().equals(d("2024-08-31")), "EOM roll " + p.get(0).end());
        });
        test("payment dates never fall on a weekend (modified following)", () -> {
            Bond b = Bond.of("W", 0.05, 4, d("2020-01-01"), d("2040-01-01"), DayCount.ACT_360);
            for (Schedule.Period p : Schedule.generate(b))
                check(HolidayCalendar.WEEKENDS.isBusinessDay(p.payDate()), "weekend pay date " + p.payDate());
        });
        test("modified following never crosses a month boundary", () -> {
            LocalDate sat = d("2026-10-31"); // Saturday
            check(BusinessDayConvention.MODIFIED_FOLLOWING.adjust(sat, HolidayCalendar.WEEKENDS).equals(d("2026-10-30")), "MF");
            check(BusinessDayConvention.FOLLOWING.adjust(sat, HolidayCalendar.WEEKENDS).equals(d("2026-11-02")), "F");
        });
        test("T+2 settlement skips weekends and holidays", () -> {
            HolidayCalendar cal = HolidayCalendar.withHolidays(java.util.Set.of(d("2026-12-08")));
            check(cal.addBusinessDays(d("2026-12-04"), 2).equals(d("2026-12-09")), "T+2 over holiday/weekend");
        });
    }
}
