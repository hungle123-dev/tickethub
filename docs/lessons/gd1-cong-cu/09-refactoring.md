# G1.09 — Refactoring và code smell

| | |
|---|---|
| **Mức** | 🟢 Cần ngay |
| **Thời lượng** | Đọc 75–90 phút · Luyện tập 1,5–2 giờ (tự làm lại toàn bộ mục 5 trên máy) |
| **Cần biết trước** | [G1.08 Clean code](08-clean-code.md) · [G1.07 IDE và debugger](07-ide-debugger.md) (phím refactor) · [G5.01 Unit test](../gd5-kiem-thu/01-unit-test.md) · [G1.03 Conventional Commits](03-branching-commit.md) |
| **Dùng cho** | **SEAT-02** hiển thị sơ đồ ghế (chính) · DOM-05 · bước "refactor" của TDD ([G5.02](../gd5-kiem-thu/02-tdd.md)) · mọi PR |
| **Roadmap** | GĐ1 — Refactoring, code smell |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Định nghĩa refactoring chính xác, và phân biệt nó với sửa lỗi, thêm tính năng, tối ưu hiệu năng, viết lại.
2. **Gọi tên** khoảng 15 code smell trên code kiểu TicketHub, và chọn kỹ thuật refactor tương ứng.
3. Viết **characterization test** để khóa hành vi hiện tại của code chưa có test, trước khi đụng vào nó.
4. Chạy **vòng refactor an toàn**: bước nhỏ → chạy test → commit; đỏ thì hoàn tác, không debug.
5. **Refactor nhiều bước** một method in sơ đồ ghế lộn xộn (SEAT-02), rồi đổi mũ để thêm tính năng mới chỉ bằng vài dòng.
6. Dùng công cụ refactor của VS Code và IntelliJ, và biết chỗ nào công cụ **không** bảo vệ được bạn.
7. Quyết định khi nào nên refactor, khi nào không, và tách commit `refactor:` khỏi `feat:`.

## Bản đồ bài học

```
 1. Bài toán: sơ đồ 20 cột lệch hàng ──► 2. Refactoring là gì ──► 3. Danh mục code smell
                                                                        │
   5. Thực hành: refactor printMap 7 bước ◄── 4. Vòng refactor an toàn ◄┘
        │
        ▼
 6. Khi nào refactor ──► 7. Luyện tập ──► 8. Áp dụng SEAT-02
                                                │
            11. Ôn tập ◄── 10. Phỏng vấn ◄── 9. Sai lầm hay gặp
```

---

## 1. Bài toán: sơ đồ 20 cột bị lệch

### 1.1. Tình huống

SEAT-02 yêu cầu lệnh `seat map <eventId>` in sơ đồ như sau ([backlog](../../TicketHub-M0-Backlog.md)):

```
    1 2 3 4 5 6
A   . . X X . .
B   . H H . . .
```

Một bản đầu tiên (gọi là **V0**) được viết nhanh, thêm cả dòng tổng kết, và chạy đúng với ví dụ 6 cột trong backlog:

```java
static void printMap(Seat[][] g) {
  // in tiêu đề: số cột
  System.out.print("    ");
  for (int i = 0; i < g[0].length; i++) {
    System.out.print(i + 1);
    if (i < g[0].length - 1) System.out.print(" ");
  }
  System.out.println();
  int a = 0, h = 0, b = 0;
  // in từng hàng
  for (int i = 0; i < g.length; i++) {
    String s = "";
    s = s + (char) ('A' + i) + "   ";
    for (int j = 0; j < g[i].length; j++) {
      if (g[i][j].status() == SeatStatus.AVAILABLE) {
        s = s + ".";
        a++;
      } else if (g[i][j].status() == SeatStatus.HELD) {
        s = s + "H";
        h++;
      } else {
        s = s + "X";
        b++;
      }
      if (j < g[i].length - 1) s = s + " ";
    }
    System.out.println(s);
  }
  // in tổng kết
  System.out.println("Trống: " + a + " | Đang giữ: " + h + " | Đã bán: " + b);
}
```

Nhưng **Rock Night** có 20 cột. Mình chạy V0 với một sơ đồ 2 hàng × 12 cột (A10 đang giữ, A11 đã bán, B2 đang giữ):

```
    1 2 3 4 5 6 7 8 9 10 11 12
A   . . . . . . . . . H X .
B   . H . . . . . . . . . .
Trống: 21 | Đang giữ: 2 | Đã bán: 1
```

Từ cột 10, số cột có hai chữ số, còn ký hiệu ghế chỉ có một, nên mỗi cột sau đó lệch thêm một ký tự. `H` của A10 còn nằm dưới chữ số đầu của `10`, nhưng `X` của A11 đã rơi vào khoảng trống giữa `10` và `11`, còn ô A12 nằm dưới số `11`. Với 20 cột, ô cột 20 nằm lệch sang trái 10 ký tự so với số `20` trên tiêu đề (mình đã tính bằng code). Người dùng nhìn sơ đồ sẽ chọn nhầm ghế.

### 1.2. Cách ngây thơ: sửa thẳng vào V0

Muốn canh cột, ta phải đổi độ rộng mỗi ô ở **hai** chỗ (vòng lặp tiêu đề và vòng lặp hàng), mỗi chỗ đang trộn với logic khác: vòng tiêu đề tự in ra màn hình, vòng hàng vừa tạo chuỗi vừa đếm ghế. Sửa thẳng nghĩa là:

- Thêm `if` tính độ rộng vào giữa một method 31 dòng đã có 7 điểm rẽ nhánh.
- Không có test nào để biết dòng tổng kết có bị ảnh hưởng không.
- Kiểm tra kết quả bằng mắt, vì method in thẳng ra `System.out`.

Code vẫn chạy được, nhưng mỗi lần sửa như vậy, method lại khó sửa hơn cho lần sau. Đó là cách một codebase "mục" dần: không ai cố ý làm hỏng, chỉ là mỗi thay đổi nhỏ đều được nhét vào chỗ dễ nhét nhất.

### 1.3. Cách của bài này

Kent Beck có một câu hay được trích:

> "Làm cho thay đổi trở nên dễ (cảnh báo: việc này có thể khó), rồi thực hiện thay đổi dễ đó."

Nghĩa là: **trước** khi thêm tính năng canh cột, ta sắp xếp lại V0 (không đổi hành vi) cho tới khi "độ rộng ô" chỉ còn nằm ở một hai chỗ rõ ràng. Sau đó thêm tính năng chỉ mất vài dòng. Mục 5 làm đúng như vậy, qua 7 bước, mỗi bước có code và test.

**Ví dụ đời thường:** đầu bếp chuẩn bị một bữa tiệc không nấu ngay trong căn bếp bừa bộn. Họ dọn bàn, xếp dụng cụ vào đúng chỗ, sơ chế nguyên liệu trước (dân bếp gọi là *mise en place*). Thời gian dọn được trả lại gấp nhiều lần lúc nấu thật. Và quan trọng: lúc dọn, họ **không nấu**; lúc nấu, họ **không dọn**.

---

## 2. Refactoring là gì?

### 2.1. Định nghĩa

Martin Fowler (cuốn *Refactoring*) định nghĩa:

> **Refactoring** là thay đổi **cấu trúc bên trong** của phần mềm để nó dễ hiểu hơn và rẻ hơn khi sửa, **mà không làm thay đổi hành vi quan sát được** của nó.

Hai vế đều quan trọng. Thiếu vế đầu (dễ hiểu hơn) thì chỉ là xáo trộn code. Thiếu vế sau (không đổi hành vi) thì là sửa lỗi hoặc thêm tính năng, dù bạn gọi nó là gì.

### 2.2. Hai chiếc mũ

Kent Beck mô tả lập trình viên luôn đội **một trong hai** chiếc mũ:

| | 🎩 Mũ **thêm tính năng** | 🧹 Mũ **refactor** |
|---|---|---|
| Làm gì | Thêm hành vi mới, sửa hành vi sai | Đổi cấu trúc, giữ nguyên hành vi |
| Test | **Thêm** test mới (thường đỏ trước) | **Không** thêm, không sửa test; test luôn **xanh** |
| Commit | `feat:`, `fix:` | `refactor:` |

Bạn có thể đổi mũ nhiều lần trong một giờ, nhưng **không bao giờ đội cả hai cùng lúc**. Lý do rất thực tế: nếu vừa đổi cấu trúc vừa thêm hành vi mà test đỏ, bạn không biết lỗi do phần nào. Còn nếu chỉ đội mũ refactor, test đỏ nghĩa là chắc chắn bạn vừa làm hỏng thứ gì đó.

### 2.3. Phân biệt với những việc trông giống

| Việc | Đổi hành vi quan sát được? | Có phải refactoring? |
|---|---|---|
| Đổi tên `cnt` thành `availableCount` | Không | ✅ Có |
| Tách 31 dòng thành 5 method | Không | ✅ Có |
| Sửa `number()` thành `number() - 1` (lỗi lệch một ở [G1.07](07-ide-debugger.md)) | **Có**, kết quả đổi | ❌ Là sửa lỗi (`fix:`) |
| Canh cột 2 chữ số | **Có**, chuỗi in ra đổi | ❌ Là tính năng (`feat:`) |
| Thay nối chuỗi trong vòng lặp bằng `StringBuilder` để chạy nhanh hơn | Không | Về kỹ thuật là giữ hành vi, nhưng **mục đích** là hiệu năng. Fowler tách riêng thành "tối ưu hiệu năng"; commit là `perf:` |
| Viết lại toàn bộ module từ đầu | Thường là có (khó giữ y nguyên) | ❌ Là viết lại, rủi ro cao hơn nhiều |

### 2.4. "Hành vi quan sát được" gồm những gì?

Đầu ra (giá trị trả về, chữ in ra), exception ném ra, và tác dụng phụ (trạng thái thay đổi, file ghi ra). Thông thường **không** gồm thời gian chạy và lượng bộ nhớ.

Ranh giới đôi khi rất mảnh. Ví dụ thật: V0 in bằng `System.out.println`, và trên Windows `println` kết thúc dòng bằng `\r\n` (mình đã kiểm tra: `System.lineSeparator()` trên Windows trả về 2 byte 13, 10; trên Linux chỉ là 1 byte 10). Nếu khi refactor bạn đổi sang dựng một `String` nối bằng `"\n"` rồi `print` một lần, chữ trên màn hình trông giống hệt, nhưng **byte** in ra đã khác. Có phải đổi hành vi không? Với người nhìn terminal thì không; với một script đọc output của bạn thì có thể có. Đây là lý do mục 5 giữ nguyên `println` cho từng dòng, và là lý do test khóa hành vi phải được viết **trước**: nó buộc bạn quyết định rõ cái gì được coi là hành vi.

> ✅ **Tự kiểm tra 2:** Thay đổi nào là refactoring? (a) Đổi thông điệp lỗi từ `Thiếu tham số` thành `Cú pháp: seat hold <eventId> <mã ghế>...`. (b) Chuyển method `symbolOf` từ `TicketHubApp` sang class mới `SeatMapPrinter`, mọi chỗ gọi được cập nhật. (c) Thêm `default -> '?'` vào `switch` trên `SeatStatus` dù mọi trạng thái đã được xử lý.
> <details><summary>Đáp án</summary>(a) Không: chữ in ra cho người dùng đổi, đó là hành vi quan sát được. (b) Có: đây là kỹ thuật <b>Move Function</b>, hành vi không đổi. (c) Về hành vi hiện tại thì không đổi gì (nhánh <code>default</code> không bao giờ chạy), nên có thể coi là refactoring, nhưng là refactoring <b>làm xấu đi</b>: nó tắt cơ chế trình biên dịch báo lỗi khi thêm trạng thái mới (mục 3.3). Refactoring phải làm code tốt hơn, không chỉ "không đổi hành vi".</details>

---

## 3. Code smell: dấu hiệu code "có mùi"

### 3.1. Smell là gì?

**Code smell** (mùi code) là một **dấu hiệu bề mặt** cho thấy thiết kế bên dưới có thể có vấn đề. Thuật ngữ do Kent Beck đặt, và được Fowler hệ thống hóa trong chương 3 cuốn *Refactoring*.

Smell **không phải** bug: code có mùi vẫn có thể chạy đúng. Smell cũng **không phải** luật: thấy mùi thì **xem xét**, không phải lúc nào cũng sửa. Giống như mùi lạ trong bếp: có thể là đồ ăn hỏng, có thể chỉ là mắm. Ngửi thấy thì kiểm tra.

Giá trị lớn nhất của danh mục smell là **cho bạn từ vựng**. Thay vì nói "đoạn này trông kỳ kỳ", bạn nói "đây là Feature Envy, đề xuất Move Function". Người review hiểu ngay, và có sẵn công thức sửa.

### 3.2. Danh mục với ví dụ TicketHub

Tên smell và tên kỹ thuật lấy theo cuốn *Refactoring* bản 2 (2018), giữ nguyên tiếng Anh để bạn tra được.

| Smell | Nhận biết | Ví dụ kiểu TicketHub | Kỹ thuật thường dùng |
|---|---|---|---|
| **Mysterious Name** (tên bí ẩn) | Phải đọc thân hàm mới biết tên nói gì | `printMap(Seat[][] g)`, biến `a`, `h`, `b` trong V0 | Rename Variable, Change Function Declaration |
| **Long Function** (hàm dài) | Phải cuộn, có comment chia đoạn | V0: 31 dòng, ba việc | Extract Function, Split Phase |
| **Duplicated Code** (lặp code) | Hai chỗ cùng một ý | Logic "thêm dấu cách nếu chưa phải ô cuối" ở cả tiêu đề lẫn hàng | Extract Function |
| **Long Parameter List** | Nhiều tham số, dễ truyền nhầm | `hold(eventId, codes, ttlSeconds, customerId, now, strict)` | Introduce Parameter Object |
| **Primitive Obsession** (ám ảnh kiểu nguyên thủy) | Khái niệm nghiệp vụ biểu diễn bằng `String`, `int`, `long` | `String seatCode`, `long priceVnd` | Replace Primitive with Object (mục 3.3) |
| **Data Clumps** (dữ liệu đi thành cụm) | Vài giá trị luôn đi cùng nhau | `(char row, int number)` truyền khắp nơi; `(email, phone)` | Gom thành record: `SeatCode`, `Contact` |
| **Repeated Switches** (switch lặp lại) | Cùng một `switch`/chuỗi `if` theo loại ở nhiều chỗ | `status == AVAILABLE → '.'` trong máy in, trong bộ đếm, sau này trong xuất JSON (DOC-03) | Gom về một hàm; Replace Conditional with Polymorphism |
| **Feature Envy** (ghen tị tính năng) | Method dùng dữ liệu của class khác nhiều hơn của chính nó | Lệnh CLI tự tính `seats[code.row() - 'A'][code.number() - 1]` | Move Function vào `SeatMap` |
| **Message Chains** (chuỗi lời gọi) | `a.b().c().d()` | `event.seatMap().seat(code).status()` trong CLI | Hide Delegate: `event.statusOf(code)` |
| **Shotgun Surgery** (phẫu thuật bằng súng hoa cải) | Một thay đổi nhỏ phải sửa nhiều file | Thêm trạng thái `BLOCKED` phải sửa máy in, bộ đếm, `Seat`, JSON... | Gom các phần cùng thay đổi về một chỗ (Move Function, Combine Functions into Class) |
| **Divergent Change** (thay đổi phân kỳ) | Một class bị sửa vì nhiều lý do không liên quan | `SeatMapPrinter` vừa sửa vì đổi định dạng, vừa sửa vì đổi cách đếm ghế | Split Phase, Extract Class |
| **Global Data** / **Mutable Data** | Dữ liệu dùng chung, ai cũng sửa được | `public static List<Event> EVENTS` trong `TicketHubApp` | Encapsulate Variable; đưa vào repository |
| **Loops** (vòng lặp) | Vòng lặp làm việc mà một pipeline nói rõ hơn | Vòng lặp vừa dựng chuỗi vừa đếm | Split Loop, Replace Loop with Pipeline |
| **Speculative Generality** (tổng quát hóa phòng xa) | Code cho nhu cầu "sau này có thể có" | `interface SeatRenderer` với đúng một cài đặt; hàm đặt tên hàng kiểu `AA`, `AB` khi glossary chỉ cho `A`–`Z` | Inline Function, Collapse Hierarchy, xóa |
| **Comments** (dùng như chất khử mùi) | Comment giải thích một đoạn code khó hiểu | `// in tiêu đề: số cột` trong V0 | Extract Function, lấy comment làm tên |
| **Data Class** | Class chỉ có getter, mọi logic nằm ở nơi khác | Một `Seat` chỉ có `getStatus/setStatus`, còn luật chuyển trạng thái nằm rải rác ở CLI | Move Function vào class (TicketHub đã làm đúng: luật nằm trong `Seat`) |

### 3.3. Ba smell đáng hiểu sâu

**Primitive Obsession: TicketHub đã refactor nó từ đầu.** Nếu mã ghế là `String`, mọi chỗ nhận mã ghế phải tự kiểm tra định dạng (`"A0"`? `"a1"`? `" C3 "`?), và `"A10".compareTo("A2") < 0` cho thứ tự sai. `SeatCode` là kết quả của kỹ thuật **Replace Primitive with Object**: kiểm tra một lần trong constructor, thứ tự đúng trong `compareTo`, và trình biên dịch chặn việc truyền nhầm một `String` bất kỳ. `Money` thay cho `long priceVnd` cũng vậy ([G0.03](../gd0-nen-tang/03-value-object-entity.md)).

**Repeated Switches, và câu hỏi "đặt ở đâu".** Ánh xạ trạng thái → ký hiệu (`.`, `H`, `X`) nên nằm ở **một** chỗ. Có hai phương án:

| Phương án | Ưu | Nhược |
|---|---|---|
| Thêm field vào enum: `AVAILABLE('.')`, gọi `status.symbol()` | Không thể quên ký hiệu khi thêm trạng thái mới | Đưa chuyện **hiển thị CLI** vào `domain`. Sang M3, giao diện web không dùng `.` hay `H`, nhưng domain vẫn mang theo chúng |
| Một hàm `symbolOf(SeatStatus)` trong `cli`, dùng `switch` **không có `default`** | Domain sạch; ký hiệu là việc của tầng hiển thị | Phải có cơ chế nhắc khi thêm trạng thái |

Cơ chế nhắc đó có sẵn trong Java: `switch` **dạng biểu thức** (`return switch ...`) trên enum phải xử lý **đủ** mọi hằng, không thì không biên dịch được. Thêm `BLOCKED` vào `SeatStatus` là trình biên dịch chỉ ra mọi `switch` cần sửa. Biến Shotgun Surgery thành danh sách việc do compiler lập. (Vì thế **không** thêm `default` "cho chắc", như Tự kiểm tra 2c.) Checkstyle của TicketHub có luật `MissingSwitchDefault`, nhưng luật này không kiểm tra `switch` dạng biểu thức; mình đã chạy thử với `symbolOf` ở mục 5 và không bị báo lỗi.

**Message Chains và Middle Man: hai đầu của một sợi dây.** `event.seatMap().seat(code).status()` trong CLI nghĩa là CLI biết `Event` có `SeatMap`, `SeatMap` có `Seat`, `Seat` có `status`. Đổi cấu trúc bên trong `Event` là CLI vỡ. Sửa bằng **Hide Delegate**: `event.statusOf(code)`. Nhưng nếu làm vậy cho **mọi** method, `Event` thành một **Middle Man** (người trung gian) chỉ chuyển tiếp lời gọi. Không có điểm cân bằng cố định; quy tắc thực tế: giấu những gì CLI **không nên biết** (cấu trúc bên trong aggregate, [class diagram](../../architecture/class-diagram-m0.md) mục 3.2), không giấu những gì là khái niệm công khai.

> ✅ **Tự kiểm tra 3:** Gọi tên smell: (a) `void book(String eventId, String seat1, String seat2, String seat3, String email, String phone)`. (b) Trong `BookingPrinter`: `return b.customer().name() + " - " + b.customer().email() + " - " + b.customer().phone();`. (c) Mỗi lần thêm một chính sách giá (DOM-04) phải sửa một `switch (policyType)` ở 3 file.
> <details><summary>Đáp án</summary>(a) Long Parameter List, Primitive Obsession (mã sự kiện, mã ghế là <code>String</code>), Data Clumps (<code>email</code>, <code>phone</code>). Sửa: <code>book(EventId event, List&lt;SeatCode&gt; seats, Contact contact)</code>. (b) Feature Envy và Message Chains: <code>format</code> dùng toàn dữ liệu của <code>Customer</code>. Sửa: Move Function, thêm <code>Customer.displayName()</code>. (c) Repeated Switches dẫn tới Shotgun Surgery. Sửa: Replace Conditional with Polymorphism, mỗi chính sách là một class cài đặt <code>PricingPolicy</code> (đúng thiết kế của DOM-04, [G3.05](../gd3-thiet-ke/05-pattern-behavioral.md)).</details>

---

## 4. Vòng refactor an toàn

### 4.1. Vòng lặp

```
        ┌─────────────────────────────────────────────────┐
        ▼                                                 │
  Test đang XANH ──► Một bước NHỎ ──► Chạy test ──► XANH? ─┤ có: commit (hoặc bước tiếp)
                     (vài phút)                           │
                                                          └ không: HOÀN TÁC bước vừa rồi
                                                                  (đừng debug), chia nhỏ hơn
```

Ba điểm làm nên sự an toàn:

1. **Bắt đầu từ xanh.** Test đang đỏ mà bắt đầu refactor thì không biết đỏ do ai.
2. **Bước nhỏ.** Mỗi bước vài phút, đổi một thứ. Khi test đỏ, lỗi chắc chắn nằm trong vài phút vừa rồi.
3. **Đỏ thì hoàn tác, không debug.** Nghe ngược đời, nhưng hoàn tác (`Ctrl+Z`, hoặc `git restore <file>` về commit xanh gần nhất) tốn 10 giây; debug có thể tốn 30 phút. Sau khi hoàn tác, làm lại bước đó **nhỏ hơn**.

Commit sau mỗi bước xanh (trên nhánh tính năng) biến Git thành nút "lưu game": hỏng thì quay về điểm lưu gần nhất. Khi mở PR, bạn có thể giữ nguyên các commit `refactor:` nhỏ hoặc gộp chúng lại (squash), tùy quy ước của repo ([G1.02](02-git-nang-cao.md)).

### 4.2. Lưới an toàn: test. Chưa có test thì sao?

Refactor mà không có test là **đổi code và cầu nguyện**. TicketHub có test cho domain (`SeatTest`, `SeatTransitionTest`...), nhưng V0 thì chưa có test nào.

Michael Feathers (*Working Effectively with Legacy Code*) đề xuất **characterization test** (test mô tả đặc điểm): một test **ghi lại hành vi hiện tại** của code, **dù hành vi đó đúng hay sai**. Cách viết:

1. Gọi code với một đầu vào cụ thể.
2. Viết một assertion **cố tình sai** (ví dụ mong đợi chuỗi rỗng), chạy, để test báo cho bạn **kết quả thật** là gì.
3. Chép kết quả thật vào assertion. Test xanh.
4. Lặp lại với các đầu vào khác, đặc biệt là các biên (1 ghế, nhiều cột, đủ ba trạng thái).

Kiểu test so sánh toàn bộ đầu ra với một bản ghi sẵn còn được gọi là **golden master**. Với V0, viết trong repo bằng JUnit và AssertJ sẽ trông như sau (mình đã biên dịch và chạy với JUnit 6.1.3, AssertJ 3.27.7, đúng phiên bản trong `pom.xml`: xanh):

```java
@Test
void printsBacklogSampleExactlyAsBefore() {
  Seat[][] seats = grid(2, 6);       // helper tạo sơ đồ toàn ghế trống
  seats[0][2].hold();
  seats[0][2].confirm();
  seats[0][3].hold();
  seats[0][3].confirm();
  seats[1][1].hold();
  seats[1][2].hold();

  String printed = captureStdout(() -> SeatMapPrinter.printMap(seats));

  assertThat(printed.lines())
      .containsExactly(
          "    1 2 3 4 5 6",
          "A   . . X X . .",
          "B   . H H . . .",
          "Trống: 8 | Đang giữ: 2 | Đã bán: 2");
}

private static String captureStdout(Runnable action) {
  PrintStream original = System.out;
  ByteArrayOutputStream buffer = new ByteArrayOutputStream();
  System.setOut(new PrintStream(buffer, true, StandardCharsets.UTF_8));
  try {
    action.run();
  } finally {
    System.setOut(original);
  }
  return buffer.toString(StandardCharsets.UTF_8);
}
```

Hai chi tiết đáng để ý. `captureStdout` phải đổi `System.out` trở lại trong `finally`, không thì mọi test chạy sau sẽ in vào buffer. Và `printed.lines()` tách dòng theo cả `\n` lẫn `\r\n`, nên test chạy giống nhau trên Windows và trên CI Linux. Việc phải **đánh tráo `System.out`** chỉ để test chính là triệu chứng của smell "trộn tính toán với I/O", và bước 1 ở mục 5 sẽ sửa nó.

### 4.3. Công cụ refactor của IDE

IDE thực hiện nhiều kỹ thuật refactor **tự động**, dựa trên cây cú pháp của code (không phải tìm và thay chữ), nên an toàn hơn làm tay nhiều:

| Kỹ thuật | VS Code (Java) | IntelliJ IDEA |
|---|---|---|
| Rename | `F2` | `Shift+F6` |
| Extract Method | Chọn đoạn code → `Ctrl+.` (hoặc `Ctrl+Shift+R`) → **Extract to method** | `Ctrl+Alt+M` |
| Extract Variable | Chọn biểu thức → `Ctrl+.` → **Extract to local variable** | `Ctrl+Alt+V` |
| Extract Constant | Chọn giá trị → `Ctrl+.` → **Extract to constant** | `Ctrl+Alt+C` |
| Inline | `Ctrl+.` (hoặc `Ctrl+Shift+R`) → **Inline** | `Ctrl+Alt+N` |
| Change Signature | Chuột phải → Refactor... (tùy bản extension) | `Ctrl+F6` |
| Move | Kéo thả file trong Explorer (cập nhật package) | `F6` |

Công cụ **không** bảo vệ bạn ở những chỗ code được tham chiếu bằng **chuỗi**. Ví dụ ngay trong repo: `SeatTransitionTest` có `@MethodSource("matrix")`, trỏ tới method `matrix()` bằng tên dạng chuỗi. Đổi tên `matrix()` bằng công cụ của IDE, chuỗi `"matrix"` có thể **không** được đổi theo (tùy IDE có hiểu annotation của JUnit hay không). Code vẫn biên dịch được, và chỉ vỡ lúc **chạy test**. Vì vậy, kể cả khi dùng công cụ tự động: **vẫn chạy test sau mỗi bước**.

---

## 5. Thực hành: refactor `printMap` qua 7 bước

> Nếu muốn tự luyện trước khi xem cách làm, hãy làm **Bài 2** ở mục 7 trước, rồi quay lại so sánh.

### 5.0. Chuẩn bị file lab

Tạo `SeatMapLab.java` ở thư mục **ngoài repo**, mở bằng VS Code. File gồm: các kiểu tối giản (giống domain thật nhưng gọn hơn), method V0 cần refactor, và một bộ kiểm tra khóa hành vi (`check`) viết bằng Java thuần để chạy được bằng `java SeatMapLab.java`, không cần Maven. Các `import` cần cho những bước sau đã có sẵn.

```java
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class SeatMapLab {

  enum SeatStatus { AVAILABLE, HELD, BOOKED }

  record SeatCode(char row, int number) {
    @Override
    public String toString() {
      return String.valueOf(row) + number;
    }
  }

  static final class Seat {
    private final SeatCode code;
    private SeatStatus status = SeatStatus.AVAILABLE;

    Seat(SeatCode code) {
      this.code = code;
    }

    SeatCode code() {
      return code;
    }

    SeatStatus status() {
      return status;
    }

    void hold() {
      status = SeatStatus.HELD;
    }

    void confirm() {
      status = SeatStatus.BOOKED;
    }
  }

  // ======= Code cần refactor: CHỈ SỬA PHẦN NÀY =======
  static void printMap(Seat[][] g) {
    // in tiêu đề: số cột
    System.out.print("    ");
    for (int i = 0; i < g[0].length; i++) {
      System.out.print(i + 1);
      if (i < g[0].length - 1) System.out.print(" ");
    }
    System.out.println();
    int a = 0, h = 0, b = 0;
    // in từng hàng
    for (int i = 0; i < g.length; i++) {
      String s = "";
      s = s + (char) ('A' + i) + "   ";
      for (int j = 0; j < g[i].length; j++) {
        if (g[i][j].status() == SeatStatus.AVAILABLE) {
          s = s + ".";
          a++;
        } else if (g[i][j].status() == SeatStatus.HELD) {
          s = s + "H";
          h++;
        } else {
          s = s + "X";
          b++;
        }
        if (j < g[i].length - 1) s = s + " ";
      }
      System.out.println(s);
    }
    // in tổng kết
    System.out.println("Trống: " + a + " | Đang giữ: " + h + " | Đã bán: " + b);
  }
  // ======= Hết phần cần refactor =======

  static Seat[][] grid(int rows, int cols) {
    Seat[][] seats = new Seat[rows][cols];
    for (int r = 0; r < rows; r++) {
      for (int c = 0; c < cols; c++) {
        seats[r][c] = new Seat(new SeatCode((char) ('A' + r), c + 1));
      }
    }
    return seats;
  }

  static void check(String name, Seat[][] seats, String... expected) {
    PrintStream original = System.out;
    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    System.setOut(new PrintStream(buffer, true, StandardCharsets.UTF_8));
    try {
      printMap(seats);
    } finally {
      System.setOut(original);
    }
    List<String> actual = buffer.toString(StandardCharsets.UTF_8).lines().toList();
    if (!actual.equals(List.of(expected))) {
      throw new AssertionError(name + "\n  mong đợi: " + List.of(expected) + "\n  thực tế:  " + actual);
    }
    System.out.println("OK  " + name);
  }

  public static void main(String[] args) {
    Seat[][] sample = grid(2, 6);
    sample[0][2].hold();
    sample[0][2].confirm();
    sample[0][3].hold();
    sample[0][3].confirm();
    sample[1][1].hold();
    sample[1][2].hold();
    check(
        "sơ đồ mẫu trong backlog",
        sample,
        "    1 2 3 4 5 6",
        "A   . . X X . .",
        "B   . H H . . .",
        "Trống: 8 | Đang giữ: 2 | Đã bán: 2");

    check("sơ đồ 1 ghế", grid(1, 1), "    1", "A   .", "Trống: 1 | Đang giữ: 0 | Đã bán: 0");

    Seat[][] wide = grid(2, 12);
    wide[0][9].hold();
    wide[0][10].hold();
    wide[0][10].confirm();
    wide[1][1].hold();
    check(
        "12 cột (hành vi hiện tại, kể cả chỗ lệch cột)",
        wide,
        "    1 2 3 4 5 6 7 8 9 10 11 12",
        "A   . . . . . . . . . H X .",
        "B   . H . . . . . . . . . .",
        "Trống: 21 | Đang giữ: 2 | Đã bán: 1");
  }
}
```

Chạy `java SeatMapLab.java` (mình đã chạy):

```
OK  sơ đồ mẫu trong backlog
OK  sơ đồ 1 ghế
OK  12 cột (hành vi hiện tại, kể cả chỗ lệch cột)
```

Để ý trường hợp thứ ba: nó **khóa cả hành vi lệch cột**. Characterization test ghi lại hành vi **hiện tại**, không phải hành vi mong muốn. Trong lúc đội mũ refactor, hành vi sai cũng phải được giữ nguyên. Ta sẽ sửa nó ở bước 7, khi đổi sang mũ tính năng.

### 5.1. Đọc V0, liệt kê smell

Trước khi động tay, ghi ra những gì bạn thấy:

| # | Smell | Ở đâu |
|---|---|---|
| S1 | Mysterious Name | `g`, `a`, `h`, `b`, `s`, `i`, `j` |
| S2 | Long Function | 31 dòng (Checkstyle đo), làm 3 việc: tiêu đề, các hàng, tổng kết |
| S3 | Comments dùng như chất khử mùi | `// in tiêu đề`, `// in từng hàng`, `// in tổng kết`: ba tên hàm đang chờ được đặt |
| S4 | Trộn tính toán với I/O | `System.out` khắp nơi; muốn test phải tráo `System.out` |
| S5 | Loops: một vòng làm hai việc | Vòng hàng vừa dựng chuỗi vừa đếm `a`, `h`, `b` |
| S6 | Repeated Switches | Chuỗi `if` theo trạng thái gánh cả ký hiệu lẫn bộ đếm |
| S7 | Duplicated Code | "Thêm dấu cách nếu chưa phải ô cuối" ở cả tiêu đề và hàng |
| S8 | Chuỗi "ma thuật" | `"    "` (4 dấu cách), `"   "` (3 dấu cách): vì sao 4 và 3? |

Checkstyle của TicketHub nghĩ gì về V0? Mình đã chạy (bản 14.4.0, cấu hình của repo): chỉ báo **3** lỗi, hai `NeedBraces` (hai `if` một dòng) và một `MultipleVariableDeclarations` (`int a = 0, h = 0, b = 0;`). Độ dài 31 dòng và cyclomatic complexity 8 đều **dưới** giới hạn (40 và 10). Tám smell ở trên phần lớn là việc của mắt người.

### 5.2. Bước 1: tách tính toán khỏi in ra (Split Phase)

**Smell xử lý:** S4. **Kỹ thuật:** Split Phase (tách hai giai đoạn): giai đoạn 1 dựng danh sách các dòng, giai đoạn 2 in ra.

**Làm thế nào:** đổi mọi `System.out.print(...)` thành việc nối vào chuỗi, mọi `System.out.println(x)` thành `lines.add(x)`, rồi để `printMap` chỉ còn in từng dòng bằng `println`. Giữ `println` từng dòng (không nối `"\n"`) để byte in ra y như cũ (mục 2.4).

```java
static void printMap(Seat[][] g) {
  for (String line : renderMap(g)) {
    System.out.println(line);
  }
}

static List<String> renderMap(Seat[][] g) {
  List<String> lines = new ArrayList<>();
  // in tiêu đề: số cột
  String header = "    ";
  for (int i = 0; i < g[0].length; i++) {
    header = header + (i + 1);
    if (i < g[0].length - 1) header = header + " ";
  }
  lines.add(header);
  int a = 0, h = 0, b = 0;
  // in từng hàng
  for (int i = 0; i < g.length; i++) {
    String s = "";
    s = s + (char) ('A' + i) + "   ";
    for (int j = 0; j < g[i].length; j++) {
      if (g[i][j].status() == SeatStatus.AVAILABLE) {
        s = s + ".";
        a++;
      } else if (g[i][j].status() == SeatStatus.HELD) {
        s = s + "H";
        h++;
      } else {
        s = s + "X";
        b++;
      }
      if (j < g[i].length - 1) s = s + " ";
    }
    lines.add(s);
  }
  // in tổng kết
  lines.add("Trống: " + a + " | Đang giữ: " + h + " | Đã bán: " + b);
  return lines;
}
```

Chạy `check`: 3 OK. Commit: `refactor(cli): split seat map rendering from printing`.

Giờ `renderMap` là một hàm thuần: nhận sơ đồ, trả danh sách dòng, không đụng tới màn hình. Test về sau có thể so `renderMap(...)` trực tiếp, không cần tráo `System.out`.

### 5.3. Bước 2: đặt lại tên, thêm ngoặc nhọn

**Smell xử lý:** S1, và hai lỗi Checkstyle. **Kỹ thuật:** Rename Variable (`F2` trong VS Code, đổi từng biến: `g` → `seats`, `i` → `row`/`col`, `s` → `line`, `a`/`h`/`b` → `available`/`held`/`booked`); Extract Variable cho `int cols` và `SeatStatus status`; tách `int a = 0, h = 0, b = 0;` thành ba dòng; thêm `{}` cho các `if` một dòng.

```java
static void printMap(Seat[][] seats) {
  for (String line : renderMap(seats)) {
    System.out.println(line);
  }
}

static List<String> renderMap(Seat[][] seats) {
  List<String> lines = new ArrayList<>();
  int cols = seats[0].length;
  String header = "    ";
  for (int col = 0; col < cols; col++) {
    header = header + (col + 1);
    if (col < cols - 1) {
      header = header + " ";
    }
  }
  lines.add(header);
  int available = 0;
  int held = 0;
  int booked = 0;
  for (int row = 0; row < seats.length; row++) {
    String line = (char) ('A' + row) + "   ";
    for (int col = 0; col < seats[row].length; col++) {
      SeatStatus status = seats[row][col].status();
      if (status == SeatStatus.AVAILABLE) {
        line = line + ".";
        available++;
      } else if (status == SeatStatus.HELD) {
        line = line + "H";
        held++;
      } else {
        line = line + "X";
        booked++;
      }
      if (col < seats[row].length - 1) {
        line = line + " ";
      }
    }
    lines.add(line);
  }
  lines.add("Trống: " + available + " | Đang giữ: " + held + " | Đã bán: " + booked);
  return lines;
}
```

Chạy `check`: 3 OK. Chỉ đổi tên mà method đã dễ đọc hơn hẳn: `if (status == SeatStatus.HELD) { line = line + "H"; held++; }` tự nói nó làm gì. Hai comment `// in tiêu đề` và `// in từng hàng` đã được bỏ, vì sắp thành tên hàm; comment `// in tổng kết` cũng vậy.

### 5.4. Bước 3: tách vòng lặp (Split Loop)

**Smell xử lý:** S5. **Kỹ thuật:** Split Loop: một vòng lặp làm hai việc thành hai vòng lặp, mỗi vòng một việc.

Đây là bước then chốt mà người mới hay bỏ qua: **chưa tách vòng lặp thì không trích hàm được**. Thử chọn đoạn "dựng một hàng" để Extract Method ở bản bước 2: đoạn đó đang cập nhật ba biến `available`, `held`, `booked` khai báo bên ngoài, và một method Java chỉ trả về được một giá trị. IDE sẽ từ chối, hoặc sinh ra code kỳ quặc.

```java
static void printMap(Seat[][] seats) {
  for (String line : renderMap(seats)) {
    System.out.println(line);
  }
}

static List<String> renderMap(Seat[][] seats) {
  List<String> lines = new ArrayList<>();
  int cols = seats[0].length;
  String header = "    ";
  for (int col = 0; col < cols; col++) {
    header = header + (col + 1);
    if (col < cols - 1) {
      header = header + " ";
    }
  }
  lines.add(header);
  for (int row = 0; row < seats.length; row++) {
    String line = (char) ('A' + row) + "   ";
    for (int col = 0; col < seats[row].length; col++) {
      SeatStatus status = seats[row][col].status();
      if (status == SeatStatus.AVAILABLE) {
        line = line + ".";
      } else if (status == SeatStatus.HELD) {
        line = line + "H";
      } else {
        line = line + "X";
      }
      if (col < seats[row].length - 1) {
        line = line + " ";
      }
    }
    lines.add(line);
  }
  int available = 0;
  int held = 0;
  int booked = 0;
  for (Seat[] seatRow : seats) {
    for (Seat seat : seatRow) {
      SeatStatus status = seat.status();
      if (status == SeatStatus.AVAILABLE) {
        available++;
      } else if (status == SeatStatus.HELD) {
        held++;
      } else {
        booked++;
      }
    }
  }
  lines.add("Trống: " + available + " | Đang giữ: " + held + " | Đã bán: " + booked);
  return lines;
}
```

Chạy `check`: 3 OK.

**Còn hiệu năng?** Giờ ta duyệt sơ đồ **hai lần** thay vì một. Sơ đồ lớn nhất có 26 × 99 = 2.574 ghế; một lần duyệt thêm là vài nghìn phép so sánh, không đo được bằng mắt. Fowler khuyên: refactor cho rõ trước; nếu đo thấy chậm, tối ưu sau, và lúc đó code rõ ràng sẽ dễ tối ưu hơn. Đừng hy sinh sự rõ ràng cho một chi phí chưa đo.

### 5.5. Bước 4: trích hàm (Extract Function)

**Smell xử lý:** S2, S3. **Kỹ thuật:** Extract Function, ba lần: `headerLine`, `rowLine`, `summaryLine`. Trong VS Code: chọn khối code → `Ctrl+.` → **Extract to method**, đặt tên. Tên lấy từ chính những comment đã xóa ở bước 2.

```java
static void printMap(Seat[][] seats) {
  for (String line : renderMap(seats)) {
    System.out.println(line);
  }
}

static List<String> renderMap(Seat[][] seats) {
  List<String> lines = new ArrayList<>();
  lines.add(headerLine(seats[0].length));
  for (int row = 0; row < seats.length; row++) {
    lines.add(rowLine((char) ('A' + row), seats[row]));
  }
  lines.add(summaryLine(seats));
  return lines;
}

private static String headerLine(int cols) {
  String header = "    ";
  for (int col = 0; col < cols; col++) {
    header = header + (col + 1);
    if (col < cols - 1) {
      header = header + " ";
    }
  }
  return header;
}

private static String rowLine(char rowLabel, Seat[] seatRow) {
  String line = rowLabel + "   ";
  for (int col = 0; col < seatRow.length; col++) {
    SeatStatus status = seatRow[col].status();
    if (status == SeatStatus.AVAILABLE) {
      line = line + ".";
    } else if (status == SeatStatus.HELD) {
      line = line + "H";
    } else {
      line = line + "X";
    }
    if (col < seatRow.length - 1) {
      line = line + " ";
    }
  }
  return line;
}

private static String summaryLine(Seat[][] seats) {
  int available = 0;
  int held = 0;
  int booked = 0;
  for (Seat[] seatRow : seats) {
    for (Seat seat : seatRow) {
      SeatStatus status = seat.status();
      if (status == SeatStatus.AVAILABLE) {
        available++;
      } else if (status == SeatStatus.HELD) {
        held++;
      } else {
        booked++;
      }
    }
  }
  return "Trống: " + available + " | Đang giữ: " + held + " | Đã bán: " + booked;
}
```

Chạy `check`: 3 OK. `renderMap` giờ đọc như mục lục: tiêu đề, từng hàng, tổng kết. Đúng **luật bậc thang** ở [G1.08](08-clean-code.md) mục 3.2.

### 5.6. Bước 5: một chỗ duy nhất cho ký hiệu, đếm bằng `EnumMap`

**Smell xử lý:** S6. **Kỹ thuật:** Extract Function (`symbolOf`) và Substitute Algorithm (thay thuật toán đếm bằng một thuật toán rõ hơn).

- Chuỗi `if` trong `rowLine` thành `symbolOf(status)`, viết bằng `switch` dạng biểu thức.
- Ba biến đếm và chuỗi `if` trong `summaryLine` thành `countByStatus`, dùng `EnumMap` (một `Map` có khóa là enum, bên trong là mảng theo thứ tự hằng của enum, nên nhanh và gọn). `merge(status, 1, Integer::sum)` nghĩa là "cộng thêm 1 vào giá trị của khóa này".

```java
static void printMap(Seat[][] seats) {
  for (String line : renderMap(seats)) {
    System.out.println(line);
  }
}

static List<String> renderMap(Seat[][] seats) {
  List<String> lines = new ArrayList<>();
  lines.add(headerLine(seats[0].length));
  for (int row = 0; row < seats.length; row++) {
    lines.add(rowLine((char) ('A' + row), seats[row]));
  }
  lines.add(summaryLine(seats));
  return lines;
}

private static String headerLine(int cols) {
  String header = "    ";
  for (int col = 0; col < cols; col++) {
    header = header + (col + 1);
    if (col < cols - 1) {
      header = header + " ";
    }
  }
  return header;
}

private static String rowLine(char rowLabel, Seat[] seatRow) {
  String line = rowLabel + "   ";
  for (int col = 0; col < seatRow.length; col++) {
    line = line + symbolOf(seatRow[col].status());
    if (col < seatRow.length - 1) {
      line = line + " ";
    }
  }
  return line;
}

static char symbolOf(SeatStatus status) {
  return switch (status) {
    case AVAILABLE -> '.';
    case HELD -> 'H';
    case BOOKED -> 'X';
  };
}

private static String summaryLine(Seat[][] seats) {
  Map<SeatStatus, Integer> counts = countByStatus(seats);
  return "Trống: "
      + counts.get(SeatStatus.AVAILABLE)
      + " | Đang giữ: "
      + counts.get(SeatStatus.HELD)
      + " | Đã bán: "
      + counts.get(SeatStatus.BOOKED);
}

static Map<SeatStatus, Integer> countByStatus(Seat[][] seats) {
  Map<SeatStatus, Integer> counts = new EnumMap<>(SeatStatus.class);
  for (SeatStatus status : SeatStatus.values()) {
    counts.put(status, 0);
  }
  for (Seat[] seatRow : seats) {
    for (Seat seat : seatRow) {
      counts.merge(seat.status(), 1, Integer::sum);
    }
  }
  return counts;
}
```

Chạy `check`: 3 OK.

Một thay đổi tinh tế cần biết: ở V0, nhánh `else` coi **mọi** trạng thái không phải `AVAILABLE` hay `HELD` là `X`. Nếu sau này thêm `BLOCKED`, V0 sẽ lặng lẽ in `X` cho nó (sai mà không ai biết). `symbolOf` thì **không biên dịch được** cho tới khi bạn quyết định ký hiệu của `BLOCKED`. Với ba trạng thái hiện có, hành vi giống hệt; chỉ khác ở một tương lai chưa tồn tại, và khác theo hướng tốt hơn. Refactoring giữ nguyên hành vi trên **mọi đầu vào hiện có thể có**, không hứa gì với những trạng thái chưa được phát minh.

### 5.7. Bước 6: bỏ logic dấu cách tự viết, đặt tên cho chuỗi ma thuật

**Smell xử lý:** S7, S8. **Kỹ thuật:** Substitute Algorithm (dùng `String.join`), Replace Magic Literal (VS Code: chọn `"   "` → `Ctrl+.` → **Extract to constant**).

`String.join(" ", cells)` đặt dấu cách **giữa** các phần tử, nên tự động không có dấu cách thừa ở cuối. Cả hai đoạn `if (col < cols - 1)` biến mất. Hai chuỗi 4 và 3 dấu cách giờ có tên và **quan hệ** rõ ràng: lề tiêu đề = 1 ký tự (chữ hàng) + khoảng cách sau chữ hàng.

```java
private static final String ROW_LABEL_GAP = "   ";
private static final String HEADER_INDENT = " " + ROW_LABEL_GAP;
private static final String CELL_SEPARATOR = " ";

static void printMap(Seat[][] seats) {
  for (String line : renderMap(seats)) {
    System.out.println(line);
  }
}

static List<String> renderMap(Seat[][] seats) {
  List<String> lines = new ArrayList<>();
  lines.add(headerLine(seats[0].length));
  for (int row = 0; row < seats.length; row++) {
    lines.add(rowLine((char) ('A' + row), seats[row]));
  }
  lines.add(summaryLine(seats));
  return lines;
}

private static String headerLine(int cols) {
  List<String> numbers = new ArrayList<>();
  for (int number = 1; number <= cols; number++) {
    numbers.add(String.valueOf(number));
  }
  return HEADER_INDENT + String.join(CELL_SEPARATOR, numbers);
}

private static String rowLine(char rowLabel, Seat[] seatRow) {
  List<String> cells = new ArrayList<>();
  for (Seat seat : seatRow) {
    cells.add(String.valueOf(symbolOf(seat.status())));
  }
  return rowLabel + ROW_LABEL_GAP + String.join(CELL_SEPARATOR, cells);
}

static char symbolOf(SeatStatus status) {
  return switch (status) {
    case AVAILABLE -> '.';
    case HELD -> 'H';
    case BOOKED -> 'X';
  };
}

private static String summaryLine(Seat[][] seats) {
  Map<SeatStatus, Integer> counts = countByStatus(seats);
  return "Trống: %d | Đang giữ: %d | Đã bán: %d"
      .formatted(
          counts.get(SeatStatus.AVAILABLE),
          counts.get(SeatStatus.HELD),
          counts.get(SeatStatus.BOOKED));
}

static Map<SeatStatus, Integer> countByStatus(Seat[][] seats) {
  Map<SeatStatus, Integer> counts = new EnumMap<>(SeatStatus.class);
  for (SeatStatus status : SeatStatus.values()) {
    counts.put(status, 0);
  }
  for (Seat[] seatRow : seats) {
    for (Seat seat : seatRow) {
      counts.merge(seat.status(), 1, Integer::sum);
    }
  }
  return counts;
}
```

Chạy `check`: 3 OK. Mình cũng đã chạy Checkstyle của repo trên phần code này: **0 lỗi**.

### 5.8. Bước 7: đổi mũ, thêm tính năng canh cột

Giờ mới đội mũ tính năng. Theo đúng thứ tự: **test trước**.

**7a. Sửa test cho hành vi mới (đỏ).** Ta quyết định: mỗi ô rộng bằng số chữ số của cột lớn nhất, canh phải. Sửa trường hợp 12 cột trong `main`:

```java
check(
    "12 cột (canh theo cột 2 chữ số)",
    wide,
    "     1  2  3  4  5  6  7  8  9 10 11 12",
    "A    .  .  .  .  .  .  .  .  .  H  X  .",
    "B    .  H  .  .  .  .  .  .  .  .  .  .",
    "Trống: 21 | Đang giữ: 2 | Đã bán: 1");
```

Chạy: hai trường hợp đầu OK, trường hợp này ném `AssertionError` với dòng `mong đợi` và `thực tế` khác nhau. Đỏ, đúng như mong đợi. Để ý hai trường hợp 6 cột và 1 cột **không đổi**: cột lớn nhất chỉ có 1 chữ số, nên độ rộng ô vẫn là 1.

**7b. Thay đổi dễ.** Nhờ 6 bước trước, "độ rộng ô" chỉ ảnh hưởng đúng hai hàm `headerLine` và `rowLine`. Ta tính `cellWidth` một lần trong `renderMap`, truyền xuống, và thêm `padLeft`:

```java
private static final String ROW_LABEL_GAP = "   ";
private static final String HEADER_INDENT = " " + ROW_LABEL_GAP;
private static final String CELL_SEPARATOR = " ";

static void printMap(Seat[][] seats) {
  for (String line : renderMap(seats)) {
    System.out.println(line);
  }
}

static List<String> renderMap(Seat[][] seats) {
  int cols = seats[0].length;
  int cellWidth = String.valueOf(cols).length();
  List<String> lines = new ArrayList<>();
  lines.add(headerLine(cols, cellWidth));
  for (int row = 0; row < seats.length; row++) {
    lines.add(rowLine((char) ('A' + row), seats[row], cellWidth));
  }
  lines.add(summaryLine(seats));
  return lines;
}

private static String headerLine(int cols, int cellWidth) {
  List<String> numbers = new ArrayList<>();
  for (int number = 1; number <= cols; number++) {
    numbers.add(padLeft(String.valueOf(number), cellWidth));
  }
  return HEADER_INDENT + String.join(CELL_SEPARATOR, numbers);
}

private static String rowLine(char rowLabel, Seat[] seatRow, int cellWidth) {
  List<String> cells = new ArrayList<>();
  for (Seat seat : seatRow) {
    cells.add(padLeft(String.valueOf(symbolOf(seat.status())), cellWidth));
  }
  return rowLabel + ROW_LABEL_GAP + String.join(CELL_SEPARATOR, cells);
}

private static String padLeft(String text, int width) {
  return " ".repeat(width - text.length()) + text;
}

static char symbolOf(SeatStatus status) {
  return switch (status) {
    case AVAILABLE -> '.';
    case HELD -> 'H';
    case BOOKED -> 'X';
  };
}

private static String summaryLine(Seat[][] seats) {
  Map<SeatStatus, Integer> counts = countByStatus(seats);
  return "Trống: %d | Đang giữ: %d | Đã bán: %d"
      .formatted(
          counts.get(SeatStatus.AVAILABLE),
          counts.get(SeatStatus.HELD),
          counts.get(SeatStatus.BOOKED));
}

static Map<SeatStatus, Integer> countByStatus(Seat[][] seats) {
  Map<SeatStatus, Integer> counts = new EnumMap<>(SeatStatus.class);
  for (SeatStatus status : SeatStatus.values()) {
    counts.put(status, 0);
  }
  for (Seat[] seatRow : seats) {
    for (Seat seat : seatRow) {
      counts.merge(seat.status(), 1, Integer::sum);
    }
  }
  return counts;
}
```

Chạy: 3 OK. Commit: `feat(cli): align seat map columns for two-digit numbers`.

So sánh với mục 1.2: thay vì nhét `if` vào giữa 31 dòng rối, thay đổi gồm **một biến** (`cellWidth`), **một hàm mới 3 dòng** (`padLeft`), và **hai lời gọi** `padLeft(...)`. Phần tổng kết không bị đụng tới, và bạn biết chắc điều đó, vì nó nằm trong hàm riêng.

### 5.9. Nhìn lại

| | V0 | Sau bước 6 |
|---|---|---|
| Method dài nhất | `printMap`: 31 dòng | `countByStatus`: 12 dòng |
| Cyclomatic complexity lớn nhất | 8 | 4 (`symbolOf` và `countByStatus`) |
| Lỗi Checkstyle của repo | 3 | 0 |
| Test được mà không tráo `System.out`? | Không | Có (`renderMap` trả `List<String>`) |
| Chỗ phải sửa khi đổi độ rộng ô | Hai vòng lặp lẫn trong logic khác | Hai hàm, mỗi hàm 7 dòng |
| Chỗ phải sửa khi thêm trạng thái ghế | Hai chuỗi `if` (và lặng lẽ sai nếu quên) | Compiler chỉ ra `symbolOf` |

(Số đo từ Checkstyle với giới hạn hạ xuống 1 để in ra giá trị thật.)

Lịch sử commit của cả quá trình, nếu làm trên nhánh của SEAT-02:

```
refactor(cli): split seat map rendering from printing
refactor(cli): rename variables in seat map rendering
refactor(cli): split rendering loop from seat counting
refactor(cli): extract header, row and summary lines
refactor(cli): map seat status to symbol in one place
refactor(cli): use string join and named spacing constants
feat(cli): align seat map columns for two-digit numbers
```

Người review đọc sáu commit đầu với một câu hỏi duy nhất: "test có bị sửa không?" (không), và tập trung suy nghĩ vào commit cuối, commit duy nhất có hành vi mới.

---

## 6. Khi nào refactor, khi nào không?

### 6.1. Thời điểm tốt

| Thời điểm | Mô tả | TicketHub |
|---|---|---|
| **Chuẩn bị** (preparatory) | Sắp thêm tính năng mà cấu trúc hiện tại làm nó khó: dọn trước | Mục 5: dọn `printMap` trước khi canh cột |
| **Để hiểu** (comprehension) | Đọc code khó hiểu: đổi tên, trích hàm ngay khi vừa hiểu ra, để người sau không phải hiểu lại | Đọc lại code SEAT-01 sau hai tuần |
| **Nhặt rác** (litter-pickup) | Đi ngang qua thấy rác nhỏ: dọn luôn nếu nhanh, ghi issue nếu lớn. "Quy tắc hướng đạo sinh": rời chỗ cắm trại sạch hơn lúc đến | Thấy một tên biến `t` khi đang sửa chỗ khác |
| **Bước refactor của TDD** | Red → green → **refactor**: test vừa xanh là lúc dọn code vừa viết vội ([G5.02](../gd5-kiem-thu/02-tdd.md)) | Mọi story |
| **Quy tắc ba lần** | Lần đầu viết; lần hai thấy lặp thì nhăn mặt nhưng chép; lần ba thì trích ra | Lần thứ ba thấy `row - 'A'` thì gom vào một hàm của `SeatMap` |

Fowler nhấn mạnh: refactoring nên là việc **thường xuyên, nhỏ, gắn với việc đang làm**, không phải một "story refactor" riêng xin thời gian mỗi quý.

### 6.2. Khi không nên

- **Không có test và không viết được test** trong thời gian hợp lý: rủi ro lớn hơn lợi ích. Ít nhất viết characterization test trước.
- **Code sắp bị bỏ**, hoặc phần đó không ai đụng tới: dọn cũng không ai hưởng.
- **Sát deadline và phần đó không nằm trên đường đi của thay đổi**: ghi lại thành issue nợ kỹ thuật ([G10.03](../gd10-ky-nang-mem/03-trade-off-tech-debt.md)).
- **Chỉ vì khác "gu"**: không chỉ ra được smell cụ thể nào thì đừng refactor code người khác.
- **Viết lại sẽ rẻ hơn**: khi code quá rối và có đặc tả rõ, đôi khi viết lại (có test làm chuẩn) nhanh hơn refactor từng bước. Đây là quyết định hiếm và cần cân nhắc kỹ.

### 6.3. Refactor lớn

Đổi kiến trúc (tách module, đổi cách lưu dữ liệu) không làm trong một bước được. Nguyên tắc vẫn y hệt mục 4: **chuỗi bước nhỏ, mỗi bước merge được, test luôn xanh**. Hai kỹ thuật bạn sẽ gặp ở các mốc sau:

- **Parallel change** (còn gọi là expand–contract): muốn đổi chữ ký một method mà nhiều nơi dùng, đầu tiên **thêm** method mới bên cạnh (expand), chuyển dần từng nơi gọi sang, rồi **xóa** method cũ (contract). Ở mọi thời điểm, code biên dịch và test xanh.
- **Strangler Fig** (cây sung bóp nghẹt): xây phần mới bên cạnh phần cũ, chuyển dần từng chức năng, cuối cùng bỏ phần cũ ([G3.08](../gd3-thiet-ke/08-monolith-microservices.md)). DOM-05 là phiên bản nhỏ của ý này: tách dần logic từ CLI sang `domain` và `application`.

---

## 7. Luyện tập

Quy tắc tự học: kẹt quá 20 phút thì mở gợi ý; vẫn kẹt mới mở lời giải.

**Bài 1. Ngửi mùi.** Đoạn sau là trích đoạn (không biên dịch được một mình). Liệt kê **ít nhất 6** smell, mỗi smell kèm dòng code và kỹ thuật sửa.

```java
public final class BookingCli {
  public static List<Booking> BOOKINGS = new ArrayList<>();

  public void confirm(String e, String h, String customerId, String email, String phone, boolean sms) {
    Event ev = repo.find(e);
    if (ev.seatMap().seat(ev.hold(h).seats().get(0)).status() == SeatStatus.HELD) {
      Booking b = ev.confirm(h, Instant.now());
      BOOKINGS.add(b);
      // gửi thông báo
      String msg = "Khách " + customerId + " (" + email + ", " + phone + ") đã đặt " + b.seats();
      if (sms) { smsGateway.send(phone, msg); } else { mailer.send(email, msg); }
    }
  }
}
```

**Bài 2. Tự refactor `printMap`.** Bắt đầu từ file lab ở mục 5.0, **không nhìn mục 5**, tự refactor V0 cho tới khi: không method nào quá 15 dòng; tính toán tách khỏi in ra; chỉ một chỗ ánh xạ trạng thái → ký hiệu; không còn biến một chữ cái (trừ chỉ số vòng lặp ngắn). Sau **mỗi** bước, chạy `java SeatMapLab.java` và phải thấy 3 dòng `OK`. Rồi đổi mũ, làm tính năng canh cột ở mục 5.8 theo kiểu test trước.

Tự đối chiếu: số bước bạn đã làm; có bước nào phải hoàn tác không; bản cuối của bạn khác mục 5.7 ở đâu, và vì sao.

**Bài 3. Viết characterization test cho code lạ.** Bạn gặp hàm sau trong một PR cũ, không có test, không có comment:

```java
static String label(int n) {
  if (n <= 0) return "";
  String s = "";
  while (n > 0) {
    n--;
    s = (char) ('A' + n % 26) + s;
    n /= 26;
  }
  return s;
}
```

(a) Không chạy, đoán kết quả cho `n` = 1, 26, 27, 0. (b) Viết characterization test bằng cách **cho máy chạy** (assertion cố tình sai, đọc kết quả thật, chép lại) với ít nhất 8 giá trị, gồm cả biên. (c) Đọc glossary mục 2 về mã ghế. Hàm này có mùi gì? Bạn sẽ đề xuất gì trong review?

**Bài 4. Phân loại.** Với mỗi thay đổi, nói nó là refactoring, sửa lỗi, tính năng hay tối ưu hiệu năng, và commit type tương ứng: (a) Đổi tên `cnt` thành `availableCount` bằng `F2`. (b) `seat(code)` ném `SeatNotFoundException` thay vì để lọt `ArrayIndexOutOfBoundsException`. (c) Chuyển `symbolOf` từ `TicketHubApp` sang `SeatMapPrinter`. (d) Đổi `renderMap` trả `String` nối bằng `"\n"`, `printMap` gọi `System.out.print` một lần. (e) Thay `String line = ...; line = line + ...` trong vòng lặp bằng `StringBuilder` sau khi đo thấy in sơ đồ 26 × 99 mất 2 giây.

<details>
<summary>💡 Gợi ý</summary>

- **Bài 1:** đi lần lượt qua bảng ở mục 3.2 và hỏi "có cái này không?". Đừng quên `Instant.now()` ([G1.08](08-clean-code.md) mục 4.4) và comment.
- **Bài 2:** nếu kẹt ở chỗ trích hàm cho một hàng, đọc lại lý do ở mục 5.4.
- **Bài 3:** hàm này giống cách Excel đặt tên cột.
- **Bài 4:** câu (d) là câu bẫy. Đọc lại mục 2.4.

</details>

<details>
<summary>🔑 Lời giải</summary>

**Bài 1.**

| Smell | Ở đâu | Sửa |
|---|---|---|
| Global Data, Mutable Data | `public static List<Booking> BOOKINGS` | Đưa vào `BookingRepository`, inject qua constructor |
| Long Parameter List, Primitive Obsession | 6 tham số, toàn `String` cho ID | `HoldId`, `CustomerId` (class diagram mục 3.5); gom tham số |
| Data Clumps | `email`, `phone` luôn đi cùng nhau | `record Contact(String email, String phone)` |
| Flag Argument (tham số boolean) | `boolean sms` | Tách hai method, hoặc đối tượng `Notifier` có hai cài đặt |
| Mysterious Name | `e`, `h`, `ev`, `b` | Rename |
| Message Chains | `ev.seatMap().seat(ev.hold(h).seats().get(0)).status()` | Hide Delegate: để `Event.confirm` tự kiểm tra; CLI không cần biết cấu trúc trong aggregate |
| Feature Envy, logic nghiệp vụ trong CLI | CLI tự kiểm tra trạng thái ghế, và **chỉ ghế đầu tiên** (một bug ẩn) | Luật thuộc `Event.confirm` (SEAT-04) |
| Comments | `// gửi thông báo` | Extract Function `notifyCustomer(...)` |
| Phụ thuộc ẩn vào đồng hồ | `Instant.now()` | Lấy `now` từ `Clock` được inject |
| Long Function (nhiều việc) | Tìm sự kiện, kiểm tra, xác nhận, lưu, soạn tin, gửi | Lệnh CLI gọi một use case `ConfirmBooking` (DOM-05) |

Để ý: đặt tên và gỡ Message Chains xong, bug "chỉ kiểm tra ghế đầu tiên" lộ ra rất rõ. Refactoring hay làm lộ bug, và khi đó bạn **đổi mũ**: ghi lại, viết test đỏ, sửa trong một commit `fix:` riêng.

**Bài 2.** Không có đáp án duy nhất. Những điểm nên có: bước "tách tính toán khỏi in ra" làm sớm; Split Loop trước khi trích hàm cho một hàng; `switch` dạng biểu thức không `default`; giữ `println` từng dòng. Nếu bạn phải hoàn tác một bước, đó là dấu hiệu tốt (bạn đã làm đúng vòng lặp ở mục 4.1), không phải thất bại.

**Bài 3.** (a) `1 → "A"`, `26 → "Z"`, `27 → "AA"`, `0 → ""`. (b) Kết quả thật (mình đã chạy):

| n | -1 | 0 | 1 | 2 | 26 | 27 | 52 | 53 | 702 | 703 |
|---|---|---|---|---|---|---|---|---|---|---|
| `label(n)` | `""` | `""` | `"A"` | `"B"` | `"Z"` | `"AA"` | `"AZ"` | `"BA"` | `"ZZ"` | `"AAA"` |

Characterization test ghi lại **cả** `-1 → ""` và `0 → ""`, dù có thể đó là hành vi đáng ngờ (một số âm lặng lẽ thành chuỗi rỗng). Quyết định có phải lỗi không là chuyện **sau**, khi đổi mũ.

(c) Glossary quy định hàng ghế chỉ từ `A` đến `Z`, và `SeatCode` kiểm tra đúng điều đó. Hàm này hỗ trợ `AA`, `AAA`... cho một nhu cầu **không tồn tại**: smell **Speculative Generality**. Thêm nữa, nó dùng tham số đầu vào `n` làm biến đếm (sửa tham số), tên `label`/`n`/`s` không nói gì. Đề xuất trong review: nếu không có chỗ nào cần hàng quá Z, **xóa** hàm và dùng `(char) ('A' + index)` hoặc tốt hơn, lấy chữ hàng từ chính `SeatCode` của ghế. Code tốt nhất là code không cần viết.

**Bài 4.** (a) Refactoring, `refactor:`. (b) Sửa lỗi (exception ném ra là hành vi quan sát được), `fix:`. (c) Refactoring (Move Function), `refactor:`. (d) **Không hẳn** là refactoring: trên Windows, byte in ra đổi từ `\r\n` sang `\n`. Nếu nhóm quyết định ký tự xuống dòng không phải hành vi cần giữ thì có thể coi là refactoring, nhưng quyết định đó phải được nói ra (và test phải phản ánh nó), không để lọt vào im lặng. (e) Tối ưu hiệu năng, `perf:`. Hành vi giữ nguyên nhưng mục đích khác, và vì có **số đo** trước nên đây là tối ưu đúng cách.

</details>

---

## 8. Áp dụng vào TicketHub: SEAT-02

[SEAT-02](../../TicketHub-M0-Backlog.md) chỉ có hai acceptance criteria: in lưới với `.`, `H`, `X`, và có số cột, chữ hàng ở viền. Phần dưới đây là các quyết định khi đưa bài lab vào code thật. Code lab ở mục 5 dùng `Seat[][]` cho gọn; code thật đọc từ `SeatMap` của `Event`, nên bạn sẽ phải tự viết lại phần lấy dữ liệu.

**Quyết định 1: máy in nằm ở `cli`, không ở `domain`.** Ký hiệu `.`, `H`, `X` và cách canh cột là chuyện hiển thị trên terminal. Sang M3, giao diện web sẽ hiển thị khác hẳn, trong khi domain được dùng lại nguyên vẹn. Phương án đã cân nhắc: thêm `symbol` vào `SeatStatus` (mục 3.3), loại vì kéo chuyện hiển thị vào domain.

**Quyết định 2: tách "dựng các dòng" khỏi "in ra" ngay từ đầu.** Đừng viết V0 rồi mới refactor như bài lab. Hàm dựng trả `List<String>` (hoặc `String`) để test so sánh trực tiếp; phần in dùng `PrintWriter` của picocli (`spec.commandLine().getOut()`, như `TicketHubApp.call()` đang làm), để `TicketHubAppTest` bắt được output bằng `cmd.setOut(...)` mà không phải tráo `System.out`.

**Quyết định 3: máy in chỉ cần biết số hàng, số cột và trạng thái từng ô.** Nó không nên tự tính `row - 'A'` hay `number - 1` (Feature Envy với `SeatMap`, và là nơi lỗi lệch một của [G1.07](07-ide-debugger.md) hay xuất hiện). Hỏi `SeatMap` bằng `SeatCode`, hoặc để `SeatMap` cung cấp cách duyệt theo hàng.

**Quyết định 4: canh cột cho sơ đồ 20 cột ngay trong SEAT-02.** Backlog chỉ đưa ví dụ 6 cột, nhưng lệnh `event create` ví dụ dùng `--cols 20`. Ghi rõ trong PR rằng bạn đã chọn "độ rộng ô = số chữ số của cột lớn nhất".

**Test cần có:**

| # | Given | When | Then |
|---|---|---|---|
| 1 | Sơ đồ 2 × 6 như backlog | Dựng sơ đồ | Đúng 3 dòng như backlog (kể cả dòng tiêu đề) |
| 2 | Sơ đồ 1 × 1 | Dựng | `"    1"`, `"A   ."` |
| 3 | Sơ đồ có cả ba trạng thái | Dựng | Mỗi ô đúng ký hiệu; ánh xạ nằm ở một hàm |
| 4 | Sơ đồ 10 × 20 | Dựng | Cột 10–20 thẳng hàng với ký hiệu bên dưới |
| 5 | Lệnh `seat map` với mã sự kiện không tồn tại | Chạy lệnh qua `TicketHubAppTest` | Exit code khác 0, thông báo `EventNotFoundException` (glossary) |

**Ghi chú cho PR SEAT-02:**

```markdown
### Cấu trúc
- `SeatMapView` (cli) dựng các dòng, tách khỏi phần in ra để test trực tiếp.
- Ký hiệu trạng thái nằm ở một `switch` không có `default`: thêm trạng thái mới thì compiler báo.
- Độ rộng ô = số chữ số của cột lớn nhất, để sơ đồ 20 cột thẳng hàng.

### Commit
- Các commit `refactor:` không đổi test; commit `feat:` cuối thêm test canh cột.
```

---

## 9. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Refactor và thêm tính năng trong cùng một bước | Test đỏ thì không biết do phần nào | Hai mũ, hai loại commit |
| Bước refactor quá lớn | Test đỏ mà không biết vì sao, phải debug | Bước vài phút; đỏ thì hoàn tác, làm lại nhỏ hơn |
| Refactor code chưa có test | "Đổi code và cầu nguyện" | Characterization test trước (mục 4.2) |
| Sửa test trong lúc refactor | Mất lưới an toàn: test xanh vì bạn đã đổi chuẩn | Commit `refactor:` không đụng test; nếu test phải đổi vì gắn vào chi tiết cài đặt, tách thành bước riêng có lý do |
| "Sửa luôn" hành vi sai phát hiện được trong lúc refactor | Trộn hai mũ; characterization test đỏ một cách khó hiểu | Ghi lại, refactor xong rồi đổi mũ, sửa trong commit `fix:` riêng |
| Tin công cụ refactor của IDE tuyệt đối | Tham chiếu bằng chuỗi (`@MethodSource("matrix")`, reflection) không được cập nhật | Vẫn chạy test sau mỗi bước |
| Trích hàm khi vòng lặp còn làm hai việc | Hàm trích ra phải trả nhiều giá trị, code kỳ quặc | Split Loop trước (mục 5.4) |
| Thêm `default` vào `switch` trên enum "cho chắc" | Tắt cơ chế compiler báo khi thêm hằng mới | `switch` dạng biểu thức, không `default` |
| Từ chối Split Loop vì "chạy hai lần chậm hơn" | Tối ưu một chi phí chưa đo, hy sinh sự rõ ràng | Đo trước; tối ưu sau, trong commit `perf:` |
| Refactor theo gu, không chỉ ra smell | Diff lớn, review mệt, không thêm giá trị | Gọi tên smell cụ thể trong mô tả PR |

---

## 10. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Refactoring là gì? Khác viết lại thế nào?</summary>

Refactoring là đổi cấu trúc bên trong để code dễ hiểu và dễ sửa hơn, **không đổi hành vi quan sát được**, làm bằng chuỗi bước nhỏ, mỗi bước test vẫn xanh. Viết lại là bỏ code cũ, làm mới từ đầu: rủi ro cao hơn nhiều vì hành vi cũ (kể cả những hành vi không ai ghi lại) dễ bị mất, và trong suốt thời gian viết lại không giao được giá trị. Refactoring có thể dừng ở bất kỳ bước nào mà code vẫn tốt hơn lúc đầu.

</details>

<details>
<summary><b>Q2.</b> Bạn cần sửa một module cũ không có test. Bạn làm gì?</summary>

Không refactor ngay. Đầu tiên viết characterization test quanh phần sắp đụng tới: gọi code với nhiều đầu vào, ghi lại kết quả thật (kể cả kết quả có vẻ sai), biến chúng thành assertion. Nếu code khó test (phụ thuộc đồng hồ, database, `System.out`), dùng các kỹ thuật tối thiểu và an toàn để tạo "đường nối" (seam): trích phần tính toán ra hàm thuần, truyền phụ thuộc vào thay vì tự tạo. Rồi mới refactor theo vòng bước nhỏ. Sách tham khảo: *Working Effectively with Legacy Code* của Michael Feathers.

</details>

<details>
<summary><b>Q3.</b> Kể tên vài code smell và cách sửa.</summary>

Long Function → Extract Function. Feature Envy → Move Function về class sở hữu dữ liệu. Primitive Obsession → Replace Primitive with Object (ví dụ `SeatCode` thay `String`). Repeated Switches → gom về một chỗ, hoặc Replace Conditional with Polymorphism. Data Clumps → gom thành record. Message Chains → Hide Delegate, nhưng cẩn thận kẻo thành Middle Man. Nên kèm một ví dụ thật mình đã sửa.

</details>

<details>
<summary><b>Q4.</b> Làm sao để biết một refactoring không làm đổi hành vi?</summary>

Bằng test chạy sau mỗi bước nhỏ, và bằng việc commit `refactor:` không sửa test nào. Công cụ refactor tự động của IDE giảm rủi ro (vì làm việc trên cây cú pháp), nhưng không bao quát tham chiếu bằng chuỗi hay reflection. Với code xuất ra nhiều (như sơ đồ ghế), golden master test so sánh toàn bộ đầu ra rất hiệu quả. Và phải xác định trước "hành vi quan sát được" gồm những gì (ví dụ ký tự xuống dòng có tính không).

</details>

<details>
<summary><b>Q5.</b> Refactoring có nên là một task riêng trong sprint không?</summary>

Phần lớn không: refactoring tốt nhất là việc nhỏ, thường xuyên, gắn với tính năng đang làm (dọn trước khi thêm, dọn khi vừa hiểu ra, bước refactor của TDD). Tách thành task riêng dễ bị cắt khi gấp, và làm refactoring thành việc "xin phép". Ngoại lệ là refactoring lớn có rủi ro (đổi kiến trúc), cần được lên kế hoạch, chia bước, và làm minh bạch với nhóm.

</details>

---

## 11. Ôn tập

### 11.1. Tóm tắt

- Refactoring = đổi cấu trúc, **giữ nguyên hành vi quan sát được**, để dễ hiểu và dễ sửa hơn.
- Hai mũ: thêm tính năng (thêm test, `feat:`) và refactor (test không đổi và luôn xanh, `refactor:`). Không đội cả hai cùng lúc.
- Code smell là dấu hiệu, không phải luật; giá trị lớn nhất là từ vựng chung và công thức sửa đi kèm.
- Vòng an toàn: bắt đầu từ xanh → bước nhỏ → chạy test → xanh thì commit, đỏ thì hoàn tác.
- Chưa có test thì viết characterization test, khóa cả hành vi sai; sửa hành vi sai là việc của mũ kia.
- Thứ tự hay dùng cho một hàm dài: Split Phase (tách I/O) → Rename → Split Loop → Extract Function → gom switch → Substitute Algorithm.
- "Làm cho thay đổi trở nên dễ, rồi thực hiện thay đổi dễ đó."

### 11.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Hai vế trong định nghĩa refactoring? | Đổi cấu trúc cho dễ hiểu, dễ sửa; không đổi hành vi quan sát được |
| Test đỏ giữa lúc refactor thì làm gì? | Hoàn tác bước vừa rồi, làm lại nhỏ hơn; không debug |
| Characterization test là gì? | Test ghi lại hành vi hiện tại của code, kể cả hành vi sai |
| Vì sao phải Split Loop trước khi trích hàm cho một hàng? | Vòng lặp đang cập nhật nhiều biến bên ngoài; hàm trích ra chỉ trả được một giá trị |
| Vì sao không thêm `default` vào `switch` trên enum? | Mất cảnh báo của compiler khi thêm hằng mới |
| Công cụ refactor của IDE không bảo vệ được gì? | Tham chiếu bằng chuỗi (ví dụ `@MethodSource("matrix")`), reflection |
| Primitive Obsession trong TicketHub đã được sửa thế nào? | `SeatCode`, `Money` thay cho `String`, `long` |
| Commit type cho tối ưu hiệu năng? | `perf:` |
| Message Chains sửa quá tay thành smell gì? | Middle Man |

### 11.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người chưa học lập trình: **"Vì sao lập trình viên giỏi lại dành thời gian sửa code đang chạy đúng?"** Nếu bạn dùng được ví dụ đầu bếp dọn bếp trước khi nấu, và kể được vì sao canh cột sơ đồ ghế chỉ tốn vài dòng **sau khi** đã dọn, là bạn đã nắm bài.

## Đọc thêm

- Martin Fowler, *Refactoring: Improving the Design of Existing Code* (bản 2, 2018): chương 2 (nguyên tắc, khi nào refactor), chương 3 "Bad Smells in Code" (viết cùng Kent Beck), chương 4 (xây test), các chương sau là danh mục kỹ thuật. Danh mục trực tuyến: refactoring.com/catalog.
- Michael Feathers, *Working Effectively with Legacy Code*: characterization test và cách tạo "đường nối" để test code cũ.
- Kent Beck, *Tidy First?* (2023): sách mỏng về những bước dọn dẹp nhỏ và khi nào nên dọn trước, dọn sau.
- refactoring.guru/refactoring/smells: danh mục smell có hình minh họa, dễ tra.
- Joshua Kerievsky, *Refactoring to Patterns*: khi refactoring dẫn tới (hoặc rời khỏi) một design pattern, nối với [G3.05](../gd3-thiet-ke/05-pattern-behavioral.md).
