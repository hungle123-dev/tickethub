package io.tickethub;

import io.tickethub.application.CreateEvent;
import io.tickethub.application.port.driven.EventRepository;
import io.tickethub.cli.EventCommand;
import io.tickethub.cli.EventCreateCommand;
import io.tickethub.domain.error.DomainException;
import io.tickethub.infrastructure.InMemoryEventRepository;
import java.io.PrintWriter;
import java.time.Clock;
import java.util.concurrent.Callable;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.ParseResult;
import picocli.CommandLine.Spec;

/**
 * Điểm vào của TicketHub CLI.
 *
 * <p>Đây cũng là "composition root": nơi duy nhất tạo và nối các đối tượng với nhau (dependency
 * injection bằng tay, xem story DOM-05). Chỉ lớp này biết cài đặt cụ thể nào đứng sau mỗi port.
 */
@Command(
    name = "tickethub",
    mixinStandardHelpOptions = true,
    version = "tickethub 0.1.0-SNAPSHOT",
    description = "Mô phỏng sơ đồ ghế và đặt vé sự kiện.")
public final class TicketHubApp implements Callable<Integer> {

  @Spec private CommandSpec spec;

  /**
   * Chạy CLI với tham số dòng lệnh.
   *
   * @param args tham số dòng lệnh
   */
  public static void main(String[] args) {
    System.exit(newCommandLine(Clock.systemDefaultZone()).execute(args));
  }

  /**
   * Tạo và nối mọi đối tượng, trả về {@link CommandLine} đã cấu hình. Tách riêng để test được với
   * đồng hồ cố định mà không gọi {@code System.exit}.
   */
  static CommandLine newCommandLine(Clock clock) {
    EventRepository events = new InMemoryEventRepository();
    CreateEvent createEvent = new CreateEvent(events, clock);

    CommandLine cmd = new CommandLine(new TicketHubApp());
    cmd.addSubcommand(
        new CommandLine(new EventCommand())
            .addSubcommand(new EventCreateCommand(createEvent, clock.getZone())));
    cmd.setExecutionExceptionHandler(TicketHubApp::printDomainError);
    return cmd;
  }

  /** Lỗi nghiệp vụ: in thông báo dễ đọc thay vì stack trace. Lỗi khác: để picocli xử lý. */
  private static int printDomainError(Exception ex, CommandLine cmd, ParseResult parseResult)
      throws Exception {
    if (ex instanceof DomainException) {
      cmd.getErr().println("Lỗi: " + ex.getMessage());
      return CommandLine.ExitCode.SOFTWARE;
    }
    throw ex;
  }

  @Override
  public Integer call() {
    PrintWriter out = spec.commandLine().getOut();
    out.println("TicketHub CLI. Gõ 'tickethub --help' để xem danh sách lệnh.");
    return CommandLine.ExitCode.OK;
  }
}
