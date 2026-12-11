package com.miniwallet.shared.error;

/**
 * A request that was valid but refused by a business rule (insufficient funds, daily limit).
 *
 * <p>Unlike validation errors, these are a legitimate <em>outcome</em> of an idempotent
 * operation: they are recorded against the Idempotency-Key and replayed on retry, so the same
 * key never gets a rejection first and a success later.
 *
 * <p>Implementations must be thrown <strong>before</strong> any state is changed. The operation
 * still commits (to persist the recorded rejection), so a rule checked after a mutation would
 * leak that mutation. {@code IdempotentExecutor} verifies this.
 */
public class BusinessRuleViolation extends DomainException {

    private final boolean replayed;

    protected BusinessRuleViolation(ErrorCode code, String message) {
        this(code, message, false);
    }

    private BusinessRuleViolation(ErrorCode code, String message, boolean replayed) {
        super(code, message);
        this.replayed = replayed;
    }

    /** Rebuilds a rejection recorded by an earlier request with the same Idempotency-Key. */
    public static BusinessRuleViolation replayOf(ErrorCode code, String message) {
        return new BusinessRuleViolation(code, message, true);
    }

    public boolean replayed() {
        return replayed;
    }
}
