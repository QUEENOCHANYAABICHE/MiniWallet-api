package com.miniwallet.wallet.web;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.miniwallet.support.ApiTestSupport;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class WalletApiTest extends ApiTestSupport {

    @Test
    void createsWalletWithZeroNairaBalance() throws Exception {
        String username = uniqueUsername();
        create(username, "  Ada Lovelace ")
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("/api/v1/wallets/")))
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.fullName").value("Ada Lovelace"))
                .andExpect(jsonPath("$.balance").value("0.00"))
                .andExpect(jsonPath("$.currency").value("NGN"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
    }

    @Test
    void usernamesAreUniqueIgnoringCase() throws Exception {
        String username = uniqueUsername();
        create(username, "First").andExpect(status().isCreated());

        create(username.toUpperCase(), "Second")
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("USERNAME_TAKEN"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ab", "has space", "dash-name", "this_username_is_way_too_long_x", "émile"})
    void rejectsInvalidUsernames(String username) throws Exception {
        create(username, "Someone")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field", hasItem("username")));
    }

    @Test
    void fullNameIsRequired() throws Exception {
        create(uniqueUsername(), "   ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItem("fullName")));
    }

    @Test
    void getsWalletByIdAndByUsername() throws Exception {
        String walletId = createWallet();
        String username = com.jayway.jsonpath.JsonPath.read(
                mvc.perform(get(WALLETS + "/" + walletId)).andReturn().getResponse().getContentAsString(),
                "$.username");

        mvc.perform(get(WALLETS + "/by-username/" + username.toUpperCase()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(walletId));
    }

    @Test
    void listsWallets() throws Exception {
        String walletId = createWallet();
        mvc.perform(get(WALLETS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(walletId)));
    }

    @Test
    void unknownWalletIsNotFound() throws Exception {
        mvc.perform(get(WALLETS + "/" + UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("WALLET_NOT_FOUND"));
        mvc.perform(get(WALLETS + "/by-username/nobody_here_123"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("WALLET_NOT_FOUND"));
    }

    private ResultActions create(String username, String fullName) throws Exception {
        return mvc.perform(post(WALLETS).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"username": "%s", "fullName": "%s"}""".formatted(username, fullName)));
    }

    private static String uniqueUsername() {
        return "u_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }
}
