# G3.05 — Pattern hành vi: Strategy, Observer, Command, State, Template Method

> Mức: 🟢 · Đọc trong: 45 phút · Học trước: DOM-04, SEAT-08 · Roadmap: GĐ3 "Design patterns (GoF): behavioral"

## Vì sao cần?

Nhóm **behavioral** trả lời: **các đối tượng chia việc và giao tiếp** với nhau thế nào. Hai story của M0 dùng trực tiếp pattern ở đây: DOM-04 (Strategy) và SEAT-08 (Command).

## 1. Strategy: đổi thuật toán như đổi phụ tùng

Hình dung: **Google Maps** hỏi bạn đi bằng ô tô, xe máy hay đi bộ. Cùng câu hỏi "đường từ A tới B", mỗi lựa chọn là một **chiến lược** tính đường khác nhau.

```java
public interface PricingPolicy {                      // strategy
  Money priceOf(Seat seat, Instant at);
}

public final class FixedZonePricing implements PricingPolicy {
  public Money priceOf(Seat seat, Instant at) { return seat.zone().basePrice(); }
}

public final class EarlyBirdPricing implements PricingPolicy {
  private final int discountPercent;
  private final Instant until;
  private final PricingPolicy base;
  public Money priceOf(Seat seat, Instant at) {
    Money full = base.priceOf(seat, at);
    return at.isBefore(until) ? full.discount(discountPercent) : full;
  }
}

// Context: Event dùng strategy mà không biết loại cụ thể
Money total = codes.stream().map(c -> pricing.priceOf(seatMap.seat(c), now)).reduce(Money.zero(VND), Money::plus);
```

- Thêm chính sách mới = thêm class (OCP, [G3.01](01-nguyen-ly.md)).
- Test từng chính sách riêng biệt.
- Trong Java hiện đại, strategy đơn giản có thể chỉ là một **lambda**: `PricingPolicy free = (seat, at) -> Money.zero(VND);`.

**DOM-04 chính là bài tập Strategy.**

## 2. Command: biến yêu cầu thành đối tượng

Hình dung: **phiếu gọi món ở nhà hàng**. Yêu cầu của khách được ghi lên phiếu (đối tượng), có thể xếp hàng, ghi lại, hủy.

```java
public interface Command {
  void execute();
  void undo();
}

final class HoldSeatsCommand implements Command {
  private final Event event;
  private final Set<SeatCode> seats;
  private Hold hold;                          // nhớ kết quả để undo

  public void execute() { hold = event.hold(customer, seats, now, ttl); }
  public void undo() { event.release(hold.id()); }
}

final class CommandHistory {
  private static final int LIMIT = 50;
  private final Deque<Command> stack = new ArrayDeque<>();

  void run(Command c) {
    c.execute();
    stack.push(c);
    if (stack.size() > LIMIT) stack.removeLast();   // bỏ lệnh cũ nhất
  }
  void undo() {
    Command last = stack.poll();
    if (last == null) throw new NothingToUndoException();
    last.undo();
  }
}
```

**SEAT-08 chính là bài tập Command + Stack** ([G0.06](../gd0-nen-tang/06-stack-queue.md)): lịch sử 50 lệnh, `undo` khi rỗng báo "Không có gì để hoàn tác".

Ứng dụng khác: hàng đợi công việc, ghi log thao tác để phát lại, giao dịch nhiều bước.

## 3. Observer: "báo tôi khi có chuyện"

Hình dung: **đăng ký nhận thông báo YouTube**. Kênh không cần biết ai đăng ký; có video mới thì báo cho tất cả.

```java
public interface BookingListener {
  void onBookingConfirmed(BookingConfirmed event);
}

final class BookingNotifier {
  private final List<BookingListener> listeners = new ArrayList<>();
  void subscribe(BookingListener l) { listeners.add(l); }
  void publish(BookingConfirmed e) { listeners.forEach(l -> l.onBookingConfirmed(e)); }
}

// Mỗi việc phụ là một listener, độc lập nhau
notifier.subscribe(new SendConfirmationEmail(mailer));
notifier.subscribe(new UpdateSalesReport(reports));
notifier.subscribe(new OfferSeatsToWaitlist(waitlist));   // khi hủy vé
```

- Use case `ConfirmBooking` **không phụ thuộc** vào email, báo cáo... (coupling thấp).
- Thêm phản ứng mới = thêm listener.

Phiên bản lớn của Observer giữa các service là **event-driven architecture** với message queue ([G3.08](08-monolith-microservices.md), [G4.11](../gd4-backend/11-message-queue.md)). Spring có `ApplicationEventPublisher` + `@EventListener`.

⚠️ Listener chạy đồng bộ: một listener chậm hoặc lỗi ảnh hưởng tới người gọi. Việc nặng (gửi email) nên chạy bất đồng bộ.

## 4. State: hành vi phụ thuộc trạng thái

Khi một đối tượng có nhiều trạng thái và **mỗi method hành xử khác nhau theo trạng thái**.

TicketHub hiện dùng **bảng chuyển trạng thái** đơn giản trong `Seat`:
```java
public void confirm() { transition(HELD, BOOKED); }
private void transition(SeatStatus expected, SeatStatus target) {
  if (status != expected) throw new InvalidSeatTransitionException(code, status, target);
  status = target;
}
```
Đủ tốt cho 3 trạng thái, 4 chuyển đổi.

**State pattern đầy đủ**: mỗi trạng thái là một class, tự quyết định chuyển sang đâu:
```java
sealed interface SeatState permits Available, Held, Booked {
  SeatState hold();     // mặc định ném lỗi, trạng thái nào hỗ trợ thì override
  SeatState confirm();
}
```
Đáng dùng khi mỗi trạng thái có **nhiều hành vi khác nhau** (không chỉ "cho phép hay không"). Ví dụ vòng đời đơn hàng có thanh toán, hoàn tiền một phần, giao hàng...

## 5. Template Method: khung cố định, bước tùy biến

Lớp cha định nghĩa **trình tự các bước**; lớp con điền vào một vài bước.

```java
abstract class ReportExporter {
  public final void export(Report r, OutputStream out) {   // khung cố định
    writeHeader(out);
    r.rows().forEach(row -> writeRow(row, out));
    writeFooter(out);
  }
  protected abstract void writeRow(Row row, OutputStream out);   // bước tùy biến
  protected void writeHeader(OutputStream out) { }
  protected void writeFooter(OutputStream out) { }
}
```

Dùng kế thừa, nên trong Java hiện đại thường thay bằng **Strategy + lambda** (composition). Bạn sẽ gặp nhiều trong framework: `JdbcTemplate`, test lifecycle của JUnit.

## 6. Bảng chọn nhanh

| Vấn đề | Pattern |
|---|---|
| Nhiều cách tính/thuật toán, chọn lúc chạy | Strategy |
| Cần undo, xếp hàng, ghi lại thao tác | Command |
| Một sự kiện kéo theo nhiều phản ứng độc lập | Observer |
| Hành vi khác nhau nhiều theo trạng thái | State |
| Trình tự cố định, vài bước khác nhau | Template Method (hoặc Strategy) |

Các pattern hành vi khác đáng biết tên: **Chain of Responsibility** (chuỗi filter/middleware của web server), **Iterator** (`for-each`), **Visitor**, **Mediator**.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| `switch` theo loại chính sách ở nhiều chỗ | Strategy |
| Command không lưu đủ thông tin để undo | Lưu kết quả của `execute` (ví dụ `holdId`) |
| Listener ném lỗi làm hỏng giao dịch chính | Bắt lỗi trong listener, hoặc xử lý bất đồng bộ |
| Dùng State pattern cho enum 3 giá trị đơn giản | Bảng chuyển trạng thái là đủ (KISS) |

## Tóm tắt

- **Strategy**: thuật toán thay thế được (DOM-04).
- **Command**: yêu cầu thành đối tượng, undo được (SEAT-08).
- **Observer**: phát sự kiện, nhiều bên phản ứng độc lập.
- **State**: mỗi trạng thái một class khi hành vi phức tạp.
- **Template Method**: khung cố định, bước tùy biến.

## Bài tập

1. Viết `StudentPricing` (giảm 20%) và một test cho nó, chỉ dùng interface `PricingPolicy`.
2. Viết `ReleaseHoldCommand` với `execute` (nhả hold) và `undo` (giữ lại đúng các ghế đó). Có trường hợp nào `undo` không làm được không?
3. Khi booking bị hủy, cần: trả ghế, mời người đầu hàng chờ, gửi email hoàn tiền. Thiết kế bằng Observer.

<details>
<summary>Xem đáp án</summary>

1. ```java
   final class StudentPricing implements PricingPolicy {
     private final PricingPolicy base;
     StudentPricing(PricingPolicy base) { this.base = base; }
     public Money priceOf(Seat seat, Instant at) { return base.priceOf(seat, at).discount(20); }
   }

   @Test
   void studentPaysEightyPercent() {
     PricingPolicy base = (seat, at) -> Money.vnd(500_000);
     assertThat(new StudentPricing(base).priceOf(anySeat, now)).isEqualTo(Money.vnd(400_000));
   }
   ```
   (`Money.discount` là method bạn tự thêm, nhớ làm tròn cho VND.)
2. `execute`: lưu danh sách ghế của hold rồi nhả. `undo`: giữ lại các ghế đó. **Không làm được** nếu trong lúc đó có người khác đã giữ một trong các ghế → `undo` phải báo lỗi rõ ràng, không được giữ một phần.
3. `CancelBooking` phát `BookingCancelled`. Listener: `ReleaseSeatsOnCancel`, `OfferSeatsToWaitlist`, `SendRefundEmail`. (Lưu ý: trả ghế là phần cốt lõi, có thể nên làm trực tiếp trong use case thay vì listener, để chắc chắn nằm trong cùng giao dịch.)

</details>

## Đọc thêm

- refactoring.guru/design-patterns/behavioral-patterns
- *Head First Design Patterns*, chương 1 (Strategy), 2 (Observer), 6 (Command), 10 (State)
