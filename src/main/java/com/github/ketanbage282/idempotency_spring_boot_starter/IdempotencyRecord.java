package com.github.ketanbage282.idempotency_spring_boot_starter;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * What is stored in Redis under one idempotency key.
 * Wire format:
 *   IN_PROGRESS|owner|fingerprint
 *   COMPLETED|owner|fingerprint|status|base64(contentType)|base64(body)
 */
public record IdempotencyRecord(IdempotencyStatus status, String owner,
                                String fingerprint, StoredResponse response) {

    public static IdempotencyRecord inProgress(String owner, String fingerprint) {
        return new IdempotencyRecord(IdempotencyStatus.IN_PROGRESS, owner, fingerprint, null);
    }

    public static IdempotencyRecord completed(String owner, String fingerprint, StoredResponse response) {
        return new IdempotencyRecord(IdempotencyStatus.COMPLETED, owner, fingerprint, response);
    }

    public String encode() {
        if (status == IdempotencyStatus.IN_PROGRESS) {
            return "IN_PROGRESS|" + owner + "|" + fingerprint;
        }
        return "COMPLETED|" + owner + "|" + fingerprint + "|" + response.status()
                + "|" + b64(response.contentType()) + "|" + b64(response.body());
    }

    public static IdempotencyRecord decode(String raw) {
        String[] p = raw.split("\\|", -1);
        if ("IN_PROGRESS".equals(p[0])) {
            return inProgress(p[1], p[2]);
        }
        StoredResponse response = new StoredResponse(Integer.parseInt(p[3]), unb64(p[4]), unb64(p[5]));
        return completed(p[1], p[2], response);
    }

    private static String b64(String s) {
        String v = s == null ? "" : s;
        return Base64.getEncoder().encodeToString(v.getBytes(StandardCharsets.UTF_8));
    }

    private static String unb64(String s) {
        return new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8);
    }
}