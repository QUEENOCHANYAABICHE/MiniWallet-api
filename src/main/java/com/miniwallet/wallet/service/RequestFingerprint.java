package com.miniwallet.wallet.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * SHA-256 of the meaningful fields of a request. Lets us tell "the same request again" (replay)
 * apart from "a different request with a recycled key" (rejected).
 *
 * <p>The canonical form (operation name first, then fields in a fixed order) is persisted in
 * {@code idempotency_records}. Changing it would make genuine retries of existing keys look like
 * key reuse, so treat it as a stored format.
 */
final class RequestFingerprint {

    private static final char FIELD_SEPARATOR = '\u001F';
    private static final String NULL_MARKER = "\u0000";

    private RequestFingerprint() {
    }

    static String of(Object... fields) {
        StringBuilder canonical = new StringBuilder();
        for (Object field : fields) {
            canonical.append(field == null ? NULL_MARKER : field.toString()).append(FIELD_SEPARATOR);
        }
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available on the JVM", e);
        }
    }
}
