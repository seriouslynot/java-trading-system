package com.fredlin.trading.engine;

final class Order {
    final long id;
    final NewOrder command;
    long price, quantity, filled, remaining, cancelled, sequence;
    OrderStatus status = OrderStatus.NEW;

    Order(long id, NewOrder command, long sequence) {
        this.id = id;
        this.command = command;
        this.sequence = sequence;
        price = command.price();
        quantity = remaining = command.quantity();
    }
    void fill(long n) {
        requireOpen();
        if (n <= 0 || n > remaining)
            throw new IllegalArgumentException("订单 " + id + " 成交数量 " + n + " 不合法，剩余 " + remaining);
        remaining -= n;
        filled += n;
        status = remaining == 0 ? OrderStatus.FILLED : OrderStatus.PARTIALLY_FILLED;
    }
    void cancel() {
        requireOpen();
        cancelled = remaining;
        remaining = 0;
        status = OrderStatus.CANCELLED;
    }
    void reduceTo(long n) {
        requireOpen();
        if (n <= filled || n >= quantity)
            throw new IllegalArgumentException("订单 " + id + " 减量目标 " + n + " 不合法，已成交 "
                    + filled + "，当前总量 " + quantity);
        quantity = n;
        remaining = n - filled;
    }
    void replace(long p, long n, long seq) {
        requireOpen();
        if (n <= filled)
            throw new IllegalArgumentException("订单 " + id + " 改单数量 " + n + " 不合法，已成交 " + filled);
        price = p;
        quantity = n;
        remaining = n - filled;
        sequence = seq;
    }
    private void requireOpen() {
        if (status.isTerminal())
            throw new IllegalStateException("订单 " + id + " 已处于终态 " + status + "，剩余 " + remaining);
    }
    OrderView view() {
        return new OrderView(id, command.clientId(), command.clientOrderId(), command.symbol(), command.side(),
                price, quantity, filled, remaining, cancelled, sequence, status);
    }
}
