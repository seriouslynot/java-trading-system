# Apple M5 full-speed benchmark

December 10, 2026. Apple M5, 16 GB RAM, macOS 27.0, Temurin 21.0.2 and Gradle 9.9.1. Tested revision `9a1ae85`. The M1 columns come from the recorded Apple M1 results published in `672fd76` with macOS 15.7.5 and the same JDK release and benchmark programs. The OS, hardware and application revisions differ between runs.

| Path and workload | M1 commands/s | M5 commands/s | M1 P99 | M5 P99 |
| --- | ---: | ---: | ---: | ---: |
| Standalone matching, normal regime | 3,516,566 | 7,735,942 | 2.708 µs | 0.541 µs |
| Fixed 4,000-command journal run, force every record | 258 | 262 | 5.158 ms | 5.899 ms |
| Fixed 4,000-command journal run, GROUP 256 | 50,032 | 63,450 | 6.055 ms | 5.042 ms |
| Fixed 4,000-command journal run, GROUP 1024 | 190,082 | 210,500 | 6.023 ms | 5.037 ms |
| 512-worker pipeline, GROUP 256 | 48,025 | 59,298 | 19.749 ms | 15.411 ms |
| 512-worker pipeline, GROUP 1024 | 46,426 | 73,210 | 25.742 ms | 12.548 ms |
| 512-worker pipeline, OS_DEFAULT | 207,221 | 228,478 | 11.585 ms | 6.351 ms |

The matching benchmark samples individual matching calls. The journal reports batch latency. The pipeline reports admitted request latency including queue time, and counts successes and business rejections in throughput. Each M5 pipeline variant used 3 seconds of warmup and 10 seconds of measurement, with zero unadmitted requests, timeouts and reconciliation differences. The fastest forced-journal pipeline setting in this run was GROUP 1024, with 580,128 successes and 152,370 business rejections over 10.005 seconds. OS_DEFAULT relies on operating-system write buffering.

The full-speed pipeline calls EngineService directly with rate limiting and the queue capacity check disabled. The separate [controlled HTTP baseline](https://github.com/seriouslynot/market-replay-lab/tree/main/results/local-validation) covers 120 requests/s with the normal HTTP and admission path enabled.

## Reproduce

```sh
./gradlew --no-parallel :engine-core:regimeBench :engine-core:journalBench :app:pipelineBench
```

M5 outputs [matching](regime.md), [journal](journal.md), and [pipeline](pipeline.md). M1 outputs [matching](../current/regime.md), [journal](../current/journal.md), and [pipeline](../current/pipeline.md).
