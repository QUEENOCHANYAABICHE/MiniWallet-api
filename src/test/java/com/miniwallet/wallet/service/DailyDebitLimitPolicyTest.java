package com.miniwallet.wallet.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.miniwallet.shared.money.Money;
import com.miniwallet.wallet.domain.TransactionType;
import com.miniwallet.wallet.repository.TransactionRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DailyDebitLimitPolicyTest {

    private static final UUID WALLET = UUID.randomUUID();
    private static final WalletProperties PROPERTIES =
            new WalletProperties(new BigDecimal("200000.00"), ZoneId.of("Africa/Lagos"));

    @Mock
    TransactionRepository transactions;

    @Test
    void theDayIsTheLagosCalendarDayNotTheUtcDay() {
        // 23:30 UTC on 11 Dec is already 00:30 on 12 Dec in Lagos (UTC+1).
        DailyDebitLimitPolicy policy = policyAt("2026-12-11T23:30:00Z");
        when(transactions.sumAmountKobo(any(), any(), any(), any())).thenReturn(0L);

        policy.check(WALLET, Money.ofNaira("1.00"));

        verify(transactions).sumAmountKobo(eq(WALLET), eq(TransactionType.DEBIT),
                eq(Instant.parse("2026-12-11T23:00:00Z")),   // 12 Dec 00:00 Lagos
                eq(Instant.parse("2026-12-12T23:00:00Z")));  // 13 Dec 00:00 Lagos
    }

    @Test
    void allowsADebitThatReachesTheLimitExactly() {
        DailyDebitLimitPolicy policy = policyAt("2026-12-11T12:00:00Z");
        when(transactions.sumAmountKobo(any(), any(), any(), any())).thenReturn(Money.ofNaira("150000").kobo());

        assertThatCode(() -> policy.check(WALLET, Money.ofNaira("50000.00"))).doesNotThrowAnyException();
    }

    @Test
    void rejectsADebitThatWouldGoOneKoboOverAndReportsWhatIsLeft() {
        DailyDebitLimitPolicy policy = policyAt("2026-12-11T12:00:00Z");
        when(transactions.sumAmountKobo(any(), any(), any(), any())).thenReturn(Money.ofNaira("150000").kobo());

        assertThatThrownBy(() -> policy.check(WALLET, Money.ofNaira("50000.01")))
                .isInstanceOf(DailyDebitLimitExceededException.class)
                .hasMessageContaining("50000.00 remaining");
    }

    private DailyDebitLimitPolicy policyAt(String instant) {
        return new DailyDebitLimitPolicy(transactions, Clock.fixed(Instant.parse(instant), ZoneOffset.UTC), PROPERTIES);
    }
}
