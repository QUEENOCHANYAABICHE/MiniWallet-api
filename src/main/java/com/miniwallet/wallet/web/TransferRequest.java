package com.miniwallet.wallet.web;

import com.miniwallet.shared.money.Money;
import com.miniwallet.shared.text.Text;
import com.miniwallet.wallet.service.TransferCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public record TransferRequest(
        @NotNull(message = "is required")
        UUID toWalletId,

        @TransactionAmount
        BigDecimal amount,

        @Size(max = 255, message = "must be at most 255 characters")
        String description) {

    TransferCommand toCommand(UUID fromWalletId, String idempotencyKey) {
        return new TransferCommand(fromWalletId, toWalletId, idempotencyKey, Money.transactionAmount(amount),
                Text.trimToNull(description));
    }
}
