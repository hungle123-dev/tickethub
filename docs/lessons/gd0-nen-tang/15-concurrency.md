# G0.15 — Concurrency: race condition, khóa, deadlock, CAS

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (Sprint 3–4) |
| **Thời lượng** | Đọc 100–120 phút · Luyện tập 2–3 giờ · Áp dụng CONC-01 → CONC-03: 3 buổi |
| **Cần biết trước** | [G0.14 Hệ điều hành](14-he-dieu-hanh.md) (thread, heap chung, lập lịch) · [G0.03 Value object, entity](03-value-object-entity.md) (vì sao bất biến thì an toàn) · [G5.01 Unit test](../gd5-kiem-thu/01-unit-test.md) |
| **Dùng cho** | **CONC-01** tái hiện race · **CONC-02** khóa thô/mịn, deadlock · **CONC-03** optimistic locking (chính) · SEAT-03/SEAT-04 (xác nhận và hết hạn cùng lúc) · M3 [G4.07 khóa trong database](../gd4-backend/07-locking-db.md) · M8 khóa phân tán |
| **Roadmap** | GĐ0 — Concurrency: race condition, mutex, semaphore, deadlock |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Tái hiện** lỗi hai người cùng giữ ghế A1 với 100 thread, dùng `ExecutorService` và `CountDownLatch` làm vạch xuất phát, và **giải thích** vì sao lỗi hiếm khi hiện ra.
2. **Vẽ** lịch xen kẽ (interleaving) từng bước cho hai kiểu lỗi kinh điển: **check-then-act** và **read-modify-write**, rồi chỉ ra chúng nằm ở đâu trong class `Seat` thật.
3. **Sửa** bằng `synchronized` và `ReentrantLock`, và **chọn** độ mịn của khóa (một khóa cho cả sự kiện hay một khóa cho mỗi ghế) có lý do.
4. **Nêu** 4 điều kiện Coffman bằng ví dụ giữ nhiều ghế, **phá** deadlock bằng khóa theo thứ tự, và **đọc** deadlock trong thread dump.
5. **Giải thích** vấn đề nhìn thấy (visibility), quan hệ happens-before, và dùng `volatile` đúng chỗ.
6. **Viết** vòng lặp CAS có thử lại, optimistic locking với trường `version`, và **nhận ra** lỗi ABA.
7. **Viết** test concurrency đáng tin: lặp nhiều lần, kiểm tra bất biến, không treo.

## Bản đồ bài học

```
 1. Bài toán A1 ──► 2. Tạo "cùng lúc" ──► 3. Check-then-act ──► 4. Read-modify-write
                                                                        │
 8. Visibility ◄── 7. Deadlock ◄── 6. Độ mịn của khóa ◄── 5. Khóa (mutex)
     │
     ▼
 9. CAS ──► 10. Optimistic locking ──► 11. Semaphore, collection ──► 12. Test
                                                                        │
 17. Ôn tập ◄── 16. Phỏng vấn ◄── 15. Sai lầm ◄── 14. Áp dụng ◄── 13. Luyện tập
```

---

## 1. Bài toán: 100 người, một ghế A1

### 1.1. Tình huống

20:00:00 ngày 01/03/2027, **Rock Night** mở bán. Ghế **A1** (hàng đầu, giữa sân khấu) là ghế ai cũng muốn. Trong cùng một giây, **100 người bấm "giữ ghế A1"**.

Luật nghiệp vụ quan trọng nhất của TicketHub, ghi trong [class diagram M0](../../architecture/class-diagram-m0.md) mục 3.2: **không bao giờ bán một ghế hai lần**. Với ghế A1, điều đó nghĩa là: trong 100 người, **đúng một** người giữ được, 99 người nhận `SeatNotAvailableException`.

Code giữ ghế thật trong repo:

```java
public void hold() {
  if (status != AVAILABLE) {
    throw new SeatNotAvailableException(code, status);
  }
  status = HELD;
}
```

### 1.2. Cách "ngây thơ": tin vào test một luồng

`SeatTest` có test "giữ ghế đang `HELD` thì ném lỗi", và test xanh. Vậy code đúng?

Test đó chạy **trên một thread**: lời gọi thứ nhất xong hẳn rồi mới tới lời gọi thứ hai. Nó chứng minh logic đúng **khi chạy lần lượt**. Nó không nói gì về khi 100 lời gọi **đan xen** nhau.

### 1.3. Số liệu thật

Người viết chép đúng logic `hold()` ở trên vào một class thử, cho 100 thread cùng gọi trên **một** đối tượng, lặp lại nhiều vòng (cách làm ở mục 2 và bài 3 mục 13). Kết quả trên một máy Windows 6 CPU logic, JDK 21:

| Phiên bản | Số vòng | Số vòng có **hơn 1** người giữ được |
|---|---|---|
| Logic y hệt `Seat.hold()`, platform thread | 8.100 | **1** (vòng đó có 2 người thắng) |
| Logic y hệt `Seat.hold()`, virtual thread | 8.100 | **2** |
| Class `Seat` **thật** của repo, mỗi loại thread | 3.000 | **0** (không bắt được lần nào) |
| Thêm `Thread.yield()` giữa kiểm tra và ghi, platform thread | 100 | **98–99**; trong 44–69 vòng, **cả 100 người** đều "giữ thành công" |
| Thêm `Thread.yield()`, virtual thread | 100 | **86–90**, mỗi vòng 2–6 người thắng |

Hai điều rút ra:

1. Lỗi **có thật**, nhưng với code gốc thì **cực hiếm**: 3 lần trên 16.200 vòng với bản chép logic, và 0 lần trên 6.000 vòng với chính class `Seat` của repo. Bạn có thể chạy cả nghìn lần, thấy đúng hết, và yên tâm sai. "Không bắt được" khác hẳn "không có lỗi": mục 3.3 chứng minh lịch xấu tồn tại.
2. Chỉ cần khe hở giữa "kiểm tra" và "ghi" **rộng hơn một chút** (ở đây là `Thread.yield()`, ngoài đời là một lệnh gọi database, một dòng log, một lần GC dừng thế giới), lỗi xảy ra **gần như mọi lần**.

Con số trên máy bạn sẽ khác, phụ thuộc CPU, hệ điều hành, JDK, máy đang bận gì. Thứ không đổi là **hình dạng** của kết quả: code gốc hiếm khi sai, code có khe hở rộng sai thường xuyên, code đã đồng bộ hóa không bao giờ sai.

Phần còn lại của bài giải thích từng dòng trong bảng này.

---

## 2. Làm sao để 100 thread "cùng lúc"?

Muốn thấy lỗi, trước hết phải tạo được tình huống "nhiều người cùng bấm". Phần này là công cụ cho CONC-01.

### 2.1. `ExecutorService`: thuê một đội thợ

Tự `new Thread(...)` từng cái thì phải tự quản lý: chờ chúng xong, bắt lỗi của chúng. **`ExecutorService`** là một "đội thợ" có sẵn: bạn **nộp việc** (`submit`), nó lo phân việc cho thread.

```java
ExecutorService pool = Executors.newFixedThreadPool(100);       // 100 platform thread
ExecutorService virtual = Executors.newVirtualThreadPerTaskExecutor(); // mỗi việc một virtual thread
Future<?> f = pool.submit(() -> { /* việc */ return null; });
f.get();   // chờ việc xong; nếu việc ném lỗi, get() ném ExecutionException bọc lỗi đó
```

`Future.get()` quan trọng hơn bạn nghĩ. Nếu task ném một exception bất ngờ (ví dụ `NullPointerException` trong code thử của bạn) và bạn **không gọi** `get()`, lỗi đó **biến mất trong im lặng**. Test sẽ báo "1 người thắng" vì 99 thread kia chết vì lỗi khác, chứ không phải vì bị từ chối đúng cách.

Từ Java 19, `ExecutorService` là `AutoCloseable`: viết trong `try (...)` thì `close()` chờ mọi việc xong rồi mới đóng.

### 2.2. `CountDownLatch`: vạch xuất phát và tiếng súng

Nếu nộp 100 việc lần lượt, việc số 1 có thể chạy xong trước khi việc số 100 được nộp. Không ai tranh với ai cả.

Ví dụ đời thường: **cuộc thi chạy**. Trọng tài đợi **đủ người vào vạch**, rồi mới **bắn súng**. Không ai được chạy trước tiếng súng.

`CountDownLatch` là một bộ đếm lùi: `countDown()` giảm 1, `await()` đứng chờ tới khi bộ đếm về 0. Ta dùng **hai** cái:

- `ready = new CountDownLatch(N)`: mỗi người vào vạch thì đếm lùi 1. Trọng tài `await` cái này để biết đủ người.
- `start = new CountDownLatch(1)`: tiếng súng. Mọi người `await` cái này; trọng tài `countDown()` một lần là tất cả cùng được thả.

```java
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class StartGate {
  public static void main(String[] args) throws Exception {
    int runners = 4;
    CountDownLatch ready = new CountDownLatch(runners); // đếm người đã vào vạch
    CountDownLatch start = new CountDownLatch(1);       // tiếng súng
    long[] startedAt = new long[runners];

    try (ExecutorService pool = Executors.newFixedThreadPool(runners)) {
      List<Future<?>> futures = new ArrayList<>();
      for (int i = 0; i < runners; i++) {
        int id = i;
        futures.add(pool.submit(() -> {
          ready.countDown();     // "tôi đã vào vạch"
          start.await();         // đứng chờ tiếng súng
          startedAt[id] = System.nanoTime();
          return null;
        }));
      }
      ready.await();             // chờ đủ người vào vạch
      long gun = System.nanoTime();
      start.countDown();         // bắn súng: count 1 → 0, mọi người cùng được thả
      for (Future<?> f : futures) {
        f.get();                 // chờ xong, và ném lại lỗi nếu task lỗi
      }
      for (int i = 0; i < runners; i++) {
        System.out.printf("người %d xuất phát sau tiếng súng %d µs%n", i, (startedAt[i] - gun) / 1000);
      }
    }
  }
}
```

Trạng thái hai bộ đếm qua từng bước:

| Bước | `ready` | `start` | Các thread đang làm gì |
|---|---|---|---|
| Vừa tạo | 4 | 1 | Chưa có ai |
| 4 thread lần lượt `ready.countDown()` | 4 → 3 → 2 → 1 → 0 | 1 | Ai đếm xong thì đứng chờ ở `start.await()` |
| `main` qua `ready.await()` | 0 | 1 | Cả 4 đang chờ súng |
| `main` gọi `start.countDown()` | 0 | **0** | Cả 4 được đánh thức |

Chạy 3 lần trên máy người viết:

```
người 0 xuất phát sau tiếng súng 23 µs        người 0 ... 34 µs        người 0 ... 24 µs
người 1 xuất phát sau tiếng súng 39 µs        người 1 ... 152 µs       người 1 ... 39 µs
người 2 xuất phát sau tiếng súng 51 µs        người 2 ... 616 µs       người 2 ... 385 µs
người 3 xuất phát sau tiếng súng 231 µs       người 3 ... 664 µs       người 3 ... 408 µs
```

"Cùng lúc" thực ra lệch nhau **hàng chục tới hàng trăm micro giây**, vì hệ điều hành đánh thức từng thread một ([G0.14](14-he-dieu-hanh.md), mục 4). Trong khi đó, khe hở giữa "đọc `status`" và "ghi `HELD`" chỉ cỡ **nano giây**. Thread đầu tiên thường đã ghi xong `HELD` trước khi thread thứ hai kịp thức dậy. Đó là lý do dòng 1 của bảng 1.3 hiếm khi sai.

> ✅ **Tự kiểm tra 2:** Bỏ latch `ready`, chỉ giữ `start`. Chương trình còn đúng không? Còn "công bằng" không?
> <details><summary>Đáp án</summary>Vẫn chạy được: thread nào tới muộn sau tiếng súng thì thấy <code>start</code> đã về 0 và đi luôn. Nhưng mất ý nghĩa "cùng xuất phát": với pool platform thread, có thể <code>main</code> bắn súng khi một nửa số thread <b>còn chưa được tạo</b>. Số người thực sự tranh nhau ít đi, lỗi càng khó hiện. Latch <code>ready</code> bảo đảm mọi người đã đứng ở vạch.</details>

---

## 3. Race condition kiểu 1: check-then-act

### 3.1. Ví dụ đời thường: hai người cùng nhìn bảng "còn phòng"

Hai nhân viên lễ tân ở hai quầy cùng nhìn màn hình: "Phòng 101: trống". Cả hai cùng nói với khách của mình "dạ còn", rồi cùng ghi tên khách vào phòng 101. Tối đó hai đoàn khách đứng trước một cánh cửa.

Lỗi nằm ở **khoảng thời gian giữa "nhìn" và "ghi"**: trong khoảng đó, thông tin vừa nhìn thấy đã có thể cũ.

### 3.2. Lịch xen kẽ trên `Seat.hold()`

Chia `hold()` thành hai bước:

- **K** (kiểm tra): đọc `status`, so với `AVAILABLE`.
- **G** (ghi): `status = HELD`.

Một lịch xen kẽ gây lỗi:

| Thời điểm | Thread An | Thread Bình | `status` |
|---|---|---|---|
| t1 | **K**: đọc AVAILABLE, qua `if` | | AVAILABLE |
| t2 | | **K**: đọc AVAILABLE, qua `if` | AVAILABLE |
| t3 | **G**: ghi HELD → "An giữ thành công" | | HELD |
| t4 | | **G**: ghi HELD → "Bình giữ thành công" | HELD |

Cả hai được báo thành công. Điều đáng sợ: **trạng thái cuối cùng trông hoàn toàn bình thường** (`HELD`). Không có exception, không có log lỗi. Chỉ khi hai khách cầm vé đến cổng mới lộ ra.

Kiểu lỗi này gọi là **check-then-act**: quyết định dựa trên một lần kiểm tra, nhưng tới lúc hành động thì điều kiện đã không còn đúng.

### 3.3. Đếm tất cả các lịch có thể

Hai thread, mỗi thread 2 bước theo thứ tự cố định (K trước G). Có bao nhiêu cách xếp 4 bước? Chọn 2 trong 4 vị trí cho An: C(4,2) = **6** cách.

| # | Thứ tự | Kết quả |
|---|---|---|
| 1 | K_An G_An K_Bình G_Bình | ✅ An thắng, Bình bị từ chối |
| 2 | K_An K_Bình G_An G_Bình | ❌ cả hai thắng |
| 3 | K_An K_Bình G_Bình G_An | ❌ cả hai thắng |
| 4 | K_Bình K_An G_An G_Bình | ❌ cả hai thắng |
| 5 | K_Bình K_An G_Bình G_An | ❌ cả hai thắng |
| 6 | K_Bình G_Bình K_An G_An | ✅ Bình thắng |

**4 trên 6** lịch là sai! Vậy sao đo thật lại chỉ sai 3 trên 16.200 vòng?

Vì 6 lịch này **không xảy ra với xác suất ngang nhau**. Khoảng cách K→G trong một thread chỉ vài nano giây, còn hai thread thức dậy cách nhau hàng chục micro giây (mục 2.2). Gần như lúc nào cũng rơi vào lịch 1 hoặc 6. Chèn `Thread.yield()` vào giữa K và G là kéo dài khoảng cách đó, làm 4 lịch xấu trở nên phổ biến. Bài học: **lý luận đúng sai bằng cách liệt kê lịch xen kẽ, không bằng cách chạy thử vài lần**. Một lịch xấu tồn tại là có lỗi, dù nó hiếm đến đâu.

### 3.4. Cùng lỗi đó, ở chỗ nguy hiểm hơn: xác nhận và hết hạn cùng lúc

`confirm()` và `release()` trong `Seat` đều đi qua method `transition()`:

```java
private void transition(SeatStatus expected, SeatStatus target) {
  if (status != expected) {                                   // K
    throw new InvalidSeatTransitionException(code, status, target);
  }
  status = target;                                            // G
}
```

Cũng là check-then-act. Giả sử ở M3, việc nhả lượt giữ hết hạn chạy ở một thread nền. An giữ A1, lượt giữ hết hạn lúc 20:10:00. Đúng 20:09:59,999 An bấm "xác nhận":

| Thời điểm | Thread xác nhận của An: `confirm()` | Thread nhả hết hạn: `release()` | `status` |
|---|---|---|---|
| t1 | K: đọc HELD, đúng như mong đợi | | HELD |
| t2 | | K: đọc HELD, đúng như mong đợi | HELD |
| t3 | G: ghi BOOKED → tạo booking, gửi vé cho An | | BOOKED |
| t4 | | G: ghi **AVAILABLE** | **AVAILABLE** |
| t5 | | (sau đó) Cường giữ và mua A1 | ... |

Ghế **đã bán** cho An nhưng hiện `.` trên sơ đồ, và Cường mua được lần nữa. Đây là **bán trùng**, đúng thứ luật nghiệp vụ cấm. Lỗi này tinh vi hơn lỗi ở 3.2: hai thao tác **khác nhau** (`confirm` và `release`), viết ở hai story khác nhau (SEAT-04 và SEAT-03), mỗi cái đều đúng khi đứng riêng.

> 💬 **Nói thật:** ở M0, CLI chạy một thread và `expireHolds` được gọi ở đầu mỗi lệnh ([G0.09](09-heap.md), mục 11.5), nên lịch trên **chưa thể xảy ra**. Nó sẽ xảy ra khi có nhiều request đồng thời. Đó là lý do CONC-02 khóa ở cấp `Event`, bao trọn mọi thao tác đổi trạng thái ghế, chứ không vá riêng `hold()`.

### 3.5. Định nghĩa

- **Race condition**: tính đúng của chương trình **phụ thuộc vào thứ tự thời gian** mà các thread chạy, thứ tự mà ta không kiểm soát được.
- **Critical section** (vùng găng): đoạn code đọc và ghi dữ liệu chung, cần được chạy **trọn vẹn bởi một thread** tại một thời điểm. Ở đây là từ K tới G.
- **Atomic** (nguyên tử): một thao tác mà các thread khác chỉ có thể thấy **trước khi nó bắt đầu** hoặc **sau khi nó xong**, không bao giờ thấy ở giữa. Sửa race condition là làm cho K+G trở thành nguyên tử.
- **Data race** (thuật ngữ của Java Memory Model): hai thread truy cập cùng một biến, ít nhất một bên ghi, và không có quan hệ happens-before (mục 8) giữa hai truy cập. `Seat.status` hiện tại có data race.

Race condition và data race **không phải một**. Nếu đổi `status` thành `volatile`, data race biến mất, nhưng K và G vẫn là hai bước riêng, race condition vẫn còn nguyên. Ngược lại, mục 9 sẽ cho thấy cách hết cả hai.

---

## 4. Race condition kiểu 2: read-modify-write

### 4.1. `count++` không phải một bước

Như đã thấy ở [G0.14](14-he-dieu-hanh.md) mục 4.4, `count++` biên dịch thành **đọc, cộng, ghi**. Lịch xen kẽ:

| Thời điểm | Thread An | Thread Bình | `count` |
|---|---|---|---|
| t1 | đọc 41 | | 41 |
| t2 | | đọc 41 | 41 |
| t3 | cộng: 42 | cộng: 42 | 41 |
| t4 | ghi 42 | | 42 |
| t5 | | ghi 42 | **42** |

Hai lần tăng, nhưng giá trị chỉ tăng 1. Một lần tăng **bị mất**. Kiểu lỗi này gọi là **read-modify-write** (hay lost update): đọc giá trị, tính giá trị mới dựa trên nó, ghi đè, trong khi người khác cũng làm vậy.

### 4.2. Trong TicketHub ở đâu?

- **Sinh mã booking**: `return new BookingId("B" + nextId++);`. Hai booking cùng nhận mã `B42`, booking sau ghi đè booking trước trong `Map`.
- **Đếm ghế trống**: nếu `SeatMap` giữ một trường `available` và giảm nó mỗi lần giữ ghế (`available--`), con số sẽ lệch dần so với thực tế.
- **Đếm tổng doanh thu**: `revenue = revenue.plus(price)` với `Money` bất biến vẫn là read-modify-write: đọc `revenue`, tạo `Money` mới, ghi lại. Bất biến làm **từng đối tượng** an toàn, nhưng **biến** trỏ tới nó thì không.

### 4.3. Số liệu thật, và một cái bẫy khi đo

Chương trình: hai thread, mỗi thread gọi `counter.increment()` 1.000.000 lần, cùng xuất phát bằng latch, và cứ 256 lần thì gọi `Thread.yield()` để hai thread đan xen nhiều hơn.

```java
import java.util.concurrent.CountDownLatch;

public class CounterObj {
  static final class Counter {
    private int value;

    void increment() {
      value++;
    }

    int value() {
      return value;
    }
  }

  public static void main(String[] args) throws Exception {
    for (int run = 1; run <= 5; run++) {
      Counter counter = new Counter();
      CountDownLatch start = new CountDownLatch(1);
      Runnable task = () -> {
        try {
          start.await();
        } catch (InterruptedException e) {
          return;
        }
        for (int i = 0; i < 1_000_000; i++) {
          counter.increment();
          if ((i & 0xFF) == 0) {
            Thread.yield();
          }
        }
      };
      Thread a = new Thread(task);
      Thread b = new Thread(task);
      a.start();
      b.start();
      start.countDown();
      a.join();
      b.join();
      System.out.println("Lần " + run + ": " + counter.value());
    }
  }
}
```

Hai lần chạy trên máy người viết (mong đợi 2.000.000):

```
Lần 1: 1942701        Lần 1: 1998297
Lần 2: 1968824        Lần 2: 1999386
Lần 3: 2000000        Lần 3: 2000000
Lần 4: 1983587        Lần 4: 2000000
Lần 5: 1924260        Lần 5: 1999884
```

**Cái bẫy:** bỏ dòng `Thread.yield()` đi thì người viết chỉ thấy **lần 1** bị mất (1.926.773), còn **lần 2 trở đi luôn ra đúng 2.000.000**. Bug biến mất? Không. Đo kỹ hơn bằng `System.nanoTime()` cho thấy: sau khi JIT biên dịch, mỗi thread làm xong 1 triệu lần tăng chỉ trong **khoảng 18–52 µs** (nhanh tới mức không thể là 1 triệu lần đọc–ghi bộ nhớ riêng lẻ: trình biên dịch đã gộp vòng lặp lại), trong khi thread thứ hai thức dậy **muộn hơn vài mili giây**. Hai thread không hề chạy chồng lên nhau. Java Memory Model **cho phép** JIT làm vậy, vì code không có đồng bộ hóa nào. Bài học: **"chạy ra đúng" không chứng minh được gì**; kết quả còn phụ thuộc JIT đã biên dịch code tới đâu.

> ✅ **Tự kiểm tra 4:** (a) `available--` có phải read-modify-write không? (b) `holds.put(id, hold)` trên một `HashMap` dùng chung thì sao?
> <details><summary>Đáp án</summary>(a) Có: đọc, trừ 1, ghi. (b) Còn tệ hơn. <code>put</code> bên trong <code>HashMap</code> là cả chuỗi đọc–sửa–ghi trên mảng bucket, và khi resize nó chép toàn bộ bảng (<a href="07-hash-map-set.md">G0.07</a>). Hai thread cùng <code>put</code> có thể làm mất phần tử hoặc làm hỏng cấu trúc bên trong. <code>HashMap</code> không được thiết kế cho nhiều thread ghi.</details>

---

## 5. Khóa (mutex): mỗi lần một người

### 5.1. Ví dụ đời thường: phòng thử đồ một chìa khóa

Cửa hàng có một phòng thử đồ và **một chìa khóa** treo ở quầy. Ai cầm chìa mới được vào; người khác đứng xếp hàng. Ra thì trả chìa. Trong phòng có làm gì lâu (thử 10 bộ) cũng không ai chen vào được.

**Mutex** (mutual exclusion, loại trừ lẫn nhau) là chiếc chìa khóa đó: tại một thời điểm, **tối đa một thread** giữ nó.

### 5.2. `synchronized`

Mỗi đối tượng Java có sẵn một khóa gắn liền với nó (gọi là **monitor**, hay intrinsic lock). Từ khóa `synchronized` dùng khóa đó:

```java
static final class SynchronizedSeat {
  private SeatStatus status = SeatStatus.AVAILABLE;

  /** synchronized trên method = khóa chính đối tượng này (this). */
  public synchronized void hold() {
    if (status != SeatStatus.AVAILABLE) {
      throw new SeatNotAvailableException(status);
    }
    status = SeatStatus.HELD;
  }

  /** Đọc cũng phải khóa: xem mục 8. */
  public synchronized SeatStatus status() {
    return status;
  }
}
```

Lịch xen kẽ sau khi có khóa:

| Thời điểm | Thread An | Thread Bình | Khóa của ghế | `status` |
|---|---|---|---|---|
| t1 | lấy khóa ✔ | | An giữ | AVAILABLE |
| t2 | K: AVAILABLE | thử lấy khóa → **BLOCKED** | An giữ | AVAILABLE |
| t3 | G: HELD | (vẫn chờ) | An giữ | HELD |
| t4 | trả khóa (cả khi ném exception) | | trống | HELD |
| t5 | | lấy khóa ✔ | Bình giữ | HELD |
| t6 | | K: **HELD** → ném `SeatNotAvailableException`, trả khóa | trống | HELD |

Khe hở giữa K và G vẫn còn, nhưng **không ai vào được khe hở đó**. Người viết chạy phiên bản có `Thread.yield()` giữa K và G (bản "khe hở rộng" làm sai 98–99/100 vòng ở mục 1.3) nhưng thêm `synchronized`: **100/100 vòng đúng 1 người thắng**, với cả platform lẫn virtual thread.

Một số điều cần biết về `synchronized`:

- **Khóa cái gì?** Method thường: khóa `this`. Method `static`: khóa đối tượng `Class`. Khối `synchronized (obj) { ... }`: khóa `obj`. Hai thread chỉ loại trừ nhau khi khóa **cùng một đối tượng**. Khóa `this` của ghế A1 không chặn ai đang làm việc với ghế A2.
- **Reentrant** (vào lại được): thread đang giữ khóa của `x` gọi tiếp một method `synchronized` khác của `x` thì vào luôn, không tự chặn chính mình.
- **Tự trả khóa** khi ra khỏi khối, kể cả bằng exception. Không thể quên.
- **Bên trong:** khi không ai tranh, JVM lấy khóa bằng một lệnh CAS (mục 9) lên phần đầu đối tượng, rất rẻ. Khi có tranh chấp, thread phải chờ ở trạng thái `BLOCKED` và có thể phải nhờ hệ điều hành cho "ngủ" rồi đánh thức, đắt hơn nhiều.

### 5.3. `ReentrantLock`: khóa có thêm tính năng

```java
static final class LockSeat {
  private final ReentrantLock lock = new ReentrantLock();
  private SeatStatus status = SeatStatus.AVAILABLE;

  public void hold() {
    lock.lock();
    try {
      if (status != SeatStatus.AVAILABLE) {
        throw new SeatNotAvailableException(status);
      }
      status = SeatStatus.HELD;
    } finally {
      lock.unlock();   // LUÔN trong finally: exception cũng phải trả khóa
    }
  }
}
```

Kết quả đo: **100/100 vòng đúng 1 người thắng**, cả hai loại thread.

| | `synchronized` | `ReentrantLock` |
|---|---|---|
| Cú pháp | Gọn, tự trả khóa | Phải `unlock()` trong `finally`, quên là treo |
| Thử lấy rồi bỏ cuộc | Không | `tryLock()`, `tryLock(2, SECONDS)` |
| Chờ mà vẫn hủy được | Không | `lockInterruptibly()` |
| Công bằng (ai chờ trước được trước) | Không bảo đảm | `new ReentrantLock(true)`, đổi lại thông lượng thấp hơn |
| Nhiều điều kiện chờ | Một (`wait`/`notify`) | Nhiều `Condition` |
| Virtual thread chờ bên trong | Ghim carrier ở JDK 21–23; hết từ JDK 24 ([G0.14](14-he-dieu-hanh.md) mục 8.4) | Không ghim |

**Quy tắc chọn:** mặc định dùng `synchronized` vì không thể quên trả khóa. Chuyển sang `ReentrantLock` khi cần `tryLock` có thời hạn (mục 7.4) hoặc cần chờ hủy được.

### 5.4. Khóa có giá

- **Tuần tự hóa:** 100 người tranh A1 giờ xếp hàng từng người. Đó chính là điều ta muốn với A1, nhưng nếu vùng găng chứa việc chậm (gọi mạng, ghi file, in log nhiều), mọi người phải chờ theo. **Giữ vùng găng ngắn nhất có thể.**
- **Chi phí lấy/trả khóa** khi không tranh chấp cỡ vài chục nano giây (bảng độ trễ ở [G0.14](14-he-dieu-hanh.md) mục 7.1), không đáng kể so với một lệnh gọi database.
- **Nguy cơ deadlock** khi một thread cần nhiều khóa (mục 7).

---

## 6. Độ mịn của khóa: một khóa cho cả sự kiện, hay mỗi ghế một khóa?

### 6.1. Bài toán: giữ nhiều ghế, tất cả hoặc không

`Seat.hold()` có khóa riêng là chưa đủ. Luật của [SEAT-03](../../TicketHub-M0-Backlog.md): giữ A1, A2, A3 cho một nhóm bạn là **tất cả hoặc không**. Nếu kiểm tra từng ghế rồi giữ từng ghế, mỗi bước có khóa riêng, thì giữa lúc kiểm tra A3 và lúc giữ A1, người khác có thể đã lấy A1. Đây là check-then-act ở **cấp nhiều ghế**. Khóa phải bao trọn **cả nhóm ghế**.

Hơn nữa, `Event` còn giữ dữ liệu dùng chung khác: `PriorityQueue` các lượt giữ ([G0.09](09-heap.md)), bảng các `Hold`, hàng chờ `Waitlist`. Không cái nào an toàn đa luồng.

### 6.2. Ví dụ đời thường: siêu thị một cửa và siêu thị nhiều quầy

- **Khóa thô** (coarse-grained): siêu thị chỉ cho **một khách** vào mua tại một thời điểm. Đơn giản, không bao giờ có chuyện hai người giành một món. Nhưng người mua chai nước phải chờ người đang mua cả xe hàng.
- **Khóa mịn** (fine-grained): mỗi kệ hàng có người giữ riêng. Nhiều khách mua cùng lúc ở các kệ khác nhau. Nhưng một khách cần đồ ở 3 kệ phải xin phép 3 người giữ kệ, và hai khách có thể kẹt nhau (mục 7).

### 6.3. Hai phương án cho TicketHub

| | Khóa thô: một khóa cho mỗi `Event` | Khóa mịn: một khóa cho mỗi ghế |
|---|---|---|
| Cách làm | Mọi method đổi trạng thái của `Event` chạy dưới một khóa | Giữ nhiều ghế thì khóa từng ghế liên quan |
| Đúng đắn | Dễ chứng minh: mọi luật của `Event` (all-or-nothing, heap lượt giữ, hàng chờ) đều được bảo vệ | Khó hơn: các ghế được bảo vệ, nhưng heap lượt giữ, bảng `Hold`, hàng chờ **vẫn cần khóa riêng** |
| Song song | Người giữ A1 làm người giữ Z20 cùng sự kiện phải chờ. Hai sự kiện khác nhau thì không chặn nhau | Ghế khác nhau không chặn nhau |
| Deadlock | Không thể (chỉ một khóa) | Có thể, nếu không khóa theo thứ tự (mục 7) |
| Khớp với thiết kế | Đúng như [class diagram](../../architecture/class-diagram-m0.md) mục 3.2: "chỉ cần khóa theo từng `Event`" | Phải phá một phần ranh giới aggregate |

### 6.4. Khi nào khóa mịn **không** giúp gì?

Kịch bản CONC-01: **100 người cùng muốn A1**. Với khóa mịn, cả 100 người vẫn tranh **cùng một khóa** (khóa của A1). Khóa mịn chỉ có lợi khi các yêu cầu **rải trên nhiều ghế khác nhau**. Đó là kịch bản bạn phải đo thêm ở CONC-02, ngoài kịch bản "ghế nóng".

Trong một phép thử nhỏ của người viết (6 thread, 200 ghế, mỗi yêu cầu giữ 1–4 ghế ngẫu nhiên rồi nhả ra), khóa mịn cho thông lượng cao hơn khóa thô khoảng **1,7 đến 3,5 lần**, tùy lượng việc bên trong vùng găng. Đừng dùng con số này làm kết quả cho ADR của bạn: tự đo trên code của bạn (mục 14).

> 💬 **Nói thật:** ở M0, CLI có một người dùng, khóa thô là **đủ và đúng**. Ở M3 trở đi, trạng thái ghế nằm trong PostgreSQL và bạn sẽ khóa ở database ([G4.07](../gd4-backend/07-locking-db.md)), khóa trong bộ nhớ của một process không còn bảo vệ được gì khi có nhiều instance. CONC-02 làm cả hai cách để bạn **cảm nhận được đánh đổi** và học cách đo, không phải vì M0 cần khóa mịn.

---

## 7. Deadlock: hai người chờ nhau mãi mãi

### 7.1. Tình huống

Khóa mịn, mỗi ghế một `ReentrantLock`. An muốn giữ `[A1, A2]`, Bình muốn giữ `[A2, A1]` (cùng hai ghế, chỉ khác thứ tự trong yêu cầu). Mỗi người khóa ghế theo thứ tự mình nhập:

| Thời điểm | An | Bình | Khóa A1 | Khóa A2 |
|---|---|---|---|---|
| t1 | khóa A1 ✔ | | An | |
| t2 | | khóa A2 ✔ | An | Bình |
| t3 | chờ A2... | | An | Bình |
| t4 | | chờ A1... | An | Bình |
| t5 | (chờ mãi) | (chờ mãi) | An | Bình |

Ví dụ đời thường: hai xe gặp nhau giữa **cây cầu một làn**, không xe nào chịu lùi.

### 7.2. Chạy thật

Chương trình `DeadlockDemo` (bài 5 mục 13) cho An và Bình chạy đúng lịch trên, có `Thread.sleep(100)` sau mỗi lần khóa để lịch đó chắc chắn xảy ra. Sau 2 giây, nó hỏi JVM bằng `ThreadMXBean.findDeadlockedThreads()`:

```
An đã khóa A1
Bình đã khóa A2
DEADLOCK: An chờ java.util.concurrent.locks.ReentrantLock$NonfairSync@24aed80c đang bị Bình giữ
DEADLOCK: Bình chờ java.util.concurrent.locks.ReentrantLock$NonfairSync@3a52dba3 đang bị An giữ
```

Với một chương trình đang treo thật, bạn lấy **thread dump** bằng `jcmd <pid> Thread.print` (`pid` xem bằng lệnh `jps`). Với hai thread khóa bằng `synchronized`, JVM tự phát hiện và in:

```
Found one Java-level deadlock:
=============================
"An":
  waiting to lock monitor 0x000001e147940490 (object 0x000000062086ebe0, a java.lang.Object),
  which is held by "Binh"

"Binh":
  waiting to lock monitor 0x000001e147940570 (object 0x000000062086ebd0, a java.lang.Object),
  which is held by "An"
...
Found 1 deadlock.
```

Thread dump là công cụ số một khi app "đứng hình" mà CPU không chạy: đọc xem thread nào `BLOCKED`/`WAITING`, chờ khóa gì, ai đang giữ khóa đó. Đặt tên thread rõ ràng (như "An", "Bình" ở đây) giúp đọc dump nhanh hơn nhiều.

### 7.3. Bốn điều kiện Coffman

Năm 1971, Coffman và cộng sự chỉ ra deadlock chỉ có thể xảy ra khi **cả bốn** điều kiện sau cùng đúng:

| # | Điều kiện | Trong ví dụ A1/A2 | Phá bằng cách | Giá phải trả |
|---|---|---|---|---|
| 1 | **Loại trừ lẫn nhau**: tài nguyên chỉ một thread giữ được | Khóa A1 chỉ một người giữ | Không dùng khóa: CAS (mục 9) | Khó làm cho thao tác nhiều ghế |
| 2 | **Giữ và chờ**: đang giữ cái này, chờ thêm cái khác | An giữ A1, chờ A2 | Lấy **tất cả hoặc không**: `tryLock` từng ghế, thiếu một cái thì trả hết rồi thử lại | Có thể thử lại mãi (livelock), cần chờ ngẫu nhiên |
| 3 | **Không cướp được**: không ai giật khóa khỏi tay người khác | Bình không lấy được A1 từ An | `tryLock(timeout)`: chờ quá hạn thì **tự** trả khóa đang giữ | Yêu cầu có thể thất bại dù ghế trống, phải báo người dùng thử lại |
| 4 | **Chờ vòng tròn**: A chờ B, B chờ A | An chờ Bình, Bình chờ An | **Khóa theo thứ tự cố định** | Phải sắp xếp trước khi khóa; mọi code phải tuân theo |
| (bonus) | | | Một khóa duy nhất (khóa thô) | Mất song song (mục 6) |

Phá **một** điều kiện là đủ. Cách phổ biến nhất là phá điều kiện 4.

### 7.4. Khóa theo thứ tự: vì sao chắc chắn hết vòng tròn?

TicketHub có sẵn một thứ tự toàn phần cho ghế: `SeatCode` cài `Comparable` theo hàng rồi theo số (`A2 < A10 < B1`, xem `SeatCode.java`). Quy tắc: **mọi thread khóa ghế theo thứ tự tăng dần của `SeatCode`**, bất kể người dùng nhập theo thứ tự nào.

```java
List<SeatCode> ordered = requested.stream().sorted().toList(); // An và Bình đều ra [A1, A2]
for (SeatCode code : ordered) {
  locks.get(code).lock();
}
```

**Chứng minh ngắn:** giả sử vẫn có vòng chờ T1 → T2 → ... → Tk → T1, trong đó Ti đang giữ khóa `hᵢ` và chờ khóa `wᵢ` do T(i+1) giữ. Vì mỗi thread khóa theo thứ tự tăng dần, khóa nó đang chờ phải **lớn hơn** mọi khóa nó đang giữ: `hᵢ < wᵢ`. Mà `wᵢ` là một khóa T(i+1) đang giữ, nên `wᵢ ≤ h(i+1)` (với `h` là khóa lớn nhất mỗi thread giữ). Đi hết vòng: `h₁ < h₂ < ... < hₖ < h₁`. Vô lý. Vậy không thể có vòng chờ.

Chạy lại `DeadlockDemo` với thứ tự đã sắp xếp:

```
Bình đã khóa A1
Bình đã khóa A2
Bình giữ được [A2, A1]
An đã khóa A1
An đã khóa A2
An giữ được [A1, A2]
Không có deadlock.
```

Hai điểm tinh tế:

- **Thứ tự nào cũng được, miễn là mọi nơi dùng cùng một thứ tự.** Sắp theo chuỗi (`"A10" < "A2"`) cũng không deadlock, chỉ là khó đọc. `SeatCode.compareTo` có sẵn và đúng nghĩa nên dùng nó.
- **Thứ tự phải áp dụng cho cả khóa khác loại.** Ở use case `ConfirmBooking` (class diagram mục 3.3), nếu một chỗ khóa `Event` rồi khóa `Booking`, còn chỗ khác (`CancelBooking`) khóa `Booking` rồi khóa `Event`, bạn lại có vòng tròn. Quy ước luôn **`Event` trước, `Booking` sau**, và ghi vào ADR.

### 7.5. Phương án `tryLock` và livelock

```java
// Phá điều kiện 2 và 3: lấy đủ hoặc trả hết
boolean lockAll(List<ReentrantLock> wanted) {
  List<ReentrantLock> taken = new ArrayList<>();
  for (ReentrantLock lock : wanted) {
    if (lock.tryLock()) {
      taken.add(lock);
    } else {
      taken.reversed().forEach(ReentrantLock::unlock); // trả hết những gì đã lấy
      return false;                                    // gọi lại sau một khoảng chờ ngẫu nhiên
    }
  }
  return true;
}
```

Cái bẫy là **livelock**: An lấy A1, Bình lấy A2; cả hai thấy thiếu, cùng trả, cùng thử lại đúng lúc, lại kẹt... Hai người cứ nhường nhau ở cửa mãi không ai đi. Không treo, nhưng không ai tiến lên. Sửa bằng **chờ một khoảng ngẫu nhiên** trước khi thử lại. Với TicketHub, khóa theo thứ tự đơn giản hơn nhiều.

### 7.6. Các nguồn deadlock khác cần tránh

- **Gọi ra ngoài khi đang giữ khóa:** gọi listener, gọi service khác, gửi email. Bạn không biết code đó sẽ khóa gì.
- **Chờ một task khác trong cùng pool khi đang giữ khóa**, mà task kia cần chính khóa đó.
- **Khóa lồng nhau "vô tình"**: method `synchronized` của `Event` gọi method `synchronized` của `Waitlist`, còn chỗ khác thì ngược lại.

> ✅ **Tự kiểm tra 7:** An giữ `[A1, B2]`, Bình giữ `[B2, C3]`, Cường giữ `[C3, A1]`, khóa mịn **không** sắp thứ tự. Có deadlock được không? Sắp theo `SeatCode` thì mỗi người khóa theo thứ tự nào?
> <details><summary>Đáp án</summary>Có: An giữ A1 chờ B2, Bình giữ B2 chờ C3, Cường giữ C3 chờ A1, một vòng ba người. Sắp thứ tự: An [A1, B2], Bình [B2, C3], Cường [A1, C3]. Cường giờ phải lấy A1 trước C3, nên không thể vừa giữ C3 vừa chờ A1. Vòng bị phá.</details>

---

## 8. Visibility: ghi rồi mà thread khác không thấy

### 8.1. Tình huống: lệnh "ngừng bán" không có tác dụng

Ban tổ chức muốn tạm dừng bán vé Rock Night. Một thread worker xử lý yêu cầu trong vòng lặp `while (salesOpen)`. Thread quản trị đặt `salesOpen = false`. Worker có dừng không?

```java
public class Visibility {
  static boolean salesOpen = true; // thử thêm/bỏ volatile

  public static void main(String[] args) throws Exception {
    Thread worker = new Thread(() -> {
      long loops = 0;
      while (salesOpen) {
        loops++;
      }
      System.out.println("worker: thấy salesOpen = false sau " + loops + " vòng");
    });
    worker.setDaemon(true);
    worker.start();
    Thread.sleep(1000);
    salesOpen = false;
    System.out.println("main: đã đặt salesOpen = false");
    worker.join(3000);
    System.out.println("main: worker còn chạy? " + worker.isAlive());
  }
}
```

Chạy 3 lần trên máy người viết, cả 3 lần đều:

```
main: đã đặt salesOpen = false
main: worker còn chạy? true
```

Worker **không bao giờ** thấy giá trị mới. Thêm đúng một từ, `static volatile boolean salesOpen`:

```
main: đã đặt salesOpen = false
worker: thấy salesOpen = false sau 777109464 vòng
main: worker còn chạy? false
```

### 8.2. Vì sao?

Một cách giải thích hay gặp là "mỗi lõi CPU có cache riêng nên không thấy". Cách nói đó **không chính xác**: trên các CPU phổ biến, cache của các lõi được phần cứng giữ nhất quán với nhau. Nguyên nhân thật có hai tầng:

1. **Trình biên dịch (JIT)** thấy trong vòng lặp không ai ghi `salesOpen`, và không có đồng bộ hóa nào. Nó được phép đọc `salesOpen` **một lần** trước vòng lặp rồi giữ trong thanh ghi, biến vòng lặp thành `while (true)`. Đây là chuyện xảy ra trong ví dụ trên.
2. **CPU** cũng có thể đổi thứ tự đọc/ghi so với thứ tự trong code (ví dụ ghi nằm tạm trong store buffer của lõi trước khi tới cache).

Cả hai tối ưu này làm chương trình một luồng chạy nhanh hơn rất nhiều, nên không ai muốn cấm chúng. Thay vào đó, Java đưa ra một **hợp đồng**: **Java Memory Model** (JMM, chương 17 của Java Language Specification). JMM nói: thread B **chỉ chắc chắn thấy** điều thread A đã ghi nếu giữa hai việc đó có quan hệ **happens-before**.

### 8.3. Happens-before: các quy tắc

"X happens-before Y" nghĩa là: mọi thứ X đã ghi đều **nhìn thấy được** khi Y chạy, và không ai được đảo thứ tự để Y chạy "trước" X. Các quy tắc chính:

| # | Quy tắc | Ví dụ |
|---|---|---|
| 1 | Trong cùng một thread, lệnh trước happens-before lệnh sau | Bình thường như bạn vẫn nghĩ |
| 2 | **Trả khóa** happens-before mọi lần **lấy cùng khóa** đó sau này | An trả khóa ghế sau khi ghi HELD → Bình lấy khóa thì chắc chắn thấy HELD |
| 3 | **Ghi biến `volatile`** happens-before mọi lần **đọc biến đó** sau này | `salesOpen = false` → worker đọc thấy `false` |
| 4 | `thread.start()` happens-before mọi việc trong thread đó | Dữ liệu chuẩn bị trước `start()` thì thread mới thấy |
| 5 | Mọi việc trong thread happens-before lúc thread khác `join()` nó xong | Đọc kết quả sau `join()` là an toàn |
| 6 | Bắc cầu: X hb Y và Y hb Z thì X hb Z | |
| 7 | Gói `java.util.concurrent`: việc trước `submit` hb task chạy; `countDown()` hb lúc `await()` trả về; việc trong task hb lúc `Future.get()` trả về | Harness ở mục 2 an toàn nhờ quy tắc này |

Áp dụng cho harness CONC-01: `main` tạo `Seat` (status = AVAILABLE) rồi mới `submit`. Theo quy tắc 7, mọi task **chắc chắn thấy** ghế ở trạng thái AVAILABLE. Sau khi `f.get()` trả về, `main` **chắc chắn thấy** mọi thứ task đã ghi (ví dụ biến đếm `success`).

### 8.4. `volatile`: đủ cho cờ, không đủ cho đếm

`volatile` bảo đảm **nhìn thấy** và **không đổi thứ tự** quanh biến đó. Nó **không** biến chuỗi đọc–sửa–ghi thành nguyên tử. Người viết chạy hai thread, mỗi thread tăng 1.000.000 lần trên bốn kiểu biến:

```
run 2: plain=1,999,894 volatile=1,999,894 atomic=2,000,000 synchronized=2,000,000
run 5: plain=1,998,654 volatile=1,999,680 atomic=2,000,000 synchronized=2,000,000
```

`volatile int` vẫn mất lượt tăng. Lịch xen kẽ ở mục 4.1 vẫn y nguyên: cả hai thread đều **thấy đúng** giá trị 41, chỉ là thấy cùng lúc.

| Dùng `volatile` khi | Không đủ khi |
|---|---|
| Cờ bật/tắt một thread ghi, nhiều thread đọc (`salesOpen`, `shuttingDown`) | `count++`, `available--` |
| Công bố một đối tượng bất biến đã dựng xong (`volatile Config config`) | Kiểm tra rồi hành động (`if (status == AVAILABLE) status = HELD`) |

### 8.5. Áp vào `Seat` thật

- `status` là trường thường, không `volatile`, không khóa. Một thread hiển thị sơ đồ (`seat map`) đọc `status()` trong lúc thread khác vừa giữ ghế, **có thể thấy giá trị cũ**, in `.` cho một ghế đã `H`.
- Sửa `hold()` bằng `synchronized` mà **quên** `status()` là lỗi rất phổ biến. Quy tắc 2 chỉ có tác dụng khi **cả bên ghi lẫn bên đọc** cùng lấy một khóa.
- `code` là `final`. JMM có quy tắc riêng cho trường `final`: thread nào thấy được tham chiếu tới đối tượng (dựng xong mà không để lộ `this` trong constructor) thì thấy đúng giá trị trường `final`. Đây là một lý do nữa để value object như `SeatCode`, `Money` có mọi trường `final`.

> ✅ **Tự kiểm tra 8:** Bạn sửa `Seat` thành `private volatile SeatStatus status;` và giữ nguyên `hold()`. Đã hết lỗi giữ trùng chưa?
> <details><summary>Đáp án</summary>Chưa. Data race hết (mọi thread thấy giá trị mới nhất), nhưng K và G vẫn là hai bước tách rời. Hai thread vẫn có thể cùng đọc AVAILABLE trước khi ai kịp ghi. Cần khóa hoặc CAS để K+G thành một bước nguyên tử.</details>

---

## 9. Atomic và CAS: kiểm tra và ghi trong một bước

### 9.1. Ví dụ đời thường: "chỉ đổi nếu vẫn như tôi thấy"

Bạn sửa một trang wiki. Lúc bấm Lưu, hệ thống kiểm tra: "trang có còn đúng là bản bạn đã mở không?". Nếu ai đó đã sửa trong lúc bạn gõ, hệ thống **từ chối** và bảo bạn tải lại. Không có khóa nào, không ai phải xếp hàng chờ ai, nhưng cũng không ai ghi đè mất công của ai.

### 9.2. Định nghĩa

**Compare-And-Swap (CAS)**: "nếu giá trị hiện tại **vẫn bằng** `expected` thì đổi thành `newValue` và báo thành công; nếu không thì không làm gì và báo thất bại". Điểm mấu chốt: CPU thực hiện cả "so sánh" lẫn "ghi" trong **một lệnh nguyên tử** (trên x86 là `lock cmpxchg`), nên không ai chen vào giữa được. Các class `AtomicInteger`, `AtomicLong`, `AtomicReference` trong `java.util.concurrent.atomic` dùng lệnh này.

### 9.3. `Seat.hold()` bằng CAS

```java
static final class CasSeat {
  private final AtomicReference<SeatStatus> status =
      new AtomicReference<>(SeatStatus.AVAILABLE);

  public void hold() {
    SeatStatus witness = status.compareAndExchange(SeatStatus.AVAILABLE, SeatStatus.HELD);
    if (witness != SeatStatus.AVAILABLE) {
      throw new SeatNotAvailableException(witness);
    }
  }
}
```

K và G giờ là **một** lệnh. Kết quả đo: **100/100 vòng đúng 1 người thắng**, cả hai loại thread.

Vì sao dùng `compareAndExchange` (có từ Java 9) thay vì `compareAndSet`? `compareAndSet` chỉ trả `true`/`false`. Nếu thất bại rồi mới gọi `status.get()` để ghi vào thông báo lỗi, giá trị đọc lần hai có thể đã khác (ghế vừa được nhả, thông báo thành "ghế không còn trống, trạng thái: AVAILABLE", rất khó hiểu). `compareAndExchange` trả về **chính giá trị nó đã nhìn thấy** lúc so sánh (gọi là witness), đúng lý do thất bại.

### 9.4. Vòng lặp CAS: khi giá trị mới phụ thuộc giá trị cũ

Với `count++`, giá trị mới phụ thuộc giá trị cũ. Mẫu chuẩn là **đọc → tính → CAS → thất bại thì làm lại**:

```java
import java.util.concurrent.atomic.AtomicInteger;

public class CasCounter {
  private final AtomicInteger value = new AtomicInteger();
  private final AtomicInteger failedCas = new AtomicInteger();

  int increment() {
    while (true) {
      int current = value.get();                 // 1. đọc
      int next = current + 1;                    // 2. tính
      if (value.compareAndSet(current, next)) {  // 3. ghi NẾU vẫn là current
        return next;
      }
      failedCas.incrementAndGet();               // có người chen vào: thử lại
    }
  }

  public static void main(String[] args) throws Exception {
    CasCounter c = new CasCounter();
    Runnable task = () -> {
      for (int i = 0; i < 1_000_000; i++) {
        c.increment();
      }
    };
    Thread a = new Thread(task);
    Thread b = new Thread(task);
    a.start();
    b.start();
    a.join();
    b.join();
    System.out.println("value = " + c.value.get() + ", số lần CAS thất bại = " + c.failedCas.get());
  }
}
```

Lịch xen kẽ của lịch xấu ở mục 4.1, giờ với CAS:

| Thời điểm | Thread An | Thread Bình | `value` |
|---|---|---|---|
| t1 | đọc 41 | | 41 |
| t2 | | đọc 41 | 41 |
| t3 | CAS(41 → 42): ✔ | | 42 |
| t4 | | CAS(41 → 42): ✘ vì giá trị đã là 42 | 42 |
| t5 | | đọc lại 42, CAS(42 → 43): ✔ | 43 |

Ba lần chạy trên máy người viết: `value` luôn đúng 2.000.000; số lần CAS thất bại là **0**, **242.582**, **0**. Lần có 242.582 là lần hai thread thật sự chạy chồng lên nhau; hai lần kia, như ở mục 4.3, một thread đã xong trước khi thread kia kịp bắt đầu. Kết quả luôn đúng, chỉ có công sức bỏ ra là khác nhau.

Trong thực tế bạn dùng `incrementAndGet()` có sẵn, không tự viết vòng lặp. Nhưng hiểu vòng lặp này là hiểu optimistic locking (mục 10).

### 9.5. CAS so với khóa

| | Khóa | CAS |
|---|---|---|
| Khi tranh chấp | Thread thua **đứng chờ** (có thể bị cho ngủ) | Thread thua **làm lại ngay**, tốn CPU |
| Deadlock | Có thể | Không (không có khóa) |
| Phạm vi | Bảo vệ được cả một đoạn code dài, nhiều biến | Chỉ **một** biến (một tham chiếu) mỗi lần CAS |
| Tốt khi | Vùng găng dài, nhiều biến, tranh chấp cao | Thao tác ngắn trên một biến, tranh chấp vừa phải |

Giới hạn "một biến" là lý do ta không dùng CAS cho "giữ A1, A2, A3 tất cả hoặc không": ba ghế là ba biến. Muốn CAS được thì phải gom trạng thái cả nhóm vào **một** đối tượng bất biến rồi CAS tham chiếu tới nó, với cái giá là mỗi lần đổi một ghế phải tạo lại cả đối tượng lớn.

### 9.6. Lỗi ABA

Quay lại cuộc đua giữa xác nhận và hết hạn ở mục 3.4, giờ viết bằng CAS trên `status`:

1. Thread xác nhận của An đọc `status` = **HELD** (lượt giữ của An), chuẩn bị CAS(HELD → BOOKED).
2. Trước khi nó kịp CAS: lượt giữ của An hết hạn (HELD → **AVAILABLE**), rồi Bình giữ A1 (AVAILABLE → **HELD**).
3. CAS(HELD → BOOKED) của An **thành công**, vì giá trị hiện tại đúng là HELD.

An được bán ghế mà **Bình** đang giữ. Đây là lỗi **ABA**: giá trị đi từ A sang B rồi về lại A, CAS chỉ so giá trị nên tưởng "chưa ai đụng vào". `SeatStatus.HELD` không phân biệt được "HELD của An" và "HELD của Bình".

Cách sửa: thêm **số phiên bản** tăng mỗi lần đổi. Cùng là HELD, nhưng (HELD, v5) khác (HELD, v7). Chạy thử kịch bản trên một thread (để lịch xen kẽ được cố định):

```java
import java.util.concurrent.atomic.AtomicReference;

public class AbaDemo {
  enum SeatStatus { AVAILABLE, HELD, BOOKED }

  record SeatState(SeatStatus status, long version) {
    SeatState next(SeatStatus target) {
      return new SeatState(target, version + 1);
    }
  }

  public static void main(String[] args) {
    // Chỉ so trạng thái
    AtomicReference<SeatStatus> status = new AtomicReference<>(SeatStatus.HELD);
    SeatStatus seenByConfirm = status.get();                         // An xác nhận: thấy HELD
    status.compareAndSet(SeatStatus.HELD, SeatStatus.AVAILABLE);     // lượt giữ của An hết hạn
    status.compareAndSet(SeatStatus.AVAILABLE, SeatStatus.HELD);     // Bình giữ A1
    boolean ok1 = status.compareAndSet(seenByConfirm, SeatStatus.BOOKED);
    System.out.println("Chỉ so trạng thái: xác nhận của An thành công? " + ok1 + " → " + status.get());

    // So cả phiên bản
    AtomicReference<SeatState> state = new AtomicReference<>(new SeatState(SeatStatus.HELD, 5));
    SeatState seen = state.get();                                    // An thấy (HELD, v5)
    state.set(state.get().next(SeatStatus.AVAILABLE));               // hết hạn → (AVAILABLE, v6)
    state.set(state.get().next(SeatStatus.HELD));                    // Bình giữ → (HELD, v7)
    boolean ok2 = state.compareAndSet(seen, seen.next(SeatStatus.BOOKED));
    System.out.println("So cả phiên bản: xác nhận của An thành công? " + ok2 + " → " + state.get());
  }
}
```

Kết quả:

```
Chỉ so trạng thái: xác nhận của An thành công? true → BOOKED
So cả phiên bản: xác nhận của An thành công? false → SeatState[status=HELD, version=7]
```

**Chi tiết quan trọng về `AtomicReference`:** `compareAndSet` so sánh bằng `==` (cùng một đối tượng), **không** dùng `equals`. Với `enum`, mỗi hằng chỉ có một đối tượng nên `==` cũng là so giá trị, và ABA xảy ra như trên. Với `record SeatState`, mỗi lần đổi tạo đối tượng mới, nên ngay cả khi hai `SeatState` có cùng nội dung, CAS cũng chỉ thành công nếu bạn đưa đúng **đối tượng đã đọc ra**. Hệ quả: luôn CAS với chính tham chiếu lấy từ `get()`, đừng tự `new SeatState(...)` làm giá trị `expected`. JDK cũng có `AtomicStampedReference` (cặp tham chiếu + số đóng dấu) cho đúng bài toán ABA.

---

## 10. Optimistic locking với `version` (CONC-03)

### 10.1. Ví dụ đời thường: `git push` bị từ chối

Bạn đã quen với optimistic locking dù chưa biết tên: `git push` bị từ chối với thông báo "non-fast-forward" vì ai đó đã push trước bạn. Git không **khóa** nhánh khi bạn đang code (bi quan). Nó để mọi người làm thoải mái, chỉ kiểm tra **lúc ghi**: "nhánh trên server có còn ở commit bạn đã dựa vào không?". Không còn thì bạn `pull`, xem lại, rồi thử push lần nữa.

- **Pessimistic locking** (khóa bi quan): giả định sẽ có tranh chấp, nên **khóa trước** rồi mới làm (mục 5).
- **Optimistic locking** (khóa lạc quan): giả định tranh chấp hiếm, nên **cứ làm**, đến lúc ghi thì **kiểm tra phiên bản**; nếu đã có người đổi thì đọc lại và thử lại, hoặc báo thất bại.

### 10.2. Thiết kế

Gom trạng thái và phiên bản thành một đối tượng bất biến, CAS cả đối tượng:

```
SeatState (record, bất biến)
├── SeatStatus status
└── long version      ← tăng 1 mỗi lần đổi trạng thái

Seat
└── AtomicReference<SeatState> state
```

Mỗi thao tác: (1) đọc ảnh chụp `current`, (2) kiểm tra luật nghiệp vụ **trên ảnh chụp đó**, (3) tạo `next` với `version + 1`, (4) CAS(`current` → `next`). CAS thất bại nghĩa là ai đó đã đổi ghế kể từ lúc bạn đọc.

### 10.3. Thử lại bao nhiêu lần?

Đây là câu hỏi thiết kế thật, không có đáp án sẵn:

- CAS thất bại, đọc lại, thấy ghế giờ là HELD: luật nghiệp vụ sai, **ném `SeatNotAvailableException`**, không thử lại. Đây là trường hợp phổ biến nhất khi 100 người tranh A1: người thua chỉ thử thêm **một** lần rồi bị từ chối.
- CAS thất bại, đọc lại, ghế **vẫn** AVAILABLE (ai đó đổi một thứ khác rồi đổi lại, hoặc sau này `Seat` có thêm trường khác bị sửa): thử lại có ý nghĩa.
- **Luôn đặt giới hạn** số lần thử (ví dụ 3), quá thì báo lỗi "hệ thống đang bận, thử lại". Vòng lặp vô hạn dưới tải cao là CPU 100%.

Người viết chạy 100 vòng × 100 thread trên một bản `Seat` có version (kèm `Thread.yield()` để nới khe hở): **100/100 vòng đúng 1 người thắng**, tổng số lần CAS thất bại là **7.074** với platform thread và **122** với virtual thread. Mỗi lần thất bại là một lần đọc lại vô ích: đó là cái giá của "lạc quan" khi tranh chấp cao.

### 10.4. So sánh, và chuyện gì đến ở M3

| | Pessimistic (khóa trước) | Optimistic (kiểm tra phiên bản lúc ghi) |
|---|---|---|
| Giả định | Tranh chấp thường xuyên | Tranh chấp hiếm |
| Trong bộ nhớ | `synchronized`, `ReentrantLock` | `AtomicReference` + `version` + CAS |
| Trong database (M3) | `SELECT ... FOR UPDATE` | `UPDATE seat SET status = 'HELD', version = version + 1 WHERE id = ? AND version = ?`; số dòng cập nhật bằng 0 nghĩa là xung đột |
| Khi thua | Chờ tới lượt | Thất bại ngay, thử lại hoặc báo lỗi |
| Hợp với | Ghế nóng trong flash sale | Phần lớn thao tác thường ngày: mỗi người sửa dữ liệu khác nhau |
| Nguy cơ | Deadlock, chờ lâu | Thử lại liên tục khi tranh chấp cao |

CONC-03 làm phiên bản trong bộ nhớ để khi tới [G4.07](../gd4-backend/07-locking-db.md), câu `UPDATE ... WHERE version = ?` chỉ là cùng một ý tưởng ở chỗ khác.

---

## 11. Semaphore và collection an toàn đa luồng

### 11.1. Semaphore: tối đa N người cùng lúc

Ví dụ đời thường: **bãi xe 50 chỗ** với bảng điện tử đếm chỗ trống. Hết chỗ thì xe sau chờ ở cổng. Mutex là bãi xe **1 chỗ**.

```java
Semaphore paymentSlots = new Semaphore(20);   // cổng thanh toán chỉ chịu 20 lời gọi đồng thời

void pay(Booking booking) throws InterruptedException {
  paymentSlots.acquire();        // lấy một chỗ; hết thì chờ
  try {
    callPaymentGateway(booking);
  } finally {
    paymentSlots.release();      // luôn trả chỗ
  }
}
```

Dùng để **giới hạn số việc đồng thời** tới một tài nguyên khan hiếm. Với virtual thread ([G0.14](14-he-dieu-hanh.md) mục 8.4), đây là cách đúng để giới hạn, thay cho việc gom thread vào pool nhỏ. Liên quan tới mẫu bulkhead ở [G9.04](../gd9-system-design/04-rate-limiting-resilience.md).

### 11.2. Collection an toàn đa luồng

| Không an toàn | An toàn | Ghi chú |
|---|---|---|
| `HashMap` | `ConcurrentHashMap` | Dùng cho `eventId → Event` (SEAT-01) khi có nhiều request |
| `ArrayList` | `CopyOnWriteArrayList` | Chỉ khi đọc rất nhiều, ghi rất ít: mỗi lần ghi chép cả mảng |
| `ArrayDeque` | `ConcurrentLinkedQueue`, `LinkedBlockingQueue` | Hàng đợi giữa các thread |
| `PriorityQueue` | `PriorityBlockingQueue` | Xem [G0.09](09-heap.md) mục 9.2 |

⚠️ Collection an toàn chỉ bảo đảm **từng lời gọi** là nguyên tử. **Chuỗi** lời gọi vẫn là check-then-act:

```java
if (!events.containsKey(id)) {      // K
  events.put(id, newEvent);         // G: thread khác có thể đã put giữa K và G
}
events.putIfAbsent(id, newEvent);                   // ✅ một thao tác nguyên tử
events.computeIfAbsent(id, key -> createEvent(key)); // ✅ tạo đúng một lần
```

Hàng chờ SEAT-07 có luật "mỗi khách tối đa một vị trí" (glossary). `if (!members.contains(c)) { members.add(c); queue.add(c); }` cũng là check-then-act, và còn đổi **hai** cấu trúc cùng lúc. Một collection an toàn không cứu được; cần khóa bao cả hai (khóa của `Event`).

---

## 12. Test concurrency sao cho đáng tin

### 12.1. Nguyên tắc

1. **Xuất phát cùng lúc:** hai latch `ready` và `start` (mục 2.2).
2. **Lặp nhiều lần:** một lần xanh không nói lên gì (mục 1.3, 4.3). CONC-02 yêu cầu chạy 100 lần.
3. **Kiểm tra bất biến, không kiểm tra lịch chạy:** "đúng 1 người thắng", "99 người nhận `SeatNotAvailableException`", "trạng thái cuối là HELD". Không assert "thread 3 thắng".
4. **Gọi `Future.get()`** để lỗi bất ngờ trong task làm test đỏ (mục 2.1).
5. **Đặt giới hạn thời gian:** deadlock làm test treo mãi, CI chờ tới khi hết giờ. Có giới hạn thì test đỏ nhanh, kèm thông tin.
6. **Không dùng `Thread.sleep` để "đợi cho chắc"** trong test thật. Dùng latch, `join`, `Future.get`.
7. **Test phải đỏ được.** Trước khi sửa, chạy test với bản lỗi (có khe hở rộng) để chắc nó bắt được lỗi. Test chưa từng đỏ là test chưa chứng minh gì.

### 12.2. Khung test với JUnit

```java
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Timeout;

class ConcurrentHoldTest {

  private static final int PEOPLE = 100;

  @RepeatedTest(100)                       // CONC-02: chạy 100 lần
  @Timeout(value = 10, unit = TimeUnit.SECONDS)
  void onlyOnePersonCanHoldTheSameSeat() throws Exception {
    var seat = newSeatUnderTest();          // MỘT ghế dùng chung
    var ready = new CountDownLatch(PEOPLE);
    var start = new CountDownLatch(1);
    var wins = new AtomicInteger();
    var rejections = new AtomicInteger();

    try (ExecutorService pool = Executors.newFixedThreadPool(PEOPLE)) {
      List<Future<?>> futures = new ArrayList<>();
      for (int i = 0; i < PEOPLE; i++) {
        futures.add(pool.submit(() -> {
          ready.countDown();
          start.await();
          try {
            seat.hold();
            wins.incrementAndGet();
          } catch (SeatNotAvailableException e) {
            rejections.incrementAndGet();
          }
          return null;
        }));
      }
      ready.await();
      start.countDown();
      for (Future<?> f : futures) {
        f.get();
      }
    }

    assertThat(wins.get()).isEqualTo(1);
    assertThat(rejections.get()).isEqualTo(PEOPLE - 1);
  }
}
```

(`newSeatUnderTest()` và các kiểu `Seat`, `SeatNotAvailableException` là phần bạn nối vào code của mình.)

### 12.3. Khi nào cần công cụ mạnh hơn?

Test lặp như trên chỉ **tăng khả năng** bắt lỗi, không chứng minh không có lỗi. OpenJDK có **jcstress** (Java Concurrency Stress tests), công cụ chuyên chạy một đoạn code hàng triệu lần với nhiều cách xen kẽ và đếm từng kết quả. Ở M0 chưa cần; biết là có để tra khi gặp bug concurrency "ma" ở công việc thật.

---

## 13. Luyện tập

Viết file nháp **ngoài repo**, chạy bằng `java TenFile.java`. Khi cần cờ JVM: `java -Xint TenFile.java`.

### 13.1. Các bài

| Bài | Việc | Ôn lại mục | Kết quả mong đợi để tự đối chiếu |
|---|---|---|---|
| 1 | **Trên giấy:** liệt kê 6 lịch xen kẽ của `confirm()` và `release()` trên cùng ghế HELD (mỗi bên K rồi G). Lịch nào làm ghế đã bán quay về AVAILABLE? | 3.3, 3.4 | 4 lịch xấu: hai bên cùng qua K. Trong đó 2 lịch kết thúc ở AVAILABLE (release ghi sau), 2 lịch kết thúc ở BOOKED nhưng release đã "thành công" giả |
| 2 | Chạy `CounterObj` (mục 4.3), rồi bỏ `Thread.yield()`, rồi chạy với `-Xint` (tắt JIT) | 4.3 | Có yield: phần lớn các lần < 2.000.000. Không yield: thường chỉ lần đầu sai. `-Xint`: sai ở một số lần (người viết thấy 1 đến 4 trên 5 lần), vì không còn JIT gộp vòng lặp, nhưng hai thread vẫn không phải lúc nào cũng chạy chồng lên nhau |
| 3 | Viết harness CONC-01 thu nhỏ: `LabSeat` chép logic `Seat.hold()`, 100 thread, hai latch, lặp nhiều vòng, in **phân bố** số người thắng mỗi vòng. Thử bản gốc và bản có `Thread.yield()` giữa K và G, với cả platform và virtual thread | 1.3, 2 | Bản gốc: gần như mọi vòng có 1 người thắng. Bản có yield: đa số vòng > 1 người, platform thread có thể tới 100 |
| 4 | Sửa `LabSeat` bằng ba cách: `synchronized`, `ReentrantLock`, `AtomicReference` + `compareAndExchange`. Chạy lại harness, **giữ nguyên** `Thread.yield()` (trừ bản CAS) | 5, 9.3 | Mọi vòng đúng 1 người thắng |
| 5 | Viết `DeadlockDemo`: hai thread khóa `[A1, A2]` và `[A2, A1]`, ngủ 100 ms sau mỗi lần khóa, rồi gọi `ThreadMXBean.findDeadlockedThreads()`. Sau đó sắp `SeatCode` trước khi khóa | 7.2, 7.4 | Bản đầu in 2 dòng DEADLOCK; bản sắp thứ tự in "Không có deadlock." |
| 6 | Chạy `Visibility` (mục 8.1) có và không có `volatile`. Thử thêm: không `volatile` nhưng trong vòng lặp gọi `Thread.onSpinWait()` hoặc in ra màn hình | 8.1, 8.2 | Không `volatile`: worker không dừng. Có `volatile`: dừng. Bản có `onSpinWait()` hoặc in ra màn hình: trên máy người viết đều dừng, nhưng đó là **may mắn, không được bảo đảm** |
| 7 | **Trên giấy rồi code:** viết `VersionedSeat.hold()` theo mục 10.2 với tối đa 3 lần thử. Thêm `confirm(long expectedVersion)` chỉ thành công nếu phiên bản còn khớp. Viết lại kịch bản ABA của mục 9.6 cho nó | 9.6, 10 | Kịch bản ABA: `confirm` thất bại vì phiên bản đã là 7 |

### 13.2. Gợi ý

<details>
<summary>💡 Gợi ý</summary>

- **Bài 1:** gọi C_K, C_G cho confirm và R_K, R_G cho release. Lịch xấu là lịch có cả C_K và R_K đứng trước cả C_G và R_G. Trạng thái cuối do bên ghi **sau cùng** quyết định.
- **Bài 3:** mỗi vòng tạo **một `LabSeat` mới** và hai latch mới; dùng **chung** một `ExecutorService` cho mọi vòng (tạo pool 100 thread mỗi vòng rất chậm). Phân bố in bằng `TreeMap<Integer, Integer>`: số người thắng → số vòng.
- **Bài 4:** bản CAS không cần (và không thể chèn) `yield` vào giữa, vì K và G là một lệnh.
- **Bài 5:** cho thread `setDaemon(true)` để chương trình thoát được dù hai thread còn kẹt. `List.reversed()` (Java 21) tiện cho việc trả khóa theo thứ tự ngược.
- **Bài 6:** `System.out.println` bên trong có khóa (`synchronized`), nên thường "vô tình" tạo đồng bộ hóa. JMM không hứa gì cả: đừng dựa vào nó.
- **Bài 7:** `confirm` so `expectedVersion` với `current.version()` của ảnh chụp, rồi CAS đúng ảnh chụp đó.

</details>

### 13.3. Lời giải

<details>
<summary>🔑 Lời giải Bài 1</summary>

| # | Lịch | Kết quả |
|---|---|---|
| 1 | C_K C_G R_K R_G | ✅ confirm thắng (BOOKED); release thấy BOOKED, ném `InvalidSeatTransitionException` |
| 2 | C_K R_K C_G R_G | ❌ cả hai "thành công", cuối cùng **AVAILABLE**: ghế đã bán bị trả lại |
| 3 | C_K R_K R_G C_G | ❌ cả hai "thành công", cuối cùng BOOKED nhưng hệ thống tưởng lượt giữ đã hết hạn (có thể đã cho người trong hàng chờ giữ ghế) |
| 4 | R_K C_K C_G R_G | ❌ như 2: cuối cùng AVAILABLE |
| 5 | R_K C_K R_G C_G | ❌ như 3: cuối cùng BOOKED |
| 6 | R_K R_G C_K C_G | ✅ release thắng (AVAILABLE); confirm thấy AVAILABLE, ném lỗi (đúng: lượt giữ đã hết hạn) |

Lịch 3 và 5 nhìn trạng thái cuối thì "đúng", nhưng hai thao tác cùng tin mình đã thành công, nên mọi việc đi kèm (tạo booking, chuyển ghế cho hàng chờ) đều đã chạy. Đó là lý do phải kiểm tra **bất biến**, không chỉ nhìn trạng thái cuối.

</details>

<details>
<summary>🔑 Lời giải Bài 3–4 (harness đầy đủ, chỉ mở sau khi tự làm)</summary>

```java
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

public class RaceLab {

  enum SeatStatus { AVAILABLE, HELD, BOOKED }

  static final class SeatNotAvailableException extends RuntimeException {
    SeatNotAvailableException(SeatStatus status) {
      super("Ghế không còn trống (trạng thái: " + status + ")");
    }
  }

  interface LabSeat {
    void hold();
  }

  /** Bản sao đúng logic Seat.hold() trong repo. */
  static final class PlainSeat implements LabSeat {
    private SeatStatus status = SeatStatus.AVAILABLE;

    @Override
    public void hold() {
      if (status != SeatStatus.AVAILABLE) {
        throw new SeatNotAvailableException(status);
      }
      status = SeatStatus.HELD;
    }
  }

  /** Như PlainSeat, nhưng nới rộng khe hở giữa kiểm tra và ghi. CHỈ dùng để thử. */
  static final class WideGapSeat implements LabSeat {
    private SeatStatus status = SeatStatus.AVAILABLE;

    @Override
    public void hold() {
      if (status != SeatStatus.AVAILABLE) {
        throw new SeatNotAvailableException(status);
      }
      Thread.yield(); // mời bộ lập lịch cho thread khác chạy ngay tại khe hở
      status = SeatStatus.HELD;
    }
  }

  static final class SynchronizedSeat implements LabSeat {
    private SeatStatus status = SeatStatus.AVAILABLE;

    @Override
    public synchronized void hold() {
      if (status != SeatStatus.AVAILABLE) {
        throw new SeatNotAvailableException(status);
      }
      Thread.yield(); // khe hở vẫn còn, nhưng không ai vào được
      status = SeatStatus.HELD;
    }

    public synchronized SeatStatus status() {
      return status;
    }
  }

  static final class LockSeat implements LabSeat {
    private final ReentrantLock lock = new ReentrantLock();
    private SeatStatus status = SeatStatus.AVAILABLE;

    @Override
    public void hold() {
      lock.lock();
      try {
        if (status != SeatStatus.AVAILABLE) {
          throw new SeatNotAvailableException(status);
        }
        Thread.yield();
        status = SeatStatus.HELD;
      } finally {
        lock.unlock();
      }
    }
  }

  static final class CasSeat implements LabSeat {
    private final AtomicReference<SeatStatus> status =
        new AtomicReference<>(SeatStatus.AVAILABLE);

    @Override
    public void hold() {
      SeatStatus witness = status.compareAndExchange(SeatStatus.AVAILABLE, SeatStatus.HELD);
      if (witness != SeatStatus.AVAILABLE) {
        throw new SeatNotAvailableException(witness);
      }
    }
  }

  /** Một vòng: 100 thread cùng giữ một ghế; trả về số lần giữ thành công. */
  static int race(ExecutorService pool, LabSeat seat, int threads) throws Exception {
    CountDownLatch ready = new CountDownLatch(threads);
    CountDownLatch start = new CountDownLatch(1);
    AtomicInteger success = new AtomicInteger();
    List<Future<?>> futures = new ArrayList<>();
    for (int i = 0; i < threads; i++) {
      futures.add(pool.submit(() -> {
        ready.countDown();
        start.await();
        try {
          seat.hold();
          success.incrementAndGet();
        } catch (SeatNotAvailableException expected) {
          // bị từ chối: đúng mong đợi với 99 người
        }
        return null;
      }));
    }
    ready.await();
    start.countDown();
    for (Future<?> f : futures) {
      f.get(); // ném lại mọi lỗi bất ngờ trong task
    }
    return success.get();
  }

  public static void main(String[] args) throws Exception {
    Map<String, Supplier<LabSeat>> seats = Map.of(
        "plain", PlainSeat::new,
        "wide", WideGapSeat::new,
        "sync", SynchronizedSeat::new,
        "lock", LockSeat::new,
        "cas", CasSeat::new);
    String kind = args.length > 0 ? args[0] : "wide";
    boolean virtual = args.length > 1 && args[1].equals("virtual");
    int rounds = args.length > 2 ? Integer.parseInt(args[2]) : 100;

    Map<Integer, Integer> histogram = new TreeMap<>(); // số người thắng → số vòng
    try (ExecutorService pool = virtual
        ? Executors.newVirtualThreadPerTaskExecutor()
        : Executors.newFixedThreadPool(100)) {
      for (int r = 0; r < rounds; r++) {
        int winners = race(pool, seats.get(kind).get(), 100);
        histogram.merge(winners, 1, Integer::sum);
      }
    }
    System.out.println(kind + (virtual ? " (virtual)" : " (platform)")
        + " — số người thắng → số vòng: " + histogram);
  }
}
```

Chạy: `java RaceLab.java wide platform 100`, `java RaceLab.java sync virtual 100`... Kết quả trên máy người viết (rút gọn):

```
wide (platform) — số người thắng → số vòng: {1=2, 2=3, 3=4, ..., 98=1, 100=44}
wide (virtual)  — số người thắng → số vòng: {1=10, 2=58, 3=25, 4=4, 5=1, 6=2}
sync (platform) — số người thắng → số vòng: {1=100}
sync (virtual)  — số người thắng → số vòng: {1=100}
lock (platform) — {1=100}     lock (virtual) — {1=100}
cas (platform)  — {1=100}     cas (virtual)  — {1=100}
plain (platform), 1000 vòng — {1=1000}
```

**Vì sao virtual thread ít người thắng hơn?** Virtual thread chạy trên 6 carrier, nên nhiều nhất 6 người cùng ở trong khe hở. `Thread.yield()` của virtual thread nhường carrier cho virtual thread khác trong hàng đợi của JVM; platform thread thì cả 100 cái cùng được hệ điều hành lập lịch, có thể cả 100 cùng qua K trước khi ai tới G.

</details>

<details>
<summary>🔑 Lời giải Bài 5</summary>

```java
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

public class DeadlockDemo {
  record SeatCode(char row, int number) implements Comparable<SeatCode> {
    @Override
    public int compareTo(SeatCode o) {
      return row != o.row ? Character.compare(row, o.row) : Integer.compare(number, o.number);
    }

    @Override
    public String toString() {
      return "" + row + number;
    }
  }

  static final SeatCode A1 = new SeatCode('A', 1);
  static final SeatCode A2 = new SeatCode('A', 2);
  static final Map<SeatCode, ReentrantLock> LOCKS =
      Map.of(A1, new ReentrantLock(), A2, new ReentrantLock());

  static void holdAll(List<SeatCode> requested, boolean sortFirst) throws InterruptedException {
    List<SeatCode> order = sortFirst ? requested.stream().sorted().toList() : requested;
    for (SeatCode code : order) {
      LOCKS.get(code).lock();
      System.out.println(Thread.currentThread().getName() + " đã khóa " + code);
      Thread.sleep(100); // nới rộng khe hở cho dễ thấy
    }
    try {
      System.out.println(Thread.currentThread().getName() + " giữ được " + requested);
    } finally {
      for (SeatCode code : order.reversed()) {
        LOCKS.get(code).unlock();
      }
    }
  }

  public static void main(String[] args) throws Exception {
    boolean sortFirst = args.length > 0 && args[0].equals("sorted");
    Thread an = new Thread(() -> run(List.of(A1, A2), sortFirst), "An");
    Thread binh = new Thread(() -> run(List.of(A2, A1), sortFirst), "Bình");
    an.setDaemon(true);
    binh.setDaemon(true);
    an.start();
    binh.start();
    an.join(2000);
    binh.join(2000);
    ThreadMXBean mx = ManagementFactory.getThreadMXBean();
    long[] ids = mx.findDeadlockedThreads();
    if (ids == null) {
      System.out.println("Không có deadlock.");
    } else {
      for (ThreadInfo info : mx.getThreadInfo(ids)) {
        System.out.println("DEADLOCK: " + info.getThreadName() + " chờ " + info.getLockName()
            + " đang bị " + info.getLockOwnerName() + " giữ");
      }
    }
  }

  static void run(List<SeatCode> seats, boolean sortFirst) {
    try {
      holdAll(seats, sortFirst);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
```

Chạy `java DeadlockDemo.java` rồi `java DeadlockDemo.java sorted`. Kết quả như ở mục 7.2 và 7.4. Lưu ý dòng `Thread.sleep(100)` nằm **sau khi đã khóa**: nó không gây deadlock, chỉ làm cho lịch xấu chắc chắn xảy ra. Bỏ nó đi, deadlock vẫn có thể xảy ra, chỉ hiếm hơn, và đó chính là kiểu deadlock "thỉnh thoảng treo" khó chịu nhất ngoài đời.

</details>

<details>
<summary>🔑 Lời giải Bài 7</summary>

```java
record SeatState(SeatStatus status, long version) {}

static final class VersionedSeat {
  private static final int MAX_ATTEMPTS = 3;
  private final AtomicReference<SeatState> state =
      new AtomicReference<>(new SeatState(SeatStatus.AVAILABLE, 0));

  SeatState snapshot() {
    return state.get();
  }

  void hold() {
    for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
      SeatState current = state.get();                       // 1. đọc ảnh chụp
      if (current.status() != SeatStatus.AVAILABLE) {        // 2. luật nghiệp vụ trên ảnh chụp
        throw new SeatNotAvailableException(current.status());
      }
      SeatState next = new SeatState(SeatStatus.HELD, current.version() + 1);
      if (state.compareAndSet(current, next)) {               // 3. ghi nếu chưa ai đổi
        return;
      }
      // 4. có người chen vào: vòng sau đọc lại
    }
    throw new IllegalStateException("Ghế đang bị tranh chấp, vui lòng thử lại");
  }

  /** Chỉ xác nhận nếu ghế vẫn đúng là phiên bản người gọi đã thấy lúc giữ. */
  boolean confirm(long expectedVersion) {
    SeatState current = state.get();
    if (current.status() != SeatStatus.HELD || current.version() != expectedVersion) {
      return false;                                           // ABA bị chặn ở đây
    }
    return state.compareAndSet(current, new SeatState(SeatStatus.BOOKED, current.version() + 1));
  }
}
```

Kịch bản ABA: An giữ ghế, nhớ `version = 1`. Hết hạn → (AVAILABLE, 2). Bình giữ → (HELD, 3). `confirm(1)` trả `false`. Ở TicketHub thật, "phiên bản An đã thấy" sẽ được lưu trong `Hold` của An, và `confirm` ném `HoldExpiredException` thay vì trả `false`.

</details>

---

## 14. Áp dụng vào TicketHub: CONC-01 → CONC-03

### 14.1. `Seat` hiện tại có an toàn đa luồng không? Đọc từng dòng

| Thành phần trong `Seat.java` | Đánh giá | Lý do |
|---|---|---|
| `private final SeatCode code` | ✅ An toàn | `final` + `SeatCode` bất biến (mục 8.5) |
| `private SeatStatus status` | ❌ Data race | Không `final`, không `volatile`, không khóa |
| `hold()` | ❌ Check-then-act | Hai người cùng giữ được (mục 3.2) |
| `confirm()`, `release()`, `cancel()` qua `transition()` | ❌ Check-then-act | Xác nhận và hết hạn cùng lúc làm ghế đã bán trở về trống (mục 3.4) |
| `status()`, `isAvailable()`, `toString()` | ❌ Có thể đọc giá trị cũ | Không có happens-before với bên ghi (mục 8.5) |
| `throw new SeatNotAvailableException(code, status)` | ⚠️ Vô hại nhưng đáng biết | Đọc `status` **lần hai**, giá trị có thể khác lần kiểm tra |
| Constructor | ✅ Nếu công bố an toàn | Tạo xong trước khi `submit`/`start` thì các thread thấy đúng (mục 8.3, quy tắc 4 và 7) |

**Kết luận:** `Seat` **không an toàn đa luồng**, và đó là **chủ ý thiết kế chấp nhận được**: javadoc của `Seat` ghi "ở mô hình đầy đủ, chỉ `Event` (aggregate root) được gọi các method này", và class diagram mục 3.2 đặt trách nhiệm đồng bộ ở `Event`. Việc cần làm là **ghi rõ điều đó** (một dòng javadoc "không an toàn đa luồng; `Event` chịu trách nhiệm đồng bộ") để người sau không gọi thẳng `seat.hold()` từ nhiều thread.

### 14.2. CONC-01: tái hiện

**Quyết định 1: tái hiện trên `Seat` thật hay bản sao?** Cả hai, với hai mục đích khác nhau:

| Phương án | Ưu | Nhược |
|---|---|---|
| `Seat` thật, lặp hàng nghìn vòng | Chứng minh lỗi nằm trong **code thật** | Lỗi cực hiếm (mục 1.3): người viết chạy 6.000 vòng không bắt được lần nào |
| Bản sao có `Thread.yield()` giữa K và G | Thấy lỗi gần như mọi lần, dễ demo | Chỉ chứng minh **logic** sai, không phải code thật |
| Sửa `Seat` thật để chèn `yield` | | ❌ Không bao giờ: code sản phẩm không chứa mẹo để thử |

Đề xuất: harness chạy được trên **bất kỳ** "thứ có thể giữ" (một interface nhỏ hoặc `Runnable`), chạy `Seat` thật với số vòng lớn và ghi lại tỉ lệ; chạy bản sao để demo. Ghi cả hai con số vào `docs/notes/race-condition.md`.

**Quyết định 2: harness đặt ở đâu?**

| Phương án | Ưu | Nhược |
|---|---|---|
| Class có `main` trong `src/test/java/.../concurrency/` | Không vào file jar; chạy bằng IDE | Không chạy trong CI |
| Test JUnit assert "có > 1 người thắng" | Chạy trong CI | Test **đỏ ngẫu nhiên** (lúc thấy lúc không), làm CI chập chờn |
| Lớp trong `src/main` | | ❌ Code demo lẫn vào sản phẩm |

Đề xuất: class `main` trong `src/test`, vì CONC-01 là **demo và ghi chú**, còn test bất biến thật sự thuộc CONC-02.

**Quyết định 3: nội dung `docs/notes/race-condition.md`.** Trả lời được: đoạn check-then-act nào (trích dòng code), lịch xen kẽ dạng bảng, vì sao lỗi hiếm (mục 2.2 và 3.3), số liệu đo trên máy bạn (ghi rõ CPU, hệ điều hành, JDK), và cuộc đua `confirm`/`release` ở mục 3.4.

### 14.3. CONC-02: sửa bằng khóa

**Quyết định 4: khóa ở cấp nào?** Khóa thô đặt **trong `Event`** (một `ReentrantLock` hoặc `synchronized`), bao **mọi** method đổi trạng thái: `hold`, `confirm`, `cancel`, `expireHolds`, và cả các method đọc mà cần nhất quán (`seat map`). Không khóa trong `Seat` cho cách 1: khóa ở `Seat` không bảo vệ được all-or-nothing và heap lượt giữ.

**Quyết định 5: khóa mịn làm thế nào cho đúng?**
- Một `ReentrantLock` cho mỗi ghế, tạo **sẵn** cùng lúc với `SeatMap` (số ghế cố định), lưu trong `Map` chỉ đọc. Không tạo khóa "khi cần" (lại là check-then-act).
- Giữ nhiều ghế: **sắp `SeatCode` tăng dần** rồi khóa lần lượt; trả theo thứ tự ngược trong `finally`; chỉ trả những khóa **đã lấy được**.
- Bên trong vùng đã khóa đủ ghế: kiểm tra **tất cả** rồi mới đổi (all-or-nothing).
- Heap lượt giữ, bảng `Hold`, hàng chờ: vẫn cần một khóa riêng của `Event`. Quy ước thứ tự: **khóa các ghế trước, khóa cấu trúc chung sau**, ở mọi method. Ghi vào ADR.

**Quyết định 6: đo thông lượng thế nào cho trung thực?**
- Ít nhất ba kịch bản: (a) **ghế nóng**: mọi thread tranh A1; (b) **rải đều**: mỗi yêu cầu 1 ghế ngẫu nhiên; (c) **nhóm**: mỗi yêu cầu 2–4 ghế ngẫu nhiên, có chồng lấn.
- Mỗi lần đo: chạy làm nóng (JIT) trước, đo trong một khoảng thời gian cố định (ví dụ 5 giây), lặp 5 lần, báo **trung vị**. Mỗi yêu cầu giữ xong thì nhả ra (để ghế không cạn).
- Ghi lại cấu hình máy, số thread, JDK. Dự đoán trước khi đo: ở kịch bản (a), hai cách gần như ngang nhau (mục 6.4).
- Khi nào cần đo nghiêm túc hơn (JMH), xem [G5.04](../gd5-kiem-thu/04-e2e-contract-load.md). Ở M0, đo bằng vòng lặp tự viết là đủ, miễn ghi rõ giới hạn.

**Test cần viết (CONC-02):**

| # | Given | When | Then |
|---|---|---|---|
| 1 | Một sự kiện, A1 trống | 100 thread cùng giữ A1, lặp 100 lần (`@RepeatedTest`) | Đúng 1 thành công, 99 `SeatNotAvailableException`, A1 là HELD |
| 2 | A1, A2 trống | 50 thread giữ `[A1, A2]`, 50 thread giữ `[A2, A1]` | Không treo (có `@Timeout`); đúng 1 thành công; cả hai ghế HELD |
| 3 | A1, A2, B3 trống | Các nhóm chồng lấn `[A1, A2]`, `[A2, B3]`, `[B3, A1]` cùng lúc | Không treo; số ghế HELD = tổng số ghế của các yêu cầu thành công |
| 4 | A1 HELD, lượt giữ sắp hết hạn | `confirm` và `expireHolds` chạy cùng lúc, lặp 100 lần | Hoặc BOOKED + lượt giữ CONFIRMED, hoặc AVAILABLE + `HoldExpiredException`; **không bao giờ** "booking thành công mà ghế AVAILABLE" |
| 5 | Như test 1, chạy với **bản chưa sửa** | | Test đỏ ít nhất một lần (chứng minh test có khả năng bắt lỗi; dùng bản sao có khe hở rộng nếu cần) |

### 14.4. CONC-03: optimistic locking

**Quyết định 7: `version` đặt ở đâu?** Backlog yêu cầu `Seat` có trường `version`. Gom `status` và `version` vào một `record` bất biến trong `AtomicReference` (mục 10.2), thay vì hai trường rời: hai trường rời thì không CAS được cùng lúc.

**Quyết định 8: chính sách thử lại.** Thất bại do luật nghiệp vụ (ghế không còn trống): ném lỗi ngay. Thất bại do CAS: đọc lại, tối đa N lần, quá thì báo bận. Ghi N và lý do vào PR.

**Quyết định 9: so sánh với CONC-02 trên cùng bộ kịch bản đo.** Dự đoán: kịch bản ghế nóng, optimistic tốn nhiều lần CAS thất bại nhưng không có thread nào bị cho ngủ; kịch bản rải đều, gần như không có xung đột. Lưu ý: optimistic trên **từng ghế** không giải quyết được all-or-nothing nhiều ghế (mục 9.5), hãy ghi rõ giới hạn này.

### 14.5. Ghi chú cho ADR-0003 "Cơ chế khóa"

```markdown
# ADR-0003: Cơ chế đồng bộ cho thao tác ghế

## Bối cảnh
- Luật: không bán một ghế hai lần; giữ nhiều ghế là tất cả hoặc không.
- CONC-01 tái hiện: <số liệu>. Cuộc đua confirm/release (expireHolds).
## Các phương án
1. Khóa thô theo Event. 2. Khóa mịn theo ghế, thứ tự SeatCode. 3. Optimistic + version (CONC-03).
## Số liệu đo (máy, JDK, số thread; 3 kịch bản: ghế nóng, rải đều, nhóm)
## Quyết định
- M0 dùng ... vì ...
- Thứ tự khóa bắt buộc: ghế (tăng dần SeatCode) → cấu trúc chung của Event → Booking.
## Hệ quả
- Seat không an toàn đa luồng; chỉ Event được gọi.
- M3: thay bằng khóa ở PostgreSQL (G4.07); khóa trong bộ nhớ không còn đủ khi chạy nhiều instance.
```

### 14.6. Lời giải tham khảo

Chỉ mở khi đã tự code xong và test đã xanh, để **so sánh**. Code dưới đây dùng `Map<SeatCode, Seat>` đơn giản thay cho `SeatMap` thật.

<details>
<summary>🔑 Khóa thô và khóa mịn cho giữ nhiều ghế (phần lõi)</summary>

```java
/** Cách 1: một khóa cho cả sự kiện. */
final class CoarseLockedEvent {
  private final ReentrantLock lock = new ReentrantLock();
  private final Map<SeatCode, Seat> seats;   // tạo sẵn, không đổi cấu trúc sau đó

  CoarseLockedEvent(Map<SeatCode, Seat> seats) {
    this.seats = Map.copyOf(seats);
  }

  /** Giữ tất cả hoặc không ghế nào. */
  void hold(Set<SeatCode> codes) {
    lock.lock();
    try {
      for (SeatCode code : codes) {                 // kiểm tra hết trước...
        Seat seat = seats.get(code);
        if (!seat.isAvailable()) {
          throw new SeatNotAvailableException(code, seat.status());
        }
      }
      for (SeatCode code : codes) {                 // ...rồi mới đổi
        seats.get(code).hold();
      }
    } finally {
      lock.unlock();
    }
  }

  SeatStatus statusOf(SeatCode code) {              // đọc cũng qua khóa
    lock.lock();
    try {
      return seats.get(code).status();
    } finally {
      lock.unlock();
    }
  }
}

/** Cách 2: mỗi ghế một khóa, luôn khóa theo thứ tự tăng dần của SeatCode. */
final class FineLockedEvent {
  private final Map<SeatCode, Seat> seats;
  private final Map<SeatCode, ReentrantLock> locks;

  FineLockedEvent(Map<SeatCode, Seat> seats) {
    this.seats = Map.copyOf(seats);
    Map<SeatCode, ReentrantLock> l = new HashMap<>();
    seats.keySet().forEach(code -> l.put(code, new ReentrantLock()));
    this.locks = Map.copyOf(l);                     // tạo sẵn, chỉ đọc
  }

  void hold(Set<SeatCode> codes) {
    List<SeatCode> ordered = codes.stream().sorted().toList();
    int locked = 0;
    try {
      for (SeatCode code : ordered) {
        locks.get(code).lock();
        locked++;                                   // chỉ trả những khóa đã lấy được
      }
      for (SeatCode code : ordered) {
        Seat seat = seats.get(code);
        if (!seat.isAvailable()) {
          throw new SeatNotAvailableException(code, seat.status());
        }
      }
      for (SeatCode code : ordered) {
        seats.get(code).hold();
      }
    } finally {
      for (int i = locked - 1; i >= 0; i--) {
        locks.get(ordered.get(i)).unlock();         // trả theo thứ tự ngược
      }
    }
  }
}
```

Người viết chạy cả hai với 16 thread giữ các nhóm ghế chồng lấn, thứ tự đầu vào ngược nhau, 300 vòng mỗi cách: không vòng nào treo, không vòng nào sai bất biến "số ghế HELD = tổng số ghế của các yêu cầu thành công". `FineLockedEvent` ở trên **chưa** bảo vệ heap lượt giữ và bảng `Hold`; khi ghép vào `Event` thật, bạn cần thêm khóa cho chúng theo quy ước thứ tự ở quyết định 5.

</details>

---

## 15. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Chạy test concurrency vài lần thấy xanh rồi yên tâm | Code gốc chỉ sai 3/16.200 vòng (mục 1.3); JIT còn che lỗi (mục 4.3) | Lý luận bằng lịch xen kẽ; lặp nhiều lần; kiểm tra test đỏ được với bản lỗi |
| Mỗi thread tự `new Seat(...)` trong harness | Không ai dùng chung gì, không bao giờ thấy lỗi | Tạo **một** đối tượng trước, đưa cho mọi thread |
| Không gọi `Future.get()` | Exception trong task biến mất, kết quả "đúng" giả | Luôn `get()` mọi future |
| `unlock()` không nằm trong `finally` | Exception xảy ra là khóa không bao giờ được trả, mọi thread treo | `lock(); try { ... } finally { unlock(); }` |
| Khóa ghi mà không khóa đọc | Bên đọc không có happens-before, thấy giá trị cũ (mục 8.5) | Đọc và ghi cùng một khóa |
| Khóa `this` của từng `Seat` để làm all-or-nothing | Mỗi ghế một khóa riêng, giữa các ghế vẫn có khe hở | Khóa bao cả nhóm ghế (khóa của `Event`, hoặc khóa mịn theo thứ tự) |
| Khóa nhiều ghế theo thứ tự người dùng nhập | Chờ vòng tròn, deadlock (mục 7.1) | Sắp `SeatCode` trước khi khóa |
| Gọi I/O chậm (mạng, database, ghi file) khi đang giữ khóa | Mọi thread khác chờ theo; nguy cơ deadlock với khóa ngoài | Chuẩn bị dữ liệu trước, vùng găng chỉ đổi trạng thái |
| `volatile` cho `count++` hoặc check-then-act | `volatile` chỉ cho nhìn thấy, không cho nguyên tử (mục 8.4) | `AtomicInteger`, CAS, hoặc khóa |
| Nghĩ "cache CPU riêng" là lý do không thấy giá trị mới | Cache được phần cứng giữ nhất quán; thủ phạm là JIT và đổi thứ tự (mục 8.2) | Nghĩ theo happens-before |
| `compareAndSet` rồi `get()` để báo lỗi | Giá trị đọc lần hai có thể đã khác | `compareAndExchange` trả về witness |
| CAS chỉ trên `status` cho thao tác dựa vào "ai đang giữ" | ABA: HELD của An và HELD của Bình trông như nhau (mục 9.6) | Thêm `version` |
| Vòng lặp CAS không giới hạn | Tranh chấp cao là CPU 100% | Giới hạn số lần thử, báo bận |
| `if (!map.containsKey(k)) map.put(k, v)` trên `ConcurrentHashMap` | Vẫn check-then-act | `putIfAbsent`, `computeIfAbsent` |
| Thêm `Thread.yield()`/`sleep` vào `Seat` thật để demo | Code sản phẩm chứa mẹo thử, chậm vô cớ | Dùng bản sao trong code thử |

---

## 16. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Race condition là gì? Cho ví dụ và cách sửa.</summary>

Là khi tính đúng của chương trình phụ thuộc vào thứ tự xen kẽ của các thread. Hai mẫu kinh điển: check-then-act (`if (seat trống) giữ ghế`: hai thread cùng qua `if`) và read-modify-write (`count++`: hai thread cùng đọc 41, cùng ghi 42). Sửa bằng cách làm cho đoạn kiểm tra + hành động thành nguyên tử: khóa (`synchronized`, `ReentrantLock`), hoặc một thao tác nguyên tử có sẵn (CAS, `AtomicInteger.incrementAndGet`, `ConcurrentHashMap.putIfAbsent`). Nói thêm được sự khác nhau giữa race condition và data race là điểm cộng.

</details>

<details>
<summary><b>Q2.</b> Deadlock là gì? Làm sao phòng tránh? Làm sao phát hiện trong production?</summary>

Hai hay nhiều thread chờ nhau mãi. Cần đủ 4 điều kiện Coffman: loại trừ lẫn nhau, giữ và chờ, không cướp được, chờ vòng tròn. Phòng tránh bằng cách phá một điều kiện, phổ biến nhất là khóa theo thứ tự toàn cục cố định (phá chờ vòng tròn), hoặc `tryLock` có thời hạn và trả hết khi thất bại (phá giữ-và-chờ, không-cướp-được; cẩn thận livelock). Phát hiện: thread dump (`jcmd <pid> Thread.print` hoặc `jstack`), JVM tự in "Found one Java-level deadlock"; lập trình được bằng `ThreadMXBean.findDeadlockedThreads()`.

</details>

<details>
<summary><b>Q3.</b> <code>volatile</code> làm được gì và không làm được gì?</summary>

Bảo đảm nhìn thấy (ghi volatile happens-before các lần đọc sau) và cấm đổi thứ tự quanh nó. Không bảo đảm nguyên tử cho thao tác ghép: `volatile int count; count++` vẫn mất lượt tăng. Dùng cho cờ một-người-ghi, hoặc công bố một đối tượng bất biến đã dựng xong. Không dùng cho đếm hay check-then-act.

</details>

<details>
<summary><b>Q4.</b> CAS là gì? Ưu nhược điểm so với khóa? ABA là gì?</summary>

Compare-and-swap: lệnh CPU nguyên tử "nếu giá trị vẫn là X thì đổi thành Y". Không có khóa nên không deadlock, không bị cho ngủ; nhưng khi tranh chấp cao, các thread thua phải làm lại liên tục, tốn CPU; và mỗi CAS chỉ bảo vệ một biến. ABA: giá trị đổi A → B → A, CAS tưởng chưa ai đụng vào; sửa bằng số phiên bản (`version`, `AtomicStampedReference`). Ví dụ: xác nhận một lượt giữ đã hết hạn nhưng ghế lại đang HELD bởi người khác.

</details>

<details>
<summary><b>Q5.</b> Optimistic hay pessimistic locking? Khi nào chọn cái nào?</summary>

Pessimistic khóa trước khi làm (`synchronized`, `SELECT ... FOR UPDATE`): hợp khi tranh chấp cao, ví dụ ghế nóng trong flash sale, vì người thua chỉ chờ chứ không làm lại. Optimistic làm trước, kiểm tra phiên bản lúc ghi (`UPDATE ... WHERE version = ?`): hợp khi tranh chấp thấp, không giữ khóa lâu, không deadlock; nhưng khi tranh chấp cao thì thất bại và thử lại liên tục. Hệ thống thật thường trộn: optimistic cho phần lớn dữ liệu, pessimistic (hoặc hàng đợi) cho điểm nóng.

</details>

<details>
<summary><b>Q6.</b> Thiết kế chống bán trùng ghế cho 10.000 người cùng mua trong flash sale.</summary>

Một instance: khóa theo sự kiện hoặc theo ghế, hoặc CAS trên trạng thái ghế. Nhiều instance (M8): khóa trong bộ nhớ vô dụng; dùng ràng buộc và khóa của database (`UPDATE seat SET status='HELD' WHERE id=? AND status='AVAILABLE'` rồi kiểm tra số dòng ảnh hưởng: chính là CAS ở tầng database), hoặc Redis `SET key value NX PX ttl` để giữ ghế có hạn, hoặc đưa mọi yêu cầu của một sự kiện qua một hàng đợi xử lý tuần tự (phân vùng theo `eventId`). Nêu được đánh đổi giữa độ trễ, thông lượng, và chuyện gì xảy ra khi một instance chết giữa chừng (khóa phải có TTL).

</details>

---

## 17. Ôn tập

### 17.1. Tóm tắt (đọc lại sau 1 ngày)

- **Race condition** = kết quả phụ thuộc thứ tự xen kẽ. Hai mẫu: **check-then-act** (`Seat.hold()`, `transition()`) và **read-modify-write** (`count++`, `nextId++`).
- Lỗi có thể **cực hiếm** (3/16.200 vòng) vì khe hở nano giây so với độ lệch micro giây khi thức dậy. Lý luận bằng **lịch xen kẽ**, không bằng vài lần chạy thử.
- **Khóa** biến vùng găng thành nguyên tử. `unlock` trong `finally`. **Đọc cũng phải khóa.** Khóa thô đơn giản, khóa mịn song song hơn nhưng phải **khóa theo thứ tự** `SeatCode`.
- **Deadlock** cần đủ 4 điều kiện Coffman; phá chờ vòng tròn bằng thứ tự khóa cố định; đọc bằng `jcmd <pid> Thread.print`.
- **Visibility:** không có happens-before thì không chắc thấy. `volatile` cho nhìn thấy, **không** cho nguyên tử.
- **CAS:** kiểm tra + ghi trong một lệnh; vòng lặp đọc → tính → CAS → thử lại; coi chừng **ABA**, sửa bằng `version`.
- **Optimistic locking** = CAS + `version`, giống `git push` bị từ chối; ở M3 là `UPDATE ... WHERE version = ?`.

### 17.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Hai thread, mỗi thread K rồi G: bao nhiêu lịch, bao nhiêu lịch xấu? | 6 lịch, 4 xấu |
| Vì sao cần hai latch `ready` và `start`? | `ready`: chắc mọi thread đã vào vạch; `start`: thả tất cả cùng lúc |
| `synchronized` method khóa đối tượng nào? | `this` (method `static`: đối tượng `Class`) |
| 4 điều kiện Coffman? | Loại trừ lẫn nhau, giữ và chờ, không cướp được, chờ vòng tròn |
| Cách phổ biến nhất phá deadlock? | Khóa theo thứ tự toàn cục cố định |
| Ghi `volatile` đảm bảo gì? | Happens-before với các lần đọc sau; không đảm bảo nguyên tử |
| `compareAndExchange` khác `compareAndSet` thế nào? | Trả về giá trị nhìn thấy (witness) thay vì `boolean` |
| ABA là gì? | Giá trị A → B → A làm CAS tưởng chưa ai đổi |
| `AtomicReference.compareAndSet` so bằng gì? | `==` (cùng đối tượng), không phải `equals` |
| Optimistic locking ở database viết thế nào? | `UPDATE ... SET version = version + 1 WHERE id = ? AND version = ?`, kiểm tra số dòng |

### 17.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người chưa học lập trình: **"Vì sao trang bán vé đôi khi bán một ghế cho hai người, và người ta chặn chuyện đó bằng cách nào?"** Nếu bạn dùng được ví dụ "hai lễ tân cùng nhìn bảng còn phòng", "phòng thử đồ một chìa khóa" và "hai xe trên cầu một làn" để giải thích cả lỗi lẫn cách sửa, bạn đã hiểu bài.

### 17.4. Luyện thêm (LeetCode, mục Concurrency)

| Bài | Ý chính | Liên hệ |
|---|---|---|
| 1114 Print in Order | Bảo đảm thứ tự giữa các thread | Latch, happens-before (mục 2, 8) |
| 1115 Print FooBar Alternately | Hai thread thay phiên | Semaphore (mục 11) |
| 1116 Print Zero Even Odd | Ba thread phối hợp | Semaphore, khóa |
| 1117 Building H2O | Nhóm thread theo tỉ lệ | Semaphore, barrier |
| 1226 The Dining Philosophers | Năm người, năm chiếc đũa | Deadlock, thứ tự khóa (mục 7) |

## Đọc thêm

- *Java Concurrency in Practice* (Goetz và cộng sự): chương 2 "Thread Safety", 3 "Sharing Objects", 5 "Building Blocks", 10 "Avoiding Liveness Hazards", 13 "Explicit Locks", 15 "Atomic Variables and Nonblocking Synchronization", 16 "The Java Memory Model". Sách viết trước Java 8 nhưng phần nguyên lý vẫn đúng.
- *Java Language Specification*, chương 17 "Threads and Locks", mục 17.4 "Memory Model": nguồn gốc của các quy tắc happens-before.
- Javadoc gói `java.util.concurrent`, phần "Memory Consistency Properties": quy tắc 7 ở mục 8.3.
- *Operating Systems: Three Easy Pieces* (ostep.org): các chương "Locks", "Semaphores", "Common Concurrency Problems" (deadlock).
- OpenJDK jcstress: công cụ kiểm thử concurrency (mục 12.3).
- Bài liên quan: [G0.14 Hệ điều hành](14-he-dieu-hanh.md) · [G4.07 Khóa trong database](../gd4-backend/07-locking-db.md) · [G9.05 Pattern phân tán](../gd9-system-design/05-pattern-phan-tan.md).
