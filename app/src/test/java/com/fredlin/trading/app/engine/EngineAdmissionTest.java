package com.fredlin.trading.app.engine;

import com.fredlin.trading.app.config.TradingProperties;
import com.fredlin.trading.engine.NewOrder;
import com.fredlin.trading.engine.OrderStatus;
import com.fredlin.trading.engine.PlaceResult;
import com.fredlin.trading.engine.Side;
import com.fredlin.trading.journal.FileJournal;
import com.fredlin.trading.journal.Journal;
import com.fredlin.trading.journal.JournalRecord;
import com.fredlin.trading.ledger.AccountView;
import com.fredlin.trading.ops.Outcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class EngineAdmissionTest {
    @TempDir Path temporary;

    @Test void timedOutOrderCommitsOnceAndRetriesAfterRestart() throws Exception {
        var props = properties(4, 500);
        var journal = new BlockingJournal(props);
        var command = new NewOrder("A", "DEMO", Side.BUY, 100, 3, "timed-out");
        PlaceResult committed;
        List<AccountView> committedAccounts;
        long sequence;
        try (var engine = new EngineService(props, journal);
             var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var before = engine.snapshot();
            journal.armed.set(true);
            var initial = pool.submit(() -> engine.place(command));
            try {
                assertTrue(journal.entered.await(5, TimeUnit.SECONDS));
                assertEquals(Outcome.TIMEOUT, initial.get(5, TimeUnit.SECONDS).outcome());
                assertEquals(before, engine.snapshot());
            } finally {
                journal.release.countDown();
            }

            var retry = engine.place(command);
            assertEquals(Outcome.SUCCESS, retry.outcome());
            assertTrue(retry.duplicate());
            committed = retry.value();
            assertEquals(OrderStatus.NEW, committed.order().status());
            assertTrue(engine.reconcile().report().clean());
            sequence = before.journalSeq() + 1;
            assertEquals(sequence, engine.snapshot().journalSeq());
            committedAccounts = engine.snapshot().accounts();
            var initialAccount = before.accounts().stream().filter(a -> a.accountId().equals("A")).findFirst().orElseThrow();
            var account = committedAccounts.stream().filter(a -> a.accountId().equals("A")).findFirst().orElseThrow();
            assertEquals(initialAccount.cashAvailable() - 300, account.cashAvailable());
            assertEquals(initialAccount.cashFrozen() + 300, account.cashFrozen());
            assertEquals(committed.order(), engine.order(committed.order().orderId()).orElseThrow());
            var placeRecords = journal.readAll().stream().filter(JournalRecord.Place.class::isInstance).toList();
            assertEquals(1, placeRecords.size());
            var place = (JournalRecord.Place) placeRecords.getFirst();
            assertEquals(command, place.command());
            assertEquals(committed.order().orderId(), place.orderId());
            assertEquals(sequence, place.seq());
        }
        try (var restarted = new EngineService(props)) {
            var beforeRetry = restarted.snapshot();
            var retry = restarted.place(command);
            assertTrue(retry.duplicate());
            assertEquals(Outcome.SUCCESS, retry.outcome());
            assertEquals(committed, retry.value());
            assertEquals(sequence, beforeRetry.journalSeq());
            assertEquals(committedAccounts, beforeRetry.accounts());
            assertEquals(beforeRetry, restarted.snapshot());
            assertTrue(restarted.reconcile().report().clean());
        }
    }

    @Test void dequeuePriorityDoesNotGiveCancellationSpaceInFullQueue() throws Exception {
        var props = properties(1, 5000);
        var journal = new BlockingJournal(props);
        try (var engine = new EngineService(props, journal);
             var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            long resting = engine.place(NewOrder.limit("A", "DEMO", Side.SELL, 200, 2)).value().order().orderId();
            journal.armed.set(true);
            var first = pool.submit(() -> engine.place(NewOrder.limit("B", "DEMO", Side.BUY, 100, 1)));
            try {
                assertTrue(journal.entered.await(5, TimeUnit.SECONDS));
                var waiting = pool.submit(() -> engine.place(NewOrder.limit("C", "DEMO", Side.BUY, 99, 1)));
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
                while (engine.queueDepth() == 0 && System.nanoTime() < deadline) Thread.sleep(1);
                assertEquals(1, engine.queueDepth());
                assertTrue(engine.protection().cancelPriorityEnabled());
                assertEquals(Outcome.QUEUE_FULL, engine.cancel(resting, "A").outcome());
                assertEquals(OrderStatus.NEW, engine.order(resting).orElseThrow().status());
                journal.release.countDown();
                assertEquals(Outcome.SUCCESS, first.get(5, TimeUnit.SECONDS).outcome());
                assertEquals(Outcome.SUCCESS, waiting.get(5, TimeUnit.SECONDS).outcome());
                assertEquals(Outcome.SUCCESS, engine.cancel(resting, "A").outcome());
                assertEquals(OrderStatus.CANCELLED, engine.order(resting).orElseThrow().status());
            } finally {
                journal.release.countDown();
            }
        }
    }

    private TradingProperties properties(int capacity, long timeoutMillis) {
        return new TradingProperties("DEMO", temporary.resolve("journal.log"), FileJournal.FsyncPolicy.GROUP,
                256, capacity, timeoutMillis, 500, 1000, "", true);
    }

    private static final class BlockingJournal implements Journal {
        private final FileJournal delegate;
        private final AtomicBoolean armed = new AtomicBoolean();
        private final CountDownLatch entered = new CountDownLatch(1);
        private final CountDownLatch release = new CountDownLatch(1);

        BlockingJournal(TradingProperties props) {
            delegate = new FileJournal(props.journalPath(), props.journalFsync());
        }

        @Override public void flush() {
            if (armed.compareAndSet(true, false)) {
                entered.countDown();
                try {
                    if (!release.await(10, TimeUnit.SECONDS)) throw new AssertionError("Journal gate was not released");
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(ex);
                }
            }
            delegate.flush();
        }

        @Override public void append(JournalRecord record) { delegate.append(record); }
        @Override public List<JournalRecord> readAll() { return delegate.readAll(); }
        @Override public int discardedLines() { return delegate.discardedLines(); }
        @Override public void close() { delegate.close(); }
    }
}
