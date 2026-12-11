package com.miniwallet.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** OpenAPI document served at /v3/api-docs, with Swagger UI at /swagger-ui.html. */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI miniWalletOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Mini Wallet API")
                .version("v1")
                .description("""
                        Naira wallets: create, fund, pay merchants by card, transfer and read history.

                        * **Money** is sent as a JSON number or string with at most 2 decimals and is \
                        always returned as a string with exactly 2 decimals (`"100.50"`).
                        * **Fund, debit and transfer require an `Idempotency-Key` header.** Retrying \
                        with the same key and body replays the original outcome (success or \
                        rejection) with `Idempotent-Replayed: true`; the same key with a different \
                        body is rejected with `IDEMPOTENCY_KEY_REUSED`.
                        * **Errors** are RFC 9457 Problem Details with a stable `code` field.
                        """));
    }
}
