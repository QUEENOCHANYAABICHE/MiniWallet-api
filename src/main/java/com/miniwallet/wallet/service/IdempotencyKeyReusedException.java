package com.miniwallet.wallet.service;

import com.miniwallet.shared.error.DomainException;
import com.miniwallet.shared.error.ErrorCode;

public class IdempotencyKeyReusedException extends DomainException {

    public IdempotencyKeyReusedException(String key) {
        super(ErrorCode.IDEMPOTENCY_KEY_REUSED,
                "Idempotency-Key '" + key + "' was already used for a different request on this wallet");
    }
}
