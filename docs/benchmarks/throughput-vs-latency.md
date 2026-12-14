# Group commit, throughput and latency

On the default Apple M5, forcing the journal after every command produced 262 commands/s in the fixed 4,000-command run. Grouping up to 256 commands per force increased throughput to 63,450 commands/s. Its **batch** P99 was 5.04 ms, compared with 5.90 ms with one force per command. This comparison uses the same seeded input and measures matching, the ledger, and the journal together. [Recorded journal data](https://github.com/seriouslynot/java-trading-system/blob/2ae1ee096a1073740194ef7aa26370f9fcace903/docs/benchmarks/m5-2026-12-10/journal.md)

![Group commit throughput and batch P99 across fixed and steady workloads](journal-group-commit.png)

**The upper panel shows the throughput gain.** As several commands share the same force, measured commands per second climb. Each example includes matching and ledger work plus journal I/O.

**The lower panel shows the cost the throughput chart hides.** The fixed run's group-batch P99 stays near 5 ms at larger batches. In the longer 80,000-command run, it rises from 6.24 ms at batch 256 to 12.03 ms at batch 1,024, even as throughput rises. The chart uses per-batch latency. Queue-inclusive request P99 is measured by the pipeline benchmark. [Measurement guide](README.md)

| Fixed input policy | Commands/s | Batch P99 |
| --- | ---: | ---: |
| Force every record | 262 | 5.90 ms |
| Group 64 | 16,858 | 4.99 ms |
| Group 256 | 63,450 | 5.04 ms |
| Group 1,024 | 210,500 | 5.04 ms |
| Encode-only baseline | 465,461 | In-memory journal |

## How commands get acknowledged

The application's engine thread waits when its queues are empty, then drains the commands already available up to the configured maximum. A small burst can commit as a partial batch. Once the batch has been forced, the queued requests can be completed and read views can be published. A crash before the force discards the uncommitted group in the journal model. [Queue and completion loop](../../app/src/main/java/com/fredlin/trading/app/engine/EngineService.java#L281) · [Recovery verification](../verification.md)

For live operation, choose the settings from the actual arrival rate and the acceptable durable-acknowledgement latency. The clocked [market replay](https://github.com/seriouslynot/market-replay-lab/tree/main/results/itch-shadow-1x) measures another boundary, the Java matching core under Nasdaq-shaped bursts. It answers how far the matcher lags before ledger and journal work enter the path.

The older [Apple M1 results](current/journal.md) and the [historical pipeline](../portfolio/benchmark.md) identify their environments and workload differences.
