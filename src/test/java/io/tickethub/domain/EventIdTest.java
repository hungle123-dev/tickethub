package io.tickethub.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.tickethub.domain.error.InvalidInputException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EventIdTest {

  @Test
  void randomIdsAreDifferent() {
    assertThat(EventId.random()).isNotEqualTo(EventId.random());
  }

  @Test
  void idsWithSameValueAreEqual() {
    UUID value = UUID.randomUUID();

    assertThat(new EventId(value)).isEqualTo(new EventId(value));
    assertThat(new EventId(value)).hasSameHashCodeAs(new EventId(value));
  }

  @Test
  void rejectsNullValue() {
    assertThatThrownBy(() -> new EventId(null)).isInstanceOf(InvalidInputException.class);
  }
}
