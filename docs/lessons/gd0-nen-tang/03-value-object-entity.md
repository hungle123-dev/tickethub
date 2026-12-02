# G0.03 — Value object, entity và tính bất biến

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (Sprint 1–2) |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1,5 giờ · Áp dụng: 1 buổi (đọc lại DOM-02, chuẩn bị ID và `Hold` cho SEAT-01/03) |
| **Cần biết trước** | [G0.01](01-java-hien-dai.md): tham chiếu, `equals`/`hashCode`, `record` · [G0.02](02-oop.md): đóng gói, bất biến của class |
| **Dùng cho** | Đọc lại **DOM-02** (chính) · SEAT-01 (`EventId`, `Event`) · SEAT-03 (`Hold`, `HoldId`) · SEAT-04 (`Booking`, `Ticket`) |
| **Roadmap** | GĐ0 (OOP) và GĐ3 (DDD: entity, value object) |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Phân loại** một khái niệm nghiệp vụ là value object hay entity bằng ba câu hỏi, và biện luận được (kể cả khi câu trả lời là "tùy ngữ cảnh").
2. **Vẽ** sơ đồ bộ nhớ chỉ ra một aliasing bug, và **sửa** nó bằng bất biến hoặc bản sao phòng thủ.
3. **Viết** một value object bất biến đầy đủ: `record`, compact constructor, chuẩn hóa, bản sao phòng thủ theo đúng thứ tự "chép rồi mới kiểm tra".
4. **Chọn** cách định danh entity (theo tham chiếu hay theo ID), và biết khi nào **không** được ghi đè `equals`.
5. **Thiết kế** kiểu dữ liệu để trạng thái sai không biểu diễn được: ID có kiểu riêng, enum thay cho cờ `boolean`, constructor ép trạng thái đầu, sealed theo trạng thái.
6. **Viết test** chứng minh một đối tượng bất biến và một entity giữ đúng danh tính.

## Bản đồ bài học

```
 1. Ba bug ──► 2. Hai loại đối tượng ──► 3. Value object ──► 4. Aliasing bug
                                                                   │
 8. Luyện tập ◄── 7. Bên trong ◄── 6. Trạng thái sai không biểu diễn được ◄── 5. Entity
       │
       ▼
 9. Áp dụng (DOM-02, SEAT-01/03/04) ──► 10. Sai lầm ──► 11. Phỏng vấn ──► 12. Ôn tập
```

---

## 1. Bài toán: ba bug cùng một gốc

### 1.1. Bug 1: bán A1 của Rock Night, A1 của Jazz Day cũng "đã bán"

Phác thảo đầu tiên trong backlog (DOM-01) đặt `Seat` có trạng thái **bên dưới `Venue`**. Nhà hát Hòa Bình tổ chức Rock Night (01/03) và Jazz Day (05/03). Hai sự kiện dùng chung một `Venue`, nên dùng chung **các đối tượng `Seat`**:

```
Venue "Hòa Bình" ──► Seat A1 (status)
     ▲     ▲
     │     └──── Event "Jazz Day"
     └────────── Event "Rock Night"

1. Khách u1 mua A1 của Rock Night → seatA1.status = BOOKED
2. Khách u2 mở sơ đồ Jazz Day      → thấy A1 là X (đã bán), dù chưa ai mua
```

[Class diagram](../../architecture/class-diagram-m0.md) mục 3.1 ghi lại đúng bug này và cách sửa: ghế **có trạng thái** thuộc về **sự kiện**, còn `Venue` chỉ mô tả bố cục vật lý.

### 1.2. Bug 2: tăng giá VIP, giá Standard tăng theo

Một bản nháp dùng class giá **sửa được**, và hai khu dùng chung một đối tượng giá (đã chạy):

```java
MutablePrice p = new MutablePrice(500_000);
Zone standard = new Zone("Standard", p);
Zone vip      = new Zone("VIP", p);           // "VIP khởi điểm bằng Standard, lát nữa tăng"
vip.price.raise(500_000);                     // tăng giá VIP
// standard.price = 1000000 VND,  vip.price = 1000000 VND   ← Standard tăng theo!
```

### 1.3. Bug 3: `HashSet` nuốt mất một ghế

Một bạn thấy "hai ghế cùng mã thì bằng nhau" nên ghi đè `equals`/`hashCode` của ghế theo mã (đã chạy):

```java
Set<BadSeat> sold = new HashSet<>();
sold.add(new BadSeat("Rock Night", A1));
sold.add(new BadSeat("Jazz Day", A1));        // trả false: "đã có rồi"
sold.size();                                  // 1  ← vé Jazz Day A1 biến mất khỏi báo cáo
```

Với `Seat` thật của TicketHub (không ghi đè `equals`), `add` lần hai trả `true` và tập có 2 phần tử (đã chạy).

### 1.4. Gốc chung

Cả ba bug đến từ việc trả lời sai hai câu hỏi cho mỗi khái niệm:

1. **"Hai cái này khi nào là một?"** (bug 1 và 3)
2. **"Nó có được thay đổi không? Nếu đổi, ai thấy sự thay đổi?"** (bug 1 và 2)

Bài này cho bạn cách trả lời có hệ thống: chia đối tượng làm hai loại, **value object** và **entity**, mỗi loại có quy tắc riêng.

---

## 2. Hai loại đối tượng

### 2.1. Ví dụ đời thường

**Tờ tiền.** Bạn có tờ 100.000đ, tôi có tờ 100.000đ. Đổi cho nhau, ai thiệt? **Không ai.** Ta chỉ quan tâm **giá trị**. Tờ tiền rách thì bạn đổi tờ khác cùng mệnh giá; bạn không "sửa" con số trên tờ tiền.

**Xe máy.** Bạn có chiếc xe, tôi có chiếc **cùng hãng, cùng màu, cùng đời**. Đổi được không? **Không.** Mỗi chiếc có biển số, lịch sử, chủ riêng. Bạn sơn lại xe, thay lốp, nó **vẫn là chiếc xe của bạn**.

**Vé xem phim.** "Ghế G7" in trên vé là một **giá trị**: G7 ở suất 19:00 và G7 ở suất 21:00 là cùng một vị trí trong rạp. Còn **chỗ ngồi G7 của suất 19:00** là một **thứ có danh tính**: nó trống, rồi có người đặt, rồi có người ngồi, và nó khác hẳn G7 của suất 21:00.

TicketHub có đúng cặp này: `SeatCode` (G7) và `Seat` (G7 của một suất cụ thể).

### 2.2. Định nghĩa

| | **Value object** | **Entity** |
|---|---|---|
| Danh tính | Không có. Nó **là** giá trị của nó | Có, và **liên tục** suốt vòng đời |
| Hai cái bằng nhau khi | Mọi thuộc tính bằng nhau | Là **cùng một cái** (cùng đối tượng, hoặc cùng ID) |
| Thay đổi theo thời gian | **Không.** Muốn khác thì tạo cái mới | **Có.** Trạng thái đổi, danh tính giữ nguyên |
| Thay thế được bằng bản khác cùng giá trị | Có | Không |
| Thao tác | Trả về đối tượng mới, không tác dụng phụ (`Money.plus`) | Đổi trạng thái của chính nó (`Seat.hold`) |
| Java | `record` | `final class` có trường sửa được, thường không ghi đè `equals` |
| TicketHub | `SeatCode`, `Money`, các ID, `Instant`, (dự kiến) `Zone` | `Seat`, `Event`, `Hold`, `Booking`, `Ticket` |

### 2.3. Cùng một khái niệm, hai ngữ cảnh

Phân loại phụ thuộc vào **nghiệp vụ**, không phụ thuộc vào bản thân thứ đó:

| Khái niệm | Ngữ cảnh A | Ngữ cảnh B |
|---|---|---|
| Tờ tiền | Cửa hàng: **value object** (chỉ cần mệnh giá) | Ngân hàng nhà nước truy vết tiền giả: **entity** (mỗi tờ có số seri) |
| Địa chỉ | Giao hàng: **value object** (địa chỉ giống nhau là một) | Công ty điện lực quản lý đồng hồ: **entity** (mỗi địa chỉ có lịch sử lắp đặt) |
| Ghế A1 | Vị trí trong nhà hát: **value object** (`SeatCode`) | Chỗ ngồi trong một sự kiện: **entity** (`Seat`) |

### 2.4. Ba câu hỏi để quyết định

Hỏi lần lượt:

1. Nó có **thay đổi theo thời gian** mà vẫn được coi là "nó" không? Có → **entity**.
2. Hai cái **cùng mọi dữ liệu** có cần phân biệt không? Có → **entity**.
3. Còn lại → **value object**.

Khi phân vân, **nghiêng về value object**: đơn giản hơn, an toàn hơn, dễ test hơn. Một hệ thống tốt thường có **ít entity, nhiều value object**, và entity được ghép từ các value object.

> ✅ **Tự kiểm tra 2:** phân loại: (a) `Instant` thời điểm hết hạn của một lượt giữ; (b) lượt giữ ghế `Hold`; (c) `CustomerId`.
> <details><summary>Đáp án</summary>(a) Value object: hai thời điểm giống nhau là một, không ai "sửa" một thời điểm. (b) Entity: trạng thái đi từ <code>ACTIVE</code> sang <code>CONFIRMED</code> hoặc <code>EXPIRED</code> mà vẫn là lượt giữ đó; hai lượt giữ cùng khách, cùng ghế, cùng giờ vẫn là hai lượt. (c) Value object: nó là <b>giá trị</b> dùng để chỉ tới một khách hàng. Khách hàng thì là entity (ở M0 chưa có class riêng).</details>

---

## 3. Value object chi tiết

### 3.1. `Money` và `SeatCode` trong code thật

```java
public record Money(BigDecimal amount, Currency currency) { ... }
public record SeatCode(char row, int number) implements Comparable<SeatCode> { ... }
```

```java
Money.vnd(100_000).equals(Money.vnd(100_000));        // true
SeatCode.parse(" a1 ").equals(new SeatCode('A', 1));  // true
```

Thao tác của value object **trả về đối tượng mới**, không đụng vào đối tượng cũ:

```java
Money a = Money.vnd(100_000);
Money b = a.plus(Money.vnd(20_000));    // b là đối tượng MỚI: 120000 VND
System.out.println(a);                  // 100000 VND, a không đổi
```

`MoneyTest.operationsDoNotChangeOriginal` kiểm tra đúng điều này: gọi `plus` và `times` rồi khẳng định đối tượng gốc vẫn như cũ.

### 3.2. Chuẩn hóa: một giá trị, một cách viết

Người dùng gõ `a1`, `A1`, ` A1 `. Nếu ba chuỗi này thành ba `SeatCode` khác nhau, mọi phép so sánh đều sai. `SeatCode.parse` **chuẩn hóa** trước khi tạo: `strip()` bỏ khoảng trắng, `toUpperCase(Locale.ROOT)` đổi hoa. Sau đó chỉ còn một dạng duy nhất `SeatCode('A', 1)`.

`Money` làm điều tương tự với số chữ số thập phân: `10.5 USD` và `10.50 USD` đều thành `10.50 USD`, vì `BigDecimal.equals` phân biệt hai cách viết đó ([G0.01](01-java-hien-dai.md) mục 3.5).

**Nguyên tắc:** đưa giá trị về **dạng chuẩn** (canonical form) ngay khi tạo, để `equals` sinh tự động của `record` là đủ đúng. Chuẩn hóa ở nơi so sánh thì sẽ có nơi quên.

### 3.3. Value object có hành vi, không chỉ là túi dữ liệu

`Money.plus` không chỉ cộng: nó **từ chối cộng khác đơn vị tiền** (`plusRejectsDifferentCurrency`). `SeatCode` biết **so thứ tự** đúng nghiệp vụ (`A2 < A10`). Luật thuộc về giá trị nào thì đặt trong value object đó, thay vì để mọi nơi dùng tự nhớ.

### 3.4. Bất biến "nông" và bất biến "sâu"

`record` làm mọi trường `final`. Nhưng `final` chỉ khóa **tờ phiếu** ([G0.01](01-java-hien-dai.md) mục 2.1), không khóa **cái tủ**. Nếu trường là một collection sửa được, nội dung vẫn đổi được:

```java
record HoldNaive(String id, List<SeatCode> seats) {}

record HoldSafe(String id, List<SeatCode> seats) {
  HoldSafe { seats = List.copyOf(seats); }     // bản sao phòng thủ
}
```

Chạy thật, từng bước:

```
Bước 1. req = [A1, A2]   (ArrayList của người gọi, đối tượng #L)
Bước 2. naive = new HoldNaive("h1", req)   → naive.seats ──► #L
        safe  = new HoldSafe("h2", req)    → safe.seats  ──► #C (bản chép, không sửa được) [A1, A2]
Bước 3. req.add(A3)                         → #L = [A1, A2, A3]
        naive.seats() = [A1, A2, A3]   ← lượt giữ tự nhiên có thêm ghế
        safe.seats()  = [A1, A2]
Bước 4. naive.seats().add(B1)               → #L = [A1, A2, A3, B1], và req cũng thấy B1
        safe.seats().add(B1)                → UnsupportedOperationException
```

```
              ┌──────────────────────┐
req ─────────►│ #L ArrayList          │◄───────── naive.seats   (cùng một list!)
              │ [A1, A2, A3, B1]     │
              └──────────────────────┘
              ┌──────────────────────┐
safe.seats ──►│ #C list bất biến      │   (độc lập, không ai sửa được)
              │ [A1, A2]             │
              └──────────────────────┘
```

`List.copyOf`, `Set.copyOf`, `Map.copyOf` vừa **chép** (cắt liên kết với người gọi) vừa trả về collection **không sửa được** (nên getter trả thẳng ra ngoài cũng an toàn). Lưu ý: chúng ném `NullPointerException` nếu có phần tử `null`.

Bất biến sâu còn đòi hỏi **các phần tử** cũng bất biến. `SeatCode` là record bất biến, nên `List<SeatCode>` đã chép là bất biến hoàn toàn. `List<Seat>` đã chép thì không: mỗi `Seat` vẫn sửa được ([G0.02](02-oop.md) mục 2.5, rò rỉ 3).

### 3.5. Công thức bất biến

*Effective Java* mục 17 đưa ra năm quy tắc. Đối chiếu với `record`:

| Quy tắc | `record` làm sẵn? |
|---|---|
| 1. Không có method sửa trạng thái | Có (không sinh setter); bạn đừng tự thêm |
| 2. Không cho kế thừa | Có (record luôn `final`) |
| 3. Mọi trường `final` | Có |
| 4. Mọi trường `private` | Có |
| 5. Không để lộ thành phần sửa được ra ngoài, và không giữ thành phần sửa được của người khác | **Không**: bạn phải tự chép (mục 3.4) |

Cần một giá trị "gần giống nhưng khác một trường"? Viết method trả đối tượng mới, thường đặt tên `withXxx`:

```java
public Money withAmount(BigDecimal newAmount) {
  return new Money(newAmount, currency);      // vẫn đi qua compact constructor: vẫn được kiểm tra
}
```

### 3.6. Bất biến có giá gì?

- **Mỗi thay đổi là một đối tượng mới.** Cộng 1.000 khoản tiền tạo khoảng 1.000 đối tượng `Money` trung gian. Các bộ thu gom rác của HotSpot được thiết kế để dọn đối tượng sống ngắn rất rẻ, và ở quy mô M0 chi phí này không đo được. Đừng tối ưu sớm.
- **Đổi lại:** chia sẻ thoải mái không sợ ai sửa (bug 2 biến mất), an toàn khi nhiều thread đọc cùng lúc mà không cần khóa ([G0.15](15-concurrency.md)), dùng làm khóa `HashMap` an toàn ([G0.01](01-java-hien-dai.md) mục 3.4), dùng chung được một đối tượng. JDK dùng chung đối tượng cho giá trị bất biến ở nhiều chỗ: javadoc của `Currency` hứa mỗi mã tiền tệ chỉ có **một** đối tượng (`Currency.getInstance("VND") == Currency.getInstance("VND")` là `true`, đã chạy).

---

## 4. Aliasing bug: mổ xẻ từng bước

**Aliasing** nghĩa là hai (hoặc nhiều) tên cùng chỉ tới một đối tượng. Bản thân aliasing không sai; Java làm vậy suốt. Nó thành bug khi đối tượng đó **sửa được** và một bên sửa mà bên kia **không ngờ tới**.

### 4.1. Bug 2 vẽ lại

```
Bước 1. p = new MutablePrice(500_000)
        p ──► #P [500000]

Bước 2. standard = new Zone("Standard", p);  vip = new Zone("VIP", p)
        standard.price ──► #P [500000]
        vip.price      ──► #P [500000]       ← hai khu, MỘT đối tượng giá

Bước 3. vip.price.raise(500_000)
        #P [1000000]
        standard.price ──► #P [1000000]      ← Standard "tự" tăng giá
```

Sửa bằng value object bất biến:

```java
Money base = Money.vnd(500_000);
Money vipPrice = base.plus(Money.vnd(500_000));   // đối tượng MỚI
// base = 500000 VND, vipPrice = 1000000 VND   (đã chạy)
```

`plus` không thể sửa `base`, nên dù `standard` và `vip` từng dùng chung `base`, không có cách nào để một bên làm thay đổi bên kia.

### 4.2. Kẻ gây án kinh điển: `java.util.Date`

`Date` có trước Java 8 và **sửa được** (`setTime`). Một `Booking` giữ `Date createdAt` bị tấn công từ hai phía (đã chạy):

```java
Date d = new Date(0);
Booking b = new Booking(d);              // constructor: this.createdAt = d
d.setTime(86_400_000L);                  // người gọi sửa Date của họ
b.createdAt().getTime();                 // 86400000 ← ngày tạo booking bị đổi từ bên ngoài
b.createdAt().setTime(0);                // sửa qua getter
b.createdAt().getTime();                 // 0
```

Cách chữa của TicketHub: **không dùng `Date`**. Dùng `java.time.Instant`, bất biến: `t.plusSeconds(600)` trả một `Instant` mới, `t` không đổi. Mọi thời điểm trong class diagram (`startsAt`, `expiresAt`, `now`) đều là `Instant`.

### 4.3. Khóa `HashMap` bị sửa

Record dùng làm khóa nhưng chứa một `List` sửa được (đã chạy):

```java
Map<HoldNaive, String> owner = new HashMap<>();
List<SeatCode> l = new ArrayList<>(List.of(A1));
HoldNaive key = new HoldNaive("h9", l);
owner.put(key, "u1");
l.add(A2);                     // hashCode của key đổi vì list bên trong đổi
owner.get(key);                // null  ← chính khóa đó mà không tìm thấy
owner.size();                  // 1     ← mục vẫn nằm trong map, chỉ "lạc"
```

Record tự sinh `hashCode` từ mọi thành phần, kể cả `hashCode` của list. List đổi thì hash đổi, nên `HashMap` tìm ở sai ngăn ([G0.01](01-java-hien-dai.md) mục 3.4). `HoldSafe` với `List.copyOf` không mắc lỗi này.

### 4.4. Chép trước, kiểm tra sau

Thứ tự trong compact constructor có ý nghĩa:

```java
// ❌ Kiểm tra trên list của người gọi, rồi mới chép
HoldRequest {
  if (seats.isEmpty()) throw ...;    // (1) kiểm tra: list có 2 ghế
                                     // (2) một thread khác gọi seats.clear() đúng lúc này
  seats = Set.copyOf(seats);         // (3) chép: được tập RỖNG, đã qua kiểm tra
}

// ✅ Chép trước, kiểm tra trên bản của mình
HoldRequest {
  seats = Set.copyOf(seats);
  if (seats.isEmpty()) throw ...;
}
```

Ở M0 chạy một thread, khó xảy ra. Nhưng thói quen "chép rồi mới kiểm tra" (*Effective Java* mục 50) không tốn gì, và đến CONC-01 khi có nhiều thread nó bảo vệ bạn khỏi một lớp lỗi rất khó tái hiện. Kiểu lỗi này gọi là **TOCTOU** (time-of-check to time-of-use): thứ được kiểm tra không phải thứ được dùng.

> ✅ **Tự kiểm tra 4:** `Hold` có trường `Set<SeatCode> seats` đã `Set.copyOf` và getter `seats()` trả thẳng trường đó. Người gọi có làm hỏng được `Hold` qua getter không?
> <details><summary>Đáp án</summary>Không. <code>Set.copyOf</code> trả tập không sửa được, nên <code>hold.seats().add(...)</code> ném <code>UnsupportedOperationException</code>. Phần tử là <code>SeatCode</code> bất biến. Đây là lý do value object bất biến làm đóng gói dễ hơn nhiều: không cần chép lại mỗi lần trả ra.</details>

---

## 5. Entity chi tiết

### 5.1. `Seat`: danh tính theo tham chiếu

```java
public final class Seat {
  private final SeatCode code;   // value object, không đổi
  private SeatStatus status;     // đổi theo thời gian
  // KHÔNG ghi đè equals/hashCode
}
```

```java
Seat rockA1 = new Seat(SeatCode.parse("A1"));   // ghế A1 của Rock Night
Seat jazzA1 = new Seat(SeatCode.parse("A1"));   // ghế A1 của Jazz Day
rockA1.equals(jazzA1);                          // false: hai ghế khác nhau
```

`SeatTest.seatsWithSameCodeAreDifferentEntities` khẳng định đúng điều này. Javadoc của `Seat` giải thích: "hai đối tượng `Seat` khác nhau là hai ghế khác nhau, kể cả khi cùng mã".

Vì sao ở M0 danh tính theo **tham chiếu** là đủ? Vì mọi thứ nằm trong bộ nhớ của **một** chương trình, mỗi `Event` tự tạo và giữ các `Seat` của nó, và **một đối tượng = một ghế**. Không có cách nào hai đối tượng cùng đại diện cho một ghế.

Vòng đời của một ghế, danh tính không đổi qua mọi bước:

```
new Seat(A1)          hold()          confirm()          cancel()
    │                   │                 │                  │
    ▼                   ▼                 ▼                  ▼
 #S AVAILABLE ───► #S HELD ───────► #S BOOKED ───────► #S AVAILABLE
 (cùng một đối tượng #S từ đầu tới cuối; chỉ status đổi)
```

### 5.2. Entity có ID riêng

`Event`, `Hold`, `Booking`, `Ticket` cần thêm một **ID** (`EventId`, `HoldId`, `BookingId`, `TicketCode`). Lý do:

1. **Người dùng phải gọi tên được nó.** Lệnh CLI `booking confirm <holdId>`: người dùng không cầm được tham chiếu Java, họ gõ một chuỗi.
2. **Tham chiếu chéo giữa các aggregate.** `Booking` tham chiếu `Event` **bằng `EventId`**, không giữ đối tượng `Event` ([class diagram](../../architecture/class-diagram-m0.md) mục 3.3), để thao tác với booking không phải tải và khóa cả sự kiện.
3. **Lưu trữ (M3).** Đọc cùng một dòng database hai lần cho ra **hai đối tượng Java**. Danh tính theo tham chiếu không còn đúng; phải so theo ID.

### 5.3. `equals` của entity: ba lựa chọn

| Lựa chọn | Khi nào dùng | Rủi ro |
|---|---|---|
| **Không ghi đè** (theo tham chiếu) | Mọi thứ trong bộ nhớ, mỗi thực thể chỉ có một đối tượng. **Mặc định ở M0** | Hai đối tượng cùng ID (đọc lại từ file ở DOC-03) bị coi là khác nhau |
| **So theo ID**, và **chỉ** theo ID | Có thể có nhiều đối tượng cho cùng một thực thể (M3, đọc từ file) | ID phải `final` và có từ lúc tạo; nếu ID do database sinh (rỗng trước khi lưu), `hashCode` đổi sau khi lưu, phần tử "lạc" trong `HashSet` |
| So theo **các trường dữ liệu** | **Không bao giờ** cho entity | Bug 3 ở mục 1.3; và nếu so theo trường sửa được (`status`), đổi trạng thái là đổi `hashCode` |

Nếu cần so theo ID, hãy để **domain tự sinh ID ngay khi tạo** (mục 9.2), để ID không bao giờ rỗng.

### 5.4. Entity mỏng, value object dày

Entity nên được **ghép từ value object**, và đẩy logic về value object khi có thể:

```
Hold (entity)                              Booking (entity, aggregate root)
├── HoldId id               ◄ VO           ├── BookingId id        ◄ VO
├── CustomerId customer     ◄ VO           ├── EventId eventId     ◄ VO (tham chiếu chéo bằng ID)
├── Set<SeatCode> seats     ◄ VO, đã chép  ├── CustomerId customer ◄ VO
├── Instant expiresAt       ◄ VO           ├── Money total         ◄ VO
└── HoldStatus status       ◄ phần đổi     ├── List<Ticket> tickets
                                           └── BookingStatus status ◄ phần đổi
```

Phần **đổi được** của entity càng nhỏ, càng ít chỗ phải bảo vệ bất biến. Mọi thứ khác là value object bất biến, tự kiểm tra, tự so sánh đúng.

> ✅ **Tự kiểm tra 5:** vì sao `Seat` **không thể** là `record`? Nêu hai lý do.
> <details><summary>Đáp án</summary>(1) Record có mọi trường <code>final</code>, nên <code>status</code> không đổi được. (2) Record so <code>equals</code> theo giá trị, nên ghế A1 của hai sự kiện (cùng <code>code</code>, cùng <code>status</code>) bị coi là một: chính là bug 3. Cả hai lý do đều là dấu hiệu của entity.</details>

---

## 6. Làm cho trạng thái sai không biểu diễn được

Câu nói nổi tiếng của Yaron Minsky (Jane Street): **"Make illegal states unrepresentable"**. Thay vì viết code kiểm tra trạng thái sai ở khắp nơi, hãy chọn kiểu dữ liệu sao cho trạng thái sai **không thể tạo ra**.

### 6.1. Cờ `boolean` và trạng thái ma

Cách ngây thơ để lưu trạng thái ghế:

```java
class Seat {
  boolean held;
  boolean booked;
}
```

Hai cờ cho 2 × 2 = 4 tổ hợp:

| `held` | `booked` | Nghĩa |
|---|---|---|
| false | false | Trống |
| true | false | Đang giữ |
| false | true | Đã bán |
| **true** | **true** | **Vô nghĩa**: vừa giữ vừa bán? Code nào cũng phải tự nhớ chặn |

Với `enum SeatStatus { AVAILABLE, HELD, BOOKED }` có **đúng 3** giá trị. Trạng thái thứ tư không viết ra được. Thêm cờ thứ ba (`blocked`) thì `boolean` cho 8 tổ hợp, phần lớn vô nghĩa; enum chỉ thêm một giá trị.

### 6.2. Kiểm tra một lần, ở cửa vào

`SeatCode` kiểm tra hàng `A–Z`, số `1–99` trong compact constructor, và mọi đường tạo đều đi qua đó ([G0.01](01-java-hien-dai.md) mục 4.3). Hệ quả: ở mọi chỗ khác trong code, **cầm một `SeatCode` là chắc chắn hợp lệ**. Không cần kiểm tra lại `A0` hay `@500` khi tra mảng 2 chiều ở SEAT-01.

So sánh hai chữ ký:

```java
void hold(String seatCode)    // "A1"? "a1"? "1A"? "XYZ"? null? Mỗi nơi tự kiểm tra, dễ quên
void hold(SeatCode seatCode)  // chắc chắn hợp lệ; nếu null thì là lỗi lập trình
```

Bài viết "Parse, don't validate" (Alexis King) gọi đây là **phân tích ở biên**: tầng CLI nhận chuỗi, gọi `SeatCode.parse` **một lần**, và từ đó trở vào chỉ có `SeatCode`. "Validate" (kiểm tra rồi vẫn giữ `String`) để lại kiểu yếu cho mọi tầng phía sau; "parse" đổi sang kiểu mạnh, mang theo bằng chứng "đã kiểm tra".

### 6.3. ID có kiểu riêng: chặn truyền nhầm

**Primitive obsession** là thói quen dùng `String`, `int` cho mọi khái niệm nghiệp vụ. Hậu quả dễ thấy nhất:

```java
void holdRaw(String eventId, String customerId) { ... }
holdRaw("u1", "rock-night");        // ĐẢO thứ tự. Biên dịch được, lỗi lộ ra lúc chạy (hoặc không bao giờ)

record EventId(String value) {}
record CustomerId(String value) {}
void hold(EventId event, CustomerId customer) { ... }
hold(customer, event);              // không biên dịch được
```

Lỗi biên dịch thật (đã chạy trên JDK 21):

```
error: method hold in class Ids cannot be applied to given types;
  required: EventId,CustomerId
  found:    CustomerId,EventId
  reason: argument mismatch; CustomerId cannot be converted to EventId
```

Mỗi ID một record, chi phí là vài dòng code. Class diagram mục 3.5 đã chốt điều này cho `EventId`, `HoldId`, `BookingId`, `CustomerId`, `TicketCode`.

### 6.4. Constructor ép trạng thái ban đầu

`new Seat(code)` **luôn** cho ra ghế `AVAILABLE`. Không có constructor nào nhận `status`, nên không thể tạo một ghế `BOOKED` mà chưa từng qua `HELD`. Tương tự, một `Hold` mới luôn `ACTIVE`. Mọi trạng thái sau đều phải đi qua các method có kiểm tra.

### 6.5. Đi xa hơn: mỗi trạng thái một kiểu (sealed)

Khi **mỗi trạng thái mang dữ liệu khác nhau**, enum không đủ. Ví dụ vé (`Ticket`): vé đã vào cổng có thời điểm check-in, vé đã hủy có thời điểm hủy. Cách ngây thơ:

```java
class Ticket {
  boolean used;
  boolean cancelled;
  Instant usedAt;          // chỉ có nghĩa khi used
  Instant cancelledAt;     // chỉ có nghĩa khi cancelled
}
```

Có 2 × 2 tổ hợp cờ, cộng với hai trường "có thể null hoặc không". Trạng thái vô nghĩa: `used = true` mà `usedAt = null`; `used = false` mà `usedAt` có giá trị; vừa `used` vừa `cancelled`.

Với sealed ([G0.01](01-java-hien-dai.md) mục 6):

```java
sealed interface TicketState permits Valid, Used, Cancelled {}
record Valid() implements TicketState {}
record Used(Instant checkedInAt) implements TicketState {}
record Cancelled(Instant cancelledAt) implements TicketState {}
```

`checkedInAt` **chỉ tồn tại** khi vé ở trạng thái `Used`. Không có cách nào viết ra "đã dùng mà không có giờ check-in".

**Nói thật về giá:** nhiều kiểu hơn, và mỗi lần chuyển trạng thái là gán một đối tượng trạng thái mới. Ở M0, `Seat` và `Hold` dùng `enum` là đủ vì các trạng thái không mang dữ liệu riêng. Dùng sealed khi bạn thấy mình viết "trường này chỉ có nghĩa khi status là X".

### 6.6. Giới hạn: luật liên quan nhiều đối tượng

Kiểu dữ liệu bảo vệ được luật **của một đối tượng**. Luật "**không bao giờ bán một ghế hai lần**" hay "giữ nhiều ghế là **tất cả hoặc không**" liên quan tới nhiều ghế cùng lúc, không gói được vào kiểu của một `Seat`. Những luật đó cần một đối tượng đứng ra giữ: **aggregate root** `Event` ([class diagram](../../architecture/class-diagram-m0.md) mục 3.2, [G3.09](../gd3-thiet-ke/09-ddd.md)).

---

## 7. Bên trong: JVM nhìn value object và entity thế nào

### 7.1. Cùng một `HashSet`, hai cách cư xử

| | Value object (`SeatCode`, record) | Entity (`Seat`, không ghi đè) |
|---|---|---|
| `hashCode` | Tính từ `row` và `number` | Identity hash: gắn với đối tượng, không phụ thuộc trường |
| `equals` | So `row` và `number` | `==` |
| `set.add(A1)` hai lần với hai đối tượng mới | Lần hai trả `false`, tập có 1 phần tử | Lần hai trả `true`, tập có 2 phần tử |
| Đổi trạng thái sau khi `add` | Không đổi được (bất biến) | Đổi `status` thoải mái: identity hash không đổi nên không "lạc" |

Dòng cuối là lý do sâu xa vì sao entity **không** nên ghi đè `hashCode` theo trường sửa được: identity hash ổn định suốt đời đối tượng.

### 7.2. Value-based class trong JDK

Javadoc của JDK gọi một số class là **value-based**: `Optional`, `Integer` và các lớp bọc số, `LocalDate`, `Instant`, `Duration`... Quy tắc cho chúng: **đừng dùng `==`**, **đừng `synchronized` trên chúng**, đừng dựa vào danh tính. Đối xử với chúng như value object. ([G0.01](01-java-hien-dai.md) mục 2.4 có ví dụ `Integer` 128.)

### 7.3. Tương lai: value class (Project Valhalla)

OpenJDK đang phát triển **value class** trong Project Valhalla (JEP 401): đối tượng không có danh tính, JVM được phép lưu chúng gọn như số nguyên thủy. Tính đến Java 25, đây **chưa phải** tính năng chính thức. Khi nó tới, value object như `SeatCode` sẽ là ứng viên tự nhiên. Bạn chưa cần làm gì, nhưng nó cho thấy phân biệt value object và entity không chỉ là chuyện thiết kế, mà còn ảnh hưởng tới cách máy lưu dữ liệu.

---

## 8. Luyện tập

Viết vào file nháp ngoài repo, chạy bằng `java TenFile.java`. Bài 2, 3, 5 cần class thật của TicketHub (cách biên dịch ở đầu [G0.01](01-java-hien-dai.md)). Mắc quá 20 phút thì mở gợi ý; vẫn kẹt mới mở lời giải.

| Bài | Việc | Ôn mục | Tự kiểm tra bằng |
|---|---|---|---|
| 1 | Phân loại 8 khái niệm (bảng dưới), mỗi cái một câu lý do | 2 | Lời giải |
| 2 | Tìm và sửa hai aliasing bug trong `PriceTable` | 4 | Bảng dưới |
| 3 | Viết `CustomerId`, `EventId`, `HoldRequest`, `Zone` | 3, 4.4, 6 | Bảng dưới |
| 4 | Thiết kế lại `Ticket` dùng cờ `boolean` (mục 6.5): liệt kê mọi trạng thái vô nghĩa, rồi viết `describe(TicketState)` bằng switch | 6.5 | `describe(new Used(2027-03-01T13:05:00Z))` → `Đã vào cổng lúc 2027-03-01T13:05:00Z` |
| 5 | Dự đoán rồi chạy: `BadSeat` (equals theo mã) và `Seat` thật, mỗi loại `add` A1 của hai sự kiện vào một `HashSet` | 1.3, 7.1 | `BadSeat`: `false`, size 1. `Seat`: `true`, size 2 |

**Bài 1.** Phân loại: (a) `Venue` ở M0; (b) `Zone`; (c) `Ticket`; (d) `Booking`; (e) email khách hàng; (f) `Duration` TTL 10 phút; (g) `HoldStatus`; (h) một **dòng** trong hàng chờ (`WaitlistEntry`: khách nào, cần mấy ghế).

**Bài 2.**

```java
static final class PriceTable {
  private final Map<String, Money> prices;
  PriceTable(Map<String, Money> prices) { this.prices = prices; }
  Map<String, Money> prices() { return prices; }
  Money priceOf(String zone) { return prices.get(zone); }
}
```

| Thao tác | Bản lỗi (đã chạy) | Bản đã sửa phải cho |
|---|---|---|
| Tạo từ map `{VIP=1500000}`, rồi người gọi `put("VIP", 1đ)` vào map của họ | `priceOf("VIP")` = `1 VND` | `1500000 VND` |
| `table.prices().put("VIP", 2đ)` | `priceOf("VIP")` = `2 VND` | `UnsupportedOperationException` |

Câu hỏi thêm: `Money` bên trong map có cần chép không?

**Bài 3.**

| Thao tác | Kết quả mong đợi |
|---|---|
| `new CustomerId(" u1 ").equals(new CustomerId("u1"))` | `true` (chuẩn hóa bằng `strip`) |
| `new CustomerId("  ")` | `InvalidInputException` |
| Tạo `HoldRequest` từ `HashSet {A1, A2}`, rồi `clear()` set gốc | `request.seats().size()` vẫn 2 |
| `request.seats().add(B1)` | `UnsupportedOperationException` |
| `HoldRequest` với `Set.of()` | `InvalidInputException("Phải chọn ít nhất một ghế")` |
| `new Zone("VIP", 'A', 'B', 1.500.000đ).contains(B9)` / `contains(C1)` | `true` / `false` |
| `new Zone("X", 'C', 'B', ...)` | `InvalidInputException`, thông điệp `Khu X có hàng không hợp lệ: C-B` |

<details>
<summary>💡 Gợi ý</summary>

- **Bài 1:** với mỗi khái niệm, hỏi ba câu ở mục 2.4. `Venue` và `Zone` ở M0 chưa có vòng đời riêng (xem class diagram mục 3.6).
- **Bài 2:** một lỗi ở constructor, một lỗi ở getter. `Map.copyOf` giải quyết cả hai.
- **Bài 3:** `HoldRequest` chép **trước**, kiểm tra **sau** (mục 4.4). `CustomerId` gán lại tham số `value = value.strip()` sau khi kiểm tra rỗng.
- **Bài 4:** đếm tổ hợp của `used`, `cancelled`, `usedAt == null`, `cancelledAt == null`.

</details>

<details>
<summary>🔑 Lời giải bài 1</summary>

| Khái niệm | Loại | Lý do |
|---|---|---|
| (a) `Venue` ở M0 | Value object (ở M0) | M0 tạo một địa điểm cho mỗi sự kiện, không sửa, không tra cứu theo danh tính. Khi có quản lý địa điểm dùng chung nhiều sự kiện (M1 trở đi), nó có thể thành entity |
| (b) `Zone` | Value object | Tên, khoảng hàng, giá; không có vòng đời. Đổi giá khu là tạo `Zone` mới |
| (c) `Ticket` | Entity | Có mã vé duy nhất, trạng thái đổi (còn hiệu lực, hết hiệu lực khi booking hủy) |
| (d) `Booking` | Entity (aggregate root) | Có `BookingId`, trạng thái `CONFIRMED → CANCELLED` |
| (e) Email | Value object | Hai email giống nhau là một; khách đổi email là thay bằng giá trị khác |
| (f) `Duration` | Value object | `Duration.ofMinutes(10)` nào cũng như nhau |
| (g) `HoldStatus` | Enum (một dạng value object với tập giá trị cố định) | |
| (h) `WaitlistEntry` | Tùy thiết kế, đáng thảo luận | Nếu chỉ là "khách X cần N ghế" và không đổi: value object. Nếu cần phân biệt hai lần vào hàng chờ của cùng khách, hoặc trạng thái (đang chờ, đã được giữ ghế): entity. Glossary nói "mỗi khách tối đa một vị trí", nên value object kèm luật kiểm tra ở `Waitlist` là đủ cho M0 |

</details>

<details>
<summary>🔑 Lời giải bài 2–4 (đã chạy, khớp bảng)</summary>

```java
// Bài 2
static final class PriceTable {
  private final Map<String, Money> prices;

  PriceTable(Map<String, Money> prices) {
    this.prices = Map.copyOf(prices);     // chép vào: cắt liên kết với map của người gọi
  }

  Map<String, Money> prices() {
    return prices;                        // đã là map không sửa được, trả thẳng an toàn
  }

  Money priceOf(String zone) {
    return prices.get(zone);
  }
}
```

`Money` **không** cần chép: nó bất biến, chia sẻ thoải mái. Chỉ thứ **sửa được** mới cần bản sao phòng thủ.

```java
// Bài 3
public record CustomerId(String value) {
  public CustomerId {
    if (value == null || value.isBlank()) {
      throw new InvalidInputException("Mã khách hàng không được để trống");
    }
    value = value.strip();
  }

  @Override
  public String toString() {
    return value;
  }
}

public record EventId(String value) {
  public EventId {
    if (value == null || value.isBlank()) {
      throw new InvalidInputException("Mã sự kiện không được để trống");
    }
  }
}

public record HoldRequest(EventId event, CustomerId customer, Set<SeatCode> seats) {
  public HoldRequest {
    if (event == null || customer == null || seats == null) {
      throw new InvalidInputException("Yêu cầu giữ ghế thiếu thông tin");
    }
    seats = Set.copyOf(seats);              // chép TRƯỚC
    if (seats.isEmpty()) {                  // rồi mới kiểm tra trên bản chép
      throw new InvalidInputException("Phải chọn ít nhất một ghế");
    }
  }
}

public record Zone(String name, char firstRow, char lastRow, Money basePrice) {
  public Zone {
    if (name == null || name.isBlank() || basePrice == null) {
      throw new InvalidInputException("Khu phải có tên và giá");
    }
    if (firstRow < SeatCode.FIRST_ROW || lastRow > SeatCode.LAST_ROW || firstRow > lastRow) {
      throw new InvalidInputException(
          "Khu %s có hàng không hợp lệ: %s-%s".formatted(name, firstRow, lastRow));
    }
  }

  public boolean contains(SeatCode code) {
    return code.row() >= firstRow && code.row() <= lastRow;
  }
}
```

Ghi chú: `Set.copyOf` ném `NullPointerException` nếu tập có phần tử `null` (đã thử). Ở đây chấp nhận được: tầng CLI luôn `parse` ra `SeatCode`, nên một `null` trong tập là lỗi lập trình chứ không phải lỗi người dùng.

```java
// Bài 4
sealed interface TicketState permits Valid, Used, Cancelled {}
record Valid() implements TicketState {}
record Used(Instant checkedInAt) implements TicketState {}
record Cancelled(Instant cancelledAt) implements TicketState {}

static String describe(TicketState s) {
  return switch (s) {
    case Valid v -> "Còn hiệu lực";
    case Used(Instant at) -> "Đã vào cổng lúc " + at;
    case Cancelled(Instant at) -> "Đã hủy lúc " + at;
  };
}
```

Trạng thái vô nghĩa của bản `boolean`: `used && cancelled`; `used && usedAt == null`; `!used && usedAt != null`; `cancelled && cancelledAt == null`; `!cancelled && cancelledAt != null`; và mọi tổ hợp của chúng. Bản sealed chỉ có ba trạng thái, đều có nghĩa. (Các record trong bài vẫn nên kiểm tra `Instant` khác null trong compact constructor.)

</details>

---

## 9. Áp dụng vào TicketHub

### 9.1. Đọc lại DOM-02 với con mắt mới

[DOM-02](../../TicketHub-M0-Backlog.md#dom-02--cài-đặt-entity--value-object--p0--3-sp) đã xong. Đối chiếu từng acceptance criteria với code và test, để thấy bài học này **đã nằm sẵn** trong code:

| Acceptance criteria | Ở đâu trong code | Test chứng minh |
|---|---|---|
| `SeatCode` là value object bất biến, kiểm tra định dạng `A1..Z99` | `record SeatCode`, compact constructor, `parse` chuẩn hóa | `SeatCodeTest`: `rejectsInvalidCodes` (`A0`, `A100`, `1A`, `Ă1`...), `equalWhenSameRowAndNumber` (kèm `hasSameHashCodeAs`) |
| `Money` là value object, không dùng `float`/`double` | `record Money(BigDecimal, Currency)`, `normalize` | `MoneyTest`: `plusHasNoFloatingPointError`, `sameValueWithDifferentScaleIsEqual`, `operationsDoNotChangeOriginal` |
| `Seat` có trạng thái, quay về `AVAILABLE` được | `final class Seat`, máy trạng thái | `SeatTest`, `SeatTransitionTest` (12 ô) |
| Constructor không cho tạo đối tượng ở trạng thái sai | `Seat(null)` bị từ chối; ghế mới luôn `AVAILABLE`; `Money` âm bị từ chối | `rejectsNullCode`, `newSeatIsAvailable`, `rejectsNegativeAmount` |
| Entity khác value object về danh tính | `Seat` không ghi đè `equals` | `seatsWithSameCodeAreDifferentEntities` |

Bài tập nhỏ: tự viết thêm một test cho `SeatCode` chứng minh nó dùng được làm khóa `HashMap` (put bằng `parse("a1")`, get bằng `new SeatCode('A', 1)`).

### 9.2. Quyết định cho các khái niệm sắp làm

Phần này đi qua các quyết định cho SEAT-01, SEAT-03, SEAT-04. Code hoàn chỉnh là việc của các story đó; ở đây chỉ chốt **loại đối tượng** và **lý do**.

**Quyết định 1: mọi ID là `record`, kiểm tra không rỗng.** `EventId`, `HoldId`, `BookingId`, `CustomerId`, `TicketCode`. Phương án `String` bị loại vì truyền nhầm (mục 6.3).

**Quyết định 2: ai sinh ID?**

| Phương án | Ưu | Nhược |
|---|---|---|
| `UUID.randomUUID()` gọi thẳng trong domain | Đơn giản, không trùng | Test không đoán trước được ID; giống gọi `Instant.now()` trong domain |
| Bộ đếm trong `Event` (`h-1`, `h-2`...) | Dễ đọc trên CLI, test đoán trước được | Chỉ duy nhất trong một sự kiện; restart (khi có lưu file ở DOC-03) phải khôi phục bộ đếm |
| Một interface sinh ID được inject (giống `Clock`) | Test đưa vào bộ sinh cố định; production dùng UUID | Thêm một interface |

Chọn cách nào cũng được, miễn **test đoán trước được ID** và **ID có ngay từ lúc tạo** (để nếu sau này so `equals` theo ID thì không bao giờ rỗng, mục 5.3). Ghi lựa chọn vào PR.

**Quyết định 3: `Zone` là value object.** `record Zone(String name, char firstRow, char lastRow, Money basePrice)`, kiểm tra `firstRow ≤ lastRow`, có `contains(SeatCode)` (bài 3). Nếu sau này ban tổ chức sửa giá một khu **đang bán** và cần biết "khu này trước kia giá bao nhiêu", có thể phải nâng thành entity. M0 chưa cần.

**Quyết định 4: `Hold` là entity.**

```
Hold (entity) — SEAT-03
├── HoldId id               final
├── CustomerId customer     final
├── Set<SeatCode> seats     final, Set.copyOf, chép rồi mới kiểm tra không rỗng
├── Instant expiresAt       final  ← khóa của heap, không bao giờ đổi (G0.09)
└── HoldStatus status       ACTIVE → CONFIRMED | EXPIRED; luôn bắt đầu ở ACTIVE
```

Không ghi đè `equals`: `PriorityQueue.remove(Object)` so bằng `equals`, và lượt giữ là entity nên phải xóa đúng đối tượng ([G0.09](09-heap.md), bẫy 6).

**Quyết định 5: `Booking` tham chiếu `Event` bằng `EventId`.** Không giữ đối tượng `Event` (class diagram mục 3.3). `total` là `Money`, tính lúc xác nhận.

**Quyết định 6: `Ticket` là entity có `TicketCode`, trỏ tới ghế bằng `SeatCode`** (value object), không giữ đối tượng `Seat`: vé sống lâu hơn trạng thái bán của ghế.

**Quyết định 7: entity ở M0 không ghi đè `equals`.** Xem lại khi có đọc lại dữ liệu từ file (DOC-03) hoặc database (M3), và khi đó chỉ so theo ID.

### 9.3. Test case nên viết

| # | Đối tượng | Given / When | Then |
|---|---|---|---|
| 1 | Mỗi ID | `new XxxId(null)`, `new XxxId("  ")` | `InvalidInputException` |
| 2 | Mỗi ID | Hai ID cùng chuỗi | `equals` và `hashCode` bằng nhau; dùng làm khóa `HashMap` tìm được |
| 3 | `Zone` | `firstRow > lastRow`, hàng ngoài `A–Z`, giá `null` | `InvalidInputException` |
| 4 | `Zone.contains` | Hàng đầu, hàng cuối, hàng ngay ngoài biên | `true`, `true`, `false` |
| 5 | `Hold` | Tạo từ một `HashSet`, rồi sửa set gốc | `hold.seats()` không đổi |
| 6 | `Hold` | `hold.seats().add(...)` | `UnsupportedOperationException` |
| 7 | `Hold` | Tạo với tập ghế rỗng | `InvalidInputException` |
| 8 | `Hold` | Hai `Hold` cùng khách, cùng ghế, cùng `expiresAt` | `isNotEqualTo`: hai lượt giữ khác nhau |
| 9 | `Hold` | Mới tạo | `status` là `ACTIVE` |

### 9.4. Ghi chú cho PR

```markdown
### Mô hình
- Value object (record, bất biến, kiểm tra trong compact constructor): EventId, HoldId, CustomerId, Zone.
- Entity (không ghi đè equals ở M0): Hold. Phần đổi được chỉ có `status`.
- Collection trong record/entity đều `Set.copyOf`/`List.copyOf` (chép rồi mới kiểm tra).
- ID sinh bởi <cách đã chọn>, test đoán trước được.
```

---

## 10. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Value object có setter hoặc trường sửa được | Aliasing bug: sửa qua một tên, mọi tên khác đổi theo (mục 4.1) | Bất biến; thao tác trả đối tượng mới |
| Record chứa collection mà không chép | Bất biến nông: người gọi sửa được từ ngoài; `hashCode` đổi nếu làm khóa (mục 3.4, 4.3) | `List.copyOf`/`Set.copyOf` trong compact constructor |
| Kiểm tra rồi mới chép | TOCTOU: thứ được kiểm tra không phải thứ được dùng (mục 4.4) | Chép trước, kiểm tra trên bản chép |
| Entity ghi đè `equals` theo các trường dữ liệu | Hai entity khác nhau bị coi là một (bug 3); nếu theo trường sửa được thì "lạc" trong `HashSet` | Không ghi đè (M0), hoặc chỉ theo ID bất biến |
| Dùng `java.util.Date` | Sửa được, aliasing (mục 4.2) | `Instant` |
| Dùng `String`/`int` cho mọi khái niệm nghiệp vụ | Truyền nhầm tham số vẫn biên dịch; kiểm tra lặp khắp nơi | Record riêng cho mỗi khái niệm, "parse" ở biên |
| Nhiều cờ `boolean` cho trạng thái | 2ⁿ tổ hợp, nhiều tổ hợp vô nghĩa (mục 6.1) | `enum`; trạng thái mang dữ liệu riêng thì sealed |
| Kiểm tra dữ liệu ở nơi dùng thay vì nơi tạo | Quên kiểm tra ở một chỗ là có lỗi | Kiểm tra trong constructor; mọi đường tạo đi qua đó |
| So sánh giá trị chưa chuẩn hóa | `"a1"` khác `"A1"`, `10.5` khác `10.50` | Chuẩn hóa khi tạo (mục 3.2) |
| Gắn trạng thái bán vào thứ dùng chung (ghế dưới `Venue`) | Bán ở sự kiện này, sự kiện kia đổi theo (bug 1) | Trạng thái thuộc entity của đúng ngữ cảnh (`Event → Seat`) |

---

## 11. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Value object và entity khác nhau thế nào? Cho ví dụ.</summary>

Value object không có danh tính, bằng nhau khi mọi thuộc tính bằng nhau, bất biến, thay thế được (`Money`, `SeatCode`). Entity có danh tính liên tục suốt vòng đời, trạng thái đổi mà vẫn là nó, bằng nhau khi cùng danh tính (`Seat`, `Booking`). Điểm hay: cùng một khái niệm có thể là value object ở ngữ cảnh này và entity ở ngữ cảnh khác (vị trí ghế A1 so với chỗ ngồi A1 của một suất diễn).

</details>

<details>
<summary><b>Q2.</b> Vì sao nên làm value object bất biến? Có nhược điểm gì?</summary>

Bất biến loại bỏ aliasing bug, an toàn đa luồng không cần khóa, an toàn làm khóa `HashMap`, dễ suy luận (đã tạo ra là mãi như vậy), chia sẻ được một đối tượng. Nhược điểm: mỗi thay đổi tạo đối tượng mới, có thể tốn bộ nhớ và CPU ở vòng lặp rất nóng; GC hiện đại xử lý đối tượng sống ngắn rẻ nên thường không đáng kể. Phải nhớ bất biến sâu: chép collection sửa được.

</details>

<details>
<summary><b>Q3.</b> Entity nên cài equals/hashCode thế nào?</summary>

Hoặc không ghi đè (danh tính theo tham chiếu, đủ khi mỗi thực thể chỉ có một đối tượng trong bộ nhớ), hoặc so **chỉ theo ID bất biến**. Không bao giờ so theo các trường dữ liệu, nhất là trường sửa được: đổi trạng thái sẽ đổi `hashCode`, phần tử "lạc" trong `HashSet`. Nếu ID do database sinh sau khi lưu, `hashCode` dựa trên ID sẽ đổi lúc lưu; nên sinh ID ngay khi tạo trong domain.

</details>

<details>
<summary><b>Q4.</b> "Make illegal states unrepresentable" nghĩa là gì? Cho ví dụ.</summary>

Chọn kiểu dữ liệu sao cho trạng thái sai không viết ra được, thay vì kiểm tra ở khắp nơi. Ví dụ: `enum SeatStatus` thay hai cờ `held`, `booked` (loại bỏ tổ hợp "vừa giữ vừa bán"); `SeatCode` kiểm tra trong constructor nên mọi `SeatCode` đều hợp lệ; `EventId` và `CustomerId` là hai kiểu khác nhau nên truyền đảo thứ tự không biên dịch được; sealed `TicketState` mà `Used` mới có `checkedInAt`. Giới hạn: luật liên quan nhiều đối tượng (không bán một ghế hai lần) cần aggregate, không gói vào một kiểu được.

</details>

<details>
<summary><b>Q5.</b> Aliasing bug là gì? Làm sao phòng?</summary>

Hai tham chiếu cùng chỉ một đối tượng sửa được; sửa qua một bên làm bên kia đổi bất ngờ. Phòng bằng: dùng kiểu bất biến (`Instant` thay `Date`, `Money` thay giá sửa được); bản sao phòng thủ khi nhận vào (constructor) và khi trả ra (getter) với thứ sửa được; chép trước rồi mới kiểm tra.

</details>

---

## 12. Ôn tập

### 12.1. Tóm tắt (đọc lại sau 1 ngày)

- Hai câu hỏi cho mọi khái niệm: **"khi nào hai cái là một?"** và **"nó có đổi không, ai thấy sự thay đổi?"**.
- **Value object**: không danh tính, bằng nhau theo giá trị, bất biến, thao tác trả đối tượng mới. Java: `record` + compact constructor + chuẩn hóa + chép collection.
- **Entity**: danh tính liên tục, trạng thái đổi. M0: không ghi đè `equals`. Khi cần, chỉ so theo ID bất biến có từ lúc tạo.
- **Aliasing bug** cần hai điều kiện: dùng chung **và** sửa được. Bỏ một trong hai là hết bug. Chép trước, kiểm tra sau.
- **Trạng thái sai không biểu diễn được**: enum thay cờ `boolean`, kiểm tra ở constructor, parse ở biên, ID có kiểu riêng, sealed khi mỗi trạng thái mang dữ liệu riêng.
- Ít entity, nhiều value object; entity ghép từ value object, phần đổi được càng nhỏ càng tốt.

### 12.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Ba câu hỏi phân loại? | Đổi theo thời gian mà vẫn là nó? Cùng dữ liệu có cần phân biệt? Không thì là value object |
| Vì sao `Seat` không ghi đè `equals`? | Ghế A1 của hai sự kiện phải khác nhau; theo mã thì `HashSet` nuốt mất một ghế |
| `List.copyOf` làm hai việc gì? | Cắt liên kết với list người gọi; trả list không sửa được |
| Vì sao "chép trước, kiểm tra sau"? | Tránh TOCTOU: thứ được kiểm tra phải là thứ được dùng |
| `Date` hay `Instant`? Vì sao? | `Instant`: bất biến, không bị aliasing |
| Hai cờ `boolean` cho bao nhiêu tổ hợp? Enum 3 giá trị cho bao nhiêu? | 4 (có tổ hợp vô nghĩa); đúng 3 |
| "Parse, don't validate" nghĩa là gì? | Đổi dữ liệu thô sang kiểu mạnh ở biên (`SeatCode.parse`), bên trong chỉ dùng kiểu mạnh |
| Entity so theo ID thì ID phải thế nào? | `final`, có ngay từ lúc tạo, không bao giờ rỗng |
| Vì sao `Hold.expiresAt` phải `final`? | Là khóa của heap; đổi khóa làm hỏng heap âm thầm (G0.09) |

### 12.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người chưa học lập trình: **"Vì sao bán ghế A1 của đêm nhạc rock lại không làm ghế A1 của đêm nhạc jazz bị bán theo, dù đó là cùng một cái ghế trong nhà hát?"** Nếu bạn phân biệt được "vị trí ghế" (giá trị) và "chỗ ngồi của một suất diễn" (thứ có danh tính), bạn đã hiểu bài.

### 12.4. Luyện thêm

- Đọc lại `SeatCode.java`, `Money.java`, `Seat.java` và ba file test tương ứng; với mỗi test, nói nó bảo vệ bất biến nào.
- Liệt kê mọi khái niệm trong [glossary](../../glossary.md), phân loại từng cái, so với [class diagram](../../architecture/class-diagram-m0.md) (các stereotype `<<Entity>>`, `<<ValueObject>>`).

## Đọc thêm

- *Domain-Driven Design* (Eric Evans), chương 5 "A Model Expressed in Software": Entities, Value Objects, Services.
- *Implementing Domain-Driven Design* (Vaughn Vernon), chương 5 "Entities" và chương 6 "Value Objects".
- *Effective Java* (Joshua Bloch), bản 3: mục 17 "Minimize mutability", mục 50 "Make defensive copies when needed".
- Martin Fowler, bài "ValueObject" trên martinfowler.com/bliki.
- Alexis King, "Parse, don't validate" (2019): bài blog gốc về phân tích ở biên.
- Yaron Minsky, "Effective ML": nguồn của câu "make illegal states unrepresentable".
