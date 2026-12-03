package io.tickethub.application;

import io.tickethub.application.port.driven.EventRepository;
import io.tickethub.domain.Event;
import io.tickethub.domain.EventId;
import io.tickethub.domain.SeatLayout;
import io.tickethub.domain.error.InvalidInputException;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

/** Use case: tạo sự kiện mới với sơ đồ ghế trống rồi lưu lại. */
public final class CreateEvent {

  private final EventRepository events;
  private final Clock clock;

  /**
   * @param events nơi lưu sự kiện
   * @param clock nguồn thời gian hiện tại; test truyền {@code Clock.fixed(...)}
   */
  public CreateEvent(EventRepository events, Clock clock) {
    this.events = Objects.requireNonNull(events, "events không được null");
    this.clock = Objects.requireNonNull(clock, "clock không được null");
  }

  /**
   * Tạo sự kiện với mã mới và lưu lại.
   *
   * <p>Độ phức tạp: O(rows × columns) do dựng sơ đồ ghế; bước lưu trung bình O(1).
   *
   * @return sự kiện vừa tạo, đã được lưu
   * @throws InvalidInputException nếu tên rỗng, thời điểm bắt đầu không ở tương lai, hoặc bố cục
   *     ngoài giới hạn
   */
  public Event execute(String name, Instant startsAt, SeatLayout layout) {
    Event event = Event.create(EventId.random(), name, startsAt, layout, clock.instant());
    events.save(event);
    return event;
  }
}
