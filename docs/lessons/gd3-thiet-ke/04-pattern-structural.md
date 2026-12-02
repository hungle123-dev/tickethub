# G3.04 — Pattern cấu trúc: Adapter, Decorator, Facade, Proxy

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M2–M3) |
| **Thời lượng** | Đọc 70–90 phút · Luyện tập 1,5–2 giờ |
| **Cần biết trước** | [G0.02 OOP](../gd0-nen-tang/02-oop.md) (interface, đa hình, composition) · [G3.01 Nguyên lý](01-nguyen-ly.md) (OCP, DIP) · [G3.02 DI](02-dependency-injection.md) (composition root) · nên đọc lướt [G3.07 Kiến trúc phân tầng](07-kien-truc-phan-tang.md) |
| **Dùng cho** | **M2** thiết kế module Payment · **M3** cổng thanh toán, repository JDBC, cache, `@Transactional` của Spring · M7 phân quyền · M8 tách Payment service |
| **Roadmap** | GĐ3 — Design patterns (GoF): structural |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Nhận ra **vấn đề** mà mỗi pattern Adapter, Decorator, Facade, Proxy giải quyết, bằng một tình huống thật của TicketHub (không chỉ thuộc định nghĩa).
2. **Viết** một adapter cho thư viện bên ngoài, biết adapter phải dịch **bốn thứ**: đơn vị, kiểu dữ liệu, kết quả, lỗi.
3. **Xếp chồng** decorator và **dự đoán đúng** thứ tự chạy khi đổi thứ tự lắp.
4. **Giải thích** cơ chế proxy động của Java (`java.lang.reflect.Proxy`) và vì sao `@Transactional` của Spring "mất tác dụng" khi một method gọi method khác trong cùng class.
5. **Phân biệt** bốn pattern dù cấu trúc code của chúng rất giống nhau, dựa vào **ý định**.
6. **Nói được khi nào không nên dùng** từng pattern, và bảo vệ lựa chọn thiết kế cổng thanh toán cho M3.

## Bản đồ bài học

```
 1. Bài toán: TicketHub nối với thế giới bên ngoài
          │
          ▼
 2. Adapter ──► 3. Decorator ──► 4. Facade ──► 5. Proxy
 (dịch giao diện)  (bọc thêm việc)  (một cửa)     (kiểm soát truy cập)
                                                   │
                                                   ▼
 6. Bốn pattern giống nhau ở cấu trúc, khác ở ý định
          │
          ▼
 7. Luyện tập ──► 8. Áp dụng: cổng thanh toán M3 ──► 9. Sai lầm ──► 10. Phỏng vấn ──► 11. Ôn tập
```

---

## 1. Bài toán: TicketHub bắt đầu nói chuyện với người lạ

Ở M0, TicketHub chỉ có code của chính bạn: `Seat`, `Money`, `Event`, mọi thứ trong bộ nhớ. Từ M3 trở đi, nó phải nói chuyện với những hệ thống **bạn không viết và không sửa được**:

| Mốc | Hệ thống bên ngoài | Vấn đề |
|---|---|---|
| M3 | Cổng thanh toán (SDK của nhà cung cấp) | API của họ có hình dạng khác hẳn domain của bạn |
| M3 | PostgreSQL qua JDBC | Muốn thêm log, đo thời gian, cache mà không sửa repository |
| M3 | Spring Boot | Spring "bọc" bean của bạn bằng proxy, và có bẫy |
| M6 | Dịch vụ email/SMS | Có thể đổi nhà cung cấp |
| M7 | Phân quyền | Chỉ người tổ chức mới được hủy hàng loạt |
| M8 | Payment tách thành service riêng | Cùng một interface, nhưng giờ là lời gọi qua mạng |

Nhóm pattern **structural** (cấu trúc) trả lời một câu hỏi: **ghép các đối tượng lại với nhau thế nào để chúng làm việc cùng nhau mà không dính chặt vào nhau.** Cả bốn pattern trong bài đều dùng chung một mánh: **một đối tượng đứng giữa**, giữ tham chiếu tới đối tượng khác và chuyển tiếp lời gọi. Khác nhau ở chỗ đứng giữa **để làm gì**.

### 1.1. Cách ngây thơ: gọi thẳng SDK của nhà cung cấp

Giả sử M3 dùng một cổng thanh toán tên **PayNow** (tên giả định trong bài). SDK của họ có method:

```java
// Trong thư viện PayNow, bạn không sửa được
String createCharge(long amountMinor, String currency, String requestId, Map<String, String> meta)
    throws PayNowException;   // errorCode 51 = không đủ tiền, 54 = thẻ hết hạn...
```

Cách nhanh nhất là gọi thẳng nó trong use case xác nhận đặt vé:

```java
// application/ConfirmBooking.java: CÁCH NGÂY THƠ (trích đoạn)
String ref = payNowClient.createCharge(
    total.amount().longValueExact(),            // ← bug, xem bên dưới
    total.currency().getCurrencyCode(),
    UUID.randomUUID().toString(),               // ← bug thứ hai
    Map.of("bookingId", bookingId.value()));
```

Code chạy được với `500000 VND`. Rồi những chuyện sau xảy ra:

1. **Bug đơn vị.** PayNow muốn số tiền theo **đơn vị nhỏ nhất** (USD tính bằng cent). Với `12.50 USD`, `longValueExact()` **ném `ArithmeticException: Rounding necessary`** (đã chạy thử). Nếu bạn "sửa" bằng `longValue()` thì nó lặng lẽ cắt còn `12`, và bạn thu 12 cent thay vì 12,50 đô. Đúng phải là `amount.movePointRight(2)` = `1250`.
2. **Bug trùng tiền.** `requestId` ngẫu nhiên mỗi lần gọi, nên khi mạng chập chờn và bạn gọi lại, PayNow coi đó là **giao dịch mới** và thu tiền khách hai lần.
3. **Domain bị nhiễm.** `PayNowException` với mã số `51` lọt vào tầng `application`. Mọi chỗ xử lý lỗi thanh toán phải biết "51 nghĩa là gì".
4. **Đổi nhà cung cấp là phẫu thuật.** M8 muốn thêm nhà cung cấp thứ hai. Bạn phải sửa mọi chỗ có `payNowClient`.
5. **Không test được.** Unit test của `ConfirmBooking` phải gọi PayNow thật (cần mạng, cần tài khoản sandbox, chậm).

Năm vấn đề đó có chung một gốc: **code nghiệp vụ nói thẳng "ngôn ngữ" của người khác.** Mục 2 sửa chuyện này.

---

## 2. Adapter: phiên dịch viên

### 2.1. Đời thường

Bạn mang laptop sang Anh. Phích cắm của bạn là chân tròn, ổ tường bên đó là chân dẹt ba chấu. Bạn không cưa phích cắm, cũng không đục tường. Bạn mua một **cục chuyển đổi**: một đầu khớp với phích của bạn, một đầu khớp với ổ tường.

| Đời thường | Code |
|---|---|
| Phích cắm của bạn | Interface **bạn** cần (`PaymentGateway`) |
| Ổ tường bên Anh | Class có sẵn, không sửa được (`PayNowClient`) |
| Cục chuyển đổi | **Adapter** (`PayNowPaymentAdapter`) |

### 2.2. Định nghĩa

**Adapter** chuyển interface của một class có sẵn thành interface mà bên gọi mong đợi, để hai bên vốn không khớp nhau làm việc được với nhau.

Điểm mấu chốt nằm ở **ai định nghĩa interface**. Không phải nhà cung cấp, mà là **TicketHub**. Interface được đặt ở `application/port` và nói bằng ngôn ngữ của TicketHub (`Money`, `BookingId`), không có chữ "cent", không có "mã lỗi 51". Đây chính là nguyên lý đảo ngược phụ thuộc (DIP, [G3.01](01-nguyen-ly.md)): tầng cao định nghĩa cái nó cần, tầng thấp cài đặt theo.

```mermaid
classDiagram
    direction LR
    class ConfirmBooking {
        -PaymentGateway gateway
        +execute(HoldId hold) Booking
    }
    class PaymentGateway {
        <<interface>>
        +charge(ChargeRequest request) ChargeResult
    }
    class PayNowPaymentAdapter {
        -PayNowClient client
        +charge(ChargeRequest request) ChargeResult
    }
    class PayNowClient {
        +createCharge(long amountMinor, String currency, String requestId, Map meta) String
    }
    class FakePaymentGateway {
        +charge(ChargeRequest request) ChargeResult
    }
    ConfirmBooking --> PaymentGateway : chỉ biết interface
    PayNowPaymentAdapter ..|> PaymentGateway
    FakePaymentGateway ..|> PaymentGateway
    PayNowPaymentAdapter --> PayNowClient : dịch rồi gọi
```

Cách đọc: `ConfirmBooking` chỉ có mũi tên tới `PaymentGateway`. Nó **không có đường nào** đi tới `PayNowClient`. Muốn đổi nhà cung cấp thì thêm một lớp mới cài `PaymentGateway`, không chạm vào `ConfirmBooking`. Ký hiệu `..|>` nghĩa là "cài đặt interface" (xem [G3.06](06-uml-c4-erd.md)).

### 2.3. Adapter dịch bốn thứ

Đây là phần người mới hay bỏ sót. Một adapter tốt không chỉ đổi tên method, mà dịch đủ **bốn** thứ:

| # | Dịch cái gì | TicketHub nói | PayNow nói |
|---|---|---|---|
| 1 | Đơn vị | `Money(12.50, USD)` | `1250` (cent) |
| 2 | Kiểu dữ liệu | `Currency`, `BookingId` | `String`, `Map<String, String>` |
| 3 | Kết quả | `Charged(paymentRef)` | `String` mã giao dịch |
| 4 | Lỗi | `Declined("Thẻ không đủ tiền")` | `PayNowException(errorCode = 51)` |

### 2.4. Code chạy được

Chép vào file nháp `AdapterDemo.java` (ngoài repo) và chạy `java AdapterDemo.java`. `Money` ở đây là bản rút gọn để file chạy độc lập; `Money` thật ở `src/main/java/io/tickethub/domain/Money.java` cũng là `record (BigDecimal amount, Currency currency)`.

```java
import java.math.BigDecimal;
import java.util.Currency;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class AdapterDemo {

  // ===== Phía TicketHub: port do TA định nghĩa, nói bằng ngôn ngữ của TicketHub =====

  record Money(BigDecimal amount, Currency currency) {
    static Money of(String amount, String code) {
      return new Money(new BigDecimal(amount), Currency.getInstance(code));
    }
  }

  record BookingId(String value) {}

  /** Yêu cầu thu tiền. idempotencyKey: gửi lại cùng key thì không bị thu hai lần. */
  record ChargeRequest(BookingId booking, Money amount, String idempotencyKey) {}

  sealed interface ChargeResult permits Charged, Declined {}

  record Charged(String paymentRef) implements ChargeResult {}

  record Declined(String reason) implements ChargeResult {}

  interface PaymentGateway {
    ChargeResult charge(ChargeRequest request);
  }

  // ===== Thư viện của nhà cung cấp "PayNow" (giả định). Ta KHÔNG sửa được code này. =====

  static final class PayNowException extends RuntimeException {
    final int errorCode;

    PayNowException(int errorCode, String message) {
      super(message);
      this.errorCode = errorCode;
    }
  }

  static final class PayNowClient {
    private final Map<String, String> chargesByRequestId = new HashMap<>();

    /**
     * @param amountMinor số tiền tính theo đơn vị nhỏ nhất (USD: cent; VND: đồng)
     * @param currency mã tiền tệ ISO 4217
     * @param requestId PayNow dùng để chống trùng
     * @return mã giao dịch của PayNow
     * @throws PayNowException nếu thẻ bị từ chối (mã 51: không đủ tiền)
     */
    String createCharge(long amountMinor, String currency, String requestId, Map<String, String> meta) {
      if (chargesByRequestId.containsKey(requestId)) {
        return chargesByRequestId.get(requestId); // đã thu rồi, trả lại mã cũ
      }
      if (amountMinor > 10_000_000) {
        throw new PayNowException(51, "INSUFFICIENT_FUNDS");
      }
      String id = "pn_" + chargesByRequestId.size();
      chargesByRequestId.put(requestId, id);
      System.out.printf("  [PayNow] thu %d %s (minor units), meta=%s -> %s%n", amountMinor, currency, meta, id);
      return id;
    }
  }

  // ===== Adapter: dịch từ ngôn ngữ TicketHub sang ngôn ngữ PayNow và ngược lại =====

  static final class PayNowPaymentAdapter implements PaymentGateway {
    private final PayNowClient client;

    PayNowPaymentAdapter(PayNowClient client) {
      this.client = client;
    }

    @Override
    public ChargeResult charge(ChargeRequest request) {
      Money money = request.amount();
      long minor = toMinorUnits(money); // 1. đổi đơn vị
      try {
        String ref =
            client.createCharge(
                minor,
                money.currency().getCurrencyCode(), // 2. đổi kiểu
                request.idempotencyKey(),
                Map.of("bookingId", request.booking().value()));
        return new Charged(ref); // 3. đổi kết quả
      } catch (PayNowException e) {
        return new Declined(reasonOf(e.errorCode)); // 4. đổi lỗi
      }
    }

    static long toMinorUnits(Money money) {
      int digits = money.currency().getDefaultFractionDigits(); // VND: 0, USD: 2
      return money.amount().movePointRight(digits).longValueExact();
    }

    private static String reasonOf(int code) {
      return switch (code) {
        case 51 -> "Thẻ không đủ tiền";
        case 54 -> "Thẻ đã hết hạn";
        default -> "Bị từ chối (mã PayNow " + code + ")";
      };
    }
  }

  public static void main(String[] args) {
    PaymentGateway gateway = new PayNowPaymentAdapter(new PayNowClient());

    String key = UUID.nameUUIDFromBytes("b-1".getBytes()).toString();
    System.out.println(gateway.charge(new ChargeRequest(new BookingId("b-1"), Money.of("500000", "VND"), key)));
    System.out.println(gateway.charge(new ChargeRequest(new BookingId("b-1"), Money.of("500000", "VND"), key)));
    System.out.println(gateway.charge(new ChargeRequest(new BookingId("b-2"), Money.of("12.50", "USD"), "k-2")));
    System.out.println(gateway.charge(new ChargeRequest(new BookingId("b-3"), Money.of("20000000", "VND"), "k-3")));

    // Cách ngây thơ: lấy thẳng amount ra long
    try {
      long wrong = Money.of("12.50", "USD").amount().longValueExact();
      System.out.println(wrong);
    } catch (ArithmeticException e) {
      System.out.println("longValueExact(12.50) -> ArithmeticException: " + e.getMessage());
    }
    System.out.println("12.50 USD -> " + PayNowPaymentAdapter.toMinorUnits(Money.of("12.50", "USD")));
    System.out.println("500000 VND -> " + PayNowPaymentAdapter.toMinorUnits(Money.of("500000", "VND")));
  }
}
```

Kết quả (đã chạy thật):

```
  [PayNow] thu 500000 VND (minor units), meta={bookingId=b-1} -> pn_0
Charged[paymentRef=pn_0]
Charged[paymentRef=pn_0]
  [PayNow] thu 1250 USD (minor units), meta={bookingId=b-2} -> pn_1
Charged[paymentRef=pn_1]
Declined[reason=Thẻ không đủ tiền]
longValueExact(12.50) -> ArithmeticException: Rounding necessary
12.50 USD -> 1250
500000 VND -> 500000
```

Đọc kết quả từng dòng:

- Dòng 2 và 3: gọi **hai lần với cùng key**, PayNow chỉ in "thu" **một lần** và trả lại cùng mã `pn_0`. Khách không bị trừ tiền hai lần. Key được tạo từ `bookingId` nên lần gọi lại nào cũng ra cùng key (khác hẳn `UUID.randomUUID()` ở cách ngây thơ).
- Dòng `Declined`: lỗi `51` của PayNow đã biến thành câu tiếng Việt. Tầng `application` chưa bao giờ thấy con số 51.
- Hai dòng cuối: chỉ có adapter biết "USD có 2 chữ số thập phân". Đó là kiến thức về **PayNow**, nên nó ở trong adapter.

### 2.5. Bên trong: object adapter và class adapter

Sách GoF mô tả hai biến thể:

| | Object adapter (dùng ở trên) | Class adapter |
|---|---|---|
| Cách nối | Adapter **giữ một tham chiếu** tới `PayNowClient` (composition) | Adapter **kế thừa** `PayNowClient` và cài `PaymentGateway` |
| Java làm được không | Được | Chỉ khi `PayNowClient` không `final`, và Java chỉ cho kế thừa một class |
| Thay client bằng bản giả khi test adapter | Dễ: truyền vào constructor | Khó: client là chính lớp cha |
| Lộ method của client ra ngoài | Không | Có: mọi method public của `PayNowClient` cũng thành method của adapter |

Trong Java gần như luôn dùng **object adapter**. Đây cũng là lời khuyên "ưu tiên composition hơn kế thừa" (*Effective Java*, mục 18).

### 2.6. Adapter trong kiến trúc hexagonal

Kiến trúc hexagonal ([G3.07](07-kien-truc-phan-tang.md)) còn có tên là **"Ports and Adapters"**. Tên đó nói hết: **port** là interface do lõi ứng dụng định nghĩa, **adapter** là thứ cắm vào port. Có hai chiều:

```
  Adapter phía GỌI VÀO (driving)          Lõi                Adapter phía BỊ GỌI (driven)
  ┌──────────────────────┐        ┌───────────────────┐      ┌──────────────────────────┐
  │ CLI (picocli) M0     │──────► │ use case          │ ───► │ InMemoryEventRepository  │
  │ REST controller M3   │──────► │ (application)     │ ───► │ JdbcEventRepository  M3  │
  │ Webhook PayNow   M7  │──────► │      │            │ ───► │ PayNowPaymentAdapter M3  │
  └──────────────────────┘        │      ▼            │      └──────────────────────────┘
                                  │ domain            │
                                  └───────────────────┘
```

Vậy là bạn đã viết adapter từ M0 mà không biết: lệnh picocli đọc chuỗi `A1 A2` rồi gọi use case bằng `Set<SeatCode>` chính là một adapter phía gọi vào. `InMemoryEventRepository` là một adapter phía bị gọi.

### 2.7. Giá phải trả và khi nào KHÔNG dùng

**Giá:**
- Thêm một lớp và một tầng chuyển đổi dữ liệu. Mỗi lần nhà cung cấp thêm tính năng, bạn phải quyết định có đưa nó lên port không.
- **Bẫy "mẫu số chung nhỏ nhất".** Nếu thiết kế port sao cho vừa với mọi nhà cung cấp, bạn chỉ còn những tính năng ai cũng có. Nếu thiết kế port theo hình dạng của một nhà cung cấp (có tham số `amountMinor`), port **rò rỉ** (leaky abstraction) và đổi nhà cung cấp vẫn đau.
- **Bẫy "trừu tượng rò rỉ" về hành vi.** Interface giống nhau không có nghĩa hành vi giống nhau: một nhà cung cấp trả kết quả ngay, nhà khác trả "đang xử lý" rồi gọi webhook sau. Port phải mô tả được cả hai, nếu không adapter sẽ phải nói dối.

**Không dùng khi:**
- Thứ bạn bọc là **code của chính bạn** và sửa được. Sửa trực tiếp cho khớp, đừng thêm lớp phiên dịch.
- Bọc một class JDK ổn định chỉ để "phòng khi đổi" (`LocalDate`, `List`). Bạn sẽ không đổi `List`.
- Thư viện **chỉ dùng ở đúng một chỗ, trong tầng infrastructure**, và không cần thay khi test. Ví dụ: code đọc file JSON (DOC-03) gọi thẳng Jackson là được, vì nó vốn đã nằm trong adapter.

> ✅ **Tự kiểm tra 2:** (a) Vì sao interface `PaymentGateway` đặt ở `application/port` mà không đặt cạnh `PayNowPaymentAdapter` trong `infrastructure`? (b) Nếu có thêm nhà cung cấp tính tiền bằng **số thực** `double` (không phải cent), bạn sửa những file nào?
> <details><summary>Đáp án</summary>(a) Vì <code>application</code> cần interface đó, và quy tắc phụ thuộc là <code>infrastructure → application</code>, không có chiều ngược lại. Nếu interface nằm trong <code>infrastructure</code> thì use case phải import từ <code>infrastructure</code>, sai hướng. (b) Chỉ thêm một adapter mới và sửa composition root (<code>TicketHubApp</code>) để chọn adapter. Use case và domain không đổi. Adapter mới phải tự lo việc đổi <code>BigDecimal</code> sang <code>double</code> và chấp nhận rủi ro sai số: đó là chuyện của nó.</details>

---

## 3. Decorator: bọc thêm việc, không sửa lớp gốc

### 3.1. Bài toán

M3, repository chạy trên PostgreSQL. Hai yêu cầu mới:

1. **Ghi log** mỗi lần đọc hoặc ghi sự kiện, để debug.
2. **Cache** `findById`, vì trang chi tiết sự kiện bị mở hàng nghìn lần mỗi phút khi Rock Night mở bán.

Và bạn muốn bật/tắt từng thứ tùy môi trường: dev có log, không cache; production có cả hai; test không có gì.

### 3.2. Hai cách ngây thơ

**Cách A: sửa thẳng `JdbcEventRepository`.** Thêm `System.out.println` và một `Map` cache vào từng method. Giờ một lớp làm ba việc (SQL, log, cache), vi phạm SRP ([G3.01](01-nguyen-ly.md)). Muốn tắt cache khi test thì phải thêm cờ `if (cacheEnabled)`. Và `InMemoryEventRepository` của M0 muốn có log thì phải chép lại cùng đoạn code.

**Cách B: kế thừa.** `LoggingJdbcEventRepository extends JdbcEventRepository`, `CachingJdbcEventRepository extends JdbcEventRepository`... Muốn **cả hai** thì cần thêm `LoggingCachingJdbcEventRepository`. Đếm thử:

| Số tính năng bọc thêm | Số tổ hợp bật/tắt | Số lớp con cần viết, cho **mỗi** repository gốc |
|---|---|---|
| 2 (log, cache) | 2² = 4 | 3 |
| 3 (+ đo thời gian) | 2³ = 8 | 7 |
| 4 (+ retry) | 2⁴ = 16 | 15 |

Nhân thêm với số repository gốc (`InMemory`, `Jdbc`): con số nổ rất nhanh. Chưa kể thứ tự (log trước hay cache trước) cũng cho kết quả khác nhau, nghĩa là còn nhiều lớp hơn nữa.

### 3.3. Đời thường

Ly cà phê đen ở quán. Bạn gọi thêm sữa, rồi thêm kem. Nhân viên **không pha một loại cà phê mới tên "cà phê sữa kem"**. Họ lấy ly cà phê đen, **đổ thêm** sữa, rồi **đổ thêm** kem. Thứ trong tay bạn vẫn là "một ly cà phê" (cùng interface), chỉ là được bọc thêm từng lớp. Muốn bớt kem thì bớt một lớp, không phải đổi quán.

### 3.4. Định nghĩa và sơ đồ

**Decorator** gắn thêm trách nhiệm cho một đối tượng **lúc chạy** bằng cách bọc nó trong một đối tượng khác **cài cùng interface**. Decorator nhận lời gọi, làm thêm việc của nó (trước, sau, hoặc thay vì), và **chuyển tiếp** cho đối tượng bên trong.

```mermaid
classDiagram
    direction TB
    class EventRepository {
        <<interface>>
        +findById(EventId id) Optional~Event~
        +save(Event event)
    }
    class InMemoryEventRepository {
        -Map~EventId, Event~ store
    }
    class LoggingEventRepository {
        -EventRepository inner
    }
    class CachingEventRepository {
        -EventRepository inner
        -Map~EventId, Event~ cache
    }
    InMemoryEventRepository ..|> EventRepository
    LoggingEventRepository ..|> EventRepository
    CachingEventRepository ..|> EventRepository
    LoggingEventRepository --> EventRepository : inner
    CachingEventRepository --> EventRepository : inner
```

Hình dạng đặc trưng của decorator nằm ở **hai mũi tên cùng chỉ vào `EventRepository`**: decorator vừa **là** một `EventRepository` (`..|>`), vừa **có** một `EventRepository` (`-->`). Nhờ vậy decorator bọc được bất kỳ `EventRepository` nào, kể cả một decorator khác.

### 3.5. Code và thứ tự lắp

```java
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public class DecoratorDemo {

  record EventId(String value) {}

  static final class Event {
    private final EventId id;
    private final String name;

    Event(EventId id, String name) {
      this.id = id;
      this.name = name;
    }

    EventId id() {
      return id;
    }

    @Override
    public String toString() {
      return name;
    }
  }

  interface EventRepository {
    Optional<Event> findById(EventId id);

    void save(Event event);
  }

  /** Đối tượng "thật": lưu trong bộ nhớ (M0). Ở M3 sẽ là JdbcEventRepository. */
  static final class InMemoryEventRepository implements EventRepository {
    private final Map<EventId, Event> store = new HashMap<>();

    @Override
    public Optional<Event> findById(EventId id) {
      System.out.println("      [DB] đọc " + id.value());
      return Optional.ofNullable(store.get(id));
    }

    @Override
    public void save(Event event) {
      System.out.println("      [DB] ghi " + event.id().value());
      store.put(event.id(), event);
    }
  }

  /** Decorator 1: ghi log mỗi lời gọi rồi chuyển tiếp cho đối tượng bên trong. */
  static final class LoggingEventRepository implements EventRepository {
    private final EventRepository inner;

    LoggingEventRepository(EventRepository inner) {
      this.inner = inner;
    }

    @Override
    public Optional<Event> findById(EventId id) {
      System.out.println("    [LOG] findById(" + id.value() + ")");
      return inner.findById(id);
    }

    @Override
    public void save(Event event) {
      System.out.println("    [LOG] save(" + event.id().value() + ")");
      inner.save(event);
    }
  }

  /** Decorator 2: nhớ kết quả findById; save thì ghi xuống rồi cập nhật cache. */
  static final class CachingEventRepository implements EventRepository {
    private final EventRepository inner;
    private final Map<EventId, Event> cache = new HashMap<>();

    CachingEventRepository(EventRepository inner) {
      this.inner = inner;
    }

    @Override
    public Optional<Event> findById(EventId id) {
      Event cached = cache.get(id);
      if (cached != null) {
        System.out.println("  [CACHE] trúng " + id.value());
        return Optional.of(cached);
      }
      System.out.println("  [CACHE] trượt " + id.value());
      Optional<Event> found = inner.findById(id);
      found.ifPresent(e -> cache.put(id, e));
      return found;
    }

    @Override
    public void save(Event event) {
      inner.save(event);
      cache.put(event.id(), event);
    }
  }

  public static void main(String[] args) {
    EventId e1 = new EventId("e1");

    System.out.println("=== Cách lắp A: Caching( Logging( InMemory ) ) ===");
    EventRepository real = new InMemoryEventRepository();
    real.save(new Event(e1, "Rock Night"));
    EventRepository a = new CachingEventRepository(new LoggingEventRepository(real));
    System.out.println("lần 1 -> " + a.findById(e1).orElseThrow());
    System.out.println("lần 2 -> " + a.findById(e1).orElseThrow());

    System.out.println("=== Cách lắp B: Logging( Caching( InMemory ) ) ===");
    EventRepository b = new LoggingEventRepository(new CachingEventRepository(real));
    System.out.println("lần 1 -> " + b.findById(e1).orElseThrow());
    System.out.println("lần 2 -> " + b.findById(e1).orElseThrow());
  }
}
```

Kết quả (đã chạy thật; số khoảng trắng thụt đầu dòng cho biết lời gọi đang ở lớp nào):

```
=== Cách lắp A: Caching( Logging( InMemory ) ) ===
      [DB] ghi e1
  [CACHE] trượt e1
    [LOG] findById(e1)
      [DB] đọc e1
lần 1 -> Rock Night
  [CACHE] trúng e1
lần 2 -> Rock Night
=== Cách lắp B: Logging( Caching( InMemory ) ) ===
    [LOG] findById(e1)
  [CACHE] trượt e1
      [DB] đọc e1
lần 1 -> Rock Night
    [LOG] findById(e1)
  [CACHE] trúng e1
lần 2 -> Rock Night
```

### 3.6. Đi từng bước: lời gọi xuyên qua các lớp như thế nào

Hình dung decorator như **củ hành**. Lời gọi đi từ vỏ ngoài vào lõi, kết quả đi ngược ra.

**Cách lắp A**, lần gọi thứ 2:

```
 a.findById(e1)
   │
   ▼
 ┌─ CachingEventRepository ──────────────────────┐
 │  cache có e1? CÓ → trả luôn, KHÔNG gọi inner  │  ← dừng ở vỏ ngoài
 │  ┌─ LoggingEventRepository ───────────────┐   │
 │  │   (không được gọi tới)                 │   │
 │  │   ┌─ InMemoryEventRepository ──────┐   │   │
 │  │   │  (không được gọi tới)          │   │   │
```

**Cách lắp B**, lần gọi thứ 2:

```
 b.findById(e1)
   │
   ▼
 ┌─ LoggingEventRepository ──────────────────────┐
 │  in "[LOG] findById(e1)", rồi gọi inner        │  ← log LUÔN chạy
 │  ┌─ CachingEventRepository ───────────────┐   │
 │  │  cache có e1? CÓ → trả luôn            │   │  ← dừng ở lớp giữa
 │  │   ┌─ InMemoryEventRepository ──────┐   │   │
 │  │   │  (không được gọi tới)          │   │   │
```

Kết luận: **thứ tự lắp là một quyết định thiết kế, không phải chi tiết.**

| Muốn | Lắp |
|---|---|
| Log để biết **database** bị gọi bao nhiêu lần (đo tải DB) | A: `Caching(Logging(Jdbc))` |
| Log để biết **ứng dụng** gọi repository bao nhiêu lần (kể cả trúng cache) | B: `Logging(Caching(Jdbc))` |

Việc lắp làm ở **composition root** (`TicketHubApp.java` ở M0, cấu hình Spring ở M3), là nơi duy nhất biết đến tất cả các lớp ([G3.02](02-dependency-injection.md)).

### 3.7. Decorator bạn đã dùng mà không biết

```java
BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream("data.json"), UTF_8));
```

- `FileInputStream`: đối tượng thật, đọc byte từ file.
- `InputStreamReader`: đổi byte thành ký tự. Nó nhận `InputStream` nhưng là một `Reader`, tức đổi interface, nên nó là **adapter**.
- `BufferedReader`: là một `Reader` bọc một `Reader` khác, thêm bộ đệm và `readLine()`. Đây là **decorator**.

Cả gói `java.io` được thiết kế theo kiểu này. Đó là lý do có những dòng tạo đối tượng lồng nhau dài như trên.

### 3.8. Giá phải trả và khi nào KHÔNG dùng

**Giá:**
- **Phải chuyển tiếp mọi method.** Interface có 10 method thì decorator chỉ quan tâm 1 method vẫn phải viết 9 method "chuyển tiếp trơn". *Effective Java* mục 18 gợi ý viết một **lớp chuyển tiếp** (forwarding class) dùng chung, rồi các decorator kế thừa lớp đó và chỉ ghi đè thứ cần.
- **Danh tính bị đổi.** `a == real` là `false`. Code nào so sánh đối tượng bằng `==` hoặc ép kiểu `(InMemoryEventRepository) repo` sẽ hỏng khi bị bọc.
- **Debug khó hơn.** Stack trace dài thêm một tầng cho mỗi lớp bọc.
- **Riêng với cache:** cache chỉ an toàn khi dữ liệu cache **không bị sửa sau lưng nó**. Ở M3 nếu chạy **hai instance** ứng dụng, mỗi instance có cache riêng trong bộ nhớ: instance 1 bán ghế A1, instance 2 vẫn trả `Event` cũ trong cache và báo A1 còn trống. Với dữ liệu đổi liên tục như trạng thái ghế, đừng cache aggregate `Event` bằng `HashMap` trong bộ nhớ. Bài [G4.10](../gd4-backend/10-caching-redis.md) bàn cách làm đúng.

**Không dùng khi:**
- Việc thêm vào chỉ cần ở **một** chỗ gọi. Viết thẳng ở chỗ đó.
- Việc thêm vào cần ở **mọi** lớp (log mọi method của mọi service). Viết tay decorator cho từng interface rất mệt; dùng proxy động hoặc AOP (mục 5.4).
- Việc thêm vào làm **thay đổi ý nghĩa** của method. Decorator phải giữ đúng "hợp đồng" của interface: `findById` vẫn phải trả về đúng sự kiện. Một "decorator" trả về dữ liệu khác hẳn là đang nói dối bên gọi.

> ✅ **Tự kiểm tra 3:** Có ba decorator: `Timing` (đo thời gian), `Retrying` (thử lại tối đa 3 lần khi lỗi mạng), `Logging`. Bạn muốn số đo thời gian là **tổng thời gian kể cả các lần thử lại**. Lắp `Timing(Retrying(x))` hay `Retrying(Timing(x))`?
> <details><summary>Đáp án</summary><code>Timing(Retrying(x))</code>. Timing ở ngoài nên bấm giờ một lần, bao trọn cả 3 lần thử bên trong. Nếu lắp <code>Retrying(Timing(x))</code> thì mỗi lần thử được đo riêng, ra 3 con số nhỏ.</details>

---

## 4. Facade: một cửa cho cả hệ thống phức tạp

### 4.1. Bài toán

Lệnh `booking confirm h-123` ở M0 cần: tìm sự kiện chứa lần giữ, nhả các lượt giữ hết hạn, kiểm tra lần giữ còn hạn, đổi ghế sang `BOOKED`, tính tiền theo `PricingPolicy`, tạo `Booking`, lưu cả `Event` lẫn `Booking`. M3 thêm: thu tiền qua `PaymentGateway`, gửi email.

Nếu lớp lệnh picocli tự làm cả 7–9 bước đó thì:
- M3 thêm REST controller, **chép lại** đúng 9 bước đó. Hai bản sẽ lệch nhau theo thời gian (ví dụ bản CLI quên bước gửi email).
- Lớp CLI phải biết tới 6–7 lớp khác. Đổi một lớp là lớp CLI phải sửa.

### 4.2. Đời thường

Lễ tân khách sạn. Bạn nói "tôi cần taxi ra sân bay lúc 6 giờ sáng". Lễ tân gọi hãng xe, ghi vào sổ, dặn ca sáng gọi bạn dậy. Bạn **không cần biết** số của hãng xe hay sổ để ở đâu. Nhưng nếu bạn muốn, bạn **vẫn có thể** tự gọi taxi: lễ tân không khóa cửa các dịch vụ khác lại.

### 4.3. Định nghĩa

**Facade** cung cấp **một interface đơn giản, thống nhất** cho một nhóm lớp phức tạp phía sau. Facade **điều phối**: gọi đúng lớp, đúng thứ tự. Facade **không chứa luật nghiệp vụ**: luật nằm trong domain.

```mermaid
classDiagram
    direction LR
    class CliCommand
    class RestController
    class CheckoutFacade {
        +checkout(String holdId, long nowMinute) Booking
    }
    class HoldStore
    class Pricing
    class Payments
    class BookingStore
    class Notifier
    CliCommand --> CheckoutFacade
    RestController --> CheckoutFacade
    CheckoutFacade --> HoldStore
    CheckoutFacade --> Pricing
    CheckoutFacade --> Payments
    CheckoutFacade --> BookingStore
    CheckoutFacade --> Notifier
```

Trước facade, mỗi bên gọi (CLI, REST) có 5 mũi tên đi vào các hệ thống con: tổng 10 mũi tên. Sau facade: 2 mũi tên vào facade, 5 mũi tên từ facade ra. Thêm bên gọi thứ ba (ví dụ app mobile) chỉ thêm **1** mũi tên.

### 4.4. Code

```java
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class FacadeDemo {

  // ----- Các "hệ thống con" (mỗi cái một việc) -----

  record Hold(String id, String eventId, List<String> seats, long expiresAtMinute) {}

  static final class HoldStore {
    final Map<String, Hold> holds = new HashMap<>();

    Hold get(String holdId) {
      Hold h = holds.get(holdId);
      if (h == null) {
        throw new IllegalArgumentException("Không có lần giữ " + holdId);
      }
      return h;
    }
  }

  static final class Pricing {
    long priceOf(String seat) {
      return seat.startsWith("A") ? 1_500_000 : 500_000; // hàng A là VIP
    }
  }

  static final class Payments {
    String charge(String bookingId, long amount) {
      return "pay-" + bookingId;
    }
  }

  record Booking(String id, String holdId, long total, String paymentRef) {}

  static final class BookingStore {
    final List<Booking> saved = new ArrayList<>();

    void save(Booking b) {
      saved.add(b);
    }
  }

  static final class Notifier {
    void bookingConfirmed(Booking b) {
      System.out.println("  [mail] Đã đặt " + b.id() + ", tổng " + b.total() + " VND");
    }
  }

  // ----- Facade: một cửa duy nhất, chỉ ĐIỀU PHỐI, không chứa luật nghiệp vụ -----

  static final class CheckoutFacade {
    private final HoldStore holds;
    private final Pricing pricing;
    private final Payments payments;
    private final BookingStore bookings;
    private final Notifier notifier;

    CheckoutFacade(HoldStore h, Pricing p, Payments pay, BookingStore b, Notifier n) {
      this.holds = h;
      this.pricing = p;
      this.payments = pay;
      this.bookings = b;
      this.notifier = n;
    }

    Booking checkout(String holdId, long nowMinute) {
      Hold hold = holds.get(holdId); // 1. tìm lần giữ
      if (nowMinute >= hold.expiresAtMinute()) { // 2. (thật ra luật này thuộc về Hold.isExpired)
        throw new IllegalStateException("Lần giữ " + holdId + " đã hết hạn");
      }
      long total = hold.seats().stream().mapToLong(pricing::priceOf).sum(); // 3. tính tiền
      String bookingId = "b-" + holdId;
      String paymentRef = payments.charge(bookingId, total); // 4. thu tiền
      Booking booking = new Booking(bookingId, holdId, total, paymentRef);
      bookings.save(booking); // 5. lưu
      notifier.bookingConfirmed(booking); // 6. báo khách
      return booking;
    }
  }

  public static void main(String[] args) {
    HoldStore holds = new HoldStore();
    holds.holds.put("h1", new Hold("h1", "e1", List.of("A1", "C5"), 10));
    CheckoutFacade checkout =
        new CheckoutFacade(holds, new Pricing(), new Payments(), new BookingStore(), new Notifier());

    System.out.println(checkout.checkout("h1", 3)); // CLI hay REST controller chỉ cần dòng này
    try {
      checkout.checkout("h1", 12);
    } catch (IllegalStateException e) {
      System.out.println(e.getMessage());
    }
  }
}
```

Kết quả (đã chạy thật):

```
  [mail] Đã đặt b-h1, tổng 2000000 VND
Booking[id=b-h1, holdId=h1, total=2000000, paymentRef=pay-b-h1]
Lần giữ h1 đã hết hạn
```

Để ý bình luận ở bước 2: phép so sánh `nowMinute >= expiresAtMinute` là **luật nghiệp vụ** ("đúng phút hết hạn là đã hết hạn"). Trong demo nó nằm ở facade cho ngắn, nhưng trong TicketHub thật nó phải ở `Hold.isExpired(now)` ([G0.09](../gd0-nen-tang/09-heap.md), quyết định 3 của SEAT-03). Facade nào bắt đầu tự viết `if` nghiệp vụ là facade đang phình thành "God class".

### 4.5. Facade trong TicketHub chính là use case

Use case ở tầng `application` (`HoldSeats`, `ConfirmBooking`, `CancelBooking`, xem [class diagram M0](../../architecture/class-diagram-m0.md) mục 4) **chính là facade** cho domain: mỗi use case là một cửa, CLI ở M0 và REST controller ở M3 đều gọi cùng một use case. Đây là lý do DOM-05 yêu cầu "test được toàn bộ use case mà không cần chạy CLI".

### 4.6. Giá phải trả và khi nào KHÔNG dùng

**Giá:**
- Facade dễ thành **God class**: một lớp `TicketHubService` với 40 method. Chia facade theo use case (mỗi lớp một việc), không theo "mọi thứ liên quan đến vé".
- Facade che bớt chi tiết. Bên gọi cần tinh chỉnh (ví dụ tính giá mà không thu tiền, để hiển thị) thì phải có đường khác: gọi thẳng hệ thống con, hoặc thêm một facade khác (`QuotePrice`).

**Không dùng khi:**
- Phía sau chỉ có **một** lời gọi. Facade lúc đó chỉ là tầng chuyển tiếp vô ích (pass-through). Ví dụ `EventFacade.findById(id)` chỉ gọi `repo.findById(id)`.
- Bạn định dùng facade để **giấu một thiết kế tồi** phía sau thay vì sửa nó. Facade làm đẹp mặt tiền, nhưng mớ hỗn độn phía sau vẫn còn đó và vẫn phải bảo trì.

---

## 5. Proxy: người đại diện kiểm soát cửa vào

### 5.1. Bài toán

Ba tình huống trong các mốc sau, cùng một hình dạng:

1. **M7, phân quyền.** `cancelAll(eventId)` (hủy toàn bộ booking khi sự kiện bị hoãn) chỉ người tổ chức được gọi. Bạn không muốn trộn kiểm tra quyền vào logic hủy.
2. **M3, giao dịch.** Mỗi use case phải chạy trong một transaction của database: mở trước khi gọi, commit nếu thành công, rollback nếu có exception. Viết tay `begin/commit/rollback` ở mọi use case thì lặp lại hàng chục lần.
3. **M8, gọi từ xa.** Payment tách thành service riêng. `PaymentGateway.charge(...)` giờ thực chất là một request HTTP, nhưng use case vẫn muốn gọi nó như một method bình thường.

### 5.2. Đời thường

Thư ký của giám đốc. Bạn muốn gặp giám đốc thì phải qua thư ký. Thư ký **trông y như một cửa vào phòng giám đốc**, nhưng quyết định: bạn có hẹn không (kiểm quyền), giám đốc đang ở đâu (có thể đang ở chi nhánh khác, thư ký gọi điện chuyển lời: gọi từ xa), có cần chuẩn bị tài liệu trước không. Thư ký **không làm thay việc của giám đốc**.

### 5.3. Định nghĩa và các loại proxy

**Proxy** là một đối tượng **cài cùng interface** với đối tượng thật, đứng thay cho nó để **kiểm soát việc truy cập** tới nó.

| Loại | Kiểm soát gì | Ví dụ TicketHub |
|---|---|---|
| **Protection** (bảo vệ) | Ai được gọi | `cancelAll` chỉ cho người tổ chức (M7) |
| **Virtual** (lười, lazy) | **Khi nào** đối tượng thật được tạo | Chỉ đọc file sơ đồ sân (SEAT-09) khi có người gọi `seat path` lần đầu |
| **Remote** (từ xa) | Đối tượng thật ở **máy khác** | Client HTTP của Payment service (M8), stub gRPC |
| **Smart reference** | Làm thêm việc quanh mỗi lời gọi: mở/đóng transaction, đếm tham chiếu | `@Transactional` của Spring (M3) |

### 5.4. Bên trong: proxy động của Java

Viết tay một proxy cho mỗi interface thì mệt (giống decorator). Java có sẵn **proxy động** (dynamic proxy) từ Java 1.3: `java.lang.reflect.Proxy.newProxyInstance(...)` **sinh ra một lớp mới lúc chạy**, cài interface bạn đưa vào, và chuyển **mọi** lời gọi method tới một `InvocationHandler` duy nhất. Một handler dùng được cho mọi interface.

```java
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.List;

public class ProxyDemo {

  interface BookingService {
    void cancel(String bookingId);

    void cancelAll(List<String> bookingIds);
  }

  static final class RealBookingService implements BookingService {
    @Override
    public void cancel(String bookingId) {
      System.out.println("    hủy " + bookingId);
    }

    @Override
    public void cancelAll(List<String> bookingIds) {
      for (String id : bookingIds) {
        cancel(id); // tức là this.cancel(id): gọi thẳng đối tượng thật, KHÔNG qua proxy
      }
    }
  }

  /** Tạo proxy động: một đối tượng cài interface lúc chạy, mọi lời gọi đều đi qua handler. */
  static <T> T tracing(Class<T> iface, T target) {
    Object proxy =
        Proxy.newProxyInstance(
            iface.getClassLoader(),
            new Class<?>[] {iface},
            (self, method, args) -> {
              System.out.println("  [proxy] bắt đầu " + method.getName());
              try {
                return method.invoke(target, args);
              } catch (InvocationTargetException e) {
                throw e.getCause(); // ném lại lỗi gốc, không bọc
              } finally {
                System.out.println("  [proxy] kết thúc " + method.getName());
              }
            });
    return iface.cast(proxy);
  }

  /** Protection proxy viết tay: kiểm quyền trước khi cho gọi. */
  static final class OrganizerOnlyBookingService implements BookingService {
    private final BookingService target;
    private final String currentRole;

    OrganizerOnlyBookingService(BookingService target, String currentRole) {
      this.target = target;
      this.currentRole = currentRole;
    }

    private void check() {
      if (!"ORGANIZER".equals(currentRole)) {
        throw new SecurityException("Chỉ người tổ chức được hủy hàng loạt");
      }
    }

    @Override
    public void cancel(String bookingId) {
      target.cancel(bookingId); // khách tự hủy vé của mình: cho qua (M7 sẽ kiểm chủ sở hữu)
    }

    @Override
    public void cancelAll(List<String> bookingIds) {
      check();
      target.cancelAll(bookingIds);
    }
  }

  public static void main(String[] args) {
    BookingService service = tracing(BookingService.class, new RealBookingService());

    System.out.println("gọi cancel(b1):");
    service.cancel("b1");

    System.out.println("gọi cancelAll([b2, b3]):");
    service.cancelAll(List.of("b2", "b3"));

    System.out.println("lớp của proxy: " + service.getClass().getSimpleName().startsWith("$Proxy"));

    BookingService guarded = new OrganizerOnlyBookingService(new RealBookingService(), "CUSTOMER");
    try {
      guarded.cancelAll(List.of("b4"));
    } catch (SecurityException e) {
      System.out.println("bị chặn: " + e.getMessage());
    }
  }
}
```

Kết quả (đã chạy thật):

```
gọi cancel(b1):
  [proxy] bắt đầu cancel
    hủy b1
  [proxy] kết thúc cancel
gọi cancelAll([b2, b3]):
  [proxy] bắt đầu cancelAll
    hủy b2
    hủy b3
  [proxy] kết thúc cancelAll
lớp của proxy: true
bị chặn: Chỉ người tổ chức được hủy hàng loạt
```

**Nhìn kỹ đoạn `cancelAll`.** Proxy in "bắt đầu cancelAll" nhưng **không in** "bắt đầu cancel" cho `b2` và `b3`, dù `cancelAll` có gọi `cancel` hai lần. Lý do:

```
 bên gọi ──► [proxy] ──► RealBookingService.cancelAll()
                              │
                              └──► this.cancel("b2")     ← "this" là RealBookingService,
                                                            KHÔNG phải proxy. Proxy không biết.
```

Proxy chỉ chặn được những lời gọi **đi qua nó**. Khi đối tượng thật tự gọi method của chính nó, lời gọi đi thẳng, không vòng ra ngoài.

### 5.5. Hệ quả ở M3: bẫy "self-invocation" của Spring

Spring Boot dùng đúng cơ chế này. Khi bạn đánh dấu `@Transactional` hay `@Cacheable` trên method của một bean, Spring **không sửa class của bạn**. Nó tạo một proxy bọc bean (proxy động của JDK nếu dựa trên interface, hoặc lớp con sinh bằng CGLIB; Spring Boot mặc định dùng CGLIB), rồi tiêm **proxy** vào những chỗ cần bean đó. Proxy mở transaction trước lời gọi và commit/rollback sau.

Vì vậy, nếu `cancelAll` (không có `@Transactional`) gọi `this.cancel(id)` (có `@Transactional`), thì **không có transaction nào được mở**: đúng như `[proxy]` không in gì cho `b2`, `b3` ở trên. Tài liệu Spring gọi đây là *self-invocation* trong mục "Understanding AOP Proxies". Bài [G4.06](../gd4-backend/06-transaction.md) nói cách xử lý; điều quan trọng ở đây là bạn **hiểu vì sao**, để khi gặp bug "transaction không rollback" bạn biết nghi ngờ chỗ nào.

### 5.6. Giá phải trả và khi nào KHÔNG dùng

**Giá:**
- **Phép màu ẩn.** Đọc class `RealBookingService` bạn không thấy transaction, không thấy kiểm quyền. Người mới đọc code sẽ không biết hành vi thật cho tới khi biết có proxy.
- **Self-invocation** như trên.
- **Proxy từ xa giả vờ là lời gọi cục bộ.** `gateway.charge(...)` trông rẻ như gọi method, nhưng thật ra có thể mất 2 giây, có thể timeout, có thể không biết đã thu tiền hay chưa. Proxy từ xa che **độ trễ** và **lỗi mạng**, là hai thứ không nên che. Vì vậy port `PaymentGateway` ở mục 8 khai báo rõ lỗi "không rõ kết quả".
- Proxy động dựa trên **reflection**, chậm hơn lời gọi trực tiếp một chút, và chỉ chặn được method có trong **interface**.

**Không dùng khi:**
- Kiểm tra quyền phụ thuộc vào **dữ liệu nghiệp vụ** (ví dụ "chỉ chủ booking được hủy booking của mình"). Proxy chỉ thấy tham số, không hiểu nghiệp vụ; kiểm tra kiểu này thường phải nằm trong use case.
- Chỉ có một lớp, một method cần kiểm soát. Viết `if` ở đầu method là rõ ràng hơn.

---

## 6. Bốn pattern: giống nhau ở cấu trúc, khác nhau ở ý định

Nhìn code, Adapter, Decorator và Proxy gần như **y hệt**: một lớp giữ tham chiếu tới lớp khác và chuyển tiếp lời gọi. Vậy phân biệt bằng gì? Bằng **câu hỏi mà nó trả lời**.

| | Adapter | Decorator | Proxy | Facade |
|---|---|---|---|---|
| **Ý định** | **Đổi** interface cho khớp | **Thêm** hành vi | **Kiểm soát** truy cập | **Đơn giản hóa** nhiều lớp thành một cửa |
| Interface bên ngoài so với bên trong | **Khác** nhau | **Giống** nhau | **Giống** nhau | Mới, đơn giản hơn |
| Bọc bao nhiêu đối tượng | Một | Một | Một | **Nhiều** |
| Xếp chồng nhiều lớp | Hiếm | **Thường xuyên** | Có thể | Không |
| Ai quyết định tạo đối tượng thật | Bên ngoài truyền vào | Bên ngoài truyền vào | Có thể **tự tạo** (lazy) | Bên ngoài truyền vào |
| Ví dụ JDK | `InputStreamReader`, `Arrays.asList` | `BufferedReader`, `Collections.synchronizedList` | `java.lang.reflect.Proxy` | `java.net.http.HttpClient` (che socket, TLS, HTTP/2) |
| Ví dụ TicketHub | `PayNowPaymentAdapter`, lệnh picocli | `CachingEventRepository`, `RetryingPaymentGateway` | `@Transactional`, kiểm quyền M7, client Payment service M8 | Use case `ConfirmBooking` |

**Mẹo nhớ một câu:** Adapter **đổi** hình dạng, Decorator **thêm** việc, Proxy **canh** cửa, Facade **gom** cửa.

**Ranh giới không phải lúc nào cũng rõ.** `CachingEventRepository` có thể gọi là decorator (thêm hành vi cache) hoặc proxy (kiểm soát việc truy cập DB). Cả hai cách gọi đều được chấp nhận. Khi review code, **nói rõ ý định** quan trọng hơn cãi nhau tên pattern.

Pattern cấu trúc thứ năm đáng biết tên: **Composite**: xử lý **một phần tử** và **một nhóm phần tử** theo cùng một interface (file và thư mục đều có `size()`). Nếu sau này `Zone` có khu con (khu VIP chia thành VIP-trái, VIP-phải) và cần `capacity()` cho cả khu lẫn khu con, đó là Composite. M0 chưa cần.

---

## 7. Luyện tập

Viết vào file nháp ngoài repo, chạy bằng `java TenFile.java`. Mắc kẹt quá 20 phút thì mở gợi ý; vẫn kẹt mới mở lời giải. Đã mở lời giải thì xóa code, đợi 10 phút, tự viết lại.

### Bài 1 (giấy bút): dự đoán thứ tự

Dùng các lớp ở mục 3.5. Lắp `c = new LoggingEventRepository(new CachingEventRepository(new LoggingEventRepository(real)))` (hai lớp log, cache ở giữa). `real` đã có `e1`. Gọi `c.findById(e1)` **hai lần**. Viết ra các dòng được in (không tính dòng `lần 1 -> ...`).

<details>
<summary>Đáp án</summary>

```
    [LOG] findById(e1)       ← lần 1: log ngoài
  [CACHE] trượt e1
    [LOG] findById(e1)       ← log trong (chỉ chạy khi cache trượt)
      [DB] đọc e1
    [LOG] findById(e1)       ← lần 2: log ngoài
  [CACHE] trúng e1           ← dừng ở đây, log trong không chạy
```

Log ngoài đếm lời gọi của ứng dụng (2), log trong đếm lời gọi xuống DB (1). Đây chính là cách đo **tỉ lệ trúng cache** (cache hit ratio): 1 − 1/2 = 50%.

</details>

### Bài 2: decorator đo thời gian

Viết `TimingEventRepository` in ra `findById(e1) mất X µs` và `save(e1) mất X µs` sau mỗi lời gọi. Yêu cầu: **vẫn in** kể cả khi lớp bên trong ném exception.

Tự kiểm tra: số µs là bao nhiêu thì không quan trọng (máy mỗi người một khác); quan trọng là có đúng 2 dòng cho 1 lần `save` và 1 lần `findById`, và giá trị trả về không đổi.

### Bài 3: hai adapter SMS

Port của TicketHub:

```java
record PhoneNumber(String e164) {}   // ví dụ "+84901234567"
interface SmsSender { void send(PhoneNumber to, String text); }
```

Hai nhà cung cấp (bạn không sửa được):
- **Alpha:** `void sendMessage(String msisdn, String body)`, số **không có dấu +**: `84901234567`.
- **Beta:** `void push(BetaPayload p)` với `record BetaPayload(String localPhone, List<String> parts)`: số dạng trong nước `0901234567`, nội dung **cắt sẵn** thành các phần tối đa 160 ký tự.

Viết `AlphaSmsAdapter` và `BetaSmsAdapter`. Tự kiểm tra: gửi `"x".repeat(350)` tới `+84901234567` qua Beta thì payload có `localPhone = 0901234567` và độ dài các phần là `[160, 160, 30]`.

### Bài 4: proxy động đếm lời gọi

Viết `CallCounter` có method `<T> T wrap(Class<T> iface, T target)` trả về proxy đếm số lần gọi mỗi method, và `Map<String, Integer> counts()`. Tự kiểm tra: bọc `InMemoryEventRepository`, gọi `save` 1 lần, `findById` 3 lần → `counts()` là `{findById=3, save=1}` (dùng `TreeMap` để thứ tự in cố định).

### Bài 5 (suy nghĩ): gọi tên pattern

Mỗi dòng sau là pattern nào? Giải thích bằng **ý định**.
(a) `Arrays.asList(array)`. (b) `Collections.unmodifiableList(list)`. (c) `new BufferedInputStream(new FileInputStream(f))`. (d) Lớp `TicketHubApp` tạo mọi đối tượng và nối chúng với nhau. (e) Một lớp `PaymentServiceClient` cài `PaymentGateway` bằng cách gửi HTTP tới Payment service (M8).

<details>
<summary>💡 Gợi ý</summary>

- **Bài 2:** `long start = System.nanoTime(); try { return inner.findById(id); } finally { ... }`. Khối `finally` chạy cả khi có exception.
- **Bài 3:** `"+84901234567".substring(1)` bỏ dấu +; `"0" + e164.substring(3)` đổi `+84` thành `0`. Cắt chuỗi: vòng `for (int i = 0; i < text.length(); i += 160)` với `Math.min`.
- **Bài 4:** dùng lại khung `tracing` ở mục 5.4; trong handler gọi `counts.merge(method.getName(), 1, Integer::sum)`.

</details>

<details>
<summary>🔑 Lời giải Bài 2–4 (chỉ mở sau khi tự làm)</summary>

```java
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

public class StructuralPractice {

  record EventId(String value) {}

  record Event(EventId id, String name) {}

  interface EventRepository {
    Optional<Event> findById(EventId id);

    void save(Event event);
  }

  static final class InMemoryEventRepository implements EventRepository {
    private final Map<EventId, Event> store = new HashMap<>();

    @Override
    public Optional<Event> findById(EventId id) {
      return Optional.ofNullable(store.get(id));
    }

    @Override
    public void save(Event event) {
      store.put(event.id(), event);
    }
  }

  // ---------- Bài 2: TimingEventRepository ----------
  static final class TimingEventRepository implements EventRepository {
    private final EventRepository inner;

    TimingEventRepository(EventRepository inner) {
      this.inner = inner;
    }

    @Override
    public Optional<Event> findById(EventId id) {
      long start = System.nanoTime();
      try {
        return inner.findById(id);
      } finally {
        report("findById(" + id.value() + ")", start);
      }
    }

    @Override
    public void save(Event event) {
      long start = System.nanoTime();
      try {
        inner.save(event);
      } finally {
        report("save(" + event.id().value() + ")", start);
      }
    }

    private static void report(String call, long startNanos) {
      long micros = (System.nanoTime() - startNanos) / 1_000;
      System.out.println(call + " mất " + micros + " µs");
    }
  }

  // ---------- Bài 3: SMS adapter ----------
  /** Số điện thoại dạng E.164, ví dụ +84901234567. */
  record PhoneNumber(String e164) {
    PhoneNumber {
      if (!e164.matches("\\+84[0-9]{9}")) {
        throw new IllegalArgumentException("Số không hợp lệ: " + e164);
      }
    }
  }

  interface SmsSender {
    void send(PhoneNumber to, String text);
  }

  /** Nhà cung cấp Alpha: số không có dấu +, ví dụ 84901234567. */
  static final class AlphaSmsClient {
    final List<String> log = new ArrayList<>();

    void sendMessage(String msisdn, String body) {
      log.add(msisdn + ": " + body);
    }
  }

  /** Nhà cung cấp Beta: số dạng trong nước 0901234567, nội dung cắt sẵn thành từng phần ≤ 160 ký tự. */
  record BetaPayload(String localPhone, List<String> parts) {}

  static final class BetaSmsClient {
    final List<BetaPayload> log = new ArrayList<>();

    void push(BetaPayload payload) {
      log.add(payload);
    }
  }

  static final class AlphaSmsAdapter implements SmsSender {
    private final AlphaSmsClient client;

    AlphaSmsAdapter(AlphaSmsClient client) {
      this.client = client;
    }

    @Override
    public void send(PhoneNumber to, String text) {
      client.sendMessage(to.e164().substring(1), text); // bỏ dấu +
    }
  }

  static final class BetaSmsAdapter implements SmsSender {
    static final int PART_LENGTH = 160;
    private final BetaSmsClient client;

    BetaSmsAdapter(BetaSmsClient client) {
      this.client = client;
    }

    @Override
    public void send(PhoneNumber to, String text) {
      String local = "0" + to.e164().substring(3); // +84 → 0
      client.push(new BetaPayload(local, split(text)));
    }

    static List<String> split(String text) {
      List<String> parts = new ArrayList<>();
      for (int i = 0; i < text.length(); i += PART_LENGTH) {
        parts.add(text.substring(i, Math.min(text.length(), i + PART_LENGTH)));
      }
      return parts;
    }
  }

  // ---------- Bài 4: proxy động đếm số lần gọi ----------
  static final class CallCounter {
    private final Map<String, Integer> counts = new TreeMap<>();

    <T> T wrap(Class<T> iface, T target) {
      Object proxy =
          Proxy.newProxyInstance(
              iface.getClassLoader(),
              new Class<?>[] {iface},
              (self, method, args) -> {
                counts.merge(method.getName(), 1, Integer::sum);
                try {
                  return method.invoke(target, args);
                } catch (InvocationTargetException e) {
                  throw e.getCause();
                }
              });
      return iface.cast(proxy);
    }

    Map<String, Integer> counts() {
      return counts;
    }
  }

  public static void main(String[] args) {
    EventRepository timed = new TimingEventRepository(new InMemoryEventRepository());
    timed.save(new Event(new EventId("e1"), "Rock Night"));
    System.out.println(timed.findById(new EventId("e1")).orElseThrow().name());

    PhoneNumber phone = new PhoneNumber("+84901234567");
    AlphaSmsClient alpha = new AlphaSmsClient();
    new AlphaSmsAdapter(alpha).send(phone, "Ve A1 da xac nhan");
    System.out.println(alpha.log);

    BetaSmsClient beta = new BetaSmsClient();
    new BetaSmsAdapter(beta).send(phone, "x".repeat(350));
    BetaPayload p = beta.log.get(0);
    System.out.println(p.localPhone() + " " + p.parts().stream().map(String::length).toList());

    CallCounter counter = new CallCounter();
    EventRepository counted = counter.wrap(EventRepository.class, new InMemoryEventRepository());
    counted.save(new Event(new EventId("e1"), "Rock Night"));
    counted.findById(new EventId("e1"));
    counted.findById(new EventId("e1"));
    counted.findById(new EventId("e2"));
    System.out.println(counter.counts());
    System.out.println(counted.getClass().getName());
  }
}
```

Kết quả khi chạy (số µs khác nhau mỗi lần):

```
save(e1) mất 4227 µs
findById(e1) mất 385 µs
Rock Night
[84901234567: Ve A1 da xac nhan]
0901234567 [160, 160, 30]
{findById=3, save=1}
$Proxy0
```

Hai điều đáng để ý:
- Lần gọi đầu tiên chậm hơn hẳn (`save` mất vài ms) vì JVM còn đang nạp lớp và chưa tối ưu code. Đây là lý do **không đo hiệu năng bằng một lần chạy**; bài load test ở M8 sẽ có "khởi động" (warm-up) trước khi đo.
- Tên lớp `$Proxy0` là lớp JVM **sinh ra lúc chạy**, không có trong mã nguồn của bạn. Với interface public trong module có tên, bạn sẽ thấy dạng `jdk.proxy1.$Proxy0`.

</details>

<details>
<summary>🔑 Đáp án Bài 5</summary>

- (a) **Adapter**: biến một mảng thành `List` (đổi interface). Ghi đè phần tử qua list thì mảng cũng đổi, vì không có bản sao.
- (b) Thường gọi là **Proxy bảo vệ** (chặn các method sửa đổi, ném `UnsupportedOperationException`) hoặc decorator. Ý định là **kiểm soát truy cập** nên gọi proxy sát hơn.
- (c) **Decorator**: `BufferedInputStream` là một `InputStream` bọc một `InputStream`, thêm bộ đệm.
- (d) Không phải pattern cấu trúc: đó là **composition root** ([G3.02](02-dependency-injection.md)).
- (e) **Remote proxy**, đồng thời là **adapter** (đổi lời gọi method thành HTTP request). Một lớp có thể đóng hai vai.

</details>

---

## 8. Áp dụng vào TicketHub: cổng thanh toán cho M2–M3

Đây chưa phải story của M0. Phần này giúp bạn chuẩn bị khi **M2** yêu cầu thiết kế module Payment trong modular monolith (Event, Booking, Payment, User, Notification) và **M3** cài đặt thật. Mình đi qua các quyết định thiết kế; code đầy đủ ở cuối, trong `<details>`.

### 8.1. Quyết định 1: port nói ngôn ngữ của ai?

Port `PaymentGateway` nằm ở `application/port`, dùng `Money` và `BookingId` của TicketHub. **Không** có tham số `amountMinor`, không có `Map<String, String> metadata`. Mọi chuyển đổi nằm trong adapter (mục 2.3).

Phương án đã cân nhắc: dùng thẳng SDK trong use case (mục 1.1, loại vì 5 lý do); dùng một thư viện "thanh toán đa nhà cung cấp" có sẵn (cân nhắc lại ở M8 khi có nhà cung cấp thứ hai, ở M3 là YAGNI).

### 8.2. Quyết định 2: "bị từ chối" và "không rõ kết quả" là hai chuyện khác nhau

| Tình huống | Tiền đã bị trừ chưa? | Biểu diễn | Use case làm gì |
|---|---|---|---|
| Thành công | Rồi | `ChargeResult.Charged(paymentRef)` | Tạo booking |
| Thẻ bị từ chối | **Chắc chắn chưa** | `ChargeResult.Declined(reason)` (giá trị trả về) | Báo khách, ghế vẫn giữ tới hết TTL |
| Timeout, mất mạng, 5xx | **Không biết** | `PaymentUnavailableException` | Thử lại với **cùng** idempotency key, hoặc hỏi lại trạng thái |

Bị từ chối là chuyện **bình thường** của nghiệp vụ, nên trả về bằng giá trị (`sealed interface` buộc bên gọi xử lý cả hai nhánh bằng `switch`). Không rõ kết quả là chuyện **bất thường**, nên ném exception. Nhầm hai loại này là nguồn gốc của lỗi "khách bị trừ tiền mà không có vé".

### 8.3. Quyết định 3: idempotency key lấy từ đâu?

Lấy từ thứ **không đổi giữa các lần thử**: `"booking-" + bookingId`. Không dùng `UUID.randomUUID()` mỗi lần gọi. Đọc thêm [G4.12 Idempotency](../gd4-backend/12-idempotency-retry.md): cùng ý tưởng với yêu cầu "confirm hai lần không tạo hai booking" của SEAT-04.

### 8.4. Quyết định 4: thêm retry bằng decorator, không sửa adapter

`RetryingPaymentGateway` bọc **bất kỳ** `PaymentGateway` nào: adapter PayNow, adapter nhà cung cấp thứ hai, hay client Payment service ở M8. Chỉ thử lại khi gặp `PaymentUnavailableException`, **không bao giờ** thử lại khi `Declined` (thẻ không đủ tiền thì thử 3 lần vẫn không đủ). Retry chỉ an toàn **vì có** idempotency key (quyết định 3): hai quyết định này đi cùng nhau.

Lắp ở composition root:

```java
PaymentGateway gateway = new TimingPaymentGateway(new RetryingPaymentGateway(new PayNowPaymentAdapter(client), 3));
```

(`TimingPaymentGateway` để bạn tự viết, giống Bài 2.)

### 8.5. Quyết định 5: test bằng adapter giả

Unit test của use case dùng `FakePaymentGateway` (một test double, [G5.01](../gd5-kiem-thu/01-unit-test.md)), cài cùng port, điều khiển được: "lần gọi tới lỗi mạng", "từ chối mọi thẻ". Adapter thật được kiểm bằng **integration test** với sandbox của nhà cung cấp ở M4 ([G5.03](../gd5-kiem-thu/03-integration-test.md)).

### 8.6. Test case cần viết

| # | Given | When | Then |
|---|---|---|---|
| 1 | Fake lỗi mạng 2 lần đầu; retry tối đa 3 | `charge` | Trả `Charged`, fake nhận **3** request **cùng** key |
| 2 | Fake lỗi mạng 3 lần; retry tối đa 3 | `charge` | Ném `PaymentUnavailableException` |
| 3 | Fake từ chối mọi thẻ | `charge` | Trả `Declined`, fake nhận **đúng 1** request (không retry) |
| 4 | Đã `charge` thành công với key K | `charge` lại với key K | Cùng `paymentRef`, không thu lần hai |
| 5 | Adapter, `Money("12.50", USD)` | `toMinorUnits` | `1250` |
| 6 | Adapter, `Money("500000", VND)` | `toMinorUnits` | `500000` |
| 7 | Adapter, client ném mã 51 | `charge` | `Declined("Thẻ không đủ tiền")`, không lọt `PayNowException` |
| 8 | `new RetryingPaymentGateway(x, 0)` | tạo | Ném `IllegalArgumentException` |

### 8.7. Ghi chú cho PR hoặc ADR

```markdown
### Thiết kế cổng thanh toán
- Port `PaymentGateway` (application/port) dùng Money/BookingId; adapter `PayNowPaymentAdapter`
  (infrastructure) lo đổi đơn vị (minor units), đổi mã lỗi, gắn idempotency key.
- Declined là giá trị trả về (nghiệp vụ); PaymentUnavailableException nghĩa là KHÔNG RÕ kết quả.
- Retry bằng decorator, chỉ khi không rõ kết quả, luôn cùng idempotency key "booking-{id}".
- Đã cân nhắc: gọi thẳng SDK (khó test, rò rỉ mã lỗi), class adapter (lộ API của SDK).
```

### 8.8. Lời giải tham khảo

<details>
<summary>🔑 Port, fake và decorator retry (chỉ mở sau khi tự làm)</summary>

```java
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PaymentSolution {

  record Money(BigDecimal amount, Currency currency) {
    static Money vnd(long amount) {
      return new Money(BigDecimal.valueOf(amount), Currency.getInstance("VND"));
    }
  }

  record BookingId(String value) {}

  // ===== application/port =====

  record ChargeRequest(BookingId booking, Money amount, String idempotencyKey) {
    static ChargeRequest forBooking(BookingId booking, Money amount) {
      return new ChargeRequest(booking, amount, "booking-" + booking.value());
    }
  }

  sealed interface ChargeResult permits ChargeResult.Charged, ChargeResult.Declined {
    record Charged(String paymentRef) implements ChargeResult {}

    record Declined(String reason) implements ChargeResult {}
  }

  /** Không biết tiền đã bị trừ hay chưa (timeout, mất mạng). Khác hẳn "bị từ chối". */
  static final class PaymentUnavailableException extends RuntimeException {
    PaymentUnavailableException(String message, Throwable cause) {
      super(message, cause);
    }
  }

  interface PaymentGateway {
    /**
     * Thu tiền cho một booking.
     *
     * @throws PaymentUnavailableException nếu không rõ kết quả; gọi lại với CÙNG idempotencyKey
     */
    ChargeResult charge(ChargeRequest request);
  }

  // ===== test double: dùng trong unit test của use case =====

  static final class FakePaymentGateway implements PaymentGateway {
    final List<ChargeRequest> requests = new ArrayList<>();
    private final Map<String, ChargeResult> byKey = new HashMap<>();
    private int failuresLeft;
    private boolean declineAll;

    void failNextCalls(int n) {
      failuresLeft = n;
    }

    void declineAll() {
      declineAll = true;
    }

    @Override
    public ChargeResult charge(ChargeRequest request) {
      requests.add(request);
      if (failuresLeft > 0) {
        failuresLeft--;
        throw new PaymentUnavailableException("timeout (giả lập)", null);
      }
      return byKey.computeIfAbsent(
          request.idempotencyKey(),
          k ->
              declineAll
                  ? new ChargeResult.Declined("Thẻ không đủ tiền")
                  : new ChargeResult.Charged("fake-" + byKey.size()));
    }
  }

  // ===== decorator: thử lại khi không rõ kết quả =====

  static final class RetryingPaymentGateway implements PaymentGateway {
    private final PaymentGateway inner;
    private final int maxAttempts;

    RetryingPaymentGateway(PaymentGateway inner, int maxAttempts) {
      if (maxAttempts < 1) {
        throw new IllegalArgumentException("maxAttempts phải ≥ 1");
      }
      this.inner = inner;
      this.maxAttempts = maxAttempts;
    }

    @Override
    public ChargeResult charge(ChargeRequest request) {
      PaymentUnavailableException last = null;
      for (int attempt = 1; attempt <= maxAttempts; attempt++) {
        try {
          return inner.charge(request); // CÙNG request, CÙNG idempotencyKey
        } catch (PaymentUnavailableException e) {
          last = e;
        }
      }
      throw last;
    }
  }

  public static void main(String[] args) {
    FakePaymentGateway fake = new FakePaymentGateway();
    PaymentGateway gateway = new RetryingPaymentGateway(fake, 3);
    ChargeRequest req = ChargeRequest.forBooking(new BookingId("b-1"), Money.vnd(1_000_000));

    fake.failNextCalls(2);
    System.out.println(gateway.charge(req) + " sau " + fake.requests.size() + " lần gọi");

    System.out.println(gateway.charge(req) + " (gọi lại, vẫn cùng mã)");

    fake.failNextCalls(3);
    try {
      gateway.charge(ChargeRequest.forBooking(new BookingId("b-2"), Money.vnd(500_000)));
    } catch (PaymentUnavailableException e) {
      System.out.println("hết lượt thử: " + e.getMessage());
    }

    FakePaymentGateway poor = new FakePaymentGateway();
    poor.declineAll();
    System.out.println(new RetryingPaymentGateway(poor, 3).charge(req) + " sau " + poor.requests.size() + " lần gọi");
  }
}
```

Kết quả (đã chạy thật):

```
Charged[paymentRef=fake-0] sau 3 lần gọi
Charged[paymentRef=fake-0] (gọi lại, vẫn cùng mã)
hết lượt thử: timeout (giả lập)
Declined[reason=Thẻ không đủ tiền] sau 1 lần gọi
```

Ở M3 thật, retry còn cần **chờ giữa các lần thử** (backoff, tăng dần thời gian chờ) để không dội thêm tải vào nhà cung cấp đang quá tải. Đây là chủ đề của [G9.04](../gd9-system-design/04-rate-limiting-resilience.md); thư viện như Resilience4j làm sẵn việc này.

</details>

---

## 9. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Để class/exception của thư viện ngoài lọt vào domain hoặc use case | Đổi nhà cung cấp phải sửa nghiệp vụ; test cần thư viện thật | Bọc trong adapter ở `infrastructure`, port ở `application/port` |
| Adapter chỉ đổi tên method, quên đổi đơn vị | `12.50 USD` thành `12` cent hoặc exception (mục 1.1) | Kiểm đủ bốn thứ: đơn vị, kiểu, kết quả, lỗi |
| Thiết kế port theo hình dạng SDK (`amountMinor`, `metadata`) | Port rò rỉ, đổi nhà cung cấp vẫn đau | Port nói ngôn ngữ TicketHub |
| Thêm cache/log bằng cách sửa lớp gốc hoặc kế thừa | Vi phạm SRP; tổ hợp lớp con bùng nổ (mục 3.2) | Decorator, lắp ở composition root |
| Không để ý thứ tự lắp decorator | Log/đo sai thứ mình muốn đo (mục 3.6) | Vẽ "củ hành", ghi rõ thứ tự trong code lắp |
| Cache aggregate có trạng thái thay đổi trong bộ nhớ khi chạy nhiều instance | Instance này bán ghế, instance kia vẫn báo trống | Không cache dữ liệu đổi liên tục, hoặc dùng cache dùng chung có invalidation ([G4.10](../gd4-backend/10-caching-redis.md)) |
| Facade chứa `if` nghiệp vụ | Thành God class; luật bị chép ở nhiều nơi | Luật vào domain, facade chỉ điều phối |
| Gọi `this.method()` có `@Transactional` và tưởng có transaction | Self-invocation không đi qua proxy (mục 5.4–5.5) | Gọi qua bean khác, hoặc đặt `@Transactional` ở method được gọi từ bên ngoài |
| Retry khi bị từ chối, hoặc retry mà mỗi lần một key mới | Từ chối thì retry vô ích; key mới thì thu tiền hai lần | Chỉ retry khi "không rõ kết quả", luôn cùng key |
| Tranh cãi "đây là decorator hay proxy" trong review | Cấu trúc giống nhau, ranh giới mờ | Nói rõ ý định trong tên lớp và javadoc |

---

## 10. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Decorator và Proxy có cấu trúc giống hệt nhau. Phân biệt thế nào?</summary>

Giống: cùng cài interface với đối tượng được bọc, giữ tham chiếu tới nó, chuyển tiếp lời gọi. Khác ở **ý định**: decorator **thêm hành vi** (log, cache, nén), thường được xếp chồng, và đối tượng thật do bên ngoài truyền vào. Proxy **kiểm soát truy cập** (kiểm quyền, khởi tạo lười, gọi từ xa, transaction), có thể tự tạo hoặc tự quyết định có gọi đối tượng thật hay không. Một ví dụ cụ thể: `@Transactional` của Spring là proxy; `BufferedReader` là decorator.

</details>

<details>
<summary><b>Q2.</b> Vì sao <code>@Transactional</code> không có tác dụng khi gọi từ một method khác trong cùng class?</summary>

Spring áp `@Transactional` bằng cách tạo **proxy** bọc bean và tiêm proxy vào nơi cần dùng. Transaction được mở trong proxy, trước khi chuyển lời gọi vào bean thật. Khi method A của bean gọi `this.b()`, `this` là bean thật, không phải proxy, nên lời gọi không đi qua proxy và không có transaction nào cho B. Cách xử lý: tách B sang một bean khác, hoặc đặt `@Transactional` ở A (method được gọi từ ngoài vào).

</details>

<details>
<summary><b>Q3.</b> Adapter và Facade khác nhau ra sao? Cả hai đều "bọc" và "đổi interface".</summary>

Adapter làm cho **một** interface có sẵn **khớp** với một interface mà bên gọi **đã định sẵn** (interface đích có trước, adapter phải theo). Facade **tạo ra** một interface **mới, đơn giản hơn** cho **nhiều** lớp phía sau. Adapter giải quyết "không khớp", facade giải quyết "quá phức tạp".

</details>

<details>
<summary><b>Q4.</b> Thiết kế việc tích hợp một cổng thanh toán bên thứ ba sao cho dễ đổi nhà cung cấp và dễ test.</summary>

Port `PaymentGateway` do ứng dụng định nghĩa, nói bằng ngôn ngữ nghiệp vụ. Adapter cho từng nhà cung cấp ở tầng infrastructure, lo đổi đơn vị, kiểu, mã lỗi. Phân biệt rõ "bị từ chối" (giá trị trả về) với "không rõ kết quả" (exception), gắn idempotency key ổn định để retry an toàn. Retry, timeout, đo thời gian thêm bằng decorator. Unit test dùng fake cài cùng port; adapter thật kiểm bằng integration test với sandbox. Nếu người phỏng vấn hỏi thêm: webhook xác nhận thanh toán là adapter chiều vào, cần kiểm chữ ký (M7).

</details>

<details>
<summary><b>Q5.</b> Khi nào decorator trở thành gánh nặng?</summary>

Khi interface có nhiều method mà decorator chỉ quan tâm một hai cái (phải viết nhiều method chuyển tiếp trơn), khi cần áp cùng một việc lên rất nhiều interface (dùng proxy động/AOP thay vì viết tay), khi code phụ thuộc vào danh tính hoặc kiểu cụ thể (`==`, `instanceof`, ép kiểu) vì decorator đổi danh tính, và khi xếp quá nhiều lớp làm stack trace và thứ tự khó hiểu.

</details>

---

## 11. Ôn tập

### 11.1. Tóm tắt

- Cả bốn pattern đều đặt **một đối tượng ở giữa**; khác nhau ở **ý định**: Adapter **đổi** hình dạng, Decorator **thêm** việc, Proxy **canh** cửa, Facade **gom** cửa.
- **Adapter:** port do TicketHub định nghĩa (DIP); adapter dịch đơn vị, kiểu, kết quả, lỗi. Trong hexagonal, mọi thứ ở `infrastructure` là adapter.
- **Decorator:** vừa **là** vừa **có** cùng interface, nên xếp chồng được. Thứ tự lắp quyết định hành vi. Tránh bùng nổ lớp con.
- **Facade:** một cửa cho nhiều lớp. Use case của TicketHub là facade cho domain. Chỉ điều phối, không chứa luật.
- **Proxy:** kiểm quyền, khởi tạo lười, gọi từ xa, transaction. Java có `java.lang.reflect.Proxy`; Spring dùng proxy cho `@Transactional`, nên self-invocation không có transaction.
- Không dùng khi: bọc code của chính mình (sửa luôn), chỉ một chỗ cần (viết thẳng), facade một dòng (thừa).

### 11.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Adapter dịch bốn thứ gì? | Đơn vị, kiểu dữ liệu, kết quả, lỗi |
| Ai định nghĩa interface trong Adapter theo kiểu hexagonal? | Lõi ứng dụng (port ở `application/port`) |
| Hình dạng đặc trưng của decorator trong class diagram? | Vừa `..|>` vừa `-->` tới cùng một interface |
| `Caching(Logging(db))`: log đếm cái gì? | Số lần xuống DB (chỉ khi cache trượt) |
| Vì sao không kế thừa để thêm log + cache? | 2ⁿ tổ hợp lớp con, mỗi repository gốc một bộ |
| `InputStreamReader` là pattern gì? | Adapter (byte stream → char reader) |
| `BufferedReader` là pattern gì? | Decorator |
| Proxy động của Java sinh ra cái gì? | Một lớp mới lúc chạy cài interface, mọi lời gọi qua một `InvocationHandler` |
| Vì sao `this.method()` không qua proxy? | `this` là đối tượng thật, không phải proxy |
| Facade khác use case ở đâu trong TicketHub? | Không khác: use case chính là facade cho domain |
| Khi nào được retry thanh toán? | Chỉ khi không rõ kết quả, và luôn với cùng idempotency key |

### 11.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người không học lập trình: **"Vì sao TicketHub có thể đổi từ cổng thanh toán A sang cổng B mà không phải sửa phần tính tiền và đặt vé?"** Nếu bạn dùng được hình ảnh cục chuyển đổi ổ cắm và giải thích được vì sao "phích cắm" là do TicketHub chọn, bạn đã hiểu Adapter. Thêm thử thách: giải thích vì sao "ly cà phê thêm sữa thêm kem" khác "thư ký giám đốc".

### 11.4. Luyện thêm

- refactoring.guru có trang riêng cho từng pattern (Adapter, Decorator, Facade, Proxy) với sơ đồ và ví dụ Java: đọc rồi so với bảng ở mục 6.
- Mở mã nguồn `java.io.BufferedReader` và `java.io.InputStreamReader` trong IDE (Ctrl+Click, xem [G1.07](../gd1-cong-cu/07-ide-debugger.md)), tìm trường giữ đối tượng bên trong.
- Đọc javadoc của `java.lang.reflect.Proxy` và `InvocationHandler`, rồi viết lại Bài 4 không nhìn lời giải.

## Đọc thêm

- Gamma, Helm, Johnson, Vlissides, *Design Patterns: Elements of Reusable Object-Oriented Software* (GoF, 1994), chương 4 "Structural Patterns": mỗi pattern có mục *Intent*, *Applicability*, *Consequences*; đọc kỹ phần *Consequences* (chính là phần trade-off).
- Freeman & Robson, *Head First Design Patterns* (2nd ed.), chương 3 (Decorator), chương 7 (Adapter và Facade), chương 11 (Proxy).
- Joshua Bloch, *Effective Java* (3rd ed.), mục 18 "Favor composition over inheritance": ví dụ `InstrumentedSet` với lớp chuyển tiếp, chính là decorator.
- Spring Framework Reference, mục "Understanding AOP Proxies": giải thích self-invocation có hình minh họa.
- Alistair Cockburn, bài viết "Hexagonal Architecture" (ports and adapters).
