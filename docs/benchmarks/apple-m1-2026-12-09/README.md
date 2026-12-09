# Apple M1 benchmarks, December 9, 2026

Revision `a8cf834b35047cc1f771d87a7342c91be9c3b483` ran on Apple M1 with 8 GB RAM, macOS 15.7.5, Temurin 21.0.2+13-LTS, and Gradle 9.9.1. The 144 core tests and 17 app tests passed. The process restart drill recovered all 64 acknowledged orders, detected all 64 retries as duplicates, and reported zero reconciliation anomalies. [Recovery result](crash-recovery.json)

| Benchmark | Throughput | P99 |
| --- | ---: | ---: |
| In-memory matching, five regimes | 3.60–4.22 million commands/s | 1.04–2.38 µs per sampled command |
| Matched journal workload, force every record | 260 commands/s | 5.98 ms per batch of one |
| Matched journal workload, `GROUP 256` | 53,305 commands/s | 5.04 ms per batch |
| In-process pipeline, `GROUP 256`, 512 workers | 48,971 completed commands/s | 22.61 ms per command |

Pipeline throughput includes successful commands and business rejections. Under `GROUP 256`, 388,451 of 490,921 measured commands succeeded over 10.025 seconds. [Matching report](regime.md) · [Journal report](journal.md) · [Pipeline report](pipeline.md)

The [multicore capacity follow-up](capacity.md) measures independent books, GC tuning, and larger durable batches on the same 8 GB M1. [Raw capacity results](capacity.csv)

## Local HTTP

The Node.js 25.9.0 client used HTTP keep-alive against a fresh localhost Boot JAR with default protection and group commit. It rotated one-share limit orders at a fixed price across 20 seeded accounts, with 10 sellers and 10 buyers. The client warmed up for five seconds, then measured each load level for 10 seconds. RTT percentiles cover successful responses from dispatch to receipt, including local HTTP, queueing, matching, and journal acknowledgement.

| Offered orders/s | Sent | Successful | Rate-limited | Successful RTT P50 | Successful RTT P99 | Successful RTT P99.9 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 800 | 8,000 | 8,000 | 0 | 6.142 ms | 12.521 ms | 64.805 ms |
| 2,000 | 20,000 | 10,498 | 9,502 | 6.574 ms | 11.876 ms | 22.928 ms |

Both phases had zero business rejections, client drops, or timeouts. Reconciliation reported zero anomalies. The service defaults to 1,000 orders/s with a 500-order burst. [Raw HTTP results](http.jsonl) · [HTTP client](http-bench.mjs)

## Reproduce

From the repository root with JDK 21 on `PATH`:

```sh
./gradlew --no-daemon clean check :app:bootJar
./gradlew --no-daemon :engine-core:regimeBench :engine-core:journalBench \
  :app:pipelineBench -PpipelineWarmupSeconds=3 -PpipelineMeasureSeconds=10
python3 scripts/crash-recovery.py
trial_dir=$(mktemp -d)
java -jar app/build/libs/app-0.1.0-SNAPSHOT.jar \
  --server.address=127.0.0.1 --server.port=18128 \
  --trading.journal-path="$trial_dir/journal.log"
```

After the service starts, run `node docs/benchmarks/apple-m1-2026-12-09/http-bench.mjs 18128` in a second terminal.

The December Apple M5 entry in the [verification report](../../verification.md) reports the 161-test regression run. The checked-in November performance tables date to the [Apple M1 verification run](https://github.com/seriouslynot/java-trading-system/commit/672fd7653078bb5d64e591506f7550cce4b55b4e).
