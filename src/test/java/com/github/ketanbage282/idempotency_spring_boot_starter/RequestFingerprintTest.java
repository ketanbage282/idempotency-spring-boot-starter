package com.github.ketanbage282.idempotency_spring_boot_starter;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class RequestFingerprintTest {

    private static byte[] b(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void sameInputGivesSameHash() {
        assertThat(RequestFingerprint.of("POST", "/payments", b("{\"a\":1}")))
                .isEqualTo(RequestFingerprint.of("POST", "/payments", b("{\"a\":1}")));
    }

    @Test
    void differentBodyGivesDifferentHash() {
        assertThat(RequestFingerprint.of("POST", "/payments", b("{\"a\":1}")))
                .isNotEqualTo(RequestFingerprint.of("POST", "/payments", b("{\"a\":2}")));
    }

    @Test
    void differentPathGivesDifferentHash() {
        assertThat(RequestFingerprint.of("POST", "/payments", b("x")))
                .isNotEqualTo(RequestFingerprint.of("POST", "/refunds", b("x")));
    }
}