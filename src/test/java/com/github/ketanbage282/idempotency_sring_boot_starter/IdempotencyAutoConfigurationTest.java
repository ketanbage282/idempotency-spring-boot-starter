package com.github.ketanbage282.idempotency_spring_boot_starter;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
class IdempotencyAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(IdempotencyAutoConfiguration.class));

    @Test
    void loadsWithDefaults() {
        runner.run(ctx -> {
            assertThat(ctx).hasSingleBean(IdempotencyProperties.class);
            assertThat(ctx.getBean(IdempotencyProperties.class).getHeaderName())
                    .isEqualTo("Idempotency-Key");
        });
    }

    @Test
    void canBeDisabled() {
        runner.withPropertyValues("idempotency.enabled=false")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(IdempotencyProperties.class));
    }
}