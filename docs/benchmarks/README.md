# Trading-system benchmark guide

Start from the path whose latency you care about. The current reference machine for comparisons is an Apple M5 with 16 GiB of memory. The [latest engine benchmark bundle](https://github.com/seriouslynot/java-trading-system/blob/2ae1ee096a1073740194ef7aa26370f9fcace903/docs/benchmarks/m5-2026-12-10/README.md) records its exact environment and source revision. The archived [current reports](current) and [historical in-process workload](../portfolio/benchmark.md) used an Apple M1.

| Question | Benchmark | Look at |
| --- | --- | --- |
| What can the order book do in isolation? | `regimeBench` | Individual matching calls across generated market regimes. |
| What does recording trades durably cost? | `journalBench` | Matching and ledger commands, journal force frequency, and batch latency. |
| How long does a request spend waiting for the engine? | `pipelineBench` | Queue-inclusive in-process latency and successful or rejected business outcomes. |
| What does durability cost on ITCH-derived orders? | [Funded AAPL replay](https://github.com/seriouslynot/market-replay-lab/tree/main/results/itch-ledger-aapl) | Force frequency and end-to-end replay time for a fixed command suffix, plus process recovery. |
| What changes under real arrival patterns? | [Market Replay Lab](https://github.com/seriouslynot/market-replay-lab/tree/main/results) | Nasdaq source-time bursts, backlog and matching lag, plus a separately scoped HTTP check. |

The engine's throughput drops when every command must wait for its own journal force. Batching increases durable commands per second by sharing that force across commands. A request still completes after its own batch is forced, so read the batch and queue latency columns alongside throughput. The [group-commit chart](throughput-vs-latency.md) shows these trends from one input set.

The [verification report](../verification.md) covers crash recovery and reconciliation. Reproduction commands and journal flags are in the [local reference](../local-run.md#verification-and-benchmarks).
