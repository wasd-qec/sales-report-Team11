# Lab-05 Task 5: Shared State Guard Inventory

| Class | Field | Guard | Why |
| --- | --- | --- | --- |
| `UnsafeRunningTotals` | `rows`, `revenue`, `byCategory` | None (unguarded, broken on purpose) | Demonstrates lost updates when multiple threads mutate shared fields concurrently |
| `SynchronizedRunningTotals` | `rows`, `revenue`, `byCategory` | Intrinsic lock of `this` (`synchronized`) | All three totals change together atomically in `add()` and are read consistently in synchronized getters |
| `AtomicRunningTotals` | `rows` | `LongAdder` (lock-free striped cells) | Counter incremented by every row with reduced contention |
| `AtomicRunningTotals` | `revenue` | `AtomicReference` (`accumulateAndGet`) | Atomic CAS updates of immutable `BigDecimal` values without a lock |
| `AtomicRunningTotals` | `byCategory` | `ConcurrentHashMap` (`merge`) | Atomic per-key read-add-write update without `getOrDefault` + `put` check-then-act races |
| `SharedBranchTotals` | `acc` | Intrinsic lock of `this` (`synchronized` on `add` and `copy`) | `BranchAccumulator` is not thread-safe, so all mutations and defensive copies must hold the same lock |
| `SharedTotalsReportEngine` | `openFiles` | `Semaphore` (`acquire` / `release` in `finally`) | Caps concurrent file reads at `maxOpenFiles` permits (4) across worker threads |
| `SharedTotalsReportEngine` | `open` | `AtomicInteger` (`incrementAndGet` / `decrementAndGet`) | Thread-safe count of currently open files updated by workers inside semaphore permits |
| `SharedTotalsReportEngine` | `peakOpen` | `AtomicInteger` (`accumulateAndGet(..., Math::max)`) | Lock-free CAS maximum tracking highest concurrent open file count |
| `SharedTotalsReportEngine` | `branches` (per-run) | `ConcurrentHashMap` (`computeIfAbsent`) | Thread-safe lazy creation of one `SharedBranchTotals` instance per branch |
| `SharedTotalsReportEngine` | `invalidRows` (per-run) | `ConcurrentLinkedQueue` | Lock-free thread-safe queue collecting parse/read error lines from all worker tasks |
| `SharedTotalsReportEngine` | `done` (per-run) | `CountDownLatch` (`countDown` in `finally`, `await` with timeout) | Signals main thread once all file tasks finish before copying branch totals |
| `BranchLedger` | `revenue` | Intrinsic lock of `this` (plus global branch-code lock order in `RevenueCorrections.move`) | Protects single-ledger balance updates and prevents deadlocks during two-ledger transfers |

| `BoundedBuffer` | `items` | Intrinsic lock of `this` (`synchronized`, `wait`/`notifyAll`) | `ArrayDeque` is not thread-safe; lock protects size/contents and coordinates full/empty wait conditions |
| `ConditionBuffer` | `items` | `ReentrantLock lock` with `notFull` / `notEmpty` `Condition`s | Lock guards deque mutations while separate condition queues signal producers and consumers without wasted wakeups |
| `ProducerConsumerReportEngine` | `buffer`, `invalidRows` (per-run) | `BoundedBuffer` internal lock / `ConcurrentLinkedQueue` (consumer maps thread-confined) | Safely passes parsed items and poison pills from producer to consumers while keeping per-consumer accumulators unshared until `join()` |
