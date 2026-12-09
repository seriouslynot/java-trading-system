package com.fredlin.trading.engine;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class OrderMutationTest {
    private static Order order() {
        return new Order(42, NewOrder.limit("A", "DEMO", Side.BUY, 100, 5), 1);
    }

    @Test void cannotFillTerminalOrder() {
        var order = order();
        order.cancel();
        assertTrue(assertThrows(IllegalStateException.class, () -> order.fill(1)).getMessage().contains("42"));
    }

    @Test void cannotCancelTerminalOrder() {
        var order = order();
        order.fill(5);
        assertTrue(assertThrows(IllegalStateException.class, order::cancel).getMessage().contains("42"));
    }

    @Test void cannotReduceTerminalOrder() {
        var order = order();
        order.cancel();
        assertTrue(assertThrows(IllegalStateException.class, () -> order.reduceTo(4)).getMessage().contains("42"));
    }

    @Test void cannotReplaceTerminalOrder() {
        var order = order();
        order.cancel();
        assertTrue(assertThrows(IllegalStateException.class, () -> order.replace(101, 6, 2)).getMessage().contains("42"));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, 4})
    void fillRequiresAValidPositiveRemainingAmount(long amount) {
        var order = order();
        order.fill(2);
        var before = order.view();
        var message = assertThrows(IllegalArgumentException.class, () -> order.fill(amount)).getMessage();
        assertTrue(message.contains("42") && message.contains("数量 " + amount) && message.contains("剩余 3"));
        assertEquals(before, order.view());
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 5, 6})
    void reductionMustBeAboveFilledAndBelowCurrentQuantity(long amount) {
        var order = order();
        order.fill(2);
        var before = order.view();
        var message = assertThrows(IllegalArgumentException.class, () -> order.reduceTo(amount)).getMessage();
        assertTrue(message.contains("42") && message.contains("目标 " + amount) && message.contains("已成交 2"));
        assertEquals(before, order.view());
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 2})
    void replacementQuantityMustExceedFilled(long amount) {
        var order = order();
        order.fill(2);
        var before = order.view();
        var message = assertThrows(IllegalArgumentException.class, () -> order.replace(101, amount, 2)).getMessage();
        assertTrue(message.contains("42") && message.contains("数量 " + amount) && message.contains("已成交 2"));
        assertEquals(before, order.view());
    }

    @Test void replacementCanIncreaseQuantityAfterPartialFill() {
        var order = order();
        order.fill(2);
        order.replace(101, 6, 2);
        assertEquals(101, order.price);
        assertEquals(6, order.quantity);
        assertEquals(2, order.filled);
        assertEquals(4, order.remaining);
        assertEquals(2, order.sequence);
    }
}
