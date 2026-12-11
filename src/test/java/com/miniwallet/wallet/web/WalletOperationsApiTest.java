package com.miniwallet.wallet.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.miniwallet.support.ApiTestSupport;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class WalletOperationsApiTest extends ApiTestSupport {

    @Autowired
    JdbcTemplate jdbc;

    // --- Required test 1 -------------------------------------------------------------------

    @Test
    void debitLargerThanBalanceIsRejectedAndBalanceIsUnchanged() throws Exception {
        String walletId = createFundedWallet("100.00");

        debit(walletId, newKey(), """
                {"amount": 100.01, "merchant": "Jumia", "cardLast4": "4242"}""")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"));

        assertThat(balanceOf(walletId)).isEqualTo("100.00");
        mvc.perform(get(WALLETS + "/" + walletId + "/transactions"))
                .andExpect(jsonPath("$.totalItems").value(1)); // only the initial funding
    }

    // --- Required test 2 -------------------------------------------------------------------

    @Test
    void replayingAFundRequestWithTheSameKeyCreditsOnlyOnce() throws Exception {
        String walletId = createWallet();
        String key = newKey();
        String body = """
                {"amount": 2500.75, "description": "salary"}""";

        String first = fund(walletId, key, body)
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "false"))
                .andReturn().getResponse().getContentAsString();

        String replay = fund(walletId, key, body)
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andReturn().getResponse().getContentAsString();

        assertThat(replay).isEqualTo(first); // the original response, byte for byte
        assertThat(balanceOf(walletId)).isEqualTo("2500.75");
        mvc.perform(get(WALLETS + "/" + walletId + "/transactions"))
                .andExpect(jsonPath("$.totalItems").value(1));
    }

    @Test
    void reusingAKeyWithADifferentBodyIsRejected() throws Exception {
        String walletId = createWallet();
        String key = newKey();
        fund(walletId, key, "{\"amount\": 10}").andExpect(status().isCreated());

        fund(walletId, key, "{\"amount\": 11}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));

        assertThat(balanceOf(walletId)).isEqualTo("10.00");
    }

    @Test
    void theSameKeyMayBeUsedIndependentlyOnDifferentWallets() throws Exception {
        String a = createWallet();
        String b = createWallet();
        String key = newKey();

        fund(a, key, "{\"amount\": 10}").andExpect(header().string("Idempotent-Replayed", "false"));
        fund(b, key, "{\"amount\": 10}").andExpect(header().string("Idempotent-Replayed", "false"));

        assertThat(balanceOf(a)).isEqualTo("10.00");
        assertThat(balanceOf(b)).isEqualTo("10.00");
    }

    @Test
    void successfulDebitReducesBalanceAndRecordsCardDetails() throws Exception {
        String walletId = createFundedWallet("100.00");

        debit(walletId, newKey(), """
                {"amount": "30.10", "merchant": "Spar", "cardLast4": "0007", "description": "groceries"}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("DEBIT"))
                .andExpect(jsonPath("$.amount").value("30.10"))
                .andExpect(jsonPath("$.balanceAfter").value("69.90"))
                .andExpect(jsonPath("$.merchant").value("Spar"))
                .andExpect(jsonPath("$.cardLast4").value("0007"));

        assertThat(balanceOf(walletId)).isEqualTo("69.90");
    }

    @Test
    void debitCanSpendTheExactBalance() throws Exception {
        String walletId = createFundedWallet("50.00");
        debit(walletId, newKey(), """
                {"amount": 50, "merchant": "Spar", "cardLast4": "1234"}""")
                .andExpect(status().isCreated());
        assertThat(balanceOf(walletId)).isEqualTo("0.00");
    }

    @Test
    void operationsOnUnknownWalletReturnNotFound() throws Exception {
        fund("6f1c1b55-8f53-4d3c-9b39-6c43f5d2b0a1", newKey(), "{\"amount\": 1}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("WALLET_NOT_FOUND"));
    }

    @Nested
    class Validation {

        @ParameterizedTest
        @ValueSource(strings = {"10.005", "0", "-5", "1000000.01", "null"})
        void rejectsInvalidAmounts(String amount) throws Exception {
            String walletId = createWallet();
            fund(walletId, newKey(), "{\"amount\": " + amount + "}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.errors[*].field", hasItem("amount")));
            assertThat(balanceOf(walletId)).isEqualTo("0.00");
        }

        @Test
        void acceptsTheMaximumAmount() throws Exception {
            String walletId = createWallet();
            fund(walletId, newKey(), "{\"amount\": 1000000.00}").andExpect(status().isCreated());
        }

        @ParameterizedTest
        @ValueSource(strings = {"123", "12345", "12a4", "    "})
        void cardLast4MustBeExactlyFourDigits(String last4) throws Exception {
            String walletId = createFundedWallet("100");
            debit(walletId, newKey(), """
                    {"amount": 1, "merchant": "Spar", "cardLast4": "%s"}""".formatted(last4))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[*].field", hasItem("cardLast4")));
        }

        @Test
        void merchantIsRequiredForDebits() throws Exception {
            String walletId = createFundedWallet("100");
            debit(walletId, newKey(), """
                    {"amount": 1, "cardLast4": "1234"}""")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[*].field", hasItem("merchant")));
        }

        @Test
        void idempotencyKeyHeaderIsRequired() throws Exception {
            String walletId = createWallet();
            fund(walletId, null, "{\"amount\": 1}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("Idempotency-Key"));
        }

        @Test
        void malformedJsonIsRejected() throws Exception {
            String walletId = createWallet();
            fund(walletId, newKey(), "{\"amount\": ")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        }
    }

    @Nested
    class History {

        @Test
        void isNewestFirstAndPaginated() throws Exception {
            String walletId = createWallet();
            for (int i = 1; i <= 5; i++) {
                fund(walletId, newKey(), "{\"amount\": " + i + "}").andExpect(status().isCreated());
            }

            String page0 = mvc.perform(get(WALLETS + "/" + walletId + "/transactions?page=0&size=2"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalItems").value(5))
                    .andExpect(jsonPath("$.totalPages").value(3))
                    .andExpect(jsonPath("$.hasNext").value(true))
                    .andReturn().getResponse().getContentAsString();
            assertThat(JsonPath.<java.util.List<String>>read(page0, "$.items[*].amount"))
                    .containsExactly("5.00", "4.00");

            mvc.perform(get(WALLETS + "/" + walletId + "/transactions?page=2&size=2"))
                    .andExpect(jsonPath("$.items[0].amount").value("1.00"))
                    .andExpect(jsonPath("$.hasNext").value(false));
        }

        @Test
        void rejectsOutOfRangePageSize() throws Exception {
            String walletId = createWallet();
            mvc.perform(get(WALLETS + "/" + walletId + "/transactions?size=500"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("size"));
        }

        @Test
        void unknownWalletReturnsNotFound() throws Exception {
            mvc.perform(get(WALLETS + "/6f1c1b55-8f53-4d3c-9b39-6c43f5d2b0a1/transactions"))
                    .andExpect(status().isNotFound());
        }
    }

    @Nested
    class DailyDebitLimit {

        @Test
        void rejectsDebitsBeyondTwoHundredThousandPerDay() throws Exception {
            String walletId = createFundedWallet("500000");
            debit(walletId, newKey(), """
                    {"amount": 150000, "merchant": "Spar", "cardLast4": "1234"}""")
                    .andExpect(status().isCreated());

            debit(walletId, newKey(), """
                    {"amount": 50000.01, "merchant": "Spar", "cardLast4": "1234"}""")
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("DAILY_DEBIT_LIMIT_EXCEEDED"));

            debit(walletId, newKey(), """
                    {"amount": 50000, "merchant": "Spar", "cardLast4": "1234"}""")
                    .andExpect(status().isCreated());

            assertThat(balanceOf(walletId)).isEqualTo("300000.00");
        }
    }

    @Nested
    class Reconciliation {

        @Test
        void ledgerAddsUpToStoredBalance() throws Exception {
            String a = createFundedWallet("1000");
            String b = createWallet();
            debit(a, newKey(), """
                    {"amount": 99.99, "merchant": "Spar", "cardLast4": "1234"}""");
            transfer(a, newKey(), """
                    {"toWalletId": "%s", "amount": 400.01}""".formatted(b));

            mvc.perform(get(WALLETS + "/" + a + "/reconciliation"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.balanced").value(true))
                    .andExpect(jsonPath("$.storedBalance").value("500.00"))
                    .andExpect(jsonPath("$.ledgerBalance").value("500.00"))
                    .andExpect(jsonPath("$.transactionCount").value(3));
            mvc.perform(get(WALLETS + "/" + b + "/reconciliation"))
                    .andExpect(jsonPath("$.balanced").value(true))
                    .andExpect(jsonPath("$.storedBalance").value("400.01"))
                    .andExpect(jsonPath("$.runningBalanceBreaks").value(0))
                    .andExpect(jsonPath("$.unmatchedTransferLegs").value(0));
        }

        @Test
        void detectsABalanceChangedOutsideTheLedger() throws Exception {
            String walletId = createFundedWallet("100");
            jdbc.update("UPDATE wallets SET balance_kobo = balance_kobo + 1 WHERE id = ?::uuid", walletId);

            mvc.perform(get(WALLETS + "/" + walletId + "/reconciliation"))
                    .andExpect(jsonPath("$.balanced").value(false))
                    .andExpect(jsonPath("$.storedBalance").value("100.01"))
                    .andExpect(jsonPath("$.ledgerBalance").value("100.00"));
        }

        @Test
        void detectsATamperedLedgerEntry() throws Exception {
            String walletId = createFundedWallet("100");
            debit(walletId, newKey(), """
                    {"amount": 40, "merchant": "Spar", "cardLast4": "1234"}""").andExpect(status().isCreated());
            // Rewrite the first entry's amount: totals and the running balance no longer agree.
            jdbc.update("""
                    UPDATE transactions SET amount_kobo = 20000
                    WHERE wallet_id = ?::uuid AND type = 'FUND'""", walletId);

            mvc.perform(get(WALLETS + "/" + walletId + "/reconciliation"))
                    .andExpect(jsonPath("$.balanced").value(false))
                    .andExpect(jsonPath("$.runningBalanceBreaks").value(1));
        }

        @Test
        void detectsATransferLegWithoutItsCounterpart() throws Exception {
            String a = createFundedWallet("100");
            String b = createWallet();
            transfer(a, newKey(), """
                    {"toWalletId": "%s", "amount": 25}""".formatted(b)).andExpect(status().isCreated());
            jdbc.update("UPDATE transactions SET amount_kobo = 2400, balance_after_kobo = 2400 "
                    + "WHERE wallet_id = ?::uuid AND type = 'TRANSFER_IN'", b);

            mvc.perform(get(WALLETS + "/" + a + "/reconciliation"))
                    .andExpect(jsonPath("$.balanced").value(false))
                    .andExpect(jsonPath("$.unmatchedTransferLegs").value(1));
        }
    }
}
