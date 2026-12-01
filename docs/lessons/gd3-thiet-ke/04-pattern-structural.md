# G3.04 — Pattern cấu trúc: Adapter, Decorator, Facade, Proxy

> Mức: 🟡 · Đọc trong: 35 phút · Học trước: M2 · Roadmap: GĐ3 "Design patterns (GoF): structural"

## Vì sao cần?

Nhóm **structural** trả lời: **ghép các đối tượng/class lại với nhau** thế nào để chúng làm việc cùng nhau mà không dính chặt vào nhau. Từ M3, TicketHub sẽ nối với cổng thanh toán, email, cache: đúng chỗ các pattern này tỏa sáng.

## 1. Adapter: bộ chuyển đổi

Hình dung: **ổ cắm chuyển đổi** khi đi du lịch. Phích cắm của bạn (interface bạn cần) không khớp ổ tường (interface có sẵn) → cắm qua adapter.

```java
// Interface TicketHub định nghĩa (port, theo DIP)
public interface PaymentGateway {
  PaymentResult charge(BookingId booking, Money amount);
}

// Thư viện của nhà cung cấp có API khác hẳn
// vendorClient.createCharge(long amountInMinorUnits, String currencyCode, Map<String, String> metadata)

// Adapter
final class VendorPaymentAdapter implements PaymentGateway {
  private final VendorClient client;
  public PaymentResult charge(BookingId booking, Money amount) {
    VendorCharge c = client.createCharge(
        amount.amount().longValueExact(),
        amount.currency().getCurrencyCode(),
        Map.of("booking", booking.value()));
    return c.succeeded() ? PaymentResult.ok(c.id()) : PaymentResult.failed(c.error());
  }
}
```

- Domain/use case **không biết** nhà cung cấp nào. Đổi nhà cung cấp = viết adapter mới.
- Trong kiến trúc hexagonal, mọi thứ ở `infrastructure` thực chất là **adapter** ([G3.07](07-kien-truc-phan-tang.md)).

## 2. Decorator: bọc thêm hành vi

Hình dung: **ly cà phê + topping**. Cà phê vẫn là cà phê; thêm sữa, thêm kem là bọc thêm từng lớp, mỗi lớp thêm một chút.

Decorator **cài đặt cùng interface** và **bọc** một đối tượng khác:

```java
final class CachingEventRepository implements EventRepository {
  private final EventRepository inner;
  private final Map<EventId, Event> cache = new ConcurrentHashMap<>();

  public Optional<Event> findById(EventId id) {
    Event cached = cache.get(id);
    if (cached != null) return Optional.of(cached);
    Optional<Event> found = inner.findById(id);
    found.ifPresent(e -> cache.put(id, e));
    return found;
  }
  public void save(Event e) { inner.save(e); cache.put(e.id(), e); }
}

// Lắp ở composition root
EventRepository repo = new CachingEventRepository(new LoggingEventRepository(new JdbcEventRepository(ds)));
```

Thêm **cache, log, đo thời gian, retry** mà **không sửa** class gốc (OCP). Các lớp xếp chồng theo thứ tự bạn muốn.

`StudentPricing` trong bài tập [G0.02](../gd0-nen-tang/02-oop.md) cũng là một decorator: bọc `PricingPolicy` khác và giảm 20%.

## 3. Facade: mặt tiền đơn giản

Hình dung: **lễ tân khách sạn**. Bạn chỉ nói "tôi muốn đặt taxi ra sân bay lúc 6h"; lễ tân tự gọi hãng xe, ghi sổ, nhắc giờ.

```java
// Phía sau có: Event, PricingPolicy, BookingRepository, PaymentGateway, Notifier...
public final class CheckoutFacade {
  public Booking checkout(HoldId hold, PaymentMethod method) { ... }   // một lời gọi
}
```

Facade **giảm độ phức tạp** cho bên gọi (CLI, REST controller). Use case ở tầng `application` thường đóng vai trò facade cho domain.

⚠️ Đừng để facade phình thành "God class" chứa luôn logic nghiệp vụ. Facade chỉ **điều phối**.

## 4. Proxy: người đại diện

Proxy có **cùng interface** với đối tượng thật và **kiểm soát truy cập** tới nó:

| Loại proxy | Làm gì |
|---|---|
| Lazy (virtual) | Chỉ tạo/tải đối tượng thật khi cần |
| Protection | Kiểm tra quyền trước khi cho gọi |
| Remote | Đại diện cho đối tượng ở máy khác (gRPC stub) |
| Caching | Như decorator cache |

Decorator và Proxy có cấu trúc **giống hệt** nhau; khác ở **ý định**: decorator **thêm hành vi**, proxy **kiểm soát truy cập**.

**Bạn sẽ gặp proxy hằng ngày trong Spring**: `@Transactional`, `@Cacheable` hoạt động bằng cách Spring tạo **proxy** bọc bean của bạn, mở/commit transaction trước và sau mỗi lời gọi. Đây là lý do gọi method `@Transactional` **từ chính class đó** (`this.method()`) không có tác dụng: lời gọi không đi qua proxy ([G4.06](../gd4-backend/06-transaction.md)).

## 5. Composite (biết tên là đủ)

Xử lý **một phần tử** và **nhóm phần tử** theo cùng một cách (cây thư mục: file và thư mục đều có `size()`). Ví dụ: khu (Zone) chứa khu con, mỗi khu có `capacity()`.

## Trong TicketHub

| Pattern | Chỗ dùng | Mốc |
|---|---|---|
| Adapter | Repository JDBC/JPA, cổng thanh toán, gửi email | M3, M6 |
| Decorator | Cache repository, log/metrics cho port, `StudentPricing` | M3, M6 |
| Facade | Use case `Checkout` cho controller | M3 |
| Proxy | `@Transactional`, `@Cacheable` của Spring | M3 |

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Để class của thư viện bên ngoài lọt vào domain | Bọc bằng adapter ở `infrastructure` |
| Sửa class gốc để thêm cache/log | Decorator |
| Facade chứa logic nghiệp vụ | Đưa logic vào domain; facade chỉ điều phối |
| Gọi `this.transactionalMethod()` và tưởng có transaction | Hiểu cơ chế proxy |

## Tóm tắt

- **Adapter**: chuyển interface có sẵn thành interface bạn cần.
- **Decorator**: bọc thêm hành vi, cùng interface, xếp chồng được.
- **Facade**: một cửa đơn giản cho hệ thống phức tạp.
- **Proxy**: cùng interface, kiểm soát truy cập; Spring dùng khắp nơi.

## Bài tập

1. Viết decorator `TimingEventRepository` in ra thời gian (ms) của mỗi lần `findById`.
2. TicketHub cần gửi SMS qua hai nhà cung cấp có API khác nhau. Thiết kế interface và hai adapter (chỉ cần chữ ký method).
3. Decorator và Proxy giống và khác nhau ở đâu?

<details>
<summary>Xem đáp án</summary>

1. ```java
   final class TimingEventRepository implements EventRepository {
     private final EventRepository inner;
     TimingEventRepository(EventRepository inner) { this.inner = inner; }
     public Optional<Event> findById(EventId id) {
       long start = System.nanoTime();
       try { return inner.findById(id); }
       finally { System.err.printf("findById %s: %d ms%n", id, (System.nanoTime() - start) / 1_000_000); }
     }
     public void save(Event e) { inner.save(e); }
   }
   ```
2. ```java
   public interface SmsSender { void send(PhoneNumber to, String message); }
   final class ProviderASmsAdapter implements SmsSender { ... }   // gọi API của A
   final class ProviderBSmsAdapter implements SmsSender { ... }   // gọi API của B
   ```
   Use case chỉ phụ thuộc `SmsSender`; composition root chọn adapter nào.
3. Giống: cùng interface với đối tượng được bọc, giữ tham chiếu tới nó. Khác: ý định. Decorator **thêm hành vi** (log, cache, giảm giá); proxy **kiểm soát truy cập** (lazy load, kiểm quyền, gọi từ xa, transaction).

</details>

## Đọc thêm

- refactoring.guru/design-patterns/structural-patterns
- *Head First Design Patterns*, chương 3 (Decorator), 7 (Adapter, Facade), 11 (Proxy)
- Spring docs: "Understanding AOP Proxies"
