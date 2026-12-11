package com.miniwallet.wallet.service;

import java.util.UUID;

/**
 * Compares a wallet's stored balance with what its ledger says it should be. Amounts are signed
 * kobo, so a corrupted (negative) ledger total can still be reported.
 *
 * @param runningBalanceBreaks  entries whose balance_after does not follow from the previous entry
 * @param unmatchedTransferLegs transfer entries without their matching opposite leg
 */
public record ReconciliationReport(
        UUID walletId,
        long storedBalanceKobo,
        long ledgerBalanceKobo,
        long latestBalanceAfterKobo,
        long totalCreditsKobo,
        long totalDebitsKobo,
        long transactionCount,
        long runningBalanceBreaks,
        long unmatchedTransferLegs) {

    public boolean balanced() {
        return storedBalanceKobo == ledgerBalanceKobo
                && storedBalanceKobo == latestBalanceAfterKobo
                && runningBalanceBreaks == 0
                && unmatchedTransferLegs == 0;
    }
}
