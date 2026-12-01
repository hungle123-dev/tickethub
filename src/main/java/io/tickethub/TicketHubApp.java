package io.tickethub;

import java.io.PrintWriter;
import java.util.concurrent.Callable;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Spec;

/**
 * Điểm vào của TicketHub CLI.
 *
 * <p>Đây cũng là "composition root": nơi duy nhất tạo và nối các đối tượng với nhau (dependency
 * injection bằng tay, xem story DOM-05). Các lệnh con (event, seat, booking...) sẽ được đăng ký ở
 * {@code subcommands} khi làm các story SEAT.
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
    System.exit(newCommandLine().execute(args));
  }

  /** Tạo {@link CommandLine} đã cấu hình; tách riêng để test được mà không gọi System.exit. */
  static CommandLine newCommandLine() {
    return new CommandLine(new TicketHubApp());
  }

  @Override
  public Integer call() {
    PrintWriter out = spec.commandLine().getOut();
    out.println("TicketHub CLI. Gõ 'tickethub --help' để xem danh sách lệnh.");
    return CommandLine.ExitCode.OK;
  }
}
