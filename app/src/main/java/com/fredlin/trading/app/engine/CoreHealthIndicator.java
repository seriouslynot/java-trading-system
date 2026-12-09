package com.fredlin.trading.app.engine;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

import java.util.function.BooleanSupplier;

@Component
public final class CoreHealthIndicator implements HealthIndicator {
    private final BooleanSupplier failed;

    @Autowired
    public CoreHealthIndicator(EngineService engine) {
        this(engine::failed);
    }

    CoreHealthIndicator(BooleanSupplier failed) {
        this.failed = failed;
    }

    @Override
    public Health health() {
        return failed.getAsBoolean()
                ? Health.down().withDetail("reason", "撮合核心已停止").build()
                : Health.up().build();
    }
}
