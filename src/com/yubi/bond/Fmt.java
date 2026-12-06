package com.yubi.bond;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Output rounding: HALF_EVEN, applied only at the reporting boundary (never inside the math). */
final class Fmt {
    private Fmt() {}

    static String num(double x, int dp) {
        if (Double.isNaN(x) || Double.isInfinite(x)) return "NaN";
        return BigDecimal.valueOf(x).setScale(dp, RoundingMode.HALF_EVEN).toPlainString();
    }
}
