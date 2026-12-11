package com.miniwallet.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.miniwallet.shared.error.ErrorCode;
import com.miniwallet.shared.money.Money;
import com.miniwallet.wallet.domain.CardDetails;
import com.miniwallet.wallet.domain.IdempotencyRecord;
import com.miniwallet.wallet.domain.IdempotencyRequest;
import com.miniwallet.wallet.domain.IdempotentOperation;
import com.miniwallet.wallet.domain.InsufficientFundsException;
import com.miniwallet.wallet.domain.Transaction;
import com.miniwallet.wallet.domain.Wallet;
import com.miniwallet.wallet.repository.IdempotencyRecordRepository;
import com.miniwallet.wallet.repository.TransactionRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Decision logic of the executor. Its database guarantees are covered by the integration tests. */
@ExtendWith(MockitoExtension.class)
class IdempotentExecutorTest {

    private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");
    private static final IdempotencyRequest REQUEST =
            new IdempotencyRequest("key-1", IdempotentOperation.DEBIT, "fingerprint-a");

    @Mock
    IdempotencyRecordRepository records;
    @Mock
    TransactionRepository transactions;
    @Mock
    Supplier<Transaction> action;

    IdempotentExecutor executor;
    Wallet wallet;

    @BeforeEach
    void setUp() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        executor = new IdempotentExecutor(records, transactions, Clock.fixed(NOW, ZoneOffset.UTC));
        wallet = Wallet.open("ada", "Ada", NOW);
        ReflectionTestUtils.setField(wallet, "id", UUID.randomUUID());
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.setActualTransactionActive(false);
    }

    @Test
    void refusesToRunOutsideATransaction() {
        TransactionSynchronizationManager.setActualTransactionActive(false);

        assertThatThrownBy(() -> executor.execute(REQUEST, wallet, action)).isInstanceOf(IllegalStateException.class);
        verify(action, never()).get();
    }

    @Test
    void aKeyReusedWithADifferentRequestIsRejectedWithoutRunningTheAction() {
        IdempotencyRequest other = new IdempotencyRequest("key-1", IdempotentOperation.DEBIT, "fingerprint-b");
        when(records.findByWalletIdAndIdempotencyKey(wallet.getId(), "key-1"))
                .thenReturn(Optional.of(IdempotencyRecord.succeeded(wallet.getId(), other, UUID.randomUUID(), NOW)));

        assertThatThrownBy(() -> executor.execute(REQUEST, wallet, action))
                .isInstanceOf(IdempotencyKeyReusedException.class);
        verify(action, never()).get();
    }

    @Test
    void aRecordedRejectionIsReplayedWithoutRunningTheAction() {
        when(records.findByWalletIdAndIdempotencyKey(wallet.getId(), "key-1"))
                .thenReturn(Optional.of(IdempotencyRecord.rejected(
                        wallet.getId(), REQUEST, ErrorCode.INSUFFICIENT_FUNDS, "Insufficient funds", NOW)));

        OperationOutcome outcome = executor.execute(REQUEST, wallet, action);

        assertThat(outcome.replayed()).isTrue();
        assertThat(outcome.rejection().code()).isEqualTo(ErrorCode.INSUFFICIENT_FUNDS);
        assertThat(outcome.rejection().getMessage()).isEqualTo("Insufficient funds");
        verify(action, never()).get();
    }

    @Test
    void aBusinessRejectionIsRecorded() {
        when(records.findByWalletIdAndIdempotencyKey(any(), any())).thenReturn(Optional.empty());
        when(action.get()).thenThrow(new InsufficientFundsException(Money.ZERO, Money.ofNaira("5")));

        OperationOutcome outcome = executor.execute(REQUEST, wallet, action);

        assertThat(outcome.replayed()).isFalse();
        assertThat(outcome.rejection()).isInstanceOf(InsufficientFundsException.class);
        verify(records).save(any(IdempotencyRecord.class));
    }

    @Test
    void aRejectionRaisedAfterTheBalanceChangedIsTreatedAsABugAndNotCommitted() {
        when(records.findByWalletIdAndIdempotencyKey(any(), any())).thenReturn(Optional.empty());
        wallet.fund(Money.ofNaira("100"), null, "seed", NOW);
        when(action.get()).thenAnswer(invocation -> {
            wallet.debit(Money.ofNaira("10"), new CardDetails("Spar", "1234"), null, "key-1", NOW);
            throw new DailyDebitLimitExceededException(Money.ofNaira("1"), Money.ZERO);
        });

        assertThatThrownBy(() -> executor.execute(REQUEST, wallet, action)).isInstanceOf(IllegalStateException.class);
        verify(records, never()).save(any());
    }
}
