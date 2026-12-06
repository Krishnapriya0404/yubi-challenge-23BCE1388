package com.yubi.bond;

import static com.yubi.bond.TestRunner.*;
import java.util.SplittableRandom;

final class ElasticityCurveTests {
    private ElasticityCurveTests() {}

    static void run() {
        suite("Price elasticity & curve market data");

        test("D1 exact constant-elasticity data recovers e = -1.5 and R^2 = 1", () -> {
            double[] p = {98, 99, 100, 101, 102}, q = new double[5];
            for (int i = 0; i < 5; i++) q[i] = 5000 * Math.pow(p[i], -1.5);
            DemandModel m = DemandModel.fit(p, q);
            near(-1.5, m.elasticity(), 1e-9, "elasticity");
            near(1.0, m.r2(), 1e-12, "r2");
            near(q[2], m.demandAt(100), 1e-6 * q[2], "demandAt");
        });
        test("D2 noisy data (seeded) recovers elasticity within 0.2", () -> {
            SplittableRandom r = new SplittableRandom(11);
            double[] p = new double[200], q = new double[200];
            for (int i = 0; i < 200; i++) { p[i] = 95 + 10 * r.nextDouble(); q[i] = 1e6 * Math.pow(p[i], -3.0) * Math.exp(0.02 * (r.nextDouble() - 0.5)); }
            near(-3.0, DemandModel.fit(p, q).elasticity(), 0.2, "noisy");
        });
        test("D3 invalid demand data rejected (n<2, non-positive, identical prices, length mismatch)", () -> {
            rejects(() -> DemandModel.fit(new double[]{100}, new double[]{1}), "n=1");
            rejects(() -> DemandModel.fit(new double[]{100, 101}, new double[]{0, 1}), "zero qty");
            rejects(() -> DemandModel.fit(new double[]{100, -1}, new double[]{1, 1}), "neg price");
            rejects(() -> DemandModel.fit(new double[]{100, 100}, new double[]{1, 2}), "same prices");
            rejects(() -> DemandModel.fit(new double[]{100, 101}, new double[]{1}), "mismatch");
        });
        test("D4 revenue direction follows |e| vs 1", () -> {
            check(!new DemandModel(1, -2.0, 1, 2).revenueRisesWithPrice(), "elastic");
            check(new DemandModel(1, -0.5, 1, 2).revenueRisesWithPrice(), "inelastic");
        });
        test("D5 price-yield elasticity = -ModDur * y", () ->
                near(-0.4, DemandModel.priceElasticityToYield(8.0, 0.05), 1e-15, "elasticity to yield"));

        test("C1 flat curve: dirty price = sum CF * exp(-r t)", () -> {
            Bond b = Bond.of("C", 0.06, 2, java.time.LocalDate.parse("2024-06-15"), java.time.LocalDate.parse("2029-06-15"), DayCount.THIRTY_360_BOND);
            PricingContext c = new PricingContext(b, java.time.LocalDate.parse("2026-06-15"));
            ZeroCurve flat = new ZeroCurve(new double[]{1, 10}, new double[]{0.05, 0.05});
            double expect = 0;
            for (int k = 1; k <= 6; k++) {
                java.time.LocalDate pay = BusinessDayConvention.MODIFIED_FOLLOWING.adjust(java.time.LocalDate.parse("2026-06-15").plusMonths(6L * k), HolidayCalendar.WEEKENDS);
                double t = DayCount.ACT_365F.yearFraction(java.time.LocalDate.parse("2026-06-15"), pay);
                expect += (k == 6 ? 103.0 : 3.0) * Math.exp(-0.05 * t);
            }
            near(expect, c.dirtyFromCurve(flat), 1e-9, "flat curve PV");
        });
        test("C2 zero-rate curve: 0% curve gives undiscounted cash flows", () -> {
            Bond b = Bond.of("C", 0.06, 2, java.time.LocalDate.parse("2024-06-15"), java.time.LocalDate.parse("2029-06-15"), DayCount.THIRTY_360_BOND);
            PricingContext c = new PricingContext(b, java.time.LocalDate.parse("2026-06-15"));
            near(118.0, c.dirtyFromCurve(new ZeroCurve(new double[]{1}, new double[]{0.0})), 1e-12, "0% PV");
        });
        test("C3 interpolation is linear, extrapolation flat, and malformed curves rejected", () -> {
            ZeroCurve z = new ZeroCurve(new double[]{1, 3}, new double[]{0.04, 0.06});
            near(0.05, z.zero(2), 1e-15, "mid"); near(0.04, z.zero(0.1), 1e-15, "short flat"); near(0.06, z.zero(9), 1e-15, "long flat");
            rejects(() -> new ZeroCurve(new double[]{2, 1}, new double[]{0.04, 0.05}), "non-increasing tenors");
            rejects(() -> new ZeroCurve(new double[]{1}, new double[]{Double.NaN}), "NaN rate");
        });
    }
}
