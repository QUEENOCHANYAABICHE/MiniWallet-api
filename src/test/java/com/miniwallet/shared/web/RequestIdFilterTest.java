package com.miniwallet.shared.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.miniwallet.support.ApiTestSupport;
import org.junit.jupiter.api.Test;

class RequestIdFilterTest extends ApiTestSupport {

    @Test
    void echoesAWellFormedRequestId() throws Exception {
        mvc.perform(get(WALLETS).header("X-Request-Id", "abc-123"))
                .andExpect(header().string("X-Request-Id", "abc-123"));
    }

    @Test
    void replacesAnUnsafeRequestIdWithAGeneratedOne() throws Exception {
        String id = mvc.perform(get(WALLETS).header("X-Request-Id", "evil\nINJECTED log line"))
                .andReturn().getResponse().getHeader("X-Request-Id");
        assertThat(id).matches("[0-9a-f-]{36}");
    }

    @Test
    void servesTheOpenApiDocument() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Mini Wallet API"))
                .andExpect(jsonPath("$.paths['/api/v1/wallets/{walletId}/debit']").exists());
    }
}
