package com.yubi.bond;

import java.time.LocalDate;
import java.util.List;

/**
 * Immutable pricing state for one (bond, settlement date): remaining cash flows, accrued interest and
 * the fractional first-period exponent w. Build once, then price / solve / risk are cheap array loops.
 *
 * Convention (street / ISMA-style, uniform for all bonds):
 *   dirty(y) = sum_k CF_k * v^(w+k),  v = 1/(1 + y/f),  w = remaining fraction of current coupon period.
 * Powers are computed as one StrictMath.pow (v^w) followed by repeated IEEE multiplication, so results are
 * bit-reproducible across JVMs and platforms. All prices are per 100 nominal.
 */
public final class PricingContext {
    private static final double YIELD_LO = -0.5;
    private static final double YIELD_HI = 20.0;

    private final Bond bond;
    private final LocalDate settle;
    private final int f;
    private final double[] cf;
    private final double[] payYears;
    private final double w;
    private final double accrued;

    public PricingContext(Bond bond, LocalDate settle) {
        if (settle.isBefore(bond.issue())) throw new IllegalArgumentException("settlement before issue");
        if (!settle.isBefore(bond.maturity())) throw new IllegalArgumentException("settlement on/after maturity");
        this.bond = bond;
        this.settle = settle;
        this.f = bond.frequency();
        List<Schedule.Period> ps = Schedule.generate(bond);
        int j = 0;
        while (!settle.isBefore(ps.get(j).end())) j++;
        int n = ps.size() - j;
        this.cf = new double[n];
        this.payYears = new double[n];
        DayCount dc = bond.dayCount();
        for (int k = 0; k < n; k++) {
            Schedule.Period p = ps.get(j + k);
            cf[k] = 100.0 * bond.couponRate() * dc.yearFraction(p.start(), p.end(), p.refStart(), p.refEnd(), f);
            payYears[k] = Math.max(0.0, DayCount.ACT_365F.yearFraction(settle, p.payDate().isBefore(settle) ? settle : p.payDate()));
        }
        cf[n - 1] += bond.redemption();
        Schedule.Period cur = ps.get(j);
        double full = dc.yearFraction(cur.start(), cur.end(), cur.refStart(), cur.refEnd(), f);
        double rem = dc.yearFraction(settle, cur.end(), cur.refStart(), cur.refEnd(), f);
        this.w = rem / full;
        this.accrued = 100.0 * bond.couponRate() * dc.yearFraction(cur.start(), settle, cur.refStart(), cur.refEnd(), f);
    }

    public Bond bond() { return bond; }
    public LocalDate settle() { return settle; }
    public double accrued() { return accrued; }
    public double firstPeriodFraction() { return w; }
    public int remainingCashFlows() { return cf.length; }

    /** Risk measures at a given yield; all per 100 nominal, derivatives are w.r.t. the periodic-compounded yield. */
    public record Risk(double dirty, double macaulay, double modified, double convexity, double dv01) {}

    public double dirtyFromYield(double y) {
        double v = discountFactorPerPeriod(y);
        double disc = StrictMath.pow(v, w);
        double p = 0.0;
        for (double c : cf) { p += c * disc; disc *= v; }
        return p;
    }

    public double cleanFromYield(double y) { return dirtyFromYield(y) - accrued; }

    public Risk risk(double y) {
        double v = discountFactorPerPeriod(y);
        double disc = StrictMath.pow(v, w);
        double p = 0.0, s1 = 0.0, s2 = 0.0, t = w;
        for (double c : cf) {
            double term = c * disc;
            p += term;
            s1 += term * t;
            s2 += term * t * (t + 1.0);
            disc *= v;
            t += 1.0;
        }
        double dP = -(s1 * v) / f;
        double d2P = (s2 * v * v) / ((double) f * f);
        double mod = -dP / p;
        return new Risk(p, (s1 / f) / p, mod, d2P / p, mod * p * 1e-4);
    }

    /** Solves dirty(y) = target with a bracketed (safeguarded) Newton iteration. */
    public double yieldFromDirty(double target) {
        if (!(target > 0.0) || !Double.isFinite(target)) throw new IllegalArgumentException("price must be positive & finite");
        double lo = YIELD_LO, hi = YIELD_HI;
        if (target > dirtyFromYield(lo) || target < dirtyFromYield(hi))
            throw new IllegalArgumentException("price outside solvable yield range [" + lo + "," + hi + "]");
        double y = bond.couponRate() > 0 ? Math.min(Math.max(bond.couponRate(), lo + 0.01), hi - 0.01) : 0.05;
        for (int it = 0; it < 200; it++) {
            Risk r = risk(y);
            double err = r.dirty() - target;
            if (Math.abs(err) <= 1e-13 * target) return y;
            if (err > 0) lo = y; else hi = y;
            double dP = -r.modified() * r.dirty();
            double next = y - err / dP;
            if (!(next > lo && next < hi)) next = 0.5 * (lo + hi);
            if (Math.abs(next - y) < 1e-17) return next;
            y = next;
        }
        throw new ArithmeticException("yield solver did not converge");
    }

    public double yieldFromClean(double clean) { return yieldFromDirty(clean + accrued); }

    /** PV on a zero curve (continuous compounding, linear interpolation); returns dirty price per 100. */
    public double dirtyFromCurve(ZeroCurve curve) {
        double p = 0.0;
        for (int k = 0; k < cf.length; k++) p += cf[k] * curve.discountFactor(payYears[k]);
        return p;
    }

    private double discountFactorPerPeriod(double y) {
        double base = 1.0 + y / f;
        if (!(base > 0.0) || !Double.isFinite(base)) throw new IllegalArgumentException("invalid yield: " + y);
        return 1.0 / base;
    }
}
