package com.miniwallet.wallet.service;

import com.miniwallet.shared.money.Money;
import com.miniwallet.wallet.domain.IdempotencyRequest;
import com.miniwallet.wallet.domain.IdempotentOperation;
import java.util.UUID;

public record TransferCommand(UUID sourceWalletId, UUID destinationWalletId, String idempotencyKey,
                              Money amount, String description) {

    IdempotencyRequest idempotencyRequest() {
        return new IdempotencyRequest(idempotencyKey, IdempotentOperation.TRANSFER,
                RequestFingerprint.of("TRANSFER", destinationWalletId, amount.kobo(), description));
    }
}
