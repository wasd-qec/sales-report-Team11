CPU: Intel(R) Core(TM) Ultra 9 275HX, 24 cores (24 logical processors), JDK 25.0.5

# Lab-05 Task 1: Lost Update Experiment

## Run Results

| Threads | Rows per file | Wrong runs / 20 | Lowest rows seen | Expected rows |
| --- | --- | --- | --- | --- |
| 1 | 50 | 0 | 4500 | 4500 |
| 2 | 50 | 20 | 3592 | 4500 |
| 8 | 50 | 20 | 2265 | 4500 |
| 8 | 500 | 20 | 10949 | 44987 |

## Interleaving Timeline for `rows++`

| T1 | T2 |
| --- | --- |
| reads `rows` = 41 | |
| | reads `rows` = 41 |
| adds 1 (42), writes `rows` = 42 | |
| | adds 1 (42), writes `rows` = 42 |

Two `add` calls executed, yet `rows` increased from 41 to 42 instead of 43 because T2 overwrote T1's update.

## Explanation

With one thread, every `add` call runs sequentially in a single stream, so each read-modify-write and check-then-act finishes completely before the next transaction begins. With more threads running concurrently on separate cores, more read-modify-write steps overlap in time without synchronization, causing more threads to read stale values and overwrite each other's updates.
