package io.tickethub.domain;

import io.tickethub.domain.error.InvalidInputException;
import java.util.UUID;

/** Mã định danh của một sự kiện. Bọc UUID để không truyền nhầm với các loại ID khác. */
public record EventId(UUID value) {

  /**
   * @throws InvalidInputException nếu giá trị null
   */
  public EventId {
    if (value == null) {
      throw new InvalidInputException("Mã sự kiện không được để trống");
    }
  }

  /** Tạo mã sự kiện ngẫu nhiên mới. */
  public static EventId random() {
    return new EventId(UUID.randomUUID());
  }
}
