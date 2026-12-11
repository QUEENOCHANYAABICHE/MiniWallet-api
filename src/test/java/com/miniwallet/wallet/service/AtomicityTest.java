package com.miniwallet.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.miniwallet.shared.money.Money;
import com.miniwallet.support.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Proves that the balance change, the ledger entries and the idempotency record commit together
 * or not at all. Failures are injected inside PostgreSQL with triggers, so the database itself
 * aborts the transaction part-way through, exactly as a constraint violation or crash would.
 */
@IntegrationTest
class AtomicityTest {

    private static final String FAILING_DESCRIPTION = "__inject_failure__";

    @Autowired
    WalletService wallets;
    @Autowired
    WalletOperationsService operations;
    @Autowired
    TransferService transfers;
    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void dropTriggers() {
        jdbc.execute("DROP TRIGGER IF EXISTS fail_transfer_in ON transactions");
        jdbc.execute("DROP TRIGGER IF EXISTS fail_idempotency_record ON idempotency_records");
        jdbc.execute("DROP FUNCTION IF EXISTS inject_failure()");
    }

    @Test
    void aTransferWhoseCreditLegFailsLeavesBothWalletsAndTheLedgerUntouched() {
        UUID source = fundedWallet("500.00");
        UUID destination = fundedWallet("100.00");
        failInserts("transactions", "fail_transfer_in",
                "NEW.type = 'TRANSFER_IN' AND NEW.description = '" + FAILING_DESCRIPTION + "'");
        TransferCommand command = new TransferCommand(source, destination, UUID.randomUUID().toString(),
                Money.ofNaira("200.00"), FAILING_DESCRIPTION);

        assertThatThrownBy(() -> transfers.transfer(command)).isInstanceOf(DataAccessException.class);

        assertThat(wallets.getById(source).balance()).isEqualTo(Money.ofNaira("500.00"));
        assertThat(wallets.getById(destination).balance()).isEqualTo(Money.ofNaira("100.00"));
        assertThat(ledgerEntries(source)).isEqualTo(1);       // only the initial funding
        assertThat(ledgerEntries(destination)).isEqualTo(1);
        assertThat(idempotencyRecords(source, command.idempotencyKey())).isZero();

        // Nothing was recorded, so a retry with the same key runs for real once the fault is gone.
        dropTriggers();
        OperationOutcome retry = transfers.transfer(command);
        assertThat(retry.replayed()).isFalse();
        assertThat(wallets.getById(source).balance()).isEqualTo(Money.ofNaira("300.00"));
        assertThat(wallets.getById(destination).balance()).isEqualTo(Money.ofNaira("300.00"));
    }

    @Test
    void aFundWhoseIdempotencyRecordFailsDoesNotCreditTheWallet() {
        UUID walletId = wallets.create("u_" + shortId(), "Atomicity").getId();
        String key = "fail-" + UUID.randomUUID();
        failInserts("idempotency_records", "fail_idempotency_record", "NEW.idempotency_key = '" + key + "'");

        assertThatThrownBy(() -> operations.fund(new FundCommand(walletId, key, Money.ofNaira("75.00"), null)))
                .isInstanceOf(DataAccessException.class);

        assertThat(wallets.getById(walletId).balance()).isEqualTo(Money.ZERO);
        assertThat(ledgerEntries(walletId)).isZero();
    }

    private void failInserts(String table, String trigger, String condition) {
        jdbc.execute("""
                CREATE OR REPLACE FUNCTION inject_failure() RETURNS trigger AS $$
                BEGIN
                    IF %s THEN
                        RAISE EXCEPTION 'injected failure';
                    END IF;
                    RETURN NEW;
                END $$ LANGUAGE plpgsql""".formatted(condition));
        jdbc.execute("CREATE TRIGGER " + trigger + " BEFORE INSERT ON " + table
                + " FOR EACH ROW EXECUTE FUNCTION inject_failure()");
    }

    private UUID fundedWallet(String amount) {
        UUID id = wallets.create("u_" + shortId(), "Atomicity").getId();
        operations.fund(new FundCommand(id, UUID.randomUUID().toString(), Money.ofNaira(amount), null));
        return id;
    }

    private long ledgerEntries(UUID walletId) {
        return jdbc.queryForObject("SELECT count(*) FROM transactions WHERE wallet_id = ?", Long.class, walletId);
    }

    private long idempotencyRecords(UUID walletId, String key) {
        return jdbc.queryForObject("SELECT count(*) FROM idempotency_records WHERE wallet_id = ? AND idempotency_key = ?",
                Long.class, walletId, key);
    }

    private static String shortId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
