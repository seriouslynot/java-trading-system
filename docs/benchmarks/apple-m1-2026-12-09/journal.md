# Trading core by journal policy

JDK 21.0.2+13-LTS, Mac OS X 15.7.5, aarch64, 8 logical processors.

Seed 1, roughly 80% place and 20% cancel attempts, 20 seeded accounts. The matched policies use the same 4,000-command prefix. The 80,000-command GROUP runs are separate steady-workload measurements. Every policy gets 512 warmup commands on a separate fresh journal, then three timed runs. Encode-only uses the same ledger and matching code with an in-memory text journal. Batch and force columns report medians of the three run-level percentiles.

| Workload | Policy | Commands | Batch | Commands/s | Mean µs/command | Batch P50 µs | Batch P99 µs | Force P50 µs | Force P99 µs |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Matched | ENCODE_ONLY | 4000 | 1 | 213249 | 4.69 | 3.00 | 14.67 | — | — |
| Matched | EVERY_RECORD | 4000 | 1 | 260 | 3846.74 | 3986.83 | 5981.67 | 3857.38 | 5719.00 |
| Matched | GROUP | 4000 | 1 | 262 | 3812.25 | 3984.58 | 5201.33 | 3870.42 | 5161.38 |
| Matched | GROUP | 4000 | 8 | 2081 | 480.49 | 3983.67 | 5970.67 | 3838.67 | 5859.42 |
| Matched | GROUP | 4000 | 64 | 15384 | 65.00 | 4024.13 | 5086.50 | 3696.67 | 4794.58 |
| Matched | GROUP | 4000 | 256 | 53305 | 18.76 | 4978.08 | 5041.38 | 4331.33 | 4593.13 |
| Matched | GROUP | 4000 | 1024 | 210670 | 4.75 | 4985.25 | 5961.33 | 3713.46 | 4508.38 |
| Matched | OS_DEFAULT | 4000 | 1 | 304603 | 3.28 | 2.75 | 7.83 | — | — |
| Steady | GROUP | 80000 | 64 | 15676 | 63.79 | 4003.88 | 6887.71 | 3673.75 | 4925.83 |
| Steady | GROUP | 80000 | 256 | 51479 | 19.43 | 4972.29 | 15995.88 | 3849.42 | 5326.33 |
| Steady | GROUP | 80000 | 1024 | 165963 | 6.03 | 5978.58 | 15978.71 | 3973.63 | 6335.21 |
