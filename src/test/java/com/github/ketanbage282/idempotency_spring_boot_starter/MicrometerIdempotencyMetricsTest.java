package com.github.ketanbage282.idempotency_spring_boot_starter;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class MicrometerIdempotencyMetricsTest {

    @Test
    void recordsRequestsAndCompletionsWithTags() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        MicrometerIdempotencyMetrics metrics = new MicrometerIdempotencyMetrics(registry);

        metrics.request("claimed");
        metrics.request("claimed");
        metrics.request("replayed");
        metrics.completion("completed");

        assertThat(registry.counter("idempotency.requests", "outcome", "claimed").count()).isEqualTo(2.0);
        assertThat(registry.counter("idempotency.requests", "outcome", "replayed").count()).isEqualTo(1.0);
        assertThat(registry.counter("idempotency.completions", "result", "completed").count()).isEqualTo(1.0);
    }
}