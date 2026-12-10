# Lab-05 Challenge: BoundedBuffer & ConditionBuffer

## 1. Test & Integration Summary

- `BoundedBufferTest.everyItemArrivesExactlyOnce` passed 10/10 repeated runs (4 producers, 4 consumers, 25,000 items/producer, capacity 16).
- `BoundedBufferTest.conditionBufferEveryItemArrivesExactlyOnce` passed 10/10 repeated runs under the same load using `ConditionBuffer`.
- `BoundedBufferTest.producerConsumerEngineMatchesSequential` confirmed `ProducerConsumerReportEngine` backed by `BoundedBuffer` and poison pills produces the exact same `MonthlyReport` as `SequentialReportEngine`.

## 2. Concurrency Design Questions

### Why `while` and not `if` around `wait()` / `await()`?
Between the moment a waiting thread is notified and the moment it actually re-acquires the lock, another thread may have already slipped in and filled or emptied the buffer again, or the JVM may issue a spurious wakeup without any notification at all. A `while` loop re-checks the guard condition after waking up so the thread never reads from an empty deque or writes past capacity.

### Why `notifyAll()` and not `notify()` in `BoundedBuffer`?
Because `BoundedBuffer` uses a single intrinsic monitor (`this`), both producers waiting on full capacity and consumers waiting on empty buffers sit in the exact same wait set. Calling `notify()` wakes only one arbitrary thread, which could be a consumer waking another consumer (or a producer waking another producer) that immediately goes back to sleep, leaving the opposite kind of thread asleep forever and deadlocking all participants; `notifyAll()` guarantees that every waiting thread gets a chance to re-check its condition.

### Why is `signal()` enough in `ConditionBuffer`?
`ConditionBuffer` separates waiting threads into two distinct `Condition` wait sets tied to `ReentrantLock`: `notFull` contains only blocked producers and `notEmpty` contains only blocked consumers. When `put()` adds an item, calling `notEmpty.signal()` is guaranteed to wake a waiting consumer (never another producer), and when `take()` removes an item, `notFull.signal()` is guaranteed to wake a waiting producer (never another consumer).
