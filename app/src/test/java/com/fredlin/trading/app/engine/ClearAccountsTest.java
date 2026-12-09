package com.fredlin.trading.app.engine;

import com.fredlin.trading.app.config.TradingProperties;
import com.fredlin.trading.core.TradingCore;
import com.fredlin.trading.engine.NewOrder;
import com.fredlin.trading.engine.OrderStatus;
import com.fredlin.trading.engine.Side;
import com.fredlin.trading.journal.FileJournal;
import com.fredlin.trading.ledger.AccountView;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ClearAccountsTest {
    @TempDir Path directory;

    @Test void cancelsOnlyTargetAccountsAndRestoresTheSameState() {
        var journalPath = directory.resolve("clear.log");
        var policy = FileJournal.FsyncPolicy.GROUP;
        var props = new TradingProperties("DEMO", journalPath, policy,
                256, 37, 5_000, 500, 1_000, "", false);
        var targetOrderIds = new ArrayList<Long>();
        long untouchedId;
        try (var journal = new FileJournal(journalPath, policy)) {
            var core = new TradingCore("DEMO", journal, ignored -> {});
            for (String account : List.of("A", "B", "C")) core.deposit(account, 100_000, 0);
            for (int i = 0; i < 1_000; i++) {
                var order = core.place(NewOrder.limit(i % 2 == 0 ? "A" : "B", "DEMO", Side.BUY, 100, 1));
                assertTrue(order.accepted());
                targetOrderIds.add(order.order().orderId());
            }
            untouchedId = core.place(NewOrder.limit("C", "DEMO", Side.BUY, 100, 1)).order().orderId();
            core.flush();
        }

        List<AccountView> committedAccounts;
        try (var engine = new EngineService(props)) {
            assertEquals(1_000, engine.clearAccounts(Set.of("A", "B")));
            assertCleared(engine, targetOrderIds, untouchedId);
            committedAccounts = engine.snapshot().accounts();
        }
        try (var engine = new EngineService(props)) {
            assertCleared(engine, targetOrderIds, untouchedId);
            assertEquals(committedAccounts, engine.snapshot().accounts());
        }
    }

    private static void assertCleared(EngineService engine, List<Long> targetOrderIds, long untouchedId) {
        for (long id : targetOrderIds) {
            var order = engine.order(id).orElseThrow();
            assertEquals(OrderStatus.CANCELLED, order.status());
            assertEquals(1, order.cancelledQuantity());
        }
        assertEquals(OrderStatus.NEW, engine.order(untouchedId).orElseThrow().status());
        assertEquals(List.of(new AccountView("A", 100_000, 0, 0, 0),
                        new AccountView("B", 100_000, 0, 0, 0), new AccountView("C", 99_900, 100, 0, 0)),
                engine.snapshot().accounts());
        assertTrue(engine.reconcile().report().clean());
    }
}
