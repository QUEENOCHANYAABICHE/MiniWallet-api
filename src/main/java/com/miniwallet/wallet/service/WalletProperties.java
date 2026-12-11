package com.miniwallet.wallet.service;

import java.math.BigDecimal;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Tunable wallet rules.
 *
 * @param dailyDebitLimit maximum total of card debits per wallet per calendar day, in naira
 * @param timezone        the time zone that defines a "calendar day" for the daily limit
 */
@ConfigurationProperties("wallet")
public record WalletProperties(
        @DefaultValue("200000.00") BigDecimal dailyDebitLimit,
        @DefaultValue("Africa/Lagos") ZoneId timezone) {
}
