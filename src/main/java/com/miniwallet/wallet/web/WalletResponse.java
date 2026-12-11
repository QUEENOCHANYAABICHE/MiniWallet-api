package com.miniwallet.wallet.web;

import com.miniwallet.wallet.domain.Wallet;
import java.time.Instant;
import java.util.UUID;

/** Money is a decimal string ("1500.00") so that no client parses it as a float. */
public record WalletResponse(UUID id, String username, String fullName, String balance, String currency,
                             Instant createdAt) {

    static WalletResponse from(Wallet wallet) {
        return new WalletResponse(wallet.getId(), wallet.getUsername(), wallet.getFullName(),
                wallet.balance().toNairaString(), wallet.getCurrency().name(), wallet.getCreatedAt());
    }
}
