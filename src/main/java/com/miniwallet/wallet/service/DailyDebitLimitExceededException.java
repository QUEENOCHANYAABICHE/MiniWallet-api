package com.miniwallet.wallet.service;

import com.miniwallet.shared.error.BusinessRuleViolation;
import com.miniwallet.shared.error.ErrorCode;
import com.miniwallet.shared.money.Money;

public class DailyDebitLimitExceededException extends BusinessRuleViolation {

    public DailyDebitLimitExceededException(Money limit, Money remaining) {
        super(ErrorCode.DAILY_DEBIT_LIMIT_EXCEEDED,
                "Daily debit limit of " + limit.toNairaString() + " exceeded; "
                        + remaining.toNairaString() + " remaining today");
    }
}
