package com.yubi.bond;

import static com.yubi.bond.TestRunner.*;
import java.time.LocalDate;
import java.util.List;
import java.util.SplittableRandom;

/** Property-style invariants over seeded random portfolios (reproducible, not hand-picked). */
final class InvariantTests {
    private InvariantTests() {}
    static LocalDate d(String s) { return LocalDate.parse(s); }

    static void run() {
        suite("System invariants (randomised, seed-fixed)");
        List<PricingEngine.Request> port = Benchmark.portfolio(5_000, 7, PricingEngine.QuoteType.YIELD);

        test("I1 round trip: yield(price(y)) == y within 1e-10 for 5,000 bonds", () -> {
            double worst = 0;
            for (PricingEngine.Request r : port) {
                PricingContext c = new PricingContext(r.bond(), r.settle());
                double back = c.yieldFromClean(c.cleanFromYield(r.value()));
                worst = Math.max(worst, Math.abs(back - r.value()));
            }
            check(worst < 1e-10, "worst round-trip error " + worst);
        });
        test("I2 monotonic: price strictly decreases as yield increases", () -> {
            for (PricingEngine.Request r : port) {
                PricingContext c = new PricingContext(r.bond(), r.settle());
                double prev = Double.POSITIVE_INFINITY;
                for (double y = -0.02; y <= 0.40; y += 0.02) {
                    double p = c.dirtyFromYield(y);
                    check(p < prev, r.bond().id() + " not monotonic at y=" + y);
                    prev = p;
                }
            }
        });
        test("I3 dirty = clean + accrued; 0 <= accrued <= one period's coupon", () -> {
            for (PricingEngine.Request r : port) {
                BondResult b = PricingEngine.price(r);
                check(b.error() == null, "unexpected error " + b.error());
                near(b.dirty(), b.clean() + b.accrued(), 1e-12, "dirty identity");
                double cap = 100.0 * r.bond().couponRate() / r.bond().frequency() * 1.06 + 1e-12;
                check(b.accrued() >= 0 && b.accrued() <= cap, r.bond().id() + " accrued " + b.accrued() + " cap " + cap);
            }
        });
        test("I4 analytic modified duration == central finite difference (rel 1e-6)", () -> {
            for (PricingEngine.Request r : port.subList(0, 1000)) {
                PricingContext c = new PricingContext(r.bond(), r.settle());
                double y = r.value(), h = 1e-6;
                double fd = -(c.dirtyFromYield(y + h) - c.dirtyFromYield(y - h)) / (2 * h) / c.dirtyFromYield(y);
                double an = c.risk(y).modified();
                check(Math.abs(fd - an) <= 1e-6 * Math.max(1, an), r.bond().id() + " fd=" + fd + " an=" + an);
            }
        });
        test("I5 analytic convexity == second finite difference (rel 1e-4)", () -> {
            for (PricingEngine.Request r : port.subList(0, 1000)) {
                PricingContext c = new PricingContext(r.bond(), r.settle());
                double y = r.value(), h = 1e-4;
                double fd = (c.dirtyFromYield(y + h) - 2 * c.dirtyFromYield(y) + c.dirtyFromYield(y - h)) / (h * h) / c.dirtyFromYield(y);
                double an = c.risk(y).convexity();
                check(Math.abs(fd - an) <= 1e-4 * Math.max(1, an), r.bond().id() + " fd=" + fd + " an=" + an);
            }
        });
        test("I6 DV01 matches a 1bp central price move (rel 1e-5)", () -> {
            for (PricingEngine.Request r : port.subList(0, 1000)) {
                PricingContext c = new PricingContext(r.bond(), r.settle());
                double y = r.value();
                double move = (c.dirtyFromYield(y - 1e-4) - c.dirtyFromYield(y + 1e-4)) / 2.0;
                double dv01 = c.risk(y).dv01();
                check(Math.abs(move - dv01) <= 1e-5 * dv01 + 1e-12, r.bond().id() + " move=" + move + " dv01=" + dv01);
            }
        });
        test("I7 0 < modified <= Macaulay and convexity > 0 for positive yields", () -> {
            for (PricingEngine.Request r : port) {
                PricingContext.Risk k = new PricingContext(r.bond(), r.settle()).risk(r.value());
                check(k.modified() > 0 && k.modified() <= k.macaulay() + 1e-12 && k.convexity() > 0, r.bond().id() + " " + k);
            }
        });
        test("I8 determinism: parallel batch == sequential batch, bit-for-bit", () -> {
            BondResult[] a = PricingEngine.priceAll(port, false), b = PricingEngine.priceAll(port, true);
            for (int i = 0; i < a.length; i++) check(Benchmark.sameBits(a[i], b[i]), "diverged at " + i);
        });
        test("I9 determinism: repeated runs produce identical results", () -> {
            BondResult[] a = PricingEngine.priceAll(port, true), b = PricingEngine.priceAll(port, true);
            for (int i = 0; i < a.length; i++) check(Benchmark.sameBits(a[i], b[i]), "diverged at " + i);
        });
        test("I10 zero-coupon: Macaulay duration equals time to maturity (30/360, on a coupon date)", () -> {
            Bond b = Bond.of("Z", 0.0, 2, d("2026-06-15"), d("2036-06-15"), DayCount.THIRTY_360_BOND);
            near(10.0, new PricingContext(b, d("2026-06-15")).risk(0.07).macaulay(), 1e-10, "Mac duration");
        });
    }
}
