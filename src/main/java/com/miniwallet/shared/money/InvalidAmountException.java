package com.miniwallet.shared.money;

import com.miniwallet.shared.error.DomainException;
import com.miniwallet.shared.error.ErrorCode;

public class InvalidAmountException extends DomainException {

    public InvalidAmountException(String message) {
        super(ErrorCode.INVALID_AMOUNT, message);
    }
}
