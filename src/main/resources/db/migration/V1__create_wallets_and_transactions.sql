-- Money is stored as BIGINT kobo (1 naira = 100 kobo): exact integer arithmetic, no rounding.

CREATE TABLE wallets (
    id           UUID                     NOT NULL,
    username     VARCHAR(30)              NOT NULL,
    full_name    VARCHAR(100)             NOT NULL,
    balance_kobo BIGINT                   NOT NULL,
    currency     VARCHAR(3)               NOT NULL,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    version      BIGINT                   NOT NULL,
    CONSTRAINT pk_wallets PRIMARY KEY (id),
    CONSTRAINT uq_wallets_username UNIQUE (username),
    -- Last line of defence: even a buggy code path cannot drive a balance below zero.
    CONSTRAINT ck_wallets_balance_non_negative CHECK (balance_kobo >= 0),
    CONSTRAINT ck_wallets_currency CHECK (currency = 'NGN')
);

CREATE TABLE transactions (
    id                     UUID                     NOT NULL,
    wallet_id              UUID                     NOT NULL,
    type                   VARCHAR(20)              NOT NULL,
    amount_kobo            BIGINT                   NOT NULL,
    balance_after_kobo     BIGINT                   NOT NULL,
    description            VARCHAR(255),
    merchant               VARCHAR(100),
    card_last4             VARCHAR(4),
    counterparty_wallet_id UUID,
    transfer_id            UUID,
    idempotency_key        VARCHAR(100),
    request_fingerprint    VARCHAR(64),
    created_at             TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_transactions PRIMARY KEY (id),
    CONSTRAINT fk_transactions_wallet FOREIGN KEY (wallet_id) REFERENCES wallets (id),
    CONSTRAINT fk_transactions_counterparty FOREIGN KEY (counterparty_wallet_id) REFERENCES wallets (id),
    -- Idempotency keys are scoped per wallet. A replay hits this constraint even if two
    -- requests somehow raced past the application-level check.
    CONSTRAINT uq_transactions_wallet_idempotency_key UNIQUE (wallet_id, idempotency_key),
    CONSTRAINT ck_transactions_type CHECK (type IN ('FUND', 'DEBIT', 'TRANSFER_IN', 'TRANSFER_OUT')),
    CONSTRAINT ck_transactions_amount_positive CHECK (amount_kobo > 0),
    CONSTRAINT ck_transactions_balance_after_non_negative CHECK (balance_after_kobo >= 0),
    CONSTRAINT ck_transactions_debit_has_card CHECK (
        type <> 'DEBIT' OR (merchant IS NOT NULL AND card_last4 IS NOT NULL)
    ),
    CONSTRAINT ck_transactions_transfer_has_counterparty CHECK (
        type NOT IN ('TRANSFER_IN', 'TRANSFER_OUT')
        OR (counterparty_wallet_id IS NOT NULL AND transfer_id IS NOT NULL)
    )
);

-- History (newest first) and the daily debit-limit sum both filter by wallet and time.
CREATE INDEX ix_transactions_wallet_created_at ON transactions (wallet_id, created_at DESC, id DESC);
CREATE INDEX ix_transactions_transfer_id ON transactions (transfer_id);
