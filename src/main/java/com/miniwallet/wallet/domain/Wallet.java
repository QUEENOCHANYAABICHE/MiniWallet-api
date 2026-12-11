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
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * A wallet and its balance.
 *
 * <p>The balance has no public setter. The only way to change it is through
 * {@link #fund}, {@link #debit}, {@link #transferOut} and {@link #transferIn}, and each of these
 * returns the {@link Transaction} describing the change. That keeps the rule "every balance
 * change records a transaction" in one place. The caller saves both in the same database
 * transaction.
 *
 * <p>Callers must hold a pessimistic write lock on the row (see
 * {@code WalletRepository#findByIdForUpdate}) before calling any of these methods.
 */
@Entity
@Table(name = "wallets")
public class Wallet {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "username", nullable = false, unique = true, length = 30, updatable = false)
    private String username;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(name = "balance_kobo", nullable = false)
    private long balanceKobo;

    @Enumerated(EnumType.STRING)
    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private Currency currency;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Optimistic-lock version: guards against lost updates if a code path ever skips the row lock. */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected Wallet() {
        // for JPA
    }

    private Wallet(String username, String fullName, Instant createdAt) {
        this.username = normalizeUsername(username);
        this.fullName = Objects.requireNonNull(fullName, "fullName").strip();
        this.balanceKobo = 0;
        this.currency = Currency.NGN;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public static Wallet open(String username, String fullName, Instant now) {
        return new Wallet(username, fullName, now);
    }

    /** Usernames are unique regardless of case, so they are stored in lower case. */
    public static String normalizeUsername(String username) {
        return Objects.requireNonNull(username, "username").strip().toLowerCase(Locale.ROOT);
    }

    public Transaction fund(Money amount, String description, String idempotencyKey, Instant at) {
        credit(amount);
        return Transaction.fund(this, amount, description, idempotencyKey, at);
    }

    public Transaction debit(Money amount, CardDetails card, String description,
                             String idempotencyKey, Instant at) {
        withdraw(amount);
        return Transaction.debit(this, amount, card, description, idempotencyKey, at);
    }

    public Transaction transferOut(Money amount, Wallet destination, UUID transferId, String description,
                                   String idempotencyKey, Instant at) {
        withdraw(amount);
        return Transaction.transferOut(this, amount, destination.getId(), transferId, description,
                idempotencyKey, at);
    }

    public Transaction transferIn(Money amount, Wallet source, UUID transferId, String description, Instant at) {
        credit(amount);
        return Transaction.transferIn(this, amount, source.getId(), transferId, description, at);
    }

    private void credit(Money amount) {
        balanceKobo = balance().plus(amount).kobo();
    }

    private void withdraw(Money amount) {
        Money balance = balance();
        if (amount.isGreaterThan(balance)) {
            throw new InsufficientFundsException(balance, amount);
        }
        balanceKobo = balance.minus(amount).kobo();
    }

    public Money balance() {
        return new Money(balanceKobo);
    }

    public UUID getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getFullName() {
        return fullName;
    }

    public Currency getCurrency() {
        return currency;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
