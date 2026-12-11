package com.miniwallet.wallet.repository;

import com.miniwallet.wallet.domain.Transaction;
import com.miniwallet.wallet.domain.TransactionType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

    Page<Transaction> findByWalletId(UUID walletId, Pageable pageable);

    /** The most recent ledger entry of a wallet (highest entry number). */
    Optional<Transaction> findFirstByWalletIdOrderByEntryNoDesc(UUID walletId);

    @Query("""
            select coalesce(sum(t.amountKobo), 0)
            from Transaction t
            where t.walletId = :walletId
              and t.type = :type
              and t.createdAt >= :from
              and t.createdAt < :to
            """)
    long sumAmountKobo(@Param("walletId") UUID walletId,
                       @Param("type") TransactionType type,
                       @Param("from") Instant from,
                       @Param("to") Instant to);

    @Query("""
            select t.type as type, sum(t.amountKobo) as totalKobo, count(t) as count
            from Transaction t
            where t.walletId = :walletId
            group by t.type
            """)
    List<TypeTotal> totalsByType(@Param("walletId") UUID walletId);

    /**
     * Counts entries whose {@code balance_after} is not the previous entry's {@code balance_after}
     * plus (credit) or minus (debit) its own amount. Any non-zero result means the ledger was
     * altered or an entry was written without the wallet lock.
     */
    @Query(nativeQuery = true, value = """
            select count(*)
            from (select balance_after_kobo,
                         coalesce(lag(balance_after_kobo) over (order by entry_no), 0)
                             + case when type in ('FUND', 'TRANSFER_IN') then amount_kobo else -amount_kobo end
                             as expected_balance_after_kobo
                  from transactions
                  where wallet_id = :walletId) entries
            where balance_after_kobo <> expected_balance_after_kobo
            """)
    long countRunningBalanceBreaks(@Param("walletId") UUID walletId);

    /**
     * Counts this wallet's transfer legs that have no matching opposite leg (same transfer id,
     * the counterparty wallet, the same amount, the opposite direction).
     */
    @Query(nativeQuery = true, value = """
            select count(*)
            from transactions t
            where t.wallet_id = :walletId
              and t.transfer_id is not null
              and not exists (select 1
                              from transactions o
                              where o.transfer_id = t.transfer_id
                                and o.wallet_id = t.counterparty_wallet_id
                                and o.counterparty_wallet_id = t.wallet_id
                                and o.amount_kobo = t.amount_kobo
                                and o.type = case t.type when 'TRANSFER_OUT' then 'TRANSFER_IN'
                                                         else 'TRANSFER_OUT' end)
            """)
    long countUnmatchedTransferLegs(@Param("walletId") UUID walletId);

    /** Per-type totals for one wallet, used for reconciliation. */
    interface TypeTotal {
        TransactionType getType();

        Long getTotalKobo();

        Long getCount();
    }
}
