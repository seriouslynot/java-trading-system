# Matching engine by market regime

JDK 21.0.2+13-LTS, Mac OS X 15.7.5, aarch64, 8 logical processors.

Seed 1. Two warmup rounds and eleven timed rounds per regime. Each run starts with an empty book and consumes order, trade, and sequence results. Latency is measured in a separate pass, sampling every 32nd command. The dispatch-only baseline is reported without subtraction. Values are medians across runs.

| Regime | Steps | Commands | Commands/s | Mean ns/command | Dispatch ns/command | P50 ns | P99 ns | P99.9 ns |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| STATIC | 300000 | 593310 | 4219091 | 237.0 | 5.1 | 166 | 1042 | 4000 |
| NORMAL | 300000 | 593310 | 3606644 | 277.3 | 5.2 | 167 | 2125 | 5875 |
| LARGE_SWING | 300000 | 593310 | 3922376 | 254.9 | 5.5 | 166 | 1209 | 4000 |
| FLASH_CRASH_40 | 300000 | 593310 | 3830577 | 261.1 | 5.4 | 167 | 1250 | 3750 |
| FLASH_CRASH_60 | 300000 | 593310 | 3600419 | 277.7 | 5.1 | 167 | 2375 | 6541 |

Consumed result checksum: 479713519464
