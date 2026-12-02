# G1.07 — IDE và debugger

| | |
|---|---|
| **Mức** | 🟢 Cần ngay |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1,5–2 giờ (làm trên máy, có VS Code mở sẵn) |
| **Cần biết trước** | [G0.05 Mảng](../gd0-nen-tang/05-mang-danh-sach.md) (chỉ số bắt đầu từ 0) · [G0.14 Hệ điều hành](../gd0-nen-tang/14-he-dieu-hanh.md) (call stack, thread) · [G5.01 Unit test](../gd5-kiem-thu/01-unit-test.md) |
| **Dùng cho** | **SEAT-01** (chính) · mọi story về sau · CONC-01 (debug đa luồng) |
| **Roadmap** | GĐ1 — IDE & debugger: breakpoint, step, watch |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Cấu hình VS Code cho TicketHub, và giải thích vì sao IDE có thể báo "xanh" trong khi `./mvnw verify` báo đỏ.
2. Đi một phiên debug trọn vẹn: đặt breakpoint, step over/into/out, đọc call stack, thêm watch, chạy biểu thức trong Debug Console.
3. Dùng **conditional breakpoint**, **logpoint**, **exception breakpoint** để bắt lỗi chỉ xảy ra ở lần lặp thứ 9.999 hay ở ghế cuối hàng.
4. Gỡ lỗi theo **phương pháp khoa học**: tái hiện → giả thuyết → dự đoán → thí nghiệm → kết luận, có ghi nhật ký.
5. Giải thích debugger Java **dừng chương trình bằng cách nào** (JPDA, JDWP, bảng số dòng), và vì sao "xem biến" có thể làm thay đổi chương trình.
6. Debug một test JUnit, chạy `TicketHubApp` với tham số, và gắn (attach) debugger vào JVM đang chạy qua cổng 5005.

## Bản đồ bài học

```
 1. Bài toán: println và đoán ──► 2. IDE làm gì cho bạn ──► 3. Debugger chạy thế nào bên trong
                                                                    │
 6. Breakpoint nâng cao ◄── 5. Phiên debug trọn vẹn ◄── 4. Các nút điều khiển
        │
        ▼
 7. Debug test, app, JVM từ xa ──► 8. Phương pháp khoa học ──► 9. Đa luồng
                                                                    │
     13. Ôn tập ◄── 12. Phỏng vấn ◄── 11. Sai lầm ◄── 10. Luyện tập + Áp dụng SEAT-01
```

---

## 1. Bài toán: "giữ C7 mà sơ đồ lại tô cột 8"

### 1.1. Tình huống

Bạn vừa làm xong bản nháp SEAT-01 và thử giữ ghế cho **Rock Night** (10 hàng × 20 cột). Có hai triệu chứng:

- Giữ `C7 C8`, sơ đồ lại hiện chữ `H` ở **cột 8 và 9** của hàng C.
- Giữ `J20` (ghế cuối cùng của sân khấu), app **sập** với `ArrayIndexOutOfBoundsException`.

### 1.2. Cách ngây thơ: rải `println` và đoán

Phản xạ đầu tiên của người mới là thêm dòng in:

```java
Seat seat(SeatCode code) {
  int r = code.row() - 'A';
  int c = code.number();
  System.out.println("DEBUG r=" + r + " c=" + c);   // thêm vào, chạy lại, xem...
  return seats[r][c];
}
```

Cách này **có khi tìm ra lỗi**, nhưng nó đắt ở bốn chỗ:

| Vấn đề | Cụ thể |
|---|---|
| **Mỗi câu hỏi là một vòng sửa, biên dịch, chạy** | Muốn biết thêm `seats[r].length`? Sửa code, chạy lại. Mười câu hỏi là mười vòng |
| **Chỉ thấy cái bạn đã đoán trước** | Bạn in `r` và `c`, nhưng thủ phạm có thể là thứ bạn không nghĩ tới để in |
| **Ngập dữ liệu** | Đặt `println` trong vòng lặp tạo sơ đồ 10 × 20 là 200 dòng in ra, lỗi nằm ở dòng thứ 137 |
| **Rác còn sót** | Quên xóa một dòng `DEBUG` trước khi commit, nó đi thẳng ra cho người dùng |

**Debugger** giải quyết cả bốn: bạn **dừng** chương trình đúng ở dòng muốn xem, **hỏi bất kỳ câu nào** về trạng thái lúc đó (kể cả câu bạn chưa nghĩ tới khi bắt đầu), rồi đi tiếp từng bước. Không sửa một dòng code nào.

> 💬 **Nói thật:** `println` (và về sau là log) không vô dụng. Với lỗi đa luồng, lỗi trên server không attach được, hay lỗi cần nhìn diễn biến dài, log thường tốt hơn debugger (mục 9). Một kỹ sư giỏi dùng cả hai, và biết lúc nào dùng cái nào.

### 1.3. Ví dụ đời thường

Rải `println` giống như tìm chỗ rò nước trong tường bằng cách **khoan lỗ** ở chỗ bạn đoán: mỗi lỗ khoan là một lần đoán, đoán sai thì khoan tiếp. Debugger giống **camera nội soi**: luồn vào, dừng ở bất kỳ đâu, nhìn mọi thứ, không phá tường.

---

## 2. IDE làm gì cho bạn

### 2.1. IDE khác trình soạn thảo ở chỗ nào?

**IDE** (Integrated Development Environment, môi trường phát triển tích hợp) không chỉ tô màu chữ. Nó **hiểu code**: biết `seat(code)` ở dòng này gọi tới method nào, ai đang gọi `Seat.hold()`, đổi tên `SeatCode` thì phải sửa những file nào. Để làm được vậy, nó liên tục **biên dịch ngầm** code của bạn và giữ một bảng tra (index) mọi class, method, biến.

TicketHub dùng được với cả hai:

| | **VS Code** + Extension Pack for Java | **IntelliJ IDEA** (Community miễn phí) |
|---|---|---|
| Bộ "hiểu Java" | Eclipse JDT Language Server (của Red Hat) | Bộ phân tích riêng của JetBrains |
| Ưu | Nhẹ, dùng chung cho nhiều ngôn ngữ | Refactor và phân tích mạnh hơn, nhiều tính năng debug hơn |
| Nhược | Ít tính năng refactor hơn | Nặng hơn |

Bài này lấy **VS Code** làm chính, có ghi phím hoặc menu tương đương của IntelliJ.

### 2.2. Cài đặt VS Code cho TicketHub

1. Cài extension **Extension Pack for Java** (của Microsoft). Gói này gồm các extension chính: *Language Support for Java by Red Hat* (hiểu code), *Debugger for Java*, *Test Runner for Java*, *Maven for Java*, *Project Manager for Java*.
2. **File → Open Folder**, chọn thư mục chứa `pom.xml`. VS Code tự nhận đây là project Maven và nạp dependency.
3. TicketHub biên dịch với `maven.compiler.release=25`, nên VS Code cần biết JDK 25. Mở Command Palette (`Ctrl+Shift+P`), gõ **Java: Configure Java Runtime** để xem và chọn JDK.
4. Kiểm tra: mở `SeatCode.java`, giữ `Ctrl` và bấm vào `InvalidInputException`. Nếu nhảy sang được file của lỗi đó, IDE đã hiểu project.

### 2.3. Bên trong: vì sao IDE "xanh" mà Maven "đỏ"?

Language server của VS Code **biên dịch riêng**, bằng trình biên dịch của Eclipse (ECJ), **không phải** `javac` mà Maven dùng. Nó còn sinh ra các file cấu hình riêng. Mở `.gitignore` của TicketHub, bạn sẽ thấy đúng những file đó:

```
.classpath
.project
.settings/
bin/
```

Đây là các file JDT Language Server tạo ra khi nạp project. Chúng là **của riêng máy bạn**, nên không commit. Hệ quả thực tế:

| Hiện tượng | Lý do | Làm gì |
|---|---|---|
| IDE không báo lỗi, nhưng `./mvnw verify` đỏ | Maven còn chạy Spotless, Checkstyle, JaCoCo; IDE thì không | **`./mvnw verify` (và CI) là thước đo cuối cùng**, IDE chỉ là trợ lý |
| IDE báo đỏ lung tung sau khi đổi `pom.xml` | Index cũ chưa cập nhật | Command Palette → **Java: Clean Java Language Server Workspace** |
| Bấm **Format Document** (`Shift+Alt+F`) ra kiểu khác hẳn | Formatter của VS Code là của Eclipse, không phải google-java-format | Trước khi commit chạy `./mvnw spotless:apply` |

### 2.4. Điều hướng code: các phím đáng học đầu tiên

Các phím dưới đây là phím mặc định trên Windows.

| Việc | VS Code | IntelliJ IDEA |
|---|---|---|
| Mở file theo tên | `Ctrl+P` | `Ctrl+Shift+N` |
| Mở bảng lệnh (gõ tên lệnh) | `Ctrl+Shift+P` | `Ctrl+Shift+A` |
| Tìm class, method trong cả project | `Ctrl+T` | `Shift` `Shift` |
| Đi tới định nghĩa | `F12` hoặc `Ctrl+Click` | `Ctrl+B` hoặc `Ctrl+Click` |
| Xem định nghĩa trong khung nhỏ (peek) | `Alt+F12` | `Ctrl+Shift+I` |
| Ai đang dùng cái này? | `Shift+F12` | `Alt+F7` |
| Ai gọi method này, theo chuỗi? | Chuột phải → **Show Call Hierarchy** | `Ctrl+Alt+H` |
| Đổi tên an toàn ở mọi nơi | `F2` | `Shift+F6` |
| Gợi ý sửa nhanh | `Ctrl+.` | `Alt+Enter` |
| Menu refactor | `Ctrl+Shift+R` | `Ctrl+Alt+Shift+T` |
| Quay lại chỗ vừa đứng | `Alt+←` | `Ctrl+Alt+←` |

**Vì sao đổi tên bằng IDE mà không bằng Find & Replace?** Find & Replace thay **chuỗi ký tự**. Đổi `hold` thành `reserve` bằng Find & Replace sẽ đổi nhầm cả `holdAll`, `threshold`, và chữ "hold" trong comment. IDE đổi theo **ý nghĩa**: chỉ những chỗ thật sự trỏ tới method đó. Bài [G1.09](09-refactoring.md) dùng điều này rất nhiều.

> ✅ **Tự kiểm tra 2:** (a) Bạn sửa `pom.xml`, thêm một dependency, IDE vẫn báo "cannot find symbol" dù `./mvnw compile` chạy được. Làm gì? (b) Vì sao không commit `.vscode/launch.json` của TicketHub?
> <details><summary>Đáp án</summary>(a) Index của language server chưa cập nhật. Thử Command Palette → <b>Java: Clean Java Language Server Workspace</b> (VS Code sẽ khởi động lại và nạp lại project). (b) <code>.vscode/</code> nằm trong <code>.gitignore</code> của TicketHub: cấu hình IDE là của từng người, không áp cho cả nhóm. Thứ cả nhóm phải tuân theo (format, lint) nằm trong <code>pom.xml</code>.</details>

---

## 3. Debugger chạy thế nào bên trong?

Hiểu tầng này giúp bạn tự giải thích những hiện tượng "lạ" khi debug: breakpoint không dừng, biến không hiện tên, hay chương trình chạy khác đi chỉ vì bạn mở khung Variables.

### 3.1. Ba tầng của JPDA

Java có một kiến trúc debug chuẩn gọi là **JPDA** (Java Platform Debugger Architecture). Nó gồm ba tầng:

```
 VS Code (giao diện)                         JVM đang chạy chương trình của bạn
 ┌────────────────────┐                      ┌─────────────────────────────────┐
 │ nút F10, Variables │                      │ main thread ── holdAll ── seat  │
 │ Watch, Call Stack  │                      │        ▲                        │
 └─────────┬──────────┘                      │        │ JVMTI: dừng thread,    │
           │ Debug Adapter Protocol          │        │ đọc biến, đặt điểm dừng│
 ┌─────────▼──────────┐   JDWP qua socket    │ ┌──────┴──────┐                 │
 │ Java Debug Server  │◄────────────────────►│ │ debug agent │                 │
 │ (dùng thư viện JDI)│   (cổng TCP, vd 5005)│ └─────────────┘                 │
 └────────────────────┘                      └─────────────────────────────────┘
```

- **JVMTI** (JVM Tool Interface): "cửa sau" nằm **bên trong JVM**, cho phép dừng một thread, đọc biến cục bộ, đặt điểm dừng ở một lệnh bytecode.
- **JDWP** (Java Debug Wire Protocol): giao thức để một tiến trình **khác** (IDE) nói chuyện với JVM qua socket.
- **JDI** (Java Debug Interface): thư viện Java mà phía IDE dùng để gửi lệnh JDWP.

Nghĩa là **IDE và chương trình của bạn là hai tiến trình riêng**. Khi bạn bấm F10, VS Code gửi một thông điệp qua socket: "cho thread main chạy hết dòng này rồi dừng". Vì vậy mới có chuyện debug **từ xa** (mục 7.3): IDE trên laptop, JVM trên server, chỉ cần một cổng TCP.

### 3.2. Breakpoint đặt vào đâu? Bảng số dòng

Bạn đặt breakpoint ở **dòng 59 của file .java**, nhưng JVM không chạy file .java, nó chạy **bytecode**. Cầu nối là **bảng số dòng** (`LineNumberTable`) mà trình biên dịch ghi vào file `.class`. Xem thử bằng `javap -l` trên method `seat` của bài lab ở mục 5 (trích, đã chạy thật):

```
SeatDebugLab$Seat seat(SeatDebugLab$SeatCode);
  LineNumberTable:
    line 57: 0          ← dòng 57 bắt đầu ở lệnh bytecode số 0
    line 58: 8
    line 59: 13
  LocalVariableTable:
    Start  Length  Slot  Name   Signature
        0      22     1  code   LSeatDebugLab$SeatCode;
        8      14     2     r   I
       13       9     3     c   I
```

Debugger tra bảng: "dòng 59 là lệnh số 13", rồi nhờ JVMTI cài điểm dừng ở lệnh 13. Thread chạy tới đó thì bị treo lại, và IDE nhận được sự kiện "breakpoint hit".

Ba hệ quả thực tế:

1. **Breakpoint đặt trên dòng trống hoặc dòng comment** không ứng với lệnh bytecode nào, nên không dừng được (IDE thường dời nó tới dòng có code gần nhất, hoặc đánh dấu là không hợp lệ).
2. **Tên biến cục bộ** nằm trong `LocalVariableTable`, và bảng này **chỉ có khi biên dịch với `-g`**. Mặc định `javac` chỉ ghi số dòng và tên file. Mình đã thử: biên dịch không có `-g` thì `javap` chỉ in ra `LineNumberTable`. Maven (`maven-compiler-plugin`) mặc định bật thông tin debug, VS Code cũng vậy, nên bình thường bạn không gặp. Nhưng khi debug vào một thư viện bên ngoài mà không thấy tên biến, lý do là đây.
3. **Code bạn đang nhìn phải khớp với bytecode đang chạy.** Sửa file mà chưa biên dịch lại thì breakpoint "lệch dòng": dừng ở chỗ kỳ lạ, biến không như mong đợi.

### 3.3. "Xem biến" không phải lúc nào cũng vô hại

Khi bạn gõ một biểu thức vào Watch hay Debug Console, debugger **chạy thật** biểu thức đó **bên trong JVM đang dừng**. Khung Variables cũng gọi `toString()` của các đối tượng để hiển thị. Vì vậy:

- Watch `grid.holdAll(List.of(SeatCode.parse("B5")))` sẽ **giữ ghế B5 thật**. Mỗi lần dừng, Watch lại tính lại, tức là gọi lại lần nữa (và lần sau ném lỗi vì B5 đã HELD).
- Một `toString()` có tác dụng phụ hoặc chậm (đọc file, gọi mạng) sẽ chạy mỗi lần bạn bung một biến trong Variables.

Quy tắc: **Watch chỉ dùng biểu thức đọc** (getter, phép so sánh, phép tính). Muốn cố ý thay đổi trạng thái để thử một giả thuyết thì làm trong Debug Console, một lần, và biết rõ mình đang làm gì. Luyện tập 4 cho bạn thấy tận mắt.

### 3.4. Hot Code Replace: sửa code khi đang dừng

JVM cho phép **thay thân method** của một class đang chạy (gọi là HotSwap). VS Code tận dụng điều này: đang debug, bạn sửa thân một method rồi lưu, debugger nạp bản mới vào JVM mà không cần chạy lại. Thiết lập `java.debug.settings.hotCodeReplace` có ba giá trị: `manual` (mặc định, bấm nút trên thanh debug để áp dụng), `auto`, `never`.

Giới hạn quan trọng: JVM tiêu chuẩn **chỉ cho đổi thân method**. Thêm field, thêm method, đổi chữ ký method thì không áp dụng nóng được, phải chạy lại. Và các frame đang chạy dở vẫn đang chạy code cũ.

---

## 4. Các nút điều khiển

### 4.1. Bảng tra nhanh

| Khái niệm | Nghĩa | VS Code | IntelliJ IDEA |
|---|---|---|---|
| **Breakpoint** | Điểm dừng: thread chạy tới dòng này thì đứng lại | `F9`, hoặc bấm vào lề trái số dòng | `Ctrl+F8`, hoặc bấm vào lề |
| **Start Debugging** | Chạy chương trình dưới sự điều khiển của debugger | `F5` | `Shift+F9` |
| **Continue / Resume** | Chạy tiếp tới breakpoint kế tiếp | `F5` | `F9` |
| **Step Over** | Chạy **trọn** dòng hiện tại (kể cả các method nó gọi), dừng ở dòng kế tiếp | `F10` | `F8` |
| **Step Into** | Đi **vào trong** method được gọi ở dòng hiện tại | `F11` | `F7` |
| **Step Out** | Chạy hết method hiện tại, dừng ngay sau chỗ đã gọi nó | `Shift+F11` | `Shift+F8` |
| **Run to Cursor** | Chạy tới dòng con trỏ đang đứng, như một breakpoint dùng một lần | Chuột phải → **Run to Cursor** | `Alt+F9` |
| **Stop** | Dừng hẳn chương trình | `Shift+F5` | `Ctrl+F2` |
| **Restart** | Chạy lại từ đầu | `Ctrl+Shift+F5` | `Ctrl+F5` |
| **Variables** | Biến cục bộ và field của frame đang chọn | Khung VARIABLES (thanh Run and Debug) | Tab Variables |
| **Watch** | Biểu thức bạn tự viết, tự tính lại mỗi lần dừng | Khung WATCH, nút `+` | Nút "Add to Watches" |
| **Evaluate** | Chạy một biểu thức **một lần** lúc đang dừng | **Debug Console** (`Ctrl+Shift+Y`), gõ rồi Enter | `Alt+F8` |
| **Call stack** | Chuỗi các method đang chạy dở, method mới nhất ở trên cùng | Khung CALL STACK | Tab Frames |

### 4.2. Step Over, Into, Out khác nhau thế nào?

Lấy đoạn code sau, chương trình đang dừng ở dòng có mũi tên:

```java
void holdAll(List<SeatCode> codes) {
  for (SeatCode code : codes) {
►   seat(code).hold();          // dòng này gọi 2 method: seat(...) rồi hold()
  }
}
```

| Bấm | Chuyện gì xảy ra | Dừng ở đâu |
|---|---|---|
| **Step Over** (`F10`) | `seat(code)` và `hold()` chạy trọn, bạn không thấy bên trong | Dòng `for` (lần lặp kế), hoặc ra khỏi vòng lặp |
| **Step Into** (`F11`) | Vào method **đầu tiên** được gọi: `seat(code)` | Dòng đầu của `seat` |
| **Step Into** lần nữa sau khi `seat` trả về | Vào method thứ hai: `hold()` | Dòng đầu của `hold` |
| **Step Out** (`Shift+F11`) khi đang ở trong `seat` | Chạy hết `seat`, trả về nơi gọi | Lại ở dòng `seat(code).hold();`, phần `hold()` chưa chạy |

Một dòng gọi nhiều method thì Step Into vào theo **thứ tự thực thi**: biểu thức bên trong được tính trước, method bên ngoài sau. IntelliJ có thêm **Smart Step Into** (`Shift+F7`) cho bạn chọn muốn vào method nào trong dòng.

### 4.3. Call stack là gì khi nhìn trong debugger?

Mỗi lần một method được gọi, JVM đẩy một **frame** (khung chứa biến cục bộ và vị trí đang chạy) lên **stack** của thread ([G0.14](../gd0-nen-tang/14-he-dieu-hanh.md)). Khung CALL STACK chính là bức ảnh chụp stack đó:

```
Đang dừng trong seat():                 Bấm vào frame holdAll trong CALL STACK:

CALL STACK                              VARIABLES hiện biến của holdAll:
► SeatGrid.seat        line 59          codes = [C7, C8]
  SeatGrid.holdAll     line 64          code  = C7
  SeatDebugLab.main    line 84
```

Bấm vào frame bên dưới **không** quay ngược thời gian, mà cho bạn **xem biến của method gọi**, ở đúng thời điểm nó đang chờ method phía trên trả về. Đây là cách trả lời câu hỏi "giá trị sai này **từ đâu đến**?": đi ngược xuống stack cho tới frame nơi giá trị bắt đầu sai.

---

## 5. Một phiên debug trọn vẹn

Phần này là trọng tâm của bài. Làm theo trên máy, đừng chỉ đọc.

### 5.1. Chuẩn bị: file lab

Tạo file `SeatDebugLab.java` ở một thư mục **ngoài repo** (ví dụ `D:\lab\`), mở thư mục đó bằng VS Code. Đây là bản thu nhỏ của sơ đồ ghế, **cố ý có lỗi**. Chép nguyên văn, kể cả dòng trống, để số dòng khớp với bài (`seat` ở dòng 56–60, `holdAll` ở dòng 62–66, `main` ở dòng 82–87):

```java
import java.util.ArrayList;
import java.util.List;

/** Bản thu nhỏ của sơ đồ ghế, CÓ LỖI CÀI SẴN để tập debug. */
public class SeatDebugLab {

  enum SeatStatus { AVAILABLE, HELD, BOOKED }

  record SeatCode(char row, int number) {
    static SeatCode parse(String text) {
      return new SeatCode(text.charAt(0), Integer.parseInt(text.substring(1)));
    }

    @Override
    public String toString() {
      return String.valueOf(row) + number;
    }
  }

  static final class Seat {
    private final SeatCode code;
    private SeatStatus status = SeatStatus.AVAILABLE;

    Seat(SeatCode code) {
      this.code = code;
    }

    SeatCode code() {
      return code;
    }

    SeatStatus status() {
      return status;
    }

    void hold() {
      if (status != SeatStatus.AVAILABLE) {
        throw new IllegalStateException("Ghế " + code + " không còn trống (" + status + ")");
      }
      status = SeatStatus.HELD;
    }
  }

  static final class SeatGrid {
    private final Seat[][] seats;

    SeatGrid(int rows, int cols) {
      seats = new Seat[rows][cols];
      for (int r = 0; r < rows; r++) {
        for (int c = 0; c < cols; c++) {
          seats[r][c] = new Seat(new SeatCode((char) ('A' + r), c + 1));
        }
      }
    }

    Seat seat(SeatCode code) {
      int r = code.row() - 'A';
      int c = code.number();
      return seats[r][c];
    }

    void holdAll(List<SeatCode> codes) {
      for (SeatCode code : codes) {
        seat(code).hold();
      }
    }

    String render() {
      StringBuilder out = new StringBuilder();
      for (Seat[] row : seats) {
        out.append(row[0].code().row()).append("   ");
        List<String> cells = new ArrayList<>();
        for (Seat seat : row) {
          cells.add(seat.status() == SeatStatus.HELD ? "H" : ".");
        }
        out.append(String.join(" ", cells)).append('\n');
      }
      return out.toString();
    }
  }

  public static void main(String[] args) {
    SeatGrid grid = new SeatGrid(3, 10);
    grid.holdAll(List.of(SeatCode.parse("C7"), SeatCode.parse("C8")));
    System.out.print(grid.render());
    grid.holdAll(List.of(SeatCode.parse("A10")));
  }
}
```

VS Code chạy được file Java đơn lẻ không cần Maven: phía trên `main` sẽ hiện hai chữ nhỏ **Run | Debug** (gọi là CodeLens). Thấy hai chữ đó là đã sẵn sàng. (Ngoài terminal thì chạy `java SeatDebugLab.java`.)

> Đừng cố tìm lỗi bằng mắt trước. Mục đích là luyện **quy trình**, để lần sau gặp lỗi bạn không nhìn ra bằng mắt, bạn vẫn có cách tìm.

### 5.2. Bước 1: tái hiện, và ghi lại chính xác

Bấm **Run**. Kết quả (mình đã chạy thật):

```
A   . . . . . . . . . .
B   . . . . . . . . . .
C   . . . . . . . H H .
Exception in thread "main" java.lang.ArrayIndexOutOfBoundsException: Index 10 out of bounds for length 10
	at SeatDebugLab$SeatGrid.seat(SeatDebugLab.java:59)
	at SeatDebugLab$SeatGrid.holdAll(SeatDebugLab.java:64)
	at SeatDebugLab.main(SeatDebugLab.java:86)
```

Hai việc cần làm ngay, trước khi đụng tới debugger:

1. **Đọc stack trace từ trên xuống.** Dòng trên cùng là nơi lỗi nổ ra (`seat`, dòng 59), các dòng dưới là ai đã gọi tới đó. Stack trace chính là call stack được in ra lúc thread chết.
2. **Ghi triệu chứng thành câu so sánh được:** "Giữ C7, C8 thì ô thứ 8 và 9 của hàng C hiện H (mong đợi ô 7 và 8). Giữ A10 trên sơ đồ 10 cột thì `Index 10 out of bounds for length 10` (mong đợi giữ được)."

Lỗi tái hiện được **mỗi lần chạy**, với **đầu vào nhỏ** (3 hàng, 10 cột, 3 ghế). Đó là điều kiện tốt nhất để debug. Nếu lỗi chỉ xảy ra với sơ đồ 26 × 99 thì việc đầu tiên là thu nhỏ đầu vào cho tới khi còn ít dữ liệu nhất mà lỗi vẫn xảy ra.

### 5.3. Bước 2: đặt giả thuyết, kèm dự đoán cho từng giả thuyết

Ghi ra (giấy, hoặc file nháp) mọi nguyên nhân có thể, kèm **điều mình sẽ thấy nếu nó đúng**:

| # | Giả thuyết | Nếu đúng thì khi dừng trong `seat("C7")` ta sẽ thấy |
|---|---|---|
| H1 | `render` in lệch cột, dữ liệu vẫn đúng | `seat` trả đúng ghế C7; sau khi giữ, ô `seats[2][6]` là HELD |
| H2 | `seat` tra nhầm ô mảng | Ô `seats[r][c]` mang mã **khác** C7 |
| H3 | `SeatCode.parse` đọc sai số ghế | `code.number()` khác 7 |

Một giả thuyết **không có dự đoán** thì không kiểm chứng được. Viết dự đoán ra trước khi nhìn giúp bạn không tự lừa mình kiểu "à, nhìn cũng hợp lý".

### 5.4. Bước 3: thí nghiệm 1, dừng ở nơi phân biệt được các giả thuyết

Breakpoint nên đặt ở chỗ **phân biệt được các giả thuyết**. Cả ba giả thuyết đều đi qua `holdAll`, nên đặt ở đó.

1. Bấm vào lề trái của dòng 64, `seat(code).hold();`. Một chấm đỏ hiện ra.
2. Bấm **Debug** (CodeLens trên `main`). Chương trình chạy rồi dừng, dòng 64 được tô vàng.

Khung VARIABLES và CALL STACK lúc này:

```
VARIABLES
  Local
    code = C7                 ← VS Code hiển thị bằng toString() của SeatCode
    this = SeatDebugLab$SeatGrid@...
CALL STACK
► SeatGrid.holdAll   line 64
  SeatDebugLab.main  line 84
```

`code` là C7, đúng. Muốn biết `code.number()`, mở Debug Console (`Ctrl+Shift+Y`), gõ `code.number()`, Enter: ra `7`. **H3 bị loại.**

3. Bấm **Step Into** (`F11`). Debugger nhảy vào dòng đầu của `seat`. CALL STACK có thêm một tầng:

```
CALL STACK
► SeatGrid.seat      line 57      ← frame mới, nằm trên cùng
  SeatGrid.holdAll   line 64
  SeatDebugLab.main  line 84
```

4. Bấm **Step Over** (`F10`) hai lần. Mỗi lần một dòng chạy xong, VARIABLES cập nhật:

| Sau khi bấm | Dòng vừa chạy | VARIABLES |
|---|---|---|
| F10 lần 1 | `int r = code.row() - 'A';` | `code = C7`, `r = 2` |
| F10 lần 2 | `int c = code.number();` | `code = C7`, `r = 2`, `c = 7` |

Giờ đang đứng ở dòng 59 `return seats[r][c];`, **chưa chạy**.

5. Thêm hai **Watch** (khung WATCH, bấm `+`): `seats[r][c].code()` và `seats[r].length`. Kết quả:

```
WATCH
  seats[r][c].code() = C8        ← !!!
  seats[r].length    = 10
```

Dự đoán của **H2** khớp: ô `seats[2][7]` mang mã **C8**, không phải C7. Thử thêm trong Debug Console:

```
> seats[r][c - 1].code()
C7
```

Ô đúng nằm ở chỉ số `c - 1`. Lý do: mã ghế đánh số **từ 1**, mảng đánh chỉ số **từ 0**. Lúc tạo sơ đồ, constructor đã viết đúng `new SeatCode(..., c + 1)`, nhưng chiều tra ngược lại quên `- 1`. Đây là lỗi **lệch một** (off-by-one) kinh điển ([G0.05](../gd0-nen-tang/05-mang-danh-sach.md)).

6. Để chắc chắn loại **H1**, bấm **Continue** (`F5`). Chương trình dừng lần hai ở dòng 64, lần này `code = C8`. Lần lặp trước đã "giữ C7" (thật ra là giữ ô của C8). Gõ vào Debug Console:

```
> this.seats[2][6].status()
AVAILABLE                      ← ghế C7 thật vẫn trống
> this.seats[2][7].status()
HELD                           ← ghế C8 bị giữ nhầm
```

Dữ liệu đã sai **trước khi** `render` chạy, nên `render` không có lỗi. **H1 bị loại.** Chỉ còn H2.

> Mình đã kiểm chứng các giá trị ở bước này bằng `jdb`, debugger dòng lệnh có sẵn trong JDK (nói chuyện với JVM qua đúng giao thức JDWP như VS Code): dừng ở dòng 59 lần đầu cho `r = 2`, `c = 7`, `seats[r][c].code()` là `C8`, `seats[r].length` là `10`, `seats[r][c-1].code()` là `C7`, và lệnh `where` in ra đúng 3 frame `seat`, `holdAll`, `main`.

### 5.5. Bước 4: thí nghiệm 2, lỗi sập chỉ xảy ra ở ghế cuối hàng

Triệu chứng thứ hai có cùng nguyên nhân không? Dự đoán nếu H2 đúng: giữ A10 thì `c = 10`, mà hàng chỉ có 10 phần tử (chỉ số 0–9), nên nổ.

Ta muốn dừng **chỉ** ở lần gọi gây lỗi, không dừng ở C7, C8. Có hai cách:

**Cách A: conditional breakpoint.** Xóa breakpoint cũ. Chuột phải vào lề dòng 59 `return seats[r][c];` → **Add Conditional Breakpoint...** → chọn **Expression**, gõ:

```
c >= seats[r].length
```

Debug lại. Chương trình chạy qua C7, C8 mà không dừng (điều kiện sai), in sơ đồ, rồi dừng đúng một lần:

```
VARIABLES
  code = A10
  r = 0
  c = 10
WATCH
  seats[r].length = 10
```

**Cách B: exception breakpoint.** Trong khung BREAKPOINTS của thanh Run and Debug, tích ô **Uncaught Exceptions**. Debug lại: chương trình dừng ngay tại dòng ném `ArrayIndexOutOfBoundsException`, với toàn bộ biến còn nguyên. Cách này không cần đoán trước dòng nào.

Dự đoán khớp. Hai triệu chứng, **một** nguyên nhân.

### 5.6. Bước 5: viết kiểm tra hồi quy trước, sửa sau

Đừng sửa ngay. Trước hết viết một kiểm tra **đỏ** bắt được lỗi, để chắc rằng (1) bạn thật sự hiểu lỗi, (2) lỗi không bao giờ quay lại mà không ai biết. Trong file lab chưa có JUnit, nên thêm vào cuối `main` một vòng kiểm tra đơn giản:

```java
SeatGrid fresh = new SeatGrid(3, 10);
for (char row = 'A'; row <= 'C'; row++) {
  for (int number = 1; number <= 10; number++) {
    SeatCode code = new SeatCode(row, number);
    if (!fresh.seat(code).code().equals(code)) {
      throw new AssertionError("seat(" + code + ") trả về ghế " + fresh.seat(code).code());
    }
  }
}
```

(Tạm comment dòng `grid.holdAll(List.of(SeatCode.parse("A10")));` để chương trình chạy tới vòng kiểm tra.) Chạy: ném `AssertionError: seat(A1) trả về ghế A2`. Đỏ, đúng như mong đợi. Giờ mới sửa `int c = code.number();` thành `int c = code.number() - 1;`, bỏ comment dòng A10. Chạy lại: vòng kiểm tra qua hết, sơ đồ hiện `H` ở cột 7 và 8, giữ A10 thành công.

Để ý **cách viết kiểm tra**: nó không kiểm "ghế có HELD không", mà kiểm **danh tính**: "tra mã X thì được đúng ghế có mã X", cho **mọi** mã trong sơ đồ. Một test chỉ giữ A1 rồi kiểm "có ghế nào HELD" sẽ **xanh** dù code sai, vì ô A2 bị HELD thay. Mục 10.2 bàn kỹ hơn khi áp dụng vào SEAT-01.

> 💡 **Hot Code Replace:** thay vì dừng và chạy lại, bạn có thể sửa `- 1` ngay lúc đang dừng, lưu file, rồi áp dụng thay đổi (mục 3.4). Vì chỉ đổi thân method `seat`, JVM nhận được. Tiện, nhưng các frame đang chạy dở vẫn chạy code cũ, nên sau khi sửa hãy chạy lại từ đầu cho chắc.

### 5.7. Nhìn lại phiên debug

```
Tái hiện ─► Ghi triệu chứng ─► 3 giả thuyết + dự đoán
                                      │
          ┌───────────────────────────┘
          ▼
 Thí nghiệm 1: breakpoint ở holdAll, Step Into, Watch
   H3 loại (number = 7) · H2 khớp (seats[2][7] là C8) · H1 loại (dữ liệu sai trước render)
          │
          ▼
 Thí nghiệm 2: conditional / exception breakpoint ─► A10 cũng do H2
          │
          ▼
 Kiểm tra đỏ ─► sửa 1 dòng ─► kiểm tra xanh ─► giữ kiểm tra lại
```

Toàn bộ phiên chỉ dùng **4 thao tác**: đặt breakpoint, step, xem biến/watch, chạy biểu thức. Thứ làm nên khác biệt không phải là phím tắt, mà là **thứ tự suy nghĩ**: dự đoán trước, nhìn sau. Mục 8 hệ thống hóa thứ tự đó.

> ✅ **Tự kiểm tra 5:** (a) Ở bước 3 của 5.4, nếu bạn bấm **Step Over** thay vì **Step Into** thì sao? (b) Vì sao Watch `seats[r][c].code()` an toàn, còn Watch `grid.holdAll(...)` thì không?
> <details><summary>Đáp án</summary>(a) Cả <code>seat(code)</code> lẫn <code>hold()</code> chạy trọn, bạn không thấy được <code>r</code> và <code>c</code>; debugger dừng lại ở dòng 64 với <code>code = C8</code> (lần lặp kế). Vẫn "cứu" được bằng Debug Console (<code>this.seats[2][7].status()</code>), nhưng mất cơ hội nhìn bên trong <code>seat</code>. (b) <code>code()</code> chỉ đọc. <code>holdAll</code> đổi trạng thái ghế thật, và Watch được tính lại <b>mỗi lần dừng</b>, nên nó vừa làm sai dữ liệu vừa có thể ném lỗi ở lần tính thứ hai (mục 3.3).</details>

---

## 6. Breakpoint nâng cao

### 6.1. Conditional breakpoint

**Khi nào dùng:** breakpoint nằm trong vòng lặp hoặc method được gọi nhiều lần, mà bạn chỉ quan tâm một trường hợp.

**VS Code:** chuột phải vào lề → **Add Conditional Breakpoint...**, hoặc chuột phải vào breakpoint đã có → **Edit Breakpoint...**. Ô nhập có danh sách chọn:

| Loại | Ví dụ | Dừng khi |
|---|---|---|
| **Expression** | `code.row() == 'J' && code.number() == 20` | Biểu thức đúng |
| **Hit Count** | `9999` | Lần chạm thứ 9.999 |

**IntelliJ:** chuột phải vào breakpoint, ô **Condition**.

**Cái giá phải trả:** mỗi lần thread chạm dòng đó, JVM vẫn phải **dừng thread, báo cho IDE, IDE tính biểu thức** (qua JDWP), rồi mới cho chạy tiếp nếu điều kiện sai. Trong vòng lặp nóng chạy hàng triệu lần, chương trình có thể chậm đi rất nhiều. Nếu quá chậm, cách thay thế là tạm thêm một `if` vào code rồi đặt breakpoint thường bên trong (và nhớ xóa).

### 6.2. Logpoint: `println` không cần sửa code

**Logpoint** là breakpoint **không dừng**, chỉ in một dòng ra Debug Console. VS Code: chuột phải vào lề → **Add Logpoint...**, gõ thông điệp, biểu thức đặt trong ngoặc nhọn:

```
seat({code}) → r={r}, c={c}
```

Ưu điểm so với `println`: không sửa code, không biên dịch lại, không lo quên xóa trước khi commit. IntelliJ: tạo breakpoint, bỏ chọn **Suspend**, bật **Evaluate and log**.

### 6.3. Exception breakpoint

Dừng **ngay tại chỗ ném** một exception, với mọi biến còn nguyên, thay vì đọc stack trace sau khi chương trình đã chết.

**VS Code:** khung BREAKPOINTS có hai ô:

- **Uncaught Exceptions**: dừng khi exception **không có ai bắt** (sắp làm thread chết).
- **Caught Exceptions**: dừng cả khi exception **sẽ bị bắt** ở đâu đó. Rất cần với test, vì `assertThatThrownBy` của AssertJ **bắt** exception để kiểm tra.

Bật **Caught Exceptions** mà không lọc thì debugger có thể dừng cả ở những exception mà JDK và thư viện tự ném rồi tự bắt trong nội bộ. Hai thiết lập của Debugger for Java giúp lọc (đặt trong `settings.json` của VS Code):

```json
{
  "java.debug.settings.exceptionBreakpoint.exceptionTypes": [
    "io.tickethub.domain.error.InvalidSeatTransitionException"
  ],
  "java.debug.settings.exceptionBreakpoint.skipClasses": ["$JDK", "$Libraries"]
}
```

`exceptionTypes` chỉ dừng với loại exception đó (và lớp con của nó). `skipClasses` bỏ qua exception ném ra từ code của JDK (`$JDK`) và của thư viện (`$Libraries`).

**IntelliJ:** `Ctrl+Shift+F8` (View Breakpoints) → `+` → **Java Exception Breakpoints**, gõ tên class, chọn Caught/Uncaught.

### 6.4. Data breakpoint (watchpoint): ai đã đổi field này?

Câu hỏi hay gặp: "ghế A1 bị chuyển sang HELD **ở đâu**?" Đặt breakpoint ở mọi chỗ gọi `hold()` thì quá nhiều. Thay vào đó, đặt điểm dừng lên **field** `status`: chương trình dừng **mỗi khi field đó bị ghi**.

- **VS Code:** đang debug, trong khung VARIABLES, chuột phải vào field (ví dụ `status` của một `Seat`) → **Break on Value Change**.
- **IntelliJ:** bấm vào lề ở dòng **khai báo field** (`private SeatStatus status;`) để tạo field watchpoint.

Khi dừng, CALL STACK cho bạn biết chính xác chuỗi lời gọi nào đã ghi field.

### 6.5. Bảng chọn nhanh

| Câu hỏi của bạn | Dùng |
|---|---|
| "Ở dòng này, biến bằng bao nhiêu?" | Breakpoint thường |
| "Chỉ khi mã ghế là J20 thì sao?" | Conditional breakpoint |
| "Giá trị thay đổi thế nào qua 200 lần lặp?" | Logpoint |
| "Exception này ném ra từ đâu, lúc đó trạng thái ra sao?" | Exception breakpoint |
| "Ai đã sửa field này?" | Data breakpoint / field watchpoint |

---

## 7. Debug test, debug app, debug JVM từ xa

### 7.1. Debug một test JUnit (cách dùng nhiều nhất)

Khi làm TicketHub, **gần như mọi phiên debug nên bắt đầu từ một test**: test tái hiện lỗi chính xác, chạy nhanh, lặp lại được.

- **VS Code:** mở file test (ví dụ `SeatTest.java`). Cạnh tên class và từng method test có biểu tượng chạy ở lề trái. **Chuột phải** vào biểu tượng → **Debug Test**. Hoặc mở khung **Testing** (biểu tượng bình thí nghiệm ở thanh bên trái), rê chuột vào test, bấm nút debug.
- **IntelliJ:** bấm biểu tượng ở lề → **Debug '...'**.

Với test tham số hóa như `SeatTransitionTest` (12 trường hợp chạy qua cùng một method), breakpoint trong method test sẽ dừng **12 lần**. Đây là chỗ conditional breakpoint phát huy tác dụng (Bài 2).

### 7.2. Debug `TicketHubApp` với tham số dòng lệnh

Khi đã có lệnh `seat map` (SEAT-02), bạn sẽ muốn debug đúng lệnh đó. VS Code dùng file `.vscode/launch.json` (thanh Run and Debug → **create a launch.json file** → Java):

```json
{
  "version": "0.2.0",
  "configurations": [
    {
      "type": "java",
      "name": "TicketHub: seat map e1",
      "request": "launch",
      "mainClass": "io.tickethub.TicketHubApp",
      "args": "seat map e1"
    }
  ]
}
```

Chọn cấu hình này trong danh sách ở thanh Run and Debug rồi bấm `F5`. `args` nhận một chuỗi hoặc một mảng; muốn truyền thêm tùy chọn cho JVM thì dùng `vmArgs`. Như đã nói ở 2.3, `.vscode/` nằm trong `.gitignore`, nên file này chỉ ở máy bạn.

**IntelliJ:** Run → Edit Configurations → `+` → Application, chọn main class, điền **Program arguments**.

Lưu ý: `TicketHubApp.main` gọi `System.exit(...)`, nên debug qua `main` thì JVM tắt ngay khi lệnh chạy xong. Đó là lý do code tách ra `newCommandLine()` (javadoc của nó ghi: "tách riêng để test được mà không gọi System.exit"): `TicketHubAppTest` gọi thẳng `newCommandLine().execute(...)`, và debug test đó thường tiện hơn.

### 7.3. Gắn debugger vào một JVM đang chạy (attach)

Đôi khi chương trình không do IDE khởi động: test chạy bởi Maven, app chạy trong container ở M5. Khi đó ta bảo JVM **mở cổng JDWP** và IDE **gắn vào** sau.

**Debug test do Maven chạy.** Surefire (plugin chạy test của Maven) có sẵn cờ:

```bash
./mvnw test -Dtest=SeatTest -Dmaven.surefire.debug
```

JVM chạy test sẽ **dừng chờ** ở cổng 5005 cho tới khi có debugger gắn vào. Trong VS Code, thêm cấu hình attach vào `launch.json`:

```json
{
  "type": "java",
  "name": "Attach 5005",
  "request": "attach",
  "hostName": "localhost",
  "port": 5005
}
```

Chọn "Attach 5005", bấm `F5`. Test bắt đầu chạy và dừng ở breakpoint của bạn.

**JVM bất kỳ.** Thêm tùy chọn agent khi chạy `java` (ví dụ với một file jar):

```bash
java -agentlib:jdwp=transport=dt_socket,server=y,suspend=y,address=*:5005 -jar app.jar
```

| Tham số | Nghĩa |
|---|---|
| `transport=dt_socket` | Nói chuyện qua socket TCP |
| `server=y` | JVM lắng nghe, IDE là bên kết nối tới |
| `suspend=y` | Chưa chạy `main` cho tới khi có debugger gắn vào (dùng `n` nếu muốn chạy luôn) |
| `address=*:5005` | Cổng 5005. Từ Java 9, chỉ ghi `5005` thì JVM chỉ nghe trên localhost; `*:` nghĩa là nghe trên mọi địa chỉ mạng |

> ⚠️ **Không bao giờ mở cổng JDWP trên production hay ra mạng công khai.** Ai kết nối được vào cổng đó là **chạy được code tùy ý** trong JVM của bạn (nhớ mục 3.3: Evaluate chạy code thật), và JDWP không có xác thực. Ở M5–M6, lỗi production được điều tra bằng log, metric, trace ([G7.01](../gd7-giam-sat/01-logging.md)), không phải bằng breakpoint.

---

## 8. Phương pháp khoa học khi gỡ lỗi

### 8.1. Vì sao cần "phương pháp"?

Phiên debug ở mục 5 suôn sẻ vì lỗi nhỏ. Với lỗi khó, người mới hay rơi vào vòng **sửa thử**: đổi một dòng, chạy, chưa được, đổi dòng khác, chạy... Sau một giờ, code đã bị sửa ở năm chỗ, không ai nhớ chỗ nào là cần, và lỗi có khi vẫn còn.

Andreas Zeller (tác giả *Why Programs Fail*) đề xuất coi gỡ lỗi là **thí nghiệm khoa học**:

```
           ┌──────────────────────────────────────────────────┐
           ▼                                                  │
  Quan sát ──► Giả thuyết ──► Dự đoán ──► Thí nghiệm ──► Kết luận
  (tái hiện,    ("seat tra     ("nếu đúng,   (breakpoint,    (giả thuyết bị
   triệu chứng)  nhầm ô")       seats[r][c]   watch, test)    loại hay được
                                là C8")                       củng cố?)
```

Lặp vòng này cho tới khi chỉ còn **một** giả thuyết giải thích được **mọi** quan sát. Khi đó, và chỉ khi đó, mới sửa.

### 8.2. Nhật ký gỡ lỗi

Ghi mỗi vòng thành một dòng. Nhật ký cho phiên ở mục 5:

| # | Giả thuyết | Dự đoán | Thí nghiệm | Kết quả | Kết luận |
|---|---|---|---|---|---|
| 1 | H3: parse sai số | `code.number() != 7` | Debug Console tại `holdAll` | `7` | Loại H3 |
| 2 | H2: tra nhầm ô | `seats[r][c].code() != C7` | Step Into `seat`, Watch | `C8` | Củng cố H2 |
| 3 | H1: render lệch | `seats[2][6]` là HELD | Debug Console ở lần dừng thứ 2 | `AVAILABLE` | Loại H1 |
| 4 | A10 cũng do H2 | `c = 10 = length` | Conditional breakpoint | `c = 10`, `length = 10` | H2 giải thích cả 2 triệu chứng |

Nghe có vẻ thừa với lỗi 5 phút. Nhưng với lỗi kéo dài nhiều giờ (hay nhiều ngày, như lỗi đa luồng ở CONC-01), nhật ký giúp bạn **không thử lại thứ đã loại**, và là nguyên liệu sẵn cho mô tả PR hoặc postmortem ([G7.05](../gd7-giam-sat/05-su-co-postmortem.md)).

### 8.3. Các kỹ thuật đi kèm

| Kỹ thuật | Ý tưởng | Ví dụ TicketHub |
|---|---|---|
| **Thu nhỏ đầu vào** | Bớt dần dữ liệu cho tới khi bớt thêm thì lỗi biến mất | Sơ đồ 26 × 99 có lỗi → thử 3 × 10 → vẫn lỗi → làm việc với 3 × 10 |
| **Chia đôi** (divide and conquer) | Dữ liệu đúng ở đầu, sai ở cuối: kiểm tra ở giữa, loại một nửa | Dừng ở `holdAll` thấy dữ liệu đã sai trước `render`, loại cả nửa "hiển thị" |
| **Chia đôi theo lịch sử** | Tuần trước còn đúng, giờ sai: tìm commit gây lỗi bằng `git bisect` ([G1.02](02-git-nang-cao.md)) | 64 commit chỉ cần khoảng 6 lần thử |
| **Mỗi lần đổi một thứ** | Đổi hai thứ cùng lúc thì không biết thứ nào có tác dụng | Không vừa sửa `- 1` vừa sửa `render` |
| **Giải thích cho con vịt** | Giải thích từng dòng thành lời cho một người (hay con vịt cao su) chưa biết gì | Nói ra "mã đánh từ 1, mảng đánh từ 0..." là thấy lỗi |
| **Kiểm tra cái hiển nhiên** | Đúng file chưa? Đã biên dịch lại chưa? Đang ở đúng nhánh Git chưa? | Breakpoint không dừng vì đang debug bản build cũ |

David Agans tóm lại thành **9 quy tắc** trong cuốn *Debugging*: hiểu hệ thống; làm cho nó hỏng (tái hiện); thôi nghĩ, hãy nhìn; chia để trị; mỗi lần đổi một thứ; ghi nhật ký; kiểm tra phích cắm (cái hiển nhiên); nhờ người khác nhìn; chưa sửa xong thì chưa phải là sửa (xác nhận lỗi biến mất **vì** bản sửa của bạn, chứ không phải tự nhiên hết).

### 8.4. "Sửa xong" nghĩa là gì?

1. Có test **đỏ trước khi sửa**, **xanh sau khi sửa**. Nếu test xanh cả trước khi sửa, nó không kiểm tra lỗi này.
2. Giải thích được **vì sao** bản sửa đúng, chứ không chỉ "chạy được rồi".
3. Tự hỏi: lỗi cùng kiểu có nằm ở **chỗ khác** không? Lỗi lệch một ở `seat` thì `contains`, hay sliding window theo cột ở SEAT-05, có thể dính cùng kiểu.
4. Xóa sạch mọi `println`, breakpoint tạm, đoạn code thử nghiệm.

---

## 9. Debug chương trình đa luồng: cẩn thận

Ở CONC-01, bạn sẽ tái hiện cảnh hai khách cùng giữ ghế A1. Debugger ở đây có một cái bẫy lớn.

**Breakpoint làm thay đổi thời điểm.** Race condition ([G0.15](../gd0-nen-tang/15-concurrency.md)) chỉ xảy ra khi hai thread **xen kẽ** theo một thứ tự rất hẹp. Khi một thread dừng ở breakpoint vài giây, thread kia có thừa thời gian chạy xong, và lỗi **biến mất**. Lỗi kiểu này có tên là **Heisenbug**: quan sát nó thì nó đổi hành vi.

Cách làm:

- **Dùng breakpoint để tạo ra thứ tự xen kẽ có chủ đích**, thay vì để "bắt quả tang". IntelliJ cho chọn chế độ dừng của từng breakpoint: **Suspend: All** (dừng mọi thread) hoặc **Thread** (chỉ dừng thread chạm vào). Với chế độ Thread, bạn giữ thread 1 ngay sau bước "kiểm tra ghế trống", cho thread 2 chạy qua, rồi thả thread 1: race condition hiện ra rõ ràng.
- Trong VS Code, khung CALL STACK liệt kê **từng thread** và cho biết thread nào đang dừng. Bấm vào từng thread để xem stack của nó.
- **Log có tên thread** (`Thread.currentThread().getName()`) và **test chạy lặp nhiều lần** thường hiệu quả hơn debugger để **phát hiện** lỗi. Debugger hiệu quả để **giải thích** lỗi khi đã biết thứ tự gây lỗi.

---

## 10. Luyện tập và áp dụng

### 10.1. Bài tập

Quy tắc tự học: kẹt quá 20 phút thì mở gợi ý; vẫn kẹt mới mở lời giải.

**Bài 1. Đi lại phiên debug ở mục 5 trên máy của bạn.** Không đọc lại bài, tự làm từ đầu. Tự đối chiếu:

| Thời điểm | Giá trị mong đợi |
|---|---|
| Dừng lần đầu ở dòng 64 | `code = C7` |
| Trong `seat`, ngay trước `return` | `r = 2`, `c = 7`, `seats[r][c].code() = C8` |
| CALL STACK khi ở trong `seat` | 3 frame: `seat`, `holdAll`, `main` |
| Conditional breakpoint `c >= seats[r].length` | Dừng đúng 1 lần, `code = A10`, `c = 10` |

**Bài 2. Conditional breakpoint trên test thật.** Trong repo TicketHub, mở `SeatTransitionTest.java`. Đặt breakpoint ở dòng đầu của method `transition(Case testCase)` (dòng `Seat seat = seatIn(testCase.from());`) với điều kiện chỉ dừng khi trạng thái xuất phát là `BOOKED`. Debug cả class test. Dừng bao nhiêu lần? Mỗi lần `testCase.action()` là gì?

**Bài 3. Exception breakpoint.** Cấu hình để debugger dừng mỗi khi `InvalidSeatTransitionException` bị ném, rồi debug riêng `SeatTransitionTest`. Dự đoán số lần dừng **trước khi chạy**, bằng cách đọc bảng `MATRIX`. Phải bật **Caught** hay **Uncaught**? Vì sao?

**Bài 4. Watch có tác dụng phụ.** Dùng lại `SeatDebugLab` **đã sửa lỗi** ở mục 5.6. Đặt breakpoint ở dòng `System.out.print(grid.render());` trong `main`. Khi dừng, gõ vào Debug Console: `grid.holdAll(List.of(SeatCode.parse("B5")))`, rồi Continue. Sơ đồ in ra có gì lạ? Chạy lại, lần này thêm chính biểu thức đó vào WATCH rồi bấm Step Over. Chuyện gì xảy ra?

**Bài 5. Lỗi "tất cả hoặc không" (dùng phương pháp khoa học).** Vẫn với `SeatDebugLab` đã sửa lỗi, thay `main` bằng:

```java
public static void main(String[] args) {
  SeatGrid grid = new SeatGrid(3, 10);
  grid.holdAll(List.of(SeatCode.parse("B3")));              // khách 1 giữ B3
  try {
    grid.holdAll(List.of(SeatCode.parse("B1"), SeatCode.parse("B2"), SeatCode.parse("B3")));
  } catch (IllegalStateException e) {
    System.out.println("Lỗi: " + e.getMessage());           // khách 2 bị từ chối
  }
  System.out.print(grid.render());
}
```

Theo glossary, giữ ghế là **tất cả hoặc không**: khách 2 bị từ chối thì không ghế nào của khách 2 được giữ. (a) Chạy và mô tả triệu chứng. (b) Viết nhật ký gỡ lỗi ít nhất 2 dòng, dùng **exception breakpoint** và **CALL STACK** để trả lời: lúc exception ném ra, những ghế nào đã bị đổi trạng thái? (c) Đề xuất cách sửa bằng lời (không cần code).

<details>
<summary>💡 Gợi ý</summary>

- **Bài 2:** biểu thức điều kiện được tính trong ngữ cảnh của method test, nên dùng được `testCase`. Thử `testCase.from() == SeatStatus.BOOKED`. Nếu IDE không nhận tên enum, dùng `testCase.from().name().equals("BOOKED")`.
- **Bài 3:** đếm trong `MATRIX` các dòng `fails(..., InvalidSeatTransitionException.class)`. Ai bắt exception trong test? Nhìn `assertThatThrownBy`.
- **Bài 5:** exception này bị `try/catch` trong `main` bắt, vậy cần ô Caught hay Uncaught? Khi dừng, bấm vào frame `holdAll` trong CALL STACK. Biến `code` đang là gì? Các lần lặp **trước** lần này đã làm gì?

</details>

<details>
<summary>🔑 Lời giải</summary>

**Bài 2.** Dừng **4 lần**, vì ma trận có 4 ô bắt đầu từ `BOOKED`: `HOLD`, `CONFIRM`, `RELEASE`, `CANCEL` (theo thứ tự khai báo trong `MATRIX`). Không có điều kiện thì dừng 12 lần.

**Bài 3.** Dừng **6 lần**. Ma trận 12 ô có 4 ô hợp lệ và 8 ô lỗi. Trong 8 ô lỗi, 2 ô là `HOLD` trên ghế `HELD`/`BOOKED`, ném `SeatNotAvailableException` (do `Seat.hold()` tự kiểm tra, không qua `transition`). 6 ô còn lại (`CONFIRM`, `RELEASE`, `CANCEL` sai trạng thái) ném `InvalidSeatTransitionException` từ `Seat.transition`. Phải bật **Caught Exceptions**, vì `assertThatThrownBy` **bắt** exception để kiểm tra; trong test này không exception nào là "uncaught", nên chỉ bật Uncaught sẽ không dừng lần nào. Trong VS Code, thêm `"java.debug.settings.exceptionBreakpoint.exceptionTypes": ["io.tickethub.domain.error.InvalidSeatTransitionException"]` để không dừng ở exception khác. Trong IntelliJ: Java Exception Breakpoint cho class đó.

**Bài 4.** Debug Console chạy `holdAll` **thật**, nên sơ đồ in ra có `H` ở B5 dù code không hề giữ B5. Khi đặt vào WATCH, biểu thức được tính lại **mỗi lần dừng**: lần tính thứ hai gặp B5 đã HELD nên ném `IllegalStateException` (WATCH hiện lỗi thay vì giá trị). Bài học ở mục 3.3: Watch chỉ dành cho biểu thức đọc.

**Bài 5.** (a) Kết quả (đã chạy thật):

```
Lỗi: Ghế B3 không còn trống (HELD)
A   . . . . . . . . . .
B   H H H . . . . . . .
C   . . . . . . . . . .
```

Khách 2 bị từ chối, nhưng B1 và B2 vẫn bị giữ, và không ai trả lại.

(b) Nhật ký mẫu (bật **Caught Exceptions**, vì `main` bắt exception này):

| # | Giả thuyết | Dự đoán | Thí nghiệm | Kết quả | Kết luận |
|---|---|---|---|---|---|
| 1 | Exception ném ra khi đã giữ xong một phần | Lúc ném, `code = B3` và B1, B2 đã HELD | Exception breakpoint, chọn frame `holdAll` | `code = B3`; `this.seats[1][0].status()` và `this.seats[1][1].status()` đều `HELD` | Củng cố |
| 2 | Không có bước hoàn tác hay kiểm tra trước | `holdAll` vừa kiểm tra vừa đổi trạng thái trong cùng vòng lặp | Đọc code `holdAll`, `Seat.hold` | Đúng | Nguyên nhân: kiểm tra và thay đổi xen kẽ nhau |

(c) Tách làm **hai lượt**: lượt 1 chỉ **kiểm tra** mọi ghế (tra được, còn trống), lượt 2 mới **giữ** tất cả. Nếu lượt 1 thất bại thì chưa ghế nào bị đổi. (Cách khác: giữ dần rồi hoàn tác khi gặp lỗi, nhưng phức tạp hơn và dễ sót.) Ở TicketHub thật, luật này thuộc về `Event` (SEAT-03, [class diagram](../../architecture/class-diagram-m0.md) mục 3.2), và "một ghế không trống thì không giữ ghế nào" nằm ngay trong acceptance criteria.

</details>

### 10.2. Áp dụng vào TicketHub: SEAT-01

[SEAT-01](../../TicketHub-M0-Backlog.md) yêu cầu sơ đồ ghế lưu bằng **mảng 2 chiều**, tra ghế theo mã trong O(1). Đó chính là chỗ lỗi ở mục 5 hay xuất hiện. Bài này không đưa code `SeatMap`, mà đưa những quyết định giúp bạn **ít phải debug**, và **debug nhanh** khi cần.

**Quyết định 1: một chỗ duy nhất đổi mã ghế thành chỉ số mảng.** Phép `row - 'A'` và `number - 1` chỉ nên xuất hiện ở **một** method riêng tư của `SeatMap`. Rải ở nhiều chỗ (constructor, `seat`, `contains`, phần in sơ đồ...) là nhân bản cơ hội lệch một. Khi có lỗi, bạn chỉ cần đặt **một** breakpoint.

**Quyết định 2: mã nằm ngoài sơ đồ phải ném `SeatNotFoundException`, không để lọt `ArrayIndexOutOfBoundsException`.** Glossary (mục 4) đã định nghĩa lỗi này. `ArrayIndexOutOfBoundsException` là lỗi **lập trình**; người dùng gõ `J25` trên sơ đồ 20 cột không nên thấy nó. Phân biệt hai loại lỗi này xem [G1.08](08-clean-code.md).

**Quyết định 3: test kiểm tra danh tính cho mọi ô, không chỉ một ô.** Danh sách test case nên viết **trước** khi code:

| # | Given | When | Then |
|---|---|---|---|
| 1 | Sơ đồ 10 × 20 | Tra **mọi** mã từ A1 tới J20 | Ghế trả về có `code()` bằng đúng mã đã tra |
| 2 | Như trên | Tra `A1` (góc đầu) và `J20` (góc cuối) | Đúng ghế, không lỗi (biên) |
| 3 | Như trên | Tra `A21`, `K1` | `SeatNotFoundException`, thông điệp có mã ghế |
| 4 | Sơ đồ 1 × 1 | Tra `A1` | Đúng ghế (sơ đồ nhỏ nhất) |
| 5 | Giữ `C7` | Xem trạng thái `C6`, `C7`, `C8` | Chỉ `C7` là `HELD` (bắt lỗi "giữ nhầm ghế bên cạnh") |

Test 1 và test 5 là hai test **bắt được** lỗi ở mục 5. Một test chỉ kiểm "giữ A1 xong có ghế HELD" thì không.

**Quyết định 4: khi debug, bắt đầu từ test.** Lỗi phát hiện qua CLI thì việc đầu tiên là viết một test tái hiện nó (đỏ), rồi debug test đó (mục 7.1). Sửa xong, test ở lại làm test hồi quy.

**Ghi chú cho PR SEAT-01** (gợi ý một mục trong mô tả PR):

```markdown
### Kiểm thử
- Test tra mọi mã ghế trên sơ đồ 10x20 trả về đúng ghế (bắt lỗi lệch một giữa mã đánh từ 1 và chỉ số mảng từ 0).
- Mã ngoài sơ đồ ném SeatNotFoundException, không lọt ArrayIndexOutOfBoundsException.
```

---

## 11. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Sửa thử lung tung khi chưa tái hiện được lỗi | Không biết bản sửa có tác dụng hay lỗi chỉ tạm không xuất hiện | Tái hiện bằng test trước (mục 5.2) |
| Nhìn biến mà không có dự đoán trước | Dễ tự thuyết phục "trông cũng hợp lý" | Ghi giả thuyết và dự đoán (mục 5.3) |
| Step Into lạc vào code JDK hay thư viện | Mất phương hướng trong hàng chục frame không phải của mình | Step Out (`Shift+F11`); dùng Step Over cho lời gọi thư viện; cấu hình `java.debug.settings.stepping.skipClasses` |
| Đặt Watch có tác dụng phụ | Watch được tính lại mỗi lần dừng, làm sai dữ liệu (mục 3.3) | Watch chỉ dùng biểu thức đọc |
| Conditional breakpoint trong vòng lặp nóng | Mỗi lần chạm vẫn phải dừng và hỏi IDE, chương trình chậm hẳn | Thu nhỏ dữ liệu, hoặc tạm thêm `if` vào code |
| Chỉ bật "Uncaught Exceptions" khi debug test | `assertThatThrownBy` bắt exception, nên debugger không bao giờ dừng | Bật "Caught Exceptions", lọc bằng `exceptionTypes` |
| Tin IDE xanh là xong | IDE không chạy Spotless, Checkstyle như Maven (mục 2.3) | `./mvnw verify` trước khi push |
| Để lại `System.out.println("DEBUG...")` | Rò ra cho người dùng, làm bẩn diff | Dùng logpoint; tự rà diff trước khi commit |
| Sửa xong không giữ test | Lỗi quay lại lúc nào không hay | Test đỏ → sửa → xanh → giữ lại |
| Mở cổng JDWP trên server thật | Ai kết nối được là chạy được code tùy ý | Chỉ dùng ở máy local; production dùng log, metric |
| Debug race condition bằng breakpoint dừng mọi thread | Breakpoint làm lỗi biến mất (Heisenbug) | Dừng từng thread có chủ đích, log có tên thread, test lặp nhiều lần |

---

## 12. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Debugger Java làm cách nào để dừng chương trình ở đúng một dòng?</summary>

JVM có giao diện JVMTI cho phép công cụ bên ngoài đặt điểm dừng ở một lệnh bytecode và treo thread. IDE nói chuyện với JVM qua giao thức JDWP (thường qua socket). Để biết "dòng 59 trong file .java" là lệnh bytecode nào, debugger tra `LineNumberTable` mà trình biên dịch ghi vào file `.class`. Tên biến cục bộ cần `LocalVariableTable`, chỉ có khi biên dịch với `-g`. Toàn bộ kiến trúc này gọi là JPDA.

</details>

<details>
<summary><b>Q2.</b> Kể lại cách bạn gỡ một lỗi khó gần đây.</summary>

Người phỏng vấn muốn nghe **quy trình**, không phải công cụ. Một câu trả lời tốt có cấu trúc: tái hiện (bằng test hoặc đầu vào nhỏ nhất), các giả thuyết và cách loại trừ từng cái (kèm dữ liệu thấy được), nguyên nhân gốc, bản sửa, test hồi quy, và điều rút ra (ví dụ "từ đó mình test danh tính cho mọi ô thay vì một ô"). Dùng ví dụ thật từ TicketHub, như lỗi lệch một ở mục 5 hay lỗi tất cả hoặc không ở Bài 5.

</details>

<details>
<summary><b>Q3.</b> Lỗi chỉ xảy ra trên production, không gắn debugger được. Bạn làm gì?</summary>

Thu thập bằng chứng: log (có correlation ID để lần theo một request), stack trace, metric quanh thời điểm lỗi, phiên bản đang chạy. Từ đó đặt giả thuyết và **tái hiện ở local hoặc staging** với dữ liệu tương tự, rồi mới dùng debugger. Nếu thiếu dữ liệu, thêm log có chủ đích rồi deploy. Không mở cổng debug trên production: JDWP không có xác thực, ai kết nối được là chạy được code tùy ý, và breakpoint sẽ treo request của người dùng thật.

</details>

<details>
<summary><b>Q4.</b> Heisenbug là gì? Cho ví dụ và cách xử lý.</summary>

Lỗi thay đổi hoặc biến mất khi bạn cố quan sát nó. Ví dụ điển hình là race condition: thêm breakpoint hay `println` làm thay đổi thời điểm chạy giữa các thread, và thứ tự xen kẽ gây lỗi không còn xảy ra. Xử lý: log nhẹ có tên thread, chạy test lặp nhiều lần, dùng breakpoint "chỉ dừng thread này" để **cố ý** tạo thứ tự xen kẽ, và quan trọng nhất là suy luận từ code (kiểm tra rồi mới làm, mà không có khóa) thay vì chờ bắt quả tang.

</details>

<details>
<summary><b>Q5.</b> Conditional breakpoint và việc thêm <code>if</code> vào code khác nhau gì về hiệu năng?</summary>

Với conditional breakpoint, mỗi lần thread chạm dòng đó JVM vẫn phải dừng thread, gửi sự kiện cho IDE, IDE tính biểu thức (qua JDWP), rồi mới cho chạy tiếp. Một `if` trong code chỉ tốn một phép so sánh. Với vòng lặp hàng triệu lần, chênh lệch có thể rất lớn. Đổi lại, conditional breakpoint không cần sửa code hay biên dịch lại.

</details>

<details>
<summary><b>Q6.</b> Một tính năng đúng tuần trước, giờ sai. Có 200 commit ở giữa. Tìm commit gây lỗi thế nào?</summary>

`git bisect`: đánh dấu một commit tốt và một commit xấu, Git chọn commit ở giữa để bạn thử, bạn báo good hoặc bad, cứ thế chia đôi. 200 commit chỉ cần khoảng ⌈log₂ 200⌉ = 8 lần thử. Nếu có một lệnh tự kiểm tra được (ví dụ một test), `git bisect run <lệnh>` làm tự động toàn bộ. Đây là "chia để trị" áp dụng lên lịch sử thay vì lên code.

</details>

---

## 13. Ôn tập

### 13.1. Tóm tắt

- IDE hiểu code nhờ một bộ biên dịch ngầm riêng. Nó là trợ lý; `./mvnw verify` và CI mới là thước đo.
- Debugger Java = JVMTI trong JVM + JDWP qua socket + IDE. Breakpoint ánh xạ qua `LineNumberTable`; tên biến cần `-g`.
- Step Over chạy trọn dòng; Step Into vào method được gọi; Step Out chạy hết method hiện tại. CALL STACK cho xem biến của các method gọi.
- Watch và Debug Console **chạy code thật** trong JVM: chỉ watch biểu thức đọc.
- Conditional breakpoint, logpoint, exception breakpoint (Caught khi debug test), data breakpoint: chọn theo câu hỏi bạn đang hỏi.
- Gỡ lỗi là thí nghiệm: tái hiện → giả thuyết → dự đoán → thí nghiệm → kết luận, có nhật ký. Chỉ sửa khi còn một giả thuyết giải thích mọi quan sát.
- Sửa xong = test đỏ trước, xanh sau, giữ lại làm test hồi quy.
- Không bao giờ mở cổng JDWP trên production.

### 13.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Step Over khác Step Into ở đâu? | Over chạy trọn các method được gọi trên dòng; Into đi vào method đầu tiên được gọi |
| Bấm vào frame bên dưới trong CALL STACK để làm gì? | Xem biến của method gọi, ở thời điểm nó đang chờ |
| Vì sao exception breakpoint cho test cần bật "Caught"? | `assertThatThrownBy` bắt exception, nên exception không bao giờ "uncaught" |
| Biểu thức trong Watch được tính khi nào? | Mỗi lần chương trình dừng |
| `suspend=y` trong `-agentlib:jdwp` nghĩa là gì? | JVM chờ debugger gắn vào rồi mới chạy `main` |
| Vì sao IDE xanh mà Maven đỏ? | IDE biên dịch riêng (ECJ) và không chạy Spotless, Checkstyle |
| Lệnh Maven để debug test? | `./mvnw test -Dtest=... -Dmaven.surefire.debug`, rồi attach cổng 5005 |
| Heisenbug là gì? | Lỗi đổi hành vi khi bị quan sát, thường là race condition |
| Một giả thuyết tốt phải có gì đi kèm? | Một dự đoán cụ thể, kiểm chứng được |

### 13.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người chưa học lập trình: **"Làm sao để biết chính xác chương trình sai ở dòng nào, mà không phải đoán?"** Nếu bạn nói được ý "dừng đúng chỗ, hỏi trạng thái, dự đoán trước rồi mới nhìn, loại dần giả thuyết", là bạn đã nắm bài.

## Đọc thêm

- VS Code docs, "Running and debugging Java" (code.visualstudio.com/docs/java/java-debugging): danh sách tính năng và các thiết lập `java.debug.settings.*`.
- README của extension Debugger for Java (github.com/microsoft/vscode-java-debug): mô tả chi tiết các thiết lập exception breakpoint và hot code replace.
- IntelliJ IDEA docs, mục "Debug code" (jetbrains.com/help/idea/debugging-code.html).
- David J. Agans, *Debugging: The 9 Indispensable Rules for Finding Even the Most Elusive Software and Hardware Problems*: 9 quy tắc ở mục 8.3, mỗi quy tắc một chương, nhiều chuyện thật.
- Andreas Zeller, *Why Programs Fail: A Guide to Systematic Debugging*: phương pháp khoa học ở mục 8. Bản trực tuyến, có code chạy được: *The Debugging Book* (debuggingbook.org).
- Tài liệu JPDA của Oracle ("Java Platform Debugger Architecture"): kiến trúc JVMTI, JDWP, JDI ở mục 3.
