package com.yubi.bond;

/** Zero-rate curve (continuous compounding), linear interpolation in rate, flat extrapolation. */
public final class ZeroCurve {
    private final double[] t;
    private final double[] z;

    public ZeroCurve(double[] tenors, double[] zeroRates) {
        if (tenors.length == 0 || tenors.length != zeroRates.length) throw new IllegalArgumentException("bad curve size");
        for (int i = 0; i < tenors.length; i++) {
            if (!(tenors[i] > 0) || !Double.isFinite(zeroRates[i])) throw new IllegalArgumentException("bad curve point " + i);
            if (i > 0 && !(tenors[i] > tenors[i - 1])) throw new IllegalArgumentException("tenors must be strictly increasing");
        }
        this.t = tenors.clone();
        this.z = zeroRates.clone();
    }

    public double zero(double x) {
        if (x <= t[0]) return z[0];
        int n = t.length;
        if (x >= t[n - 1]) return z[n - 1];
        int lo = 0, hi = n - 1;
        while (hi - lo > 1) {
            int mid = (lo + hi) >>> 1;
            if (t[mid] <= x) lo = mid; else hi = mid;
        }
        double a = (x - t[lo]) / (t[hi] - t[lo]);
        return z[lo] + a * (z[hi] - z[lo]);
    }

    public double discountFactor(double years) {
        if (years < 0) throw new IllegalArgumentException("negative time");
        return StrictMath.exp(-zero(years) * years);
    }
}
