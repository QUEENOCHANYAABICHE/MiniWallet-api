package com.miniwallet.shared.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MoneyTest {

    @Test
    void convertsNairaToKoboExactly() {
        assertThat(Money.ofNaira("10.05").kobo()).isEqualTo(1005);
        assertThat(Money.ofNaira("0.01").kobo()).isEqualTo(1);
        assertThat(Money.ofNaira("1000000").kobo()).isEqualTo(100_000_000);
        assertThat(Money.ofNaira("10.50").kobo()).isEqualTo(1050);
        assertThat(Money.ofNaira("10.500").kobo()).isEqualTo(1050); // trailing zeros are not extra precision
    }

    @Test
    void avoidsFloatingPointDrift() {
        Money sum = Money.ofNaira("0.10").plus(Money.ofNaira("0.20"));
        assertThat(sum).isEqualTo(Money.ofNaira("0.30"));
        assertThat(sum.toNairaString()).isEqualTo("0.30");
    }

    @Test
    void rejectsSubKoboPrecisionInsteadOfRounding() {
        assertThatThrownBy(() -> Money.ofNaira("10.005"))
                .isInstanceOf(InvalidAmountException.class)
                .hasMessageContaining("2 decimal places");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.00", "-1", "1000000.01"})
    void transactionAmountMustBePositiveAndWithinLimit(String amount) {
        assertThatThrownBy(() -> Money.transactionAmount(new BigDecimal(amount)))
                .isInstanceOf(InvalidAmountException.class);
    }

    @Test
    void transactionAmountAcceptsTheMaximum() {
        assertThat(Money.transactionAmount(new BigDecimal("1000000.00"))).isEqualTo(Money.MAX_TRANSACTION_AMOUNT);
    }

    @Test
    void cannotGoNegative() {
        assertThatThrownBy(() -> Money.ofNaira("5").minus(Money.ofNaira("5.01")))
                .isInstanceOf(InvalidAmountException.class);
    }

    @Test
    void formatsWithTwoDecimals() {
        assertThat(new Money(0).toNairaString()).isEqualTo("0.00");
        assertThat(new Money(150_000).toNairaString()).isEqualTo("1500.00");
    }
}
