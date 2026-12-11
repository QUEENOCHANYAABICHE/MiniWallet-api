-- 1. Idempotency records: the persisted outcome of every money-moving request.
--
-- One row per (wallet, Idempotency-Key). It is written in the same database transaction as the
-- balance change it describes, while the wallet row is locked. A retry therefore sees either
-- nothing (the first attempt rolled back, so it is safe to run again) or the committed outcome,
-- which is replayed verbatim. Business rejections (insufficient funds, daily limit) are stored
-- too, so a retried key always gets the same answer, never a later, different one.
CREATE TABLE idempotency_records (
    id                  UUID                     NOT NULL,
    wallet_id           UUID                     NOT NULL,
    idempotency_key     VARCHAR(100)             NOT NULL,
    operation           VARCHAR(20)              NOT NULL,
    request_fingerprint VARCHAR(64)              NOT NULL,
    outcome             VARCHAR(20)              NOT NULL,
    transaction_id      UUID,
    error_code          VARCHAR(50),
    error_message       VARCHAR(500),
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_idempotency_records PRIMARY KEY (id),
    CONSTRAINT uq_idempotency_records_wallet_key UNIQUE (wallet_id, idempotency_key),
    CONSTRAINT fk_idempotency_records_wallet FOREIGN KEY (wallet_id) REFERENCES wallets (id),
    CONSTRAINT fk_idempotency_records_transaction FOREIGN KEY (transaction_id) REFERENCES transactions (id),
    CONSTRAINT ck_idempotency_records_operation CHECK (operation IN ('FUND', 'DEBIT', 'TRANSFER')),
    CONSTRAINT ck_idempotency_records_outcome CHECK (
        (outcome = 'SUCCEEDED' AND transaction_id IS NOT NULL AND error_code IS NULL)
        OR (outcome = 'REJECTED' AND transaction_id IS NULL AND error_code IS NOT NULL)
    )
);

-- Carry over keys from V1, where the fingerprint lived on the transaction itself.
INSERT INTO idempotency_records (id, wallet_id, idempotency_key, operation, request_fingerprint,
                                 outcome, transaction_id, created_at)
SELECT gen_random_uuid(),
       wallet_id,
       idempotency_key,
       CASE type WHEN 'TRANSFER_OUT' THEN 'TRANSFER' ELSE type END,
       request_fingerprint,
       'SUCCEEDED',
       id,
       created_at
FROM transactions
WHERE idempotency_key IS NOT NULL;

ALTER TABLE transactions DROP COLUMN request_fingerprint;

-- 2. A monotonic ledger sequence.
--
-- Entries on one wallet are inserted while its row is locked, so entry_no order is the true
-- order of balance changes. Timestamps can tie or (with clock adjustments) go backwards;
-- entry_no cannot. History and reconciliation order by it.
ALTER TABLE transactions ADD COLUMN entry_no BIGINT GENERATED ALWAYS AS IDENTITY;
ALTER TABLE transactions ADD CONSTRAINT uq_transactions_entry_no UNIQUE (entry_no);

DROP INDEX ix_transactions_wallet_created_at;
CREATE INDEX ix_transactions_wallet_entry_no ON transactions (wallet_id, entry_no DESC);
-- The daily debit limit sums one wallet's debits within a time window.
CREATE INDEX ix_transactions_wallet_type_created_at ON transactions (wallet_id, type, created_at);
