package com.miniwallet.wallet.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.miniwallet.wallet.domain.Transaction;
import com.miniwallet.wallet.domain.TransactionType;
import java.time.Instant;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record TransactionResponse(
        UUID id,
        UUID walletId,
        TransactionType type,
        String amount,
        String balanceAfter,
        String currency,
        String description,
        String merchant,
        String cardLast4,
        UUID counterpartyWalletId,
        UUID transferId,
        String idempotencyKey,
        Instant createdAt) {

    static TransactionResponse from(Transaction tx) {
        return new TransactionResponse(
                tx.getId(),
                tx.getWalletId(),
                tx.getType(),
                tx.amount().toNairaString(),
                tx.balanceAfter().toNairaString(),
                "NGN",
                tx.description().orElse(null),
                tx.merchant().orElse(null),
                tx.cardLast4().orElse(null),
                tx.counterpartyWalletId().orElse(null),
                tx.transferId().orElse(null),
                tx.idempotencyKey().orElse(null),
                tx.getCreatedAt());
    }
}
