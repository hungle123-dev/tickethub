# G0.14 — Hệ điều hành: process, thread, bộ nhớ, I/O

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (Sprint 3) |
| **Thời lượng** | Đọc 60–80 phút · Luyện tập 1–1,5 giờ |
| **Cần biết trước** | [G0.01 Java hiện đại](01-java-hien-dai.md) (lambda, `record`) · [G0.06 Stack và queue](06-stack-queue.md) (ngăn xếp gọi hàm) · [G0.04 Big-O](04-big-o.md) |
| **Dùng cho** | **CONC-01** tái hiện race condition (chính) · nền cho [G0.15 Concurrency](15-concurrency.md) · SEAT-09 (đệ quy hay BFS) · M3 (I/O với database) · M5 (bộ nhớ JVM trong Docker) |
| **Roadmap** | GĐ0 — Hệ điều hành: process và thread, bộ nhớ, I/O |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** process và thread bằng câu hỏi "cái gì riêng, cái gì chung", và chỉ ra trong TicketHub đối tượng nào bị nhiều thread dùng chung.
2. **Mô tả** cách hệ điều hành lập lịch và đổi ngữ cảnh (context switch), rồi **suy ra** vì sao một thread có thể bị dừng ngay giữa dòng `if` và dòng gán trong `Seat.hold()`.
3. **Phân biệt** stack và heap, **dự đoán** biến nào an toàn khi nhiều thread chạy, giải thích `StackOverflowError` và `OutOfMemoryError`.
4. **Đọc đúng** các con số bộ nhớ của một process Java (virtual, commit, working set) nhờ hiểu bộ nhớ ảo.
5. **Ước lượng** thời gian một request bằng bảng độ trễ, và giải thích blocking I/O làm thread "đứng chờ" như thế nào.
6. **Chọn** giữa platform thread và virtual thread, nói rõ virtual thread giải quyết được gì và **không** giải quyết được gì.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Process ──► 3. Thread ──► 4. Lập lịch, context switch
                                                        │
 8. Virtual thread ◄── 7. I/O và chờ ◄── 6. Bộ nhớ ảo ◄── 5. Stack và heap
       │
       ▼
 9. Tài nguyên khác ──► 10. Luyện tập ──► 11. Áp dụng TicketHub
                                                   │
             14. Ôn tập ◄── 13. Phỏng vấn ◄── 12. Sai lầm hay gặp
```

---

## 1. Bài toán: "code chạy từ trên xuống dưới" là chưa đủ

### 1.1. Tình huống

20:00:00 tối 01/03/2027, **Rock Night** mở bán. Ở mốc M0, TicketHub còn là CLI một người dùng. Nhưng story CONC-01 yêu cầu bạn mô phỏng điều sẽ xảy ra ở bản web: **100 người cùng bấm "giữ ghế A1"** trong cùng một giây.

Đây là code giữ ghế thật trong repo (`src/main/java/io/tickethub/domain/Seat.java`):

```java
public void hold() {
  if (status != AVAILABLE) {
    throw new SeatNotAvailableException(code, status);
  }
  status = HELD;
}
```

Test `SeatTest` đã xanh: giữ ghế lần hai thì ném `SeatNotAvailableException`. Vậy 100 người bấm cùng lúc thì sao?

### 1.2. Suy nghĩ "ngây thơ"

> "Lời gọi thứ nhất đặt `status = HELD`. Lời gọi thứ hai thấy `HELD` nên ném lỗi. Chỉ một người thắng."

Suy nghĩ này ngầm giả định **ba điều**:

1. Hai lời gọi chạy **lần lượt**, cái này xong mới tới cái kia.
2. Một lời gọi đã bắt đầu thì chạy **liền một mạch** tới hết, không ai chen vào.
3. Lời gọi sau **chắc chắn nhìn thấy** giá trị mà lời gọi trước vừa ghi.

Cả ba điều đều **sai** khi có nhiều thread. Muốn hiểu vì sao, ta phải xuống một tầng: ai thật sự chạy code của bạn, nó chia CPU và bộ nhớ ra sao. Đó là việc của **hệ điều hành** (operating system, OS).

Bài này trả lời điều 1 và 2 (lập lịch, chia sẻ bộ nhớ). Điều 3 (tính nhìn thấy) để dành cho [G0.15](15-concurrency.md).

### 1.3. Còn một bài toán nữa: chờ

Ở M3, mỗi lệnh giữ ghế sẽ phải hỏi PostgreSQL và Redis qua mạng. Một lệnh gọi mạng có thể lâu gấp **hàng nghìn lần** một phép tính trong RAM. Trong lúc chờ, thread làm gì? Có bao nhiêu thread thì đủ? Phần 7 và 8 trả lời câu này.

---

## 2. Process: một chương trình đang chạy

### 2.1. Ví dụ đời thường: công thức và căn bếp

- **Chương trình** (program) giống **cuốn công thức nấu ăn**: chỉ là chữ trên giấy. File `tickethub.jar` nằm trên ổ đĩa là một chương trình.
- **Process** giống **một căn bếp đang nấu theo công thức đó**: có bếp, có tủ lạnh, có nguyên liệu, có người đang nấu. Bạn gõ `java -jar tickethub.jar` hai lần thì có **hai căn bếp riêng**, nấu cùng một công thức nhưng không dùng chung nồi.

### 2.2. Định nghĩa

**Process** là một chương trình đang chạy, cùng với mọi tài nguyên hệ điều hành cấp cho nó:

| Process có gì | Ví dụ với TicketHub |
|---|---|
| **Không gian địa chỉ** riêng (vùng nhớ chứa code, heap, các stack) | Heap của JVM chứa mọi `Seat`, `Event` |
| Một hoặc nhiều **thread** | Thread `main`, các thread dọn rác của JVM |
| Các **tài nguyên đang mở** (file, socket) | File `data.json` khi chạy lệnh `save` (DOC-03) |
| **Mã process** (PID) và thông tin quản lý | `pid = 20540` trong ví dụ dưới |

Điểm quan trọng nhất là **cách ly**: process này không đọc được bộ nhớ của process khác. Nếu TicketHub bị lỗi và chết, trình duyệt bạn đang mở không bị ảnh hưởng. Muốn hai process nói chuyện với nhau, phải đi đường chính thức: file, pipe, socket mạng. Các cách này gọi chung là **giao tiếp liên process** (inter-process communication, IPC).

### 2.3. Xem process của chính bạn

```java
public class JvmThreads {
  public static void main(String[] args) {
    System.out.println("pid = " + ProcessHandle.current().pid());
    System.out.println("CPU logic = " + Runtime.getRuntime().availableProcessors());
    System.out.println("max heap = " + Runtime.getRuntime().maxMemory() / (1024 * 1024) + " MB");
    Thread.getAllStackTraces().keySet().stream()
        .map(t -> t.getName() + (t.isDaemon() ? " (daemon)" : ""))
        .sorted()
        .forEach(System.out::println);
  }
}
```

Chạy `java JvmThreads.java` trên máy người viết (Windows, JDK 21, 6 CPU logic, 32 GB RAM) cho ra:

```
pid = 20540
CPU logic = 6
max heap = 8160 MB
Attach Listener (daemon)
Common-Cleaner (daemon)
Finalizer (daemon)
Notification Thread (daemon)
Reference Handler (daemon)
Signal Dispatcher (daemon)
main
```

Ba điều đáng để ý:

- Một chương trình "Hello World" đã có **7 thread Java**, không chỉ `main`. JVM tự tạo các thread phục vụ.
- Hệ điều hành còn thấy **nhiều hơn nữa**. Khi đếm bằng Task Manager (hoặc `Get-Process` trong PowerShell) một JVM đang ngủ, người viết thấy khoảng **21 thread** ở cấp hệ điều hành. Số còn lại là thread nội bộ của JVM (bộ dọn rác GC, trình biên dịch JIT...) mà `Thread.getAllStackTraces()` không liệt kê.
- `max heap = 8160 MB` xấp xỉ **1/4 RAM** của máy. Đây là mặc định của JVM khi bạn không đặt `-Xmx` (xem lại ở mục 6.4).

Số liệu trên máy bạn sẽ khác. Hãy tự chạy (bài 2, mục 10).

---

## 3. Thread: người làm việc bên trong process

### 3.1. Ví dụ đời thường: các đầu bếp chung một bếp

Một căn bếp (process) có thể có **nhiều đầu bếp** (thread). Họ:

- **Dùng chung** tủ lạnh, kệ gia vị, nồi niêu (bộ nhớ heap, file đang mở).
- Mỗi người có **cuốn sổ tay riêng** ghi "mình đang làm tới bước nào của món nào" (stack, con trỏ lệnh).

Dùng chung tủ lạnh thì tiện: đầu bếp A để sẵn nước dùng, đầu bếp B lấy dùng ngay, không cần gửi qua bưu điện. Nhưng cũng nguy hiểm: hai người cùng thấy "còn một quả trứng" và cùng định lấy nó. Đây chính là bài toán ghế A1.

### 3.2. Định nghĩa

**Thread** là một **luồng thực thi** độc lập bên trong một process. Hệ điều hành lập lịch cho từng thread, không phải cho từng process.

| | Riêng của mỗi thread | Chung cho mọi thread trong process |
|---|---|---|
| Vị trí lệnh đang chạy (program counter) | ✔ | |
| Thanh ghi CPU | ✔ | |
| **Stack** (biến cục bộ, tham số, khung gọi hàm) | ✔ | |
| **Heap** (mọi đối tượng tạo bằng `new`) | | ✔ |
| Biến `static`, code đã nạp | | ✔ |
| File, socket đang mở | | ✔ |

### 3.3. So sánh process và thread

| | Process | Thread |
|---|---|---|
| Bộ nhớ | Riêng, cách ly bởi hệ điều hành | **Chung heap** với các thread cùng process |
| Chi phí tạo | Đắt: phải dựng không gian địa chỉ mới | Rẻ hơn nhiều, nhưng vẫn là một đối tượng của hệ điều hành |
| Giao tiếp | Qua file, pipe, socket: chậm hơn, an toàn | Qua đối tượng chung trên heap: nhanh, **dễ sai** |
| Một bên gặp lỗi | Process khác không bị ảnh hưởng | Xem ngay dưới đây |

**"Một thread lỗi thì sao?"** Trong Java, một exception không ai bắt chỉ **làm chết thread đó**: JVM in stack trace và các thread khác chạy tiếp. Nhưng có những lỗi kéo **cả process**: `System.exit()` gọi từ bất kỳ thread nào, `OutOfMemoryError` (heap chung, hết là hết cho tất cả), hoặc lỗi trong code native. Và nguy hiểm hơn cả: một thread để lại **dữ liệu chung ở trạng thái dở dang** (ví dụ đã đổi ghế sang `HELD` nhưng chưa kịp tạo `Hold`), các thread khác vẫn chạy tiếp trên dữ liệu hỏng đó.

### 3.4. Trong TicketHub, cái gì bị chia sẻ?

Ở CONC-01, bạn tạo **một** đối tượng `Seat` cho ghế A1, rồi đưa nó cho 100 thread. Đối tượng đó nằm trên heap, nên cả 100 thread cùng đọc và ghi **một trường `status` duy nhất**. Mỗi thread có biến cục bộ riêng, nhưng tất cả các biến đó **trỏ về cùng một đối tượng**.

```
 Stack của thread 1      Stack của thread 2   ...   Stack của thread 100
 ┌───────────────┐       ┌───────────────┐          ┌───────────────┐
 │ seat ─────────┼──┐    │ seat ─────────┼──┐       │ seat ─────────┼──┐
 └───────────────┘  │    └───────────────┘  │       └───────────────┘  │
                    ▼                       ▼                          ▼
 Heap (chung)  ┌─────────────────────────────────────────────────────────┐
               │ Seat { code = A1, status = AVAILABLE }   ← MỘT đối tượng │
               └─────────────────────────────────────────────────────────┘
```

> 💬 **Nói thật:** ở M0, CLI chỉ có một người gõ lệnh và chỉ chạy trên thread `main`, nên `Seat` hiện tại **chưa bao giờ** bị nhiều thread dùng chung. CONC-01 cố tình tạo ra tình huống đó để bạn thấy trước điều sẽ xảy ra ở M3, khi TicketHub thành web server phục vụ nhiều người cùng lúc.

---

## 4. Lập lịch và context switch: thread bị dừng ở đâu cũng được

### 4.1. Ví dụ đời thường: một giáo viên, ba mươi học sinh

Máy người viết có 6 CPU logic, nhưng JVM đã có khoảng 21 thread, và cả máy có hàng nghìn thread của mọi chương trình. Giống một giáo viên phải kèm 30 học sinh: cô không thể ngồi với một em cho tới khi em làm xong bài. Cô đi vòng quanh, mỗi em vài phút, đang giảng dở cũng đứng dậy sang em khác khi hết giờ.

### 4.2. Định nghĩa

**Bộ lập lịch** (scheduler) của hệ điều hành quyết định thread nào được chạy trên lõi CPU nào, trong bao lâu. Các hệ điều hành phổ biến (Windows, Linux, macOS) dùng **lập lịch giành quyền** (preemptive scheduling): mỗi thread được một **lát thời gian** (time slice) ngắn, cỡ mili giây. Hết lát đó, hoặc khi có thread ưu tiên hơn cần chạy, hệ điều hành **giành lại** CPU, dù thread đang ở giữa bất cứ việc gì.

Mỗi thread ở một trong ba trạng thái chính:

```
              được chọn chạy
    ┌───────┐ ──────────────► ┌─────────┐
    │ READY │                 │ RUNNING │
    └───────┘ ◄────────────── └─────────┘
        ▲      hết lát thời gian    │
        │                           │ chờ I/O, chờ khóa, sleep
        │   việc chờ đã xong   ┌─────────┐
        └───────────────────── │ BLOCKED │
                               └─────────┘
```

Java có bảng trạng thái chi tiết hơn trong `Thread.State`: `NEW`, `RUNNABLE` (gộp cả READY và RUNNING), `BLOCKED` (chờ vào `synchronized`), `WAITING` và `TIMED_WAITING` (chờ tín hiệu, `sleep`, `join`...), `TERMINATED`. Bạn sẽ thấy các chữ này khi đọc thread dump ở [G0.15](15-concurrency.md).

### 4.3. Context switch: đổi người làm thì tốn gì?

**Context switch** là việc CPU ngừng chạy thread X để chạy thread Y. Các bước:

1. Lưu trạng thái của X: các thanh ghi, vị trí lệnh đang chạy, con trỏ stack.
2. Bộ lập lịch chọn thread tiếp theo trong hàng READY.
3. Nạp trạng thái đã lưu của Y vào CPU, chạy tiếp Y từ đúng chỗ nó dừng lần trước.

Chi phí trực tiếp thường được ước lượng ở mức **micro giây**. Chi phí gián tiếp còn lớn hơn: dữ liệu của X đang "nóng" trong cache CPU, Y lại cần dữ liệu khác, nên một lúc sau Y chạy chậm vì cache "nguội". Vì vậy **có hàng nghìn thread cùng giành CPU không làm máy nhanh hơn**: CPU mất ngày càng nhiều thời gian cho việc đổi người.

### 4.4. Hệ quả cho ghế A1

Một dòng Java không phải là một bước của CPU. Xem `count++` sau khi biên dịch (`javap -c`, chạy thật):

```
0: aload_0
1: dup
2: getfield      #7     // Field count:I   ← ĐỌC count
5: iconst_1
6: iadd                 //                 ← CỘNG 1
7: putfield      #7     // Field count:I   ← GHI count
```

Ba bước đọc, cộng, ghi. Bộ lập lịch có thể giành CPU **giữa bất kỳ hai bước nào**. Với `Seat.hold()` cũng vậy: "đọc `status`, so với `AVAILABLE`" là một bước, "ghi `HELD`" là một bước khác.

Đây là một lịch chạy có thể xảy ra trên **một lõi CPU**:

| Thời điểm | Thread An | Thread Bình | `status` trên heap |
|---|---|---|---|
| t1 | đọc `status`: AVAILABLE, qua được `if` | | AVAILABLE |
| t2 | ⏸ hết lát thời gian, bị đưa về READY | | AVAILABLE |
| t3 | | đọc `status`: AVAILABLE, qua được `if` | AVAILABLE |
| t4 | | ghi `HELD`, báo "giữ thành công" | HELD |
| t5 | ▶ được chạy tiếp **từ sau `if`** | | HELD |
| t6 | ghi `HELD`, báo "giữ thành công" | | HELD |

Ở t5, An **không kiểm tra lại**: nó đã qua `if` từ t1, giờ chỉ chạy tiếp dòng kế. Kết quả: **hai người cùng được báo giữ thành công**.

Trên máy nhiều lõi còn dễ hơn: An và Bình chạy **thật sự song song** trên hai lõi, không cần ai bị dừng, cả hai cùng đọc `AVAILABLE` trong cùng một khoảnh khắc.

> **Song song (parallelism)** là nhiều việc chạy **cùng một thời điểm** trên nhiều lõi. **Đồng thời (concurrency)** là nhiều việc **cùng đang dở dang**, đan xen nhau, kể cả khi chỉ có một lõi. Race condition xảy ra được ở cả hai trường hợp.

> ✅ **Tự kiểm tra 4:** (a) Máy chỉ có **1 lõi CPU**. Hai thread cùng gọi `seat.hold()` có thể cùng thành công không? (b) Nếu bạn biết chắc thread không bao giờ bị dừng giữa chừng, thì trên máy 8 lõi có còn lỗi không?
> <details><summary>Đáp án</summary>(a) Có. Lập lịch giành quyền có thể dừng An ngay sau khi qua <code>if</code> (bảng trên chạy trên một lõi). (b) Vẫn có. Hai lõi chạy An và Bình cùng lúc, cả hai đọc <code>AVAILABLE</code> trước khi ai kịp ghi. Không cần bị dừng mới sai.</details>

---

## 5. Bộ nhớ của một process Java: stack và heap

### 5.1. Ví dụ đời thường: sổ tay riêng và tủ lạnh chung

Quay lại căn bếp. Mỗi đầu bếp có **sổ tay riêng**: ghi tên món đang làm, bước hiện tại, số thìa đường vừa đong. Làm xong món thì xé trang đó đi. Còn đồ ăn đã nấu thì để trong **tủ lạnh chung**, ai cũng mở được, và chỉ dọn khi chắc chắn không ai cần nữa.

- Sổ tay riêng là **stack**.
- Tủ lạnh chung là **heap**.

### 5.2. Bố cục bộ nhớ của JVM (rút gọn)

```
┌──────────────────────────────────────────────┐
│ Stack của thread main      (riêng)           │
│ Stack của thread 1         (riêng)           │  mỗi thread một cái
│ Stack của thread 2         (riêng)           │
├──────────────────────────────────────────────┤
│ Heap                       (chung)           │  mọi đối tượng tạo bằng new
├──────────────────────────────────────────────┤
│ Metaspace                  (chung)           │  thông tin class, method
├──────────────────────────────────────────────┤
│ Code đã biên dịch JIT, vùng nhớ native...    │
└──────────────────────────────────────────────┘
```

### 5.3. Stack chạy thế nào: từng bước

Mỗi lần gọi hàm, JVM đẩy một **khung** (frame) lên stack của thread đang chạy. Khung chứa tham số, biến cục bộ và chỗ để quay về. Hàm trả về thì khung bị bỏ đi. Đây là một use case dự kiến ở tầng `application` (trích đoạn, tên lớp minh họa):

```java
// trích đoạn minh họa
void holdSeat(EventId id, String text) {        // khung holdSeat
  SeatCode code = SeatCode.parse(text);         // gọi parse → đẩy khung parse
  Event event = events.get(id);                 // biến 'event' là THAM CHIẾU, nằm trên stack
  event.hold(customer, Set.of(code), now, ttl); // đối tượng Event nằm trên heap
}
```

Trạng thái stack của thread đang chạy lệnh `hold A1`:

```
Bước 1: vào holdSeat        Bước 2: gọi SeatCode.parse     Bước 3: parse trả về
┌──────────────────┐        ┌──────────────────┐           ┌──────────────────┐
│ holdSeat         │        │ parse            │ ← đỉnh     │ holdSeat         │
│  id, text="A1"   │        │  text="A1"       │           │  id, text="A1"   │
│  code = ?        │        ├──────────────────┤           │  code ──────────►│──► SeatCode(A,1) trên heap
├──────────────────┤        │ holdSeat         │           ├──────────────────┤
│ main ...         │        │  id, text="A1"   │           │ main ...         │
└──────────────────┘        ├──────────────────┤           └──────────────────┘
                            │ main ...         │
                            └──────────────────┘
```

Bước 3: khung `parse` đã biến mất, nhưng đối tượng `SeatCode` nó tạo ra **vẫn sống trên heap** vì biến `code` còn trỏ tới.

### 5.4. Quy tắc vàng: cái gì an toàn khi nhiều thread chạy?

| Thứ | Nằm ở đâu | Nhiều thread cùng gọi method có bị chia sẻ không? |
|---|---|---|
| Biến cục bộ kiểu nguyên thủy (`int count`) | Stack | **Không.** Mỗi thread có bản riêng |
| Biến cục bộ kiểu tham chiếu (`Seat seat`) | Tham chiếu trên stack | Bản thân biến thì không. Nhưng **đối tượng nó trỏ tới có thể là chung** |
| Trường của đối tượng (`seat.status`) | Heap | **Có**, nếu đối tượng được nhiều thread dùng |
| Trường `static` | Heap (gắn với class) | **Có**, luôn luôn |
| Đối tượng bất biến (`SeatCode`, `Money`) | Heap | Chung, nhưng **an toàn**: không ai sửa được thì không có gì để tranh |

Dòng thứ hai là chỗ hay nhầm nhất. "Biến cục bộ thì an toàn" chỉ đúng với **cái biến**, không đúng với **đối tượng** mà biến đó trỏ tới. Dòng cuối là lý do bài [G0.03](03-value-object-entity.md) khuyên làm value object bất biến: `SeatCode` là `record`, mọi trường đều `final`, nên 100 thread dùng chung một `SeatCode` cũng không sao.

### 5.5. Stack đầy: `StackOverflowError`

Stack của mỗi thread có kích thước giới hạn, đặt bằng `-Xss`. Trên Windows và Linux 64-bit, mặc định là khoảng **1 MB**. Đệ quy quá sâu thì hết chỗ:

```java
public class StackDepth {
  static int depth;

  static void dive() {
    depth++;
    dive();
  }

  public static void main(String[] args) {
    try {
      dive();
    } catch (StackOverflowError e) {
      System.out.println("StackOverflowError ở độ sâu " + depth);
    }
  }
}
```

Kết quả đo trên máy người viết (JDK 21):

| Cờ | Độ sâu khi tràn |
|---|---|
| mặc định | 11.328 |
| `-Xss256k` | 2.383 |
| `-Xss4m` | 100.802 |

Con số không tỉ lệ thuận với `-Xss`, vì kích thước mỗi khung không cố định: cùng một method, khung lúc chạy thông dịch và khung sau khi JIT biên dịch có kích thước khác nhau, và JVM còn chừa một vùng bảo vệ ở cuối stack. Hàm thật có nhiều biến cục bộ hơn `dive()`, nên tràn **sớm hơn nhiều**. Bài học: đừng để độ sâu đệ quy phụ thuộc vào **kích thước dữ liệu** (xem SEAT-09 ở mục 11).

### 5.6. Heap đầy: `OutOfMemoryError` và memory leak

Đối tượng trên heap không bị xóa khi hàm trả về. **Bộ dọn rác** (garbage collector, GC) định kỳ tìm những đối tượng **không còn ai tham chiếu tới** (đi từ các biến trên stack và các trường `static` mà không tới được) rồi thu hồi.

Vì vậy Java vẫn có thể **rò rỉ bộ nhớ** (memory leak): không phải quên `free`, mà là **vô tình giữ tham chiếu**. Ví dụ một `static List<Hold> history` chỉ thêm không bao giờ xóa, hay cái bẫy 7 trong [G0.09](09-heap.md) (mảng của heap giữ tham chiếu thừa). GC không dám thu hồi, heap phình dần, cuối cùng là `OutOfMemoryError`. Lỗi này **chung cho cả process**: thread nào xin bộ nhớ lúc heap đầy thì thread đó nhận lỗi, không nhất thiết là thread gây ra rò rỉ.

> ✅ **Tự kiểm tra 5:** Nhiều thread cùng gọi method dưới đây. Biến nào có thể bị tranh chấp?
> ```java
> class HoldCounter {
>   private int total;                    // (1)
>   static int global;                    // (2)
>   int countHeld(List<Seat> seats) {     // (3) seats
>     int held = 0;                       // (4)
>     for (Seat s : seats) {              // (5) s
>       if (s.status() == SeatStatus.HELD) held++;
>     }
>     total += held;
>     global += held;
>     return held;
>   }
> }
> ```
> <details><summary>Đáp án</summary>(4) <code>held</code> an toàn: biến nguyên thủy cục bộ. (3) và (5): bản thân biến an toàn, nhưng nếu các thread truyền vào <b>cùng một danh sách ghế</b> thì các <code>Seat</code> là chung, và đọc <code>status()</code> trong lúc thread khác đang giữ ghế có thể ra giá trị cũ. (1) <code>total</code> bị tranh chấp nếu các thread dùng chung một <code>HoldCounter</code>. (2) <code>global</code> luôn bị tranh chấp. Cả <code>total += held</code> lẫn <code>global += held</code> đều là đọc–cộng–ghi, có thể mất lượt cộng.</details>

---

## 6. Bộ nhớ ảo: mỗi process tưởng mình có cả cái máy

### 6.1. Bài toán

Hai process TicketHub chạy cùng lúc. Cả hai đều có một đối tượng ở "địa chỉ" `0x0000000621c0c1a8`. Vậy chúng có ghi đè lên nhau không? Và nếu process A cố đọc địa chỉ mà process B đang dùng thì sao?

### 6.2. Ví dụ đời thường: số phòng trên vé và số phòng thật

Một khách sạn nhận đoàn khách. Mỗi đoàn được phát vé ghi "phòng 1, 2, 3...". Đoàn nào cũng có "phòng 1". Lễ tân giữ một **sổ đối chiếu riêng cho từng đoàn**: "phòng 1 của đoàn A là phòng thật 507, phòng 1 của đoàn B là phòng thật 212". Khách chỉ biết số trên vé, không bao giờ biết (và không thể đi tới) phòng thật của đoàn khác.

### 6.3. Định nghĩa và cơ chế

- **Địa chỉ ảo** (virtual address): địa chỉ mà chương trình nhìn thấy. Mỗi process có **không gian địa chỉ ảo riêng**.
- **Trang** (page): bộ nhớ được chia thành các khối bằng nhau, thường **4 KiB** trên x86-64.
- **Bảng trang** (page table): sổ đối chiếu của từng process, ghi "trang ảo số X nằm ở khung RAM thật số Y" (hoặc "chưa có trong RAM").
- **MMU** (memory management unit): mạch trong CPU tự động dịch địa chỉ ảo sang địa chỉ thật ở **mỗi** lần truy cập bộ nhớ. **TLB** là bộ đệm nhỏ trong CPU nhớ các lần dịch gần đây để không phải tra bảng trang mỗi lần.
- **Page fault**: chương trình chạm vào trang ảo chưa có trong RAM. Hệ điều hành chen vào, cấp một khung RAM (hoặc đọc trang đó từ ổ đĩa lên nếu nó từng bị đẩy ra **swap**), cập nhật bảng trang, rồi cho chương trình chạy tiếp như chưa có gì xảy ra.

Từ cơ chế này có ba hệ quả:

1. **Cách ly:** bảng trang của A không có lối nào dẫn tới RAM của B. Đó là lý do process an toàn hơn thread (mục 3.3).
2. **Cấp phát lười:** process có thể **đặt chỗ** rất nhiều địa chỉ ảo, nhưng RAM thật chỉ bị dùng khi trang **được chạm vào lần đầu**.
3. **Swap và thrashing:** khi RAM không đủ, hệ điều hành đẩy bớt trang ra ổ đĩa. Nếu chương trình cứ liên tục cần lại các trang đó, máy gần như đứng vì chờ ổ đĩa. Tình trạng này gọi là **thrashing**.

### 6.4. Đọc con số bộ nhớ của một JVM

Người viết chạy một JVM đang ngủ với `-Xmx8g`, rồi đọc bằng `Get-Process` trong PowerShell:

| Chỉ số | Giá trị đo | Nghĩa |
|---|---|---|
| Virtual | ~14.120 MB | Địa chỉ ảo **đã đặt chỗ**: gồm cả 8 GB heap tối đa, stack của các thread, thư viện... |
| Private (commit) | ~596 MB | Phần hệ điều hành **cam kết** sẽ có RAM hoặc swap cho nó. Phần lớn là heap ban đầu 512 MB |
| Working set | ~34 MB | Phần **thật sự đang nằm trong RAM** |

Heap ban đầu 512 MB đã được commit, nhưng chương trình chưa chạm vào trang nào của nó, nên RAM thật mới dùng 34 MB. Đây chính là cấp phát lười ở mục 6.3.

Điều này cũng sửa một hiểu lầm phổ biến: "mỗi platform thread tốn 1 MB RAM". Chính xác hơn là mỗi thread **đặt chỗ** khoảng 1 MB địa chỉ ảo cho stack, còn RAM thật chỉ dùng theo độ sâu stack thực tế. Giới hạn thật của platform thread nằm ở chỗ khác (mục 8.1).

**Ở M5**, khi TicketHub chạy trong Docker ([G6.01](../gd6-devops/01-docker.md)): JVM hiện đại nhận biết giới hạn bộ nhớ của container và mặc định lấy khoảng 1/4 giới hạn đó làm heap tối đa. Con số đó thường quá ít hoặc quá nhiều so với nhu cầu, nên bạn sẽ đặt `-Xmx` (hoặc `-XX:MaxRAMPercentage`) một cách có chủ đích, và nhớ rằng giới hạn container phải chứa **cả** heap lẫn stack, metaspace, code JIT.

> ✅ **Tự kiểm tra 6:** Một JVM chạy với `-Xmx4g` nhưng Task Manager chỉ báo dùng 120 MB RAM. Có mâu thuẫn không?
> <details><summary>Đáp án</summary>Không. <code>-Xmx4g</code> chỉ là <b>giới hạn trên</b> của heap, JVM đặt chỗ địa chỉ ảo cho nó. RAM thật (working set) chỉ tăng khi chương trình thật sự chạm vào các trang. Ứng dụng nhỏ chưa cần nhiều đối tượng thì working set nhỏ.</details>

---

## 7. I/O: vì sao phần lớn thời gian là "chờ"

### 7.1. Bảng độ trễ

Đây là các con số kinh điển (danh sách "Latency Numbers Every Programmer Should Know" của Jeff Dean và Peter Norvig, bản khoảng năm 2012). Phần cứng mới nhanh hơn ở vài dòng (SSD NVMe ngày nay đọc ngẫu nhiên chỉ vài chục µs), nhưng **tỉ lệ giữa các dòng** vẫn là điều cần nhớ. Cột cuối phóng to: nếu một lần đọc RAM mất 1 giây.

| Thao tác | Thời gian | Nếu đọc RAM = 1 giây |
|---|---|---|
| Đọc cache L1 | 0,5 ns | 0,005 giây |
| Khóa rồi mở một mutex (không tranh chấp) | 25 ns | 0,25 giây |
| Đọc RAM | 100 ns | **1 giây** |
| Đọc ngẫu nhiên 4 KB từ SSD | 150 µs | 25 phút |
| Đọc tuần tự 1 MB từ RAM | 250 µs | ~42 phút |
| Một vòng mạng trong cùng trung tâm dữ liệu | 500 µs | ~1,4 giờ |
| Một lần tìm (seek) trên ổ đĩa quay | 10 ms | ~28 giờ |
| Gói tin California → Hà Lan → California | 150 ms | ~17 ngày |

Một request ở M3 cần 3 truy vấn database (mỗi cái 2 ms qua mạng) và 0,1 ms tính toán. Tổng ~6,1 ms, trong đó **98% là chờ**. Tối ưu vòng lặp tính toán gần như vô nghĩa. Muốn nhanh hơn thì phải **bớt chờ**: gộp truy vấn, thêm index ([G4.05](../gd4-backend/05-index.md)), cache ([G4.10](../gd4-backend/10-caching-redis.md)).

### 7.2. Blocking I/O: bên trong chuyện gì xảy ra?

Khi code của bạn đọc từ socket (ví dụ driver JDBC chờ PostgreSQL trả lời):

1. Thread gọi vào hệ điều hành (một **system call**). CPU chuyển từ chế độ người dùng (user mode) sang chế độ nhân (kernel mode).
2. Dữ liệu chưa về. Hệ điều hành đánh dấu thread là **BLOCKED** và gọi bộ lập lịch chạy thread khác.
3. Card mạng nhận được gói tin, báo cho CPU bằng một **ngắt** (interrupt). Hệ điều hành chép dữ liệu vào bộ đệm, chuyển thread về **READY**.
4. Tới lượt, thread chạy tiếp từ sau lời gọi `read`, như thể lời gọi chỉ "chạy lâu".

Trong lúc BLOCKED, thread **không tốn CPU**. Nhưng nó vẫn chiếm **một chỗ**: một thread của hệ điều hành, một stack. Nếu server dùng mô hình "mỗi request một thread" với pool 200 thread, thì 200 request đang chờ database là **hết thread**, request thứ 201 phải xếp hàng dù CPU đang rảnh.

### 7.3. Tính nhanh bằng định luật Little

**Định luật Little:** số việc đang dở dang = thông lượng × thời gian mỗi việc. Với 200 thread và mỗi request chờ 100 ms:

```
thông lượng tối đa = 200 thread / 0,1 giây = 2.000 request/giây
```

Con số này **không phụ thuộc CPU mạnh hay yếu**. Muốn hơn, chỉ có hai cách: chờ ít hơn, hoặc có nhiều "chỗ chờ" hơn. Cách thứ hai chính là lý do virtual thread ra đời.

---

## 8. Platform thread và virtual thread (Java 21+)

### 8.1. Platform thread: một đổi một

Từ trước Java 21, mỗi `Thread` của Java là một lớp vỏ bọc **một thread của hệ điều hành**. Giờ ta gọi nó là **platform thread**. Mỗi cái:

- đặt chỗ một stack cỡ 1 MB địa chỉ ảo,
- là một đối tượng mà hệ điều hành phải lập lịch, nên càng nhiều thì càng tốn công context switch,
- tạo ra tốn một lời gọi hệ thống, không rẻ.

Người viết đo việc khởi tạo 10.000 thread, mỗi thread ngủ 2 giây (Windows, JDK 21, máy đang có tải khác nên dao động mạnh):

| | Thời gian khởi tạo 10.000 thread | Thời gian tới khi tất cả xong |
|---|---|---|
| Platform thread | 4,6–7,7 giây | 10–37 giây |
| Virtual thread | 0,04–0,12 giây | ~2,1–2,3 giây |

### 8.2. Virtual thread: nhiều đổi ít

**Virtual thread** (JEP 444, chính thức từ Java 21) là thread do **JVM** quản lý, không phải hệ điều hành.

Ví dụ đời thường: nhà hàng có **6 đầu bếp** (thread thật) và **10.000 phiếu gọi món** (virtual thread). Một món đang chờ lò nướng 20 phút thì đầu bếp **gài phiếu lên giá**, cầm phiếu khác làm tiếp. Lò kêu "ting" thì phiếu được gỡ xuống, **đầu bếp nào rảnh** cũng làm tiếp được, vì mọi thứ cần biết đã ghi trên phiếu.

Cơ chế thật:

1. JVM có một nhóm nhỏ platform thread gọi là **carrier thread** (mặc định bằng số CPU logic, chạy trong một `ForkJoinPool`).
2. Virtual thread được **gắn** (mount) lên một carrier để chạy.
3. Khi virtual thread gặp thao tác chặn mà JDK hỗ trợ (`Thread.sleep`, đọc socket, chờ `ReentrantLock`, chờ hàng đợi...), JVM **gỡ** (unmount) nó ra: chép các khung stack của nó vào **heap**, giải phóng carrier cho virtual thread khác.
4. Khi việc chờ xong, virtual thread được xếp hàng lại và gắn lên một carrier bất kỳ để chạy tiếp.

Code vẫn viết theo kiểu **chặn** quen thuộc, dễ đọc, dễ debug. Không cần callback hay lập trình phản ứng (reactive).

```java
try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
  for (int i = 0; i < 10_000; i++) {
    executor.submit(() -> callDatabase());   // mỗi task một virtual thread
  }
} // close() chờ mọi task xong
```

Đừng **gom** virtual thread vào pool. Chúng rẻ đến mức tạo mới cho mỗi task là cách dùng đúng.

### 8.3. Virtual thread giải quyết được gì: đo thật

Chương trình dưới đây chạy 10.000 task "chờ database 100 ms" (giả lập bằng `sleep`), rồi 120 task thuần tính toán.

```java
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class IoBound {
  /** Giả lập một lệnh gọi database mất 100 ms: thread chỉ ngồi chờ. */
  static void fakeDbCall() {
    try {
      Thread.sleep(Duration.ofMillis(100));
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  /** Việc thuần tính toán, vài chục ms trên một lõi. */
  static long cpuWork() {
    long x = 0;
    for (int i = 0; i < 20_000_000; i++) {
      x += i % 7;
    }
    return x;
  }

  static long run(ExecutorService ex, int tasks, Runnable work) {
    long t0 = System.nanoTime();
    try (ex) {
      for (int i = 0; i < tasks; i++) {
        ex.submit(work);
      }
    } // close() chờ mọi task xong
    return (System.nanoTime() - t0) / 1_000_000;
  }

  public static void main(String[] args) {
    int tasks = 10_000;
    System.out.println("I/O: " + tasks + " task, mỗi task chờ 100 ms");
    System.out.println("  200 platform thread (pool cố định): "
        + run(Executors.newFixedThreadPool(200), tasks, IoBound::fakeDbCall) + " ms");
    System.out.println("  virtual thread (mỗi task một thread): "
        + run(Executors.newVirtualThreadPerTaskExecutor(), tasks, IoBound::fakeDbCall) + " ms");

    int cpuTasks = 120;
    int cores = Runtime.getRuntime().availableProcessors();
    Runnable cpu = () -> cpuWork();
    run(Executors.newFixedThreadPool(cores), cpuTasks, cpu); // làm nóng JIT
    System.out.println("CPU: " + cpuTasks + " task tính toán");
    System.out.println("  " + cores + " platform thread: "
        + run(Executors.newFixedThreadPool(cores), cpuTasks, cpu) + " ms");
    System.out.println("  virtual thread: "
        + run(Executors.newVirtualThreadPerTaskExecutor(), cpuTasks, cpu) + " ms");
  }
}
```

Kết quả qua 3 lần chạy trên máy người viết (6 CPU logic):

| Kịch bản | Platform thread | Virtual thread |
|---|---|---|
| 10.000 task chờ 100 ms | 6,7–7,9 giây (pool 200) | **0,2–1,3 giây** |
| 120 task tính toán | 0,85–1,9 giây (pool 6) | 1,1–1,8 giây, **không nhanh hơn** |

Giải thích từng dòng:

- **Pool 200 platform thread:** 10.000 task chia thành 50 đợt, mỗi đợt 100 ms, lý thuyết 5 giây. Đo được 6,7–7,9 giây vì trên Windows `Thread.sleep(100)` thực tế ngủ khoảng 126–129 ms (đo riêng), 50 × 0,13 ≈ 6,5 giây. Đúng với định luật Little ở mục 7.3.
- **Virtual thread:** cả 10.000 task cùng chờ một lúc, nên tổng chỉ hơn 100 ms một chút cộng chi phí tạo và lập lịch. Lần chạy chậm (1,3 giây) rơi vào lúc máy đang bận việc khác.
- **Tính toán:** CPU chỉ có 6 lõi. Có bao nhiêu thread thì vẫn chỉ 6 việc chạy cùng lúc. Virtual thread không đẻ thêm lõi.

### 8.4. Virtual thread **không** giải quyết được gì

1. **Không sửa race condition.** Virtual thread vẫn dùng chung heap. 100 virtual thread gọi `seat.hold()` trên cùng một `Seat` vẫn có thể cùng thành công. Thậm chí tạo được càng nhiều thread thì càng nhiều cách xen kẽ.
2. **Không làm việc tính toán nhanh hơn** (bảng trên).
3. **Không làm tài nguyên khan hiếm nhiều lên.** Database chỉ có, ví dụ, 20 kết nối. Mười nghìn virtual thread cùng đòi kết nối thì 9.980 cái phải chờ. Giới hạn bằng `Semaphore` ([G0.15](15-concurrency.md)) hoặc pool kết nối, đừng giới hạn bằng cách gom thread.
4. **Bị "ghim" (pinning) trong một số trường hợp.** Khi virtual thread không gỡ ra được, nó giữ luôn carrier trong lúc chờ. Ở **JDK 21–23**, chờ bên trong khối `synchronized` gây ra ghim. Người viết đo 60 virtual thread, mỗi cái chờ 100 ms bên trong khóa **riêng** của nó (không tranh chấp gì cả):

   | | JDK 21 | JDK 27 |
   |---|---|---|
   | `synchronized` + `sleep(100)` | 1,2–1,6 giây | ~0,1–0,3 giây |
   | `ReentrantLock` + `sleep(100)` | 0,12–0,19 giây | ~0,1 giây |

   Ở JDK 21, 60 thread bị ghim trên 6 carrier nên chạy thành 10 đợt, khoảng 10 × 0,12 giây. Từ **JDK 24** (JEP 491), `synchronized` không còn ghim trong trường hợp này. TicketHub dùng Java 25 nên không bị, nhưng bạn sẽ gặp lời khuyên "đừng dùng `synchronized` với virtual thread" trên mạng: nó đúng với JDK 21, không còn đúng với JDK 24 trở đi. Vẫn còn vài trường hợp ghim khác (ví dụ khi đang ở trong code native). Trên JDK 21 có thể in ra chỗ bị ghim bằng cờ `-Djdk.tracePinnedThreads=short` (người viết chạy thử, nhận được dòng có `reason:MONITOR`); với JDK mới hơn, dùng sự kiện `jdk.VirtualThreadPinned` của JFR.
5. **`ThreadLocal` trở nên đắt.** Mỗi virtual thread có bản sao riêng. Một triệu virtual thread là một triệu bản sao.

> ✅ **Tự kiểm tra 8:** Đồng nghiệp đề xuất: "CONC-01 bị race condition, chuyển sang virtual thread là hết." Bạn trả lời thế nào?
> <details><summary>Đáp án</summary>Sai. Virtual thread chỉ làm cho việc có <b>nhiều</b> thread trở nên rẻ. Chúng vẫn chạy song song trên nhiều carrier, vẫn dùng chung đối tượng <code>Seat</code> trên heap, nên khe hở giữa "kiểm tra" và "ghi" vẫn còn nguyên. Sửa race condition cần đồng bộ hóa (khóa, CAS), là nội dung của G0.15.</details>

---

## 9. Các tài nguyên khác của process

### 9.1. File descriptor (handle)

Mỗi file, socket đang mở chiếm một **file descriptor** (trên Windows gọi là handle). Hệ điều hành giới hạn số lượng cho mỗi process. Quên đóng thì đến lúc nào đó gặp lỗi `Too many open files` (Linux), thường vào giờ cao điểm. Trong Java, luôn mở bằng `try-with-resources`:

```java
try (var reader = Files.newBufferedReader(Path.of("data.json"))) {
  // đọc dữ liệu (DOC-03)
} // reader.close() được gọi kể cả khi có exception
```

### 9.2. Tín hiệu tắt và tắt êm

Bấm Ctrl+C trong terminal, hoặc `docker stop` ở M5, là hệ điều hành báo process "hãy dừng lại". Trên Linux/macOS đó là các **signal** (`SIGINT` cho Ctrl+C, `SIGTERM` cho `docker stop`); Windows có cơ chế tương đương cho console. JVM xử lý chúng bằng cách chạy các **shutdown hook** rồi mới thoát:

```java
Runtime.getRuntime().addShutdownHook(new Thread(() -> {
  System.out.println("Đang lưu dữ liệu trước khi thoát...");
}));
```

Ở M5, app phải **tắt êm** (graceful shutdown): ngừng nhận request mới, làm nốt request đang dở, rồi mới thoát ([G6.03](../gd6-devops/03-moi-truong-12factor.md)).

---

## 10. Luyện tập

Viết file nháp **ngoài repo** và chạy bằng `java TenFile.java`. Không cần Maven.

### 10.1. Các bài

| Bài | Việc | Ôn lại mục | Kết quả mong đợi để tự đối chiếu |
|---|---|---|---|
| 1 | Trên giấy: với mỗi biến trong Tự kiểm tra 5, ghi "stack" hay "heap", "chung" hay "riêng" | 5.4 | Khớp đáp án Tự kiểm tra 5 |
| 2 | Chạy `JvmThreads` (mục 2.3). Trong khi một JVM đang chạy, xem số thread của nó ở Task Manager (cột Threads) hoặc `ps -o nlwp -p <pid>` trên Linux | 2.3 | Số thread hệ điều hành **lớn hơn** số thread Java in ra |
| 3 | Chạy `StackDepth` với mặc định, `-Xss256k`, `-Xss4m`. Lệnh: `java -Xss256k StackDepth.java` | 5.5 | Độ sâu tăng theo `-Xss` nhưng không tỉ lệ thuận; cỡ vài nghìn tới vài chục nghìn |
| 4 | **Dự đoán trước** rồi mới chạy `IoBound` (mục 8.3): pool 200 thread làm 10.000 task chờ 100 ms mất bao lâu? Virtual thread mất bao lâu? | 7.3, 8.3 | Pool: ≥ 5 giây. Virtual: dưới 1 giây khi máy rảnh |
| 5 | Đổi `IoBound` thành pool **20** thread và **2.000** thread. Ghi lại thời gian | 7.3 | Pool 20: khoảng 50 giây (10.000/20 × 0,1 s). Pool 2.000: khoảng 0,5 giây cộng chi phí tạo thread |
| 6 | Ước lượng: request cần 2 lần gọi Redis (0,5 ms mỗi lần) và 1 truy vấn PostgreSQL (3 ms). Pool 50 thread. Thông lượng tối đa? | 7.1, 7.3 | 50 / 0,004 s = 12.500 request/giây |
| 7 | Chạy `java -Xmx8g` một chương trình chỉ `Thread.sleep(10_000)`. Đọc 3 con số bộ nhớ của process (Task Manager: Commit size và Memory; Linux: `VSZ`, `RSS` trong `ps`) | 6.4 | Bộ nhớ ảo rất lớn, bộ nhớ thật (RSS, working set) chỉ vài chục MB |

### 10.2. Gợi ý và lời giải

<details>
<summary>💡 Gợi ý</summary>

- **Bài 2:** trên Windows, Task Manager → tab Details → chuột phải tiêu đề cột → Select columns → Threads. Hoặc PowerShell: `(Get-Process -Id <pid>).Threads.Count`. Thêm `Thread.sleep(30_000)` vào cuối `main` để có thời gian xem.
- **Bài 5:** pool 2.000 thread tức là mỗi thread chỉ làm 5 task. Đừng quên chi phí tạo 2.000 platform thread (mục 8.1).
- **Bài 6:** thời gian mỗi request = 0,5 + 0,5 + 3 = 4 ms (bỏ qua tính toán).

</details>

<details>
<summary>🔑 Lời giải và giải thích</summary>

- **Bài 3:** người viết đo được 11.328 / 2.383 / 100.802. Không tỉ lệ vì kích thước khung thay đổi trong lúc chạy: lúc đầu `dive()` chạy thông dịch, sau đó được JIT biên dịch, hai loại khung có kích thước khác nhau, và một phần cố định của stack bị JVM giữ làm vùng bảo vệ. Điều cần nhớ không phải con số chính xác, mà là **cỡ** của nó: vài nghìn tới vài chục nghìn tầng, phụ thuộc cấu hình.
- **Bài 4:** pool 200 thread: 10.000 / 200 = 50 đợt × 100 ms = 5 giây lý thuyết; thực tế dài hơn vì `sleep` trên Windows hay ngủ quá giờ một chút. Virtual thread: tất cả chờ cùng lúc, hơn 100 ms một chút.
- **Bài 5:** thời gian ≈ (số task / số thread) × thời gian chờ. Tăng số platform thread lên nghìn thì nhanh hơn, nhưng tạo và lập lịch hàng nghìn thread hệ điều hành bắt đầu tốn kém (mục 8.1). Đó là chỗ virtual thread thắng: được số lượng lớn mà không trả giá đó.
- **Bài 6:** 12.500 request/giây là **trần do số thread**. Nếu PostgreSQL chỉ cho 20 kết nối, trần thật là 20 / 0,003 ≈ 6.666 truy vấn/giây, tức khoảng 6.666 request/giây. Luôn tìm "cổ chai" hẹp nhất.
- **Bài 7:** giống bảng ở mục 6.4: địa chỉ ảo vài GB tới hơn chục GB, commit cỡ heap ban đầu, RAM thật vài chục MB.

</details>

---

## 11. Áp dụng vào TicketHub

### 11.1. CONC-01: những gì bài này giúp bạn quyết định

Nhắc lại [CONC-01](../../TicketHub-M0-Backlog.md): mô phỏng 100 thread cùng giữ ghế `A1`, dùng `ExecutorService` (thử cả `Executors.newVirtualThreadPerTaskExecutor()`) và `CountDownLatch` để mọi thread xuất phát cùng lúc; bản chưa xử lý phải cho thấy **hơn 1** lần giữ thành công.

Cách viết harness (bộ khung chạy thử) nằm ở [G0.15](15-concurrency.md). Ở đây là các quyết định thuộc về hệ điều hành:

**Quyết định 1: vì sao cần nhiều thread hơn số lõi?** Máy 6 lõi chỉ chạy được 6 thread cùng lúc. Nhưng ta không cần 100 thread *cùng chạy*, ta cần 100 thread *cùng đang dở* để bộ lập lịch có nhiều cơ hội dừng một thread ngay giữa `if` và phép gán (mục 4.4). Nhiều thread hơn thì nhiều cách xen kẽ hơn.

**Quyết định 2: platform hay virtual thread?** Backlog yêu cầu thử cả hai. Hãy dự đoán trước khi chạy: virtual thread chạy trên 6 carrier, và `Seat.hold()` không có thao tác chặn nào, nên một virtual thread đã chạy là chạy liền tới hết (trừ khi carrier của nó bị hệ điều hành dừng). Vậy độ song song thật sự chỉ là 6. Platform thread thì cả 100 cái cùng tranh lõi với bộ lập lịch của hệ điều hành. Ghi lại dự đoán và kết quả vào `docs/notes/race-condition.md`.

**Quyết định 3: chuẩn bị tinh thần rằng lỗi rất hiếm.** Khe hở giữa đọc `status` và ghi `HELD` chỉ cỡ nano giây. Trong khi đó, đánh thức một thread đang chờ mất cỡ micro giây (ở [G0.15](15-concurrency.md) bạn sẽ thấy số đo: bốn thread "cùng xuất phát" bằng `CountDownLatch` thực ra lệch nhau hàng chục tới hàng trăm micro giây, tức gấp hàng nghìn lần khe hở). Người viết chạy đúng logic của `Seat.hold()` với 100 thread, tổng cộng hơn 16.000 vòng (cả platform lẫn virtual thread): chỉ **3 vòng** cho ra 2 người cùng thắng. Đừng kết luận "code đúng" sau vài lần chạy. Rủi ro này đã được ghi trong mục 8 của backlog ("Không tái hiện được race condition"), cùng cách giảm: chạy lặp nhiều lần, và nới rộng khe hở trong một **bản sao dùng để thử**.

**Quyết định 4: đặt dữ liệu ở đâu?** Tạo **một** `Seat` dùng chung trước khi khởi động các thread. Nếu mỗi thread tự `new Seat(...)`, mỗi thread có ghế riêng trên heap, không ai tranh với ai, và bạn sẽ không bao giờ thấy lỗi (mục 5.4).

### 11.2. Các story khác

| Story / mốc | Liên quan tới bài này | Việc cần nhớ |
|---|---|---|
| SEAT-09 tìm đường | Stack (mục 5.5) | Dùng BFS với `ArrayDeque` (hàng đợi nằm trên heap), đừng DFS đệ quy theo kích thước sân. Sân nhập từ file nên kích thước do người dùng quyết định |
| SEAT-03 `expireHolds` | Heap và GC (mục 5.6) | `poll` xong gán `null` để GC thu hồi `Hold` (bẫy 7 trong [G0.09](09-heap.md)) |
| DOC-03 lưu/tải JSON | File descriptor (mục 9.1) | Mở file bằng `try-with-resources` |
| M3 web server | I/O (mục 7), virtual thread (mục 8) | Bật virtual thread cho web server, giới hạn truy cập database bằng pool kết nối |
| M5 Docker | Bộ nhớ ảo (mục 6.4), tắt êm (mục 9.2) | Đặt `-Xmx` hoặc `MaxRAMPercentage` có chủ đích; xử lý `SIGTERM` |

### 11.3. Ghi chú cho `docs/notes/race-condition.md` (CONC-01)

Phần hệ điều hành của ghi chú nên trả lời được:

```markdown
## Vì sao xảy ra (góc nhìn hệ điều hành)
- 100 thread dùng chung MỘT đối tượng Seat trên heap; trường status là chung.
- Bộ lập lịch có thể dừng một thread giữa "đọc status" và "ghi HELD";
  trên máy nhiều lõi, hai thread còn chạy song song thật sự.
- Lỗi hiếm vì khe hở chỉ cỡ ns, còn các thread thức dậy lệch nhau hàng chục đến hàng trăm µs.
## Số liệu đo trên máy tôi (CPU, hệ điều hành, JDK)
- Platform thread: ... vòng / ... vòng có > 1 người thắng
- Virtual thread:  ... vòng / ... vòng có > 1 người thắng
```

---

## 12. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Nghĩ một dòng Java là một bước không thể chia cắt | `count++` là 3 bước bytecode; bộ lập lịch dừng được giữa các bước (mục 4.4) | Coi mọi đoạn đọc rồi ghi dữ liệu chung là có thể bị chen ngang |
| "Biến cục bộ thì an toàn" áp dụng cho cả đối tượng nó trỏ tới | Biến thì riêng, đối tượng trên heap có thể chung (mục 5.4) | Hỏi: đối tượng này có thread nào khác đang giữ tham chiếu không? |
| Tin "chạy 5 lần không lỗi là không có race" | Khe hở cỡ ns, lỗi có thể chỉ vài lần trên hàng chục nghìn lần chạy (mục 11.1) | Chạy lặp hàng trăm, hàng nghìn lần; suy luận bằng lịch xen kẽ |
| Nghĩ virtual thread sửa được race condition hoặc làm tính toán nhanh hơn | Vẫn chung heap; CPU vẫn chỉ có N lõi (mục 8.4) | Virtual thread cho việc **chờ I/O**; race condition sửa bằng đồng bộ hóa |
| Gom virtual thread vào pool cố định | Mất ưu điểm "rẻ, tạo theo task" | `newVirtualThreadPerTaskExecutor()`; giới hạn tài nguyên bằng `Semaphore` |
| Tăng pool lên hàng nghìn platform thread cho chắc | Tạo và context switch tốn kém, đo ở mục 8.1 | Đo trước; với việc chờ I/O nhiều, dùng virtual thread |
| Đệ quy sâu theo kích thước dữ liệu | Stack mỗi thread cỡ 1 MB, tràn ở vài nghìn tới vài chục nghìn tầng | Vòng lặp với `ArrayDeque` trên heap |
| `static` collection chỉ thêm không xóa | GC không thu hồi được, heap phình dần | Xóa khi xong việc, hoặc giới hạn kích thước |
| Đọc "Virtual memory 14 GB" và hoảng | Đó là địa chỉ đặt chỗ, không phải RAM thật (mục 6.4) | Nhìn working set / RSS |
| Mở file, socket mà không đóng | Hết file descriptor | `try-with-resources` |

---

## 13. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Process và thread khác nhau thế nào? Khi nào dùng nhiều process thay vì nhiều thread?</summary>

Process có không gian địa chỉ riêng do hệ điều hành cách ly; thread là luồng thực thi bên trong process, dùng chung heap, code và tài nguyên mở, nhưng có stack, thanh ghi và con trỏ lệnh riêng. Thread giao tiếp nhanh qua bộ nhớ chung nhưng dễ dính race condition, và lỗi nghiêm trọng (hết heap, crash native) kéo cả process. Dùng nhiều process khi cần **cách ly lỗi** hoặc **bảo mật** (trình duyệt tách mỗi tab một process), hoặc khi mở rộng ra nhiều máy (mỗi instance TicketHub ở M8 là một process riêng).

</details>

<details>
<summary><b>Q2.</b> Context switch là gì, tốn những gì?</summary>

Là việc CPU dừng một thread để chạy thread khác: lưu thanh ghi, con trỏ lệnh, con trỏ stack của thread cũ; bộ lập lịch chọn thread mới; nạp trạng thái của nó. Chi phí trực tiếp cỡ micro giây; chi phí gián tiếp là cache và TLB bị "nguội". Đổi giữa hai process còn có thể phải đổi bảng trang. Quá nhiều thread tranh CPU làm tăng context switch và giảm thông lượng.

</details>

<details>
<summary><b>Q3.</b> Stack và heap khác nhau thế nào? Lỗi điển hình của mỗi loại?</summary>

Stack: mỗi thread một cái, chứa khung gọi hàm (tham số, biến cục bộ), cấp và thu hồi tự động theo lời gọi hàm, kích thước nhỏ (`-Xss`). Lỗi: `StackOverflowError` khi đệ quy quá sâu. Heap: chung cho cả process, chứa mọi đối tượng, GC thu hồi đối tượng không còn tham chiếu, kích thước lớn (`-Xmx`). Lỗi: `OutOfMemoryError`, thường do giữ tham chiếu thừa (memory leak). Về đa luồng: dữ liệu trên stack là riêng, dữ liệu trên heap có thể bị chia sẻ.

</details>

<details>
<summary><b>Q4.</b> Bộ nhớ ảo để làm gì?</summary>

Cho mỗi process một không gian địa chỉ riêng, liền mạch, được MMU dịch sang RAM thật theo từng trang (thường 4 KiB) qua bảng trang. Lợi ích: cách ly giữa các process, cấp phát lười (chỉ tốn RAM khi chạm vào trang), cho phép dùng nhiều hơn RAM thật nhờ swap, chia sẻ trang chung (thư viện). Cái giá: dịch địa chỉ (giảm nhờ TLB), page fault, và thrashing khi thiếu RAM.

</details>

<details>
<summary><b>Q5.</b> Virtual thread là gì? Khi nào không nên dùng?</summary>

Thread do JVM quản lý, nhiều virtual thread chạy trên một nhóm nhỏ carrier thread. Khi gặp thao tác chặn, virtual thread được gỡ khỏi carrier, stack của nó được chép lên heap, carrier làm việc khác. Hợp với tải nhiều I/O, nhiều việc chờ đồng thời, giữ được kiểu code chặn dễ đọc. Không giúp gì cho việc nặng CPU; không sửa race condition; tài nguyên khan hiếm vẫn phải giới hạn bằng semaphore hoặc pool kết nối; trên JDK 21–23, chờ trong `synchronized` gây ghim carrier (JDK 24 trở đi đã sửa trường hợp phổ biến này).

</details>

<details>
<summary><b>Q6.</b> Chuyện gì xảy ra khi một thread gọi <code>read()</code> trên socket chưa có dữ liệu?</summary>

Thread vào kernel qua system call; kernel thấy chưa có dữ liệu nên đánh dấu thread BLOCKED và lập lịch thread khác; khi gói tin tới, card mạng gây ngắt, kernel chép dữ liệu vào bộ đệm, chuyển thread về READY; tới lượt, thread chạy tiếp và `read()` trả về. Thread bị chặn không tốn CPU nhưng giữ một thread hệ điều hành và stack. Với virtual thread, JDK thay thao tác chặn đó bằng cơ chế không chặn bên dưới và chỉ "đỗ" virtual thread lại, carrier không bị chặn.

</details>

---

## 14. Ôn tập

### 14.1. Tóm tắt (đọc lại sau 1 ngày)

- **Process** = chương trình đang chạy, có không gian địa chỉ riêng, cách ly. **Thread** = luồng thực thi trong process: stack riêng, **heap chung**.
- Bộ lập lịch **giành quyền**: thread có thể bị dừng giữa hai bước bất kỳ, kể cả giữa `if` và phép gán. Máy nhiều lõi còn chạy song song thật.
- Stack: khung gọi hàm, riêng, nhỏ, tràn thành `StackOverflowError`. Heap: đối tượng, chung, GC dọn, đầy thành `OutOfMemoryError`.
- Biến cục bộ riêng, nhưng **đối tượng nó trỏ tới có thể chung**. Đối tượng bất biến thì chung cũng an toàn.
- Bộ nhớ ảo: mỗi process có bảng trang riêng; "virtual" lớn không có nghĩa là tốn RAM.
- I/O chậm hơn RAM hàng nghìn tới hàng triệu lần; thread chờ I/O không tốn CPU nhưng chiếm chỗ. Thông lượng ≤ số thread / thời gian chờ.
- Virtual thread: rẻ, hợp với chờ I/O. **Không** sửa race condition, **không** tăng tốc tính toán.

### 14.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Thread trong cùng process chung gì, riêng gì? | Chung heap, code, file mở; riêng stack, thanh ghi, con trỏ lệnh |
| `count++` gồm mấy bước bytecode chính? | 3: `getfield`, `iadd`, `putfield` (đọc, cộng, ghi) |
| Lập lịch giành quyền nghĩa là gì? | Hệ điều hành dừng thread bất cứ lúc nào khi hết lát thời gian |
| Kích thước stack mặc định trên 64-bit? | Khoảng 1 MB, chỉnh bằng `-Xss` |
| Heap tối đa mặc định của JVM? | Khoảng 1/4 RAM (hoặc 1/4 giới hạn container) |
| Page fault là gì? | Truy cập trang ảo chưa có trong RAM; hệ điều hành nạp rồi cho chạy tiếp |
| Định luật Little áp vào pool thread? | Thông lượng tối đa = số thread / thời gian mỗi request |
| Virtual thread bị "ghim" là gì? | Không gỡ được khỏi carrier khi chờ, nên chiếm luôn carrier |
| Từ JDK nào `synchronized` hết ghim virtual thread? | JDK 24 (JEP 491) |

### 14.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người chưa học lập trình: **"Vì sao hai người bấm giữ cùng một ghế ở hai máy khác nhau mà máy chủ lại có thể báo cả hai là thành công?"** Nếu bạn nói được ý "các đầu bếp dùng chung tủ lạnh" và "cô giáo đứng dậy sang em khác giữa chừng", bạn đã hiểu phần cốt lõi.

## Đọc thêm

- *Operating Systems: Three Easy Pieces* (Arpaci-Dusseau, miễn phí tại ostep.org): các chương "The Abstraction: The Process", "Scheduling: Introduction", "The Abstraction: Address Spaces", "Paging: Introduction", "Concurrency: An Introduction".
- JEP 444 "Virtual Threads" và JEP 491 "Synchronize Virtual Threads without Pinning" (openjdk.org/jeps): đọc phần Motivation để hiểu vì sao virtual thread ra đời.
- "Latency Numbers Every Programmer Should Know" (Jeff Dean, Peter Norvig): bảng ở mục 7.1.
- *Java Concurrency in Practice* (Goetz và cộng sự), chương 1 "Introduction": lợi ích và rủi ro của thread.
- Bài tiếp theo: [G0.15 Concurrency](15-concurrency.md).
