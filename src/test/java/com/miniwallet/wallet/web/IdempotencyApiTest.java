package com.miniwallet.wallet.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.miniwallet.support.ApiTestSupport;
import org.junit.jupiter.api.Test;

/** Idempotency semantics beyond the basic replay covered in {@link WalletOperationsApiTest}. */
class IdempotencyApiTest extends ApiTestSupport {

    @Test
    void aRejectedDebitIsReplayedAsRejectedEvenAfterTheWalletIsFunded() throws Exception {
        String walletId = createFundedWallet("10.00");
        String key = newKey();
        String body = """
                {"amount": 50, "merchant": "Spar", "cardLast4": "1234"}""";

        String original = debit(walletId, key, body)
                .andExpect(status().isUnprocessableContent())
                .andExpect(header().string("Idempotent-Replayed", "false"))
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"))
                .andReturn().getResponse().getContentAsString();

        fund(walletId, newKey(), "{\"amount\": 100}").andExpect(status().isCreated());

        // Same key, same body: the original answer, not a late success hours after a decline.
        String replay = debit(walletId, key, body)
                .andExpect(status().isUnprocessableContent())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andReturn().getResponse().getContentAsString();

        assertThat(replay).isEqualTo(original);
        assertThat(balanceOf(walletId)).isEqualTo("110.00");
    }

    @Test
    void aNewKeyIsEvaluatedAgainstTheCurrentBalance() throws Exception {
        String walletId = createFundedWallet("10.00");
        String body = """
                {"amount": 50, "merchant": "Spar", "cardLast4": "1234"}""";
        debit(walletId, newKey(), body).andExpect(status().isUnprocessableContent());

        fund(walletId, newKey(), "{\"amount\": 100}").andExpect(status().isCreated());

        debit(walletId, newKey(), body).andExpect(status().isCreated());
        assertThat(balanceOf(walletId)).isEqualTo("60.00");
    }

    @Test
    void aKeyUsedForFundingCannotBeReusedForADebit() throws Exception {
        String walletId = createWallet();
        String key = newKey();
        fund(walletId, key, "{\"amount\": 10}").andExpect(status().isCreated());

        debit(walletId, key, """
                {"amount": 10, "merchant": "Spar", "cardLast4": "1234"}""")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));

        assertThat(balanceOf(walletId)).isEqualTo("10.00");
    }

    @Test
    void validationErrorsAreNotRecordedSoTheKeyCanBeUsedOnceTheRequestIsFixed() throws Exception {
        String walletId = createWallet();
        String key = newKey();

        fund(walletId, key, "{\"amount\": 10.001}").andExpect(status().isBadRequest());
        fund(walletId, key, "{\"amount\": 10.01}")
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "false"));
    }

    @Test
    void aReplayedDebitReturnsTheOriginalTransactionNotTheCurrentBalance() throws Exception {
        String walletId = createFundedWallet("100.00");
        String key = newKey();
        String body = """
                {"amount": 30, "merchant": "Spar", "cardLast4": "1234"}""";
        debit(walletId, key, body).andExpect(jsonPath("$.balanceAfter").value("70.00"));
        debit(walletId, newKey(), body).andExpect(status().isCreated());

        debit(walletId, key, body)
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.balanceAfter").value("70.00"));

        assertThat(balanceOf(walletId)).isEqualTo("40.00");
        mvc.perform(get(WALLETS + "/" + walletId + "/transactions"))
                .andExpect(jsonPath("$.totalItems").value(3));
    }
}
