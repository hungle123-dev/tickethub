package io.tickethub;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.PrintWriter;
import java.io.StringWriter;
import org.junit.jupiter.api.Test;
import picocli.CommandLine;

class TicketHubAppTest {

  private final StringWriter out = new StringWriter();
  private final StringWriter err = new StringWriter();

  private int run(String... args) {
    CommandLine cmd = TicketHubApp.newCommandLine();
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
}
