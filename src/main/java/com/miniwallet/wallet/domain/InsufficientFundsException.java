package com.miniwallet.wallet.domain;

import com.miniwallet.shared.error.BusinessRuleViolation;
import com.miniwallet.shared.error.ErrorCode;
import com.miniwallet.shared.money.Money;

public class InsufficientFundsException extends BusinessRuleViolation {

    public InsufficientFundsException(Money balance, Money requested) {
        super(ErrorCode.INSUFFICIENT_FUNDS,
                "Insufficient funds: balance is " + balance.toNairaString()
                        + ", requested " + requested.toNairaString());
    }
}
