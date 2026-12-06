package com.yubi.bond;

/**
 * Constant-elasticity demand curve Q = A * P^e fitted by OLS on (ln P, ln Q).
 * Used on order-book / book-building data (price level vs. quantity demanded).
 */
public record DemandModel(double scale, double elasticity, double r2, int n) {

    public static DemandModel fit(double[] price, double[] qty) {
        if (price.length != qty.length || price.length < 2) throw new IllegalArgumentException("need >= 2 matching points");
        int n = price.length;
        double[] x = new double[n], y = new double[n];
        for (int i = 0; i < n; i++) {
            if (!(price[i] > 0) || !(qty[i] > 0) || !Double.isFinite(price[i]) || !Double.isFinite(qty[i]))
                throw new IllegalArgumentException("price and quantity must be positive & finite");
            x[i] = StrictMath.log(price[i]);
            y[i] = StrictMath.log(qty[i]);
        }
        double mx = 0, my = 0;
        for (int i = 0; i < n; i++) { mx += x[i]; my += y[i]; }
        mx /= n; my /= n;
        double sxx = 0, sxy = 0, syy = 0;
        for (int i = 0; i < n; i++) {
            double dx = x[i] - mx, dy = y[i] - my;
            sxx += dx * dx; sxy += dx * dy; syy += dy * dy;
        }
        if (!(sxx > 0)) throw new IllegalArgumentException("prices must not all be identical");
        double slope = sxy / sxx;
        double intercept = my - slope * mx;
        double r2 = syy == 0 ? 1.0 : (sxy * sxy) / (sxx * syy);
        return new DemandModel(StrictMath.exp(intercept), slope, r2, n);
    }

    public double demandAt(double price) {
        if (!(price > 0)) throw new IllegalArgumentException("price must be positive");
        return scale * StrictMath.pow(price, elasticity);
    }

    /** Revenue P*Q = A*P^(1+e) rises with price iff demand is inelastic (e > -1). */
    public boolean revenueRisesWithPrice() { return elasticity > -1.0; }

    /** Elasticity of a bond's dirty price w.r.t. its yield: (dP/dy)*(y/P) = -ModDur * y. */
    public static double priceElasticityToYield(double modifiedDuration, double yield) {
        return -modifiedDuration * yield;
    }
}
