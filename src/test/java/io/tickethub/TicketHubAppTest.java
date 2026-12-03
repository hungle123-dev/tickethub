package io.tickethub;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import picocli.CommandLine;

class TicketHubAppTest {

  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC);

  private final StringWriter out = new StringWriter();
  private final StringWriter err = new StringWriter();

  private int run(String... args) {
    CommandLine cmd = TicketHubApp.newCommandLine(CLOCK);
    cmd.setOut(new PrintWriter(out));
    cmd.setErr(new PrintWriter(err));
    cmd.setColorScheme(CommandLine.Help.defaultColorScheme(CommandLine.Help.Ansi.OFF));
    return cmd.execute(args);
  }

  @Test
  void helpListsUsageAndExitsZero() {
    int exitCode = run("--help");

    assertThat(exitCode).isZero();
    assertThat(out.toString()).contains("Usage: tickethub");
  }

  @Test
  void versionPrintsVersion() {
    int exitCode = run("--version");

    assertThat(exitCode).isZero();
    assertThat(out.toString()).contains("tickethub 0.1.0");
  }

  @Test
  void noArgumentsPrintsHint() {
    int exitCode = run();

    assertThat(exitCode).isZero();
    assertThat(out.toString()).contains("--help");
  }

  @Test
  void unknownOptionFailsWithUsageError() {
    int exitCode = run("--khong-ton-tai");

    assertThat(exitCode).isEqualTo(CommandLine.ExitCode.USAGE);
    assertThat(err.toString()).contains("Unknown option");
  }

  @Nested
  class EventCreate {

    /** Chạy {@code event create} với tên và số cột cố định, chỉ đổi ngày và số hàng. */
    private int createEvent(String date, String rows) {
      return run(
          "event",
          "create",
          "--name",
          "Rock Night",
          "--date",
          date,
          "--rows",
          rows,
          "--cols",
          "20");
    }

    @Test
    void createsEventAndPrintsItsId() {
      int exitCode = createEvent("2027-03-01", "10");

      assertThat(exitCode).isZero();
      assertThat(out.toString())
          .contains("Rock Night", "2027-03-01", "10 × 20", "200 ghế")
          .containsPattern("Mã sự kiện: [0-9a-f-]{36}");
    }

    @Test
    void pastDatePrintsReadableErrorWithoutStackTrace() {
      int exitCode = createEvent("2026-11-30", "10");

      assertThat(exitCode).isEqualTo(CommandLine.ExitCode.SOFTWARE);
      assertThat(err.toString()).startsWith("Lỗi: ").doesNotContain("Exception");
    }

    @Test
    void tooManyRowsPrintsReadableError() {
      int exitCode = createEvent("2027-03-01", "27");

      assertThat(exitCode).isEqualTo(CommandLine.ExitCode.SOFTWARE);
      assertThat(err.toString()).contains("Số hàng");
    }

    @Test
    void badDateFormatIsUsageError() {
      int exitCode = createEvent("01/03/2027", "10");

      assertThat(exitCode).isEqualTo(CommandLine.ExitCode.USAGE);
      assertThat(err.toString()).contains("--date");
    }

    @Test
    void missingNameIsUsageError() {
      int exitCode = run("event", "create", "--date", "2027-03-01", "--rows", "10", "--cols", "20");

      assertThat(exitCode).isEqualTo(CommandLine.ExitCode.USAGE);
      assertThat(err.toString()).contains("--name");
    }

    @Test
    void eventWithoutSubcommandIsUsageError() {
      int exitCode = run("event");

      assertThat(exitCode).isEqualTo(CommandLine.ExitCode.USAGE);
    }
  }
}
