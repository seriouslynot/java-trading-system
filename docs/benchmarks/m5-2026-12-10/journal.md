# Trading core by journal policy

JDK 21.0.2+13-LTS, Mac OS X 27.0, aarch64, 10 logical processors.

Seed 1, roughly 80% place and 20% cancel attempts, 20 seeded accounts. The matched policies use the same 4,000-command prefix. The 80,000-command GROUP runs are separate steady-workload measurements. Every policy gets 512 warmup commands on a separate fresh journal, then three timed runs. Encode-only uses the same ledger and matching code with an in-memory text journal. Batch and force columns report medians of the three run-level percentiles.

| Workload | Policy | Commands | Batch | Commands/s | Mean µs/command | Batch P50 µs | Batch P99 µs | Force P50 µs | Force P99 µs |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Matched | ENCODE_ONLY | 4000 | 1 | 465461 | 2.15 | 1.75 | 6.96 | — | — |
| Matched | EVERY_RECORD | 4000 | 1 | 262 | 3810.99 | 3965.63 | 5899.21 | 3861.67 | 5731.21 |
| Matched | GROUP | 4000 | 1 | 262 | 3811.53 | 3981.79 | 4975.58 | 3898.83 | 4865.25 |
| Matched | GROUP | 4000 | 8 | 2100 | 476.23 | 3978.75 | 4797.21 | 3847.42 | 4514.46 |
| Matched | GROUP | 4000 | 64 | 16858 | 59.32 | 3984.71 | 4988.92 | 3677.46 | 4501.29 |
| Matched | GROUP | 4000 | 256 | 63450 | 15.76 | 3968.00 | 5042.17 | 3513.08 | 4501.21 |
| Matched | GROUP | 4000 | 1024 | 210500 | 4.75 | 4863.92 | 5037.33 | 3805.63 | 4064.04 |
| Matched | OS_DEFAULT | 4000 | 1 | 318671 | 3.14 | 2.58 | 7.96 | — | — |
| Steady | GROUP | 80000 | 64 | 16113 | 62.06 | 3995.42 | 6026.38 | 3705.46 | 5602.63 |
| Steady | GROUP | 80000 | 256 | 59077 | 16.93 | 4037.50 | 6238.04 | 3425.58 | 4499.46 |
| Steady | GROUP | 80000 | 1024 | 187357 | 5.34 | 5027.13 | 12028.92 | 3491.63 | 4781.04 |
