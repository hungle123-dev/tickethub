package io.tickethub.domain;

import static io.tickethub.domain.SeatStatus.AVAILABLE;
import static io.tickethub.domain.SeatStatus.BOOKED;
import static io.tickethub.domain.SeatStatus.HELD;
import static io.tickethub.domain.SeatTransitionTest.Action.CANCEL;
import static io.tickethub.domain.SeatTransitionTest.Action.CONFIRM;
import static io.tickethub.domain.SeatTransitionTest.Action.HOLD;
import static io.tickethub.domain.SeatTransitionTest.Action.RELEASE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.tickethub.domain.error.DomainException;
import io.tickethub.domain.error.InvalidSeatTransitionException;
import io.tickethub.domain.error.SeatNotAvailableException;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Kiểm tra toàn bộ ma trận chuyển trạng thái của {@link Seat}: mọi trạng thái × mọi hành động.
 *
 * <p>Bảng {@link #MATRIX} là đặc tả, khớp với {@code docs/glossary.md} mục 3. Test {@link
 * #matrixCoversEveryStatusAndAction()} bảo đảm không bỏ sót ô nào: thêm một trạng thái hoặc hành
 * động mới mà quên khai báo kết quả thì test sẽ fail.
 */
class SeatTransitionTest {

  /** Các hành động nghiệp vụ trên một ghế. */
  enum Action {
    HOLD(Seat::hold),
    CONFIRM(Seat::confirm),
    RELEASE(Seat::release),
    CANCEL(Seat::cancel);

    private final Consumer<Seat> operation;

    Action(Consumer<Seat> operation) {
      this.operation = operation;
    }

    void applyTo(Seat seat) {
      operation.accept(seat);
    }
  }

  /**
   * Một ô trong ma trận: từ trạng thái {@code from}, thực hiện {@code action}, kết quả là trạng
   * thái {@code to} (thành công) hoặc lỗi {@code error}.
   */
  record Case(
      SeatStatus from, Action action, SeatStatus to, Class<? extends DomainException> error) {

    boolean succeeds() {
      return error == null;
    }

    @Override
    public String toString() {
      String outcome = succeeds() ? to.name() : error.getSimpleName();
      return "%s + %s -> %s".formatted(from, action, outcome);
    }
  }

  private static final List<Case> MATRIX =
      List.of(
          ok(AVAILABLE, HOLD, HELD),
          fails(AVAILABLE, CONFIRM, InvalidSeatTransitionException.class),
          fails(AVAILABLE, RELEASE, InvalidSeatTransitionException.class),
          fails(AVAILABLE, CANCEL, InvalidSeatTransitionException.class),
          fails(HELD, HOLD, SeatNotAvailableException.class),
          ok(HELD, CONFIRM, BOOKED),
          ok(HELD, RELEASE, AVAILABLE),
          fails(HELD, CANCEL, InvalidSeatTransitionException.class),
          fails(BOOKED, HOLD, SeatNotAvailableException.class),
          fails(BOOKED, CONFIRM, InvalidSeatTransitionException.class),
          fails(BOOKED, RELEASE, InvalidSeatTransitionException.class),
          ok(BOOKED, CANCEL, AVAILABLE));

  static Stream<Case> matrix() {
    return MATRIX.stream();
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("matrix")
  void transition(Case testCase) {
    Seat seat = seatIn(testCase.from());

    if (testCase.succeeds()) {
      testCase.action().applyTo(seat);

      assertThat(seat.status()).isEqualTo(testCase.to());
    } else {
      assertThatThrownBy(() -> testCase.action().applyTo(seat))
          .isExactlyInstanceOf(testCase.error())
          .hasMessageContaining(seat.code().toString());
      assertThat(seat.status()).as("lỗi không được làm đổi trạng thái").isEqualTo(testCase.from());
    }
  }

  @Test
  void matrixCoversEveryStatusAndAction() {
    int expectedCells = SeatStatus.values().length * Action.values().length;

    assertThat(MATRIX)
        .extracting(c -> c.from() + "+" + c.action())
        .doesNotHaveDuplicates()
        .hasSize(expectedCells);
  }

  @Test
  void onlyFourTransitionsAreAllowed() {
    assertThat(MATRIX).filteredOn(Case::succeeds).hasSize(4);
  }

  /** Tạo ghế rồi đi qua các bước hợp lệ để tới trạng thái mong muốn. */
  private static Seat seatIn(SeatStatus status) {
    Seat seat = new Seat(SeatCode.parse("A1"));
    if (status == HELD || status == BOOKED) {
      seat.hold();
    }
    if (status == BOOKED) {
      seat.confirm();
    }
    assertThat(seat.status()).as("chuẩn bị ghế").isEqualTo(status);
    return seat;
  }

  private static Case ok(SeatStatus from, Action action, SeatStatus to) {
    return new Case(from, action, to, null);
  }

  private static Case fails(
      SeatStatus from, Action action, Class<? extends DomainException> error) {
    return new Case(from, action, null, error);
  }
}
