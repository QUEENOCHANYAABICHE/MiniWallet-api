package com.miniwallet.wallet.service;

import com.miniwallet.shared.error.BusinessRuleViolation;
import com.miniwallet.wallet.domain.Transaction;
import java.util.Objects;

/**
 * What an idempotent operation produced: either the ledger entry it created or the business rule
 * that rejected it, and whether this is a replay of an earlier request with the same key.
 *
 * <p>Rejections are returned rather than thrown from the transactional service method, so that
 * the transaction commits and the rejection is durably recorded against the Idempotency-Key.
 */
public record OperationOutcome(Transaction transaction, BusinessRuleViolation rejection, boolean replayed) {

    public OperationOutcome {
        if ((transaction == null) == (rejection == null)) {
            throw new IllegalArgumentException("exactly one of transaction or rejection must be set");
        }
    }

    static OperationOutcome succeeded(Transaction transaction, boolean replayed) {
        return new OperationOutcome(Objects.requireNonNull(transaction), null, replayed);
    }

    static OperationOutcome rejected(BusinessRuleViolation rejection) {
        return new OperationOutcome(null, Objects.requireNonNull(rejection), rejection.replayed());
    }

    /** The created transaction, or the recorded rejection thrown for the web layer to report. */
    public Transaction orThrow() {
        if (rejection != null) {
            throw rejection;
        }
        return transaction;
    }
}
