package io.tickethub.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.tickethub.domain.Event;
import io.tickethub.domain.EventId;
import io.tickethub.domain.SeatLayout;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InMemoryEventRepositoryTest {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
  private static final Instant NEXT_MONTH = NOW.plus(Duration.ofDays(30));
  private static final SeatLayout LAYOUT = new SeatLayout(3, 4);

  private final InMemoryEventRepository repository = new InMemoryEventRepository();

  private static Event event(EventId id, String name) {
    return Event.create(id, name, NEXT_MONTH, LAYOUT, NOW);
  }

  @Test
  void findsSavedEventById() {
    Event rockNight = event(EventId.random(), "Rock Night");

    repository.save(rockNight);

    assertThat(repository.findById(rockNight.id())).containsSame(rockNight);
  }

  @Test
  void returnsEmptyForUnknownId() {
    repository.save(event(EventId.random(), "Rock Night"));

    assertThat(repository.findById(EventId.random())).isEmpty();
  }

  @Test
  void keepsEventsApartByTheirIds() {
    Event rockNight = event(EventId.random(), "Rock Night");
    Event jazzNight = event(EventId.random(), "Jazz Night");

    repository.save(rockNight);
    repository.save(jazzNight);

    assertThat(repository.findById(rockNight.id())).containsSame(rockNight);
    assertThat(repository.findById(jazzNight.id())).containsSame(jazzNight);
  }

  @Test
  void replacesEventWithSameId() {
    EventId id = EventId.random();
    Event original = event(id, "Rock Night");
    Event renamed = event(id, "Rock Night 2027");
    repository.save(original);

    repository.save(renamed);

    assertThat(repository.findById(id)).containsSame(renamed);
  }

  @Test
  void findsEventByAnotherIdInstanceWithSameValue() {
    UUID uuid = UUID.randomUUID();
    Event rockNight = event(new EventId(uuid), "Rock Night");
    repository.save(rockNight);

    var found = repository.findById(new EventId(uuid));

    assertThat(found).containsSame(rockNight);
  }

  @Test
  void rejectsNullEvent() {
    assertThatThrownBy(() -> repository.save(null)).isInstanceOf(NullPointerException.class);
  }

  @Test
  void rejectsNullId() {
    assertThatThrownBy(() -> repository.findById(null)).isInstanceOf(NullPointerException.class);
  }
}
