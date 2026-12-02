# G0.02 — Lập trình hướng đối tượng (OOP)

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (Sprint 2 cho DOM-05, Sprint 4 cho DOM-04) |
| **Thời lượng** | Đọc 75–90 phút · Luyện tập 1,5–2 giờ · Áp dụng DOM-04: 1 buổi |
| **Cần biết trước** | [G0.01 Java hiện đại](01-java-hien-dai.md): tham chiếu, `interface`, `record`, `sealed` |
| **Dùng cho** | **DOM-04** chính sách giá theo Strategy (chính) · DOM-05 tách tầng · đọc lại DOM-02, DOM-03 (`Seat` là ví dụ đóng gói) |
| **Roadmap** | GĐ0 — "OOP: đóng gói, kế thừa, đa hình, trừu tượng; composition over inheritance" |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** bốn trụ cột OOP bằng code thật của TicketHub, và nói được mỗi trụ cột chặn **loại bug nào**.
2. **Phát hiện** ba kiểu rò rỉ đóng gói (setter, getter trả đồ nội bộ, constructor giữ đồ của người gọi) trong một class cho trước.
3. **Dự đoán** method nào chạy khi có override, overload, trường trùng tên và static trùng tên, bằng cách phân biệt "trình biên dịch chọn gì" và "JVM chọn gì lúc chạy".
4. **Chứng minh bằng code chạy được** bốn cái bẫy của kế thừa: lớp cha mong manh, gọi method bị override trong constructor, vi phạm Liskov, bùng nổ tổ hợp.
5. **Refactor** một chuỗi `if/else` theo loại thành Strategy, dùng composition để `EarlyBirdPricing` bọc một chính sách khác.
6. **Chọn** giữa `final class`, `abstract class`, `interface`, `sealed`, `record`, `enum` cho một tình huống, và biện luận được lựa chọn.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Đóng gói ──► 3. Trừu tượng ──► 4. Kế thừa (bên trong: dispatch)
                                                          │
 8. Chọn từ khóa ◄── 7. Đa hình & Strategy ◄── 6. Composition ◄── 5. Bốn bẫy kế thừa
       │
       ▼
 9. OOP trong TicketHub ──► 10. Luyện tập ──► 11. Áp dụng DOM-04
                                                     │
              14. Ôn tập ◄── 13. Phỏng vấn ◄── 12. Sai lầm hay gặp
```

---

## 1. Bài toán: hai bug của một TicketHub "không OOP"

### 1.1. Tình huống

Tưởng tượng một bản TicketHub viết vội, mọi thứ là dữ liệu công khai và `if/else`:

```java
public class Seat {
  public String code;
  public String status;          // "AVAILABLE", "HELD", "BOOKED"
}

// Ở tầng CLI, lệnh "booking confirm":
seat.status = "BOOKED";          // quên kiểm tra ghế có đang HELD không

// Ở ba chỗ khác nhau (tính tiền, in hóa đơn, gửi email):
long price;
if (policy.equals("FIXED")) {
  price = zonePrice;
} else if (policy.equals("EARLY_BIRD")) {
  price = now.isBefore(deadline) ? zonePrice * 80 / 100 : zonePrice;
} else {
  throw new IllegalStateException(policy);
}
```

**Bug 1, ghế bán không qua giữ.** Một lệnh `confirm` gõ nhầm mã ghế chưa ai giữ. Code gán thẳng `"BOOKED"`, ghế bị bán mà không có lượt giữ, không có khách, không có tiền. Một nơi khác gõ `"Booked"` (sai hoa thường), ghế rơi vào trạng thái không khớp với bất kỳ nhánh `if` nào. Không có gì chặn những điều này, vì **ai cũng ghi được vào `status`**.

**Bug 2, ba con số tiền khác nhau.** Sprint sau thêm chính sách `STUDENT`. Bạn sửa chỗ tính tiền và chỗ in hóa đơn, quên chỗ gửi email. Khách được trừ 960.000đ, email báo 1.200.000đ. Mỗi chính sách mới phải tìm và sửa **mọi** chuỗi `if/else`; sót một chỗ là các con số lệch nhau.

### 1.2. OOP trả lời thế nào

| Bug | Gốc rễ | Công cụ OOP |
|---|---|---|
| Ghế đổi trạng thái tùy tiện | Dữ liệu và luật nằm tách nhau; ai cũng sửa được dữ liệu | **Đóng gói**: dữ liệu và luật ở chung một class, chỉ mở hành động hợp lệ (mục 2) |
| `if/else` theo loại rải nhiều nơi | Code gọi phải biết mọi loại chính sách | **Trừu tượng + đa hình**: code gọi chỉ biết một hợp đồng, mỗi loại tự biết cách tính (mục 3, 7) |
| Muốn dùng lại code | Chép dán, hoặc kế thừa bừa | **Kế thừa** khi thật sự "là một", còn lại **composition** (mục 4–6) |

Code thật của TicketHub đã làm đúng phần lớn những điều này. Bài này giải thích **vì sao** nó được viết như vậy.

---

## 2. Đóng gói (encapsulation)

### 2.1. Ví dụ đời thường: máy ATM

Bạn không mở két lấy tiền. Bạn bấm "Rút 500.000đ"; máy kiểm tra số dư, kiểm tra hạn mức, trừ tiền rồi mới nhả tiền. Két (dữ liệu) bị giấu đi, bạn chỉ có **nút bấm** (hành động). Và vì mọi lần rút đều đi qua cùng một quy trình kiểm tra, ngân hàng chắc chắn số dư không bao giờ âm.

### 2.2. Bất biến (invariant): thứ mà đóng gói bảo vệ

**Bất biến** của một class là điều **luôn đúng** với mọi đối tượng của class đó, từ lúc tạo xong tới lúc bị bỏ đi.

| Class | Bất biến |
|---|---|
| `Seat` | `code` khác null và không đổi; `status` chỉ đi theo 4 mũi tên của máy trạng thái (glossary mục 3) |
| `Money` | `amount ≥ 0`; số chữ số thập phân đúng với đơn vị tiền |
| `SeatCode` | Hàng trong `A–Z`, số trong `1–99` |

**Đóng gói** nghĩa là: dữ liệu `private`, và **chỉ code bên trong class** mới đổi được dữ liệu. Hệ quả quan trọng nhất: muốn kiểm tra bất biến có được giữ không, **chỉ cần đọc một file**. Không cần lục cả project xem ai đang gán `status`.

### 2.3. `Seat` đóng gói thế nào, từng bước

Code thật:

```java
public final class Seat {
  private final SeatCode code;
  private SeatStatus status;

  public Seat(SeatCode code) {
    if (code == null) {
      throw new InvalidInputException("Mã ghế không được để trống");
    }
    this.code = code;
    this.status = AVAILABLE;              // ghế mới LUÔN trống, không có cách tạo ghế BOOKED sẵn
  }

  public void confirm() {
    transition(HELD, BOOKED);
  }

  private void transition(SeatStatus expected, SeatStatus target) {
    if (status != expected) {
      throw new InvalidSeatTransitionException(code, status, target);
    }
    status = target;
  }
}
```

Mô phỏng lại bug 1 ở mục 1: gọi `confirm()` trên ghế đang trống.

| Bước | Lệnh | `status` | Ghi chú |
|---|---|---|---|
| 0 | `new Seat(A1)` | `AVAILABLE` | Constructor ép trạng thái ban đầu |
| 1 | `seat.confirm()` → `transition(HELD, BOOKED)` | `AVAILABLE` | Bắt đầu kiểm tra |
| 2 | `status != expected` → `AVAILABLE != HELD` → đúng | `AVAILABLE` | Vi phạm luật |
| 3 | `throw new InvalidSeatTransitionException(A1, AVAILABLE, BOOKED)` | `AVAILABLE` | **Ném lỗi trước khi gán**: trạng thái không đổi |

Thông điệp lỗi: `Ghế A1 không thể chuyển từ AVAILABLE sang BOOKED`. `SeatTransitionTest` kiểm tra đủ 12 ô (3 trạng thái × 4 hành động), kể cả điều "lỗi không làm đổi trạng thái".

Để ý thêm ba chi tiết:

- `code` là `final`: đổi mã ghế không có ý nghĩa nghiệp vụ, nên trình biên dịch cấm luôn.
- `status` dùng `enum` chứ không dùng `String`: không thể có `"Booked"` sai chính tả.
- Không có `setStatus`. Các method công khai mang **tên nghiệp vụ**: `hold`, `confirm`, `release`, `cancel`.

### 2.4. "Tell, don't ask": bảo đối tượng làm, đừng hỏi rồi tự làm

```java
// ❌ Hỏi rồi tự làm: luật "chỉ ghế HELD mới confirm được" nằm ở CLI
if (seat.status() == HELD) {
  seat.setStatus(BOOKED);
}

// ✅ Bảo đối tượng làm: luật nằm trong Seat, dùng ở đâu cũng đúng
seat.confirm();
```

Cách đầu tiên chạy đúng **ở chỗ này**. Nhưng luật bị chép ra ngoài class, nên sẽ có chỗ thứ hai, thứ ba quên kiểm tra. Mẹo: thấy method `setXxx`, hãy hỏi "hành động nghiệp vụ nào làm trường này đổi?". Câu trả lời là tên method bạn nên viết.

### 2.5. Ba kiểu rò rỉ đóng gói

Một class có thể có mọi trường `private` mà vẫn bị phá từ bên ngoài. Xem bản nháp `SeatMap` này (đã chạy thử từng kiểu rò rỉ):

```java
final class SeatMapDraft {
  private final List<Seat> seats;

  SeatMapDraft(List<Seat> seats) { this.seats = seats; }    // rò rỉ 1
  List<Seat> seats() { return seats; }                       // rò rỉ 2
  long available() { return seats.stream().filter(Seat::isAvailable).count(); }
}
```

**Rò rỉ 1, constructor giữ đồ của người gọi.** Người gọi vẫn cầm tham chiếu tới cùng list:

```java
List<Seat> input = new ArrayList<>(List.of(seatA1, seatA2));
SeatMapDraft map = new SeatMapDraft(input);
input.clear();                     // người gọi dọn list của họ...
map.available();                   // 0  ← sơ đồ ghế mất sạch ghế
```

**Rò rỉ 2, getter trả đồ nội bộ.** `map.seats().clear()` hay `map.seats().add(...)` sửa thẳng vào sơ đồ ghế.

**Rò rỉ 3, sao chép list chưa đủ.** Bạn sửa getter thành `return List.copyOf(seats);`. List mới không sửa được, nhưng **các phần tử bên trong vẫn là chính các `Seat` gốc**:

```java
List<Seat> copy = List.copyOf(map.seats());
copy.get(0).confirm();             // sửa ghế qua bản sao...
map.seats().get(0).status();       // BOOKED  ← ghế thật trong sơ đồ đã bị bán
```

```
map.seats ──► [ #1, #2 ]          copy ──► [ #1, #2 ]     (list khác nhau)
                 │   │                        │   │
                 ▼   ▼                        ▼   ▼
              Seat A1, Seat A2  ◄──── cùng hai đối tượng Seat
```

Đây là lý do [class diagram](../../architecture/class-diagram-m0.md) (mục 3.2) nói mọi thay đổi trạng thái ghế phải **đi qua `Event`**. Có vài cách bịt rò rỉ 3, mỗi cách có giá:

| Cách | Ưu | Nhược |
|---|---|---|
| Đổi các method `hold/confirm/...` của `Seat` thành package-private | Chỉ code trong `io.tickethub.domain` gọi được | Test ở package khác không gọi trực tiếp được; cả package vẫn tin nhau |
| Trả ra một bản "chỉ đọc", ví dụ `record SeatView(SeatCode code, SeatStatus status)` | Bên ngoài không có method nào để sửa | Tạo thêm đối tượng; phải giữ hai kiểu đồng bộ |
| Giữ nguyên, quy ước "chỉ `Event` được gọi" (như javadoc `Seat` hiện nay) | Đơn giản | Chỉ là quy ước, trình biên dịch không chặn |

Ở M0, code đang chọn cách thứ ba và ghi rõ trong javadoc. Khi làm `Event` và `SeatMap`, hãy cân nhắc lại.

### 2.6. `private` bảo vệ theo **class**, không theo **đối tượng**

```java
static final class Wallet {
  private long balance;
  Wallet(long b) { balance = b; }
  void stealFrom(Wallet other) { this.balance += other.balance; other.balance = 0; }   // biên dịch được!
}
// x có 10, y có 5; x.stealFrom(y) → x = 15, y = 0   (đã chạy)
```

Code trong `Wallet` đọc và sửa được trường `private` của **mọi** đối tượng `Wallet`. Đây chính là thứ cho phép `equals` của record đọc trường của đối tượng kia. Nhớ điều này khi viết method nhận một đối tượng cùng kiểu: bạn có toàn quyền, và phải tự giữ bất biến cho cả hai.

### 2.7. Repo ép đóng gói bằng công cụ

`config/checkstyle/checkstyle.xml` bật luật `VisibilityModifier` với `protectedAllowed=false`. Đã chạy thử Checkstyle 14.5.0 với cấu hình đó:

```
Variable 'holder' must be private and have accessor methods. [VisibilityModifier]     ← trường public
Variable 'pkgField' must be private and have accessor methods. [VisibilityModifier]   ← trường package-private
```

Hằng số `public static final` thì được phép. Nghĩa là trong TicketHub, **mọi trường instance phải `private`**, CI sẽ chặn nếu bạn quên.

**Bên trong:** `private` được trình biên dịch kiểm tra, và JVM kiểm tra lại khi chạy. Reflection (`setAccessible(true)`) vẫn có thể vượt qua trong nhiều trường hợp, nên `private` không phải là cơ chế bảo mật. Nó là **ranh giới thiết kế**: nói với đồng đội "đừng phụ thuộc vào cái này".

> ✅ **Tự kiểm tra 2:** `Money` không có setter và mọi trường `final`. Vậy `Money` có cần lo rò rỉ 2 (getter trả đồ nội bộ) không?
> <details><summary>Đáp án</summary>Không. <code>amount()</code> trả một <code>BigDecimal</code>, mà <code>BigDecimal</code> bất biến: mọi phép tính trả đối tượng mới. <code>currency()</code> trả <code>Currency</code>, cũng bất biến. Rò rỉ chỉ là vấn đề khi thứ được trả ra <b>sửa được</b>. Đó là một lý do nữa để ưu tiên các kiểu bất biến (G0.03).</details>

---

## 3. Trừu tượng (abstraction)

### 3.1. Ví dụ đời thường: ổ cắm điện

Cái quạt chỉ cần biết "ổ cắm cho ra điện 220V". Điện đến từ thủy điện, điện mặt trời hay máy phát, quạt không cần biết và không phải sửa khi nhà máy đổi. Ổ cắm là một **hợp đồng**: bên dùng và bên cung cấp chỉ cần thống nhất ở đó.

### 3.2. Trong code: chọn những gì được nói ra

```java
public interface PricingPolicy {
  Money priceOf(Seat seat, Instant at);
}
```

Người dùng `PricingPolicy` chỉ biết "đưa ghế và thời điểm, nhận giá". Giá cố định theo khu hay giảm giá mua sớm là chi tiết bị giấu đi. Trừu tượng **không** phải là "giấu càng nhiều càng tốt", mà là **chọn đúng mức chi tiết** cho người dùng:

| Hợp đồng | Đánh giá |
|---|---|
| `Money priceOf(Seat seat, Instant at)` | Nói bằng ngôn ngữ nghiệp vụ; người gọi không cần biết cách tính |
| `BigDecimal getDiscountPercentFromConfig(String key)` | **Rò rỉ trừu tượng**: người gọi phải biết có bảng cấu hình, có khóa, và tự nhân phần trăm |
| `Money calculate(Object... args)` | Quá trừu tượng: không ai biết phải truyền gì |

### 3.3. Các tầng trừu tượng trong TicketHub

```
cli          "booking confirm h-42"          ← nói chuyện với người dùng
  │
application  ConfirmBooking.execute(...)     ← điều phối một ca sử dụng
  │
domain       event.confirm(holdId, now)      ← luật nghiệp vụ
             seat.confirm()                  ← một ghế
```

Mỗi tầng chỉ dùng hợp đồng của tầng ngay dưới. CLI không gọi `seat.confirm()` trực tiếp. Đây là tinh thần của DOM-05, chi tiết ở [G3.07](../gd3-thiet-ke/07-kien-truc-phan-tang.md).

### 3.4. `interface` và `abstract class`

| | `interface` | `abstract class` |
|---|---|---|
| Có trường instance (trạng thái) | Không (chỉ hằng số `static final`) | Có |
| Có constructor | Không | Có (gọi qua `super(...)`) |
| Một class cài/kế thừa được bao nhiêu | **Nhiều** interface | **Một** class cha |
| Có code sẵn | Method `default` và `static` | Method thường |
| Ví dụ TicketHub | `PricingPolicy`, `EventRepository` | `DomainException` (giữ message qua constructor của `RuntimeException`) |

Vì một class cài được nhiều interface, có thể xảy ra "kim cương": hai interface cùng có method `default` trùng tên. Java không tự chọn; nó báo lỗi (đã thử):

```java
interface Printable { default String label() { return "printable"; } }
interface Named     { default String label() { return "named"; } }
final class Ticket implements Printable, Named { }
// error: types Printable and Named are incompatible; ...
```

Bạn phải tự ghi đè và chọn rõ, có thể gọi cả hai: `return Printable.super.label() + "+" + Named.super.label();` (chạy ra `printable+named`).

*Effective Java* mục 20 khuyên **ưu tiên interface hơn abstract class**: interface không chiếm "suất kế thừa duy nhất", và một class có sẵn có thể cài thêm interface bất cứ lúc nào.

---

## 4. Kế thừa (inheritance)

### 4.1. Ý tưởng và ví dụ thật

Lớp con nhận mọi thứ của lớp cha, rồi bổ sung hoặc thay đổi. TicketHub dùng kế thừa ở đúng một chỗ, và dùng hợp lý:

```java
public abstract class DomainException extends RuntimeException {
  protected DomainException(String message) { super(message); }
}

public final class SeatNotAvailableException extends DomainException {
  public SeatNotAvailableException(SeatCode seat, SeatStatus status) {
    super("Ghế %s không còn trống (trạng thái: %s)".formatted(seat, status));
    this.seat = seat;
    this.status = status;
  }
}
```

Mọi lỗi nghiệp vụ **là một** (is-a) `DomainException`, và lợi ích cụ thể là CLI bắt tất cả bằng một `catch (DomainException e)`.

Constructor của `DomainException` là `protected` và lớp là `abstract`: không ai `new DomainException(...)` được, chỉ lớp con mới gọi.

### 4.2. Thứ tự khởi tạo, từng bước

Khi chạy `new SeatNotAvailableException(A1, HELD)`:

```
1. JVM cấp bộ nhớ cho đối tượng, mọi trường = giá trị mặc định (null, 0, false)
2. Tính đối số "Ghế A1 không còn trống ..." (chưa đụng tới this nên được phép)
3. super(msg) → DomainException(msg)
     → super(msg) → RuntimeException(msg) → Exception(msg) → Throwable(msg)
        (Throwable lưu message, ghi lại stack trace)
4. Quay về SeatNotAvailableException: chạy các khởi tạo trường của lớp này (nếu có)
5. Chạy phần còn lại của thân constructor: this.seat = A1; this.status = HELD
```

Điểm cần nhớ: **constructor lớp cha chạy xong hoàn toàn trước khi lớp con kịp gán trường của mình**. Mục 5.2 cho thấy điều này gây bug thế nào.

### 4.3. Bên trong: ai quyết định method nào chạy?

Có hai quyết định, ở hai thời điểm khác nhau:

1. **Lúc biên dịch**, dựa trên **kiểu khai báo** của biến: chọn **chữ ký** method (tên + kiểu tham số). Đây là chỗ **overload** (nhiều method cùng tên, khác tham số) được giải quyết.
2. **Lúc chạy**, dựa trên **kiểu thật** của đối tượng: chọn **cài đặt** của chữ ký đó. Đây là **override** và **dynamic dispatch**. Mỗi class có một bảng method (thường gọi là vtable); lệnh `invokevirtual`/`invokeinterface` tra bảng của class thật để tìm cài đặt.

Chỉ **method instance không `static`, không `private`** mới được dispatch lúc chạy. Trường và method `static` thì không. Ví dụ (đã chạy):

```java
static class Notifier {
  String channel = "generic";
  static String kind() { return "Notifier.kind"; }
  String send(String msg) { return "[" + channel + "] " + msg; }
  String describe() { return "Notifier qua " + channel; }
}

static class SmsNotifier extends Notifier {
  String channel = "sms";                                    // trường TRÙNG TÊN, không phải ghi đè
  static String kind() { return "SmsNotifier.kind"; }        // static TRÙNG TÊN, không phải ghi đè
  @Override String send(String msg) { return "SMS: " + msg; }
}

static String route(Notifier n)    { return "route(Notifier)"; }
static String route(SmsNotifier n) { return "route(SmsNotifier)"; }

Notifier n = new SmsNotifier();
```

| Lời gọi | Kết quả thật | Vì sao |
|---|---|---|
| `n.send("Đã giữ A1")` | `SMS: Đã giữ A1` | Override: lúc chạy, kiểu thật là `SmsNotifier` |
| `n.channel` | `generic` | Trường **không** đa hình: chọn theo kiểu khai báo `Notifier` |
| `((SmsNotifier) n).channel` | `sms` | Kiểu khai báo giờ là `SmsNotifier` |
| `n.describe()` | `Notifier qua generic` | `describe` nằm ở `Notifier`, đọc trường `channel` **của `Notifier`** |
| `route(n)` | `route(Notifier)` | Overload chọn **lúc biên dịch** theo kiểu khai báo |
| `Notifier.kind()` | `Notifier.kind` | Static gắn với class, không đa hình |

Dòng `route(n)` là cái bẫy kinh điển (*Effective Java* mục 52): đối tượng thật là `SmsNotifier` nhưng overload `route(SmsNotifier)` **không** được chọn. Một ví dụ khác đã chạy: ba overload `classify(Collection)`, `classify(List)`, `classify(Set)`, gọi trên mảng `Collection<?>[]` chứa một `HashSet`, một `ArrayList`, một `values()` của `HashMap` in ra `Collection Collection Collection`.

**Quy tắc thực hành:** đừng đặt trường trùng tên ở lớp con; đừng overload với các kiểu có quan hệ cha–con nếu hai method làm việc khác nhau; luôn ghi `@Override` để trình biên dịch báo khi bạn tưởng là ghi đè mà thật ra là overload.

> ✅ **Tự kiểm tra 4:** bỏ `@Override` và viết nhầm `String send(Object msg)` trong `SmsNotifier`. `n.send("Hi")` in gì?
> <details><summary>Đáp án</summary><code>[generic] Hi</code>. <code>send(Object)</code> là một method <b>khác chữ ký</b> (overload), không ghi đè <code>send(String)</code>. Lúc biên dịch, với kiểu khai báo <code>Notifier</code>, chỉ có <code>send(String)</code>; lúc chạy, <code>SmsNotifier</code> không ghi đè nó, nên bản của <code>Notifier</code> chạy. Có <code>@Override</code> thì trình biên dịch đã báo lỗi ngay.</details>

---

## 5. Bốn cái bẫy của kế thừa

### 5.1. Bẫy 1: lớp cha mong manh (fragile base class)

Bạn muốn đếm số lần thêm phần tử vào một `HashSet` (ví dụ đếm số lượt thêm ghế vào giỏ). Kế thừa có vẻ tự nhiên:

```java
static class CountingSet<E> extends HashSet<E> {
  private int addCount = 0;

  @Override public boolean add(E e) { addCount++; return super.add(e); }

  @Override public boolean addAll(Collection<? extends E> c) {
    addCount += c.size();
    return super.addAll(c);
  }

  int addCount() { return addCount; }
}

CountingSet<String> s = new CountingSet<>();
s.addAll(List.of("A1", "A2", "A3"));
s.addCount();      // 6, không phải 3   (đã chạy)
```

Từng bước:

```
s.addAll([A1, A2, A3])            ← bản của CountingSet
  addCount += 3                   → addCount = 3
  super.addAll(...)               ← HashSet (JDK 21) không tự viết addAll, dùng bản của AbstractCollection
    for each e: add(e)            ← gọi add(...) qua dispatch → bản của CountingSet!
      add(A1): addCount++         → 4
      add(A2): addCount++         → 5
      add(A3): addCount++         → 6
```

Code của bạn đúng theo mọi thứ bạn **nhìn thấy**. Nó sai vì một **chi tiết cài đặt** của lớp cha (`addAll` gọi `add`), thứ không nằm trong hợp đồng mà bạn đọc. Nếu một bản JDK sau đổi cách cài, class của bạn đổi hành vi mà bạn không sửa dòng nào. Đây là ví dụ của *Effective Java* mục 18.

### 5.2. Bẫy 2: constructor gọi method bị override

```java
static class BaseReport {
  BaseReport() { System.out.println("BaseReport: " + describe()); }
  String describe() { return "base"; }
}

static final class EventReport extends BaseReport {
  private final String eventName;
  EventReport(String name) { super(); this.eventName = name; }
  @Override String describe() { return "event=" + eventName; }
}

new EventReport("Rock Night");     // in ra: BaseReport: event=null   (đã chạy)
```

Theo thứ tự ở mục 4.2: constructor của `BaseReport` chạy **trước** khi `eventName` được gán. Nó gọi `describe()`, dispatch tới bản của `EventReport`, đọc `eventName` lúc vẫn là `null`. Trường `final` mà vẫn bị đọc ra `null`. Quy tắc (*Effective Java* mục 19): **constructor không được gọi method có thể bị override**.

### 5.3. Bẫy 3: vi phạm nguyên lý thay thế Liskov (LSP)

**Liskov Substitution Principle** (Barbara Liskov): mọi chỗ dùng được lớp cha thì phải dùng được lớp con **mà không bị bất ngờ**. Cụ thể, lớp con không được:

- đòi hỏi **nhiều hơn** ở đầu vào (tiền điều kiện chặt hơn),
- hứa **ít hơn** ở đầu ra (hậu điều kiện lỏng hơn),
- phá bất biến của lớp cha.

Ví dụ trên `PricingPolicy` (hợp đồng: "trả giá không null, không âm, cùng đơn vị tiền với giá khu"):

| Lớp con | Vi phạm? | Vì sao |
|---|---|---|
| `EarlyBirdPricing`: trước hạn trả 80% giá, sau hạn trả giá đầy đủ | Không | Luôn trả một `Money` hợp lệ |
| `LateNightPricing`: ném exception nếu `at` sau 22:00 | **Có** | Đòi hỏi thêm ở đầu vào; người gọi tin vào hợp đồng sẽ bị bất ngờ |
| `FreeTicketPricing`: trả `null` thay cho 0đ | **Có** | Hứa ít hơn; `total.plus(price)` ném NPE ở chỗ khác. Đúng là trả `Money.zero(VND)` |
| `UsdPricing` dùng cho sự kiện bán bằng VND | **Có** | Phá giả định "cùng đơn vị"; cộng tổng tiền sẽ ném lỗi khác đơn vị |

Chính JDK cũng có chỗ lách: `List.of(...)` là một `List` nhưng `add` ném `UnsupportedOperationException`. Javadoc của `List` gọi `add` là "optional operation" để hợp thức hóa điều này, và đó là lý do bạn gặp bẫy 1 ở G0.01 mục 8.3.

### 5.4. Bẫy 4: bùng nổ tổ hợp

```java
class VipSeat extends Seat { ... }            // ghế VIP
class AccessibleSeat extends Seat { ... }     // ghế cho người khuyết tật
class VipAccessibleSeat extends ??? { ... }   // Java chỉ cho MỘT lớp cha
```

Với n đặc điểm bật/tắt độc lập, kế thừa cần tới 2ⁿ class để biểu diễn mọi tổ hợp: 3 đặc điểm (VIP, cho người khuyết tật, gần lối thoát) là 8 class. Thêm đặc điểm thứ tư là 16. Và một ghế không thể "đổi lớp" lúc chạy khi ban tổ chức chuyển nó từ Standard lên VIP.

---

## 6. Composition: ưu tiên "có một" hơn "là một"

### 6.1. Ví dụ đời thường: Lego và khuôn đúc

Kế thừa giống **đúc khuôn**: muốn một món mới hơi khác thì phải làm khuôn mới dựa trên khuôn cũ, và sửa khuôn gốc là mọi món đúc từ nó đổi theo. Composition giống **Lego**: ghép các khối có sẵn, muốn khác thì thay một khối.

### 6.2. Bài toán ghế VIP giải bằng composition

```java
enum SeatFeature { ACCESSIBLE, NEAR_EXIT, RECLINER }

final class Seat {
  private final SeatCode code;
  private final Zone zone;                       // CÓ MỘT khu (VIP, Standard...)
  private final Set<SeatFeature> features;       // CÓ các đặc điểm
  private SeatStatus status;
}
```

Mọi tổ hợp đều biểu diễn được mà **không thêm class nào**: `EnumSet.of(ACCESSIBLE, NEAR_EXIT)`. Chuyển ghế lên VIP chỉ là đổi `zone` (nếu nghiệp vụ cho phép). Đây cũng là hướng của [class diagram](../../architecture/class-diagram-m0.md): `Seat --> "1" Zone`.

### 6.3. Bọc và chuyển tiếp (forwarding) thay cho kế thừa

Sửa bẫy 1 bằng composition: thay vì **là một** `HashSet`, class **có một** `Set` và chuyển lời gọi cho nó.

```java
static final class ForwardingCountingSet<E> {
  private final Set<E> inner;                   // CÓ MỘT set, không LÀ MỘT set
  private int addCount = 0;

  ForwardingCountingSet(Set<E> inner) { this.inner = inner; }

  boolean add(E e) { addCount++; return inner.add(e); }

  boolean addAll(Collection<? extends E> c) { addCount += c.size(); return inner.addAll(c); }

  int addCount() { return addCount; }
}

// addAll(A1, A2, A3) → addCount = 3   (đã chạy)
```

Vì sao đúng? `inner.addAll` có gọi `inner.add` bên trong, nhưng đó là `add` **của `inner`**, không phải của class bọc. Chi tiết cài đặt của `HashSet` không còn ảnh hưởng tới bạn.

Giá phải trả:

- **Nhiều code hơn**: muốn class bọc là một `Set` đầy đủ thì phải chuyển tiếp từng method (*Effective Java* mục 18 dùng một lớp `ForwardingSet` viết một lần, dùng lại).
- **Hai đối tượng**: class bọc và `inner` khác danh tính. Nếu `inner` tự đưa tham chiếu `this` của nó cho ai đó (ví dụ đăng ký callback), lời gọi lại sẽ bỏ qua class bọc.

### 6.4. Khi nào kế thừa là đúng?

Dùng kế thừa khi **đủ cả ba**:

1. Quan hệ "**là một**" thật, và **ổn định** theo thời gian.
2. Lớp cha được **thiết kế để kế thừa**: có tài liệu về việc method nào gọi method nào, hoặc gần như không có code (`DomainException` chỉ có một constructor).
3. Cùng một người hoặc nhóm kiểm soát cả cha lẫn con (cùng package, cùng repo).

Kế thừa `HashSet` của JDK không thỏa điều 2 và 3. `DomainException` thỏa cả ba.

| Câu hỏi | Trả lời "có" | Gợi ý |
|---|---|---|
| X **là một** Y trong mọi ngữ cảnh, mãi mãi? | Lỗi nghiệp vụ là một `DomainException` | Kế thừa có thể hợp |
| X **có một** Y, hoặc **dùng** Y để làm việc? | Ghế có một khu; chính sách giá đầu sách dùng một chính sách gốc | Composition |
| Chỉ muốn dùng lại vài method của Y? | | Composition, đừng kế thừa chỉ để dùng lại code |

> ✅ **Tự kiểm tra 6:** "Booking **là một** danh sách vé, nên `Booking extends ArrayList<Ticket>`". Sai ở đâu?
> <details><summary>Đáp án</summary>Booking <b>có</b> các vé, không <b>là</b> một danh sách. Kế thừa <code>ArrayList</code> mở ra mọi method của list: ai cũng <code>clear()</code>, <code>add(...)</code> vé vào booking đã hủy được, phá bất biến "vé của booking đã hủy không còn hiệu lực" (glossary). Đúng là <code>Booking</code> có trường <code>private final List&lt;Ticket&gt; tickets</code> và chỉ mở hành động nghiệp vụ.</details>

---

## 7. Đa hình và Strategy: lời giải cho bug 2

### 7.1. Tình huống DOM-04

Rock Night bán vé khu VIP giá **1.500.000đ**. Ban tổ chức muốn: mua **trước 01/02/2027** được giảm **20%**. Sau này có thể thêm giá sinh viên, giá nhóm... [DOM-04](../../TicketHub-M0-Backlog.md#dom-04--chính-sách-giá-theo-khu-strategy--p1--3-sp) yêu cầu: interface `PricingPolicy` với ít nhất `FixedZonePricing` và `EarlyBirdPricing`; **thêm chính sách mới không phải sửa code cũ**; unit test cho từng chính sách.

### 7.2. Ý tưởng: mỗi chính sách là một đối tượng

**Đa hình** (polymorphism): cùng một lời gọi, mỗi đối tượng thực hiện theo cách riêng. **Strategy pattern**: đóng gói mỗi thuật toán (ở đây: mỗi cách tính giá) vào một class riêng, cùng cài một interface, để đổi thuật toán bằng cách đổi đối tượng.

Ví dụ đời thường: thu ngân không cần thuộc mọi chương trình khuyến mãi. Mỗi chương trình là một **phiếu hướng dẫn** riêng; thu ngân chỉ việc "áp phiếu đang dùng". Có chương trình mới thì in phiếu mới, không đào tạo lại thu ngân.

```java
public interface PricingPolicy {
  Money priceOf(Zone zone, Instant at);     // bản luyện tập: nhận Zone (xem quyết định 1 ở mục 11)
}

public final class FixedZonePricing implements PricingPolicy {
  @Override
  public Money priceOf(Zone zone, Instant at) {
    return zone.basePrice();
  }
}
```

Code gọi chỉ biết `PricingPolicy`:

```java
for (PricingPolicy p : List.of(fixed, earlyBird)) {
  System.out.println(p.getClass().getSimpleName() + " -> " + p.priceOf(vip, jan15));
}
// FixedZonePricing -> 1500000 VND
// EarlyBirdPricing -> 1200000 VND      (đã chạy)
```

Không có `if (type.equals(...))` nào. Cùng lời gọi `priceOf`, dispatch lúc chạy (mục 4.3) chọn cài đặt theo kiểu thật.

### 7.3. `EarlyBirdPricing` bọc một chính sách khác (composition)

Giảm giá mua sớm là "**lấy giá của chính sách gốc**, rồi giảm nếu còn sớm". Nó không cần biết giá gốc tính thế nào:

```
EarlyBirdPricing(base = FixedZonePricing, giảm 20%, hạn 2027-02-01T00:00Z)

priceOf(VIP, 2027-01-15)
  │
  ├─► base.priceOf(VIP, 2027-01-15) ──► FixedZonePricing ──► 1.500.000 VND
  │
  ├─► 2027-01-15 trước hạn? → có
  │
  └─► 1.500.000 × 0,80 = 1.200.000 VND
```

Phương án khác là `EarlyBirdPricing extends FixedZonePricing`. Cách đó chỉ giảm giá được trên giá cố định. Bọc bằng composition thì giảm được trên **bất kỳ** chính sách nào, kể cả một `StudentPricing` viết sau này: `new EarlyBirdPricing(new StudentPricing(...), 20, deadline)`. Kiểu "bọc một đối tượng cùng interface để thêm hành vi" còn gọi là **Decorator**, gặp lại ở [G3.04](../gd3-thiet-ke/04-pattern-structural.md).

### 7.4. Cái bẫy làm tròn của `Money`

Cách tính 80% tự nhiên nhất là nhân `BigDecimal` rồi tạo `Money`. Chạy thật với code `Money` của repo:

| Giá gốc | Phép nhân × 0.8 | `new Money(kết quả, VND)` |
|---|---|---|
| 150.000 | `120000.0` | Được: `120000 VND` (phần lẻ là 0 nên chuẩn hóa về 0 chữ số không mất gì) |
| **150.001** | `120000.8` | **`InvalidInputException`**: `Money` chuẩn hóa bằng `RoundingMode.UNNECESSARY`, từ chối mọi số phải làm tròn |
| 150.001, làm tròn trước bằng `setScale(0, HALF_UP)` | `120001` | Được: `120001 VND` |

Dòng thứ hai là bug kiểu "test xanh, production đỏ": test với giá tròn (1.500.000, 150.000) đều qua. Chỉ khi ban tổ chức đặt giá lẻ, lệnh xác nhận mới nổ.

Đây không phải lỗi của `Money`. `Money` **cố ý** không tự làm tròn, vì làm tròn lên hay xuống là **quyết định nghiệp vụ** (làm tròn xuống có lợi cho khách, làm tròn lên có lợi cho ban tổ chức). Chính sách giá phải làm tròn **rõ ràng**, và quy tắc làm tròn nên được ghi vào glossary.

### 7.5. "Không sửa code cũ" có thật không?

Nguyên lý **Open/Closed** ([G3.01](../gd3-thiet-ke/01-nguyen-ly.md)): mở để mở rộng, đóng để sửa đổi. Thêm `StudentPricing` là thêm một class mới; `FixedZonePricing`, `EarlyBirdPricing`, `Event` và mọi chỗ gọi `priceOf` không đổi.

Nói thật: **vẫn có một chỗ phải biết mọi loại chính sách**, đó là chỗ **tạo** đối tượng (đọc tùy chọn `--pricing early-bird` từ CLI rồi `new EarlyBirdPricing(...)`). Strategy không xóa `if/else`; nó **dồn** `if/else` về đúng một chỗ, thường là composition root (`TicketHubApp`) hoặc một factory. Từ ba chỗ phải sửa xuống còn một, và chỗ đó chỉ lo việc tạo, không lo việc tính.

### 7.6. Các phương án đã cân nhắc

| Phương án | Ưu | Nhược | Kết luận |
|---|---|---|---|
| `if/else` hoặc `switch` theo chuỗi loại | Nhanh để viết lần đầu | Bug 2 ở mục 1; mỗi loại mới sửa nhiều chỗ | Loại |
| `enum Pricing { FIXED { ... }, EARLY_BIRD { ... } }` mỗi hằng số một cách tính | Gọn, có danh sách đủ | Hằng số enum là duy nhất, không mang **tham số riêng** (20% hay 30%, hạn ngày nào) cho từng sự kiện | Loại |
| `sealed interface PricingPolicy permits ...` + `switch` | Trình biên dịch kiểm tra phủ hết | Thêm chính sách phải sửa `permits` và mọi `switch`: trái với yêu cầu "không sửa code cũ" của DOM-04 (xem bảng ở G0.01 mục 6.5) | Loại cho trường hợp này |
| Lambda: `PricingPolicy p = (zone, at) -> zone.basePrice();` | Một dòng; `PricingPolicy` có đúng một method nên là functional interface | Không có tên trong log, không `toString` có nghĩa, khó đọc khi có tham số | Dùng được trong test |
| **Interface + mỗi chính sách một class** | Mở rộng không sửa code cũ; mỗi class test riêng | Nhiều file hơn | **Chọn** |

---

## 8. Chọn từ khóa: `final`, `abstract`, `interface`, `sealed`, `record`, `enum`

| Dùng | Khi | Ví dụ TicketHub |
|---|---|---|
| `final class` | Mặc định cho mọi class cụ thể không thiết kế để kế thừa | `Seat`, các exception cụ thể, `TicketHubApp` |
| `abstract class` | Gốc của một họ "là một" thật, có trạng thái hoặc constructor chung | `DomainException` |
| `interface` | Hợp đồng mà nhiều cài đặt không liên quan nhau cùng tuân theo | `PricingPolicy`, `EventRepository` |
| `sealed interface` | Tập kiểu con **cố định, đã biết hết**, cần trình biên dịch kiểm tra phủ hết | Kết quả lệnh CLI ([G0.01](01-java-hien-dai.md)) |
| `record` | Dữ liệu bất biến, bằng nhau theo giá trị | `SeatCode`, `Money`, các ID |
| `enum` | Tập giá trị cố định, không mang dữ liệu khác nhau | `SeatStatus` |

Về `final`: *Effective Java* mục 19 khuyên "thiết kế và viết tài liệu cho kế thừa, nếu không thì cấm nó". Code của repo theo quy ước đó: class cụ thể đều `final`.

Một điều hay bị hiểu nhầm: luật Checkstyle `FinalClass` trong repo **không** bắt mọi class phải `final`. Đã chạy thử: nó chỉ báo lỗi class mà **mọi constructor đều `private`** (`Class OnlyPrivate should be declared as final`), vì class như vậy không ai kế thừa được nên khai báo `final` cho rõ. Class có constructor `public` mà không `final` vẫn qua Checkstyle. Việc đánh `final` cho mọi class cụ thể là **quy ước của nhóm**, bạn tự giữ và người review kiểm tra.

---

## 9. OOP trong TicketHub: bản đồ

| Khái niệm | Ở đâu trong TicketHub | Story |
|---|---|---|
| Đóng gói + bất biến | `Seat` (máy trạng thái, không setter), `Money` (không âm, chuẩn hóa) | DOM-02, DOM-03 |
| Kế thừa đúng chỗ | `DomainException` và các lỗi con | DOM-02 trở đi |
| Trừu tượng | `EventRepository` trong `application.port` | DOM-05 |
| Đa hình + Strategy | `PricingPolicy`, `FixedZonePricing`, `EarlyBirdPricing` trong `domain.pricing` | **DOM-04** |
| Composition | `Event` có `SeatMap`, `Hold`, `Waitlist`; `Seat` có `Zone`; `EarlyBirdPricing` có một `PricingPolicy` gốc | SEAT-01, DOM-04 |
| Composition root | `TicketHubApp`: nơi duy nhất `new` và nối các đối tượng (javadoc của class đã ghi) | DOM-05 |
| Command pattern (đối tượng hóa một hành động) | `Action` trong `SeatTransitionTest`; lệnh undo | SEAT-08 |

---

## 10. Luyện tập

Viết vào file nháp ngoài repo, chạy bằng `java TenFile.java`. Bài 3 và 4 cần class thật của TicketHub (cách biên dịch ở đầu [G0.01](01-java-hien-dai.md)). Mắc quá 20 phút thì mở gợi ý; vẫn kẹt mới mở lời giải; mở lời giải rồi thì xóa code, đợi 10 phút, viết lại.

| Bài | Việc | Ôn mục | Tự kiểm tra bằng |
|---|---|---|---|
| 1 | Chép `Notifier`/`SmsNotifier`/`route` ở mục 4.3, **che cột kết quả**, dự đoán 6 dòng rồi chạy | 4.3 | Bảng ở mục 4.3 |
| 2 | Chạy `CountingSet` (ra 6). Viết lại bằng composition | 5.1, 6.3 | `addAll(A1, A2, A3)` → 3; `add(A1)` thêm lần nữa → 4 |
| 3 | Sửa `SeatMapDraft` (mục 2.5) để bịt rò rỉ 1 và 2 | 2.5 | `input.clear()` sau khi tạo → `available()` vẫn 2; `map.seats().clear()` ném `UnsupportedOperationException` |
| 4 | Viết `PricingPolicy`, `FixedZonePricing`, `EarlyBirdPricing` (bản luyện tập nhận `Zone`) | 7 | Bảng dưới |
| 5 | Ba lớp con dưới đây, lớp nào vi phạm LSP? | 5.3 | Lời giải |

**Bài 4.** Dùng `record Zone(String name, Money basePrice) {}` và `Money` thật. Hạn giảm giá `2027-02-01T00:00:00Z`, giảm 20%, làm tròn `HALF_UP` về số chữ số thập phân của đơn vị tiền.

| Lời gọi | Kết quả mong đợi |
|---|---|
| `fixed.priceOf(vip /*1.500.000 VND*/, 2027-01-15)` | `1500000 VND` |
| `early.priceOf(vip, 2027-01-15)` | `1200000 VND` |
| `early.priceOf(vip, 2027-02-01T00:00:00Z)` (đúng lúc hết hạn) | `1500000 VND` |
| `early.priceOf(zone 150.001 VND, 2027-01-15)` | `120001 VND` (không ném lỗi) |
| `early.priceOf(zone 12.35 USD, 2027-01-15)` | `9.88 USD` |
| `new EarlyBirdPricing(fixed, 120, deadline)` | `InvalidInputException` |

**Bài 5.** Hợp đồng của `SeatRepository.findByCode(SeatCode)`: "trả `Optional.empty()` nếu không có, không bao giờ ném lỗi vì không tìm thấy".

- (a) `CachingSeatRepository`: tra cache trước, không có mới tra kho chính. Kết quả giống hệt.
- (b) `StrictSeatRepository`: không tìm thấy thì ném `SeatNotFoundException`.
- (c) `UppercaseOnlySeatRepository`: chỉ nhận mã có hàng từ `A` tới `J`, hàng khác thì ném `IllegalArgumentException`.

<details>
<summary>💡 Gợi ý</summary>

- **Bài 1:** hỏi hai câu cho mỗi dòng: "lúc biên dịch, kiểu khai báo là gì?" và "đây là method instance không static không? Nếu có, kiểu thật là gì?".
- **Bài 2:** class bọc giữ `private final Set<E> inner`. Mỗi method chỉ đếm rồi gọi `inner`.
- **Bài 3:** chép vào (constructor) và chép ra (getter). `List.copyOf` làm được cả hai.
- **Bài 4:** `BigDecimal.valueOf(100 - percentOff).movePointLeft(2)` cho hệ số 0.80. Số chữ số: `currency().getDefaultFractionDigits()`. "Trước hạn" là `at.isBefore(deadline)`.
- **Bài 5:** với mỗi lớp, hỏi: "code viết cho hợp đồng gốc có bị bất ngờ không?".

</details>

<details>
<summary>🔑 Lời giải bài 2, 3, 5</summary>

**Bài 2:** như `ForwardingCountingSet` ở mục 6.3. Kết quả `addAll` ba phần tử là 3, thêm `add` một lần là 4.

**Bài 3:**

```java
final class SeatMapDraft {
  private final List<Seat> seats;

  SeatMapDraft(List<Seat> seats) {
    this.seats = List.copyOf(seats);        // chép vào: người gọi sửa list của họ không ảnh hưởng
  }

  List<Seat> seats() {
    return seats;                           // đã là list không sửa được, trả thẳng an toàn
  }

  long available() {
    return seats.stream().filter(Seat::isAvailable).count();
  }
}
```

Rò rỉ 3 (sửa `Seat` qua phần tử) vẫn còn. Bịt nó là quyết định thiết kế ở mục 2.5, không phải chuyện sao chép list.

**Bài 5:**

- (a) **Không vi phạm**: hành vi nhìn từ ngoài giống hệt, chỉ nhanh hơn.
- (b) **Vi phạm**: hứa ít hơn (hậu điều kiện yếu hơn). Code viết `repo.findByCode(c).orElse(...)` sẽ nổ exception bất ngờ.
- (c) **Vi phạm**: đòi hỏi nhiều hơn ở đầu vào (tiền điều kiện chặt hơn). Mã `K1` hợp lệ theo `SeatCode` nhưng bị từ chối.

</details>

<details>
<summary>🔑 Lời giải bài 4 (đã chạy, khớp bảng)</summary>

```java
record Zone(String name, Money basePrice) {}

interface PricingPolicy {
  Money priceOf(Zone zone, Instant at);
}

static final class FixedZonePricing implements PricingPolicy {
  @Override
  public Money priceOf(Zone zone, Instant at) {
    return zone.basePrice();
  }
}

static final class EarlyBirdPricing implements PricingPolicy {
  private final PricingPolicy base;
  private final int percentOff;
  private final Instant deadline;

  EarlyBirdPricing(PricingPolicy base, int percentOff, Instant deadline) {
    if (percentOff < 0 || percentOff > 100) {
      throw new InvalidInputException("Phần trăm giảm phải từ 0 đến 100: " + percentOff);
    }
    this.base = Objects.requireNonNull(base);
    this.percentOff = percentOff;
    this.deadline = Objects.requireNonNull(deadline);
  }

  @Override
  public Money priceOf(Zone zone, Instant at) {
    Money full = base.priceOf(zone, at);
    if (!at.isBefore(deadline)) {
      return full;                                       // đúng lúc hết hạn: giá đầy đủ
    }
    BigDecimal factor = BigDecimal.valueOf(100 - percentOff).movePointLeft(2);   // 0.80
    int digits = full.currency().getDefaultFractionDigits();
    BigDecimal discounted = full.amount().multiply(factor).setScale(digits, RoundingMode.HALF_UP);
    return new Money(discounted, full.currency());
  }
}
```

Ghi chú:

- `Objects.requireNonNull` cho `base` và `deadline`: truyền `null` ở đây là lỗi lập trình, không phải lỗi người dùng (xem G0.01 mục 11.2). Phần trăm thì có thể đến từ dữ liệu ban tổ chức nhập, nên báo `InvalidInputException`.
- `HALF_UP` là lựa chọn nghiệp vụ cho bài tập; dự án thật phải hỏi và ghi lại.
- `getDefaultFractionDigits()` có thể trả −1 với vài mã tiền đặc biệt; `Money` đã xử lý bằng `Math.max(..., 0)`. Với VND và USD thì là 0 và 2.

</details>

---

## 11. Áp dụng vào TicketHub: DOM-04 (và một phần DOM-05)

Phần này đi qua **các quyết định thiết kế** cho DOM-04. Bạn tự code; lời giải tham khảo ở cuối.

### 11.1. Quyết định 1: chữ ký của `priceOf`

[Class diagram](../../architecture/class-diagram-m0.md) ghi `priceOf(Seat seat, Instant at) Money`. Nhưng `Seat` hiện tại chỉ có `code` và `status`, chưa có `zone`.

| Phương án | Ưu | Nhược |
|---|---|---|
| `priceOf(Seat seat, Instant at)`, thêm `Zone` vào `Seat` | Khớp sơ đồ; chính sách sau này đọc được thêm đặc điểm ghế (gần lối thoát...) | Chính sách nhận một entity sửa được, về lý thuyết gọi được `seat.hold()` |
| `priceOf(Zone zone, Instant at)` | Hẹp, chỉ nhận đúng thứ cần; `Zone` là value object, test dễ | Chính sách không phân biệt được hai ghế cùng khu |
| `priceOf(SeatCode code, Instant at)`, chính sách tự tra khu | | Chính sách phải biết bố cục địa điểm: sai trách nhiệm |

Chọn cách nào cũng được, miễn **sơ đồ và code khớp nhau**. Nếu chọn khác sơ đồ, sửa sơ đồ trong cùng PR và ghi lý do. (Bài luyện tập ở mục 10 dùng `Zone` cho gọn.)

### 11.2. Quyết định 2: ai giữ chính sách, tính giá lúc nào

- Sơ đồ có `Event --> "1" PricingPolicy`: mỗi sự kiện có **một** chính sách, truyền vào lúc tạo `Event`.
- Glossary: booking "có tổng tiền, tính **tại thời điểm xác nhận** theo chính sách giá". Vậy `at` chính là `now` của lệnh `confirm`, không phải lúc giữ ghế.
- Tổng tiền của booking: cộng giá từng ghế bằng `Money.plus`, bắt đầu từ `Money.zero(VND)`.

### 11.3. Quyết định 3: `EarlyBirdPricing` bọc chính sách gốc

Như mục 7.3: composition thay vì `extends FixedZonePricing`. Constructor nhận `(PricingPolicy base, int percentOff, Instant deadline)`.

### 11.4. Quyết định 4: biên và làm tròn

- "Giảm X% **trước** ngày Y": định nghĩa là `at.isBefore(deadline)`. Đúng lúc `deadline` thì **không** giảm. Định nghĩa ở **một** chỗ (giống `isExpired` ở [G0.09](09-heap.md) mục 11.3).
- Làm tròn: chọn một `RoundingMode` (ví dụ `HALF_UP`), làm tròn về `currency().getDefaultFractionDigits()` **trước khi** tạo `Money`. Ghi quy tắc vào glossary mục `Money`.
- Kiểm tra trong constructor: `0 ≤ percentOff ≤ 100`, `base` và `deadline` khác null. Chính sách sai không được phép tồn tại ([G0.03](03-value-object-entity.md)).

### 11.5. Quyết định 5: tạo chính sách ở đâu (liên quan DOM-05)

Lệnh CLI (ví dụ `event create ... --early-bird 20 --early-bird-until 2027-02-01`) được đọc ở tầng `cli`. Việc chọn và `new` chính sách nên nằm ở **một** chỗ (composition root hoặc một factory nhỏ). Domain chỉ thấy `PricingPolicy`. Package: `io.tickethub.domain.pricing` (đã có trong cấu trúc package của backlog).

### 11.6. Test case nên viết

| # | Given | When | Then |
|---|---|---|---|
| 1 | `FixedZonePricing`, khu VIP 1.500.000đ | `priceOf` lúc bất kỳ | 1.500.000đ |
| 2 | `EarlyBird(Fixed, 20%, hạn 2027-02-01T00:00Z)` | `priceOf(VIP, 2027-01-31T23:59:59Z)` | 1.200.000đ |
| 3 | Như trên | `priceOf(VIP, 2027-02-01T00:00Z)` | **Biên:** 1.500.000đ |
| 4 | Như trên, khu giá 150.001đ | `priceOf` trước hạn | 120.001đ, **không** ném lỗi (bẫy làm tròn) |
| 5 | `EarlyBird(..., 0%, ...)` và `EarlyBird(..., 100%, ...)` | `priceOf` trước hạn | Giá gốc; 0đ |
| 6 | | `new EarlyBird(..., -1, ...)`, `new EarlyBird(..., 101, ...)` | `InvalidInputException` |
| 7 | `EarlyBird` bọc một `PricingPolicy` giả luôn trả 100.000đ | `priceOf` trước hạn | 80.000đ: chứng minh nó không phụ thuộc `FixedZonePricing` |
| 8 | Một chính sách mới viết trong test (lambda) | Dùng chỗ nào nhận `PricingPolicy` | Chạy được mà không sửa class nào: kiểm tra "không sửa code cũ" |

### 11.7. Ghi chú cho PR

```markdown
### Thiết kế
- Strategy: `PricingPolicy` (interface) với `FixedZonePricing`, `EarlyBirdPricing`.
- `EarlyBirdPricing` bọc một `PricingPolicy` gốc (composition), nên giảm giá được trên mọi chính sách.
- "Trước hạn" = `at.isBefore(deadline)`; đúng lúc hết hạn tính giá đầy đủ.
- Làm tròn HALF_UP về số chữ số của đơn vị tiền, trước khi tạo `Money` (Money từ chối số phải làm tròn).

### Đã cân nhắc
- if/else theo loại: mỗi chính sách mới sửa nhiều chỗ.
- enum strategy: không mang được tham số riêng (phần trăm, hạn) cho từng sự kiện.
- sealed + switch: thêm chính sách phải sửa permits, trái yêu cầu Open/Closed của story.
- EarlyBird extends Fixed: chỉ giảm được trên giá cố định.
```

### 11.8. Lời giải tham khảo

Chỉ mở sau khi tự code xong và test đã xanh. Code đầy đủ của bản luyện tập (nhận `Zone`) nằm ở lời giải bài 4, mục 10. Nếu bạn chọn chữ ký `priceOf(Seat seat, Instant at)` theo sơ đồ, chỉ cần đổi `zone.basePrice()` thành `seat.zone().basePrice()` và thêm trường `Zone zone` vào `Seat` (kèm kiểm tra khác null trong constructor, cập nhật `SeatTest`).

---

## 12. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Getter + setter cho mọi trường | Ai cũng đổi được trạng thái, luật bị chép ra ngoài | Chỉ mở hành động nghiệp vụ ("tell, don't ask") |
| Getter trả list nội bộ; constructor giữ list của người gọi | Bên ngoài sửa được bên trong (mục 2.5) | `List.copyOf` khi vào và khi ra |
| Nghĩ `List.copyOf` bảo vệ cả phần tử | Phần tử vẫn là đối tượng gốc, sửa được (rò rỉ 3) | Phần tử bất biến, hoặc trả bản chỉ đọc, hoặc giới hạn quyền gọi |
| Kế thừa class của thư viện để thêm tính năng | Lớp cha mong manh (mục 5.1) | Bọc và chuyển tiếp (composition) |
| Constructor gọi method có thể bị override | Lớp con đọc trường chưa khởi tạo (mục 5.2) | Chỉ gọi method `private`, `static` hoặc `final` trong constructor |
| Lớp con ném lỗi hoặc trả `null` ở chỗ lớp cha hứa trả giá trị | Vi phạm Liskov (mục 5.3) | Giữ đúng hợp đồng của lớp cha |
| Trường trùng tên ở lớp con; overload với kiểu cha–con | Trường và overload chọn theo kiểu khai báo (mục 4.3) | Không đặt trùng tên; luôn `@Override` |
| `if (x instanceof A) ... else if (x instanceof B) ...` rải khắp nơi với một tập kiểu **mở** | Bỏ qua đa hình, thêm kiểu là sửa nhiều chỗ | Đưa hành vi vào từng class (Strategy). Với tập kiểu **đóng** thì dùng sealed + switch |
| Tạo `Money` từ phép nhân phần trăm mà không làm tròn | `InvalidInputException` với giá lẻ (mục 7.4) | `setScale(digits, roundingMode)` trước khi tạo |
| Class "thần" (god class) làm mọi việc | Không đóng gói được gì, sửa một chỗ hỏng mười chỗ | Chia theo trách nhiệm ([G3.01](../gd3-thiet-ke/01-nguyen-ly.md)) |

---

## 13. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Bốn trụ cột của OOP là gì? Cho ví dụ từ project của bạn.</summary>

Đóng gói: `Seat` giấu `status`, chỉ mở `hold/confirm/release/cancel`, nên bất biến máy trạng thái nằm trong một file. Trừu tượng: `EventRepository` cho tầng application biết "lưu và tìm sự kiện" mà không biết lưu ở đâu. Kế thừa: mọi lỗi nghiệp vụ là một `DomainException`, CLI bắt chung. Đa hình: `PricingPolicy` có nhiều cài đặt, `Event` gọi `priceOf` mà không biết đang dùng chính sách nào. Câu trả lời tốt nói thêm mỗi trụ cột chặn loại bug gì.

</details>

<details>
<summary><b>Q2.</b> Vì sao "composition over inheritance"? Khi nào vẫn dùng kế thừa?</summary>

Kế thừa buộc lớp con phụ thuộc cả chi tiết cài đặt của lớp cha (ví dụ `addAll` gọi `add` làm đếm gấp đôi), chỉ có một lớp cha, và không biểu diễn được tổ hợp đặc điểm (2ⁿ class). Composition ghép các đối tượng qua hợp đồng công khai, đổi được lúc chạy. Vẫn dùng kế thừa khi quan hệ "là một" thật và ổn định, lớp cha được thiết kế để kế thừa, và cùng một nhóm kiểm soát cả hai, như `DomainException`.

</details>

<details>
<summary><b>Q3.</b> Overload và override khác nhau thế nào? Cái nào quyết định lúc chạy?</summary>

Overload: cùng tên, khác tham số, được chọn **lúc biên dịch** theo kiểu khai báo của đối số. Override: lớp con cài lại method cùng chữ ký, được chọn **lúc chạy** theo kiểu thật của đối tượng (dynamic dispatch qua bảng method). Trường và method static không đa hình. Ví dụ bẫy: `route(n)` với `Notifier n = new SmsNotifier()` gọi `route(Notifier)`.

</details>

<details>
<summary><b>Q4.</b> Liskov Substitution Principle là gì? Cho ví dụ vi phạm.</summary>

Lớp con phải dùng được ở mọi chỗ dùng lớp cha mà không gây bất ngờ: không đòi hỏi nhiều hơn ở đầu vào, không hứa ít hơn ở đầu ra, không phá bất biến. Ví dụ: một `PricingPolicy` trả `null` thay cho 0đ làm `total.plus(price)` ném NPE ở nơi khác. Ví dụ trong JDK: `List.of(...)` ném `UnsupportedOperationException` khi `add`, được hợp thức hóa bằng khái niệm "optional operation".

</details>

<details>
<summary><b>Q5.</b> Thiết kế hệ thống tính giá có nhiều chính sách khuyến mãi, có thể chồng nhau.</summary>

Strategy: interface `PricingPolicy`. Mỗi khuyến mãi là một class bọc một `PricingPolicy` khác (decorator), nên chồng được: `new EarlyBird(new Student(new FixedZone()), ...)`. Cần quyết định thứ tự áp dụng, làm tròn ở bước nào (làm tròn từng bước có thể lệch vài đồng so với làm tròn một lần ở cuối), và giới hạn tổng mức giảm. Chỗ tạo chính sách tập trung ở factory hoặc composition root. Nếu tập chính sách cố định và cần phân tích (in mô tả, xuất JSON) thì cân nhắc sealed + switch.

</details>

---

## 14. Ôn tập

### 14.1. Tóm tắt (đọc lại sau 1 ngày)

- **Đóng gói** bảo vệ **bất biến**: dữ liệu `private`, chỉ mở hành động nghiệp vụ; kiểm tra bất biến chỉ cần đọc một file. Coi chừng ba kiểu rò rỉ: setter, getter trả đồ nội bộ, constructor giữ đồ người gọi.
- **Trừu tượng** là chọn đúng mức chi tiết cho hợp đồng; ưu tiên interface hơn abstract class.
- **Kế thừa**: constructor cha chạy trước khi con gán trường; trường và static không đa hình; overload chọn lúc biên dịch, override chọn lúc chạy.
- Bốn bẫy kế thừa: lớp cha mong manh, constructor gọi method bị override, vi phạm Liskov, bùng nổ 2ⁿ class.
- **Composition**: "có một" thay cho "là một"; bọc và chuyển tiếp. Kế thừa chỉ khi "là một" thật, ổn định, thiết kế để kế thừa.
- **Đa hình + Strategy**: mỗi cách tính giá một class; `if/else` theo loại dồn về một chỗ tạo đối tượng.
- DOM-04: `EarlyBirdPricing` bọc chính sách gốc; biên `isBefore`; **làm tròn trước khi tạo `Money`**.

### 14.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Bất biến của `Seat` là gì? | `code` không null và không đổi; `status` chỉ đi theo 4 mũi tên hợp lệ |
| "Tell, don't ask" nghĩa là gì? | Bảo đối tượng làm (`seat.confirm()`), đừng hỏi trạng thái rồi tự sửa |
| `List.copyOf` có bảo vệ các `Seat` bên trong không? | Không, chỉ bảo vệ list; phần tử vẫn là đối tượng gốc |
| `CountingSet extends HashSet`, `addAll` 3 phần tử ra bao nhiêu? Vì sao? | 6; `addAll` kế thừa gọi `add` đã bị override |
| Constructor cha gọi method bị override thì sao? | Lớp con chạy khi trường của nó chưa gán (ra `null`/0) |
| Overload chọn lúc nào? Override chọn lúc nào? | Biên dịch (kiểu khai báo); chạy (kiểu thật) |
| Checkstyle `FinalClass` bắt gì? | Class mà mọi constructor đều `private` phải `final` |
| Vì sao `EarlyBirdPricing` không `extends FixedZonePricing`? | Bọc chính sách gốc thì giảm được trên mọi chính sách |
| 150.001đ × 0,8 tạo `Money` VND thẳng thì sao? | `InvalidInputException` (120000.8 cần làm tròn) |

### 14.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người chưa học lập trình: **"Vì sao thêm một chương trình khuyến mãi mới vào hệ thống bán vé lại không phải sửa chỗ tính tiền?"** Nếu bạn kể được chuyện "thu ngân và phiếu hướng dẫn" và chỉ ra chỗ duy nhất vẫn phải biết mọi chương trình, bạn đã hiểu bài.

### 14.4. Luyện thêm

- Đọc lại `Seat.java`, `DomainException.java` và các exception con, tìm từng trụ cột OOP trong đó.
- refactoring.guru: các bài "Strategy", "Decorator", "Replace Conditional with Polymorphism".
- Viết thêm `StudentPricing` (giảm cố định 100.000đ, không âm) và chồng nó dưới `EarlyBirdPricing`, không sửa class nào có sẵn.

## Đọc thêm

- *Effective Java* (Joshua Bloch), bản 3: mục 15 "Minimize the accessibility of classes and members", mục 16 "In public classes, use accessor methods, not public fields", mục 18 "Favor composition over inheritance" (ví dụ `InstrumentedHashSet` của mục 5.1), mục 19 "Design and document for inheritance or else prohibit it", mục 20 "Prefer interfaces to abstract classes", mục 52 "Use overloading judiciously".
- *Head First Design Patterns* (Freeman & Robson), chương 1: giới thiệu Strategy và vì sao composition tốt hơn kế thừa.
- *Design Patterns* (Gamma, Helm, Johnson, Vlissides): các mẫu Strategy và Decorator.
- *Refactoring* (Martin Fowler), bản 2: "Replace Conditional with Polymorphism", "Replace Superclass with Delegate".
- Barbara Liskov, Jeannette Wing (1994), "A Behavioral Notion of Subtyping": bài báo gốc về LSP.
