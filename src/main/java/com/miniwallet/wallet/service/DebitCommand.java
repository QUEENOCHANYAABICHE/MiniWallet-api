package com.miniwallet.wallet.service;

import com.miniwallet.shared.money.Money;
import com.miniwallet.wallet.domain.CardDetails;
import com.miniwallet.wallet.domain.IdempotencyRequest;
import com.miniwallet.wallet.domain.IdempotentOperation;
import java.util.UUID;

public record DebitCommand(UUID walletId, String idempotencyKey, Money amount, CardDetails card,
                           String description) {

    IdempotencyRequest idempotencyRequest() {
        return new IdempotencyRequest(idempotencyKey, IdempotentOperation.DEBIT,
                RequestFingerprint.of("DEBIT", amount.kobo(), card.merchant(), card.cardLast4(), description));
    }
}
