package io.tickethub.domain;

import io.tickethub.domain.error.InvalidInputException;

/**
 * Sơ đồ ghế của một sự kiện, lưu bằng mảng 2 chiều để tra ghế theo mã trong O(1).
 *
 * <p>Hàng {@code r} (tính từ 0) ứng với chữ {@code FIRST_ROW + r}; cột {@code c} (tính từ 0) ứng
 * với số ghế {@code c + 1}. Kích thước tối đa bị giới hạn bởi những gì {@link SeatCode} biểu diễn
 * được.
 */
public final class SeatMap {

  private static final int MAX_ROWS = SeatCode.LAST_ROW - SeatCode.FIRST_ROW + 1;
  private static final int MAX_COLUMNS = SeatCode.MAX_NUMBER;

  private final Seat[][] grid;

  private SeatMap(Seat[][] grid) {
    this.grid = grid;
  }

  /**
   * Tạo sơ đồ với mọi ghế ở trạng thái {@code AVAILABLE}.
   *
   * <p>Độ phức tạp: O(rows × columns) thời gian và bộ nhớ.
   *
   * @throws InvalidInputException nếu số hàng không thuộc 1..26 hoặc số cột không thuộc 1..99
   */
  public static SeatMap of(int rows, int columns) {
    requireInRange("Số hàng", rows, MAX_ROWS);
    requireInRange("Số cột", columns, MAX_COLUMNS);
    Seat[][] grid = new Seat[rows][columns];
    for (int r = 0; r < rows; r++) {
      for (int c = 0; c < columns; c++) {
        grid[r][c] = new Seat(new SeatCode((char) (SeatCode.FIRST_ROW + r), c + 1));
      }
    }
    return new SeatMap(grid);
  }

  /** Số hàng của sơ đồ. */
  public int rows() {
    return grid.length;
  }

  /** Số cột (số ghế mỗi hàng) của sơ đồ. */
  public int columns() {
    return grid[0].length;
  }

  /**
   * Tra ghế theo mã. Ghế trả về là chính ghế trong sơ đồ, nên đổi trạng thái của nó sẽ thấy được
   * qua sơ đồ.
   *
   * <p>Độ phức tạp: O(1).
   *
   * @throws InvalidInputException nếu mã null hoặc nằm ngoài sơ đồ
   */
  public Seat seat(SeatCode code) {
    if (code == null) {
      throw new InvalidInputException("Mã ghế không được để trống");
    }
    int row = code.row() - SeatCode.FIRST_ROW;
    int column = code.number() - 1;
    if (row >= rows() || column >= columns()) {
      throw new InvalidInputException(
          "Ghế " + code + " nằm ngoài sơ đồ " + rows() + " hàng × " + columns() + " cột");
    }
    return grid[row][column];
  }

  /**
   * Đếm số ghế đang trống, tính trực tiếp từ trạng thái từng ghế.
   *
   * <p>Độ phức tạp: O(rows × columns).
   */
  public int availableCount() {
    int count = 0;
    for (Seat[] row : grid) {
      for (Seat seat : row) {
        if (seat.isAvailable()) {
          count++;
        }
      }
    }
    return count;
  }

  private static void requireInRange(String name, int value, int max) {
    if (value < 1 || value > max) {
      throw new InvalidInputException(name + " phải từ 1 đến " + max + ", nhận được " + value);
    }
  }
}
