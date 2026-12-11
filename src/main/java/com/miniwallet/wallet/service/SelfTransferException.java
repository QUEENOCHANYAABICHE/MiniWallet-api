package com.miniwallet.wallet.service;

import com.miniwallet.shared.error.DomainException;
import com.miniwallet.shared.error.ErrorCode;

public class SelfTransferException extends DomainException {

    public SelfTransferException() {
        super(ErrorCode.SELF_TRANSFER, "A wallet cannot transfer to itself");
    }
}
