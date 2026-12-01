package io.tickethub.domain;

import static io.tickethub.domain.SeatStatus.AVAILABLE;
import static io.tickethub.domain.SeatStatus.BOOKED;
import static io.tickethub.domain.SeatStatus.HELD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.tickethub.domain.error.InvalidInputException;
import io.tickethub.domain.error.InvalidSeatTransitionException;
import io.tickethub.domain.error.SeatNotAvailableException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class SeatTest {

  private final Seat seat = new Seat(SeatCode.parse("A1"));

  @Test
  void newSeatIsAvailable() {
    assertThat(seat.status()).isEqualTo(AVAILABLE);
    assertThat(seat.isAvailable()).isTrue();
    assertThat(seat.code()).isEqualTo(SeatCode.parse("A1"));
  }

  @Test
  void rejectsNullCode() {
    assertThatThrownBy(() -> new Seat(null)).isInstanceOf(InvalidInputException.class);
  }

  @Test
  void seatsWithSameCodeAreDifferentEntities() {
    assertThat(new Seat(SeatCode.parse("A1"))).isNotEqualTo(seat);
  }

  @Nested
  class ValidTransitions {

    @Test
    void holdMakesSeatHeld() {
      seat.hold();

      assertThat(seat.status()).isEqualTo(HELD);
      assertThat(seat.isAvailable()).isFalse();
    }

    @Test
    void confirmMakesHeldSeatBooked() {
      seat.hold();
      seat.confirm();

      assertThat(seat.status()).isEqualTo(BOOKED);
    }

    @Test
    void releaseMakesHeldSeatAvailableAgain() {
      seat.hold();
      seat.release();

      assertThat(seat.status()).isEqualTo(AVAILABLE);
    }

    @Test
    void cancelMakesBookedSeatAvailableAgain() {
      seat.hold();
      seat.confirm();
      seat.cancel();

      assertThat(seat.status()).isEqualTo(AVAILABLE);
    }
  }

  @Nested
  class InvalidTransitions {

    @Test
    void holdingAHeldSeatFailsWithSeatNotAvailable() {
      seat.hold();

      assertThatThrownBy(seat::hold)
          .isInstanceOfSatisfying(
              SeatNotAvailableException.class, e -> assertThat(e.status()).isEqualTo(HELD))
          .hasMessageContaining("A1");
      assertThat(seat.status()).isEqualTo(HELD);
    }

    @Test
    void holdingABookedSeatFailsWithSeatNotAvailable() {
      seat.hold();
      seat.confirm();

      assertThatThrownBy(seat::hold).isInstanceOf(SeatNotAvailableException.class);
      assertThat(seat.status()).isEqualTo(BOOKED);
    }

    @Test
    void confirmingAnAvailableSeatFails() {
      assertThatThrownBy(seat::confirm)
          .isInstanceOfSatisfying(
              InvalidSeatTransitionException.class,
              e -> {
                assertThat(e.from()).isEqualTo(AVAILABLE);
                assertThat(e.to()).isEqualTo(BOOKED);
              });
      assertThat(seat.status()).isEqualTo(AVAILABLE);
    }

    @Test
    void releasingAnAvailableSeatFails() {
      assertThatThrownBy(seat::release).isInstanceOf(InvalidSeatTransitionException.class);
    }

    @Test
    void cancellingAHeldSeatFails() {
      seat.hold();

      assertThatThrownBy(seat::cancel).isInstanceOf(InvalidSeatTransitionException.class);
      assertThat(seat.status()).isEqualTo(HELD);
    }
  }
}
