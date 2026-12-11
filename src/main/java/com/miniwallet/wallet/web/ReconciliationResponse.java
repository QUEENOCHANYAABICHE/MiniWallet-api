package com.miniwallet.wallet.web;

import com.miniwallet.wallet.service.ReconciliationReport;
import java.math.BigDecimal;
import java.util.UUID;

public record ReconciliationResponse(
        UUID walletId,
        boolean balanced,
        String storedBalance,
        String ledgerBalance,
        String latestBalanceAfter,
        String totalCredits,
        String totalDebits,
        long transactionCount,
        long runningBalanceBreaks,
        long unmatchedTransferLegs) {

    static ReconciliationResponse from(ReconciliationReport report) {
        return new ReconciliationResponse(
                report.walletId(),
                report.balanced(),
                naira(report.storedBalanceKobo()),
                naira(report.ledgerBalanceKobo()),
                naira(report.latestBalanceAfterKobo()),
                naira(report.totalCreditsKobo()),
                naira(report.totalDebitsKobo()),
                report.transactionCount(),
                report.runningBalanceBreaks(),
                report.unmatchedTransferLegs());
    }

    private static String naira(long kobo) {
        return BigDecimal.valueOf(kobo, 2).toPlainString();
    }
}
