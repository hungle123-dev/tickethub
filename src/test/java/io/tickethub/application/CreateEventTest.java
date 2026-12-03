package io.tickethub.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.tickethub.domain.Event;
import io.tickethub.domain.SeatLayout;
import io.tickethub.domain.error.InvalidInputException;
import io.tickethub.infrastructure.InMemoryEventRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class CreateEventTest {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
  private static final Instant NEXT_MONTH = NOW.plus(Duration.ofDays(30));
  private static final SeatLayout LAYOUT = new SeatLayout(10, 20);

  private final InMemoryEventRepository repository = new InMemoryEventRepository();
  private final CreateEvent createEvent =
      new CreateEvent(repository, Clock.fixed(NOW, ZoneOffset.UTC));

  @Test
  void createsEventWithGivenDetails() {
    Event event = createEvent.execute("Rock Night", NEXT_MONTH, LAYOUT);

    assertThat(event.name()).isEqualTo("Rock Night");
    assertThat(event.startsAt()).isEqualTo(NEXT_MONTH);
    assertThat(event.seatMap().rows()).isEqualTo(10);
    assertThat(event.seatMap().columns()).isEqualTo(20);
  }

  @Test
  void savesCreatedEvent() {
    Event event = createEvent.execute("Rock Night", NEXT_MONTH, LAYOUT);

    assertThat(repository.findById(event.id())).containsSame(event);
  }

  @Test
  void givesEachEventItsOwnId() {
    Event first = createEvent.execute("Rock Night", NEXT_MONTH, LAYOUT);
    Event second = createEvent.execute("Rock Night", NEXT_MONTH, LAYOUT);

    assertThat(first.id()).isNotEqualTo(second.id());
  }

  @Test
  void rejectsStartTimeEqualToNow() {
    assertThatThrownBy(() -> createEvent.execute("Rock Night", NOW, LAYOUT))
        .isInstanceOf(InvalidInputException.class);
  }

  @Test
  void judgesFutureByInjectedClockNotSystemTime() {
    Instant year2000 = Instant.parse("2000-01-01T00:00:00Z");
    var useCase = new CreateEvent(repository, Clock.fixed(year2000, ZoneOffset.UTC));
    Instant nextDay = year2000.plus(Duration.ofDays(1));

    Event event = useCase.execute("Rock Night", nextDay, LAYOUT);

    assertThat(event.startsAt()).isEqualTo(nextDay);
  }

  @Test
  void rejectsMissingDependencies() {
    assertThatThrownBy(() -> new CreateEvent(null, Clock.systemUTC()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new CreateEvent(repository, null))
        .isInstanceOf(NullPointerException.class);
  }
}
