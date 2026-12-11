package com.miniwallet.wallet.service;

import com.miniwallet.shared.money.Money;
import com.miniwallet.wallet.domain.TransactionType;
import com.miniwallet.wallet.repository.TransactionRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Caps the total of card debits per wallet per calendar day in the configured time zone
 * (Africa/Lagos by default).
 *
 * <p>Call this only while the wallet is row-locked. Otherwise two debits could each read the same
 * "spent today" total and together go over the limit.
 *
 * <p>Deliberately not {@code @Transactional}: a rejection thrown through a transactional proxy
 * would mark the caller's transaction rollback-only, and the rejection could not be recorded
 * against the Idempotency-Key.
 */
@Component
public class DailyDebitLimitPolicy {

    private final TransactionRepository transactions;
    private final Clock clock;
    private final Money dailyLimit;
    private final ZoneId zone;

    public DailyDebitLimitPolicy(TransactionRepository transactions, Clock clock, WalletProperties properties) {
        this.transactions = transactions;
        this.clock = clock;
        this.dailyLimit = Money.ofNaira(properties.dailyDebitLimit());
        this.zone = properties.timezone();
    }

    public void check(UUID walletId, Money amount) {
        LocalDate today = LocalDate.now(clock.withZone(zone));
        Instant startOfDay = today.atStartOfDay(zone).toInstant();
        Instant startOfTomorrow = today.plusDays(1).atStartOfDay(zone).toInstant();

        Money spentToday = new Money(
                transactions.sumAmountKobo(walletId, TransactionType.DEBIT, startOfDay, startOfTomorrow));

        if (spentToday.plus(amount).isGreaterThan(dailyLimit)) {
            Money remaining = dailyLimit.isGreaterThan(spentToday) ? dailyLimit.minus(spentToday) : Money.ZERO;
            throw new DailyDebitLimitExceededException(dailyLimit, remaining);
        }
    }
}
