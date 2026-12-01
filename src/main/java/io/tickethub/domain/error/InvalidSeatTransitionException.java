package io.tickethub.domain.error;

import io.tickethub.domain.SeatCode;
import io.tickethub.domain.SeatStatus;

/** Chuyển trạng thái ghế không hợp lệ, ví dụ xác nhận một ghế đang trống. */
public final class InvalidSeatTransitionException extends DomainException {

  private static final long serialVersionUID = 1L;

  private final transient SeatCode seat;
  private final SeatStatus from;
  private final SeatStatus to;

  /**
   * Tạo lỗi chuyển trạng thái không hợp lệ.
   *
   * @param seat mã ghế
   * @param from trạng thái hiện tại
   * @param to trạng thái muốn chuyển tới
   */
  public InvalidSeatTransitionException(SeatCode seat, SeatStatus from, SeatStatus to) {
    super("Ghế %s không thể chuyển từ %s sang %s".formatted(seat, from, to));
    this.seat = seat;
    this.from = from;
    this.to = to;
  }

  /** Mã ghế gây lỗi. */
  public SeatCode seat() {
    return seat;
  }

  /** Trạng thái hiện tại của ghế. */
  public SeatStatus from() {
    return from;
  }

  /** Trạng thái muốn chuyển tới. */
  public SeatStatus to() {
    return to;
  }
}
