package io.tickethub.domain.error;

import io.tickethub.domain.SeatCode;
import io.tickethub.domain.SeatStatus;

/** Ghế không còn trống: đang được giữ hoặc đã bán. */
public final class SeatNotAvailableException extends DomainException {

  private static final long serialVersionUID = 1L;

  private final transient SeatCode seat;
  private final SeatStatus status;

  /**
   * Tạo lỗi ghế không còn trống.
   *
   * @param seat mã ghế
   * @param status trạng thái hiện tại của ghế
   */
  public SeatNotAvailableException(SeatCode seat, SeatStatus status) {
    super("Ghế %s không còn trống (trạng thái: %s)".formatted(seat, status));
    this.seat = seat;
    this.status = status;
  }

  /** Mã ghế gây lỗi. */
  public SeatCode seat() {
    return seat;
  }

  /** Trạng thái của ghế lúc xảy ra lỗi. */
  public SeatStatus status() {
    return status;
  }
}
