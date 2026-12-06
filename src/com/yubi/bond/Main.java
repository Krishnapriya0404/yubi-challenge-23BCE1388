package com.yubi.bond;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.List;
import java.util.Locale;

/**
 * Usage:
 *   Main run   <bonds.csv> [curve.csv] [demand.csv]   price a term-sheet file, write out/results.csv
 *   Main bench [N]                                     synthetic-portfolio benchmark
 */
public final class Main {
    public static void main(String[] args) throws Exception {
        if (args.length == 0) { usage(); return; }
        switch (args[0]) {
            case "run" -> run(args);
            case "bench" -> Benchmark.run(args.length > 1 ? Integer.parseInt(args[1]) : 200_000);
            default -> usage();
        }
    }

    private static void usage() {
        System.out.println("usage: run <bonds.csv> [curve.csv] [demand.csv] | bench [N]");
    }

    private static void run(String[] a) throws Exception {
        List<PricingEngine.Request> reqs = CsvIO.readBonds(Path.of(a[1]));
        ZeroCurve curve = a.length > 2 ? CsvIO.readCurve(Path.of(a[2])) : null;
        BondResult[] res = PricingEngine.priceAll(reqs, true);

        StringBuilder csv = new StringBuilder("id,settle,accrued,clean,dirty,ytm,macaulay,modified,convexity,dv01_per_100,yield_elasticity,curve_clean,rich_cheap_vs_curve,error\n");
        System.out.println();
        System.out.printf(Locale.ROOT, "%-14s %10s %9s %10s %8s %7s %8s %8s %9s%s%n", "ID", "SETTLE", "ACCRUED", "CLEAN", "YTM%", "ModDur", "Convex", "DV01", "YldElast",
                curve != null ? "  CurveClean  Rich(+)/Cheap(-)" : "");
        for (int i = 0; i < res.length; i++) {
            BondResult r = res[i];
            String curveClean = "", rich = "";
            if (r.error() == null && curve != null) {
                PricingContext ctx = new PricingContext(reqs.get(i).bond(), reqs.get(i).settle());
                double cc = ctx.dirtyFromCurve(curve) - ctx.accrued();
                curveClean = Fmt.num(cc, 6);
                rich = Fmt.num(r.clean() - cc, 6);
            }
            csv.append(String.join(",", r.id(), r.settle().toString(), Fmt.num(r.accrued(), 6), Fmt.num(r.clean(), 6),
                    Fmt.num(r.dirty(), 6), Fmt.num(r.ytm(), 10), Fmt.num(r.macaulay(), 6), Fmt.num(r.modified(), 6),
                    Fmt.num(r.convexity(), 6), Fmt.num(r.dv01(), 6), Fmt.num(r.yieldElasticity(), 6), curveClean, rich,
                    r.error() == null ? "" : "\"" + r.error().replace("\"", "'") + "\"")).append('\n');
            if (r.error() != null) {
                System.out.printf(Locale.ROOT, "%-14s %10s  ERROR: %s%n", r.id(), r.settle(), r.error());
            } else {
                System.out.printf(Locale.ROOT, "%-14s %10s %9s %10s %8s %7s %8s %8s %9s%s%n", r.id(), r.settle(),
                        Fmt.num(r.accrued(), 4), Fmt.num(r.clean(), 4), Fmt.num(r.ytm() * 100, 4), Fmt.num(r.modified(), 3),
                        Fmt.num(r.convexity(), 2), Fmt.num(r.dv01(), 4), Fmt.num(r.yieldElasticity(), 3),
                        curve != null ? "  " + String.format(Locale.ROOT, "%10s  %12s", curveClean, rich) : "");
            }
        }
        Path out = Path.of("out", "results.csv");
        Files.createDirectories(out.getParent());
        Files.writeString(out, csv.toString(), StandardCharsets.UTF_8);
        System.out.println("\nWrote " + out + "  sha256=" + sha256(csv.toString()));

        if (a.length >= 4) {
            DemandModel d = CsvIO.readDemand(Path.of(a[3]));
            System.out.printf(Locale.ROOT, "%nDemand curve (log-log OLS, n=%d): Q = %.4e * P^%.4f  | price elasticity of demand = %.3f | R^2 = %.4f%n",
                    d.n(), d.scale(), d.elasticity(), d.elasticity(), d.r2());
            System.out.println(d.revenueRisesWithPrice()
                    ? "Demand is inelastic (|e|<1): total proceeds rise with price."
                    : "Demand is elastic (|e|>1): quantity falls faster than price rises, so total proceeds P*Q fall as price rises.");
        }
    }

    static String sha256(String s) throws Exception {
        byte[] h = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : h) sb.append(String.format("%02x", b));
        return sb.substring(0, 16);
    }
}
