# Java Trading System

A single-symbol limit-order trading system built in Java 21. Submit a buy or sell, follow the fill into the ledger, then restart and verify that replay recovers the same state. The engine owns trading state. [Market Replay Lab](https://github.com/seriouslynot/market-replay-lab) supplies historical market data and checks the core against observable Nasdaq executions.

## Follow one order

1. **Admit it.** The Spring Boot application validates the request, handles retries by idempotency key, and puts the command on a bounded queue.
2. **Match and settle it.** One engine thread owns the order book and ledger. [MatchingEngine](engine-core/src/main/java/com/fredlin/trading/engine/MatchingEngine.java) uses price-time priority; the [core module](engine-core/README.md) also handles reservations, fills and double-entry settlement.
3. **Confirm and replay it.** Under group commit, application acknowledgements follow the journal force. The React dashboard reads the resulting orders, balances and reconciliation. The same journal reconstructs state after restart.

## Run a small trade

With JDK 21, Node.js and npm installed, run these commands from the repository root on macOS or Linux.

```sh
./scripts/build-bundle.sh
java -jar app/build/libs/app-0.1.0-SNAPSHOT.jar --server.address=127.0.0.1
```

Open [the local dashboard](http://localhost:8080). Sell five shares at 100.00 as account A, buy three at 100.00 as B, then cancel A's remaining two. The trade and the release of the remaining reservation are visible in the ledger. [Build, API, journal and container reference](docs/local-run.md)

## Read the evidence

| Question | Evidence |
| --- | --- |
| Do matching, accounting and replay agree? | [Deterministic scenarios, ledger invariants and crash recovery](docs/verification.md) |
| How much does durability change throughput and latency? | [Benchmark guide](docs/benchmarks/README.md) and [group-commit comparison](docs/benchmarks/throughput-vs-latency.md) |
| Does the matching core agree with Nasdaq's visible executions? | [Market Replay Lab's market-data and matching evidence](https://github.com/seriouslynot/market-replay-lab/tree/main/results) |
| How can a public feed exercise the private ledger and journal? | [Funded ITCH execution and crash-test results](docs/itch-ledger-journal-plan.md) |
| How did the new encoder perform over the entire market session? | [Full-day results and the slowdown near 15:30 ET](https://github.com/seriouslynot/market-replay-lab/tree/main/results/itch-funded-optimized) |
| Can the encoder allocate less and keep existing journals readable? | [Text journal benchmark and recovery audit](https://github.com/seriouslynot/market-replay-lab/tree/main/results/itch-codec) · [Compatibility tests](engine-core/src/test/java/com/fredlin/trading/journal/JournalCodecCompatibilityTest.java) |

```sh
./gradlew clean check
```

For the scope of this single-symbol application and its local journal, see [known limits](docs/verification.md#known-limits). The [development timeline](docs/development-timeline.md) and [requirements changes](docs/prompt-gap-analysis-and-fixes.md) document the public reconstruction.
