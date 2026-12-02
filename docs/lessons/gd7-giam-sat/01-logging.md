# G7.01 — Logging có cấu trúc, correlation ID

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (Sprint 3, INF-07) |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1–2 giờ · Áp dụng INF-07: 1 buổi |
| **Cần biết trước** | [G0.01 Java hiện đại](../gd0-nen-tang/01-java-hien-dai.md) (exception, `switch` pattern) · [G0.02 OOP](../gd0-nen-tang/02-oop.md) (kế thừa, đa hình) · [G3.07 Kiến trúc phân tầng](../gd3-thiet-ke/07-kien-truc-phan-tang.md) (tầng nào làm gì) |
| **Dùng cho** | **INF-07** logging và xử lý lỗi thống nhất (chính) · M3 log JSON + MDC · M6 correlation ID qua queue, Loki |
| **Roadmap** | GĐ7 — Structured logging, correlation ID |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Phân biệt** ba loại lỗi (nghiệp vụ, lập trình, hạ tầng) và chọn cách báo cho **người dùng** khác với cách ghi cho **người vận hành**.
2. **Chọn đúng mức log** (ERROR, WARN, INFO, DEBUG, TRACE) cho một tình huống bằng một câu hỏi kiểm tra duy nhất.
3. **Giải thích** một lệnh `log.info(...)` đi qua những bước nào bên trong thư viện log, và vì sao log đã tắt vẫn có thể tốn CPU.
4. **Viết** log có cấu trúc (JSON) và **nhận ra** dữ liệu không bao giờ được ghi vào log.
5. **Mô phỏng** correlation ID đi qua một request, và **phát hiện** lỗi rò rỉ ID giữa hai request trong thread pool.
6. **Thiết kế** bộ xử lý lỗi cho TicketHub CLI (INF-07): thông báo thân thiện, mã thoát rõ ràng, `--debug` in stack trace, dựa trên cây `DomainException` có thật trong repo.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Ba loại lỗi, hai người đọc ──► 3. Mức log
                                                       │
 6. Không log gì ◄── 5. Log có cấu trúc ◄── 4. Bên trong một lệnh log
       │
       ▼
 7. Correlation ID ──► 8. Chọn thư viện ──► 9. Thu gom log ──► 10. Luyện tập
                                                                   │
        14. Ôn tập ◄── 13. Phỏng vấn ◄── 12. Sai lầm ◄── 11. Áp dụng INF-07
```

---

## 1. Bài toán: hai người cần hai thứ khác nhau

### 1.1. Tình huống ở M0: khách thấy gì khi có lỗi?

Bạn đang làm TicketHub CLI. Khách gõ lệnh giữ ghế `A1`, nhưng ghế đã có người giữ. Trong code, `Seat.hold()` ném `SeatNotAvailableException`. Nếu không ai bắt exception này, Java in ra màn hình đại loại:

```
Exception in thread "main" io.tickethub.domain.error.SeatNotAvailableException: Ghế A1 không còn trống (trạng thái: HELD)
	at io.tickethub.domain.Seat.hold(Seat.java:69)
	at io.tickethub.cli.HoldCommand.call(HoldCommand.java:31)
	at picocli.CommandLine.executeUserObject(CommandLine.java:2031)
	... 9 dòng nữa
```

Câu thông báo có ích nằm lẫn trong 12 dòng mà khách không hiểu. Khách chỉ cần đúng một dòng:

```
Lỗi: Ghế A1 không còn trống (trạng thái: HELD)
```

Nhưng **bạn**, người viết code, có lúc lại cần đúng 12 dòng đó, ví dụ khi một lỗi lạ xảy ra và bạn phải biết nó ném ra từ dòng nào. Story INF-07 trong [backlog](../../TicketHub-M0-Backlog.md) yêu cầu cả hai: *"CLI in lỗi thân thiện với người dùng; chế độ `--debug` in stack trace"*.

### 1.2. Tình huống ở M6: 2 giờ sáng

Đến M6, TicketHub là một web service chạy trên server. 2 giờ sáng, một khách nhắn: *"Tôi trả tiền rồi mà không có vé"*. Bạn không thể gắn debugger vào server production. Bạn không thể hỏi khách "lúc đó chương trình chạy tới dòng nào". Thứ duy nhất bạn có là **log**: bản ghi hệ thống đã làm gì, lúc nào, với ai.

Lúc mở bán Rock Night, server nhận khoảng 500 request mỗi giây. Log của 500 request đó **xen kẽ nhau** trong cùng một luồng. Bạn cần lọc ra đúng những dòng thuộc về request của vị khách này.

### 1.3. Ba cách ngây thơ và vì sao chúng hỏng

**Cách A: `System.out.println` khắp nơi.**

```java
System.out.println("dang giu ghe " + seat);
```

- Không có thời gian, không biết dòng này từ class nào.
- Không tắt được. Muốn bớt log phải sửa code và build lại.
- In ra `stdout`, tức **trộn lẫn với kết quả thật** của chương trình. Nếu khách chạy `tickethub map > so-do.txt` để lưu sơ đồ ghế, file sẽ lẫn cả dòng "dang giu ghe".

**Cách B: `e.printStackTrace()` hoặc để exception văng ra ngoài.**

Khách thấy 12 dòng stack trace như mục 1.1. Còn trên server, stack trace in thành **nhiều dòng rời**. Công cụ tìm kiếm log coi mỗi dòng là một bản ghi riêng, nên khi tìm "SeatNotAvailableException" bạn chỉ thấy dòng đầu, mất phần "ném từ đâu".

**Cách C: bắt rồi lờ đi.**

```java
try {
  seat.hold();
} catch (Exception e) {
  // TODO
}
```

Đây là cách tệ nhất. Lệnh giữ ghế thất bại nhưng chương trình **im lặng báo thành công**. Khách tưởng đã giữ được ghế, ra trang thanh toán thì không có gì. Backlog INF-07 cấm thẳng điều này: *"Không dùng exception chung chung kiểu `catch (Exception e)` rồi bỏ qua"*.

### 1.4. Ý tưởng then chốt

Một sự cố có **hai người đọc**, và mỗi người cần một thứ khác nhau:

| Người đọc | Cần gì | Kênh |
|---|---|---|
| **Người dùng** (khách mua vé) | Một câu dễ hiểu: chuyện gì xảy ra, làm gì tiếp | Thông báo lỗi trên CLI hoặc HTTP response |
| **Người vận hành** (bạn, lúc 2 giờ sáng) | Đủ ngữ cảnh để tái hiện: lúc nào, request nào, khách nào, ném từ đâu | Log |

Cả bài này xoay quanh việc phục vụ đúng từng người đọc, và **không lẫn hai kênh vào nhau**.

---

## 2. Ba loại lỗi, hai người đọc

### 2.1. Ví dụ đời thường: cây ATM

Bạn rút tiền ở cây ATM. Có ba kiểu "không rút được":

1. **Bạn nhập sai mã PIN.** Máy báo "Mã PIN không đúng, bạn còn 2 lần thử". Lỗi do người dùng, máy đã dự liệu, câu báo rõ ràng, ngân hàng **không cần** cử kỹ thuật viên tới.
2. **Phần mềm của máy có bug**, ví dụ chia cho 0 khi tính phí. Máy báo "Giao dịch không thực hiện được, mã lỗi E-4021". Bạn không hiểu mã đó, nhưng ngân hàng thì cần: kỹ thuật viên tra mã, xem nhật ký máy để sửa.
3. **Mất kết nối tới ngân hàng.** Không phải lỗi của bạn, cũng không phải bug. Máy báo "Hệ thống đang bận, vui lòng thử lại sau". Kỹ thuật viên cần biết để kiểm tra đường truyền.

TicketHub cũng có đúng ba loại đó.

### 2.2. Định nghĩa

| Loại lỗi | Là gì | Ví dụ TicketHub | Người dùng tự sửa được? |
|---|---|---|---|
| **Lỗi nghiệp vụ** (business error) | Tình huống **đã dự liệu**, do dữ liệu hoặc trạng thái nghiệp vụ | Ghế đã có người giữ, mã ghế `Z100` sai định dạng, lượt giữ hết hạn | **Có**: chọn ghế khác, nhập lại |
| **Lỗi lập trình** (bug) | Code sai, không nên xảy ra | `NullPointerException`, chỉ số mảng vượt biên, `IllegalStateException` vì sai bất biến | Không |
| **Lỗi hạ tầng** (infrastructure error) | Thứ bên ngoài code hỏng | Ghi file thất bại, DB mất kết nối (từ M3), cổng thanh toán timeout | Không, có thể thử lại sau |

Repo đã có sẵn gốc của loại thứ nhất. Mở `src/main/java/io/tickethub/domain/error/DomainException.java`, javadoc viết:

> Lỗi nghiệp vụ là tình huống người dùng có thể gây ra và cần được báo lại bằng thông điệp dễ hiểu (ghế đã bán, lần giữ hết hạn...), khác với lỗi lập trình (null, sai trạng thái nội bộ). Tầng CLI chỉ cần bắt `DomainException` để in thông báo thân thiện.

Cây exception hiện có trong repo:

```
RuntimeException
└── DomainException (abstract)            ← "lỗi nghiệp vụ", thông điệp viết cho người dùng
    ├── InvalidInputException             ← mã ghế sai định dạng, tiền âm...
    ├── SeatNotAvailableException         ← giữ ghế đang HELD/BOOKED (có seat(), status())
    └── InvalidSeatTransitionException    ← ví dụ confirm ghế đang AVAILABLE (có seat(), from(), to())
```

Bảng thuật ngữ ([glossary](../../glossary.md), mục 4) còn liệt kê `HoldExpiredException`, `EventNotFoundException`, `SeatNotFoundException`. Ba lỗi này chưa có trong code; bạn sẽ thêm khi làm INF-07 và các story SEAT.

### 2.3. Mỗi loại lỗi được xử lý thế nào

Đây là bảng quan trọng nhất của phần xử lý lỗi. Mục 11 sẽ biến nó thành code.

| Loại lỗi | Người dùng thấy | Log ghi gì | Mức log | Mã thoát CLI |
|---|---|---|---|---|
| Nghiệp vụ (`DomainException`) | `Lỗi: <message>` | Thường **không cần** ghi; nếu có thì một dòng, không stack trace | DEBUG hoặc INFO | 1 |
| Lập trình (mọi exception khác) | "Lỗi hệ thống không mong đợi (mã tham chiếu: …)" | **Đầy đủ** stack trace + mã tham chiếu | ERROR | 70 |
| Hạ tầng | "Không lưu được dữ liệu, thử lại sau" | Đầy đủ stack trace, tên tài nguyên hỏng | ERROR (hoặc WARN nếu đã thử lại thành công) | 70 hoặc mã riêng |

Hai chỗ người mới hay làm ngược:

- **Lỗi nghiệp vụ không phải ERROR.** Trong đợt mở bán, hàng nghìn khách bấm vào ghế đã có người giữ. Đó là hệ thống **hoạt động đúng**. Nếu mỗi lần như vậy ghi một dòng ERROR, log ERROR sẽ có hàng nghìn dòng rác mỗi phút. Khi một lỗi thật xuất hiện, nó chìm nghỉm và không ai đọc nữa.
- **Lỗi lập trình không được giấu.** Khách không cần stack trace, nhưng **log phải có**. Thông báo cho khách kèm một **mã tham chiếu**; cùng mã đó nằm trong log. Khách báo lỗi kèm mã, bạn tìm ra ngay dòng log tương ứng. Đây là phiên bản thu nhỏ của correlation ID (mục 7).

### 2.4. Vì sao mã thoát (exit code) quan trọng

Mỗi chương trình dòng lệnh khi kết thúc trả về một số nguyên cho hệ điều hành. Quy ước Unix: **0 là thành công, khác 0 là thất bại**. Người dùng không nhìn thấy số này, nhưng **script** thì có:

```bash
tickethub hold rock-night A1 && echo "Đã giữ, chuyển sang thanh toán"
```

`&&` chỉ chạy lệnh sau khi lệnh trước trả 0. Nếu CLI in "Lỗi" mà vẫn trả 0, script sẽ đi tiếp như thể đã giữ được ghế.

Picocli (thư viện CLI của repo) có sẵn ba hằng số trong `CommandLine.ExitCode`: `OK = 0`, `SOFTWARE = 1`, `USAGE = 2` (sai cú pháp lệnh, picocli tự trả). Bạn có thể dùng thêm quy ước của file `sysexits.h` trên Unix, trong đó `EX_SOFTWARE = 70` nghĩa là "lỗi nội bộ của phần mềm". Mục 11 bàn chọn bộ mã nào.

> ✅ **Tự kiểm tra 2:** Phân loại và nói CLI nên in gì: (a) khách gõ `hold rock-night A0`; (b) `Seat.confirm()` bị gọi cho ghế đang `AVAILABLE` vì use case quên kiểm tra; (c) không ghi được file lưu trạng thái vì ổ đĩa đầy.
> <details><summary>Đáp án</summary>
>
> (a) Nghiệp vụ: `SeatCode.parse` ném `InvalidInputException` (số ghế phải từ 1 đến 99). In `Lỗi: <message>`, mã thoát 1, không cần log.
> (b) Đây là chỗ cần suy nghĩ. `InvalidSeatTransitionException` là `DomainException`, nên CLI sẽ in thông điệp thân thiện. Nhưng nguyên nhân thật là **bug** ở use case: khách không làm gì sai. Vì vậy use case phải kiểm tra trạng thái trước và ném lỗi nghiệp vụ phù hợp (ví dụ `HoldExpiredException`), để `InvalidSeatTransitionException` chỉ còn là lưới an toàn cuối cùng của domain. Nếu thấy nó trong log thật, hãy coi là dấu hiệu bug.
> (c) Hạ tầng: in "Không lưu được dữ liệu (mã tham chiếu …)", log ERROR kèm stack trace, mã thoát khác 0.
> </details>

---

## 3. Mức log: chọn thế nào cho đúng

### 3.1. Ví dụ đời thường: phân loại cấp cứu

Phòng cấp cứu phân bệnh nhân theo màu: đỏ (cứu ngay), vàng (theo dõi sát), xanh (chờ được). Nhờ vậy bác sĩ không phải khám 100 người để tìm ra một người sắp nguy kịch. Mức log làm đúng việc đó cho hàng triệu dòng log.

### 3.2. Năm mức và câu hỏi kiểm tra

Với mỗi dòng log bạn định viết, hãy hỏi: **"Nếu dòng này xuất hiện lúc 3 giờ sáng, ai cần làm gì?"**

| Mức | Câu trả lời cho câu hỏi kiểm tra | Ví dụ TicketHub |
|---|---|---|
| `ERROR` | **Cần một người xem xét.** Một thao tác thất bại ngoài dự kiến, hệ thống không tự khắc phục được | Exception lạ trong use case; cổng thanh toán lỗi sau 3 lần thử; không ghi được file |
| `WARN` | Không ai cần dậy, nhưng **nếu lặp lại nhiều** thì phải xem | Thử lại lần 2 mới thành công; khách xác nhận đúng lúc lượt giữ vừa hết hạn; cấu hình thiếu, đang dùng giá trị mặc định |
| `INFO` | Không ai cần làm gì. Đây là **nhật ký nghiệp vụ**: các mốc quan trọng mà sau này bạn muốn đọc lại | Booking `B-123` đã xác nhận, 2 ghế; `expireHolds` nhả 120 lượt giữ; ứng dụng khởi động xong, phiên bản 0.1.0 |
| `DEBUG` | Chỉ người đang gỡ lỗi cần. **Tắt** ở chế độ thường | Nội dung đầu heap trước khi `expireHolds`; tham số của từng lệnh CLI |
| `TRACE` | Chi tiết từng bước nhỏ, gần như không bao giờ bật | Từng lần so sánh trong `siftDown` |

Một số quy tắc rút ra:

- **ERROR phải hiếm.** Nếu một ngày bình thường có hàng trăm dòng ERROR, mức này mất ý nghĩa.
- **INFO kể câu chuyện của hệ thống**, mỗi thao tác nghiệp vụ quan trọng khoảng **một dòng**. Một request mà sinh 20 dòng INFO là quá nhiều.
- **Ghi log hoặc ném exception, không làm cả hai.** Nếu tầng domain log ERROR rồi ném lại, tầng application log ERROR rồi ném tiếp, tầng CLI cũng log: **một lỗi thành ba dòng ERROR**, người đọc tưởng có ba sự cố. Quy tắc: lỗi được ghi log **một lần**, ở nơi **xử lý cuối cùng** (trong CLI là bộ xử lý lỗi ở mục 11).

### 3.3. Ngưỡng (threshold) hoạt động thế nào

Các mức có thứ tự: `TRACE < DEBUG < INFO < WARN < ERROR`. Mỗi logger có một **ngưỡng**; dòng log chỉ được ghi nếu mức của nó **≥ ngưỡng**.

```
Ngưỡng = INFO
   TRACE  DEBUG │ INFO  WARN  ERROR
   bỏ     bỏ    │ ghi   ghi   ghi
```

Nhờ vậy cùng một bản build, ở chế độ thường bạn đặt ngưỡng INFO, khi gỡ lỗi đặt DEBUG, **không sửa code**.

### 3.4. Tên mức ở các thư viện khác nhau

Java có nhiều thư viện log (mục 8), và mỗi thư viện đặt tên mức hơi khác:

| SLF4J / Logback (M3) | `System.Logger` (JDK 9+) | `java.util.logging` (JUL) |
|---|---|---|
| `ERROR` | `ERROR` | `SEVERE` |
| `WARN` | `WARNING` | `WARNING` |
| `INFO` | `INFO` | `INFO` |
| `DEBUG` | `DEBUG` | `FINE` |
| `TRACE` | `TRACE` | `FINER` |

Hai cột sau là ánh xạ mặc định của JDK khi `System.Logger` chạy trên nền JUL. Mình đã chạy thử: một `System.Logger` ghi `DEBUG` thì dòng in ra có nhãn `FINE`, ghi `ERROR` thì in ra `SEVERE`.

> ✅ **Tự kiểm tra 3:** Chọn mức: (a) khách giữ ghế đã `HELD`; (b) `expireHolds` nhả 120 lượt giữ; (c) ghi file trạng thái thất bại, thử lại lần 2 thành công; (d) thử 3 lần vẫn thất bại; (e) in toàn bộ sơ đồ ghế 20×30 trước mỗi lệnh.
> <details><summary>Đáp án</summary>
>
> (a) Không log, hoặc DEBUG. Đó là kết quả đúng của nghiệp vụ; khách đã nhận thông báo. Muốn biết "bao nhiêu lần bị từ chối" thì dùng metric ([G7.02](02-metrics-tracing.md)), không dùng log.
> (b) INFO, **một** dòng có số lượng (`released_holds=120`), không phải 120 dòng.
> (c) WARN: tự khắc phục được, nhưng lặp nhiều thì đáng xem.
> (d) ERROR kèm exception (stack trace).
> (e) DEBUG, hoặc TRACE. Ở chế độ thường nó phải tắt.
> </details>

---

## 4. Bên trong một lệnh log

Mọi thư viện log trong Java đều có chung một "dây chuyền". Hiểu nó thì bạn tự đoán được vì sao log không hiện, vì sao bị in hai lần, vì sao tốn CPU.

### 4.1. Dây chuyền

```
log.info("hold created seats={}", seats)
   │
   ▼
① Logger "io.tickethub.application.HoldSeats"
   │  Mức INFO ≥ ngưỡng của logger?  ──không──► bỏ, kết thúc (rất rẻ)
   ▼ có
② Tạo bản ghi (LogRecord / LoggingEvent): thời gian, mức, tên logger, thread,
   message mẫu + tham số, exception (nếu có), ngữ cảnh (MDC)
   │
   ▼
③ Gửi cho các Handler/Appender của logger này VÀ của các logger cha
   │  Mỗi handler có ngưỡng riêng. Mức ≥ ngưỡng handler?  ──không──► bỏ
   ▼ có
④ Formatter/Encoder biến bản ghi thành chữ (text một dòng, hoặc JSON)
   │
   ▼
⑤ Ghi ra đích: stderr, stdout, file, gửi qua mạng
```

| Khái niệm | JUL | Logback (M3) |
|---|---|---|
| Nơi gọi | `Logger` | `Logger` (của SLF4J) |
| Bản ghi | `LogRecord` | `LoggingEvent` |
| Đẩy ra đích | `Handler` (vd `ConsoleHandler`) | `Appender` (vd `ConsoleAppender`) |
| Biến thành chữ | `Formatter` | `Encoder` / `Layout` |

Bước ③ giải thích một lỗi cấu hình hay gặp: nếu bạn gắn handler cho cả logger con lẫn logger gốc, mỗi dòng log của logger con sẽ được **in hai lần** (một lần bởi handler của nó, một lần bởi handler của gốc). JUL tắt việc chuyển lên cha bằng `setUseParentHandlers(false)`; Logback gọi đó là `additivity="false"`.

### 4.2. Cây logger theo tên

Logger được đặt tên theo package, có dấu chấm, và tạo thành **cây**: `io.tickethub.cli` là con của `io.tickethub`, và mọi logger là con của logger gốc (tên rỗng `""` trong JUL, `ROOT` trong Logback). Logger chưa đặt ngưỡng thì **thừa hưởng** ngưỡng của cha gần nhất.

```
"" (root)                 ngưỡng INFO, có ConsoleHandler (ngưỡng INFO) → stderr
└── io.tickethub          (chưa đặt)
    ├── io.tickethub.cli  (chưa đặt) → dùng INFO của root
    └── io.tickethub.domain
```

Nhờ cây này bạn có thể bật DEBUG **chỉ cho** `io.tickethub.domain` mà không làm thư viện khác xả log ồ ạt.

Có một bẫy ở bước ③: **cả logger lẫn handler đều có ngưỡng**. Đoạn dưới đây chạy với cấu hình JUL mặc định của JDK (root INFO, `ConsoleHandler` INFO):

```java
Logger app = Logger.getLogger("io.tickethub");
Logger cli = Logger.getLogger("io.tickethub.cli");

cli.fine("A");                                  // không in: logger thừa hưởng ngưỡng INFO
cli.info("B");                                  // in
app.setLevel(Level.FINE);
cli.fine("C");                                  // KHÔNG in: logger cho qua, nhưng ConsoleHandler ngưỡng INFO chặn
Logger.getLogger("").getHandlers()[0].setLevel(Level.ALL);
cli.fine("D");                                  // in
```

Chạy thật: chỉ B và D được in. Dòng C là lý do kinh điển của câu hỏi "tôi đã bật DEBUG mà sao không thấy gì?".

### 4.3. Log đã tắt vẫn có thể tốn CPU

Bước ① rất rẻ, nhưng chỉ khi **chưa làm gì trước khi gọi** logger. Xem:

```java
log.fine("heap = " + dumpHeap());   // Java tính chuỗi TRƯỚC, rồi mới gọi fine()
```

Java luôn tính tham số trước khi gọi hàm. Dù FINE đang tắt, `dumpHeap()` vẫn chạy và chuỗi vẫn được nối, rồi bị vứt đi. Hai cách tránh:

```java
log.fine(() -> "heap = " + dumpHeap());   // JUL: truyền Supplier, chỉ gọi khi FINE bật
log.debug("heap = {}", heap);             // SLF4J: message mẫu, chỉ ghép chuỗi khi DEBUG bật
```

Mình chạy thử mỗi cách 1.000 lần với FINE tắt và đếm số lần `dumpHeap()` được gọi:

```
Nối chuỗi: dumpHeap() được gọi 1000 lần
Supplier:  dumpHeap() được gọi 0 lần
```

Lưu ý với SLF4J: `log.debug("heap = {}", dumpHeap())` **vẫn** gọi `dumpHeap()`, vì đó là tham số. Message mẫu chỉ tiết kiệm phần **ghép chuỗi**. Nếu tham số đắt, dùng fluent API với Supplier: `log.atDebug().addArgument(() -> dumpHeap()).log("heap = {}")` (đã chạy thử với SLF4J 2.0.17: DEBUG tắt thì `dumpHeap()` không được gọi lần nào), hoặc bọc trong `if (log.isDebugEnabled())`.

### 4.4. Log ra đâu: stdout hay stderr?

Một chương trình có hai luồng ra chuẩn:

- **stdout**: **kết quả** của chương trình. Ví dụ sơ đồ ghế của lệnh `tickethub map`.
- **stderr**: **thông tin chẩn đoán**: lỗi, cảnh báo, log.

Tách như vậy để `tickethub map > so-do.txt` lưu đúng sơ đồ, còn thông báo lỗi vẫn hiện trên màn hình. `ConsoleHandler` của JUL ghi ra **stderr**; thông báo lỗi CLI cũng nên ra stderr (picocli có sẵn `cmd.getErr()`).

Với **server** (M3 trở đi), quy ước của 12-Factor App ([G6.03](../gd6-devops/03-moi-truong-12factor.md)) là ứng dụng ghi log ra luồng chuẩn như một dòng sự kiện liên tục, và hạ tầng (Docker, Kubernetes) lo thu gom. Ứng dụng không tự quản lý file log.

---

## 5. Log có cấu trúc (structured logging)

### 5.1. Vì sao log văn bản tự do không đủ

Một dòng log văn bản:

```
2026-12-01 20:00:01 INFO Booking confirmed for customer 77 seats A1,A2 event rock-night
```

Người đọc hiểu được. Nhưng khi bạn có 50 triệu dòng và cần trả lời *"mọi booking của khách 77 trong đợt mở bán"*:

- `grep "customer 77"` khớp cả `customer 771`, `customer 7799`.
- Một lập trình viên khác viết `"cust=77 confirmed"`. Câu `grep` của bạn bỏ sót.
- *"Có bao nhiêu booking có trên 4 ghế?"*: phải viết regex tách `seats A1,A2` rồi đếm dấu phẩy.

Vấn đề gốc: dữ liệu (`77`, `A1,A2`) bị **trộn vào câu văn**. Máy phải đoán đâu là dữ liệu.

### 5.2. Tách dữ liệu ra thành trường

**Log có cấu trúc** ghi mỗi sự kiện thành các **cặp khóa–giá trị** rõ ràng, thường dưới dạng **một dòng JSON**:

```json
{"ts":"2026-12-01T13:00:01.123Z","level":"INFO","logger":"io.tickethub.application.ConfirmBooking","msg":"booking confirmed","request_id":"7f3a2c1e","event_id":"rock-night","booking_id":"B-123","customer_id":"77","seat_count":2}
```

Giờ hệ thống tìm kiếm log (mục 9) hiểu `customer_id` là một trường, nên truy vấn `customer_id="77" AND seat_count > 4` chính xác, không nhầm 771.

Những trường nên có trong **mọi** dòng:

| Trường | Ý nghĩa | Ghi chú |
|---|---|---|
| `ts` | Thời điểm, **UTC**, định dạng ISO-8601 | Server ở nhiều múi giờ vẫn so sánh được |
| `level` | Mức log | |
| `logger` | Tên logger (thường là tên class) | Biết dòng này từ đâu |
| `msg` | Mô tả ngắn, **cố định** (`booking confirmed`) | Đừng nhét dữ liệu vào đây; để dữ liệu ở trường riêng |
| `request_id` / `trace_id` | ID của request | Mục 7 |
| Trường nghiệp vụ | `event_id`, `booking_id`, `hold_id`, `customer_id`, `seat_count`... | Tên khớp [glossary](../../glossary.md) |
| `error`, `stack` | Loại exception, stack trace | **Nằm trong một trường**, không vỡ thành nhiều dòng |

Một lợi ích ít được nhắc: vì JSON thoát ký tự xuống dòng thành `\n`, cả stack trace dài 40 dòng vẫn nằm gọn trong **một** bản ghi. Vấn đề "stack trace vỡ dòng" ở mục 1.3 biến mất.

### 5.3. Một dạng trung gian: logfmt

Đọc JSON bằng mắt khá mệt. Nhiều đội dùng dạng **key=value** (gọi là logfmt):

```
ts=2026-12-01T13:00:01Z level=INFO msg="booking confirmed" booking_id=B-123 seat_count=2
```

Người đọc dễ, máy vẫn tách được. Một cách làm phổ biến: **chạy ở máy dev thì in dạng text dễ đọc, chạy trên server thì in JSON**. Cùng code, chỉ đổi cấu hình encoder.

### 5.4. Trong code trông thế nào

**Ở M0** (chỉ có JDK, không thêm dependency), bạn có thể tự viết một `java.util.logging.Formatter` in JSON. Đó là Bài 4 ở mục 10.

**Ở M3** (Spring Boot), dùng SLF4J 2. Từ bản 2.0, SLF4J có **fluent API** cho phép gắn cặp khóa–giá trị:

```java
private static final Logger log = LoggerFactory.getLogger(ConfirmBooking.class);

log.atInfo()
    .addKeyValue("booking_id", booking.id())
    .addKeyValue("seat_count", booking.seats().size())
    .log("booking confirmed");
```

Mình đã chạy đoạn tương tự với SLF4J 2.0.17 + Logback 1.5.18 (MDC có `request_id`). Với pattern text `%-5level [%X{request_id}] %logger{36} - %msg %kvp`, Logback in:

```
09:40:16.854 INFO  [7f3a2c1e] i.t.application.ConfirmBooking - booking confirmed booking_id="B-123" seat_count="2"
```

Với encoder `ch.qos.logback.classic.encoder.JsonEncoder` có sẵn trong Logback, cùng sự kiện đó thành JSON (rút gọn, bỏ vài trường):

```json
{"level":"INFO","threadName":"main","loggerName":"io.tickethub.application.ConfirmBooking","mdc": {"request_id":"7f3a2c1e"},"kvpList": [{"booking_id":"B-123"},{"seat_count":"2"}],"message":"booking confirmed","throwable":null}
```

Encoder có sẵn này khá dài dòng. Dự án Spring Boot thường dùng một trong hai cách cho JSON gọn hơn: thư viện `logstash-logback-encoder`, hoặc tính năng structured logging có sẵn từ **Spring Boot 3.4** (bật bằng thuộc tính `logging.structured.format.console`, hỗ trợ các định dạng như ECS của Elastic và Logstash). Bạn sẽ chọn ở M3.

---

## 6. Không bao giờ ghi gì vào log

### 6.1. Vì sao log là chỗ rò rỉ dữ liệu

Hãy nghĩ log như **camera an ninh** của cửa hàng: rất có ích khi điều tra, nhưng không ai đặt camera quay thẳng vào bàn phím nhập mã PIN. Log có những đặc điểm khiến nó nguy hiểm:

- **Giữ lâu**: 14 ngày, 90 ngày, có khi vài năm.
- **Nhiều người đọc**: cả đội dev, đội vận hành, có khi cả nhà cung cấp dịch vụ log bên ngoài.
- **Được sao chép**: vào backup, vào ticket hỗ trợ, dán lên chat để hỏi đồng nghiệp.

Một mật khẩu lọt vào log là mật khẩu đã bị lộ. OWASP Top 10 có hẳn một mục "Security Logging and Monitoring Failures" ([G8.01](../gd8-bao-mat/01-owasp.md)).

### 6.2. Bảng tra

| Dữ liệu | Ghi vào log? | Thay bằng |
|---|---|---|
| Mật khẩu, mã OTP | **Không bao giờ** | Không ghi gì; chỉ ghi `login_failed` + `customer_id` |
| Token (JWT, session), API key, secret | **Không bao giờ** | Vài ký tự cuối nếu thật cần phân biệt (`token_suffix=…a91f`) |
| Số thẻ đầy đủ, CVV | **Không bao giờ** (chuẩn PCI DSS cấm lưu CVV sau khi giao dịch được duyệt) | `card_last4=4242` |
| Email, số điện thoại, họ tên | Hạn chế | ID nội bộ (`customer_id`), hoặc che bớt `h***@gmail.com` |
| Toàn bộ request/response body | Không, ở mức thường | Ghi vài trường đã chọn; body chỉ ở DEBUG trên môi trường dev |
| `customer_id`, `booking_id`, `event_id`, mã ghế | **Có** | Đây là thứ giúp điều tra |

Một thói quen tốt: khi review PR ([G1.10](../gd1-cong-cu/10-code-review.md)), đọc từng dòng log mới và tự hỏi "dòng này có thể chứa gì nếu người dùng nhập bậy?".

### 6.3. Log injection: người dùng viết hộ dòng log

Có một rủi ro ít người nghĩ tới: dữ liệu người dùng nhập có thể **giả mạo dòng log**. Giả sử log ở dạng text một dòng, và mã khách hàng do người dùng gửi lên chứa ký tự xuống dòng:

```java
String customer = "u1\n2026-12-02 20:00:05 INFO io.tickethub.cli booking confirmed customer=admin seats=A1-A20";
log.log(Level.WARNING, "hold rejected customer={0}", customer);
```

Mình chạy thử với JUL định dạng text một dòng, kết quả:

```
2026-12-02 09:39:48 WARNING io.tickethub.cli hold rejected customer=u1
2026-12-02 20:00:05 INFO io.tickethub.cli booking confirmed customer=admin seats=A1-A20
```

Dòng thứ hai **trông y như log thật**, nhưng do kẻ tấn công viết. Ai điều tra sau này sẽ tin rằng `admin` đã đặt 20 ghế. Cách chống:

- Log JSON với encoder chuẩn: ký tự xuống dòng bị thoát thành `\n`, nên không thể tách thành dòng mới. Với formatter JSON ở Bài 4, dữ liệu tương tự cho ra `"msg":"hold rejected customer=u1\nINFO: booking confirmed customer=admin"`, vẫn là **một** bản ghi.
- Kiểm tra định dạng đầu vào sớm (mã khách, mã ghế phải khớp mẫu). `SeatCode.parse` đã làm việc này cho mã ghế.

---

## 7. Correlation ID: gom các dòng của cùng một request

### 7.1. Bài toán

Lúc 20:00:01, ba khách cùng giữ ghế. Log của server:

```
20:00:01.101 INFO  hold requested event=rock-night seats=A1
20:00:01.102 INFO  hold requested event=rock-night seats=A1
20:00:01.103 INFO  hold requested event=rock-night seats=B5
20:00:01.140 INFO  hold created hold=H-71
20:00:01.141 WARN  retry write attempt=2
20:00:01.150 ERROR unexpected failure: IllegalStateException
```

Lỗi ở dòng cuối thuộc về khách nào? Lần thử lại thuộc về ai? Không có cách nào biết. Khi có 500 request mỗi giây, các dòng xen kẽ nhau dày đặc hơn nhiều.

### 7.2. Ví dụ đời thường: mã bệnh nhân

Vào bệnh viện, bạn được phát một **mã bệnh nhân** ở quầy tiếp đón. Mọi phiếu xét nghiệm, đơn thuốc, kết quả chụp chiếu đều ghi mã đó. Dù bạn đi qua 6 phòng khác nhau, cuối ngày bác sĩ gom đủ hồ sơ của bạn bằng một lần tìm theo mã.

**Correlation ID** (hay request ID) là mã bệnh nhân của một request: một chuỗi ngẫu nhiên, tạo ra **một lần** ở cửa vào, rồi được **gắn vào mọi dòng log** mà request đó sinh ra.

```
20:00:01.101 INFO  [req=7f3a] hold requested seats=A1
20:00:01.102 INFO  [req=c19b] hold requested seats=A1
20:00:01.103 INFO  [req=e402] hold requested seats=B5
20:00:01.140 INFO  [req=7f3a] hold created hold=H-71
20:00:01.141 WARN  [req=c19b] retry write attempt=2
20:00:01.150 ERROR [req=c19b] unexpected failure: IllegalStateException
```

Lọc `req=c19b` là thấy trọn câu chuyện: khách thứ hai, ghi thất bại, thử lại, rồi lỗi.

### 7.3. Bốn bước của correlation ID

1. **Tạo hoặc nhận ở cửa vào.** Request HTTP đến: nếu header đã có ID (do client hoặc service phía trước gửi) thì dùng lại, không thì tạo mới. Header chuẩn là `traceparent` của W3C Trace Context; nhiều hệ thống cũng dùng `X-Request-Id`.
2. **Đặt vào ngữ cảnh** để mọi dòng log tự có ID, không phải truyền tay qua từng hàm.
3. **Trả về cho client** (header response, hoặc in kèm thông báo lỗi). Khách báo lỗi kèm ID, bạn tìm ra ngay.
4. **Mang theo khi vượt ranh giới**: gọi sang service khác thì gửi trong header; đẩy message vào queue (M6) thì gắn vào header của message; worker nhận message thì đặt lại vào ngữ cảnh.

Header `traceparent` có dạng `phiên bản-trace id-parent id-cờ`. Ví dụ trong đặc tả W3C:

```
traceparent: 00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01
             │  │                                │                └ cờ (01 = được lấy mẫu)
             │  └ trace id: 16 byte = 32 ký tự hex└ id của bước gọi hiện tại: 8 byte
             └ phiên bản
```

Bài [G7.02](02-metrics-tracing.md) dùng đúng ID này cho distributed tracing. Khi đó correlation ID trong log và trace ID trong trace là **một**.

### 7.4. Bên trong: MDC là một `ThreadLocal`

Bước 2 dùng **MDC** (Mapped Diagnostic Context) của SLF4J/Logback. Bên trong, MDC là một **`ThreadLocal<Map<String, String>>`**: mỗi thread có một "ngăn kéo" riêng. Bạn bỏ `request_id` vào ngăn của thread hiện tại; khi logger tạo bản ghi (bước ② ở mục 4.1), nó chép nội dung ngăn kéo vào bản ghi.

Ở server truyền thống, mỗi request được một thread xử lý từ đầu đến cuối, nên "ngăn kéo của thread" chính là "ngăn kéo của request". Luồng một request:

| Bước | Thread `http-1` làm gì | MDC của `http-1` |
|---|---|---|
| 1 | Filter nhận request, đọc/tạo ID | `{}` |
| 2 | `MDC.put("request_id", "7f3a")` | `{request_id=7f3a}` |
| 3 | Use case `HoldSeats` ghi log | `{request_id=7f3a}` → dòng log có `7f3a` |
| 4 | Repository ghi log | `{request_id=7f3a}` → dòng log có `7f3a` |
| 5 | `finally { MDC.remove("request_id"); }` | `{}` |
| 6 | Thread trở về pool, chờ request kế | `{}` |

```java
// Phác thảo filter ở M3 (Servlet). OpenTelemetry agent làm việc tương tự tự động, xem G7.02.
String id = Optional.ofNullable(request.getHeader("X-Request-Id"))
    .filter(v -> v.matches("[A-Za-z0-9-]{8,64}"))     // không tin dữ liệu từ ngoài (mục 6.3)
    .orElseGet(() -> UUID.randomUUID().toString());
MDC.put("request_id", id);
response.setHeader("X-Request-Id", id);
try {
  chain.doFilter(request, response);
} finally {
  MDC.remove("request_id");
}
```

### 7.5. Bẫy: thread được dùng lại

Thread pool **tái sử dụng** thread. Nếu bước 5 bị quên, ngăn kéo vẫn còn ID cũ khi thread nhận việc mới. Mình mô phỏng bằng một `ThreadLocal` và pool chỉ có **một** thread (để chắc chắn thread được dùng lại):

```java
static final ThreadLocal<String> REQUEST_ID = new ThreadLocal<>();

pool.submit(() -> handle("req-A", false)).get();  // đặt ID, quên dọn
pool.submit(() -> handle(null, false)).get();     // job nền, không có ID
pool.submit(() -> handle("req-C", true)).get();   // đặt ID, có dọn trong finally
pool.submit(() -> handle(null, true)).get();
```

Kết quả chạy thật (mã đầy đủ ở Bài 5, mục 10):

```
[pool-1-thread-1] request_id=req-A xử lý request
[pool-1-thread-1] request_id=req-A xử lý request     ← job nền bị gán nhầm ID của A
[pool-1-thread-1] request_id=req-C xử lý request
[pool-1-thread-1] request_id=null xử lý request      ← đã dọn, đúng
```

Dòng thứ hai là loại bug khiến điều tra đi sai hướng: bạn lọc theo `req-A` và thấy một việc khách A **không hề** làm.

Hai biến thể cùng gốc:

- **Chuyển việc sang thread khác** (`CompletableFuture.supplyAsync`, `ExecutorService`): thread mới có ngăn kéo **rỗng**, log mất ID. Phải chép MDC sang: `var ctx = MDC.getCopyOfContextMap();` rồi trong task gọi `MDC.setContextMap(ctx)` và dọn trong `finally`.
- **Virtual thread và lập trình phản ứng (reactive):** một request có thể nhảy qua nhiều thread, nên `ThreadLocal` không còn khớp với "request". Java 25 có `ScopedValue` (JEP 506), một cơ chế truyền ngữ cảnh có phạm vi rõ ràng và tự hết hiệu lực khi ra khỏi phạm vi. Bạn chưa cần dùng ở M0–M3, nhưng nên biết nó tồn tại.

### 7.6. Ở M0 thì sao?

**Nói thật:** CLI M0 chạy mỗi lệnh trong một tiến trình, một thread, một khách. Không có 500 request xen kẽ, nên correlation ID **chưa cần**. Phần áp dụng ở M0 là phiên bản thu nhỏ: khi có lỗi lập trình, CLI sinh một **mã tham chiếu** ngẫu nhiên, in cho khách và ghi cùng mã đó vào log (mục 11). Ý tưởng giống hệt: một mã nối thông báo của người dùng với dòng log của người vận hành. Đến M3 bạn sẽ thay nó bằng request ID thật.

> ✅ **Tự kiểm tra 7:** (a) Vì sao `MDC.remove` phải nằm trong `finally`, không phải cuối khối `try`? (b) Worker M6 nhận message `booking.confirmed` từ RabbitMQ để gửi email. Làm sao log của worker có cùng ID với request đặt vé ban đầu?
> <details><summary>Đáp án</summary>
>
> (a) Nếu use case ném exception, các lệnh cuối khối `try` không chạy, ID ở lại trên thread và dính sang request kế tiếp (mục 7.5). `finally` chạy cả khi có exception.
> (b) Lúc publish message, API gắn ID (hoặc `traceparent`) vào **header của message**. Worker đọc header đó khi nhận, `MDC.put` trước khi xử lý, `MDC.remove` trong `finally`. OpenTelemetry Java agent làm tự động việc này cho các thư viện messaging phổ biến ([G7.02](02-metrics-tracing.md)).
> </details>

---

## 8. Chọn thư viện log

### 8.1. Các lựa chọn

| Thư viện | Là gì | Ưu | Nhược |
|---|---|---|---|
| `java.util.logging` (JUL) | Có sẵn trong JDK từ Java 1.4 | Không thêm dependency | Cấu hình bằng file `.properties` khá vụng; định dạng mặc định in mỗi bản ghi thành hai dòng |
| `System.Logger` | API log tối giản trong JDK từ Java 9 | Không thêm dependency; đổi được phần cài đặt bên dưới | API nghèo (không có MDC, không có key–value) |
| **SLF4J** + **Logback** | SLF4J là **API** (mặt tiền), Logback là **cài đặt** | Chuẩn de facto; Spring Boot dùng mặc định; MDC, fluent API, nhiều appender | Thêm dependency |
| Log4j 2 | Một cài đặt khác, mạnh về hiệu năng | Hiệu năng cao | Năm 2021 dính lỗ hổng Log4Shell (CVE-2021-44228) rất nghiêm trọng, nhắc ta rằng thư viện log cũng là bề mặt tấn công |

**Vì sao tách API và cài đặt?** Giống ổ cắm điện: thiết bị (code của bạn) chỉ cần biết hình dạng ổ cắm (SLF4J API); nhà máy điện phía sau (Logback, Log4j 2) đổi được mà không phải thay thiết bị. Các thư viện bạn dùng (Hibernate, Spring...) cũng log qua SLF4J, nên toàn bộ ứng dụng chỉ cần cấu hình **một** chỗ.

### 8.2. Quyết định cho TicketHub

| Mốc | Dùng | Lý do |
|---|---|---|
| M0 (INF-07) | `System.Logger` hoặc JUL | Repo hiện chỉ có một dependency runtime (picocli). CLI cần log rất ít: chủ yếu ghi lỗi lập trình kèm mã tham chiếu và log chi tiết khi `--debug` |
| M3 | SLF4J + Logback (có sẵn qua Spring Boot), log JSON, MDC | Server, nhiều request đồng thời |
| M6 | Thêm `trace_id` từ OpenTelemetry, gửi log tới Loki | Nối log với trace |

Nếu bạn muốn dùng SLF4J ngay từ M0 cho quen tay, đó cũng là lựa chọn hợp lý. Hãy ghi lý do vào PR. Điều quan trọng là **domain không phụ thuộc thư viện log**: domain ném exception có thông điệp đầy đủ; tầng CLI/application quyết định ghi gì và ở mức nào.

---

## 9. Thu gom và tìm kiếm log (M6)

Một server thì `grep` file log còn tạm được. Ba server sau load balancer thì không: một request có thể nằm ở máy 1, request kế ở máy 3. Cần **gom** log về một chỗ.

```
App (stdout, JSON) ──► agent thu gom ──────► kho lưu + chỉ mục ──► giao diện tìm kiếm
                      (Promtail/Alloy,       (Elasticsearch,        (Kibana, Grafana)
                       Filebeat, Fluent Bit)  Loki)
```

| Bộ công cụ | Cách lưu | Đánh đổi |
|---|---|---|
| **ELK / Elastic** (Elasticsearch, Logstash/Beats, Kibana) | Đánh chỉ mục **toàn văn**: mọi từ trong log | Tìm kiếm mạnh, nhưng tốn ổ đĩa và RAM |
| **Grafana Loki** | Chỉ đánh chỉ mục **nhãn** (service, môi trường...); nội dung lưu nén, lọc lúc truy vấn | Rẻ hơn nhiều; truy vấn nội dung chậm hơn nếu không thu hẹp bằng nhãn trước |
| Dịch vụ cloud | CloudWatch Logs, Google Cloud Logging | Không phải tự vận hành; trả tiền theo dung lượng |

Ví dụ truy vấn LogQL của Loki (minh họa) để tìm lỗi của một request:

```
{service="tickethub-api"} | json | request_id="c19b" | level="ERROR"
```

**Log tốn tiền.** Mỗi dòng phải được truyền, lưu, đánh chỉ mục. Một đợt flash sale ghi 20 dòng INFO cho mỗi request, 1.000 request mỗi giây, mỗi dòng 400 byte, là 8 MB mỗi giây, khoảng 29 GB mỗi giờ. Vì vậy cần **chính sách lưu trữ** (ví dụ log thường giữ 14 ngày, log kiểm toán giữ 1 năm) và kỷ luật về mức log ở mục 3.

---

## 10. Luyện tập

Viết các file nháp **ngoài repo** và chạy bằng `java TenFile.java` (JDK 21+), không cần Maven.

### Bài 1: chọn mức log (giấy bút)

Chọn mức (hoặc "không log") và nói rõ vì sao:

| # | Tình huống |
|---|---|
| a | CLI khởi động, đọc cấu hình xong |
| b | Khách nhập mã ghế `a1` (chữ thường), hệ thống tự đổi thành `A1` |
| c | `Event.confirm` phát hiện lượt giữ đã hết hạn (khách xác nhận trễ) |
| d | `Seat.release()` ném `InvalidSeatTransitionException` từ bên trong `expireHolds` |
| e | Đọc file trạng thái thấy định dạng phiên bản cũ, tự chuyển đổi thành công |
| f | Mỗi lần `siftUp` đổi chỗ hai phần tử |

<details>
<summary>Đáp án</summary>

- (a) INFO, một dòng có phiên bản. Khi điều tra, biết chương trình bản nào đang chạy là thông tin đầu tiên cần có.
- (b) Không log, hoặc DEBUG. Đây là hành vi bình thường đã thiết kế (`SeatCode.parse` không phân biệt hoa thường).
- (c) Không log ERROR. Đây là lỗi nghiệp vụ (`HoldExpiredException`), khách nhận thông báo. Có thể DEBUG. Muốn đếm thì dùng metric.
- (d) ERROR. `expireHolds` chỉ nhả lượt giữ đang `ACTIVE`, nên ghế phải đang `HELD`. Exception này nghĩa là **bất biến bị phá**: một bug thật.
- (e) WARN nếu bạn muốn biết còn bao nhiêu file cũ; INFO cũng chấp nhận được. Không phải ERROR vì đã tự xử lý xong.
- (f) TRACE, và nhiều khả năng không nên có dòng log nào ở đây. Log trong vòng lặp nóng làm chậm thuật toán ngay cả khi tắt, nếu bạn lỡ nối chuỗi (mục 4.3).

</details>

### Bài 2: sửa các dòng log tệ

```java
log.info("Customer " + c.email() + " paid with card " + card.number() + " cvv " + card.cvv());
log.error(e.getMessage());
try { repo.save(event); } catch (IOException e) { log.error("save failed", e); throw new RuntimeException(e); }
log.info("released holds: " + expired);   // expired là List<Hold>, có thể 5.000 phần tử
```

<details>
<summary>Đáp án</summary>

1. Bốn lỗi cùng lúc: email (dữ liệu cá nhân), số thẻ đầy đủ, **CVV** (không bao giờ được lưu), và nối chuỗi. Viết lại: `log.info("payment succeeded customer_id={} card_last4={}", c.id(), card.last4());`
2. Mất stack trace và loại exception: chỉ còn câu thông điệp, có khi là `null`. Viết `log.error("save event failed event_id={}", id, e);`. SLF4J coi tham số **cuối cùng** là exception nếu nó là `Throwable` và không có `{}` nào dùng tới nó; mình đã chạy thử, dòng log in đủ message lẫn stack trace.
3. Vừa log vừa ném: lỗi sẽ bị ghi lại lần nữa ở nơi bắt cuối cùng. Chọn một: hoặc ném tiếp (gói lại, **giữ cause**) và để bộ xử lý cuối log, hoặc xử lý hẳn tại chỗ (log + trả kết quả thay thế).
4. In 5.000 phần tử vào một dòng INFO: dòng log khổng lồ, có thể kèm dữ liệu khách. Ghi số lượng: `log.info("holds released count={}", expired.size());`. Danh sách chi tiết (nếu cần) để ở DEBUG.

</details>

### Bài 3: dự đoán đầu ra của cây logger

Không chạy, hãy đoán dòng nào được in (cấu hình JUL mặc định: root INFO, `ConsoleHandler` INFO):

```java
import java.util.logging.Level;
import java.util.logging.Logger;

public class TreeQuiz {
  public static void main(String[] args) {
    Logger domain = Logger.getLogger("io.tickethub.domain");
    Logger app = Logger.getLogger("io.tickethub");
    domain.warning("1");
    app.setLevel(Level.WARNING);
    domain.info("2");
    domain.setLevel(Level.ALL);
    domain.info("3");
    domain.fine("4");
    app.severe("5");
  }
}
```

Rồi chạy thật để đối chiếu.

<details>
<summary>Đáp án</summary>

In **1, 3, 5**.

- 1: WARNING ≥ INFO (thừa hưởng root).
- 2: `io.tickethub` giờ ngưỡng WARNING, `domain` chưa đặt nên thừa hưởng WARNING. INFO < WARNING, bỏ.
- 3: `domain` ngưỡng ALL, logger cho qua; handler INFO cho qua.
- 4: logger cho qua, nhưng **handler** ngưỡng INFO chặn FINE (mục 4.2).
- 5: SEVERE ≥ WARNING.

Mỗi bản ghi in ra theo định dạng mặc định của JUL chiếm **hai** dòng: dòng đầu là ngày giờ + class + method, dòng sau là `WARNING: 1`. Muốn một dòng, chạy với `java -Djava.util.logging.SimpleFormatter.format='%1$tF %1$tT %4$s %3$s %5$s%6$s%n' TreeQuiz.java`.

</details>

### Bài 4: tự viết formatter JSON cho JUL

Viết `JsonFormatter extends java.util.logging.Formatter` sao cho mỗi bản ghi thành **một dòng JSON** có `ts` (UTC, ISO-8601), `level`, `logger`, `msg`, các trường trong một ngữ cảnh `ThreadLocal<Map<String, String>>`, và `error` + `stack` khi có exception. Gắn vào handler của root logger: `Logger.getLogger("").getHandlers()[0].setFormatter(new JsonFormatter());`

Tự kiểm tra:

| Lệnh | Kết quả mong đợi (một dòng) |
|---|---|
| Ngữ cảnh `request_id=7f3a2c1e`; `log.log(INFO, "hold created seats={0} ttl_min={1}", new Object[] {"A1,A2", 10})` | `{"ts":"…Z","level":"INFO","logger":"…","msg":"hold created seats=A1,A2 ttl_min=10","request_id":"7f3a2c1e"}` |
| Tham số chứa `"u1\nINFO: fake"` | `msg` chứa `\n` (hai ký tự), vẫn **một** dòng |
| `log.log(SEVERE, "unexpected failure", new IllegalStateException("x"))` | Có `"error":"java.lang.IllegalStateException: x"` và `stack` nằm trên cùng một dòng |

Gợi ý: `formatMessage(record)` (có sẵn trong lớp `Formatter`) ghép tham số `{0}`, `{1}` vào message. Phải thoát `"`, `\`, xuống dòng `\n`, `\r`, tab, và mọi ký tự điều khiển dưới `0x20`.

Một bẫy nhỏ bạn sẽ gặp: JUL ghép tham số bằng `MessageFormat`, nên số được định dạng theo locale. Mình chạy `log.log(INFO, "released {0} holds", 1234567)` và nhận `released 1,234,567 holds`. Muốn số trần, truyền `String.valueOf(n)` hoặc dùng `{0,number,#}`.

<details>
<summary>🔑 Lời giải (chỉ mở sau khi tự làm)</summary>

```java
import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Formatter;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

public class JsonLogDemo {

  /** Ngữ cảnh của request hiện tại (bản thu nhỏ của MDC). */
  static final ThreadLocal<Map<String, String>> CONTEXT =
      ThreadLocal.withInitial(LinkedHashMap::new);

  /** Formatter in mỗi bản ghi thành MỘT dòng JSON. */
  static final class JsonFormatter extends Formatter {
    @Override
    public String format(LogRecord r) {
      StringBuilder sb = new StringBuilder("{");
      field(sb, "ts", Instant.ofEpochMilli(r.getMillis()).toString());
      field(sb, "level", r.getLevel().getName());
      field(sb, "logger", r.getLoggerName());
      field(sb, "msg", formatMessage(r));
      CONTEXT.get().forEach((k, v) -> field(sb, k, v));
      if (r.getThrown() != null) {
        StringWriter trace = new StringWriter();
        r.getThrown().printStackTrace(new PrintWriter(trace));
        field(sb, "error", r.getThrown().toString());
        field(sb, "stack", trace.toString());
      }
      sb.setLength(sb.length() - 1); // bỏ dấu phẩy cuối
      return sb.append("}").append(System.lineSeparator()).toString();
    }

    private static void field(StringBuilder sb, String key, String value) {
      sb.append('"').append(escape(key)).append("\":\"").append(escape(value)).append("\",");
    }

    /** Thoát ký tự đặc biệt của JSON, kể cả xuống dòng: chống giả mạo dòng log. */
    static String escape(String s) {
      if (s == null) {
        return "";
      }
      StringBuilder out = new StringBuilder();
      for (char c : s.toCharArray()) {
        switch (c) {
          case '"' -> out.append("\\\"");
          case '\\' -> out.append("\\\\");
          case '\n' -> out.append("\\n");
          case '\r' -> out.append("\\r");
          case '\t' -> out.append("\\t");
          default -> {
            if (c < 0x20) {
              out.append(String.format("\\u%04x", (int) c));
            } else {
              out.append(c);
            }
          }
        }
      }
      return out.toString();
    }
  }

  public static void main(String[] args) {
    Logger root = Logger.getLogger("");
    root.getHandlers()[0].setFormatter(new JsonFormatter());
    Logger log = Logger.getLogger("io.tickethub.application.HoldSeats");

    CONTEXT.get().put("request_id", "7f3a2c1e");
    CONTEXT.get().put("event_id", "rock-night");
    log.log(Level.INFO, "hold created seats={0} ttl_min={1}", new Object[] {"A1,A2", 10});

    String evil = "u1\nINFO: booking confirmed customer=admin";
    log.log(Level.WARNING, "hold rejected customer={0}", evil);

    log.log(Level.SEVERE, "unexpected failure", new IllegalStateException("heap rỗng"));
    CONTEXT.remove();
  }
}
```

Đầu ra khi chạy (dòng thứ ba bị cắt bớt):

```
{"ts":"2026-12-02T02:39:38.419Z","level":"INFO","logger":"io.tickethub.application.HoldSeats","msg":"hold created seats=A1,A2 ttl_min=10","request_id":"7f3a2c1e","event_id":"rock-night"}
{"ts":"2026-12-02T02:39:38.433Z","level":"WARNING","logger":"io.tickethub.application.HoldSeats","msg":"hold rejected customer=u1\nINFO: booking confirmed customer=admin","request_id":"7f3a2c1e","event_id":"rock-night"}
{"ts":"2026-12-02T02:39:38.434Z","level":"SEVERE","logger":"io.tickethub.application.HoldSeats","msg":"unexpected failure","request_id":"7f3a2c1e","event_id":"rock-night","error":"java.lang.IllegalStateException: heap rỗng","stack":"java.lang.IllegalStateException: heap rỗng\r\n\tat JsonLogDemo.main(…)…"}
```

(`\r\n` trong `stack` là do chạy trên Windows; trên Linux/macOS sẽ là `\n`.)

Lời giải này đủ cho bài tập, **không** đủ cho production: mọi giá trị đều thành chuỗi (kể cả số), và không có gì ngăn hai trường trùng tên. Ở M3, dùng encoder có sẵn thay vì tự viết.

</details>

### Bài 5: tái hiện lỗi rò rỉ ngữ cảnh

Viết chương trình nhỏ như mục 7.5: `ThreadLocal<String> REQUEST_ID`, một `Executors.newSingleThreadExecutor()`, hàm `handle(String id, boolean cleanUp)` in ra tên thread và ID hiện tại. Gửi bốn task theo đúng thứ tự ở mục 7.5 và xác nhận bạn nhận được **đúng** bốn dòng như trong bài. Sau đó sửa `handle` để **không thể** quên dọn.

<details>
<summary>🔑 Lời giải</summary>

```java
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class LeakDemo {
  /** Bản thu nhỏ của MDC: mỗi thread một ngăn riêng. */
  static final ThreadLocal<String> REQUEST_ID = new ThreadLocal<>();

  static void log(String msg) {
    System.out.println("[" + Thread.currentThread().getName() + "] request_id="
        + REQUEST_ID.get() + " " + msg);
  }

  static void handle(String requestId, boolean cleanUp) {
    if (requestId != null) {
      REQUEST_ID.set(requestId);
    }
    try {
      log("xử lý request");
    } finally {
      if (cleanUp) {
        REQUEST_ID.remove();
      }
    }
  }

  public static void main(String[] args) throws Exception {
    ExecutorService pool = Executors.newSingleThreadExecutor(); // 1 thread, dùng lại mãi
    pool.submit(() -> handle("req-A", false)).get();  // quên dọn
    pool.submit(() -> handle(null, false)).get();     // job nền không có id
    pool.submit(() -> handle("req-C", true)).get();   // có dọn
    pool.submit(() -> handle(null, true)).get();
    pool.shutdown();
  }
}
```

Bản sửa: bỏ tham số `cleanUp`, luôn `REQUEST_ID.remove()` trong `finally`. Và nếu `requestId == null` thì nên **đặt một giá trị rõ ràng** (ví dụ tạo ID mới cho job nền) thay vì để trống: dòng log nào cũng có ID thì lọc dễ hơn.

</details>

---

## 11. Áp dụng vào TicketHub: INF-07

Nhắc lại acceptance criteria của [INF-07](../../TicketHub-M0-Backlog.md):

- Định nghĩa các loại lỗi nghiệp vụ: `SeatNotAvailable`, `HoldExpired`, `EventNotFound`, `InvalidInput`…
- CLI in lỗi thân thiện với người dùng; chế độ `--debug` in stack trace.
- Không dùng exception chung chung kiểu `catch (Exception e)` rồi bỏ qua.

Phần này đi qua **sáu quyết định thiết kế**. Bạn tự code, rồi đối chiếu với lời giải ở cuối.

### 11.1. Quyết định 1: hoàn thiện cây lỗi nghiệp vụ

Repo có `DomainException` cùng ba lớp con. Cần thêm theo glossary: `HoldExpiredException`, `EventNotFoundException`, `SeatNotFoundException`. Mỗi lớp:

- `final`, kế thừa `DomainException`, **thông điệp viết cho người dùng**, bằng tiếng Việt, đúng thuật ngữ glossary.
- Giữ **dữ liệu có cấu trúc** qua accessor, như `SeatNotAvailableException` đang có `seat()` và `status()`. Nhờ vậy sau này tầng HTTP (M3) có thể trả mã lỗi máy đọc được mà không phải phân tích câu chữ.

Phương án đã cân nhắc:

| Phương án | Ưu | Nhược |
|---|---|---|
| **Một lớp con cho mỗi loại lỗi** (repo đang dùng) | Bắt riêng được từng loại; tên khớp glossary; mang dữ liệu riêng | Nhiều file nhỏ |
| Một `DomainException` kèm `enum ErrorCode` | Ít file | Mất dữ liệu riêng (`seat`, `status`); `switch` theo mã dễ sót |
| Trả về giá trị lỗi (kiểu `Result<T, E>`) thay vì ném | Lỗi hiện rõ trong chữ ký hàm | Repo đã chọn exception; trộn hai kiểu gây rối |

Một điểm cần để ý: `DomainException` hiện chỉ có constructor `(String message)`. Nếu sau này cần gói một exception hạ tầng vào lỗi nghiệp vụ, phải thêm constructor `(String message, Throwable cause)` để **không mất nguyên nhân gốc**. Ở M0 chưa cần.

### 11.2. Quyết định 2: bắt lỗi ở đâu?

**Một chỗ duy nhất**, ở rìa ngoài cùng của CLI. Picocli cho phép đăng ký một bộ xử lý cho mọi exception ném ra từ lệnh:

```java
commandLine.setExecutionExceptionHandler(handler);   // handler implements CommandLine.IExecutionExceptionHandler
```

Interface có một method: `int handleExecutionException(Exception ex, CommandLine commandLine, ParseResult parseResult)`. Giá trị trả về chính là **mã thoát**.

Vì sao không `try/catch` trong từng lệnh? Vì mười lệnh sẽ có mười cách in lỗi khác nhau, và chỉ cần một lệnh quên là khách lại thấy stack trace. Đăng ký trong `TicketHubApp.newCommandLine()` (nơi "composition root" đang tạo `CommandLine`) thì cả test hiện có lẫn `main` đều dùng chung.

Sai cú pháp lệnh (thiếu tham số, tùy chọn lạ) **không** đi qua bộ xử lý này: picocli tự in usage và trả `USAGE = 2`. Test `unknownOptionFailsWithUsageError` trong `TicketHubAppTest` đang kiểm tra đúng hành vi đó, và phải tiếp tục xanh.

### 11.3. Quyết định 3: bảng mã thoát

| Mã | Ý nghĩa | Ai trả |
|---|---|---|
| 0 | Thành công | Lệnh |
| 1 | Lỗi nghiệp vụ (`DomainException`) | Bộ xử lý lỗi |
| 2 | Sai cú pháp lệnh | Picocli (sẵn có) |
| 70 | Lỗi nội bộ không mong đợi | Bộ xử lý lỗi |

Phương án khác: trả 1 cho **mọi** lỗi (đơn giản nhất; picocli mặc định cũng trả `SOFTWARE = 1` khi có exception). Nhược điểm: script không phân biệt được "ghế đã có người giữ, thử ghế khác" với "chương trình hỏng". Chọn bảng trên, và **ghi bảng này vào README** hoặc phần help: mã thoát là một phần của "API" của CLI.

### 11.4. Quyết định 4: `--debug` khai báo thế nào?

Khách có thể gõ `tickethub hold rock-night A1 --debug`: tùy chọn đặt **sau** lệnh con. Picocli (từ 4.6) có **tùy chọn thừa hưởng**: `@Option(names = "--debug", scope = ScopeType.INHERIT)` khai báo ở lệnh gốc thì mọi lệnh con đều nhận. Bộ xử lý lỗi cần đọc được cờ này; cách đơn giản là truyền cho nó một `BooleanSupplier` đọc trường `debug` của `TicketHubApp`.

`--debug` làm hai việc: (1) in stack trace khi có lỗi, (2) hạ ngưỡng log của `io.tickethub` xuống DEBUG/FINE (nhớ hạ cả ngưỡng handler, mục 4.2).

### 11.5. Quyết định 5: in gì, ra đâu?

- **Mọi thông báo lỗi ra `stderr`** (`cmd.getErr()`), không ra `stdout` (mục 4.4). Dùng `cmd.getErr()` thay vì `System.err` để test bắt được, như `TicketHubAppTest` đang làm với `setErr`.
- Lỗi nghiệp vụ: `Lỗi: <message>`. Không log ở mức ERROR (mục 2.3).
- Lỗi khác: sinh mã tham chiếu ngắn, log ở mức ERROR **kèm exception** và mã đó, in cho khách `Lỗi hệ thống không mong đợi (mã tham chiếu: …)` cùng gợi ý dùng `--debug`.
- **Không bao giờ** in `ex.getMessage()` của lỗi lập trình cho khách. Thông điệp của `NullPointerException` là chi tiết nội bộ (tên biến, tên method), không giúp gì cho khách và có thể lộ cấu trúc chương trình.

Đầu ra mong muốn. Đây là kết quả chạy thật một bản mẫu dùng `Seat`/`SeatCode` thật của repo, lệnh `hold` giữ ghế hai lần để gây lỗi, và một lệnh giả `BUG` gây `NullPointerException`; stack trace đã rút gọn:

```
$ tickethub hold A1
Lỗi: Ghế A1 không còn trống (trạng thái: HELD)
exit=1

$ tickethub hold A1 --debug
Lỗi: Ghế A1 không còn trống (trạng thái: HELD)
io.tickethub.domain.error.SeatNotAvailableException: Ghế A1 không còn trống (trạng thái: HELD)
	at io.tickethub.domain.Seat.hold(Seat.java:69)
	...
exit=1

$ tickethub hold Z100
Lỗi: Mã ghế 'Z100' sai định dạng, ví dụ đúng: A1, B12
exit=1

$ tickethub hold BUG
Lỗi hệ thống không mong đợi (mã tham chiếu: 90c763d9).
Chạy lại với --debug để xem chi tiết, hoặc gửi mã tham chiếu khi báo lỗi.
exit=70
```

### 11.6. Quyết định 6: test những gì?

Dùng cách test sẵn có trong `TicketHubAppTest` (gắn `StringWriter` vào `setOut`/`setErr`, gọi `execute`). Để có lệnh ném lỗi theo ý muốn mà không phụ thuộc story SEAT, có thể đăng ký một lệnh con giả chỉ trong test (`cmd.addSubcommand("boom", new BoomCommand())`).

| # | Given | When | Then |
|---|---|---|---|
| 1 | Lệnh ném `SeatNotAvailableException` | `execute` | Mã thoát 1; `err` chứa `Lỗi: Ghế A1 không còn trống`; **không** chứa `at io.tickethub` |
| 2 | Như trên, có `--debug` | `execute` | Mã thoát 1; `err` chứa `SeatNotAvailableException` và `at ` |
| 3 | Lệnh ném `IllegalStateException("bí mật nội bộ")` | `execute` | Mã thoát 70; `err` chứa `mã tham chiếu`; **không** chứa `bí mật nội bộ` |
| 4 | Như trên, có `--debug` | `execute` | `err` chứa stack trace |
| 5 | Mã ghế sai định dạng | `execute` | Mã thoát 1, thông điệp của `InvalidInputException` |
| 6 | Tùy chọn lạ | `execute` | Mã thoát 2 (test cũ, phải còn xanh) |
| 7 | Lệnh thành công | `execute` | Mã thoát 0; `err` rỗng |
| 8 | Mỗi lớp lỗi mới (`HoldExpiredException`...) | Tạo với dữ liệu mẫu | `getMessage()` đúng câu tiếng Việt; accessor trả đúng dữ liệu; là `DomainException` |

Test 3 quan trọng hơn vẻ ngoài: nó khóa lại quy tắc "không lộ chi tiết nội bộ cho khách".

### 11.7. Ghi chú cho PR

```markdown
### Xử lý lỗi (INF-07)
- Một bộ xử lý duy nhất (`IExecutionExceptionHandler`) đăng ký trong `TicketHubApp.newCommandLine()`.
- `DomainException` → `Lỗi: <message>` ra stderr, exit 1, không log ERROR (lỗi nghiệp vụ là hành vi đúng).
- Exception khác → mã tham chiếu + log ERROR kèm stack trace, exit 70; không in message nội bộ cho khách.
- `--debug` (tùy chọn thừa hưởng) in stack trace và hạ ngưỡng log.
- Sai cú pháp: picocli giữ nguyên (exit 2).
- Đã cân nhắc: SLF4J + Logback ngay từ M0 (chưa cần, để M3); exit 1 cho mọi lỗi (script không phân biệt được).
```

### 11.8. Lời giải tham khảo

Chỉ mở khi đã tự code xong và test đã xanh.

<details>
<summary>🔑 Bộ xử lý lỗi và tùy chọn <code>--debug</code></summary>

```java
// Trong TicketHubApp
@Option(
    names = "--debug",
    scope = ScopeType.INHERIT,
    description = "In stack trace đầy đủ khi có lỗi.")
boolean debug;

static CommandLine newCommandLine() {
  TicketHubApp app = new TicketHubApp();
  CommandLine cmd = new CommandLine(app);
  cmd.setExecutionExceptionHandler(new CliErrorHandler(() -> app.debug));
  return cmd;
}
```

```java
package io.tickethub.cli;

import io.tickethub.domain.error.DomainException;
import java.io.PrintWriter;
import java.util.HexFormat;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;
import picocli.CommandLine;
import picocli.CommandLine.ParseResult;

/** Đổi mọi exception thoát ra khỏi lệnh thành thông báo cho người dùng và mã thoát. */
public final class CliErrorHandler implements CommandLine.IExecutionExceptionHandler {

  /** Lỗi nghiệp vụ: người dùng sửa được. */
  public static final int DOMAIN_ERROR = 1;

  /** Lỗi nội bộ không mong đợi (EX_SOFTWARE trong sysexits.h). */
  public static final int INTERNAL_ERROR = 70;

  private static final System.Logger LOG = System.getLogger("io.tickethub.cli");

  private final BooleanSupplier debug;

  /**
   * Tạo bộ xử lý lỗi.
   *
   * @param debug cho biết người dùng có bật {@code --debug} không
   */
  public CliErrorHandler(BooleanSupplier debug) {
    this.debug = debug;
  }

  @Override
  public int handleExecutionException(Exception ex, CommandLine cmd, ParseResult parseResult) {
    PrintWriter err = cmd.getErr();
    if (ex instanceof DomainException domain) {
      err.println("Lỗi: " + domain.getMessage());
      if (debug.getAsBoolean()) {
        domain.printStackTrace(err);
      }
      return DOMAIN_ERROR;
    }
    String ref = HexFormat.of().toHexDigits(ThreadLocalRandom.current().nextInt());
    LOG.log(System.Logger.Level.ERROR, "unexpected error ref=" + ref, ex);
    err.println("Lỗi hệ thống không mong đợi (mã tham chiếu: " + ref + ").");
    if (debug.getAsBoolean()) {
      ex.printStackTrace(err);
    } else {
      err.println("Chạy lại với --debug để xem chi tiết, hoặc gửi mã tham chiếu khi báo lỗi.");
    }
    return INTERNAL_ERROR;
  }
}
```

Vì sao `BooleanSupplier` thay vì truyền thẳng `TicketHubApp`? Để gói `cli` không phụ thuộc ngược vào lớp gốc, và test dựng được handler với `() -> true` hoặc `() -> false`. Lambda đọc `app.debug` **lúc có lỗi**, tức là sau khi picocli đã gán giá trị từ dòng lệnh.

Đã biên dịch và chạy với picocli 4.7.7 cùng các lớp domain thật của repo: lỗi nghiệp vụ cho exit 1, lỗi `IllegalStateException("bí mật nội bộ")` cho exit 70 và **không** lộ chữ "bí mật" khi không có `--debug`.

</details>

<details>
<summary>🔑 Một lớp lỗi mới: <code>HoldExpiredException</code></summary>

```java
package io.tickethub.domain.error;

import java.time.Instant;

/** Xác nhận một lần giữ đã quá hạn. */
public final class HoldExpiredException extends DomainException {

  private static final long serialVersionUID = 1L;

  private final String holdId;
  private final transient Instant expiredAt;

  /**
   * Tạo lỗi lần giữ hết hạn.
   *
   * @param holdId mã lần giữ
   * @param expiredAt thời điểm lần giữ hết hạn
   */
  public HoldExpiredException(String holdId, Instant expiredAt) {
    super("Lần giữ %s đã hết hạn lúc %s, vui lòng giữ ghế lại".formatted(holdId, expiredAt));
    this.holdId = holdId;
    this.expiredAt = expiredAt;
  }

  /** Mã lần giữ. */
  public String holdId() {
    return holdId;
  }

  /** Thời điểm hết hạn. */
  public Instant expiredAt() {
    return expiredAt;
  }
}
```

Khi đã có value object `HoldId` (story SEAT-03), đổi kiểu `holdId` sang `HoldId`. Thông điệp trên in `Instant` dạng UTC (`2027-03-01T13:10:00Z`); nếu muốn khách thấy giờ Việt Nam, hãy cân nhắc để tầng CLI định dạng lại từ `expiredAt()`, domain chỉ giữ `Instant`.

</details>

---

## 12. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| `catch (Exception e) {}` | Thao tác hỏng nhưng chương trình báo thành công (mục 1.3) | Để exception bay lên bộ xử lý lỗi chung, hoặc xử lý thật |
| `log.error(e.getMessage())` | Mất stack trace và loại exception | Truyền exception làm tham số cuối |
| Log rồi ném lại ở mỗi tầng | Một lỗi thành ba dòng ERROR | Log một lần ở nơi xử lý cuối |
| Lỗi nghiệp vụ ghi ERROR | ERROR đầy rác, lỗi thật chìm (mục 2.3) | DEBUG/INFO hoặc không log; đếm bằng metric |
| In stack trace cho khách | Khách không hiểu, lộ chi tiết nội bộ | `Lỗi: <message>`; stack trace chỉ khi `--debug` |
| CLI báo lỗi mà vẫn trả mã thoát 0 | Script tưởng thành công | Mã thoát khác 0 cho mọi lỗi |
| Thông báo lỗi ra `stdout` | Lẫn vào kết quả khi chuyển hướng `>` | `stderr` |
| `log.debug("x = " + expensive())` | Tốn CPU cả khi DEBUG tắt | Message mẫu `{}` hoặc Supplier |
| Ghi mật khẩu, token, số thẻ, email | Rò rỉ dữ liệu qua log | Bảng 6.2 |
| `MDC.put` mà không `remove` trong `finally` | ID dính sang request khác (mục 7.5) | `try/finally` |
| Bật DEBUG cho logger nhưng quên handler | "Bật rồi mà không thấy gì" (mục 4.2) | Hạ ngưỡng cả logger lẫn handler |
| Gắn handler cho cả logger con và gốc | Mỗi dòng in hai lần (mục 4.1) | Chỉ gắn ở gốc, hoặc tắt chuyển lên cha |

---

## 13. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Bạn chọn mức log thế nào? Lỗi 409 "ghế đã có người giữ" ghi ở mức nào?</summary>

Tôi hỏi: "dòng này xuất hiện lúc 3 giờ sáng thì ai cần làm gì?". Cần người xem ngay là ERROR; tự khắc phục được nhưng đáng xem nếu lặp lại là WARN; mốc nghiệp vụ là INFO; chi tiết để gỡ lỗi là DEBUG. Lỗi 409 là hệ thống hoạt động đúng, nên không ghi ERROR. Tôi có thể không log, hoặc DEBUG, và đếm số lần bằng metric để vẽ biểu đồ. Nếu ghi ERROR, trong flash sale sẽ có hàng nghìn dòng mỗi phút và lỗi thật bị chìm.

</details>

<details>
<summary><b>Q2.</b> Structured logging là gì, và vì sao tốt hơn log văn bản?</summary>

Mỗi sự kiện được ghi thành các cặp khóa–giá trị (thường là một dòng JSON) thay vì một câu văn có dữ liệu trộn bên trong. Lợi ích: truy vấn chính xác theo trường (`customer_id="77"` không khớp nhầm 771), thống kê được (đếm, nhóm theo trường), stack trace nằm gọn trong một bản ghi, và chống được log injection vì ký tự xuống dòng bị thoát. Đánh đổi: khó đọc bằng mắt hơn, nên thường in text ở máy dev và JSON trên server.

</details>

<details>
<summary><b>Q3.</b> MDC hoạt động thế nào và có bẫy gì?</summary>

MDC là một `ThreadLocal<Map>`. Filter ở cửa vào đặt `request_id`; mọi dòng log trên cùng thread tự kèm giá trị đó. Bẫy: (1) thread pool dùng lại thread, nên quên `remove` trong `finally` thì ID dính sang việc sau; (2) chuyển việc sang thread khác (async, executor) thì mất ngữ cảnh, phải chép sang; (3) với reactive hoặc khi một request nhảy qua nhiều thread, `ThreadLocal` không còn khớp với request, cần cơ chế truyền ngữ cảnh của framework (hoặc `ScopedValue` ở Java 25).

</details>

<details>
<summary><b>Q4.</b> Một request đi qua API, ghi DB, đẩy message vào queue, worker gửi email. Làm sao tìm được mọi dòng log của nó?</summary>

Gán correlation ID ở cửa vào (nhận từ header `traceparent`/`X-Request-Id` hoặc tạo mới), đặt vào MDC, trả lại trong header response. Khi đẩy message thì gắn ID vào header message; worker đọc ra và đặt vào MDC của nó. Log của mọi thành phần đều có cùng ID nên lọc một lần ra toàn bộ. Dùng OpenTelemetry thì trace ID đóng vai trò này, và agent tự truyền qua HTTP và các thư viện messaging phổ biến.

</details>

<details>
<summary><b>Q5.</b> Thiết kế xử lý lỗi cho một ứng dụng dòng lệnh.</summary>

Phân biệt lỗi nghiệp vụ (người dùng sửa được) với lỗi lập trình/hạ tầng. Một bộ xử lý duy nhất ở rìa ngoài: lỗi nghiệp vụ in một dòng dễ hiểu ra stderr; lỗi khác in thông báo chung kèm mã tham chiếu, log đầy đủ stack trace. Có cờ `--debug` để in stack trace. Mã thoát khác nhau cho từng loại để script phân biệt được, và mã thoát được ghi vào tài liệu như một phần của giao diện. Có test khóa lại việc không lộ thông điệp nội bộ.

</details>

---

## 14. Ôn tập

### 14.1. Tóm tắt (đọc lại sau 1 ngày)

- Một sự cố có hai người đọc: **người dùng** cần một câu dễ hiểu, **người vận hành** cần log đủ ngữ cảnh. Không trộn hai kênh.
- Ba loại lỗi: nghiệp vụ (`DomainException`, không phải ERROR), lập trình và hạ tầng (ERROR kèm stack trace).
- Chọn mức log bằng câu hỏi "3 giờ sáng ai cần làm gì?". Log **hoặc** ném, không cả hai.
- Dây chuyền log: logger (ngưỡng) → bản ghi → handler (ngưỡng riêng) → formatter → đích. Tham số được tính **trước** khi gọi logger.
- Log có cấu trúc: dữ liệu ở trường riêng, một sự kiện một dòng JSON, ký tự xuống dòng được thoát.
- Không log mật khẩu, token, số thẻ, CVV; hạn chế dữ liệu cá nhân.
- Correlation ID: tạo ở cửa vào, đặt vào MDC (`ThreadLocal`), trả cho client, mang qua header/message, **dọn trong `finally`**.
- INF-07: một `IExecutionExceptionHandler`, mã thoát 0/1/2/70, `--debug` thừa hưởng, lỗi ra stderr.

### 14.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Lỗi nghiệp vụ dự kiến ghi mức gì? | Không log, hoặc DEBUG/INFO. Không phải ERROR |
| Câu hỏi kiểm tra để chọn mức log? | "Dòng này lúc 3 giờ sáng: ai cần làm gì?" |
| Vì sao bật FINE cho logger mà vẫn không thấy? | Handler còn ngưỡng riêng (mặc định INFO) |
| `log.debug("x" + f())` sai ở đâu? | `f()` và nối chuỗi luôn chạy, kể cả khi DEBUG tắt |
| MDC bên trong là gì? | `ThreadLocal<Map<String, String>>` |
| Vì sao `MDC.remove` trong `finally`? | Thread pool dùng lại thread; exception làm bỏ qua lệnh dọn |
| Log injection là gì? | Dữ liệu người dùng chứa ký tự xuống dòng, giả mạo dòng log mới |
| Thông báo lỗi CLI ra luồng nào? | stderr |
| Picocli: interface xử lý exception của lệnh? | `IExecutionExceptionHandler` |
| `EX_SOFTWARE` trong `sysexits.h`? | 70 |

### 14.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, hãy giải thích cho một người chưa học lập trình: **"Khi khách báo 'tôi trả tiền rồi mà không có vé', đội kỹ thuật tìm ra chuyện gì đã xảy ra bằng cách nào?"** Câu trả lời tốt sẽ nhắc tới: mã tham chiếu khách nhận được, log có cấu trúc lọc theo mã đó, và vì sao log không chứa số thẻ của khách.

## Đọc thêm

- SLF4J Manual (slf4j.org/manual.html), mục "Fluent Logging API" và "Mapped Diagnostic Context".
- Logback Manual (logback.qos.ch/manual), chương "Architecture" (cây logger, thừa hưởng mức, appender additivity) và chương "Mapped Diagnostic Context".
- Javadoc `java.util.logging` (`Logger`, `Handler`, `Formatter`, `LogManager`) và `java.lang.System.Logger`.
- picocli User Manual (picocli.info), mục "Exception Handling" và "Inherited Options".
- W3C Trace Context (w3.org/TR/trace-context): định dạng header `traceparent`.
- OWASP Logging Cheat Sheet: dữ liệu không được ghi, log injection.
- *Observability Engineering* (Charity Majors, Liz Fong-Jones, George Miranda).
- The Twelve-Factor App, mục XI "Logs" (12factor.net/logs).
