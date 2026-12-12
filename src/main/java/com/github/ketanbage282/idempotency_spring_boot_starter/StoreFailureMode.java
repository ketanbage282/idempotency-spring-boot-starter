package com.github.ketanbage282.idempotency_spring_boot_starter;

public enum StoreFailureMode {
    /** Reject the request with 503 when the store is unavailable. Safe default. */
    FAIL_CLOSED,
    /** Run the request without idempotency protection when the store is unavailable. */
    FAIL_OPEN
}