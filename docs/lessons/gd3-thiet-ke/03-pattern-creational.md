# G3.03 — Pattern khởi tạo: Factory, Builder, Singleton

> Mức: ⚪ · Đọc trong: 30 phút · Học trước: khi cần tạo đối tượng phức tạp · Roadmap: GĐ3 "Design patterns (GoF): creational"

## Vì sao cần?

**Design pattern** = lời giải đã được đặt tên cho một vấn đề thiết kế lặp đi lặp lại. Lợi ích lớn nhất không phải code, mà là **từ vựng chung**: nói "dùng Builder" là cả team hiểu ngay.

Nhóm **creational** trả lời: **tạo đối tượng thế nào** khi `new` thôi là chưa đủ.

> ⚠️ Đừng học pattern để "nhét vào" code. Học để **nhận ra** vấn đề khi gặp và biết đã có lời giải.

## 1. Static factory method

Thay vì constructor, dùng method tĩnh có **tên**:

```java
Money.vnd(500_000);           // rõ hơn new Money(new BigDecimal(500000), Currency.getInstance("VND"))
Money.zero(VND);
SeatCode.parse("A1");         // tên nói rõ: phân tích từ chuỗi
List.of(a, b);
```

| Lợi ích | Ví dụ |
|---|---|
| Có tên mô tả ý định | `vnd`, `zero`, `parse` |
| Có thể trả đối tượng đã cache | `Boolean.valueOf` |
| Có thể trả kiểu con | `List.of` trả cài đặt bất biến nội bộ |

TicketHub đã dùng rất nhiều. *Effective Java* mục 1: "Consider static factory methods instead of constructors".

## 2. Factory

Khi **logic chọn** loại đối tượng phức tạp, gom nó vào một chỗ:

```java
final class PricingPolicyFactory {
  static PricingPolicy from(PricingConfig cfg) {
    return switch (cfg.type()) {
      case FIXED -> new FixedZonePricing();
      case EARLY_BIRD -> new EarlyBirdPricing(cfg.discountPercent(), cfg.until());
    };
  }
}
```

Code khác chỉ nhận một `PricingPolicy` và không biết (cũng không cần biết) loại nào. Thêm loại mới chỉ sửa **một chỗ** này.

**Abstract Factory** (tạo cả "họ" đối tượng liên quan, ví dụ bộ UI theme sáng/tối) ít gặp hơn trong backend.

## 3. Builder

Khi đối tượng có **nhiều tham số**, nhiều cái tùy chọn:

```java
// ❌ Telescoping constructor: tham số thứ 5 là gì?
new Event(id, "Rock Night", startsAt, venue, policy, 8, Duration.ofMinutes(10), true);

// ✅ Builder
Event event = Event.builder()
    .id(id)
    .name("Rock Night")
    .startsAt(startsAt)
    .venue(venue)
    .pricing(policy)
    .maxSeatsPerHold(8)
    .holdTtl(Duration.ofMinutes(10))
    .build();               // validate một lần ở đây
```

Cài đặt ngắn gọn:
```java
public static final class Builder {
  private EventId id;
  private String name;
  // ...
  public Builder name(String name) { this.name = name; return this; }   // trả this để nối
  public Event build() {
    if (name == null || name.isBlank()) throw new InvalidInputException("Thiếu tên sự kiện");
    return new Event(this);
  }
}
```

**Rất hữu ích trong test**: test data builder với giá trị mặc định hợp lý, test chỉ ghi phần khác biệt.
```java
Event event = anEvent().withRows(3).withCols(4).build();
```

Với `record` ít trường, constructor là đủ; Builder dành cho đối tượng nhiều tham số.

## 4. Singleton

Đảm bảo một class chỉ có **một** đối tượng:

```java
public enum IdGenerator {     // cách an toàn nhất trong Java
  INSTANCE;
  public String next() { ... }
}
```

### ⚠️ Vì sao Singleton thường bị coi là anti-pattern?
- Là **biến toàn cục trá hình** → ai cũng gọi được, phụ thuộc bị ẩn.
- **Khó test**: không thay được bằng đồ giả.
- Có **trạng thái chung** → rủi ro đa luồng.

✅ Cách hiện đại: tạo **một** đối tượng ở composition root rồi **inject** ([G3.02](02-dependency-injection.md)). Spring mặc định mỗi bean là singleton **theo cách này**: một đối tượng do container quản lý, không phải `static getInstance()`.

## 5. Prototype (biết tên là đủ)

Tạo đối tượng mới bằng cách **sao chép** một mẫu. Java ít dùng (`clone()` có nhiều vấn đề); thường thay bằng copy constructor hoặc `record` với method `withX`.

## Trong TicketHub

| Pattern | Chỗ dùng |
|---|---|
| Static factory | `Money.vnd`, `Money.of`, `SeatCode.parse`, `TicketHubApp.newCommandLine` |
| Factory | Tạo `PricingPolicy` từ cấu hình (DOM-04) |
| Builder | Test data builder cho `Event` (tùy chọn) |
| Singleton | **Không dùng**; dùng DI |

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Builder cho `record` 2 trường | Constructor/static factory là đủ |
| Singleton để "tiện gọi khắp nơi" | Inject |
| Factory chỉ bọc `new` mà không có logic | Bỏ; YAGNI |
| Builder không validate ở `build()` | Đối tượng sai lọt ra ngoài |

## Tóm tắt

- Static factory: tên rõ ràng, linh hoạt hơn constructor.
- Factory: gom logic chọn loại đối tượng về một chỗ.
- Builder: nhiều tham số/tùy chọn, rất hợp cho test data.
- Singleton: tránh; dùng DI với một đối tượng duy nhất.

## Bài tập

1. Viết static factory `SeatCode.of(char row, int number)` và giải thích nó khác constructor ở điểm nào.
2. Viết test data builder `anEvent()` với mặc định: 5 hàng, 10 cột, tên "Test Event".
3. Một class `Config.getInstance()` được gọi ở 40 chỗ. Đề xuất cách refactor dần.

<details>
<summary>Xem đáp án</summary>

1. `public static SeatCode of(char row, int number) { return new SeatCode(Character.toUpperCase(row), number); }`: có tên, có thể chuẩn hóa đầu vào (chữ thường → hoa) trước khi gọi constructor.
2. ```java
   final class EventFixture {
     private int rows = 5, cols = 10;
     private String name = "Test Event";
     static EventFixture anEvent() { return new EventFixture(); }
     EventFixture withRows(int r) { rows = r; return this; }
     EventFixture withCols(int c) { cols = c; return this; }
     Event build() { return Event.create(EventId.random(), name, rows, cols); }
   }
   ```
3. Bước 1: thêm constructor nhận `Config` cho từng class dùng nó, giữ `getInstance()` làm mặc định tạm thời. Bước 2: tạo `Config` ở composition root và truyền vào. Bước 3: khi không còn chỗ gọi `getInstance()`, xóa nó. Mỗi bước test xanh.

</details>

## Đọc thêm

- *Design Patterns* (Gamma, Helm, Johnson, Vlissides — "Gang of Four")
- refactoring.guru/design-patterns/creational-patterns
- *Effective Java*, mục 1–3
