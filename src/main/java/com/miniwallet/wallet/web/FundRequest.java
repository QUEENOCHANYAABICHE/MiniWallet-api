package com.miniwallet.wallet.web;

import com.miniwallet.shared.money.Money;
import com.miniwallet.shared.text.Text;
import com.miniwallet.wallet.service.FundCommand;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public record FundRequest(
        @TransactionAmount
        BigDecimal amount,

        @Size(max = 255, message = "must be at most 255 characters")
        String description) {

    FundCommand toCommand(UUID walletId, String idempotencyKey) {
        return new FundCommand(walletId, idempotencyKey, Money.transactionAmount(amount),
                Text.trimToNull(description));
    }
}
