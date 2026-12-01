# G3.02 — Dependency injection và dependency inversion

> Mức: 🟢 · Đọc trong: 35 phút · Học trước: DOM-05 · Roadmap: GĐ3 "Dependency injection"

## Vì sao cần?

Use case `HoldSeats` cần một nơi để lấy sự kiện và một đồng hồ để biết "bây giờ". Nếu nó **tự tạo** những thứ đó bên trong, bạn không thể:
- test mà không có file/database thật;
- test chuyện "10 phút sau hold hết hạn" mà không phải chờ 10 phút thật;
- đổi từ lưu file sang PostgreSQL mà không sửa use case.

**Dependency injection (DI)** giải quyết cả ba.

## 1. Vấn đề: tự tạo phụ thuộc

```java
public final class HoldSeats {
  private final JsonFileEventStore store = new JsonFileEventStore("data.json");   // ❌ cứng

  public Hold execute(HoldRequest req) {
    Event event = store.load(req.eventId());
    Instant now = Instant.now();                                                 // ❌ cứng
    ...
  }
}
```

`HoldSeats` **dính chặt** vào một cài đặt cụ thể và vào đồng hồ thật.

## 2. Giải pháp: nhận phụ thuộc từ bên ngoài

Hình dung: **máy pha cà phê dùng viên nén**. Máy không tự trồng cà phê; bạn **đưa viên nén vào**. Muốn đổi vị chỉ cần đổi viên, không phải mua máy mới.

```java
public final class HoldSeats {
  private final EventRepository events;   // interface
  private final Clock clock;              // java.time.Clock

  public HoldSeats(EventRepository events, Clock clock) {   // constructor injection
    this.events = events;
    this.clock = clock;
  }

  public Hold execute(HoldRequest req) {
    Event event = events.findById(req.eventId())
        .orElseThrow(() -> new EventNotFoundException(req.eventId()));
    Hold hold = event.hold(req.customer(), req.seats(), clock.instant(), req.ttl());
    events.save(event);
    return hold;
  }
}
```

- `HoldSeats` chỉ biết **interface** `EventRepository` (DIP, [G3.01](01-nguyen-ly.md)).
- **Ai đó** bên ngoài quyết định dùng cài đặt nào và đưa vào.

## 3. Ba cách inject

| Cách | Ví dụ | Đánh giá |
|---|---|---|
| **Constructor** | `new HoldSeats(repo, clock)` | ✅ Mặc định: phụ thuộc bắt buộc, trường `final`, đối tượng luôn hợp lệ |
| Setter | `holdSeats.setRepo(repo)` | Cho phụ thuộc tùy chọn; dễ quên gọi |
| Field (`@Autowired` trên trường) | Spring | ❌ Khó test, ẩn phụ thuộc; tránh |

## 4. Composition root: nơi "lắp ráp"

Phải có **một chỗ** tạo mọi đối tượng thật và nối chúng với nhau. Trong TicketHub M0 là `TicketHubApp.main`, viết tay:

```java
public static void main(String[] args) {
  Clock clock = Clock.systemUTC();
  EventRepository events = new InMemoryEventRepository();
  HoldSeats holdSeats = new HoldSeats(events, clock);
  ConfirmBooking confirm = new ConfirmBooking(events, new InMemoryBookingRepository(), clock);
  CommandLine cli = new CommandLine(new TicketHubCommand(holdSeats, confirm, ...));
  System.exit(cli.execute(args));
}
```

Code còn lại **không gọi `new`** cho phụ thuộc dịch vụ. (Vẫn `new` bình thường cho value object, entity.)

## 5. Test trở nên dễ

```java
@Test
void holdExpiresAfterTtl() {
  var clock = new MutableClock(Instant.parse("2027-03-01T19:00:00Z"));   // đồng hồ giả
  var events = new InMemoryEventRepository();                             // repo giả nhẹ
  var holdSeats = new HoldSeats(events, clock);
  ...
  clock.advance(Duration.ofMinutes(11));   // "tua nhanh" 11 phút, ngay lập tức
  ...
}
```

Đây là **test double** ([G5.01](../gd5-kiem-thu/01-unit-test.md)): fake repository, fake clock.

`java.time.Clock` có sẵn `Clock.fixed(instant, zone)` và `Clock.offset(...)`. Đồng hồ "tua được" thì tự viết một class nhỏ kế thừa `Clock`.

## 6. DI container (Spring)

Khi app lớn (hàng trăm class), lắp tay trong `main` trở nên dài. **DI container** làm việc đó tự động:

```java
@Service
public class HoldSeats {
  public HoldSeats(EventRepository events, Clock clock) { ... }   // Spring tự tìm và đưa vào
}
```

Spring quét các class có `@Component`/`@Service`/`@Repository`, tạo chúng, và inject qua constructor. Đây là nội dung M3 ([G4.03](../gd4-backend/03-spring-boot.md)).

**Vì sao M0 làm tay?** Để hiểu DI **không phải phép màu của Spring**, mà chỉ là "truyền phụ thuộc qua constructor". Hiểu bản chất rồi thì Spring chỉ là công cụ tiện lợi.

## 7. Dependency Inversion vs Dependency Injection vs Inversion of Control

| Thuật ngữ | Ý nghĩa |
|---|---|
| **Dependency Inversion** (nguyên lý, chữ D trong SOLID) | Nghiệp vụ phụ thuộc vào abstraction, không vào chi tiết |
| **Dependency Injection** (kỹ thuật) | Đưa phụ thuộc vào từ bên ngoài (qua constructor...) |
| **Inversion of Control** (khái niệm rộng) | Framework gọi code của bạn, thay vì bạn gọi framework |

DI là cách phổ biến nhất để **thực hiện** DIP.

## Trong TicketHub

- DOM-05: tách tầng; use case nhận repository và `Clock` qua constructor; `main` là composition root.
- SEAT-03: inject `Clock` để test hết hạn hold không phải chờ.
- M3: Spring Boot thay việc lắp tay; code use case gần như **không đổi**.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| `Instant.now()`, `new Random()`, `UUID.randomUUID()` trong domain | Inject `Clock`, `IdGenerator` |
| Constructor có 8 tham số | Class làm quá nhiều việc (vi phạm SRP); tách |
| **Service Locator**: `Registry.get(EventRepository.class)` khắp nơi | Ẩn phụ thuộc; dùng constructor injection |
| `new` dịch vụ rải rác trong code | Gom về composition root |

## Tóm tắt

- DI = nhận phụ thuộc từ bên ngoài thay vì tự tạo; ưu tiên **constructor injection**.
- Composition root (`main`) là nơi duy nhất lắp ráp đối tượng thật.
- Lợi ích: test với đồ giả, đổi cài đặt không sửa nghiệp vụ.
- Spring chỉ tự động hóa việc lắp ráp.

## Bài tập

1. Viết lại cho inject được:
   ```java
   class ExpireHoldsJob {
     void run() { new InMemoryEventRepository().findAll().forEach(e -> e.expireHolds(Instant.now())); }
   }
   ```
2. Viết class `MutableClock extends Clock` có method `advance(Duration)`.
3. Vì sao `Seat` (entity) **không** cần DI, còn `HoldSeats` (use case) thì cần?

<details>
<summary>Xem đáp án</summary>

1. ```java
   final class ExpireHoldsJob {
     private final EventRepository events;
     private final Clock clock;
     ExpireHoldsJob(EventRepository events, Clock clock) { this.events = events; this.clock = clock; }
     void run() {
       Instant now = clock.instant();
       for (Event e : events.findAll()) { e.expireHolds(now); events.save(e); }
     }
   }
   ```
2. ```java
   final class MutableClock extends Clock {
     private Instant now;
     private final ZoneId zone;
     MutableClock(Instant start) { this(start, ZoneOffset.UTC); }
     private MutableClock(Instant start, ZoneId zone) { this.now = start; this.zone = zone; }
     void advance(Duration d) { now = now.plus(d); }
     @Override public Instant instant() { return now; }
     @Override public ZoneId getZone() { return zone; }
     @Override public Clock withZone(ZoneId z) { return new MutableClock(now, z); }
   }
   ```
3. `Seat` là đối tượng nghiệp vụ thuần, không gọi ra ngoài (không I/O, không đồng hồ); thời gian được truyền vào method dưới dạng tham số. `HoldSeats` phối hợp với thế giới bên ngoài (lưu trữ, đồng hồ) nên cần thay được những thứ đó khi test.

</details>

## Đọc thêm

- Martin Fowler: "Inversion of Control Containers and the Dependency Injection pattern"
- *Dependency Injection Principles, Practices, and Patterns* (Seemann & van Deursen)
- Javadoc `java.time.Clock`
