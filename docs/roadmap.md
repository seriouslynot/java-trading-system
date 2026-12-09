# Matching engine roadmap

Build a reusable matching core and validate it in four stages. Each stage produces evidence that the next one can reuse. The first deployment target is a single order book using simulated balances.

## Step 1 — Single-instance baseline

- Verify price-time priority, partial fills, cancellation, reserves, idempotency and journal replay with deterministic synthetic orders.
- Keep one writer for the book and ledger. A successful response under group commit means the journal has been forced. A process-crash drill kills the writer and verifies the acknowledged orders and balances after it restarts from the **same journal**.
- Separate cancellation admission from dequeue priority. Compare the same saturated queue with zero reserved slots and with dedicated slots. Keep total capacity bounded and verify order state and funds after it drains.

**Acceptance:** reproducible fills and balances, zero missing acknowledged orders or duplicate retries under process failure, and a measured latency and rejection baseline. The [HTTP recovery script](../scripts/crash-recovery.py) covers process termination through the HTTP interface. [Behavioral verification](verification.md)

### First sprint: cancellation admission

Configure the reservation in the operations console or through `POST /api/ops/protection`. For example, `{"queueLimitEnabled":true,"queueCapacity":20,"cancelQueueReserve":4}` limits ordinary requests to 16 queued slots and leaves four available to cancels even when ordinary requests alone saturate their budget. Cancels may also use other free slots, up to the total of 20. A reservation of zero gives both request types access to the full shared capacity. The setting is in memory and defaults to zero after restart.

Run the deterministic A/B test with `./gradlew :app:test --tests '*CancelAdmissionTest'`. It pauses the writer in a journal flush, fills the ordinary queue, tries to cancel an order that already filled two of its five shares, and verifies the result after draining and reopening the journal. A separate HTTP load run should report cancellation admission, new-order rejection, and latency under a specified arrival rate.

## Step 2 — Equity and digital-asset validation

- **Equities:** compare LOBSTER event deltas with visible Nasdaq depth. Use explicit synthetic order scenarios to verify FIFO and account behavior. Add a second exchange adapter when suitable order-level data is available.
- **Digital assets:** reconstruct the Hyperliquid BTC perpetual L2 book and compare the published five-level snapshots. Use exact integer units for prices and fractional sizes. Implement a separate spot ledger policy before taking on margin, funding and liquidation.
- **Shadow matching:** use a sequenced public order feed to replay only cases with observable inputs and trustworthy book state. Compare execution price, size, maker order and remaining quantity. Report eligible coverage and the first divergence.

**Acceptance:** repeatable stock and digital-asset reports with zero unexplained mismatches in the defined coverage, and passing explicit matching and accounting cases. Historical checks validate the observable feed. Shadow matching adds an order-level comparison. [Market replay and results](market-replay.md)

### Single-host replay test platform

Run on the Apple M5 host with 16 GB of memory. Use the same historical session clock across symbols, keep the source row order within each symbol, and record the speed multiplier and source window. Run one durable core per symbol in a single JVM. This tests multi-book capacity on one machine before changing deployment architecture.

Start with all five available same-day LOBSTER equities, then widen the real-symbol universe with Nasdaq TotalView-ITCH. Run short bursts and longer steady runs. A capacity result includes real-symbol count, configured book count, historical window, elapsed wall time, processed and skipped events, worst per-book P99 lag, journal growth, sampled JVM heap and reconciliation differences. Replay copies can stress additional books when the real sample is small. Record those cases separately. [Public Nasdaq ITCH files](https://emi.nasdaq.com/ITCH/Nasdaq%20ITCH/)

## Step 3 — Distributed operation

- Move market-data and query services outside the writer. Publish committed events and support snapshot plus incremental updates.
- Add durable replication, a standby and write fencing. Recovery must catch up to the last committed sequence before the replacement accepts orders.

**Acceptance:** compare identical inputs on the single-instance and distributed configurations. Kill the writer, retry an order and bring the old writer back. Confirm zero lost acknowledgments and duplicate postings, verify the stale writer cannot commit, and record the service interruption.

## Step 4 — Integrate an existing Kotlin engine

- Inventory the Kotlin engine's command interface, event IDs, balance ownership and write authority. Use a JVM adapter when the systems run together or a versioned API or event contract across processes.
- Start with read-only event ingestion and shadow comparison. Record a checkpoint, hand off write ownership only after reconciliation, and define a rollback point before a trial cutover.

**Acceptance:** trace the same input orders across both engines and explain differences in execution, remaining quantities and ledger state. Demonstrate the read-only path before evaluating a controlled cutover.
