package io.tickethub.domain;

import io.tickethub.domain.error.InvalidInputException;
import java.util.Comparator;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mã ghế: chữ hàng {@code A}–{@code Z} và số ghế {@code 1}–{@code 99}, ví dụ {@code A1}, {@code
 * B12}.
 *
 * <p>Value object: bất biến, hai mã bằng nhau khi cùng hàng và cùng số. Thứ tự tự nhiên là theo
 * hàng rồi theo số ({@code A2 < A10 < B1}), không theo chuỗi ({@code "A10" < "A2"}).
 *
 * @param row chữ hàng, in hoa
 * @param number số ghế trong hàng
 */
public record SeatCode(char row, int number) implements Comparable<SeatCode> {

  /** Hàng đầu tiên. */
  public static final char FIRST_ROW = 'A';

  /** Hàng cuối cùng. */
  public static final char LAST_ROW = 'Z';

  /** Số ghế lớn nhất trong một hàng. */
  public static final int MAX_NUMBER = 99;

  private static final Pattern FORMAT = Pattern.compile("([A-Z])([1-9][0-9]?)");

  private static final Comparator<SeatCode> ORDER =
      Comparator.comparingInt(SeatCode::row).thenComparingInt(SeatCode::number);

  /** Kiểm tra bất biến; mọi cách tạo {@code SeatCode} đều đi qua đây. */
  public SeatCode {
    if (row < FIRST_ROW || row > LAST_ROW) {
      throw new InvalidInputException(
          "Hàng ghế '%s' không hợp lệ, phải từ %s đến %s".formatted(row, FIRST_ROW, LAST_ROW));
    }
    if (number < 1 || number > MAX_NUMBER) {
      throw new InvalidInputException(
          "Số ghế %d không hợp lệ, phải từ 1 đến %d".formatted(number, MAX_NUMBER));
    }
  }

  /**
   * Đọc mã ghế từ chuỗi người dùng nhập. Bỏ khoảng trắng hai đầu, không phân biệt hoa thường.
   *
   * @param text chuỗi dạng {@code A1}
   * @return mã ghế tương ứng
   * @throws InvalidInputException nếu chuỗi sai định dạng
   */
  public static SeatCode parse(String text) {
    if (text == null) {
      throw new InvalidInputException("Mã ghế không được để trống");
    }
    Matcher matcher = FORMAT.matcher(text.strip().toUpperCase(Locale.ROOT));
    if (!matcher.matches()) {
      throw new InvalidInputException(
          "Mã ghế '%s' sai định dạng, ví dụ đúng: A1, B12".formatted(text));
    }
    return new SeatCode(matcher.group(1).charAt(0), Integer.parseInt(matcher.group(2)));
  }

  @Override
  public int compareTo(SeatCode other) {
    return ORDER.compare(this, other);
  }

  /** Dạng hiển thị, ví dụ {@code A1}. */
  @Override
  public String toString() {
    return String.valueOf(row) + number;
  }
}
