package io.tickethub.cli;

import picocli.CommandLine.Command;

/**
 * Nhóm lệnh làm việc với sự kiện. Bản thân nhóm không làm gì; gõ {@code tickethub event} mà thiếu
 * lệnh con thì picocli báo lỗi cú pháp.
 */
@Command(name = "event", mixinStandardHelpOptions = true, description = "Quản lý sự kiện.")
public final class EventCommand {}
