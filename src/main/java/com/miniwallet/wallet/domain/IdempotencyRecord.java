package com.miniwallet.wallet.domain;

import com.miniwallet.shared.error.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 * The persisted outcome of the first request made with an Idempotency-Key on a wallet.
 *
 * <p>The outcome is stored in domain terms (the transaction it created, or the rule that rejected
 * it), not as raw HTTP bytes. The response is a pure projection of that outcome and of the
 * immutable ledger entry, so a replay reproduces the original response exactly, without tying
 * the database to the wire format.
 */
@Entity
@Immutable
@Table(name = "idempotency_records")
public class IdempotencyRecord {

    public enum Outcome { SUCCEEDED, REJECTED }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "wallet_id", nullable = false, updatable = false)
    private UUID walletId;

    @Column(name = "idempotency_key", nullable = false, length = 100, updatable = false)
    private String idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "operation", nullable = false, length = 20, updatable = false)
    private IdempotentOperation operation;

    @Column(name = "request_fingerprint", nullable = false, length = 64, updatable = false)
    private String requestFingerprint;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, length = 20, updatable = false)
    private Outcome outcome;

    @Column(name = "transaction_id", updatable = false)
    private UUID transactionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "error_code", length = 50, updatable = false)
    private ErrorCode errorCode;

    @Column(name = "error_message", length = 500, updatable = false)
    private String errorMessage;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected IdempotencyRecord() {
        // for JPA
    }

    private IdempotencyRecord(UUID walletId, IdempotencyRequest request, Outcome outcome, Instant createdAt) {
        this.walletId = Objects.requireNonNull(walletId, "walletId");
        this.idempotencyKey = request.key();
        this.operation = request.operation();
        this.requestFingerprint = request.fingerprint();
        this.outcome = outcome;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public static IdempotencyRecord succeeded(UUID walletId, IdempotencyRequest request, UUID transactionId,
                                              Instant at) {
        IdempotencyRecord record = new IdempotencyRecord(walletId, request, Outcome.SUCCEEDED, at);
        record.transactionId = Objects.requireNonNull(transactionId, "transactionId");
        return record;
    }

    public static IdempotencyRecord rejected(UUID walletId, IdempotencyRequest request, ErrorCode errorCode,
                                             String errorMessage, Instant at) {
        IdempotencyRecord record = new IdempotencyRecord(walletId, request, Outcome.REJECTED, at);
        record.errorCode = Objects.requireNonNull(errorCode, "errorCode");
        record.errorMessage = errorMessage;
        return record;
    }

    /** True when the stored request is the same operation with the same body as {@code request}. */
    public boolean matches(IdempotencyRequest request) {
        return operation == request.operation() && requestFingerprint.equals(request.fingerprint());
    }

    public Outcome getOutcome() {
        return outcome;
    }

    public UUID getTransactionId() {
        return transactionId;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }
}
