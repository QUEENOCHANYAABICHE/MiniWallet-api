package com.miniwallet.shared.error;

/**
 * Stable, machine-readable error codes returned in the {@code code} field of every error
 * response. Clients branch on these, never on the human-readable message.
 */
public enum ErrorCode {
    VALIDATION_FAILED,
    MALFORMED_REQUEST,
    INVALID_AMOUNT,
    WALLET_NOT_FOUND,
    USERNAME_TAKEN,
    INSUFFICIENT_FUNDS,
    DAILY_DEBIT_LIMIT_EXCEEDED,
    SELF_TRANSFER,
    IDEMPOTENCY_KEY_REUSED,
    CONFLICT,
    NOT_FOUND,
    METHOD_NOT_ALLOWED,
    UNSUPPORTED_MEDIA_TYPE,
    REQUEST_FAILED,
    INTERNAL_ERROR
}
