# G3.09 — Domain-Driven Design (DDD)

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (Sprint 2) |
| **Thời lượng** | Đọc 80–100 phút · Luyện tập 1,5–2 giờ · Áp dụng SEAT-01: 1 buổi |
| **Cần biết trước** | [G0.03 Value object, entity](../gd0-nen-tang/03-value-object-entity.md) · [G0.02 OOP](../gd0-nen-tang/02-oop.md) (đóng gói) · [G3.07 Kiến trúc phân tầng](07-kien-truc-phan-tang.md) (domain nằm ở đâu) |
| **Dùng cho** | **SEAT-01** dựng aggregate `Event` (chính) · SEAT-03, SEAT-04 (`Hold`, `Booking`) · SEAT-07 hàng chờ · CONC-02 khóa theo `Event` · M2 chia module theo bounded context · M8 tách Payment |
| **Roadmap** | GĐ3 — Domain-Driven Design: ubiquitous language, bounded context, entity, value object, aggregate, domain event |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Dùng** bảng thuật ngữ (`docs/glossary.md`) như một công cụ thiết kế: phát hiện tên sai trong code và giải thích vì sao một từ sai có thể sinh ra bug thật.
2. **Phân loại** một khái niệm là entity, value object, aggregate root hay domain event, và nêu được lý do.
3. **Liệt kê** các bất biến (invariant) mà aggregate `Event` phải bảo vệ, và **chứng minh bằng code chạy được** điều gì xảy ra khi có người "vượt mặt" aggregate root.
4. **Giải thích sâu** từng quyết định ở mục 3 của [class diagram M0](../../architecture/class-diagram-m0.md): vì sao trạng thái ghế thuộc `Event`, vì sao `Event` là aggregate root, vì sao `Booking` tham chiếu `Event` bằng ID, và mỗi quyết định phải trả giá gì.
5. **Thiết kế** domain event cho TicketHub và biết khi nào **không** cần dùng chúng.
6. **Vẽ** bounded context và context map cho TicketHub ở M2, chỉ ra chỗ cần anti-corruption layer ở M8.

## Bản đồ bài học

```
 1. Bài toán: hiểu sai nghiệp vụ ──► 2. Ubiquitous language ──► 3. Entity và value object
                                                                         │
 6. Quyết định 3.2: Event là root ◄── 5. Quyết định 3.1: ghế thuộc Event ◄── 4. Aggregate
       │
       ▼
 7. Quyết định 3.3: Booking riêng, tham chiếu bằng ID ──► 8. Thời gian, ID, đơn giản hóa M0
                                                                         │
 11. Bounded context ◄── 10. Repository, factory, domain service ◄── 9. Domain event
       │
       ▼
 12. Luyện tập ──► 13. Áp dụng SEAT-01 ──► 14. Sai lầm ──► 15. Phỏng vấn ──► 16. Ôn tập
```

---

## 1. Bài toán: phần khó nhất không phải công nghệ

### 1.1. Một cuộc trò chuyện

Ban tổ chức Rock Night nói với bạn:

> "Khách chọn ghế xong thì mình **giữ chỗ** cho họ 10 phút. Nếu họ không thanh toán thì **hủy**. Còn nếu đã mua rồi mà muốn trả vé thì cũng **hủy**, ghế quay lại bán tiếp."

Bạn ghi chú vội rồi code. Trong đầu có hai chữ "hủy", và cả hai đều kết thúc bằng "ghế quay lại trống". Thế là bạn viết một method:

```java
// Ý định: "hủy" theo lời ban tổ chức
seat.cancel();
```

Nhìn vào `Seat` thật trong repo:

```java
/** Hủy vé đã bán: {@code BOOKED → AVAILABLE}. */
public void cancel() { transition(BOOKED, AVAILABLE); }

/** Nhả ghế đang giữ (hết hạn hoặc bị hủy): {@code HELD → AVAILABLE}. */
public void release() { transition(HELD, AVAILABLE); }
```

Gọi `cancel()` trên ghế đang `HELD` sẽ ném `InvalidSeatTransitionException: Ghế A1 không thể chuyển từ HELD sang AVAILABLE`. May mắn là `Seat` được viết chặt nên lỗi lộ ra ngay. Nếu `Seat` chỉ có `setStatus(AVAILABLE)`, bug này sẽ im lặng: không ai biết một lượt giữ bị "hủy" như hủy vé, sau này thống kê "số vé bị trả" sẽ đếm cả những lượt giữ hết hạn.

Gốc rễ không phải là Java. Gốc rễ là **một từ trong lời nói ("hủy") ứng với hai khái niệm khác nhau trong nghiệp vụ**, và code đã chọn sai một trong hai.

### 1.2. "Cách ngây thơ": để mỗi người tự dịch

Không có quy ước chung, mỗi người trong dự án tự dịch lời của ban tổ chức sang code:

| Ban tổ chức nói | Người A viết | Người B viết | Người C viết |
|---|---|---|---|
| giữ chỗ | `reserve()` | `lockSeat()` | `addToCart()` |
| đặt vé | `Order` | `Purchase` | `Booking` |
| hủy | `cancel()` | `release()` | `remove()` |

Sau ba tháng, một bug report ghi "khách hủy nhưng ghế không trả lại". Bạn phải hỏi: hủy cái gì? Hủy lượt giữ, hủy vé, hay xóa khỏi giỏ? Mỗi lần trao đổi phải **dịch qua dịch lại**, và bug sinh ra trong lúc dịch.

Còn tệ hơn: chữ "lock" của người B trùng với `ReentrantLock` ở CONC-02. Câu "lock ghế A1 trước khi lock ghế A2" sẽ có hai nghĩa: một nghĩa nghiệp vụ (giữ ghế cho khách), một nghĩa kỹ thuật (khóa luồng). Đây chính là lý do glossary của TicketHub ghi "không dùng lock cho nghiệp vụ".

### 1.3. DDD là gì, nói ngắn gọn

**Domain-Driven Design** (Eric Evans, 2003) là một bộ cách làm để **phần mềm phản ánh đúng nghiệp vụ**. Nó có hai nửa:

- **Strategic design** (thiết kế chiến lược): chia một nghiệp vụ lớn thành các vùng có mô hình và ngôn ngữ riêng (bounded context), và vẽ quan hệ giữa chúng.
- **Tactical design** (thiết kế chiến thuật): các khối xây dựng trong code: entity, value object, aggregate, domain event, repository, factory, domain service.

Bạn **đã dùng DDD** trong Sprint 1 mà có thể chưa gọi tên: `docs/glossary.md` là ubiquitous language, `SeatCode` và `Money` là value object, `Event` được đánh dấu `<<AggregateRoot>>` trong class diagram. Bài này giải thích vì sao từng thứ được làm như vậy.

---

## 2. Ubiquitous language: ngôn ngữ chung, dùng ở mọi nơi

### 2.1. Định nghĩa

**Ubiquitous language** (ngôn ngữ phổ quát, ngôn ngữ chung) là **một bộ từ duy nhất** mà chuyên gia nghiệp vụ, kỹ sư, tài liệu, test và **code** cùng dùng, với **cùng một nghĩa**. "Ubiquitous" nghĩa là "có mặt ở khắp nơi": trong cuộc họp, trong issue, trong tên class, trong thông báo lỗi.

### 2.2. Đọc glossary thật của TicketHub như một công cụ thiết kế

Mở [`docs/glossary.md`](../../glossary.md). Nó có năm phần, mỗi phần trả lời một câu hỏi thiết kế khác nhau:

| Phần | Trả lời câu hỏi | Đi vào code ở đâu |
|---|---|---|
| 1. Tác nhân | Ai làm gì? (`Organizer`, `CustomerId`) | Tham số của method, ví dụ `hold(CustomerId customer, ...)` |
| 2. Thuật ngữ chính | Có những khái niệm nào, luật của từng khái niệm? | Tên class, và các gạch đầu dòng trở thành **bất biến** trong code |
| 3. Trạng thái ghế | Ghế đi qua những trạng thái nào, bước nào hợp lệ? | `SeatStatus`, các method `hold`, `confirm`, `release`, `cancel` của `Seat` |
| 4. Lỗi nghiệp vụ | Khi nào nghiệp vụ từ chối, gọi tên lỗi là gì? | Các class trong `domain.error` |
| 5. Từ cần tránh | Từ nào dễ gây nhầm, dùng từ nào thay? | Checklist khi review tên |

Hãy thấy các gạch đầu dòng trong glossary **chính là đặc tả**. Ví dụ mục "Giữ ghế (Hold)":

| Câu trong glossary | Trở thành gì trong code |
|---|---|
| "Tất cả hoặc không: nếu một ghế trong yêu cầu không trống thì không giữ ghế nào." | `Event.hold` kiểm tra hết trước khi đổi (hai pha), test "A2 bận thì A1 vẫn trống" |
| "Có thời điểm hết hạn. Quá hạn mà chưa xác nhận thì các ghế tự trở về trống." | `Hold.expiresAt`, `Event.expireHolds(now)`, heap ở [G0.09](../gd0-nen-tang/09-heap.md) |
| "Một lần giữ chỉ được xác nhận một lần." | `HoldStatus` `ACTIVE → CONFIRMED`, confirm lần hai idempotent (SEAT-04) |

Và bảng "Từ cần tránh" ngăn đúng bug ở mục 1:

| Không dùng | Dùng | Lý do (trích glossary) |
|---|---|---|
| reserve, lock (cho nghiệp vụ) | **hold** | "lock" là khái niệm kỹ thuật (concurrency), dễ nhầm |
| order, purchase | **booking** | Một từ duy nhất cho một khái niệm |
| user (cho người mua) | **customer** | "user" quá chung, gồm cả người tổ chức |
| price (cho số tiền) | **money** / **amount** | "price" dành cho kết quả của `PricingPolicy` |

Còn hai chữ "hủy" ở mục 1? Glossary tách thành hai động từ khác nhau trong bảng chuyển trạng thái: **nhả ghế** (`release`, `HELD → AVAILABLE`, khi lần giữ hết hạn hoặc bị hủy) và **hủy vé** (`cancel`, `BOOKED → AVAILABLE`). Khi ban tổ chức nói "hủy", câu hỏi đúng là: "**hủy lượt giữ hay hủy vé đã mua?**"

### 2.3. Quy trình sống của ngôn ngữ chung

Glossary không viết một lần rồi thôi. Câu đầu tiên của nó ghi: "Khi một từ mới xuất hiện trong lúc làm, thêm nó vào đây **trước khi** đưa vào code."

```
Nghe một từ mới ("hàng chờ ưu tiên", "vé đôi"...)
        │
        ▼
Hỏi lại cho rõ nghĩa và luật ──► cập nhật docs/glossary.md (trong cùng PR)
        │
        ▼
Đặt tên class, method, lỗi theo đúng từ đó ──► review: tên trong code khớp glossary chưa?
```

Ví dụ thật sắp tới: SEAT-04 nói "confirm hai lần cùng một hold không tạo hai booking (idempotent)". "Idempotent" là từ kỹ thuật, không phải từ nghiệp vụ, nên **không** cần vào glossary. Nhưng nếu ban tổ chức đặt ra khái niệm "**vé đôi**" (hai ghế bán chung một giá), đó là từ nghiệp vụ mới, phải vào glossary trước.

### 2.4. Ngôn ngữ chung có giới hạn

Ngôn ngữ chung chỉ "chung" **trong một vùng nghiệp vụ**. Chữ "Event" với người bán vé (sơ đồ ghế, trạng thái) khác chữ "Event" với người làm marketing (ảnh, mô tả, nghệ sĩ). Mục 11 (bounded context) sẽ quay lại chuyện này. Glossary hiện tại có ghi "Phạm vi: mốc M0", tức là nó mô tả một vùng: bán vé tại chỗ ngồi.

> ✅ **Tự kiểm tra 2.** Tìm các tên **không** đúng ngôn ngữ chung trong đoạn sau và đề xuất tên đúng:
> ```java
> class OrderService {
>   Order purchase(String userId, String reservationId) { ... }
>   void unlockSeats(String reservationId) { ... }
> }
> ```
> <details><summary>Đáp án</summary><code>OrderService</code>/<code>Order</code> → use case <code>ConfirmBooking</code> trả về <code>Booking</code>. <code>purchase</code> → <code>confirm</code> (glossary: booking là kết quả của việc <b>xác nhận</b> một lần giữ). <code>userId</code> → <code>CustomerId customer</code> (vừa sai từ, vừa là <code>String</code> thay vì ID riêng, xem mục 8.2). <code>reservationId</code> → <code>HoldId</code>. <code>unlockSeats</code> → nhả ghế là việc của <code>Event.expireHolds</code> hoặc hủy lượt giữ; "unlock" lại đúng từ bị cấm vì dễ nhầm với khóa luồng.</details>

---

## 3. Entity và value object: hai cách "là chính mình"

Bài [G0.03](../gd0-nen-tang/03-value-object-entity.md) đã giảng kỹ hai khái niệm này. Ở đây chỉ nhắc lại phần cần cho aggregate.

### 3.1. Ví dụ đời thường

- **Tờ tiền 100.000 đồng**: bạn đưa tôi tờ này, tôi trả bạn tờ khác cùng mệnh giá, không ai thiệt. Ta quan tâm **giá trị**, không quan tâm "tờ nào". Đây là **value object**.
- **Vé xem phim ghế G7 suất 20:00**: đổi cho bạn một vé ghế G7 **suất 22:00** là đổi thứ khác hẳn, dù trông giống nhau. Ta quan tâm **đúng cái đó**. Đây là **entity**.

### 3.2. Trong code thật

| | Value object | Entity |
|---|---|---|
| Bằng nhau khi | Mọi giá trị bằng nhau | **Cùng danh tính** (cùng là một đối tượng, hoặc cùng ID) |
| Thay đổi | Không, bất biến. "Thay đổi" = tạo đối tượng mới | Có, trạng thái đổi theo thời gian, danh tính giữ nguyên |
| TicketHub | `SeatCode`, `Money`, `EventId`, `HoldId`... | `Seat`, `Hold`, `Booking`, `Event`, `Ticket` |
| Trong repo | `record SeatCode(char row, int number)`: `equals` tự sinh theo giá trị | `final class Seat`: **không** ghi đè `equals` |

Javadoc của `Seat` giải thích: "hai đối tượng `Seat` khác nhau là hai ghế khác nhau, kể cả khi cùng mã (ghế `A1` của hai sự kiện)". Nếu `Seat` ghi đè `equals` theo `code`, thì `A1` của Rock Night và `A1` của Jazz Day sẽ "bằng nhau", và một `HashSet<Seat>` gom chúng làm một.

### 3.3. Danh tính toàn cục và danh tính cục bộ

Một chi tiết DDD quan trọng cho aggregate:

- `Event` có **danh tính toàn cục**: `EventId` là duy nhất trong cả hệ thống. Bên ngoài tìm `Event` bằng `EventId`.
- `Seat` chỉ có **danh tính cục bộ**: `SeatCode` `A1` chỉ duy nhất **bên trong một sự kiện**. Muốn chỉ đúng một ghế từ bên ngoài, bạn phải nói "ghế `A1` **của sự kiện `e1`**", tức là luôn đi qua `Event`.

Đó là dấu hiệu tự nhiên cho thấy `Seat` sống **bên trong** `Event`. Mục 4 biến dấu hiệu này thành luật.

---

## 4. Aggregate và aggregate root

### 4.1. Bài toán: bất biến trải trên nhiều đối tượng

Một số luật chỉ nói về **một** đối tượng: "`SeatCode` có hàng từ A đến Z" được `SeatCode` tự kiểm tra trong constructor. Dễ.

Nhưng các luật quan trọng nhất của TicketHub nói về **nhiều đối tượng cùng lúc**. Gom từ glossary:

| # | Bất biến | Liên quan tới |
|---|---|---|
| I1 | Không bao giờ bán một ghế hai lần | Các `Seat`, các `Hold` |
| I2 | Giữ nhiều ghế là tất cả hoặc không | Nhiều `Seat` |
| I3 | Mọi ghế `HELD` thuộc đúng một lần giữ `ACTIVE`, và lần giữ đó chứa đúng các ghế ấy | `Seat` và `Hold` |
| I4 | Lần giữ quá hạn thì các ghế của nó trở về trống | `Hold`, nhiều `Seat` |
| I5 | Mỗi khách chỉ có tối đa một vị trí trong hàng chờ của một sự kiện | `Waitlist` |
| I6 | Ghế được trả lại thì khách đầu hàng chờ được tự động giữ ghế | `Seat`, `Waitlist`, `Hold` |

Không đối tượng đơn lẻ nào kiểm tra nổi I3 hay I6. Vậy ai chịu trách nhiệm?

### 4.2. Ví dụ đời thường: sổ đăng ký ở quầy lễ tân khách sạn

Một đoàn khách muốn ba phòng liền nhau 301, 302, 303. Lễ tân mở **sổ đăng ký**, kiểm tra cả ba còn trống, rồi ghi tên đoàn vào cả ba cùng lúc. Nếu 302 đã có người, lễ tân không ghi phòng nào, và đề xuất dãy khác.

- Khách **không được** tự vào phòng 302 và treo biển "đã có người". Mọi thay đổi đi qua **một cửa**: quầy lễ tân.
- Bên ngoài chỉ biết **khách sạn** (địa chỉ, tên). Muốn nói về phòng 302 thì phải nói "phòng 302 **của khách sạn X**".
- Lễ tân giữ **toàn bộ luật** về phòng: không cho hai đoàn cùng một phòng, nhả phòng khi quá giờ check-in.

Khách sạn với sổ đăng ký là **aggregate**. Quầy lễ tân là **aggregate root**.

### 4.3. Định nghĩa chính xác

**Aggregate** là một cụm entity và value object được xem là **một đơn vị nhất quán** khi thay đổi dữ liệu. Nó có một **ranh giới**: bên trong ranh giới, mọi bất biến luôn đúng sau mỗi thao tác.

**Aggregate root** là **entity duy nhất** của cụm mà bên ngoài được phép giữ tham chiếu và gọi method thay đổi trạng thái.

Các luật (theo Evans và theo bài "Effective Aggregate Design" của Vaughn Vernon):

1. **Bên ngoài chỉ giữ tham chiếu tới root.** Không ai ngoài `Event` giữ một `Seat` hay `Hold` để gọi method thay đổi.
2. **Mọi thay đổi đi qua root**: `event.hold(...)`, không `seat.hold()` từ use case.
3. **Root bảo vệ mọi bất biến trong ranh giới**, ngay sau mỗi method công khai (I1–I6 ở trên).
4. **Một lần thay đổi (một transaction) sửa một aggregate.** Bất biến **giữa** các aggregate được đảm bảo bằng cách khác (use case phối hợp, hoặc nhất quán sau, xem mục 7).
5. **Aggregate tham chiếu aggregate khác bằng ID**, không bằng tham chiếu đối tượng.
6. **Thiết kế aggregate nhỏ**: chỉ gom vào những gì **thật sự** cần nhất quán ngay lập tức.

### 4.4. Chứng minh bằng code: chuyện gì xảy ra khi vượt mặt root?

Đoạn dưới đây dùng **`Seat`, `SeatCode`, `SeatStatus`, `SeatNotAvailableException` thật của repo**. `Event` là bản rút gọn, giữ ghế trong một `Map` và ghi lại các lần giữ dưới dạng `Set<SeatCode>`. Nó có hai cách cho bên ngoài xem ghế: `leakySeats()` trả thẳng map nội bộ, còn `statuses()` chỉ trả ảnh chụp trạng thái.

```java
import io.tickethub.domain.Seat;
import io.tickethub.domain.SeatCode;
import io.tickethub.domain.SeatStatus;
import io.tickethub.domain.error.SeatNotAvailableException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public class LeakyAggregate {

  /** Aggregate root rút gọn: giữ ghế và danh sách lần giữ. */
  static final class Event {
    private final Map<SeatCode, Seat> seats = new TreeMap<>();
    private final List<Set<SeatCode>> holds = new ArrayList<>();

    Event(String... codes) {
      for (String c : codes) {
        SeatCode code = SeatCode.parse(c);
        seats.put(code, new Seat(code));
      }
    }

    /** Cửa chính: giữ ghế theo kiểu tất cả hoặc không, và ghi lại lần giữ. */
    void hold(Set<SeatCode> codes) {
      codes.forEach(code -> {
        if (!seats.get(code).isAvailable()) {
          throw new SeatNotAvailableException(code, seats.get(code).status());
        }
      });
      codes.forEach(code -> seats.get(code).hold());
      holds.add(Set.copyOf(codes));
    }

    /** RÒ RỈ: trả thẳng map nội bộ, bên ngoài lấy được Seat và gọi hold(). */
    Map<SeatCode, Seat> leakySeats() {
      return seats;
    }

    /** AN TOÀN: chỉ trả ảnh chụp trạng thái, không trả Seat. */
    Map<SeatCode, SeatStatus> statuses() {
      Map<SeatCode, SeatStatus> copy = new TreeMap<>();
      seats.forEach((code, seat) -> copy.put(code, seat.status()));
      return Collections.unmodifiableMap(copy);
    }

    /** Bất biến I3: mọi ghế HELD phải thuộc đúng một lần giữ. */
    String checkInvariant() {
      long held = seats.values().stream().filter(s -> s.status() == SeatStatus.HELD).count();
      long inHolds = holds.stream().mapToLong(Set::size).sum();
      return "ghế HELD = " + held + ", ghế nằm trong các lần giữ = " + inHolds
          + (held == inHolds ? " → bất biến ĐÚNG" : " → bất biến BỊ PHÁ");
    }
  }

  public static void main(String[] args) {
    var event = new Event("A1", "A2", "A3");
    event.hold(Set.of(SeatCode.parse("A1")));
    System.out.println("Sau hold(A1) qua root:      " + event.checkInvariant());

    event.leakySeats().get(SeatCode.parse("A2")).hold(); // vượt mặt aggregate root
    System.out.println("Sau seat.hold() từ bên ngoài: " + event.checkInvariant());
    System.out.println("Trạng thái: " + event.statuses());

    try {
      event.statuses().put(SeatCode.parse("A3"), SeatStatus.BOOKED);
    } catch (UnsupportedOperationException e) {
      System.out.println("Sửa qua statuses(): bị chặn (" + e.getClass().getSimpleName() + ")");
    }
  }
}
```

Chạy (sau `./mvnw -q compile`, đứng ở thư mục chứa file nháp): `java -cp <đường-dẫn-repo>/target/classes LeakyAggregate.java`. Kết quả mình thu được:

```
Sau hold(A1) qua root:      ghế HELD = 1, ghế nằm trong các lần giữ = 1 → bất biến ĐÚNG
Sau seat.hold() từ bên ngoài: ghế HELD = 2, ghế nằm trong các lần giữ = 1 → bất biến BỊ PHÁ
Trạng thái: {A1=HELD, A2=HELD, A3=AVAILABLE}
Sửa qua statuses(): bị chặn (UnsupportedOperationException)
```

Ghế A2 giờ là `HELD` nhưng **không thuộc lần giữ nào**. Hậu quả nghiệp vụ:
- Không có `expiresAt` cho A2, nên `expireHolds` không bao giờ nhả nó (I4 bị phá).
- Không ai xác nhận được A2, vì xác nhận đi theo `HoldId`.
- Ghế A2 biến mất khỏi khả năng bán của Rock Night, mãi mãi, mà không ai nhận ra ngay.

Bản thân `Seat` không làm gì sai: chuyển `AVAILABLE → HELD` là hợp lệ **với một ghế**. Cái sai chỉ nhìn thấy được **ở mức cụm** (I3). Đó là lý do cần một aggregate root đứng canh.

### 4.5. Ngôn ngữ Java giúp gì để giữ luật "chỉ qua root"?

| Kỹ thuật | Chặn được gì |
|---|---|
| Không trả `Seat`, `Hold` ra ngoài; trả **ảnh chụp** (`Map<SeatCode, SeatStatus>`, record chỉ đọc) | Bên ngoài không có đối tượng để gọi method thay đổi |
| Trả collection bọc `Collections.unmodifiableMap` hoặc `List.copyOf` | Bên ngoài không thêm, xóa phần tử của collection nội bộ |
| Cho các method thay đổi của `Seat` là **package-private** (bỏ `public`) | Code ngoài package `io.tickethub.domain` (use case, CLI) **không biên dịch được** nếu gọi `seat.hold()` |

Kỹ thuật thứ ba đáng cân nhắc ở SEAT-01: hiện tại `Seat.hold()` đang `public`, và Javadoc ghi "Ở mô hình đầy đủ, chỉ `Event` (aggregate root) được gọi các method này". Khi `Event` xuất hiện trong cùng package `domain`, bỏ `public` khỏi các method chuyển trạng thái là biến lời dặn đó thành luật của trình biên dịch. Test của `Seat` vẫn gọi được vì nằm cùng package (`src/test/java/io/tickethub/domain`).

> ✅ **Tự kiểm tra 4.** Vì sao "bất biến đúng sau **mỗi method công khai** của root" quan trọng hơn "bất biến đúng ở cuối use case"?
> <details><summary>Đáp án</summary>Vì root không biết ai gọi nó và gọi theo thứ tự nào. Nếu <code>Event.hold</code> để cụm ở trạng thái dở dang (ví dụ đã đổi ghế nhưng chưa ghi <code>Hold</code>) với lý do "use case sẽ gọi thêm <code>recordHold</code> ngay sau", thì chỉ cần một use case khác (hàng chờ tự giữ ghế ở SEAT-07) quên bước hai là bất biến bị phá. Mỗi method công khai của root phải tự trọn vẹn.</details>

---

## 5. Quyết định 3.1: trạng thái ghế thuộc về **sự kiện**, không thuộc về địa điểm

### 5.1. Phác thảo ban đầu và chỗ sai

Backlog DOM-01 có một sơ đồ phác thảo: `Venue → Zone → Seat`, với `Seat` có `status`. Nghe tự nhiên: địa điểm có các khu, khu có các ghế, ghế có trạng thái. Class diagram M0 (mục 3.1) đã sửa lại. Hãy thấy vì sao bằng code chạy được:

```java
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class SharedSeatBug {

  enum SeatStatus { AVAILABLE, HELD, BOOKED }

  static final class Seat {
    final String code;
    SeatStatus status = SeatStatus.AVAILABLE;
    Seat(String code) { this.code = code; }
    void book() { status = SeatStatus.BOOKED; }
    @Override public String toString() { return code + "=" + status; }
  }

  // ---- Mô hình SAI: ghế có trạng thái nằm dưới Venue ----
  static final class Venue {
    final Map<String, Seat> seats = new LinkedHashMap<>();
    Venue(List<String> codes) { codes.forEach(c -> seats.put(c, new Seat(c))); }
  }

  record WrongEvent(String name, Venue venue) {
    Seat seat(String code) { return venue.seats.get(code); }
  }

  // ---- Mô hình ĐÚNG: Venue chỉ là bố cục; mỗi Event dựng sơ đồ ghế riêng ----
  record Layout(List<String> codes) {}

  static final class RightEvent {
    final String name;
    final Map<String, Seat> seatMap = new LinkedHashMap<>();
    RightEvent(String name, Layout layout) {
      this.name = name;
      layout.codes().forEach(c -> seatMap.put(c, new Seat(c)));
    }
    Seat seat(String code) { return seatMap.get(code); }
  }

  public static void main(String[] args) {
    var hall = new Venue(List.of("A1", "A2"));
    var rock = new WrongEvent("Rock Night", hall);
    var jazz = new WrongEvent("Jazz Day", hall);
    rock.seat("A1").book();
    System.out.println("SAI  | Rock Night: " + rock.seat("A1") + " | Jazz Day: " + jazz.seat("A1"));

    var layout = new Layout(List.of("A1", "A2"));
    var rock2 = new RightEvent("Rock Night", layout);
    var jazz2 = new RightEvent("Jazz Day", layout);
    rock2.seat("A1").book();
    System.out.println("ĐÚNG | Rock Night: " + rock2.seat("A1") + " | Jazz Day: " + jazz2.seat("A1"));
  }
}
```

Kết quả (đã chạy):

```
SAI  | Rock Night: A1=BOOKED | Jazz Day: A1=BOOKED
ĐÚNG | Rock Night: A1=BOOKED | Jazz Day: A1=AVAILABLE
```

Bán ghế A1 cho Rock Night làm ghế A1 của Jazz Day cũng "đã bán". Lỗi này không lộ ra ở các test chỉ có **một** sự kiện, nên rất dễ lọt qua.

### 5.2. Bài học tổng quát: tách "cái không đổi" khỏi "cái thay đổi theo ngữ cảnh"

| Khái niệm | Bản chất | Thay đổi khi nào | Ai dùng chung |
|---|---|---|---|
| `Venue`, `Zone` | **Bố cục vật lý**: số hàng, số ghế, khu VIP gồm hàng A–B | Gần như không bao giờ (sửa nhà hát) | Mọi sự kiện tại địa điểm đó |
| `Event` → `SeatMap` → `Seat` | **Tình trạng bán** của từng ghế **trong một buổi diễn** | Mỗi giây lúc mở bán | Chỉ một sự kiện |

Glossary viết đúng ý này: "Địa điểm **không** biết ghế nào đã bán. Việc đó thuộc về từng sự kiện." và "Ghế `A1` của 'Rock Night' và ghế `A1` của 'Jazz Day' là hai ghế khác nhau, dù cùng một chỗ ngồi vật lý."

Cùng một cái "ghế" ngoài đời, nhưng **hai khái niệm** trong mô hình. Đây là kỹ năng mô hình hóa quan trọng nhất của DDD: **đừng mô hình hóa đồ vật, hãy mô hình hóa khái niệm nghiệp vụ**.

### 5.3. Một chỗ cần để ý cho tương lai

Class diagram có `Seat --> "1" Zone`: ghế trỏ thẳng tới đối tượng `Zone` của địa điểm (để biết giá theo khu). Đây là **tham chiếu đối tượng** sang một thứ nằm ngoài aggregate `Event`, ngược với luật 5 ở mục 4.3. Nó chấp nhận được ở M0 vì `Zone` **bất biến** (không ai đổi được qua tham chiếu đó) và M0 chỉ có một khu mặc định (mục 3.6 của class diagram). Nếu sau này `Venue` thành một aggregate riêng có thể chỉnh sửa (M2, phần quản lý địa điểm), nên đổi thành tham chiếu bằng tên khu hoặc ID khu.

---

## 6. Quyết định 3.2: vì sao `Event` là aggregate root cho ghế, lần giữ và hàng chờ

### 6.1. Ba phương án

Câu hỏi: ranh giới aggregate nên vẽ ở đâu? Cân nhắc ba phương án, kiểm tra từng bất biến I1–I6.

**Phương án A: mỗi `Seat` là một aggregate riêng.**

```
[Seat A1]  [Seat A2]  [Seat A3] ...     [Hold h1]     [Waitlist]
```

- I2 (giữ A1, A2 tất cả hoặc không) giờ trải trên **hai aggregate**. Luật 4 nói mỗi lần chỉ sửa một aggregate, nên phải phá luật hoặc dùng cơ chế phối hợp phức tạp.
- Khi có nhiều luồng (CONC-02): khóa theo từng ghế. Khách X giữ {A1, A2}, khách Y giữ {A2, A1}. X khóa A1, Y khóa A2, X chờ A2, Y chờ A1: **deadlock**. Backlog CONC-02 có ghi phải "khóa theo thứ tự cố định khi giữ nhiều ghế để tránh deadlock" chính vì vậy.
- I3 cần biết ghế nào thuộc hold nào: `Seat` và `Hold` lại ở hai aggregate khác nhau.

**Phương án B: `SeatMap` là root cho ghế, `Hold` và `Waitlist` để riêng.**

- I2 ổn (mọi ghế trong một cụm).
- I3, I4 lại vỡ: ghế `HELD` và `Hold` tương ứng nằm ở hai aggregate.
- I6 (ghế trả lại thì người đầu hàng chờ được giữ) cần **ghế + hàng chờ + lần giữ mới** đổi cùng lúc.

**Phương án C (đã chọn): `Event` là root, bên trong có `SeatMap`, các `Hold`, `Waitlist`.**

```
Event (root, có EventId)
├── SeatMap
│   └── Seat × N           (danh tính cục bộ: SeatCode)
├── Hold × k               (cùng heap theo expiresAt, G0.09)
└── Waitlist               (queue + set, SEAT-07)
```

| Bất biến | A: mỗi ghế một aggregate | B: SeatMap riêng | **C: Event là root** |
|---|---|---|---|
| I1 không bán trùng | Phải phối hợp | ✅ | ✅ |
| I2 all-or-nothing | ❌ vượt ranh giới | ✅ | ✅ |
| I3 ghế HELD ↔ Hold | ❌ | ❌ | ✅ |
| I4 hết hạn nhả ghế | ❌ | ❌ | ✅ |
| I5 mỗi khách một chỗ chờ | ✅ (trong `Waitlist`) | ✅ | ✅ |
| I6 trả ghế → hàng chờ được giữ | ❌ | ❌ | ✅ |

Chỉ C giữ được mọi bất biến **bên trong một ranh giới**. Class diagram tóm tắt: "Đặt `SeatMap`, `Hold` và `Waitlist` bên trong `Event` để mọi thay đổi trạng thái ghế **đi qua một cửa duy nhất** là các method của `Event`."

### 6.2. Phần thưởng cho concurrency

Ranh giới aggregate cũng là **ranh giới khóa** tự nhiên. Vì mọi bất biến nằm trong một `Event`, CONC-02 chỉ cần **một khóa cho mỗi `Event`** là bảo vệ hết I1–I6. Không có chuyện khóa nhiều thứ theo thứ tự, không deadlock giữa các sự kiện. Hai sự kiện khác nhau (Rock Night và Jazz Day) vẫn bán song song được.

### 6.3. Cái giá phải trả (nói thật)

Aggregate C **lớn**. `SeatCode` cho phép hàng A–Z và số 1–99, tức tối đa 26 × 99 = **2.574 ghế** mỗi sự kiện ở M0.

| Cái giá | M0 (CLI, một người dùng) | M8 (flash sale, NFR mục tiêu ở M1: 1.000 request/giây khi mở bán) |
|---|---|---|
| Mỗi lần giữ 2 ghế phải "tải" cả `Event` | Đối tượng đã trong bộ nhớ, không tốn gì | Từ database: đọc vài nghìn dòng ghế cho mỗi request là quá đắt |
| Một khóa cho cả sự kiện | Không đáng kể | **Mọi** request giữ ghế của Rock Night xếp hàng qua một khóa. Đây là nút cổ chai |

Ở M0, phương án C là đúng và đơn giản. Ở M8, đội sẽ phải xem lại: chia nhỏ theo khu (mỗi `Zone` một cụm nếu luật cho phép, vì hiếm ai giữ ghế khác khu trong một lần), hoặc chuyển phần "giữ ghế" sang thao tác nguyên tử trên Redis. Đó là quyết định của design doc M8 ([G3.10](10-adr-design-doc.md)), **có số đo load test**, không phải bây giờ. Một kỹ sư tốt ghi rõ giới hạn này ngay từ đầu, thay vì giả vờ thiết kế M0 sẽ chịu được mọi tải.

> ✅ **Tự kiểm tra 6.** Có nên đưa `Booking` vào trong aggregate `Event` để I1 ("không bán một ghế hai lần") được bảo vệ chặt hơn không?
> <details><summary>Đáp án</summary>Không cần. I1 đã được bảo vệ bởi trạng thái <code>Seat</code> trong <code>Event</code>: một ghế chỉ chuyển sang <code>BOOKED</code> từ <code>HELD</code>, và chỉ một lần giữ <code>ACTIVE</code> chứa ghế đó. <code>Booking</code> chỉ là <b>hồ sơ</b> của việc đã bán, không cần có mặt trong ranh giới để luật đúng. Đưa vào chỉ làm aggregate phình to (mục 7).</details>

---

## 7. Quyết định 3.3: `Booking` là aggregate riêng, tham chiếu `Event` bằng ID

### 7.1. Vì sao không để `Booking` bên trong `Event`?

Thử tưởng tượng phương án "gom hết": `Event` chứa luôn danh sách mọi `Booking` kèm `Ticket`.

| Tiêu chí | `Booking` bên trong `Event` | `Booking` là aggregate riêng |
|---|---|---|
| **Vòng đời** | Booking sống lâu sau khi sự kiện bán hết: khách xem lại, hủy, in vé, check-in. Mỗi việc nhỏ đó phải tải cả `Event` | Booking có vòng đời riêng, tải riêng |
| **Kích thước** | Một sự kiện 2.574 ghế có thể có hàng nghìn booking; mọi thao tác giữ ghế phải mang theo cả lịch sử bán | `Event` chỉ chứa thứ cần cho luật giữ ghế |
| **Khóa** | Khách hủy vé lúc 20:01, giữa giờ mở bán, phải **khóa cả sự kiện**, làm chậm mọi người đang giữ ghế | Hủy vé chỉ khóa đúng booking đó (và ghế liên quan, qua `Event`, trong thời gian ngắn) |
| **Bất biến cần bảo vệ chung** | Không có bất biến nào **bắt buộc** đúng tức thì giữa danh sách booking và sơ đồ ghế, ngoài việc trạng thái ghế khớp | Phần khớp đó do use case phối hợp |

Luật 6 ở mục 4.3: chỉ gom vào aggregate những gì **thật sự** cần nhất quán ngay lập tức. Booking không thuộc loại đó.

### 7.2. Vì sao tham chiếu bằng ID mà không bằng đối tượng?

```java
// Tham chiếu đối tượng (không dùng)        // Tham chiếu bằng ID (class diagram chọn)
final class Booking {                        final class Booking {
  private final Event event;                   private final EventId eventId;
  ...                                          ...
}                                            }
```

Bốn lý do, từ gần đến xa:

1. **Chặn đường vượt mặt root.** Với tham chiếu đối tượng, `booking.event().hold(...)` hay tệ hơn là đi tiếp vào ghế đều gọi được, và người viết code booking có thể vô tình thay đổi một aggregate khác. Với `EventId`, muốn đụng tới sự kiện phải đi qua `EventRepository`, tức qua use case, nơi thấy rõ "lệnh này sửa hai aggregate".
2. **Tải độc lập.** Xem một booking không kéo theo cả sơ đồ 2.574 ghế vào bộ nhớ. Ở M3 với database, điều này là khác biệt giữa đọc 1 dòng và đọc hàng nghìn dòng.
3. **Ranh giới khóa và transaction rõ ràng.** Mỗi aggregate là một đơn vị khóa (mục 6.2). Tham chiếu đối tượng làm ranh giới mờ đi: khóa `Booking` có cần khóa luôn `Event` không?
4. **Sẵn sàng cho việc tách xa hơn.** Ở M2, `Booking` và `Event` có thể nằm ở hai module; ở M8, phần thanh toán tách thành service riêng. Một tham chiếu đối tượng Java **không đi qua mạng được**; một ID thì đi được. Thiết kế bằng ID ngay từ M0 khiến việc tách sau này không phải viết lại mô hình.

Trong class diagram, quan hệ này được vẽ bằng nét đứt `Booking ..> Event : tham chiếu bằng EventId`, đúng nghĩa "phụ thuộc lỏng, chỉ giữ ID".

### 7.3. Hệ quả: một lệnh sửa hai aggregate, ai phối hợp?

Khi khách **xác nhận** (SEAT-04), hai aggregate cùng thay đổi:

```
ConfirmBooking(holdId, now)                         ← use case ở tầng application
  1. event = events.findById(...)                    (tìm Event chứa hold)
  2. event.confirm(holdId, now)                      ← Event: hold ACTIVE → CONFIRMED, ghế HELD → BOOKED
                                                       (ném HoldExpiredException nếu quá hạn)
  3. booking = Booking mới (eventId, customer, total, tickets)
  4. events.save(event); bookings.save(booking)
```

Class diagram ghi: "Việc phối hợp hai aggregate là trách nhiệm của **use case** ở tầng `application` (`ConfirmBooking`, `CancelBooking`), không phải của domain."

Câu hỏi khó: **nếu bước 4 lưu `Event` xong mà lưu `Booking` thất bại thì sao?** Ghế đã `BOOKED` nhưng không có booking nào. Câu trả lời khác nhau theo từng mốc, và đây là chỗ nên nói thật:

| Mốc | Lưu trữ | Rủi ro "lưu được một nửa" | Cách xử lý |
|---|---|---|---|
| M0 | Bộ nhớ | Gần như chỉ xảy ra khi có bug (exception giữa hai bước) | Tạo và kiểm tra mọi thứ có thể thất bại **trước** khi đổi trạng thái; giữ use case ngắn |
| M3 | Một PostgreSQL | Có thật (mất kết nối giữa hai câu lệnh) | Đặt **cả hai** thay đổi trong **một transaction database**. Đây là ngoại lệ có chủ đích với luật "một transaction một aggregate", chấp nhận được vì hai aggregate cùng một database; ghi rõ trong ADR |
| M8 | Booking và Payment có thể ở hai service | Không có transaction chung qua mạng | Nhất quán sau (eventual consistency): Saga, Outbox ([G3.08](08-monolith-microservices.md), [G9.05](../gd9-system-design/05-pattern-phan-tan.md)) |

Đây là **cái giá** của quyết định 3.3: ta đổi "một aggregate to, luôn nhất quán" lấy "hai aggregate nhỏ, phải phối hợp". Với TicketHub, cái giá đó đáng trả vì lợi ích ở bảng 7.1 lớn hơn, và cách phối hợp ở M0/M3 còn đơn giản.

### 7.4. Một câu hỏi để SEAT-04 tự trả lời

SEAT-04 yêu cầu "confirm hai lần cùng một hold không tạo hai booking". Lần confirm thứ hai cần biết booking nào đã sinh ra từ hold này. Thông tin "hold `h-7f3a` đã thành booking `b-91`" nên nằm ở đâu: trong `Hold` (thuộc `Event`), trong `Booking` (giữ `HoldId`), hay trong một bảng tra ở use case? Mỗi cách ảnh hưởng tới aggregate nào bị đọc, bị sửa. Hãy cân nhắc bằng các luật ở mục 4.3 trước khi đọc [G4.12](../gd4-backend/12-idempotency-retry.md).

---

## 8. Ba quyết định còn lại trong mục 3 của class diagram

### 8.1. Quyết định 3.4: thời gian được truyền vào

Method của domain nhận `Instant now` (ví dụ `hold(..., Instant now, Duration ttl)`, `expireHolds(Instant now)`), thay vì tự gọi `Instant.now()`. Về DDD, điều này giữ domain là **mô hình thuần**: cùng đầu vào thì cùng kết quả, mọi lúc. Về kiến trúc ([G3.07](07-kien-truc-phan-tang.md)), "đồng hồ thật" là thế giới bên ngoài, nên thuộc vòng ngoài: use case lấy `now` từ `java.time.Clock` được inject rồi truyền vào.

### 8.2. Quyết định 3.5: ID là value object

`EventId`, `HoldId`, `BookingId`, `CustomerId`, `TicketCode` là các `record` riêng, không phải `String`. Chạy thử:

```java
public class IdMixup {
  record HoldId(String value) {}

  record BookingId(String value) {}

  // Kiểu String: trình biên dịch không phân biệt được
  static String cancelByString(String bookingId) {
    return "hủy booking " + bookingId;
  }

  // Kiểu riêng: truyền nhầm là lỗi biên dịch
  static String cancel(BookingId bookingId) {
    return "hủy booking " + bookingId.value();
  }

  public static void main(String[] args) {
    String holdIdAsString = "h-7f3a";
    System.out.println(cancelByString(holdIdAsString)); // chạy được, nhưng SAI nghiệp vụ

    HoldId holdId = new HoldId("h-7f3a");
    System.out.println(cancel(holdId)); // không biên dịch được
  }
}
```

`java IdMixup.java` không chạy nổi, trình biên dịch dừng ở dòng cuối:

```
IdMixup.java:21: error: method cancel in class IdMixup cannot be applied to given types;
  required: BookingId
  found:    HoldId
  reason: argument mismatch; HoldId cannot be converted to BookingId
1 error
```

Với `String`, lỗi "đưa mã giữ vào chỗ cần mã booking" chỉ lộ ra lúc chạy, có khi ở production. Với value object, nó không qua được bước biên dịch. Thêm một lợi ích DDD: `HoldId` là một **từ trong ngôn ngữ chung** xuất hiện ngay trong chữ ký method, đọc code là thấy nghiệp vụ.

### 8.3. Quyết định 3.6: đơn giản hóa cho M0

Class diagram có một bảng ghi rõ những gì mô hình có nhưng M0 làm gọn (một khu mặc định, mã vé ngẫu nhiên, hàng chờ ở SEAT-07, giá cố định trước DOM-04). Thói quen đáng học: **mô hình đầy đủ trên giấy, cài đặt vừa đủ trong code, và ghi lại khoảng cách giữa hai thứ**. Người đọc sau biết chỗ nào là chủ đích, chỗ nào là thiếu sót.

---

## 9. Domain event: "điều đã xảy ra"

### 9.1. Tình huống

Sau khi khách giữ ghế, sẽ có nhiều bên muốn biết: ghi log, cập nhật số liệu "đang có bao nhiêu ghế được giữ", và ở M6 thì gửi email nhắc "còn 3 phút để thanh toán". Nếu `Event.hold` tự gọi `emailSender.send(...)` thì domain phụ thuộc hạ tầng (sai [G3.07](07-kien-truc-phan-tang.md)), và mỗi bên mới muốn biết lại phải sửa `Event`.

### 9.2. Định nghĩa

**Domain event** là một đối tượng ghi lại **một điều có ý nghĩa nghiệp vụ đã xảy ra** trong domain.

- Tên ở **thì quá khứ**, dùng ngôn ngữ chung: `SeatsHeld`, `HoldExpired`, `BookingConfirmed`, `BookingCancelled`.
- **Bất biến** (đã xảy ra thì không sửa được), chứa đủ dữ liệu để bên nhận không phải hỏi lại: mã sự kiện, mã lần giữ, các ghế, thời điểm.
- Khác với **command** (yêu cầu làm gì đó, có thể bị từ chối): `HoldSeats` là command, `SeatsHeld` là event.

Ví dụ đời thường: **biên lai**. Thu ngân không gọi điện cho kế toán, kho, bộ phận khuyến mãi mỗi lần bán hàng. Thu ngân in biên lai; ai cần thì đọc biên lai.

Lưu ý tên gọi: "Event" ở đây (domain event) **khác** `Event` của TicketHub (sự kiện biểu diễn). Trong code, gọi interface là `DomainEvent` để tránh nhầm.

### 9.3. Cách làm phổ biến: aggregate ghi lại, application phát đi

```java
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

public class DomainEventsDemo {

  /** Điều đã xảy ra trong nghiệp vụ. Tên ở thì quá khứ, dữ liệu bất biến. */
  sealed interface DomainEvent permits SeatsHeld, HoldExpired {}

  record SeatsHeld(String eventId, String holdId, Set<String> seats, Instant at) implements DomainEvent {}

  record HoldExpired(String eventId, String holdId, Set<String> seats, Instant at) implements DomainEvent {}

  /** Aggregate root rút gọn: ghi lại sự kiện, KHÔNG tự gửi đi đâu cả. */
  static final class Event {
    private final String id;
    private final List<DomainEvent> pending = new ArrayList<>();
    private int counter;

    Event(String id) {
      this.id = id;
    }

    String hold(Set<String> seats, Instant now) {
      String holdId = "h" + (++counter);
      // ... luật all-or-nothing, đổi trạng thái ghế ...
      pending.add(new SeatsHeld(id, holdId, seats, now));
      return holdId;
    }

    void expire(String holdId, Set<String> seats, Instant now) {
      // ... nhả ghế ...
      pending.add(new HoldExpired(id, holdId, seats, now));
    }

    /** Lấy ra và xóa danh sách sự kiện đang chờ. */
    List<DomainEvent> pullEvents() {
      List<DomainEvent> out = List.copyOf(pending);
      pending.clear();
      return out;
    }
  }

  public static void main(String[] args) {
    // Application: sau khi gọi domain (và lưu), lấy sự kiện ra và phát cho các bên quan tâm.
    List<Consumer<DomainEvent>> handlers = List.of(
        e -> System.out.println("[log]       " + e),
        e -> {
          switch (e) {
            case SeatsHeld s -> System.out.println("[thống kê]  +" + s.seats().size() + " ghế đang giữ");
            case HoldExpired x -> System.out.println("[thống kê]  -" + x.seats().size() + " ghế đang giữ");
          }
        });

    var event = new Event("e1");
    Instant t0 = Instant.parse("2027-03-01T13:00:00Z");
    String h1 = event.hold(Set.of("A1"), t0);
    event.expire(h1, Set.of("A1"), t0.plusSeconds(600));

    for (DomainEvent e : event.pullEvents()) {
      handlers.forEach(h -> h.accept(e));
    }
    System.out.println("Còn lại sau khi pull: " + event.pullEvents().size());
  }
}
```

Kết quả (đã chạy):

```
[log]       SeatsHeld[eventId=e1, holdId=h1, seats=[A1], at=2027-03-01T13:00:00Z]
[thống kê]  +1 ghế đang giữ
[log]       HoldExpired[eventId=e1, holdId=h1, seats=[A1], at=2027-03-01T13:10:00Z]
[thống kê]  -1 ghế đang giữ
Còn lại sau khi pull: 0
```

Ba điểm đáng để ý:
- `Event` **không biết** ai nghe. Domain vẫn thuần, không import gì của hạ tầng.
- Vì `DomainEvent` là `sealed`, `switch` trong handler thống kê không cần nhánh `default`. Thêm loại event mới mà quên xử lý, trình biên dịch sẽ báo.
- Application phát event **sau khi lưu thành công**. Phát trước khi lưu mà lưu thất bại, bên nhận sẽ phản ứng với một điều chưa từng xảy ra.

### 9.4. Khi nào **không** cần domain event

- **Phản ứng nằm trong cùng aggregate.** I6 (trả ghế → người đầu hàng chờ được giữ) nằm gọn trong `Event`. Cứ gọi thẳng method nội bộ trong cùng một thao tác; dùng event ở đây chỉ làm luồng khó theo dõi, và còn có thể làm bất biến không được đảm bảo ngay lập tức.
- **M0 chưa có bên nào cần nghe.** Backlog M0 không yêu cầu domain event. Đừng thêm hạ tầng event "cho đúng DDD" khi chưa có người dùng (YAGNI, [G3.01](01-nguyen-ly.md)).

Chúng trở nên đáng giá ở M6 (gửi email qua message queue) và M8 (giao tiếp giữa các service). Khi đó, event đi **ra khỏi** bounded context thường được gọi là **integration event**, có định dạng ổn định như một API ([G3.08](08-monolith-microservices.md)).

---

## 10. Repository, factory, domain service

### 10.1. Repository: mỗi aggregate root một cái

**Repository** tạo ảo giác "có một collection trong bộ nhớ chứa mọi aggregate": `findById`, `save`. Bên dưới là `HashMap`, file JSON hay PostgreSQL thì domain không cần biết ([G3.07](07-kien-truc-phan-tang.md), port và adapter).

Luật: **chỉ aggregate root mới có repository**. TicketHub có `EventRepository`, `BookingRepository`. **Không** có `SeatRepository`, `HoldRepository`.

Vì sao? Nếu có `SeatRepository.save(seat)`, ai đó sẽ tải một ghế, đổi trạng thái, lưu lại, **không qua `Event`**: đúng con đường vượt mặt root ở mục 4.4, chỉ là ở tầng lưu trữ. Lưu `Event` là lưu cả ghế, lần giữ, hàng chờ của nó, trọn vẹn một đơn vị nhất quán.

### 10.2. Factory: tạo aggregate hợp lệ ngay từ đầu

Tạo một `Event` không đơn giản: phải dựng sơ đồ `rows × cols` ghế, kiểm tra ngày ở tương lai, số hàng trong giới hạn A–Z, số cột trong 1–99. Gói việc đó vào **factory**: một static method như `Event.create(...)` hoặc một class riêng ([G3.03](03-pattern-creational.md)). Mục tiêu: **không thể** có một `Event` ở trạng thái sai, giống constructor của `SeatCode` không cho tạo mã ghế sai.

### 10.3. Domain service: luật không thuộc về entity nào

Có những luật nghiệp vụ không tự nhiên nằm trong một entity. SEAT-05 "gợi ý N ghế liền nhau tốt nhất" cần một hàm chấm điểm ("gần sân khấu, ở giữa") và quét cả sơ đồ. Đặt nó vào `Seat` thì vô lý, nhét vào `Event` thì `Event` phình to với một thuật toán không liên quan tới bất biến. Ta tạo một **domain service** không trạng thái: `SeatSuggester`, nằm trong `domain`, nhận ảnh chụp sơ đồ ghế, trả về danh sách mã ghế.

Phân biệt với application service (use case): domain service chứa **luật**, không I/O; use case **điều phối**, có I/O qua port.

### 10.4. Rich model và anemic model

Hai cách đặt luật:

```java
// Anemic (thiếu máu): entity chỉ là túi dữ liệu, luật nằm rải ở các "service"
class Seat { SeatStatus status; SeatStatus getStatus() {...} void setStatus(SeatStatus s) {...} }
class SeatService {
  void hold(Seat s) { if (s.getStatus() != AVAILABLE) throw ...; s.setStatus(HELD); }
}
// ...và một ngày, một service khác gọi s.setStatus(BOOKED) từ AVAILABLE. Không ai chặn.

// Rich (giàu): luật nằm trong chính entity — đây là Seat thật của repo
public void hold() {
  if (status != AVAILABLE) throw new SeatNotAvailableException(code, status);
  status = HELD;
}
```

`Seat` thật **không có setter**; trạng thái chỉ đổi qua `hold`, `confirm`, `release`, `cancel`. Đó là rich model. Lợi ích đo được: mọi đường đi tới trạng thái `BOOKED` đều phải qua `confirm()`, nên test DOM-03 phủ hết các ô của bảng chuyển trạng thái là phủ hết mọi cách đổi trạng thái có thể có.

---

## 11. Strategic DDD: bounded context

### 11.1. Một từ, nhiều nghĩa

Đến M2, TicketHub thành một nền tảng web. Hỏi ba người trong công ty "**Event** là gì?":

| Người hỏi | "Event" với họ là | Họ cần thuộc tính gì |
|---|---|---|
| Đội nội dung (catalog) | Một trang giới thiệu | Tên, mô tả, ảnh, nghệ sĩ, thể loại, ngày giờ |
| Đội bán vé (inventory/booking) | Một sơ đồ ghế đang bán | Ghế, trạng thái, lần giữ, hàng chờ, chính sách giá |
| Đội báo cáo (analytics) | Một dòng số liệu | Số vé bán, doanh thu, tỷ lệ lấp đầy |

Cố gắng làm **một** class `Event` phục vụ cả ba: class khổng lồ, ba đội cùng sửa, sửa ảnh bìa cũng phải chạy lại test giữ ghế. Tương tự với "**Customer**": với bán vé, đó chỉ là một `CustomerId`; với thanh toán, đó là thông tin thẻ và hóa đơn; với thông báo, đó là email, số điện thoại, ngôn ngữ ưa thích.

### 11.2. Định nghĩa

**Bounded context** là một ranh giới (thường trùng với một module, một nhóm người, một phần nghiệp vụ) **bên trong đó một mô hình và một ngôn ngữ chung có nghĩa nhất quán**. Hai context có thể cùng dùng từ "Event" với hai nghĩa khác nhau; điều đó không sai, miễn là ranh giới rõ.

Các context nói chuyện với nhau qua **ID** và **hợp đồng rõ ràng** (API của module, message), không dùng chung class mô hình.

### 11.3. Context của TicketHub ở M2

Roadmap ghi M2: "Thiết kế modular monolith: Event, Booking, Payment, User, Notification". Một context map có thể trông thế này:

```mermaid
flowchart LR
    U["User: tài khoản, đăng nhập (M7)"]
    E["Event: sự kiện, sơ đồ ghế, hold, hàng chờ"]
    B["Booking: booking, vé"]
    P["Payment: thanh toán"]
    N["Notification: email, tin nhắn"]
    G[["Cổng thanh toán bên ngoài"]]
    E -->|"EventId, kết quả confirm"| B
    U -->|"CustomerId"| B
    B -->|"yêu cầu thanh toán"| P
    P -->|"ACL: dịch mô hình bên ngoài"| G
    B -.->|"BookingConfirmed"| N
    P -.->|"PaymentSucceeded"| B
```

Đọc sơ đồ:
- Mũi tên liền: gọi trực tiếp, cần trả lời ngay. Mũi tên đứt: domain event, bên nhận phản ứng sau.
- Context `Event` ở đây chính là aggregate `Event` của M0 cùng mọi thứ xoay quanh nó. Nếu sau này phần nội dung giới thiệu lớn lên, có thể tách thêm một context `Catalog`.

### 11.4. Quan hệ giữa các context và anti-corruption layer

Context map còn ghi **kiểu quan hệ**. Vài kiểu hay gặp (tên theo sách của Evans):

| Kiểu | Nghĩa | Ví dụ TicketHub |
|---|---|---|
| Customer/Supplier | Bên dưới (supplier) cung cấp thứ bên trên (customer) cần; hai bên thương lượng | `Event` cung cấp kết quả xác nhận cho `Booking` |
| Conformist | Bên dưới không quan tâm tới nhu cầu của bạn; bạn chấp nhận dùng nguyên mô hình của họ | Dùng thẳng định dạng của một thư viện gửi email |
| **Anti-corruption layer (ACL)** | Một lớp dịch, đứng giữa mô hình của bạn và mô hình bên ngoài, để mô hình bên ngoài không "làm bẩn" mô hình của bạn | `Payment` gọi cổng thanh toán: dịch mã lỗi, trạng thái, tên trường của nhà cung cấp sang `PaymentSucceeded`/`PaymentFailed` của TicketHub |

ACL chính là một **adapter** ([G3.07](07-kien-truc-phan-tang.md)) nhìn ở tầm chiến lược. Ở M8, khi tích hợp cổng thanh toán thật, mọi khái niệm lạ của nhà cung cấp chỉ được phép sống bên trong ACL.

### 11.5. Tìm ranh giới: Event Storming

**Event Storming** (Alberto Brandolini) là một buổi workshop: mọi người dán giấy note lên một bức tường dài theo dòng thời gian. Màu cam cho domain event (thì quá khứ), màu xanh cho command, màu vàng cho aggregate, và các màu khác cho chính sách, người dùng, hệ thống ngoài. Chỗ nào ngôn ngữ đổi nghĩa hoặc nhóm người đổi, đó thường là ranh giới context.

Một đoạn tường cho luồng mua vé (viết bằng chữ):

```
[Khách]  HoldSeats ──► (Event) ──► SeatsHeld ──► ... 10 phút ... ──► HoldExpired
                                       │
[Khách]  ConfirmBooking ──► (Event, Booking) ──► BookingConfirmed ──► [chính sách] gửi email vé
                                                       │
[Khách]  CancelBooking ──► (Booking, Event) ──► BookingCancelled ──► [chính sách] mời người đầu hàng chờ
```

Ở M0 bạn làm một mình nên chưa cần workshop. Nhưng tự viết một đoạn tường như trên trước mỗi story lớn là cách rẻ để phát hiện trường hợp đặc biệt: "Nếu hold hết hạn đúng lúc khách bấm confirm thì sao?", "Nếu sự kiện bị hoãn thì booking ra sao?".

---

## 12. Luyện tập

Viết file nháp **ngoài repo**. Các bài cần class thật của repo thì chạy `./mvnw -q compile` trước rồi thêm `-cp <đường-dẫn-repo>/target/classes`.

### Bài 1: entity, value object, hay gì khác?

Phân loại và giải thích ngắn: `Zone`, `TicketCode`, `Ticket`, `Waitlist`, `WaitlistEntry` (khách + số ghế muốn), `PricingPolicy`, `SeatsHeld`, `Venue`, `Duration` của TTL.

<details>
<summary>Đáp án</summary>

| Khái niệm | Loại | Lý do |
|---|---|---|
| `Zone` | Value object (ở M0) | Định nghĩa bởi tên, dãy hàng, giá; bất biến; không có vòng đời riêng |
| `TicketCode` | Value object | Mã định danh, so sánh theo giá trị (class diagram 3.5) |
| `Ticket` | Entity bên trong aggregate `Booking` | Có danh tính (mã vé), sau này có trạng thái check-in |
| `Waitlist` | Entity bên trong aggregate `Event` | Có trạng thái thay đổi (thêm, lấy người đầu) |
| `WaitlistEntry` | Value object | "Khách u1 muốn 2 ghế" là một giá trị; hai mục giống hệt nhau bị chặn bởi luật I5, không phải bởi danh tính |
| `PricingPolicy` | Không phải entity hay VO; là một **strategy** (domain service dạng interface) | Chứa luật tính giá, không có trạng thái riêng |
| `SeatsHeld` | Domain event | Ghi lại điều đã xảy ra, thì quá khứ, bất biến |
| `Venue` | Entity (sau này có thể là aggregate root riêng ở context quản lý địa điểm) | Có danh tính (nhà hát X); ở M0 bố cục bất biến nên dùng như giá trị cũng được |
| `Duration` | Value object (của JDK) | Bất biến, so sánh theo giá trị |

</details>

### Bài 2: giữ aggregate không rò rỉ

Lấy `LeakyAggregate.java` ở mục 4.4. Sửa để:
1. Xóa `leakySeats()`. Thay bằng `SeatStatus statusOf(SeatCode code)`.
2. Thêm `void releaseHold(int index)` nhả các ghế của lần giữ thứ `index` (dùng `seat.release()` thật) và xóa lần giữ đó khỏi danh sách.
3. Trong `main`: giữ {A1, A2}, giữ {A3}, nhả lần giữ 0, in `checkInvariant()` và `statuses()`.

**Kết quả mong đợi:**

```
ghế HELD = 1, ghế nằm trong các lần giữ = 1 → bất biến ĐÚNG
{A1=AVAILABLE, A2=AVAILABLE, A3=HELD}
```

<details>
<summary>🔑 Lời giải (chỉ mở sau khi tự làm)</summary>

```java
SeatStatus statusOf(SeatCode code) {
  return seats.get(code).status();
}

void releaseHold(int index) {
  Set<SeatCode> codes = holds.remove(index);
  codes.forEach(code -> seats.get(code).release());
}

public static void main(String[] args) {
  var event = new Event("A1", "A2", "A3");
  event.hold(Set.of(SeatCode.parse("A1"), SeatCode.parse("A2")));
  event.hold(Set.of(SeatCode.parse("A3")));
  event.releaseHold(0);
  System.out.println(event.checkInvariant());
  System.out.println(event.statuses());
}
```

`holds.remove(index)` với tham số `int` gọi đúng `List.remove(int)` (xóa theo vị trí), không phải `remove(Object)`. Thứ tự "xóa lần giữ rồi nhả ghế" hay ngược lại đều cho cùng kết quả ở đây vì không có gì ném lỗi giữa hai bước; nhưng hãy tự hỏi: nếu `release()` có thể ném lỗi, thứ tự nào an toàn hơn cho bất biến I3?

</details>

### Bài 3: vẽ ranh giới cho tính năng mới

Ban tổ chức muốn thêm **mã giảm giá**: mỗi mã có tổng số lượt dùng (ví dụ 100), mỗi khách dùng tối đa một lần, áp dụng khi xác nhận booking.

1. Liệt kê các bất biến.
2. Mã giảm giá nên là aggregate riêng, hay nằm trong `Event`, hay trong `Booking`? Lý do?
3. `ConfirmBooking` giờ đụng tới mấy aggregate? Rủi ro gì?

<details>
<summary>Đáp án gợi ý</summary>

1. (a) Số lượt đã dùng không vượt tổng số lượt; (b) mỗi khách dùng tối đa một lần mỗi mã; (c) chỉ áp dụng trong thời hạn của mã; (d) tổng tiền sau giảm không âm (`Money` đã chặn số âm).
2. **Aggregate riêng** `DiscountCode` (có `DiscountCodeId` hoặc chính mã chữ làm ID). Lý do: bất biến (a), (b) chỉ liên quan tới mã đó; một mã có thể dùng cho nhiều sự kiện, nên không thuộc một `Event`; nó có vòng đời riêng (tạo, hết hạn, vô hiệu hóa). `Booking` chỉ giữ ID của mã đã dùng và số tiền đã giảm.
3. Ba: `Event` (ghế → BOOKED), `DiscountCode` (tăng lượt dùng), `Booking` (tạo mới). Rủi ro: lượt dùng mã đã tăng nhưng confirm thất bại (hold hết hạn) → mất một lượt oan. Cách giảm rủi ro: kiểm tra những gì có thể thất bại trước (hold còn hạn, mã còn lượt), rồi mới đổi; ở M3 gói cả ba trong một transaction database; ở quy mô lớn hơn cân nhắc "giữ lượt" tạm thời giống như giữ ghế.

</details>

### Bài 4: domain event cho TicketHub

Viết các record domain event (thì quá khứ, đủ dữ liệu) cho: xác nhận booking, hủy booking, khách vào hàng chờ. Với mỗi event, kể một bên có thể nghe và phản ứng gì. Chỉ ra một event mà ở M0 **không nên** dùng để kích hoạt phản ứng.

<details>
<summary>Đáp án gợi ý</summary>

```java
record BookingConfirmed(BookingId booking, EventId event, CustomerId customer,
                        Set<SeatCode> seats, Money total, Instant at) implements DomainEvent {}
record BookingCancelled(BookingId booking, EventId event, Set<SeatCode> seats, Instant at)
    implements DomainEvent {}
record WaitlistJoined(EventId event, CustomerId customer, int count, Instant at)
    implements DomainEvent {}
```

- `BookingConfirmed` → Notification gửi email vé (M6); báo cáo doanh thu.
- `BookingCancelled` → báo cáo tỷ lệ hủy. **Không nên** dùng nó để kích hoạt "mời người đầu hàng chờ giữ ghế" nếu hàng chờ nằm trong cùng aggregate `Event`: việc đó phải xảy ra ngay trong `Event` khi ghế được trả (bất biến I6), không chờ một handler chạy sau.
- `WaitlistJoined` → gửi xác nhận "bạn đang ở vị trí số 7".

</details>

### Bài 5: tự làm Event Storming cho luồng hủy vé

Viết (bằng chữ, như mục 11.5) dòng thời gian cho luồng "khách hủy booking 3 ghế, hàng chờ có 2 người, người đầu muốn 2 ghế, người thứ hai muốn 3 ghế". Ghi rõ command, aggregate, event, và trạng thái ghế sau mỗi bước. Câu hỏi: người thứ hai có được giữ ghế không? Điều đó do luật nào quyết định, luật đó đã có trong glossary chưa?

<details>
<summary>Đáp án gợi ý</summary>

```
CancelBooking(b1) ──► (Booking) b1: CONFIRMED → CANCELLED ──► BookingCancelled
                 ──► (Event) A1 A2 A3: BOOKED → AVAILABLE
                     (Event, cùng thao tác) Waitlist.next() = u7 muốn 2 ghế
                     ──► hold(u7, 2 ghế) → A1 A2: AVAILABLE → HELD ──► SeatsHeld(u7)
                     còn A3 trống; người tiếp theo u8 muốn 3 ghế → ???
```

Glossary chỉ nói "người đứng đầu hàng chờ được giữ ghế". Chưa có luật cho: (a) chọn ghế nào cho u7 khi trả về 3 ghế mà u7 muốn 2; (b) có xét tiếp người thứ hai không; (c) nếu không đủ ghế cho người đầu thì bỏ qua họ hay giữ nguyên thứ tự. Đây là **câu hỏi cho ban tổ chức**, không phải để lập trình viên tự quyết. Trả lời xong thì thêm vào glossary trước khi làm SEAT-07. Đó chính là ubiquitous language đang làm việc.

</details>

---

## 13. Áp dụng vào TicketHub: SEAT-01

[SEAT-01](../../TicketHub-M0-Backlog.md) là lúc aggregate `Event` ra đời: `event create --name "Rock Night" --date 2027-03-01 --rows 10 --cols 20`. Acceptance criteria: sơ đồ ghế lưu bằng **mảng 2 chiều**, tra ghế theo mã O(1); danh sách sự kiện trong **hash map** `eventId → Event`; validate ngày ở tương lai, số hàng/cột trong giới hạn.

### 13.1. Quyết định 1: tạo `Event` bằng factory

`Event.create(EventId id, String name, Instant startsAt, int rows, int cols, Instant now)` (hoặc nhận một `Venue`). Factory kiểm tra mọi điều kiện **trước** khi dựng, ném `InvalidInputException` với thông điệp rõ. Constructor để `private`. Lý do: không thể tồn tại một `Event` sai. Để ý tham số `now`: "ngày ở tương lai" là so với **bây giờ**, và theo quyết định 3.4, "bây giờ" được truyền vào.

### 13.2. Quyết định 2: `SeatMap` bên trong, không lộ ra ngoài

`SeatMap` giữ `Seat[][]` (hàng × cột). `SeatCode` `B12` ánh xạ sang chỉ số `[row - 'A'][number - 1]`, O(1), không cần hash. `Event` **không** có method trả `SeatMap` hay `Seat` ra ngoài.

### 13.3. Quyết định 3: SEAT-02 cần in sơ đồ, vậy cho xem thế nào?

SEAT-02 phải in lưới `.`, `H`, `X`. Các phương án:

| Phương án | Ưu | Nhược |
|---|---|---|
| `Event.seatMap()` trả `SeatMap` | Đơn giản | Lộ `Seat`, mở đường vượt mặt root (mục 4.4) |
| `SeatStatus statusOf(SeatCode)` + `rows()`, `cols()` | Không lộ gì có thể sửa | CLI gọi nhiều lần, nhưng mỗi lần O(1) |
| Ảnh chụp: `SeatStatus[][] snapshot()` (bản sao) hoặc một record chỉ đọc | Một lần gọi có đủ dữ liệu, không lộ đối tượng sống | Tốn O(rows × cols) để chép, không đáng kể ở M0 |

Đề xuất: phương án 2 hoặc 3. Chọn cái nào cũng được, miễn là **không trả đối tượng `Seat`**.

### 13.4. Quyết định 4: siết quyền gọi `Seat`

Khi `Event` có mặt trong package `domain`, cân nhắc bỏ `public` khỏi `hold()`, `confirm()`, `release()`, `cancel()` của `Seat` (mục 4.5). Ghi lý do trong PR. Nếu bạn chọn chưa làm, ghi lại trong PR vì sao.

### 13.5. Quyết định 5: repository

`EventRepository` (port, [G3.07](07-kien-truc-phan-tang.md)) với `save`, `findById`, `findAll`. `InMemoryEventRepository` dùng `HashMap<EventId, Event>`, đúng tiêu chí "hash map `eventId → Event`". Không có `SeatRepository`.

### 13.6. Test case cần viết

| # | Given | When | Then |
|---|---|---|---|
| 1 | now = 2027-02-01 | `create("Rock Night", 2027-03-01 20:00, 10 hàng, 20 cột)` | Có 200 ghế, A1 và J20 đều `AVAILABLE` |
| 2 | Như trên | `statusOf(K1)` | Ném `SeatNotFoundException` (K nằm ngoài 10 hàng) |
| 3 | now = 2027-03-02 | `create(..., 2027-03-01, ...)` | Ném `InvalidInputException` (ngày ở quá khứ) |
| 4 | | `create(..., rows = 0)` và `rows = 27`, `cols = 100` | Ném `InvalidInputException` |
| 5 | Biên | `rows = 26, cols = 99` | Tạo được, có 2.574 ghế, có ghế `Z99` |
| 6 | Hai sự kiện tạo từ cùng bố cục | Đổi trạng thái A1 của sự kiện thứ nhất (qua method của `Event`) | A1 của sự kiện thứ hai vẫn `AVAILABLE` (quyết định 3.1) |
| 7 | | Gọi `snapshot()` (nếu chọn phương án 3) rồi sửa mảng trả về | Trạng thái thật trong `Event` không đổi |

Test 6 là bản test của bug ở mục 5.1. Test 7 kiểm tra aggregate không rò rỉ.

### 13.7. Lời giải tham khảo

<details>
<summary>🔑 Khung <code>Event.create</code> và <code>SeatMap</code> (chỉ mở sau khi tự làm và test đã xanh)</summary>

```java
// io/tickethub/domain/SeatMap.java — package-private: chỉ Event dùng
final class SeatMap {
  private final Seat[][] seats;

  SeatMap(int rows, int cols) {
    seats = new Seat[rows][cols];
    for (int r = 0; r < rows; r++) {
      for (int c = 0; c < cols; c++) {
        seats[r][c] = new Seat(new SeatCode((char) ('A' + r), c + 1));
      }
    }
  }

  Seat seat(SeatCode code) {
    int r = code.row() - 'A';
    int c = code.number() - 1;
    if (r >= seats.length || c >= seats[0].length) {
      throw new SeatNotFoundException(code);
    }
    return seats[r][c];
  }

  int rows() { return seats.length; }

  int cols() { return seats[0].length; }
}
```

```java
// io/tickethub/domain/Event.java — phần tạo mới
public static Event create(
    EventId id, String name, Instant startsAt, int rows, int cols, Instant now) {
  if (name == null || name.isBlank()) {
    throw new InvalidInputException("Tên sự kiện không được để trống");
  }
  if (startsAt == null || !startsAt.isAfter(now)) {
    throw new InvalidInputException("Thời điểm diễn ra phải ở tương lai");
  }
  if (rows < 1 || rows > 26) {
    throw new InvalidInputException("Số hàng phải từ 1 đến 26: " + rows);
  }
  if (cols < 1 || cols > SeatCode.MAX_NUMBER) {
    throw new InvalidInputException("Số ghế mỗi hàng phải từ 1 đến " + SeatCode.MAX_NUMBER + ": " + cols);
  }
  return new Event(id, name.strip(), startsAt, new SeatMap(rows, cols));
}

public SeatStatus statusOf(SeatCode code) {
  return seatMap.seat(code).status();
}
```

`SeatNotFoundException` có trong glossary (mục 4) nhưng chưa có trong `domain.error`; SEAT-01 là lúc thêm nó. Đây là khung, chưa có `hold`, `expireHolds` (SEAT-03) và `confirm` (SEAT-04).

</details>

---

## 14. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Tên trong code khác glossary (`Order`, `reserve`, `userId`) | Mỗi lần trao đổi phải dịch; bug sinh ra lúc dịch (mục 1) | Cập nhật glossary trước, đặt tên theo glossary |
| Một từ cho hai khái niệm ("hủy") | Code chọn nhầm một trong hai | Tách thành hai từ: `release` (lượt giữ), `cancel` (vé) |
| Mô hình hóa đồ vật thay vì khái niệm (ghế có trạng thái dưới `Venue`) | Hai sự kiện dùng chung trạng thái (mục 5.1) | Bố cục vật lý tách khỏi tình trạng bán theo sự kiện |
| Gọi `seat.hold()` từ use case | Vượt mặt root, phá bất biến cụm (mục 4.4) | Mọi thay đổi qua `event.hold(...)` |
| Getter trả collection nội bộ | Bên ngoài sửa được trạng thái aggregate | Trả ảnh chụp, `unmodifiable`, hoặc giá trị đơn lẻ |
| Repository cho mọi entity (`SeatRepository`) | Lưu ghế lẻ, không qua root | Chỉ repository cho aggregate root |
| Aggregate giữ tham chiếu đối tượng tới aggregate khác | Mờ ranh giới khóa; tải thừa; không tách được qua mạng (mục 7.2) | Giữ ID |
| Aggregate quá to "cho an toàn" (`Event` chứa mọi `Booking`) | Khóa nhiều, tải nặng, tranh chấp cao | Chỉ gom bất biến cần đúng tức thì |
| Dùng domain event cho phản ứng bên trong cùng aggregate | Luồng khó theo, bất biến có thể không đúng ngay | Gọi thẳng trong cùng thao tác |
| Áp đủ "bộ đồ nghề" DDD cho chức năng CRUD đơn giản | Tốn công mà không có luật để bảo vệ | DDD đáng giá ở chỗ nghiệp vụ phức tạp (giữ ghế, hết hạn, hàng chờ) |

---

## 15. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Entity và value object khác nhau thế nào? Cho ví dụ trong dự án của bạn.</summary>

Entity có danh tính tồn tại qua các lần thay đổi trạng thái; hai entity bằng nhau khi cùng danh tính. Value object được định nghĩa hoàn toàn bởi giá trị, bất biến, bằng nhau khi mọi giá trị bằng nhau. Ví dụ: `Seat` là entity (ghế A1 của sự kiện này khác ghế A1 của sự kiện kia, trạng thái đổi từ AVAILABLE sang HELD nhưng vẫn là ghế đó); `SeatCode`, `Money` là value object, dùng `record`, không có setter. Nên nói thêm về ID dạng value object (`HoldId`, `BookingId`) chặn được lỗi truyền nhầm ngay lúc biên dịch.

</details>

<details>
<summary><b>Q2.</b> Aggregate là gì? Làm sao chọn ranh giới aggregate?</summary>

Aggregate là cụm đối tượng được xem như một đơn vị nhất quán khi thay đổi, có một root là cửa duy nhất. Chọn ranh giới bằng cách liệt kê các bất biến phải đúng **ngay lập tức** sau mỗi thao tác, rồi gom tối thiểu những gì cần để bảo vệ chúng. Kiểm tra lại bằng chi phí: aggregate càng to thì tải càng nặng và tranh chấp khóa càng cao. Ví dụ: `Event` gồm ghế, lần giữ, hàng chờ vì "giữ nhiều ghế tất cả hoặc không" và "ghế giữ phải thuộc một lần giữ" cần đúng tức thì; `Booking` để riêng vì không có bất biến tức thì nào với sơ đồ ghế, và nó có vòng đời riêng.

</details>

<details>
<summary><b>Q3.</b> Vì sao aggregate nên tham chiếu nhau bằng ID?</summary>

Để không ai sửa aggregate khác qua tham chiếu (vượt mặt root), để tải một aggregate không kéo theo aggregate khác, để ranh giới khóa và transaction rõ ràng, và để sau này có thể đặt hai aggregate ở hai database hay hai service (tham chiếu đối tượng không đi qua mạng được). Cái giá: phải tra repository khi cần aggregate kia, và nhất quán giữa hai aggregate phải được phối hợp ở tầng application.

</details>

<details>
<summary><b>Q4.</b> Một thao tác cần sửa hai aggregate thì làm sao?</summary>

Theo lý thuyết, mỗi transaction sửa một aggregate, và nhất quán giữa các aggregate đạt được dần qua domain event (eventual consistency). Thực tế: nếu hai aggregate cùng một database và nghiệp vụ cần nhất quán ngay, nhiều team chấp nhận một transaction chung như ngoại lệ có ghi lại lý do. Khi hai aggregate ở hai service, phải dùng Saga với hành động bù, kèm Outbox để không mất event. Câu trả lời tốt nêu cả ba và nói rõ điều kiện chọn.

</details>

<details>
<summary><b>Q5.</b> Bounded context là gì? Khác gì module hay microservice?</summary>

Bounded context là ranh giới **ngữ nghĩa**: bên trong, một mô hình và ngôn ngữ chung có nghĩa nhất quán. Module và microservice là ranh giới **kỹ thuật** (đơn vị code, đơn vị deploy). Cách tốt là cho ranh giới kỹ thuật trùng với bounded context: mỗi context là một module trong modular monolith, và nếu cần thì sau này thành một service. Ví dụ "Event" trong context bán vé (sơ đồ ghế) khác "Event" trong context nội dung (ảnh, mô tả).

</details>

<details>
<summary><b>Q6.</b> Anemic domain model là gì, vì sao bị coi là anti-pattern?</summary>

Là mô hình mà entity chỉ có getter/setter, mọi luật nằm trong các service bên ngoài. Hậu quả: luật rải nhiều nơi, ai cũng `setStatus` được, không có chỗ nào đảm bảo bất biến. Rich model đặt luật vào chính entity (`seat.hold()` tự kiểm tra trạng thái), không có setter. Tuy vậy, với ứng dụng ít luật (CRUD), mô hình đơn giản không phải lỗi; anemic chỉ là vấn đề khi nghiệp vụ có luật thật cần bảo vệ.

</details>

---

## 16. Ôn tập

### 16.1. Tóm tắt (đọc lại sau 1 ngày)

- Ubiquitous language: một bộ từ chung cho nghiệp vụ và code. Glossary của TicketHub là đặc tả: mỗi gạch đầu dòng thành một bất biến, bảng "từ cần tránh" ngăn bug do dịch sai.
- Entity có danh tính (`Seat`, không ghi đè `equals`); value object bằng nhau theo giá trị (`SeatCode`, `Money`, các ID).
- Aggregate là đơn vị nhất quán; root là cửa duy nhất. Vượt mặt root thì bất biến cụm bị phá (ghế `HELD` không thuộc lần giữ nào).
- Quyết định 3.1: tình trạng bán thuộc `Event`, bố cục thuộc `Venue`.
- Quyết định 3.2: `Event` là root cho ghế, lần giữ, hàng chờ vì mọi bất biến quan trọng nằm trong đó; được thêm "một khóa mỗi sự kiện"; trả giá bằng aggregate lớn, sẽ phải xem lại ở M8.
- Quyết định 3.3: `Booking` riêng, tham chiếu `EventId`; use case `ConfirmBooking` phối hợp hai aggregate, cách đảm bảo nhất quán thay đổi theo mốc (M0, M3 một transaction, M8 Saga).
- Domain event: điều đã xảy ra, thì quá khứ; aggregate ghi, application phát sau khi lưu; không dùng cho phản ứng trong cùng aggregate.
- Bounded context: mỗi vùng một mô hình; giao tiếp bằng ID và hợp đồng; ACL khi gặp mô hình bên ngoài.

### 16.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| `release` và `cancel` của `Seat` khác nhau thế nào? | `release`: `HELD → AVAILABLE` (lượt giữ hết hạn/bị hủy); `cancel`: `BOOKED → AVAILABLE` (hủy vé) |
| Vì sao glossary cấm chữ "lock" cho nghiệp vụ? | Trùng với khóa luồng (concurrency) |
| Danh tính của `Seat` là toàn cục hay cục bộ? | Cục bộ: `SeatCode` chỉ duy nhất trong một `Event` |
| Ai được giữ tham chiếu tới `Seat`? | Chỉ `Event` (root) |
| Vì sao không có `SeatRepository`? | Lưu ghế lẻ là vượt mặt root; lưu `Event` là lưu cả ghế |
| Vì sao `Booking` không nằm trong `Event`? | Vòng đời riêng, tránh tải và khóa cả sự kiện, không có bất biến tức thì chung |
| Tham chiếu giữa hai aggregate bằng gì? | ID (`EventId`) |
| Tên domain event chia ở thì nào? | Quá khứ: `SeatsHeld`, `BookingConfirmed` |
| ACL là gì? | Lớp dịch giữa mô hình của mình và mô hình bên ngoài |
| Số ghế tối đa một sự kiện ở M0? | 26 × 99 = 2.574 |

### 16.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người chưa học lập trình: **"Vì sao hệ thống bán vé không cho ai tự tay đánh dấu một ghế là 'đang giữ', mà bắt mọi người đi qua một chỗ?"** Nếu bạn kể được câu chuyện quầy lễ tân khách sạn và chỉ ra điều gì hỏng khi khách tự treo biển trước cửa phòng, là bạn đã hiểu aggregate root.

### 16.4. Luyện thêm

- Đọc lại [class diagram M0](../../architecture/class-diagram-m0.md) và tự đánh dấu: mỗi quan hệ `*--`, `-->`, `..>` có nằm trong một aggregate hay đi qua ranh giới aggregate? Quan hệ nào đi qua ranh giới bằng tham chiếu đối tượng (gợi ý: mục 5.3)?
- Viết ra 5 câu hỏi "nếu... thì sao?" cho SEAT-07 (hàng chờ) theo kiểu Bài 5, và trả lời bằng glossary. Câu nào glossary chưa trả lời được thì đó là việc cần làm trước khi code.

## Đọc thêm

- Vaughn Vernon, *Domain-Driven Design Distilled* (2016): ngắn, nên đọc đầu tiên.
- Vaughn Vernon, *Implementing Domain-Driven Design* (2013), chương 10 "Aggregates"; và loạt bài "Effective Aggregate Design" (ba phần) của cùng tác giả, nguồn của các luật ở mục 4.3.
- Eric Evans, *Domain-Driven Design: Tackling Complexity in the Heart of Software* (2003), cuốn "Blue Book" gốc: phần II (khối xây dựng) và phần IV (thiết kế chiến lược, context map).
- Alberto Brandolini, *Introducing EventStorming* và trang eventstorming.com.
- Martin Fowler, các bài ngắn "BoundedContext", "UbiquitousLanguage", "AnemicDomainModel" trên martinfowler.com/bliki.
