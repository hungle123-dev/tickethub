package io.tickethub.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.tickethub.domain.error.InvalidInputException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class SeatCodeTest {

  @Nested
  class Parse {

    @ParameterizedTest(name = "\"{0}\" -> hàng {1}, số {2}")
    @CsvSource({"A1, A, 1", "Z99, Z, 99", "B12, B, 12", "b12, B, 12", "'  C3 ', C, 3"})
    void acceptsValidCodes(String text, char row, int number) {
      SeatCode code = SeatCode.parse(text);

      assertThat(code.row()).isEqualTo(row);
      assertThat(code.number()).isEqualTo(number);
    }

    @ParameterizedTest(name = "\"{0}\" bị từ chối")
    @NullAndEmptySource
    @ValueSource(strings = {" ", "A", "1", "A0", "A01", "A100", "AA1", "1A", "A-1", "A 1", "Ă1"})
    void rejectsInvalidCodes(String text) {
      assertThatThrownBy(() -> SeatCode.parse(text)).isInstanceOf(InvalidInputException.class);
    }
  }

  @Nested
  class Constructor {

    @ParameterizedTest(name = "hàng ''{0}'' bị từ chối")
    @ValueSource(chars = {'a', '@', '[', '1'})
    void rejectsRowOutsideAtoZ(char row) {
      assertThatThrownBy(() -> new SeatCode(row, 1))
          .isInstanceOf(InvalidInputException.class)
          .hasMessageContaining("Hàng ghế");
    }

    @ParameterizedTest(name = "số {0} bị từ chối")
    @ValueSource(ints = {-1, 0, 100})
    void rejectsNumberOutside1To99(int number) {
      assertThatThrownBy(() -> new SeatCode('A', number))
          .isInstanceOf(InvalidInputException.class)
          .hasMessageContaining("Số ghế");
    }
  }

  @Test
  void equalWhenSameRowAndNumber() {
    SeatCode expected = new SeatCode('A', 1);

    assertThat(SeatCode.parse("a1")).isEqualTo(expected).hasSameHashCodeAs(expected);
  }

  @Test
  void toStringIsTheDisplayCode() {
    assertThat(new SeatCode('B', 12)).hasToString("B12");
  }

  @Test
  void ordersByRowThenNumberNotAlphabetically() {
    List<SeatCode> codes =
        new ArrayList<>(List.of(SeatCode.parse("B1"), SeatCode.parse("A10"), SeatCode.parse("A2")));

    Collections.sort(codes);

    assertThat(codes).extracting(SeatCode::toString).containsExactly("A2", "A10", "B1");
  }
}
