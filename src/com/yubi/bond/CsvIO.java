package com.yubi.bond;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Minimal strict CSV readers for term sheets + quotes, zero curves and demand ladders. '#' lines are comments. */
public final class CsvIO {
    private CsvIO() {}

    private static List<String[]> rows(Path p) throws IOException {
        List<String[]> out = new ArrayList<>();
        boolean header = true;
        for (String line : Files.readAllLines(p)) {
            String t = line.trim();
            if (t.isEmpty() || t.startsWith("#")) continue;
            if (header) { header = false; continue; }
            String[] c = t.split(",", -1);
            for (int i = 0; i < c.length; i++) c[i] = c[i].trim();
            out.add(c);
        }
        return out;
    }

    /** id,coupon,frequency,issue,maturity,daycount,bdc,calendar,settle,quote_type,quote_value */
    public static List<PricingEngine.Request> readBonds(Path p) throws IOException {
        List<PricingEngine.Request> out = new ArrayList<>();
        for (String[] c : rows(p)) {
            if (c.length != 11) throw new IllegalArgumentException("expected 11 columns, got " + c.length + " in " + String.join(",", c));
            Bond b = new Bond(c[0], Double.parseDouble(c[1]), Integer.parseInt(c[2]), LocalDate.parse(c[3]),
                    LocalDate.parse(c[4]), DayCount.parse(c[5]), BusinessDayConvention.valueOf(c[6].toUpperCase()),
                    HolidayCalendar.byName(c[7]), 100.0);
            out.add(new PricingEngine.Request(b, LocalDate.parse(c[8]),
                    PricingEngine.QuoteType.valueOf(c[9].toUpperCase()), Double.parseDouble(c[10])));
        }
        return out;
    }

    /** tenor_years,zero_rate */
    public static ZeroCurve readCurve(Path p) throws IOException {
        List<String[]> r = rows(p);
        double[] t = new double[r.size()], z = new double[r.size()];
        for (int i = 0; i < t.length; i++) { t[i] = Double.parseDouble(r.get(i)[0]); z[i] = Double.parseDouble(r.get(i)[1]); }
        return new ZeroCurve(t, z);
    }

    /** price,quantity */
    public static DemandModel readDemand(Path p) throws IOException {
        List<String[]> r = rows(p);
        double[] pr = new double[r.size()], q = new double[r.size()];
        for (int i = 0; i < pr.length; i++) { pr[i] = Double.parseDouble(r.get(i)[0]); q[i] = Double.parseDouble(r.get(i)[1]); }
        return DemandModel.fit(pr, q);
    }
}
