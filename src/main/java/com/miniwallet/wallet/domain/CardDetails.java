package com.miniwallet.wallet.domain;

import java.util.Objects;
import java.util.regex.Pattern;

/** The merchant and virtual card used for a debit. */
public record CardDetails(String merchant, String cardLast4) {

    private static final Pattern LAST4 = Pattern.compile("\\d{4}");

    public CardDetails {
        Objects.requireNonNull(merchant, "merchant");
        Objects.requireNonNull(cardLast4, "cardLast4");
        if (merchant.isBlank()) {
            throw new IllegalArgumentException("merchant must not be blank");
        }
        if (!LAST4.matcher(cardLast4).matches()) {
            throw new IllegalArgumentException("cardLast4 must be exactly 4 digits");
        }
    }
}
