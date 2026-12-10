# Matching engine by market regime

JDK 21.0.2+13-LTS, Mac OS X 27.0, aarch64, 10 logical processors.

Seed 1. Two warmup rounds and eleven timed rounds per regime. Each run starts with an empty book and consumes order, trade, and sequence results. Latency is measured in a separate pass, sampling every 32nd command. The dispatch-only baseline is reported without subtraction. Values are medians across runs.

| Regime | Steps | Commands | Commands/s | Mean ns/command | Dispatch ns/command | P50 ns | P99 ns | P99.9 ns |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| STATIC | 300000 | 593310 | 7381926 | 135.5 | 3.7 | 125 | 500 | 750 |
| NORMAL | 300000 | 593310 | 7735942 | 129.3 | 3.7 | 125 | 541 | 833 |
| LARGE_SWING | 300000 | 593310 | 7687458 | 130.1 | 3.7 | 125 | 542 | 958 |
| FLASH_CRASH_40 | 300000 | 593310 | 6864865 | 145.7 | 3.7 | 125 | 542 | 834 |
| FLASH_CRASH_60 | 300000 | 593310 | 6949211 | 143.9 | 3.6 | 125 | 542 | 833 |

Consumed result checksum: 479713519464
