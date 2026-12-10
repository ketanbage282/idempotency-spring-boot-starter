package com.github.ketanbage282.idempotency_spring_boot_starter;

public record StoredResponse(int status, String contentType, String body) {
}