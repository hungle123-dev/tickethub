package io.tickethub.domain.error;

/** Dữ liệu đầu vào không hợp lệ: mã ghế sai định dạng, số tiền âm, ngày ở quá khứ... */
public final class InvalidInputException extends DomainException {

  private static final long serialVersionUID = 1L;

  /**
   * Tạo lỗi dữ liệu không hợp lệ.
   *
   * @param message mô tả dữ liệu nào sai và vì sao
   */
  public InvalidInputException(String message) {
    super(message);
  }
}
