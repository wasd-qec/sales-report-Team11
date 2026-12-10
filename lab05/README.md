# Lab-05: Threads Communication and Synchronization

## 1. Files Produced

| Path | Task | Purpose |
| --- | --- | --- |
| `src/main/java/edu/itc/salesreport/engine/MonthFiles.java` | Setup | Helper listing sorted monthly CSV files and extracting branch codes |
| `src/main/java/edu/itc/salesreport/engine/ReportAssembler.java` | Setup | Assembles branch totals and anomaly checks into a `MonthlyReport` |
| `src/main/java/edu/itc/salesreport/engine/ReportEngine.java` | Setup (fallback) | Interface defining `MonthlyReport generate(YearMonth, Path)` |
| `src/main/java/edu/itc/salesreport/engine/BranchAccumulator.java` | Setup (fallback) | Non-thread-safe per-branch aggregator |
| `src/main/java/edu/itc/salesreport/engine/SequentialReportEngine.java` | Setup (fallback) | Single-threaded baseline engine oracle |
| `src/main/java/edu/itc/salesreport/engine/PoolReportEngine.java` | Setup (fallback) | Thread-pool engine with isolated per-file accumulators |
| `src/main/java/edu/itc/salesreport/ingest/SalesDataGenerator.java` | Setup (fallback) | Deterministic seeded CSV data generator |
| `src/main/java/edu/itc/salesreport/engine/RunningTotals.java` | Task 1 | Shared chain-totals interface updated concurrently by workers |
| `src/main/java/edu/itc/salesreport/engine/UnsafeRunningTotals.java` | Task 1 | Intentionally unguarded totals demonstrating lost updates |
| `src/main/java/edu/itc/salesreport/engine/LostUpdateExperiment.java` | Tasks 1–3 | Multi-threaded harness counting wrong runs vs 1-thread baseline |
| `src/main/java/edu/itc/salesreport/engine/SynchronizedRunningTotals.java` | Task 2 | Thread-safe totals guarded by `synchronized (this)` |
| `src/main/java/edu/itc/salesreport/engine/AtomicRunningTotals.java` | Task 3 | Lock-free totals using `LongAdder`, `AtomicReference`, and `ConcurrentHashMap.merge` |
| `src/main/java/edu/itc/salesreport/engine/TotalsTiming.java` | Task 3 | Benchmark timing `sync` vs `atomic` across 1, 2, 4, and 8 threads |
| `src/main/java/edu/itc/salesreport/engine/SharedBranchTotals.java` | Task 4 | Synchronized wrapper guarding `BranchAccumulator` |
| `src/main/java/edu/itc/salesreport/engine/SharedTotalsReportEngine.java` | Task 4 | Concurrent engine using shared totals, `CountDownLatch`, and `Semaphore` |
| `src/main/java/edu/itc/salesreport/engine/EngineTiming.java` | Task 4 | Benchmark comparing `SequentialReportEngine`, `PoolReportEngine`, and `SharedTotalsReportEngine` |
| `src/main/java/edu/itc/salesreport/engine/BranchLedger.java` | Task 5 | Synchronized per-branch ledger for revenue corrections |
| `src/main/java/edu/itc/salesreport/engine/RevenueCorrections.java` | Task 5 | Broken (`moveBroken`) and globally ordered (`move`) ledger transfer methods |
| `src/main/java/edu/itc/salesreport/engine/DeadlockDemo.java` | Task 5 | CLI reproducing deadlock (`broken`) and ordered completion (`fixed`) |
| `src/test/java/edu/itc/salesreport/engine/RunningTotalsTest.java` | Tasks 2–3 | 50-run concurrency tests for `sync` and `atomic` totals |
| `src/test/java/edu/itc/salesreport/engine/SharedTotalsReportEngineTest.java` | Task 4 | 50-run stress test against `SequentialReportEngine` and peak open files check |
| `src/test/java/edu/itc/salesreport/engine/RevenueCorrectionsTest.java` | Task 5 | Timeout-guarded concurrency test proving `move` does not deadlock |
| `lab05/lost-update.md` | Task 1 | CPU line, 4-run lost-update table, `T1 \| T2` timeline, and explanation |
| `lab05/fixes.md` | Tasks 2–3 | Wrong-lock, `volatile`, `getOrDefault`+`put` findings, and `TotalsTiming` results |
| `lab05/engine.md` | Task 4 | Unsynchronized stress-test failure, `EngineTiming` results, and sharing analysis |
| `lab05/deadlock-dump.txt` | Task 5 | Captured `jcmd <pid> Thread.print` deadlock thread dump |
| `lab05/deadlock.md` | Task 5 | Deadlock excerpt, thread/lock analysis, and global-order fix |
| `lab05/guarded-by.md` | Task 5 | Guard documentation table for every shared changing field in Lab-05 |
| `lab05/README.md` | Task 5 | Lab-05 deliverable index, reused inputs, and change log |
| `src/main/java/edu/itc/salesreport/engine/BoundedBuffer.java` | Challenge | Generic bounded blocking queue built with `synchronized`, `wait`, and `notifyAll` |
| `src/main/java/edu/itc/salesreport/engine/ConditionBuffer.java` | Challenge | Generic bounded blocking queue built with `ReentrantLock` and two `Condition`s |
| `src/main/java/edu/itc/salesreport/engine/ProducerConsumerReportEngine.java` | Challenge | Producer-consumer `ReportEngine` using `BoundedBuffer` and poison pills |
| `src/test/java/edu/itc/salesreport/engine/BoundedBufferTest.java` | Challenge | 10x repeated multi-producer/consumer tests for both queues and engine parity check |
| `lab05/challenge.md` | Challenge | Answers to `while` vs `if`, `notifyAll` vs `notify`, and `Condition.signal` |

---

## 2. Inputs Reused from Earlier Labs

- **Domain records & CSV parser** (`SaleTransaction`, `BranchSummary`, `MonthlyReport`, `ProductTotal`, `PaymentMethod`, `CsvTransactionParser`, `TransactionParser`, `InvalidRowException`): reused unchanged from `lab-03` / `lab-02-final`.
- **Lab-04 classes & generator** (`ReportEngine`, `BranchAccumulator`, `SequentialReportEngine`, `PoolReportEngine`, and Lab-04/05 `SalesDataGenerator`): copied from the Lab-05 fallback kit in `Note/instruct5.html`.
- **Lab-05 support classes** (`MonthFiles`, `ReportAssembler`): copied from the Lab-05 kit.

---

## 3. Change Log

| Date | Who | What Changed |
| --- | --- | --- |
| 2026-12-10 | Team 11 | **Setup**: Switched to branch `lab-05`, updated `pom.xml` to `0.5.0-SNAPSHOT`, added fallback Lab-04 engine/generator classes and Lab-05 support classes (`0a11e3b`). |
| 2026-12-10 | Team 11 | **Task 1**: Implemented `RunningTotals`, `UnsafeRunningTotals`, and `LostUpdateExperiment`; recorded 4 runs and `rows++` interleaving in `lab05/lost-update.md` (`bb0e36e`). |
| 2026-12-10 | Team 11 | **Task 2**: Implemented `SynchronizedRunningTotals` and `RunningTotalsTest`; verified wrong-lock and `volatile` failure experiments in `lab05/fixes.md` (`568f2d6`). |
| 2026-12-10 | Team 11 | **Task 3**: Implemented `AtomicRunningTotals` and `TotalsTiming`; demonstrated `ConcurrentHashMap` `getOrDefault`+`put` race, fixed with `merge`, and analyzed contention (`6cf6e5f`). |
| 2026-12-10 | Team 11 | **Task 4**: Implemented `SharedBranchTotals`, `SharedTotalsReportEngine` (`CountDownLatch` + `Semaphore`), `SharedTotalsReportEngineTest`, and `EngineTiming`; verified 50 runs (`peakOpenFiles = 4`) and documented `lab05/engine.md` (`12e1c59`). |
| 2026-12-10 | Team 11 | **Task 5**: Implemented `BranchLedger`, `RevenueCorrections`, `DeadlockDemo`, and `RevenueCorrectionsTest`; captured `jcmd` deadlock dump, fixed with global branch-code lock ordering, and wrote `deadlock.md`, `guarded-by.md`, and `README.md` (`ee5e45e`). |
| 2026-12-10 | Team 11 | **Challenge**: Implemented `BoundedBuffer`, `ConditionBuffer`, `ProducerConsumerReportEngine`, `BoundedBufferTest`, and `lab05/challenge.md`; updated `guarded-by.md` and `README.md`. |

---

## 4. Verification Commands

```bash
mvn -q verify
java -cp target/classes edu.itc.salesreport.engine.LostUpdateExperiment sync 20 8 50
java -cp target/classes edu.itc.salesreport.engine.LostUpdateExperiment atomic 20 8 50
java -cp target/classes edu.itc.salesreport.engine.DeadlockDemo fixed
```
