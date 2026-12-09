package com.fredlin.trading.app.engine;

import com.fredlin.trading.app.api.OrderController;
import com.fredlin.trading.app.config.TradingProperties;
import com.fredlin.trading.core.TradingCore;
import com.fredlin.trading.engine.EngineLimits;
import com.fredlin.trading.engine.NewOrder;
import com.fredlin.trading.engine.OrderStatus;
import com.fredlin.trading.engine.Side;
import com.fredlin.trading.journal.FileJournal;
import com.fredlin.trading.ledger.Books;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SweepOrderPublicationTest {
    @TempDir Path directory;

    @Test
    void sweepPublishesTerminalStatesEvenWhenOneCommandOverflowsTheCoreCache() {
        int count = EngineLimits.FINISHED_ORDERS_TO_KEEP + 2;
        var path = directory.resolve("sweep.log");
        var group = FileJournal.FsyncPolicy.GROUP;
        var props = new TradingProperties("DEMO", path, group, 256, 2000, 30_000, 500, 1_000, "", false);
        var first = new NewOrder("A", "DEMO", Side.SELL, 100, 1, "first-maker");
        try (var journal = new FileJournal(path, group)) {
            var core = new TradingCore("DEMO", journal, new Books());
            core.deposit("A", 0, count);
            core.deposit("B", count * 100L, 0);
            assertTrue(core.place(first).accepted());
            for (int i = 1; i < count; i++) {
                assertTrue(core.place(NewOrder.limit("A", "DEMO", Side.SELL, 100, 1)).accepted());
            }
            core.flush();
        }

        try (var engine = new EngineService(props)) {
            assertEquals(OrderStatus.NEW, engine.order(1).orElseThrow().status());
            var result = engine.place(NewOrder.limit("B", "DEMO", Side.BUY, 100, count));
            assertEquals(count, result.value().trades().size());
            assertPublished(engine, first, count);
        }
        try (var restarted = new EngineService(props)) {
            assertPublished(restarted, first, count);
            assertTrue(restarted.reconcile().report().clean());
        }
    }

    private static void assertPublished(EngineService service, NewOrder first, int lastMaker) {
        var controller = new OrderController(service);
        var expired = controller.order(1);
        assertEquals(404, expired.getStatusCode().value());
        var retained = controller.order(lastMaker);
        assertEquals(200, retained.getStatusCode().value());
        assertEquals(OrderStatus.FILLED, assertInstanceOf(com.fredlin.trading.engine.OrderView.class, retained.getBody()).status());
        var retry = service.place(first);
        assertTrue(retry.duplicate());
        assertEquals(OrderStatus.FILLED, retry.value().order().status());
        assertEquals(0, retry.value().order().remainingQuantity());
    }
}
