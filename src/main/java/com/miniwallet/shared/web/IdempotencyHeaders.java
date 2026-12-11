package com.miniwallet.shared.web;

public final class IdempotencyHeaders {

    /** Request header: client-generated key that identifies one logical submission. */
    public static final String KEY = "Idempotency-Key";

    /** Response header: {@code true} when the response is a replay of an earlier request. */
    public static final String REPLAYED = "Idempotent-Replayed";

    private IdempotencyHeaders() {
    }
}
