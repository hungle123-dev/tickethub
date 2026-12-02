# G1.11 — Đọc hiểu codebase lớn

| | |
|---|---|
| **Mức** | ⚪ Bổ trợ (nhưng dùng mỗi ngày khi đi làm) |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1,5–2 giờ (chạy lệnh trên repo và trên mã nguồn thư viện) |
| **Cần biết trước** | [G1.01 Git cơ bản](01-git-co-ban.md) · [G1.04 Maven](04-maven.md) (dependency, `~/.m2`) · [G1.07 IDE và debugger](07-ide-debugger.md) (Go to definition, breakpoint) |
| **Dùng cho** | Thêm lệnh con picocli ở DOM-05 và các story SEAT · đọc lại code của chính mình sau vài tháng · vào team mới, đóng góp open source |
| **Roadmap** | GĐ1 — Đọc hiểu codebase lớn (đọc source của một thư viện open source) |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Đặt câu hỏi mục tiêu** trước khi đọc, và đi qua một codebase lạ theo 7 trạm "từ ngoài vào trong".
2. **Lần theo** một luồng thực thi bằng ba cách: đọc tĩnh, bật log nội bộ của thư viện, và debugger.
3. **Đọc mã nguồn picocli** để trả lời "chuyện gì xảy ra khi gõ `tickethub --help`", và **mã nguồn AssertJ** để trả lời "`assertThat(x).isEqualTo(y)` chạy thế nào, vì sao nối chuỗi được".
4. **Khảo cổ bằng Git**: tìm ai, khi nào, vì sao một dòng code được viết, bằng `log`, `blame`, `log -S`, `log -L`.
5. **Tìm kiếm** đúng thứ cần tìm bằng `git grep` và Find usages, và **thử nghiệm an toàn** bằng cách làm hỏng code có chủ đích.
6. **Ghi lại** hiểu biết thành sơ đồ luồng và ghi chú, và **hỏi** người khác theo cách giúp họ trả lời nhanh.

## Bản đồ bài học

```
 1. Một file 19.000 dòng ──► 2. Đừng đọc hết: câu hỏi mục tiêu ──► 3. 7 trạm từ ngoài vào trong
                                                                            │
 6. Tour AssertJ ◄── 5. Tour picocli: --help ◄── 4. Ba cách lần theo một luồng ◄┘
       │
       ▼
 7. Khảo cổ bằng Git ──► 8. Tìm kiếm, thử nghiệm an toàn ──► 9. Ghi chú và hỏi
                                                                    │
     14. Ôn tập ◄── 13. Phỏng vấn ◄── 12. Sai lầm ◄── 10–11. Luyện tập, áp dụng
```

---

## 1. Bài toán: một file 19.000 dòng

### 1.1. Tình huống

Ở DOM-05 và SEAT-01, bạn sẽ thêm lệnh con vào CLI: `tickethub event create --name "Rock Night" ...`. Mở [`TicketHubApp.java`](../../../src/main/java/io/tickethub/TicketHubApp.java), bạn thấy:

```java
@Command(
    name = "tickethub",
    mixinStandardHelpOptions = true,
    version = "tickethub 0.1.0-SNAPSHOT",
    description = "Mô phỏng sơ đồ ghế và đặt vé sự kiện.")
public final class TicketHubApp implements Callable<Integer> {
  // ...
  public static void main(String[] args) {
    System.exit(newCommandLine().execute(args));
  }
```

Vài câu hỏi bật ra ngay: `mixinStandardHelpOptions = true` làm gì mà tự nhiên có `--help` và `--version`? `execute` trả về số gì, ai quyết định? Javadoc nói "các lệnh con sẽ được đăng ký ở `subcommands`" thì đăng ký thế nào, và làm sao truyền dependency vào lệnh con khi làm DI bằng tay?

Câu trả lời nằm trong picocli. Bạn tải mã nguồn của bản 4.7.7 (bản trong `pom.xml`) về và thấy: gần như cả thư viện nằm trong **một file**, `CommandLine.java`, dài **19.287 dòng**. Tác giả cố ý để vậy, để ai muốn có thể chép thẳng một file nguồn vào project thay vì thêm dependency.

### 1.2. Ba cách ngây thơ

**Cách A: đọc từ dòng 1.** Giả sử bạn đọc hiểu được 300 dòng code lạ mỗi giờ (đã là nhanh). 19.287 dòng là hơn 60 giờ. Và đến dòng 10.000 bạn đã quên dòng 1.000.

**Cách B: chép ví dụ trên mạng, chạy được là thôi.** Được việc trước mắt. Nhưng đến khi cần một thứ ví dụ không có (test lệnh con mà không gọi `System.exit`, đổi mã thoát, truyền dependency vào lệnh con), bạn lại đứng trước bức tường cũ.

**Cách C: hỏi người khác ngay lập tức.** Người được hỏi phải bắt đầu từ con số không với bạn. Câu trả lời chung chung, và lần sau bạn vẫn không tự tìm được.

### 1.3. Ý tưởng then chốt

Không ai đọc hết một codebase lớn, kể cả người viết ra nó. Đọc code giống **dùng bản đồ một thành phố lạ**: bạn nắm vài trục đường chính, rồi chỉ đi sâu vào đúng khu phố mình cần tới. Kỹ năng không nằm ở việc đọc nhanh, mà ở việc **biết bỏ qua cái gì**.

Cái giá: bạn sẽ hiểu **một phần**, và phải chấp nhận vùng mờ. Với hầu hết công việc, như thế là đủ. Khi không đủ, bạn đi sâu thêm đúng chỗ đó.

---

## 2. Đừng đọc hết: bắt đầu bằng một câu hỏi

### 2.1. Câu hỏi mục tiêu

Trước khi mở file nào, viết ra **một câu hỏi** mà việc đọc phải trả lời. Câu hỏi tốt có dạng:

> "Để làm **X**, tôi cần biết **Y** nằm ở đâu và nó ảnh hưởng tới **Z** thế nào."

| ❌ Câu hỏi mơ hồ | ✅ Câu hỏi mục tiêu |
|---|---|
| "picocli hoạt động thế nào?" | "Khi chạy `tickethub --help`, đoạn code nào in ra `Usage: ...` và vì sao mã thoát là 0?" |
| "AssertJ viết ra sao?" | "`assertThat("A1").isEqualTo("A2")` tạo ra lỗi có dòng `expected:` / `but was:` bằng cách nào?" |
| "Hiểu toàn bộ TicketHub" | "Muốn thêm trạng thái `RESERVED` cho ghế, tôi phải sửa những file nào, test nào sẽ đỏ?" |

Câu hỏi mục tiêu cho bạn **điều kiện dừng**: trả lời xong là dừng đọc, dù còn 18.000 dòng chưa xem.

### 2.2. Đọc code khác đọc sách thế nào

Sách được viết để đọc tuần tự. Code thì không: nó được viết để **máy chạy**, theo thứ tự gọi hàm chứ không theo thứ tự dòng. Vì vậy cách đọc tự nhiên là **đi theo luồng thực thi** (ai gọi ai), xen với **nhìn cấu trúc** (cái gì nằm ở đâu). Mục 3 lo phần cấu trúc, mục 4 lo phần luồng.

---

## 3. Bảy trạm "từ ngoài vào trong"

Áp dụng cho bất kỳ codebase nào. Ví dụ dưới đây làm trên chính TicketHub, với kết quả thật.

| Trạm | Xem gì | Trả lời câu hỏi | Ở TicketHub |
|---|---|---|---|
| 1. Mục đích | README, tài liệu sản phẩm | Phần mềm này để làm gì, cho ai? | [`README.md`](../../../README.md), [SWE Roadmap](../../SWE-Roadmap.md) mục 4 |
| 2. Chạy được | Hướng dẫn build, test, chạy | Mình có tái tạo được trạng thái "chạy" không? | `./mvnw verify` → `Tests run: 75`; chạy `--help` |
| 3. Ngôn ngữ nghiệp vụ | Glossary, tài liệu domain | Các từ trong code nghĩa là gì? | [`glossary.md`](../../glossary.md): hold, booking, event... |
| 4. Kiến trúc | Sơ đồ, ADR | Các phần lớn là gì, nối với nhau ra sao, vì sao? | [`class-diagram-m0.md`](../../architecture/class-diagram-m0.md), [`docs/adr/`](../../adr/) |
| 5. Cấu trúc thư mục | Package, module, kích thước | Code nằm ở đâu, chỗ nào "nặng"? | `domain`, `application`, `infrastructure`, `cli` |
| 6. Điểm vào | `main`, controller, consumer | Chương trình bắt đầu chạy từ đâu? | `TicketHubApp.main` |
| 7. Một luồng | Đi theo một yêu cầu từ đầu tới cuối | Một việc cụ thể đi qua những đâu? | `--help` (mục 5) |

**Trạm 2 quan trọng hơn bạn nghĩ.** Một codebase bạn chưa chạy được thì bạn mới chỉ đọc *về* nó. Chạy được rồi thì bạn thử nghiệm được (mục 8), debug được (mục 4), và có một "đường cơ sở" để so: trước khi bạn sửa gì, 75 test xanh.

**Trạm 5 trên TicketHub**, đếm số dòng mỗi file Java để biết chỗ nào nặng:

```bash
git ls-files 'src/*.java' | xargs wc -l | sort -n
```

```
    6 src/main/java/io/tickethub/application/package-info.java
    6 src/main/java/io/tickethub/application/port/package-info.java
    6 src/main/java/io/tickethub/cli/package-info.java
  ...
   76 src/main/java/io/tickethub/domain/SeatCode.java
  112 src/main/java/io/tickethub/domain/Seat.java
  135 src/main/java/io/tickethub/domain/Money.java
  140 src/test/java/io/tickethub/domain/SeatTransitionTest.java
 1047 total
```

Chỉ nhìn danh sách này đã biết: `application`, `cli`, `infrastructure` mới là khung rỗng (chỉ có `package-info.java`); toàn bộ logic hiện nằm trong `domain`; và test nhiều gần bằng code. Không cần mở file nào.

> ✅ **Tự kiểm tra 3:** Bạn vừa vào một team có repo Spring Boot 300.000 dòng. Ngày đầu tiên, bạn làm trạm nào trước: đọc package lớn nhất, hay chạy được test?
> <details><summary>Đáp án</summary>Chạy được test (trạm 2), ngay sau khi đọc README (trạm 1). Chạy được mới có đường cơ sở để thử nghiệm, debug, và biết mình có làm hỏng gì không. Nếu chạy không được, đó là việc đầu tiên cần hỏi team, và thường cũng là thứ đáng ghi lại cho người mới sau bạn.</details>

---

## 4. Ba cách lần theo một luồng

Một **luồng** là chuỗi lời gọi hàm từ điểm vào tới kết quả. Có ba cách thấy nó, mỗi cách có giá riêng:

| Cách | Làm thế nào | Ưu | Nhược |
|---|---|---|---|
| **Đọc tĩnh** | Ctrl+Click (Go to definition), Find usages trong IDE | Thấy mọi nhánh có thể đi | Dễ lạc vào nhánh không bao giờ chạy; khó với interface, reflection |
| **Quan sát bằng log** | Bật log nội bộ của thư viện, hoặc thêm log tạm | Thấy **đúng** nhánh đã chạy, nhanh | Chỉ thấy những gì tác giả chọn ghi log |
| **Debugger** | Breakpoint, step into, xem call stack và biến | Thấy mọi thứ, kể cả giá trị | Chậm; dễ step quá sâu vào chi tiết không cần |

Cách hiệu quả là **phối hợp**: dùng log để có "bản đồ" nhánh thực sự chạy, rồi đọc tĩnh đúng những hàm có trong bản đồ, và chỉ bật debugger ở chỗ còn mờ. Mục 5 làm đúng như vậy.

---

## 5. Tour có hướng dẫn: picocli, `tickethub --help`

**Câu hỏi mục tiêu:** *"Khi chạy `tickethub --help`, đoạn code nào in ra `Usage: tickethub [-hV]`, và vì sao mã thoát là 0?"*

### 5.1. Chuẩn bị mã nguồn

Ba cách lấy mã nguồn của một dependency Maven:

- **Trong IDE:** Ctrl+Click vào `CommandLine` trong `TicketHubApp.java`. IntelliJ IDEA và VS Code (Extension Pack for Java) sẽ đề nghị tải mã nguồn nếu chưa có.
- **Bằng Maven:** `./mvnw dependency:sources` tải file `-sources.jar` của mọi dependency vào `~/.m2`.
- **Tải tay** từ Maven Central, theo mẫu đường dẫn `groupId/artifactId/version`: `https://repo1.maven.org/maven2/info/picocli/picocli/4.7.7/picocli-4.7.7-sources.jar`. File `.jar` là file zip; giải nén ra thư mục riêng ngoài repo.

Luôn đọc **đúng phiên bản** đang dùng (4.7.7, xem `pom.xml`). Code trên nhánh chính của GitHub có thể đã khác. Các số dòng trong mục này là của bản 4.7.7.

### 5.2. Trạm đầu: điểm vào

Từ `TicketHubApp.main`:

```java
System.exit(newCommandLine().execute(args));
// newCommandLine() = new CommandLine(new TicketHubApp())
```

Vậy luồng có hai pha: **dựng** (`new CommandLine(...)`) và **chạy** (`execute(args)`). Mã thoát là giá trị trả về của `execute`.

### 5.3. Bật log nội bộ để có bản đồ

picocli có sẵn một bộ ghi vết (class `Tracer`, dòng 18481), bật bằng system property `picocli.trace`. Chạy:

```bash
java -Dpicocli.trace=DEBUG -cp "<target/classes và jar picocli>" io.tickethub.TicketHubApp --help
```

Kết quả thật (rút gọn, giữ những dòng quan trọng):

```
[picocli DEBUG] Creating CommandSpec for io.tickethub.TicketHubApp@4b85612c with factory picocli.CommandLine$DefaultFactory
[picocli DEBUG] Creating CommandSpec for picocli.CommandLine$AutoHelpMixin@27082746 with factory ...
[picocli INFO]  Picocli version: 4.7.7, JVM: 27 ...
[picocli INFO]  Parsing 1 command line args [--help]
[picocli DEBUG] Initializing command 'tickethub' (user object: io.tickethub.TicketHubApp@4b85612c):
                2 options, 0 positional parameters, 0 required, 0 groups, 0 subcommands.
[picocli DEBUG] [0] Processing argument '--help'. Remainder=[]
[picocli DEBUG] Found option named '--help': field boolean picocli.CommandLine$AutoHelpMixin.helpRequested, arity=0
[picocli INFO]  Setting field boolean picocli.CommandLine$AutoHelpMixin.helpRequested to 'true' (was 'false') ...
[picocli DEBUG] Printing usage help for 'tickethub' as requested.
Usage: tickethub [-hV]
Mô phỏng sơ đồ ghế và đặt vé sự kiện.
  -h, --help      Show this help message and exit.
  -V, --version   Print version information and exit.
```

Đọc bản đồ này, ta có ngay ba manh mối:

1. Có một class tên **`AutoHelpMixin`** được tạo, và `--help` thực ra là một trường `boolean helpRequested` **của nó**, không phải của `TicketHubApp`.
2. Lệnh `tickethub` có **2 option**, dù `TicketHubApp` không khai báo `@Option` nào.
3. Dòng in usage đi kèm câu *"Printing usage help for 'tickethub' as requested."*. Tìm đúng câu này trong mã nguồn là tới chỗ in.

### 5.4. Đọc tĩnh, theo đúng các manh mối

**Manh mối 1: `AutoHelpMixin`** (dòng 15355). Tìm tên class trong file:

```java
static class AutoHelpMixin {
    private static final String KEY = "mixinStandardHelpOptions";

    @Option(names = {"${picocli.help.name.0:--h}", "${picocli.help.name.1:---help}"}, usageHelp = true, ...
            description = "Show this help message and exit.")
    private boolean helpRequested;

    @Option(names = {"${picocli.version.name.0:--V}", "${picocli.version.name.1:---version}"}, versionHelp = true, ...
            description = "Print version information and exit.")
    private boolean versionRequested;
}
```

Hai điều học được. Thứ nhất, `--help` và `--version` chỉ là hai `@Option` bình thường, được gắn cờ `usageHelp = true` và `versionHelp = true`. Thứ hai, tên option viết dạng `${picocli.help.name.0:--h}`: đây là cú pháp **biến có giá trị mặc định** `${tên:-mặc định}`. Nếu không ai đặt system property `picocli.help.name.0`, tên là `-h`. (Dấu `:-` là phân cách, phần sau nó là `-h`.)

**Ai gắn mixin này vào lệnh?** Tìm `AutoHelpMixin.KEY` hoặc tên thuộc tính annotation, sẽ tới `CommandSpec.mixinStandardHelpOptions(boolean)` (dòng 7401):

```java
public CommandSpec mixinStandardHelpOptions(boolean newValue) {
    if (newValue) {
        CommandSpec mixin = CommandSpec.forAnnotatedObject(new AutoHelpMixin(), new DefaultFactory());
        // ... nếu không trùng tên option đã có
        addMixin(AutoHelpMixin.KEY, mixin);
        // ...
```

Vậy là rõ manh mối 2: khi picocli dựng `CommandSpec` cho `TicketHubApp` và thấy `mixinStandardHelpOptions = true`, nó tạo một `AutoHelpMixin`, đọc hai `@Option` của nó, và **trộn** (mix in) vào lệnh. Đó là 2 option kia.

**Manh mối 3: ai in usage.** Tìm chuỗi `"Printing usage help for"`, tới hàm `executeHelpRequest` (dòng 1990):

```java
static Integer executeHelpRequest(List<CommandLine> parsedCommands) {
    for (CommandLine parsed : parsedCommands) {
        // ...
        if (parsed.isUsageHelpRequested()) {
            t.debug("Printing usage help for '%s' as requested.", ...);
            parsed.usage(out, colorScheme);
            return parsed.getCommandSpec().exitCodeOnUsageHelp();
        } else if (parsed.isVersionHelpRequested()) {
            // ... in phiên bản
            return parsed.getCommandSpec().exitCodeOnVersionHelp();
        }
        // ...
    }
    return null;   // không ai yêu cầu help
}
```

Và `exitCodeOnUsageHelp()` (dòng 7242) trả về `ExitCode.OK` nếu không ai cấu hình khác, mà `ExitCode.OK = 0` (dòng 1171). **Đó là câu trả lời cho "vì sao mã thoát là 0".**

**Nối các mảnh: ai gọi `executeHelpRequest`?** Đi ngược từ `execute(String... args)` (dòng 2169):

```java
public int execute(String... args) {
    // ...
    try {
        parseResult[0] = parseArgs(args);
        return enrichForBackwardsCompatibility(getExecutionStrategy()).execute(parseResult[0]);
    } catch (ParameterException ex) {
        return getParameterExceptionHandler().handleParseException(ex, args);
    } catch (ExecutionException ex) {
        // ...
    }
}
```

Chiến lược thực thi mặc định là `RunLast` (dòng 163: `executionStrategy = new RunLast()`). `RunLast` kế thừa `AbstractParseResultHandler`, mà hàm `execute(ParseResult)` của nó (dòng 2271) mở đầu bằng:

```java
Integer helpExitCode = executeHelpRequest(parseResult);
if (helpExitCode != null) { return helpExitCode; }
// ... không có help thì mới chạy lệnh của người dùng
```

### 5.5. Toàn cảnh luồng

```
TicketHubApp.main(["--help"])
 │
 ├─ new CommandLine(new TicketHubApp())                       ← pha DỰNG
 │    └─ đọc @Command bằng reflection → CommandSpec
 │         └─ mixinStandardHelpOptions = true
 │              └─ thêm AutoHelpMixin: option -h/--help, -V/--version
 │
 └─ execute(["--help"])                                       ← pha CHẠY
      ├─ parseArgs → Interpreter.parse
      │    └─ gặp "--help" → AutoHelpMixin.helpRequested = true
      └─ RunLast.execute(parseResult)
           └─ executeHelpRequest
                ├─ isUsageHelpRequested() == true
                ├─ usage(out) → in "Usage: tickethub [-hV]..."
                └─ return exitCodeOnUsageHelp() = ExitCode.OK = 0
 │
 └─ System.exit(0)
```

Từ 19.287 dòng, bạn chỉ cần đọc khoảng 100 dòng để trả lời trọn câu hỏi. Đó là ý nghĩa của "đọc theo câu hỏi mục tiêu".

### 5.6. Hai nhánh còn lại, xác nhận bằng log

**Không có tham số.** Chạy `tickethub` với trace:

```
[picocli DEBUG] Help was not requested. Continuing to process ParseResult...
[picocli DEBUG] RunLast: handling ParseResult...
[picocli DEBUG] RunLast: executing user object for 'tickethub'...
[picocli DEBUG] Invoking Callable::call on user object io.tickethub.TicketHubApp@4b85612c...
```

`executeHelpRequest` trả `null`, `RunLast` gọi `executeUserObject` (dòng 2023), hàm này thấy `TicketHubApp` là `Callable` nên gọi `call()`. `call()` in dòng gợi ý và trả `CommandLine.ExitCode.OK`.

**Gõ sai option.** Chạy `tickethub --hepl`:

```
Unknown option: '--hepl'
Possible solutions: --help
```

Mã thoát là **2**. Vì sao? `parseArgs` ném `ParameterException`, nhánh `catch` gọi bộ xử lý lỗi mặc định. Bộ này (dòng 164–170) in lỗi rồi trả `exitCodeOnInvalidInput()`, mặc định là `ExitCode.USAGE = 2`. Gợi ý `--help` đến từ `UnmatchedArgumentException.getSuggestions()`: với option lạ, nó gợi ý các option có cùng **hai ký tự đầu** (`he`). Nếu không có gợi ý nào, picocli in toàn bộ usage thay thế. Đó là lý do `tickethub --khong-ton-tai` in ra cả bảng usage.

### 5.7. Điều này giúp gì cho TicketHub?

Giờ bạn đọc [`TicketHubAppTest`](../../../src/test/java/io/tickethub/TicketHubAppTest.java) với con mắt khác:

- Test gọi `TicketHubApp.newCommandLine()` rồi `execute(...)`, **không** gọi `main`. Vì `main` gọi `System.exit`, sẽ tắt luôn JVM đang chạy test. Đó là lý do Javadoc của `newCommandLine` viết "tách riêng để test được mà không gọi System.exit".
- Test gọi `cmd.setOut(...)`, `cmd.setErr(...)` để bắt đầu ra. Bây giờ bạn biết vì sao nó hiệu quả: `executeHelpRequest` in vào `parsed.getOut()`, và lỗi tham số in vào `cmd.getErr()`.
- `unknownOptionFailsWithUsageError` kiểm tra mã thoát `CommandLine.ExitCode.USAGE` và chuỗi `"Unknown option"`: đúng hai thứ bạn vừa thấy trong mã nguồn.

> ✅ **Tự kiểm tra 5:** (a) Nếu bỏ `mixinStandardHelpOptions = true`, chạy `tickethub --help` sẽ ra sao? (b) Vì sao `tickethub --hepl` không in bảng usage còn `tickethub --khong-ton-tai` thì có?
> <details><summary>Đáp án</summary>(a) Không còn <code>AutoHelpMixin</code>, nên <code>--help</code> là option lạ: in <code>Unknown option: '--help'</code> và mã thoát 2. Vì lệnh không còn option nào bắt đầu bằng <code>he</code>, sẽ không có gợi ý, nên picocli in cả usage. (b) Với <code>--hepl</code>, có option cùng hai ký tự đầu <code>he</code> là <code>--help</code>, nên picocli in gợi ý và bỏ qua usage. Với <code>--khong-ton-tai</code>, không option nào bắt đầu bằng <code>kh</code>, không có gợi ý, nên in usage.</details>

---

## 6. Tour có hướng dẫn: AssertJ, `assertThat(x).isEqualTo(y)`

**Câu hỏi mục tiêu:** *"`assertThat("A1").isEqualTo("A2")` tạo ra lỗi `expected: "A2" but was: "A1"` bằng cách nào? Và vì sao viết được `assertThat(x).isNotNull().extracting(...).isEqualTo(...)` thành một chuỗi?"*

AssertJ lớn hơn picocli nhiều: mã nguồn `assertj-core` 3.27.7 (bản trong `pom.xml`) có **792 file Java**, khoảng 163.000 dòng tính cả Javadoc. Không có cách nào đọc hết; càng cần câu hỏi mục tiêu.

### 6.1. Trạm 5: cấu trúc thư mục

Giải nén `assertj-core-3.27.7-sources.jar`, nhìn thư mục `org/assertj/core/`:

```
api/            ← những gì bạn gọi: Assertions, StringAssert, AbstractAssert...
internal/       ← logic so sánh thật sự: Objects, Strings, Failures...
error/          ← tạo thông báo lỗi: ShouldBeEqual, ShouldNotBeNull...
presentation/   ← cách in giá trị ra chuỗi
...
```

Tên thư mục đã kể câu chuyện: tầng `api` mỏng, nhận lời gọi; tầng `internal` làm việc; tầng `error` lo thông báo. Một mẫu thiết kế phổ biến: **mặt tiền gọn, bên trong chia việc**.

### 6.2. Lần theo `assertThat("A1")`

Ctrl+Click vào `assertThat` trong một test TicketHub:

```java
// Assertions.java, dòng 3475
public static AbstractStringAssert<?> assertThat(String actual) {
  return AssertionsForClassTypes.assertThat(actual);
}

// AssertionsForClassTypes.java, dòng 603
public static AbstractStringAssert<?> assertThat(String actual) {
  return new StringAssert(actual);
}
```

`Assertions` có hàng trăm overload `assertThat` (cho `String`, `int`, `List`, `Optional`...); trình biên dịch chọn bản đúng theo **kiểu tĩnh** của đối số. Kiểm chứng bằng một file nháp: `assertThat("A1").getClass().getName()` in ra `org.assertj.core.api.StringAssert`.

### 6.3. Lần theo `.isEqualTo("A2")`

`StringAssert` kế thừa qua nhiều tầng, cuối cùng tới `AbstractAssert`:

```java
// AbstractAssert.java, dòng 374 (rút gọn)
public SELF isEqualTo(Object expected) {
  objects.assertEqual(info, actual, expected);
  return myself;
}

// internal/Objects.java, dòng 221
public void assertEqual(AssertionInfo info, Object actual, Object expected) {
  if (!areEqual(actual, expected))
    throw failures.failure(info, shouldBeEqual(actual, expected, comparisonStrategy, info.representation()));
}
```

Tầng `api` chỉ chuyển tiếp; tầng `internal` so sánh; nếu khác thì `error.ShouldBeEqual` dựng thông báo `expected: ... but was: ...`, `Failures` biến nó thành một `AssertionError` để ném ra.

**Một chi tiết bất ngờ, kiểm chứng bằng chạy thử.** Trong `ShouldBeEqual.java` có comment: nếu thư viện `opentest4j` có trên classpath thì AssertJ tạo `org.opentest4j.AssertionFailedError` (bằng reflection, để không bắt buộc phụ thuộc vào nó). JUnit 5/6 dùng opentest4j, và IDE dựa vào lớp lỗi này để hiển thị nút "So sánh" (diff giữa expected và actual). Chạy cùng một đoạn code với hai classpath:

```
classpath có opentest4j:     org.opentest4j.AssertionFailedError
classpath không opentest4j:  java.lang.AssertionError

(cả hai đều có thông báo)
expected: "A2"
 but was: "A1"
```

Đây là kiểu kiến thức chỉ có được khi đọc mã nguồn: nó giải thích vì sao trong test TicketHub (có JUnit) bạn thấy nút diff đẹp trong IDE, còn trong một file nháp chỉ có AssertJ thì không.

### 6.4. Vì sao nối chuỗi được: kiểu `SELF`

Khai báo của `AbstractAssert` (dòng 74):

```java
public abstract class AbstractAssert<SELF extends AbstractAssert<SELF, ACTUAL>, ACTUAL> ... {
  protected final ACTUAL actual;
  protected final SELF myself;

  protected AbstractAssert(ACTUAL actual, Class<?> selfType) {
    myself = (SELF) selfType.cast(this);
    this.actual = actual;
    // ...
  }
```

Vấn đề mà kiểu `SELF` giải quyết: `isEqualTo` nằm ở lớp cha chung. Nếu nó trả về `AbstractAssert`, thì sau `assertThat("A1").isEqualTo("A1")` bạn chỉ còn các method chung, mất `startsWith`, `hasSize`... của `StringAssert`. Với `SELF`, mỗi lớp con tự khai báo "tôi là `SELF`" (`StringAssert extends AbstractStringAssert<StringAssert>`), nên `isEqualTo` trả về đúng kiểu `StringAssert`, và chuỗi lời gọi giữ được mọi method của chuỗi. Kỹ thuật này có tên **self-bounded generic** (hoặc "curiously recurring template pattern").

Bạn sẽ tự dựng lại cơ chế này ở Bài 4 mục 10, để thấy tận mắt lỗi biên dịch khi thiếu nó.

> ✅ **Tự kiểm tra 6:** `assertThatThrownBy(() -> seat.hold())` trong `SeatTest` chạy thế nào? Gợi ý: dòng 1318 của `Assertions.java` là `return assertThat(catchThrowable(shouldRaiseThrowable)).hasBeenThrown();`.
> <details><summary>Đáp án</summary><code>catchThrowable</code> chạy lambda trong một khối try/catch và trả về exception bắt được (hoặc <code>null</code> nếu không có). Kết quả được bọc bằng <code>assertThat(Throwable)</code>, và <code>hasBeenThrown()</code> làm test đỏ nếu không có exception nào. Sau đó bạn nối tiếp <code>.isInstanceOf(...)</code>, <code>.hasMessageContaining(...)</code> nhờ cùng cơ chế <code>SELF</code>.</details>

---

## 7. Khảo cổ bằng Git: "vì sao dòng này được viết như vậy?"

Đọc code cho bạn biết code **làm gì**. Lịch sử Git cho bạn biết **vì sao**. Trên TicketHub, chạy thật:

**Lịch sử một file:**

```
$ git log --oneline -- src/main/java/io/tickethub/domain/Seat.java
5b45b3b feat(domain): add SeatCode, Money and Seat (#33)
```

**Ai viết dòng này, commit nào:**

```
$ git blame -L 128,128 src/main/java/io/tickethub/domain/Money.java
5b45b3bf (<tác giả> 2026-12-01 21:20:43 +0700 128)       return amount.setScale(digits, RoundingMode.UNNECESSARY);
```

`git blame -L` nhận cả biểu thức chính quy thay cho số dòng: `-L '/UNNECESSARY/,+1'`. Lưu ý trên **Git Bash cho Windows**, chuỗi bắt đầu bằng `/` bị tự đổi thành đường dẫn Windows và lệnh báo lỗi `usage: git blame ...`. Cách tránh: chạy `MSYS_NO_PATHCONV=1 git blame -L '/UNNECESSARY/,+1' ...`, hoặc dùng số dòng, hoặc chạy trong PowerShell.

**Commit nào thêm hoặc xóa một chuỗi** (gọi là "pickaxe"):

```
$ git log -S "UNNECESSARY" --oneline
5b45b3b feat(domain): add SeatCode, Money and Seat (#33)
```

**Lịch sử của một hàm** (theo dõi một khoảng dòng qua các commit):

```bash
git log -L '/static BigDecimal normalize/,+11:src/main/java/io/tickethub/domain/Money.java'
```

**Từ commit tới lý do.** Commit message cho biết đó là PR #33. Mở PR (`gh pr view 33` hoặc trên GitHub) để đọc phần "Thay đổi gì và vì sao". Với `Money`, mô tả PR và Javadoc giải thích: số tiền được chuẩn hóa về đúng số chữ số thập phân của đơn vị tiền, và `RoundingMode.UNNECESSARY` làm phép chuẩn hóa **ném lỗi** khi phải làm tròn (ví dụ `1000.5 VND`), thay vì làm tròn âm thầm.

Đây là lúc bạn thấy giá trị của quy ước ở ADR-0001: squash merge + tiêu đề PR theo Conventional Commits làm mỗi dòng trên `main` trỏ về đúng một PR có mô tả đầy đủ. Ở một repo mà commit message là "fix", "update", "wip", con đường từ dòng code tới lý do bị đứt.

> ✅ **Tự kiểm tra 7:** Bạn thấy một dòng code lạ và định xóa vì nghĩ nó thừa. Theo thứ tự, bạn làm gì trước khi xóa?
> <details><summary>Đáp án</summary>(1) <code>git blame</code> dòng đó để biết commit nào thêm nó; (2) đọc commit message và PR gốc để hiểu lý do; (3) tìm test liên quan (tìm theo tên method, hoặc xóa thử dòng đó rồi chạy test xem cái gì đỏ). Nguyên tắc này đôi khi được gọi là "hàng rào của Chesterton": đừng dỡ một hàng rào trước khi biết vì sao nó được dựng.</details>

---

## 8. Tìm kiếm và thử nghiệm an toàn

### 8.1. `git grep`: tìm trong những file Git theo dõi

`git grep` giống `grep -r` nhưng chỉ tìm trong file được Git theo dõi (bỏ qua `target/`, file nháp), và nhanh. Ví dụ thật trên TicketHub:

**Danh sách mọi lỗi nghiệp vụ:**

```
$ git grep -n "class .*Exception" -- src/main
src/main/java/io/tickethub/domain/error/DomainException.java:10:public abstract class DomainException extends RuntimeException {
src/main/java/io/tickethub/domain/error/InvalidInputException.java:4:public final class InvalidInputException extends DomainException {
src/main/java/io/tickethub/domain/error/InvalidSeatTransitionException.java:7:public final class InvalidSeatTransitionException extends DomainException {
src/main/java/io/tickethub/domain/error/SeatNotAvailableException.java:7:public final class SeatNotAvailableException extends DomainException {
```

So với [glossary](../../glossary.md) mục 4 (6 lỗi), bạn biết ngay `HoldExpiredException`, `EventNotFoundException`, `SeatNotFoundException` **chưa được viết**.

**Kiểm tra quy tắc phụ thuộc "domain không import package nào khác":**

```
$ git grep -n "import io.tickethub" -- src/main/java/io/tickethub/domain
src/main/java/io/tickethub/domain/Money.java:3:import io.tickethub.domain.error.InvalidInputException;
src/main/java/io/tickethub/domain/Seat.java:7:import io.tickethub.domain.error.InvalidInputException;
...
src/main/java/io/tickethub/domain/error/SeatNotAvailableException.java:4:import io.tickethub.domain.SeatStatus;
```

Mọi import đều là `io.tickethub.domain...`. Quy tắc đang được giữ. Một lệnh, một câu trả lời chắc chắn, không cần mở file nào.

**Mẹo tìm kiếm khác:**

- **Tìm theo tên test.** Muốn biết `Seat.cancel()` được mong đợi làm gì: `git grep -n "cancel" -- src/test`. Tên test tốt (`cancellingAHeldSeatFails`) là một câu đặc tả.
- **Find usages trong IDE** (Alt+F7 trong IntelliJ, Shift+F12 trong VS Code) chính xác hơn tìm chuỗi, vì nó hiểu Java: không nhầm `hold` trong comment với lời gọi `hold()`.
- **Tìm chuỗi thông báo lỗi.** Thấy thông báo lạ khi chạy? Tìm đúng chuỗi đó trong mã nguồn. Đó chính là cách ta tìm ra `executeHelpRequest` ở mục 5.4.

### 8.2. Làm hỏng có chủ đích

Muốn biết một dòng code được bảo vệ bởi những test nào, cách nhanh nhất là **làm hỏng nó** rồi chạy test:

1. Đảm bảo working tree sạch (`git status`).
2. Sửa một dòng theo cách bạn nghĩ là sai.
3. **Đoán trước** test nào sẽ đỏ, ghi ra giấy.
4. Chạy test, so với dự đoán.
5. Khôi phục: `git restore <file>`.

Tác giả PR #34 đã làm đúng như vậy: *"Đã thử phá `Seat.cancel()` (cho hủy từ mọi trạng thái): test bắt được 2 ô `AVAILABLE + CANCEL` và `HELD + CANCEL`, rồi khôi phục code."* Bạn sẽ làm một biến thể ở Bài 5, mục 10.

Kết quả có hai loại, đều quý: test đỏ đúng như đoán (bạn hiểu đúng code và test); hoặc **không test nào đỏ** (dòng đó không được test nào bảo vệ, một phát hiện đáng ghi lại).

---

## 9. Ghi lại và hỏi đúng cách

### 9.1. Ghi khi đọc

Bộ nhớ làm việc của bạn chỉ giữ được vài thứ cùng lúc. Đọc code lạ mà không ghi thì đến hàm thứ năm bạn quên hàm thứ nhất. Ghi ba thứ:

1. **Sơ đồ luồng** như mục 5.5: ai gọi ai, kèm tên file và số dòng.
2. **Từ điển nhỏ**: tên class/khái niệm lạ và nghĩa của nó (`AutoHelpMixin`: nơi định nghĩa `-h`/`-V`; `RunLast`: chiến lược thực thi mặc định...).
3. **Câu hỏi còn mở**: những gì chưa hiểu, để tìm tiếp hoặc để hỏi.

Ở công ty, ghi chú này thường thành **tài liệu onboarding** cho người vào sau. Đóng góp lại nó là một trong những việc có giá trị nhất mà người mới làm được, vì người mới là người duy nhất còn nhớ chỗ nào khó hiểu.

### 9.2. Hỏi sau khi đã tự tìm, và hỏi có chuẩn bị

Tự tìm trong một khoảng thời gian có giới hạn (15–30 phút), rồi hỏi. Một câu hỏi tốt cho người kia thấy bạn **đã tìm ở đâu, thấy gì, kẹt ở đâu**:

| ❌ | ✅ |
|---|---|
| "picocli in help ở đâu vậy?" | "Mình đang tìm vì sao `tickethub --help` trả mã thoát 0. Mình bật `-Dpicocli.trace=DEBUG`, thấy dòng 'Printing usage help', lần tới `executeHelpRequest` và thấy nó trả `exitCodeOnUsageHelp()`. Nhưng mình chưa rõ giá trị mặc định đó đặt ở đâu. Bạn chỉ giúp được không?" |

Câu thứ hai thường được trả lời trong một phút. Và rất hay xảy ra: trong lúc viết câu hỏi chi tiết như vậy, bạn tự tìm ra câu trả lời.

---

## 10. Luyện tập

Mọi bài chạy trên máy bạn. Mã nguồn thư viện giải nén ra một thư mục riêng **ngoài repo**. Không commit gì vào TicketHub.

### Bài 1: bảy trạm trên TicketHub (30 phút)

Đi qua 7 trạm ở mục 3 với TicketHub, giới hạn 30 phút. Kết quả là **một trang** ghi chú gồm: một câu về mục đích; lệnh build và kết quả; 5 thuật ngữ quan trọng nhất; sơ đồ các package và quy tắc phụ thuộc; điểm vào; một luồng bất kỳ.

<details>
<summary>🔑 Bài giải mẫu (rút gọn)</summary>

```
Mục đích: CLI mô phỏng sơ đồ ghế và đặt vé, chạy trong bộ nhớ (mốc M0).
Build:   ./mvnw verify → 75 test xanh, coverage, Spotless, Checkstyle.
Thuật ngữ: event (buổi diễn), seat (ghế của MỘT sự kiện), hold (giữ có hạn),
           booking (xác nhận hold), SeatStatus AVAILABLE/HELD/BOOKED.
Package: cli → application → domain;  infrastructure cài các port của application.
         domain không import gì ngoài domain (đã kiểm bằng git grep).
         Hiện chỉ domain có code; 3 package kia mới có package-info.
Điểm vào: TicketHubApp.main → newCommandLine().execute(args) → System.exit.
Một luồng: Seat.hold(): AVAILABLE → HELD, sai trạng thái thì SeatNotAvailableException.
Câu hỏi mở: lệnh con sẽ được nối vào TicketHubApp thế nào ở DOM-05?
```

</details>

### Bài 2: lần theo nhánh "không có tham số"

Chạy `tickethub` **không** tham số với `-Dpicocli.trace=DEBUG`. (a) Dòng log nào cho biết help không được yêu cầu? (b) Dòng nào cho biết `TicketHubApp.call()` được gọi? (c) Tìm hàm in ra dòng (b) trong `CommandLine.java` và đọc nó.

**Cách chạy** (sau `./mvnw compile`; trên Windows dùng `;` thay cho `:` trong classpath):

```bash
java -Dpicocli.trace=DEBUG -cp "target/classes:$HOME/.m2/repository/info/picocli/picocli/4.7.7/picocli-4.7.7.jar" io.tickethub.TicketHubApp
```

<details>
<summary>🔑 Lời giải</summary>

(a) `Help was not requested. Continuing to process ParseResult...`

(b) `Invoking Callable::call on user object io.tickethub.TicketHubApp@...`

(c) Tìm chuỗi `"Invoking Callable::call"`, tới `executeUserObject` (dòng 2023). Hàm kiểm tra `command instanceof Callable`, gọi `callable.call()`, lưu kết quả bằng `parsed.setExecutionResult(...)`. Nếu `call()` ném exception, nó được bọc trong `ExecutionException`, và `execute(String...)` bắt nó ở nhánh `catch (ExecutionException ex)`.

</details>

### Bài 3: mã thoát 2 đến từ đâu?

Không dùng debugger, chỉ đọc mã nguồn picocli 4.7.7: tìm chuỗi đường đi từ `execute(String...)` tới con số `2` khi gõ một option lạ. Ghi lại tên hàm và số dòng ở mỗi bước.

<details>
<summary>💡 Gợi ý</summary>

Bắt đầu từ nhánh `catch (ParameterException ex)` trong `execute`. Rồi tìm khai báo trường `parameterExceptionHandler`. Cuối cùng tìm `exitCodeOnInvalidInput` và `class ExitCode`.

</details>

<details>
<summary>🔑 Lời giải</summary>

1. `execute(String...)` (dòng 2169): `parseArgs(args)` ném `ParameterException` (cụ thể là `UnmatchedArgumentException`), nhánh `catch` gọi `getParameterExceptionHandler().handleParseException(ex, args)`.
2. Bộ xử lý mặc định là trường `parameterExceptionHandler` (dòng 164–170): gọi `DefaultExceptionHandler.internalHandleParseException` để in lỗi (dòng 1900: in message, in gợi ý nếu có, không có thì in usage), rồi trả `mappedExitCode(ex, ..., cmd.getCommandSpec().exitCodeOnInvalidInput())`.
3. `exitCodeOnInvalidInput` mặc định là `ExitCode.USAGE` (xem `initExitCodeOnInvalidInput`, dòng 7492), và `ExitCode.USAGE = 2` (dòng 1175).

</details>

### Bài 4: tự dựng cơ chế `SELF` của AssertJ

Viết file nháp `MiniAssertDemo.java` (ngoài repo) với hai phiên bản assert, rồi chạy `java MiniAssertDemo.java`.

```java
import java.util.Objects;

public class MiniAssertDemo {

  /** Phiên bản 1: không có kiểu SELF. */
  static class NaiveAssert {
    protected final Object actual;

    NaiveAssert(Object actual) {
      this.actual = actual;
    }

    NaiveAssert isNotNull() {
      if (actual == null) {
        throw new AssertionError("Expecting actual not to be null");
      }
      return this;
    }
  }

  static final class NaiveStringAssert extends NaiveAssert {
    NaiveStringAssert(String actual) {
      super(actual);
    }

    NaiveStringAssert startsWith(String prefix) {
      if (!((String) actual).startsWith(prefix)) {
        throw new AssertionError("Expecting \"" + actual + "\" to start with \"" + prefix + "\"");
      }
      return this;
    }
  }

  /** Phiên bản 2: kiểu SELF giống AbstractAssert của AssertJ. */
  abstract static class MiniAbstractAssert<S extends MiniAbstractAssert<S, A>, A> {
    protected final A actual;
    protected final S myself;

    @SuppressWarnings("unchecked")
    MiniAbstractAssert(A actual, Class<?> selfType) {
      this.actual = actual;
      this.myself = (S) selfType.cast(this);
    }

    S isNotNull() {
      if (actual == null) {
        throw new AssertionError("Expecting actual not to be null");
      }
      return myself;
    }

    S isEqualTo(Object expected) {
      if (!Objects.equals(actual, expected)) {
        throw new AssertionError("\nexpected: " + expected + "\n but was: " + actual);
      }
      return myself;
    }
  }

  static final class MiniStringAssert extends MiniAbstractAssert<MiniStringAssert, String> {
    MiniStringAssert(String actual) {
      super(actual, MiniStringAssert.class);
    }

    MiniStringAssert startsWith(String prefix) {
      if (!actual.startsWith(prefix)) {
        throw new AssertionError("Expecting \"" + actual + "\" to start with \"" + prefix + "\"");
      }
      return this;
    }
  }

  static MiniStringAssert assertThat(String actual) {
    return new MiniStringAssert(actual);
  }

  public static void main(String[] args) {
    assertThat("A10").isNotNull().startsWith("A").isEqualTo("A10");
    System.out.println("chuỗi assert 1: qua");
    try {
      assertThat("A10").isNotNull().isEqualTo("A2");
    } catch (AssertionError e) {
      System.out.println("chuỗi assert 2: " + e.getMessage().strip().replace("\n", " |"));
    }
    // Bỏ comment dòng dưới để thấy lỗi biên dịch của phiên bản 1:
    // new NaiveStringAssert("A10").isNotNull().startsWith("A");
  }
}
```

**Kết quả mong đợi:**

```
chuỗi assert 1: qua
chuỗi assert 2: expected: A2 | but was: A10
```

Rồi bỏ comment dòng cuối và chạy lại. **Đoán trước** lỗi gì, ở đâu.

<details>
<summary>🔑 Lời giải và giải thích</summary>

Lỗi biên dịch:

```
error: cannot find symbol
    new NaiveStringAssert("A10").isNotNull().startsWith("A");
                                            ^
  symbol:   method startsWith(String)
  location: class NaiveAssert
```

`isNotNull()` của phiên bản 1 khai báo trả về `NaiveAssert`. Dù đối tượng thật vẫn là `NaiveStringAssert`, trình biên dịch chỉ biết **kiểu tĩnh** `NaiveAssert`, mà kiểu này không có `startsWith`. Phiên bản 2 không bị vậy: `isNotNull()` trả về `S`, và `MiniStringAssert` đã tự khai báo `S = MiniStringAssert`. Ràng buộc `S extends MiniAbstractAssert<S, A>` đảm bảo `S` luôn là một lớp con của chính nó, nên bên trong lớp cha vẫn gọi được các method chung trên `myself`.

Cái giá: khai báo generic khó đọc, và phải có cú ép kiểu `(S) selfType.cast(this)` với `@SuppressWarnings("unchecked")`. AssertJ chấp nhận giá đó để người dùng có API nối chuỗi trơn tru.

</details>

### Bài 5: làm hỏng có chủ đích

Trong repo TicketHub (working tree sạch), sửa `Seat.cancel()` thành:

```java
public void cancel() {
  transition(HELD, AVAILABLE);   // sai có chủ đích: lẽ ra là BOOKED → AVAILABLE
}
```

Trước khi chạy, **ghi ra** những test nào sẽ đỏ (tên lớp, tên test, và với test parameterized thì ô nào của ma trận). Rồi chạy `./mvnw test`, so sánh, và khôi phục bằng `git restore src/main/java/io/tickethub/domain/Seat.java`.

<details>
<summary>💡 Gợi ý</summary>

Xét từng chỗ có gọi `cancel()` trong `src/test` (`git grep -n "cancel" -- src/test`). Với mỗi trạng thái xuất phát (`AVAILABLE`, `HELD`, `BOOKED`), code mới làm gì, và test mong đợi gì?

</details>

<details>
<summary>🔑 Lời giải</summary>

Với code mới, `cancel()` thành công khi ghế `HELD`, và ném `InvalidSeatTransitionException` ở mọi trạng thái khác.

| Test | Mong đợi | Code mới | Kết quả |
|---|---|---|---|
| `SeatTransitionTest.transition`, ô `AVAILABLE + CANCEL` | Lỗi chuyển trạng thái | Lỗi (vì không phải `HELD`) | Xanh |
| `SeatTransitionTest.transition`, ô `HELD + CANCEL` | Lỗi | Thành công, ghế về `AVAILABLE` | **Đỏ** |
| `SeatTransitionTest.transition`, ô `BOOKED + CANCEL` | Ghế về `AVAILABLE` | Lỗi | **Đỏ** |
| `SeatTest.cancelMakesBookedSeatAvailableAgain` | Ghế về `AVAILABLE` | Lỗi | **Đỏ** |
| `SeatTest.cancellingAHeldSeatFails` | Lỗi | Thành công | **Đỏ** |
| `SeatTransitionTest.onlyFourTransitionsAreAllowed` | Đếm ô thành công **trong `MATRIX`** | Không phụ thuộc code | Xanh |

Tổng cộng 4 lượt test đỏ: Maven báo `Tests run: 75, Failures: 2, Errors: 2`. Hai lượt là *failure* (mong đợi lỗi mà không có lỗi), hai lượt là *error* (exception `InvalidSeatTransitionException` không mong đợi bay ra khỏi test). Điều đáng học: `onlyFourTransitionsAreAllowed` **không** bắt được lỗi này, vì nó kiểm tra bảng đặc tả chứ không kiểm tra code. Mỗi test bảo vệ một thứ khác nhau; làm hỏng có chủ đích giúp bạn thấy rõ test nào bảo vệ cái gì.

</details>

### Bài 6: khảo cổ một quyết định

Dùng `git log -S`, `git blame` và PR gốc để trả lời: (a) Dòng `this.status = AVAILABLE;` trong constructor của `Seat` được thêm ở commit nào? (b) Vì sao `Seat` **không** ghi đè `equals`/`hashCode`? Trả lời bằng trích dẫn từ code hoặc PR, không trả lời bằng suy đoán.

<details>
<summary>🔑 Lời giải</summary>

(a) `git log -S "this.status = AVAILABLE" --oneline` cho ra `5b45b3b feat(domain): add SeatCode, Money and Seat (#33)`.

(b) Javadoc của `Seat`: *"Entity: hai đối tượng `Seat` khác nhau là hai ghế khác nhau, kể cả khi cùng mã (ghế `A1` của hai sự kiện). Vì vậy class này không ghi đè `equals`/`hashCode`."* Mô tả PR #33 cũng ghi trong bảng: *"Không ghi đè `equals` vì là entity"*. Test `seatsWithSameCodeAreDifferentEntities` trong `SeatTest` khóa hành vi này lại. Ba nguồn (Javadoc, PR, test) cùng nói một điều: đó là dấu hiệu của một quyết định có chủ đích, không phải sót.

</details>

---

## 11. Áp dụng vào TicketHub

### 11.1. Chuẩn bị cho DOM-05: đăng ký lệnh con

DOM-05 yêu cầu tách `domain`, `application`, `cli`, và [`TicketHubApp`](../../../src/main/java/io/tickethub/TicketHubApp.java) là "composition root", nơi duy nhất tạo và nối các đối tượng (DI bằng tay). Câu hỏi mục tiêu cho lần đọc picocli tiếp theo:

> "Làm sao đăng ký lệnh con `event`, `seat`, `booking` mà vẫn **truyền được use case** (đã tạo sẵn trong `TicketHubApp`) vào từng lệnh con?"

Hai hướng bạn sẽ gặp khi đọc tài liệu và mã nguồn picocli, kèm câu hỏi để tự quyết định (không có lời giải ở đây):

| Hướng | Bạn cần đọc gì | Câu hỏi để tự quyết |
|---|---|---|
| Khai báo trong annotation: `@Command(subcommands = {EventCommand.class, ...})` | Thuộc tính `subcommands` của `@Command`; interface `IFactory` và `DefaultFactory` (picocli tạo đối tượng lệnh con thế nào) | Picocli tạo đối tượng lệnh con bằng constructor không tham số. Vậy use case đi vào bằng cách nào? |
| Đăng ký bằng code: `commandLine.addSubcommand("event", new EventCommand(createEvent))` | `addSubcommand(String, Object)` (dòng 356) | Cách này hợp với "DI bằng tay" ra sao? `TicketHubAppTest` hiện tại cần sửa gì? |

Ghi lựa chọn và lý do vào ADR-0002 (DOM-05 yêu cầu ADR này). Đây là đúng loại quyết định mà phần "Các lựa chọn đã cân nhắc" của ADR sinh ra để ghi.

### 11.2. Một trang "bản đồ TicketHub" cho chính bạn

Kết quả Bài 1 là phiên bản đầu. Cập nhật nó ở cuối mỗi sprint: thêm package mới, luồng mới, quyết định mới. Đến M3, khi code tăng gấp nhiều lần, trang này là thứ giúp bạn (hoặc người xem portfolio của bạn) định hướng trong 5 phút. Nếu thấy đủ tốt, có thể đưa vào repo qua story DOC-02 (`CONTRIBUTING.md`).

### 11.3. Thói quen khi gặp hành vi lạ của thư viện

Khi một test liên quan tới picocli hay AssertJ cho kết quả bạn không hiểu, làm theo thứ tự: (1) viết câu hỏi mục tiêu; (2) tìm chuỗi thông báo lỗi trong mã nguồn đúng phiên bản; (3) bật log nội bộ nếu thư viện có (`picocli.trace`); (4) chỉ khi vẫn mờ mới đặt breakpoint vào mã nguồn thư viện. Ghi kết quả vào sổ tay.

---

## 12. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Đọc từ file đầu tới file cuối | Hàng chục giờ, quên ngay; không biết chỗ nào quan trọng | Câu hỏi mục tiêu, đọc theo luồng |
| Chỉ đọc, không chạy | Không có đường cơ sở, không thử nghiệm được | Trạm 2: chạy được test trước tiên |
| Đọc mã nguồn khác phiên bản đang dùng | Hành vi có thể khác; kết luận sai | Đọc `-sources.jar` đúng phiên bản trong `pom.xml` |
| Đọc tĩnh mọi nhánh `if` | Lạc vào nhánh không bao giờ chạy với trường hợp của bạn | Dùng log hoặc debugger để biết nhánh nào thật sự chạy |
| Step into mọi hàm trong debugger | Chìm vào chi tiết, mất câu hỏi gốc | Step over mặc định; chỉ step into hàm nằm trên đường tới câu trả lời |
| Sửa hoặc xóa code khi chưa biết vì sao nó ở đó | Phá một quyết định có chủ đích | `git blame` → PR gốc → test liên quan |
| Không ghi chú | Quên hàm đầu khi đọc tới hàm thứ năm | Sơ đồ luồng, từ điển nhỏ, câu hỏi mở |
| Hỏi ngay, hoặc ngại hỏi cả tuần | Lãng phí thời gian của người khác, hoặc của chính mình | Tự tìm có giới hạn 15–30 phút, rồi hỏi có chuẩn bị |
| Dùng `git blame -L '/regex/'` trên Git Bash Windows và tưởng Git hỏng | MSYS tự đổi chuỗi bắt đầu bằng `/` thành đường dẫn | `MSYS_NO_PATHCONV=1`, số dòng, hoặc PowerShell |

---

## 13. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Bạn vừa vào một team có codebase rất lớn. Tuần đầu bạn làm gì?</summary>

Trả lời bằng một quy trình: đọc README và tài liệu kiến trúc; build và chạy được test trên máy (ghi lại mọi chỗ vướng để cải thiện tài liệu onboarding); học thuật ngữ nghiệp vụ; xem cấu trúc module và điểm vào; rồi chọn **một task nhỏ thật** và lần theo luồng liên quan tới nó, thay vì cố hiểu tất cả. Dùng log, debugger, `git blame` và PR gốc để hiểu vì sao. Ghi chú lại và hỏi có chuẩn bị. Điểm cộng: nhắc tới việc đóng góp lại tài liệu onboarding.

</details>

<details>
<summary><b>Q2.</b> Làm sao bạn tìm được chỗ xử lý một tính năng khi không ai chỉ cho?</summary>

Đi từ thứ quan sát được: một chuỗi trên giao diện, một thông báo lỗi, một tham số dòng lệnh, một URL. Tìm chuỗi đó trong mã nguồn (`git grep`), rồi đi ngược bằng Find usages tới điểm vào. Nếu thư viện có log nội bộ thì bật lên để có bản đồ nhánh thực sự chạy. Ví dụ cụ thể: "Mình tìm vì sao một lệnh CLI trả mã thoát 2 bằng cách tìm chuỗi 'Unknown option' trong picocli, lần ra bộ xử lý lỗi tham số mặc định và giá trị `ExitCode.USAGE`."

</details>

<details>
<summary><b>Q3.</b> Bạn thấy một đoạn code trông thừa hoặc kỳ lạ. Bạn làm gì?</summary>

Không xóa ngay. Dùng `git blame` để tìm commit, đọc commit message và PR/issue gốc để hiểu lý do; tìm test bảo vệ nó (hoặc xóa thử trên máy và chạy test xem cái gì đỏ). Nếu vẫn không rõ, hỏi người viết hoặc người review. Nếu xác nhận là thừa thì xóa trong một PR riêng, ghi rõ lý do. Nhắc "hàng rào của Chesterton" nếu muốn, nhưng ví dụ thật có giá trị hơn.

</details>

<details>
<summary><b>Q4.</b> Kể về một lần bạn đọc mã nguồn của một thư viện open source.</summary>

Chọn một ví dụ có **câu hỏi cụ thể** và **kết quả cụ thể**. Ví dụ: "Mình muốn hiểu vì sao trong test có JUnit thì IDE hiện nút so sánh expected/actual, còn trong file nháp chỉ dùng AssertJ thì không. Mình đọc `ShouldBeEqual` trong AssertJ và thấy nó dùng reflection để tạo `AssertionFailedError` của opentest4j nếu thư viện đó có trên classpath. Mình chạy thử với hai classpath khác nhau để xác nhận." Câu chuyện cho thấy bạn đọc có mục tiêu và kiểm chứng bằng chạy thử.

</details>

---

## 14. Ôn tập

### 14.1. Tóm tắt (đọc lại sau 1 ngày)

- Không đọc hết. Bắt đầu bằng **một câu hỏi mục tiêu**, nó cũng là điều kiện dừng.
- 7 trạm từ ngoài vào trong: mục đích → chạy được → thuật ngữ → kiến trúc → thư mục → điểm vào → một luồng.
- Lần theo luồng bằng ba cách phối hợp: log nội bộ để có bản đồ, đọc tĩnh đúng các hàm trên bản đồ, debugger cho chỗ còn mờ.
- picocli: `mixinStandardHelpOptions` trộn `AutoHelpMixin` vào lệnh; `execute` → `RunLast` → `executeHelpRequest` in usage và trả `ExitCode.OK = 0`; option lạ trả `ExitCode.USAGE = 2`.
- AssertJ: `api` chuyển tiếp, `internal` so sánh, `error` dựng thông báo; kiểu `SELF` giúp nối chuỗi; có opentest4j thì ném `AssertionFailedError`.
- Git trả lời "vì sao": `log --`, `blame -L`, `log -S`, `log -L`, rồi đọc PR gốc.
- Làm hỏng có chủ đích để biết test nào bảo vệ dòng nào. Ghi chú khi đọc; hỏi sau khi đã tự tìm, kèm những gì đã thử.

### 14.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Câu hỏi mục tiêu dùng để làm gì? | Định hướng việc đọc và làm điều kiện dừng |
| Bảy trạm từ ngoài vào trong? | Mục đích, chạy được, thuật ngữ, kiến trúc, thư mục, điểm vào, một luồng |
| Bật log nội bộ của picocli thế nào? | System property `-Dpicocli.trace=DEBUG` |
| Ai tạo ra option `--help` khi `mixinStandardHelpOptions = true`? | `AutoHelpMixin`, được trộn vào `CommandSpec` |
| Chiến lược thực thi mặc định của picocli? | `RunLast` |
| Mã thoát mặc định khi in help? Khi option lạ? | 0 (`ExitCode.OK`); 2 (`ExitCode.USAGE`) |
| Vì sao chuỗi assert của AssertJ giữ được method riêng của từng kiểu? | Kiểu generic `SELF`: method chung trả về `SELF`, tức kiểu cụ thể của lớp con |
| Lệnh tìm commit thêm hoặc xóa một chuỗi? | `git log -S "chuỗi"` |
| Lấy mã nguồn của dependency Maven? | IDE tải sources, `./mvnw dependency:sources`, hoặc tải `-sources.jar` từ Maven Central |
| Trước khi xóa code lạ, làm gì? | `git blame` → đọc PR gốc → tìm test liên quan |

### 14.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người bạn: **"Làm sao để hiểu một file 19.000 dòng mà chỉ cần đọc khoảng 100 dòng?"** Câu trả lời tốt nhắc tới câu hỏi mục tiêu, log để biết nhánh nào thật sự chạy, và tìm chuỗi thông báo trong mã nguồn.

### 14.4. Luyện thêm

- Chọn một hành vi khác của picocli mà TicketHub sẽ cần, ví dụ cách nó chuyển chuỗi `"2027-03-01"` thành `LocalDate` cho option `--date` (tìm `ITypeConverter` và các bộ chuyển đổi dựng sẵn). Làm đủ quy trình: câu hỏi mục tiêu, log, đọc tĩnh, sơ đồ luồng.
- Với AssertJ: lần theo `assertThat(list).containsExactly(...)` tới chỗ dựng thông báo lỗi khi thứ tự sai.

## Đọc thêm

- *The Programmer's Brain* (Felienne Hermans, 2021): khoa học nhận thức về việc đọc code, giải thích vì sao ghi chú và sơ đồ giúp ích.
- *Code Reading: The Open Source Perspective* (Diomidis Spinellis, 2003).
- *Working Effectively with Legacy Code* (Michael Feathers): làm việc với code không có test, viết "characterization test" để khóa hành vi trước khi sửa.
- *Software Engineering at Google*, chương 3 "Knowledge Sharing".
- Tài liệu picocli (picocli.info), các phần về subcommand, exit code, và tracing. Tài liệu AssertJ (assertj.github.io/doc).
- [G1.07 IDE và debugger](07-ide-debugger.md): breakpoint, step, call stack.
