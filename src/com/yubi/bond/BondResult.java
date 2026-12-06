package com.yubi.bond;

import java.time.LocalDate;

/** One priced bond. If error != null all numeric fields are NaN (a bad row never poisons a batch). */
public record BondResult(String id, LocalDate settle, double accrued, double clean, double dirty, double ytm,
                         double macaulay, double modified, double convexity, double dv01,
                         double yieldElasticity, String error) {

    static BondResult failure(String id, LocalDate settle, String msg) {
        double n = Double.NaN;
        return new BondResult(id, settle, n, n, n, n, n, n, n, n, n, msg);
    }
}
