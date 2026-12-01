package io.tickethub.domain;

import io.tickethub.domain.error.InvalidInputException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Objects;

/**
 * Một số tiền không âm kèm đơn vị tiền tệ, ví dụ {@code 500000 VND}, {@code 12.50 USD}.
 *
 * <p>Value object, bất biến. Dùng {@link BigDecimal} thay cho {@code double} để không có sai số làm
 * tròn ({@code 0.1 + 0.2 != 0.3} với {@code double}).
 *
 * <p>Số tiền luôn được chuẩn hóa về đúng số chữ số thập phân của đơn vị tiền (VND: 0, USD: 2). Nhờ
 * vậy {@code 10.5 USD} và {@code 10.50 USD} là cùng một giá trị, vì {@link BigDecimal#equals} phân
 * biệt {@code 10.5} và {@code 10.50}.
 *
 * @param amount số tiền, không âm
 * @param currency đơn vị tiền tệ
 */
public record Money(BigDecimal amount, Currency currency) {

  /** Đơn vị tiền mặc định của TicketHub. */
  public static final Currency VND = Currency.getInstance("VND");

  /** Kiểm tra bất biến và chuẩn hóa số chữ số thập phân. */
  public Money {
    if (amount == null || currency == null) {
      throw new InvalidInputException("Số tiền và đơn vị tiền không được để trống");
    }
    if (amount.signum() < 0) {
      throw new InvalidInputException("Số tiền không được âm: " + amount.toPlainString());
    }
    amount = normalize(amount, currency);
  }

  /**
   * Tạo số tiền từ chuỗi, ví dụ {@code Money.of("500000", "VND")}.
   *
   * @param amount số tiền dạng chuỗi
   * @param currencyCode mã tiền tệ ISO 4217
   * @return số tiền tương ứng
   * @throws InvalidInputException nếu số tiền hoặc mã tiền tệ không hợp lệ
   */
  public static Money of(String amount, String currencyCode) {
    if (amount == null || currencyCode == null) {
      throw new InvalidInputException("Số tiền và đơn vị tiền không được để trống");
    }
    try {
      return new Money(new BigDecimal(amount.strip()), Currency.getInstance(currencyCode));
    } catch (NumberFormatException e) {
      throw new InvalidInputException("Số tiền '%s' không hợp lệ".formatted(amount));
    } catch (IllegalArgumentException e) {
      throw new InvalidInputException("Mã tiền tệ '%s' không hợp lệ".formatted(currencyCode));
    }
  }

  /**
   * Tạo số tiền VND.
   *
   * @param amount số tiền
   * @return số tiền VND
   */
  public static Money vnd(long amount) {
    return new Money(BigDecimal.valueOf(amount), VND);
  }

  /**
   * Số tiền 0 của một đơn vị tiền.
   *
   * @param currency đơn vị tiền
   * @return số tiền 0
   */
  public static Money zero(Currency currency) {
    return new Money(BigDecimal.ZERO, currency);
  }

  /**
   * Cộng hai số tiền cùng đơn vị.
   *
   * @param other số tiền cần cộng
   * @return tổng, là một đối tượng mới
   * @throws InvalidInputException nếu khác đơn vị tiền
   */
  public Money plus(Money other) {
    Objects.requireNonNull(other, "other");
    requireSameCurrency(other);
    return new Money(amount.add(other.amount), currency);
  }

  /**
   * Nhân với số lượng, ví dụ giá một ghế nhân số ghế.
   *
   * @param quantity số lượng, không âm
   * @return kết quả, là một đối tượng mới
   * @throws InvalidInputException nếu số lượng âm
   */
  public Money times(int quantity) {
    if (quantity < 0) {
      throw new InvalidInputException("Số lượng không được âm: " + quantity);
    }
    return new Money(amount.multiply(BigDecimal.valueOf(quantity)), currency);
  }

  /** Số tiền có bằng 0 không. */
  public boolean isZero() {
    return amount.signum() == 0;
  }

  /** Dạng hiển thị, ví dụ {@code 500000 VND}. */
  @Override
  public String toString() {
    return amount.toPlainString() + " " + currency.getCurrencyCode();
  }

  private void requireSameCurrency(Money other) {
    if (!currency.equals(other.currency)) {
      throw new InvalidInputException(
          "Không thể tính toán giữa %s và %s"
              .formatted(currency.getCurrencyCode(), other.currency.getCurrencyCode()));
    }
  }

  private static BigDecimal normalize(BigDecimal amount, Currency currency) {
    int digits = Math.max(currency.getDefaultFractionDigits(), 0);
    try {
      return amount.setScale(digits, RoundingMode.UNNECESSARY);
    } catch (ArithmeticException e) {
      throw new InvalidInputException(
          "Số tiền %s có quá %d chữ số thập phân cho đơn vị %s"
              .formatted(amount.toPlainString(), digits, currency.getCurrencyCode()));
    }
  }
}
