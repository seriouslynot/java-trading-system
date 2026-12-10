# In-process order pipeline benchmark

JDK 21.0.2+13-LTS, Mac OS X 27.0, aarch64, 10 logical processors.

512 closed-loop virtual-thread workers, seed 1. Each worker has up to 8 candidate resting orders and attempts a cancel on 20% of iterations with an order available. Workers cancel instead of placing when their own limit is reached. Each policy uses a fresh journal and 3 s warmup followed by 10 s measurement. HTTP, rate limiting, and queue capacity enforcement are excluded. Request timeout is 30 s. Measured operations drain at the end, and wall time includes that drain. Latency includes queue time and excludes fast rejections.

| Policy | Elapsed s | Place | Cancel | Completed/s | Successful | Business rejected | Unadmitted | Timeout | P50 ms | P99 ms | P99.9 ms | Latency samples | Recon differences |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| EVERY_RECORD | 12.030 | 2132 | 429 | 213 | 2353 | 208 | 0 | 0 | 2348.645 | 2539.996 | 2548.270 | 2561 | 0 |
| GROUP 64 | 10.032 | 102344 | 58040 | 15988 | 126385 | 33999 | 0 | 0 | 43.967 | 54.834 | 66.074 | 160384 | 0 |
| GROUP 256 | 10.012 | 379059 | 214605 | 59298 | 470817 | 122847 | 0 | 0 | 9.018 | 15.411 | 31.081 | 593664 | 0 |
| GROUP 1024 | 10.005 | 467435 | 265063 | 73210 | 580128 | 152370 | 0 | 0 | 7.127 | 12.548 | 26.369 | 732498 | 0 |
| OS_DEFAULT | 10.002 | 1457515 | 827787 | 228478 | 1812619 | 472683 | 0 | 0 | 3.185 | 6.351 | 12.312 | 2285302 | 0 |
