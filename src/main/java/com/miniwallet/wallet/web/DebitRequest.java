package com.miniwallet.wallet.web;

import com.miniwallet.shared.money.Money;
import com.miniwallet.shared.text.Text;
import com.miniwallet.wallet.domain.CardDetails;
import com.miniwallet.wallet.service.DebitCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public record DebitRequest(
        @TransactionAmount
        BigDecimal amount,

        @NotBlank(message = "is required")
        @Size(max = 100, message = "must be at most 100 characters")
        String merchant,

        @NotNull(message = "is required")
        @Pattern(regexp = "^\\d{4}$", message = "must be exactly 4 digits")
        String cardLast4,

        @Size(max = 255, message = "must be at most 255 characters")
        String description) {

    DebitCommand toCommand(UUID walletId, String idempotencyKey) {
        return new DebitCommand(walletId, idempotencyKey, Money.transactionAmount(amount),
                new CardDetails(merchant.strip(), cardLast4), Text.trimToNull(description));
    }
}
