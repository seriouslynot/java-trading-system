# In-process order pipeline benchmark

JDK 21.0.2+13-LTS, Mac OS X 15.7.5, aarch64, 8 logical processors.

512 closed-loop virtual-thread workers, seed 1. Each worker has up to 8 candidate resting orders and attempts a cancel on 20% of iterations with an order available. Workers cancel instead of placing when their own limit is reached. Each policy uses a fresh journal and 3 s warmup followed by 10 s measurement. HTTP, rate limiting, and queue capacity enforcement are excluded. Request timeout is 30 s. Measured operations drain at the end, and wall time includes that drain. Latency includes queue time and excludes fast rejections.

| Policy | Elapsed s | Place | Cancel | Completed/s | Successful | Business rejected | Unadmitted | Timeout | P50 ms | P99 ms | P99.9 ms | Latency samples | Recon differences |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| EVERY_RECORD | 12.093 | 2023 | 385 | 199 | 2207 | 201 | 0 | 0 | 2486.955 | 2690.901 | 2694.966 | 2408 | 0 |
| GROUP 64 | 10.036 | 92409 | 52487 | 14438 | 114230 | 30666 | 0 | 0 | 45.296 | 66.865 | 98.214 | 144896 | 0 |
| GROUP 256 | 10.025 | 313125 | 177796 | 48971 | 388451 | 102470 | 0 | 0 | 10.173 | 22.611 | 30.121 | 490921 | 0 |
| GROUP 1024 | 10.009 | 351508 | 198705 | 54970 | 436709 | 113504 | 0 | 0 | 9.239 | 18.959 | 35.371 | 550213 | 0 |
| OS_DEFAULT | 10.002 | 1347671 | 765247 | 211240 | 1674397 | 438521 | 0 | 0 | 3.132 | 9.755 | 19.339 | 2112918 | 0 |
