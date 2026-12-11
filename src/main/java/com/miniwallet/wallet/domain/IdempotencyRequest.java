package com.miniwallet.wallet.domain;

import java.util.Objects;

/**
 * The client's Idempotency-Key, the operation it was sent to, and a fingerprint of the request
 * body. The fingerprint tells a genuine retry apart from a recycled key carrying a different
 * request, which is rejected.
 */
public record IdempotencyRequest(String key, IdempotentOperation operation, String fingerprint) {

    public IdempotencyRequest {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(operation, "operation");
        Objects.requireNonNull(fingerprint, "fingerprint");
    }
}
