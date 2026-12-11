package com.miniwallet.wallet.service;

import com.miniwallet.shared.error.DomainException;
import com.miniwallet.shared.error.ErrorCode;
import java.util.UUID;

public class WalletNotFoundException extends DomainException {

    private WalletNotFoundException(String message) {
        super(ErrorCode.WALLET_NOT_FOUND, message);
    }

    public static WalletNotFoundException byId(UUID id) {
        return new WalletNotFoundException("Wallet " + id + " was not found");
    }

    public static WalletNotFoundException byUsername(String username) {
        return new WalletNotFoundException("Wallet with username '" + username + "' was not found");
    }
}
