# Submission: Problem 1 – High-Precision Bond Pricing Engine

**Candidate Name:** Duggirala Krishna Priya
**Institution & Roll Identifier:** Vellore Institute of Technology, Chennai | 23BCE1388
**GitHub Repository Link:** https://github.com/Krishnapriya0404/yubi-challenge-23BCE1388
**Target Commit Hash:** 259028b8f6e75aea871974bda3038e23a01720a3

## 1. Problem Definition
Price fixed-rate bonds deterministically at high throughput from term-sheet conventions and market data: day counts, cash-flow schedules, accrued interest, price↔yield, risk and price elasticity. Identical inputs give bit-identical outputs; one malformed bond never corrupts a batch.

## 2. Solution Approach with Use Case
**User flow (trader/ops desk):** (1) supply term sheets with a settlement date and a YIELD or CLEAN quote, plus optional zero curve and demand ladder; (2) `make run`; (3) read the table and `out/results.csv` (accrued, clean/dirty, YTM, duration, convexity, DV01, elasticity, rich/cheap vs curve); bad rows show in an `error` column.

**Trade-offs:**
- *Doubles + HALF_EVEN rounding at output* instead of internal `BigDecimal`: faster; determinism comes from `StrictMath` and fixed operation order.
- *Safeguarded Newton* (analytic derivative, bisection fallback): fast convergence, guaranteed bracket.
- *Zero third-party dependencies*: no pinning risk.

## 3. User Interface Design
CLI table plus CSV (no GUI; evaluation is automated).

## 4. System Architecture & Technical Approach
**Formulation.** Per 100 nominal, `dirty(y) = Σ_k CF_k · v^(w+k)`, `v = 1/(1+y/f)`, where `w` is the remaining fraction of the current coupon period (day-count aware). `Clean = dirty − AI`, `AI = 100·c·DCF(prev coupon, settle)`. With `t_k = w+k`: `dP/dy = −v·Σ CF·v^t·t / f`, `d²P/dy² = v²·Σ CF·v^t·t(t+1) / f²`; modified duration `= −P′/P`, DV01 `= ModDur·P·10⁻⁴`. Price elasticity to yield is `−ModDur·y`. Demand elasticity is the OLS slope of `ln Q` on `ln P`; revenue `P·Q` rises with price iff `e > −1`.

**Design choices.**
- Schedules are generated backward from maturity with an end-of-month rule and short first stubs.
- `PricingContext` precomputes cash flows once per (bond, settle); price, solve and risk are then allocation-free array loops.
- `v^w` is one `StrictMath.pow`, then repeated multiplication: bit-reproducible across JVMs.
- Batches write to index `i` of a parallel `IntStream`, so results are independent of thread count.

## 5. Invariants, Concurrency & Edge Conditions
**Guaranteed:** round-trip `yield(price(y)) = y` to 1e-10; price strictly decreasing in yield; `dirty = clean + AI`, `0 ≤ AI ≤ one coupon`; analytic duration, convexity, DV01 match finite differences; `0 < ModDur ≤ MacDur`, convexity > 0; parallel = sequential = repeated runs, bit-for-bit; par bond on a coupon date prices at 100 for f = 1, 2, 4, 12.
**Reference parity:** Excel's published `PRICE` (94.63436162) and `YIELD` (6.5%) examples; ISDA ACT/ACT example; zero-coupon closed form.
**Adversarial cases tested:** settle on/after maturity or before issue; negative, zero, extreme yields; `y ≤ −f`; NaN/∞/zero/absurd prices; leap days; 100-year monthly bond; one day to maturity; month-end stubs; malformed term sheets; a bad row inside a parallel batch.
**Concurrency:** all state is immutable; no locks.

## 6. Empirical Benchmarks & Performance Metrics
*Environment:* cloud sandbox, OpenJDK 21, Linux amd64, **1 core**; 200,000 seeded synthetic bonds (6 day counts, f = 1/2/4/12, 1–30 y, yields 0.5–15%); warm JIT. Multi-core hardware will show higher parallel throughput; `make bench` reproduces the table.

| Metric | Result |
|---|---|
| Yield→price+full risk, 1 thread | 218,094 bonds/s |
| Price→yield solve, 1 thread | 172,769 bonds/s |
| Per-bond latency (build + price + risk) | p50 2.8 µs, p99 26.1 µs, p99.9 51.3 µs |
| Round-trip max \|y′−y\| | 1.2e-12, 0 solver failures |
| Parallel vs sequential | bit-identical (1-core host, so no speedup measured: 0.89×) |


## 7. Trade-Off Analysis & Scalability Limits
- *Speed vs flexibility:* uniform street-convention compounding excludes ex-coupon, callable, floating and inflation-linked bonds.
- *Curve:* single zero curve, linear-in-rate interpolation; no bootstrapping or multi-curve. Solver range: yields in [−50%, 2000%].
- *At 10× scale (~2M bonds/batch):* the likely bottleneck is schedule generation and `LocalDate`/record allocation (**not yet profiled**). Remediation: cache schedules by (issue, maturity, freq, bdc, calendar); epoch-day `int` arithmetic; flat `double[]` buffers; solver warm starts; shard across workers (rows are independent, so results stay deterministic).

## 8. AI Assistance Audit Log
**Tools:** Claude (Anthropic) , tests and docs; the JDK compiler and test suite verified them.
**Flaws found and fixed:**
1. *Wrong test assumption.* The AI's stub test expected a 30-Dec first coupon for a 30-Jun maturity and failed. Diagnosis: June 30 is a month-end, so the EOM rule correctly gives 31-Dec; the engine was right, the test wrong. Fix: non-month-end maturity for the plain-stub test, plus a dedicated EOM-stub test.
2. *Header-parsing bug.* The AI's first sample CSVs used a `#` comment as the header, so the reader silently dropped the first data row. Diagnosis: a bond was missing from the table and the demand fit showed n=6, not 7. Fix: real header lines in all data files.
