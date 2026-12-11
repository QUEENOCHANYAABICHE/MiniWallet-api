package com.miniwallet.wallet.service;

import com.miniwallet.wallet.domain.Transaction;
import com.miniwallet.wallet.domain.Wallet;
import com.miniwallet.wallet.repository.TransactionRepository;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransactionQueryService {

    /** Newest first, by ledger sequence: unique and monotonic, so pages are stable. */
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("entryNo"));

    private final WalletService walletService;
    private final TransactionRepository transactions;

    public TransactionQueryService(WalletService walletService, TransactionRepository transactions) {
        this.walletService = walletService;
        this.transactions = transactions;
    }

    @Transactional(readOnly = true)
    public Page<Transaction> history(UUID walletId, int page, int size) {
        walletService.ensureExists(walletId);
        return transactions.findByWalletId(walletId, PageRequest.of(page, size, NEWEST_FIRST));
    }

    /**
     * Checks the wallet's ledger four ways: stored balance = credits - debits, stored balance =
     * the latest entry's balance_after, every entry's balance_after follows from the one before,
     * and every transfer leg has its matching opposite leg.
     *
     * <p>REPEATABLE_READ makes the wallet row and the ledger totals come from one snapshot, so a
     * transaction committed between the two reads cannot cause a false mismatch.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReconciliationReport reconcile(UUID walletId) {
        Wallet wallet = walletService.getById(walletId);

        long credits = 0;
        long debits = 0;
        long count = 0;
        for (var total : transactions.totalsByType(walletId)) {
            if (total.getType().isCredit()) {
                credits += total.getTotalKobo();
            } else {
                debits += total.getTotalKobo();
            }
            count += total.getCount();
        }

        long latestBalanceAfter = transactions.findFirstByWalletIdOrderByEntryNoDesc(walletId)
                .map(tx -> tx.balanceAfter().kobo())
                .orElse(0L);

        return new ReconciliationReport(walletId, wallet.balance().kobo(), credits - debits,
                latestBalanceAfter, credits, debits, count,
                transactions.countRunningBalanceBreaks(walletId),
                transactions.countUnmatchedTransferLegs(walletId));
    }
}
