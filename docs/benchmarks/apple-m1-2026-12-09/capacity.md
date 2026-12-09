# Apple M1 multicore capacity

December 9, 2026. Same Apple M1 with 4 performance cores, 4 efficiency cores, 8 GB RAM, macOS 15.7.5, Temurin 21.0.2+13-LTS, and engine revision `a8cf834b35047cc1f771d87a7342c91be9c3b483`. Each worker consumes the same deterministic `NORMAL` tape of orders, cancels, and amendments against its own book. The benchmark calls the Java core directly. The durable variant uses separate accounts and journals per book, counts ledger postings, and calls `FileChannel.force` for every batch. The measurements cover the isolated core and journals. The [HTTP measurements](README.md#local-http) cover the single-book service separately.

## In-memory matching

| Books and collector | Commands/s | JVM CPU cores used on average | Peak RSS |
| --- | ---: | ---: | ---: |
| 1, G1 | 4,806,948 | 2.16 | 771 MiB |
| 4, G1 | 11,824,991 | 5.55 | 1,301 MiB |
| 6, G1 | 12,857,235 | 6.85 | 1,323 MiB |
| 8, G1 | 12,807,141 | 7.16 | 1,341 MiB |
| 4, Parallel GC, 5-second measurement | 18,885,078 | 4.49 | 714 MiB |
| 4, Parallel GC, 12-second repeat | 18,603,067 | 4.72 | 713 MiB |
| 8 independent JVMs, Serial GC | 13,228,127 | 6.57 combined | 1,337 MiB summed per-process peaks |

The fastest configuration was **3.87–3.93×** the single-book G1 throughput. Holding the number of books at four, switching from G1 to Parallel GC yielded **1.57–1.60×** throughput and reduced peak RSS by roughly **45%**. The 12-second repeat completed **15.43 million successful commands/s**. CPU uses the ratio of process CPU time to wall time, with one core equivalent to one CPU-second per elapsed second.

## Matching, accounting, and durable journals

The 12-book runs below hold book count and force policy fixed. Throughput counts all commands that reached a decision, including business rejections such as cancellation of a filled order. P99 measures processing and forcing each batch already supplied by the harness. The measurements exclude time to accumulate a batch from live arrivals.

| Commands per force | Commands/s | Successful commands/s | Relative to batch 256 | Batch P99 | JVM CPU cores used on average |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 256 | 114,645 | 97,977 | 1.00× | 55.022 ms | 0.57 |
| 1,024 | 556,779–595,147 | 477,609–509,300 | 4.86–5.19× | 37.430–42.097 ms | 1.57–1.61 |
| 4,096 | 2,010,784 | 1,728,609 | 17.54× | 49.151 ms | 3.30 |
| 8,192 | 3,138,955 | 2,699,973 | 27.38× | 58.128 ms | 5.65 |
| 16,384 | 3,455,195 | 2,976,498 | 30.14× | 112.581 ms | 6.66 |
| 32,768 | 3,215,355–3,519,048 | 2,770,559–3,030,618 | 28.05–30.69× | 181.931–212.538 ms | 6.79–6.88 |

Batch 32,768 yielded **2–12%** more throughput than batch 8,192, with **3.1–3.7×** the batch P99. The fastest observed configuration peaked at roughly 1.34 GiB RSS, and its repeat brought the overall peak to **1.36 GiB**. macOS recorded **zero additional pages swapped out** over the test matrix.

## Reproduce

Use JDK 21. The capacity JVMs use a 1,200 MiB heap cap unless otherwise recorded in the [per-process CSV](capacity.csv). The harness creates its journals in a fresh directory on the current filesystem and removes them after the run. It uses the same sized tape within each shard. The CSV records tape lengths, heap limits, and target measurement windows for each configuration.

From the repository root, compile the core and the [standalone capacity harness](M1Capacity.java).

```sh
./gradlew :engine-core:classes
core_classes="$PWD/engine-core/build/classes/java/main"
capacity_classes=$(mktemp -d)
javac -cp "$core_classes" -d "$capacity_classes" docs/benchmarks/apple-m1-2026-12-09/M1Capacity.java
capacity_cp="$capacity_classes:$core_classes"

# Mode, number of books, warmup seconds, measurement seconds.
java -Xms384m -Xmx1200m -cp "$capacity_cp" M1Capacity matching 1 2 6
java -Xms384m -Xmx1200m -XX:+UseParallelGC -cp "$capacity_cp" M1Capacity matching 4 2 12
java -Xms384m -Xmx1200m -cp "$capacity_cp" M1Capacity durable 12 2 6
java -Xms384m -Xmx1200m -Dcapacity.batch=8192 -Dcapacity.durableSteps=1000000 \
  -cp "$capacity_cp" M1Capacity durable 12 2 6
java -Xms384m -Xmx1200m -Dcapacity.batch=32768 -Dcapacity.durableSteps=1600000 \
  -cp "$capacity_cp" M1Capacity durable 12 2 5
```
