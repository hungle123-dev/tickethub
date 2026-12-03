package io.tickethub.cli;

import io.tickethub.application.CreateEvent;
import io.tickethub.domain.Event;
import io.tickethub.domain.SeatLayout;
import java.io.PrintWriter;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;
import java.util.concurrent.Callable;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Spec;

/** Lệnh {@code event create}: đọc tham số, gọi use case {@link CreateEvent}, in kết quả. */
@Command(
    name = "create",
    mixinStandardHelpOptions = true,
    description = "Tạo sự kiện mới với sơ đồ ghế trống.")
public final class EventCreateCommand implements Callable<Integer> {

  private final CreateEvent createEvent;
  private final ZoneId zone;

  @Spec private CommandSpec spec;

  @Option(names = "--name", required = true, description = "Tên sự kiện.")
  private String name;

  @Option(names = "--date", required = true, description = "Ngày diễn ra, dạng yyyy-MM-dd.")
  private LocalDate date;

  @Option(names = "--rows", required = true, description = "Số hàng ghế (1-26).")
  private int rows;

  @Option(names = "--cols", required = true, description = "Số ghế mỗi hàng (1-99).")
  private int columns;

  /**
   * @param createEvent use case tạo sự kiện
   * @param zone múi giờ dùng để đổi ngày người dùng nhập thành thời điểm bắt đầu
   */
  public EventCreateCommand(CreateEvent createEvent, ZoneId zone) {
    this.createEvent = Objects.requireNonNull(createEvent, "createEvent không được null");
    this.zone = Objects.requireNonNull(zone, "zone không được null");
  }

  @Override
  public Integer call() {
    Instant startsAt = date.atStartOfDay(zone).toInstant();
    Event event = createEvent.execute(name, startsAt, new SeatLayout(rows, columns));

    PrintWriter out = spec.commandLine().getOut();
    out.printf(
        "Đã tạo sự kiện \"%s\" ngày %s, sơ đồ %d × %d (%d ghế).%n",
        event.name(), date, rows, columns, rows * columns);
    out.printf("Mã sự kiện: %s%n", event.id().value());
    return CommandLine.ExitCode.OK;
  }
}
