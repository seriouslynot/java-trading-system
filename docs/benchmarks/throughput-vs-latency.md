# Group commit: throughput vs latency

The matching core's throughput is set by how the write-ahead journal reaches disk, not by how fast matching is. Matching one order costs about 4 µs of CPU; one durable fsync costs about 4 ms — roughly a thousand times more. Group commit raises throughput by spreading a single fsync over a batch of commands, at the cost of per-command latency and a crash window. This page records the trade-off and how to size the batch for a real trading day rather than for a maximum-speed replay.

## The numbers

Historical Apple M1 measurements from the [journal benchmark](current/journal.md). See the [December 10 M5 rerun](m5-2026-12-10/README.md) for a side-by-side comparison.

| Policy | Batch | Commands/s | Mean µs/cmd | Batch P99 µs |
|---|---:|---:|---:|---:|
| EVERY_RECORD | 1 | 258 | 3,874 | 5,158 |
| GROUP | 8 | 2,059 | 486 | 5,049 |
| GROUP | 64 | 13,515 | 74 | 6,100 |
| GROUP | 256 | 50,032 | 20 | 6,055 |
| GROUP | 1024 | 190,082 | 5.3 | 6,023 |
| ENCODE_ONLY (no force) | 1 | 221,474 | 4.5 | — |

`ENCODE_ONLY` is the CPU ceiling: matching plus encoding with no fsync. `GROUP` at batch 1024 nearly reaches it. `EVERY_RECORD` is the durability floor: one fsync per command. (`OS_DEFAULT`, write but never fsync, is fastest at about 281K commands/s but offers no crash durability, so it is not a valid safe comparison.)

## Why it works

`FileJournal` has three policies. `EVERY_RECORD` calls `force()` after every append, so each command pays one fsync. `GROUP` buffers appends in memory (`pending`) and calls `force()` once per `flush()`, so one fsync covers the whole batch. The fsync cost is roughly fixed; amortizing it over N commands produces the roughly 194× (batch 256) to 737× (batch 1024) throughput increase.

## The costs

1. **Latency floor.** A command that must be durably acknowledged still waits for its batch's fsync (~4 ms). Group commit raises throughput, not single-command latency; only a faster disk or a weaker durability guarantee lowers the floor.

2. **Tail latency.** Batch P99 grows with batch size (about 5 ms at batch 1 to 18 ms at steady batch 1024). Latency is set by when the batch fills and how long the fsync takes, not by the command's own cost.

3. **Crash window.** Unflushed appends live only in memory. A crash before `flush()` loses the whole pending batch; `close()` deliberately discards it ("Never turn an uncommitted group into a committed one"). An order may only be acknowledged after its batch has been forced.

4. **Low-load behaviour.** A slow arrival rate fills a batch slowly. Bounding latency then needs a flush timeout, which breaks amortization.

5. **Complexity.** The pending buffer, flush timing, tail repair (`repairTail`) and crash cases all add state that must be tested.

## Sizing for a day, not for a year

A maximum-speed benchmark answers one question: how quickly can a fixed amount of history be drained — for example, how many wall-clock seconds it takes to replay a year at the largest batch. That number is a ceiling, not an operating target.

A real market does not run at maximum speed. It runs at calendar pace with a strong intraday rhythm: a sharp burst at the open, a quiet middle, and a burst into the close. The operating requirement is not to replay a year as fast as possible; it is to keep up with the worst minute of a real day while holding each order's durable acknowledgement under a latency budget. The Nasdaq opening peak that the [market replay lab](https://github.com/seriouslynot/market-replay-lab) profiles is the concrete shape of that worst burst: 75,925 visible book updates in a single second across the 1,000-symbol cohort.

Batch size and flush policy should therefore be chosen from:

- the **peak** arrival rate (the open), not the average rate;
- the per-acknowledgement latency SLO;
- the disk's measured fsync cost.

The benchmarks exist to confirm headroom at the peak (no growing backlog, bounded per-book lag) and to expose the latency tail at that operating point. The one-second market-replay-lab result covers in-memory visible book updates for a selected historical window. Its clocked stock acceptance runs selected market-derived synthetic scenarios through this application's HTTP, ledger and journal path. Establishing end-to-end capacity at the raw feed peak requires a separate load run.
