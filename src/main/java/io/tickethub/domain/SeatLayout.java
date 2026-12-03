package io.tickethub.domain;

/**
 * Kích thước sơ đồ ghế: số hàng và số ghế mỗi hàng. Tính hợp lệ do {@link SeatMap#of(int, int)}
 * kiểm tra khi dựng sơ đồ.
 */
public record SeatLayout(int rows, int columns) {}
