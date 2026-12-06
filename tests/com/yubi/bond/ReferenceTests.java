package com.yubi.bond;

import static com.yubi.bond.TestRunner.*;
import java.time.LocalDate;

/** Parity with externally published reference values + closed forms. */
final class ReferenceTests {
    private ReferenceTests() {}
    static LocalDate d(String s) { return LocalDate.parse(s); }

    static void run() {
        suite("Reference parity & closed forms");

        // Microsoft Excel documentation example for PRICE: settle 15-Feb-2008, maturity 15-Nov-2017,
        // rate 5.75%, yld 6.5%, redemption 100, freq 2, basis 0 (30/360)  =>  94.63436162
        test("Excel PRICE() doc example = 94.63436162", () -> {
            Bond b = Bond.of("X", 0.0575, 2, d("2007-11-15"), d("2017-11-15"), DayCount.THIRTY_360_BOND);
            PricingContext c = new PricingContext(b, d("2008-02-15"));
            near(94.63436162, c.cleanFromYield(0.065), 1e-7, "PRICE");
        });
        // Excel YIELD doc example: settle 15-Feb-2008, maturity 15-Nov-2016, 5.75%, price 95.04287 => 6.5%
        test("Excel YIELD() doc example = 6.5%", () -> {
            Bond b = Bond.of("X", 0.0575, 2, d("2006-11-15"), d("2016-11-15"), DayCount.THIRTY_360_BOND);
            PricingContext c = new PricingContext(b, d("2008-02-15"));
            near(0.065, c.yieldFromClean(95.04287), 1e-7, "YIELD");
        });
        test("zero-coupon closed form: 100 / (1+y/f)^(f*T)", () -> {
            Bond b = Bond.of("Z", 0.0, 2, d("2024-12-15"), d("2029-12-15"), DayCount.THIRTY_360_BOND);
            PricingContext c = new PricingContext(b, d("2024-12-15"));
            near(100.0 / Math.pow(1.0 + 0.04 / 2, 10), c.cleanFromYield(0.04), 1e-10, "zero");
        });
        test("par identity: yield == coupon on a coupon date => clean = 100 (all frequencies)", () -> {
            DayCount[] regular = {DayCount.THIRTY_360_BOND, DayCount.THIRTY_E_360, DayCount.ACT_ACT_ICMA};
            for (int f : new int[]{1, 2, 4, 12})
                for (DayCount dc : regular) {
                    Bond b = Bond.of("P", 0.07, f, d("2020-03-15"), d("2035-03-15"), dc);
                    PricingContext c = new PricingContext(b, d("2026-03-15"));
                    near(100.0, c.cleanFromYield(0.07), 1e-9, "par f=" + f + " " + dc);
                    near(0.0, c.accrued(), 1e-12, "AI on coupon date");
                }
        });
        test("accrued interest mid-period (30/360, 5% semi, 90 of 180 days) = 1.25", () -> {
            Bond b = Bond.of("A", 0.05, 2, d("2024-06-15"), d("2034-06-15"), DayCount.THIRTY_360_BOND);
            near(1.25, new PricingContext(b, d("2026-03-15")).accrued(), 1e-12, "AI");
        });
        test("last-day pricing: one day before maturity dirty ~ redemption + final coupon", () -> {
            Bond b = Bond.of("L", 0.08, 2, d("2022-01-15"), d("2027-01-15"), DayCount.THIRTY_360_BOND);
            PricingContext c = new PricingContext(b, d("2027-01-14"));
            near(104.0, c.dirtyFromYield(0.0), 1e-12, "dirty at 0% yield");
            near(104.0 / Math.pow(1.04, 1.0 / 180.0), c.dirtyFromYield(0.08), 1e-9, "dirty at 8%");
        });
    }
}
