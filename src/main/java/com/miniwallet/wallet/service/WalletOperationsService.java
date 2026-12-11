package com.miniwallet.wallet.service;

import com.miniwallet.wallet.domain.Wallet;
import com.miniwallet.wallet.repository.TransactionRepository;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Funds and card debits on a single wallet.
 *
 * <p>Each operation runs in one database transaction:
 * <ol>
 *   <li>lock the wallet row ({@code SELECT ... FOR UPDATE}), so operations on the wallet run one
 *       at a time,</li>
 *   <li>replay the recorded outcome if this Idempotency-Key was already used,</li>
 *   <li>otherwise check the business rules, change the balance, insert the ledger entry and the
 *       idempotency record.</li>
 * </ol>
 * The balance update, the ledger entry and the idempotency record commit together or not at all.
 */
@Service
public class WalletOperationsService {

    private final WalletService walletService;
    private final TransactionRepository transactions;
    private final IdempotentExecutor idempotent;
    private final DailyDebitLimitPolicy dailyDebitLimit;
    private final Clock clock;

    public WalletOperationsService(WalletService walletService,
                                   TransactionRepository transactions,
                                   IdempotentExecutor idempotent,
                                   DailyDebitLimitPolicy dailyDebitLimit,
                                   Clock clock) {
        this.walletService = walletService;
        this.transactions = transactions;
        this.idempotent = idempotent;
        this.dailyDebitLimit = dailyDebitLimit;
        this.clock = clock;
    }

    @Transactional
    public OperationOutcome fund(FundCommand command) {
        Wallet wallet = walletService.lockForUpdate(command.walletId());
        return idempotent.execute(command.idempotencyRequest(), wallet, () -> transactions.save(
                wallet.fund(command.amount(), command.description(), command.idempotencyKey(), clock.instant())));
    }

    @Transactional
    public OperationOutcome debit(DebitCommand command) {
        Wallet wallet = walletService.lockForUpdate(command.walletId());
        return idempotent.execute(command.idempotencyRequest(), wallet, () -> {
            dailyDebitLimit.check(wallet.getId(), command.amount());
            return transactions.save(wallet.debit(command.amount(), command.card(), command.description(),
                    command.idempotencyKey(), clock.instant()));
        });
    }
}
