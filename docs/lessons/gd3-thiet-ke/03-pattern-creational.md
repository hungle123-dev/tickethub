# G3.03 — Pattern khởi tạo: Factory, Builder, Singleton

| | |
|---|---|
| **Mức** | ⚪ Bổ trợ |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1–1,5 giờ |
| **Cần biết trước** | [G0.03 Value object, entity](../gd0-nen-tang/03-value-object-entity.md) (record, bất biến) · [G3.01 Nguyên lý thiết kế](01-nguyen-ly.md) · [G3.02 Dependency injection](02-dependency-injection.md) (composition root) |
| **Dùng cho** | Không gắn với story riêng. Hữu ích ở SEAT-01 (tạo sự kiện nhiều tham số), DOM-04 (tạo chính sách giá từ tùy chọn dòng lệnh), dữ liệu test cho mọi story; M3 (bean singleton của Spring) |
| **Roadmap** | GĐ3 — Design patterns (GoF): nhóm creational |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Đọc và giải thích **static factory method** trong code thật của repo (`SeatCode.parse`, `Money.of`, `Money.vnd`), và biết vì sao luật kiểm tra vẫn phải nằm trong constructor của record.
2. Phân biệt **simple factory**, **Factory Method** và **Abstract Factory**; viết một factory biến chuỗi cấu hình thành đúng loại `PricingPolicy`.
3. Nhận ra **telescoping constructor** và viết **Builder** cho một đối tượng nhiều tham số mà mọi đường tạo vẫn đi qua một chỗ kiểm tra; viết **test data builder**.
4. Cài **Singleton** theo 4 cách (và chỉ ra cách nào sai khi chạy đa luồng), rồi giải thích vì sao nên **tránh** nó và thay bằng "một đối tượng tạo ở composition root".
5. Chọn đúng cách tạo đối tượng cho một tình huống, và nói được khi nào **không** cần pattern nào cả.

## Bản đồ bài học

```
 1. Bài toán: khi new chưa đủ ──► 2. Design pattern là gì
                                          │
        ┌─────────────────────────────────┼───────────────────────────┐
        ▼                                 ▼                           ▼
 3. Static factory ──► 4. Factory     5. Builder               6. Singleton ──► 7. Prototype
    (SeatCode.parse)    (PricingPolicy)  (EventSpec)              (và vì sao tránh)
        └─────────────────────────────────┼───────────────────────────┘
                                          ▼
                      8. Bên trong: new, khởi tạo class ──► 9. Chọn cách nào
                                                                   │
   14. Ôn tập ◄── 13. Phỏng vấn ◄── 12. Sai lầm ◄── 11. TicketHub ◄── 10. Luyện tập
```

> **Về code trong bài.** `SeatCode`, `Money`, `SeatStatus`, `InvalidInputException` là code **thật** của repo. `EventSpec`, `PricingPolicy`, `SeatRange`... là ví dụ viết cho bài này, không phải lời giải của story. Đoạn có `// ...` là trích đoạn; mọi đoạn đầy đủ và mọi kết quả in ra đều đã được biên dịch và chạy thật với JDK 21.

---

## 1. Bài toán: khi `new` thôi là chưa đủ

`new` làm đúng một việc: tạo **một đối tượng mới** của **đúng class đó**, bằng **constructor** với các tham số theo **thứ tự**. Phần lớn thời gian, vậy là đủ. Nhưng TicketHub có bốn tình huống mà `new` bắt đầu gây đau:

**Tình huống 1: đầu vào là chuỗi người dùng gõ.** Khách gõ `seat hold E1 a12` (chữ thường, có khoảng trắng). Gọi thẳng constructor:

```
new SeatCode('a', 12): Hàng ghế 'a' không hợp lệ, phải từ A đến Z
```

Constructor nhận `(char row, int number)`, không nhận chuỗi. Ai đó phải cắt chuỗi, viết hoa, tách hàng và số. Nếu mỗi lệnh CLI tự làm việc đó, bạn có năm bản copy của cùng một luật ([G3.01](01-nguyen-ly.md), DRY).

**Tình huống 2: tạo đối tượng dài dòng.** Muốn 500.000 đồng:

```java
new Money(new BigDecimal("500000"), Currency.getInstance("VND"))
```

Ba lớp `new`, hai class phải import, chỉ để nói "năm trăm nghìn đồng".

**Tình huống 3: nhiều tham số cùng kiểu.** Một sự kiện có tên, thời điểm, số hàng, số ghế mỗi hàng, thời hạn giữ ghế, số ghế tối đa mỗi lần giữ:

```java
new EventSpec("Rock Night", startsAt, 20, 10, Duration.ofMinutes(10), 8)
```

Đây là 20 hàng × 10 ghế, hay 10 hàng × 20 ghế? Chạy thử thì:

```
Đảo nhầm: 20 hàng × 10 cột
```

Người viết muốn 10 hàng × 20 ghế (như ví dụ trong backlog SEAT-01), nhưng đảo hai số `int`. Trình biên dịch không thể bắt lỗi này, vì cả hai đều là `int`.

**Tình huống 4: "chỉ cần một cái".** Bộ sinh mã giữ ghế (`H1`, `H2`...) hay đồng hồ hệ thống: cả chương trình chỉ nên có một. Cám dỗ là viết `HoldIds.getInstance()` để ai cần thì gọi. Mục 6 sẽ cho thấy cái giá của nó.

Bốn tình huống này có bốn lời giải đã được đặt tên: **static factory method**, **factory**, **builder**, và (cẩn thận) **singleton**.

---

## 2. Design pattern là gì

**Design pattern** (mẫu thiết kế) là một **lời giải đã được đặt tên** cho một vấn đề thiết kế **lặp đi lặp lại**. Cuốn sách kinh điển *Design Patterns: Elements of Reusable Object-Oriented Software* (1994) của bốn tác giả Gamma, Helm, Johnson, Vlissides (hay gọi là "Gang of Four", viết tắt **GoF**) mô tả 23 pattern, chia ba nhóm:

| Nhóm | Trả lời câu hỏi | Pattern trong nhóm | Bài |
|---|---|---|---|
| **Creational** (khởi tạo) | Tạo đối tượng thế nào | Abstract Factory, Builder, Factory Method, Prototype, Singleton | Bài này |
| Structural (cấu trúc) | Ghép đối tượng thế nào | Adapter, Decorator, Facade, Proxy... | [G3.04](04-pattern-structural.md) |
| Behavioral (hành vi) | Đối tượng phối hợp thế nào | Strategy, Observer, Command, State... | [G3.05](05-pattern-behavioral.md) |

Giá trị lớn nhất của pattern **không phải là code**, mà là **từ vựng chung**. Viết trong PR "dùng Builder cho `EventSpec`" là người review hiểu ngay cả cấu trúc lẫn lý do, không cần đọc 60 dòng.

> ⚠️ **Đừng học pattern để nhét vào code.** Học để khi gặp vấn đề thì **nhận ra** nó đã có lời giải, và biết lời giải đó **tốn gì**. Code M0 không cần đủ 5 pattern khởi tạo; nhiều chỗ một constructor là đúng nhất.

Lưu ý: **static factory method** (mục 3) không nằm trong 23 pattern của GoF. Nó được phổ biến bởi *Effective Java* (Joshua Bloch), mục 1, và là cách tạo đối tượng bạn sẽ gặp nhiều nhất trong Java hiện đại.

---

## 3. Static factory method

### 3.1. Ý tưởng

Thay vì (hoặc bên cạnh) constructor, cung cấp một method `static` **có tên**, trả về đối tượng:

```java
SeatCode.parse("A1");          // thay vì tự cắt chuỗi rồi new SeatCode('A', 1)
Money.vnd(500_000);            // thay vì new Money(new BigDecimal(...), Currency.getInstance("VND"))
Money.of("12.50", "USD");      // từ chuỗi
Money.zero(Money.VND);         // số 0
```

Repo của bạn **đã dùng** pattern này từ Sprint 1. Giờ ta mổ xẻ nó.

### 3.2. Theo dõi `SeatCode.parse(" a12 ")` từng bước

Mã thật trong `SeatCode.java`:

```java
public static SeatCode parse(String text) {
  if (text == null) {
    throw new InvalidInputException("Mã ghế không được để trống");
  }
  Matcher matcher = FORMAT.matcher(text.strip().toUpperCase(Locale.ROOT));
  if (!matcher.matches()) {
    throw new InvalidInputException(
        "Mã ghế '%s' sai định dạng, ví dụ đúng: A1, B12".formatted(text));
  }
  return new SeatCode(matcher.group(1).charAt(0), Integer.parseInt(matcher.group(2)));
}
```

| Bước | Giá trị | Ghi chú |
|---|---|---|
| Đầu vào | `" a12 "` | Có khoảng trắng, chữ thường |
| `strip()` | `"a12"` | Bỏ khoảng trắng hai đầu |
| `toUpperCase(Locale.ROOT)` | `"A12"` | `Locale.ROOT` để không phụ thuộc ngôn ngữ máy (ví dụ tiếng Thổ Nhĩ Kỳ viết hoa chữ `i` khác) |
| `FORMAT` = `([A-Z])([1-9][0-9]?)` | khớp; nhóm 1 = `"A"`, nhóm 2 = `"12"` | `[1-9][0-9]?` loại `A0`, `A05` |
| `new SeatCode('A', 12)` | vào **compact constructor** | Kiểm tra lần nữa: hàng `A`–`Z`, số `1`–`99` |
| Kết quả | `A12` | `SeatCode.parse(" a12 ").equals(new SeatCode('A', 12))` là `true` |

Chú ý bước cuối: `parse` **không tự tạo đối tượng bằng cách khác**, nó gọi constructor. Constructor có luật kiểm tra riêng. Vì sao phải kiểm tra **hai lần**?

### 3.3. Vì sao luật vẫn phải nằm trong constructor của record

Bạn có thể nghĩ: "để `parse` kiểm tra hết, rồi giấu constructor đi là xong". Với `record` thì **không giấu được**. Thử viết:

```java
public record Price(long amount) {
  private Price {
    if (amount < 0) throw new IllegalArgumentException();
  }
  public static Price of(long amount) { return new Price(amount); }
}
```

```
error: invalid canonical constructor in record Price
  (attempting to assign stronger access privileges; was public)
```

Ngôn ngữ Java quy định constructor chính (canonical constructor) của record phải có phạm vi truy cập **ít nhất bằng** chính record. Record `public` thì constructor cũng `public`, nên **ai cũng gọi `new SeatCode(...)` được**. Nếu luật chỉ nằm trong `parse`, đường `new` sẽ lọt qua.

Đó là lý do javadoc của `SeatCode` ghi: *"Kiểm tra bất biến; mọi cách tạo `SeatCode` đều đi qua đây."* Phân vai rõ ràng:

| Ở đâu | Lo việc gì |
|---|---|
| **Compact constructor** | **Bất biến** của đối tượng: một `SeatCode` tồn tại thì chắc chắn hợp lệ. Cánh cổng duy nhất |
| **Static factory** | **Tiện lợi** và **dịch đầu vào**: từ chuỗi người dùng, từ `long`, từ "số không" |

### 3.4. `Money.of`: factory dịch lỗi

```java
public static Money of(String amount, String currencyCode) {
  if (amount == null || currencyCode == null) {
    throw new InvalidInputException("Số tiền và đơn vị tiền không được để trống");
  }
  try {
    return new Money(new BigDecimal(amount.strip()), Currency.getInstance(currencyCode));
  } catch (NumberFormatException e) {
    throw new InvalidInputException("Số tiền '%s' không hợp lệ".formatted(amount));
  } catch (IllegalArgumentException e) {
    throw new InvalidInputException("Mã tiền tệ '%s' không hợp lệ".formatted(currencyCode));
  }
}
```

`new BigDecimal("abc")` ném `NumberFormatException`, `Currency.getInstance("XYZ")` ném `IllegalArgumentException`. Đó là lỗi **kỹ thuật**, người dùng không hiểu. `Money.of` dịch chúng thành **lỗi nghiệp vụ** `InvalidInputException` (glossary, mục 4) với thông báo tiếng Việt. Chạy thử:

```
10.50 USD
Money.of("10.555", "USD"): Số tiền 10.555 có quá 2 chữ số thập phân cho đơn vị USD
Money.of("abc", "VND"): Số tiền 'abc' không hợp lệ
Money.of("100", "XYZ"): Mã tiền tệ 'XYZ' không hợp lệ
Money.of("-5", "VND"): Số tiền không được âm: -5
```

Dòng đầu: `"10.5"` được chuẩn hóa thành `10.50` (USD có 2 chữ số thập phân), và lỗi ở dòng 2 và 5 đến từ **constructor**, không phải từ `of`. Lại là phân vai ở mục 3.3.

> 💡 `catch (NumberFormatException e)` phải đứng **trước** `catch (IllegalArgumentException e)`, vì `NumberFormatException` là lớp con của `IllegalArgumentException`. Viết ngược thứ tự, trình biên dịch báo lỗi `exception NumberFormatException has already been caught`.

### 3.5. Năm thứ constructor không làm được

| Static factory làm được | Ví dụ thật (đã chạy) | Constructor thì sao |
|---|---|---|
| **Có tên** nói ý định | `Money.vnd`, `Money.zero`, `SeatCode.parse` | Mọi constructor đều tên `Money` |
| **Trả lại đối tượng đã có** thay vì tạo mới | `Integer.valueOf(127) == Integer.valueOf(127)` là `true` | `new` **luôn** tạo đối tượng mới |
| **Trả về kiểu con** | `List.of(1, 2)` là `ImmutableCollections$List12`, `List.of(1, 2, 3)` là `ImmutableCollections$ListN` | `new` luôn tạo đúng class được gọi |
| Chọn kiểu con **theo tham số** | `EnumSet.of(SeatStatus.HELD)` là `RegularEnumSet` (enum ≤ 64 hằng số; enum lớn hơn dùng `JumboEnumSet`) | |
| **Dịch đầu vào** và lỗi | `Money.of` (mục 3.4) | Constructor chỉ nhận đúng kiểu của trường |

Về dòng thứ hai, cẩn thận: `Integer.valueOf(128) == Integer.valueOf(128)` là **`false`**. JDK chỉ cache sẵn các `Integer` từ −128 đến 127 (mặc định). Đây là lý do **không bao giờ so sánh `Integer` bằng `==`**: nó đúng với số nhỏ và sai với số lớn, nên test với số nhỏ sẽ không bắt được bug.

### 3.6. Quy ước đặt tên

| Tên | Nghĩa | Ví dụ |
|---|---|---|
| `of` | Gom vài tham số thành đối tượng | `List.of`, `Money.of` |
| `from` | Chuyển đổi từ một đối tượng kiểu khác | `Date.from(instant)` |
| `valueOf` | Như `of`/`from`, kiểu cũ | `Integer.valueOf`, `BigDecimal.valueOf` |
| `parse` | Đọc từ chuỗi, có thể ném lỗi định dạng | `SeatCode.parse`, `Instant.parse` |
| `getInstance` | Trả về một đối tượng (có thể dùng chung) | `Currency.getInstance("VND")` |
| `newXxx`, `create` | Luôn tạo mới | `HttpRequest.newBuilder()` |
| Tên theo nghĩa nghiệp vụ | | `Money.vnd`, `Money.zero` |

### 3.7. Giá phải trả

- **Khó tìm hơn constructor.** IDE gợi ý constructor khi gõ `new`; static factory thì người dùng phải biết tên. Bù lại bằng javadoc và tên theo quy ước.
- **Class không có constructor `public`/`protected` thì không kế thừa được.** Với `record` (luôn `final`) và value object, đây lại là điều ta muốn.

---

## 4. Factory: gom logic "tạo loại nào" về một chỗ

### 4.1. Simple factory

DOM-04 cho phép chọn chính sách giá khi tạo sự kiện. Người dùng gõ một chuỗi, ví dụ `--pricing early-bird:20:2027-02-01T13:00:00Z`. Ai đó phải biến chuỗi đó thành **đúng loại** `PricingPolicy` ([G3.01](01-nguyen-ly.md), mục 4.3). Nếu logic này nằm rải ở lệnh `event create`, lệnh `event update`, lệnh `load` file... thì mỗi chính sách mới lại sửa nhiều chỗ.

Gom về một **factory**:

```java
/** Factory: biến chuỗi cấu hình người dùng gõ thành đúng loại PricingPolicy. */
final class PricingPolicies {
  private PricingPolicies() {}

  /**
   * Đọc chính sách giá từ chuỗi dạng {@code fixed} hoặc {@code early-bird:<phần trăm>:<hạn>}.
   *
   * @throws InvalidInputException nếu chuỗi sai định dạng
   */
  static PricingPolicy parse(String spec, Money vip, Money standard) {
    String[] parts = spec.strip().split(":", 3); // tối đa 3 phần: giờ trong <hạn> cũng có ':'
    PricingPolicy fixed = new FixedZonePricing(vip, standard);
    return switch (parts[0].toLowerCase(Locale.ROOT)) {
      case "fixed" -> fixed;
      case "early-bird" -> {
        if (parts.length != 3) {
          throw new InvalidInputException("Cần dạng early-bird:<phần trăm>:<hạn>, nhận được: " + spec);
        }
        yield new EarlyBirdPricing(fixed, percent(parts[1]), instant(parts[2]));
      }
      default -> throw new InvalidInputException("Không biết chính sách giá '" + parts[0] + "'");
    };
  }

  private static int percent(String text) {
    try {
      int value = Integer.parseInt(text);
      if (value < 0 || value > 100) {
        throw new InvalidInputException("Phần trăm giảm phải từ 0 đến 100: " + value);
      }
      return value;
    } catch (NumberFormatException e) {
      throw new InvalidInputException("Phần trăm giảm '" + text + "' không phải số");
    }
  }

  private static Instant instant(String text) {
    try {
      return Instant.parse(text);
    } catch (DateTimeParseException e) {
      throw new InvalidInputException("Thời điểm '" + text + "' không đúng dạng 2027-02-01T13:00:00Z");
    }
  }
}
```

(`PricingPolicy`, `FixedZonePricing`, `EarlyBirdPricing` như ở [G3.01](01-nguyen-ly.md), mục 4.3.) Chạy với vài chuỗi, hỏi giá ghế A1 vào ngày 15/01/2027:

```
fixed → FixedZonePricing, A1 sớm = 1000000 VND
early-bird:20:2027-02-01T13:00:00Z → EarlyBirdPricing, A1 sớm = 800000 VND
EARLY-BIRD:20:2027-02-01T13:00:00Z → EarlyBirdPricing, A1 sớm = 800000 VND
vip-only → lỗi: Không biết chính sách giá 'vip-only'
early-bird:abc:2027-02-01T13:00:00Z → lỗi: Phần trăm giảm 'abc' không phải số
early-bird:20 → lỗi: Cần dạng early-bird:<phần trăm>:<hạn>, nhận được: early-bird:20
early-bird:150:2027-02-01T13:00:00Z → lỗi: Phần trăm giảm phải từ 0 đến 100: 150
early-bird:20:mai → lỗi: Thời điểm 'mai' không đúng dạng 2027-02-01T13:00:00Z
```

Hai chi tiết đáng học:

- `split(":", 3)`: thời điểm `2027-02-01T13:00:00Z` cũng chứa dấu `:`. Không có giới hạn `3`, chuỗi bị cắt thành 5 mảnh. Tham số thứ hai của `split` giới hạn số mảnh.
- Mọi lỗi đều thành `InvalidInputException` có thông báo nói rõ **cần gì**, giống phong cách `Money.of`.

**Vậy có vi phạm OCP không**, khi thêm chính sách mới phải sửa `switch` này? Có, nhưng **có chủ đích và có giới hạn**: chuỗi cấu hình là ranh giới với thế giới bên ngoài, phải có **một chỗ** biết "chữ `early-bird` nghĩa là class nào". Factory gom sự hiểu biết đó về **đúng một chỗ**. Phần còn lại của hệ thống chỉ thấy `PricingPolicy` và không bao giờ phải sửa.

**Factory này đặt ở đâu?** Nó đọc chuỗi người dùng gõ, nên thuộc tầng **`cli`** (hoặc tầng đọc cấu hình), không thuộc `domain`. Domain chỉ nhận một `PricingPolicy` đã dựng xong.

### 4.2. Factory Method (GoF)

Tên dễ nhầm với "simple factory" ở trên. **Factory Method** của GoF là: một class cha (hoặc interface) khai báo một method **trả về đối tượng**, và **mỗi class con quyết định tạo loại cụ thể nào**.

Ví dụ bạn dùng hằng ngày mà không để ý: `Iterable.iterator()`.

```java
new ArrayList<>(List.of(1)).iterator().getClass()   // java.util.ArrayList$Itr
new HashSet<>(List.of(1)).iterator().getClass()     // java.util.HashMap$KeyIterator
```

Vòng `for (x : collection)` gọi `iterator()` mà không cần biết class cụ thể. Mỗi collection **tự tạo** iterator hợp với cấu trúc bên trong của nó (mảng hay bảng băm). Code dùng collection không bao giờ phải `new ArrayList.Itr()`.

Trong TicketHub M0, bạn có thể chưa cần tự viết Factory Method. Nhận ra nó là đủ.

### 4.3. Abstract Factory (biết để nhận ra)

**Abstract Factory** tạo **cả một họ** đối tượng đi cùng nhau, đảm bảo không trộn họ. Ví dụ hình dung: ở DOC-03, nếu bạn có hai "họ" lưu trữ (trong bộ nhớ và file JSON), mỗi họ gồm `EventRepository` + `BookingRepository`, thì một `StorageFactory` với hai cài đặt (`InMemoryStorage`, `JsonFileStorage`) đảm bảo không bao giờ lỡ ghép kho sự kiện trong bộ nhớ với kho booking trên file.

Nói thật: trong app như TicketHub, **composition root** ([G3.02](02-dependency-injection.md)) thường làm luôn vai trò này. Abstract Factory hay gặp hơn trong thư viện giao diện (một họ nút, ô nhập, menu theo từng hệ điều hành) và trong framework. Một ví dụ gần bạn: `picocli.CommandLine.IFactory` là một đối tượng factory mà picocli gọi mỗi khi cần tạo lệnh ([G3.02](02-dependency-injection.md), mục 13.4).

---

## 5. Builder

### 5.1. Vấn đề: telescoping constructor

Quay lại tình huống 3. Một sự kiện có 6 thông số, 2 trong đó có giá trị mặc định hợp lý (thời hạn giữ ghế 10 phút, tối đa 8 ghế mỗi lần giữ). Cách truyền thống là viết **nhiều constructor lồng nhau** như ống kính thiên văn (telescope):

```java
EventSpec(String name, Instant startsAt, int rows, int cols)
EventSpec(String name, Instant startsAt, int rows, int cols, Duration holdTtl)
EventSpec(String name, Instant startsAt, int rows, int cols, Duration holdTtl, int maxSeatsPerHold)
```

Ba vấn đề:

1. **Đảo tham số cùng kiểu mà không ai biết** (mục 1: 20 hàng × 10 cột).
2. **Đọc không hiểu.** `new EventSpec("Rock Night", t, 10, 20, Duration.ofMinutes(10), 8)`: số `8` là gì?
3. **Bùng nổ tổ hợp.** Muốn đặt `maxSeatsPerHold` mà giữ `holdTtl` mặc định? Phải truyền `holdTtl` mặc định bằng tay, hoặc viết thêm constructor.

Cách thứ hai là **JavaBeans**: constructor rỗng rồi gọi setter. Dễ đọc hơn, nhưng đối tượng **đổi được** sau khi tạo, và tồn tại một khoảng thời gian **chưa đủ dữ liệu** (đã có tên nhưng chưa có số hàng). Với value object, cả hai đều không chấp nhận được.

### 5.2. Builder: đặt tên cho từng tham số, kiểm tra một lần

```java
/**
 * Thông số để tạo một sự kiện. Mọi cách tạo đều đi qua compact constructor, nên luật chỉ viết một
 * lần.
 */
record EventSpec(
    String name, Instant startsAt, int rows, int cols, Duration holdTtl, int maxSeatsPerHold) {

  static final Duration DEFAULT_HOLD_TTL = Duration.ofMinutes(10);
  static final int DEFAULT_MAX_SEATS_PER_HOLD = 8;

  EventSpec {
    if (name == null || name.isBlank()) {
      throw new InvalidInputException("Tên sự kiện không được để trống");
    }
    Objects.requireNonNull(startsAt, "startsAt");
    int maxRows = SeatCode.LAST_ROW - SeatCode.FIRST_ROW + 1;
    if (rows < 1 || rows > maxRows) {
      throw new InvalidInputException("Số hàng phải từ 1 đến %d: %d".formatted(maxRows, rows));
    }
    if (cols < 1 || cols > SeatCode.MAX_NUMBER) {
      throw new InvalidInputException(
          "Số ghế mỗi hàng phải từ 1 đến %d: %d".formatted(SeatCode.MAX_NUMBER, cols));
    }
    if (holdTtl == null || holdTtl.isNegative() || holdTtl.isZero()) {
      throw new InvalidInputException("Thời hạn giữ ghế phải dương: " + holdTtl);
    }
    if (maxSeatsPerHold < 1) {
      throw new InvalidInputException("Số ghế tối đa mỗi lần giữ phải ≥ 1: " + maxSeatsPerHold);
    }
  }

  /** Bắt đầu một builder; hai thông số bắt buộc nằm ngay trong lời gọi này. */
  static Builder builder(String name, Instant startsAt) {
    return new Builder(name, startsAt);
  }

  static final class Builder {
    private final String name;
    private final Instant startsAt;
    private int rows = 10;
    private int cols = 20;
    private Duration holdTtl = DEFAULT_HOLD_TTL;
    private int maxSeatsPerHold = DEFAULT_MAX_SEATS_PER_HOLD;

    private Builder(String name, Instant startsAt) {
      this.name = name;
      this.startsAt = startsAt;
    }

    Builder rows(int rows) {
      this.rows = rows;
      return this;
    }

    Builder cols(int cols) {
      this.cols = cols;
      return this;
    }

    Builder holdTtl(Duration holdTtl) {
      this.holdTtl = holdTtl;
      return this;
    }

    Builder maxSeatsPerHold(int maxSeatsPerHold) {
      this.maxSeatsPerHold = maxSeatsPerHold;
      return this;
    }

    /** Kiểm tra hợp lệ nằm ở constructor của record; build chỉ chuyển giá trị sang. */
    EventSpec build() {
      return new EventSpec(name, startsAt, rows, cols, holdTtl, maxSeatsPerHold);
    }
  }
}
```

Dùng:

```java
EventSpec spec =
    EventSpec.builder("Rock Night", startsAt)
        .rows(10)
        .cols(20)
        .holdTtl(Duration.ofMinutes(15))
        .build();
```

Bốn quyết định thiết kế trong đoạn này:

1. **Thông số bắt buộc** (`name`, `startsAt`) nằm trong `builder(...)`, nên không thể quên. Thông số **tùy chọn** là method có tên, có giá trị mặc định. (Mặc định 10 × 20 ở đây chỉ để minh họa; trong lệnh `event create` thật, số hàng và cột do người dùng nhập.)
2. **Mỗi setter trả về `this`**, nên nối chuỗi được. Đây là fluent API, không phải vi phạm Law of Demeter ([G3.01](01-nguyen-ly.md), mục 8.4).
3. **Kiểm tra nằm ở compact constructor của record, không ở `build()`**. Vì constructor của record luôn `public` (mục 3.3), ai đó vẫn có thể gọi thẳng `new EventSpec(...)`. Đặt luật ở constructor thì **mọi đường** đều được kiểm tra, và luật chỉ viết **một lần**:

   ```
   constructor trực tiếp cũng bị chặn → Số hàng phải từ 1 đến 26: 27
   ```

4. **Giới hạn lấy từ `SeatCode`** (`LAST_ROW`, `MAX_NUMBER`), không viết cứng 26 và 99. Đổi luật mã ghế thì luật sự kiện đổi theo, đúng DRY.

### 5.3. Theo dõi trạng thái builder

| Lời gọi | `name` | `startsAt` | `rows` | `cols` | `holdTtl` | `maxSeatsPerHold` |
|---|---|---|---|---|---|---|
| `builder("Rock Night", t)` | Rock Night | t | 10 | 20 | PT10M | 8 |
| `.rows(10)` | | | **10** | | | |
| `.cols(20)` | | | | **20** | | |
| `.holdTtl(15 phút)` | | | | | **PT15M** | |
| `.build()` | → `new EventSpec(...)` → compact constructor kiểm tra → đối tượng **bất biến** |

```
EventSpec[name=Rock Night, startsAt=2027-03-01T13:00:00Z, rows=10, cols=20, holdTtl=PT15M, maxSeatsPerHold=8]
```

Builder là đối tượng **có thể đổi** (mutable) và **sống ngắn**: nó chỉ tồn tại trong một biểu thức. Kết quả của `build()` là đối tượng **bất biến**. Đây là cách Builder có được cả hai: dễ đọc như setter, an toàn như constructor.

Kiểm tra lỗi:

```
rows=27 → Số hàng phải từ 1 đến 26: 27
cols=0 → Số ghế mỗi hàng phải từ 1 đến 99: 0
ttl=0 → Thời hạn giữ ghế phải dương: PT0S
name=  → Tên sự kiện không được để trống
```

> 💬 **Nói thật:** "thời điểm diễn ra phải ở tương lai" (SEAT-01) **không** kiểm tra được ở đây, vì cần biết "bây giờ". Luật đó thuộc về use case tạo sự kiện, nơi có `Clock` được inject ([G3.02](02-dependency-injection.md)). Constructor chỉ kiểm tra những gì **tự đúng** với chính dữ liệu của nó.

### 5.4. Builder có sẵn trong JDK

Bạn đã dùng Builder mà có thể không để ý: `StringBuilder`, `Stream.builder()`, `Locale.Builder`, và `java.net.http.HttpRequest`:

```java
HttpRequest req = HttpRequest.newBuilder()
    .uri(URI.create("https://example.com/events"))
    .timeout(Duration.ofSeconds(5))
    .header("Accept", "application/json")
    .GET()
    .build();
```

(Tạo `HttpRequest` không gửi gì lên mạng; chỉ khi đưa cho `HttpClient` mới gửi.) Đến M3, bạn sẽ gặp Builder ở khắp nơi trong Spring (`ResponseEntity.ok()...`, `WebClient.builder()`).

### 5.5. Test data builder: nơi Builder đáng giá nhất ở M0

Trong code chạy thật của M0, `EventSpec` chỉ được tạo ở **một** chỗ (lệnh `event create`). Builder ở đó là "có cũng được". Nhưng trong **test**, bạn tạo sự kiện ở hàng chục chỗ, và hầu hết test chỉ quan tâm **một** thông số: test sơ đồ ghế quan tâm số hàng, test giữ ghế quan tâm TTL...

**Test data builder** (thuật ngữ phổ biến qua cuốn *Growing Object-Oriented Software, Guided by Tests*) là builder có **giá trị mặc định hợp lệ cho mọi thứ**, để mỗi test chỉ ghi ra phần **nó quan tâm**:

```java
EventSpec e1 = EventSpecFixture.anEvent().build();                       // "một sự kiện hợp lệ bất kỳ"
EventSpec e2 = EventSpecFixture.anEvent().withRows(3).withCols(4).build(); // test này cần lưới 3 × 4
```

Lợi ích cụ thể: SEAT-01 thêm thông số `venue` bắt buộc. Không có fixture, bạn sửa **mọi** test tạo sự kiện. Có fixture, bạn sửa **một** chỗ: thêm giá trị mặc định cho `venue`. Bạn sẽ tự viết `EventSpecFixture` ở Bài 2.

### 5.6. Khi nào **không** cần Builder

| Tình huống | Dùng gì |
|---|---|
| Record 1–3 trường, không có mặc định | Constructor (hoặc static factory nếu cần dịch đầu vào) |
| Nhiều tham số nhưng **khác kiểu nhau** và đều bắt buộc | Constructor vẫn ổn: đảo nhầm thì compiler báo |
| Cần "bản sao khác một trường" của record | Method **wither**: `spec.withRows(5)` trả về bản sao mới (mục 7) |
| Nhiều tham số cùng kiểu, nhiều cái tùy chọn | **Builder** |

---

## 6. Singleton, và vì sao thường nên tránh

### 6.1. Định nghĩa

**Singleton** (GoF): đảm bảo một class chỉ có **đúng một** đối tượng, và cung cấp một **điểm truy cập toàn cục** tới nó (thường là `getInstance()`).

Để ý hai vế: "một đối tượng" **và** "truy cập toàn cục". Vế thứ hai mới là nguồn gốc của rắc rối.

### 6.2. Bốn cách cài, một cách sai

**Cách 1, lazy không đồng bộ (SAI khi đa luồng):**

```java
/** ❌ Lazy không đồng bộ. */
final class LazyIdGenerator {
  static final AtomicInteger CREATED = new AtomicInteger();
  private static LazyIdGenerator instance;

  private LazyIdGenerator() {
    CREATED.incrementAndGet();
  }

  static LazyIdGenerator getInstance() {
    if (instance == null) { // (1) kiểm tra
      pause(); // phóng to khoảng hở giữa (1) và (2) cho dễ thấy
      instance = new LazyIdGenerator(); // (2) tạo
    }
    return instance;
  }

  private static void pause() {
    try {
      Thread.sleep(10);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
```

Cho 8 luồng cùng xuất phát (dùng `CountDownLatch`) và cùng gọi `getInstance()`. Sáu lần chạy trên máy mình:

```
Số đối tượng LazyIdGenerator đã tạo: 8
Số đối tượng LazyIdGenerator đã tạo: 8
Số đối tượng LazyIdGenerator đã tạo: 8
Số đối tượng LazyIdGenerator đã tạo: 8
Số đối tượng LazyIdGenerator đã tạo: 1
Số đối tượng LazyIdGenerator đã tạo: 6
```

"Singleton" mà có tới 8 đối tượng. Đây là lỗi **check-then-act** kinh điển ([G0.15](../gd0-nen-tang/15-concurrency.md)): nhiều luồng cùng thấy `instance == null` ở bước (1) trước khi luồng nào kịp gán ở bước (2). `Thread.sleep` chỉ phóng to khoảng hở; bỏ nó đi thì lỗi hiếm hơn, **không** biến mất. Và kết quả đổi theo từng lần chạy, đúng bản chất của race condition.

**Cách 2, eager (khởi tạo sớm):**

```java
final class EagerIdGenerator {
  private static final EagerIdGenerator INSTANCE = new EagerIdGenerator();
  private EagerIdGenerator() {}
  static EagerIdGenerator getInstance() { return INSTANCE; }
}
```

An toàn, đơn giản. Đối tượng được tạo khi class được khởi tạo (mục 8 giải thích lúc nào).

**Cách 3, holder idiom (lười và an toàn, không cần khóa):**

```java
/** Holder idiom: lười, an toàn đa luồng, không cần synchronized. */
final class HolderIdGenerator {
  private HolderIdGenerator() {}

  private static final class Holder {
    static final HolderIdGenerator INSTANCE = new HolderIdGenerator();
  }

  static HolderIdGenerator getInstance() {
    return Holder.INSTANCE;
  }
}
```

Class lồng `Holder` chỉ được khởi tạo khi `getInstance()` chạm vào `Holder.INSTANCE` lần đầu, và JVM đảm bảo việc khởi tạo class chỉ chạy **một lần**, kể cả khi nhiều luồng cùng chạm vào (mục 8).

**Cách 4, enum (Effective Java, mục 3 khuyên dùng):**

```java
/** Enum singleton (Effective Java mục 3), có trạng thái đổi được: nguồn gốc của test bẩn. */
enum HoldIds {
  INSTANCE;

  private int next = 1;

  String next() {
    return "H" + next++;
  }

  void reset() {
    next = 1;
  }
}
```

Ngắn nhất, JVM đảm bảo chỉ có một hằng số `INSTANCE`, và chống được cả hai cách "lách" là reflection và serialization.

(Còn một cách nữa hay gặp trong code cũ: **double-checked locking**, kiểm tra `null` hai lần, lần hai trong `synchronized`. Nó **chỉ đúng khi trường được khai báo `volatile`**: thiếu `volatile`, một luồng khác có thể thấy tham chiếu khác `null` trong khi constructor chưa ghi xong các trường. Vì dễ sai như vậy, ưu tiên cách 3 hoặc 4.)

### 6.3. Vì sao Singleton thường bị coi là anti-pattern

Giả sử bạn dùng enum `HoldIds` ở trên để sinh mã giữ ghế. Code đúng, an toàn đa luồng... và bạn viết hai test, mỗi test mong lượt giữ đầu tiên của nó có mã `H1`:

```
Thứ tự A rồi B: testA xanh, testB ĐỎ (nhận H2)
Thứ tự B rồi A: testB xanh, testA ĐỎ (nhận H2)
```

Test nào chạy **sau** thì đỏ. Bộ đếm là **trạng thái toàn cục** sống suốt tiến trình, nên test này để lại "rác" cho test kia. Thêm `reset()` cũng chỉ là băng dán: quên gọi một lần là quay lại như cũ, và khi JUnit chạy test song song thì `reset()` của test này xóa bộ đếm giữa chừng của test khác.

Tổng hợp nỗi đau:

| Vấn đề | Biểu hiện trong TicketHub |
|---|---|
| **Phụ thuộc bị giấu** | `HoldSeats` gọi `HoldIds.INSTANCE.next()` bên trong thân hàm; nhìn constructor không biết nó dùng bộ sinh mã ([G3.02](02-dependency-injection.md), service locator) |
| **Trạng thái toàn cục** | Test phụ thuộc thứ tự chạy (kết quả trên) |
| **Không thay được** | Muốn test dùng bộ sinh mã cố định `H-TEST-1`? Không có chỗ để đưa vào |
| **Rủi ro đa luồng** | Mọi luồng dùng chung một đối tượng có trạng thái; cách 1 còn tạo nhiều đối tượng |
| **Vòng đời cứng** | "Một cho cả JVM". Hai sự kiện muốn hai bộ đếm riêng? Không được |

### 6.4. Cách hiện đại: một đối tượng, nhưng **không toàn cục**

Thứ bạn thật sự cần thường chỉ là vế đầu: "**cả ứng dụng dùng chung một đối tượng**". Vế đó đạt được mà không cần pattern Singleton: **tạo đúng một lần ở composition root rồi inject** ([G3.02](02-dependency-injection.md), mục 6.4). Phác thảo (trích đoạn; `IdGenerator`, `SequentialIdGenerator` là tên giả định cho một port sinh mã):

```java
// TicketHubApp: tạo một lần
IdGenerator holdIds = new SequentialIdGenerator("H");
HoldSeats holdSeats = new HoldSeats(events, clock, holdIds);

// Test: mỗi test một bộ đếm mới, sạch
HoldSeats holdSeats = new HoldSeats(events, clock, new SequentialIdGenerator("H"));
```

Spring ở M3 làm đúng như vậy: mỗi bean mặc định có scope **singleton**, nghĩa là **một đối tượng cho mỗi container**, do container tạo và inject. Không có `static`, không có `getInstance()`. Cùng chữ "singleton" nhưng khác hẳn về bản chất.

**Khi nào "một đối tượng toàn cục" là ổn?** Khi nó **không có trạng thái thay đổi được** và **không chạm thế giới bên ngoài**: `Money.VND`, `Comparator.naturalOrder()`, `List.of()` rỗng, các hằng `static final`. Không ai cần thay chúng trong test, và chia sẻ chúng giữa các luồng là an toàn. Ví dụ JDK: `Clock.systemUTC() == Clock.systemUTC()` là `true` trên JDK 21, vì đồng hồ hệ thống không có trạng thái riêng. Nhưng vẫn **inject** nó, vì thứ ta muốn thay trong test không phải đối tượng `Clock` mà là **giờ** mà nó trả về.

---

## 7. Prototype (biết tên là đủ)

**Prototype** (GoF): tạo đối tượng mới bằng cách **sao chép** một đối tượng mẫu rồi sửa một chút.

Trong Java, cơ chế `clone()` có nhiều vấn đề (*Effective Java*, mục 13: dùng `Cloneable` khó đúng, sao chép nông...), nên người ta thường thay bằng:

- **Copy constructor** hoặc static factory `from(other)`.
- Với record: method **wither** trả về bản sao khác một trường:

```java
/** Bản sao với số hàng khác (kiểu "wither"). */
EventSpec withRows(int newRows) {
  return new EventSpec(name, startsAt, newRows, cols, holdTtl, maxSeatsPerHold);
}
```

```
EventSpec[name=Rock Night, startsAt=2027-03-01T13:00:00Z, rows=5, cols=20, holdTtl=PT15M, maxSeatsPerHold=8]
```

Wither đi qua constructor, nên bản sao **cũng được kiểm tra**. `spec.withRows(27)` ném lỗi như mọi đường tạo khác.

---

## 8. Bên trong: `new` và khởi tạo class

Hai cơ chế của JVM giải thích được hầu hết hành vi ở trên.

### 8.1. `new` làm gì

Biểu thức `new SeatCode('A', 12)` biên dịch thành ba lệnh bytecode chính:

1. `new`: cấp phát bộ nhớ cho **một đối tượng mới** trên heap, mọi trường mang giá trị mặc định (`0`, `null`, `false`).
2. `dup`: nhân đôi tham chiếu trên ngăn xếp toán hạng (một bản để gọi constructor, một bản để trả về).
3. `invokespecial <init>`: chạy constructor (với record là compact constructor rồi gán trường).

Bước 1 luôn tạo đối tượng **mới**, của **đúng class** ghi sau `new`. Constructor không thể "trả về đối tượng khác". Đó là lý do chỉ static factory mới cache được (`Integer.valueOf`) và mới trả kiểu con được (`List.of`). Bạn có thể tự xem bytecode bằng `javap -c TênClass` sau khi biên dịch.

### 8.2. Khi nào một class được khởi tạo

Mỗi class có một bước **khởi tạo** (initialization): chạy các khối `static { }` và gán các trường `static`. Theo đặc tả ngôn ngữ Java (JLS, mục 12.4), bước này xảy ra **lần đầu** class được dùng "chủ động": tạo đối tượng của nó, gọi method `static` của nó, đọc/ghi một trường `static` (trừ hằng số lúc biên dịch). Và JVM giữ một **khóa khởi tạo** cho mỗi class: nếu nhiều luồng cùng chạm vào, chỉ một luồng chạy phần khởi tạo, các luồng khác **chờ** rồi thấy kết quả đã xong.

Áp vào holder idiom: in ra một dòng trong constructor của `HolderIdGenerator` rồi chạy:

```
Trước khi gọi getInstance
HolderIdGenerator được tạo
Holder tạo: 1
```

- Đối tượng chỉ được tạo khi `getInstance()` chạm vào `Holder.INSTANCE` lần đầu, vì lúc đó `Holder` mới được khởi tạo. **Lười.**
- Khác biệt với cách eager (cách 2): nếu class ngoài có thêm hằng số hay method `static` khác và ai đó dùng chúng, class ngoài sẽ được khởi tạo. Với eager, đối tượng bị tạo luôn lúc đó. Với holder, đối tượng vẫn chưa được tạo, vì `INSTANCE` nằm ở class lồng. (Trong ví dụ nhỏ này, class ngoài chỉ có `getInstance()`, nên eager và holder cho cùng kết quả in ra; lợi thế của holder chỉ lộ ra khi class có thêm thành viên `static`.)
- Gọi `getInstance()` lần hai: `Holder` đã khởi tạo xong, trả luôn. **Một đối tượng.**
- Nhiều luồng cùng gọi lần đầu: khóa khởi tạo class đảm bảo chỉ một luồng chạy constructor. **An toàn**, mà không có `synchronized` nào trong code.

---

## 9. Chọn cách tạo nào?

| Tình huống | Dùng | Ví dụ TicketHub |
|---|---|---|
| Đối tượng đơn giản, tham số rõ ràng | **Constructor** | `new Seat(code)` |
| Tạo từ chuỗi/kiểu khác, cần tên rõ, cần dịch lỗi | **Static factory** | `SeatCode.parse`, `Money.of`, `Money.vnd` |
| Chọn **loại** cài đặt theo cấu hình/đầu vào | **Factory** (simple factory) | `PricingPolicies.parse("early-bird:...")` |
| Nhiều tham số cùng kiểu, nhiều cái tùy chọn | **Builder** | `EventSpec.builder(...)` |
| Rất nhiều test cần "một đối tượng hợp lệ, khác ở một chỗ" | **Test data builder** | `EventSpecFixture.anEvent().withRows(3)` |
| Bản sao khác một trường | **Wither** (thay Prototype) | `spec.withRows(5)` |
| Cả ứng dụng dùng chung một đối tượng dịch vụ | **Tạo một lần ở composition root, inject** | `Clock`, `EventRepository`, bộ sinh mã |
| Hằng số bất biến dùng chung | `static final` | `Money.VND` |
| "Singleton có `getInstance()`" | **Gần như không bao giờ** ở code mới | |

---

## 10. Luyện tập

Viết vào thư mục nháp **ngoài repo**. Để dùng `SeatCode`, `Money` thật, biên dịch domain của repo ra thư mục nháp như hướng dẫn ở [G3.01](01-nguyen-ly.md), mục 11, rồi chạy `java -cp dom TênFile.java`.

### Bài 1: static factory `SeatRange.parse`

Khách muốn giữ nhiều ghế liền nhau bằng cách gõ `A1-A4`. Viết `record SeatRange(SeatCode first, SeatCode last)` với:

- compact constructor kiểm tra: cùng hàng; ghế đầu không đứng sau ghế cuối;
- `static SeatRange parse(String text)`: nhận `A1-A4` hoặc một ghế `C5`;
- `List<SeatCode> seats()`: các ghế trong dãy.

Mọi lỗi là `InvalidInputException`. **Kết quả mong đợi:**

| Đầu vào | Kết quả |
|---|---|
| `"A1-A4"` | `[A1, A2, A3, A4]` |
| `" b7 - b9 "` | `[B7, B8, B9]` |
| `"C5"` | `[C5]` |
| `"A3-A1"` | lỗi: `Ghế đầu phải đứng trước ghế cuối: A3-A1` |
| `"A1-B2"` | lỗi: `Dãy ghế phải cùng một hàng: A1-B2` |
| `"A1-"` | lỗi (đến từ `SeatCode.parse`): `Mã ghế '' sai định dạng, ví dụ đúng: A1, B12` |
| `"A1-A99"` | 99 ghế |

Câu hỏi thêm: nếu ai đó gọi thẳng `new SeatRange(SeatCode.parse("A3"), SeatCode.parse("A1"))`, chuyện gì xảy ra? Vì sao?

### Bài 2: test data builder

Dùng `EventSpec` ở mục 5.2, viết `EventSpecFixture` với `static anEvent()`, các method `named`, `startingAt`, `withRows`, `withCols`, và `build()`. Mặc định: tên `"Test Event"`, `2027-03-01T13:00:00Z`, 5 hàng, 10 ghế mỗi hàng. **Kết quả mong đợi:**

```java
System.out.println(EventSpecFixture.anEvent().build());
EventSpec small = EventSpecFixture.anEvent().withRows(3).withCols(4).build();
System.out.println(small.name() + " " + small.rows() + "x" + small.cols());
```

```
EventSpec[name=Test Event, startsAt=2027-03-01T13:00:00Z, rows=5, cols=10, holdTtl=PT10M, maxSeatsPerHold=8]
Test Event 3x4
```

### Bài 3: tự thấy race của Singleton

Chép `LazyIdGenerator` (mục 6.2) và viết `main` cho 8 luồng cùng gọi `getInstance()` sau một `CountDownLatch`. In `CREATED.get()`. Chạy 5 lần, ghi lại kết quả. Sau đó đổi sang holder idiom và chạy lại 5 lần.

**Kết quả mong đợi:** bản lazy thường in số lớn hơn 1 (con số đổi giữa các lần chạy); bản holder **luôn** in 1.

### Bài 4 (giấy): gỡ một Singleton đang được dùng ở 40 chỗ

Code cũ có `Config.getInstance()` được gọi ở 40 chỗ, đọc các giá trị như TTL mặc định và số ghế tối đa mỗi lần giữ. Viết kế hoạch refactor **từng bước nhỏ**, mỗi bước build xanh và test xanh, để cuối cùng không còn `getInstance()`.

### Bài 5 (giấy): chọn cách tạo

Với mỗi tình huống, chọn: constructor, static factory, factory, builder, test data builder, hay "tạo ở composition root".

- (a) `CustomerId` từ chuỗi người dùng gõ, cần bỏ khoảng trắng và kiểm tra không rỗng.
- (b) Tạo `HoldSeats` với repository và đồng hồ.
- (c) Tạo đúng loại `SeatSuggestionStrategy` (gợi ý ghế ở giữa, gần lối ra...) theo tùy chọn `--strategy`.
- (d) Một `Booking` trong test, cần đủ 6 trường hợp lệ nhưng mỗi test chỉ quan tâm `status`.
- (e) `new Seat(code)`.
- (f) Một `SearchQuery` có 7 tiêu chí lọc, tất cả tùy chọn (khoảng giá, ngày, khu, số ghế...).

<details>
<summary>💡 Gợi ý</summary>

- **Bài 1:** `text.split("-", -1)`: tham số `-1` giữ lại mảnh rỗng ở cuối, nên `"A1-"` cho ra `["A1", ""]` chứ không phải `["A1"]`. `SeatCode.parse` đã tự `strip()` từng mảnh.
- **Bài 2:** `build()` gọi `EventSpec.builder(name, startsAt).rows(rows).cols(cols).build()`; không lặp lại luật kiểm tra.
- **Bài 4:** bắt đầu bằng việc cho các class nhận `Config` qua constructor, nhưng **tạm** giữ `getInstance()` làm giá trị mặc định.
- **Bài 5:** hỏi "có chọn loại không?", "có nhiều tham số cùng kiểu, tùy chọn không?", "có phải dịch vụ cần thay trong test không?".

</details>

<details>
<summary>🔑 Lời giải Bài 1–2</summary>

**Bài 1.**

```java
/** Một dãy ghế liên tiếp trong cùng một hàng, ví dụ {@code A1-A4}. */
record SeatRange(SeatCode first, SeatCode last) {

  SeatRange {
    Objects.requireNonNull(first, "first");
    Objects.requireNonNull(last, "last");
    if (first.row() != last.row()) {
      throw new InvalidInputException("Dãy ghế phải cùng một hàng: " + first + "-" + last);
    }
    if (first.number() > last.number()) {
      throw new InvalidInputException("Ghế đầu phải đứng trước ghế cuối: " + first + "-" + last);
    }
  }

  /**
   * Đọc dãy ghế từ chuỗi người dùng nhập: {@code A1-A4} hoặc một ghế {@code C5}.
   *
   * @throws InvalidInputException nếu sai định dạng
   */
  static SeatRange parse(String text) {
    if (text == null) {
      throw new InvalidInputException("Dãy ghế không được để trống");
    }
    String[] parts = text.split("-", -1);
    if (parts.length == 1) {
      SeatCode only = SeatCode.parse(parts[0]);
      return new SeatRange(only, only);
    }
    if (parts.length != 2) {
      throw new InvalidInputException("Dãy ghế '%s' sai định dạng, ví dụ: A1-A4".formatted(text));
    }
    return new SeatRange(SeatCode.parse(parts[0]), SeatCode.parse(parts[1]));
  }

  List<SeatCode> seats() {
    List<SeatCode> seats = new ArrayList<>();
    for (int n = first.number(); n <= last.number(); n++) {
      seats.add(new SeatCode(first.row(), n));
    }
    return seats;
  }
}
```

Câu hỏi thêm: gọi thẳng constructor với `A3`, `A1` vẫn ném `Ghế đầu phải đứng trước ghế cuối`, vì luật nằm ở compact constructor, cánh cổng mà **mọi** đường tạo phải đi qua (mục 3.3). `parse` chỉ lo cắt chuỗi và **tái dùng** `SeatCode.parse`, không viết lại regex mã ghế (DRY).

**Bài 2.**

```java
/** Test data builder: mặc định hợp lệ, test chỉ ghi phần khác biệt. */
final class EventSpecFixture {
  private String name = "Test Event";
  private Instant startsAt = Instant.parse("2027-03-01T13:00:00Z");
  private int rows = 5;
  private int cols = 10;

  private EventSpecFixture() {}

  static EventSpecFixture anEvent() {
    return new EventSpecFixture();
  }

  EventSpecFixture named(String name) {
    this.name = name;
    return this;
  }

  EventSpecFixture startingAt(Instant startsAt) {
    this.startsAt = startsAt;
    return this;
  }

  EventSpecFixture withRows(int rows) {
    this.rows = rows;
    return this;
  }

  EventSpecFixture withCols(int cols) {
    this.cols = cols;
    return this;
  }

  EventSpec build() {
    return EventSpec.builder(name, startsAt).rows(rows).cols(cols).build();
  }
}
```

Khác biệt với `EventSpec.Builder`: builder chính **không** có mặc định cho thông số bắt buộc (bắt người dùng phải nói), còn fixture có mặc định cho **mọi thứ** (vì test muốn "một sự kiện hợp lệ bất kỳ"). Fixture nằm trong `src/test`, không bao giờ trong code chạy thật.

</details>

<details>
<summary>🔑 Lời giải Bài 3–5</summary>

**Bài 3.** Kết quả lazy dao động (trên máy mình: 8, 8, 8, 8, 1, 6). Có lần ra 1 không có nghĩa là code đúng: race condition chỉ xuất hiện khi các luồng **tình cờ** xen kẽ đúng kiểu. Bản holder luôn ra 1 vì khóa khởi tạo class của JVM (mục 8.2). Bài học: **một lần chạy xanh không chứng minh code đa luồng đúng**; phải lập luận được vì sao nó đúng.

**Bài 4.** Kế hoạch (mỗi bước một commit, build và test xanh):

1. Với một class dùng `Config`, thêm constructor nhận `Config`. Constructor cũ (không tham số) gọi constructor mới với `Config.getInstance()`. Hành vi không đổi.
2. Lặp lại cho từng class trong 40 chỗ, bắt đầu từ những class dễ nhất (lá của đồ thị phụ thuộc).
3. Ở composition root, tạo `Config` một lần và truyền vào constructor mới. Test truyền `Config` riêng của chúng.
4. Khi không còn ai gọi constructor không tham số: xóa chúng.
5. Khi không còn ai gọi `Config.getInstance()`: xóa nó và trường `static`.

Kỹ thuật "constructor cũ gọi constructor mới với giá trị mặc định" cho phép refactor dần mà không phải sửa 40 chỗ trong một commit. (*Working Effectively with Legacy Code* của Michael Feathers mô tả nhiều kỹ thuật cùng họ.)

**Bài 5.**
- (a) **Static factory**: `CustomerId.parse(text)` (hoặc `of`), luật "không rỗng" vẫn ở compact constructor.
- (b) **Tạo ở composition root**, inject qua constructor ([G3.02](02-dependency-injection.md)).
- (c) **Factory**: chọn loại theo chuỗi, giống `PricingPolicies.parse`. Đặt ở tầng `cli`.
- (d) **Test data builder**: `aBooking().withStatus(CANCELLED).build()`.
- (e) **Constructor**: một tham số, rõ ràng. Không cần gì thêm.
- (f) **Builder**: nhiều tiêu chí tùy chọn, nhiều cái cùng kiểu (hai mức giá, hai ngày).

</details>

---

## 11. Áp dụng vào TicketHub

Bài này không gắn với một story riêng, nhưng các quyết định dưới đây sẽ xuất hiện ở SEAT-01, DOM-04 và trong test của mọi story. Mỗi quyết định có phương án thay thế; bạn tự chọn và ghi lý do vào PR.

### 11.1. Quyết định 1: value object mới đi theo khuôn của `SeatCode` và `Money`

`EventId`, `HoldId`, `BookingId`, `CustomerId` ([class diagram](../../architecture/class-diagram-m0.md), quyết định 3.5):

- `record` với compact constructor kiểm tra (không null, không rỗng...).
- Thêm `parse`/`of` **chỉ khi** có đầu vào cần dịch (chuỗi người dùng gõ). Không thêm "cho đủ bộ".
- **Không** viết `HoldId.random()` gọi `UUID.randomUUID()` bên trong: đó là phụ thuộc giấu ([G3.02](02-dependency-injection.md), mục 5.4). Sinh mã là việc của một dịch vụ được inject (hoặc bộ đếm trong `Event`).

### 11.2. Quyết định 2: tạo `Event` ở SEAT-01 thế nào?

Lệnh: `event create --name "Rock Night" --date 2027-03-01 --rows 10 --cols 20`.

| Phương án | Ưu | Nhược |
|---|---|---|
| Constructor `Event(EventId, String, Instant, int, int)` | Đơn giản nhất | Hai `int` cạnh nhau dễ đảo; khi thêm `PricingPolicy`, `Venue` thì dài thêm |
| Static factory `Event.create(EventId, EventSpec)` + record `EventSpec` | Gom thông số thành một giá trị có tên, kiểm tra một chỗ; CLI dựng `EventSpec` từ tùy chọn | Thêm một kiểu |
| Builder ngay trên `Event` | Đọc rõ | `Event` là entity có trạng thái; builder dễ bị dùng để "dựng lại" một sự kiện đang bán dở, bỏ qua luật |

Gợi ý: phương án 2, và **chưa cần** builder trong code chạy thật cho tới khi số thông số tùy chọn thật sự tăng (DOM-04 thêm chính sách giá, nhiều khu). Builder và `EventSpecFixture` thì nên có ngay **trong test**.

### 11.3. Quyết định 3: chính sách giá được dựng ở đâu? (DOM-04)

- Factory `PricingPolicies.parse` nằm ở tầng **`cli`**: nó hiểu cú pháp dòng lệnh.
- Domain nhận một `PricingPolicy` đã dựng xong; không biết chuỗi `"early-bird"` là gì.
- Phương án thay thế: picocli có cơ chế **type converter** (tự chuyển chuỗi tùy chọn thành kiểu của bạn). Có thể đăng ký `PricingPolicies::parse` làm converter cho tùy chọn `--pricing`. Đọc tài liệu picocli phần type conversion nếu muốn dùng; cả hai cách đều giữ được ranh giới.

### 11.4. Quyết định 4: không có Singleton

`Clock`, `EventRepository`, bộ sinh mã: tạo **một lần** ở `TicketHubApp`, inject vào nơi cần. Thêm vào checklist tự review: "không có `getInstance()`, không có trường `static` có thể đổi được".

### 11.5. Test cần viết

| # | Kiểm tra |
|---|---|
| 1 | Mỗi static factory mới (`parse`, `of`): đầu vào hợp lệ có khoảng trắng/chữ thường; mỗi loại đầu vào sai cho đúng `InvalidInputException` |
| 2 | Gọi **thẳng constructor** với dữ liệu sai cũng bị chặn (bảo vệ "cánh cổng duy nhất") |
| 3 | `PricingPolicies.parse`: mỗi loại chính sách; chuỗi sai từng phần (thiếu phần, phần trăm không phải số, ngoài 0–100, thời điểm sai) |
| 4 | Biên của `EventSpec`: 1 và 26 hàng hợp lệ, 0 và 27 không; tương tự cho cột 1/99 và 0/100 |
| 5 | Test dùng `EventSpecFixture` chỉ ghi ra thông số mà test đó quan tâm |

---

## 12. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Kiểm tra hợp lệ **chỉ** trong static factory hoặc `build()` | Constructor của record luôn `public`; gọi thẳng `new` thì lọt qua | Luật ở compact constructor; factory/builder chỉ tiện lợi |
| So sánh `Integer` bằng `==` | Đúng với −128..127 (cache), sai với số lớn hơn | `equals` hoặc so `int` |
| Factory bọc `new` mà không có logic gì | Thêm tên, không thêm giá trị (YAGNI) | Dùng constructor |
| Factory đọc chuỗi CLI đặt trong `domain` | Domain dính cú pháp giao diện | Đặt ở tầng `cli`, domain nhận đối tượng đã dựng |
| Builder cho record 2–3 trường | Thêm 30 dòng không giảm rủi ro nào | Constructor hoặc static factory |
| Builder có mặc định cho thông số **bắt buộc** | Quên đặt thì vẫn "chạy", ra đối tượng sai | Thông số bắt buộc nằm trong `builder(...)` |
| Singleton lazy không đồng bộ | Nhiều luồng tạo nhiều đối tượng (mục 6.2) | Holder, enum, hoặc tốt hơn: không dùng Singleton |
| Double-checked locking thiếu `volatile` | Luồng khác thấy đối tượng chưa khởi tạo xong | Có `volatile`, hoặc dùng holder |
| `getInstance()` để "tiện gọi khắp nơi" | Phụ thuộc giấu, test bẩn, không thay được | Tạo một lần ở composition root, inject |
| `clone()` để sao chép | Khó đúng (*Effective Java*, mục 13) | Copy constructor, wither |

---

## 13. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Static factory method có lợi gì so với constructor? Có nhược điểm gì?</summary>

Lợi: có tên nói ý định (`Money.vnd`, `SeatCode.parse`); có thể trả đối tượng đã có (`Integer.valueOf` cache −128..127, `Boolean.valueOf`); có thể trả kiểu con, kể cả kiểu không public (`List.of` trả `ImmutableCollections$List12`/`ListN`; `EnumSet` chọn `RegularEnumSet`/`JumboEnumSet` theo kích thước enum); có thể dịch đầu vào và lỗi. Nhược: khó tìm hơn trong tài liệu; class không có constructor public/protected thì không kế thừa được. Với record, luật kiểm tra vẫn phải ở constructor vì constructor chính của record không thể hẹp hơn record.

</details>

<details>
<summary><b>Q2.</b> Khi nào dùng Builder? Builder khác JavaBeans setter thế nào?</summary>

Khi đối tượng có nhiều tham số, nhất là nhiều tham số cùng kiểu hoặc tùy chọn (tránh telescoping constructor và đảo nhầm tham số). JavaBeans: đối tượng tạo rỗng rồi set dần, nên đổi được và có lúc ở trạng thái chưa đầy đủ. Builder: builder đổi được nhưng sống ngắn; `build()` tạo một đối tượng **bất biến** và đã kiểm tra. Hay gặp nhất trong test (test data builder) và trong API thư viện (`HttpRequest.newBuilder()`).

</details>

<details>
<summary><b>Q3.</b> Viết Singleton an toàn đa luồng trong Java.</summary>

Ba cách đúng: (1) eager `private static final INSTANCE = new X()`; (2) holder idiom: class lồng `Holder` chứa `INSTANCE`, được khởi tạo lười khi `getInstance()` chạm vào, an toàn nhờ khóa khởi tạo class của JVM; (3) enum một phần tử, được *Effective Java* khuyến nghị, chống cả reflection và serialization. Double-checked locking chỉ đúng khi trường là `volatile`. Nên nói thêm: trong code ứng dụng, tôi tránh Singleton toàn cục và tạo một đối tượng ở composition root rồi inject, như Spring làm với scope singleton.

</details>

<details>
<summary><b>Q4.</b> Vì sao Singleton bị coi là anti-pattern?</summary>

Vì nó gộp hai việc: "chỉ một đối tượng" (thường ổn) và "truy cập toàn cục" (gây hại). Truy cập toàn cục làm phụ thuộc bị giấu, tạo trạng thái chung khiến test phụ thuộc thứ tự chạy, không thay được bằng đồ giả, và có rủi ro đa luồng. Cách thay: tạo đúng một đối tượng ở composition root và inject. Singleton bất biến, không có I/O (hằng số, comparator) thì không có các vấn đề này.

</details>

<details>
<summary><b>Q5.</b> Factory Method khác Abstract Factory thế nào?</summary>

Factory Method: một method (thường trừu tượng hoặc có thể ghi đè) trả về sản phẩm, mỗi class con quyết định tạo loại cụ thể nào; ví dụ `Iterable.iterator()`: `ArrayList` trả `ArrayList$Itr`, `HashSet` trả iterator của `HashMap`. Abstract Factory: một đối tượng có **nhiều** method tạo, tạo ra cả một **họ** sản phẩm đi cùng nhau, để không trộn họ (bộ giao diện theo hệ điều hành, bộ repository cùng một kiểu lưu trữ). Còn "simple factory" (một method `static` chọn loại theo tham số) không phải pattern GoF nhưng rất hay dùng.

</details>

---

## 14. Ôn tập

### 14.1. Tóm tắt (đọc lại sau 1 ngày)

- `new` luôn tạo đối tượng mới của đúng class, theo thứ tự tham số. Khi điều đó gây đau, dùng pattern khởi tạo.
- **Static factory:** có tên, cache được, trả kiểu con được, dịch đầu vào và lỗi. Với record, **luật vẫn ở compact constructor**, vì constructor không giấu được.
- **Factory:** gom logic "chọn loại nào" về một chỗ, thường ở ranh giới đọc cấu hình (tầng `cli`).
- **Builder:** nhiều tham số cùng kiểu/tùy chọn; bắt buộc trong `builder(...)`, tùy chọn có mặc định; kết quả bất biến. **Test data builder** đáng giá nhất ở M0.
- **Singleton:** holder hoặc enum nếu phải dùng; nhưng gần như luôn thay bằng **một đối tượng tạo ở composition root rồi inject**.
- Prototype trong Java hiện đại: copy constructor, wither.

### 14.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Vì sao không giấu được constructor của `public record`? | Constructor chính phải có phạm vi truy cập ít nhất bằng record |
| `Integer.valueOf(128) == Integer.valueOf(128)`? | `false`; cache mặc định chỉ −128..127 |
| `List.of(1, 2)` thuộc class nào? | `java.util.ImmutableCollections$List12` (kiểu con, nhờ static factory) |
| Telescoping constructor là gì? | Nhiều constructor lồng nhau thêm dần tham số; dễ đảo nhầm, khó đọc |
| Kiểm tra hợp lệ của Builder đặt ở đâu khi kết quả là record? | Compact constructor của record |
| Ví dụ Factory Method trong JDK? | `Iterable.iterator()` |
| Vì sao lazy singleton không đồng bộ sai? | Check-then-act: nhiều luồng cùng thấy `null` |
| Vì sao holder idiom an toàn? | Class lồng chỉ khởi tạo khi chạm vào lần đầu; JVM khóa việc khởi tạo class |
| Thay Singleton bằng gì? | Tạo một lần ở composition root, inject |

### 14.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người không học lập trình: **"Vì sao trong phần mềm bán vé, mã ghế 'a12' người dùng gõ và mã ghế tạo ra từ chương trình đều chắc chắn hợp lệ, dù có nhiều cách tạo khác nhau?"** Nếu bạn nói được ý "nhiều cửa vào, nhưng tất cả đều đi qua một trạm kiểm soát", là bạn đã hiểu vai trò của static factory và constructor.

### 14.4. Luyện thêm

- Đọc mã nguồn `java.util.List.of` và `java.util.ImmutableCollections` trong JDK: xem cách static factory chọn `List12` hay `ListN` theo số phần tử.
- Đọc mã nguồn `java.net.http.HttpRequest.Builder` (một interface) và tìm class cài đặt nó trong JDK.
- Chạy `javap -c` trên một class nhỏ có `new SeatCode('A', 1)` để tự thấy ba lệnh `new`, `dup`, `invokespecial` ở mục 8.1.

## Đọc thêm

- Erich Gamma, Richard Helm, Ralph Johnson, John Vlissides, *Design Patterns: Elements of Reusable Object-Oriented Software* (1994): chương về creational patterns.
- Joshua Bloch, *Effective Java* (bản 3): mục 1 (static factory), mục 2 (builder), mục 3 (singleton bằng enum hoặc constructor private), mục 13 (`clone`).
- Steve Freeman và Nat Pryce, *Growing Object-Oriented Software, Guided by Tests*: phần về test data builder.
- Michael Feathers, *Working Effectively with Legacy Code*: các kỹ thuật gỡ phụ thuộc như singleton toàn cục.
- *The Java Language Specification*, mục 8.10.4 (constructor của record) và mục 12.4 (khởi tạo class và interface).
- refactoring.guru, mục "Creational Patterns": hình minh họa dễ hiểu cho từng pattern.
