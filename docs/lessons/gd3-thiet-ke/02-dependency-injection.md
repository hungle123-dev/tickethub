# G3.02 — Dependency injection và dependency inversion

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (Sprint 2) |
| **Thời lượng** | Đọc 75–90 phút · Luyện tập 1,5–2 giờ · Áp dụng DOM-05: 1 buổi |
| **Cần biết trước** | [G3.01 Nguyên lý thiết kế](01-nguyen-ly.md) (nhất là DIP) · [G0.02 OOP](../gd0-nen-tang/02-oop.md) (interface) · [G5.01 Unit test](../gd5-kiem-thu/01-unit-test.md) (test double) |
| **Dùng cho** | **DOM-05** tách domain khỏi CLI (chính) · SEAT-03 inject `Clock` · M3 Spring Boot |
| **Roadmap** | GĐ3 — Dependency injection |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Chỉ ra trong một đoạn code những **phụ thuộc bị giấu** (`new` dịch vụ, `Instant.now()`, biến `static`, `UUID.randomUUID()`) và giải thích vì sao chúng làm code không test được.
2. Refactor một use case từ "tự tạo phụ thuộc" sang **constructor injection**, từng bước, không làm vỡ hành vi.
3. Thiết kế **port** (`EventRepository`, thời gian) và **adapter** (`InMemoryEventRepository`), và chọn có lý do giữa `java.time.Clock`, `InstantSource` hay interface tự viết.
4. Viết **composition root** trong `TicketHubApp`: tạo đối tượng theo đúng thứ tự, nối vào lệnh picocli, mà test cũ vẫn chạy.
5. Viết test "lượt giữ hết hạn sau 10 phút" chạy trong vài mili giây, bằng đồng hồ giả.
6. Giải thích một **DI container** (như Spring) làm gì ở bên trong, bằng cách tự viết một container 40 dòng, và biết M3 sẽ tự động hóa những gì.

## Bản đồ bài học

```
 1. Bài toán: use case tự new ──► 2. Trực giác: ổ cắm điện ──► 3. Bước 1: domain nhận "now"
                                                                         │
 6. Bước 4: composition root ◄── 5. Bước 3: port & adapter ◄── 4. Bước 2: constructor injection
          │
          ▼
 7. Bước 5: test với đồ giả ──► 8. Bên trong DI container ──► 9. Spring ở M3
                                                                    │
 10. Các kiểu inject, anti-pattern ──► 11. DIP vs DI vs IoC ──► 12. Luyện tập ──► 13. DOM-05
                                                                                     │
                                   16. Ôn tập ◄── 15. Phỏng vấn ◄── 14. Sai lầm ◄────┘
```

> **Về code trong bài.** `SeatCode`, `Seat`, `SeatStatus` và các exception là code **thật** của repo. `Event`, `Hold`, `EventId`... là phiên bản **rút gọn** chỉ đủ để minh họa DI (ví dụ `expireHolds` quét danh sách thay vì dùng heap của SEAT-03). Đoạn có `// ...` hoặc thân hàm chỉ là chú thích `/* ... */` là trích đoạn; mọi đoạn đầy đủ và mọi kết quả in ra đều đã được biên dịch và chạy thật với JDK 21 (picocli 4.7.7, JUnit 6.1.3 như trong `pom.xml`).

---

## 1. Bài toán: use case tự tạo mọi thứ nó cần

### 1.1. Bước 0: cách viết tự nhiên nhất

Bạn vừa tách luật giữ ghế ra khỏi CLI ([G3.01](01-nguyen-ly.md)). Giờ cần hai use case: tạo sự kiện và giữ ghế. Cách viết đầu tiên mà ai cũng nghĩ tới là để mỗi class **tự tạo** thứ nó cần:

```java
final class InMemoryEventRepository {
  private final Map<EventId, Event> events = new HashMap<>();

  Optional<Event> findById(EventId id) {
    return Optional.ofNullable(events.get(id));
  }

  void save(Event event) {
    events.put(event.id(), event);
  }
}

final class CreateEvent {
  private final InMemoryEventRepository events = new InMemoryEventRepository(); // ❌

  EventId execute(String name, int rows, int cols) {
    EventId id = new EventId("E1");
    events.save(new Event(id, name, rows, cols));
    return id;
  }
}

final class HoldSeats {
  private final InMemoryEventRepository events = new InMemoryEventRepository(); // ❌

  Hold execute(EventId eventId, CustomerId customer, Set<SeatCode> seats) {
    Event event = events.findById(eventId).orElseThrow(() -> new EventNotFoundException(eventId));
    Instant now = Instant.now(); // ❌
    event.expireHolds(now);
    Hold hold = event.hold(customer, seats, now, Duration.ofMinutes(10));
    events.save(event);
    return hold;
  }
}
```

Trông gọn gàng. Chạy thử: tạo sự kiện rồi giữ ghế A1.

```java
EventId id = new CreateEvent().execute("Rock Night", 2, 4);
new HoldSeats().execute(id, new CustomerId("u1"), Set.of(SeatCode.parse("A1")));
```

```
Không tìm thấy sự kiện E1
```

### 1.2. Chuyện gì vừa xảy ra?

Vẽ các đối tượng trong bộ nhớ:

```
CreateEvent ──có──► InMemoryEventRepository #1   { E1 → Rock Night }
HoldSeats   ──có──► InMemoryEventRepository #2   { }            ← rỗng!
```

Mỗi use case `new` **kho riêng của mình**. Sự kiện được lưu vào kho #1, còn `HoldSeats` tìm trong kho #2. Hai use case đáng lẽ phải dùng chung một kho, nhưng **không ai có quyền quyết định "dùng chung"**, vì mỗi class tự quyết cho riêng nó.

### 1.3. "Sửa" bằng biến `static`, và cái giá

Phản xạ đầu tiên thường là cho kho thành biến toàn cục:

```java
final class StaticEventStore {
  static final Map<EventId, Event> EVENTS = new HashMap<>(); // ❌ biến toàn cục

  private StaticEventStore() {}
}
```

Giờ hai use case thấy nhau. Nhưng bạn vừa đổi lỗi này lấy ba lỗi khác:

1. **Test ảnh hưởng lẫn nhau.** Test A tạo sự kiện `E1` và giữ A1. Test B chạy sau cũng tạo `E1`... và thấy A1 đã bị giữ. Test B xanh hay đỏ tùy **thứ tự chạy**. JUnit cố ý không chạy các method test theo thứ tự bạn viết, và khi bạn chạy riêng một test trong IDE hay bật chạy song song thì thứ tự lại khác nữa. Bạn sẽ gặp loại lỗi khó chịu nhất: "chạy riêng thì xanh, chạy cả bộ thì đỏ".
2. **Không thay được.** M3 cần PostgreSQL. Mọi chỗ gọi `StaticEventStore.EVENTS` đều phải sửa.
3. **Concurrency.** CONC-01 cho nhiều luồng cùng giữ ghế. Một `HashMap` toàn cục, ai cũng sửa được từ mọi nơi, là chỗ race condition dễ xảy ra nhất ([G0.15](../gd0-nen-tang/15-concurrency.md)).

Đây là **common coupling** ở [G3.01](01-nguyen-ly.md): nhiều module cùng đọc/ghi một biến toàn cục.

### 1.4. Vấn đề thứ hai: thời gian

SEAT-03 yêu cầu: lượt giữ hết hạn sau 10 phút thì ghế về `AVAILABLE`, và **test được mà không phải chờ thật**. Với `Instant.now()` nằm cứng trong `HoldSeats`, test duy nhất có thể viết là:

```java
holdSeats.execute(id, customer, Set.of(a1));
Thread.sleep(Duration.ofMinutes(10));   // ❌ chờ 10 phút thật
// ... kiểm tra A1 đã về AVAILABLE
```

Bảng test ở [G0.09](../gd0-nen-tang/09-heap.md) cho SEAT-03 có 8 trường hợp, phần lớn cần "tua" thời gian. 8 test × 10 phút = **80 phút** cho mỗi lần chạy CI. Còn test biên "đúng 9 phút 59 giây thì chưa hết hạn" thì gần như không thể viết ổn định, vì máy chậm vài trăm mili giây là kết quả đổi.

### 1.5. Tóm lại

`HoldSeats` ở bước 0 có ba **phụ thuộc bị giấu**: kho sự kiện, đồng hồ, và (ngầm) độ dài TTL. "Bị giấu" nghĩa là nhìn chữ ký `new HoldSeats()` bạn không thấy chúng, nên không thể:

| Muốn | Bước 0 có làm được không? |
|---|---|
| Hai use case dùng chung một kho | ❌ Mỗi class tự `new` kho riêng |
| Test với kho rỗng, sạch cho mỗi test | ❌ Hoặc kho riêng không bơm dữ liệu vào được, hoặc kho `static` dùng chung |
| Test "10 phút sau" ngay lập tức | ❌ `Instant.now()` cứng |
| Đổi sang PostgreSQL ở M3 mà không sửa use case | ❌ Use case gọi thẳng `new InMemoryEventRepository()` |

**Dependency injection** giải quyết cả bốn dòng. Ta sẽ đi từng bước.

---

## 2. Trực giác: ổ cắm điện trên tường

Nhìn ổ cắm điện trong phòng bạn:

- Tòa nhà quy định **một chuẩn ổ cắm** (hai chân, 220V). Đó là một **hợp đồng**.
- Quạt, nồi cơm, sạc điện thoại đều làm theo chuẩn đó. Muốn đổi quạt, bạn rút ra cắm cái khác. Không ai phải **đục tường** để đi lại dây.
- Thợ điện khi kiểm tra ổ cắm thì cắm vào một **thiết bị đo** chứ không cần cắm tủ lạnh thật.
- Và quan trọng: cái quạt **không tự nối dây vào nhà máy điện**. Nó chỉ có một phích cắm. **Người khác** (bạn) cắm nó vào.

| Ổ cắm điện | TicketHub |
|---|---|
| Chuẩn ổ cắm do tòa nhà quy định | **Port**: interface do nghiệp vụ định nghĩa (`EventRepository`) |
| Quạt, nồi cơm, sạc | **Adapter**: cài đặt cụ thể (`InMemoryEventRepository`, sau này `PostgresEventRepository`) |
| Thiết bị đo của thợ điện | Đồ giả trong test (repository trong bộ nhớ, đồng hồ giả) |
| Bạn cắm quạt vào ổ | **Composition root**: chỗ tạo đối tượng thật và nối chúng lại |
| Quạt chỉ có phích cắm, không tự nối dây | **Dependency injection**: đối tượng nhận phụ thuộc từ bên ngoài |

**Định nghĩa.** Một **phụ thuộc** (dependency) của đối tượng A là một đối tượng khác mà A cần để làm việc của mình. **Dependency injection** (DI) là kỹ thuật trong đó A **không tự tạo hay tự đi tìm** phụ thuộc, mà **nhận chúng từ bên ngoài**, thường qua constructor.

Chỉ có vậy. Phần còn lại của bài là làm điều đó cho đúng, và hiểu các công cụ (Spring) tự động hóa nó thế nào.

---

## 3. Bước 1: domain nhận "bây giờ" làm tham số

Trước khi đụng tới use case, dọn domain trước. [Class diagram](../../architecture/class-diagram-m0.md), quyết định 3.4: **các method phụ thuộc thời gian nhận `Instant now` thay vì gọi `Instant.now()` bên trong**.

```java
// Event (rút gọn): thời gian được truyền vào, không tự lấy
Hold hold(CustomerId customer, Set<SeatCode> codes, Instant now, Duration ttl) {
  for (SeatCode code : codes) {
    if (!seat(code).isAvailable()) {
      throw new SeatNotAvailableException(code, seat(code).status());
    }
  }
  codes.forEach(code -> seat(code).hold());
  Hold hold = new Hold(new HoldId("H" + nextHold++), customer, codes, now.plus(ttl));
  holds.add(hold);
  return hold;
}

List<Hold> expireHolds(Instant now) { /* nhả các lượt giữ có isExpired(now) */ }
```

Đây là hình thức DI đơn giản nhất: **inject qua tham số method**. `Event` không cần biết đồng hồ nào đang chạy. Test domain chỉ cần truyền các `Instant` khác nhau:

```java
Instant t0 = Instant.parse("2027-03-01T13:00:00Z");
event.hold(customer, Set.of(a1), t0, Duration.ofMinutes(10));
event.expireHolds(t0.plus(Duration.ofMinutes(10)));   // "tua" 10 phút, không chờ gì cả
```

Vì sao domain dùng tham số mà không inject `Clock` qua constructor như use case? Vì `Event` là **entity**, được tạo ra rất nhiều lần (mỗi sự kiện một đối tượng), và nó không nên "biết" về hạ tầng nào cả, kể cả đồng hồ. Thời gian là **dữ liệu đầu vào** của luật nghiệp vụ, giống như danh sách ghế.

Vậy ai lấy giờ thật? Câu trả lời đẩy lên một tầng: **use case**. Và use case lấy từ đâu? Bước 2.

---

## 4. Bước 2: constructor injection

### 4.1. Refactor

Thay vì tự tạo, use case **khai báo** những gì nó cần trong constructor:

```java
final class HoldSeats {
  static final Duration TTL = Duration.ofMinutes(10);

  private final EventRepository events;
  private final Clock clock;

  HoldSeats(EventRepository events, Clock clock) {
    this.events = Objects.requireNonNull(events, "events");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  Hold execute(EventId eventId, CustomerId customer, Set<SeatCode> seats) {
    Event event = events.findById(eventId).orElseThrow(() -> new EventNotFoundException(eventId));
    Instant now = clock.instant();
    event.expireHolds(now);
    Hold hold = event.hold(customer, seats, now, TTL);
    events.save(event);
    return hold;
  }
}

final class CreateEvent {
  private final EventRepository events;
  private int nextId = 1;

  CreateEvent(EventRepository events) {
    this.events = Objects.requireNonNull(events, "events");
  }

  EventId execute(String name, int rows, int cols) {
    EventId id = new EventId("E" + nextId++);
    events.save(new Event(id, name, rows, cols));
    return id;
  }
}
```

So với bước 0, chỉ có ba thay đổi:

1. `new InMemoryEventRepository()` biến mất, thay bằng tham số constructor kiểu **interface** `EventRepository`.
2. `Instant.now()` thành `clock.instant()`, với `clock` là tham số constructor.
3. Kiểm tra `null` ngay trong constructor.

Phần thân `execute` gần như giữ nguyên. Đây là điểm đáng chú ý: **DI không thay đổi logic, nó chỉ đổi ai chịu trách nhiệm tạo phụ thuộc**.

### 4.2. Vì sao là constructor mà không phải cách khác?

| Đặc điểm | Constructor injection mang lại | Vì sao quan trọng |
|---|---|---|
| Trường `final` | Phụ thuộc không đổi sau khi tạo | Không ai "lén" thay repository giữa chừng; an toàn hơn khi nhiều luồng dùng chung (CONC) |
| Đối tượng luôn **đầy đủ** | Không thể có `HoldSeats` mà thiếu `clock` | Không có trạng thái "tạo xong nhưng chưa dùng được" |
| Phụ thuộc **hiện ra** ở chữ ký | Đọc `HoldSeats(EventRepository, Clock)` là biết nó đụng vào kho và thời gian | Review dễ; constructor dài 7 tham số là **tín hiệu** class làm quá nhiều việc (SRP) |
| Lỗi thiếu phụ thuộc xảy ra **ngay lúc tạo** | `requireNonNull` ném ở composition root | Lỗi xuất hiện ở đúng chỗ gây ra, không phải ở giữa một lệnh giữ ghế 3 phút sau |
| Không cần framework | Chỉ là Java thường | Domain và application dùng lại nguyên vẹn ở M3 |

So sánh với **setter injection** để thấy rõ dòng thứ tư:

```java
HoldSeats holdSeats = new HoldSeats();
holdSeats.setEvents(events);
// quên holdSeats.setClock(clock);
// ... ba màn hình code sau, lúc người dùng gõ lệnh "seat hold":
// NullPointerException: Cannot invoke "java.time.Clock.instant()" because "this.clock" is null
```

Stack trace chỉ vào `execute`, trong khi lỗi thật nằm ở chỗ lắp ráp. Với constructor injection, quên tham số là **lỗi biên dịch**.

---

## 5. Bước 3: port và adapter

`HoldSeats` giờ phụ thuộc vào hai **abstraction**: `EventRepository` và `Clock`. Theo DIP ([G3.01](01-nguyen-ly.md)), chúng là **port**: cổng mà nghiệp vụ mở ra, theo ngôn ngữ của nghiệp vụ, để thế giới bên ngoài cắm vào.

### 5.1. Port lưu trữ: `EventRepository`

```java
/** Port: nghiệp vụ nói nó cần gì từ nơi lưu sự kiện. */
interface EventRepository {
  Optional<Event> findById(EventId id);

  void save(Event event);
}

/** Adapter: một cách cài đặt port, lưu trong bộ nhớ. */
final class InMemoryEventRepository implements EventRepository {
  private final Map<EventId, Event> events = new HashMap<>();

  @Override
  public Optional<Event> findById(EventId id) {
    return Optional.ofNullable(events.get(id));
  }

  @Override
  public void save(Event event) {
    events.put(event.id(), event);
  }
}
```

Ba quyết định nhỏ trong đoạn này, mỗi cái có lý do:

| Quyết định | Lý do | Phương án khác |
|---|---|---|
| `findById` trả `Optional<Event>` | "Không có" là tình huống bình thường (người dùng gõ sai mã); `Optional` buộc người gọi xử lý | Trả `null`: dễ quên kiểm tra. Ném exception ngay trong repository: repository phải biết lỗi nghiệp vụ nào cần ném |
| **Use case** ném `EventNotFoundException` | Đó là lỗi nghiệp vụ trong glossary; use case biết ngữ cảnh | |
| Interface nằm ở `application.port`, adapter ở `infrastructure` | DIP: mũi tên từ `infrastructure` chỉ vào nghiệp vụ, không ngược lại | Đặt interface ở `infrastructure`: `application` vẫn phải import `infrastructure` |

> 💬 **Nói thật:** với `InMemoryEventRepository`, `save` gần như không làm gì, vì `Event` đã được sửa trực tiếp trong bộ nhớ (cùng một đối tượng). Vẫn gọi `save` vì **hợp đồng** của port phải đúng cho mọi adapter: với file JSON (DOC-03) hay PostgreSQL (M3), không gọi `save` là mất dữ liệu. Use case viết theo hợp đồng, không theo cài đặt hiện tại.

### 5.2. Port thời gian: `java.time.Clock` bên trong

JDK đã có sẵn một abstraction cho "bây giờ": `java.time.Clock`. Đó là một **abstract class** (không phải interface) với method chính `instant()`. Các cài đặt có sẵn:

| Gọi | Trả về | Dùng khi |
|---|---|---|
| `Clock.systemUTC()` | Đồng hồ hệ thống, múi giờ UTC | Chạy thật (composition root) |
| `Clock.fixed(instant, zone)` | Luôn trả đúng một `Instant` | Test cần thời điểm cố định |
| `Clock.offset(base, duration)` | Đồng hồ `base` cộng thêm `duration` | Test "10 phút sau" mà không cần sửa đồng hồ cũ |

Chạy thử:

```java
Instant t0 = Instant.parse("2027-03-01T13:00:00Z");
Clock fixed = Clock.fixed(t0, ZoneOffset.UTC);
System.out.println(fixed.instant() + " " + fixed.instant());
System.out.println(Clock.offset(fixed, Duration.ofMinutes(10)).instant());
System.out.println(LocalDateTime.now(Clock.fixed(t0, ZoneId.of("Asia/Ho_Chi_Minh"))));
```

```
2027-03-01T13:00:00Z 2027-03-01T13:00:00Z
2027-03-01T13:10:00Z
2027-03-01T20:00
```

Dòng cuối cho thấy thêm một lợi ích: mọi API thời gian của JDK (`LocalDateTime.now(clock)`, `LocalDate.now(clock)`...) đều nhận `Clock`. Một đồng hồ giả điều khiển được **tất cả**.

Từ Java 17, `Clock` cài đặt thêm một interface hẹp hơn: **`java.time.InstantSource`**, chỉ có ý nghĩa "cho tôi biết bây giờ là `Instant` nào". `Clock.systemUTC() instanceof InstantSource` là `true`.

### 5.3. Chọn port thời gian nào?

| Phương án | Ưu | Nhược |
|---|---|---|
| **`java.time.Clock`** | Backlog và class diagram đã chọn; có sẵn `fixed`, `offset`; dùng được với mọi API `now(clock)` của JDK | Rộng hơn nhu cầu (có cả múi giờ); là abstract class nên tự viết đồng hồ giả phải kế thừa |
| `java.time.InstantSource` | Hẹp đúng nhu cầu (ISP); là interface nên đồng hồ giả có thể là một lambda | Ít người biết hơn; `LocalDate.now(...)` cần `Clock` chứ không nhận `InstantSource` |
| Interface tự viết `TimeSource { Instant now(); }` | Tên theo ý mình; hoàn toàn kiểm soát | Viết lại thứ JDK đã có; mỗi người mới vào lại phải học |

**Gợi ý cho M0:** dùng `java.time.Clock`. Nó là thư viện chuẩn, **ổn định** hơn bất cứ thứ gì bạn tự viết, nên phụ thuộc thẳng vào nó không vi phạm DIP: DIP lo về phụ thuộc vào **chi tiết dễ đổi**, còn `Clock` là abstraction, không phải chi tiết. Lưu ý là `package-info.java` của `application.port` có nhắc "Clock": hiểu là "port thời gian, dùng `java.time.Clock`", **đừng** tự tạo một interface tên `Clock` trùng tên với JDK.

### 5.4. Port không chỉ có hai cái này

Bất cứ thứ gì làm kết quả **phụ thuộc vào thế giới bên ngoài** hoặc **không xác định** đều là ứng viên làm port:

| Phụ thuộc giấu | Hậu quả khi test | Port |
|---|---|---|
| `Instant.now()`, `LocalDate.now()` | Không tua được thời gian | `Clock` |
| `UUID.randomUUID()` | Mã giữ ghế mỗi lần chạy một khác, không `assertEquals` được | `IdGenerator` (hoặc `Supplier<HoldId>`) |
| `new Random()` | Kết quả gợi ý ghế ngẫu nhiên, test chập chờn | Truyền `Random` có seed, hoặc một port |
| `System.out.println` trong use case | Không kiểm tra được output; use case dính vào console | Trả kết quả về cho CLI in; hoặc port `Notifier` |
| `Files.readString(...)` | Test cần file thật | Port lưu trữ |

---

## 6. Bước 4: composition root

### 6.1. Ai gọi `new`?

Các class giờ đều **nhận** phụ thuộc. Nhưng phải có **ai đó** tạo ra chúng. Chỗ đó gọi là **composition root**: một chỗ duy nhất, gần điểm vào của chương trình nhất, nơi tạo mọi đối tượng dịch vụ thật và nối chúng lại.

Trong TicketHub, chỗ đó đã được đặt tên sẵn. Javadoc hiện tại của `TicketHubApp`:

> Đây cũng là "composition root": nơi duy nhất tạo và nối các đối tượng với nhau (dependency injection bằng tay, xem story DOM-05).

### 6.2. Lắp từng bước

Phiên bản tối giản, viết trong một `main` để thấy rõ thứ tự:

```java
Clock clock = Clock.systemUTC();
EventRepository events = new InMemoryEventRepository();
CreateEvent createEvent = new CreateEvent(events);
HoldSeats holdSeats = new HoldSeats(events, clock);

EventId id = createEvent.execute("Rock Night", 2, 4);
Hold hold = holdSeats.execute(id, new CustomerId("u1"), Set.of(SeatCode.parse("A1")));
System.out.println("Giữ được " + hold.id().value() + " " + hold.seats());
```

```
Giữ được H1 [A1]
```

Lỗi "Không tìm thấy sự kiện E1" ở mục 1.1 biến mất. Theo dõi bộ nhớ sau từng dòng:

| Sau dòng | Đối tượng đã có | Ghi chú |
|---|---|---|
| 1 | `clock` | Lá của cây phụ thuộc: không cần gì |
| 2 | `clock`, `events` (kho **#1**) | Lá |
| 3 | + `createEvent` → kho #1 | Cần `events`, đã có |
| 4 | + `holdSeats` → kho #1, `clock` | Cùng **một** kho #1 với `createEvent` |
| 6 | Kho #1: `{ E1 → Rock Night }` | |
| 7 | `holdSeats` tìm `E1` trong kho #1: thấy | |

```
             clock ◄──────────────┐
                                  │
  createEvent ──► events (kho #1) ◄── holdSeats
```

Hai điều rút ra:

1. **Thứ tự tạo đi từ lá lên gốc.** Một đối tượng chỉ tạo được khi mọi phụ thuộc của nó đã có. Đây là **thứ tự topo** (topological order) của đồ thị phụ thuộc ([G0.11](../gd0-nen-tang/11-graph.md)). Lắp tay thì bạn tự sắp thứ tự; container (mục 8) tự tính.
2. **"Dùng chung" giờ là một quyết định có chủ đích**, viết ra ở một chỗ: cả hai use case nhận cùng biến `events`. Muốn mỗi cái một kho (hiếm khi), bạn cũng thấy rõ ở đây.

### 6.3. Luật của composition root

- **Chỉ một chỗ.** Mọi `new` cho **dịch vụ** (repository, use case, lệnh CLI) nằm ở đây. Code còn lại không `new` dịch vụ.
- **Value object và entity vẫn `new` bình thường** ở bất cứ đâu: `SeatCode.parse("A1")`, `new Seat(code)`, `new Event(...)` trong use case `CreateEvent`. Chúng là **dữ liệu**, không phải dịch vụ cần thay thế khi test.
- **Composition root được phép biết mọi tầng.** Nó là chỗ duy nhất import cả `infrastructure`, `application` và `cli`. Đó không phải vi phạm DIP: nó là "người cắm phích", đứng ngoài các tầng.
- **Composition root không chứa logic nghiệp vụ.** Chỉ tạo và nối. Có `if` nghiệp vụ ở đây là dấu hiệu đặt nhầm chỗ.

### 6.4. Vòng đời: "một" là bao lâu?

Trong `main` ở trên, mỗi dịch vụ được tạo **đúng một lần** và sống suốt tiến trình. Đó là vòng đời **singleton theo quy ước**: không có gì ngăn tạo thêm, chỉ là composition root chọn tạo một. (So sánh với pattern Singleton "cấm tạo thêm" ở [G3.03](03-pattern-creational.md).)

> 💬 **Nói thật về M0:** `InMemoryEventRepository` chỉ sống bằng tuổi của tiến trình. Nếu mỗi lần bạn gõ `tickethub seat hold ...` là một tiến trình Java mới, kho sẽ rỗng lại mỗi lần. Đó là lý do backlog có **REPL** (vòng lặp đọc lệnh tự viết): một tiến trình, một composition root, nhiều lệnh dùng chung kho. Lưu bền giữa các lần chạy là việc của DOC-03 (file JSON) và M3 (PostgreSQL), và nhờ port, chỉ cần đổi adapter ở composition root.

---

## 7. Bước 5: test với đồ giả

### 7.1. Đồng hồ tua được

`Clock.fixed` luôn trả một giá trị. Muốn "tua" giữa chừng trong một test, ta tự viết một đồng hồ nhỏ (bạn sẽ tự viết nó ở Bài 2, mục 12; tạm coi nó có method `advance(Duration)`).

### 7.2. Test không thể viết ở bước 0, giờ viết được

```java
class HoldSeatsTest {

  private static final Instant T0 = Instant.parse("2027-03-01T13:00:00Z");
  private static final SeatCode A1 = SeatCode.parse("A1");

  private final MutableClock clock = new MutableClock(T0);
  private final EventRepository events = new InMemoryEventRepository();
  private final EventId eventId = new CreateEvent(events).execute("Rock Night", 2, 4);
  private final HoldSeats holdSeats = new HoldSeats(events, clock);
  private final ExpireHolds expireHolds = new ExpireHolds(events, clock);

  @Test
  void holdExpiresExactlyAfterTtl() {
    holdSeats.execute(eventId, new CustomerId("u1"), Set.of(A1));

    clock.advance(Duration.ofMinutes(10).minusSeconds(1));
    assertThat(expireHolds.execute(eventId)).isEmpty();
    assertThat(statusOfA1()).isEqualTo(SeatStatus.HELD);

    clock.advance(Duration.ofSeconds(1));
    assertThat(expireHolds.execute(eventId)).hasSize(1);
    assertThat(statusOfA1()).isEqualTo(SeatStatus.AVAILABLE);
  }

  @Test
  void unknownEventIsReported() {
    assertThatThrownBy(() -> holdSeats.execute(new EventId("E404"), new CustomerId("u1"), Set.of(A1)))
        .isInstanceOf(EventNotFoundException.class)
        .hasMessageContaining("E404");
  }

  private SeatStatus statusOfA1() {
    return events.findById(eventId).orElseThrow().statusOf(A1);
  }
}
```

(`ExpireHolds` là một use case nhỏ: lấy sự kiện, gọi `event.expireHolds(clock.instant())`, lưu lại.)

Kết quả: **2 test xanh**, và test "10 phút" chạy xong ngay, không chờ gì. Để ý ba điều:

1. **Mỗi test có đồ mới.** JUnit tạo một đối tượng `HoldSeatsTest` mới cho **mỗi** method test, nên các trường được khởi tạo lại: kho mới, đồng hồ mới. Không còn chuyện test ảnh hưởng nhau như với biến `static` ở mục 1.3.
2. **Test biên chính xác tới từng giây** (9 phút 59 giây: chưa; 10 phút: rồi), điều không thể làm ổn định với `Thread.sleep`.
3. **Không có thư viện mock nào.** `InMemoryEventRepository` là một **fake**: một cài đặt thật nhưng đơn giản. `MutableClock` cũng là fake. Với port nhỏ, fake viết tay thường dễ đọc hơn mock ([G5.01](../gd5-kiem-thu/01-unit-test.md) so sánh các loại test double).

> ✅ **Tự kiểm tra 7.** (a) Vì sao trong test này `InMemoryEventRepository` là "đồ giả", trong khi ở `main` nó lại là "đồ thật"? (b) Nếu `HoldSeats` gọi `Instant.now()` thay vì `clock.instant()` ở **một** chỗ, test nào ở trên sẽ phát hiện ra?
> <details><summary>Đáp án</summary>(a) "Thật" hay "giả" là vai trò, không phải bản chất class. Ở M0, lưu trong bộ nhớ chính là cách lưu thật của sản phẩm. Từ M3, adapter thật là PostgreSQL, còn bản trong bộ nhớ chỉ còn dùng làm fake trong test. Use case không cần biết. (b) <code>holdExpiresExactlyAfterTtl</code>: lượt giữ sẽ có <code>expiresAt</code> theo giờ thật của năm nay, không phải 2027, nên tua 10 phút từ T0 không làm nó hết hạn. Test đỏ ở dòng <code>hasSize(1)</code>. Đây là lý do test biên đáng giá.</details>

---

## 8. Bên trong một DI container

Lắp tay trong `main` là đủ cho M0. Nhưng ở M3, Spring sẽ "tự" làm việc này, và nếu không hiểu nó làm gì, bạn sẽ thấy nó như phép màu. Cách tốt nhất để hết thấy phép màu là **tự viết một cái**.

### 8.1. Một container 40 dòng

Ý tưởng: muốn tạo `HoldSeats`, đọc constructor của nó bằng **reflection** (khả năng của Java tự xem cấu trúc class lúc chạy), thấy nó cần `EventRepository` và `Clock`, **đệ quy** tạo từng cái, rồi gọi constructor. Nhớ lại đối tượng đã tạo để lần sau dùng lại.

```java
/** Một "DI container" đồ chơi, khoảng 40 dòng, để thấy Spring làm gì ở bên dưới. */
final class MiniContainer {
  private final Map<Class<?>, Class<?>> bindings = new HashMap<>();
  private final Map<Class<?>, Object> singletons = new HashMap<>();

  /** Khi ai cần {@code type}, hãy tạo {@code impl}. */
  <T> void bind(Class<T> type, Class<? extends T> impl) {
    bindings.put(type, impl);
  }

  /** Dùng đúng đối tượng này cho {@code type} (cho những thứ không tự tạo được, như Clock). */
  <T> void register(Class<T> type, T instance) {
    singletons.put(type, instance);
  }

  <T> T get(Class<T> type) {
    Object existing = singletons.get(type);
    if (existing != null) {
      return type.cast(existing); // mỗi loại chỉ tạo một lần
    }
    Class<?> impl = bindings.getOrDefault(type, type);
    Constructor<?>[] constructors = impl.getDeclaredConstructors();
    if (constructors.length != 1) {
      throw new IllegalStateException(impl.getSimpleName() + " phải có đúng một constructor");
    }
    Constructor<?> constructor = constructors[0];
    Class<?>[] paramTypes = constructor.getParameterTypes();
    Object[] args = new Object[paramTypes.length];
    for (int i = 0; i < paramTypes.length; i++) {
      args[i] = get(paramTypes[i]); // đệ quy: tạo phụ thuộc trước
    }
    try {
      Object created = constructor.newInstance(args);
      System.out.println("  tạo " + impl.getSimpleName());
      singletons.put(type, created);
      return type.cast(created);
    } catch (InstantiationException | IllegalAccessException | InvocationTargetException e) {
      throw new IllegalStateException("Không tạo được " + impl.getSimpleName(), e);
    }
  }
}
```

Dùng nó:

```java
MiniContainer container = new MiniContainer();
container.register(Clock.class, Clock.systemUTC());
container.bind(EventRepository.class, InMemoryEventRepository.class);
HoldSeats h = container.get(HoldSeats.class);
CreateEvent c = container.get(CreateEvent.class);
ExpireHolds x = container.get(ExpireHolds.class);
System.out.println("Cùng một repository? " + (container.get(EventRepository.class)
    == container.get(EventRepository.class)));
```

```
  tạo InMemoryEventRepository
  tạo HoldSeats
  tạo CreateEvent
  tạo ExpireHolds
Cùng một repository? true
```

### 8.2. Theo dõi lời gọi `get(HoldSeats.class)`

| Bước | Ngăn xếp lời gọi | Việc làm | `singletons` sau bước |
|---|---|---|---|
| 1 | `get(HoldSeats)` | Không có sẵn. Constructor cần `(EventRepository, Clock)` | `{Clock}` |
| 2 | `get(HoldSeats)` → `get(EventRepository)` | Không có sẵn. `bindings` nói: tạo `InMemoryEventRepository`. Constructor không tham số | |
| 3 | ↳ trả về | `new InMemoryEventRepository()`, in "tạo InMemoryEventRepository" | `{Clock, EventRepository}` |
| 4 | `get(HoldSeats)` → `get(Clock)` | Có sẵn (đã `register`), trả luôn | |
| 5 | `get(HoldSeats)` | `new HoldSeats(repo, clock)`, in "tạo HoldSeats" | `{Clock, EventRepository, HoldSeats}` |
| 6 | `get(CreateEvent)` | Cần `EventRepository`: **có sẵn**, không tạo lại | `+ CreateEvent` |

Đệ quy đi **xuống** tới lá rồi tạo **ngược lên**: đúng thứ tự topo bạn đã tự sắp ở mục 6.2, giờ máy tự tính. Và vì `singletons` nhớ lại đối tượng, `CreateEvent` nhận đúng kho mà `HoldSeats` đang dùng.

### 8.3. Phụ thuộc vòng

Nếu `A` cần `B` và `B` cần `A` thì sao?

```java
final class A {
  A(B b) {}
}

final class B {
  B(A a) {}
}
```

`get(A)` gọi `get(B)`, `get(B)` gọi `get(A)`, rồi lại `get(B)`... không bao giờ dừng, cho tới khi ngăn xếp tràn:

```
StackOverflowError
```

Với constructor injection, vòng phụ thuộc **không thể** tạo được, kể cả khi bạn lắp tay (thử viết `new A(new B(???))`). Đây là **ưu điểm**: phụ thuộc vòng gần như luôn là dấu hiệu thiết kế sai (hai class nên gộp, hoặc có một khái niệm thứ ba chưa được tách ra). Container tốt sẽ phát hiện vòng và báo lỗi rõ ràng thay vì tràn ngăn xếp. Bạn sẽ tự thêm việc đó ở Bài 5.

---

## 9. Spring ở M3: cái gì được tự động hóa

> Đoạn code trong mục này là **minh họa cho M3**, chưa biên dịch được ở M0 vì repo chưa có Spring.

### 9.1. Cùng use case, thêm vài annotation

```java
@Service
public class HoldSeats {
  private final EventRepository events;
  private final Clock clock;

  public HoldSeats(EventRepository events, Clock clock) {   // chỉ một constructor: không cần @Autowired
    this.events = events;
    this.clock = clock;
  }
  // execute(...) giữ nguyên
}

@Repository
public class JpaEventRepository implements EventRepository { /* ... */ }

@Configuration
public class TimeConfig {
  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }
}
```

### 9.2. Đối chiếu với `MiniContainer`

| Việc | `MiniContainer` (mục 8) | Spring |
|---|---|---|
| Biết có những class nào cần quản lý | Bạn gọi `get(...)`, `bind(...)` | **Component scan**: quét package tìm class có `@Component`, `@Service`, `@Repository`... |
| Interface → cài đặt nào | `bind(EventRepository.class, InMemory...)` | Tự tìm class duy nhất cài interface đó; nhiều cái thì báo lỗi (hoặc bạn chọn bằng `@Primary`, `@Qualifier`) |
| Đối tượng không tự tạo được (`Clock`) | `register(Clock.class, ...)` | Method `@Bean` trong class `@Configuration` |
| Đọc constructor, tạo phụ thuộc trước | Reflection + đệ quy | Cũng dựa trên reflection; class có **một** constructor thì Spring dùng luôn, không cần `@Autowired` (từ Spring 4.3) |
| Mỗi loại một đối tượng | Map `singletons` | Phạm vi (scope) mặc định là **singleton**: một đối tượng cho mỗi container |
| Phụ thuộc vòng | Tràn ngăn xếp | Báo lỗi lúc khởi động; Spring Boot từ 2.6 mặc định **cấm** vòng phụ thuộc |

Ngoài ra Spring còn làm những việc `MiniContainer` không làm: quản lý vòng đời (khởi tạo, đóng kết nối khi tắt), đọc cấu hình theo môi trường, và bọc đối tượng bằng **proxy** để thêm hành vi như `@Transactional` ([G3.04](04-pattern-structural.md), [G4.03](../gd4-backend/03-spring-boot.md)).

### 9.3. Điều không đổi

Đặt `HoldSeats` của M0 cạnh bản M3: **thân class giống hệt**, chỉ thêm `@Service` và đổi phạm vi truy cập. Test với `MutableClock` và `InMemoryEventRepository` **vẫn chạy y nguyên**, không cần khởi động Spring. Đó là lời hứa của backlog (mục 0): "Domain viết bằng Java thuần sẽ dùng lại nguyên vẹn ở M3".

Và đó là lý do làm tay ở M0: **DI không phải phép màu của Spring**. Nó chỉ là "truyền phụ thuộc qua constructor". Spring tự động hóa phần **lắp ráp** (composition root), không thay đổi cách bạn viết class.

---

## 10. Các kiểu inject và các anti-pattern

| Cách | Ví dụ | Khi nào dùng | Rủi ro |
|---|---|---|---|
| **Constructor** | `new HoldSeats(events, clock)` | **Mặc định** cho phụ thuộc bắt buộc | Constructor quá dài: dấu hiệu class làm quá nhiều |
| **Tham số method** | `event.hold(..., now, ttl)` | Giá trị thay đổi mỗi lần gọi; entity/domain | Truyền lan qua nhiều tầng nếu lạm dụng |
| Setter | `holdSeats.setClock(clock)` | Phụ thuộc thật sự **tùy chọn**, có giá trị mặc định hợp lý | Quên gọi: `NullPointerException` ở xa chỗ gây lỗi; trường không `final` được |
| Field (`@Autowired` trên trường) | Chỉ có với framework | Hầu như không nên | Phụ thuộc bị giấu; không tạo được đối tượng ngoài framework, test phải dựng container |

Hai **anti-pattern** (cách làm phổ biến nhưng có hại) cần nhận ra:

**Service Locator.** Một sổ đăng ký toàn cục, ai cần gì thì tự vào lấy:

```java
Clock clock = Registry.get(Clock.class);   // ❌ ẩn trong thân method
```

Nhìn có vẻ "linh hoạt", nhưng chữ ký `new HoldSeats()` lại không cho biết nó cần gì. Test phải nhớ đăng ký đủ mọi thứ vào `Registry` trước, và `Registry` toàn cục quay lại đúng vấn đề của mục 1.3.

**Singleton `getInstance()`.** `SystemClock.getInstance().now()` là một service locator chỉ cho một loại. Lý do và cách gỡ ở [G3.03](03-pattern-creational.md).

---

## 11. Dependency Inversion, Dependency Injection, Inversion of Control

Ba thuật ngữ nghe giống nhau, hay bị dùng lẫn:

| Thuật ngữ | Loại | Ý nghĩa | Trong TicketHub |
|---|---|---|---|
| **Dependency Inversion** (chữ D trong SOLID) | Nguyên lý | Nghiệp vụ và chi tiết cùng phụ thuộc vào abstraction; abstraction thuộc phía nghiệp vụ | `EventRepository` ở `application.port`, adapter ở `infrastructure` |
| **Dependency Injection** | Kỹ thuật | Đối tượng nhận phụ thuộc từ bên ngoài, không tự tạo | Constructor của `HoldSeats`; composition root |
| **Inversion of Control** (IoC) | Khái niệm rộng | Luồng điều khiển bị "đảo": framework gọi code của bạn, thay vì bạn gọi framework | picocli đọc dòng lệnh rồi **gọi** `call()` của bạn; Spring tạo và gọi đối tượng của bạn |

IoC đôi khi được gọi là **"nguyên lý Hollywood"**: *"Don't call us, we'll call you"* (đừng gọi chúng tôi, chúng tôi sẽ gọi bạn). Bạn không viết vòng lặp đọc tham số dòng lệnh; bạn viết `call()` và picocli gọi nó đúng lúc. DI là **một dạng** IoC: bạn không tự đi tạo phụ thuộc, có người khác đưa vào.

Quan hệ: **DI là cách phổ biến nhất để thực hiện DIP**. Nhưng có thể dùng DI mà không có DIP (inject thẳng `InMemoryEventRepository`, một class cụ thể), và khi đó bạn có được khả năng lắp ráp nhưng chưa có khả năng thay thế.

---

## 12. Luyện tập

Viết vào thư mục nháp **ngoài repo**. Các bài dùng `SeatCode`, `Seat` thật: biên dịch domain của repo ra thư mục nháp như hướng dẫn ở [G3.01](01-nguyen-ly.md), mục 11, rồi chạy `java -cp dom TênFile.java`.

### Bài 1: gỡ phụ thuộc giấu

```java
class ExpireHoldsJob {
  void run() {
    new InMemoryEventRepository().findAll().forEach(e -> e.expireHolds(Instant.now()));
  }
}
```

Liệt kê các phụ thuộc bị giấu, giải thích vì sao đoạn này **không bao giờ làm được gì có ích** (gợi ý: mục 1.2), rồi viết lại cho inject được.

### Bài 2: `MutableClock`

Viết `final class MutableClock extends Clock` có constructor `MutableClock(Instant start)` và method `advance(Duration)`. Kiểm tra:

```java
MutableClock clock = new MutableClock(Instant.parse("2027-03-01T13:00:00Z"));
System.out.println(clock.instant());
clock.advance(Duration.ofMinutes(10));
System.out.println(clock.instant());
System.out.println(LocalDateTime.now(clock));
```

**Kết quả mong đợi:**

```
2027-03-01T13:00:00Z
2027-03-01T13:10:00Z
2027-03-01T13:10
```

`Clock` có ba method trừu tượng bạn phải cài: `instant()`, `getZone()`, `withZone(ZoneId)`.

### Bài 3: tìm port

Đoạn code sau có những phụ thuộc nào nên thành port? Với mỗi cái, đề xuất tên port và cách giả trong test.

```java
final class ConfirmBooking {
  BookingId execute(HoldId holdId) {
    Event event = EventStore.INSTANCE.findByHold(holdId);
    Booking booking = event.confirm(holdId, Instant.now());
    booking.assignCode("BK-" + UUID.randomUUID());
    new JsonFileBookingStore(Path.of("bookings.json")).save(booking);
    System.out.println("Đã xác nhận " + booking.id());
    return booking.id();
  }
}
```

### Bài 4: test biên cho `HoldSeats`

Dùng `HoldSeats`, `CreateEvent`, `ExpireHolds`, `InMemoryEventRepository` (mục 4–7) và `MutableClock` (Bài 2), viết thêm test:

- (a) Giữ A1 lúc T0. Tua 5 phút. Giữ A2. Tua thêm 5 phút. Gọi `ExpireHolds`: **chỉ** A1 được nhả, A2 vẫn `HELD`.
- (b) Giữ A1 lúc T0. Tua 10 phút. Người khác giữ A1: **thành công**, vì `HoldSeats` gọi `expireHolds(now)` trước khi giữ.

Viết bằng JUnit nếu bạn đã dựng project test, hoặc bằng `main` có in ra kết quả để tự so.

### Bài 5: container phát hiện vòng

Sửa `MiniContainer` (mục 8.1) để khi gặp phụ thuộc vòng thì ném `IllegalStateException` với thông báo chỉ rõ đường vòng. Với ba class `A(B)`, `B(C)`, `C(A)`, `get(A.class)` phải ném:

```
Phụ thuộc vòng: A → B → C → A
```

### Bài 6 (repo): săn thời gian và ngẫu nhiên bị giấu

Ở thư mục gốc repo:

```bash
grep -rnE "Instant\.now\(\)|LocalDate(Time)?\.now\(\)|UUID\.randomUUID\(\)|new Random\(" src/main/java
echo "exit=$?"
```

**Kết quả mong đợi** với code hiện tại: không có dòng nào, `exit=1`. Sau DOM-05 và SEAT-03, chạy lại: vẫn phải **không có dòng nào**. (Composition root dùng `Clock.systemUTC()`, không dùng `Instant.now()`.) Nếu có, hỏi: chỗ đó có test được không?

<details>
<summary>💡 Gợi ý</summary>

- **Bài 1:** đếm số lần `new`. Kho vừa tạo ra chứa gì?
- **Bài 2:** lưu `Instant now` và `ZoneId zone` trong trường. `withZone` trả về một `MutableClock` mới.
- **Bài 3:** tìm `INSTANCE`, `now()`, `random`, `new ...Store`, `System.out`.
- **Bài 4 (b):** cần `CustomerId` khác nhau cho hai người, nhưng điều đó không ảnh hưởng luật.
- **Bài 5:** giữ một tập "đang tạo dở" theo thứ tự (`LinkedHashSet`). Thêm vào trước khi tạo phụ thuộc, bỏ ra trong `finally`. Nếu thêm vào thất bại (đã có) thì đó là vòng.

</details>

<details>
<summary>🔑 Lời giải Bài 1–3</summary>

**Bài 1.** Ba phụ thuộc giấu: kho sự kiện (`new InMemoryEventRepository()`), thời gian (`Instant.now()`), và ngầm định "job này chạy cho mọi sự kiện". Kho vừa `new` thì **rỗng**, nên `findAll()` không trả về gì, job chạy mà không nhả được lượt giữ nào. Bản inject được:

```java
final class ExpireHoldsJob {
  private final EventRepository events;
  private final Clock clock;

  ExpireHoldsJob(EventRepository events, Clock clock) {
    this.events = Objects.requireNonNull(events, "events");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  void run() {
    Instant now = clock.instant();   // lấy một lần: mọi sự kiện dùng cùng một "bây giờ"
    for (Event event : events.findAll()) {
      event.expireHolds(now);
      events.save(event);
    }
  }
}
```

(Cần thêm `findAll()` vào port. Đây là lúc **có client thật cần** nó, nên thêm là đúng, không phải YAGNI.)

**Bài 2.**

```java
final class MutableClock extends Clock {
  private Instant now;
  private final ZoneId zone;

  MutableClock(Instant start) {
    this(start, ZoneOffset.UTC);
  }

  private MutableClock(Instant start, ZoneId zone) {
    this.now = start;
    this.zone = zone;
  }

  void advance(Duration duration) {
    now = now.plus(duration);
  }

  @Override
  public Instant instant() {
    return now;
  }

  @Override
  public ZoneId getZone() {
    return zone;
  }

  @Override
  public Clock withZone(ZoneId newZone) {
    return new MutableClock(now, newZone);
  }
}
```

Lưu ý: đồng hồ trả về từ `withZone` là một **bản sao độc lập**, `advance` trên bản gốc không làm nó chạy theo. Với test M0 thì không sao (use case chỉ gọi `instant()`). Đây cũng là lý do `MutableClock` chỉ nên nằm trong **test**, không bao giờ trong code chạy thật.

**Bài 3.**

| Phụ thuộc giấu | Port | Đồ giả trong test |
|---|---|---|
| `EventStore.INSTANCE` | `EventRepository` (thêm `findByHold` nếu cần) | `InMemoryEventRepository` |
| `Instant.now()` | `Clock` | `MutableClock` / `Clock.fixed` |
| `UUID.randomUUID()` | `IdGenerator` (hoặc `Supplier<BookingCode>`) | Bộ sinh tuần tự `BK-1`, `BK-2`... |
| `new JsonFileBookingStore(...)` | `BookingRepository` | `InMemoryBookingRepository` |
| `System.out.println` | Không cần port: **trả kết quả về**, để CLI in | |

Constructor sau khi sửa: `ConfirmBooking(EventRepository, BookingRepository, Clock, IdGenerator)`. Bốn tham số, mỗi cái một lý do rõ ràng.

</details>

<details>
<summary>🔑 Lời giải Bài 4–5</summary>

**Bài 4** (dạng JUnit; cùng các trường như `HoldSeatsTest` ở mục 7.2):

```java
@Test
void onlyTheOlderHoldExpires() {
  holdSeats.execute(eventId, new CustomerId("u1"), Set.of(A1));
  clock.advance(Duration.ofMinutes(5));
  holdSeats.execute(eventId, new CustomerId("u2"), Set.of(A2));
  clock.advance(Duration.ofMinutes(5));

  assertThat(expireHolds.execute(eventId)).hasSize(1);
  Event event = events.findById(eventId).orElseThrow();
  assertThat(event.statusOf(A1)).isEqualTo(SeatStatus.AVAILABLE);
  assertThat(event.statusOf(A2)).isEqualTo(SeatStatus.HELD);
}

@Test
void expiredSeatCanBeHeldAgain() {
  holdSeats.execute(eventId, new CustomerId("u1"), Set.of(A1));
  clock.advance(Duration.ofMinutes(10));

  Hold second = holdSeats.execute(eventId, new CustomerId("u2"), Set.of(A1));

  assertThat(second.seats()).containsExactly(A1);
}
```

(`A2` là `SeatCode.parse("A2")`, khai báo cạnh `A1`.)

**Bài 5.**

```java
private final SequencedSet<Class<?>> creating = new LinkedHashSet<>();

<T> T get(Class<T> type) {
  Object existing = singletons.get(type);
  if (existing != null) {
    return type.cast(existing);
  }
  Class<?> impl = bindings.getOrDefault(type, type);
  if (!creating.add(impl)) {
    List<String> path = new ArrayList<>();
    creating.forEach(c -> path.add(c.getSimpleName()));
    path.add(impl.getSimpleName());
    throw new IllegalStateException("Phụ thuộc vòng: " + String.join(" → ", path));
  }
  try {
    // ... phần tạo đối tượng như cũ (kiểm tra một constructor, đệ quy get, newInstance)
  } finally {
    creating.remove(impl);
  }
}
```

`LinkedHashSet` giữ **thứ tự thêm vào**, nên in ra đúng đường đi `A → B → C`, rồi thêm `A` ở cuối để thấy vòng khép lại. `finally` đảm bảo một lần tạo thất bại không để lại "rác" trong `creating`.

</details>

---

## 13. Áp dụng vào TicketHub: DOM-05

Nhắc lại [DOM-05](../../TicketHub-M0-Backlog.md#dom-05--tách-domain-khỏi-cli--p0--3-sp): chia ít nhất 3 lớp; **test được toàn bộ use case mà không cần chạy CLI**; ADR-0002 ghi lý do tách lớp. [G3.01](01-nguyen-ly.md) đã quyết định **tách thế nào**. Phần này quyết định **lắp lại thế nào**. Bạn tự code; lời giải tham khảo ở cuối, chỉ mở sau khi tự làm.

### 13.1. Quyết định 1: mọi use case nhận phụ thuộc qua constructor

- Trường `private final`, kiểm tra `Objects.requireNonNull` trong constructor.
- Use case không gọi `new` cho repository, không gọi `Instant.now()`, `UUID.randomUUID()`.
- Domain (`Event`, `Seat`...) nhận `Instant now` qua **tham số method**, không nhận `Clock`.

### 13.2. Quyết định 2: port thời gian là `java.time.Clock`

Lý do và phương án đã cân nhắc ở bảng 5.3. Ghi vào ADR một dòng: "Dùng `java.time.Clock` làm port thời gian; không tự định nghĩa interface vì `Clock` là abstraction ổn định của JDK".

### 13.3. Quyết định 3: `EventRepository` tối thiểu

Port ở `io.tickethub.application.port`, adapter `InMemoryEventRepository` (một `HashMap<EventId, Event>`) ở `io.tickethub.infrastructure`. Chỉ có các method mà use case M0 dùng thật. `findById` trả `Optional`; use case ném `EventNotFoundException`.

> 💬 Khi tới CONC-01, `HashMap` dùng chung giữa nhiều luồng sẽ không an toàn. Đừng sửa trước (YAGNI). Nhờ port, lúc đó bạn chỉ đổi adapter (ví dụ `ConcurrentHashMap`) mà không đụng use case.

### 13.4. Quyết định 4: lệnh CLI nhận use case thế nào?

Đây là quyết định thật sự mới, vì picocli tự tạo đối tượng lệnh nếu bạn khai báo `@Command(subcommands = {...})`, mà nó chỉ biết gọi constructor **không tham số**.

| Phương án | Cách làm | Ưu | Nhược |
|---|---|---|---|
| **A. Tự tạo lệnh, dùng `addSubcommand`** | Composition root `new SeatHoldCommand(holdSeats)` rồi `commandLine.addSubcommand("hold", ...)` | Constructor injection thuần; nhìn một chỗ thấy hết | Cây lệnh được lắp bằng code thay vì annotation |
| B. Cài `CommandLine.IFactory` | Một factory tự viết, picocli gọi `create(Class)` khi cần tạo lệnh | Giữ được `subcommands = {...}` trong annotation | Factory là một `switch` theo class, gần giống service locator nhỏ |
| C. Lệnh lấy use case từ biến `static` | | Ít code | Quay lại mục 1.3; **loại** |

Gợi ý: **phương án A**. Nó giống hệt cách bạn lắp use case, không có khái niệm mới.

### 13.5. Quyết định 5: composition root test được

`TicketHubAppTest` hiện có gọi `TicketHubApp.newCommandLine()`. Giữ nguyên hàm đó (để test cũ chạy), và thêm một bản nhận `Clock`:

```
main(args)                    → newCommandLine().execute(args)
newCommandLine()              → newCommandLine(Clock.systemUTC())
newCommandLine(Clock clock)   → tạo repository, use case, lệnh; trả về CommandLine
```

Nhờ vậy test end-to-end qua CLI có thể truyền `Clock.fixed(...)`, và chạy nhiều lệnh liên tiếp trên **cùng một** `CommandLine` (cùng kho) như REPL sẽ làm.

### 13.6. Quyết định 6: mã định danh sinh ra ở đâu?

`HoldId`, `BookingId` cần giá trị mới cho mỗi lần giữ/đặt. Các lựa chọn:

| Phương án | Ưu | Nhược |
|---|---|---|
| Bộ đếm trong `Event` (`H1`, `H2`...) | Xác định, dễ test, dễ gõ lại trong CLI | Không duy nhất giữa các sự kiện; mất khi khởi động lại |
| `UUID.randomUUID()` gọi thẳng | Duy nhất toàn cục | Không xác định: test không so được giá trị; khó gõ |
| Port `IdGenerator` inject vào use case | Thật dùng UUID hoặc bộ đếm, test dùng bộ đếm | Thêm một port |

Với M0, bộ đếm hoặc port đều được. Tiêu chí bắt buộc: **test phải biết trước được mã** (để viết `booking confirm H1` trong test CLI).

### 13.7. Test cần viết

| # | Mức | Kiểm tra |
|---|---|---|
| 1 | Use case | Tạo sự kiện rồi giữ ghế qua hai use case dùng chung một `InMemoryEventRepository`: thành công (mục 1.1 không tái diễn) |
| 2 | Use case | Mã sự kiện không tồn tại: `EventNotFoundException` |
| 3 | Use case | Lượt giữ hết hạn **đúng** tại `T0 + TTL`, chưa hết tại `T0 + TTL − 1s` (`MutableClock`) |
| 4 | Use case | Constructor nhận `null`: `NullPointerException` có tên tham số |
| 5 | CLI | `newCommandLine(Clock.fixed(...))`: chạy `event create` rồi `seat hold` trên cùng `CommandLine`, exit code 0 |
| 6 | CLI | Test cũ trong `TicketHubAppTest` vẫn xanh (không sửa test cũ) |
| 7 | Kiến trúc | Test chiều phụ thuộc ở [G3.01](01-nguyen-ly.md), mục 12 |

### 13.8. Ghi chú cho ADR-0002 và PR

- **Quyết định:** constructor injection, lắp tay ở `TicketHubApp` (composition root), port ở `application.port`, `java.time.Clock` cho thời gian.
- **Phương án đã cân nhắc:** biến `static` dùng chung (loại: test phụ thuộc thứ tự); service locator (loại: giấu phụ thuộc); framework DI (để dành cho M3, khi đó chỉ thay phần lắp ráp).
- **Hệ quả:** mỗi use case test được trong mili giây không cần CLI; thêm vài file; `TicketHubApp` là chỗ duy nhất biết mọi tầng.

### 13.9. Lời giải tham khảo

Chỉ mở sau khi tự làm xong và test đã xanh, để **so sánh** chứ không phải để chép.

<details>
<summary>🔑 Phác thảo composition root trong <code>TicketHubApp</code> (đã biên dịch và chạy với picocli 4.7.7; use case và lệnh ở dạng rút gọn)</summary>

```java
@Command(
    name = "tickethub",
    mixinStandardHelpOptions = true,
    version = "tickethub 0.1.0-SNAPSHOT",
    description = "Mô phỏng sơ đồ ghế và đặt vé sự kiện.")
public final class TicketHubApp implements Callable<Integer> {

  @Spec private CommandSpec spec;

  public static void main(String[] args) {
    System.exit(newCommandLine().execute(args));
  }

  /** Bản dùng khi chạy thật: đồng hồ hệ thống. Test cũ vẫn gọi được hàm này. */
  static CommandLine newCommandLine() {
    return newCommandLine(Clock.systemUTC());
  }

  /** Composition root: nơi duy nhất tạo và nối các đối tượng dịch vụ. */
  static CommandLine newCommandLine(Clock clock) {
    // 1. Hạ tầng: adapter cho các port
    EventRepository events = new InMemoryEventRepository();

    // 2. Use case: nhận port qua constructor
    CreateEvent createEvent = new CreateEvent(events);
    HoldSeats holdSeats = new HoldSeats(events, clock);

    // 3. Giao diện: lệnh CLI nhận use case qua constructor
    CommandLine eventCmd =
        new CommandLine(new EventGroup())
            .addSubcommand("create", new EventCreateCommand(createEvent));
    CommandLine seatCmd =
        new CommandLine(new SeatGroup()).addSubcommand("hold", new SeatHoldCommand(holdSeats));

    return new CommandLine(new TicketHubApp())
        .addSubcommand("event", eventCmd)
        .addSubcommand("seat", seatCmd);
  }

  @Override
  public Integer call() {
    PrintWriter out = spec.commandLine().getOut();
    out.println("TicketHub CLI. Gõ 'tickethub --help' để xem danh sách lệnh.");
    return CommandLine.ExitCode.OK;
  }
}
```

Một lệnh nhận use case qua constructor:

```java
/** Lệnh {@code seat hold <eventId> <ghế...>}: nhận use case qua constructor. */
@Command(name = "hold", description = "Giữ ghế")
public final class SeatHoldCommand implements Callable<Integer> {
  @Spec private CommandSpec spec;

  @Parameters(index = "0")
  private String eventId;

  @Parameters(index = "1..*")
  private List<String> seats;

  private final HoldSeats holdSeats;

  public SeatHoldCommand(HoldSeats holdSeats) {
    this.holdSeats = holdSeats;
  }

  @Override
  public Integer call() {
    Set<SeatCode> codes = seats.stream().map(SeatCode::parse).collect(Collectors.toSet());
    spec.commandLine().getOut().println("Giữ đến " + holdSeats.execute(new EventId(eventId), codes));
    return 0;
  }
}
```

`EventGroup`, `SeatGroup` chỉ là class rỗng có `@Command(name = "event")`, `@Command(name = "seat")`. Chạy thử trên cùng một `CommandLine` với `Clock.fixed(2027-03-01T13:00:00Z)`:

```
> event create --name "Rock Night"
Đã tạo E1
> seat hold E1 A1 A2
Giữ đến 2027-03-01T13:10:00Z
```

Bản thật của bạn còn phải: bắt `DomainException` trong lệnh để in thông báo thân thiện và trả exit code khác 0 (INF-07), nhận mã khách hàng, và để `HoldSeats.execute` trả về `Hold` thay vì `Instant`. Phần đó là của bạn.

</details>

---

## 14. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Mỗi use case tự `new` repository | Mỗi cái một kho riêng, dữ liệu không thấy nhau (mục 1.2) | Tạo một lần ở composition root, truyền vào |
| "Sửa" bằng biến `static` dùng chung | Test phụ thuộc thứ tự chạy; không thay được; race condition | Constructor injection |
| `Instant.now()`, `UUID.randomUUID()` trong domain hoặc use case | Không tua được thời gian, không đoán trước được giá trị | `Clock`, `IdGenerator` inject vào use case; domain nhận `now` qua tham số |
| Inject `Clock` vào entity `Event` | Entity dính hạ tầng; mỗi `Event` phải mang đồng hồ | Truyền `Instant now` vào method |
| Setter injection cho phụ thuộc bắt buộc | Quên gọi thì `NullPointerException` ở xa chỗ gây lỗi | Constructor + `requireNonNull` |
| Constructor 7–8 tham số | Class làm quá nhiều việc (SRP) | Tách use case, không "gom" tham số vào một object to |
| Interface port đặt trong `infrastructure` | `application` vẫn phải import `infrastructure` | Port ở `application.port` |
| `new` dịch vụ rải rác ở CLI | Có nhiều "composition root" nhỏ, khó biết đối tượng nào dùng chung | Mọi `new` dịch vụ ở `TicketHubApp` |
| Service Locator `Registry.get(X.class)` | Giấu phụ thuộc; toàn cục | Constructor injection |
| Dùng `MutableClock` trong code chạy thật | Đồng hồ đứng yên: lượt giữ không bao giờ hết hạn | Chỉ dùng trong test; thật dùng `Clock.systemUTC()` |
| Nghĩ "DI = Spring" | DI chỉ là truyền phụ thuộc qua constructor | Hiểu bằng tay ở M0, để Spring tự động hóa ở M3 |

---

## 15. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Dependency injection là gì? Vì sao nên dùng?</summary>

Đối tượng nhận phụ thuộc (những đối tượng khác nó cần để làm việc) từ bên ngoài, thường qua constructor, thay vì tự tạo hay tự đi tìm. Lợi ích: (1) **test được** bằng cách đưa vào đồ giả (repository trong bộ nhớ, đồng hồ giả), (2) **đổi cài đặt** (bộ nhớ sang PostgreSQL) không sửa code nghiệp vụ, (3) **phụ thuộc hiện ra** ở chữ ký constructor, dễ review, (4) quyết định "dùng chung hay riêng" nằm ở một chỗ. Nên kèm ví dụ cụ thể: test "giữ ghế hết hạn sau 10 phút" chạy trong mili giây nhờ inject `Clock`.

</details>

<details>
<summary><b>Q2.</b> Constructor injection, setter injection, field injection khác nhau thế nào? Bạn chọn cái nào?</summary>

Constructor: phụ thuộc bắt buộc, trường `final`, đối tượng luôn đầy đủ, thiếu là lỗi biên dịch, không cần framework. Setter: cho phụ thuộc tùy chọn, nhưng dễ quên gọi và trường không `final`. Field (`@Autowired` trên trường): giấu phụ thuộc, không tạo được đối tượng ngoài container, test phải dựng framework hoặc dùng reflection. Mặc định chọn **constructor**; Spring cũng khuyến nghị như vậy, và từ Spring 4.3 class có một constructor không cần `@Autowired`.

</details>

<details>
<summary><b>Q3.</b> Composition root là gì? Đặt ở đâu?</summary>

Chỗ duy nhất tạo các đối tượng dịch vụ thật và nối chúng với nhau, đặt càng gần điểm vào của ứng dụng càng tốt (`main`). Nó là chỗ duy nhất được biết mọi tầng. Code còn lại chỉ nhận phụ thuộc. Trong app Spring, "composition root" chính là container cộng các class `@Configuration`. Trong project CLI của tôi, đó là `TicketHubApp.newCommandLine(Clock)`.

</details>

<details>
<summary><b>Q4.</b> DI container hoạt động thế nào bên dưới?</summary>

Với mỗi loại cần tạo, container xem constructor bằng reflection, đệ quy tạo các tham số trước (thứ tự topo của đồ thị phụ thuộc), gọi constructor, rồi lưu lại đối tượng theo scope (singleton: một đối tượng mỗi container). Interface được ánh xạ sang cài đặt qua cấu hình hoặc quét classpath. Phụ thuộc vòng với constructor injection không giải được, nên container báo lỗi lúc khởi động. Có thể nói thêm: Spring còn quản lý vòng đời và bọc proxy cho các tính năng như transaction.

</details>

<details>
<summary><b>Q5.</b> Làm sao test code phụ thuộc vào thời gian hiện tại?</summary>

Không gọi `Instant.now()`/`LocalDateTime.now()` trực tiếp. Inject `java.time.Clock` (hoặc `InstantSource` từ Java 17) vào tầng ứng dụng; ở domain thì truyền `Instant now` qua tham số. Khi chạy thật dùng `Clock.systemUTC()`; trong test dùng `Clock.fixed(...)`, `Clock.offset(...)` hoặc một đồng hồ tự viết có `advance(Duration)`. Nhờ đó test được cả biên chính xác (đúng 10 phút thì hết hạn) mà không phải `sleep`.

</details>

<details>
<summary><b>Q6.</b> Dependency Inversion và Inversion of Control khác nhau thế nào?</summary>

DIP là nguyên lý về chiều phụ thuộc lúc biên dịch: nghiệp vụ không phụ thuộc chi tiết, cả hai phụ thuộc abstraction thuộc phía nghiệp vụ. IoC là khái niệm rộng về luồng điều khiển: framework gọi code của bạn ("Don't call us, we'll call you"), ví dụ picocli gọi `call()`, JUnit gọi method `@Test`. DI là một dạng IoC (người khác tạo và đưa phụ thuộc cho bạn) và là cách phổ biến để thực hiện DIP.

</details>

---

## 16. Ôn tập

### 16.1. Tóm tắt (đọc lại sau 1 ngày)

- Phụ thuộc bị giấu (`new` dịch vụ, `Instant.now()`, biến `static`) làm code **không dùng chung được, không test được, không thay được**.
- **DI:** nhận phụ thuộc từ bên ngoài. Mặc định dùng **constructor injection**: `final`, đầy đủ, hiện ra ở chữ ký, thiếu thì lỗi biên dịch.
- Domain nhận `Instant now` qua **tham số method**; use case nhận `Clock` và repository qua **constructor**.
- **Port** ở `application.port` (do nghiệp vụ định nghĩa), **adapter** ở `infrastructure`. Thời gian dùng `java.time.Clock` có sẵn.
- **Composition root** (`TicketHubApp`) là chỗ duy nhất `new` dịch vụ, tạo theo thứ tự từ lá lên gốc, quyết định cái gì dùng chung.
- DI container = reflection + đệ quy + bộ nhớ đối tượng đã tạo. Spring ở M3 tự động hóa phần lắp ráp; code use case **không đổi**.

### 16.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Vì sao hai use case tự `new InMemoryEventRepository()` không thấy dữ liệu của nhau? | Mỗi cái có một kho riêng trong bộ nhớ |
| Vì sao biến `static` không phải cách sửa tốt? | Test phụ thuộc thứ tự chạy, không thay được, race condition |
| Domain lấy "bây giờ" từ đâu? | Tham số `Instant now`, do use case truyền vào |
| Ba cài đặt `Clock` có sẵn hay dùng trong test? | `Clock.fixed`, `Clock.offset`, (chạy thật) `Clock.systemUTC` |
| Interface hẹp hơn `Clock` từ Java 17? | `java.time.InstantSource` |
| Composition root của TicketHub ở đâu? | `TicketHubApp` (`newCommandLine`) |
| Thứ tự tạo đối tượng trong composition root? | Từ lá lên gốc (thứ tự topo của đồ thị phụ thuộc) |
| Lệnh picocli nhận use case bằng cách nào? | Tự `new` lệnh với use case rồi `addSubcommand` |
| Phụ thuộc vòng với constructor injection thì sao? | Không tạo được; container báo lỗi; thường là dấu hiệu thiết kế sai |
| Spring tự động hóa phần nào? | Tìm class, tạo theo thứ tự, inject qua constructor, giữ singleton, vòng đời |

### 16.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người không học lập trình: **"Vì sao phần mềm bán vé có thể kiểm tra chuyện 'giữ ghế 10 phút rồi tự trả' trong một phần nghìn giây, mà không phải chờ 10 phút?"** Nếu bạn dùng được hình ảnh ổ cắm điện và "cắm một cái đồng hồ giả vào thay đồng hồ thật", là bạn đã hiểu bài.

### 16.4. Luyện thêm

- Đọc mã nguồn `java.time.Clock` trong JDK (Ctrl+Click trong IDE, [G1.07](../gd1-cong-cu/07-ide-debugger.md)): tìm các class lồng `SystemClock`, `FixedClock`, `OffsetClock`. Chúng ngắn và dễ đọc.
- Đọc javadoc `picocli.CommandLine.IFactory` và thử viết phương án B ở mục 13.4 trong thư mục nháp để tự so sánh với phương án A.
- Viết lại `MiniContainer` để hỗ trợ scope "prototype": mỗi lần `get` tạo một đối tượng mới. Nghĩ xem khi nào cần điều đó.

## Đọc thêm

- Martin Fowler, "Inversion of Control Containers and the Dependency Injection pattern" (martinfowler.com, 2004): bài gốc đặt tên "dependency injection", so sánh với service locator.
- Mark Seemann và Steven van Deursen, *Dependency Injection Principles, Practices, and Patterns* (Manning, 2019): các khái niệm composition root, các anti-pattern Service Locator và "Control Freak".
- Alistair Cockburn, "Hexagonal Architecture" (bài gốc về ports and adapters).
- Javadoc `java.time.Clock` và `java.time.InstantSource` (JDK 17+).
- Tài liệu Spring Framework, phần "The IoC Container" (Dependencies, Bean Scopes): đọc khi bắt đầu M3.
- picocli user manual, mục về subcommands và `IFactory` (picocli.info).
