package com.fredlin.trading.engine;

import java.util.LinkedHashMap;

final class PriceLevel {
    final LinkedHashMap<Long, Order> queue = new LinkedHashMap<>();
    long total;

    void add(Order order) {
        queue.put(order.id, order);
        total += order.remaining;
    }
    void remove(Order order) {
        if (queue.remove(order.id, order)) total -= order.remaining;
    }
    void onReduced(long n) { total -= n; }
    Order first() {
        var first = queue.firstEntry();
        if (first == null) throw new IllegalStateException("价位队列为空，无法取得首笔订单");
        return first.getValue();
    }
}
