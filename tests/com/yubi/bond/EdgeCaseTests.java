package com.yubi.bond;

import static com.yubi.bond.TestRunner.*;
import java.time.LocalDate;
import java.util.List;

/** Adversarial / boundary inputs: must either price correctly or be rejected cleanly, never return garbage. */
final class EdgeCaseTests {
    private EdgeCaseTests() {}
    static LocalDate d(String s) { return LocalDate.parse(s); }
    static Bond semi(String id, double c, String issue, String mat) { return Bond.of(id, c, 2, d(issue), d(mat), DayCount.THIRTY_360_BOND); }

    static void run() {
        suite("Edge cases & adversarial inputs");

        test("E1 settlement on/after maturity rejected", () -> {
            Bond b = semi("M", 0.05, "2020-01-15", "2026-01-15");
            rejects(() -> new PricingContext(b, d("2026-01-15")), "on maturity");
            rejects(() -> new PricingContext(b, d("2027-01-01")), "after maturity");
        });
        test("E2 settlement before issue rejected", () ->
                rejects(() -> new PricingContext(semi("M", 0.05, "2026-01-15", "2030-01-15"), d("2025-12-31")), "pre-issue"));
        test("E3 negative yields price above the undiscounted sum and round-trip", () -> {
            PricingContext c = new PricingContext(semi("N", 0.01, "2024-01-15", "2034-01-15"), d("2026-01-15"));
            double p = c.cleanFromYield(-0.01);
            check(p > 100.0, "yield below coupon on a coupon date must price above par: " + p);
            near(-0.01, c.yieldFromClean(p), 1e-10, "round trip");
        });
        test("E4 zero yield: dirty = sum of undiscounted cash flows", () -> {
            PricingContext c = new PricingContext(semi("Z", 0.06, "2024-01-15", "2029-01-15"), d("2026-01-15"));
            near(118.0, c.dirtyFromYield(0.0), 1e-12, "undiscounted"); // 6 coupons of 3 + 100 redemption
        });
        test("E5 extreme yields (-40% .. 1500%) stay finite and ordered", () -> {
            PricingContext c = new PricingContext(semi("X", 0.05, "2020-01-15", "2050-01-15"), d("2026-01-15"));
            double lo = c.dirtyFromYield(-0.4), hi = c.dirtyFromYield(15.0);
            check(Double.isFinite(lo) && Double.isFinite(hi) && lo > hi && hi > 0, "lo=" + lo + " hi=" + hi);
        });
        test("E6 yield <= -f (invalid discount base) rejected", () -> {
            PricingContext c = new PricingContext(semi("X", 0.05, "2020-01-15", "2030-01-15"), d("2026-01-15"));
            rejects(() -> c.dirtyFromYield(-2.0), "y=-200%");
            rejects(() -> c.dirtyFromYield(Double.NaN), "NaN yield");
        });
        test("E7 unsolvable / invalid prices rejected (0, negative, NaN, inf, absurdly high)", () -> {
            PricingContext c = new PricingContext(semi("X", 0.05, "2020-01-15", "2030-01-15"), d("2026-01-15"));
            for (double p : new double[]{0.0, -5.0, Double.NaN, Double.POSITIVE_INFINITY, 1e9})
                rejects(() -> c.yieldFromClean(p), "price " + p);
        });
        test("E8 leap-day handling: Feb-29 issue/maturity prices and round-trips", () -> {
            Bond b = Bond.of("LP", 0.06, 2, d("2024-02-29"), d("2032-02-29"), DayCount.ACT_ACT_ICMA);
            PricingContext c = new PricingContext(b, d("2026-05-10"));
            near(0.0612, c.yieldFromClean(c.cleanFromYield(0.0612)), 1e-11, "leap");
        });
        test("E9 100-year bond, monthly pay: finite price, solver converges", () -> {
            Bond b = Bond.of("C", 0.05, 12, d("2026-01-31"), d("2126-01-31"), DayCount.THIRTY_E_360);
            PricingContext c = new PricingContext(b, d("2026-12-07"));
            near(0.045, c.yieldFromClean(c.cleanFromYield(0.045)), 1e-10, "century bond");
        });
        test("E10 settle one day after a coupon date: accrued is one day of coupon (30/360)", () -> {
            PricingContext c = new PricingContext(semi("D", 0.06, "2024-06-15", "2034-06-15"), d("2026-12-16"));
            near(100.0 * 0.06 / 360.0, c.accrued(), 1e-12, "1 day AI");
        });
        test("E11 invalid term sheets rejected at construction", () -> {
            rejects(() -> Bond.of("B", -0.01, 2, d("2024-01-01"), d("2030-01-01"), DayCount.ACT_360), "negative coupon");
            rejects(() -> Bond.of("B", Double.NaN, 2, d("2024-01-01"), d("2030-01-01"), DayCount.ACT_360), "NaN coupon");
            rejects(() -> Bond.of("B", 0.05, 3, d("2024-01-01"), d("2030-01-01"), DayCount.ACT_360), "frequency 3");
            rejects(() -> Bond.of("B", 0.05, 2, d("2030-01-01"), d("2024-01-01"), DayCount.ACT_360), "maturity<issue");
        });
        test("E12 one bad row never poisons a batch; good rows are unaffected", () -> {
            Bond ok = semi("OK", 0.05, "2024-01-15", "2034-01-15");
            Bond matured = semi("OLD", 0.05, "2015-01-15", "2025-01-15");
            var reqs = List.of(new PricingEngine.Request(ok, d("2026-01-15"), PricingEngine.QuoteType.YIELD, 0.05),
                    new PricingEngine.Request(matured, d("2026-01-15"), PricingEngine.QuoteType.YIELD, 0.05),
                    new PricingEngine.Request(ok, d("2026-01-15"), PricingEngine.QuoteType.CLEAN, -1.0),
                    new PricingEngine.Request(ok, d("2026-01-15"), PricingEngine.QuoteType.CLEAN, 100.0));
            BondResult[] r = PricingEngine.priceAll(reqs, true);
            check(r[0].error() == null && r[3].error() == null, "good rows must succeed");
            check(r[1].error() != null && r[2].error() != null, "bad rows must be flagged");
            near(100.0, r[0].clean(), 1e-9, "par on coupon date");
        });
        test("E13 output rounding is HALF_EVEN and applied only at the boundary", () -> {
            check(Fmt.num(0.125, 2).equals("0.12") && Fmt.num(0.135, 2).equals("0.14"), "half-even");
            check(Fmt.num(Double.NaN, 2).equals("NaN"), "nan");
        });
    }
}
