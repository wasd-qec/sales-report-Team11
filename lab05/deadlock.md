# Lab-05 Task 5: Deadlock Thread Dump Analysis & Fix

## Thread Dump Excerpt (`lab05/deadlock-dump.txt`, PID 27072)

```plaintext
Found one Java-level deadlock:
=============================
"clerk-PNH-to-REP":
  waiting to lock monitor 0x00000204070fef30 (object 0x000000062802a728, a edu.itc.salesreport.engine.BranchLedger),
  which is held by "clerk-REP-to-PNH"

"clerk-REP-to-PNH":
  waiting to lock monitor 0x00000204070ff4e0 (object 0x0000000628420678, a edu.itc.salesreport.engine.BranchLedger),
  which is held by "clerk-PNH-to-REP"

Java stack information for the threads listed above:
===================================================
"clerk-PNH-to-REP":
	at edu.itc.salesreport.engine.RevenueCorrections.moveBroken(RevenueCorrections.java:16)
	- waiting to lock <0x000000062802a728> (a edu.itc.salesreport.engine.BranchLedger)
	- locked <0x0000000628420678> (a edu.itc.salesreport.engine.BranchLedger)
	at edu.itc.salesreport.engine.DeadlockDemo.lambda$main$0(DeadlockDemo.java:19)

"clerk-REP-to-PNH":
	at edu.itc.salesreport.engine.RevenueCorrections.moveBroken(RevenueCorrections.java:16)
	- waiting to lock <0x0000000628420678> (a edu.itc.salesreport.engine.BranchLedger)
	- locked <0x000000062802a728> (a edu.itc.salesreport.engine.BranchLedger)
	at edu.itc.salesreport.engine.DeadlockDemo.lambda$main$1(DeadlockDemo.java:28)
```

## Lock Ownership Breakdown

| Thread | State | Lock Held | Lock Waited For | Source Location |
| --- | --- | --- | --- | --- |
| `clerk-PNH-to-REP` | `BLOCKED (on object monitor)` | `<0x0000000628420678>` (`BranchLedger` for `PNH`) | `<0x000000062802a728>` (`BranchLedger` for `REP`, held by `clerk-REP-to-PNH`) | `RevenueCorrections.java:16` (`moveBroken`) |
| `clerk-REP-to-PNH` | `BLOCKED (on object monitor)` | `<0x000000062802a728>` (`BranchLedger` for `REP`) | `<0x0000000628420678>` (`BranchLedger` for `PNH`, held by `clerk-PNH-to-REP`) | `RevenueCorrections.java:16` (`moveBroken`) |

## How the Fix Works

In `RevenueCorrections.moveBroken`, each thread acquires `from` first and `to` second, so opposite transfers (`PNH -> REP` and `REP -> PNH`) acquire the same two `BranchLedger` locks in opposite orders and form a circular wait. `RevenueCorrections.move` breaks the circular-wait condition by imposing one global lock order using `from.branch().compareTo(to.branch())`: every thread always locks the alphabetically smaller branch code (`PNH`) before the larger branch code (`REP`). Running `DeadlockDemo fixed` completes with `done: PNH 1000.00, REP 1000.00, sum 2000.00`, and `RevenueCorrectionsTest` passes under a 10-second timeout.
