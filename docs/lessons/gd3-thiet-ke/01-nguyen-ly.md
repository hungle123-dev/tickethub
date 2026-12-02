# G3.01 — Nguyên lý thiết kế: SOLID, DRY, KISS, YAGNI, Law of Demeter, coupling và cohesion

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (Sprint 2) |
| **Thời lượng** | Đọc 75–90 phút · Luyện tập 1,5–2 giờ · Áp dụng DOM-05: cùng buổi với [G3.02](02-dependency-injection.md) |
| **Cần biết trước** | [G0.02 OOP](../gd0-nen-tang/02-oop.md) (interface, đa hình) · [G0.03 Value object, entity](../gd0-nen-tang/03-value-object-entity.md) · [G1.08 Clean code](../gd1-cong-cu/08-clean-code.md) |
| **Dùng cho** | **DOM-05** tách domain khỏi CLI (chính) · DOM-04 chính sách giá · SEAT-03, SEAT-04 · review mọi PR về sau |
| **Roadmap** | GĐ3 — SOLID, DRY, KISS, YAGNI, Law of Demeter, coupling/cohesion |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Giải thích **coupling** và **cohesion** bằng một câu hỏi đo được: "đổi chỗ này thì phải đổi những chỗ nào khác?".
2. Với **từng chữ của SOLID**: chỉ ra một vi phạm trong code kiểu TicketHub, kể được **nỗi đau cụ thể** khi yêu cầu thay đổi, rồi refactor thành bản tốt hơn.
3. Phát hiện vi phạm **Law of Demeter** (chuỗi `a.b().c().d()`), sửa theo **Tell, don't ask**, và phân biệt nó với fluent API hợp lệ.
4. Áp dụng **DRY** đúng nghĩa (lặp tri thức, không phải lặp ký tự), nhận ra khi nào "gộp code giống nhau" lại là sai.
5. Dùng **KISS** và **YAGNI** để từ chối những thứ chưa cần ở M0, và nói được vì sao.
6. Dùng các nguyên lý trên để **quyết định cấu trúc package của DOM-05** và để review PR của chính mình.

## Bản đồ bài học

```
 1. Bài toán: class làm mọi thứ ──► 2. Coupling & cohesion (thước đo gốc)
                                              │
        ┌──────────┬──────────┬───────────┬───┴──────┐
        ▼          ▼          ▼           ▼          ▼
     3. SRP     4. OCP     5. LSP      6. ISP     7. DIP
        └──────────┴──────────┴─────┬─────┴──────────┘
                                    ▼
      8. Law of Demeter ──► 9. DRY, KISS, YAGNI ──► 10. Khi nguyên lý va nhau
                                                            │
  15. Ôn tập ◄── 14. Phỏng vấn ◄── 13. Sai lầm ◄── 12. DOM-05 ◄── 11. Luyện tập
```

> **Về code trong bài.** Các ví dụ dùng `SeatCode`, `Seat`, `SeatStatus`, `Money` và các exception **thật** trong `src/main/java/io/tickethub/domain`. Những class chưa có trong repo (`Event`, `SeatMap`, `PricingPolicy`...) được viết ở dạng **rút gọn** chỉ để minh họa, không phải lời giải của story. Đoạn nào có `// ...` hoặc thân hàm chỉ là chú thích `/* ... */` là **trích đoạn** để minh họa ý; mọi đoạn đầy đủ còn lại (và mọi kết quả in ra trong bài) đều đã được biên dịch và chạy thật với JDK 21.

---

## 1. Bài toán: "chỉ sửa một dòng thôi mà"

### 1.1. Tình huống

Đầu Sprint 2, bạn muốn thấy TicketHub chạy được càng sớm càng tốt. Bạn viết một class `TicketHubCli` đọc lệnh người dùng gõ và làm luôn mọi việc:

```java
/** Phiên bản "viết nhanh cho chạy": một class làm mọi thứ. */
final class TicketHubCli {
  private final Map<String, Seat[][]> events = new HashMap<>();
  private final Map<String, Instant> holdExpiry = new HashMap<>();

  void handle(String line, PrintStream out) {
    String[] parts = line.strip().split("\\s+");
    switch (parts[0]) {
      case "hold" -> {
        Seat[][] seats = events.get(parts[1]);
        for (int i = 2; i < parts.length; i++) {
          SeatCode code = SeatCode.parse(parts[i]);
          Seat seat = seats[code.row() - 'A'][code.number() - 1];
          if (seat.status() != SeatStatus.AVAILABLE) {
            out.println("Ghế " + code + " đã có người");
            return;
          }
          seat.hold();
          holdExpiry.put(parts[1] + ":" + code, Instant.now().plusSeconds(600));
        }
        long total = (parts.length - 2) * 500_000L;
        out.println("Đã giữ, tổng " + total + " VND");
      }
      case "map" -> {
        Seat[][] seats = events.get(parts[1]);
        for (Seat[] row : seats) {
          StringBuilder sb = new StringBuilder();
          for (Seat s : row) {
            sb.append(switch (s.status()) {
              case AVAILABLE -> ". ";
              case HELD -> "H ";
              case BOOKED -> "X ";
            });
          }
          out.println(sb.toString().strip());
        }
      }
      default -> out.println("Lệnh không hợp lệ: " + parts[0]);
    }
  }
}
```

Nó chạy. Bạn gõ thử với một sự kiện 2 hàng × 4 ghế:

```
> hold rock B2
Đã giữ, tổng 500000 VND
> hold rock A1 B2
Ghế B2 đã có người
> map rock
H . . .
. H . .
```

Nhìn kỹ dòng đầu của sơ đồ: **ghế A1 đang bị giữ**, dù lệnh thứ hai đã báo lỗi. Vòng lặp giữ A1 xong mới phát hiện B2 không trống, và nó không trả A1 lại. Luật "giữ nhiều ghế là tất cả hoặc không" (SEAT-03) bị vi phạm. Không ai thấy, vì luật này **không có chỗ nào để đứng**: nó lẫn trong một vòng lặp đọc chuỗi và in ra màn hình.

### 1.2. Rồi yêu cầu thay đổi kéo đến

Đây là những yêu cầu **có thật trong backlog** của bạn. Hãy đếm xem mỗi yêu cầu bắt bạn sửa ở đâu:

| Yêu cầu | Story | Phải sửa trong `TicketHubCli` | Rủi ro |
|---|---|---|---|
| Giá theo khu: VIP 1.000.000, Standard 500.000 | DOM-04 | Dòng tính `total`, nằm **giữa** vòng lặp giữ ghế | Sửa giá mà phải đọc và chạm vào code giữ ghế |
| Thêm giá early bird | DOM-04 | Lại dòng đó, thêm `if` | Mỗi chính sách giá mới lại sửa class này |
| Hold hết hạn sau 10 phút, test được | SEAT-03 | `Instant.now()` nằm cứng trong vòng lặp | Muốn test phải chờ 10 phút thật |
| Lưu ra file JSON | DOC-03 | Thêm `case "save"` vào cùng `switch` | Class phình thêm, lỗi ghi file có thể làm hỏng lệnh khác |
| M3: gọi "giữ ghế" từ REST API | M3 | Logic giữ ghế nằm trong method **nhận một dòng chữ gõ vào** | Phải viết lại toàn bộ luật cho web |
| Đổi ký hiệu ghế giữ từ `H` thành `h` | SEAT-02 | Cùng file với luật nghiệp vụ | Một lỗi gõ ở phần hiển thị có thể làm vỡ build của cả nghiệp vụ |

Sáu yêu cầu, **sáu lần sửa cùng một file**. Hai thay đổi bất kỳ trong cùng sprint sẽ đụng nhau. Và không có cách nào test luật "tất cả hoặc không" mà không phải giả lập cả một dòng lệnh.

### 1.3. Nguyên lý thiết kế để làm gì?

Kent Beck, trong *Tidy First?*, nhắc lại một nhận xét của Larry Constantine: **chi phí của phần mềm gần như bằng chi phí thay đổi nó**. Viết lần đầu chỉ là một phần nhỏ. Phần lớn tiền và thời gian nằm ở những lần sửa sau đó.

Các nguyên lý trong bài này là **kinh nghiệm được đặt tên** để trả lời một câu hỏi duy nhất:

> **"Khi yêu cầu X thay đổi, tôi phải sửa bao nhiêu chỗ, và có chắc không làm vỡ chỗ khác không?"**

Chúng không phải luật pháp. Chúng là các câu hỏi bạn tự đặt ra khi viết code và khi review. Ta bắt đầu từ hai thước đo gốc mà mọi nguyên lý khác đều quy về.

---

## 2. Coupling và cohesion: hai thước đo gốc

### 2.1. Trực giác: căn bếp nhà hàng

Hình dung một căn bếp nhà hàng được tổ chức tốt:

- **Mỗi khu làm một việc.** Khu sơ chế có dao, thớt, rau. Khu nướng có lò, kẹp, gia vị nướng. Khu tráng miệng có tủ lạnh, khuôn bánh. Muốn đổi công thức món nướng, đầu bếp chỉ cần vào khu nướng. Đó là **cohesion cao** (tính gắn kết cao): những thứ thay đổi cùng nhau thì ở cùng một chỗ.
- **Các khu nói chuyện với nhau qua một quầy chuyền món.** Khu sơ chế đặt rau đã thái lên quầy, khu nướng lấy từ quầy. Khu nướng không cần biết rau được thái bằng dao gì. Đổi dao ở khu sơ chế, khu nướng không bị ảnh hưởng. Đó là **coupling thấp** (độ phụ thuộc thấp).

Căn bếp tồi thì ngược lại: dao để chung một ngăn với khuôn bánh, đầu bếp nướng phải tự chạy sang tủ lạnh khu tráng miệng lấy bơ. Đổi chỗ để tủ lạnh, ba khu cùng rối.

### 2.2. Định nghĩa chính xác

Hai khái niệm này có từ những năm 1970 (Larry Constantine, *Structured Design*). Cách phát biểu dễ dùng nhất là theo **thay đổi**:

- **Coupling** giữa A và B: **đổi A thì có phải đổi B không?** Nếu có, A và B coupled với nhau đối với thay đổi đó. Mục tiêu: **coupling thấp**.
- **Cohesion** của một module: **những thứ bên trong nó có thay đổi cùng nhau, vì cùng một lý do không?** Mục tiêu: **cohesion cao**.

Áp vào `TicketHubCli` ở mục 1:

| Thước đo | `TicketHubCli` | Vì sao tệ |
|---|---|---|
| Cohesion | **Thấp**. Parse lệnh, luật giữ ghế, tính tiền, hiển thị ở chung một class | Mỗi lý do thay đổi (giá, hiển thị, lưu trữ...) đều đụng vào cùng một chỗ |
| Coupling | **Cao**. Luật giữ ghế dính vào định dạng dòng lệnh (`parts[2]`), dính vào `Instant.now()`, dính vào `PrintStream` | Đổi giao diện từ CLI sang REST thì luật cũng phải đổi |

### 2.3. Các mức coupling, từ lỏng đến chặt

Không phải coupling nào cũng xấu. Một chương trình không có coupling thì các phần không nói chuyện được với nhau. Câu hỏi là **coupling kiểu gì**. Thang dưới đây đi từ lỏng (tốt) đến chặt (nguy hiểm):

| Mức | Nghĩa | Ví dụ TicketHub |
|---|---|---|
| **Data** (dữ liệu) | Chỉ truyền những giá trị cần dùng | `event.hold(codes, now)` |
| **Stamp** (cấu trúc) | Truyền cả một đối tượng lớn, dù chỉ dùng một phần | `printTotal(Booking b)` nhưng chỉ đọc `b.total()` |
| **Control** (điều khiển) | Truyền một cờ để bảo bên kia **chạy nhánh nào** | `render(event, true)`: `true` là "in gọn"? "in màu"? Người gọi phải biết bên trong `render` |
| **Common** (dùng chung biến toàn cục) | Nhiều module cùng đọc/ghi một biến `static` | `static Map<String, Event> EVENTS` mà CLI, test và job hết hạn đều sửa |
| **Content** (thò vào nội tạng) | Module này sửa trực tiếp dữ liệu bên trong module kia | CLI tự đặt `seats[r][c]` hoặc gọi thẳng `seat.hold()` bỏ qua `Event` |

`TicketHubCli` có đủ các mức tệ nhất: nó **là** cả hai bên của mọi quan hệ, nên coupling không còn là "giữa các module" mà là "mọi thứ dính với mọi thứ".

### 2.4. Nhìn bằng sơ đồ phụ thuộc

Vẽ mũi tên "A dùng B" (A import B, A gọi B):

```
TRƯỚC (một khối)                     SAU (DOM-05)

┌──────────────────────────┐         cli                  SeatMapRenderer, các lệnh picocli
│ TicketHubCli             │          │
│  parse + luật + giá + in │          ▼
│  + thời gian + lưu trữ   │         application          HoldSeats, ConfirmBooking
└──────────────────────────┘          │        │
  ▲ mọi thay đổi đều vào đây          │        ▼
                                      │       application.port ◄─────── infrastructure
                                      │        │  EventRepository        │ InMemoryEventRepository
                                      ▼        ▼                         │
                                     domain ◄────────────────────────────┘
                                     Event, Seat, SeatCode, Money
```

(`TicketHubApp` đứng ngoài sơ đồ: nó là nơi lắp ráp, được phép biết mọi tầng. Xem [G3.02](02-dependency-injection.md).)

Bên phải, mỗi khối có **một** lý do để đổi, và mọi mũi tên cuối cùng đều chỉ về `domain`. Muốn biết "đổi hiển thị ảnh hưởng tới đâu", bạn tìm xem **ai trỏ vào** `cli`: không ai cả, nên ảnh hưởng dừng ở đó. Muốn biết "đổi `Seat` ảnh hưởng tới đâu": mọi tầng đều trỏ vào `domain`, nên `domain` phải là phần **ổn định nhất**, và đó đúng là điều ta muốn, vì luật nghiệp vụ ít đổi hơn giao diện và cách lưu trữ.

> 💡 **Mẹo đo nhanh.** Với mỗi class, đếm:
> - **Fan-out**: nó import bao nhiêu class khác của project? Cao quá thì class biết quá nhiều.
> - **Fan-in**: bao nhiêu class import nó? Cao thì nó phải **rất ổn định**, vì đổi nó là đổi cả đống. `SeatCode` có fan-in cao, nên nó là value object bất biến, ít khi đổi. Hợp lý.

> ✅ **Tự kiểm tra 2.** (a) `void printSeats(Event event, boolean onlyAvailable)` có mức coupling nào? (b) Vì sao `SeatCode` được phép có nhiều class phụ thuộc vào nó, còn `TicketHubCli` thì không nên?
> <details><summary>Đáp án</summary>(a) Control coupling: cờ <code>onlyAvailable</code> bảo hàm chạy nhánh nào. Tách thành hai hàm có tên rõ (<code>printAll</code>, <code>printAvailable</code>), hoặc truyền vào danh sách ghế đã lọc. (b) Fan-in cao chỉ an toàn khi module đó ổn định. <code>SeatCode</code> là khái niệm nghiệp vụ gần như không đổi. <code>TicketHubCli</code> thì đổi theo mọi yêu cầu, nên ai phụ thuộc vào nó cũng bị kéo theo.</details>

Năm nguyên lý SOLID tiếp theo là năm cách cụ thể để đạt **cohesion cao, coupling thấp** ở cấp class và interface. Tên SOLID là chữ viết tắt do Michael Feathers ghép lại từ các nguyên lý mà Robert C. Martin tổng hợp.

---

## 3. S — Single Responsibility Principle (SRP)

### 3.1. Vi phạm và nỗi đau

```java
// ❌ Một class, ba lý do thay đổi
final class SeatService {
  void hold(Event event, Set<SeatCode> codes) { /* luật nghiệp vụ */ }
  String renderMap(Event event) { /* ký hiệu . H X, căn lề */ }
  void saveToJson(Event event, Path file) { /* định dạng file */ }
}
```

Ai yêu cầu thay đổi class này?

| Method | Ai yêu cầu đổi | Ví dụ yêu cầu |
|---|---|---|
| `hold` | Người làm nghiệp vụ bán vé | "Mỗi khách giữ tối đa 8 ghế" |
| `renderMap` | Người dùng CLI, người thiết kế giao diện | "Hiện số cột ở cả hai viền" |
| `saveToJson` | Người vận hành, người lo lưu trữ | "Đổi sang lưu PostgreSQL" (M3) |

**Nỗi đau cụ thể:** sprint này bạn làm SEAT-02 (sửa `renderMap`) và SEAT-03 (sửa `hold`) trên hai nhánh. Cả hai đều sửa `SeatService.java`, nên merge bị conflict. Tệ hơn: bạn thêm một `import` cho thư viện JSON vào để làm DOC-03, và giờ **test của luật giữ ghế** phải biên dịch kèm thư viện JSON, dù luật đó chẳng liên quan gì tới file.

### 3.2. Định nghĩa chính xác

Cách nói phổ biến "một class chỉ làm một việc" **dễ gây hiểu sai**: "một việc" to nhỏ thế nào cũng được. Robert C. Martin, trong *Clean Architecture*, phát biểu lại cho chính xác:

> **Một module chỉ nên chịu trách nhiệm trước một, và chỉ một, actor.**

**Actor** là một nhóm người (hoặc hệ thống) có thể yêu cầu thay đổi. Nói cách khác: **một module chỉ nên có một lý do để thay đổi**. Nếu hai nhóm người khác nhau có thể cùng yêu cầu sửa một class, thì yêu cầu của nhóm này có thể vô tình làm hỏng thứ nhóm kia cần.

### 3.3. Refactor

Tách theo actor. Mỗi phần nằm ở tầng của nó:

```java
// domain: luật nghiệp vụ, không biết màn hình hay file
final class Event {
  /** Giữ nhiều ghế theo kiểu tất cả hoặc không. */
  void hold(Set<SeatCode> codes) {
    for (SeatCode code : codes) { // bước 1: kiểm tra hết
      Seat seat = seatMap.seat(code);
      if (!seat.isAvailable()) {
        throw new SeatNotAvailableException(code, seat.status());
      }
    }
    for (SeatCode code : codes) { // bước 2: chỉ giữ khi tất cả đều trống
      seatMap.seat(code).hold();
    }
  }
  // ...
}

// cli: chỉ lo hiển thị. Đổi ký hiệu thì chỉ sửa ở đây.
final class SeatMapRenderer {
  String render(Event event) {
    StringBuilder sb = new StringBuilder();
    for (int r = 0; r < event.rows(); r++) {
      char row = (char) ('A' + r);
      sb.append(row).append("  ");
      for (int c = 1; c <= event.cols(); c++) {
        sb.append(symbol(event.statusOf(new SeatCode(row, c)))).append(c < event.cols() ? " " : "");
      }
      sb.append('\n');
    }
    return sb.toString();
  }

  private static char symbol(SeatStatus status) {
    return switch (status) {
      case AVAILABLE -> '.';
      case HELD -> 'H';
      case BOOKED -> 'X';
    };
  }
}

// application.port: lưu trữ là một interface; JSON hay PostgreSQL là chuyện của infrastructure
interface EventRepository {
  Optional<Event> findById(EventId id);

  void save(Event event);
}
```

Để ý hai điều:

1. Luật "tất cả hoặc không" giờ có **chỗ đứng riêng** và một tên (`Event.hold`). Bạn test nó bằng một unit test ba dòng, không cần dòng lệnh, không cần file.
2. Bug ở mục 1.1 tự biến mất: `Event.hold` **kiểm tra hết rồi mới giữ**. Chạy lại tình huống "B2 đã bị giữ, giờ giữ A1 và B2": lệnh báo lỗi, **A1 vẫn `AVAILABLE`**.

### 3.4. Đừng quá đà

SRP không có nghĩa là "mỗi class một method". Nếu bạn tách `SeatMapRenderer` thành `RowLabelRenderer`, `SeatSymbolMapper`, `GridJoiner`... trong khi cả ba **luôn đổi cùng nhau** (cùng một actor: người thiết kế giao diện), bạn chỉ làm code khó đọc hơn mà không giảm được thay đổi nào. Đó là cohesion **thấp đi**, không phải cao lên.

**Cách kiểm tra:** với mỗi lần tách, hỏi "hai phần này có **bao giờ** đổi vì hai lý do khác nhau không?". Không thì đừng tách.

---

## 4. O — Open/Closed Principle (OCP)

### 4.1. Vi phạm và nỗi đau

DOM-04 yêu cầu tính giá theo chính sách. Cách ngây thơ là một `switch` theo tên chính sách:

```java
/** Trước OCP: mỗi chính sách giá mới là một nhánh mới trong switch. */
final class PriceCalculator {
  private static final Instant EARLY_BIRD_UNTIL = Instant.parse("2027-02-01T13:00:00Z");

  Money priceOf(String policy, SeatCode seat, Instant at) {
    Money base = seat.row() <= 'B' ? Money.vnd(1_000_000) : Money.vnd(500_000);
    return switch (policy) {
      case "FIXED" -> base;
      case "EARLY_BIRD" -> at.isBefore(EARLY_BIRD_UNTIL) ? Prices.percentOff(base, 20) : base;
      default -> throw new IllegalArgumentException("Không biết chính sách " + policy);
    };
  }
}
```

(`Prices.percentOff(price, 20)` là một hàm nhỏ giảm 20% rồi làm tròn theo số chữ số thập phân của đơn vị tiền; xem mã đầy đủ ở mục 11.)

Rồi bộ phận kinh doanh muốn thêm **"giờ vàng"**: giảm 50% trong 15 phút đầu mở bán. Bạn phải:

1. Mở `PriceCalculator` (code **đang chạy đúng**, đã có test) để thêm nhánh `"HAPPY_HOUR"`.
2. Mở thêm mọi chỗ khác cũng `switch` theo tên chính sách: hàm in mô tả chính sách cho người tổ chức, hàm kiểm tra cấu hình hợp lệ... Quên một chỗ thì chỗ đó ném `IllegalArgumentException` lúc chạy, không phải lúc biên dịch.
3. Chạy lại **toàn bộ** test giá, vì bạn vừa sửa code chung của cả hai chính sách cũ.

Mỗi chính sách mới làm class này dài thêm và rủi ro hơn. Đó là mùi **shotgun surgery**: một thay đổi phải bắn tản ra nhiều chỗ ([G1.09](../gd1-cong-cu/09-refactoring.md)).

### 4.2. Định nghĩa chính xác

Bertrand Meyer đưa ra nguyên lý này năm 1988:

> **Module nên mở để mở rộng, nhưng đóng để sửa đổi.**

Nghĩa là: thêm **hành vi mới** bằng cách **viết code mới**, không phải sửa code cũ đã chạy ổn. Công cụ chính trong Java là **interface + đa hình** ([G0.02](../gd0-nen-tang/02-oop.md)).

### 4.3. Refactor

```java
/**
 * Giá của một ghế tại một thời điểm.
 *
 * <p>Hợp đồng: với mọi ghế hợp lệ của sự kiện, trả về một {@link Money} khác null và không ném
 * exception.
 */
interface PricingPolicy {
  Money priceOf(SeatCode seat, Instant at);
}

/** Hàng A–B là VIP, còn lại là Standard. */
record FixedZonePricing(Money vip, Money standard) implements PricingPolicy {
  @Override
  public Money priceOf(SeatCode seat, Instant at) {
    return seat.row() <= 'B' ? vip : standard;
  }
}

/** Giảm {@code percentOff}% so với chính sách gốc nếu mua trước {@code until}. */
record EarlyBirdPricing(PricingPolicy base, int percentOff, Instant until)
    implements PricingPolicy {
  @Override
  public Money priceOf(SeatCode seat, Instant at) {
    Money price = base.priceOf(seat, at);
    return at.isBefore(until) ? Prices.percentOff(price, percentOff) : price;
  }
}
```

Chạy thử (mở bán `2027-02-01T13:00:00Z`, tức 20:00 giờ Việt Nam):

```
Fixed A1: 1000000 VND
Fixed C5: 500000 VND
EarlyBird A1 sớm: 800000 VND
EarlyBird A1 muộn: 1000000 VND
```

Giờ "giờ vàng" là **một class mới** `HappyHourPricing implements PricingPolicy`. Không file cũ nào bị mở ra sửa, nên không test cũ nào có lý do để đỏ. (Bạn sẽ tự viết class này ở Bài 2, mục 11.)

> 📝 Trong [class diagram](../../architecture/class-diagram-m0.md), `priceOf` nhận `Seat` (vì `Seat` sẽ biết `Zone` của mình). Ở đây mình rút gọn thành `SeatCode` để ví dụ chạy được với code hiện có. Thiết kế đầy đủ của DOM-04 nằm ở [G3.05](05-pattern-behavioral.md) (Strategy).

### 4.4. "Đóng" đối với thay đổi nào?

Đây là chỗ người ta hay hiểu sai: **không có code nào đóng với mọi thay đổi**. Interface `PricingPolicy` giúp **thêm chính sách mới** rất dễ. Nhưng nếu yêu cầu là "**thêm một thao tác mới** cho mọi chính sách", ví dụ "mỗi chính sách phải tự mô tả mình bằng một câu tiếng Việt", thì bạn phải sửa interface **và mọi class** cài đặt nó.

Java hiện đại có cách thứ hai, đi theo chiều ngược lại: **sealed interface + switch pattern**.

```java
sealed interface PricingRule permits Fixed, EarlyBird {}

record Fixed(Money vip, Money standard) implements PricingRule {}

record EarlyBird(Fixed base, int percentOff, Instant until) implements PricingRule {}

static String describe(PricingRule rule) {
  return switch (rule) {
    case Fixed f -> "Giá cố định: VIP " + f.vip() + ", Standard " + f.standard();
    case EarlyBird e -> "Giảm " + e.percentOff() + "% nếu mua trước " + e.until();
  };
}
```

Với cách này, thêm **thao tác mới** (`describe`, `validate`...) chỉ là viết thêm một hàm có `switch`. Còn thêm **loại mới** `HappyHour` vào `permits` thì **trình biên dịch chặn lại** ở mọi `switch` chưa xử lý nó:

```
error: the switch expression does not cover all possible input values
```

Đây vẫn là "sửa code cũ", nhưng là sửa **có trình biên dịch dẫn đường**, khác hẳn với nhánh `default -> throw` âm thầm ở mục 4.1.

| Cách | Thêm loại mới | Thêm thao tác mới | Hợp khi |
|---|---|---|---|
| Interface + đa hình | Dễ: thêm một class | Khó: sửa mọi class | Loại thay đổi thường xuyên, thao tác ổn định (chính sách giá) |
| Sealed + switch | Sửa mọi `switch`, nhưng compiler chỉ chỗ | Dễ: thêm một hàm | Tập loại cố định, thao tác hay thêm (kết quả lệnh CLI, lỗi nghiệp vụ) |

Bài toán "chọn trục nào để mở" này có tên là **expression problem**. Điều cần nhớ: **OCP là một lựa chọn có chủ đích** về thay đổi nào sẽ rẻ. Bạn chọn dựa trên **thay đổi nào có khả năng xảy ra**. Với giá vé, kinh doanh sẽ liên tục nghĩ ra chính sách mới, nên interface là lựa chọn đúng.

---

## 5. L — Liskov Substitution Principle (LSP)

### 5.1. Vi phạm và nỗi đau

Bạn có một hàm tính tổng tiền, viết **đúng theo hợp đồng** của `PricingPolicy` (javadoc ở mục 4.3: "không ném exception với mọi ghế hợp lệ"):

```java
final class Checkout {
  private Checkout() {}

  /** Viết đúng theo hợp đồng của PricingPolicy. Không hề biết có những cài đặt nào. */
  static Money total(PricingPolicy policy, Set<SeatCode> seats, Instant at) {
    Money sum = Money.zero(Money.VND);
    for (SeatCode seat : seats) {
      sum = sum.plus(policy.priceOf(seat, at));
    }
    return sum;
  }
}
```

Một đồng nghiệp làm sự kiện "chỉ bán ghế VIP" và viết:

```java
/** ❌ Vi phạm LSP: thêm điều kiện mà interface không hề nói tới. */
final class VipOnlyPricing implements PricingPolicy {
  @Override
  public Money priceOf(SeatCode seat, Instant at) {
    if (seat.row() > 'B') {
      throw new IllegalStateException("Sự kiện này chỉ bán ghế VIP, không bán " + seat);
    }
    return Money.vnd(1_000_000);
  }
}
```

Chạy `Checkout.total` với ghế A1 và C5:

```
Tổng (Fixed): 1500000 VND
VipOnly làm hỏng Checkout: java.lang.IllegalStateException: Sự kiện này chỉ bán ghế VIP, không bán C5
```

**Nỗi đau cụ thể:** `Checkout` không đổi một dòng nào, đã có test xanh, vậy mà giờ nó nổ. Người sửa bug sẽ mở `Checkout` ra trước (vì stack trace đi qua đó), trong khi lỗi nằm ở một class khác. Tệ nhất là cách "sửa" hay gặp:

```java
if (policy instanceof VipOnlyPricing) { ... }   // ❌ Checkout giờ phải biết từng loại con
```

Từ lúc đó, mỗi loại con "đặc biệt" mới lại thêm một `instanceof`. OCP cũng vỡ theo.

### 5.2. Định nghĩa chính xác

Barbara Liskov phát biểu ý này năm 1987, rồi cùng Jeannette Wing viết lại chặt chẽ năm 1994. Cách nói thực dụng:

> **Ở bất kỳ chỗ nào chương trình dùng kiểu cha, thay bằng một kiểu con bất kỳ thì chương trình vẫn phải đúng.**

"Kiểu cha" ở đây gồm cả **interface**. Và "đúng" nghĩa là **giữ hợp đồng** mà kiểu cha đã hứa. Cụ thể, kiểu con:

| Quy tắc | Nghĩa | `VipOnlyPricing` |
|---|---|---|
| Không **đòi hỏi thêm** ở đầu vào (precondition) | Cha nhận mọi ghế hợp lệ thì con cũng phải nhận | ❌ Chỉ nhận hàng A–B |
| Không **hứa ít hơn** ở đầu ra (postcondition) | Cha hứa trả `Money` khác null thì con không được trả `null` | ✅ |
| Giữ **bất biến** của cha | | ✅ |
| Không ném **loại exception mới** mà người gọi không lường trước | | ❌ `IllegalStateException` |

### 5.3. Refactor

Câu hỏi đúng là: "chỉ bán ghế VIP" có phải là chuyện **giá** không? Không. Đó là luật **ghế nào được bán**, thuộc về việc giữ ghế. Đặt luật ở đúng chỗ thì `PricingPolicy` không cần ngoại lệ:

- `Event.hold` từ chối ghế ngoài khu được bán, bằng một lỗi nghiệp vụ có sẵn trong glossary (`SeatNotAvailableException` hoặc một lỗi mới được thêm vào glossary trước).
- `VipOnlyPricing` biến mất. Sự kiện đó chỉ cần `FixedZonePricing` bình thường.

Nếu thật sự cần nói "giá này không áp dụng cho ghế này" trong hợp đồng, hãy **đưa nó vào hợp đồng** (ví dụ trả `Optional<Money>`), để **mọi** người gọi buộc phải xử lý. Khi đó không có kiểu con nào "bất ngờ" nữa.

### 5.4. Hai ví dụ kinh điển

**Hình vuông kế thừa hình chữ nhật.** Code dùng `Rectangle` tin rằng `setWidth(5)` không đổi chiều cao. `Square` buộc phải đổi cả hai cạnh, nên phá niềm tin đó. Về toán học hình vuông "là một" hình chữ nhật, nhưng về **hành vi** thì không. LSP nói về hành vi, không nói về phân loại.

**Ngay trong JDK.** `List.of(1, 2)` trả về một `List`, nhưng:

```
List.of(...).add ném: UnsupportedOperationException
```

Javadoc của `List.add` có ghi rõ đây là "optional operation", được phép ném `UnsupportedOperationException`. Tức là JDK chọn **viết ngoại lệ vào hợp đồng** để giữ cho Collections API nhỏ gọn. Cái giá là: nhận một `List` từ đâu đó, bạn không chắc `add` có chạy không. Đây là một đánh đổi có chủ đích của người thiết kế JDK, và cũng là lời nhắc: **hợp đồng phải được viết ra**, trong javadoc, thì mới kiểm tra LSP được.

> ✅ **Tự kiểm tra 5.** `class CachedEventRepository implements EventRepository` có `save` chỉ ghi vào cache, 5 phút sau mới ghi xuống nơi lưu thật. Có vi phạm LSP không?
> <details><summary>Đáp án</summary>Tùy hợp đồng. Nếu javadoc của <code>EventRepository</code> hứa "sau khi <code>save</code> trả về, <code>findById</code> trả lại đúng trạng thái vừa lưu" và cache đọc được từ chính nó, thì vẫn giữ hợp đồng. Nếu hợp đồng hứa "dữ liệu đã bền vững sau <code>save</code>" thì app tắt trong 5 phút đó sẽ mất dữ liệu: vi phạm. Đây là lý do phải viết hợp đồng ra, chứ không để mỗi người tự đoán.</details>

---

## 6. I — Interface Segregation Principle (ISP)

### 6.1. Vi phạm và nỗi đau

Sau vài sprint, interface kho sự kiện phình ra theo từng story:

```java
// ❌ Interface "béo": mỗi story thêm một method
interface EventRepository {
  Optional<Event> findById(EventId id);

  List<Event> findAll();

  List<Event> findByNamePrefix(String prefix); // SEAT-06

  void save(Event event);

  void delete(EventId id);

  void exportTo(Path file); // DOC-03

  List<Event> importFrom(Path file); // DOC-03
}
```

Use case `ShowSeatMap` chỉ cần `findById`. Nhưng:

- **Test của nó** phải dùng một repository giả cài đủ **7 method**, 6 cái trong đó viết `throw new UnsupportedOperationException()` (một vi phạm LSP nhỏ, sinh ra từ vi phạm ISP).
- Khi DOC-03 đổi `exportTo(Path)` thành `exportTo(Path, Format)`, **mọi** repository giả trong mọi test đều phải sửa, kể cả test của `ShowSeatMap` không hề export gì.
- Đọc constructor `ShowSeatMap(EventRepository events)`, bạn không biết nó **chỉ đọc** hay **có ghi, có xóa**. Phụ thuộc thật bị che mất.

### 6.2. Định nghĩa chính xác

> **Không nên bắt client phụ thuộc vào những method mà nó không dùng.**

"Client" là **code gọi** interface. ISP nhìn interface **từ phía người dùng nó**, không phải từ phía người cài đặt.

### 6.3. Refactor

Tách theo nhu cầu của client. Một class vẫn có thể cài nhiều interface:

```java
interface EventRepository {
  Optional<Event> findById(EventId id);

  List<Event> findAll();

  void save(Event event);
}

interface EventSearch {
  List<Event> findByNamePrefix(String prefix);
}

interface EventArchive {
  void exportTo(Path file);

  List<Event> importFrom(Path file);
}

/** Một class cài cả hai interface; mỗi use case chỉ thấy phần nó cần. */
final class InMemoryEventRepository implements EventRepository, EventSearch {
  // ...
}
```

Giờ `ShowSeatMap(EventRepository events)` nói rõ nó cần gì, và đổi `EventArchive` không chạm tới test của nó.

### 6.4. Nói thật: ở M0 tách tới đâu?

Đừng tách trước. Ở DOM-05, các use case `HoldSeats`, `ConfirmBooking`, `ShowSeatMap` đều cần `findById` và hầu hết cần `save`. Một `EventRepository` với 2–3 method là **vừa**. Tách nó thành `EventReader` + `EventWriter` ngay bây giờ chỉ thêm tên mà không giảm được thay đổi nào.

**Tín hiệu nên tách:** có client dùng **một phần rất nhỏ** của interface, hoặc các method thay đổi vì **những lý do khác nhau** (tìm kiếm theo tiền tố đổi theo SEAT-06, export đổi theo DOC-03). Khi đó ISP chỉ là SRP nhìn từ phía interface.

---

## 7. D — Dependency Inversion Principle (DIP)

### 7.1. Vi phạm và nỗi đau

```java
package io.tickethub.application;

import io.tickethub.infrastructure.JsonFileEventStore; // ❌ nghiệp vụ import chi tiết kỹ thuật

final class HoldSeats {
  private final JsonFileEventStore store = new JsonFileEventStore(Path.of("data.json"));
  // ...
}
```

Mũi tên phụ thuộc lúc biên dịch:

```
application.HoldSeats ──────────► infrastructure.JsonFileEventStore ──────► Jackson, java.nio.file
  (luật quan trọng nhất)              (chi tiết dễ đổi nhất)
```

**Nỗi đau cụ thể:**

- **Test** `HoldSeats` phải có file `data.json` thật trên đĩa, phải dọn file sau mỗi test, chạy chậm, và hai test chạy song song có thể ghi đè file của nhau.
- **M3** chuyển sang PostgreSQL: bạn phải **sửa `HoldSeats`**, tức là sửa đúng chỗ chứa luật nghiệp vụ, chỉ vì đổi cách lưu.
- **Build:** module `application` kéo theo Jackson. Đổi phiên bản Jackson có thể làm vỡ biên dịch của tầng nghiệp vụ.

### 7.2. Định nghĩa chính xác

Robert C. Martin phát biểu hai vế:

> 1. Module cấp cao **không nên** phụ thuộc vào module cấp thấp. Cả hai nên phụ thuộc vào **abstraction**.
> 2. Abstraction không nên phụ thuộc vào chi tiết. Chi tiết nên phụ thuộc vào abstraction.

"Cấp cao" là phần gần **nghiệp vụ** (luật giữ ghế). "Cấp thấp" là phần gần **máy móc** (file, database, màn hình).

Điểm mấu chốt mà nhiều người bỏ qua: **abstraction thuộc về ai?** Nếu bạn đặt `interface EventStore` trong package `infrastructure` thì `application` vẫn phải import `infrastructure`. Mũi tên chưa đảo được. Interface phải **do phía nghiệp vụ định nghĩa**, theo nhu cầu của nghiệp vụ, và nằm ở phía nghiệp vụ.

### 7.3. Refactor

```
application.HoldSeats ─────► application.port.EventRepository (interface, nghiệp vụ tự định nghĩa)
                                          ▲
                                          │ implements
infrastructure.JsonFileEventRepository ───┘
```

Mũi tên từ `infrastructure` giờ **chỉ ngược lên** `application`. Đó là lý do có chữ "inversion": luồng **gọi hàm** lúc chạy vẫn đi từ `HoldSeats` xuống file JSON, nhưng mũi tên **phụ thuộc lúc biên dịch** thì ngược chiều luồng gọi.

```java
// application/port/EventRepository.java — nghiệp vụ nói nó cần gì, bằng ngôn ngữ nghiệp vụ
public interface EventRepository {
  Optional<Event> findById(EventId id);

  void save(Event event);
}

// application/HoldSeats.java — chỉ biết interface
public final class HoldSeats {
  private final EventRepository events;
  // ...
}
```

Để ý cách đặt tên: `findById`, `save`, nói theo **nghiệp vụ**. Không phải `readJsonFile`, `executeSql`. Abstraction mà mang tên công nghệ thì thật ra chưa trừu tượng gì cả.

Câu hỏi còn lại: nếu `HoldSeats` không được `new JsonFileEventRepository(...)`, thì **ai** tạo nó và đưa vào? Đó là **dependency injection**, nội dung của [G3.02](02-dependency-injection.md). DIP là **nguyên lý** (mũi tên nên chỉ về đâu), DI là **kỹ thuật** (làm sao lắp các mảnh lại).

> 💬 **Nói thật:** không phải phụ thuộc nào cũng cần đảo. `HoldSeats` phụ thuộc thẳng vào `Event`, `SeatCode`, `java.util.Set`... là hoàn toàn ổn, vì chúng **ổn định** và không có I/O. DIP dành cho ranh giới với thứ **dễ đổi hoặc chạm vào thế giới bên ngoài**: lưu trữ, thời gian, mạng, sinh số ngẫu nhiên.

---

## 8. Law of Demeter và Tell, don't ask

### 8.1. Vi phạm và nỗi đau

Giả sử `Event` có một getter trả ra sơ đồ ghế bên trong. CLI viết:

```java
for (SeatCode code : wanted) {
  event.seatMap().seat(code).hold(); // ❌ train wreck
}
```

Kiểu code này gọi là **train wreck** (đoàn tàu trật bánh): một chuỗi dấu chấm nối các toa đi xuyên vào bên trong đối tượng. Chạy cùng tình huống "B2 đã bị giữ, giờ giữ A1 và B2":

```
Lỗi: Ghế B2 không còn trống (trạng thái: HELD)
Cách 1, A1 sau lỗi: HELD
```

So với khi **bảo** `Event` làm việc:

```java
event.hold(Set.of(a1, b2)); // ✅ Event tự lo, theo luật của nó
```

```
Lỗi: Ghế B2 không còn trống (trạng thái: HELD)
Cách 2, A1 sau lỗi: AVAILABLE
```

Train wreck không chỉ "trông xấu". Nó gây ra ba nỗi đau thật:

1. **Bỏ qua luật.** `Event` là **aggregate root** ([class diagram](../../architecture/class-diagram-m0.md), quyết định 3.2): mọi thay đổi trạng thái ghế phải đi qua nó để giữ luật "tất cả hoặc không". Code ở ngoài đi tắt vào `Seat` thì luật bị bỏ qua, như kết quả trên.
2. **Dính vào cấu trúc bên trong.** CLI giờ biết `Event` có `SeatMap`, `SeatMap` có `seat(code)`. SEAT-01 đổi cách lưu ghế (mảng 2 chiều sang thứ khác) thì CLI vỡ theo.
3. **Không khóa được.** Ở CONC-02, bạn sẽ khóa theo từng `Event`. Code đi thẳng vào `Seat` sẽ đi vòng qua ổ khóa đó.

### 8.2. Định nghĩa chính xác

Law of Demeter ra đời năm 1987 trong dự án Demeter ở Đại học Northeastern. Phát biểu: một method `m` của đối tượng `O` chỉ nên gọi method của:

1. chính `O`;
2. các **tham số** của `m`;
3. các đối tượng **`m` tự tạo ra**;
4. các **trường** (thành phần trực tiếp) của `O`.

Cách nhớ: **"chỉ nói chuyện với bạn thân, đừng nói chuyện với người lạ"**. Đời thường: ra quầy trả tiền, bạn **đưa tiền cho thu ngân**. Bạn không thò tay vào ngăn kéo của thu ngân để tự lấy tiền thối.

### 8.3. Tell, don't ask

Một dạng vi phạm khó thấy hơn là **hỏi rồi tự quyết thay**:

```java
// ❌ Ask: CLI hỏi trạng thái rồi tự áp luật
if (seat.status() == SeatStatus.AVAILABLE) {
  seat.hold();
} else {
  out.println("Ghế đã có người");
}

// ✅ Tell: bảo đối tượng làm; nó tự kiểm tra và báo lỗi nghiệp vụ
try {
  event.hold(codes);
} catch (SeatNotAvailableException e) {
  out.println(e.getMessage());
}
```

Bản "ask" có hai vấn đề. Thứ nhất, luật "chỉ giữ được ghế trống" giờ **nằm ở hai nơi** (trong `Seat.hold` thật của repo đã có kiểm tra, và trong CLI). Thứ hai, ở CONC-01 bạn sẽ thấy khoảng hở giữa bước **kiểm tra** (`status() == AVAILABLE`) và bước **hành động** (`hold()`) chính là chỗ race condition chui vào: hai luồng cùng thấy "trống" rồi cùng giữ.

### 8.4. Không phải chuỗi dấu chấm nào cũng là vi phạm

| Code | Vi phạm? | Vì sao |
|---|---|---|
| `event.seatMap().seat(code).hold()` | **Có** | Đi xuyên vào cấu trúc bên trong và **sửa** nó |
| `Money.vnd(500_000).times(3).plus(fee)` | Không | Mỗi bước trả về một **value object mới**, cùng loại; không lộ cấu trúc bên trong ai |
| `codes.stream().filter(...).map(...).toList()` | Không | Fluent API: thiết kế để nối chuỗi |
| `Event.builder().name(...).rows(10).build()` | Không | Builder trả về chính nó ([G3.03](03-pattern-creational.md)) |
| `hold.customer().value()` | Thường không | Đọc dữ liệu từ một value object/record; chỉ cần cẩn thận nếu chuỗi dài và đi qua nhiều aggregate |

Quy tắc ngón tay cái: **chuỗi đi qua nhiều đối tượng có trạng thái, và đặc biệt là chuỗi kết thúc bằng một lệnh thay đổi trạng thái, mới đáng lo**.

> 💬 **Đánh đổi:** sửa Demeter bằng cách thêm method vào `Event` (`event.hold(...)`, `event.statusOf(code)`) có thể làm `Event` phình ra với nhiều method "chuyển tiếp". Đó là cái giá chấp nhận được với một aggregate root, vì làm "cửa duy nhất" chính là việc của nó. Với các đối tượng bình thường, nếu thấy mình viết quá nhiều method chuyển tiếp, có thể ranh giới class đang đặt sai.

---

## 9. DRY, KISS, YAGNI

### 9.1. DRY: lặp **tri thức**, không phải lặp ký tự

*The Pragmatic Programmer* (Hunt và Thomas) phát biểu DRY (Don't Repeat Yourself) như sau:

> **Mỗi mẩu tri thức phải có một biểu diễn duy nhất, rõ ràng, có thẩm quyền trong hệ thống.**

Từ khóa là **tri thức**, không phải "đoạn code giống nhau".

**Lặp tri thức thật, ví dụ cụ thể.** CLI muốn báo lỗi sớm nên tự kiểm tra mã ghế bằng một regex riêng, trong khi `SeatCode` đã có regex của nó:

```java
Pattern cliCheck = Pattern.compile("[A-Z][0-9]{1,2}");   // CLI tự viết
// SeatCode.FORMAT thật trong repo:       "([A-Z])([1-9][0-9]?)"
```

Hai regex **trông gần giống**, nhưng chạy thử thì:

```
A5 → CLI: hợp lệ | SeatCode.parse: OK A5
A05 → CLI: hợp lệ | SeatCode.parse: lỗi: Mã ghế 'A05' sai định dạng, ví dụ đúng: A1, B12
A0 → CLI: hợp lệ | SeatCode.parse: lỗi: Mã ghế 'A0' sai định dạng, ví dụ đúng: A1, B12
```

Hệ thống có **hai "sự thật"** về một mã ghế hợp lệ, và chúng không khớp nhau. Người dùng gõ `A0`: CLI bảo hợp lệ, domain bảo sai. Cách đúng: CLI **không tự kiểm tra**, chỉ gọi `SeatCode.parse` và in thông báo của `InvalidInputException`. Định dạng mã ghế chỉ sống ở **một** chỗ.

Các tri thức khác trong TicketHub cần có đúng một chỗ:

| Tri thức | Chỗ duy nhất |
|---|---|
| Ghế chuyển trạng thái thế nào | `Seat` (method `transition`) |
| Mã ghế hợp lệ trông thế nào | `SeatCode` |
| Lượt giữ "hết hạn" chính xác lúc nào | `Hold.isExpired(now)` ([G0.09](../gd0-nen-tang/09-heap.md)) |
| Số chữ số thập phân của tiền | `Money` (chuẩn hóa trong constructor) |

**Trùng hợp ngẫu nhiên thì đừng gộp.** Giả sử bạn có:

```java
static final int MAX_SEATS_PER_HOLD = 8;   // luật bán vé: mỗi lần giữ tối đa 8 ghế
static final int MAX_WAITLIST_PARTY = 8;   // luật hàng chờ: mỗi khách xin tối đa 8 ghế
```

Hai số đều là 8. Gộp thành một `LIMIT = 8` trông "DRY" hơn. Nhưng đây là **hai tri thức khác nhau**, chỉ tình cờ bằng nhau. Tháng sau kinh doanh đổi luật giữ ghế thành 6, và hàng chờ âm thầm đổi theo. Bạn vừa **tạo ra coupling** giữa hai thứ vốn độc lập.

**Quy tắc ba lần** (rule of three): lần đầu viết. Lần thứ hai thấy giống, ghi chú lại. Lần thứ ba mới gộp, vì lúc đó bạn đã thấy đủ để biết chúng có thật là một tri thức hay không.

### 9.2. KISS: giải pháp đơn giản nhất mà đúng

KISS (Keep It Simple, Stupid) là câu cửa miệng trong kỹ thuật, thường được gắn với kỹ sư máy bay Kelly Johnson. Trong phần mềm nó nghĩa là: **trong các giải pháp đúng, chọn cái dễ hiểu nhất**.

Ví dụ ở M0:

| Phức tạp | Đơn giản (KISS) | Vì sao đủ |
|---|---|---|
| `Repository<T, ID>` tổng quát dùng reflection cho mọi loại | `InMemoryEventRepository` với một `HashMap<EventId, Event>` | M0 chỉ có hai loại cần lưu (`Event`, `Booking`) |
| Đọc cấu hình từ file YAML | Hằng số và tùy chọn dòng lệnh | Chưa có môi trường nào khác để cấu hình |
| Event bus để báo "ghế vừa được trả" | `Event` gọi thẳng `waitlist.next()` (SEAT-07) | Một process, một luồng chính |

"Đơn giản" không có nghĩa là "ít dòng nhất". Một class 40 dòng có tên rõ ràng đơn giản hơn một dòng lambda lồng ba tầng.

### 9.3. YAGNI: đừng xây thứ chưa cần

YAGNI (You Aren't Gonna Need It) đến từ Extreme Programming: **đừng xây một tính năng chỉ vì "có thể sau này cần"**.

Vì sao? Mỗi thứ xây trước đều có giá: thời gian viết, thời gian đọc, test phải bảo trì, và thường là **đoán sai**. Đến khi thật sự cần, yêu cầu đã khác điều bạn đoán.

Trong TicketHub M0:

- ❌ Viết sẵn `PostgresEventRepository` "cho M3". M3 sẽ có Spring Data, schema thật, migration. Code viết bây giờ gần như chắc chắn bị bỏ.
- ❌ Tạo `interface SeatCodeParser` với một cài đặt duy nhất "phòng khi có định dạng mã ghế khác". `SeatCode.parse` là đủ.
- ❌ Thêm trường `discountCode` vào `Booking` "để sau làm khuyến mãi".

**Nhưng YAGNI có giới hạn.** Martin Fowler nhấn mạnh trong bài *Yagni*: nguyên lý này áp dụng cho **tính năng xây trước**, **không** áp dụng cho công sức làm code **dễ sửa hơn**. Viết test, đặt tên rõ, tách `EventRepository` ra thành interface ở ranh giới I/O: những việc này không phải "xây trước", chúng làm cho thay đổi sau này rẻ. Đó là lý do DOM-05 vẫn tách tầng dù M0 chỉ có lưu trong bộ nhớ.

> ✅ **Tự kiểm tra 9.** Cái nào là vi phạm YAGNI? (a) Tạo `interface EventRepository` ngay ở DOM-05 dù chỉ có `InMemoryEventRepository`. (b) Thêm tham số `Locale` vào mọi thông báo lỗi để "sau này dịch sang tiếng Anh". (c) Viết test cho trường hợp giữ 0 ghế.
> <details><summary>Đáp án</summary>(b) là YAGNI: chưa có yêu cầu đa ngôn ngữ, và cách làm i18n thật (M3+) có thể khác hẳn. (a) không phải: đây là ranh giới I/O, có ngay <b>hai</b> cài đặt (thật và giả trong test), và nó làm DOM-05 test được. (c) không phải: test làm code an toàn khi sửa, không phải tính năng mới.</details>

---

## 10. Khi các nguyên lý va nhau

Các nguyên lý kéo về những hướng khác nhau. Áp dụng quá mức thì tệ không kém việc bỏ qua:

| Áp quá đà | Hậu quả | Nguyên lý bị vi phạm theo |
|---|---|---|
| SRP: tách mỗi method thành một class | 50 class nhỏ, phải mở 6 file để hiểu một luồng | KISS, cohesion giảm |
| OCP: interface cho mọi class "phòng khi" | Nhảy qua lại giữa interface và cài đặt duy nhất | YAGNI |
| DRY: gộp mọi đoạn trông giống nhau | Hai tri thức độc lập bị buộc đổi cùng nhau | Coupling tăng |
| ISP: mỗi method một interface | Constructor nhận 5 interface của cùng một kho | KISS |
| Demeter: method chuyển tiếp cho mọi thứ | Class phình to với các method một dòng | Cohesion giảm |

Không có công thức. Câu hỏi luôn quay về **mục 1.3**:

> **"Thay đổi nào có khả năng xảy ra thật, và thiết kế này làm thay đổi đó rẻ hay đắt?"**

Với TicketHub, backlog đã nói trước nhiều thay đổi chắc chắn xảy ra: chính sách giá mới (DOM-04), lưu file (DOC-03), REST API và PostgreSQL (M3), khóa đa luồng (CONC-02). Đầu tư vào ranh giới cho **những** thay đổi đó là hợp lý. Đầu tư cho những thay đổi bạn chỉ tưởng tượng ra thì không.

---

## 11. Luyện tập

Viết code vào một thư mục nháp **ngoài repo** và chạy bằng `java TênFile.java` (một file chứa được nhiều class; class có `main` phải đứng đầu). Để dùng các class thật như `SeatCode`, `Money`, hãy biên dịch domain của repo ra một thư mục nháp trước:

```bash
# chạy ở thư mục gốc repo; ~/nhap là thư mục nháp của bạn
javac -encoding UTF-8 -d ~/nhap/dom $(find src/main/java/io/tickethub/domain -name "*.java")
cd ~/nhap
java -cp dom Bai2.java
```

Hàm `Prices.percentOff` dùng ở mục 4 và Bài 2:

```java
final class Prices {
  private Prices() {}

  /** Giảm {@code percent}% rồi làm tròn theo số chữ số thập phân của đơn vị tiền. */
  static Money percentOff(Money price, int percent) {
    BigDecimal factor = BigDecimal.valueOf(100 - percent);
    BigDecimal amount =
        price.amount()
            .multiply(factor)
            .divide(
                BigDecimal.valueOf(100),
                price.currency().getDefaultFractionDigits(),
                RoundingMode.HALF_UP);
    return new Money(amount, price.currency());
  }
}
```

### Bài 1 (giấy): đếm actor

Class `BookingService` có các method: `confirm`, `cancel`, `sendConfirmationEmail`, `renderPdfTicket`, `saveToDatabase`, `monthlyRevenueReport`. Liệt kê các **actor** có thể yêu cầu đổi class này, rồi đề xuất cách tách (tên class, tầng).

### Bài 2 (code): mở rộng không sửa code cũ

Chép `PricingPolicy`, `FixedZonePricing`, `EarlyBirdPricing`, `Prices` ở mục 4 và trên vào `Bai2.java`. **Không sửa** các class đó. Viết thêm `HappyHourPricing(PricingPolicy base, int percentOff, Instant from, Instant to)`: giảm giá khi `from <= at < to`. Thêm `main`:

```java
PricingPolicy fixed = new FixedZonePricing(Money.vnd(1_000_000), Money.vnd(500_000));
Instant open = Instant.parse("2027-02-01T13:00:00Z");
PricingPolicy happy = new HappyHourPricing(fixed, 50, open, open.plus(Duration.ofMinutes(15)));
SeatCode c5 = SeatCode.parse("C5");
System.out.println(happy.priceOf(c5, open.minusSeconds(1)));
System.out.println(happy.priceOf(c5, open));
System.out.println(happy.priceOf(c5, open.plus(Duration.ofMinutes(15))));
System.out.println(new EarlyBirdPricing(happy, 10, open.plusSeconds(60)).priceOf(c5, open));
```

**Kết quả mong đợi:**

```
500000 VND
250000 VND
500000 VND
225000 VND
```

Dòng cuối: hai chính sách **chồng lên nhau** (giờ vàng 50%, rồi early bird thêm 10% trên giá đã giảm) mà không class nào phải biết class kia. Tự hỏi: kinh doanh có muốn cộng dồn như vậy không? Nếu không, luật "không cộng dồn" nên nằm ở đâu?

### Bài 3 (giấy): ai vi phạm LSP?

Hợp đồng của `PricingPolicy` như mục 4.3. Cài đặt nào vi phạm?

- (a) `FreePricing`: luôn trả `Money.zero(Money.VND)`.
- (b) `UsdPricing`: trả giá bằng USD, trong khi mọi chính sách khác trả VND.
- (c) `LoggingPricing(PricingPolicy inner)`: ghi log rồi trả `inner.priceOf(...)`.
- (d) `RandomPricing`: mỗi lần gọi trả một giá ngẫu nhiên từ 400.000 đến 600.000.

### Bài 4 (code): sửa train wreck

Cho đoạn CLI sau (dùng `Event` rút gọn ở mục 3.3 và 8.1, có thêm getter `seatMap()`):

```java
int free = 0;
for (int r = 0; r < event.seatMap().rows(); r++) {
  for (int c = 1; c <= event.seatMap().cols(); c++) {
    if (event.seatMap().seat(new SeatCode((char) ('A' + r), c)).status() == SeatStatus.AVAILABLE) {
      free++;
    }
  }
}
out.println("Còn " + free + " ghế trống");
```

Viết lại theo Law of Demeter. Sau khi giữ `A1`, `A2` trên sự kiện 2 × 4, chương trình phải in `Còn 6 ghế trống`.

### Bài 5 (giấy): DRY thật hay trùng hợp?

Với mỗi cặp, trả lời "cùng một tri thức, nên gộp" hay "trùng hợp, để riêng":

- (a) TTL mặc định của lượt giữ là 600 giây, và timeout mặc định của một lệnh CLI cũng là 600 giây.
- (b) `Event.hold` và `Event.confirm` đều cần kiểm tra "lượt giữ đã hết hạn chưa".
- (c) Hai test cùng dựng một sự kiện 10 × 20 tên "Rock Night".
- (d) CLI in tiền dạng `500000 VND`, và file JSON (DOC-03) cũng lưu chuỗi `500000 VND`.

### Bài 6 (repo): kiểm tra chiều phụ thuộc

Ở thư mục gốc repo, chạy:

```bash
grep -rn "import io.tickethub.\(cli\|application\|infrastructure\)" src/main/java/io/tickethub/domain
echo "exit=$?"
```

**Kết quả mong đợi** với code hiện tại: không in dòng import nào, và `exit=1` (grep không tìm thấy gì). Giải thích vì sao đây là **kết quả tốt**, và lệnh này kiểm tra nguyên lý nào. Sau DOM-05, chạy lại lệnh này một lần nữa trước khi mở PR.

<details>
<summary>💡 Gợi ý</summary>

- **Bài 1:** nghĩ xem **ai** sẽ gọi điện cho bạn đòi sửa từng method: người bán vé, người lo email, người thiết kế vé, người vận hành database, kế toán.
- **Bài 2:** chỉ cần một `record` 5 dòng. Điều kiện "trong khoảng" là `!at.isBefore(from) && at.isBefore(to)`.
- **Bài 3:** hỏi với từng cái: `Checkout.total` ở mục 5.1 có còn đúng không?
- **Bài 4:** đếm ghế trống là việc của ai? Ai **có** dữ liệu đó?
- **Bài 5:** hỏi "nếu một bên đổi, bên kia có **bắt buộc** đổi theo không?".

</details>

<details>
<summary>🔑 Lời giải</summary>

**Bài 1.** Sáu method, năm actor:

| Method | Actor | Tách thành | Tầng |
|---|---|---|---|
| `confirm`, `cancel` | Nghiệp vụ bán vé | `Booking.cancel()`, use case `ConfirmBooking`, `CancelBooking` | domain, application |
| `sendConfirmationEmail` | Người lo thông báo | `Notifier` (port) + `EmailNotifier` | application.port, infrastructure |
| `renderPdfTicket` | Người thiết kế vé | `TicketRenderer` | cli (hoặc tầng trình bày) |
| `saveToDatabase` | Vận hành, lưu trữ | `BookingRepository` (port) + cài đặt | application.port, infrastructure |
| `monthlyRevenueReport` | Kế toán | Use case báo cáo riêng `RevenueReport` | application |

Use case `ConfirmBooking` **phối hợp** các phần: gọi `event.confirm(...)`, lưu qua `BookingRepository`, gửi qua `Notifier`. Bản thân nó không chứa chi tiết của phần nào.

**Bài 2.**

```java
/** Giảm {@code percentOff}% trong khoảng [from, to). */
record HappyHourPricing(PricingPolicy base, int percentOff, Instant from, Instant to)
    implements PricingPolicy {
  @Override
  public Money priceOf(SeatCode seat, Instant at) {
    Money price = base.priceOf(seat, at);
    boolean inWindow = !at.isBefore(from) && at.isBefore(to);
    return inWindow ? Prices.percentOff(price, percentOff) : price;
  }
}
```

Về câu hỏi cộng dồn: nếu kinh doanh nói "chỉ áp mức giảm lớn nhất", luật đó là **một chính sách mới** (`BestOfPricing(List<PricingPolicy>)` chọn giá thấp nhất), vẫn không sửa class cũ. Đừng nhét luật đó vào trong `HappyHourPricing`, vì nó không phải tri thức của "giờ vàng".

**Bài 3.**
- (a) Không vi phạm: trả `Money` hợp lệ, không ném lỗi.
- (b) **Vi phạm**, dù hợp đồng chưa viết ra điều này: `Checkout.total` cộng dồn từ `Money.zero(Money.VND)`, và `Money.plus` ném `InvalidInputException` khi khác đơn vị tiền. Bài học: hợp đồng nên ghi thêm "trả về cùng đơn vị tiền của sự kiện".
- (c) Không vi phạm: đây là kiểu bọc (decorator) giữ nguyên hợp đồng.
- (d) Về hình thức không vi phạm kiểu dữ liệu, nhưng phá một kỳ vọng ngầm: hai lần hỏi giá cùng ghế cùng thời điểm ra hai số khác nhau, nên tổng tiền lúc giữ và lúc xác nhận lệch nhau. Nếu hợp đồng cần "cùng đầu vào thì cùng kết quả" (thường là có), hãy **viết điều đó vào javadoc**.

**Bài 4.** Thêm vào `Event` một method trả lời câu hỏi, thay vì để CLI tự đếm:

```java
// trong Event
int availableCount() {
  int count = 0;
  for (int r = 0; r < rows(); r++) {
    for (int c = 1; c <= cols(); c++) {
      if (statusOf(new SeatCode((char) ('A' + r), c)) == SeatStatus.AVAILABLE) {
        count++;
      }
    }
  }
  return count;
}

// trong CLI
out.println("Còn " + event.availableCount() + " ghế trống");
```

Trong mô hình thật, `availableCount()` nằm ở `SeatMap` ([class diagram](../../architecture/class-diagram-m0.md)) và `Event` chuyển tiếp xuống. Nhờ vậy, sau này SEAT-01 đổi cách lưu ghế hay muốn đếm nhanh hơn bằng một biến đếm, CLI không phải đổi.

**Bài 5.**
- (a) **Trùng hợp.** TTL là luật bán vé, timeout là chuyện kỹ thuật của CLI. Để riêng hai hằng số.
- (b) **Cùng tri thức.** Phải gọi cùng một `Hold.isExpired(now)`. Định nghĩa ở hai chỗ thì lệch nhau ở biên (`>` hay `>=`), như phân tích ở [G0.09](../gd0-nen-tang/09-heap.md).
- (c) **Thường là trùng hợp**, nhưng nếu nhiều test cần "một sự kiện hợp lệ bất kỳ" thì gom vào một hàm dựng dữ liệu test (test data builder, [G3.03](03-pattern-creational.md)). Mỗi test chỉ ghi ra phần **nó quan tâm**.
- (d) **Trùng hợp.** Định dạng hiển thị cho người đọc và định dạng lưu trữ cho máy là hai tri thức khác nhau. File JSON nên lưu `{"amount": "500000", "currency": "VND"}` để không phụ thuộc vào cách CLI in.

**Bài 6.** `exit=1` nghĩa là grep **không tìm thấy** dòng import nào từ `cli`, `application`, `infrastructure` trong `domain`. Đây là kiểm tra **DIP** và quy tắc phụ thuộc `cli → application → domain` trong backlog: domain không được biết gì về các tầng ngoài. Ở mục 12 có phiên bản tự động của kiểm tra này dưới dạng unit test.

</details>

---

## 12. Áp dụng vào TicketHub: DOM-05

Nhắc lại acceptance criteria của [DOM-05](../../TicketHub-M0-Backlog.md#dom-05--tách-domain-khỏi-cli--p0--3-sp):

- Code chia ít nhất 3 lớp: `domain` (không import gì từ CLI hay I/O), `application` (use case), `cli` (đọc lệnh, in kết quả).
- Có thể test toàn bộ use case mà không cần chạy CLI.
- Ghi lại ở ADR-0002: lý do tách lớp.

Bài này lo phần **"tách thế nào và vì sao"**. Phần **"lắp lại thế nào"** (constructor injection, `Clock`, composition root trong `TicketHubApp`) ở [G3.02](02-dependency-injection.md). Phần kiến trúc tổng thể ở [G3.07](07-kien-truc-phan-tang.md). Dưới đây là các quyết định thiết kế, mỗi quyết định có phương án thay thế. Bạn tự code; lời giải tham khảo ở cuối.

### 12.1. Quyết định 1: chia package theo tầng, phụ thuộc một chiều

Repo đã có sẵn khung: `domain`, `application`, `application.port`, `infrastructure`, `cli`, mỗi package có `package-info.java` ghi quy tắc. Quy tắc phụ thuộc:

```
cli ──► application ──► domain
             │
             ▼
     application.port ◄── infrastructure
```

| Phương án | Ưu | Nhược | Kết luận |
|---|---|---|---|
| **Theo tầng** (`domain/`, `application/`...) | Khớp backlog và class diagram; dễ kiểm tra chiều phụ thuộc | Một tính năng trải ra nhiều package | **Chọn cho M0** |
| Theo tính năng (`event/`, `booking/`, mỗi cái có tầng con) | Một tính năng nằm gọn một chỗ | Với app nhỏ thì nhiều thư mục lồng nhau; khó dạy tách tầng | Cân nhắc lại khi app lớn (M2, modular monolith) |
| Không chia | Nhanh lúc đầu | Mục 1 | Loại |

### 12.2. Quyết định 2: mỗi use case một class

`HoldSeats`, `ConfirmBooking`, `CancelBooking`, `ShowSeatMap`... mỗi cái một class nhỏ, thay vì một `BookingService` lớn.

- **Vì sao (SRP, ISP):** mỗi use case có một lý do để đổi và nhận đúng những phụ thuộc nó cần. Đọc constructor là biết nó đụng vào gì.
- **Phương án thay thế:** một `TicketService` chứa mọi thao tác. Ít file hơn, nhưng constructor sẽ nhận mọi phụ thuộc của mọi use case, và test một thao tác phải dựng đủ tất cả.
- **Giá phải trả:** nhiều file hơn. Với 6–8 use case ở M0, đó là cái giá nhỏ.

### 12.3. Quyết định 3: port nhỏ vừa đủ

`application.port.EventRepository` chỉ có những gì use case M0 cần (gợi ý: `findById`, `save`, và `findAll` cho lệnh liệt kê sự kiện). Không thêm `delete`, `exportTo` cho tới khi có story cần (ISP, YAGNI). Tên method nói theo nghiệp vụ, không mang tên công nghệ (DIP).

Port thứ hai là **thời gian**: dùng `java.time.Clock` có sẵn của JDK hay tự định nghĩa interface? Đây là quyết định của [G3.02](02-dependency-injection.md).

### 12.4. Quyết định 4: `Event` là cửa duy nhất, kể cả khi CLI chỉ muốn **đọc**

Lệnh `seat map` (SEAT-02) cần đọc trạng thái mọi ghế. Nếu `Event` trả ra `SeatMap` hoặc `Seat` thật, CLI **có thể** gọi `seat.hold()` và đi vòng qua luật (mục 8). Các lựa chọn:

| Phương án | Ưu | Nhược |
|---|---|---|
| `event.statusOf(SeatCode)` + `rows()`, `cols()` | Đơn giản, không lộ đối tượng có thể sửa | CLI gọi nhiều lần (không sao ở M0) |
| `event.snapshot()` trả một record bất biến, ví dụ `SeatMapView(int rows, int cols, List<SeatStatus>)` | Một lần gọi; an toàn cho cả CONC (bản chụp không đổi khi luồng khác giữ ghế) | Thêm một kiểu dữ liệu |
| Trả `Seat` thật | Không phải viết gì thêm | Mở cửa sau cho mọi thay đổi trạng thái; **loại** |

Gợi ý: bắt đầu bằng cách thứ nhất. Chuyển sang bản chụp khi làm CONC-02.

### 12.5. Quyết định 5: mỗi luật một chỗ

- Định dạng mã ghế: chỉ trong `SeatCode.parse`. CLI **không** tự kiểm tra (mục 9.1).
- Chuyển trạng thái ghế: chỉ trong `Seat`. Use case **không** tự `if (status == ...)`.
- "Tất cả hoặc không": trong `Event.hold`, không trong use case hay CLI.
- CLI chỉ làm ba việc: đọc tham số, gọi use case, in kết quả hoặc in `DomainException.getMessage()`.

### 12.6. Quyết định 6: những thứ **không** làm ở DOM-05

| Không làm | Vì sao |
|---|---|
| Lưu file JSON | DOC-03 (P1), sprint sau |
| Interface cho `Event`, `Seat`, `SeatCode` | Domain không có ranh giới I/O; chỉ có một cài đặt; không cần giả trong test |
| `Repository<T, ID>` tổng quát | Chỉ có `Event` và `Booking`; KISS |
| Framework DI | M0 lắp tay để hiểu bản chất ([G3.02](02-dependency-injection.md)) |

### 12.7. Test cần viết

| # | Loại | Kiểm tra |
|---|---|---|
| 1 | Unit, domain | `Event.hold` với một ghế không trống: ném `SeatNotAvailableException`, **mọi** ghế khác trong yêu cầu vẫn `AVAILABLE` |
| 2 | Unit, application | Use case giữ ghế chạy với repository giả trong bộ nhớ, **không** tạo `CommandLine` nào |
| 3 | Unit, application | Use case với mã sự kiện không tồn tại: ném lỗi nghiệp vụ (`EventNotFoundException` theo glossary) |
| 4 | Unit, cli | Lệnh CLI in đúng thông báo khi use case ném `DomainException` (dùng use case thật với repository giả, hoặc một bản giả của use case) |
| 5 | Kiến trúc | `domain` không import `application`, `infrastructure`, `cli`; `application` không import `infrastructure`, `cli` |

Test số 5 biến quy tắc ở mục 12.1 thành thứ **CI kiểm tra mỗi lần push**, thay vì nhờ trí nhớ của bạn. Có thư viện chuyên cho việc này (ArchUnit), nhưng ở M0 một test tự viết đọc dòng `import` là đủ (KISS).

### 12.8. Ghi chú cho ADR-0002

ADR-0002 nên trả lời được (dùng mẫu `docs/adr/0000-template.md`, xem [G3.10](10-adr-design-doc.md)):

- **Bối cảnh:** các thay đổi đã biết trước trong backlog (DOM-04, DOC-03, M3 REST + PostgreSQL, CONC-02) và chi phí nếu luật nghiệp vụ nằm trong CLI (mục 1.2).
- **Quyết định:** 4 package theo tầng, quy tắc phụ thuộc một chiều, port ở `application.port`.
- **Phương án đã cân nhắc:** không tách; chia theo tính năng (bảng 12.1).
- **Hệ quả:** nhiều file hơn; mỗi use case test được không cần CLI; domain dùng lại nguyên vẹn ở M3; có test kiến trúc giữ quy tắc.

### 12.9. Lời giải tham khảo: test kiến trúc

Chỉ mở khi đã tự viết xong, để so sánh.

<details>
<summary>🔑 <code>LayerDependencyTest</code> (đã chạy xanh trên repo hiện tại, và đỏ khi thử thêm một import sai vào <code>Money.java</code>)</summary>

```java
package io.tickethub;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Kiểm tra chiều phụ thuộc giữa các tầng bằng cách đọc các dòng import trong mã nguồn. */
class LayerDependencyTest {

  private static final Path MAIN = Path.of("src/main/java/io/tickethub");

  @Test
  void domainDoesNotImportOtherLayers() {
    assertThat(importsIn("domain"))
        .noneMatch(line -> line.startsWith("import io.tickethub.application"))
        .noneMatch(line -> line.startsWith("import io.tickethub.infrastructure"))
        .noneMatch(line -> line.startsWith("import io.tickethub.cli"));
  }

  @Test
  void applicationDoesNotImportCliOrInfrastructure() {
    assertThat(importsIn("application"))
        .noneMatch(line -> line.startsWith("import io.tickethub.infrastructure"))
        .noneMatch(line -> line.startsWith("import io.tickethub.cli"));
  }

  private static List<String> importsIn(String layer) {
    try (Stream<Path> files = Files.walk(MAIN.resolve(layer))) {
      return files
          .filter(path -> path.toString().endsWith(".java"))
          .flatMap(LayerDependencyTest::readLines)
          .map(String::strip)
          .filter(line -> line.startsWith("import "))
          .toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static Stream<String> readLines(Path file) {
    try {
      return Files.readAllLines(file).stream();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
```

Giới hạn cần biết: test này chỉ nhìn dòng `import`. Code viết tên đầy đủ (`io.tickethub.cli.Foo x = ...`) mà không import sẽ lọt qua. ArchUnit kiểm tra trên bytecode nên không bị lỗ hổng này. Với M0, ghi giới hạn này vào PR là đủ.

</details>

---

## 13. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Hiểu SRP là "mỗi class một method" | SRP nói về **lý do thay đổi** (actor), không về số method | Tách khi hai phần đổi vì hai lý do khác nhau |
| Class `Manager`, `Helper`, `Utils` làm đủ thứ | Cohesion thấp; mọi thay đổi đổ về một chỗ | Đặt mỗi hàm về đúng class sở hữu dữ liệu nó dùng |
| `switch` theo tên loại rải ở nhiều nơi, có `default -> throw` | Thêm loại mới phải sửa nhiều chỗ, quên thì lỗi lúc chạy | Interface + đa hình; hoặc sealed + switch không có `default` để compiler kiểm tra |
| Kiểu con ném `UnsupportedOperationException` hoặc thêm điều kiện đầu vào | Phá hợp đồng của cha, làm vỡ code không liên quan (LSP) | Đưa luật về đúng chỗ, hoặc viết ngoại lệ vào hợp đồng |
| Interface đặt trong `infrastructure` | `application` vẫn phải import `infrastructure`; mũi tên chưa đảo | Port nằm ở `application.port`, do nghiệp vụ định nghĩa |
| Interface cho mọi class "cho chuẩn" | YAGNI; nhảy file vô ích | Chỉ ở ranh giới I/O hoặc khi có từ hai cài đặt |
| `event.seatMap().seat(code).hold()` | Bỏ qua aggregate root, lộ cấu trúc bên trong (Demeter) | `event.hold(codes)` |
| Kiểm tra `status()` rồi mới gọi `hold()` từ bên ngoài | Luật nằm hai nơi; khoảng hở cho race condition | Tell, don't ask: gọi luôn, bắt lỗi nghiệp vụ |
| Gộp hai hằng số bằng nhau thành một | Trùng hợp, không phải cùng tri thức; tạo coupling giả | Gộp khi đổi một bên **bắt buộc** đổi bên kia |
| Viết sẵn code "cho M3" | Đoán sai yêu cầu, phải bảo trì code không ai dùng | Làm đủ acceptance criteria; ghi ý tưởng vào backlog |

---

## 14. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Giải thích SRP. "Một class chỉ làm một việc" có đúng không?</summary>

Chưa chính xác, vì "một việc" có thể to nhỏ tùy ý. Phát biểu đúng hơn (Robert C. Martin): một module chỉ nên chịu trách nhiệm trước **một actor**, tức chỉ có một nhóm người có thể yêu cầu nó thay đổi. Ví dụ: class vừa tính tiền vừa in hóa đơn có hai actor (kế toán và người thiết kế hóa đơn). Yêu cầu của người này có thể làm hỏng thứ người kia cần. Nên trả lời kèm một ví dụ từ dự án của mình và nói thêm về mặt trái: tách quá nhỏ làm giảm cohesion.

</details>

<details>
<summary><b>Q2.</b> Dependency Inversion khác Dependency Injection thế nào?</summary>

DIP là **nguyên lý** về chiều mũi tên phụ thuộc lúc biên dịch: nghiệp vụ không phụ thuộc chi tiết; cả hai phụ thuộc vào abstraction, và abstraction thuộc về phía nghiệp vụ. DI là **kỹ thuật** đưa phụ thuộc vào đối tượng từ bên ngoài (thường qua constructor). Có thể dùng DI mà không có DIP (inject thẳng một class cụ thể), và DI là cách phổ biến nhất để hiện thực DIP. Chi tiết ở [G3.02](02-dependency-injection.md).

</details>

<details>
<summary><b>Q3.</b> Cho ví dụ vi phạm LSP ngoài Square/Rectangle.</summary>

Một cài đặt của interface ném exception hoặc đòi điều kiện mà interface không nói tới. Ví dụ trong project: `PricingPolicy` hứa trả giá cho mọi ghế hợp lệ, nhưng `VipOnlyPricing` ném lỗi với ghế hàng C, làm vỡ hàm tính tổng tiền vốn đúng. Ví dụ trong JDK: `List.of(...)` trả về `List` nhưng `add` ném `UnsupportedOperationException`; JDK chấp nhận điều này bằng cách ghi "optional operation" vào hợp đồng. Bài học: LSP phụ thuộc vào hợp đồng được viết ra.

</details>

<details>
<summary><b>Q4.</b> Law of Demeter là gì? <code>list.stream().map(...).filter(...).toList()</code> có vi phạm không?</summary>

Một method chỉ nên gọi method của chính đối tượng, tham số, đối tượng nó tự tạo và các trường của nó, không đi xuyên qua đối tượng khác để thao tác với "người lạ". Chuỗi stream **không** vi phạm: đó là fluent API được thiết kế để nối chuỗi, không lộ cấu trúc bên trong của ai. Vi phạm thật là kiểu `order.customer().wallet().debit(x)`: code biết cấu trúc bên trong của `Order` và `Customer`, và đi vòng qua luật của chúng. Sửa bằng Tell, don't ask: `order.pay(x)`.

</details>

<details>
<summary><b>Q5.</b> DRY có bao giờ sai không?</summary>

Có, khi gộp hai đoạn code **trông giống nhau nhưng mang hai tri thức khác nhau**. Gộp lại tạo coupling giả: đổi luật này kéo theo luật kia. DRY nói về tri thức ("mỗi mẩu tri thức một biểu diễn duy nhất"), không nói về ký tự. Kinh nghiệm thực tế: đợi tới lần lặp thứ ba (rule of three), và hỏi "nếu bên này đổi, bên kia có bắt buộc đổi theo không?".

</details>

<details>
<summary><b>Q6.</b> Bạn review một PR tạo interface cho mọi class "cho đúng SOLID". Bạn nói gì?</summary>

Hỏi lại: mỗi interface giúp thay đổi nào rẻ hơn? Interface có giá trị ở ranh giới với thứ dễ đổi hoặc có I/O (lưu trữ, thời gian, mạng), hoặc khi đã có từ hai cài đặt (kể cả bản giả trong test). Interface cho value object hay entity domain chỉ có một cài đặt là YAGNI: thêm file, thêm bước nhảy khi đọc code, không giảm thay đổi nào. Đề xuất giữ interface ở các port, bỏ phần còn lại; khi nào cần thì "Extract Interface" bằng IDE chỉ mất vài giây.

</details>

---

## 15. Ôn tập

### 15.1. Tóm tắt (đọc lại sau 1 ngày)

- Chi phí phần mềm chủ yếu nằm ở **thay đổi**. Nguyên lý thiết kế giúp thay đổi rẻ hơn.
- Hai thước đo gốc: **cohesion cao** (cái gì đổi cùng nhau thì ở cùng nhau), **coupling thấp** (đổi chỗ này không kéo theo chỗ khác).
- **SRP:** một actor, một lý do thay đổi. **OCP:** thêm hành vi bằng code mới; chọn trục mở có chủ đích. **LSP:** kiểu con giữ đúng hợp đồng của cha. **ISP:** interface theo nhu cầu client. **DIP:** nghiệp vụ định nghĩa abstraction, chi tiết phụ thuộc vào nó.
- **Law of Demeter:** chỉ nói chuyện với bạn thân; **Tell, don't ask**. Fluent API và value object không phải vi phạm.
- **DRY** là về tri thức, không về ký tự. **KISS:** chọn giải pháp đúng dễ hiểu nhất. **YAGNI:** không xây tính năng trước, nhưng vẫn đầu tư cho khả năng sửa (test, ranh giới).
- DOM-05: 4 package theo tầng, phụ thuộc một chiều, mỗi use case một class, `Event` là cửa duy nhất, test kiến trúc canh quy tắc.

### 15.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Coupling đo bằng câu hỏi nào? | Đổi A thì có phải đổi B không? |
| SRP theo Clean Architecture? | Một module chịu trách nhiệm trước một actor |
| OCP "đóng" với mọi thay đổi không? | Không; chọn trục thay đổi có khả năng xảy ra |
| Thêm loại mới dễ với cách nào, thêm thao tác mới dễ với cách nào? | Interface + đa hình; sealed + switch |
| Ba cách kiểu con phá LSP? | Đòi thêm ở đầu vào, hứa ít hơn ở đầu ra, ném exception mới |
| Interface `EventRepository` đặt ở đâu? Vì sao? | `application.port`; để mũi tên từ infrastructure chỉ vào nghiệp vụ (DIP) |
| Train wreck nguy hiểm nhất khi nào? | Khi chuỗi đi qua đối tượng có trạng thái và kết thúc bằng lệnh thay đổi trạng thái |
| DRY sai khi nào? | Gộp hai tri thức khác nhau chỉ vì trông giống nhau |
| YAGNI không áp dụng cho gì? | Công sức làm code dễ sửa: test, tên rõ, ranh giới I/O |

### 15.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, hãy giải thích cho một người không học lập trình: **"Vì sao để đổi giá vé, lập trình viên không nên phải mở đoạn code giữ ghế?"** Nếu bạn dùng được ví dụ căn bếp nhà hàng và nói được "mỗi khu một lý do thay đổi, các khu nói chuyện qua quầy chuyền món", là bạn đã hiểu cohesion, coupling và SRP.

### 15.4. Luyện thêm

- Mở một project mã nguồn mở Java bạn hay dùng, tìm một class tên kết thúc bằng `Utils` hoặc `Manager`. Liệt kê các actor của nó.
- Đọc lại code của chính bạn ở Sprint 1 (`Seat`, `Money`, `SeatCode`): chúng có vi phạm nguyên lý nào trong bài không? (Gợi ý: `Seat` đang làm tốt "Tell, don't ask" ở đâu?)
- Refactoring Kata "Gilded Rose" (có bản Java trên GitHub, repo `emilybache/GildedRose-Refactoring-Kata`): bài tập kinh điển về `if/else` theo loại và OCP.

## Đọc thêm

- Robert C. Martin, *Clean Architecture*, phần III "Design Principles" (các chương về SRP, OCP, LSP, ISP, DIP).
- Andrew Hunt và David Thomas, *The Pragmatic Programmer* (bản 20 năm): mục "DRY: The Evils of Duplication" và "Decoupling" (có phần về train wreck và Law of Demeter).
- Kent Beck, *Tidy First?*: phần cuối về coupling, cohesion và chi phí thay đổi.
- Barbara Liskov và Jeannette Wing, "A Behavioral Notion of Subtyping" (1994): định nghĩa gốc của LSP.
- Martin Fowler, bliki: "Yagni" và "TellDontAsk" (martinfowler.com).
- Joshua Bloch, *Effective Java* (bản 3): các mục về "favor composition over inheritance" và "design and document for inheritance".
