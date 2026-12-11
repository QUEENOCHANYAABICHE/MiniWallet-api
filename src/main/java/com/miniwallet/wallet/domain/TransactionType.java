package com.miniwallet.wallet.domain;

public enum TransactionType {
    FUND(Direction.CREDIT),
    DEBIT(Direction.DEBIT),
    TRANSFER_IN(Direction.CREDIT),
    TRANSFER_OUT(Direction.DEBIT);

    public enum Direction { CREDIT, DEBIT }

    private final Direction direction;

    TransactionType(Direction direction) {
        this.direction = direction;
    }

    public boolean isCredit() {
        return direction == Direction.CREDIT;
    }
}
