package com.github.ketanbage282.idempotency_spring_boot_starter;

public record ClaimResult(boolean acquired, String owner, IdempotencyRecord existing) {
}