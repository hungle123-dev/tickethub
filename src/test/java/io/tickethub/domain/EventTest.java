package io.tickethub.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.tickethub.domain.error.InvalidInputException;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class EventTest {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
  private static final Instant NEXT_MONTH = NOW.plus(Duration.ofDays(30));
  private static final SeatLayout LAYOUT = new SeatLayout(3, 4);

  private static Event rockNight(EventId id) {
    return Event.create(id, "Rock Night", NEXT_MONTH, LAYOUT, NOW);
  }

  @Nested
  class Creation {

    @Test
    void keepsItsDetails() {
      EventId id = EventId.random();

      Event event = rockNight(id);

      assertThat(event.id()).isEqualTo(id);
      assertThat(event.name()).isEqualTo("Rock Night");
      assertThat(event.startsAt()).isEqualTo(NEXT_MONTH);
    }

    @Test
    void buildsItsOwnSeatMapFromTheLayout() {
      Event event = rockNight(EventId.random());

      assertThat(event.seatMap().rows()).isEqualTo(3);
      assertThat(event.seatMap().columns()).isEqualTo(4);
      assertThat(event.seatMap().availableCount()).isEqualTo(12);
    }

    @Test
    void eachEventGetsItsOwnSeats() {
      Event rock = rockNight(EventId.random());
      Event jazz = Event.create(EventId.random(), "Jazz Day", NEXT_MONTH, LAYOUT, NOW);

      rock.seatMap().seat(SeatCode.parse("A1")).hold();

      assertThat(jazz.seatMap().seat(SeatCode.parse("A1")).isAvailable()).isTrue();
    }

    @Test
    void trimsName() {
      Event event = Event.create(EventId.random(), "  Rock Night  ", NEXT_MONTH, LAYOUT, NOW);

      assertThat(event.name()).isEqualTo("Rock Night");
    }

    @Test
    void acceptsEventOneSecondInTheFuture() {
      Event event = Event.create(EventId.random(), "Rock Night", NOW.plusSeconds(1), LAYOUT, NOW);

      assertThat(event.startsAt()).isEqualTo(NOW.plusSeconds(1));
    }
  }

  @Nested
  class Validation {

    @Test
    void rejectsNullId() {
      assertThatThrownBy(() -> Event.create(null, "Rock Night", NEXT_MONTH, LAYOUT, NOW))
          .isInstanceOf(InvalidInputException.class);
    }

    @ParameterizedTest(name = "tên \"{0}\" bị từ chối")
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t"})
    void rejectsBlankName(String name) {
      assertThatThrownBy(() -> Event.create(EventId.random(), name, NEXT_MONTH, LAYOUT, NOW))
          .isInstanceOf(InvalidInputException.class);
    }

    @Test
    void rejectsEventInThePast() {
      Instant yesterday = NOW.minus(Duration.ofDays(1));

      assertThatThrownBy(() -> Event.create(EventId.random(), "Rock Night", yesterday, LAYOUT, NOW))
          .isInstanceOf(InvalidInputException.class);
    }

    @Test
    void rejectsEventStartingRightNow() {
      assertThatThrownBy(() -> Event.create(EventId.random(), "Rock Night", NOW, LAYOUT, NOW))
          .isInstanceOf(InvalidInputException.class);
    }

    @Test
    void rejectsNullStartTime() {
      assertThatThrownBy(() -> Event.create(EventId.random(), "Rock Night", null, LAYOUT, NOW))
          .isInstanceOf(InvalidInputException.class);
    }

    @Test
    void rejectsNullLayout() {
      assertThatThrownBy(() -> Event.create(EventId.random(), "Rock Night", NEXT_MONTH, null, NOW))
          .isInstanceOf(InvalidInputException.class);
    }

    @Test
    void rejectsInvalidLayout() {
      SeatLayout tooManyRows = new SeatLayout(27, 10);

      assertThatThrownBy(
              () -> Event.create(EventId.random(), "Rock Night", NEXT_MONTH, tooManyRows, NOW))
          .isInstanceOf(InvalidInputException.class);
    }
  }

  @Nested
  class Identity {

    @Test
    void eventsWithSameIdAreEqualEvenIfDetailsDiffer() {
      EventId id = EventId.random();
      Event original = rockNight(id);
      Event renamed = Event.create(id, "Rock Night (đổi tên)", NEXT_MONTH, LAYOUT, NOW);

      assertThat(renamed).isEqualTo(original);
      assertThat(renamed).hasSameHashCodeAs(original);
    }

    @Test
    void eventsWithDifferentIdsAreNotEqualEvenIfDetailsMatch() {
      assertThat(rockNight(EventId.random())).isNotEqualTo(rockNight(EventId.random()));
    }
  }
}
