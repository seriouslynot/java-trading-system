# Exercising the ledger and journal with ITCH

The first experiment uses real Nasdaq timestamps, public order references, prices and quantities with funded test accounts. It checks whether this system reserves, settles, commits and recovers the expected local state. The observed Nasdaq makers are checked separately in [Market Replay Lab](https://github.com/seriouslynot/market-replay-lab/blob/main/docs/itch-shadow.md).

ITCH reports public order activity and execution outcomes. Its participant attribution, when present, is at the firm level. It gives the replay no usable starting cash, inventory, credit limits, or account ownership. Funded test identities therefore carry meaning inside the experiment only. [Nasdaq TotalView-ITCH specification](https://www.nasdaqtrader.com/content/technicalsupport/specifications/dataproducts/NQTVITCHSpecification.pdf)

The implemented trial uses a five-second AAPL window and the current core and file journal. It groups synthetic funding into two roles and sizes the balances conservatively from the total planned reservations. The same derived order stream has been measured under both force policies and recovered after a buffered-group process exit and a post-force process exit. [Actual run and timings](https://github.com/seriouslynot/market-replay-lab/tree/main/results/itch-ledger-aapl) · [Run the replay](https://github.com/seriouslynot/market-replay-lab/blob/main/docs/itch-ledger-replay.md)

## Choose a funded account model

Start with **one symbol and one bounded window**. Use separate maker and taker identities with different IDs for the two sides. Assign each resting order to a stable identity from its public order reference and retain that assignment through cancel or replace. Seed test cash and inventory through `TradingCore.deposit`, so funding is represented in both the double-entry ledger and the journal. Keep source dates, order references, assigned account IDs and the funding recipe in the run manifest.

Run two scenarios, each with its own journal and purpose.

| Scenario | Funding rule | What to check |
| --- | --- | --- |
| Fully backed replay | Use documented opening cash and inventory. Estimate the necessary balances with a preliminary pass over expected reserves, credits and debits. Add a declared fixed margin. | Admit the supported stream, compare the eligible resting-maker fills, and check reservations, trade settlement and replay. |
| Limited-risk replay | Pick fixed test budgets and deliberately exercise insufficient cash and insufficient inventory at known points. | Verify the expected admission decisions, then prove that rejected risk leaves book, balances and postings consistent. |

A buy limit reserves **limit × quantity**, and a sell reserves inventory. Size the synthetic account for the peak outstanding reserve **and** the net debits already incurred, using the lowest expected available balance over the window. A large permissive IOC cap reserves more cash than the eventual fill consumes. Record that cap when using it for the funded check. A bounded test IOC can use a price collar derived from the pre-event public best quote. Its cap represents the test policy. The existing maker-selection experiment retains its separate price-holdout protocol.

Use a stated integer price unit in pure-core runs and perform checked conversions if the REST cents interface is used. Start with an uncrossed portion of continuous trading. Reconstruct the public book through the window boundary from the archive prefix. After test funding, load those live orders through the local core in price-time order and verify the starting quantities and reserves. Mark funding and order seeding in the command plan. They form the opening state for the experiment. Report unsupported auctions, crossed states and executions outside the adapter's matching scope separately.

For example, a test IOC to buy 100 shares with a $200 limit reserves $20,000. If it fills 40 shares at $198 and cancels the rest, the buyer spends $7,920, releases $12,080 and gains 40 shares. The seller gives up 40 shares and gains $7,920. This kind of independently calculated checkpoint is useful for comparing live and recovered state.

## Put a crash at the commit boundary

Keep the archive immutable. The journal stores the actual local commands and outcomes, including funding, place, cancel and modify records. Link each generated command to its source frame using a deterministic key built from archive, stock locate, file ordinal and command-within-frame. Use the original append order for diagnostics even if two ITCH messages share a timestamp. Advance the replay cursor only after the durable group is confirmed, and make restart resolve an uncertain retry from the recovered journal and command key.

In the application, the single engine thread executes the batch, flushes the journal, then publishes and replies. The file journal forces a group before the pending buffer is reset. The in-process replay driver must enforce the same acknowledgement boundary. [TradingCore](../engine-core/src/main/java/com/fredlin/trading/core/TradingCore.java) · [FileJournal](../engine-core/src/main/java/com/fredlin/trading/journal/FileJournal.java) · [Application commit loop](../app/src/main/java/com/fredlin/trading/app/engine/EngineService.java#L281)

For the single-symbol trial, keep a fixed, hashed command plan generated from the archive. It includes funding and the mapping from source frame and substep to journal sequence. On restart, compare each recovered record with the planned command at that sequence, including the resolved local order reference. Resume at the first missing command only after the recovered prefix matches. Stop if the plan or any recovered command differs. A cursor can record progress for diagnostics. The recovered journal prefix determines where to resume.

The application currently restores place-request keys. The in-process core and the existing cancel, modify, and deposit record types do not provide a general retry key. Prefix verification covers those commands in the single-writer, fixed-plan trial without changing the journal format. If later runs allow interleaved writers or changing plans, persist the source key with each committed command before relying on it for deduplication. [Journal record types](../engine-core/src/main/java/com/fredlin/trading/journal/JournalRecord.java)

Check these outcomes with a fresh process and a clean journal for each run.

1. **Kill before writing the batch.** Recover the prior valid prefix and resume at the first missing command. Every acknowledged command must still be present.
2. **Kill after writing and before force.** A process restart can see complete records retained by the OS. Reconcile the recovered prefix and continue from the first missing command. Recovering only part of the group must also work.
3. **Kill after force and before replying.** Recover the committed outcome, retry with the same source key, and verify a single settlement and a single set of postings. Confirm that all previously acknowledged commands and their balances survive restart.
4. **Inject a write or force error.** Stop the affected writer and check that it emits no success acknowledgement for the failed group. Separately test a truncated final record, recovered sequence continuity, and consistency of the book and postings.

A process kill exercises recovery and the acknowledgement protocol. A power-loss claim needs a separate storage failure test.

## Scale after the durability test

For the first run, one symbol has one ledger and one journal. Compare force-each-record with the normal group-commit mode on the same recorded arrivals. Capture the actual batch sizes, number of forces, journal bytes, force P99, scheduled-arrival-to-durable-completion P99, maximum backlog and restart duration. Verify cash and inventory conservation including seeded funds, release of reserves on cancel, trade postings, and equality of recovered orders and balances. Include an independent expected-state check at a handful of representative events.

Then extend to a small group of liquid symbols. Separate journals keep each current single-symbol core's recovery sequence valid, but a file and force path per symbol can become expensive. Measure that trade-off before designing a shared writer. The existing recovery path calls `readAll()`, so very long logs also increase restart memory. Streamed recovery and an atomic, last-durable-sequence checkpoint belong to the scale-up design once the single-symbol crash test is repeatable.
