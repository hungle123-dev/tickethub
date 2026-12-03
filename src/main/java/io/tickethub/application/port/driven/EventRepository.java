package io.tickethub.application.port.driven;

import io.tickethub.domain.Event;
import io.tickethub.domain.EventId;
import java.util.Optional;

/**
 * Nơi lưu và tìm lại sự kiện. Use case chỉ biết interface này, không biết dữ liệu nằm trong bộ nhớ,
 * file hay database.
 */
public interface EventRepository {

  /**
   * Lưu sự kiện. Nếu đã có sự kiện cùng {@link EventId}, bản mới thay thế bản cũ.
   *
   * @throws NullPointerException nếu {@code event} là null
   */
  void save(Event event);

  /**
   * Tìm sự kiện theo mã.
   *
   * @return sự kiện nếu có, {@link Optional#empty()} nếu không
   * @throws NullPointerException nếu {@code id} là null
   */
  Optional<Event> findById(EventId id);
}
