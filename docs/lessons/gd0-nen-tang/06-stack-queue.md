# G0.06 — Stack và Queue

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (Sprint 3–4) |
| **Thời lượng** | Đọc 60 phút · Luyện tập 1,5–2 giờ · Áp dụng SEAT-07 / SEAT-08: mỗi story 1 buổi |
| **Cần biết trước** | [G0.04 Big-O](04-big-o.md) (O(1) khấu hao) · [G0.05 Mảng](05-mang-danh-sach.md) (mảng, `ArrayList`, danh sách liên kết) · `Set` trong [G0.01](01-java-hien-dai.md) |
| **Dùng cho** | **SEAT-07** hàng chờ (queue + set) · **SEAT-08** hoàn tác (stack + Command) · SEAT-09 BFS · M6 message queue |
| **Roadmap** | GĐ0 — Cấu trúc dữ liệu: stack, queue |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Nhận ra một bài toán cần **LIFO** (vào sau ra trước) hay **FIFO** (vào trước ra trước), và giải thích bằng ví dụ TicketHub.
2. **Mô phỏng từng bước** hàng đợi trên **mảng vòng** (circular buffer), kể cả lúc chỉ số quay vòng và lúc giãn mảng.
3. Chọn đúng API của `Deque`/`ArrayDeque` (`push`/`pop` khác `offer`/`poll` thế nào, cái nào trả `null`, cái nào ném lỗi), và giải thích vì sao **không dùng** `Stack` và `LinkedList`.
4. Giải các bài kinh điển: kiểm tra ngoặc cân bằng, hàng đợi từ hai stack (có phân tích khấu hao).
5. **Thiết kế** hàng chờ SEAT-07: FIFO + `Set` chống trùng, giữ hai cấu trúc luôn đồng bộ, xử lý khi số ghế trả lại không đủ cho người đầu hàng.
6. **Thiết kế** hoàn tác SEAT-08 bằng **Command pattern** và stack giới hạn 50 thao tác.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Stack ──► 3. Queue ──► 4. Cài đặt bằng mảng (mảng vòng)
                                                   │
 7. Stack có giới hạn ◄── 6. Bài kinh điển ◄── 5. Java: Deque, ArrayDeque
     │
     ▼
 8. Command pattern ──► 9. Luyện tập ──► 10. Áp dụng SEAT-07, SEAT-08
                                                   │
              13. Ôn tập ◄── 12. Phỏng vấn ◄── 11. Sai lầm hay gặp
```

---

## 1. Bài toán: hai tình huống ở Rock Night

### 1.1. Hết vé, có người trả lại (SEAT-07)

Rock Night bán hết 200 ghế lúc 20:07. Ba khách vẫn muốn mua nên vào hàng chờ theo thứ tự:

```
20:08  Lan    waitlist join E1 --user lan  --count 2
20:09  Minh   waitlist join E1 --user minh --count 1
20:11  Hoa    waitlist join E1 --user hoa  --count 2
```

20:15, một khách hủy booking 2 ghế. Ai được tự động giữ 2 ghế đó? Theo [bảng thuật ngữ](../../glossary.md), hàng chờ phục vụ **đến trước, phục vụ trước**: phải là Lan.

Cách ngây thơ: `List<WaitlistEntry>` rồi `list.remove(0)` để lấy người đầu. Ở [G0.05](05-mang-danh-sach.md) bạn đã đo: `ArrayList.remove(0)` dời toàn bộ phần còn lại, O(n) mỗi lần. Với hàng chờ vài nghìn người trong một đợt flash sale, mỗi lần có ghế trả lại là một lần dời vài nghìn phần tử.

Và một vấn đề nữa: Lan sốt ruột gõ `waitlist join` thêm lần nữa. Nếu không chặn, Lan chiếm hai chỗ trong hàng. Kiểm tra bằng `list.contains(...)` lại là O(n).

### 1.2. Giữ nhầm ghế (SEAT-08)

Minh gõ `seat hold E1 C7 C8` rồi nhận ra định giữ `D7 D8`. Minh gõ `undo`. Hệ thống phải hoàn tác **thao tác gần nhất**, không phải thao tác đầu tiên Minh làm trong phiên.

Hai tình huống, hai thứ tự ngược nhau:

| Tình huống | Ai được xử lý trước? | Tên gọi |
|---|---|---|
| Hàng chờ mua vé | Người **đến sớm nhất** | **FIFO**, queue |
| Hoàn tác | Thao tác **làm gần nhất** | **LIFO**, stack |

Cả hai đều chỉ cần thêm và lấy ở **đầu mút**, không bao giờ cần phần tử ở giữa. Nhờ hạn chế đó mà mọi thao tác đều làm được trong O(1).

---

## 2. Stack: vào sau, ra trước (LIFO)

### 2.1. Trực giác: chồng đĩa

Ở bếp nhà hàng, đĩa rửa xong được **đặt lên trên cùng**. Người phục vụ cũng **lấy đĩa trên cùng**. Cái đĩa đặt vào sau cùng được dùng đầu tiên. Muốn lấy cái đĩa dưới đáy, phải nhấc hết đĩa bên trên ra.

### 2.2. Định nghĩa và thao tác

**Stack** (ngăn xếp) là một dãy phần tử chỉ cho thêm và lấy ở **một đầu**, gọi là **đỉnh** (top).

| Thao tác | Ý nghĩa | Big-O |
|---|---|---|
| `push(x)` | Đặt x lên đỉnh | O(1) |
| `pop()` | Lấy và bỏ phần tử ở đỉnh | O(1) |
| `peek()` | Xem đỉnh, không lấy ra | O(1) |
| `isEmpty()` | Có rỗng không | O(1) |

Mô phỏng `push 1`, `push 2`, `push 3`, rồi `pop` ba lần:

```
push 1     push 2     push 3     pop → 3    pop → 2    pop → 1
                      │ 3 │ ←đỉnh
           │ 2 │      │ 2 │      │ 2 │
│ 1 │      │ 1 │      │ 1 │      │ 1 │      │ 1 │      (rỗng)
└───┘      └───┘      └───┘      └───┘      └───┘
```

Thứ tự ra (3, 2, 1) **ngược** với thứ tự vào. Đó là tính chất quan trọng nhất của stack: nó **đảo ngược**.

### 2.3. Stack ở khắp nơi

- **Hoàn tác (Ctrl+Z)** và nút **Back** của trình duyệt: hành động gần nhất được đảo trước.
- **Kiểm tra ngoặc** trong code, JSON, biểu thức: ngoặc mở gần nhất phải được đóng trước (mục 6.1).
- **Duyệt theo chiều sâu** (DFS, [G0.11](11-graph.md)): đi sâu nhất có thể, rồi quay lui về ngã rẽ gần nhất.
- **Ngăn xếp lời gọi** (call stack) của chính chương trình Java.

### 2.4. Bạn đã gặp stack mỗi ngày: stack trace

Khi `Seat.hold()` ném lỗi, Java in ra một **stack trace**. Giả sử `main` gọi một lệnh CLI, lệnh đó gọi `Event.hold`, rồi `Event.hold` gọi `Seat.hold`:

```
io.tickethub.domain.error.SeatNotAvailableException: Ghế A1 không còn trống (trạng thái: HELD)
    at io.tickethub.domain.Seat.hold(Seat.java:...)          ← đỉnh: lời gọi gần nhất
    at io.tickethub.domain.Event.hold(Event.java:...)
    at io.tickethub.cli.SeatHoldCommand.call(...)
    at ...
    at io.tickethub.TicketHubApp.main(TicketHubApp.java:...)  ← đáy: lời gọi đầu tiên
```

Mỗi lần gọi method, JVM `push` một khung (frame) lên ngăn xếp lời gọi; method trả về thì `pop`. Stack trace chính là **ảnh chụp ngăn xếp đó** lúc lỗi xảy ra, đọc từ đỉnh xuống. Vì vậy dòng đầu tiên luôn là chỗ lỗi thật sự xảy ra, còn dòng cuối là điểm bắt đầu chương trình. (Các dòng `Seat.java:...` ở trên là minh họa; số dòng thật phụ thuộc code của bạn.)

---

## 3. Queue: vào trước, ra trước (FIFO)

### 3.1. Trực giác: hàng chờ mua vé

Người đến xếp **cuối hàng**. Quầy vé phục vụ người **đầu hàng**. Không ai được chen ngang. Người đến trước được phục vụ trước.

### 3.2. Định nghĩa và thao tác

**Queue** (hàng đợi) thêm ở **một đầu** (cuối, *tail*) và lấy ở **đầu kia** (đầu, *head*).

| Thao tác | Ý nghĩa | Big-O |
|---|---|---|
| `offer(x)` | x vào cuối hàng | O(1) |
| `poll()` | Lấy và bỏ người đầu hàng | O(1) |
| `peek()` | Xem ai đứng đầu, không lấy ra | O(1) |

Mô phỏng hàng chờ ở mục 1.1:

```
offer Lan       đầu → [Lan]                ← cuối
offer Minh      đầu → [Lan, Minh]          ← cuối
offer Hoa       đầu → [Lan, Minh, Hoa]     ← cuối
poll → Lan      đầu → [Minh, Hoa]          ← cuối
offer Tú        đầu → [Minh, Hoa, Tú]      ← cuối
```

Thứ tự ra **giữ nguyên** thứ tự vào. Queue **bảo toàn**, stack **đảo ngược**.

### 3.3. Queue ở khắp nơi

- **Hàng chờ** (SEAT-07), hàng đợi in, hàng đợi xử lý đơn hàng.
- **Duyệt theo chiều rộng** (BFS, [G0.11](11-graph.md)): thăm các điểm gần trước, xa sau. SEAT-09 tìm đường ngắn nhất tới ghế dựa vào đúng tính chất FIFO này.
- **Message queue** ([G4.11](../gd4-backend/11-message-queue.md), mốc M6): gửi email xác nhận vé qua RabbitMQ hoặc Kafka. Cùng ý tưởng, nhưng hàng đợi nằm trên máy khác và sống sót khi app khởi động lại.

> ✅ **Tự kiểm tra 3:** `push` 1, 2, 3 vào stack, `pop` một lần, `push` 4, rồi `pop` hết. Thứ tự lấy ra? Làm y hệt với queue (`offer`/`poll`) thì sao?
> <details><summary>Đáp án</summary>Stack: 3, rồi 4, 2, 1. Queue: 1, rồi 2, 3, 4.</details>

---

## 4. Cài đặt bên trong: stack thì dễ, queue cần một mẹo

### 4.1. Stack trên mảng: chỉ cần một chỉ số

Dùng một mảng và một biến `top` (số phần tử). `push` ghi vào `a[top]` rồi tăng `top`; `pop` giảm `top` rồi đọc `a[top]`. Mọi việc xảy ra ở **cuối mảng**, không phải dời ai, nên O(1). Khi đầy thì giãn mảng như `ArrayList`, nên `push` là O(1) **khấu hao** ([G0.04](04-big-o.md), mục 8).

Thực ra một `ArrayList` dùng `add` và `remove(size() - 1)` đã là một stack đúng nghĩa.

### 4.2. Queue trên mảng: cách ngây thơ bị hỏng thế nào

**Thử 1: lấy ở đầu mảng rồi dời.** Đó là `ArrayList.remove(0)`, O(n) mỗi lần. Loại.

**Thử 2: không dời, chỉ tăng chỉ số `head`.** `poll` trả `a[head]` rồi `head++`. Giờ `poll` là O(1). Nhưng:

```
capacity 4:  offer A, B, C, D    [A, B, C, D]   head=0
             poll, poll           [_, _, C, D]   head=2
             offer E              ✗ hết chỗ ở cuối, trong khi đầu mảng có 2 ô trống
```

Các ô ở đầu bị bỏ phí mãi mãi. Hàng chờ chạy cả buổi tối sẽ "trôi" về phía cuối và đòi giãn mảng liên tục, dù số người thật sự trong hàng chỉ vài người.

### 4.3. Giải pháp: mảng vòng (circular buffer)

Ý tưởng: coi mảng như **vòng tròn**. Đi quá ô cuối thì quay về ô 0. Chỉ cần nhớ `head` (vị trí người đầu hàng) và `size` (số người):

```
vị trí người đầu hàng:   head
vị trí ô trống để offer: (head + size) % capacity
sau khi poll:            head = (head + 1) % capacity
```

Phép `%` (chia lấy dư) là thứ tạo ra "vòng tròn": với capacity 4, `(2 + 3) % 4 = 1`.

### 4.4. Mô phỏng từng bước (đã chạy kiểm chứng)

Hàng đợi capacity 4, chính là lời giải Bài 2 ở mục 9:

```
Thao tác      Mảng bên trong              head  size   Ghi chú
───────────   ─────────────────────────   ────  ────   ──────────────────────────────
offer A,B,C   [A,    B,    C,    null]     0     3
poll → A      [null, B,    C,    null]     1     2     gán null ô cũ (không giữ tham chiếu)
poll → B      [null, null, C,    null]     2     1
offer D       [null, null, C,    D   ]     2     2     ô (2+1)%4 = 3
offer E       [E,    null, C,    D   ]     2     3     ô (2+2)%4 = 0  ← QUAY VÒNG
offer F       [E,    F,    C,    D   ]     2     4     ô (2+3)%4 = 1, mảng đầy
offer G       [C, D, E, F, G, null, null, null]  0  5   đầy → giãn ×2, chép THEO THỨ TỰ HÀNG
poll hết      ra lần lượt C, D, E, F, G
```

Hai điểm tinh tế:

- **Khi giãn, không chép nguyên xi.** Nếu chép `[E, F, C, D]` sang mảng mới y nguyên vị trí, thứ tự vòng bị vỡ. Phải chép **theo thứ tự hàng**, bắt đầu từ `head`: C, D, E, F, rồi đặt `head = 0`.
- **Mọi thao tác đều O(1)** (offer là O(1) khấu hao vì thỉnh thoảng giãn). Không dời phần tử, không bỏ phí ô.

### 4.5. Queue trên danh sách liên kết

Cách khác: danh sách liên kết với hai con trỏ `head` và `tail`. `offer` gắn nút mới sau `tail`, `poll` bỏ nút `head`. Cũng O(1), không bao giờ "đầy". Nhưng mỗi phần tử tốn một đối tượng nút (khoảng 24 byte, [G0.05](05-mang-danh-sach.md)) và dữ liệu nằm rải rác, chậm hơn mảng vòng. Đây chính là `LinkedList` của Java.

---

## 5. Trong Java: dùng `Deque`, cụ thể là `ArrayDeque`

### 5.1. `Deque`: một interface cho cả stack lẫn queue

**`Deque`** (đọc là "deck", viết tắt của *double-ended queue*) là hàng đợi **hai đầu**: thêm, lấy, xem ở cả đầu (first) lẫn cuối (last). Stack và queue chỉ là hai cách dùng hạn chế của nó:

| Bạn muốn | Gọi | Thực chất là | Tác động lên |
|---|---|---|---|
| Stack: đặt lên đỉnh | `push(x)` | `addFirst(x)` | **đầu** |
| Stack: lấy đỉnh | `pop()` | `removeFirst()` | **đầu** |
| Stack: xem đỉnh | `peek()` | `peekFirst()` | **đầu** |
| Queue: vào hàng | `offer(x)` | `offerLast(x)` | **cuối** |
| Queue: lấy người đầu | `poll()` | `pollFirst()` | **đầu** |
| Queue: xem người đầu | `peek()` | `peekFirst()` | **đầu** |

Bảng này lấy từ mã nguồn OpenJDK: `push` gọi `addFirst`, `offer` gọi `offerLast`, `poll` gọi `pollFirst`, `pop` gọi `removeFirst`.

```java
Deque<Command> history = new ArrayDeque<>();      // dùng như stack
history.push(cmd);
Command last = history.pop();

Queue<WaitlistEntry> line = new ArrayDeque<>();   // dùng như queue
line.offer(entry);
WaitlistEntry first = line.poll();               // null nếu hàng rỗng
```

**Mẹo đặt kiểu biến:** khai báo `Queue<...>` khi bạn chỉ muốn dùng như queue. Kiểu `Queue` không có `push`/`pop`, nên trình biên dịch chặn luôn việc lỡ tay dùng sai đầu (bẫy ở mục 5.4).

### 5.2. Hai họ method: trả giá trị đặc biệt hay ném lỗi

Khi deque rỗng:

| Việc | Trả giá trị đặc biệt | Ném `NoSuchElementException` |
|---|---|---|
| Lấy đầu | `poll()` → `null` | `remove()`, `pop()` |
| Xem đầu | `peek()` → `null` | `element()`, `getFirst()` |

Chọn **có chủ đích**:

- Rỗng là **chuyện bình thường** (hàng chờ không có ai) thì dùng `poll`/`peek` và xử lý `null`, hoặc bọc thành `Optional`.
- Rỗng là **lỗi lập trình** (đã kiểm tra `isEmpty()` mà vẫn rỗng) thì dùng `pop`/`remove` để lỗi lộ ra ngay.

### 5.3. `ArrayDeque` bên trong: chính là mảng vòng ở mục 4

`ArrayDeque` là mảng vòng với hai chỉ số `head` và `tail`. Trong OpenJDK 21: `new ArrayDeque<>()` cấp mảng **17 ô**; khi đầy, nếu mảng dưới 64 ô thì tăng gần gấp đôi (mới = cũ × 2 + 2, ví dụ 17 → 36), từ 64 trở lên thì tăng 50%. (Đây là chi tiết cài đặt, có thể khác giữa các phiên bản JDK.)

Điều thú vị là `push` (thêm vào **đầu**) làm `head` **lùi** và quay vòng về **cuối mảng**. Mình đọc trạng thái thật bằng reflection:

```
Thao tác    head  tail   Ô có dữ liệu          Nhìn từ ngoài (toString)
new          0     0     (trống)               []
push a      16     0     16=a                  [a]
offer b     16     1     0=b, 16=a             [a, b]
push c      15     1     0=b, 15=c, 16=a       [c, a, b]
pop → c     16     1     0=b, 16=a             [a, b]
poll → a     0     1     0=b                   [b]
```

`push` đi từ `head` lùi về (16, 15, …), `offer` đi từ `tail` tiến lên (0, 1, …). Hai đầu cùng O(1), không bao giờ phải dời phần tử.

Javadoc của `ArrayDeque` ghi: lớp này **"có khả năng nhanh hơn `Stack` khi dùng như stack, và nhanh hơn `LinkedList` khi dùng như queue"**. Ở [G0.05](05-mang-danh-sach.md) bạn đã thấy số đo: lấy đầu 20.000 lần, `ArrayDeque` mất 0,78 ms, `LinkedList` 2,6 ms, `ArrayList.remove(0)` 227 ms.

### 5.4. Vì sao **không** dùng `Stack`, và **không** dùng `LinkedList`

**`java.util.Stack` là lớp cũ (từ Java 1.0).** Chính Javadoc của nó khuyên dùng `Deque` thay thế. Ba lý do cụ thể:

1. **Kế thừa `Vector`**, nên mọi method của danh sách đều lộ ra: `stack.get(0)`, `stack.add(0, x)`, `stack.remove(3)`. Bạn có thể chèn vào **đáy** stack, phá vỡ LIFO. (Đây là ví dụ kinh điển của việc lạm dụng kế thừa, xem [G0.02](02-oop.md).)
2. **Mọi method đều `synchronized`** (khóa đồng bộ cho đa luồng). Ở chương trình một luồng, đó là chi phí vô ích.
3. **Thứ tự duyệt ngược với `ArrayDeque`**, dễ gây nhầm:

```java
Stack<Integer> st = new Stack<>();
st.push(1); st.push(2); st.push(3);
System.out.println(st);    // [1, 2, 3]   ← đáy trước, đỉnh cuối

Deque<Integer> dq = new ArrayDeque<>();
dq.push(1); dq.push(2); dq.push(3);
System.out.println(dq);    // [3, 2, 1]   ← đỉnh trước

st.add(0, 42);
System.out.println(st);    // [42, 1, 2, 3]   ← chèn được vào đáy!
```

Hai đối tượng cùng `peek()` ra 3, nhưng in và duyệt theo hai chiều ngược nhau.

**`LinkedList` cũng cài `Deque`**, nhưng: mỗi phần tử một đối tượng nút (tốn bộ nhớ hơn, chậm hơn vì cache), và nó **chấp nhận `null`**. Vì `poll()` dùng `null` để báo "rỗng", một hàng đợi chứa `null` sẽ không phân biệt được "lấy ra phần tử `null`" với "hàng rỗng". `ArrayDeque` từ chối `null` ngay lúc thêm (`push(null)` ném `NullPointerException`), nên lỗi lộ ra sớm.

### 5.5. Bẫy: trộn `push` và `offer` trên cùng một deque

```java
Deque<String> d = new ArrayDeque<>();
d.push("a");    // vào ĐẦU
d.offer("b");   // vào CUỐI
d.push("c");    // vào ĐẦU
System.out.println(d);   // [c, a, b]
d.pop();        // → c
d.poll();       // → a  (cả pop lẫn poll đều lấy ở ĐẦU)
```

Không có gì "sai" về mặt Java, nhưng nếu bạn tưởng mình đang dùng một hàng đợi mà lỡ gọi `push`, người vừa đến sẽ **chen lên đầu hàng**. Quy tắc: **mỗi deque chỉ đóng một vai**, đặt tên biến theo vai (`history`, `waitingLine`), và khai báo kiểu `Queue` khi chỉ cần queue.

### 5.6. Còn đa luồng thì sao?

`ArrayDeque` **không an toàn đa luồng**. Ở M0, mỗi lệnh CLI chạy tuần tự, và CONC-02 khóa theo từng `Event` ([G0.15](15-concurrency.md)), nên hàng chờ nằm trong `Event` đã được bảo vệ. Khi thật sự cần hàng đợi dùng chung giữa nhiều luồng (ví dụ luồng sản xuất và luồng tiêu thụ), Java có sẵn `ArrayBlockingQueue`, `LinkedBlockingQueue` (có thao tác chờ khi rỗng/đầy) và `ConcurrentLinkedQueue` (không khóa).

> ✅ **Tự kiểm tra 5:** đoạn sau in ra gì?
> ```java
> Deque<Integer> d = new ArrayDeque<>();
> d.offer(1); d.offer(2); d.push(3);
> System.out.println(d.poll() + " " + d.pop() + " " + d.peekLast());
> ```
> <details><summary>Đáp án</summary><code>3 1 2</code>. Sau ba lệnh, deque là <code>[3, 1, 2]</code> (<code>push</code> đưa 3 lên đầu). <code>poll</code> và <code>pop</code> đều lấy ở đầu: 3 rồi 1. <code>peekLast</code> xem phần tử cuối: 2.</details>

---

## 6. Hai bài kinh điển

### 6.1. Kiểm tra ngoặc cân bằng (stack)

**Bài toán:** chuỗi `{[()]}` hợp lệ, còn `([)]` thì không, dù số ngoặc mở và đóng bằng nhau.

**Vì sao đếm thôi là không đủ?** `([)]` có một cặp `()` và một cặp `[]`, đếm thì "khớp". Cái sai nằm ở **thứ tự**: ngoặc `[` mở **sau** `(`, nên phải đóng **trước**. "Mở sau, đóng trước" chính là LIFO.

**Thuật toán:** gặp ngoặc mở thì `push`. Gặp ngoặc đóng thì `pop` và kiểm tra có khớp không. Hết chuỗi mà stack còn phần tử thì sai.

```
Chuỗi "{[()]}"                       Chuỗi "([)]"
ký tự  hành động        stack        ký tự  hành động           stack
{      push             {            (      push                (
[      push             { [          [      push                ( [
(      push             { [ (        )      pop → [, cần (      ✗ không khớp → false
)      pop → ( khớp     { [
]      pop → [ khớp     {
}      pop → { khớp     (rỗng)
hết chuỗi, stack rỗng → true
```

Hai trường hợp biên dễ quên: `"(("` (hết chuỗi mà stack còn `(`) và `"())"` (gặp `)` thứ hai khi stack đã rỗng). Lời giải đầy đủ ở Bài 3, mục 9.

### 6.2. Hàng đợi từ hai stack (và vì sao nó O(1) khấu hao)

**Bài toán:** chỉ dùng hai stack, cài một queue.

**Ý tưởng:** stack `in` nhận phần tử mới. Khi cần `poll` mà stack `out` rỗng, đổ **toàn bộ** `in` sang `out`. Việc đổ đảo ngược thứ tự, nên phần tử vào sớm nhất nằm ở đỉnh `out`.

```
offer 1, 2, 3      in: [3, 2, 1] (đỉnh 3)      out: []
poll               out rỗng → đổ: in []         out: [1, 2, 3] (đỉnh 1)   → pop 1
offer 4            in: [4]                     out: [2, 3]
poll               out còn → pop                                          → 2
poll                                                                      → 3
poll               out rỗng → đổ 4 sang                                   → 4
```

Một lần đổ có thể tốn O(n). Nhưng **mỗi phần tử chỉ bị đổ đúng một lần** trong đời nó (vào `in`, sang `out`, ra khỏi `out`). Vì vậy n thao tác tốn tổng O(n), tức **O(1) khấu hao** mỗi thao tác, cùng kiểu lập luận với `ArrayList.add` ([G0.04](04-big-o.md), mục 8). Mình chạy thử 1 triệu thao tác ngẫu nhiên, đối chiếu từng lần `poll` với `ArrayDeque`: kết quả khớp hoàn toàn, và tổng số lần đổ chỉ khoảng 630 nghìn.

Bài này hay gặp trong phỏng vấn (LeetCode 232) vì nó kiểm tra cả hiểu stack/queue lẫn phân tích khấu hao.

---

## 7. Stack có giới hạn: chỉ nhớ 50 thao tác gần nhất

SEAT-08 yêu cầu "lịch sử lưu trong stack, **giới hạn 50 thao tác**". Vì sao cần giới hạn? Một phiên CLI chạy cả buổi có thể có hàng nghìn thao tác; mỗi `Command` giữ tham chiếu tới dữ liệu cần để hoàn tác. Không giới hạn thì bộ nhớ tăng mãi, và hoàn tác một thao tác từ 3 tiếng trước cũng chẳng có ý nghĩa nghiệp vụ.

Khi đã đủ 50 mà có thao tác mới, ta **quên thao tác cũ nhất**. Với stack kiểu `push` lên đầu, thao tác cũ nhất nằm ở **cuối** deque:

```java
history.push(cmd);                 // mới nhất vào đầu
if (history.size() > LIMIT) {
  history.removeLast();            // cũ nhất ở cuối: bỏ đi, O(1)
}
```

Đây là chỗ cần một **deque** thật sự (thao tác ở cả hai đầu), không chỉ một stack. Mô phỏng với giới hạn 3 (đã chạy kiểm chứng):

```
push 1   → [1]
push 2   → [2, 1]
push 3   → [3, 2, 1]
push 4   → [4, 3, 2]      ← 1 bị quên
push 5   → [5, 4, 3]      ← 2 bị quên
pop      → 5, còn [4, 3]
```

**Phương án khác:** một mảng vòng cố định 50 ô, ghi đè ô cũ nhất khi đầy. Không bao giờ cấp phát thêm, nhưng phải tự quản lý chỉ số. `ArrayDeque` + `removeLast` cho cùng O(1) mà code ngắn hơn. Ở M0, chọn cách ngắn hơn.

---

## 8. Command pattern: biến một thao tác thành một đối tượng

### 8.1. Vấn đề

Muốn hoàn tác, hệ thống phải **nhớ** đã làm gì và **biết cách làm ngược lại**. Nhưng thao tác "giữ ghế" hiện chỉ là một lời gọi method: chạy xong là biến mất. Không có gì để `push` vào stack.

### 8.2. Trực giác: phiếu gọi món

Ở nhà hàng, bồi bàn không hét vào bếp. Họ ghi **phiếu gọi món**: bàn số mấy, món gì, ghi chú gì. Phiếu là một **vật** có thể xếp hàng, chuyển tay, lưu lại, và **hủy** ("bàn 5 hủy món phở": bếp biết chính xác cần làm ngược lại điều gì nhờ thông tin trên phiếu).

### 8.3. Định nghĩa

**Command pattern** (một mẫu thiết kế trong sách *Design Patterns* của nhóm "Gang of Four") đóng gói **một yêu cầu thành một đối tượng**, chứa đủ thông tin để thực hiện nó, và (nếu cần) để hoàn tác nó.

```java
/** Một thao tác người dùng có thể hoàn tác. */
public interface Command {
  /** Thực hiện thao tác. Ném lỗi nghiệp vụ nếu không thực hiện được. */
  void execute();

  /** Làm ngược lại execute(). Ném lỗi nghiệp vụ nếu không còn hoàn tác được. */
  void undo();

  /** Mô tả ngắn cho người dùng, ví dụ "giữ ghế A1 A2". */
  String description();
}
```

Ghép với stack: chạy lệnh nào thì `push` lệnh đó; `undo` thì `pop` lệnh trên cùng và gọi `undo()` của nó.

### 8.4. Chìa khóa: `undo` cần **thông tin chỉ có sau khi `execute`**

Ví dụ ở Bài 7 (mục 9): một trình soạn thảo có lệnh "xóa 3 ký tự cuối". `undo` phải **chèn lại đúng 3 ký tự đó**, nhưng lệnh chỉ biết đó là ký tự gì **lúc chạy**. Vì vậy `execute` phải **ghi lại** những gì nó xóa vào một trường của chính đối tượng lệnh:

```java
static final class DeleteLast implements EditCommand {
  private final int n;
  private String deleted;   // chỉ biết sau khi execute

  DeleteLast(int n) {
    this.n = n;
  }

  public void execute(StringBuilder doc) {
    int k = Math.min(n, doc.length());
    deleted = doc.substring(doc.length() - k);   // ghi lại để undo
    doc.setLength(doc.length() - k);
  }

  public void undo(StringBuilder doc) {
    doc.append(deleted);
  }
}
```

Ở TicketHub cũng vậy: lệnh "giữ ghế" chỉ biết `HoldId` của lượt giữ **sau khi** giữ thành công. `undo` cần `HoldId` đó để nhả đúng lượt giữ.

### 8.5. Cái giá của Command pattern

- **Thêm class:** mỗi loại thao tác một class. Với 3–4 loại thao tác ở M0, chấp nhận được.
- **Hoàn tác không phải lúc nào cũng làm được.** Thế giới thay đổi giữa lúc `execute` và lúc `undo`: lượt giữ có thể đã hết hạn, ghế đã được người khác giữ. `undo` phải **kiểm tra lại** và báo lỗi rõ ràng (mục 10.2).
- **Có thao tác không nên hoàn tác** (ví dụ thao tác đã thu tiền). Đó là quyết định nghiệp vụ, không phải kỹ thuật.

Bạn sẽ học Command cùng các mẫu hành vi khác ở [G3.05](../gd3-thiet-ke/05-pattern-behavioral.md). Ở đây chỉ cần đủ để làm SEAT-08.

---

## 9. Luyện tập

Viết vào một file nháp **ngoài repo** (ví dụ `StackQueuePractice.java`), chạy bằng `java StackQueuePractice.java`.

### 9.1. Các bài

| Bài | Việc | Ôn lại mục |
|---|---|---|
| 1 | Mô phỏng trên giấy | 2–5 |
| 2 | Tự cài `RingQueue<T>` (mảng vòng) | 4 |
| 3 | `balanced(String)`: ngoặc cân bằng | 6.1 |
| 4 | `TwoStackQueue<T>`: hàng đợi từ hai stack | 6.2 |
| 5 | `BoundedHistory<T>`: stack giới hạn | 7 |
| 6 | `MiniWaitlist`: FIFO + chống trùng + rời hàng | 10.1 |
| 7 | Trình soạn thảo có hoàn tác (Command) | 8 |

**Bài 1. Trên giấy.**
(a) Deque rỗng. Thực hiện: `offer 1`, `offer 2`, `push 3`, `offer 4`, `pop`, `poll`. In deque lúc cuối?
(b) Hàng đợi mảng vòng capacity 3 (theo cách ở mục 4.3), rỗng, `head = 0`. Thực hiện: `offer X`, `offer Y`, `poll`, `offer Z`, `offer W`. Vẽ mảng, `head`, `size` sau mỗi bước.
(c) Với `([]{})` và `(]`, vẽ stack sau từng ký tự.

**Bài 2. `RingQueue<T>`.** Cài hàng đợi mảng vòng có `offer`, `poll` (trả `null` khi rỗng), `peek`, `size`, `isEmpty`, tự giãn ×2 khi đầy. Thêm method `debug()` in mảng bên trong, `head`, `size`. Chạy kịch bản ở bảng mục 4.4 với capacity 4; kết quả phải khớp **từng dòng**, kể cả dòng `offer G` (`[C, D, E, F, G, null, null, null] head=0 size=5`).

**Bài 3. Ngoặc cân bằng.** Viết `static boolean balanced(String s)`, bỏ qua mọi ký tự không phải ngoặc.

| Đầu vào | Mong đợi |
|---|---|
| `"{[()]}"` | `true` |
| `"([)]"` | `false` |
| `"(("` | `false` |
| `"())"` | `false` |
| `""` | `true` |
| `"a(b)c"` | `true` |
| `"}{"` | `false` |

**Bài 4. Hàng đợi từ hai stack.** Cài `TwoStackQueue<T>` với `offer`, `poll` chỉ dùng hai `ArrayDeque` làm stack (chỉ gọi `push`, `pop`, `isEmpty`, `poll` trên chúng). Thêm bộ đếm `moves` (số lần chuyển một phần tử từ `in` sang `out`).
Kiểm tra: `offer 1, 2, 3`, `poll`, `offer 4`, rồi `poll` 4 lần → in `1 2 3 4 null`, `moves = 4`.
Kiểm tra mạnh hơn: 1 triệu thao tác ngẫu nhiên (2/3 là `offer`, 1/3 là `poll`), làm song song trên `TwoStackQueue` và một `ArrayDeque`; mọi lần `poll` phải trả cùng kết quả, và `moves` không vượt quá số lần `offer`.

**Bài 5. Stack giới hạn.** Cài `BoundedHistory<T>(int limit)` với `push`, `Optional<T> pop()`, `size`. Giới hạn 3, `push` 1..5 rồi `pop` 4 lần: mong đợi trạng thái `[5, 4, 3]` sau các lần `push`, rồi `pop` ra `Optional[5]`, `Optional[4]`, `Optional[3]`, `Optional.empty`. `limit < 1` phải ném `IllegalArgumentException`.

**Bài 6. `MiniWaitlist`.** Bản thu nhỏ của SEAT-07, khách là `String`, mỗi người kèm số ghế muốn mua:

```java
record Entry(String customer, int count) {}

static final class MiniWaitlist {
  boolean join(String customer, int count)  { /* false nếu đã có trong hàng */ }
  Optional<Entry> next()                    { /* lấy người đầu hàng */ }
  boolean leave(String customer)            { /* rời hàng; false nếu không có trong hàng */ }
  int size()                                { /* số người đang chờ */ }
}
```

(Khung trên chỉ có chú thích ở thân method, bạn điền vào thì mới biên dịch được.)

| Kịch bản | Mong đợi |
|---|---|
| `join u1(2)`, `join u2(1)`, `join u3(4)`, `join u1(1)` | `true`, `true`, `true`, **`false`** (u1 đã có) |
| `next()` | `u1(2)`; hàng còn `u2, u3` |
| `join u1(1)` lại | `true` (u1 đã ra khỏi hàng nên được vào lại, đứng **cuối**) |
| `leave u3`, `leave u9` | `true`, `false`; hàng còn `u2, u1` |
| `next()` ba lần | `u2(1)`, `u1(1)`, rỗng |

**Bài 7. Trình soạn thảo có hoàn tác.** Dùng `StringBuilder` làm tài liệu, hai lệnh `Append(text)` và `DeleteLast(n)` (mục 8.4), lịch sử là `BoundedHistory` giới hạn **3**. `undo()` trả `"Đã hoàn tác"` hoặc `"Không có gì để hoàn tác"`.
Kịch bản: `Append("Rock")`, `Append(" Night")`, `DeleteLast(3)`, `Append("ght!")`, rồi `undo` 4 lần. Mong đợi:

```
"Rock Night!"
Đã hoàn tác -> "Rock Ni"
Đã hoàn tác -> "Rock Night"
Đã hoàn tác -> "Rock"
Không có gì để hoàn tác -> "Rock"
```

Câu hỏi: vì sao lần cuối không quay về chuỗi rỗng?

### 9.2. Quy tắc tự học

Mắc kẹt quá 20 phút thì mở gợi ý. Vẫn kẹt mới mở lời giải. Đã mở lời giải thì xóa code, đợi 10 phút, tự viết lại.

<details>
<summary>💡 Gợi ý</summary>

- **Bài 1 (a):** vẽ deque thành một hàng ngang, đánh dấu "đầu" bên trái. `push` thêm bên trái, `offer` thêm bên phải, `pop`/`poll` đều lấy bên trái.
- **Bài 2:** khi giãn, chép `items[(head + i) % items.length]` với i từ 0 đến size − 1 sang ô i của mảng mới.
- **Bài 3:** viết một hàm phụ `opening(char closing)` trả ngoặc mở tương ứng. Kiểm tra `stack.isEmpty()` **trước** khi `pop`.
- **Bài 4:** chỉ đổ từ `in` sang `out` khi `out` **rỗng**. Đổ khi `out` còn phần tử sẽ làm sai thứ tự.
- **Bài 6:** hai cấu trúc `ArrayDeque<Entry>` và `HashSet<String>` phải luôn chứa **cùng một nhóm khách**. Mỗi method sửa cái này thì phải sửa cái kia.
- **Bài 7:** `Append.undo` chỉ cần cắt bớt đúng `text.length()` ký tự cuối (`setLength`).

</details>

<details>
<summary>🔑 Lời giải Bài 1</summary>

**(a)** `offer 1` → `[1]`; `offer 2` → `[1, 2]`; `push 3` → `[3, 1, 2]`; `offer 4` → `[3, 1, 2, 4]`; `pop` → 3, còn `[1, 2, 4]`; `poll` → 1, còn **`[2, 4]`**.

**(b)**

```
offer X   [X,    null, null]  head=0 size=1
offer Y   [X,    Y,    null]  head=0 size=2
poll → X  [null, Y,    null]  head=1 size=1
offer Z   [null, Y,    Z   ]  head=1 size=2    ô (1+1)%3 = 2
offer W   [W,    Y,    Z   ]  head=1 size=3    ô (1+2)%3 = 0  ← quay vòng
```

**(c)** `([]{})`: `(` → `[(]`; `[` → `[(, []`; `]` khớp → `[(]`; `{` → `[(, {]`; `}` khớp → `[(]`; `)` khớp → rỗng → `true`. `(]`: `(` → `[(]`; `]` pop ra `(`, cần `[` → `false`.

</details>

<details>
<summary>🔑 Lời giải Bài 2–3</summary>

```java
static final class RingQueue<T> {
  private Object[] items;
  private int head; // chỉ số phần tử đầu hàng
  private int size;

  RingQueue(int capacity) {
    items = new Object[capacity];
  }

  int size() {
    return size;
  }

  boolean isEmpty() {
    return size == 0;
  }

  void offer(T x) {
    Objects.requireNonNull(x); // như ArrayDeque: không nhận null
    if (size == items.length) {
      grow();
    }
    int tail = (head + size) % items.length; // ô trống ngay sau phần tử cuối
    items[tail] = x;
    size++;
  }

  @SuppressWarnings("unchecked")
  T poll() {
    if (size == 0) {
      return null;
    }
    T x = (T) items[head];
    items[head] = null; // không giữ tham chiếu thừa
    head = (head + 1) % items.length;
    size--;
    return x;
  }

  @SuppressWarnings("unchecked")
  T peek() {
    return size == 0 ? null : (T) items[head];
  }

  private void grow() {
    Object[] bigger = new Object[items.length * 2];
    for (int i = 0; i < size; i++) {
      bigger[i] = items[(head + i) % items.length]; // chép theo THỨ TỰ HÀNG
    }
    items = bigger;
    head = 0;
  }

  String debug() {
    return Arrays.toString(items) + " head=" + head + " size=" + size;
  }
}

static boolean balanced(String s) {
  Deque<Character> stack = new ArrayDeque<>();
  for (char c : s.toCharArray()) {
    switch (c) {
      case '(', '[', '{' -> stack.push(c);
      case ')', ']', '}' -> {
        if (stack.isEmpty() || stack.pop() != opening(c)) {
          return false;
        }
      }
      default -> { } // bỏ qua ký tự khác
    }
  }
  return stack.isEmpty(); // còn ngoặc mở chưa đóng thì sai
}

static char opening(char closing) {
  return switch (closing) {
    case ')' -> '(';
    case ']' -> '[';
    case '}' -> '{';
    default -> throw new IllegalArgumentException("Không phải ngoặc đóng: " + closing);
  };
}
```

Trong `balanced`, `stack.pop()` trả `Character`, so với `char` bằng `!=` thì Java tự mở hộp (unboxing) rồi so giá trị, nên đúng. (So hai `Character` với nhau bằng `!=` mới là bẫy, vì khi đó là so tham chiếu.)

</details>

<details>
<summary>🔑 Lời giải Bài 4–5</summary>

```java
static final class TwoStackQueue<T> {
  private final Deque<T> in = new ArrayDeque<>();
  private final Deque<T> out = new ArrayDeque<>();
  int moves; // số lần chuyển phần tử từ in sang out

  void offer(T x) {
    in.push(x);
  }

  T poll() {
    if (out.isEmpty()) {
      while (!in.isEmpty()) {
        out.push(in.pop());
        moves++;
      }
    }
    return out.poll(); // null nếu cả hai rỗng
  }
}

static final class BoundedHistory<T> {
  private final Deque<T> stack = new ArrayDeque<>();
  private final int limit;

  BoundedHistory(int limit) {
    if (limit < 1) {
      throw new IllegalArgumentException("limit phải >= 1");
    }
    this.limit = limit;
  }

  void push(T x) {
    stack.push(x); // mới nhất ở đầu
    if (stack.size() > limit) {
      stack.removeLast(); // cũ nhất ở cuối: bỏ đi
    }
  }

  Optional<T> pop() {
    return Optional.ofNullable(stack.poll());
  }

  int size() {
    return stack.size();
  }

  @Override
  public String toString() {
    return stack.toString();
  }
}
```

</details>

<details>
<summary>🔑 Lời giải Bài 6–7</summary>

```java
static final class MiniWaitlist {
  private final Deque<Entry> queue = new ArrayDeque<>();
  private final Set<String> members = new HashSet<>();

  boolean join(String customer, int count) {
    if (!members.add(customer)) {
      return false; // add trả false khi đã có: kiểm tra và thêm trong một bước, O(1)
    }
    queue.offer(new Entry(customer, count));
    return true;
  }

  Optional<Entry> next() {
    Entry e = queue.poll();
    if (e == null) {
      return Optional.empty();
    }
    members.remove(e.customer()); // giữ hai cấu trúc đồng bộ
    return Optional.of(e);
  }

  boolean leave(String customer) {
    if (!members.remove(customer)) {
      return false;
    }
    queue.removeIf(e -> e.customer().equals(customer)); // O(n): xem mục 10.1
    return true;
  }

  int size() {
    return queue.size();
  }
}
```

```java
interface EditCommand {
  void execute(StringBuilder doc);

  void undo(StringBuilder doc);
}

record Append(String text) implements EditCommand {
  public void execute(StringBuilder doc) {
    doc.append(text);
  }

  public void undo(StringBuilder doc) {
    doc.setLength(doc.length() - text.length());
  }
}

// DeleteLast: xem mục 8.4

static final class Editor {
  private final StringBuilder doc = new StringBuilder();
  private final BoundedHistory<EditCommand> history;

  Editor(int limit) {
    history = new BoundedHistory<>(limit);
  }

  void run(EditCommand c) {
    c.execute(doc);
    history.push(c);
  }

  String undo() {
    return history
        .pop()
        .map(
            c -> {
              c.undo(doc);
              return "Đã hoàn tác";
            })
        .orElse("Không có gì để hoàn tác");
  }

  String text() {
    return doc.toString();
  }
}
```

**Vì sao lần undo cuối không về chuỗi rỗng?** Có 4 lệnh nhưng lịch sử chỉ giữ 3. Lệnh `Append("Rock")` đã bị **quên** khi lệnh thứ tư được thêm vào. Đó đúng là hành vi của "giới hạn 50" trong SEAT-08: sau 50 thao tác, thao tác cũ nhất không hoàn tác được nữa. Hãy ghi điều này vào test.

</details>

---

## 10. Áp dụng vào TicketHub

### 10.1. SEAT-07: hàng chờ khi hết vé

Nhắc lại acceptance criteria trong [backlog M0](../../TicketHub-M0-Backlog.md):

- Hàng chờ là **queue FIFO riêng cho mỗi sự kiện**.
- Khi ghế được trả lại, **người đứng đầu hàng chờ được tự động giữ ghế**.
- Một user không vào hàng chờ hai lần (dùng thêm **set** để kiểm tra O(1)).

Lệnh: `waitlist join <eventId> --user u1 --count 2`. [Class diagram M0](../../architecture/class-diagram-m0.md) đã phác: `Waitlist` có `-Queue<WaitlistEntry> queue`, `-Set<CustomerId> members`, `join(CustomerId, int count)` và `next(): Optional<WaitlistEntry>`. `Event` sở hữu `Waitlist` (quan hệ `*--`).

Phần này đi qua các **quyết định thiết kế**. Bạn tự code; Bài 6 đã là bản tập dượt.

**Quyết định 1: cấu trúc dữ liệu.**

| Phương án | `join` (có kiểm tra trùng) | `next` | Rời hàng (`leave`) | Ghi chú |
|---|---|---|---|---|
| `ArrayList` + `contains` + `remove(0)` | O(n) | O(n) | O(n) | Không đạt AC |
| **`ArrayDeque<WaitlistEntry>` + `HashSet<CustomerId>`** | **O(1)** | **O(1)** | O(n) | Đúng class diagram; phải giữ hai cấu trúc đồng bộ |
| `LinkedHashMap<CustomerId, WaitlistEntry>` | O(1) | O(1) (`pollFirstEntry()`, có từ Java 21) | **O(1)** | Một cấu trúc thay hai; thứ tự chèn được nhớ sẵn |

`LinkedHashMap` là `HashMap` có thêm một danh sách liên kết đôi nối các mục theo **thứ tự chèn** ([G0.07](07-hash-map-set.md)). Nó vừa tra theo khách O(1), vừa duyệt đúng thứ tự đến, nên làm được cả ba việc trong O(1). Nhưng nó kém "nói lên ý đồ" hơn: người đọc thấy `Queue` là hiểu ngay FIFO.

Gợi ý: backlog chưa yêu cầu `leave`, nên **`ArrayDeque` + `HashSet`** (đúng như class diagram) là đủ và dễ đọc. Nếu sau này thêm `waitlist leave`, cân nhắc đổi sang `LinkedHashMap`; ghi khả năng này vào PR.

**Quyết định 2: giữ hai cấu trúc luôn đồng bộ.** Bất biến của `Waitlist`: **tập `members` chứa đúng những khách đang có trong `queue`**. Bug kinh điển: `next()` lấy khách ra khỏi queue nhưng quên xóa khỏi set, khách đó **không bao giờ vào hàng lại được**. Cách phòng: chỉ `Waitlist` được chạm vào hai trường này (đóng gói), mọi method sửa cả hai, và có test riêng cho bất biến (test 3 ở bảng dưới).

**Quyết định 3: số ghế trả lại không đủ cho người đầu hàng.** Lan (đầu hàng) cần 2 ghế, nhưng chỉ có 1 ghế vừa được trả lại. Minh (người thứ hai) chỉ cần 1. Ba lựa chọn, mỗi cái một cái giá:

| Lựa chọn | Hành vi | Ưu | Nhược |
|---|---|---|---|
| **FIFO nghiêm ngặt** | Chờ tới khi đủ 2 ghế cho Lan; Minh cũng phải chờ | Công bằng tuyệt đối, dễ giải thích | Ghế trống bị "treo"; một người cần nhiều ghế chặn cả hàng (*head-of-line blocking*) |
| **Bỏ qua người không vừa** | Ghế vào tay người đầu tiên có `count` vừa đủ (Minh) | Ghế không bị treo | Người cần nhiều ghế có thể chờ mãi (*starvation*) |
| **Giữ một phần** | Giữ 1 ghế cho Lan ngay | Nhanh | Lan nhận ít hơn yêu cầu; sai ý khách |

Không có đáp án "đúng" về kỹ thuật: đây là **quyết định nghiệp vụ**. Ở M0, FIFO nghiêm ngặt đơn giản nhất và khớp với định nghĩa trong bảng thuật ngữ ("đến trước, phục vụ trước"). Dù chọn gì, **ghi lý do vào PR** và viết test thể hiện đúng lựa chọn đó. Về kỹ thuật, cả ba đều dùng mẫu **`peek` trước, chỉ `poll` khi chắc chắn phục vụ** (giống `expireHolds` ở [G0.09](09-heap.md)).

**Quyết định 4: ai kích hoạt việc tự động giữ ghế?** Ghế được trả lại ở hai chỗ: **hủy booking** (SEAT-04) và **lượt giữ hết hạn** (SEAT-03). Cả hai đi qua `Event` (aggregate root). Vì vậy `Event`, ngay sau khi trả ghế, gọi `waitlist` và giữ ghế cho người đầu hàng **bằng chính logic giữ ghế thường** (all-or-nothing, có TTL, có `Hold`). Lượt giữ tự động **vẫn có hạn**: nếu Lan không xác nhận, ghế lại được trả, và người kế tiếp được xét. Không cần code đặc biệt nào cho vòng lặp này; nó tự xảy ra nhờ dùng lại `expireHolds`.

**Quyết định 5: các câu hỏi biên cần chốt (ghi vào PR):**
- Có cho vào hàng chờ khi sự kiện **còn đủ ghế** không? (Gợi ý: từ chối, báo "Còn ghế, hãy giữ ghế trực tiếp".)
- `count` hợp lệ là bao nhiêu? (≥ 1, và không quá số ghế của sơ đồ.)
- Khách đang có lượt giữ hoặc booking cho sự kiện này có được vào hàng chờ không?

**Test cần viết:**

| # | Given | When | Then |
|---|---|---|---|
| 1 | Hàng rỗng | `join lan(2)`, `join minh(1)`, `join hoa(2)` | `next()` lần lượt ra lan, minh, hoa (**FIFO**) |
| 2 | `lan` đang trong hàng | `join lan(1)` | Bị từ chối (lỗi nghiệp vụ hoặc `false`), hàng vẫn 1 người |
| 3 | `lan` vừa được `next()` lấy ra | `join lan(1)` | **Được** vào lại, đứng cuối (set đã đồng bộ) |
| 4 | Hàng rỗng | `next()` | `Optional.empty()`, không ném lỗi |
| 5 | Sự kiện kín ghế, lan(2) đầu hàng | Một booking 2 ghế bị hủy | Lan có một lượt giữ 2 ghế, ghế ở `HELD` |
| 6 | Như trên nhưng chỉ 1 ghế được trả | | Đúng theo lựa chọn ở Quyết định 3 |
| 7 | Lan được giữ tự động nhưng không xác nhận | `expireHolds` sau TTL | Ghế được trả, người kế tiếp được xét |
| 8 | `count` = 0 hoặc âm | `join` | `InvalidInputException` |

**Ghi chú Big-O cho PR:** `join` O(1) trung bình (thêm vào set + `offer`), `next` O(1) (`poll` + xóa khỏi set), bộ nhớ O(w) với w là số người đang chờ. Phương án đã cân nhắc: `LinkedHashMap` (bảng ở Quyết định 1). Cách viết: [G0.04](04-big-o.md), mục 13.

### 10.2. SEAT-08: hoàn tác thao tác cuối

Nhắc lại acceptance criteria:

- Mỗi thao tác thay đổi trạng thái là một **Command** có `execute()` và `undo()`.
- Lịch sử lưu trong **stack**, giới hạn **50** thao tác.
- `undo` khi stack rỗng thì báo **"Không có gì để hoàn tác"**.

**Quyết định 1: lịch sử nằm ở tầng nào?** Lịch sử hoàn tác là khái niệm của **phiên làm việc của người dùng**, không phải luật nghiệp vụ của sự kiện. `Event` không cần biết ai đã làm gì theo thứ tự nào. Đặt `CommandHistory` ở tầng **`application`** (hoặc trong phiên CLI), và các `Command` gọi vào **use case** (ví dụ `HoldSeats`), use case gọi `Event`. Như vậy domain giữ nguyên, không phụ thuộc gì vào tính năng undo (đúng quy tắc phụ thuộc `cli → application → domain` trong backlog).

**Quyết định 2: thao tác nào là Command, và undo của nó là gì?**

| Thao tác | `undo` hợp lý | Câu hỏi cần chốt |
|---|---|---|
| Giữ ghế (`seat hold`) | Nhả lượt giữ vừa tạo | `HoldStatus` hiện có `ACTIVE`, `CONFIRMED`, `EXPIRED`. Nhả do hoàn tác thì sang trạng thái nào? Dùng lại `EXPIRED` (sai nghĩa) hay thêm `CANCELLED`? |
| Xác nhận (`booking confirm`) | Hủy booking vừa tạo? | Ở hệ thống thật, xác nhận gắn với thanh toán. Có nên cho hoàn tác không, hay chỉ cho hủy qua `booking cancel`? |
| Hủy vé (`booking cancel`) | Đặt lại ghế? | Sau khi hủy, ghế có thể đã được **tự động giữ cho người trong hàng chờ** (SEAT-07). Hoàn tác lúc đó là cướp ghế của người khác |
| Xem sơ đồ, tìm kiếm | Không có | Không đổi trạng thái → **không** phải Command, không vào lịch sử |

Gợi ý cho M0: chỉ cho hoàn tác **giữ ghế** (và có thể **hủy giữ**); các thao tác khác không vào lịch sử, hoặc vào nhưng `undo` báo rõ "Thao tác này không hoàn tác được". Cách nào cũng được, miễn **có quyết định rõ ràng và có test**.

**Quyết định 3: `undo` cần lưu gì?** Lệnh giữ ghế chỉ biết `HoldId` **sau khi** `execute` thành công (mục 8.4). Lưu nó trong trường của command. Nếu `execute` ném lỗi (ghế không trống), **không** đưa command vào lịch sử: không có gì để hoàn tác.

**Quyết định 4: `undo` thất bại thì sao?** Minh giữ ghế lúc 20:00 với TTL 10 phút, đến 20:12 mới gõ `undo`. Lượt giữ đã hết hạn, ghế đã về `AVAILABLE`, có thể đã có người khác giữ. Hai lựa chọn:

| Lựa chọn | Hành vi | Hệ quả |
|---|---|---|
| **Lấy ra rồi mới thử** | `poll` command, gọi `undo()`, lỗi thì báo cho người dùng | Command hỏng bị bỏ đi; lần `undo` sau sẽ thử thao tác trước đó |
| Xem trước, chỉ lấy ra khi thành công | `peek`, thử `undo()`, thành công mới `pop` | Command không hoàn tác được nằm mãi ở đỉnh, **chặn** mọi lần undo sau |

Lựa chọn thứ nhất hợp lý hơn. Thông báo nên nói rõ lý do, ví dụ "Không hoàn tác được: lượt giữ đã hết hạn".

**Quyết định 5: giới hạn 50.** Dùng `ArrayDeque`: `push` rồi nếu `size() > 50` thì `removeLast()` (mục 7). O(1). Đặt 50 thành **hằng số có tên**, và cho constructor nhận giới hạn để test với số nhỏ (3 thay vì 50).

**Mở rộng (chưa cần ở M0): redo.** Thêm một stack thứ hai: `undo` chuyển command sang stack redo; `redo` chuyển ngược lại và gọi `execute()`; **thao tác mới thì xóa sạch stack redo** (giống mọi trình soạn thảo).

**Test cần viết:**

| # | Given | When | Then |
|---|---|---|---|
| 1 | Lịch sử rỗng | `undo` | "Không có gì để hoàn tác", không ném lỗi |
| 2 | Giữ A1 A2 thành công | `undo` | A1, A2 về `AVAILABLE`; lượt giữ không còn hiệu lực |
| 3 | Giữ A1, rồi giữ B1 | `undo` hai lần | Lần 1 nhả B1, lần 2 nhả A1 (**LIFO**) |
| 4 | Giữ ghế **thất bại** (ghế đã bán) | `undo` | "Không có gì để hoàn tác" (lệnh lỗi không vào lịch sử) |
| 5 | Giới hạn 3; chạy 4 lệnh | `undo` 4 lần | 3 lần hoàn tác, lần thứ 4 báo không có gì (lệnh đầu đã bị quên) |
| 6 | Giữ A1 lúc t0, TTL 10 phút | `undo` lúc t0 + 11 phút | Báo lỗi rõ ràng; lịch sử bỏ lệnh đó; ghế không bị đổi sai |
| 7 | Xem sơ đồ giữa hai lần giữ | `undo` | Hoàn tác lần giữ gần nhất (xem sơ đồ không vào lịch sử) |

**Ghi chú Big-O cho PR:** chạy lệnh và ghi lịch sử O(1) khấu hao (`push` + có thể `removeLast`), `undo` O(1) cộng chi phí `undo()` của lệnh (nhả s ghế: O(s)), bộ nhớ O(50) = O(1) theo số lệnh.

### 10.3. Lời giải tham khảo cho phần lịch sử

Chỉ mở khi đã tự code xong và test đã xanh.

<details>
<summary>🔑 <code>Command</code> và <code>CommandHistory</code> (chỉ mở sau khi tự làm)</summary>

```java
/** Lịch sử thao tác để hoàn tác, giữ tối đa {@code limit} thao tác gần nhất. */
public final class CommandHistory {

  /** Giới hạn theo SEAT-08. */
  public static final int DEFAULT_LIMIT = 50;

  private final Deque<Command> undoStack = new ArrayDeque<>();
  private final int limit;

  public CommandHistory(int limit) {
    if (limit < 1) {
      throw new IllegalArgumentException("limit phải >= 1");
    }
    this.limit = limit;
  }

  /** Thực hiện rồi ghi vào lịch sử. O(1). Nếu execute() ném lỗi thì không ghi gì. */
  public void run(Command command) {
    command.execute();
    undoStack.push(command);
    if (undoStack.size() > limit) {
      undoStack.removeLast(); // quên thao tác cũ nhất
    }
  }

  /**
   * Hoàn tác thao tác gần nhất. O(1) cộng chi phí undo() của thao tác đó.
   *
   * @return mô tả thao tác vừa hoàn tác, hoặc rỗng nếu không có gì để hoàn tác
   */
  public Optional<String> undoLast() {
    Command last = undoStack.poll();
    if (last == null) {
      return Optional.empty();
    }
    last.undo(); // ném lỗi thì thao tác này đã được lấy ra: không chặn các lần undo sau
    return Optional.of(last.description());
  }
}
```

Tầng CLI dùng:

```java
String message =
    history
        .undoLast()
        .map(d -> "Đã hoàn tác: " + d)
        .orElse("Không có gì để hoàn tác");
```

Phác thảo một command giữ ghế (tên use case `HoldSeats`, `ReleaseHold` là giả định, đặt theo code của bạn):

```java
final class HoldSeatsCommand implements Command {
  private final HoldSeats holdSeats;
  private final ReleaseHold releaseHold;
  private final EventId eventId;
  private final CustomerId customer;
  private final Set<SeatCode> seats;
  private HoldId holdId; // chỉ có sau khi execute thành công

  // constructor nhận đủ các trường final ...

  @Override
  public void execute() {
    holdId = holdSeats.hold(eventId, customer, seats).id();
  }

  @Override
  public void undo() {
    releaseHold.release(eventId, holdId); // tự kiểm tra lượt giữ còn ACTIVE, nếu không thì ném lỗi
  }

  @Override
  public String description() {
    return "giữ ghế " + seats;
  }
}
```

</details>

---

## 11. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Dùng `ArrayList.remove(0)` làm hàng đợi | O(n) mỗi lần (đo: 227 ms so với 0,78 ms cho 20.000 lần) | `ArrayDeque.poll()` |
| Dùng `java.util.Stack` | Kế thừa `Vector`: chèn được vào đáy, `synchronized` thừa, thứ tự in ngược `ArrayDeque` | `Deque<T> s = new ArrayDeque<>()` |
| Dùng `LinkedList` làm queue | Tốn bộ nhớ, chậm hơn, cho phép `null` làm rối `poll()` | `ArrayDeque` |
| Trộn `push` và `offer` trên cùng một deque | `push` chen lên đầu hàng | Mỗi deque một vai; khai báo kiểu `Queue` khi chỉ cần queue |
| Dùng kết quả `poll()` mà không kiểm tra `null` | `NullPointerException` khi hàng rỗng | Kiểm tra, hoặc bọc `Optional.ofNullable(q.poll())` |
| Kiểm tra trùng trong hàng chờ bằng `queue.contains` | O(n) | Kèm `HashSet`; `set.add` trả `false` khi đã có |
| `next()` quên xóa khách khỏi set | Khách không bao giờ vào hàng lại được | Giữ bất biến "set = những người trong queue", test riêng |
| Mảng vòng: giãn bằng cách chép nguyên vị trí | Thứ tự vòng bị vỡ | Chép theo thứ tự từ `head`, đặt `head = 0` |
| Đưa lệnh thất bại vào lịch sử undo | Undo một việc chưa từng xảy ra | Chỉ `push` sau khi `execute()` thành công |
| `undo` dùng `peek` rồi chỉ `pop` khi thành công | Lệnh không hoàn tác được chặn mãi ở đỉnh | `poll` trước, báo lỗi nếu `undo()` thất bại |
| Lịch sử undo không giới hạn | Bộ nhớ tăng mãi trong phiên dài | `removeLast()` khi vượt 50 |
| Đặt lịch sử undo trong `Event` | Trộn khái niệm phiên người dùng vào domain | Tầng `application`/phiên CLI |

---

## 12. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Khác nhau giữa stack và queue? Cho ví dụ thực tế của mỗi loại.</summary>

Stack là LIFO: phần tử vào sau ra trước, thêm và lấy cùng một đầu. Ví dụ: undo, nút Back, ngăn xếp lời gọi, kiểm tra ngoặc, DFS. Queue là FIFO: vào trước ra trước, thêm ở cuối, lấy ở đầu. Ví dụ: hàng chờ mua vé, hàng đợi in, BFS, message queue. Cả hai đều O(1) cho thêm, lấy, xem. Nhấn mạnh: stack **đảo ngược** thứ tự, queue **bảo toàn** thứ tự.

</details>

<details>
<summary><b>Q2.</b> Trong Java nên dùng gì cho stack và queue? Vì sao không dùng <code>Stack</code>?</summary>

`ArrayDeque` cho cả hai, khai báo qua interface `Deque` (stack) hoặc `Queue` (queue). `Stack` là lớp cũ kế thừa `Vector`: lộ các method danh sách cho phép chèn vào giữa (phá LIFO), mọi method `synchronized` (tốn chi phí vô ích khi một luồng), và Javadoc của chính nó khuyên dùng `Deque`. `LinkedList` cũng cài `Deque` nhưng tốn bộ nhớ hơn, chậm hơn vì cache, và cho phép `null`. Cần đa luồng thì dùng `ArrayBlockingQueue`, `LinkedBlockingQueue` hoặc `ConcurrentLinkedQueue`.

</details>

<details>
<summary><b>Q3.</b> Cài queue bằng hai stack. Độ phức tạp? (LeetCode 232)</summary>

Stack `in` nhận `offer`. Khi `poll` mà stack `out` rỗng thì đổ hết `in` sang `out` (đảo thứ tự), rồi `pop` từ `out`. Một lần đổ có thể O(n), nhưng mỗi phần tử chỉ được đổ một lần trong đời, nên tổng n thao tác là O(n): **O(1) khấu hao**. Lưu ý chỉ đổ khi `out` rỗng, nếu không thứ tự sẽ sai. Lời giải ở mục 9.

</details>

<details>
<summary><b>Q4.</b> Thiết kế stack có <code>getMin()</code> trong O(1). (LeetCode 155)</summary>

Dùng thêm một stack phụ lưu "giá trị nhỏ nhất tính tới tầng này". Mỗi lần `push(x)`, đẩy vào stack phụ `min(x, đỉnh stack phụ)`; mỗi lần `pop`, `pop` cả hai. `getMin()` là đỉnh stack phụ. Mọi thao tác O(1), bộ nhớ thêm O(n). Biến thể tiết kiệm: chỉ đẩy vào stack phụ khi x ≤ min hiện tại, và chỉ `pop` stack phụ khi phần tử bị lấy ra bằng min.

</details>

<details>
<summary><b>Q5.</b> Thiết kế tính năng undo/redo cho một ứng dụng.</summary>

Command pattern: mỗi thao tác là một đối tượng có `execute()` và `undo()`, tự lưu thông tin cần để hoàn tác (thường chỉ biết sau khi `execute`). Hai stack: undo và redo. Thao tác mới: `execute`, `push` vào undo, **xóa sạch redo**. Undo: `pop` undo, gọi `undo()`, `push` sang redo. Redo: ngược lại. Giới hạn kích thước bằng deque (`removeLast` khi vượt). Các câu hỏi nên chủ động nêu: thao tác nào không hoàn tác được, hoàn tác khi thế giới đã thay đổi (dữ liệu bị người khác sửa), và có cần lưu lịch sử qua lần khởi động lại không. Phương án khác: lưu ảnh chụp trạng thái (Memento) thay vì lệnh ngược, đơn giản hơn nhưng tốn bộ nhớ hơn.

</details>

---

## 13. Ôn tập

### 13.1. Tóm tắt (đọc lại sau 1 ngày)

- **Stack** = LIFO (chồng đĩa), **đảo ngược** thứ tự: undo, ngoặc, DFS, ngăn xếp lời gọi (stack trace đọc từ đỉnh xuống).
- **Queue** = FIFO (xếp hàng), **bảo toàn** thứ tự: hàng chờ, BFS, message queue.
- Queue trên mảng cần **mảng vòng**: `tail = (head + size) % capacity`; giãn thì chép theo thứ tự từ `head`.
- Java: **`ArrayDeque`** cho cả hai. `push`/`pop`/`peek` ở **đầu**; `offer` ở **cuối**, `poll` ở **đầu**. `poll`/`peek` trả `null` khi rỗng; `pop`/`remove`/`element` ném lỗi. Không nhận `null`.
- Không dùng `Stack` (kế thừa `Vector`) và `LinkedList` (tốn bộ nhớ, cho `null`).
- Stack giới hạn 50: `push` rồi `removeLast()` khi vượt.
- **Command pattern**: thao tác thành đối tượng có `execute`/`undo`, tự lưu thông tin để hoàn tác.
- SEAT-07: `ArrayDeque` + `HashSet` luôn đồng bộ; quyết định rõ khi số ghế không đủ. SEAT-08: lịch sử ở tầng application, chỉ ghi lệnh thành công, `poll` trước khi `undo`.

### 13.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| LIFO là gì, ví dụ? | Vào sau ra trước; chồng đĩa, undo |
| FIFO là gì, ví dụ? | Vào trước ra trước; hàng chờ mua vé |
| `push` và `offer` trên `ArrayDeque` thêm vào đâu? | `push` vào đầu, `offer` vào cuối |
| `poll` và `pop` khác nhau khi rỗng? | `poll` trả `null`, `pop` ném `NoSuchElementException` |
| Vị trí `offer` tiếp theo trong mảng vòng? | `(head + size) % capacity` |
| Vì sao không dùng `java.util.Stack`? | Kế thừa `Vector`: chèn được giữa, `synchronized` thừa |
| `ArrayDeque` có nhận `null` không? | Không, ném `NullPointerException` |
| Queue từ hai stack tốn bao nhiêu? | O(1) khấu hao |
| Giới hạn lịch sử 50 làm thế nào? | `push`, rồi `removeLast()` nếu `size() > 50` |
| Command pattern giải quyết gì? | Biến thao tác thành đối tượng để lưu, xếp hàng, hoàn tác |
| Vì sao Waitlist cần thêm `Set`? | Kiểm tra trùng O(1) thay vì `contains` O(n) |

### 13.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, hãy giải thích cho một người chưa học lập trình: **"Vì sao nút Hoàn tác luôn bỏ việc bạn vừa làm, còn quầy vé luôn gọi người đến sớm nhất, và máy tính nhớ hai thứ tự đó bằng cách nào?"** Nếu bạn dùng được ví dụ "chồng đĩa", "hàng chờ" và "phiếu gọi món", là bạn đã hiểu bài.

### 13.4. Luyện thêm (LeetCode, xếp từ dễ đến khó)

| Bài | Ý chính | Liên hệ |
|---|---|---|
| 20 Valid Parentheses | Stack kiểm tra ngoặc | Mục 6.1, Bài 3 |
| 232 Implement Queue using Stacks | Hai stack, khấu hao | Mục 6.2, Bài 4 |
| 225 Implement Stack using Queues | Chiều ngược lại | Mục 6.2 |
| 155 Min Stack | Stack phụ | Q4 |
| 622 Design Circular Queue | Mảng vòng | Mục 4.3, Bài 2 |
| 933 Number of Recent Calls | Queue như cửa sổ thời gian | Mục 3 |
| 739 Daily Temperatures | Stack đơn điệu (monotonic stack) | Mở rộng |

## Đọc thêm

- *Algorithms* (Sedgewick & Wayne, bản 4), mục 1.3 "Bags, Queues, and Stacks": cài stack và queue bằng mảng tự giãn và danh sách liên kết, kèm ví dụ tính biểu thức bằng hai stack.
- *Introduction to Algorithms* (CLRS), chương 10 "Elementary Data Structures": stack, queue trên mảng (mảng vòng).
- *Design Patterns* (Gamma, Helm, Johnson, Vlissides), chương về Command: phần "Applicability" nói rõ dùng Command để hỗ trợ undo.
- Javadoc của `java.util.Deque`: bảng so sánh các method `Queue`/`Stack`/`Deque` tương đương nhau.
- Mã nguồn OpenJDK `java.util.ArrayDeque`: đọc `addFirst`, `addLast`, `pollFirst`, `grow` (khoảng 60 dòng) để thấy mảng vòng ở mục 5.3.
