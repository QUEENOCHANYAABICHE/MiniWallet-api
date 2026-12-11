package com.miniwallet.wallet.domain;

import com.miniwallet.shared.money.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 * An immutable ledger entry: one balance change on one wallet.
 *
 * <p>Created only by {@link Wallet}, at the moment the balance changes. Never updated or deleted,
 * so a wallet's history always adds up to its balance (see the reconciliation endpoint).
 */
@Entity
@Immutable
@Table(name = "transactions")
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "wallet_id", nullable = false, updatable = false)
    private UUID walletId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20, updatable = false)
    private TransactionType type;

    @Column(name = "amount_kobo", nullable = false, updatable = false)
    private long amountKobo;

    @Column(name = "balance_after_kobo", nullable = false, updatable = false)
    private long balanceAfterKobo;

    @Column(name = "description", length = 255, updatable = false)
    private String description;

    @Column(name = "merchant", length = 100, updatable = false)
    private String merchant;

    @Column(name = "card_last4", length = 4, updatable = false)
    private String cardLast4;

    @Column(name = "counterparty_wallet_id", updatable = false)
    private UUID counterpartyWalletId;

    @Column(name = "transfer_id", updatable = false)
    private UUID transferId;

    @Column(name = "idempotency_key", length = 100, updatable = false)
    private String idempotencyKey;

    /**
     * Position in the ledger, assigned by the database ({@code GENERATED ALWAYS AS IDENTITY}).
     * Used only for ordering in queries, so it is not read back after insert.
     */
    @Column(name = "entry_no", insertable = false, updatable = false)
    private Long entryNo;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Transaction() {
        // for JPA
    }

    private Transaction(Wallet wallet, TransactionType type, Money amount, String description,
                        String idempotencyKey, Instant createdAt) {
        this.walletId = wallet.getId();
        this.type = type;
        this.amountKobo = amount.kobo();
        this.balanceAfterKobo = wallet.balance().kobo();
        this.description = description;
        this.idempotencyKey = idempotencyKey;
        this.createdAt = createdAt;
    }

    static Transaction fund(Wallet wallet, Money amount, String description,
                            String idempotencyKey, Instant at) {
        return new Transaction(wallet, TransactionType.FUND, amount, description, idempotencyKey, at);
    }

    static Transaction debit(Wallet wallet, Money amount, CardDetails card, String description,
                             String idempotencyKey, Instant at) {
        Transaction tx = new Transaction(wallet, TransactionType.DEBIT, amount, description, idempotencyKey, at);
        tx.merchant = card.merchant();
        tx.cardLast4 = card.cardLast4();
        return tx;
    }

    static Transaction transferOut(Wallet wallet, Money amount, UUID destinationId, UUID transferId,
                                   String description, String idempotencyKey, Instant at) {
        Transaction tx = new Transaction(wallet, TransactionType.TRANSFER_OUT, amount, description,
                idempotencyKey, at);
        tx.counterpartyWalletId = destinationId;
        tx.transferId = transferId;
        return tx;
    }

    static Transaction transferIn(Wallet wallet, Money amount, UUID sourceId, UUID transferId,
                                  String description, Instant at) {
        Transaction tx = new Transaction(wallet, TransactionType.TRANSFER_IN, amount, description, null, at);
        tx.counterpartyWalletId = sourceId;
        tx.transferId = transferId;
        return tx;
    }

    public UUID getId() {
        return id;
    }

    public UUID getWalletId() {
        return walletId;
    }

    public TransactionType getType() {
        return type;
    }

    public Money amount() {
        return new Money(amountKobo);
    }

    public Money balanceAfter() {
        return new Money(balanceAfterKobo);
    }

    public Optional<String> description() {
        return Optional.ofNullable(description);
    }

    public Optional<String> merchant() {
        return Optional.ofNullable(merchant);
    }

    public Optional<String> cardLast4() {
        return Optional.ofNullable(cardLast4);
    }

    public Optional<UUID> counterpartyWalletId() {
        return Optional.ofNullable(counterpartyWalletId);
    }

    public Optional<UUID> transferId() {
        return Optional.ofNullable(transferId);
    }

    public Optional<String> idempotencyKey() {
        return Optional.ofNullable(idempotencyKey);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
