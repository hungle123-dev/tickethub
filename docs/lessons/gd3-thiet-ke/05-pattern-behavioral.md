# G3.05 — Pattern hành vi: Strategy, Observer, Command, State, Template Method

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (DOM-03, DOM-04, SEAT-07, SEAT-08) |
| **Thời lượng** | Đọc 90–120 phút (nên chia 2 buổi) · Luyện tập 1,5–2 giờ · Áp dụng DOM-04: 1 buổi, SEAT-08: 1 buổi |
| **Cần biết trước** | [G0.02 OOP](../gd0-nen-tang/02-oop.md) (interface, đa hình) · [G0.06 Stack và queue](../gd0-nen-tang/06-stack-queue.md) · [G3.01 Nguyên lý](01-nguyen-ly.md) (OCP) · nên đọc [G3.04 Pattern cấu trúc](04-pattern-structural.md) mục Decorator |
| **Dùng cho** | **DOM-04** chính sách giá (Strategy) · **DOM-03** máy trạng thái ghế (State) · **SEAT-08** undo (Command) · SEAT-07 báo hàng chờ (Observer) · mọi use case đụng tới ghế (Template Method) |
| **Roadmap** | GĐ3 — Design patterns (GoF): behavioral |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Với mỗi pattern Strategy, State, Command, Observer, Template Method: **kể lại vấn đề** nó giải quyết bằng một tình huống TicketHub, và chỉ ra cách ngây thơ hỏng ở đâu.
2. **Cài** `PricingPolicy` theo Strategy cho DOM-04, xử lý đúng làm tròn tiền và biên thời gian.
3. **So sánh** cách `Seat.java` hiện tại (enum + `transition`) với State pattern đầy đủ, và **bảo vệ được** lựa chọn nào tốt hơn cho ghế, lựa chọn nào tốt hơn cho booking ở M3.
4. **Thiết kế** lịch sử undo cho SEAT-08: lệnh nào hoàn tác được, lệnh nào không, và vì sao "chụp ảnh toàn bộ trạng thái" sai ở TicketHub.
5. **Mô phỏng** một lần phát sự kiện Observer và dự đoán điều gì xảy ra khi một listener ném lỗi hoặc đăng ký thêm listener giữa chừng.
6. **Chọn** giữa Template Method (kế thừa) và một hàm nhận lambda (composition) cho phần khung chung của các use case.

## Bản đồ bài học

```
 1. Bài toán: năm story, năm kiểu "hành vi thay đổi"
       │
       ├─► 2. Strategy ........ DOM-04  (cách tính giá thay đổi)
       ├─► 3. State ........... DOM-03  (hành vi đổi theo trạng thái)
       ├─► 4. Command ......... SEAT-08 (thao tác thành đối tượng → undo)
       ├─► 5. Observer ........ SEAT-07 (một việc xảy ra, nhiều bên phản ứng)
       └─► 6. Template Method . use case (khung cố định, bước thay đổi)
                │
                ▼
 7. Chọn pattern nào ──► 8. Luyện tập ──► 9. Áp dụng DOM-04, DOM-03, SEAT-08
                                                  │
                     12. Ôn tập ◄── 11. Phỏng vấn ◄── 10. Sai lầm
```

---

## 1. Bài toán: năm chỗ trong TicketHub mà "hành vi" là thứ thay đổi

Nhóm pattern **behavioral** (hành vi) trả lời câu hỏi: **các đối tượng chia việc và nói chuyện với nhau thế nào** để khi một phần hành vi thay đổi, phần còn lại không phải sửa theo.

Trong M0 có đúng năm chỗ như vậy:

| Story | Điều thay đổi | Ví dụ | Pattern |
|---|---|---|---|
| DOM-04 | **Cách tính giá** | Giá theo khu; giảm 20% nếu mua trước 01/02 | Strategy |
| DOM-03 | **Hành vi theo trạng thái** | `confirm()` hợp lệ khi ghế `HELD`, lỗi khi `AVAILABLE` | State |
| SEAT-08 | **Thao tác cần ghi lại để đảo ngược** | Lỡ giữ nhầm ghế, gõ `undo` | Command |
| SEAT-07 | **Ai cần biết khi có chuyện xảy ra** | Ghế trả lại, người đầu hàng chờ cần được báo | Observer |
| Mọi use case | **Một bước ở giữa một quy trình cố định** | Luôn "tải sự kiện → nhả lượt giữ hết hạn → làm việc → lưu" | Template Method |

Mỗi mục dưới đây đi theo cùng một nhịp: tình huống → cách ngây thơ → vì sao hỏng → pattern → code chạy được → giá phải trả và khi nào không dùng.

---

## 2. Strategy: đổi cách tính như đổi phụ tùng (DOM-04)

### 2.1. Tình huống

Rock Night có hai khu: **VIP** (hàng A–B) giá 1.500.000 đ, **Standard** (hàng C–J) giá 500.000 đ. Ban tổ chức muốn **giảm 20% cho ai mua trước 01/02/2027**. Tuần sau phòng marketing hỏi thêm: "Sinh viên giảm 10% được không? Mà sinh viên mua sớm thì được cả hai chứ?". Sự kiện Jazz Day thì lại muốn giá cố định, không giảm gì.

### 2.2. Cách ngây thơ: `switch` theo loại chính sách

```java
// Trích đoạn từ StrategyDemo.java ở mục 2.5
enum PricingType { FIXED, EARLY_BIRD, STUDENT }

static final class NaiveEvent {
  PricingType pricingType = PricingType.FIXED;
  Instant earlyBirdUntil;   // chỉ dùng khi EARLY_BIRD
  int earlyBirdPercent;     // chỉ dùng khi EARLY_BIRD
  int studentPercent;       // chỉ dùng khi STUDENT

  long priceOf(Seat seat, Instant at) {
    long base = seat.zone().basePriceVnd();
    return switch (pricingType) {
      case FIXED -> base;
      case EARLY_BIRD -> at.isBefore(earlyBirdUntil) ? base * (100 - earlyBirdPercent) / 100 : base;
      case STUDENT -> base * (100 - studentPercent) / 100;
    };
  }
}
```

Chạy được. Nhưng nhìn vào nó sau ba tháng:

1. **Mỗi chính sách mới là một lần sửa `Event`**: thêm một hằng enum, một nhánh `switch`, vài trường mới. `Event` là aggregate root quan trọng nhất của TicketHub; mỗi lần sửa nó là một lần có thể làm hỏng luật giữ ghế. Đây chính là vi phạm nguyên lý đóng/mở (OCP, [G3.01](01-nguyen-ly.md)).
2. **Trường rác.** `Event` dùng giá cố định vẫn mang `earlyBirdUntil`, `studentPercent`, đều `null` hoặc `0`. Ai đó đặt `pricingType = EARLY_BIRD` mà quên đặt `earlyBirdUntil` thì `NullPointerException` lúc bán vé.
3. **Kết hợp không được.** "Sinh viên mua sớm" cần một hằng `EARLY_BIRD_STUDENT` mới, với n chính sách là tới 2ⁿ tổ hợp.
4. **Test khó.** Muốn test riêng cách tính early bird, bạn phải dựng nguyên một `Event` có ghế, có sơ đồ.

### 2.3. Đời thường

Bạn mở Google Maps hỏi đường từ nhà tới sân vận động. Ứng dụng hỏi: ô tô, xe máy hay đi bộ? **Câu hỏi giống nhau** ("đường nào từ A tới B"), nhưng **cách tính khác nhau**: ô tô tránh đường cấm, xe máy đi được hẻm, đi bộ đi được cầu thang. Google Maps không có một hàm khổng lồ với `if (phương tiện == ...)` rải khắp nơi; mỗi phương tiện là một **chiến lược** tìm đường, cắm vào cùng một chỗ.

### 2.4. Định nghĩa

**Strategy** định nghĩa một họ thuật toán, đóng gói từng thuật toán thành một đối tượng riêng, và cho chúng **thay thế được cho nhau**. Đối tượng dùng thuật toán (gọi là **context**) chỉ biết interface, không biết thuật toán cụ thể nào đang chạy.

```mermaid
classDiagram
    direction LR
    class Event {
        -PricingPolicy pricing
        +totalOf(List~Seat~ seats, Instant at) long
    }
    class PricingPolicy {
        <<interface>>
        +priceOf(Seat seat, Instant at) long
    }
    class FixedZonePricing {
        +priceOf(Seat seat, Instant at) long
    }
    class EarlyBirdPricing {
        -PricingPolicy base
        -int percent
        -Instant until
        +priceOf(Seat seat, Instant at) long
    }
    Event --> PricingPolicy : context dùng strategy
    FixedZonePricing ..|> PricingPolicy
    EarlyBirdPricing ..|> PricingPolicy
    EarlyBirdPricing --> PricingPolicy : base
```

Đây đúng là phần `PricingPolicy`, `FixedZonePricing`, `EarlyBirdPricing` và mũi tên `Event --> "1" PricingPolicy` trong [class diagram M0](../../architecture/class-diagram-m0.md).

### 2.5. Code chạy được

Bản dưới dùng `long` cho tiền VND và một `Seat` rút gọn có `zone`, để bạn tập trung vào pattern. Bản thật cho DOM-04 dùng `Money` và phải xử lý làm tròn (mục 9.1).

```java
import java.time.Instant;
import java.util.List;

public class StrategyDemo {

  record Zone(String name, long basePriceVnd) {}

  record Seat(String code, Zone zone) {}

  // ===== Cách ngây thơ: switch theo loại chính sách, nằm trong Event =====
  enum PricingType {
    FIXED,
    EARLY_BIRD,
    STUDENT
  }

  static final class NaiveEvent {
    PricingType pricingType = PricingType.FIXED;
    Instant earlyBirdUntil; // chỉ dùng khi EARLY_BIRD
    int earlyBirdPercent; // chỉ dùng khi EARLY_BIRD
    int studentPercent; // chỉ dùng khi STUDENT

    long priceOf(Seat seat, Instant at) {
      long base = seat.zone().basePriceVnd();
      return switch (pricingType) {
        case FIXED -> base;
        case EARLY_BIRD -> at.isBefore(earlyBirdUntil) ? base * (100 - earlyBirdPercent) / 100 : base;
        case STUDENT -> base * (100 - studentPercent) / 100;
      };
    }
  }

  // ===== Strategy =====

  /** Chiến lược tính giá một ghế tại một thời điểm. */
  @FunctionalInterface
  interface PricingPolicy {
    long priceOf(Seat seat, Instant at);
  }

  static final class FixedZonePricing implements PricingPolicy {
    @Override
    public long priceOf(Seat seat, Instant at) {
      return seat.zone().basePriceVnd();
    }
  }

  /** Giảm percent% nếu mua trước until; còn lại hỏi chính sách gốc. */
  static final class EarlyBirdPricing implements PricingPolicy {
    private final PricingPolicy base;
    private final int percent;
    private final Instant until;

    EarlyBirdPricing(PricingPolicy base, int percent, Instant until) {
      this.base = base;
      this.percent = percent;
      this.until = until;
    }

    @Override
    public long priceOf(Seat seat, Instant at) {
      long full = base.priceOf(seat, at);
      return at.isBefore(until) ? full * (100 - percent) / 100 : full;
    }
  }

  /** Context: chỉ biết interface, không biết đang dùng chiến lược nào. */
  static final class Event {
    private final PricingPolicy pricing;

    Event(PricingPolicy pricing) {
      this.pricing = pricing;
    }

    long totalOf(List<Seat> seats, Instant at) {
      return seats.stream().mapToLong(s -> pricing.priceOf(s, at)).sum();
    }
  }

  public static void main(String[] args) {
    Zone vip = new Zone("VIP", 1_500_000);
    Zone standard = new Zone("Standard", 500_000);
    List<Seat> seats = List.of(new Seat("A1", vip), new Seat("C5", standard));

    Instant early = Instant.parse("2027-01-15T03:00:00Z");
    Instant late = Instant.parse("2027-02-20T03:00:00Z");
    Instant deadline = Instant.parse("2027-02-01T00:00:00Z");

    PricingPolicy fixed = new FixedZonePricing();
    PricingPolicy earlyBird = new EarlyBirdPricing(fixed, 20, deadline);
    PricingPolicy free = (seat, at) -> 0; // chiến lược viết bằng lambda
    PricingPolicy studentOnEarlyBird = (seat, at) -> earlyBird.priceOf(seat, at) * 90 / 100;

    record Row(String name, PricingPolicy p) {}
    for (Row r :
        List.of(
            new Row("Fixed", fixed),
            new Row("EarlyBird 20%", earlyBird),
            new Row("Free (lambda)", free),
            new Row("SV -10% trên EarlyBird", studentOnEarlyBird))) {
      Event event = new Event(r.p());
      System.out.printf(
          "%-24s 15/01: %,10d   20/02: %,10d%n", r.name(), event.totalOf(seats, early), event.totalOf(seats, late));
    }

    NaiveEvent naive = new NaiveEvent();
    naive.pricingType = PricingType.EARLY_BIRD;
    naive.earlyBirdUntil = deadline;
    naive.earlyBirdPercent = 20;
    System.out.println("naive A1 15/01: " + naive.priceOf(seats.get(0), early));
  }
}
```

Kết quả (đã chạy thật), tổng tiền của hai ghế A1 (VIP) và C5 (Standard):

```
Fixed                    15/01:  2,000,000   20/02:  2,000,000
EarlyBird 20%            15/01:  1,600,000   20/02:  2,000,000
Free (lambda)            15/01:          0   20/02:          0
SV -10% trên EarlyBird   15/01:  1,440,000   20/02:  1,800,000
naive A1 15/01: 1200000
```

Kiểm tra bằng tay dòng thứ hai: ngày 15/01 trước hạn, nên A1 = 1.500.000 × 80% = 1.200.000 và C5 = 500.000 × 80% = 400.000, tổng 1.600.000. Ngày 20/02 đã qua hạn nên trả giá gốc 2.000.000. Dòng cuối: 1.600.000 × 90% = 1.440.000.

Điểm quan trọng: **`Event` không đổi một ký tự nào** khi ta thêm "Free" và "Sinh viên trên Early bird". Ta chỉ tạo thêm đối tượng và cắm vào.

### 2.6. Bên trong: Strategy trong Java hiện đại

**Strategy một method = functional interface = lambda.** Vì `PricingPolicy` chỉ có một method trừu tượng, Java cho viết nó bằng lambda (`(seat, at) -> 0`). Bạn đã dùng Strategy nhiều lần mà không gọi tên:

| Ở đâu | Strategy là | Context là |
|---|---|---|
| `new PriorityQueue<>(Comparator.comparing(Hold::expiresAt))` ([G0.09](../gd0-nen-tang/09-heap.md)) | `Comparator` | `PriorityQueue` |
| `list.sort(Comparator.reverseOrder())` | `Comparator` | thuật toán sắp xếp |
| `executor.submit(task)` | `Runnable`/`Callable` | `ExecutorService` |

**Strategy bọc strategy.** `EarlyBirdPricing` nhận một `PricingPolicy base` và hỏi nó trước khi giảm giá. Đây là **Decorator** ([G3.04](04-pattern-structural.md)) áp lên một Strategy. Nhờ vậy "sinh viên mua sớm" không cần lớp mới: `new StudentPricing(new EarlyBirdPricing(fixed, 20, deadline), 10)`. Hai pattern hay đi cùng nhau như vậy.

**Ai chọn strategy?** Không phải `Event`. Strategy được **chọn lúc tạo sự kiện** (lệnh `event create` ở CLI hoặc cấu hình) và **truyền vào** `Event`. Đây là dependency injection ([G3.02](02-dependency-injection.md)): `Event` nhận một `PricingPolicy`, không tự `new` ra nó.

### 2.7. Giá phải trả và khi nào KHÔNG dùng

**Giá:**
- Thêm interface và các lớp. Người đọc code phải đi tìm "strategy nào đang được cắm vào `Event` này", câu trả lời nằm ở composition root, không nằm trong `Event`.
- Bên tạo strategy phải **biết các strategy khác nhau thế nào** để chọn đúng.
- Mọi strategy phải dùng **chung một chữ ký**. Nếu một chính sách mới cần dữ liệu khác (ví dụ "giảm giá theo số vé trong cùng booking" cần biết cả booking, không chỉ một ghế), bạn phải sửa interface, và mọi strategy cũ sửa theo. Chọn tham số cho interface là quyết định quan trọng nhất (mục 9.1).

**Không dùng khi:**
- Chỉ có **hai** biến thể cố định và gần như chắc chắn không thêm. Một `if` rõ ràng hơn.
- "Thuật toán" chỉ khác nhau ở **một con số** (5% hay 10%): đó là **tham số**, không phải strategy. Đừng tạo `FivePercentPricing` và `TenPercentPricing`.

> ✅ **Tự kiểm tra 2:** (a) Với `studentOnEarlyBird` ở trên, A1 mua ngày 20/02 giá bao nhiêu? (b) Vì sao `Comparator` trong `PriorityQueue` là Strategy chứ không phải State?
> <details><summary>Đáp án</summary>(a) Đã qua hạn early bird nên base trả 1.500.000; sinh viên giảm 10% còn 1.350.000. (b) <code>Comparator</code> là một <b>thuật toán so sánh được chọn từ bên ngoài</b> và không đổi trong suốt đời của hàng đợi. State thì ngược lại: đối tượng <b>tự đổi</b> hành vi của mình khi trạng thái bên trong đổi.</details>

---

## 3. State: hành vi phụ thuộc trạng thái (DOM-03)

### 3.1. Tình huống

Một ghế của Rock Night có ba trạng thái và bốn hành động. Cùng một hành động `confirm()`:
- ghế đang `HELD`: hợp lệ, ghế thành `BOOKED`;
- ghế đang `AVAILABLE`: lỗi, chưa ai giữ thì xác nhận cái gì;
- ghế đang `BOOKED`: lỗi, bán rồi.

Nghĩa là **hành vi của method phụ thuộc trạng thái hiện tại**. Đó chính là bài toán mà State pattern sinh ra để giải. Nhưng TicketHub hiện **không** dùng State pattern đầy đủ. Mục này giải thích vì sao đó là lựa chọn đúng.

### 3.2. Cách ngây thơ: các cờ boolean

```java
// KHÔNG làm thế này
boolean held;
boolean booked;
```

Hai cờ boolean cho 2² = **4 tổ hợp**, nhưng chỉ có **3** trạng thái hợp lệ. Tổ hợp `held = true, booked = true` vô nghĩa nhưng code vẫn tạo ra được, ví dụ khi `confirm()` quên đặt `held = false`. Và mỗi method phải kiểm tra kiểu `if (held && !booked)`. Với `n` cờ có 2ⁿ tổ hợp, đa số là trạng thái "không thể có" nhưng vẫn phải phòng.

Sửa bậc một: **một enum** `SeatStatus` với đúng 3 giá trị. Trạng thái không hợp lệ giờ **không biểu diễn được**. Đó là điều `SeatStatus.java` đã làm.

### 3.3. Cách TicketHub đang làm: enum + một hàm chuyển trạng thái

Trích từ `src/main/java/io/tickethub/domain/Seat.java` (code thật, DOM-02/DOM-03):

```java
public void hold() {
  if (status != AVAILABLE) {
    throw new SeatNotAvailableException(code, status);
  }
  status = HELD;
}

public void confirm() {
  transition(HELD, BOOKED);
}

public void release() {
  transition(HELD, AVAILABLE);
}

public void cancel() {
  transition(BOOKED, AVAILABLE);
}

private void transition(SeatStatus expected, SeatStatus target) {
  if (status != expected) {
    throw new InvalidSeatTransitionException(code, status, target);
  }
  status = target;
}
```

Cách đọc: **mỗi hành động là một dòng**, và dòng đó **chính là một hàng trong bảng** DOM-03. `confirm()` = "từ `HELD` sang `BOOKED`". Không có setter `setStatus`, nên không ai đi tắt được. Riêng `hold()` viết tay vì nó ném lỗi **khác** (`SeatNotAvailableException`: "ghế không còn trống" là lỗi nghiệp vụ người dùng gặp thường xuyên, khác với "chuyển trạng thái sai" là lỗi lập trình hoặc lỗi luồng).

### 3.4. State pattern đầy đủ

**Đời thường:** máy bán nước tự động. Nút "Chọn nước" làm gì tùy máy đang ở trạng thái nào: **chưa bỏ tiền** thì hiện "Vui lòng bỏ tiền"; **đã bỏ tiền** thì nhả lon; **hết hàng** thì trả lại tiền. Thay vì một hàm `chonNuoc()` đầy `if`, máy có ba "chế độ", mỗi chế độ tự biết nút bấm nghĩa là gì và **chế độ tiếp theo** là gì.

**Định nghĩa:** **State** cho phép một đối tượng đổi hành vi khi trạng thái bên trong đổi, như thể nó đổi lớp. Mỗi trạng thái là **một lớp riêng**, cài cùng một interface; đối tượng chính (context) giữ trạng thái hiện tại và **ủy quyền** mọi hành động cho nó.

```mermaid
classDiagram
    direction LR
    class StateSeat {
        -SeatState state
        +hold()
        +confirm()
        +release()
        +cancel()
    }
    class SeatState {
        <<interface>>
        +hold() SeatState
        +confirm() SeatState
        +release() SeatState
        +cancel() SeatState
    }
    class Available {
        +hold() SeatState
    }
    class Held {
        +confirm() SeatState
        +release() SeatState
    }
    class Booked {
        +cancel() SeatState
    }
    StateSeat --> SeatState : trạng thái hiện tại
    Available ..|> SeatState
    Held ..|> SeatState
    Booked ..|> SeatState
```

Code dưới đây cài **cả hai cách** và chạy cả **12 ô** của ma trận (3 trạng thái × 4 hành động) trên từng cách để so kết quả:

```java
public class StateDemo {

  enum Status {
    AVAILABLE,
    HELD,
    BOOKED
  }

  enum Action {
    HOLD,
    CONFIRM,
    RELEASE,
    CANCEL
  }

  static final class TransitionException extends RuntimeException {
    TransitionException(String message) {
      super(message);
    }
  }

  // ===== Cách 1: enum + một hàm transition (giống Seat.java thật) =====
  static final class EnumSeat {
    private Status status = Status.AVAILABLE;

    void hold() {
      if (status != Status.AVAILABLE) {
        throw new TransitionException("không còn trống");
      }
      status = Status.HELD;
    }

    void confirm() {
      transition(Status.HELD, Status.BOOKED);
    }

    void release() {
      transition(Status.HELD, Status.AVAILABLE);
    }

    void cancel() {
      transition(Status.BOOKED, Status.AVAILABLE);
    }

    private void transition(Status expected, Status target) {
      if (status != expected) {
        throw new TransitionException(status + " -> " + target);
      }
      status = target;
    }
  }

  // ===== Cách 2: State pattern kiểu GoF, mỗi trạng thái một lớp =====
  sealed interface SeatState permits Available, Held, Booked {
    Status status();

    default SeatState hold() {
      throw new TransitionException("không còn trống");
    }

    default SeatState confirm() {
      throw new TransitionException(status() + " -> BOOKED");
    }

    default SeatState release() {
      throw new TransitionException(status() + " -> AVAILABLE");
    }

    default SeatState cancel() {
      throw new TransitionException(status() + " -> AVAILABLE");
    }
  }

  record Available() implements SeatState {
    public Status status() {
      return Status.AVAILABLE;
    }

    @Override
    public SeatState hold() {
      return new Held();
    }
  }

  record Held() implements SeatState {
    public Status status() {
      return Status.HELD;
    }

    @Override
    public SeatState confirm() {
      return new Booked();
    }

    @Override
    public SeatState release() {
      return new Available();
    }
  }

  record Booked() implements SeatState {
    public Status status() {
      return Status.BOOKED;
    }

    @Override
    public SeatState cancel() {
      return new Available();
    }
  }

  /** Context: giữ trạng thái hiện tại, ủy quyền mọi hành động cho nó. */
  static final class StateSeat {
    private SeatState state = new Available();

    void hold() {
      state = state.hold();
    }

    void confirm() {
      state = state.confirm();
    }

    void release() {
      state = state.release();
    }

    void cancel() {
      state = state.cancel();
    }

    Status status() {
      return state.status();
    }
  }

  // ===== Chạy cả 12 ô của ma trận trên cả hai cách và so sánh =====

  static String runEnum(Status from, Action action) {
    EnumSeat s = new EnumSeat();
    if (from != Status.AVAILABLE) s.hold();
    if (from == Status.BOOKED) s.confirm();
    try {
      switch (action) {
        case HOLD -> s.hold();
        case CONFIRM -> s.confirm();
        case RELEASE -> s.release();
        case CANCEL -> s.cancel();
      }
      return s.status.name();
    } catch (TransitionException e) {
      return "LỖI";
    }
  }

  static String runState(Status from, Action action) {
    StateSeat s = new StateSeat();
    if (from != Status.AVAILABLE) s.hold();
    if (from == Status.BOOKED) s.confirm();
    try {
      switch (action) {
        case HOLD -> s.hold();
        case CONFIRM -> s.confirm();
        case RELEASE -> s.release();
        case CANCEL -> s.cancel();
      }
      return s.status().name();
    } catch (TransitionException e) {
      return "LỖI";
    }
  }

  public static void main(String[] args) {
    System.out.printf("%-10s %-8s %-10s %-10s%n", "Từ", "Lệnh", "Enum", "State");
    int same = 0;
    for (Status from : Status.values()) {
      for (Action a : Action.values()) {
        String e = runEnum(from, a);
        String st = runState(from, a);
        if (e.equals(st)) same++;
        System.out.printf("%-10s %-8s %-10s %-10s%n", from, a, e, st);
      }
    }
    System.out.println("Trùng khớp: " + same + "/12");
  }
}
```

Kết quả (đã chạy thật):

```
Từ         Lệnh     Enum       State
AVAILABLE  HOLD     HELD       HELD
AVAILABLE  CONFIRM  LỖI        LỖI
AVAILABLE  RELEASE  LỖI        LỖI
AVAILABLE  CANCEL   LỖI        LỖI
HELD       HOLD     LỖI        LỖI
HELD       CONFIRM  BOOKED     BOOKED
HELD       RELEASE  AVAILABLE  AVAILABLE
HELD       CANCEL   LỖI        LỖI
BOOKED     HOLD     LỖI        LỖI
BOOKED     CONFIRM  LỖI        LỖI
BOOKED     RELEASE  LỖI        LỖI
BOOKED     CANCEL   AVAILABLE  AVAILABLE
Trùng khớp: 12/12
```

Hai cách cho **cùng hành vi** trên cả 12 ô, đúng 4 ô hợp lệ khớp bảng DOM-03. Vậy chọn cách nào là câu hỏi về **chi phí đọc, sửa và mở rộng**, không phải về đúng sai.

### 3.5. So sánh cho trường hợp ghế

| Tiêu chí | Enum + `transition` (Seat.java) | State pattern (mỗi trạng thái một lớp) |
|---|---|---|
| Số dòng cho logic chuyển trạng thái | Khoảng 25 (4 method + `transition`) | Khoảng 60 (interface + 3 lớp + context) |
| Muốn xem **toàn bộ luật** | Đọc một chỗ, 4 dòng liền nhau, giống hệt bảng DOM-03 | Mở 3 lớp, ghép trong đầu |
| Thêm **trạng thái** mới (ví dụ `BLOCKED`: ban tổ chức khóa ghế để dành cho khách mời) | Thêm hằng enum, thêm/sửa vài dòng `transition` | Thêm một lớp mới, có thể phải sửa lớp cũ để chuyển sang nó |
| Thêm **hành động** mới (`block()`) | Thêm một method | Thêm method vào interface **và** cân nhắc ở mọi lớp trạng thái |
| Mỗi trạng thái có **dữ liệu riêng** | Khó: mọi trường nằm chung trong `Seat`, có trường chỉ có nghĩa ở vài trạng thái | **Tự nhiên**: `record Held(HoldId by)` |
| Mỗi trạng thái có **hành vi khác nhau thật sự** (không chỉ cho/không cho) | Phải `switch` trong method | **Tự nhiên**: mỗi lớp một cách làm |
| Ném lỗi khác nhau tùy hành động (`hold` ném `SeatNotAvailableException`) | Dễ, viết riêng method `hold` | Được, nhưng rải ở `default` method |
| Test DOM-03 | `SeatTransitionTest` đã phủ 12 ô | Như nhau: test qua `Seat`, không quan tâm bên trong |

**Kết luận cho `Seat`: giữ enum + `transition`.** Lý do cụ thể:

1. Hành vi của ghế ở mỗi trạng thái chỉ là **"cho phép hay không, và đổi sang đâu"**. Không có trạng thái nào làm một việc khác hẳn (gửi email, tính tiền...). State pattern tỏa sáng khi mỗi trạng thái **làm việc khác nhau**; ở đây chẳng có gì để tỏa sáng.
2. Ghế **không có dữ liệu riêng theo trạng thái**. Ai giữ ghế, giữ tới khi nào: thông tin đó nằm ở `Hold`, không nằm trong `Seat`.
3. Bảng luật **vừa một màn hình**, đọc một chỗ là hết. Tách ra ba lớp làm luật **khó nhìn hơn**, đi ngược mục tiêu của pattern.
4. Đây là nguyên tắc KISS và YAGNI ([G3.01](01-nguyen-ly.md)): khi nào có nhu cầu thật thì tách, việc tách lúc đó cũng không khó vì luật đã gom ở một chỗ.

### 3.6. Khi nào State pattern thắng: booking ở M3

Đến M3 có thanh toán thật, vòng đời booking trông khác hẳn:

| Trạng thái | Dữ liệu riêng | `cancel()` làm gì |
|---|---|---|
| `PendingPayment` | lần giữ hết hạn lúc nào | Hủy, nhả ghế, **không** hoàn tiền (chưa trả) |
| `Paid` | mã thanh toán, số tiền | Hoàn tiền theo luật: còn ≥ 7 ngày hoàn 100%, ít hơn hoàn 50% |
| `Cancelled` | lý do | Lỗi: đã hủy rồi |
| `Refunded` | mã thanh toán, số đã hoàn | Lỗi: đã hoàn tiền rồi |

Giờ mỗi trạng thái **mang dữ liệu khác nhau** và `cancel()` **làm việc khác nhau**: đúng hình dạng của State. Java hiện đại có một cách viết gọn: **sealed interface + record cho từng trạng thái + `switch` pattern matching**.

```java
import java.time.Duration;
import java.time.Instant;

public class BookingStateDemo {

  /**
   * Vòng đời booking ở M3 (khi có thanh toán thật). Mỗi trạng thái mang DỮ LIỆU RIÊNG của nó:
   * chỉ Paid mới có paymentRef, chỉ Refunded mới có số tiền đã hoàn.
   */
  sealed interface BookingState {
    record PendingPayment(Instant holdExpiresAt) implements BookingState {}

    record Paid(String paymentRef, long amountVnd) implements BookingState {}

    record Cancelled(String reason) implements BookingState {}

    record Refunded(String paymentRef, long refundedVnd) implements BookingState {}
  }

  /** Hủy: mỗi trạng thái xử lý khác nhau, không chỉ là "được hay không". */
  static BookingState cancel(BookingState state, Instant now, Instant eventStartsAt) {
    return switch (state) {
      case BookingState.PendingPayment p -> new BookingState.Cancelled("Khách hủy trước khi trả tiền");
      case BookingState.Paid paid -> {
        Duration left = Duration.between(now, eventStartsAt);
        long refund = left.toDays() >= 7 ? paid.amountVnd() : paid.amountVnd() / 2; // luật hoàn tiền
        yield new BookingState.Refunded(paid.paymentRef(), refund);
      }
      case BookingState.Cancelled c -> throw new IllegalStateException("Đã hủy rồi");
      case BookingState.Refunded r -> throw new IllegalStateException("Đã hoàn tiền rồi");
    };
  }

  public static void main(String[] args) {
    Instant starts = Instant.parse("2027-03-01T13:00:00Z");
    BookingState paid = new BookingState.Paid("pn_7", 2_000_000);

    System.out.println(cancel(paid, Instant.parse("2027-02-10T00:00:00Z"), starts));
    System.out.println(cancel(paid, Instant.parse("2027-02-27T00:00:00Z"), starts));
    System.out.println(cancel(new BookingState.PendingPayment(starts), Instant.parse("2027-02-27T00:00:00Z"), starts));
    try {
      cancel(new BookingState.Cancelled("x"), Instant.parse("2027-02-27T00:00:00Z"), starts);
    } catch (IllegalStateException e) {
      System.out.println("lỗi: " + e.getMessage());
    }
  }
}
```

Kết quả (đã chạy thật):

```
Refunded[paymentRef=pn_7, refundedVnd=2000000]
Refunded[paymentRef=pn_7, refundedVnd=1000000]
Cancelled[reason=Khách hủy trước khi trả tiền]
lỗi: Đã hủy rồi
```

Ngày 10/02 còn 19 ngày nên hoàn đủ; ngày 27/02 còn 2 ngày nên hoàn một nửa.

**Lợi ích lớn nhất: trình biên dịch canh giúp bạn.** Vì `BookingState` là `sealed`, `switch` biết hết các trường hợp. Thử thêm `record CheckedIn(String gate) implements BookingState {}` mà không thêm `case` tương ứng, `javac` báo ngay (đã thử):

```
error: the switch expression does not cover all possible input values
```

Đây là một biến thể của State: thay vì đặt hành vi **trong** từng lớp trạng thái (GoF), ta đặt hành vi trong **một hàm `switch`** theo trạng thái. Đánh đổi: thêm **hành động** mới (`refundPartially`) dễ hơn (thêm một hàm `switch`), thêm **trạng thái** mới phải sửa mọi hàm `switch` (nhưng trình biên dịch chỉ hết chỗ cho bạn). Với GoF thì ngược lại. Không cách nào thắng tuyệt đối; chọn theo thứ hay thay đổi hơn.

> ✅ **Tự kiểm tra 3:** Ban tổ chức muốn thêm trạng thái ghế `BLOCKED` (khóa để dành khách mời), chỉ chuyển được `AVAILABLE ⇄ BLOCKED`. Với `Seat.java` hiện tại bạn phải sửa những gì? Điều này có làm bạn đổi ý sang State pattern không?
> <details><summary>Đáp án</summary>Thêm hằng <code>BLOCKED</code> vào <code>SeatStatus</code>; thêm hai method <code>block()</code> = <code>transition(AVAILABLE, BLOCKED)</code> và <code>unblock()</code> = <code>transition(BLOCKED, AVAILABLE)</code>; thêm ký hiệu cho sơ đồ CLI; cập nhật glossary, state diagram và ma trận trong <code>SeatTransitionTest</code> (giờ là 4 × 6 = 24 ô, test <code>matrixCoversEveryStatusAndAction</code> sẽ fail cho tới khi bạn khai báo đủ). Vẫn chỉ là "cho phép hay không", không có hành vi riêng, nên <b>không</b> cần State pattern.</details>

---

## 4. Command: biến thao tác thành đối tượng (SEAT-08)

### 4.1. Tình huống

Ở CLI, bạn gõ nhầm `seat hold e1 A1 A2` thay vì `B1 B2`. SEAT-08 yêu cầu lệnh `undo`:
- mỗi thao tác thay đổi trạng thái là một **Command** có `execute()` và `undo()`;
- lịch sử là một **stack**, tối đa 50 thao tác;
- `undo` khi stack rỗng thì báo "Không có gì để hoàn tác".

### 4.2. Hai cách ngây thơ

**Cách A: nhớ "lệnh cuối là gì" bằng chuỗi.**

```java
String lastAction = "hold";       // hoặc "confirm", "cancel"...
List<String> lastArgs = ...;
void undo() {
  switch (lastAction) {
    case "hold" -> ...    // phải biết hold đã tạo ra holdId nào? Không lưu!
  }
}
```

Chỉ nhớ được một lệnh. Không lưu được **kết quả** của lệnh (mã lần giữ vừa tạo), nên không biết nhả lần giữ nào. Mỗi loại lệnh mới là thêm một nhánh `switch` ở một nơi xa chỗ cài lệnh đó.

**Cách B: chụp ảnh toàn bộ trạng thái trước mỗi lệnh (Memento).** Trước mỗi lệnh, sao chép trạng thái mọi ghế; `undo` thì khôi phục bản sao. Tính thử: 10 sự kiện × 200 ghế × 50 bản = 100.000 trạng thái ghế, vài MB, **bộ nhớ không phải vấn đề** ở M0. Vấn đề là **đúng sai**:

```
 20:00:00  seat hold A1 A2        (chụp ảnh S0: A1, A2, A3 đều trống)
 20:03:00  seat hold A3           (chụp ảnh S1: A1 A2 giữ, A3 trống)
 20:10:00  (lần giữ A1 A2 hết hạn, expireHolds nhả A1 A2)
 20:11:00  undo                   → khôi phục S1: A1 A2 lại thành HELD!
```

Khôi phục ảnh S1 **hồi sinh** một lần giữ đã hết hạn. Ảnh chụp không phân biệt "thay đổi do lệnh của bạn" với "thay đổi do thời gian hoặc do người khác". Ở M3 có nhiều khách cùng lúc thì còn tệ hơn: undo của bạn xóa luôn ghế người khác vừa giữ. Undo phải đảo ngược **đúng việc lệnh đó đã làm**, không phải quay ngược cả thế giới.

### 4.3. Đời thường

Ở nhà hàng, bạn gọi món. Người phục vụ **ghi lên phiếu**: bàn 5, một phở bò, không hành. Phiếu đó là một **đồ vật**: được xếp hàng chờ bếp, được ghim lại để tính tiền, và nếu bạn đổi ý, người phục vụ tìm đúng phiếu đó để **gạch đi**. Bếp (người làm thật) không cần biết ai gọi; người phục vụ (người cầm phiếu) không cần biết nấu phở.

### 4.4. Định nghĩa và các vai

**Command** đóng gói một yêu cầu thành **một đối tượng**, nhờ vậy có thể lưu yêu cầu vào danh sách, xếp hàng, ghi log, và **hoàn tác**.

| Vai (theo GoF) | Ở nhà hàng | Ở SEAT-08 |
|---|---|---|
| **Command** (interface) | Mẫu phiếu gọi món | `Command` với `execute()`, `undo()` |
| **ConcreteCommand** | Một phiếu cụ thể | `HoldSeatsCommand(A1, A2)` |
| **Receiver** (người làm thật) | Bếp | `Event` (hoặc use case `HoldSeats`) |
| **Invoker** (người cầm và chạy phiếu) | Người phục vụ | `CommandHistory` |
| **Client** (người tạo phiếu) | Khách | Lớp lệnh CLI đọc `seat hold ...` |

```mermaid
classDiagram
    direction LR
    class Command {
        <<interface>>
        +execute()
        +undo()
        +undoable() boolean
    }
    class HoldSeatsCommand {
        -Board board
        -List~String~ codes
        -String holdId
        +execute()
        +undo()
    }
    class ConfirmHoldCommand {
        -Board board
        -String holdId
        +execute()
        +undo()
        +undoable() boolean
    }
    class CommandHistory {
        -Deque~Command~ stack
        -int limit
        +run(Command c)
        +undo() String
    }
    class Board {
        +hold(List~String~ codes) String
        +release(String holdId)
        +confirm(String holdId)
    }
    HoldSeatsCommand ..|> Command
    ConfirmHoldCommand ..|> Command
    CommandHistory o-- "0..*" Command : lịch sử
    HoldSeatsCommand --> Board : receiver
    ConfirmHoldCommand --> Board : receiver
```

### 4.5. Code chạy được

`Board` là bản thu nhỏ của `Event`, chỉ đủ để thấy Command chạy. Giới hạn lịch sử để **2** thay vì 50 cho dễ thấy lệnh cũ bị đẩy ra.

```java
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public class CommandDemo {

  enum Status {
    AVAILABLE,
    HELD,
    BOOKED
  }

  /** Bản thu nhỏ của Event: chỉ đủ để thấy Command chạy thế nào. */
  static final class Board {
    final Map<String, Status> seats = new TreeMap<>();
    private final Map<String, List<String>> holds = new LinkedHashMap<>();
    private int nextHold = 1;

    Board(String... codes) {
      for (String c : codes) seats.put(c, Status.AVAILABLE);
    }

    /** Tất cả hoặc không. Trả về mã lần giữ. */
    String hold(List<String> codes) {
      for (String c : codes) {
        if (seats.get(c) != Status.AVAILABLE) {
          throw new IllegalStateException("Ghế " + c + " không còn trống");
        }
      }
      codes.forEach(c -> seats.put(c, Status.HELD));
      String id = "h" + nextHold++;
      holds.put(id, List.copyOf(codes));
      return id;
    }

    void release(String holdId) {
      List<String> codes = holds.remove(holdId);
      codes.forEach(c -> seats.put(c, Status.AVAILABLE));
    }

    void confirm(String holdId) {
      List<String> codes = holds.remove(holdId);
      codes.forEach(c -> seats.put(c, Status.BOOKED));
    }

    @Override
    public String toString() {
      return seats.toString();
    }
  }

  interface Command {
    void execute();

    void undo();

    /** Mặc định hoàn tác được; lệnh nào không hoàn tác được thì trả false. */
    default boolean undoable() {
      return true;
    }

    String describe();
  }

  static final class HoldSeatsCommand implements Command {
    private final Board board;
    private final List<String> codes;
    private String holdId; // KẾT QUẢ của execute, cần cho undo

    HoldSeatsCommand(Board board, List<String> codes) {
      this.board = board;
      this.codes = List.copyOf(codes);
    }

    @Override
    public void execute() {
      holdId = board.hold(codes);
    }

    @Override
    public void undo() {
      board.release(holdId);
    }

    @Override
    public String describe() {
      return "giữ " + codes + (holdId == null ? "" : " (" + holdId + ")");
    }

    String holdId() {
      return holdId;
    }
  }

  static final class ConfirmHoldCommand implements Command {
    private final Board board;
    private final String holdId;

    ConfirmHoldCommand(Board board, String holdId) {
      this.board = board;
      this.holdId = holdId;
    }

    @Override
    public void execute() {
      board.confirm(holdId);
    }

    @Override
    public void undo() {
      throw new UnsupportedOperationException("Xác nhận không hoàn tác được");
    }

    @Override
    public boolean undoable() {
      return false;
    }

    @Override
    public String describe() {
      return "xác nhận " + holdId;
    }
  }

  static final class CommandHistory {
    private final int limit;
    private final Deque<Command> stack = new ArrayDeque<>();

    CommandHistory(int limit) {
      this.limit = limit;
    }

    void run(Command c) {
      c.execute(); // lỗi thì ném ra luôn, KHÔNG ghi vào lịch sử
      if (!c.undoable()) {
        stack.clear(); // hàng rào: không cho undo vượt qua lệnh không hoàn tác được
        return;
      }
      stack.push(c);
      if (stack.size() > limit) {
        stack.removeLast(); // bỏ lệnh CŨ NHẤT (đáy stack)
      }
    }

    String undo() {
      Command last = stack.poll();
      if (last == null) {
        return "Không có gì để hoàn tác";
      }
      last.undo();
      return "Đã hoàn tác: " + last.describe();
    }

    int size() {
      return stack.size();
    }
  }

  public static void main(String[] args) {
    Board board = new Board("A1", "A2", "A3", "A4");
    CommandHistory history = new CommandHistory(2); // demo: giới hạn 2 thay vì 50

    HoldSeatsCommand h1 = new HoldSeatsCommand(board, List.of("A1", "A2"));
    history.run(h1);
    System.out.println("1. giữ A1 A2      -> " + board + " | lịch sử: " + history.size());

    history.run(new HoldSeatsCommand(board, List.of("A3")));
    System.out.println("2. giữ A3         -> " + board + " | lịch sử: " + history.size());

    try {
      history.run(new HoldSeatsCommand(board, List.of("A3", "A4")));
    } catch (IllegalStateException e) {
      System.out.println("3. giữ A3 A4      -> lỗi: " + e.getMessage() + " | lịch sử: " + history.size());
    }

    history.run(new HoldSeatsCommand(board, List.of("A4")));
    System.out.println("4. giữ A4         -> " + board + " | lịch sử: " + history.size() + " (lệnh 1 bị đẩy ra)");

    System.out.println("5. " + history.undo() + " -> " + board);
    System.out.println("6. " + history.undo() + " -> " + board);
    System.out.println("7. " + history.undo() + " -> " + board);

    history.run(new ConfirmHoldCommand(board, h1.holdId()));
    System.out.println("8. xác nhận h1    -> " + board + " | lịch sử: " + history.size());
    System.out.println("9. " + history.undo());
  }
}
```

Kết quả (đã chạy thật):

```
1. giữ A1 A2      -> {A1=HELD, A2=HELD, A3=AVAILABLE, A4=AVAILABLE} | lịch sử: 1
2. giữ A3         -> {A1=HELD, A2=HELD, A3=HELD, A4=AVAILABLE} | lịch sử: 2
3. giữ A3 A4      -> lỗi: Ghế A3 không còn trống | lịch sử: 2
4. giữ A4         -> {A1=HELD, A2=HELD, A3=HELD, A4=HELD} | lịch sử: 2 (lệnh 1 bị đẩy ra)
5. Đã hoàn tác: giữ [A4] (h3) -> {A1=HELD, A2=HELD, A3=HELD, A4=AVAILABLE}
6. Đã hoàn tác: giữ [A3] (h2) -> {A1=HELD, A2=HELD, A3=AVAILABLE, A4=AVAILABLE}
7. Không có gì để hoàn tác -> {A1=HELD, A2=HELD, A3=AVAILABLE, A4=AVAILABLE}
8. xác nhận h1    -> {A1=BOOKED, A2=BOOKED, A3=AVAILABLE, A4=AVAILABLE} | lịch sử: 0
9. Không có gì để hoàn tác
```

### 4.6. Đi từng bước: stack lịch sử thay đổi thế nào

Stack vẽ với **đỉnh ở bên trái** (`ArrayDeque.push` thêm vào đầu, `poll` lấy ở đầu):

| Bước | Việc | Stack sau bước | Giải thích |
|---|---|---|---|
| 1 | `run(giữ A1 A2)` → h1 | `[h1]` | Execute thành công rồi mới push |
| 2 | `run(giữ A3)` → h2 | `[h2, h1]` | |
| 3 | `run(giữ A3 A4)` | `[h2, h1]` | `execute` ném lỗi **trước** khi push: lệnh hỏng không vào lịch sử. Không ghế nào đổi (tất cả hoặc không), và bộ đếm mã giữ không tăng |
| 4 | `run(giữ A4)` → h3 | `[h3, h2]` | Push thành `[h3, h2, h1]`, vượt giới hạn 2 nên `removeLast()` bỏ h1 ở **đáy** |
| 5 | `undo` | `[h2]` | Lấy h3 ở đỉnh, nhả A4 |
| 6 | `undo` | `[]` | Lấy h2, nhả A3 |
| 7 | `undo` | `[]` | Rỗng. h1 vẫn đang giữ A1 A2, nhưng đã bị đẩy khỏi lịch sử ở bước 4 nên không undo được nữa |
| 8 | `run(xác nhận h1)` | `[]` | Lệnh không hoàn tác được: **xóa sạch** lịch sử (hàng rào) |
| 9 | `undo` | `[]` | Không còn gì |

### 4.7. Bên trong: những câu hỏi khó của undo

**Vì sao `ArrayDeque` mà không phải `java.util.Stack`?** `Stack` là lớp cũ từ Java 1.0, kế thừa `Vector` (mọi method đều `synchronized`, tốn chi phí khóa không cần thiết), và vì kế thừa `Vector` nên cho chèn vào giữa, phá tính chất stack. Javadoc của `Stack` tự khuyên dùng `Deque`. `ArrayDeque` cho `push`, `poll` ở đầu và `removeLast` ở cuối đều O(1), nên bỏ lệnh cũ nhất khi vượt 50 cũng O(1) ([G0.06](../gd0-nen-tang/06-stack-queue.md)).

**Command phải nhớ kết quả của `execute`.** `HoldSeatsCommand` lưu `holdId` mà `execute` tạo ra. Không có nó thì `undo` không biết nhả lần giữ nào. Quy tắc: **mọi thông tin cần để đảo ngược phải được command tự lưu**, không đi hỏi lại thế giới bên ngoài lúc undo.

**Có thao tác không hoàn tác được.** `confirm` ở M3 nghĩa là **đã thu tiền**. "Hoàn tác" thu tiền không phải là xóa dòng trong database; đó là **hoàn tiền**, một thao tác mới có phí, có thời gian, có thể thất bại. Trong nghiệp vụ, đảo ngược kiểu này gọi là **hành động bù** (compensating action), và bạn sẽ gặp lại nó trong Saga ở M8 ([G9.05](../gd9-system-design/05-pattern-phan-tan.md)). Ở M0 chưa có tiền thật, nhưng thiết kế undo nên tôn trọng ranh giới này ngay từ đầu.

**Undo vượt qua lệnh không hoàn tác được là sai.** Ở bước 8, nếu chỉ bỏ qua lệnh confirm mà giữ lại lịch sử cũ, `undo` sẽ cố nhả h1, mà h1 giờ đã `BOOKED`: `release()` sẽ ném `InvalidSeatTransitionException`. Vì vậy demo dùng **hàng rào**: lệnh không hoàn tác được thì xóa lịch sử. Phương án khác: giữ lịch sử nhưng `undo` báo "Thao tác cuối (xác nhận h1) không hoàn tác được". Cả hai đều chấp nhận được; quan trọng là **không im lặng làm sai**.

**Undo của undo là redo.** Muốn có `redo`, thêm stack thứ hai: `undo` chuyển lệnh từ stack lịch sử sang stack redo; chạy lệnh mới thì xóa stack redo. SEAT-08 không yêu cầu, đừng làm (YAGNI).

**Đừng nhầm với `@Command` của picocli.** `TicketHubApp.java` có `@Command(name = "tickethub", ...)`. Đó là annotation khai báo **lệnh dòng lệnh** của picocli, không liên quan tới Command pattern. Lớp lệnh CLI ở SEAT-08 sẽ **tạo ra** các đối tượng Command (vai Client), chứ không phải chính nó là Command.

### 4.8. Giá phải trả và khi nào KHÔNG dùng

**Giá:**
- Mỗi thao tác thành một lớp: nhiều lớp nhỏ.
- `undo` phải được viết và **test** riêng cho từng lệnh. Một `undo` sai còn nguy hiểm hơn không có `undo`.
- Command giữ tham chiếu tới receiver và dữ liệu; 50 lệnh trong lịch sử là 50 đối tượng sống trong bộ nhớ.

**Không dùng khi:**
- Không cần undo, hàng đợi hay ghi log thao tác. Gọi method trực tiếp là đủ. Tạo `Command` cho mọi thứ "cho chuyên nghiệp" là thêm lớp vô ích.
- Thao tác **chỉ đọc** (`seat map`, `event search`): không thay đổi gì thì không có gì để hoàn tác, đừng đưa vào lịch sử.

> ✅ **Tự kiểm tra 4:** Giới hạn lịch sử là 50. Người dùng giữ ghế 52 lần liên tiếp rồi gõ `undo` liên tục. Bao nhiêu lần `undo` thành công? Lần giữ nào không bao giờ undo được?
> <details><summary>Đáp án</summary>50 lần (đã chạy thử bằng lời giải ở mục 9.3). Hai lần giữ <b>đầu tiên</b> (thứ 1 và thứ 2) bị đẩy ra khỏi đáy stack khi lệnh thứ 51 và 52 vào, nên không undo được; chúng vẫn giữ ghế tới khi hết hạn.</details>

---

## 5. Observer: "có chuyện thì báo tôi" (SEAT-07 → M6)

### 5.1. Tình huống

Rock Night bán hết vé. Khách `u7` vào hàng chờ (SEAT-07). Một khách khác hủy booking, hai ghế B3 B4 trống lại. Theo SEAT-07, người đứng đầu hàng chờ được **tự động giữ ghế**. Rồi sao nữa? `u7` cần **biết** chuyện đó để vào xác nhận trong 10 phút. Ở M0, CLI in ra một dòng thông báo. Ở M6, hệ thống gửi email/SMS qua hàng đợi. Phòng kinh doanh còn muốn đếm "bao nhiêu ghế được bán lại nhờ hàng chờ".

### 5.2. Cách ngây thơ: `Event` tự gọi mọi bên

```java
// Trong Event.cancel(...): KHÔNG làm thế này
waitlist.next().ifPresent(entry -> {
  Hold hold = holdFor(entry);
  emailService.send(entry.customer(), "Bạn đã được giữ ghế...");   // domain gọi email!
  salesReport.countWaitlistSale(hold);                              // domain gọi báo cáo!
});
```

1. **Domain phụ thuộc hạ tầng.** `Event` nằm trong `io.tickethub.domain`, mà package này **không được import** gì từ bên ngoài (`package-info.java` của domain ghi rõ). Email là hạ tầng.
2. **Mỗi phản ứng mới là một lần sửa `Event`.** Thêm SMS, thêm push notification, thêm ghi log kiểm toán: lại sửa aggregate root.
3. **Lỗi lan ngược.** Máy chủ email chậm 30 giây thì lệnh hủy vé cũng chậm 30 giây. Máy chủ email lỗi thì... lệnh hủy vé thất bại?

### 5.3. Đời thường

Bạn bấm chuông **đăng ký kênh YouTube**. Kênh **không cần biết** bạn là ai hay bạn muốn nhận thông báo qua điện thoại hay email. Có video mới thì kênh **phát** một tín hiệu, mọi người đã đăng ký đều nhận. Bạn chán thì **hủy đăng ký**, kênh không phải sửa gì.

### 5.4. Định nghĩa

**Observer** định nghĩa quan hệ một-nhiều: khi một đối tượng (**subject**, bên phát) có chuyện xảy ra, mọi đối tượng đã đăng ký (**observer** hay **listener**, bên nghe) đều được báo, mà bên phát **không phụ thuộc** vào lớp cụ thể của bên nghe.

```mermaid
classDiagram
    direction LR
    class WaitlistEvents {
        -List~WaitlistListener~ listeners
        +subscribe(WaitlistListener l)
        +unsubscribe(WaitlistListener l)
        +publish(WaitlistSeatsHeld e)
    }
    class WaitlistListener {
        <<interface>>
        +onSeatsHeld(WaitlistSeatsHeld e)
    }
    class NotifyCustomer
    class SalesStats
    class AuditLog
    class WaitlistSeatsHeld {
        <<record>>
        +String eventId
        +String customer
        +String holdId
        +List~String~ seats
    }
    WaitlistEvents o-- "0..*" WaitlistListener
    WaitlistEvents ..> WaitlistSeatsHeld : phát
    NotifyCustomer ..|> WaitlistListener
    SalesStats ..|> WaitlistListener
    AuditLog ..|> WaitlistListener
```

**Ranh giới quan trọng:** việc **tự động giữ ghế** cho người đầu hàng chờ là **luật cốt lõi** của sự kiện ("ghế trả lại thì chuyển cho người đầu hàng chờ", class diagram mục 3.2). Nó phải xảy ra **trong** `Event`, cùng lúc với việc trả ghế, không được giao cho một listener có thể lỗi hoặc chạy sau. Observer chỉ dành cho **phản ứng phụ** nằm ngoài aggregate: báo khách, thống kê, ghi log. Câu hỏi để phân biệt: *"Nếu phản ứng này không chạy, dữ liệu có sai không?"* Có thì không phải việc của listener.

### 5.5. Code chạy được: năm kịch bản

```java
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class ObserverDemo {

  /** Sự kiện miền (domain event): một điều ĐÃ xảy ra, đặt tên ở thì quá khứ. */
  record WaitlistSeatsHeld(String eventId, String customer, String holdId, List<String> seats) {}

  @FunctionalInterface
  interface WaitlistListener {
    void onSeatsHeld(WaitlistSeatsHeld e);
  }

  /** Subject: giữ danh sách người đăng ký, báo cho tất cả khi có chuyện. */
  static final class WaitlistEvents {
    private final List<WaitlistListener> listeners;
    private final boolean isolateFailures;

    WaitlistEvents(List<WaitlistListener> storage, boolean isolateFailures) {
      this.listeners = storage;
      this.isolateFailures = isolateFailures;
    }

    void subscribe(WaitlistListener l) {
      listeners.add(l);
    }

    void unsubscribe(WaitlistListener l) {
      listeners.remove(l);
    }

    void publish(WaitlistSeatsHeld e) {
      for (WaitlistListener l : listeners) {
        if (!isolateFailures) {
          l.onSeatsHeld(e);
          continue;
        }
        try {
          l.onSeatsHeld(e);
        } catch (RuntimeException ex) {
          System.out.println("  ! listener lỗi, bỏ qua và đi tiếp: " + ex.getMessage());
        }
      }
    }
  }

  static WaitlistSeatsHeld sample() {
    return new WaitlistSeatsHeld("rock-night", "u7", "h42", List.of("B3", "B4"));
  }

  public static void main(String[] args) {
    WaitlistListener notify =
        e -> System.out.println("  [notify] Gửi " + e.customer() + ": đã giữ " + e.seats() + ", xác nhận trong 10 phút");
    WaitlistListener audit = e -> System.out.println("  [audit] " + e.holdId() + " cho " + e.customer());
    WaitlistListener broken =
        e -> {
          throw new IllegalStateException("SMS gateway timeout");
        };

    System.out.println("1) Bình thường:");
    WaitlistEvents ok = new WaitlistEvents(new ArrayList<>(), false);
    ok.subscribe(notify);
    ok.subscribe(audit);
    ok.publish(sample());

    System.out.println("2) Một listener ném lỗi, KHÔNG cô lập:");
    WaitlistEvents fragile = new WaitlistEvents(new ArrayList<>(), false);
    fragile.subscribe(broken);
    fragile.subscribe(audit);
    try {
      fragile.publish(sample());
    } catch (IllegalStateException e) {
      System.out.println("  lỗi lan ra bên phát: " + e.getMessage() + " (audit không chạy)");
    }

    System.out.println("3) Một listener ném lỗi, CÓ cô lập:");
    WaitlistEvents sturdy = new WaitlistEvents(new ArrayList<>(), true);
    sturdy.subscribe(broken);
    sturdy.subscribe(audit);
    sturdy.publish(sample());

    System.out.println("4) Listener đăng ký thêm listener trong lúc đang phát, với ArrayList:");
    WaitlistEvents reentrant = new WaitlistEvents(new ArrayList<>(), false);
    reentrant.subscribe(e -> reentrant.subscribe(audit));
    try {
      reentrant.publish(sample());
    } catch (java.util.ConcurrentModificationException e) {
      System.out.println("  " + e.getClass().getSimpleName());
    }

    System.out.println("5) Như trên, với CopyOnWriteArrayList:");
    WaitlistEvents cow = new WaitlistEvents(new CopyOnWriteArrayList<>(), false);
    cow.subscribe(e -> cow.subscribe(audit));
    cow.publish(sample());
    System.out.println("  lần phát 1 xong, không lỗi. Phát lần 2:");
    cow.publish(sample());
  }
}
```

Kết quả (đã chạy thật):

```
1) Bình thường:
  [notify] Gửi u7: đã giữ [B3, B4], xác nhận trong 10 phút
  [audit] h42 cho u7
2) Một listener ném lỗi, KHÔNG cô lập:
  lỗi lan ra bên phát: SMS gateway timeout (audit không chạy)
3) Một listener ném lỗi, CÓ cô lập:
  ! listener lỗi, bỏ qua và đi tiếp: SMS gateway timeout
  [audit] h42 cho u7
4) Listener đăng ký thêm listener trong lúc đang phát, với ArrayList:
  ConcurrentModificationException
5) Như trên, với CopyOnWriteArrayList:
  lần phát 1 xong, không lỗi. Phát lần 2:
  [audit] h42 cho u7
```

### 5.6. Bên trong: chuyện gì thật sự xảy ra khi `publish`

**Kịch bản 1: đồng bộ, cùng thread, theo thứ tự đăng ký.** `publish` chỉ là một vòng `for` gọi từng listener. Không có phép màu nào: listener chạy **trên thread của bên phát**, và `publish` chỉ trả về khi **listener cuối cùng** chạy xong. Listener chậm 30 giây thì `publish` chậm 30 giây.

**Kịch bản 2: một listener hỏng làm hỏng tất cả.** Exception của `broken` bay ra khỏi vòng `for`, `audit` đứng sau không bao giờ chạy, và exception lan tới **bên phát**. Nếu bên phát đang ở giữa lệnh hủy vé, lệnh hủy vé bị lỗi vì... máy chủ SMS.

**Kịch bản 3: cô lập lỗi.** Bọc từng lời gọi trong `try/catch`. Đánh đổi: lỗi bị "nuốt", nên **bắt buộc phải ghi log** (ở đây là dòng `!`), nếu không bạn sẽ không bao giờ biết khách không nhận được thông báo.

**Kịch bản 4: sửa danh sách trong lúc đang duyệt.** Vòng `for (WaitlistListener l : listeners)` dùng một `Iterator`. `ArrayList` có bộ đếm `modCount`, tăng mỗi lần thêm/xóa. Iterator nhớ giá trị `modCount` lúc bắt đầu; mỗi lần `next()` nó so lại, thấy khác là ném `ConcurrentModificationException`. Từng bước:

```
 listeners = [L1]            modCount = 1, iterator nhớ 1
 next() → L1                 so 1 == 1, ổn. Gọi L1
   L1 gọi subscribe(audit)   listeners = [L1, audit], modCount = 2
 hasNext()? cursor 1 ≠ size 2 → còn
 next()                      so 2 ≠ 1 → ConcurrentModificationException
```

Tên exception có chữ "Concurrent" nhưng ở đây **chỉ có một thread**. Nó nghĩa là "danh sách bị sửa đồng thời với việc duyệt", không nhất thiết do đa luồng.

**Kịch bản 5: `CopyOnWriteArrayList`.** Mỗi lần thêm/xóa, nó **chép ra mảng mới**; iterator duyệt trên **bản chụp** của mảng cũ. Vì vậy đăng ký giữa chừng không gây lỗi, listener mới chỉ được gọi từ lần phát **sau**. Nhìn kỹ lần phát 2: listener đầu lại đăng ký `audit` thêm một lần nữa, nên sau lần 2 danh sách có **hai** `audit`. Đây là một lỗi rò rỉ kiểu Observer: đăng ký mà không bao giờ hủy. `CopyOnWriteArrayList` hợp với danh sách **đọc nhiều, sửa ít** (đúng là danh sách listener); thêm/xóa là O(n).

**Rò rỉ "listener bị bỏ quên" (lapsed listener).** Subject giữ **tham chiếu mạnh** tới listener. Nếu một đối tượng đăng ký rồi bị bỏ đi mà quên `unsubscribe`, garbage collector không thu hồi được nó vì subject vẫn trỏ tới. Đây là nguồn rò rỉ bộ nhớ kinh điển trong ứng dụng giao diện.

**Đừng dùng `java.util.Observer`.** `java.util.Observable` và `java.util.Observer` đã bị đánh dấu `@Deprecated` từ Java 9. Tự định nghĩa interface listener như trên (một method, dùng được lambda) là cách hiện đại.

### 5.7. Observer trong TicketHub qua các mốc

| Mốc | Cách làm | Ghi chú |
|---|---|---|
| M0 | Domain event là `record` thì quá khứ (`WaitlistSeatsHeld`). `Event` **ghi lại** các sự kiện đã xảy ra vào một danh sách; use case **sau khi lưu** thì lấy ra và phát cho listener | Domain không gọi ai cả, chỉ ghi lại. Phát sau khi lưu để listener không thấy trạng thái chưa được lưu |
| M3 | Spring `ApplicationEventPublisher` + `@EventListener`; `@TransactionalEventListener` mặc định chạy **sau khi transaction commit** | Cùng ý tưởng "phát sau khi lưu", Spring làm hộ |
| M6 | Listener đẩy message vào **message queue**; worker riêng gửi email ([G4.11](../gd4-backend/11-message-queue.md)) | Email chậm/lỗi không còn ảnh hưởng lệnh hủy vé |
| M8 | Outbox pattern: ghi sự kiện vào bảng trong cùng transaction, tiến trình khác đọc và gửi đi ([G9.05](../gd9-system-design/05-pattern-phan-tan.md)) | Không mất sự kiện khi ứng dụng sập giữa chừng |

### 5.8. Giá phải trả và khi nào KHÔNG dùng

**Giá:**
- **Luồng điều khiển ẩn.** Đọc code `cancel()` bạn không thấy email được gửi. Phải đi tìm "ai đăng ký sự kiện này".
- Thứ tự listener, lỗi trong listener, listener chậm, đăng ký giữa chừng, quên hủy đăng ký: mọi thứ ở mục 5.6.
- **Chuỗi phản ứng.** Listener A phát sự kiện, listener B nghe rồi phát tiếp... rất khó debug khi có vòng lặp.

**Không dùng khi:**
- Phản ứng là **luật cốt lõi** phải xảy ra cùng lúc và cùng thành công/thất bại với hành động chính (tự giữ ghế cho hàng chờ). Gọi trực tiếp.
- Chỉ có đúng **một** bên phản ứng và không có kế hoạch thêm. Gọi trực tiếp qua một interface là đủ rõ.

---

## 6. Template Method: khung cố định, bước thay đổi

### 6.1. Tình huống

Bài [G0.09](../gd0-nen-tang/09-heap.md) (SEAT-03, quyết định 5) chốt: **mọi lệnh đụng tới ghế** (giữ, xác nhận, xem sơ đồ) phải gọi `event.expireHolds(now)` **trước tiên**, nếu không ghế hết hạn từ lâu vẫn hiện `H`. Vậy mọi use case đều có khung:

```
1. tải Event      2. expireHolds(now)      3. <việc riêng>      4. lưu Event
```

### 6.2. Cách ngây thơ: chép khung vào từng use case

`HoldSeats`, `ConfirmBooking`, `CancelBooking`, `ShowSeatMap`, `SuggestSeats` đều tự viết 4 bước. Đến use case thứ sáu (`JoinWaitlist`), bạn **quên bước 2**. Test của `JoinWaitlist` vẫn xanh vì không test nào dựng kịch bản "có lượt giữ hết hạn". Bug ra production: khách vào hàng chờ của một sự kiện **đang còn ghế** (ghế hết hạn chưa được nhả).

### 6.3. Đời thường

Quy trình pha đồ uống ở quán: **đun nước → pha → rót ra cốc → thêm topping**. Pha trà hay pha cà phê thì bước "đun nước" và "rót ra cốc" y hệt nhau; chỉ bước "pha" (ngâm trà hay phin cà phê) và "topping" (chanh hay sữa) khác. Quán in quy trình lên tường, nhân viên chỉ được làm khác ở **hai bước được phép**, không được tự ý bỏ bước đun nước.

### 6.4. Định nghĩa

**Template Method** định nghĩa **bộ khung** của một thuật toán trong một method của lớp cha (thường đánh dấu `final` để không ai sửa được thứ tự), và để **lớp con** điền vào một số bước.

- **Bước bắt buộc** (abstract): lớp con phải cài, ví dụ `doRun`.
- **Hook** (móc): bước có cài mặc định, lớp con có thể ghi đè, ví dụ `changesState()` mặc định `true`.
- Nguyên tắc đi kèm có tên vui là **"Hollywood principle"**: *"Đừng gọi chúng tôi, chúng tôi sẽ gọi bạn"*. Lớp con không gọi lớp cha; lớp cha gọi lớp con đúng lúc.

```mermaid
classDiagram
    direction TB
    class SeatUseCase~R~ {
        <<abstract>>
        +run(String eventId, Instant now) R
        #doRun(Event event, Instant now) R*
        #changesState() boolean
    }
    class HoldSeats {
        #doRun(Event event, Instant now) String
    }
    class ShowSeatMap {
        #doRun(Event event, Instant now) String
        #changesState() boolean
    }
    HoldSeats --|> SeatUseCase~R~
    ShowSeatMap --|> SeatUseCase~R~
```

Ký hiệu: `#` là `protected`, dấu `*` sau method là method **trừu tượng**, `--|>` là **kế thừa** (khác `..|>` là cài interface).

### 6.5. Code: Template Method và phương án thay thế bằng lambda

```java
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public class TemplateDemo {

  /** Bản thu nhỏ của Event. */
  static final class Event {
    final String id;
    int expiredCalls;

    Event(String id) {
      this.id = id;
    }

    List<String> expireHolds(Instant now) {
      expiredCalls++;
      return List.of();
    }

    String hold(List<String> seats) {
      return "h-" + String.join("", seats);
    }

    String map() {
      return "[sơ đồ " + id + "]";
    }
  }

  static final class EventStore {
    final Map<String, Event> events = new HashMap<>();
    int saves;

    Event load(String id) {
      Event e = events.get(id);
      if (e == null) throw new IllegalArgumentException("Không có sự kiện " + id);
      return e;
    }

    void save(Event e) {
      saves++;
    }
  }

  // ===== Template Method: khung cố định ở lớp cha, bước tùy biến ở lớp con =====
  abstract static class SeatUseCase<R> {
    private final EventStore store;

    SeatUseCase(EventStore store) {
      this.store = store;
    }

    /** Khung: final để lớp con KHÔNG đổi được thứ tự các bước. */
    public final R run(String eventId, Instant now) {
      Event event = store.load(eventId); // 1. tải
      event.expireHolds(now); // 2. LUÔN nhả lượt giữ hết hạn trước
      R result = doRun(event, now); // 3. bước riêng của từng use case
      if (changesState()) {
        store.save(event); // 4. lưu (nếu có đổi)
      }
      return result;
    }

    /** Bước bắt buộc lớp con điền. */
    protected abstract R doRun(Event event, Instant now);

    /** Hook: lớp con có thể ghi đè, mặc định là có đổi trạng thái. */
    protected boolean changesState() {
      return true;
    }
  }

  static final class HoldSeats extends SeatUseCase<String> {
    private final List<String> seats;

    HoldSeats(EventStore store, List<String> seats) {
      super(store);
      this.seats = seats;
    }

    @Override
    protected String doRun(Event event, Instant now) {
      return event.hold(seats);
    }
  }

  static final class ShowSeatMap extends SeatUseCase<String> {
    ShowSeatMap(EventStore store) {
      super(store);
    }

    @Override
    protected String doRun(Event event, Instant now) {
      return event.map();
    }

    @Override
    protected boolean changesState() {
      return false; // chỉ đọc: không cần lưu
    }
  }

  // ===== Cách thay thế bằng composition: "execute around" với lambda =====
  static final class SeatTransaction {
    private final EventStore store;

    SeatTransaction(EventStore store) {
      this.store = store;
    }

    <R> R inEvent(String eventId, Instant now, Function<Event, R> work) {
      Event event = store.load(eventId);
      event.expireHolds(now);
      R result = work.apply(event);
      store.save(event);
      return result;
    }
  }

  public static void main(String[] args) {
    EventStore store = new EventStore();
    Event rock = new Event("rock-night");
    store.events.put(rock.id, rock);
    Instant now = Instant.parse("2027-03-01T13:00:00Z");

    System.out.println(new HoldSeats(store, List.of("A1", "A2")).run("rock-night", now));
    System.out.println(new ShowSeatMap(store).run("rock-night", now));
    System.out.println("expireHolds gọi " + rock.expiredCalls + " lần, save gọi " + store.saves + " lần");

    SeatTransaction tx = new SeatTransaction(store);
    String holdId = tx.inEvent("rock-night", now, e -> e.hold(List.of("B1")));
    System.out.println(holdId);
    System.out.println("expireHolds gọi " + rock.expiredCalls + " lần, save gọi " + store.saves + " lần");
  }
}
```

Kết quả (đã chạy thật):

```
h-A1A2
[sơ đồ rock-night]
expireHolds gọi 2 lần, save gọi 1 lần
h-B1
expireHolds gọi 3 lần, save gọi 2 lần
```

Đọc kết quả: hai use case đều chạy `expireHolds` (2 lần) dù **không lớp con nào viết dòng đó**. `ShowSeatMap` ghi đè hook nên không lưu (chỉ 1 lần `save`). Cách lambda cũng cho cùng bảo đảm (lần `expireHolds` thứ 3).

### 6.6. Kế thừa hay lambda?

| | Template Method (kế thừa) | Execute-around (hàm nhận lambda) |
|---|---|---|
| Ép thứ tự các bước | Có (`final run`) | Có (thân `inEvent`) |
| Số bước tùy biến | Nhiều bước + hook, đặt tên rõ | Thường **một** bước (lambda); nhiều bước thì nhiều tham số, khó đọc |
| Ràng buộc | Lớp con **phải kế thừa**; Java chỉ cho kế thừa một lớp | Không ràng buộc gì |
| Lớp con phụ thuộc chi tiết lớp cha | Có (vấn đề "lớp cha mong manh", *Effective Java* mục 19) | Không |
| Test bước riêng | Phải tạo lớp con | Truyền lambda |

Java hiện đại nghiêng về **lambda** khi chỉ một bước thay đổi. Template Method vẫn hợp khi có **nhiều bước tùy biến có tên** và một **khung lớn** dùng chung. Bạn gặp nó rất nhiều trong JDK và framework:

- `java.util.AbstractList`: bạn chỉ cài `get(int)` và `size()`, lớp cha dùng chúng để cài sẵn `iterator()`, `indexOf`, `contains`, `equals`...
- `java.io.InputStream`: lớp con chỉ bắt buộc cài `read()` (đọc một byte); `read(byte[], int, int)` của lớp cha gọi lại `read()` nhiều lần.
- `HttpServlet.service(...)` gọi `doGet`, `doPost` tùy phương thức HTTP; lớp con ghi đè `doGet`/`doPost`.

### 6.7. Giá phải trả và khi nào KHÔNG dùng

**Giá:** gắn chặt lớp con với lớp cha; đổi khung trong lớp cha ảnh hưởng mọi lớp con; khó hiểu luồng chạy vì nó nhảy qua lại giữa cha và con.

**Không dùng khi:** chỉ có một bước thay đổi (dùng lambda), hoặc các "biến thể" khác nhau ở **khung** chứ không chỉ ở bước (lúc đó chúng không phải cùng một thuật toán).

---

## 7. Chọn pattern nào

| Bạn thấy | Hỏi | Pattern |
|---|---|---|
| `switch` theo "loại thuật toán" xuất hiện ở nhiều chỗ | Thuật toán có được **chọn từ bên ngoài** và giữ nguyên không? | **Strategy** |
| `if (status == ...)` trong nhiều method của cùng một lớp | Mỗi trạng thái có **dữ liệu riêng** hoặc **làm việc khác hẳn** không? Có → **State**; chỉ "cho phép hay không" → enum + bảng chuyển | State / enum |
| Cần undo, xếp hàng, ghi lại, phát lại thao tác | Có cần thao tác tồn tại **như một đồ vật** không? | **Command** |
| Một việc xảy ra, nhiều bên phản ứng, bên phát không nên biết bên nghe | Phản ứng có phải **luật cốt lõi** không? Không → **Observer** | Observer |
| Nhiều lớp chép cùng một khung, khác một vài bước | Bao nhiêu bước khác? Một → lambda; nhiều → Template Method | Template Method |

**Các pattern phối hợp với nhau trong TicketHub:**

```
 CLI "seat hold e1 A1 A2"
   └─► tạo HoldSeatsCommand (Command) ─► CommandHistory.run
          └─► use case HoldSeats (khung chung: Template Method hoặc lambda)
                 └─► Event.hold(...)
                        ├─► Seat.hold()  (máy trạng thái: enum + transition)
                        └─► ghi lại domain event ─► use case phát cho listener (Observer)
 Lúc confirm: Event dùng PricingPolicy (Strategy) để tính tổng tiền
```

Các pattern hành vi khác đáng biết tên: **Chain of Responsibility** (chuỗi filter/middleware xử lý request ở M3), **Iterator** (vòng `for-each`), **Memento** (chụp ảnh trạng thái, mục 4.2), **Mediator**, **Visitor**.

---

## 8. Luyện tập

Viết vào file nháp ngoài repo, chạy bằng `java TenFile.java`. Kẹt quá 20 phút thì mở gợi ý.

### Bài 1: `StudentPricing`

Dùng `Zone`, `Seat`, `PricingPolicy` của `StrategyDemo` (mục 2.5). Viết `StudentPricing(PricingPolicy base, int percent)` giảm thêm `percent`% trên **kết quả** của `base`. `percent` ngoài khoảng 1–99 thì ném `IllegalArgumentException`.

Tự kiểm tra: A1 (VIP 1.500.000), `new StudentPricing(fixed, 10)` → `1350000`. Bọc hai lần `new StudentPricing(new StudentPricing(fixed, 10), 10)` → `1215000` (giảm 10% hai lần, **không** phải 20%).

### Bài 2: máy trạng thái dạng bảng

Viết lại máy trạng thái ghế bằng **dữ liệu** thay vì code: `Map<Status, Map<Action, Status>>` (dùng `EnumMap`), và một method `apply(Action)` tra bảng, không có thì ném lỗi. Tự kiểm tra: chạy 12 ô như `StateDemo`, in ra đúng 4 chuyển hợp lệ:

```
AVAILABLE + HOLD -> HELD
HELD + CONFIRM -> BOOKED
HELD + RELEASE -> AVAILABLE
BOOKED + CANCEL -> AVAILABLE
số chuyển hợp lệ: 4
```

Sau đó trả lời: so với `Seat.java`, cách bảng **mất** điều gì? (Gợi ý: nhìn lại `hold()`.)

### Bài 3 (giấy bút): mô phỏng undo

Dùng `CommandDemo` với giới hạn 3. Bắt đầu: A1..A4 trống. Chạy lần lượt: `giữ A1`, `giữ A2 A3`, `giữ A3 A4` (lỗi), `undo`, `giữ A4`, `undo`, `undo`, `undo`. Ghi stack và trạng thái ghế sau mỗi bước.

<details>
<summary>Đáp án Bài 3</summary>

| Bước | Stack (đỉnh trái) | Ghế |
|---|---|---|
| giữ A1 → h1 | `[h1]` | A1 H |
| giữ A2 A3 → h2 | `[h2, h1]` | A1 A2 A3 H |
| giữ A3 A4 | `[h2, h1]` | lỗi A3, không đổi gì |
| undo | `[h1]` | nhả A2 A3 → chỉ A1 H |
| giữ A4 → **h3** | `[h3, h1]` | A1 A4 H (mã là h3 vì h2 đã được dùng; lệnh lỗi không tạo mã) |
| undo | `[h1]` | nhả A4 |
| undo | `[]` | nhả A1, tất cả trống |
| undo | `[]` | "Không có gì để hoàn tác" |

</details>

### Bài 4 (suy nghĩ): undo một lệnh hủy vé

Giả sử ở M0 bạn muốn `booking cancel` cũng undo được. Lệnh hủy trả ghế B3 B4 về `AVAILABLE`, và **ngay trong cùng lệnh**, `Event` tự giữ B3 B4 cho `u7` đứng đầu hàng chờ (SEAT-07). Viết ra: `undo` phải làm những bước nào? Có trường hợp nào không làm được không? Từ đó, bạn có nên cho `booking cancel` undo được không?

<details>
<summary>Đáp án Bài 4</summary>

`undo` phải đảo **cả hai** việc: (1) nhả lần giữ tự động của `u7` và **đưa `u7` về lại đầu hàng chờ** (không phải cuối, nếu không là bất công với `u7`); (2) đặt lại B3 B4 thành `BOOKED` cho booking cũ, mà bảng DOM-03 **không có** chuyển `AVAILABLE → BOOKED` trực tiếp, nên phải đi `hold` rồi `confirm` hoặc thêm một chuyển đặc biệt (làm yếu máy trạng thái). Không làm được nếu `u7` đã kịp xác nhận B3 B4 trước khi bạn undo. Kết luận hợp lý: coi `booking cancel` (và `booking confirm`) là **không hoàn tác được**, chỉ cho undo các thao tác giữ ghế. Đây là quyết định ghi vào PR của SEAT-08 (mục 9.3).

</details>

### Bài 5: dự đoán Observer

Với `WaitlistEvents(new ArrayList<>(), true)` (có cô lập lỗi), đăng ký theo thứ tự: `audit`, `broken`, `notify`. Gọi `publish(sample())`. In ra mấy dòng, theo thứ tự nào?

<details>
<summary>Đáp án Bài 5</summary>

Ba dòng: `[audit] h42 cho u7`, rồi `! listener lỗi, bỏ qua và đi tiếp: SMS gateway timeout`, rồi `[notify] Gửi u7: ...`. Thứ tự đúng bằng thứ tự đăng ký; lỗi của `broken` bị bắt nên `notify` vẫn chạy.

</details>

<details>
<summary>💡 Gợi ý Bài 1–2</summary>

- **Bài 1:** `base.priceOf(seat, at) * (100 - percent) / 100`. Kiểm tra `percent` trong constructor.
- **Bài 2:** tạo `EnumMap` rỗng cho mỗi `Status` trong một khối `static { }`, rồi `put` đúng 4 luật. `apply`: `Status next = RULES.get(status).get(action); if (next == null) throw ...`.

</details>

<details>
<summary>🔑 Lời giải Bài 1–2 (chỉ mở sau khi tự làm)</summary>

```java
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;

public class BehavioralPractice {

  // ---------- Bài 1: StudentPricing ----------
  record Zone(String name, long basePriceVnd) {}

  record Seat(String code, Zone zone) {}

  @FunctionalInterface
  interface PricingPolicy {
    long priceOf(Seat seat, Instant at);
  }

  /** Giảm thêm percent% trên KẾT QUẢ của chính sách gốc: decorator bọc một strategy. */
  static final class StudentPricing implements PricingPolicy {
    private final PricingPolicy base;
    private final int percent;

    StudentPricing(PricingPolicy base, int percent) {
      if (percent < 1 || percent > 99) {
        throw new IllegalArgumentException("percent phải từ 1 đến 99");
      }
      this.base = base;
      this.percent = percent;
    }

    @Override
    public long priceOf(Seat seat, Instant at) {
      return base.priceOf(seat, at) * (100 - percent) / 100;
    }
  }

  // ---------- Bài 2: máy trạng thái dạng bảng ----------
  enum Status {
    AVAILABLE,
    HELD,
    BOOKED
  }

  enum Action {
    HOLD,
    CONFIRM,
    RELEASE,
    CANCEL
  }

  static final class TableSeat {
    private static final Map<Status, Map<Action, Status>> RULES = new EnumMap<>(Status.class);

    static {
      for (Status s : Status.values()) {
        RULES.put(s, new EnumMap<>(Action.class));
      }
      RULES.get(Status.AVAILABLE).put(Action.HOLD, Status.HELD);
      RULES.get(Status.HELD).put(Action.CONFIRM, Status.BOOKED);
      RULES.get(Status.HELD).put(Action.RELEASE, Status.AVAILABLE);
      RULES.get(Status.BOOKED).put(Action.CANCEL, Status.AVAILABLE);
    }

    private Status status = Status.AVAILABLE;

    void apply(Action action) {
      Status next = RULES.get(status).get(action);
      if (next == null) {
        throw new IllegalStateException(status + " không cho phép " + action);
      }
      status = next;
    }

    Status status() {
      return status;
    }
  }

  public static void main(String[] args) {
    Seat a1 = new Seat("A1", new Zone("VIP", 1_500_000));
    PricingPolicy fixed = (seat, at) -> seat.zone().basePriceVnd();
    Instant now = Instant.parse("2027-01-15T03:00:00Z");
    System.out.println(new StudentPricing(fixed, 10).priceOf(a1, now));
    System.out.println(new StudentPricing(new StudentPricing(fixed, 10), 10).priceOf(a1, now));

    int ok = 0;
    for (Status from : Status.values()) {
      for (Action a : Action.values()) {
        TableSeat s = new TableSeat();
        if (from != Status.AVAILABLE) s.apply(Action.HOLD);
        if (from == Status.BOOKED) s.apply(Action.CONFIRM);
        try {
          s.apply(a);
          ok++;
          System.out.println(from + " + " + a + " -> " + s.status());
        } catch (IllegalStateException e) {
          // ô không hợp lệ
        }
      }
    }
    System.out.println("số chuyển hợp lệ: " + ok);
  }
}
```

Kết quả: `1350000`, `1215000`, rồi đúng 4 dòng chuyển hợp lệ như đề.

**Cách bảng mất gì?** Mọi lỗi đều thành một loại `IllegalStateException`. Bản thật cần `hold()` ném `SeatNotAvailableException` (lỗi người dùng gặp thường xuyên, thông điệp thân thiện) và các chuyển sai khác ném `InvalidSeatTransitionException`. Muốn giữ phân biệt đó thì bảng phải lưu thêm "loại lỗi" cho từng ô, và code lại phức tạp lên. Cách bảng thắng khi luật **thay đổi lúc chạy** (đọc từ cấu hình) hoặc rất nhiều trạng thái; với ghế thì không.

</details>

---

## 9. Áp dụng vào TicketHub

### 9.1. DOM-04: chính sách giá theo khu (Strategy)

Nhắc lại acceptance criteria của [DOM-04](../../TicketHub-M0-Backlog.md): interface `PricingPolicy` với ít nhất hai cài đặt `FixedZonePricing`, `EarlyBirdPricing` (giảm X% trước ngày Y); thêm chính sách mới không sửa code cũ; unit test cho từng chính sách.

**Quyết định 1: `priceOf` nhận gì?** Class diagram ghi `priceOf(Seat seat, Instant at) Money`.

| Phương án | Ưu | Nhược |
|---|---|---|
| **`priceOf(Seat, Instant)`** (theo class diagram) | Chính sách tương lai cần biết hàng/số ghế (ghế sát lối đi đắt hơn) vẫn dùng được | Cần `Seat` có `zone()`: hiện `Seat.java` **chưa có**, DOM-04 phải thêm |
| `priceOf(Zone, Instant)` | Hẹp, dễ test | Đổi interface nếu sau này cần thông tin ghế |
| `priceOf(SeatCode, Venue, Instant)` | Không sửa `Seat` | Chính sách phải tự tra khu, lặp code |

Khuyến nghị: theo class diagram, thêm `Zone` (record: tên, hàng đầu, hàng cuối, `Money basePrice`) và trường `zone` cho `Seat`. Ghi rõ trong PR rằng `Seat` có thêm trường.

**Quyết định 2: `at` là lúc nào?** Là **thời điểm xác nhận** (`confirm`), vì glossary ghi "Booking có tổng tiền, tính tại thời điểm xác nhận theo chính sách giá". Khách giữ ghế lúc 23:59 ngày 31/01 nhưng xác nhận lúc 00:05 ngày 01/02 thì **không** được giảm. Thời điểm truyền vào từ tham số `now` ([class diagram](../../architecture/class-diagram-m0.md) mục 3.4), không gọi `Instant.now()`.

**Quyết định 3: biên của "trước ngày Y".** Chọn `at.isBefore(until)`: đúng thời điểm `until` là **hết** ưu đãi. Viết trong javadoc, và có test cho đúng giây đó (giống bài học biên của `isExpired` trong [G0.09](../gd0-nen-tang/09-heap.md)).

**Quyết định 4: làm tròn ở đâu, theo luật nào?** `Money` thật chuẩn hóa số lẻ bằng `RoundingMode.UNNECESSARY`: tạo `Money` từ một số **có quá nhiều chữ số thập phân** sẽ ném `InvalidInputException`. Mà 333.333 đ × 85% = 283.333,05 đ. Vậy `EarlyBirdPricing` **phải tự làm tròn** trước khi tạo `Money`. Luật làm tròn là quyết định **nghiệp vụ** (làm tròn lên có lợi cho ban tổ chức, xuống có lợi cho khách); chọn `HALF_UP` và ghi vào javadoc là một lựa chọn hợp lý. Phương án khác: thêm method vào `Money` (ví dụ `percentOff(int)`), để mọi chính sách sau dùng chung luật làm tròn.

**Quyết định 5: kết hợp chính sách.** `EarlyBirdPricing` nhận một `base` (decorator trên strategy, mục 2.6), nên kết hợp không cần lớp mới.

**Test case cần viết:**

| # | Given | When | Then |
|---|---|---|---|
| 1 | `FixedZonePricing`, A1 thuộc VIP 1.500.000 | `priceOf(A1, bất kỳ)` | 1.500.000 VND |
| 2 | EarlyBird 20% tới 01/02 00:00Z | `priceOf(A1, 31/01 23:59:59Z)` | 1.200.000 |
| 3 | Như trên | `priceOf(A1, đúng 01/02 00:00:00Z)` | **Biên:** 1.500.000 |
| 4 | EarlyBird 15%, khu giá 333.333 | trước hạn | 283.333 (làm tròn HALF_UP) |
| 5 | EarlyBird với `percent` = 0 hoặc 100 | tạo | `InvalidInputException` |
| 6 | EarlyBird bọc một chính sách lambda trả 1.000.000 | trước hạn, 20% | 800.000 (chứng minh không phụ thuộc lớp cụ thể của `base`) |
| 7 | (OCP) thêm một chính sách mới bằng lambda trong test | dùng cho `Event` | `Event` không phải sửa |

<details>
<summary>🔑 Lời giải tham khảo DOM-04 (chỉ mở sau khi tự làm và test đã xanh)</summary>

Đã biên dịch cùng `Money`, `SeatCode` và các exception **thật** của repo, với `Seat` được thêm trường `zone` như quyết định 1.

```java
package io.tickethub.domain;

import io.tickethub.domain.error.InvalidInputException;

/**
 * Một khu ghế cùng mức giá, gồm các hàng liên tiếp từ {@code firstRow} đến {@code lastRow}.
 *
 * @param name tên khu, ví dụ VIP
 * @param firstRow hàng đầu
 * @param lastRow hàng cuối
 * @param basePrice giá gốc một ghế
 */
public record Zone(String name, char firstRow, char lastRow, Money basePrice) {

  /** Kiểm tra bất biến. */
  public Zone {
    if (name == null || name.isBlank() || basePrice == null) {
      throw new InvalidInputException("Khu phải có tên và giá");
    }
    if (firstRow > lastRow) {
      throw new InvalidInputException("Hàng đầu phải đứng trước hàng cuối");
    }
  }

  /** Mã ghế có thuộc khu này không. */
  public boolean contains(SeatCode code) {
    return code.row() >= firstRow && code.row() <= lastRow;
  }
}
```

```java
package io.tickethub.domain.pricing;

import io.tickethub.domain.Money;
import io.tickethub.domain.Seat;
import java.time.Instant;

/** Chiến lược tính giá một ghế tại một thời điểm (Strategy). */
@FunctionalInterface
public interface PricingPolicy {

  /**
   * Giá của một ghế.
   *
   * @param seat ghế cần tính giá
   * @param at thời điểm tính giá (lúc xác nhận đặt vé)
   * @return giá, không âm
   */
  Money priceOf(Seat seat, Instant at);
}
```

```java
package io.tickethub.domain.pricing;

import io.tickethub.domain.Money;
import io.tickethub.domain.Seat;
import java.time.Instant;

/** Giá cố định theo khu: luôn là giá gốc của khu chứa ghế. */
public final class FixedZonePricing implements PricingPolicy {

  @Override
  public Money priceOf(Seat seat, Instant at) {
    return seat.zone().basePrice();
  }
}
```

```java
package io.tickethub.domain.pricing;

import io.tickethub.domain.Money;
import io.tickethub.domain.Seat;
import io.tickethub.domain.error.InvalidInputException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;

/**
 * Giảm {@code percent}% so với chính sách gốc nếu mua TRƯỚC {@code until}. Đúng thời điểm {@code
 * until} là hết ưu đãi.
 *
 * <p>Làm tròn HALF_UP về số chữ số thập phân của đơn vị tiền (VND: 0).
 */
public final class EarlyBirdPricing implements PricingPolicy {

  private final PricingPolicy base;
  private final int percent;
  private final Instant until;

  /**
   * Tạo chính sách mua sớm.
   *
   * @param base chính sách gốc khi hết ưu đãi
   * @param percent phần trăm giảm, từ 1 đến 99
   * @param until thời điểm kết thúc ưu đãi (không tính)
   */
  public EarlyBirdPricing(PricingPolicy base, int percent, Instant until) {
    if (percent < 1 || percent > 99) {
      throw new InvalidInputException("Phần trăm giảm phải từ 1 đến 99: " + percent);
    }
    this.base = Objects.requireNonNull(base, "base");
    this.until = Objects.requireNonNull(until, "until");
    this.percent = percent;
  }

  @Override
  public Money priceOf(Seat seat, Instant at) {
    Money full = base.priceOf(seat, at);
    if (!at.isBefore(until)) {
      return full;
    }
    BigDecimal factor = BigDecimal.valueOf(100 - percent).movePointLeft(2);
    int digits = Math.max(full.currency().getDefaultFractionDigits(), 0);
    BigDecimal discounted = full.amount().multiply(factor).setScale(digits, RoundingMode.HALF_UP);
    return new Money(discounted, full.currency());
  }
}
```

Kết quả kiểm tra (đã chạy): VIP 1.500.000 giảm 15% một giây trước hạn → `1275000 VND`; đúng giây hết hạn → `1500000 VND`; khu 333.333 giảm 15% → `283333 VND`; khu `10.05 USD` giảm 15% → `8.54 USD`; `percent = 0` → `InvalidInputException: Phần trăm giảm phải từ 1 đến 99: 0`.

</details>

### 9.2. DOM-03: giữ enum + `transition`, và khi nào xem lại

DOM-03 đã xong: `Seat.java` dùng enum + `transition`, và `SeatTransitionTest` phủ đủ 12 ô với một test **tự kiểm tra ma trận đủ ô** (`matrixCoversEveryStatusAndAction`). Đọc file test đó: bản thân nó dùng một enum `Action` mà mỗi hằng mang một `Consumer<Seat>`, tức là mỗi hành động là **một đối tượng gọi được**: một dạng Command thu nhỏ.

Ghi vào PR hoặc ADR khi có người hỏi "sao không dùng State pattern":

```markdown
### Máy trạng thái ghế
- Dùng enum SeatStatus + một method transition(expected, target); mỗi hành động một dòng, khớp bảng DOM-03.
- Không dùng State pattern: ở mỗi trạng thái, hành vi chỉ là "cho phép hay không"; ghế không có
  dữ liệu riêng theo trạng thái (ai giữ, tới bao giờ nằm ở Hold). Tách 3 lớp làm luật khó đọc hơn.
- Xem lại khi: một trạng thái cần dữ liệu riêng hoặc hành vi khác hẳn (dự kiến: Booking ở M3 có thanh toán).
```

### 9.3. SEAT-08: undo (Command + stack)

Nhắc lại [SEAT-08](../../TicketHub-M0-Backlog.md): mỗi thao tác thay đổi trạng thái là một Command có `execute()` và `undo()`; lịch sử là stack, tối đa 50; undo khi rỗng báo "Không có gì để hoàn tác".

**Quyết định 1: Command nằm ở tầng nào?** Tầng `application` (ví dụ `io.tickethub.application.undo`). Command gọi **use case**, không gọi thẳng `Seat`. Domain không biết gì về undo. CLI là Client: đọc lệnh, tạo Command, đưa cho `CommandHistory`.

**Quyết định 2: lệnh nào hoàn tác được?**

| Lệnh | Undo được? | Undo làm gì | Lý do |
|---|---|---|---|
| `seat hold` | **Có** | Nhả đúng lần giữ vừa tạo | Chưa có tiền, chưa ai khác bị ảnh hưởng |
| `booking confirm` | **Không** | (hàng rào) | Ở M3 là đã thu tiền; đảo ngược là hoàn tiền, một nghiệp vụ khác |
| `booking cancel` | **Không** | (hàng rào) | Có thể đã kéo theo giữ ghế cho hàng chờ (Bài 4) |
| `waitlist join` | Tùy bạn | Rời hàng chờ | Phải trả về đúng vị trí cũ thì mới công bằng; nếu không làm được, đánh dấu không undo được |
| `seat map`, `event search` | Không vào lịch sử | | Chỉ đọc |

**Quyết định 3: cần thêm gì ở domain?** Undo một lần giữ cần **nhả lần giữ theo yêu cầu**, mà class diagram hiện chỉ có `Event.expireHolds` (nhả do hết hạn). Cần thêm một method kiểu `Event.releaseHold(HoldId)` và một use case `ReleaseHold`. Câu hỏi kéo theo: lần giữ bị nhả theo yêu cầu có trạng thái gì? Đừng dùng lại `EXPIRED` (nó nói dối: lần giữ đâu có hết hạn). Thêm `RELEASED` vào `HoldStatus`, và **cập nhật** state diagram trong `class-diagram-m0.md` cùng glossary trong cùng PR. Nhớ heap của SEAT-03 dùng xóa lười: lần giữ `RELEASED` vẫn nằm trong heap như "rác" và sẽ được dọn khi nổi lên gốc, giống lần giữ `CONFIRMED`.

**Quyết định 4: undo một lần giữ đã hết hạn.** Giữ A1 lúc 20:00, TTL 10 phút, gõ `undo` lúc 20:15. `expireHolds` đã nhả A1 rồi. `ReleaseHold` nên làm gì? Lựa chọn hợp lý: báo "Lần giữ h-7 đã hết hạn, không còn gì để hoàn tác" và **bỏ lệnh đó khỏi stack**. Đừng ném `InvalidSeatTransitionException` ra tới người dùng.

**Test case cần viết:**

| # | Given | When | Then |
|---|---|---|---|
| 1 | Lịch sử rỗng | `undo` | "Không có gì để hoàn tác", không lỗi |
| 2 | `seat hold A1 A2` thành công | `undo` | A1 A2 về `AVAILABLE`, lần giữ `RELEASED` |
| 3 | `seat hold A1` rồi `seat hold A2` | `undo` hai lần | Nhả A2 trước, rồi A1 (LIFO) |
| 4 | `seat hold A1 A2` thất bại vì A2 đang giữ | `undo` | Không có gì để hoàn tác (lệnh lỗi không vào lịch sử) |
| 5 | 52 lần `seat hold` | `undo` liên tục | Đúng 50 lần thành công |
| 6 | `seat hold` rồi `booking confirm` | `undo` | Không nhả gì; ghế vẫn `BOOKED` |
| 7 | `seat hold A1`, để hết hạn, `expireHolds` | `undo` | Báo đã hết hạn, không ném lỗi chuyển trạng thái |
| 8 | `seat map` | `undo` | Không có gì để hoàn tác (lệnh đọc không vào lịch sử) |

<details>
<summary>🔑 Lời giải tham khảo SEAT-08: lịch sử và một command (chỉ mở sau khi tự làm)</summary>

Phần `HoldSeats`, `ReleaseHold` ở đầu là **giả định chữ ký** của use case (SEAT-03 và use case mới ở quyết định 3), viết dạng interface để file tự chạy được.

```java
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public class Seat08Solution {

  // ---- Giả định chữ ký của các use case đã có (SEAT-03, SEAT-04) và một use case mới ----
  record EventId(String value) {}

  record HoldId(String value) {}

  record HoldRequest(EventId event, String customer, Set<String> seats) {}

  interface HoldSeats {
    HoldId execute(HoldRequest request);
  }

  /** Use case MỚI cho SEAT-08: nhả một lần giữ đang ACTIVE theo yêu cầu (không phải do hết hạn). */
  interface ReleaseHold {
    void execute(EventId event, HoldId hold);
  }

  // ---- application/undo ----

  /** Một thao tác thay đổi trạng thái, có thể hoàn tác. */
  interface UndoableCommand {
    /** Thực hiện. Ném lỗi nghiệp vụ nếu không làm được; khi đó không có gì thay đổi. */
    void execute();

    /** Đảo ngược đúng những gì execute đã làm. Chỉ gọi sau một execute thành công. */
    void undo();

    /** Mô tả ngắn để in ra cho người dùng, ví dụ "giữ A1 A2 (h-7)". */
    String description();
  }

  static final class CommandHistory {
    static final int DEFAULT_LIMIT = 50;
    private final int limit;
    private final Deque<UndoableCommand> stack = new ArrayDeque<>();

    CommandHistory() {
      this(DEFAULT_LIMIT);
    }

    CommandHistory(int limit) {
      if (limit < 1) {
        throw new IllegalArgumentException("limit phải ≥ 1");
      }
      this.limit = limit;
    }

    /** Chạy lệnh; chỉ ghi vào lịch sử khi chạy thành công. */
    void run(UndoableCommand command) {
      Objects.requireNonNull(command, "command");
      command.execute();
      stack.push(command);
      if (stack.size() > limit) {
        stack.removeLast(); // O(1): bỏ lệnh cũ nhất
      }
    }

    /** Lệnh không hoàn tác được (confirm, cancel): xóa lịch sử, vì undo vượt qua nó là sai. */
    void barrier() {
      stack.clear();
    }

    /** Hoàn tác lệnh gần nhất; rỗng thì trả Optional.empty(). */
    Optional<String> undo() {
      UndoableCommand last = stack.poll();
      if (last == null) {
        return Optional.empty();
      }
      last.undo();
      return Optional.of(last.description());
    }

    int size() {
      return stack.size();
    }
  }

  static final class HoldSeatsCommand implements UndoableCommand {
    private final HoldSeats holdSeats;
    private final ReleaseHold releaseHold;
    private final HoldRequest request;
    private HoldId created; // kết quả của execute, cần cho undo

    HoldSeatsCommand(HoldSeats holdSeats, ReleaseHold releaseHold, HoldRequest request) {
      this.holdSeats = holdSeats;
      this.releaseHold = releaseHold;
      this.request = request;
    }

    @Override
    public void execute() {
      created = holdSeats.execute(request);
    }

    @Override
    public void undo() {
      if (created == null) {
        throw new IllegalStateException("undo trước khi execute");
      }
      releaseHold.execute(request.event(), created);
    }

    @Override
    public String description() {
      return "giữ " + request.seats() + (created == null ? "" : " (" + created.value() + ")");
    }
  }

  public static void main(String[] args) {
    List<String> log = new ArrayList<>();
    int[] next = {1};
    HoldSeats hold = r -> {
      HoldId id = new HoldId("h-" + next[0]++);
      log.add("hold " + r.seats() + " -> " + id.value());
      return id;
    };
    ReleaseHold release = (e, h) -> log.add("release " + h.value());

    CommandHistory history = new CommandHistory(50);
    System.out.println(history.undo().map(d -> "Đã hoàn tác: " + d).orElse("Không có gì để hoàn tác"));
    for (int i = 0; i < 52; i++) {
      history.run(new HoldSeatsCommand(hold, release, new HoldRequest(new EventId("e1"), "u1", Set.of("A" + (i + 1)))));
    }
    System.out.println("size sau 52 lệnh: " + history.size());
    System.out.println(history.undo().orElseThrow());
    System.out.println(log.get(log.size() - 1));
    int undone = 1;
    while (history.undo().isPresent()) undone++;
    System.out.println("tổng số lần undo được: " + undone);
  }
}
```

Kết quả (đã chạy thật):

```
Không có gì để hoàn tác
size sau 52 lệnh: 50
giữ [A52] (h-52)
release h-52
tổng số lần undo được: 50
```

Thiết kế này để **CLI** quyết định gọi `barrier()` sau `booking confirm`/`booking cancel`, và để `undo()` trả `Optional` thay vì ném exception khi rỗng ("không có gì để hoàn tác" là tình huống bình thường, không phải lỗi). Quyết định 4 (lần giữ đã hết hạn) nằm trong use case `ReleaseHold`, bạn tự làm.

</details>

### 9.4. SEAT-07: chỗ của Observer

Khi làm SEAT-07: tự giữ ghế cho người đầu hàng chờ **trong** `Event` (luật cốt lõi). `Event` ghi lại một domain event `WaitlistSeatsHeld`; use case sau khi lưu thì phát cho listener. Listener M0 duy nhất: CLI in "Khách u7 đã được giữ B3 B4". Đến M6 thêm listener đẩy vào queue gửi email, **không sửa** `Event` hay use case.

---

## 10. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| `switch` theo loại chính sách giá trong `Event` | Mỗi chính sách mới sửa aggregate root; trường rác; không kết hợp được | Strategy, inject vào `Event` |
| Tạo một strategy cho mỗi con số (`FivePercent`, `TenPercent`) | Con số là tham số, không phải thuật toán | Một lớp, nhận `percent` |
| Tính giá bằng `Instant.now()` trong strategy | Không test được; sai thời điểm (phải là lúc confirm) | Truyền `at` vào |
| Quên làm tròn trước khi tạo `Money` | `Money` ném lỗi khi số lẻ quá chữ số của đơn vị tiền | Làm tròn rõ ràng, ghi luật vào javadoc |
| Dùng State pattern cho máy 3 trạng thái chỉ có "cho/không cho" | Luật bị rải ra 3 lớp, khó đọc hơn bảng | Enum + `transition` (KISS) |
| Dùng nhiều cờ boolean cho trạng thái | 2ⁿ tổ hợp, đa số vô nghĩa nhưng vẫn tạo ra được | Một enum |
| Undo bằng chụp ảnh toàn bộ trạng thái | Hồi sinh lần giữ đã hết hạn, xóa thay đổi của người khác | Command đảo ngược đúng việc nó đã làm |
| Command không lưu kết quả của `execute` | `undo` không biết đảo ngược cái gì | Lưu `holdId` trong command |
| Ghi lệnh vào lịch sử **trước** khi `execute` thành công | `undo` lệnh chưa từng chạy | Execute xong mới push |
| Cho undo vượt qua thao tác không hoàn tác được | Cố nhả ghế đã `BOOKED` → lỗi chuyển trạng thái | Hàng rào hoặc báo rõ |
| Dùng `java.util.Stack` | Lớp cũ, đồng bộ hóa thừa, cho chèn giữa | `ArrayDeque` |
| Để listener làm luật cốt lõi (tự giữ ghế cho hàng chờ) | Listener lỗi/chậm thì dữ liệu sai | Luật cốt lõi trong aggregate; listener chỉ làm việc phụ |
| Listener ném lỗi làm hỏng lệnh chính | Vòng `for` đồng bộ, lỗi lan ngược | Cô lập lỗi và ghi log; việc nặng thì bất đồng bộ (M6) |
| Đăng ký/hủy listener trong lúc đang phát với `ArrayList` | `ConcurrentModificationException` | `CopyOnWriteArrayList` hoặc không làm vậy |
| Chép khung "tải → expireHolds → làm → lưu" vào từng use case | Sớm muộn có use case quên `expireHolds` | Template Method hoặc hàm nhận lambda |

---

## 11. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Strategy và State có sơ đồ lớp gần như giống nhau. Khác nhau ở đâu?</summary>

Cả hai đều có context giữ một tham chiếu tới interface có nhiều cài đặt. Khác ở **ai đổi** và **vì sao đổi**: Strategy do **bên ngoài chọn** và thường giữ nguyên suốt đời đối tượng (chính sách giá của một sự kiện); các strategy không biết nhau. State do **chính đối tượng tự đổi** khi có hành động (`hold()` chuyển `Available` sang `Held`); các trạng thái **biết trạng thái kế tiếp** của mình.

</details>

<details>
<summary><b>Q2.</b> Khi nào bạn KHÔNG dùng State pattern cho một máy trạng thái?</summary>

Khi hành vi ở mỗi trạng thái chỉ là "cho phép chuyển hay không", không có dữ liệu riêng theo trạng thái, và số trạng thái nhỏ. Lúc đó enum + một hàm `transition` (hoặc một bảng `EnumMap`) cho thấy toàn bộ luật ở một chỗ, ngắn hơn và dễ kiểm hơn. Ví dụ: ghế trong TicketHub có 3 trạng thái, 4 chuyển, giữ enum. Booking có thanh toán (mỗi trạng thái có dữ liệu và hành vi hủy khác nhau) thì dùng State, hoặc sealed interface + record + `switch`.

</details>

<details>
<summary><b>Q3.</b> Thiết kế undo/redo cho một trình soạn thảo. Có những cách nào?</summary>

(1) **Command**: mỗi thao tác là một đối tượng có `execute`/`undo`; hai stack `undo` và `redo`; thao tác mới thì xóa stack redo. Tiết kiệm bộ nhớ, nhưng phải viết `undo` đúng cho từng lệnh. (2) **Memento**: chụp trạng thái trước mỗi thao tác; đơn giản, đúng tuyệt đối với dữ liệu chỉ một người sửa, nhưng tốn bộ nhớ và sai khi trạng thái còn bị thứ khác thay đổi (thời gian, người dùng khác). Thực tế hay kết hợp: command lưu một "memento nhỏ" của đúng phần nó sửa. Thêm: giới hạn độ sâu lịch sử, gộp các thao tác nhỏ (gõ từng ký tự) thành một bước.

</details>

<details>
<summary><b>Q4.</b> Observer có những vấn đề gì trong thực tế?</summary>

Luồng điều khiển ẩn (đọc code bên phát không thấy ai phản ứng); listener chạy đồng bộ nên chậm/lỗi lan sang bên phát; thứ tự listener; sửa danh sách khi đang phát (`ConcurrentModificationException`); rò rỉ bộ nhớ khi quên hủy đăng ký (lapsed listener); chuỗi sự kiện vòng tròn. Cách giảm: cô lập lỗi và log, phát sau khi commit, chuyển việc nặng sang queue, dùng `CopyOnWriteArrayList`, và không để listener làm luật cốt lõi.

</details>

<details>
<summary><b>Q5.</b> Template Method và Strategy đều cho "thay một phần thuật toán". Chọn thế nào?</summary>

Template Method dùng **kế thừa**: khung trong lớp cha, bước trong lớp con, quyết định lúc biên dịch. Strategy dùng **composition**: phần thay đổi là một đối tượng truyền vào, đổi được lúc chạy, test riêng được. Java hiện đại nghiêng về Strategy/lambda, nhất là khi chỉ một bước thay đổi. Template Method hợp khi có một khung lớn với nhiều bước tùy biến có tên, như `AbstractList` hay `HttpServlet`.

</details>

---

## 12. Ôn tập

### 12.1. Tóm tắt

- **Strategy** (DOM-04): thuật toán thay được, chọn từ bên ngoài, inject vào context. Một method thì viết bằng lambda. `EarlyBirdPricing` bọc `base` là decorator trên strategy.
- **State** (DOM-03): mỗi trạng thái một lớp, tự quyết định trạng thái kế. **Với ghế, giữ enum + `transition`** vì hành vi chỉ là cho/không cho và không có dữ liệu riêng. Booking ở M3 mới đáng dùng State (hoặc sealed + record + `switch`).
- **Command** (SEAT-08): thao tác thành đối tượng, lưu kết quả để undo, lịch sử là `ArrayDeque`. Execute xong mới push. Thao tác có tiền thật thì không undo, chỉ bù.
- **Observer** (SEAT-07 → M6): bên phát không biết bên nghe. Đồng bộ, cùng thread, theo thứ tự đăng ký. Luật cốt lõi không giao cho listener.
- **Template Method**: khung `final` ở lớp cha, bước ở lớp con. Dùng để đảm bảo mọi use case đều `expireHolds` trước. Một bước thay đổi thì lambda gọn hơn.

### 12.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Strategy khác State ở đâu? | Strategy do bên ngoài chọn, giữ nguyên; State do đối tượng tự đổi |
| Ví dụ Strategy trong JDK? | `Comparator` truyền vào `PriorityQueue`, `List.sort` |
| Vì sao `Seat` không dùng State pattern? | Chỉ cho/không cho, không dữ liệu riêng theo trạng thái, 4 dòng luật đọc một chỗ |
| `sealed` giúp gì cho State kiểu `switch`? | Trình biên dịch báo lỗi khi thiếu `case` cho trạng thái mới |
| Command phải lưu gì để undo? | Kết quả của `execute` (ví dụ `holdId`) |
| Vì sao không undo bằng chụp ảnh trạng thái? | Hồi sinh thay đổi không do lệnh gây ra (hết hạn, người khác) |
| Lệnh `execute` lỗi có vào lịch sử không? | Không |
| Vì sao không dùng `java.util.Stack`? | Kế thừa `Vector`, đồng bộ thừa, cho chèn giữa; dùng `ArrayDeque` |
| Listener chạy trên thread nào? | Thread của bên phát (Observer đơn giản là đồng bộ) |
| `ConcurrentModificationException` khi chỉ có 1 thread, vì sao? | Sửa danh sách trong lúc đang duyệt nó (`modCount` đổi) |
| Hollywood principle? | "Đừng gọi chúng tôi, chúng tôi gọi bạn": lớp cha gọi lớp con trong Template Method |

### 12.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người bạn không học lập trình: **"Vì sao nút Undo của TicketHub không thể 'quay ngược thời gian' như Ctrl+Z trong Word?"** Nếu bạn nói được cả ý "phiếu gọi món nhớ mình đã gọi gì" và ý "lần giữ hết hạn không phải do bạn làm, nên undo không được hồi sinh nó", bạn đã hiểu Command.

### 12.4. Luyện thêm

- refactoring.guru có trang riêng cho Strategy, State, Command, Observer, Template Method với ví dụ Java: đọc phần "Relations with Other Patterns" ở mỗi trang.
- Mở `java.util.AbstractList` trong IDE, đếm xem bao nhiêu method được cài sẵn chỉ dựa trên `get` và `size`.
- Viết lại `SeatTransitionTest` bằng tay (không nhìn) cho máy trạng thái dạng bảng ở Bài 2.

## Đọc thêm

- Gamma, Helm, Johnson, Vlissides, *Design Patterns* (GoF, 1994), chương 5 "Behavioral Patterns": đọc mục *Consequences* của Strategy, State, Command, Observer, Template Method.
- Freeman & Robson, *Head First Design Patterns* (2nd ed.): chương 1 (Strategy), 2 (Observer), 6 (Command), 8 (Template Method, có ví dụ pha trà/cà phê), 10 (State, có ví dụ máy bán kẹo).
- Joshua Bloch, *Effective Java* (3rd ed.): mục 19 "Design and document for inheritance or else prohibit it" (rủi ro của Template Method); mục 34 "Use enums instead of int constants" (enum có hành vi riêng cho từng hằng, một dạng State/Strategy bằng enum).
- Javadoc `java.util.Observable` (ghi chú deprecated từ Java 9 và lý do) và `java.util.ArrayDeque`.
- Spring Framework Reference, phần "Application Events" và `@TransactionalEventListener` (đọc khi tới M3).
