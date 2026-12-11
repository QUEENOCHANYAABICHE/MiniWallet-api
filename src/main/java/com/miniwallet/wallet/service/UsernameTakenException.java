package com.miniwallet.wallet.service;

import com.miniwallet.shared.error.DomainException;
import com.miniwallet.shared.error.ErrorCode;

public class UsernameTakenException extends DomainException {

    public UsernameTakenException(String username) {
        super(ErrorCode.USERNAME_TAKEN, "Username '" + username + "' is already taken");
    }
}
