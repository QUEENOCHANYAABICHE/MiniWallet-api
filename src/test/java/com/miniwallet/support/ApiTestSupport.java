package com.miniwallet.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Helpers for API tests. Every test creates its own wallets with random usernames, so tests
 * do not share state and need no cleanup.
 */
@IntegrationTest
public abstract class ApiTestSupport {

    protected static final String WALLETS = "/api/v1/wallets";

    @Autowired
    protected MockMvc mvc;

    protected String createWallet() throws Exception {
        String username = "user_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String body = mvc.perform(post(WALLETS).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username": "%s", "fullName": "Test User"}""".formatted(username)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    protected String createFundedWallet(String amount) throws Exception {
        String walletId = createWallet();
        fund(walletId, newKey(), "{\"amount\": " + amount + "}").andExpect(status().isCreated());
        return walletId;
    }

    protected ResultActions fund(String walletId, String idempotencyKey, String json) throws Exception {
        return postJson(WALLETS + "/" + walletId + "/fund", idempotencyKey, json);
    }

    protected ResultActions debit(String walletId, String idempotencyKey, String json) throws Exception {
        return postJson(WALLETS + "/" + walletId + "/debit", idempotencyKey, json);
    }

    protected ResultActions transfer(String walletId, String idempotencyKey, String json) throws Exception {
        return postJson(WALLETS + "/" + walletId + "/transfers", idempotencyKey, json);
    }

    protected String balanceOf(String walletId) throws Exception {
        String body = mvc.perform(get(WALLETS + "/" + walletId))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.balance");
    }

    protected static String newKey() {
        return UUID.randomUUID().toString();
    }

    private ResultActions postJson(String url, String idempotencyKey, String json) throws Exception {
        var request = post(url).contentType(MediaType.APPLICATION_JSON).content(json);
        if (idempotencyKey != null) {
            request.header("Idempotency-Key", idempotencyKey);
        }
        return mvc.perform(request);
    }
}
