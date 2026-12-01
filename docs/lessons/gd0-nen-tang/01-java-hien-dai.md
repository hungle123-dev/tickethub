# G0.01 — Java hiện đại cho project

> Mức: 🟢 · Đọc trong: 45 phút · Học trước: DOM-05 · Roadmap: GĐ0 "Chọn 1 ngôn ngữ chính và học sâu"

## Vì sao cần?

Java là ngôn ngữ chính của TicketHub. Bài này **không** dạy Java từ số 0 (biến, vòng lặp, if/else), mà tập trung vào những phần **Java hiện đại (17–25)** project đang dùng và những thứ người mới hay hiểu sai.

> Nếu chưa vững Java cơ bản, học trước một khóa nhập môn (ví dụ *dev.java/learn* của Oracle, phần "Getting Started" và "Language Basics").

## 1. Class, object, và "chỗ nằm" trong bộ nhớ

```java
Seat a = new Seat(SeatCode.parse("A1"));
Seat b = a;          // b KHÔNG phải bản sao, b trỏ tới CÙNG đối tượng với a
b.hold();
a.status();          // HELD, vì a và b là một
```

- **Biến kiểu object** chứa **tham chiếu** (địa chỉ), không chứa bản thân đối tượng.
- `==` so sánh **tham chiếu** (có phải cùng một đối tượng không); `equals()` so sánh **nội dung** (nếu class định nghĩa).
- Kiểu nguyên thủy (`int`, `char`, `boolean`, `long`, `double`) chứa **giá trị** trực tiếp.

```java
String s1 = new String("A1");
String s2 = new String("A1");
s1 == s2;        // false: hai đối tượng khác nhau
s1.equals(s2);   // true: cùng nội dung
```

👉 **Quy tắc:** so sánh object luôn dùng `equals`, trừ khi bạn thật sự muốn hỏi "có phải cùng một đối tượng không".

## 2. `record`: class chỉ để chứa dữ liệu

Trước Java 16, muốn một class chứa `row` và `number` phải viết constructor, getter, `equals`, `hashCode`, `toString` (khoảng 40 dòng). Với `record`:

```java
public record SeatCode(char row, int number) { }
```

Java tự sinh:
- các trường `private final` (không sửa được sau khi tạo)
- constructor nhận đủ tham số
- method truy cập `row()`, `number()` (không có chữ `get`)
- `equals`/`hashCode` so sánh theo **giá trị** các trường
- `toString()` dạng `SeatCode[row=A, number=1]`

**Compact constructor**: kiểm tra dữ liệu mà không phải viết lại phép gán:

```java
public record SeatCode(char row, int number) {
  public SeatCode {                       // không có dấu ()
    if (number < 1) throw new InvalidInputException("...");
  }                                       // Java tự gán this.row = row ... sau khối này
}
```

Có thể **chuẩn hóa** tham số trước khi gán, như `Money` làm: `amount = normalize(amount, currency);`.

**Khi nào KHÔNG dùng record:** khi đối tượng cần **thay đổi trạng thái** (như `Seat`) hoặc khi hai đối tượng cùng dữ liệu vẫn phải coi là khác nhau. Xem [G0.03](03-value-object-entity.md).

## 3. `enum`: tập giá trị cố định

```java
public enum SeatStatus { AVAILABLE, HELD, BOOKED }
```

- Mỗi giá trị là **một đối tượng duy nhất** → so sánh bằng `==` là an toàn.
- `enum` có thể có trường, constructor, method (xem `Action` trong `SeatTransitionTest`).
- `SeatStatus.values()` trả về mảng mọi giá trị; `SeatStatus.valueOf("HELD")` đổi chuỗi thành enum.

## 4. `switch` hiện đại

```java
String symbol = switch (seat.status()) {
  case AVAILABLE -> ".";
  case HELD -> "H";
  case BOOKED -> "X";
};
```

- Dùng `->`: không cần `break`, không bị "rơi" sang case dưới.
- `switch` là **biểu thức** (trả về giá trị).
- Với enum, nếu bạn thêm giá trị mới mà quên xử lý, **trình biên dịch báo lỗi** (vì switch phải phủ hết mọi trường hợp). Đây là một dạng an toàn rất đáng giá.

## 5. `interface`: hợp đồng

```java
public interface EventRepository {
  Optional<Event> findById(EventId id);
  void save(Event event);
}
```

Interface nói **"làm được gì"**, không nói **"làm thế nào"**. Class cài đặt (`implements`) quyết định cách làm. Đây là nền tảng của đa hình ([G0.02](02-oop.md)) và dependency inversion ([G3.02](../gd3-thiet-ke/02-dependency-injection.md)).

`sealed interface` giới hạn những class nào được cài đặt:

```java
public sealed interface HoldResult permits Held, Rejected { }
record Held(HoldId id) implements HoldResult { }
record Rejected(String reason) implements HoldResult { }
```

## 6. Generics: kiểu dữ liệu có tham số

```java
List<SeatCode> codes = new ArrayList<>();   // danh sách CHỈ chứa SeatCode
Map<EventId, Event> events = new HashMap<>();
```

Nhờ generics, trình biên dịch chặn được `codes.add("A1")` (thêm chuỗi vào danh sách mã ghế). Không có generics, lỗi này chỉ lộ ra lúc chạy.

## 7. Collections: chọn đúng "hộp đựng"

| Cần | Dùng | Ghi chú |
|---|---|---|
| Danh sách có thứ tự, truy cập theo vị trí | `ArrayList` | [G0.05](05-mang-danh-sach.md) |
| Tra cứu theo khóa | `HashMap` | [G0.07](07-hash-map-set.md) |
| Tập không trùng | `HashSet` | [G0.07](07-hash-map-set.md) |
| Hàng đợi / ngăn xếp | `ArrayDeque` | [G0.06](06-stack-queue.md) |
| Luôn lấy phần tử nhỏ nhất | `PriorityQueue` | [G0.09](09-heap.md) |
| Map có thứ tự theo khóa | `TreeMap` | [G0.08](08-cay-bst.md) |

**Collection bất biến:** `List.of(...)`, `Set.of(...)`, `Map.of(...)` tạo collection **không sửa được**. Gọi `add` sẽ ném lỗi. Dùng khi trả dữ liệu ra ngoài mà không muốn bên ngoài sửa.

```java
public List<Seat> seats() { return List.copyOf(seats); }   // trả bản sao không sửa được
```

## 8. `Optional`: "có thể không có"

```java
Optional<Event> found = repository.findById(id);
Event event = found.orElseThrow(() -> new EventNotFoundException(id));
```

- Dùng `Optional` làm **kiểu trả về** khi kết quả có thể không tồn tại, thay vì trả `null`.
- **Không** dùng `Optional` làm tham số hay trường của class.

## 9. Lambda và method reference

```java
codes.sort(Comparator.comparingInt(SeatCode::row));   // method reference
seats.stream().filter(Seat::isAvailable).count();      // đếm ghế trống
```

`Seat::isAvailable` là cách viết gọn của `seat -> seat.isAvailable()`.

## 10. Stream: xử lý dữ liệu theo dòng chảy

```java
List<SeatCode> available = seats.stream()
    .filter(Seat::isAvailable)     // giữ ghế trống
    .map(Seat::code)               // lấy mã ghế
    .sorted()                      // sắp xếp
    .toList();                     // gom thành danh sách
```

Stream đẹp cho phép biến đổi dữ liệu. Nhưng với thuật toán cần hiệu năng (sliding window, heap), vòng `for` thường rõ ràng hơn.

## 11. Exception: checked và unchecked

| | Checked (`Exception`) | Unchecked (`RuntimeException`) |
|---|---|---|
| Bắt buộc khai báo `throws` / bắt | Có | Không |
| Dùng cho | Lỗi môi trường có thể phục hồi (file không tồn tại) | Lỗi lập trình, lỗi nghiệp vụ |
| TicketHub | `IOException` khi đọc file JSON | `DomainException` và các lỗi nghiệp vụ |

TicketHub dùng **unchecked** cho lỗi nghiệp vụ để code gọn, và có một lớp gốc `DomainException` để tầng CLI bắt chung.

## Lỗi hay gặp

| Lỗi | Hậu quả | Sửa |
|---|---|---|
| So sánh chuỗi bằng `==` | Lúc đúng lúc sai, rất khó tìm | Dùng `equals` |
| Dùng `double` cho tiền | `0.1 + 0.2 = 0.30000000000000004` | Dùng `BigDecimal` |
| Trả về `null` | `NullPointerException` ở nơi khác | Trả `Optional` hoặc ném lỗi rõ ràng |
| Trả thẳng list nội bộ ra ngoài | Bên ngoài sửa được dữ liệu bên trong | Trả `List.copyOf(...)` |
| `catch (Exception e) {}` để trống | Lỗi bị "nuốt", chương trình chạy sai âm thầm | Bắt đúng loại lỗi, xử lý hoặc ném lại |

## Tóm tắt

- Biến object chứa **tham chiếu**; so sánh nội dung bằng `equals`.
- `record` cho dữ liệu bất biến; `enum` cho tập giá trị cố định; `switch ->` phủ hết trường hợp.
- `interface` là hợp đồng; generics giúp trình biên dịch bắt lỗi kiểu.
- Trả `Optional` thay cho `null`; trả collection bất biến ra ngoài.

## Bài tập

1. Đoạn sau in gì? Vì sao?
   ```java
   SeatCode a = SeatCode.parse("A1");
   SeatCode b = SeatCode.parse("a1");
   System.out.println(a == b);
   System.out.println(a.equals(b));
   ```
2. Viết một `switch` biểu thức đổi `SeatStatus` thành ký hiệu `.`, `H`, `X`. Nếu thêm `BLOCKED` vào enum mà quên sửa switch, chuyện gì xảy ra?
3. Vì sao method `findById` nên trả `Optional<Event>` mà không trả `Event` (có thể `null`)?
4. Viết bằng stream: từ `List<Seat> seats`, lấy danh sách **mã** các ghế đang `HELD`, sắp xếp tăng dần.

<details>
<summary>Xem đáp án</summary>

1. `false` rồi `true`. `parse` tạo hai đối tượng khác nhau (nên `==` là `false`), nhưng `record` so sánh theo giá trị nên `equals` là `true`.
2. ```java
   String s = switch (status) {
     case AVAILABLE -> ".";
     case HELD -> "H";
     case BOOKED -> "X";
   };
   ```
   Thêm `BLOCKED` mà quên xử lý: **lỗi biên dịch** vì switch biểu thức phải phủ hết các giá trị enum.
3. `Optional` bắt người gọi **phải xử lý** trường hợp không tìm thấy (`orElseThrow`, `orElse`...). Trả `null` thì dễ quên kiểm tra, gây `NullPointerException` ở chỗ khác.
4. ```java
   List<SeatCode> held = seats.stream()
       .filter(s -> s.status() == SeatStatus.HELD)
       .map(Seat::code)
       .sorted()
       .toList();
   ```

</details>

## Đọc thêm

- *Effective Java* (Joshua Bloch), bản 3: cuốn sách Java quan trọng nhất cho kỹ sư
- dev.java/learn: tài liệu chính thức của Oracle
- JEP 395 (Records), JEP 361 (Switch expressions), JEP 409 (Sealed classes)
