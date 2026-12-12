package com.github.ketanbage282.idempotency_spring_boot_starter;

import io.micrometer.core.instrument.MeterRegistry;

public class MicrometerIdempotencyMetrics implements IdempotencyMetrics {

    private final MeterRegistry registry;

    public MicrometerIdempotencyMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void request(String outcome) {
        registry.counter("idempotency.requests", "outcome", outcome).increment();
    }

    @Override
    public void completion(String result) {
        registry.counter("idempotency.completions", "result", result).increment();
    }
}