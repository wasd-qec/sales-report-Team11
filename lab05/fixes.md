CPU: Intel(R) Core(TM) Ultra 9 275HX, 24 cores (24 logical processors), JDK 25.0.5

# Lab-05 Tasks 2 & 3: Fixing Lost Updates

## Task 2: `synchronized`

### Baseline (`SynchronizedRunningTotals` with `synchronized (this)`)
- `LostUpdateExperiment sync 20 8 50`: `0 wrong, 0 hangs, lowest rows 4500 of 4500` (expected: `rows=4500`, `revenue=47043.42`).

### Experiment 1: Wrong Lock (`synchronized (new Object())`)
- **Result**: `20 wrong, 0 hangs, lowest rows 1413 of 4500`.
- **Reason**: `new Object()` allocates a brand-new monitor object on every `add()` call, so concurrent threads acquire different locks and never exclude one another from reading and overwriting the shared fields.

### Experiment 2: `volatile` without a lock (`volatile long rows`, `volatile BigDecimal revenue`)
- **Result**: `20 wrong, 0 hangs, lowest rows 2523 of 4500`.
- **Reason**: `volatile` only guarantees visibility of individual reads and writes, not atomicity of compound read-modify-write operations like `rows++` or `revenue = revenue.add(r)`, so threads still interleave and overwrite each other's updates.

### Why `t.revenue()` is computed before the `synchronized` block
`t.revenue()` reads only the immutable `SaleTransaction` parameter and does not touch any shared fields, so computing it outside the critical section shortens the time a thread holds the lock and reduces contention.


## Task 3: Atomics and `ConcurrentHashMap.merge`

### Race with `ConcurrentHashMap` `getOrDefault` + `put`
- **Result** (`LostUpdateExperiment atomic 20 8 50` before `merge`): `19 wrong, 0 hangs` (even though `rows=4500` and `revenue=47043.42` were right):
  - Observed `byCategory`: `{Beverages=4189.53, Electronics=13396.42, Grocery=6499.88, Household=5342.84, Personal Care=9411.90, Stationery=3021.50}`
  - Expected `byCategory`: `{Beverages=4318.67, Electronics=14656.23, Grocery=9010.30, Household=5449.62, Personal Care=10020.18, Stationery=3588.42}`
- **Why it happens**: Each individual `getOrDefault` and `put` call on `ConcurrentHashMap` is thread-safe, but together they form a non-atomic check-then-act / read-modify-write sequence: two threads can read the same `old` value for a category, add their own `r`, and one thread's `put` overwrites the other's update. Replacing them with `byCategory.merge(t.category(), r, BigDecimal::add)` performs the read-add-write atomically per key.

### Fixed (`AtomicRunningTotals` with `byCategory.merge`)
- `LostUpdateExperiment atomic 20 8 50`: `0 wrong, 0 hangs, lowest rows 4500 of 4500`.
- `RunningTotalsTest` (`mvn -q test`): both `synchronizedTotalsAreAlwaysRight` and `atomicTotalsAreAlwaysRight` (50 runs each, 8 threads) passed with 0 failures.

### Timing Comparison (`TotalsTiming 2000`)
CPU: Intel(R) Core(TM) Ultra 9 275HX, 24 cores (24 logical processors), JDK 25.0.5 — `rows=179977`

| Implementation | Threads | Median (ms) | All 5 runs (ms) |
| --- | --- | --- | --- |
| `sync` | 1 | 13 | [11, 12, 13, 15, 16] |
| `sync` | 2 | 27 | [22, 24, 27, 29, 35] |
| `sync` | 4 | 28 | [28, 28, 28, 29, 29] |
| `sync` | 8 | 28 | [27, 28, 28, 28, 30] |
| `atomic` | 1 | 16 | [13, 15, 16, 16, 19] |
| `atomic` | 2 | 22 | [22, 22, 22, 22, 24] |
| `atomic` | 4 | 36 | [33, 35, 36, 36, 40] |
| `atomic` | 8 | 49 | [45, 48, 49, 50, 52] |

### Do more threads make these totals faster?
No, more threads make both implementations slower here because every single transaction updates the exact same few shared fields (`rows`, `revenue`, and 6 category keys), creating heavy **contention**. With `synchronized`, threads block waiting to acquire the single monitor lock and pay context-switch/synchronization overhead; with atomics, threads execute compare-and-swap loops (`AtomicReference.accumulateAndGet`) and bounce cache lines across cores, causing repeated CAS retries under high contention.
