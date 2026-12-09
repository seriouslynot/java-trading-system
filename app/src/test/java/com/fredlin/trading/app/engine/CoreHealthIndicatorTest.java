package com.fredlin.trading.app.engine;

import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Status;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CoreHealthIndicatorTest {
    @Test void reportsUpWhileEngineIsHealthy() {
        assertEquals(Status.UP, new CoreHealthIndicator(() -> false).health().getStatus());
    }

    @Test void reportsDownWithReasonWhenEngineFailed() {
        var health = new CoreHealthIndicator(() -> true).health();
        assertEquals(Status.DOWN, health.getStatus());
        assertEquals("撮合核心已停止", health.getDetails().get("reason"));
    }
}
