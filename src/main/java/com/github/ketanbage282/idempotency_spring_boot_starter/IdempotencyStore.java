package com.github.ketanbage282.idempotency_spring_boot_starter;

import java.time.Duration;
import java.util.Optional;

public interface IdempotencyStore {

    /** Atomically claim the key. acquired=true means the caller owns it and must run the handler. */
    ClaimResult tryClaim(String key, String fingerprint, Duration lease);

    /** Store the response, only if the caller still owns the in-progress key. */
    boolean complete(String key, String owner, String fingerprint, StoredResponse response, Duration ttl);

    /** Delete the key, only if the caller still owns it (used when the handler fails). */
    boolean release(String key, String owner);

    Optional<IdempotencyRecord> find(String key);
}