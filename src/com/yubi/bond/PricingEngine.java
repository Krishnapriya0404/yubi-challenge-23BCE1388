package com.yubi.bond;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

/** Stateless, deterministic batch pricing. Output order == input order, independent of parallelism. */
public final class PricingEngine {
    private PricingEngine() {}

    public enum QuoteType { YIELD, CLEAN }

    public record Request(Bond bond, LocalDate settle, QuoteType type, double value) {}

    public static BondResult price(Request r) {
        try {
            PricingContext ctx = new PricingContext(r.bond(), r.settle());
            double y, clean;
            if (r.type() == QuoteType.YIELD) {
                y = r.value();
                clean = ctx.cleanFromYield(y);
            } else {
                clean = r.value();
                y = ctx.yieldFromClean(clean);
            }
            PricingContext.Risk k = ctx.risk(y);
            return new BondResult(r.bond().id(), r.settle(), ctx.accrued(), clean, clean + ctx.accrued(), y,
                    k.macaulay(), k.modified(), k.convexity(), k.dv01(),
                    DemandModel.priceElasticityToYield(k.modified(), y), null);
        } catch (RuntimeException ex) {
            return BondResult.failure(r.bond().id(), r.settle(), ex.getClass().getSimpleName() + ": " + ex.getMessage());
        }
    }

    public static BondResult[] priceAll(List<Request> reqs, boolean parallel) {
        BondResult[] out = new BondResult[reqs.size()];
        IntStream s = IntStream.range(0, out.length);
        if (parallel) s = s.parallel();
        s.forEach(i -> out[i] = price(reqs.get(i)));
        return out;
    }
}
