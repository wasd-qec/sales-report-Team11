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
