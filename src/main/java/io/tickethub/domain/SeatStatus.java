package io.tickethub.domain;

/**
 * Trạng thái bán của một ghế trong một sự kiện.
 *
 * <p>Các bước chuyển hợp lệ được mô tả trong {@code docs/glossary.md}, mục 3, và được thực thi bởi
 * {@link Seat}.
 */
public enum SeatStatus {
  /** Còn trống, ai cũng giữ được. */
  AVAILABLE,
  /** Đang được giữ, chờ xác nhận. */
  HELD,
  /** Đã bán. */
  BOOKED
}
