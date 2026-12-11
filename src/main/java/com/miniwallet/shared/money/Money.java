package com.miniwallet.shared.money;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * An exact amount of Nigerian naira, held as a whole number of kobo (1 naira = 100 kobo).
 *
 * <p>Money is never represented as a floating point number. Conversions from decimal naira
 * reject anything finer than one kobo instead of rounding it, so 10.005 is an error, not 10.01.
 */
public record Money(long kobo) implements Comparable<Money> {

    public static final Money ZERO = new Money(0);

    /** Largest amount a single fund, debit or transfer may move: ₦1,000,000.00. */
    public static final Money MAX_TRANSACTION_AMOUNT = new Money(100_000_000L);

    private static final int KOBO_SCALE = 2;

    public Money {
        if (kobo < 0) {
            throw new InvalidAmountException("Money cannot be negative");
        }
    }

    /** Parses a naira amount, rejecting values with more than 2 decimal places. */
    public static Money ofNaira(BigDecimal naira) {
        if (naira == null) {
            throw new InvalidAmountException("Amount is required");
        }
        BigDecimal normalized = naira.stripTrailingZeros();
        if (normalized.scale() > KOBO_SCALE) {
            throw new InvalidAmountException("Amount must have at most 2 decimal places");
        }
        if (normalized.signum() < 0) {
            throw new InvalidAmountException("Amount cannot be negative");
        }
        try {
            return new Money(normalized.movePointRight(KOBO_SCALE).longValueExact());
        } catch (ArithmeticException overflow) {
            throw new InvalidAmountException("Amount is too large");
        }
    }

    public static Money ofNaira(String naira) {
        return ofNaira(new BigDecimal(naira));
    }

    /**
     * Parses an amount that is about to be moved: positive, kobo precision, at most
     * {@link #MAX_TRANSACTION_AMOUNT}.
     */
    public static Money transactionAmount(BigDecimal naira) {
        Money amount = ofNaira(naira);
        if (amount.isZero()) {
            throw new InvalidAmountException("Amount must be greater than zero");
        }
        if (amount.isGreaterThan(MAX_TRANSACTION_AMOUNT)) {
            throw new InvalidAmountException("Amount must not exceed " + MAX_TRANSACTION_AMOUNT.toNairaString());
        }
        return amount;
    }

    public Money plus(Money other) {
        return new Money(Math.addExact(kobo, other.kobo));
    }

    /** Subtracts, failing if the result would be negative. Callers check sufficiency first. */
    public Money minus(Money other) {
        return new Money(Math.subtractExact(kobo, other.kobo));
    }

    public boolean isGreaterThan(Money other) {
        return kobo > other.kobo;
    }

    public boolean isZero() {
        return kobo == 0;
    }

    public BigDecimal toNaira() {
        return BigDecimal.valueOf(kobo, KOBO_SCALE);
    }

    /** Plain decimal string with exactly 2 decimal places, for example {@code "1500.00"}. */
    public String toNairaString() {
        return toNaira().setScale(KOBO_SCALE, RoundingMode.UNNECESSARY).toPlainString();
    }

    @Override
    public int compareTo(Money other) {
        return Long.compare(kobo, other.kobo);
    }

    @Override
    public String toString() {
        return "NGN " + toNairaString();
    }
}
