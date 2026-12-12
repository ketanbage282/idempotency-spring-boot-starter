package com.github.ketanbage282.idempotency_spring_boot_starter;

public interface IdempotencyMetrics {

    IdempotencyMetrics NOOP = new IdempotencyMetrics() {
    };

    /** What happened to an incoming request: claimed, replayed, in_progress, mismatch, ... */
    default void request(String outcome) {
    }

    /** What happened when the handler finished: completed, released, lease_expired, store_error. */
    default void completion(String result) {
    }
}