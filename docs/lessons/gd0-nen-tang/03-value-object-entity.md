# G0.03 — Value object, entity và tính bất biến

> Mức: 🟢 · Đọc trong: 30 phút · Học trước: đọc lại code DOM-02 · Roadmap: GĐ0 (OOP) và GĐ3 (DDD: entity, value object)

## Vì sao cần?

Khi mô hình hóa nghiệp vụ, câu hỏi đầu tiên cho mỗi khái niệm là: **"hai cái này khi nào là một?"** Trả lời sai câu này dẫn tới lỗi rất khó tìm: bán ghế ở sự kiện này làm ghế ở sự kiện kia "đã bán", hay tăng giá vé VIP làm giá vé thường tăng theo.

## 1. Hai loại đối tượng

**Câu hỏi mở đầu:** bạn có tờ 100.000đ, tôi có tờ 100.000đ. Đổi cho nhau, ai thiệt? → **Không ai.** Ta chỉ quan tâm **giá trị**.

Bạn có chiếc xe máy, tôi có chiếc **cùng hãng, cùng màu, cùng đời**. Đổi được không? → **Không.** Mỗi chiếc có biển số, lịch sử, chủ riêng.

| | **Value object** | **Entity** |
|---|---|---|
| Ví dụ đời thường | Tờ tiền, ngày tháng, địa chỉ, màu sắc | Chiếc xe, con người, tài khoản ngân hàng |
| Hai cái bằng nhau khi | **Giá trị** bằng nhau | Là **cùng một cái** (cùng danh tính) |
| Thay đổi theo thời gian? | **Không.** Muốn khác thì tạo cái mới | **Có.** Trạng thái đổi, danh tính giữ nguyên |
| Trong TicketHub | `Money`, `SeatCode`, các ID | `Seat`, `Event`, `Booking` |

## 2. Value object trong TicketHub

```java
public record Money(BigDecimal amount, Currency currency) { ... }
public record SeatCode(char row, int number) { ... }
```

```java
Money.vnd(100_000).equals(Money.vnd(100_000));     // true
SeatCode.parse("a1").equals(new SeatCode('A', 1)); // true
```

Đặc điểm:
- So sánh theo giá trị → `record` tự sinh `equals`/`hashCode` đúng như vậy.
- Không có danh tính riêng → dùng ở đâu cũng như nhau.
- **Bất biến** → xem phần 4.

## 3. Entity trong TicketHub

```java
public final class Seat {
  private final SeatCode code;   // không đổi
  private SeatStatus status;     // đổi theo thời gian
}
```

```java
Seat rockA1 = new Seat(SeatCode.parse("A1"));   // ghế A1 của "Rock Night"
Seat jazzA1 = new Seat(SeatCode.parse("A1"));   // ghế A1 của "Jazz Day"
rockA1.equals(jazzA1);                          // false: hai ghế khác nhau
```

Vì sao `Seat` **không** ghi đè `equals`? Vì nếu so theo mã ghế, hai ghế của hai sự kiện sẽ "bằng nhau". Khi bỏ vào một `Set`, một ghế sẽ biến mất. Entity dùng **danh tính đối tượng** (hoặc một ID riêng, như `EventId` cho `Event`).

## 4. Bất biến (immutability)

### Chuyện gì xảy ra nếu value object sửa được?

```java
Money giaThuong = Money.vnd(500_000);
Money giaVip = giaThuong;            // hai biến, MỘT đối tượng (xem G0.01 phần 1)
giaVip.setAmount(1_000_000);         // giả sử có setter
System.out.println(giaThuong);       // 1000000 VND: vé thường bị tăng giá theo!
```

Lỗi này gọi là **aliasing bug**: hai biến cùng trỏ một đối tượng, sửa qua biến này làm biến kia đổi theo.

### Cách TicketHub tránh

`Money` không có setter. Mọi phép tính trả về **đối tượng mới**:
```java
Money tong = giaThuong.plus(Money.vnd(50_000));   // giaThuong vẫn 500.000
```

### Lợi ích của bất biến

| Lợi ích | Giải thích |
|---|---|
| Không có aliasing bug | Chia sẻ thoải mái, không ai sửa được |
| An toàn đa luồng | Nhiều thread đọc cùng lúc không cần khóa ([G0.15](15-concurrency.md)) |
| Dùng làm khóa trong `HashMap` an toàn | `hashCode` không đổi sau khi bỏ vào map ([G0.07](07-hash-map-set.md)) |
| Dễ suy luận | Đã tạo ra thì giá trị đó mãi mãi |

## 5. Kiểm tra ngay khi tạo

```java
public SeatCode {
  if (row < 'A' || row > 'Z') throw new InvalidInputException(...);
  if (number < 1 || number > 99) throw new InvalidInputException(...);
}
```

Không thể tồn tại một `SeatCode` sai như `A0`. Ở mọi chỗ khác, cầm một `SeatCode` là **chắc chắn hợp lệ**, không phải kiểm tra lại.

Nguyên tắc: **"Make invalid states unrepresentable"**: thiết kế kiểu dữ liệu sao cho trạng thái sai **không thể biểu diễn**.

So sánh với cách dùng chuỗi:
```java
void hold(String seatCode)    // "A1"? "a1"? "1A"? "XYZ"? Mỗi nơi tự kiểm tra, dễ quên
void hold(SeatCode seatCode)  // chắc chắn hợp lệ
```

Kỹ thuật này gọi là **tránh "primitive obsession"**: đừng dùng `String`/`int` cho khái niệm nghiệp vụ.

## 6. ID cũng là value object

```java
public record EventId(String value) { }
public record BookingId(String value) { }

void cancel(BookingId id)   // không thể truyền nhầm EventId vào
```

Nếu dùng `String` cho mọi loại ID, `cancel(eventId)` vẫn biên dịch được và lỗi chỉ lộ ra lúc chạy.

## 7. Cách chọn: value object hay entity?

Hỏi lần lượt:
1. Nó có **thay đổi theo thời gian** mà vẫn là "nó" không? → Có: **entity**.
2. Hai cái **cùng dữ liệu** có cần phân biệt không? → Có: **entity**.
3. Còn lại → **value object**. Và nên **ưu tiên** value object: đơn giản hơn, an toàn hơn.

## Lỗi hay gặp

| Lỗi | Hậu quả |
|---|---|
| Value object có setter | Aliasing bug |
| Entity ghi đè `equals` theo vài trường dữ liệu | Hai entity khác nhau bị coi là một, mất phần tử trong `Set` |
| Dùng `String`/`int` cho mọi khái niệm | Kiểm tra lặp khắp nơi, truyền nhầm tham số |
| Kiểm tra dữ liệu ở nơi dùng thay vì nơi tạo | Quên kiểm tra ở một chỗ là có lỗi |

## Tóm tắt

- **Value object**: bằng nhau theo giá trị, bất biến (`Money`, `SeatCode`, ID). Java: `record`.
- **Entity**: có danh tính, thay đổi theo thời gian (`Seat`, `Event`, `Booking`).
- Bất biến tránh aliasing bug, an toàn đa luồng.
- Kiểm tra ngay trong constructor để đối tượng sai không bao giờ tồn tại.

## Bài tập

1. Trong hệ thống ngân hàng, **số tài khoản** và **tài khoản ngân hàng**: cái nào là value object, cái nào là entity? Vì sao?
2. Vì sao `Seat` không nên là `record`?
3. Đoạn sau in gì? Vì sao?
   ```java
   Money a = Money.vnd(100_000);
   Money b = a.plus(Money.vnd(20_000));
   System.out.println(a);
   ```
4. Nếu bỏ phần kiểm tra trong constructor của `SeatCode`, chuyện gì có thể xảy ra ở chỗ khác?
5. Cho `record Address(String street, String city)`. Đây là value object hay entity? Viết compact constructor bắt buộc cả hai trường không rỗng.

<details>
<summary>Xem đáp án</summary>

1. **Số tài khoản** là value object: chỉ là một giá trị định danh, hai số giống nhau là một. **Tài khoản** là entity: số dư thay đổi theo thời gian mà vẫn là tài khoản đó; hai tài khoản cùng số dư vẫn là hai tài khoản khác nhau.
2. `record` có trường `final` (không đổi được trạng thái) và `equals` theo giá trị (hai ghế cùng mã của hai sự kiện sẽ bị coi là bằng nhau). Cả hai đều sai với `Seat`.
3. `100000 VND`. `plus` không sửa `a`, mà trả đối tượng mới gán cho `b`.
4. Có thể tồn tại `SeatCode` như `A0` hay `@500`. Mọi nơi dùng `SeatCode` (sơ đồ ghế, tìm ghế) phải tự kiểm tra lại; quên một chỗ là lỗi (ví dụ truy cập mảng ngoài phạm vi).
5. Value object (hai địa chỉ giống hệt nhau là một).
   ```java
   public record Address(String street, String city) {
     public Address {
       if (street == null || street.isBlank() || city == null || city.isBlank()) {
         throw new InvalidInputException("Địa chỉ không được để trống");
       }
     }
   }
   ```

</details>

## Đọc thêm

- *Domain-Driven Design Distilled* (Vaughn Vernon), chương 5
- Martin Fowler: "ValueObject" (martinfowler.com/bliki/ValueObject.html)
- *Effective Java*, mục 17: "Minimize mutability"
