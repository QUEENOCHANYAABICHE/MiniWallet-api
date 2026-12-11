package com.miniwallet.wallet.domain;

/** The money-moving operations that require an Idempotency-Key. */
public enum IdempotentOperation {
    FUND,
    DEBIT,
    TRANSFER
}
