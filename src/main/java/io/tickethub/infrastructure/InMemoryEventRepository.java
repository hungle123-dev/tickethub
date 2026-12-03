package io.tickethub.infrastructure;

import io.tickethub.application.port.driven.EventRepository;
import io.tickethub.domain.Event;
import io.tickethub.domain.EventId;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Lưu sự kiện trong bộ nhớ bằng {@link HashMap}. Dữ liệu mất khi chương trình thoát.
 *
 * <p>Không an toàn khi nhiều luồng dùng cùng lúc (xem CONC-01).
 */
public final class InMemoryEventRepository implements EventRepository {

  private final Map<EventId, Event> events = new HashMap<>();

  /** Độ phức tạp: trung bình O(1). */
  @Override
  public void save(Event event) {
    Objects.requireNonNull(event, "event không được null");
    events.put(event.id(), event);
  }

  /** Độ phức tạp: trung bình O(1). */
  @Override
  public Optional<Event> findById(EventId id) {
    Objects.requireNonNull(id, "id không được null");
    return Optional.ofNullable(events.get(id));
  }
}
