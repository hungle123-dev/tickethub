# G1.08 — Clean code

| | |
|---|---|
| **Mức** | 🟢 Cần ngay |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1–1,5 giờ |
| **Cần biết trước** | [G0.01 Java hiện đại](../gd0-nen-tang/01-java-hien-dai.md) (record, sealed, switch) · [G0.03 Value object, entity](../gd0-nen-tang/03-value-object-entity.md) · [G1.07 IDE và debugger](07-ide-debugger.md) |
| **Dùng cho** | **DOM-05** tách domain khỏi CLI (chính) · mọi PR · [G1.09 Refactoring](09-refactoring.md) · [G1.10 Code review](10-code-review.md) |
| **Roadmap** | GĐ1 — Clean code |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Giải thích vì sao code "chạy được" vẫn có thể đắt, bằng **chi phí đọc và sửa**, không bằng khẩu hiệu.
2. **Đặt tên** theo ngôn ngữ chung của TicketHub (glossary), và sửa được tên xấu trong code có sẵn.
3. **Tách** một hàm làm nhiều việc thành các hàm nhỏ, mỗi hàm một mức trừu tượng; dùng guard clause thay cho `if` lồng nhau.
4. **Phát hiện tác dụng phụ ẩn** (query lén thay đổi trạng thái, sửa danh sách của người gọi) và sửa chúng.
5. Viết **comment nói "vì sao"**, và nhận ra comment thừa, comment nói dối, code bị comment.
6. **Xử lý lỗi** đúng cách: phân biệt lỗi nghiệp vụ và lỗi lập trình, không nuốt lỗi, dịch exception, giữ trạng thái nguyên vẹn khi lỗi; chọn giữa exception, `Optional` và kiểu kết quả `sealed`.
7. Đọc code TicketHub thật và **chỉ ra những gì nó đã làm tốt**; biết Checkstyle bắt được gì và **không** bắt được gì.

## Bản đồ bài học

```
 1. Bài toán: lệnh "seat hold" 25 dòng ──► 2. Đặt tên ──► 3. Hàm nhỏ, một việc
                                                              │
     6. Xử lý lỗi ◄── 5. Comment ◄── 4. Tác dụng phụ ◄────────┘
          │
          ▼
 7. Công cụ tự động (Spotless, Checkstyle) ──► 8. Đừng quá tay ──► 9. Đọc code thật
                                                                       │
        13. Ôn tập ◄── 12. Phỏng vấn ◄── 11. Sai lầm ◄── 10. Luyện tập + Áp dụng DOM-05
```

---

## 1. Bài toán: lệnh `seat hold` chạy được, vậy có sao không?

### 1.1. Tình huống

Bạn cần lệnh `seat hold e1 B5 B6`: giữ các ghế cho một sự kiện. Bản đầu tiên viết nhanh trong một method, chạy thử thấy đúng:

```java
void run(String[] args) {
  if (args.length < 2) {
    System.out.println("Thiếu tham số");
    return;
  }
  List<SeatCode> codes = new ArrayList<>();
  for (int i = 1; i < args.length; i++) {
    String t = args[i].trim().toUpperCase();
    if (t.length() < 2 || t.charAt(0) < 'A' || t.charAt(0) > 'Z') {
      System.out.println("Mã ghế sai: " + args[i]);
      return;
    }
    codes.add(new SeatCode(t.charAt(0), Integer.parseInt(t.substring(1))));
  }
  for (SeatCode c : codes) {
    if (map.seat(c).status() != SeatStatus.AVAILABLE) {
      System.out.println("Ghế " + c + " không còn trống");
      return;
    }
  }
  for (SeatCode c : codes) {
    map.seat(c).hold();
  }
  System.out.println("Đã giữ " + codes.size() + " ghế: " + codes);
}
```

Chạy với `e1 B5 b6` thì in `Đã giữ 2 ghế: [B5, B6]`. Với `e1 B7 B` thì in `Mã ghế sai: B`. Có vẻ ổn.

### 1.2. "Chạy được" che giấu điều gì?

Mình đã chạy thử đoạn trên với `e1 Bx`. Kết quả: `NumberFormatException: For input string: "X"` **lọt ra ngoài**, làm sập lệnh. Nhìn lại code: kiểm tra định dạng chỉ xem ký tự đầu, phần số thì để `Integer.parseInt` tự lo. Lỗi này nằm ở đó từ đầu, nhưng bạn không thấy vì:

| Vấn đề | Hậu quả |
|---|---|
| Một method làm **bốn việc**: đọc tham số, kiểm tra định dạng, kiểm tra ghế trống, giữ ghế và in kết quả | Muốn hiểu bất kỳ việc nào cũng phải đọc cả 25 dòng |
| **Tự viết lại** việc đọc mã ghế, trong khi `SeatCode.parse` đã có sẵn và làm kỹ hơn (regex, giới hạn 1–99, thông điệp có ví dụ) | Hai luật khác nhau cho cùng một khái niệm. Sửa một chỗ, chỗ kia vẫn sai |
| Tên `t`, `c` | Đọc tới dòng 15 vẫn phải nhớ `t` là gì |
| Báo lỗi bằng `println` rồi `return` | Test không phân biệt được "thành công" và "thất bại", phải đọc chữ in ra. Lỗi không đi qua cơ chế chung (`DomainException`) |
| Kiểm tra ghế trống, giữ ghế (luật nghiệp vụ) nằm trong lệnh CLI | Ngược với quy tắc phụ thuộc `cli → application → domain` của TicketHub. Luật "tất cả hoặc không" phải nằm trong domain |

### 1.3. Vì sao đáng bận tâm: chi phí đọc

Robert C. Martin (*Clean Code*, chương 1) ước tính thời gian **đọc** code so với thời gian **viết** nó là trên 10 lần: muốn viết dòng mới, bạn phải đọc code cũ để biết đặt nó vào đâu. Bạn của ba tháng sau, hay người review PR, sẽ đọc đoạn trên mà không có bạn ngồi bên giải thích.

**Ví dụ đời thường:** hai cái tủ hồ sơ cùng chứa đủ giấy tờ. Tủ thứ nhất có nhãn từng ngăn, mỗi ngăn một loại. Tủ thứ hai nhét chung, "mình biết cái gì nằm đâu". Cả hai đều "chạy được". Nhưng khi người khác cần tìm hợp đồng tháng 3, hay chính bạn sau một năm, tủ thứ hai tốn gấp mười lần thời gian, và hay lấy nhầm.

**Định nghĩa dùng trong bài:** code sạch là code mà **người khác đọc là hiểu đúng, cần sửa thì dám sửa**. Ba thước đo thực tế:

1. Mất bao lâu để một người mới hiểu method này làm gì?
2. Khi luật nghiệp vụ đổi (ví dụ mã ghế cho phép 3 chữ số), phải sửa **bao nhiêu chỗ**?
3. Viết test cho nó có dễ không?

Bản ở 1.1 trượt cả ba. Phần 3.5 viết lại nó.

> 💬 **Nói thật:** clean code có giá. Đặt tên tốt, tách hàm, viết test tốn thời gian **hôm nay** để tiết kiệm thời gian **về sau**. Với một script chạy một lần rồi xóa, có thể không đáng. Với TicketHub, thứ sẽ được đọc, sửa và dùng lại nguyên vẹn ở M3, thì đáng.

---

## 2. Đặt tên

### 2.1. Tên tốt trả lời câu hỏi mà không cần đọc thân hàm

So sánh hai phiên bản cùng một việc (cả hai đã chạy thật, cùng ra 30 trên sơ đồ 3 × 10):

```java
// Trước
int cnt() {
  int c = 0;
  for (Seat[] r : seats) {
    for (Seat s : r) {
      if (s.status() == SeatStatus.AVAILABLE) {
        c++;
      }
    }
  }
  return c;
}

// Sau
int availableCount() {
  int available = 0;
  for (Seat[] row : seats) {
    for (Seat seat : row) {
      if (seat.isAvailable()) {
        available++;
      }
    }
  }
  return available;
}
```

Ở nơi gọi, `map.cnt()` bắt người đọc mở thân hàm ra: đếm cái gì? `map.availableCount()` thì không cần. Đây cũng là tên có trong [class diagram M0](../../architecture/class-diagram-m0.md) (`SeatMap.availableCount()`).

### 2.2. Các luật đặt tên, có ví dụ TicketHub

| Luật | ❌ | ✅ | Vì sao |
|---|---|---|---|
| Nói rõ **ý nghĩa và đơn vị** | `int t;` | `Duration holdTtl;` | `t` là gì, giây hay phút? Dùng kiểu `Duration` thì đơn vị nằm trong kiểu |
| Dùng **đúng từ trong glossary** | `reserve()`, `Order`, `user` | `hold()`, `Booking`, `customer` | Glossary mục 5 liệt kê "từ cần tránh": một khái niệm, một từ |
| Không **nói dối** | `List<Seat> seatSet` | `List<Seat> seats` | Tên nói "set" mà kiểu là list: người đọc sẽ tin có loại trùng |
| **Một khái niệm, một từ** | `getEvent`, `fetchHold`, `retrieveBooking` | `findEvent`, `findHold`, `findBooking` | Ba động từ khác nhau làm người đọc tự hỏi chúng có khác nhau không |
| Boolean đọc như **câu hỏi** | `boolean flag`, `available` | `isAvailable()`, `isSoldOut()` | `if (seat.isAvailable())` đọc như tiếng người |
| Method là **động từ**, class là **danh từ** | `seatMapping()`, `class HoldSeat...Manager` | `expireHolds(now)`, `SeatMap` | Method làm việc, class là thứ tồn tại |
| Tránh từ rỗng nghĩa | `SeatManager`, `BookingHelper`, `EventData`, `HoldInfo` | `SeatMap`, `Booking`, `Event`, `Hold` | "Manager", "Helper", "Data", "Info" không thêm thông tin, thường là dấu hiệu class làm quá nhiều việc |
| Hằng số **tìm được** | `if (number > 99)` | `if (number > MAX_NUMBER)` | Tìm "99" trong project ra hàng trăm chỗ; tìm `MAX_NUMBER` ra đúng chỗ |
| Độ dài tỉ lệ với **phạm vi** | Trường của class tên `r` | Biến vòng lặp 3 dòng tên `r` thì được | Phạm vi càng rộng, người đọc càng xa nơi khai báo, tên càng phải đầy đủ |

### 2.3. Code thật của TicketHub đã làm tốt chỗ nào?

Mở `src/main/java/io/tickethub/domain/`:

- `SeatCode.parse(String text)`: động từ `parse` nói rõ là đọc từ chuỗi người dùng nhập, có thể thất bại.
- `SeatCode.MAX_NUMBER`, `FIRST_ROW`, `LAST_ROW`: không có số 99 hay ký tự `'Z'` nào trôi nổi trong code.
- `Money.plus(...)`, `Money.times(...)`: không dùng `add`. Với một số người, `add` gợi ý "thêm vào chính nó" (như `List.add`). `plus` trả về **giá trị mới**, đúng với `Money` là value object bất biến (thư viện `java.time` cũng dùng `plus` vì lý do này).
- `Seat.isAvailable()`, `Money.isZero()`: boolean dạng câu hỏi.
- `requireSameCurrency(other)`: tên nói rõ điều kiện **phải** đúng, đọc ở nơi gọi là hiểu.
- Tên lỗi `SeatNotAvailableException`, `InvalidSeatTransitionException` khớp **đúng** bảng lỗi trong glossary mục 4.

> ✅ **Tự kiểm tra 2:** Đặt lại tên: (a) `List<Event> l = repo.get(d);` (lấy các sự kiện diễn ra vào ngày `d`); (b) `boolean check(Hold h, Instant n)` (trả `true` nếu lượt giữ đã quá hạn tại thời điểm `n`); (c) `class SeatHelper` chứa các method in sơ đồ ghế ra màn hình.
> <details><summary>Đáp án</summary>(a) <code>List&lt;Event&gt; eventsOnDate = eventRepository.findByDate(date);</code> (b) Đây là luật của chính lượt giữ, nên nên là method của <code>Hold</code>: <code>hold.isExpired(now)</code>. Bài <a href="../gd0-nen-tang/09-heap.md">G0.09</a> mục 11.3 dùng đúng tên này. (c) <code>SeatMapPrinter</code> hoặc <code>SeatMapView</code>: nói rõ nó làm gì; đặt trong package <code>cli</code> vì in ra màn hình là việc của tầng CLI.</details>

---

## 3. Hàm nhỏ, làm một việc

### 3.1. "Một việc" là gì?

Câu hỏi khó ở đây là: thế nào là **một** việc? Một cách thử hữu ích: **mô tả method bằng một câu "để ... thì ..."**. Nếu câu cần chữ "và" nối các bước ở **cùng mức chi tiết**, method đang làm nhiều việc.

- "Để giữ ghế từ dòng lệnh, **đọc** yêu cầu, **giữ** các ghế, **in** kết quả." Ba bước, nhưng cả ba ở cùng mức cao, và mỗi bước là một lời gọi. Đây là **một** việc: điều phối.
- "Để giữ ghế, **cắt khoảng trắng và đổi chữ hoa**, **kiểm tra ký tự đầu là chữ**, **đổi phần sau sang số**, ... **và** in ra." Trộn mức cao (giữ ghế) với mức rất thấp (ký tự đầu là chữ). Đây là **nhiều** việc.

### 3.2. Một mức trừu tượng mỗi hàm

Đọc một hàm trộn nhiều mức giống như đọc một công thức nấu ăn mà giữa chừng có đoạn giải thích cách làm ra con dao. Bản ở 1.1 có `map.seat(c).hold()` (mức nghiệp vụ) đứng cạnh `t.charAt(0) < 'A'` (mức ký tự). Người đọc phải liên tục chuyển đổi.

**Luật bậc thang** (step-down rule): code đọc từ trên xuống như một bài viết, mỗi hàm gọi những hàm ở mức thấp hơn một bậc, và các hàm đó đứng ngay phía dưới nó.

```
run(args)                         mức 1: điều phối
 ├─ parse(args)                   mức 2: đọc yêu cầu
 │   └─ SeatCode.parse(text)      mức 3: đọc một mã ghế (đã có sẵn trong domain)
 ├─ holdAllOrNothing(seats)       mức 2: luật giữ ghế
 └─ successMessage(request)       mức 2: định dạng kết quả
```

### 3.3. Giảm lồng nhau bằng guard clause

**Guard clause** (mệnh đề canh cửa) là kiểm tra điều kiện bất thường ở **đầu** hàm và thoát sớm, để phần thân chính không bị lồng trong nhiều tầng `if`.

```java
// ❌ Lồng 3 tầng: đường "bình thường" bị đẩy vào trong cùng
if (hold != null) {
  if (!hold.isExpired(now)) {
    if (hold.isActive()) {
      return event.confirm(hold.id(), now);
    } else {
      throw new HoldAlreadyConfirmedException(hold.id());
    }
  } else {
    throw new HoldExpiredException(hold.id());
  }
} else {
  throw new HoldNotFoundException(holdId);
}

// ✅ Thoát sớm: các trường hợp lỗi ở trên, đường chính thẳng một mạch ở dưới
if (hold == null) {
  throw new HoldNotFoundException(holdId);
}
if (hold.isExpired(now)) {
  throw new HoldExpiredException(hold.id());
}
if (!hold.isActive()) {
  throw new HoldAlreadyConfirmedException(hold.id());
}
return event.confirm(hold.id(), now);
```

(Đây là phác thảo cho SEAT-04, các class `Hold`, `HoldExpiredException` chưa có trong repo.) Ở bản thứ hai, mỗi điều kiện lỗi đứng **cạnh** lỗi của nó, thay vì cách nhau 8 dòng như bản thứ nhất. Checkstyle của TicketHub có luật `NestedIfDepth` (tối đa 2) để chặn kiểu lồng quá sâu, nhưng để ý: bản ❌ ở trên (3 tầng `if`, độ sâu tính là 2 vì tầng ngoài cùng là 0) **vẫn qua** luật này. Phải tới tầng thứ tư nó mới báo (Bài 5 ở mục 10 cho bạn thấy điều đó). Luật là sàn, không phải đích.

### 3.4. Tham số

| Mùi | Ví dụ | Vì sao xấu | Sửa |
|---|---|---|---|
| **Quá nhiều tham số** | `hold(eventId, codes, ttlSeconds, customerId, now, strict)` | Dễ truyền nhầm thứ tự, nhất là khi nhiều tham số cùng kiểu | Gom thành **parameter object**: `record HoldRequest(...)`. Checkstyle `ParameterNumber` của TicketHub cho tối đa 5 |
| **Tham số boolean** | `render(seats, true)` | Ở nơi gọi, `true` nghĩa là gì? Method có hai hành vi | Tách hai method `render(...)` / `renderWithSummary(...)`, hoặc dùng enum |
| **Tham số đầu ra** | `void fillAvailable(List<Seat> result)` | Người đọc tưởng `result` là đầu vào | Trả về giá trị: `List<Seat> availableSeats()` |
| **Kiểu nguyên thủy cho khái niệm nghiệp vụ** | `hold(String eventId, String customerId)` | Truyền nhầm `customerId` vào chỗ `eventId`, trình biên dịch không bắt | Value object cho ID (class diagram mục 3.5): `EventId`, `CustomerId` |

### 3.5. Viết lại lệnh `seat hold`

```java
record HoldRequest(String eventId, List<SeatCode> seats) {
  HoldRequest {
    seats = List.copyOf(seats);
    if (seats.isEmpty()) {
      throw new InvalidInputException("Cần ít nhất một mã ghế");
    }
  }
}

void run(String[] args) {
  try {
    HoldRequest request = parse(args);
    holdAllOrNothing(request.seats());
    System.out.println(successMessage(request));
  } catch (DomainException e) {
    System.out.println("Lỗi: " + e.getMessage());
  }
}

private HoldRequest parse(String[] args) {
  if (args.length < 2) {
    throw new InvalidInputException("Cú pháp: seat hold <eventId> <mã ghế>...");
  }
  List<SeatCode> seats = new ArrayList<>();
  for (int i = 1; i < args.length; i++) {
    seats.add(SeatCode.parse(args[i]));
  }
  return new HoldRequest(args[0], seats);
}

// Ở TicketHub thật, luật này là của domain: event.hold(...) (SEAT-03, DOM-05).
// Để trong lệnh CLI ở đây chỉ cho ví dụ gọn.
private void holdAllOrNothing(List<SeatCode> seats) {
  for (SeatCode code : seats) {
    Seat seat = map.seat(code);
    if (!seat.isAvailable()) {
      throw new SeatNotAvailableException(code, seat.status());
    }
  }
  seats.forEach(code -> map.seat(code).hold());
}

private static String successMessage(HoldRequest request) {
  return "Đã giữ %d ghế: %s".formatted(request.seats().size(), request.seats());
}
```

Kết quả chạy thật, các lệnh chạy lần lượt trên cùng một sơ đồ 3 × 10 (nên ở dòng thứ hai, B9 đã bị chính lệnh ở dòng đầu giữ):

| Tham số | Bản cũ | Bản mới |
|---|---|---|
| `e1 B8 b9` (bản cũ chạy với `B5 b6`) | `Đã giữ 2 ghế: [B5, B6]` | `Đã giữ 2 ghế: [B8, B9]` |
| `e1 B10 B9` | (không thử) | `Lỗi: Ghế B9 không còn trống (trạng thái: HELD)`, và **B10 vẫn AVAILABLE** |
| `e1 B10 B` | `Mã ghế sai: B` | `Lỗi: Mã ghế 'B' sai định dạng, ví dụ đúng: A1, B12` |
| `e1 Bx` | **`NumberFormatException` lọt ra ngoài** | `Lỗi: Mã ghế 'Bx' sai định dạng, ví dụ đúng: A1, B12` |
| `e1` | `Thiếu tham số` | `Lỗi: Cú pháp: seat hold <eventId> <mã ghế>...` |

Những gì đã thay đổi, và vì sao:

1. **Dùng lại `SeatCode.parse`** thay vì tự viết: lỗi `Bx` biến mất, vì luật đọc mã ghế giờ chỉ nằm ở **một** chỗ, chỗ đã có test kỹ (`SeatCodeTest` thử cả `"A0"`, `"A100"`, `"Ă1"`...).
2. **Lỗi đi bằng exception**, cùng một đường: mọi lỗi nghiệp vụ là `DomainException`, `run` bắt **một lần** ở biên. Test có thể `assertThatThrownBy(...)` thay vì đọc chữ in ra.
3. **Mỗi hàm đọc được trong một hơi**, tên hàm thay cho comment.
4. `HoldRequest` là chỗ duy nhất kiểm tra "phải có ít nhất một ghế", và `List.copyOf` làm danh sách bất biến (mục 4).

### 3.6. Checkstyle đo được gì về độ dài và độ phức tạp?

`config/checkstyle/checkstyle.xml` của TicketHub có bốn luật về kích thước: `MethodLength` tối đa 40 dòng, `ParameterNumber` tối đa 5, `CyclomaticComplexity` tối đa 10, `NestedIfDepth` tối đa 2.

**Cyclomatic complexity** (độ phức tạp chu trình) là số **đường đi độc lập** qua một method: bằng 1 cộng số điểm rẽ nhánh (`if`, `for`, `while`, `case`, `catch`, `?:`, và mỗi toán tử `&&`, `||`). Nó xấp xỉ **số test tối thiểu** để đi qua mọi nhánh.

Đếm cho `run` ở bản cũ (mục 1.1):

| Điểm rẽ nhánh | Đếm |
|---|---|
| `if (args.length < 2)` | 1 |
| `for (int i = 1; ...)` | 1 |
| `if (t.length() < 2 \|\| ... \|\| ...)`: một `if` và hai `\|\|` | 3 |
| `for (SeatCode c : codes)` (vòng kiểm tra) | 1 |
| `if (map.seat(c).status() != ...)` | 1 |
| `for (SeatCode c : codes)` (vòng giữ) | 1 |
| **Tổng điểm rẽ nhánh** | **8**, nên độ phức tạp = **9** |

Mình đã chạy Checkstyle (bản 14.4.0, cấu hình của TicketHub nhưng hạ giới hạn xuống 1 để nó in ra số đo thật): `Cyclomatic Complexity is 9`, `Method run length is 25 lines`. Tức là **bản cũ qua được cả hai luật** (9 ≤ 10, 25 ≤ 40).

Bài học: **Checkstyle là lưới thô, không phải định nghĩa của code sạch.** Nó chặn được những method tệ hẳn, nhưng một method 25 dòng làm bốn việc với một lỗi ẩn vẫn lọt qua. Phần còn lại là việc của bạn và của người review ([G1.10](10-code-review.md)).

> ✅ **Tự kiểm tra 3:** Tính cyclomatic complexity của `holdAllOrNothing` ở mục 3.5.
> <details><summary>Đáp án</summary>Một <code>for</code>, một <code>if</code>: 2 điểm rẽ nhánh, độ phức tạp = 3. (<code>forEach</code> với lambda không tính là điểm rẽ nhánh của method này.) Tức là cần tối thiểu 3 test để đi qua mọi nhánh: danh sách mà mọi ghế trống, danh sách có một ghế không trống, và... danh sách rỗng (vòng <code>for</code> không chạy lần nào). Ở đây <code>HoldRequest</code> đã chặn danh sách rỗng, nên trường hợp đó được bảo vệ từ trước.</details>

---

## 4. Tác dụng phụ

### 4.1. Định nghĩa

Một method có **tác dụng phụ** (side effect) khi nó làm thay đổi thứ gì đó **bên ngoài** giá trị nó trả về: đổi field, sửa đối tượng được truyền vào, ghi file, in ra màn hình, đọc đồng hồ hệ thống.

Tác dụng phụ không xấu: `Seat.hold()` **sinh ra** để đổi trạng thái ghế. Cái xấu là tác dụng phụ **ẩn**: tên method không cho bạn biết nó xảy ra.

**Ví dụ đời thường:** bạn hỏi lễ tân "phòng 301 còn trống không?", lễ tân trả lời "còn" và **tiện tay đặt luôn cho bạn**. Câu hỏi biến thành hành động mà bạn không yêu cầu.

### 4.2. Ẩn kiểu 1: hàm "hỏi" lén thay đổi trạng thái

```java
// ❌ Tên là câu hỏi, nhưng bên trong nhả các lượt giữ hết hạn
public boolean isAvailable(SeatCode code, Instant now) {
  expireHolds(now);                          // ← tác dụng phụ ẩn
  return seatMap.seat(code).isAvailable();
}
```

Hậu quả cụ thể: một test chỉ muốn **kiểm tra** trạng thái lại làm ghế đổi trạng thái; gọi `isAvailable` hai lần với hai `now` khác nhau cho kết quả khác nhau **và** để lại dấu vết; debug thì Watch `event.isAvailable(code, now)` (bài [G1.07](07-ide-debugger.md) mục 3.3) làm hỏng dữ liệu.

Nguyên tắc **Command–Query Separation** (CQS, của Bertrand Meyer): mỗi method **hoặc** là **command** (làm thay đổi, thường trả `void`), **hoặc** là **query** (trả lời, không thay đổi gì), không vừa là cả hai.

```java
// ✅ Use case gọi command một cách TƯỜNG MINH, rồi mới hỏi
event.expireHolds(now);                      // command: ai đọc cũng thấy
boolean free = event.isAvailable(code);      // query: không đổi gì
```

Đây chính là thiết kế "hết hạn khi truy cập" của SEAT-03 trong bài [G0.09](../gd0-nen-tang/09-heap.md) mục 11.5: use case gọi `expireHolds(now)` ở **đầu** mỗi lệnh, chứ không giấu nó trong các hàm hỏi.

> Ngoại lệ có chủ đích tồn tại: `Iterator.next()` vừa trả phần tử vừa dịch con trỏ, `PriorityQueue.poll()` vừa trả vừa lấy ra. Chúng được chấp nhận vì **tên** đã nói rõ có thay đổi ("poll" là lấy ra), và vì tách ra sẽ gây race condition khi nhiều thread dùng chung.

### 4.3. Ẩn kiểu 2: sửa đồ của người gọi

Muốn giữ ghế theo thứ tự mã (để mọi thread khóa cùng thứ tự, tránh deadlock ở CONC-02), có người viết:

```java
void holdAllMutating(List<SeatCode> codes) {
  Collections.sort(codes);                   // ← sắp xếp CHÍNH danh sách người gọi đưa vào
  for (SeatCode code : codes) {
    seat(code).hold();
  }
}
```

Mình đã chạy thử hai trường hợp:

| Người gọi truyền vào | Kết quả |
|---|---|
| `List.of(B2, A1)` (danh sách bất biến) | `UnsupportedOperationException` ngay dòng `sort`. Không ghế nào được giữ |
| `new ArrayList<>(List.of(B2, A1))` | Giữ được, nhưng danh sách **của người gọi** bị đổi thành `[A1, B2]`. Nếu người gọi đang dựa vào thứ tự cũ để in "bạn đã chọn B2, A1", giờ in sai |

Sửa: **không đụng vào đầu vào**, tạo bản sao đã sắp xếp:

```java
void holdAll(List<SeatCode> codes) {
  List<SeatCode> ordered = codes.stream().sorted().toList();
  for (SeatCode code : ordered) {
    seat(code).hold();
  }
}
```

### 4.4. Ẩn kiểu 3: đọc thế giới bên ngoài

`Instant.now()`, `new Random()`, `System.getenv(...)` trông như "chỉ đọc", nhưng chúng làm kết quả phụ thuộc vào **lúc chạy**, **máy chạy**. Test lúc 23:59 xanh, lúc 00:01 đỏ. Đó là lý do [class diagram](../../architecture/class-diagram-m0.md) mục 3.4 quy định domain **nhận** `Instant now` làm tham số, còn `Clock` được inject ở tầng application.

Tương tự, `System.out.println` trong `domain` là tác dụng phụ ra màn hình, và vi phạm quy tắc trong `domain/package-info.java`: domain không phụ thuộc vào CLI hay I/O.

### 4.5. Thuốc giải: bất biến

Cách chắc nhất để không có tác dụng phụ ẩn là **không cho phép thay đổi**. TicketHub đã làm điều này:

- `SeatCode` và `Money` là `record`, field `final`, không có setter.
- `Money.plus(...)` và `Money.times(...)` trả **đối tượng mới**. Có hẳn một test khẳng định điều đó, `MoneyTest.operationsDoNotChangeOriginal`:

  ```java
  Money original = Money.vnd(100);
  original.plus(Money.vnd(50));
  original.times(10);
  assertThat(original).isEqualTo(Money.vnd(100));
  ```

- `Seat` **có** trạng thái thay đổi (nó là entity), nhưng không có `setStatus`. Trạng thái chỉ đổi qua bốn method có tên nghiệp vụ (`hold`, `confirm`, `release`, `cancel`). Mọi tác dụng phụ đều **có tên**.

> ✅ **Tự kiểm tra 4:** Đoạn sau có mấy tác dụng phụ? Cái nào là ẩn?
> ```java
> public Money totalPrice(List<SeatCode> codes) {
>   codes.removeIf(code -> !seatMap.contains(code));
>   lastQuotedAt = Instant.now();
>   return codes.stream().map(this::priceOf).reduce(Money.zero(Money.VND), Money::plus);
> }
> ```
> <details><summary>Đáp án</summary>Ba, và cả ba đều ẩn, vì tên <code>totalPrice</code> là một câu hỏi. (1) <code>removeIf</code> xóa phần tử khỏi danh sách <b>của người gọi</b> (và ném <code>UnsupportedOperationException</code> nếu đó là <code>List.of</code>). (2) Ghi field <code>lastQuotedAt</code>. (3) Đọc <code>Instant.now()</code>, làm domain phụ thuộc đồng hồ thật. Sửa: lọc trên stream (<code>codes.stream().filter(seatMap::contains)</code>), hoặc tốt hơn là ném <code>SeatNotFoundException</code> thay vì lặng lẽ bỏ mã sai; bỏ <code>lastQuotedAt</code> hoặc tách thành command riêng nhận <code>now</code>.</details>

---

## 5. Comment

### 5.1. Comment để nói điều code không nói được

Code nói **cái gì** và **thế nào**. Comment tốt nói **vì sao**, và những điều không suy ra được từ code: ràng buộc bên ngoài, quyết định đã cân nhắc, cảnh báo.

Code thật của TicketHub có những comment đáng học:

```java
// Money.java (javadoc của class)
// Dùng BigDecimal thay cho double để không có sai số làm tròn (0.1 + 0.2 != 0.3 với double).
// ...
// Nhờ vậy 10.5 USD và 10.50 USD là cùng một giá trị, vì BigDecimal#equals phân biệt 10.5 và 10.50.
```

Không đọc comment này, người sau có thể "đơn giản hóa" bằng cách bỏ `normalize` hay đổi sang `double`, và làm hỏng `equals`. Comment **bảo vệ một quyết định**.

```java
// SeatCode.java
// Thứ tự tự nhiên là theo hàng rồi theo số (A2 < A10 < B1), không theo chuỗi ("A10" < "A2").
```

Báo trước một cái bẫy mà ai cũng có thể rơi vào.

```java
// TicketHubApp.java
/** Tạo CommandLine đã cấu hình; tách riêng để test được mà không gọi System.exit. */
```

Giải thích vì sao method này **tồn tại**. Không có câu này, ai đó có thể gộp nó lại vào `main`.

### 5.2. Các loại comment và cách xử lý

| Loại | Ví dụ | Xử lý |
|---|---|---|
| **Vì sao / quyết định** | Ví dụ `Money` ở trên | ✅ Giữ |
| **Cảnh báo** | `// Khóa theo thứ tự mã ghế để mọi thread khóa cùng thứ tự, tránh deadlock (ADR-0003)` | ✅ Giữ |
| **Javadoc của API công khai** | `@throws InvalidInputException nếu số lượng âm` | ✅ Giữ, và giữ cho đúng. Với story DSA, ghi cả Big-O (yêu cầu của backlog) |
| **TODO có số issue** | `// TODO(#42): hỗ trợ nhiều khu khi làm DOM-04` | ✅ Tạm được. TODO không có issue thì sẽ sống mãi |
| **Lặp lại code** | `i++; // tăng i` | ❌ Xóa |
| **Bù cho tên kém** | `int t; // thời gian giữ, tính bằng giây` | ❌ Đổi tên: `Duration holdTtl` |
| **Tiêu đề từng đoạn trong hàm dài** | `// in tiêu đề`, `// in từng hàng`, `// in tổng kết` | ❌ Dấu hiệu nên tách hàm: mỗi tiêu đề thành một tên hàm ([G1.09](09-refactoring.md) làm đúng việc này) |
| **Nói dối** (lỗi thời) | `// TTL mặc định 10 phút` ngay trên `Duration.ofMinutes(15)` | ❌ Tệ hơn không có comment. Người đọc tin comment, không tin code |
| **Code bị comment** | `// seats.clear();` | ❌ Xóa. Git đã nhớ giùm ([G1.01](01-git-co-ban.md)) |
| **Nhật ký sửa đổi** | `// 12/03 Nam sửa lỗi lệch cột` | ❌ Xóa. Đó là việc của commit message |

### 5.3. Vì sao comment hay nói dối?

Compiler kiểm tra code, test kiểm tra hành vi, **không ai kiểm tra comment**. Khi đổi `Duration.ofMinutes(10)` thành `15`, bạn chạy test, test xanh, comment vẫn ghi 10. Vì vậy:

- Thứ gì nói được bằng **tên** thì nói bằng tên (tên được compiler và IDE theo dõi khi đổi tên).
- Thứ gì nói được bằng **test** thì nói bằng test. `SeatCodeTest.ordersByRowThenNumberNotAlphabetically` là bản "comment chạy được" của ghi chú thứ tự trong `SeatCode`.
- Comment chỉ dành cho phần còn lại, và khi sửa code thì **đọc lại comment ngay trên nó**.

---

## 6. Xử lý lỗi

### 6.1. Hai loại lỗi khác hẳn nhau

Đọc javadoc của `DomainException` trong repo:

> Lỗi nghiệp vụ là tình huống người dùng có thể gây ra và cần được báo lại bằng thông điệp dễ hiểu (ghế đã bán, lần giữ hết hạn...), khác với lỗi lập trình (null, sai trạng thái nội bộ). Tầng CLI chỉ cần bắt `DomainException` để in thông báo thân thiện.

| | **Lỗi nghiệp vụ** | **Lỗi lập trình** (bug) |
|---|---|---|
| Ví dụ TicketHub | Gõ mã ghế `A0`; giữ ghế đã bán; xác nhận lượt giữ hết hạn | Truyền `null` vào `Money.plus`; tra mảng ngoài chỉ số |
| Ai gây ra | Người dùng, hoặc dữ liệu bên ngoài | Lập trình viên |
| Xử lý thế nào | Báo lại cho người dùng một thông điệp dễ hiểu, chương trình chạy tiếp | **Thất bại sớm và ồn ào** để lập trình viên thấy và sửa |
| Trong TicketHub | Lớp con của `DomainException` (`InvalidInputException`, `SeatNotAvailableException`...) | Exception chuẩn của Java (`NullPointerException`, `IllegalStateException`...) |

Repo phân biệt điều này rất rõ, ngay trong `Money`:

- Constructor nhận `amount == null` → `InvalidInputException`: dữ liệu có thể đến từ người dùng nhập.
- `plus(Money other)` gọi `Objects.requireNonNull(other, "other")` → `NullPointerException`: không có người dùng nào gõ ra được một `Money` null; nếu nó null thì là bug trong code gọi.

Đây cũng là lý do bài [G1.07](07-ide-debugger.md) yêu cầu `SeatMap` ném `SeatNotFoundException` cho mã ngoài sơ đồ: người dùng **gõ được** `J25`, nên đó là lỗi nghiệp vụ, không được lọt ra dưới dạng `ArrayIndexOutOfBoundsException`.

### 6.2. Đừng trả về `null` (hay `-1`, `false`) để báo lỗi

```java
// ❌
Seat findSeat(SeatCode code) {
  if (!contains(code)) {
    return null;              // người gọi quên kiểm tra → NullPointerException ở chỗ khác, xa nơi gây lỗi
  }
  return seats[code.row() - 'A'][code.number() - 1];
}
```

`NullPointerException` sẽ nổ ra ở **nơi dùng** (có khi cách 5 lời gọi), không phải ở **nơi gây lỗi**, nên stack trace chỉ sai chỗ. Hai cách thay thế, chọn theo **ý nghĩa**:

| Tình huống | Chọn | Ví dụ (đã chạy thật) |
|---|---|---|
| "Không tìm thấy" là **sai** (người dùng đưa mã không tồn tại) | Ném exception có tên | `map.seat(A11)` → `SeatNotFoundException: Ghế A11 không có trong sơ đồ` |
| "Không tìm thấy" là **bình thường**, người gọi phải tự quyết | Trả `Optional<T>` | `map.findSeat(Z1)` → `Optional.empty` |

Kiểu trả về `Optional<Seat>` **buộc** người gọi đối mặt với trường hợp rỗng: không gọi thẳng `.code()` được. Quy ước tên hay gặp: `seat(...)`/`get...` ném lỗi, `find...` trả `Optional`. Với danh sách thì trả **danh sách rỗng**, không trả `null` (SEAT-05: "không có kết quả thì trả danh sách rỗng").

### 6.3. Đừng nuốt lỗi

```java
// ❌ Hai cách "nuốt" lỗi phổ biến nhất
try {
  return Money.of(text, "VND");
} catch (Exception e) {
}
return null;

try {
  seat.hold();
} catch (Exception e) {
  e.printStackTrace();       // in ra rồi chạy tiếp như chưa có gì
}
```

Lỗi bị nuốt thì chương trình chạy tiếp với **trạng thái sai**, và bạn chỉ phát hiện ra rất lâu sau, ở chỗ chẳng liên quan. `catch (Exception e)` còn bắt luôn cả lỗi lập trình (`NullPointerException`), che mất bug. Checkstyle của TicketHub chặn cả hai: `IllegalCatch` (cấm bắt `Exception` chung chung) và `EmptyCatchBlock` (cấm khối `catch` rỗng). Mình đã chạy thử, cả hai luật đều báo lỗi trên đoạn đầu.

Quy tắc: chỉ `catch` khi bạn **làm được gì đó có ý nghĩa**: dịch sang lỗi khác (6.4), thử lại, hoặc báo cho người dùng ở biên (6.6). Không thì để nó bay lên.

### 6.4. Dịch exception cho đúng tầng

`Money.of` trong repo là ví dụ mẫu:

```java
try {
  return new Money(new BigDecimal(amount.strip()), Currency.getInstance(currencyCode));
} catch (NumberFormatException e) {
  throw new InvalidInputException("Số tiền '%s' không hợp lệ".formatted(amount));
} catch (IllegalArgumentException e) {
  throw new InvalidInputException("Mã tiền tệ '%s' không hợp lệ".formatted(currencyCode));
}
```

`NumberFormatException` là chuyện **bên trong** cách `Money` đọc số. Người gọi `Money.of` không nên phải biết `BigDecimal` tồn tại. `Money` bắt lỗi kỹ thuật và ném lại lỗi **cùng ngôn ngữ với tầng của nó** (lỗi nghiệp vụ, thông điệp nói rõ giá trị nào sai). *Effective Java* gọi đây là "ném exception phù hợp với tầng trừu tượng" (exception translation).

(Thứ tự hai khối `catch` quan trọng: `NumberFormatException` là lớp con của `IllegalArgumentException`, nên phải bắt trước. Viết ngược thì trình biên dịch báo lỗi vì khối sau không bao giờ chạy tới.)

Cái giá: exception mới không giữ exception gốc làm `cause`, nên mất stack trace của `BigDecimal`. Với lỗi đọc dữ liệu người dùng, mất cái đó không sao vì thông điệp đã đủ. Với lỗi hạ tầng (đọc file JSON ở DOC-03), nên giữ `cause` để còn debug.

### 6.5. Lỗi không được làm hỏng trạng thái

Mở `Seat.hold()`:

```java
public void hold() {
  if (status != AVAILABLE) {
    throw new SeatNotAvailableException(code, status);
  }
  status = HELD;
}
```

Kiểm tra **trước**, thay đổi **sau**. Nếu ném lỗi thì ghế còn nguyên như cũ. *Effective Java* gọi tính chất này là **failure atomicity** (thất bại một cách nguyên tử). `SeatTransitionTest` kiểm tra nó cho **cả 8 ô lỗi** của ma trận:

```java
assertThat(seat.status()).as("lỗi không được làm đổi trạng thái").isEqualTo(testCase.from());
```

Ở mức nhiều đối tượng, đó chính là luật "tất cả hoặc không" của SEAT-03: bản sửa trong [G1.07](07-ide-debugger.md) Bài 5 kiểm tra mọi ghế trước, rồi mới giữ ghế nào.

### 6.6. Thông điệp lỗi và nơi bắt lỗi

**Thông điệp** nên trả lời ba câu: cái gì sai, giá trị nào, làm sao cho đúng. `SeatCode.parse` làm đủ cả ba: `Mã ghế 'Bx' sai định dạng, ví dụ đúng: A1, B12`. Exception còn mang **dữ liệu có cấu trúc** (`SeatNotAvailableException.seat()`, `.status()`), để code (và test) không phải đọc chuỗi.

**Nơi bắt:** bắt lỗi nghiệp vụ **một lần, ở biên** (tầng CLI), như `run` ở mục 3.5. Domain và application chỉ **ném**. Nếu mỗi tầng đều `try/catch` rồi in ra, bạn sẽ có ba thông báo cho cùng một lỗi, hoặc tệ hơn, một tầng nuốt lỗi và tầng trên tưởng thành công.

### 6.7. Một phương án khác: kết quả kiểu `sealed`

Backlog gợi ý dùng `sealed interface` + `switch` cho kết quả lệnh. Thay vì ném exception khi ghế không trống, method trả về một trong hai **kết quả**:

```java
sealed interface HoldResult permits HoldResult.Held, HoldResult.Rejected {
  record Held(List<SeatCode> seats) implements HoldResult {}

  record Rejected(SeatCode seat, SeatStatus status) implements HoldResult {}
}

static String describe(HoldResult result) {
  return switch (result) {
    case HoldResult.Held held -> "Đã giữ " + held.seats();
    case HoldResult.Rejected rejected ->
        "Ghế " + rejected.seat() + " không còn trống (" + rejected.status() + ")";
  };
}
```

Mình đã chạy: một yêu cầu `C3, C1` khi C1 đã bị giữ cho ra `Ghế C1 không còn trống (HELD)`; yêu cầu `C3, C4` cho ra `Đã giữ [C3, C4]`. `switch` trên kiểu `sealed` **không cần `default`**: trình biên dịch biết chỉ có hai trường hợp. Thêm trường hợp thứ ba (ví dụ `Waitlisted` ở SEAT-07) mà quên xử lý thì **không biên dịch được**.

| | Exception | Kết quả `sealed` |
|---|---|---|
| Người gọi có buộc phải xử lý không? | Không (exception unchecked có thể bị quên) | **Có**, kiểu trả về buộc phải `switch` |
| Đường chính có gọn không? | Gọn: viết như mọi thứ đều ổn | Mỗi lần gọi phải mở kết quả ra |
| Hợp với khi nào | Lỗi hiếm, cần dừng cả chuỗi xử lý | Kết quả "thất bại" là **bình thường**, xảy ra thường xuyên (ghế đã có người giữ trong flash sale) |

Không có lựa chọn đúng tuyệt đối. Ở M0, TicketHub đã chọn exception cho lỗi nghiệp vụ (cây `DomainException`), nên dùng nhất quán theo đó. Nếu muốn đổi, ghi thành ADR ([G3.10](../gd3-thiet-ke/10-adr-design-doc.md)).

> ✅ **Tự kiểm tra 6:** Với mỗi tình huống, chọn: exception nghiệp vụ, exception lập trình, `Optional`, hay danh sách rỗng? (a) `Event.confirm(holdId, now)` với lượt giữ đã hết hạn. (b) `SeatMap.seat(code)` được gọi với `code == null`. (c) `eventRepository.findById(id)` khi không có sự kiện đó, gọi từ một use case muốn hiện "không tìm thấy" theo cách riêng. (d) `suggestSeats(4)` khi không có 4 ghế liền nhau.
> <details><summary>Đáp án</summary>(a) Exception nghiệp vụ: <code>HoldExpiredException</code> (glossary, SEAT-04). (b) Exception lập trình: <code>Objects.requireNonNull</code> → <code>NullPointerException</code>; mã ghế từ người dùng đã đi qua <code>SeatCode.parse</code>, nên null ở đây là bug. (c) <code>Optional&lt;Event&gt;</code>: để người gọi tự quyết. Một method khác như <code>getById</code> có thể ném <code>EventNotFoundException</code> cho các use case coi đó là lỗi. (d) Danh sách rỗng: SEAT-05 ghi rõ "không có kết quả thì trả danh sách rỗng và thông báo".</details>

---

## 7. Để máy làm phần máy làm được

Có những thứ thuộc "clean code" mà **không đáng để người tranh luận**: thụt lề mấy dấu cách, ngoặc nhọn đặt ở đâu, thứ tự import. TicketHub giao hết cho công cụ:

| Công cụ | Làm gì | Lệnh |
|---|---|---|
| **Spotless** + google-java-format | Định dạng lại toàn bộ code theo một chuẩn duy nhất | `./mvnw spotless:apply` (sửa), phase `verify` thì kiểm tra |
| **Checkstyle** | Kiểm tra luật đặt tên, kích thước, các lỗi dễ mắc | Chạy ở phase `verify`, vi phạm là build đỏ |

Các luật Checkstyle trong `config/checkstyle/checkstyle.xml` ứng với bài này:

| Luật | Bắt cái gì | Mục |
|---|---|---|
| `TypeName`, `MethodName`, `MemberName`, `ConstantName`... | Tên sai quy ước (`priceUtil`, `MaxNumber` cho hằng) | 2 |
| `MethodLength` (40), `ParameterNumber` (5), `CyclomaticComplexity` (10), `NestedIfDepth` (2) | Hàm quá dài, quá nhiều tham số, quá nhiều nhánh | 3 |
| `IllegalCatch`, `EmptyCatchBlock` | Bắt `Exception` chung chung, nuốt lỗi | 6.3 |
| `NeedBraces` | `if` không có ngoặc nhọn | Tránh lỗi kinh điển: thêm dòng thứ hai vào `if` mà tưởng nó nằm trong `if` |
| `MultipleVariableDeclarations` | `int a = 0, h = 0, b = 0;` | Mỗi biến một dòng, dễ đặt tên và comment |
| `HideUtilityClassConstructor`, `FinalClass` | Class toàn method `static` mà vẫn tạo được đối tượng | Thiết kế |

Như mục 3.6 đã cho thấy, các luật này là **sàn**, không phải **trần**.

---

## 8. Đừng quá tay

Clean code là một tập **thói quen có lý do**, không phải luật tôn giáo. Những cách áp dụng quá tay hay gặp:

| Quá tay | Hậu quả | Cân bằng |
|---|---|---|
| Tách hàm tới mức mỗi hàm 2 dòng | Đọc một luồng phải nhảy qua 10 hàm; mỗi hàm "nông", không che giấu được gì | John Ousterhout (*A Philosophy of Software Design*) đề xuất **module sâu**: giao diện đơn giản, bên trong làm nhiều việc. `Money.of` là một hàm sâu: một lời gọi, bên trong lo cả đọc số, đọc mã tiền, chuẩn hóa, báo lỗi |
| **DRY sai chỗ**: gộp hai đoạn code *trông giống nhau* | Hai đoạn có **lý do thay đổi khác nhau** bị buộc vào nhau. Đổi một bên thì phá bên kia | DRY là "mỗi **kiến thức** chỉ ở một chỗ", không phải "không có hai dòng giống nhau". Thông điệp "không được để trống" của `SeatCode` và `Money` giống nhau, nhưng là hai luật khác nhau, **đừng** gộp |
| Cấm mọi comment | Mất các comment "vì sao" như của `Money` | Comment cho điều code không nói được (mục 5) |
| Trừu tượng hóa sớm "phòng khi sau này cần" | Thêm interface, factory cho một chỗ dùng duy nhất | **YAGNI** (You Aren't Gonna Need It): đợi tới lần lặp thứ ba mới trừu tượng hóa. Xem [G3.01](../gd3-thiet-ke/01-nguyen-ly.md) |
| Refactor code của người khác chỉ vì khác "gu" | Diff lớn, review mệt, không thêm giá trị | Chỉ dọn khi có lý do cụ thể (smell, [G1.09](09-refactoring.md)) |

Cuốn *Clean Code* (2008) có nhiều lời khuyên tốt và vài lời khuyên đã lỗi thời hoặc gây tranh cãi (ví dụ hàm "nên" chỉ dài vài dòng). Đọc có phê phán.

---

## 9. Đọc code thật: TicketHub đã sạch ở đâu?

Trước khi viết thêm code cho DOM-05, mở các file trong `src/main/java/io/tickethub/` và đối chiếu:

| File | Điều làm tốt | Mục |
|---|---|---|
| `SeatCode.java` | Hằng số có tên; `parse` là cửa duy nhất đọc mã ghế; mọi cách tạo đều qua constructor kiểm tra bất biến; comment báo bẫy thứ tự | 2, 5 |
| `Money.java` | `plus`/`times` trả đối tượng mới; `requireSameCurrency` có tên nói lên luật; dịch `NumberFormatException` thành `InvalidInputException`; comment giải thích vì sao `BigDecimal` | 2, 4, 6.4 |
| `Seat.java` | Không có setter, mỗi chuyển trạng thái một method có tên; `transition(expected, target)` gom **một luật** dùng ở ba chỗ (DRY đúng chỗ); kiểm tra trước, đổi sau | 4.5, 6.5 |
| `domain/error/*` | Cây exception một gốc `DomainException`; tên khớp glossary; exception mang dữ liệu (`seat()`, `from()`, `to()`); thông điệp có mã ghế | 6 |
| `TicketHubApp.java` | `newCommandLine()` tách riêng để test, comment nói rõ vì sao | 5.1 |
| `SeatTransitionTest.java` | Ma trận 12 ô là **đặc tả chạy được**; test `matrixCoversEveryStatusAndAction` tự báo khi thêm trạng thái mà quên khai báo | 5.3 |

Một chỗ đáng bàn (không phải sai): `Seat.hold()` không dùng `transition(...)` mà tự kiểm tra, vì nó ném **loại lỗi khác** (`SeatNotAvailableException`: ghế đã có người lấy, một tình huống bình thường trong nghiệp vụ, khác với gọi sai thứ tự). Đây là ví dụ DRY **không** áp dụng máy móc: hai đoạn trông giống nhau, nhưng nói hai điều khác nhau.

---

## 10. Luyện tập và áp dụng

### 10.1. Bài tập

**Bài 1. Đặt tên.** Đặt lại tên cho đoạn sau (giữ nguyên logic), dùng từ trong glossary:

```java
public List<String> proc(String e, List<String> l, int x) {
  List<String> r = new ArrayList<>();
  for (String s : l) {
    if (reserved(e, s, x)) {
      r.add(s);
    }
  }
  return r;
}
```

Biết rằng: `e` là mã sự kiện, `l` là các mã ghế khách chọn, `x` là số phút giữ ghế, `reserved(...)` giữ một ghế và trả `true` nếu thành công.

**Bài 2. Guard clause.** Viết lại bằng guard clause:

```java
void join(Waitlist w, CustomerId c) {
  if (w != null) {
    if (!w.contains(c)) {
      w.add(c);
    } else {
      throw new AlreadyInWaitlistException(c);
    }
  } else {
    throw new IllegalArgumentException();
  }
}
```

**Bài 3. Phân loại comment.** Giữ hay xóa (hay sửa thành gì)? (a) `// lặp qua các ghế`; (b) `// TTL tối đa 15 phút theo yêu cầu của cổng thanh toán`; (c) `// seats.clear();`; (d) `// kiểm tra null` đặt trên `Objects.requireNonNull(other, "other");`; (e) `// TODO sửa sau`.

**Bài 4. Xử lý lỗi.** Chỉ ra mọi vấn đề rồi viết lại:

```java
public Money parsePrice(String text) {
  try {
    if (text.isBlank()) return null;
    return Money.of(text, "VND");
  } catch (Exception e) {
    e.printStackTrace();
    return Money.zero(Money.VND);
  }
}
```

**Bài 5. Dự đoán Checkstyle.** Không chạy, đoán xem Checkstyle của TicketHub báo những lỗi nào cho file sau. Có luật nào bạn nghĩ sẽ báo mà thật ra không báo?

```java
package lab;

import java.math.BigDecimal;
import java.util.List;

public class priceUtil {

  public static BigDecimal parse(String s, boolean strict) {
    try {
      if (s != null) {
        if (strict) {
          if (s.isBlank()) return null;
        }
      }
      return new BigDecimal(s);
    } catch (Exception e) {
    }
    return null;
  }
}
```

**Bài 6. Đọc code thật.** Mở `Money.java`. Tìm ít nhất 5 điểm "sạch" theo các mục 2–6 của bài, mỗi điểm ghi một dòng: dòng code nào, áp dụng nguyên tắc gì.

<details>
<summary>💡 Gợi ý</summary>

- **Bài 1:** "reserved" là từ cần tránh (glossary mục 5). `x` có đơn vị là phút: kiểu nào mang được đơn vị? Ba tham số `String` liền nhau là chỗ dễ truyền nhầm.
- **Bài 4:** đếm xem có bao nhiêu cách mà một chuỗi sai trả về **giá trị hợp lệ** một cách lặng lẽ. `text` null thì sao?
- **Bài 5:** đếm theo từng nhóm: import, tên, class, ngoặc nhọn, catch. Có ba `if` lồng nhau, và `NestedIfDepth` đặt tối đa là 2.

</details>

<details>
<summary>🔑 Lời giải</summary>

**Bài 1.**

```java
public List<SeatCode> holdAvailableSeats(EventId eventId, List<SeatCode> requestedSeats, Duration ttl) {
  List<SeatCode> heldSeats = new ArrayList<>();
  for (SeatCode seat : requestedSeats) {
    if (tryHold(eventId, seat, ttl)) {
      heldSeats.add(seat);
    }
  }
  return heldSeats;
}
```

Ngoài tên, việc đổi `String` sang `EventId`, `SeatCode`, `Duration` làm trình biên dịch chặn được lỗi truyền nhầm. Và khi đặt tên xong, bạn **thấy** một vấn đề nghiệp vụ: method này giữ được ghế nào thì giữ ghế đó, **vi phạm** luật "tất cả hoặc không" của glossary. Tên tốt làm lộ ra thiết kế sai. Đó là lợi ích lớn nhất của việc đặt tên cẩn thận.

**Bài 2.**

```java
void join(Waitlist waitlist, CustomerId customer) {
  Objects.requireNonNull(waitlist, "waitlist");
  if (waitlist.contains(customer)) {
    throw new AlreadyInWaitlistException(customer);
  }
  waitlist.add(customer);
}
```

`waitlist == null` là lỗi lập trình nên dùng `requireNonNull` (có tên tham số trong thông điệp, khác `new IllegalArgumentException()` trống trơn). Khách đã có trong hàng chờ là lỗi nghiệp vụ nên dùng exception có tên.

**Bài 3.** (a) Xóa: lặp lại code. (b) **Giữ**: ràng buộc bên ngoài, không suy ra được từ code. Tốt hơn nữa: đưa con số vào hằng có tên `MAX_HOLD_TTL` và để comment trên hằng đó. (c) Xóa: code chết, Git đã nhớ. (d) Xóa: `requireNonNull` đã tự nói. (e) Sửa thành `// TODO(#số-issue): ...` mô tả cụ thể, hoặc xóa và tạo issue.

**Bài 4.** Vấn đề:
1. `text == null` → `text.isBlank()` ném `NullPointerException`, bị `catch (Exception e)` bắt, trả **0 VND**. Một giá vé null lặng lẽ thành vé miễn phí.
2. Chuỗi rỗng trả `null`, chuỗi sai trả `0`: hai cách báo lỗi khác nhau, cả hai đều không phải exception.
3. `catch (Exception e)` bắt cả bug (vi phạm `IllegalCatch`), `printStackTrace` rồi chạy tiếp (nuốt lỗi).
4. `if` không có ngoặc nhọn (vi phạm `NeedBraces`).
5. `Money.of` **đã** ném `InvalidInputException` với thông điệp tốt cho chuỗi sai, nên cả khối `try` là thừa.

Viết lại:

```java
public Money parsePrice(String text) {
  return Money.of(text, "VND");   // null, rỗng, sai định dạng → InvalidInputException có thông điệp rõ
}
```

Đúng vậy: bản sạch nhất là **bỏ gần hết code**, để lỗi đi đúng đường. (`Money.of` xử lý `null` bằng `InvalidInputException`; chuỗi rỗng thì `new BigDecimal("")` ném `NumberFormatException`, được dịch thành `InvalidInputException`.)

**Bài 5.** Mình đã chạy Checkstyle (bản 14.4.0, cấu hình của TicketHub). Nó báo đúng **6** lỗi:

| Dòng | Luật | Vì sao |
|---|---|---|
| `import java.util.List;` | `UnusedImports` | Không dùng `List` |
| `public class priceUtil` | `HideUtilityClassConstructor` | Toàn method `static` mà vẫn có constructor mặc định `public` |
| `public class priceUtil` | `TypeName` | Tên class phải bắt đầu bằng chữ hoa |
| `if (s.isBlank()) return null;` | `NeedBraces` | Thiếu ngoặc nhọn |
| `catch (Exception e)` | `IllegalCatch` | Bắt `Exception` chung chung |
| `catch (Exception e) { }` | `EmptyCatchBlock` | Khối catch rỗng |

**Không** báo `NestedIfDepth`: ba `if` lồng nhau có độ sâu 2 (cái ngoài cùng tính là 0), vừa đúng giới hạn. Phải lồng tới `if` thứ tư mới vi phạm. Và Checkstyle cũng **không** báo những vấn đề lớn nhất: tham số boolean `strict`, trả `null` để báo lỗi, logic `strict` thật ra vô nghĩa (dù `strict` là gì, chuỗi trắng cũng ra `null`). Đó là phần của người review.

**Bài 6.** Ví dụ: (1) `public static final Currency VND`: hằng có tên (mục 2). (2) `plus` trả `new Money(...)`: bất biến, không tác dụng phụ (4.5). (3) `requireSameCurrency(other)`: tách một luật thành hàm có tên (3.2). (4) Hai khối `catch` trong `of`: dịch exception cho đúng tầng, thông điệp có giá trị sai (6.4, 6.6). (5) `Objects.requireNonNull(other, "other")` trong `plus` so với `InvalidInputException` trong constructor: phân biệt lỗi lập trình và lỗi nghiệp vụ (6.1). (6) Javadoc của class giải thích vì sao `BigDecimal` và vì sao chuẩn hóa số chữ số thập phân (5.1). (7) `times` kiểm tra `quantity < 0` trước khi tính: kiểm tra trước, tạo sau (6.5).

</details>

### 10.2. Áp dụng vào TicketHub: DOM-05

[DOM-05](../../TicketHub-M0-Backlog.md) yêu cầu chia code ít nhất ba lớp (`domain`, `application`, `cli`), test được mọi use case mà không cần chạy CLI, và ghi lý do vào ADR-0002. Clean code ở đây không phải thẩm mỹ: nó là điều kiện để tách lớp thành công. Các quyết định:

**Quyết định 1: lệnh CLI mỏng, chỉ làm ba việc.** Đọc tham số thành một request, gọi **một** use case, in kết quả hoặc lỗi. Không có luật nghiệp vụ nào trong `cli` (bản "sau" ở mục 3.5 vẫn còn `holdAllOrNothing` trong lệnh CLI; DOM-05 chính là lúc chuyển nó vào domain). Phương án khác đã cân nhắc: để CLI gọi thẳng domain, bỏ qua `application`. Ở M0 làm vậy được, nhưng sang M3 controller REST sẽ phải chép lại toàn bộ logic phối hợp, nên backlog chọn có tầng `application`.

**Quyết định 2: lỗi bắt một lần, ở `cli`.** `domain` và `application` chỉ **ném** `DomainException`. `cli` bắt `DomainException`, in `e.getMessage()`, trả exit code khác 0. Lỗi lập trình **không** bắt ở đó: để nó hiện stack trace, vì đó là bug cần sửa.

**Quyết định 3: không I/O trong `domain` và `application`.** Không `System.out`, không `Instant.now()`. Use case nhận `Clock` qua constructor (DI bằng tay ở `TicketHubApp`, [G3.02](../gd3-thiet-ke/02-dependency-injection.md)).

**Quyết định 4: tên theo glossary, kể cả tên use case.** `HoldSeats`, `ConfirmBooking`, `CancelBooking` (theo class diagram mục 4), không `ReserveSeats` hay `PlaceOrder`.

**Test cần có** (không cần chạy CLI):

| # | Given | When | Then |
|---|---|---|---|
| 1 | Sự kiện có A1 trống | Use case `HoldSeats` với `[A1]` | A1 là `HELD`, kết quả chứa A1 |
| 2 | A2 đã `HELD` | `HoldSeats` với `[A1, A2]` | Ném `SeatNotAvailableException`; A1 **vẫn** `AVAILABLE` |
| 3 | Bất kỳ | Lệnh CLI với mã `Bx` | Exit code khác 0, thông điệp chứa "sai định dạng", không có stack trace |
| 4 | Bất kỳ | Gọi use case | Không có gì in ra `System.out` (domain, application không I/O) |

**Ghi chú cho PR hoặc ADR-0002:** "Lỗi nghiệp vụ được ném dưới dạng `DomainException` ở domain/application và chỉ bị bắt ở tầng CLI. Lỗi lập trình không bị bắt." Một dòng như vậy giúp người review biết phải tìm gì.

---

## 11. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Tên viết tắt (`evtMgr`, `t`, `cnt`) | Người đọc phải đoán, hoặc mở thân hàm | Viết đủ, theo glossary: `eventRepository`, `holdTtl`, `availableCount` |
| Dùng từ đồng nghĩa với từ trong glossary (`reserve`, `order`) | Một khái niệm có hai tên, người đọc tưởng là hai thứ | Đúng từ trong glossary mục 2, tránh từ ở mục 5 |
| Tham số `boolean` (`render(seats, true)`) | Nơi gọi không đọc được; method có hai hành vi | Hai method, hoặc enum |
| Hàm "hỏi" lén đổi trạng thái | Gọi để xem lại làm hỏng dữ liệu (cả trong debugger) | Tách command và query (CQS) |
| Sửa danh sách người gọi truyền vào | `UnsupportedOperationException` với `List.of`, hoặc làm sai thứ tự của người gọi | Tạo bản sao: `stream().sorted().toList()`, `List.copyOf` |
| Comment lỗi thời | Người đọc tin comment hơn tin code | Đổi code thì đọc lại comment; ưu tiên tên và test |
| Để code bị comment | Gây nhiễu, không ai dám xóa | Xóa, Git đã lưu |
| Trả `null` để báo lỗi | `NullPointerException` nổ ở nơi khác, xa nguyên nhân | Exception có tên, `Optional`, hoặc danh sách rỗng |
| `catch (Exception e) {}` hoặc `printStackTrace()` rồi chạy tiếp | Chạy tiếp với trạng thái sai, che bug | Chỉ bắt khi xử lý được; bắt lỗi nghiệp vụ một lần ở biên |
| Đổi trạng thái rồi mới kiểm tra | Lỗi để lại trạng thái dở dang | Kiểm tra trước, đổi sau (failure atomicity) |
| Gộp code giống nhau ngẫu nhiên | Hai lý do thay đổi bị buộc vào nhau | DRY cho **kiến thức**, không cho chữ |
| Tin "Checkstyle xanh là code sạch" | Checkstyle chỉ là sàn (mục 3.6) | Review bằng mắt người theo các mục của bài |

---

## 12. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Thế nào là code sạch? Đo bằng gì?</summary>

Code mà người khác đọc là hiểu đúng, cần sửa thì dám sửa. Đo gián tiếp bằng: thời gian một người mới hiểu được một đoạn; số chỗ phải sửa khi một luật nghiệp vụ đổi; độ dễ viết test. Công cụ (độ dài hàm, cyclomatic complexity) cho một chặn dưới, nhưng không thay được đánh giá của người. Nên kèm một ví dụ cụ thể: "lệnh giữ ghế tự viết lại việc đọc mã ghế thay vì dùng `SeatCode.parse`, nên có lỗi mà bản dùng lại không có".

</details>

<details>
<summary><b>Q2.</b> Checked hay unchecked exception? Bạn chọn thế nào?</summary>

Theo *Effective Java*: checked exception cho tình huống người gọi **có thể phục hồi** và nên bị **buộc** xử lý; runtime exception cho lỗi lập trình. Trong thực tế, nhiều codebase hiện đại (và TicketHub) dùng unchecked cho cả lỗi nghiệp vụ, vì checked exception lan qua mọi chữ ký method và không dùng được tự nhiên với lambda. Bù lại, TicketHub gom lỗi nghiệp vụ dưới một gốc `DomainException` và bắt nó ở một chỗ (tầng CLI). Nếu muốn buộc người gọi xử lý mà không dùng checked exception, dùng kiểu kết quả `sealed` với `switch` đầy đủ.

</details>

<details>
<summary><b>Q3.</b> Command–Query Separation là gì? Có ngoại lệ không?</summary>

Mỗi method hoặc thay đổi trạng thái (command), hoặc trả lời câu hỏi (query), không cả hai. Lợi ích: gọi query bao nhiêu lần cũng an toàn (trong test, trong debugger), đọc code biết ngay chỗ nào có thay đổi. Ngoại lệ có chủ đích: `Iterator.next()`, `Queue.poll()`, các thao tác nguyên tử như `AtomicInteger.incrementAndGet()`. Chúng gộp lại vì tách ra sẽ gây race condition khi nhiều thread dùng chung, và tên đã báo hiệu sự thay đổi.

</details>

<details>
<summary><b>Q4.</b> Khi nào nên viết comment?</summary>

Khi cần nói điều code không nói được: **vì sao** chọn cách này (và không chọn cách kia), ràng buộc từ bên ngoài (yêu cầu cổng thanh toán, luật nghiệp vụ), cảnh báo bẫy, và javadoc cho API công khai. Không viết comment để lặp lại code hay bù cho tên kém: đổi tên tốt hơn. Comment nguy hiểm vì không ai kiểm tra nó, nên dễ lỗi thời và nói dối.

</details>

<details>
<summary><b>Q5.</b> Trả <code>null</code>, <code>Optional</code>, hay ném exception khi không tìm thấy?</summary>

Gần như không bao giờ trả `null` từ API công khai: lỗi sẽ nổ ở nơi dùng, xa nơi gây ra. Nếu "không tìm thấy" là một kết quả bình thường mà người gọi phải tự quyết, trả `Optional` (kiểu trả về buộc họ nghĩ tới trường hợp rỗng). Nếu "không tìm thấy" nghĩa là đầu vào sai, ném exception có tên. Với danh sách thì trả danh sách rỗng. `Optional` chỉ dùng làm kiểu trả về, không dùng cho field hay tham số.

</details>

---

## 13. Ôn tập

### 13.1. Tóm tắt

- Code sạch = người khác đọc là hiểu đúng, cần sửa thì dám sửa. Đo bằng thời gian hiểu, số chỗ phải sửa, độ dễ test.
- Tên nói ý định, dùng **đúng từ trong glossary**, boolean là câu hỏi, hằng số có tên.
- Hàm làm một việc ở một mức trừu tượng; guard clause thay `if` lồng; ít tham số, không tham số boolean.
- Không tác dụng phụ ẩn: tách command và query; không sửa đầu vào; domain không đọc đồng hồ hay in ra màn hình. Bất biến là thuốc giải.
- Comment nói **vì sao**; xóa comment thừa, nói dối, code bị comment.
- Lỗi nghiệp vụ (`DomainException`, báo người dùng) khác lỗi lập trình (thất bại sớm). Không trả `null`, không nuốt lỗi, dịch exception cho đúng tầng, kiểm tra trước đổi sau, bắt một lần ở biên.
- Spotless, Checkstyle lo phần máy làm được. Chúng là sàn, không phải trần.

### 13.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Cách thử một hàm có làm "một việc" không? | Mô tả bằng một câu; nếu phải nối các bước khác mức chi tiết bằng "và" thì là nhiều việc |
| Cyclomatic complexity tính thế nào? | 1 + số điểm rẽ nhánh (`if`, `for`, `while`, `case`, `catch`, `?:`, `&&`, `\|\|`) |
| CQS là gì? | Method hoặc thay đổi trạng thái, hoặc trả lời câu hỏi, không cả hai |
| Vì sao `Collections.sort(codes)` trong method nguy hiểm? | Sửa danh sách của người gọi; ném lỗi nếu đó là `List.of` |
| Comment nào nên giữ? | Vì sao, ràng buộc bên ngoài, cảnh báo, javadoc API công khai |
| Failure atomicity là gì? | Thao tác thất bại thì trạng thái giữ nguyên như trước khi gọi |
| `Money.of` làm gì với `NumberFormatException`? | Dịch thành `InvalidInputException` có thông điệp rõ |
| Ở TicketHub, lỗi nghiệp vụ được bắt ở đâu? | Một lần, ở tầng CLI |
| `find...` và `get...` khác nhau theo quy ước nào? | `find` trả `Optional`; `get`/`seat` ném exception khi không có |

### 13.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người chưa học lập trình: **"Vì sao một chương trình chạy đúng vẫn có thể bị gọi là 'bẩn'?"** Nếu bạn dùng được ví dụ tủ hồ sơ có nhãn và không nhãn, và kể được chuyện lệnh giữ ghế có lỗi `Bx` ẩn trong 25 dòng, là bạn đã hiểu bài.

## Đọc thêm

- Robert C. Martin, *Clean Code*: chương 2 (Meaningful Names), 3 (Functions), 4 (Comments), 7 (Error Handling). Đọc có phê phán, như mục 8.
- Joshua Bloch, *Effective Java* (bản 3): Item 17 "Minimize mutability"; Item 54 "Return empty collections or arrays, not nulls"; Item 55 "Return optionals judiciously"; Item 70 "Use checked exceptions for recoverable conditions and runtime exceptions for programming errors"; Item 73 "Throw exceptions appropriate to the abstraction"; Item 75 "Include failure-capture information in detail messages"; Item 76 "Strive for failure atomicity"; Item 77 "Don't ignore exceptions".
- John Ousterhout, *A Philosophy of Software Design*: chương 4 "Modules Should Be Deep", và các chương về comment. Một góc nhìn đối trọng với "hàm càng nhỏ càng tốt".
- Andrew Hunt & David Thomas, *The Pragmatic Programmer*: nguyên tắc DRY (gốc của "mỗi kiến thức một chỗ").
- Google Java Style Guide (google.github.io/styleguide/javaguide.html): chuẩn mà google-java-format và Checkstyle của TicketHub dựa vào.
