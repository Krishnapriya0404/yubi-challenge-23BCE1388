package com.yubi.bond;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.SplittableRandom;

/** Seeded synthetic-portfolio benchmark: throughput, latency percentiles, determinism and round-trip accuracy. */
public final class Benchmark {
    private static final DayCount[] DCS = {DayCount.THIRTY_360_BOND, DayCount.ACT_ACT_ICMA, DayCount.ACT_365F,
            DayCount.ACT_360, DayCount.THIRTY_E_360, DayCount.ACT_ACT_ISDA};
    private static final int[] FREQ = {1, 2, 2, 2, 4, 12};

    static List<PricingEngine.Request> portfolio(int n, long seed, PricingEngine.QuoteType type) {
        SplittableRandom rnd = new SplittableRandom(seed);
        LocalDate settle = LocalDate.of(2026, 12, 7);
        List<PricingEngine.Request> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            LocalDate maturity = settle.plusDays(30 + rnd.nextInt(365 * 30));
            LocalDate issue = maturity.minusYears(1 + rnd.nextInt(30)).minusDays(rnd.nextInt(200));
            if (!issue.isBefore(settle)) issue = settle.minusDays(1 + rnd.nextInt(400));
            double coupon = rnd.nextInt(0, 49) * 0.0025;
            Bond b = Bond.of("B" + i, coupon, FREQ[rnd.nextInt(FREQ.length)], issue, maturity, DCS[rnd.nextInt(DCS.length)]);
            double y = 0.005 + rnd.nextDouble() * 0.145;
            out.add(new PricingEngine.Request(b, settle, PricingEngine.QuoteType.YIELD, y));
        }
        return out;
    }

    public static void run(int n) {
        System.out.printf(Locale.ROOT, "%n=== Benchmark: %,d synthetic bonds (seed=42) ===%n", n);
        System.out.println("JVM " + System.getProperty("java.version") + " | cores=" + Runtime.getRuntime().availableProcessors()
                + " | " + System.getProperty("os.name") + " " + System.getProperty("os.arch"));
        List<PricingEngine.Request> yq = portfolio(n, 42, PricingEngine.QuoteType.YIELD);

        // warm-up so JIT-compiled code is what we measure
        for (int i = 0; i < 3; i++) PricingEngine.priceAll(yq.subList(0, Math.min(n, 20_000)), false);

        long t0 = System.nanoTime();
        BondResult[] seq = PricingEngine.priceAll(yq, false);
        double seqSec = (System.nanoTime() - t0) / 1e9;
        t0 = System.nanoTime();
        BondResult[] par = PricingEngine.priceAll(yq, true);
        double parSec = (System.nanoTime() - t0) / 1e9;

        boolean identical = true;
        int errors = 0;
        for (int i = 0; i < n; i++) {
            if (seq[i].error() != null) errors++;
            if (!sameBits(seq[i], par[i])) { identical = false; break; }
        }

        // reverse direction: clean price -> yield (iterative solver) and round-trip accuracy
        List<PricingEngine.Request> pq = new ArrayList<>(n);
        for (int i = 0; i < n; i++)
            if (seq[i].error() == null) pq.add(new PricingEngine.Request(yq.get(i).bond(), yq.get(i).settle(), PricingEngine.QuoteType.CLEAN, seq[i].clean()));
        t0 = System.nanoTime();
        BondResult[] back = PricingEngine.priceAll(pq, false);
        double solveSec = (System.nanoTime() - t0) / 1e9;
        double maxErr = 0; int k = 0, failed = 0;
        for (int i = 0; i < n; i++) {
            if (seq[i].error() != null) continue;
            BondResult b = back[k++];
            if (b.error() != null) { failed++; continue; }
            maxErr = Math.max(maxErr, Math.abs(b.ytm() - seq[i].ytm()));
        }

        // per-bond latency distribution (context build + price + full risk), single thread
        int m = Math.min(n, 50_000);
        long[] lat = new long[m];
        for (int i = 0; i < m; i++) {
            long s = System.nanoTime();
            PricingEngine.price(yq.get(i));
            lat[i] = System.nanoTime() - s;
        }
        Arrays.sort(lat);

        System.out.printf(Locale.ROOT, "Yield -> price+risk, 1 thread : %,10.0f bonds/s  (%.3fs)%n", n / seqSec, seqSec);
        System.out.printf(Locale.ROOT, "Yield -> price+risk, parallel  : %,10.0f bonds/s  (%.3fs, speedup %.2fx)%n", n / parSec, parSec, seqSec / parSec);
        System.out.printf(Locale.ROOT, "Price -> yield solve, 1 thread : %,10.0f bonds/s  (%.3fs)%n", pq.size() / solveSec, solveSec);
        System.out.printf(Locale.ROOT, "Latency per bond (us)          : p50=%.1f  p99=%.1f  p99.9=%.1f  max=%.1f%n",
                lat[m / 2] / 1e3, lat[(int) (m * 0.99)] / 1e3, lat[(int) (m * 0.999)] / 1e3, lat[m - 1] / 1e3);
        System.out.printf(Locale.ROOT, "Round-trip max |y' - y|        : %.3e   (solver failures: %d, rejected inputs: %d)%n", maxErr, failed, errors);
        System.out.println("Parallel == sequential bit-for-bit: " + identical);
        if (!identical || failed > 0 || maxErr > 1e-9) { System.out.println("BENCHMARK INVARIANT VIOLATION"); System.exit(2); }
    }

    static boolean sameBits(BondResult a, BondResult b) {
        return Double.doubleToLongBits(a.clean()) == Double.doubleToLongBits(b.clean())
                && Double.doubleToLongBits(a.dirty()) == Double.doubleToLongBits(b.dirty())
                && Double.doubleToLongBits(a.modified()) == Double.doubleToLongBits(b.modified())
                && Double.doubleToLongBits(a.convexity()) == Double.doubleToLongBits(b.convexity())
                && java.util.Objects.equals(a.error(), b.error());
    }
}
