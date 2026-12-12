package com.github.ketanbage282.idempotency_spring_boot_starter;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class IdempotencyMetricsAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(IdempotencyAutoConfiguration.class));

    @Test
    void usesMicrometerWhenARegistryExists() {
        runner.withBean(SimpleMeterRegistry.class).run(ctx ->
                assertThat(ctx.getBean(IdempotencyMetrics.class))
                        .isInstanceOf(MicrometerIdempotencyMetrics.class));
    }

    @Test
    void fallsBackToNoopWithoutARegistry() {
        runner.run(ctx ->
                assertThat(ctx.getBean(IdempotencyMetrics.class)).isSameAs(IdempotencyMetrics.NOOP));
    }
}