package com.fredlin.trading.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OrderBookFailureTest {
    private static Order order(long id, long remaining) {
        return new Order(id, NewOrder.limit("A", "DEMO", Side.BUY, 100, remaining), id);
    }

    @Test void removingAnAbsentOrderDoesNotReduceTheLevelTotal() {
        var level = new PriceLevel();
        var resting = order(1, 5);
        level.add(resting);
        level.remove(order(2, 3));
        assertEquals(5, level.total);
        assertEquals(1, level.queue.size());
        assertSame(resting, level.first());
    }

    @Test void firstOnAnEmptyLevelExplainsTheInvalidState() {
        var level = new PriceLevel();
        var error = assertThrows(IllegalStateException.class, level::first);
        assertTrue(error.getMessage().contains("价位队列为空"));
    }

    @Test void removingAnUnindexedOrderReportsItsIdWithoutChangingTheBook() {
        var book = new OrderBook();
        var resting = order(1, 5);
        book.add(resting);
        var error = assertThrows(IllegalStateException.class, () -> book.remove(order(42, 3)));
        assertTrue(error.getMessage().contains("42"));
        assertEquals(5, book.levels(Side.BUY).get(100L).total);
        assertSame(resting, book.get(1));
    }
}
