package com.miniwallet.wallet.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.miniwallet.support.ApiTestSupport;
import org.junit.jupiter.api.Test;

class TransferApiTest extends ApiTestSupport {

    @Test
    void movesMoneyAndRecordsBothLegs() throws Exception {
        String from = createFundedWallet("1000");
        String to = createWallet();

        transfer(from, newKey(), """
                {"toWalletId": "%s", "amount": 250.50, "description": "rent"}""".formatted(to))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("TRANSFER_OUT"))
                .andExpect(jsonPath("$.counterpartyWalletId").value(to))
                .andExpect(jsonPath("$.balanceAfter").value("749.50"));

        assertThat(balanceOf(from)).isEqualTo("749.50");
        assertThat(balanceOf(to)).isEqualTo("250.50");
        mvc.perform(get(WALLETS + "/" + to + "/transactions"))
                .andExpect(jsonPath("$.items[0].type").value("TRANSFER_IN"))
                .andExpect(jsonPath("$.items[0].counterpartyWalletId").value(from));
    }

    @Test
    void insufficientFundsLeavesBothWalletsUnchanged() throws Exception {
        String from = createFundedWallet("10");
        String to = createFundedWallet("5");

        transfer(from, newKey(), """
                {"toWalletId": "%s", "amount": 10.01}""".formatted(to))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"));

        assertThat(balanceOf(from)).isEqualTo("10.00");
        assertThat(balanceOf(to)).isEqualTo("5.00");
    }

    @Test
    void cannotTransferToSelf() throws Exception {
        String wallet = createFundedWallet("10");
        transfer(wallet, newKey(), """
                {"toWalletId": "%s", "amount": 1}""".formatted(wallet))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("SELF_TRANSFER"));
    }

    @Test
    void unknownDestinationIsNotFoundAndNothingMoves() throws Exception {
        String from = createFundedWallet("10");
        transfer(from, newKey(), """
                {"toWalletId": "6f1c1b55-8f53-4d3c-9b39-6c43f5d2b0a1", "amount": 1}""")
                .andExpect(status().isNotFound());
        assertThat(balanceOf(from)).isEqualTo("10.00");
    }

    @Test
    void isIdempotent() throws Exception {
        String from = createFundedWallet("100");
        String to = createWallet();
        String key = newKey();
        String body = """
                {"toWalletId": "%s", "amount": 40}""".formatted(to);

        transfer(from, key, body).andExpect(header().string("Idempotent-Replayed", "false"));
        transfer(from, key, body).andExpect(header().string("Idempotent-Replayed", "true"));

        assertThat(balanceOf(from)).isEqualTo("60.00");
        assertThat(balanceOf(to)).isEqualTo("40.00");
    }
}
