package io.tickethub.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.tickethub.domain.error.InvalidInputException;
import java.math.BigDecimal;
import java.util.Currency;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MoneyTest {

  private static final Currency USD = Currency.getInstance("USD");

  @Nested
  class Creation {

    @Test
    void createsVndAmount() {
      Money money = Money.vnd(500_000);

      assertThat(money.amount()).isEqualByComparingTo("500000");
      assertThat(money.currency()).isEqualTo(Money.VND);
      assertThat(money).hasToString("500000 VND");
    }

    @Test
    void zeroIsAllowed() {
      assertThat(Money.zero(Money.VND).isZero()).isTrue();
    }

    @Test
    void rejectsNegativeAmount() {
      assertThatThrownBy(() -> Money.vnd(-1))
          .isInstanceOf(InvalidInputException.class)
          .hasMessageContaining("âm");
    }

    @Test
    void rejectsNulls() {
      assertThatThrownBy(() -> new Money(null, Money.VND))
          .isInstanceOf(InvalidInputException.class);
      assertThatThrownBy(() -> new Money(BigDecimal.ONE, null))
          .isInstanceOf(InvalidInputException.class);
      assertThatThrownBy(() -> Money.of(null, "VND")).isInstanceOf(InvalidInputException.class);
    }

    @ParameterizedTest(name = "Money.of(\"{0}\", \"{1}\") bị từ chối")
    @CsvSource({"abc, VND", "'', VND", "1000.5, VND", "10.123, USD", "100, XYZ"})
    void rejectsInvalidInput(String amount, String currency) {
      assertThatThrownBy(() -> Money.of(amount, currency))
          .isInstanceOf(InvalidInputException.class);
    }
  }

  @Nested
  class Equality {

    @Test
    void sameValueWithDifferentScaleIsEqual() {
      assertThat(Money.of("10.5", "USD")).isEqualTo(Money.of("10.50", "USD"));
      assertThat(Money.of("10.5", "USD")).hasToString("10.50 USD");
    }

    @Test
    void sameAmountDifferentCurrencyIsNotEqual() {
      assertThat(Money.of("100", "USD")).isNotEqualTo(Money.of("100", "VND"));
    }
  }

  @Nested
  class Arithmetic {

    @Test
    void plusAddsSameCurrency() {
      assertThat(Money.vnd(300_000).plus(Money.vnd(200_000))).isEqualTo(Money.vnd(500_000));
    }

    @Test
    void plusHasNoFloatingPointError() {
      Money sum = Money.of("0.10", "USD").plus(Money.of("0.20", "USD"));

      assertThat(sum).isEqualTo(Money.of("0.30", "USD"));
    }

    @Test
    void plusRejectsDifferentCurrency() {
      assertThatThrownBy(() -> Money.vnd(1).plus(new Money(BigDecimal.ONE, USD)))
          .isInstanceOf(InvalidInputException.class)
          .hasMessageContaining("VND")
          .hasMessageContaining("USD");
    }

    @Test
    void timesMultipliesByQuantity() {
      assertThat(Money.vnd(150_000).times(3)).isEqualTo(Money.vnd(450_000));
      assertThat(Money.vnd(150_000).times(0).isZero()).isTrue();
    }

    @Test
    void timesRejectsNegativeQuantity() {
      assertThatThrownBy(() -> Money.vnd(1).times(-2)).isInstanceOf(InvalidInputException.class);
    }

    @Test
    void operationsDoNotChangeOriginal() {
      Money original = Money.vnd(100);

      original.plus(Money.vnd(50));
      original.times(10);

      assertThat(original).isEqualTo(Money.vnd(100));
    }
  }
}
