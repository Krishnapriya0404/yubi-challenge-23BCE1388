# Yubi Challenge — Problem 1: High-Precision Bond Pricing Engine

A deterministic, high-throughput fixed-income pricing engine in **pure Java 17 with zero third-party dependencies**.
It handles term-sheet conventions (day counts, business-day rolls, calendars, stubs, EOM), cash-flow schedules,
price↔yield conversion, risk (Macaulay/modified duration, convexity, DV01), zero-curve market data, and
price elasticity (price-vs-yield and demand-vs-price from order-book data).

## Run it (one command)

```bash
make run          # Linux / macOS / Git Bash / WSL  (needs JDK 17+ and make)
sh scripts/run.sh # same thing without make
run.bat           # Windows (cmd / PowerShell), needs JDK 17+ on PATH
docker build -t yubi-bond . && docker run --rm yubi-bond   # containerised
```

Candidate: Krishnapriya | VIT Chennai | 23BCE1388. CI (`.github/workflows/ci.yml`) runs both the native and Docker paths on every push.

`make run` = build → 51 invariant/edge/reference tests → price `data/sample_bonds.csv` against `data/sample_curve.csv`
+ fit `data/sample_demand.csv` → 200,000-bond benchmark. End to end ≈ 10 s. Results land in `out/results.csv`
(its SHA-256 prefix is printed; it is identical on every run). Set `BENCH_N=1000000` to scale the benchmark.

## Architectural execution flow

```
bonds.csv ──► CsvIO ──► Bond (validated term sheet) ─┐
                                                      ├─► Schedule.generate   (backward from maturity, EOM, stubs)
settlement date ──────────────────────────────────────┘          │
                                                                 ▼
                                   PricingContext  (remaining cash flows, accrued, first-period fraction w)
                                    │        │          │              │
                       dirtyFromYield  risk(y)   yieldFromDirty   dirtyFromCurve(ZeroCurve)
                                    └────────┬──────────┘
                                             ▼
                          PricingEngine.priceAll (parallel, order-preserving, per-row error isolation)
                                             ▼
                                   BondResult → Fmt (HALF_EVEN) → table + out/results.csv

demand.csv ──► DemandModel (log-log OLS) ──► price elasticity of demand, revenue direction
```

| Package file | Responsibility |
|---|---|
| `DayCount`, `HolidayCalendar`, `BusinessDayConvention` | Conventions: ACT/360, ACT/365F, 30/360 (bond basis), 30E/360, ACT/ACT ISDA, ACT/ACT ICMA |
| `Bond`, `Schedule` | Validated term sheet; backward schedule with EOM rule and short-first-stub support |
| `PricingContext` | Pricing / yield solve / risk for one (bond, settlement) pair |
| `ZeroCurve` | Market data: zero-rate curve, linear interpolation, flat extrapolation |
| `DemandModel` | Constant-elasticity demand fit; price-to-yield elasticity |
| `PricingEngine`, `BondResult` | Deterministic batch API |
| `Benchmark` | Seeded synthetic portfolio: throughput, latency percentiles, round-trip, bit-parity |

## Input format (`data/sample_bonds.csv`)

`id,coupon,frequency,issue,maturity,daycount,bdc,calendar,settle,quote_type,quote_value` — coupons/yields are decimals,
`quote_type` is `YIELD` or `CLEAN` (price per 100). Lines starting with `#` are ignored. A bad row is reported in
the `error` column and never affects other rows.

## Conventions (state them, test them)

* Prices are per 100 nominal. `dirty(y) = Σ CF_k · v^(w+k)`, `v = 1/(1+y/f)`, `w` = remaining fraction of the current coupon period.
* Accrual periods use unadjusted dates; payment dates are business-day adjusted (used for curve discounting).
* `v^(w+k)` = one `StrictMath.pow` + repeated IEEE multiplication → bit-reproducible on any JVM/OS.
* Rounding (HALF_EVEN) happens only when formatting output, never inside the math.
* Not modelled: ex-coupon periods, callable/putable/floating bonds, holiday calendars beyond weekends (a `HolidayCalendar` with an explicit holiday set can be supplied via the API).

## Tests

`make test` runs `tests/` with a dependency-free harness: day-count/schedule unit tests, parity with Excel's published
`PRICE`/`YIELD` examples, closed-form checks, randomized invariants (round-trip, monotonicity, duration/convexity/DV01
vs finite differences, bit-for-bit determinism), and adversarial edge cases.
