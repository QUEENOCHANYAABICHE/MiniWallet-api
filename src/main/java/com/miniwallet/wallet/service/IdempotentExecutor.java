package com.miniwallet.wallet.service;

import com.miniwallet.shared.error.BusinessRuleViolation;
import com.miniwallet.shared.money.Money;
import com.miniwallet.wallet.domain.IdempotencyRecord;
import com.miniwallet.wallet.domain.IdempotencyRequest;
import com.miniwallet.wallet.domain.Transaction;
import com.miniwallet.wallet.domain.Wallet;
import com.miniwallet.wallet.repository.IdempotencyRecordRepository;
import com.miniwallet.wallet.repository.TransactionRepository;
import java.time.Clock;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Runs a money movement at most once per (wallet, Idempotency-Key) and records its outcome.
 *
 * <p><strong>The caller must already hold the row lock on {@code owner}</strong>, inside the
 * database transaction that will apply the change. That ordering is what makes concurrent
 * duplicates safe: a second request with the same key blocks on the lock until the first
 * commits, then finds its record here and replays it. The unique constraint on
 * {@code idempotency_records (wallet_id, idempotency_key)} backs this up at the database level.
 *
 * <p>Outcomes:
 * <ul>
 *   <li>no record: run the action. Success → record SUCCEEDED with the transaction id.
 *       {@link BusinessRuleViolation} → record REJECTED with its code and message.</li>
 *   <li>record with the same fingerprint: replay it without running anything.</li>
 *   <li>record with a different fingerprint: {@link IdempotencyKeyReusedException}.</li>
 * </ul>
 * Any other exception propagates and rolls everything back, record included, so the client can
 * safely retry with the same key.
 */
@Component
public class IdempotentExecutor {

    private static final Logger log = LoggerFactory.getLogger(IdempotentExecutor.class);

    private final IdempotencyRecordRepository records;
    private final TransactionRepository transactions;
    private final Clock clock;

    public IdempotentExecutor(IdempotencyRecordRepository records, TransactionRepository transactions, Clock clock) {
        this.records = records;
        this.transactions = transactions;
        this.clock = clock;
    }

    /**
     * @param owner        the locked wallet the key is scoped to
     * @param otherLocked  other wallets the action may change (for example a transfer destination)
     */
    public OperationOutcome execute(IdempotencyRequest request, Wallet owner, Supplier<Transaction> action,
                                    Wallet... otherLocked) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Idempotent operations must run inside the locking transaction");
        }

        var previous = records.findByWalletIdAndIdempotencyKey(owner.getId(), request.key());
        if (previous.isPresent()) {
            return replay(previous.get(), request, owner);
        }

        List<Wallet> touched = concat(owner, otherLocked);
        List<Money> balancesBefore = touched.stream().map(Wallet::balance).toList();
        try {
            Transaction created = action.get();
            records.save(IdempotencyRecord.succeeded(owner.getId(), request, created.getId(), clock.instant()));
            log.atInfo().setMessage("Wallet operation succeeded")
                    .addKeyValue("operation", request.operation())
                    .addKeyValue("walletId", owner.getId())
                    .addKeyValue("transactionId", created.getId())
                    .addKeyValue("amount", created.amount().toNairaString())
                    .log();
            return OperationOutcome.succeeded(created, false);
        } catch (BusinessRuleViolation rejection) {
            // The transaction is about to commit with the rejection recorded. That is only safe if
            // the rule fired before anything changed; fail loudly (and roll back) otherwise.
            List<Money> balancesAfter = touched.stream().map(Wallet::balance).toList();
            if (!balancesAfter.equals(balancesBefore)) {
                throw new IllegalStateException("Business rule rejected after a balance changed", rejection);
            }
            records.save(IdempotencyRecord.rejected(
                    owner.getId(), request, rejection.code(), rejection.getMessage(), clock.instant()));
            log.atInfo().setMessage("Wallet operation rejected")
                    .addKeyValue("operation", request.operation())
                    .addKeyValue("walletId", owner.getId())
                    .addKeyValue("code", rejection.code())
                    .log();
            return OperationOutcome.rejected(rejection);
        }
    }

    private OperationOutcome replay(IdempotencyRecord record, IdempotencyRequest request, Wallet owner) {
        if (!record.matches(request)) {
            log.atWarn().setMessage("Idempotency key reused for a different request")
                    .addKeyValue("operation", request.operation())
                    .addKeyValue("walletId", owner.getId())
                    .log();
            throw new IdempotencyKeyReusedException(request.key());
        }
        log.atInfo().setMessage("Replaying idempotent wallet operation")
                .addKeyValue("operation", request.operation())
                .addKeyValue("walletId", owner.getId())
                .addKeyValue("outcome", record.getOutcome())
                .log();
        return switch (record.getOutcome()) {
            case SUCCEEDED -> OperationOutcome.succeeded(
                    transactions.findById(record.getTransactionId()).orElseThrow(() -> new IllegalStateException(
                            "Idempotency record points at missing transaction " + record.getTransactionId())),
                    true);
            case REJECTED -> OperationOutcome.rejected(
                    BusinessRuleViolation.replayOf(record.getErrorCode(), record.getErrorMessage()));
        };
    }

    private static List<Wallet> concat(Wallet owner, Wallet[] others) {
        return Stream.concat(Stream.of(owner), Arrays.stream(others)).toList();
    }
}
