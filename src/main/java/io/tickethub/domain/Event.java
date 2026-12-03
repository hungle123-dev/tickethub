package io.tickethub.domain;

import io.tickethub.domain.error.InvalidInputException;
import java.time.Instant;

/**
 * Một buổi diễn cụ thể, là aggregate root sở hữu sơ đồ ghế riêng. Hai sự kiện bằng nhau khi và chỉ
 * khi cùng {@link EventId}.
 */
public final class Event {

  private final EventId id;
  private final String name;
  private final Instant startsAt;
  private final SeatMap seatMap;

  private Event(EventId id, String name, Instant startsAt, SeatMap seatMap) {
    this.id = id;
    this.name = name;
    this.startsAt = startsAt;
    this.seatMap = seatMap;
  }

  /**
   * Tạo sự kiện mới với sơ đồ ghế trống theo bố cục.
   *
   * <p>Độ phức tạp: O(rows × columns), do dựng sơ đồ ghế.
   *
   * @param now thời điểm hiện tại, do tầng application lấy từ {@code Clock}
   * @throws InvalidInputException nếu thiếu thông tin, tên rỗng, thời điểm diễn ra không ở tương
   *     lai, hoặc bố cục ngoài giới hạn
   */
  public static Event create(
      EventId id, String name, Instant startsAt, SeatLayout layout, Instant now) {
    requirePresent(id, "ID sự kiện");
    String cleanedName = requireName(name);
    requireFuture(startsAt, now);
    requirePresent(layout, "Bố cục sơ đồ ghế");
    SeatMap seatMap = SeatMap.of(layout.rows(), layout.columns());
    return new Event(id, cleanedName, startsAt, seatMap);
  }

  public EventId id() {
    return id;
  }

  public String name() {
    return name;
  }

  public Instant startsAt() {
    return startsAt;
  }

  public SeatMap seatMap() {
    return seatMap;
  }

  private static void requirePresent(Object value, String name) {
    if (value == null) {
      throw new InvalidInputException(name + " không được để trống");
    }
  }

  private static String requireName(String name) {
    if (name == null || name.isBlank()) {
      throw new InvalidInputException("Tên sự kiện không được để trống");
    }
    return name.strip();
  }

  private static void requireFuture(Instant startsAt, Instant now) {
    requirePresent(startsAt, "Thời gian bắt đầu");
    requirePresent(now, "Thời gian hiện tại");
    if (!startsAt.isAfter(now)) {
      throw new InvalidInputException(
          "Thời gian bắt đầu " + startsAt + " phải sau thời điểm hiện tại " + now);
    }
  }

  @Override
  public boolean equals(Object o) {
    return o instanceof Event other && id.equals(other.id);
  }

  @Override
  public int hashCode() {
    return id.hashCode();
  }

  @Override
  public String toString() {
    return "Event[" + id.value() + ", " + name + ", " + startsAt + "]";
  }
}
