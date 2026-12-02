package io.tickethub.domain;

import static io.tickethub.domain.SeatStatus.AVAILABLE;
import static io.tickethub.domain.SeatStatus.HELD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.tickethub.domain.error.InvalidInputException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class SeatMapTest {

  private static final int MAX_ROWS = SeatCode.LAST_ROW - SeatCode.FIRST_ROW + 1;
  private static final int MAX_COLUMNS = SeatCode.MAX_NUMBER;

  @Nested
  class Creation {

    @Test
    void newMapHasEverySeatAvailable() {
      SeatMap map = SeatMap.of(2, 3);

      assertThat(map.availableCount()).isEqualTo(6);
    }

    @Test
    void availableCountFollowsSize() {
      SeatMap map = SeatMap.of(3, 4);

      assertThat(map.availableCount()).isEqualTo(12);
    }

    @Test
    void reportsItsDimensions() {
      SeatMap map = SeatMap.of(3, 4);

      assertThat(map.rows()).isEqualTo(3);
      assertThat(map.columns()).isEqualTo(4);
    }

    @Test
    void acceptsLargestSizeAllowedBySeatCode() {
      SeatMap map = SeatMap.of(MAX_ROWS, MAX_COLUMNS);

      assertThat(map.availableCount()).isEqualTo(MAX_ROWS * MAX_COLUMNS);
    }

    @ParameterizedTest(name = "SeatMap.of({0}, {1}) bị từ chối")
    @CsvSource({"0, 1", "1, 0", "-1, 3", "3, -1", "27, 1", "1, 100"})
    void rejectsInvalidSize(int rows, int columns) {
      assertThatThrownBy(() -> SeatMap.of(rows, columns)).isInstanceOf(InvalidInputException.class);
    }
  }

  @Nested
  class Lookup {

    private final SeatMap map = SeatMap.of(3, 5);

    @Test
    void findsSeatByCode() {
      Seat seat = map.seat(SeatCode.parse("C4"));

      assertThat(seat.code()).isEqualTo(SeatCode.parse("C4"));
      assertThat(seat.status()).isEqualTo(AVAILABLE);
    }

    @ParameterizedTest(name = "tra được ghế biên {0}")
    @ValueSource(strings = {"A1", "A5", "C1", "C5"})
    void findsSeatsOnTheEdges(String code) {
      assertThat(map.seat(SeatCode.parse(code)).code()).isEqualTo(SeatCode.parse(code));
    }

    @Test
    void findsLastSeatOfLargestMap() {
      SeatMap largest = SeatMap.of(MAX_ROWS, MAX_COLUMNS);

      assertThat(largest.seat(SeatCode.parse("Z99")).code()).isEqualTo(SeatCode.parse("Z99"));
    }

    @ParameterizedTest(name = "{0} nằm ngoài sơ đồ 3×5")
    @ValueSource(strings = {"D1", "Z1", "A6", "C99"})
    void rejectsSeatOutsideTheMap(String code) {
      assertThatThrownBy(() -> map.seat(SeatCode.parse(code)))
          .isInstanceOf(InvalidInputException.class)
          .hasMessageContaining(code);
    }

    @Test
    void rejectsNullCode() {
      assertThatThrownBy(() -> map.seat(null)).isInstanceOf(InvalidInputException.class);
    }
  }

  @Nested
  class Identity {

    private final SeatMap map = SeatMap.of(2, 2);

    @Test
    void returnsSameSeatForSameCode() {
      SeatCode a1 = SeatCode.parse("A1");

      assertThat(map.seat(a1)).isSameAs(map.seat(a1));
    }

    @Test
    void changesToASeatAreVisibleThroughTheMap() {
      map.seat(SeatCode.parse("B2")).hold();

      assertThat(map.seat(SeatCode.parse("B2")).status()).isEqualTo(HELD);
      assertThat(map.availableCount()).isEqualTo(3);
    }
  }
}
