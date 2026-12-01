package io.tickethub.domain;

import static io.tickethub.domain.SeatStatus.AVAILABLE;
import static io.tickethub.domain.SeatStatus.BOOKED;
import static io.tickethub.domain.SeatStatus.HELD;

import io.tickethub.domain.error.InvalidInputException;
import io.tickethub.domain.error.InvalidSeatTransitionException;
import io.tickethub.domain.error.SeatNotAvailableException;

/**
 * Một ghế trong một sự kiện cụ thể: mã ghế cố định và trạng thái bán thay đổi theo thời gian.
 *
 * <p>Entity: hai đối tượng {@code Seat} khác nhau là hai ghế khác nhau, kể cả khi cùng mã (ghế
 * {@code A1} của hai sự kiện). Vì vậy class này không ghi đè {@code equals}/{@code hashCode}.
 *
 * <p>Trạng thái chỉ đổi qua các method nghiệp vụ, không có setter:
 *
 * <pre>
 * AVAILABLE --hold()-----&gt; HELD
 * HELD      --confirm()--&gt; BOOKED
 * HELD      --release()--&gt; AVAILABLE
 * BOOKED    --cancel()---&gt; AVAILABLE
 * </pre>
 *
 * <p>Ở mô hình đầy đủ, chỉ {@code Event} (aggregate root) được gọi các method này.
 */
public final class Seat {

  private final SeatCode code;
  private SeatStatus status;

  /**
   * Tạo ghế mới, luôn ở trạng thái {@link SeatStatus#AVAILABLE}.
   *
   * @param code mã ghế
   * @throws InvalidInputException nếu mã ghế null
   */
  public Seat(SeatCode code) {
    if (code == null) {
      throw new InvalidInputException("Mã ghế không được để trống");
    }
    this.code = code;
    this.status = AVAILABLE;
  }

  /** Mã ghế. */
  public SeatCode code() {
    return code;
  }

  /** Trạng thái hiện tại. */
  public SeatStatus status() {
    return status;
  }

  /** Ghế có đang trống không. */
  public boolean isAvailable() {
    return status == AVAILABLE;
  }

  /**
   * Giữ ghế: {@code AVAILABLE → HELD}.
   *
   * @throws SeatNotAvailableException nếu ghế đang được giữ hoặc đã bán
   */
  public void hold() {
    if (status != AVAILABLE) {
      throw new SeatNotAvailableException(code, status);
    }
    status = HELD;
  }

  /**
   * Xác nhận bán ghế đang giữ: {@code HELD → BOOKED}.
   *
   * @throws InvalidSeatTransitionException nếu ghế không ở trạng thái {@code HELD}
   */
  public void confirm() {
    transition(HELD, BOOKED);
  }

  /**
   * Nhả ghế đang giữ (hết hạn hoặc bị hủy): {@code HELD → AVAILABLE}.
   *
   * @throws InvalidSeatTransitionException nếu ghế không ở trạng thái {@code HELD}
   */
  public void release() {
    transition(HELD, AVAILABLE);
  }

  /**
   * Hủy vé đã bán: {@code BOOKED → AVAILABLE}.
   *
   * @throws InvalidSeatTransitionException nếu ghế không ở trạng thái {@code BOOKED}
   */
  public void cancel() {
    transition(BOOKED, AVAILABLE);
  }

  @Override
  public String toString() {
    return code + "(" + status + ")";
  }

  private void transition(SeatStatus expected, SeatStatus target) {
    if (status != expected) {
      throw new InvalidSeatTransitionException(code, status, target);
    }
    status = target;
  }
}
