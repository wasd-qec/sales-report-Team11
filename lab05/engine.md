CPU: Intel(R) Core(TM) Ultra 9 275HX, 24 cores (24 logical processors), JDK 25.0.5

# Lab-05 Task 4: Shared-Totals Engine, Latch, and Semaphore

## Stress Test Failure Without `synchronized` on `SharedBranchTotals.add`

Removing `synchronized` from `SharedBranchTotals.add` causes `SharedTotalsReportEngineTest` to fail immediately on run 1 due to lost updates across worker threads:

```plaintext
[ERROR] Tests run: 2, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 0.438 s <<< FAILURE! -- in edu.itc.salesreport.engine.SharedTotalsReportEngineTest
[ERROR] edu.itc.salesreport.engine.SharedTotalsReportEngineTest.fiftyRunsEqualTheSequentialReport -- Time elapsed: 0.074 s <<< FAILURE!
org.opentest4j.AssertionFailedError: branches, run 1 ==> expected: <[BranchSummary[branch=BTB, revenue=97786.72, discounts=988.48, receipts=3028, ...]> but was: <[BranchSummary[branch=BTB, revenue=62104.21, discounts=661.85, receipts=2810, ...]>
```

With `synchronized` restored on `add` and `copy`, all 50 runs match `SequentialReportEngine` with `peakOpenFiles() <= 4`.

## Engine Timing Comparison (`EngineTiming 2000 8`)

Dataset: `rows=180000`, `threads=8`, `cores=24` (1 warm-up run, 5 measured runs):

| Engine | Median (ms) | All 5 runs (ms) | Matches sequential? |
| --- | --- | --- | --- |
| `SequentialReportEngine` | 110 | [93, 97, 110, 110, 118] | `true` |
| `PoolReportEngine` | 25 | [22, 24, 25, 26, 28] | `true` |
| `SharedTotalsReportEngine` | 83 | [78, 80, 83, 90, 94] | `true` |

Peak open files (`SharedTotalsReportEngine` with `Semaphore(4)`): **4**

## Why `PoolReportEngine` is Faster & When to Use Shared Locked Totals

`PoolReportEngine` is faster (25 ms vs 83 ms median) because each file task aggregates rows into its own private `BranchAccumulator` with zero lock contention, and merges the partial accumulators only once per file after `future.get()`. In contrast, `SharedTotalsReportEngine` acquires and releases a per-branch lock on every single transaction row (180,000 lock acquisitions across 3 shared locks) and limits concurrent file reads to 4 via the `Semaphore`. You would still choose a shared, locked total when live progress or partial totals need to be observed by another thread while workers are still running, or when per-task accumulators would use too much memory (for example, millions of distinct keys duplicated across many tasks).
