package io.tickethub.domain.error;

/**
 * Gốc của mọi lỗi nghiệp vụ trong TicketHub.
 *
 * <p>Lỗi nghiệp vụ là tình huống người dùng có thể gây ra và cần được báo lại bằng thông điệp dễ
 * hiểu (ghế đã bán, lần giữ hết hạn...), khác với lỗi lập trình (null, sai trạng thái nội bộ). Tầng
 * CLI chỉ cần bắt {@code DomainException} để in thông báo thân thiện.
 */
public abstract class DomainException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /**
   * Tạo lỗi nghiệp vụ.
   *
   * @param message thông điệp cho người dùng
   */
  protected DomainException(String message) {
    super(message);
  }
}
