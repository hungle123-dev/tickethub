# G0.15 — Concurrency: race condition, khóa, deadlock, CAS

> Mức: 🟢 · Đọc trong: 60 phút · Học trước: CONC-01 → CONC-03 · Roadmap: GĐ0 "Concurrency: race condition, mutex, semaphore, deadlock"

## Vì sao cần?

Đây là **vấn đề trung tâm** của TicketHub: 10.000 người cùng bấm "giữ ghế A1" trong một giây flash sale. Nếu xử lý sai, **hai người cùng mua được một ghế**. Lỗi này không hiện ra khi bạn tự test bằng tay, chỉ hiện ra khi có tải thật, đúng lúc tệ nhất.

## 1. Race condition

Code `Seat.hold()` hiện tại:
```java
public void hold() {
  if (status != AVAILABLE) throw new SeatNotAvailableException(code, status);   // ① kiểm tra
  status = HELD;                                                                // ② hành động
}
```

Hai thread An và Bình chạy cùng lúc:

| Thời điểm | Thread An | Thread Bình | `status` |
|---|---|---|---|
| t1 | ① thấy AVAILABLE ✔ | | AVAILABLE |
| t2 | *(bị hệ điều hành tạm dừng)* | ① thấy AVAILABLE ✔ | AVAILABLE |
| t3 | | ② đặt HELD → "Bình giữ thành công" | HELD |
| t4 | ② đặt HELD → "An giữ thành công" | | HELD |

→ **Cả hai đều được báo thành công.** Lỗi kiểu **check-then-act**: giữa "kiểm tra" và "hành động" có một khe hở mà thread khác chen vào.

**Race condition** = kết quả phụ thuộc vào **thứ tự ngẫu nhiên** mà các thread chạy.

Một ví dụ khác: `count++` trông như một bước, nhưng thực chất là 3 bước: đọc → cộng → ghi. Hai thread cùng `count++` có thể chỉ tăng được 1.

**Critical section** (vùng tới hạn) = đoạn code chỉ được phép **một thread** chạy tại một thời điểm.

## 2. Mutex / lock: mỗi lần một người

Hình dung: **phòng thử đồ có một chìa khóa**. Ai cầm chìa mới được vào; người khác đứng chờ.

### `synchronized`
```java
public synchronized void hold() {    // khóa theo chính đối tượng Seat này
  if (status != AVAILABLE) throw ...;
  status = HELD;
}
```

### `ReentrantLock`: linh hoạt hơn
```java
private final ReentrantLock lock = new ReentrantLock();

public void hold() {
  lock.lock();
  try {
    if (status != AVAILABLE) throw ...;
    status = HELD;
  } finally {
    lock.unlock();      // LUÔN mở khóa trong finally, kể cả khi ném lỗi
  }
}
```
Có thêm `tryLock(timeout)`: chờ tối đa X giây rồi bỏ cuộc, thay vì chờ mãi.

## 3. Độ mịn của khóa (lock granularity)

| | Khóa thô: 1 khóa cho cả sự kiện | Khóa mịn: 1 khóa mỗi ghế |
|---|---|---|
| Đơn giản | ✅ Rất đơn giản | Phức tạp hơn |
| Song song | ❌ Người giữ A1 làm người giữ Z20 phải chờ | ✅ Ghế khác nhau không chặn nhau |
| Rủi ro | Ít | **Deadlock** khi giữ nhiều ghế |

CONC-02 yêu cầu làm cả hai và **đo thông lượng** để so sánh, ghi kết quả vào ADR-0003.

## 4. Deadlock

Hình dung: **hai xe gặp nhau trên cây cầu một làn**, không xe nào chịu lùi.

```
Thread An  giữ ghế [A1, A2]: khóa A1 ✔ → chờ khóa A2 ...
Thread Bình giữ ghế [A2, A1]: khóa A2 ✔ → chờ khóa A1 ...
→ Cả hai chờ nhau mãi mãi.
```

### 4 điều kiện Coffman (cần **đủ cả 4** mới xảy ra deadlock)
1. **Loại trừ tương hỗ**: tài nguyên chỉ một thread giữ.
2. **Giữ và chờ**: đang giữ cái này, chờ thêm cái khác.
3. **Không cướp được**: không ai giật khóa của người khác.
4. **Chờ vòng tròn**: A chờ B, B chờ A.

Phá **một** điều kiện là hết deadlock. Cách phổ biến nhất: phá điều kiện 4 bằng **khóa theo thứ tự cố định**.

```java
List<SeatCode> ordered = requested.stream().sorted().toList();   // luôn A1 trước A2
for (SeatCode c : ordered) locks.get(c).lock();
```
Vì `SeatCode` có thứ tự tự nhiên, mọi thread đều khóa A1 trước A2 → không thể có vòng tròn.

## 5. Semaphore: giới hạn N người cùng lúc

Hình dung: **bãi giữ xe có 50 chỗ**: bảng điện tử đếm chỗ trống, hết chỗ thì xe sau chờ.

```java
Semaphore slots = new Semaphore(50);
slots.acquire();       // lấy một chỗ, hết thì chờ
try { process(); } finally { slots.release(); }
```

Dùng để giới hạn số request đồng thời tới một hệ thống chậm (ví dụ cổng thanh toán). Liên quan tới bulkhead ở [G9.04](../gd9-system-design/04-rate-limiting-resilience.md).

## 6. Atomic và CAS: không cần khóa

**Compare-And-Swap (CAS)**: "nếu giá trị hiện tại **vẫn là** X thì đổi thành Y; nếu không thì báo thất bại". CPU làm việc này trong **một lệnh không chia cắt được**.

```java
AtomicReference<SeatStatus> status = new AtomicReference<>(AVAILABLE);

public void hold() {
  if (!status.compareAndSet(AVAILABLE, HELD)) {
    throw new SeatNotAvailableException(code, status.get());
  }
}
```

Kiểm tra và hành động thành **một bước** → không còn khe hở.

### Optimistic vs pessimistic locking

| | Pessimistic (bi quan) | Optimistic (lạc quan) |
|---|---|---|
| Giả định | Sẽ có tranh chấp, khóa trước cho chắc | Hiếm khi tranh chấp, cứ làm, lúc ghi thì kiểm tra |
| Cách làm | Lock / `synchronized` | Trường `version` + CAS; thất bại thì retry |
| Tốt khi | Tranh chấp nhiều | Tranh chấp ít |
| Ở database (M3) | `SELECT ... FOR UPDATE` | `UPDATE ... WHERE version = ?` |

CONC-03 thử optimistic locking trong bộ nhớ, chuẩn bị cho [G4.07](../gd4-backend/07-locking-db.md).

## 7. Visibility và `volatile`

Ngoài race condition còn một vấn đề khó thấy: mỗi lõi CPU có **cache riêng**. Thread A ghi `status = HELD` có thể **chưa được thread B nhìn thấy** ngay.

- `synchronized`, `Lock`, `Atomic*` đều bảo đảm cả **loại trừ** lẫn **nhìn thấy**.
- `volatile` chỉ bảo đảm **nhìn thấy**, **không** làm `count++` an toàn.

## 8. Collection an toàn đa luồng

| Không an toàn | An toàn |
|---|---|
| `HashMap` | `ConcurrentHashMap` |
| `ArrayList` | `CopyOnWriteArrayList` (đọc nhiều, ghi ít) |
| `ArrayDeque` | `ConcurrentLinkedQueue`, `LinkedBlockingQueue` |

⚠️ Collection an toàn **không** làm cho chuỗi thao tác an toàn:
```java
if (!map.containsKey(k)) map.put(k, v);   // vẫn là check-then-act!
map.putIfAbsent(k, v);                    // ✅ một thao tác nguyên tử
```

## 9. Test concurrency

Lỗi concurrency xảy ra **ngẫu nhiên**, nên test phải:
1. Cho mọi thread **xuất phát cùng lúc** bằng `CountDownLatch`.
2. **Chạy lặp nhiều lần** (CONC-02 yêu cầu 100 lần).
3. Kiểm tra **bất biến**: đúng 1 người thành công.

```java
CountDownLatch start = new CountDownLatch(1);
AtomicInteger success = new AtomicInteger();
try (var ex = Executors.newVirtualThreadPerTaskExecutor()) {
  for (int i = 0; i < 100; i++) {
    ex.submit(() -> {
      start.await();                       // chờ hiệu lệnh
      try { seat.hold(); success.incrementAndGet(); }
      catch (SeatNotAvailableException e) { /* bị từ chối là đúng */ }
      return null;
    });
  }
  start.countDown();                       // xuất phát!
}
assertThat(success.get()).isEqualTo(1);
```

## Trong TicketHub

| Story | Nội dung |
|---|---|
| CONC-01 | Tái hiện: 100 thread giữ A1, thấy hơn 1 người thành công; giải thích trong `docs/notes/race-condition.md` |
| CONC-02 | Sửa bằng khóa thô và khóa mịn (theo thứ tự cố định); đo thông lượng; ADR-0003 |
| CONC-03 | Optimistic locking với `version` + CAS + retry |
| M3 | Chuyển sang khóa ở database ([G4.07](../gd4-backend/07-locking-db.md)) |
| M8 | Khóa phân tán khi có nhiều máy chủ ([G9.05](../gd9-system-design/05-pattern-phan-tan.md)) |

## Lỗi hay gặp

| Lỗi | Hậu quả |
|---|---|
| `unlock()` không nằm trong `finally` | Lỗi xảy ra → khóa không bao giờ mở → treo |
| Khóa nhiều tài nguyên không theo thứ tự | Deadlock |
| Gọi I/O chậm (mạng, DB) khi đang giữ khóa | Mọi thread khác chờ theo |
| `volatile` cho `count++` | Vẫn race |
| Test concurrency chạy 1 lần thấy xanh rồi yên tâm | Lỗi chỉ hiện ra 1/100 lần |

## Tóm tắt

- Race condition: check-then-act có khe hở giữa kiểm tra và hành động.
- Lock biến đoạn code thành critical section; mở khóa trong `finally`.
- Deadlock cần đủ 4 điều kiện; phá bằng khóa theo thứ tự cố định.
- CAS: kiểm tra + ghi trong một bước; nền tảng của optimistic locking.

## Bài tập

1. `count++` từ 2 thread, mỗi thread 1.000 lần. Kết quả có thể nhỏ hơn 2.000 không? Vì sao?
2. An giữ [A1, B2], Bình giữ [B2, A1], dùng khóa mịn không sắp thứ tự. Mô tả kịch bản deadlock và cách sửa.
3. Viết lại `Seat.hold()` bằng `AtomicReference` và CAS.
4. Khi nào nên chọn optimistic locking thay vì pessimistic?

<details>
<summary>Xem đáp án</summary>

1. Có. `count++` gồm đọc → cộng → ghi. Hai thread cùng đọc 5, cùng ghi 6 → mất một lần tăng. Sửa: `AtomicInteger.incrementAndGet()` hoặc `synchronized`.
2. An khóa A1, Bình khóa B2; An chờ B2, Bình chờ A1 → chờ vòng tròn. Sửa: sắp mã ghế trước khi khóa, cả hai đều khóa A1 rồi B2.
3. ```java
   private final AtomicReference<SeatStatus> status = new AtomicReference<>(AVAILABLE);

   public void hold() {
     if (!status.compareAndSet(AVAILABLE, HELD)) {
       throw new SeatNotAvailableException(code, status.get());
     }
   }
   ```
4. Khi tranh chấp **ít** (đa số người dùng thao tác trên dữ liệu khác nhau): không tốn chi phí khóa, retry hiếm. Khi tranh chấp **nhiều** (flash sale cùng một ghế), retry liên tục rất tốn → pessimistic tốt hơn.

</details>

## Đọc thêm

- *Java Concurrency in Practice* (Brian Goetz): sách kinh điển, chương 1–5
- *Operating Systems: Three Easy Pieces*, phần Concurrency
- Javadoc `java.util.concurrent`
