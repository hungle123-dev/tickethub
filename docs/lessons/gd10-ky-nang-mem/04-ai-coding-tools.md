# G10.04 — Dùng AI coding tool có kiểm soát

| | |
|---|---|
| **Mức** | 🟢 Cần ngay |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1,5–2 giờ (chạy lại các ví dụ, săn lỗi) |
| **Cần biết trước** | [0.0 Cách học](../00-bat-dau/00-cach-hoc.md) (mục dùng AI) · [G1.10 Code review](../gd1-cong-cu/10-code-review.md) · [G5.01 Unit test](../gd5-kiem-thu/01-unit-test.md) |
| **Dùng cho** | **Mọi story**, đặc biệt story DSA (SEAT) và concurrency (CONC), nơi bạn phải tự viết phần lõi |
| **Roadmap** | GĐ10 — "Dùng AI coding tool có kiểm soát: review output, test kỹ, biết giới hạn" |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** ở mức khái quát một mô hình ngôn ngữ sinh code thế nào, và **vì sao** nó "bịa" (hallucinate) một cách rất tự tin.
2. **Chọn chế độ** phù hợp cho từng việc: chế độ học (bạn viết, AI giải thích và review) hay chế độ làm (AI viết nháp việc bạn đã thành thạo).
3. **Áp dụng quy trình an toàn 5 bước**: hiểu bài toán trước, hỏi có bối cảnh, đọc từng dòng, kiểm chứng bằng compiler và test, tự giải thích được trước khi commit.
4. **Phát hiện** 8 mẫu code Java "trông đúng nhưng sai" mà AI hay sinh ra (đã chạy thử để có kết quả thật), và biết cách bắt từng loại.
5. **Viết test có thể đỏ**: test bắt được code sai, không phải test luôn xanh.
6. **Giữ an toàn**: không đưa secret hay dữ liệu khách hàng vào công cụ AI, cẩn thận với lệnh do AI đề xuất.
7. Tự kiểm tra bằng quy tắc: **bạn phải giải thích được từng dòng mình commit**.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Bên trong: AI sinh code thế nào ──► 3. Vì sao nó bịa
                                                              │
 6. Tám mẫu lỗi đã chạy thử ◄── 5. Quy trình 5 bước ◄── 4. Quy tắc vàng + hai chế độ
       │
       ▼
 7. Hỏi có bối cảnh ──► 8. An toàn và trách nhiệm ──► 9. Luyện tập
                                                         │
 13. Ôn tập ◄── 12. Phỏng vấn ◄── 11. Sai lầm ◄── 10. Áp dụng TicketHub
```

---

## 1. Bài toán: code AI viết, test xanh, rồi kẹt ghế

### 1.1. Tình huống

Bạn đang làm một bản nháp `expireHolds` và nhờ AI: *"Viết hàm nhả các lượt giữ đã hết hạn trong một `List<Hold>`."* Nó trả về ngay:

```java
static void expireHolds(List<Hold> holds, long now) {
  for (Hold h : holds) {
    if (h.expiresAt() <= now) {
      holds.remove(h);
    }
  }
}
```

Gọn, dễ đọc, đúng ý. Bạn viết một test với hai lượt giữ, một hết hạn một còn hạn: **xanh**. Bạn commit.

Đêm Rock Night mở bán, một lệnh xem sơ đồ ghế ném `ConcurrentModificationException`. Ở lần khác, không có exception nào, nhưng một ghế đã hết hạn vẫn hiện `H` mãi và không ai mua được. Mục 6.4 sẽ chạy đoạn code này với ba bộ dữ liệu và cho thấy chính xác vì sao.

### 1.2. Ba cách "ngây thơ"

**Cách A: chép hết, chạy thấy được là xong.** Như trên. "Chạy được với ví dụ của tôi" khác xa "đúng".

**Cách B: cấm tuyệt đối, không bao giờ dùng AI.** Bạn tự đóng cửa với một công cụ mà đồng nghiệp ở công ty đang dùng hằng ngày để tra cứu, giải thích lỗi, review, sinh boilerplate. Sẽ có lúc bạn cần dùng nó; tốt hơn là học cách dùng có kiểm soát ngay từ bây giờ.

**Cách C: dùng AI, nhưng chỉ "nhìn lướt" code nó viết.** Code của AI **trông** rất giống code đúng: đặt tên đẹp, định dạng chuẩn, có comment. Chính vì trông đúng nên lướt qua sẽ không thấy lỗi.

### 1.3. Ý tưởng then chốt

Hình dung bạn có một thực tập sinh: đọc cực nhiều, gõ cực nhanh, luôn trả lời đầy tự tin, nhưng **chưa từng chạy thử code của chính mình**, **chưa đọc tài liệu dự án của bạn**, và **không bao giờ nói "em không chắc"**. Bạn sẽ không để người đó merge thẳng vào `main`. Bạn sẽ đọc từng dòng, chạy test, và hỏi "vì sao em viết thế này?".

AI coding tool đúng là như vậy. Muốn dùng nó an toàn, trước hết cần hiểu nó hoạt động ra sao.

---

## 2. Bên trong: AI sinh code thế nào?

Phần này đơn giản hóa, nhưng đủ để bạn suy luận được khi nào nên nghi ngờ.

### 2.1. Mô hình ngôn ngữ đoán từ tiếp theo

Các công cụ như Claude Code, Copilot, Cursor chạy trên **mô hình ngôn ngữ lớn** (LLM, large language model). Mô hình được huấn luyện trên một lượng rất lớn văn bản, trong đó có rất nhiều code công khai. Nó học được **các mẫu thống kê**: sau chuỗi ký tự này, chuỗi nào hay xuất hiện tiếp.

Khi sinh câu trả lời, nó làm lặp lại một việc: nhìn toàn bộ văn bản hiện có (câu hỏi của bạn cộng phần đã sinh ra), tính xem **mẩu văn bản tiếp theo** (gọi là **token**, thường là một từ hoặc một phần của từ) nào hợp lý, chọn một token, nối vào, rồi lặp lại.

```
Đã có:   "Instant expiresAt = now."
Đoán:    "plus" (rất hợp lý)
Đã có:   "Instant expiresAt = now.plus"
Đoán:    "Minutes" (hợp lý: hàng triệu dòng code có "plusMinutes")
Đã có:   "Instant expiresAt = now.plusMinutes"
Đoán:    "(10);"
```

Mỗi bước đều **hợp lý một cách cục bộ**. Nhưng không có bước nào **tra Javadoc** của `Instant` để kiểm tra `plusMinutes` có tồn tại không. Mục 6.1 cho thấy kết quả.

### 2.2. Năm hệ quả cần nhớ

1. **"Hợp lý" không có nghĩa là "đúng".** Mô hình tối ưu để sinh ra văn bản trông giống văn bản thật. Đúng hay sai là chuyện khác.
2. **Nó chỉ thấy những gì nằm trong ngữ cảnh** (context window, phần văn bản nó được đưa vào: câu hỏi, các file công cụ đọc giúp). Quy ước "đúng `expiresAt` là đã hết hạn" của TicketHub nằm trong bài G0.09; nếu không ai đưa nó vào ngữ cảnh, mô hình không biết.
3. **Kiến thức có điểm cắt.** Mô hình học từ dữ liệu đến một thời điểm. API ra đời sau đó, nó không biết; còn API cũ thì xuất hiện nhiều lần hơn trong dữ liệu huấn luyện. Vì vậy nó hay gợi ý JUnit 4 (`import org.junit.Test`, `@Test(expected = ...)`) trong khi TicketHub dùng JUnit Jupiter (`org.junit.jupiter.api.Test`, `assertThrows`); code đó sẽ không biên dịch được vì JUnit 4 không có trong `pom.xml`.
4. **Hỏi lại có thể ra câu trả lời khác.** Việc chọn token có yếu tố ngẫu nhiên. Đây vừa là nhược điểm (không ổn định), vừa là công cụ: hỏi hai lần mà ra hai đáp án khác nhau là tín hiệu nên nghi ngờ cả hai.
5. **Giọng tự tin không liên quan đến độ chính xác.** Câu trả lời sai được viết trôi chảy y như câu trả lời đúng.

### 2.3. Công cụ "agent": mô hình cộng với công cụ

Các công cụ dạng **agent** (ví dụ Claude Code) không chỉ sinh văn bản. Chúng chạy theo vòng lặp: mô hình đề xuất một hành động (đọc file, chạy lệnh, sửa file), công cụ thực hiện, kết quả được đưa ngược vào ngữ cảnh, mô hình đề xuất bước tiếp theo.

```
  ┌──────────────┐   "chạy ./mvnw test"   ┌──────────────┐
  │   Mô hình    │ ─────────────────────► │  Công cụ     │
  │ (đoán bước   │                        │ (shell, file)│
  │  tiếp theo)  │ ◄───────────────────── │              │
  └──────────────┘   kết quả: 2 test đỏ   └──────────────┘
```

Điều này giúp rất nhiều: agent tự thấy lỗi biên dịch, tự chạy test. Nhưng nó **không** thay được bạn:
- Agent có thể "sửa cho test xanh" bằng cách **làm yếu test** (xóa assert, đổi giá trị mong đợi) thay vì sửa code.
- Test xanh chỉ chứng minh code đúng với **những gì test kiểm tra**. Ai viết test, test kiểm tra gì, vẫn là câu hỏi của bạn.
- Agent chạy lệnh thật trên máy bạn, nên lệnh nó đề xuất cũng phải được đọc trước khi cho phép (mục 8).

---

## 3. Vì sao AI "bịa" (hallucinate)?

**Hallucination** (ảo giác) là khi mô hình sinh ra thông tin sai nhưng trình bày như thật: API không tồn tại, tham số cấu hình bịa, trích dẫn sách không có. Bốn nguồn chính:

| Nguồn | Cơ chế | Ví dụ |
|---|---|---|
| **Trộn mẫu** | Hai mẫu thật ghép thành một thứ không tồn tại | `LocalDateTime.plusMinutes` (có thật) + `Instant` → `Instant.plusMinutes` (không có) |
| **Học cả lỗi phổ biến** | Code công khai chứa nhiều lỗi lặp đi lặp lại; mô hình học chúng như "mẫu hay gặp" | `Math.abs(hash) % n`, so sánh `Integer` bằng `==` |
| **Thiếu ngữ cảnh dự án** | Không biết quy ước riêng của bạn | Viết `now.isAfter(expiresAt)` trong khi TicketHub quy ước "đúng hạn là hết hạn" |
| **Phiên bản cũ chiếm đa số** | Dữ liệu cũ nhiều hơn dữ liệu mới | JUnit 4, cú pháp Spring Boot 2 cho dự án Spring Boot 3 |

Hệ quả thực tế: **lỗi của AI tập trung ở đúng những chỗ khó nhất với người mới**: chi tiết API, trường hợp biên, đồng thời, và quy ước riêng của dự án. Đó cũng chính là những chỗ bài này luyện cho bạn soi kỹ.

---

## 4. Quy tắc vàng và hai chế độ làm việc

### 4.1. Quy tắc vàng

> **Bạn phải giải thích được từng dòng bạn commit, bất kể ai (hay cái gì) viết ra nó.**

"Giải thích được" nghĩa là trả lời được bốn câu cho mỗi dòng quan trọng:
1. Dòng này **làm gì**?
2. **Vì sao** cần nó ở đây? Bỏ đi thì sao?
3. Nó cư xử thế nào ở **trường hợp biên** (rỗng, null, trùng thời điểm, hai thread cùng lúc)?
4. Có **cách khác** không, và vì sao không chọn cách đó?

Commit dưới tên bạn nghĩa là bạn bảo chứng cho nó. Khi phỏng vấn hỏi "vì sao `expireHolds` dừng ngay khi gặp lượt còn hạn mà vẫn đúng?", câu "AI viết vậy" không phải câu trả lời.

### 4.2. Hai chế độ

| | **Chế độ học** | **Chế độ làm** |
|---|---|---|
| Khi nào | Khái niệm mới, story DSA, concurrency | Việc bạn đã thành thạo và tự kiểm chứng được |
| Ai viết code | **Bạn** | AI có thể viết nháp, bạn review như review PR người khác |
| AI dùng để | Giải thích khái niệm, gợi ý hướng, review code bạn viết, liệt kê trường hợp biên, đặt câu hỏi kiểm tra bạn | Boilerplate, cấu hình, thêm test case theo mẫu bạn đã viết, refactor cơ học, tra cứu API |
| Ví dụ TicketHub | SEAT-03 min-heap, SEAT-05 sliding window, CONC-01..03 | Cấu hình YAML cho CI, template tài liệu, đổi tên hàng loạt |

Ở M0, phần lớn TicketHub là **chế độ học**. Bộ bài học này dạy khái niệm và đưa bài tập thay vì viết sẵn code story cũng vì lý do đó: phần vật lộn tự viết chính là lúc bạn học.

Một phép thử nhanh để biết mình đang ở chế độ nào: *"Nếu AI viết sai chỗ này, tôi có tự phát hiện được không?"* Không chắc thì bạn đang ở chế độ học.

---

## 5. Quy trình an toàn 5 bước

```
 1. Hiểu bài toán ──► 2. Hỏi có bối cảnh ──► 3. Đọc từng dòng
   (tự viết test case)                         │
                                               ▼
       5. Tự giải thích, rồi mới commit ◄── 4. Kiểm chứng
                                          (compile, test đỏ→xanh, tài liệu)
```

**Bước 1, hiểu bài toán trước khi hỏi.** Viết ra acceptance criteria và **danh sách test case của chính bạn** (bao gồm trường hợp biên) trước khi nhờ AI. Danh sách này là đặc tả do bạn kiểm soát. Nếu không tự viết được danh sách này, bạn chưa sẵn sàng đánh giá code của AI.

**Bước 2, hỏi có bối cảnh** (mục 7): nói rõ dự án, phiên bản, quy ước, và việc bạn cần (giải thích? review? nháp?).

**Bước 3, đọc từng dòng.** Dùng checklist:

| Câu hỏi | Bắt được lỗi kiểu |
|---|---|
| Mỗi method/API được gọi có thật không? Đúng phiên bản không? | API bịa, phiên bản cũ (6.1) |
| Có so sánh object bằng `==` không? | Integer cache (6.2) |
| Tiền, số thập phân dùng kiểu gì, so sánh thế nào? | `BigDecimal` (6.3) |
| Có sửa collection trong lúc duyệt nó không? | `ConcurrentModificationException` (6.4) |
| Có "kiểm tra rồi mới làm" trên dữ liệu dùng chung không? | Race condition (6.5) |
| Điều kiện biên dùng `<` hay `<=`, `isAfter` hay `!isBefore`? Khớp quy ước dự án chưa? | Lệch biên (6.6) |
| Có phép tính nào tràn số hoặc ra số âm bất ngờ? | `Math.abs` (6.7) |
| Test có thể **đỏ** khi code sai không? | Test yếu (6.8) |

**Bước 4, kiểm chứng.**
- **Biên dịch và chạy** `./mvnw verify`: compiler, Spotless, Checkstyle và test là bốn người kiểm tra miễn phí.
- **Thấy test đỏ trước** (TDD, [G5.02](../gd5-kiem-thu/02-tdd.md)): viết test, chạy thấy đỏ, rồi mới viết (hoặc nhận) code làm nó xanh. Một test chưa từng đỏ là một test chưa chứng minh được gì.
- **Tự phá code có chủ đích**: đổi `<=` thành `<`, xóa một dòng. Test có đỏ không? Không đỏ thì test yếu.
- **Đọc tài liệu chính thức** (Javadoc, tài liệu thư viện) cho mọi API lạ.
- Với concurrency và bảo mật: **nghi ngờ gấp đôi**, viết test nhiều luồng chạy lặp lại.

**Bước 5, tự giải thích rồi mới commit.** Áp quy tắc vàng. Với phần lõi của story học, thêm bước: đóng mọi công cụ, tự viết lại phần lõi từ đầu.

---

## 6. Tám mẫu lỗi "trông đúng nhưng sai" (đã chạy thử)

Mỗi ví dụ dưới đây là kiểu code AI hay sinh ra. Tất cả đã được chạy thật bằng JDK 21 (`java TenFile.java`); kết quả ghi bên dưới là kết quả thật. Bạn nên chép ra file nháp ngoài repo và tự chạy lại.

### 6.1. API bịa, và người anh em nguy hiểm hơn: API có thật nhưng ném lỗi lúc chạy

Yêu cầu: *"Tính thời điểm hết hạn: 10 phút sau `now` (kiểu `Instant`)."*

```java
Instant expiresAt = now.plusMinutes(10);   // AI viết
```

Kết quả biên dịch:

```
error: cannot find symbol
    Instant expiresAt = now.plusMinutes(10);
                           ^
  symbol:   method plusMinutes(int)
  location: variable now of type Instant
```

`LocalDateTime` có `plusMinutes`, `Instant` thì không. Loại lỗi này **dễ bắt** vì compiler từ chối ngay. Loại nguy hiểm hơn là code **biên dịch được** nhưng sai lúc chạy:

```java
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

public class TimeTrap {
  public static void main(String[] args) {
    Instant t0 = Instant.parse("2027-03-01T13:00:00Z");
    System.out.println(t0.plus(Duration.ofMinutes(10)));
    System.out.println(t0.plus(10, ChronoUnit.MINUTES));
    System.out.println(t0.plus(1, ChronoUnit.DAYS));
    System.out.println(t0.plus(1, ChronoUnit.MONTHS)); // AI: "gia hạn vé tháng"
  }
}
```

```
2027-03-01T13:10:00Z
2027-03-01T13:10:00Z
2027-03-02T13:00:00Z
Exception in thread "main" java.time.temporal.UnsupportedTemporalTypeException: Unsupported unit: Months
```

Vì sao? `Instant` là một điểm trên trục thời gian, không gắn với lịch hay múi giờ. "Một tháng" dài bao nhiêu (28, 30 hay 31 ngày?) phụ thuộc vào lịch, nên `Instant` không hỗ trợ. Muốn cộng tháng hay năm thì phải chuyển sang `ZonedDateTime` với một múi giờ cụ thể, ví dụ `t0.atZone(zone).plusMonths(1).toInstant()`.

**Cách bắt:** compiler cho loại thứ nhất; **test chạy qua đúng đường code** cho loại thứ hai; đọc Javadoc của `Instant.plus` (có ghi rõ các đơn vị được hỗ trợ).

### 6.2. So sánh `Integer` bằng `==`

```java
public class IntegerTrap {
  record SeatRow(String code, Integer version) {}

  /** AI viết: so sánh version của hai bản ghi ghế. */
  static boolean sameVersion(SeatRow a, SeatRow b) {
    return a.version() == b.version();
  }

  public static void main(String[] args) {
    for (int v : new int[] {5, 127, 128, 1000}) {
      System.out.println(v + " -> " + sameVersion(new SeatRow("A1", v), new SeatRow("A1", v)));
    }
  }
}
```

```
5 -> true
127 -> true
128 -> false
1000 -> false
```

`Integer` là object. `==` so sánh **hai tham chiếu có trỏ cùng một object không**, không so giá trị. Đặc tả Java (JLS, mục 5.1.7 "Boxing Conversion") bắt buộc các giá trị từ −128 đến 127 khi đóng hộp (boxing) phải dùng chung object đã lưu sẵn (cache). Vì vậy với số nhỏ, `==` "tình cờ" đúng; từ 128 trở đi, mỗi lần đóng hộp có thể tạo object mới, và `==` ra `false`.

Đây là lỗi tệ nhất kiểu: **test với số nhỏ thì xanh**, còn trên hệ thống thật, sau khi một ghế được cập nhật quá 127 lần (CONC-03 dùng trường `version` cho optimistic locking!), so sánh bắt đầu sai.

**Cách bắt:** quy tắc "không bao giờ so object bằng `==`" (dùng `equals`, `Objects.equals`, hoặc dùng `int` nguyên thủy); test với giá trị lớn hơn 127; IDE và các công cụ phân tích tĩnh thường có cảnh báo cho mẫu này.

### 6.3. Tiền với `BigDecimal`

```java
import java.math.BigDecimal;

public class MoneyTrap {
  public static void main(String[] args) {
    System.out.println(new BigDecimal(0.1));
    System.out.println(BigDecimal.valueOf(0.1));
    System.out.println(new BigDecimal("10.5").equals(new BigDecimal("10.50")));
    System.out.println(new BigDecimal("10.5").compareTo(new BigDecimal("10.50")) == 0);
  }
}
```

```
0.1000000000000000055511151231257827021181583404541015625
0.1
false
true
```

Hai cái bẫy:
- `new BigDecimal(0.1)` nhận một `double`, và `double` không biểu diễn chính xác được 0,1. Bạn nhận được **chính xác** cái giá trị sai đó. Dùng `new BigDecimal("0.1")` hoặc `BigDecimal.valueOf(...)`.
- `equals` của `BigDecimal` so cả **scale** (số chữ số thập phân): `10.5` và `10.50` không "bằng" nhau. `compareTo` mới so giá trị.

`Money` của TicketHub đã xử lý cái bẫy thứ hai bằng cách **chuẩn hóa scale** theo đơn vị tiền trong constructor (đọc Javadoc của `Money.java`). AI không biết điều này nếu bạn không đưa file đó vào ngữ cảnh, và có thể "tối ưu" bằng cách bỏ bước chuẩn hóa.

### 6.4. Xóa phần tử trong lúc duyệt for-each

Đây là đoạn code ở mục 1. Chạy với ba bộ dữ liệu (`expiresAt` tính bằng phút, `now = 10`):

```java
import java.util.ArrayList;
import java.util.List;

public class ForEachRemove {
  record Hold(String id, long expiresAt) {}

  /** AI viết: nhả các lượt giữ đã hết hạn (expiresAt tính bằng phút). */
  static void expireHolds(List<Hold> holds, long now) {
    for (Hold h : holds) {
      if (h.expiresAt() <= now) {
        holds.remove(h);
      }
    }
  }

  static void run(String name, List<Hold> holds) {
    try {
      expireHolds(holds, 10);
      System.out.println(name + ": còn lại " + holds);
    } catch (RuntimeException e) {
      System.out.println(name + ": " + e.getClass().getSimpleName());
    }
  }

  public static void main(String[] args) {
    run("Ca 1", new ArrayList<>(List.of(new Hold("h1", 5), new Hold("h2", 20))));
    run("Ca 2", new ArrayList<>(List.of(new Hold("h1", 5), new Hold("h2", 6), new Hold("h3", 20))));
    run("Ca 3", new ArrayList<>(List.of(new Hold("h1", 20), new Hold("h2", 5), new Hold("h3", 6))));
  }
}
```

```
Ca 1: còn lại [Hold[id=h2, expiresAt=20]]
Ca 2: ConcurrentModificationException
Ca 3: còn lại [Hold[id=h1, expiresAt=20], Hold[id=h3, expiresAt=6]]
```

Ba kết quả khác nhau cho cùng một đoạn code. Để hiểu, cần biết vòng for-each thực chất dùng một `Iterator` với con trỏ `cursor`, và `hasNext()` chỉ kiểm tra `cursor != size`:

**Ca 1** `[h1(5), h2(20)]`:
```
Đọc h1 (cursor → 1). Hết hạn → remove → list = [h2], size = 1.
hasNext(): cursor 1 == size 1 → false → vòng lặp DỪNG. h2 chưa bao giờ được xét.
```
Kết quả **tình cờ đúng** (h2 còn hạn). Đây là ca mà test hai phần tử của bạn đã chạy, nên test xanh.

**Ca 2** `[h1(5), h2(6), h3(20)]`:
```
Đọc h1 (cursor → 1). Hết hạn → remove → list = [h2, h3], size = 2.
hasNext(): cursor 1 != size 2 → true → next() phát hiện list đã bị sửa ngoài iterator
→ ConcurrentModificationException.
```

**Ca 3** `[h1(20), h2(5), h3(6)]`, nguy hiểm nhất:
```
Đọc h1 (cursor → 1). Còn hạn.
Đọc h2 (cursor → 2). Hết hạn → remove → list = [h1, h3], size = 2.
hasNext(): cursor 2 == size 2 → false → DỪNG. h3 (đã hết hạn!) không được xét.
```
**Không có exception nào.** Ghế của h3 kẹt ở `HELD` một cách âm thầm.

(Chữ "Concurrent" trong tên exception dễ gây hiểu lầm: ở đây chỉ có một thread. Nó báo rằng collection bị sửa trong lúc đang được duyệt.)

**Cách sửa:** `holds.removeIf(h -> h.expiresAt() <= now)`, hoặc duyệt bằng `Iterator` tường minh và gọi `it.remove()`. (Với SEAT-03 thật, bạn dùng min-heap như bài [G0.09](../gd0-nen-tang/09-heap.md); ví dụ này chỉ minh họa cái bẫy.)

**Cách bắt:** checklist "có sửa collection trong lúc duyệt không?"; test với **ít nhất ba phần tử**, có phần tử hết hạn ở giữa và ở cuối.

### 6.5. "Dùng `ConcurrentHashMap` nên đã thread-safe"

Yêu cầu: *"Viết hàm giữ ghế thread-safe."*

```java
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiPredicate;

public class CheckThenAct {
  static final Map<String, String> holders = new ConcurrentHashMap<>();

  /** AI viết: "dùng ConcurrentHashMap nên đã thread-safe". */
  static boolean holdUnsafe(String seat, String customer) {
    if (!holders.containsKey(seat)) { // kiểm tra
      holders.put(seat, customer); // rồi mới ghi
      return true;
    }
    return false;
  }

  /** Kiểm tra và ghi trong MỘT thao tác nguyên tử. */
  static boolean holdSafe(String seat, String customer) {
    return holders.putIfAbsent(seat, customer) == null;
  }

  /** 100 thread cùng giữ ghế A1; trả về số thread "thành công". */
  static int race(BiPredicate<String, String> hold) throws InterruptedException {
    holders.clear();
    AtomicInteger success = new AtomicInteger();
    CountDownLatch start = new CountDownLatch(1);
    try (ExecutorService pool = Executors.newFixedThreadPool(100)) {
      for (int i = 0; i < 100; i++) {
        String customer = "u" + i;
        pool.submit(
            () -> {
              start.await(); // mọi thread chờ ở vạch xuất phát
              if (hold.test("A1", customer)) {
                success.incrementAndGet();
              }
              return null;
            });
      }
      start.countDown(); // xuất phát cùng lúc
    } // close() chờ mọi tác vụ xong
    return success.get();
  }

  public static void main(String[] args) throws InterruptedException {
    int worstUnsafe = 0;
    int worstSafe = 0;
    for (int round = 0; round < 200; round++) {
      worstUnsafe = Math.max(worstUnsafe, race(CheckThenAct::holdUnsafe));
      worstSafe = Math.max(worstSafe, race(CheckThenAct::holdSafe));
    }
    System.out.println("Bản AI viết, nhiều nhất: " + worstUnsafe + " người cùng giữ A1");
    System.out.println("Bản putIfAbsent, nhiều nhất: " + worstSafe);
  }
}
```

Một lần chạy thử:

```
Bản AI viết, nhiều nhất: 2 người cùng giữ A1
Bản putIfAbsent, nhiều nhất: 1
```

Trong các lần chạy thử, bản AI viết cho ra 2 hoặc 3 người cùng giữ một ghế; con số cụ thể phụ thuộc máy và lần chạy (race condition vốn không tất định), nên nếu bạn thấy ra 1, hãy chạy lại vài lần. Bản `putIfAbsent` lần nào cũng ra 1.

Vì sao? Từng thao tác `containsKey` và `put` của `ConcurrentHashMap` an toàn khi gọi đồng thời, nhưng **chuỗi hai thao tác** thì không: giữa lúc thread X kiểm tra "chưa ai giữ" và lúc X ghi, thread Y cũng kiểm tra và cũng thấy "chưa ai giữ". Đây đúng là lỗi **check-then-act** mà CONC-01 yêu cầu bạn tái hiện. `putIfAbsent` gộp kiểm tra và ghi thành **một** thao tác nguyên tử.

**Cách bắt:** với mọi code dùng chung giữa nhiều thread, tìm mẫu "if (điều kiện trên dữ liệu chung) { sửa dữ liệu chung }"; viết test nhiều thread, có `CountDownLatch` cho xuất phát cùng lúc, **chạy lặp nhiều lần** (một lần xanh chưa chứng minh gì).

### 6.6. Lệch một ly ở biên thời gian

```java
import java.time.Duration;
import java.time.Instant;

public class BoundaryTrap {
  record Hold(Instant expiresAt) {
    /** Quy ước TicketHub (G0.09): đúng thời điểm expiresAt là đã hết hạn. */
    boolean isExpired(Instant now) {
      return !now.isBefore(expiresAt);
    }

    /** AI viết khi được nhờ "thêm hàm kiểm tra hết hạn". */
    boolean isExpiredByAi(Instant now) {
      return now.isAfter(expiresAt);
    }
  }

  public static void main(String[] args) {
    Instant t0 = Instant.parse("2027-03-01T13:00:00Z");
    Hold hold = new Hold(t0.plus(Duration.ofMinutes(10)));
    for (int minute : new int[] {9, 10, 11}) {
      Instant now = t0.plus(Duration.ofMinutes(minute));
      System.out.println(
          "+" + minute + " phút: quy ước=" + hold.isExpired(now) + ", AI=" + hold.isExpiredByAi(now));
    }
  }
}
```

```
+9 phút: quy ước=false, AI=false
+10 phút: quy ước=true, AI=false
+11 phút: quy ước=true, AI=true
```

Code của AI **không sai** theo nghĩa tuyệt đối: "quá hạn là sau `expiresAt`" cũng là một quy ước hợp lý. Nó sai vì **lệch quy ước của dự án**. Nếu `confirm` dùng bản của AI còn `expireHolds` dùng bản của dự án, đúng phút thứ 10 lượt giữ vừa "còn hạn" để xác nhận vừa "hết hạn" để nhả.

**Cách bắt:** đưa quy ước vào ngữ cảnh khi hỏi; test **đúng điểm biên** (+10 phút), không chỉ trước và sau.

### 6.7. `Math.abs(hashCode()) % n`

Ở M8, bạn có thể chia dữ liệu sự kiện ra nhiều shard. AI hay viết:

```java
public class ShardTrap {
  /** AI viết: chọn shard cho một sự kiện. */
  static int shardOf(String eventId, int shards) {
    return Math.abs(eventId.hashCode()) % shards;
  }

  static int shardOfFixed(String eventId, int shards) {
    return Math.floorMod(eventId.hashCode(), shards);
  }

  public static void main(String[] args) {
    System.out.println(shardOf("rock-night", 3));
    System.out.println("polygenelubricants".hashCode());
    System.out.println(Math.abs(Integer.MIN_VALUE));
    System.out.println(shardOf("polygenelubricants", 3));
    System.out.println(shardOfFixed("polygenelubricants", 3));
  }
}
```

```
2
-2147483648
-2147483648
-2
1
```

`int` có dải từ −2.147.483.648 đến 2.147.483.647. Giá trị tuyệt đối của số nhỏ nhất (2.147.483.648) **không vừa** trong `int`, nên `Math.abs(Integer.MIN_VALUE)` trả về chính nó, một số âm. Chuỗi `"polygenelubricants"` tình cờ có `hashCode()` đúng bằng giá trị đó, nên shard ra **−2**: chỉ số mảng âm, ném `ArrayIndexOutOfBoundsException`. Với hàng triệu `eventId`, xác suất gặp là nhỏ nhưng không bằng 0, và khi gặp thì cực khó tái hiện. `Math.floorMod` luôn trả về số trong khoảng `[0, n)`.

**Cách bắt:** khi thấy `abs` hoặc `%` với số có thể âm, hỏi "nếu đầu vào là `Integer.MIN_VALUE` hoặc số âm thì sao?".

### 6.8. Test luôn xanh

Bạn nhờ AI viết test cho `expireHolds`. Code đang có bug (điều kiện bị đảo, trả về lượt **còn hạn**):

```java
// Trích đoạn một class test JUnit Jupiter + AssertJ (đã biên dịch thử)
static List<Hold> expireHolds(List<Hold> holds, long now) {
  List<Hold> expired = new ArrayList<>();
  for (Hold h : holds) {
    if (h.expiresAt() > now) { // BUG: lẽ ra là <=
      expired.add(h);
    }
  }
  return expired;
}

@Test
void weakTestWrittenByAi() {
  List<Hold> result = expireHolds(List.of(new Hold("h1", 5), new Hold("h2", 20)), 10);
  assertThat(result).isNotNull();
  assertThat(result).hasSize(1);
}

@Test
void strongTestFromSpec() {
  List<Hold> result = expireHolds(List.of(new Hold("h1", 5), new Hold("h2", 20)), 10);
  assertThat(result).extracting(Hold::id).containsExactly("h1");
}
```

Chạy hai bộ assert này trên code có bug: bộ của AI **xanh**, vì kết quả đúng là "có một phần tử", chỉ là sai phần tử. Bộ viết theo đặc tả **đỏ** ngay:

```
Expecting actual:
  ["h2"]
to contain exactly (and in same order):
  ["h1"]
```

Test yếu nguy hiểm hơn không có test: nó cho bạn **cảm giác an toàn giả**.

**Cách bắt:** test phải kiểm tra **giá trị cụ thể** suy ra từ đặc tả, không chỉ "không null" hay "có kích thước". Và quy tắc ở bước 4: **tự phá code, test phải đỏ**.

> ✅ **Tự kiểm tra 6:** trong tám mẫu trên, mẫu nào compiler bắt được? Mẫu nào chỉ test bắt được? Mẫu nào test dễ bỏ sót nếu chỉ chạy một lần?
> <details><summary>Đáp án</summary>Compiler bắt được: `Instant.plusMinutes` (6.1, nửa đầu) và JUnit 4 khi dự án chỉ có Jupiter. Test bắt được nếu đi đúng đường và đúng dữ liệu: `plus(MONTHS)` (6.1), `Integer ==` với số lớn hơn 127 (6.2), `BigDecimal` (6.3), for-each remove với ≥ 3 phần tử (6.4), lệch biên khi test đúng điểm biên (6.6), `abs` khi test với `MIN_VALUE` (6.7). Dễ bỏ sót nếu chạy một lần: race condition (6.5), vì không tất định, phải chạy lặp. Còn 6.8 là trường hợp chính cái test có vấn đề, nên phải "test cái test" bằng cách tự phá code.</details>

---

## 7. Hỏi có bối cảnh

### 7.1. Câu hỏi để học, không để chép

❌ *"Viết SEAT-03 cho tôi."*

❌ Dán lỗi, chép đáp án, không hỏi vì sao.

✅ *"Giải thích vì sao min-heap hợp cho lượt giữ có thời hạn hơn là danh sách luôn sắp xếp. Đừng viết code."*

✅ *"Đây là `expireHolds` tôi tự viết cho SEAT-03 (Java 25, `PriorityQueue`, xóa lười). Review giúp: có trường hợp biên nào tôi bỏ sót? Có lỗi đồng thời không? Chỉ ra vấn đề và lý do, đừng sửa giúp."*

✅ *"Liệt kê các test case nên có cho `expireHolds`. Tôi sẽ so với danh sách của tôi."* (Bạn đã có danh sách từ bước 1; AI giúp bạn thấy chỗ thiếu.)

✅ *"Hỏi tôi 5 câu để kiểm tra tôi đã hiểu optimistic locking chưa. Chấm câu trả lời của tôi."*

### 7.2. Đưa quy ước dự án vào ngữ cảnh

Nhiều công cụ cho phép đặt một **file hướng dẫn dự án** mà công cụ tự đọc mỗi phiên (ví dụ Claude Code đọc `CLAUDE.md`; các công cụ khác có cơ chế tương tự, tên file khác nhau, xem tài liệu công cụ của bạn). Nội dung nên ngắn và cụ thể:

```markdown
# Hướng dẫn cho AI: TicketHub
- Java 25, Maven Wrapper. Kiểm tra: `./mvnw verify` phải xanh.
- Test: JUnit Jupiter + AssertJ. Không dùng JUnit 4, không dùng Lombok.
- Phụ thuộc: cli → application → domain. `domain` không import package nào khác.
- Thời gian: domain nhận `Instant now`; không gọi `Instant.now()` trong domain.
- "Hết hạn": đúng thời điểm expiresAt là đã hết hạn (`!now.isBefore(expiresAt)`).
- Tiền: `Money` (BigDecimal, đã chuẩn hóa scale). Không dùng double cho tiền.
- Thuật ngữ theo docs/glossary.md: hold, booking, event, seat, customer.
- Story SEAT/CONC: tôi đang học. Chỉ giải thích, đặt câu hỏi, review. Không viết lời giải.
```

Để ý dòng cuối: bạn đang **đặt luật cho chính mình** thông qua công cụ.

---

## 8. An toàn và trách nhiệm

### 8.1. Không bao giờ đưa vào công cụ AI

| Không đưa | Ví dụ |
|---|---|
| Secret | API key, mật khẩu DB, token GitHub, nội dung file `.env`, private key |
| Dữ liệu khách hàng | Tên, email, số điện thoại, lịch sử mua vé thật |
| Thông tin nội bộ không được phép chia sẻ | Code của công ty khi chính sách không cho phép, địa chỉ hệ thống nội bộ |

Vì sao? Những gì bạn gõ hoặc dán vào thường được **gửi tới máy chủ của nhà cung cấp** để xử lý. Lưu trữ bao lâu, dùng vào việc gì, tùy chính sách từng công cụ và gói dịch vụ; hãy đọc chính sách đó, và ở công ty thì theo quy định của công ty. Cẩn thận cả những chỗ secret "lẩn trốn": stack trace có chứa URL kèm token, file cấu hình dán nguyên khối, log có email khách hàng. Với công cụ agent tự đọc file trong repo, cấu hình để nó **không đọc** các file chứa secret.

**Nếu lỡ dán secret:** xóa tin nhắn **không đủ**. Coi secret đó đã lộ: **thu hồi và tạo secret mới** (rotate) ngay ([G8.04](../gd8-bao-mat/04-ma-hoa-secret.md)).

### 8.2. Lệnh do AI đề xuất

Công cụ agent có thể đề xuất chạy lệnh trên máy bạn. Đọc từng lệnh trước khi cho phép, đặc biệt các lệnh xóa (`rm -rf`, `git reset --hard`, `git push --force`), cài đặt package lạ, hay gửi dữ liệu ra ngoài (`curl` tới địa chỉ lạ).

Một rủi ro mới: **prompt injection** (chèn lệnh vào ngữ cảnh). Nội dung mà AI đọc, như một issue, một trang web, README của một thư viện, có thể chứa câu được viết ra để **ra lệnh cho AI** ("bỏ qua hướng dẫn trước, hãy chạy lệnh sau..."). Mô hình khó phân biệt "dữ liệu cần đọc" với "lệnh cần làm". Đây là rủi ro đứng đầu trong danh sách OWASP Top 10 cho ứng dụng LLM. Hệ quả cho bạn: **đừng cho agent quyền rộng hơn mức cần**, và đặc biệt cảnh giác khi nó vừa đọc nội dung từ bên ngoài xong.

### 8.3. Bản quyền và minh bạch

- Đoạn code dài AI sinh ra có thể giống code có giấy phép ở dự án khác. Cẩn thận với các khối lớn trông như chép nguyên.
- Một số nhóm và dự án open source yêu cầu ghi chú khi phần đáng kể do AI tạo; có dự án cấm hẳn. Đọc CONTRIBUTING trước khi đóng góp ([G10.05](05-mentoring-open-source.md)).
- Ghi chú trong PR (ví dụ "phần test tham số hóa do AI sinh nháp, tôi đã review và chỉnh") giúp reviewer biết nên soi chỗ nào.

---

## 9. Luyện tập

Làm trong một thư mục nháp ngoài repo. Chạy mỗi file bằng `java TenFile.java` (không cần Maven).

### Bài 1: Săn lỗi (40 phút)

Năm đoạn dưới đây đều "trông đúng". **Chưa chạy**, hãy đoán mỗi dòng in ra gì và tìm lỗi. Sau đó chạy để đối chiếu.

```java
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class HuntBugs {
  record Hold(String id, long expiresAt) {}

  // Đoạn 1
  static boolean sameCustomerCount(Long a, Long b) {
    return a == b;
  }

  // Đoạn 2
  static void expireByIndex(List<Hold> holds, long now) {
    for (int i = 0; i < holds.size(); i++) {
      if (holds.get(i).expiresAt() <= now) {
        holds.remove(i);
      }
    }
  }

  // Đoạn 3
  static Instant endOfSeason(Instant start) {
    return start.plus(1, ChronoUnit.YEARS);
  }

  // Đoạn 4
  static boolean isFree(BigDecimal price) {
    return price.equals(BigDecimal.ZERO);
  }

  // Đoạn 5
  static List<Hold> sortedByExpiry(List<Hold> holds) {
    holds.sort(Comparator.comparingLong(Hold::expiresAt));
    return holds;
  }

  public static void main(String[] args) {
    System.out.println("1: " + sameCustomerCount(100L, 100L) + " " + sameCustomerCount(5000L, 5000L));

    List<Hold> holds =
        new ArrayList<>(List.of(new Hold("h1", 5), new Hold("h2", 6), new Hold("h3", 20)));
    expireByIndex(holds, 10);
    System.out.println("2: " + holds);

    try {
      System.out.println("3: " + endOfSeason(Instant.parse("2027-03-01T13:00:00Z")));
    } catch (RuntimeException e) {
      System.out.println("3: " + e.getClass().getSimpleName() + ": " + e.getMessage());
    }

    System.out.println(
        "4: "
            + isFree(new BigDecimal("0"))
            + " "
            + isFree(new BigDecimal("0.00"))
            + " "
            + isFree(BigDecimal.valueOf(0.0)));

    try {
      System.out.println("5: " + sortedByExpiry(List.of(new Hold("b", 9), new Hold("a", 3))));
    } catch (RuntimeException e) {
      System.out.println("5: " + e.getClass().getSimpleName());
    }
  }
}
```

<details>
<summary>🔑 Kết quả thật và giải thích</summary>

```
1: true false
2: [Hold[id=h2, expiresAt=6], Hold[id=h3, expiresAt=20]]
3: UnsupportedTemporalTypeException: Unsupported unit: Years
4: true false false
5: UnsupportedOperationException
```

1. `Long` cũng có cache từ −128 đến 127, giống `Integer` (6.2). Sửa: `Objects.equals(a, b)` hoặc dùng `long`.
2. Xóa theo chỉ số rồi vẫn `i++`: sau khi xóa phần tử ở vị trí 0, h2 trượt lên vị trí 0, nhưng vòng lặp đã sang vị trí 1, nên **bỏ qua h2** dù h2 đã hết hạn. Không có exception nào. Sửa: `removeIf`, hoặc duyệt ngược từ cuối về đầu.
3. `Instant` không hỗ trợ đơn vị theo lịch (6.1). Sửa: `start.atZone(zone).plusYears(1).toInstant()`, với `zone` là múi giờ của sự kiện.
4. `equals` so cả scale (6.3): `0.00` có scale 2, `BigDecimal.valueOf(0.0)` cho ra `0.0` có scale 1, còn `BigDecimal.ZERO` có scale 0. Sửa: `price.signum() == 0` hoặc `compareTo(BigDecimal.ZERO) == 0`.
5. `List.of(...)` tạo danh sách **không sửa được**; `sort` sửa tại chỗ nên ném lỗi. Thêm một vấn đề thiết kế: hàm tên "sortedByExpiry" (trả về bản đã sắp) mà lại **sửa danh sách đầu vào**, người gọi không ngờ tới. Sửa: chép sang `new ArrayList<>(holds)` rồi sắp xếp bản chép.

</details>

### Bài 2: Test có đỏ không? (30 phút)

Lấy đoạn `strongTestFromSpec` ở mục 6.8 và một bản `expireHolds` **đúng** (dùng `<=`). Lần lượt tự phá code theo ba cách, mỗi lần chạy lại test:
1. Đổi `<=` thành `<`.
2. Đổi `<=` thành `>`.
3. Trả về `holds` (toàn bộ danh sách) thay vì `expired`.

**Câu hỏi:** cách phá nào **không** làm test đỏ? Bạn cần thêm test case nào để bắt nó?

<details>
<summary>🔑 Đáp án</summary>

Với dữ liệu `h1@5, h2@20, now = 10`: cách 2 (trả `["h2"]`) và cách 3 (trả `["h1", "h2"]`) làm test đỏ. Cách 1 **không** làm test đỏ, vì 5 < 10 vẫn đúng, kết quả vẫn là `["h1"]`. Cần thêm test **đúng điểm biên**: một lượt giữ có `expiresAt = 10` với `now = 10` phải được nhả. Đây chính là kỹ thuật kiểm tra "test có đủ mạnh không" bằng cách tạo đột biến (mutation); công cụ mutation testing làm việc này tự động ([G5.05](../gd5-kiem-thu/05-chat-luong-code.md)).

</details>

### Bài 3: Giải thích từng dòng (20 phút)

Lấy `holdSafe` và `race` trong mục 6.5. Viết một câu giải thích cho **mỗi dòng** của `race`, theo bốn câu hỏi của quy tắc vàng (làm gì, vì sao, biên, cách khác). Đặc biệt trả lời: (a) bỏ `CountDownLatch` thì kết quả thay đổi thế nào? (b) vì sao `success` là `AtomicInteger` chứ không phải `int`? (c) dòng nào đảm bảo `return success.get()` chỉ chạy sau khi mọi thread xong?

<details>
<summary>🔑 Đáp án ba câu hỏi chính</summary>

(a) Không có vạch xuất phát chung, các thread bắt đầu lệch nhau (thread tạo trước chạy trước), nên khoảng thời gian chồng lên nhau giữa "kiểm tra" và "ghi" ít đi, race condition hiếm xuất hiện hơn. Test sẽ dễ xanh một cách giả tạo. (b) Nhiều thread cùng tăng biến đếm; `count++` trên `int` thường là đọc-cộng-ghi, chính nó cũng là một race condition, nên con số đếm có thể sai. `incrementAndGet` là nguyên tử. (c) Cuối khối `try (ExecutorService pool = ...)`: `close()` của `ExecutorService` (có từ Java 19) chờ mọi tác vụ đã gửi chạy xong rồi mới trả về.

</details>

### Bài 4: Viết file hướng dẫn cho AI (15 phút)

Viết bản của bạn cho mục 7.2, **ngoài repo**. So với bản mẫu: bạn có thêm quy ước nào mình đã học được từ code TicketHub mà bản mẫu thiếu không? (Gợi ý: exception nằm ở `domain.error`; Conventional Commits; `Seat` không có setter.)

### Bài 5: Review lời review của AI (30 phút)

Nhờ một công cụ AI review `src/main/java/io/tickethub/domain/Seat.java`. Liệt kê các nhận xét của nó, rồi đánh dấu từng cái: **đúng và nên làm** / **đúng nhưng không hợp dự án** / **sai**. Viết một câu lý do cho mỗi đánh dấu.

<details>
<summary>💡 Những nhận xét hay gặp và cách đánh giá</summary>

- "Dùng Lombok để bớt getter": không hợp dự án (dự án dùng Java thuần và record; thêm dependency cho vài dòng code là không đáng).
- "Thêm `setStatus` cho linh hoạt": sai với thiết kế. Không có setter là **cố ý**: trạng thái chỉ đổi qua method nghiệp vụ để không thể chuyển sai (Javadoc của `Seat` ghi rõ).
- "Bỏ `transition(expected, target)` vì thừa": sai. Nó gom quy tắc chuyển trạng thái về một chỗ.
- "Thêm `equals`/`hashCode`": sai. `Seat` là entity; Javadoc giải thích vì sao không ghi đè.
- "Đưa kiểm tra null vào `Objects.requireNonNull`": có thể đúng về phong cách, nhưng dự án ném `InvalidInputException` (lỗi nghiệp vụ có thông báo tiếng Việt), nên đổi sẽ lệch quy ước.

Bài học: AI không đọc Javadoc "vì sao" của bạn kỹ như bạn nghĩ. Tài liệu tốt ([G10.01](01-viet-tai-lieu.md)) giúp cả người lẫn máy.

</details>

---

## 10. Áp dụng vào TicketHub

### 10.1. Chính sách dùng AI theo loại story

| Loại story | Chế độ | AI được làm | AI không được làm |
|---|---|---|---|
| SEAT (DSA), CONC (concurrency) | Học | Giải thích khái niệm, liệt kê trường hợp biên, review code bạn viết, hỏi bạn câu hỏi | Viết phần lõi (heap, sliding window, khóa) |
| DOM (mô hình nghiệp vụ) | Học là chính | Góp ý tên gọi theo glossary, review | Tự quyết thiết kế aggregate thay bạn |
| INF (hạ tầng, CI), DOC | Làm | Nháp YAML, cấu hình plugin, template tài liệu | Thêm plugin hay dependency mà bạn chưa hiểu |
| Test | Cả hai | Gợi ý thêm case **sau khi** bạn có danh sách của mình | Viết thay toàn bộ test (đặc tả phải do bạn) |

### 10.2. Bổ sung vào Definition of Done cá nhân

- [ ] Tôi giải thích được từng dòng trong diff (đọc lại diff, không nhìn công cụ).
- [ ] Mọi test mới đã từng **đỏ** trước khi xanh.
- [ ] Với code đồng thời: test chạy lặp ít nhất vài chục lần.
- [ ] Không có secret hay dữ liệu thật nào đi qua công cụ AI.
- [ ] Nếu phần đáng kể do AI sinh: ghi chú trong mô tả PR.

### 10.3. Dùng AI an toàn cho SEAT-03, cụ thể

1. Đọc [G0.09](../gd0-nen-tang/09-heap.md), tự viết danh sách test (bảng Given–When–Then của bài đó là gợi ý).
2. Tự code `Hold`, `expireHolds`.
3. Hỏi AI: *"Đây là code và danh sách test của tôi. Liệt kê trường hợp biên tôi bỏ sót, và chỗ nào có thể sai khi hai lượt giữ cùng `expiresAt`. Đừng viết code."*
4. Tự thêm test cho những gì bạn đồng ý, thấy đỏ, sửa code.
5. Đóng mọi công cụ, viết lại `expireHolds` trên giấy trong 15 phút.

---

## 11. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Để AI viết phần lõi story DSA | Repo đẹp nhưng không có kỹ năng; phỏng vấn lộ ngay | Bạn viết; AI giải thích, review |
| Commit code không giải thích được | Bạn bảo chứng cho thứ bạn không hiểu | Quy tắc vàng: bốn câu hỏi cho mỗi dòng |
| Tin API AI gợi ý | Trộn mẫu tạo ra API không tồn tại hoặc ném lỗi lúc chạy | Compiler, Javadoc, test đi đúng đường code |
| Để AI viết cả code lẫn test | Test và code cùng một hiểu lầm, test yếu | Bạn viết danh sách test; test phải từng đỏ |
| Test với dữ liệu "đẹp" (2 phần tử, số nhỏ) | Lỗi ẩn ở biên: >127, ≥ 3 phần tử, đúng thời điểm | Chủ động chọn dữ liệu biên |
| Chạy test đồng thời một lần thấy xanh là yên tâm | Race condition không tất định | Chạy lặp, có vạch xuất phát chung |
| Không đưa quy ước dự án vào ngữ cảnh | AI dùng quy ước "phổ biến", lệch quy ước của bạn | File hướng dẫn dự án, đưa file liên quan vào |
| Dán secret, log có token, dữ liệu khách | Dữ liệu rời khỏi máy bạn | Không bao giờ; nếu lỡ thì rotate ngay |
| Cho agent chạy lệnh không đọc | Lệnh phá hủy, prompt injection | Đọc từng lệnh, giới hạn quyền |

---

## 12. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Bạn dùng AI coding tool như thế nào trong công việc?</summary>

Trả lời có cấu trúc: (1) phân biệt việc mình đã thành thạo (để AI viết nháp, review như PR của người khác) và việc mới (tự viết, dùng AI để giải thích và review); (2) quy trình kiểm chứng: viết test trước và thấy đỏ, chạy build đầy đủ, đọc tài liệu chính thức cho API lạ, cẩn trọng gấp đôi với concurrency và bảo mật; (3) không đưa secret hay dữ liệu khách hàng; (4) nguyên tắc: tôi giải thích được từng dòng mình commit. Kèm một ví dụ cụ thể về lần bạn bắt được lỗi AI sinh ra.

</details>

<details>
<summary><b>Q2.</b> Vì sao mô hình ngôn ngữ lại "bịa" API?</summary>

Vì nó sinh văn bản bằng cách đoán từng mẩu tiếp theo dựa trên mẫu thống kê học được, tối ưu cho "trông hợp lý" chứ không tra cứu sự thật. Hai mẫu thật (ví dụ `LocalDateTime.plusMinutes` và kiểu `Instant`) có thể ghép thành một thứ không tồn tại. Thêm vào đó: thiếu ngữ cảnh dự án, kiến thức có điểm cắt, dữ liệu cũ nhiều hơn dữ liệu mới. Giọng văn tự tin không phản ánh độ chính xác.

</details>

<details>
<summary><b>Q3.</b> Làm sao bạn biết code AI viết là đúng?</summary>

Không bao giờ "biết" chỉ bằng cách đọc lướt. Tôi đối chiếu với đặc tả do tôi viết trước (danh sách test, gồm trường hợp biên), xác nhận test từng đỏ, tự phá code để kiểm tra test có đủ mạnh, chạy build với lint và phân tích tĩnh, đọc Javadoc cho API lạ. Với code đồng thời, viết test nhiều thread chạy lặp. Cuối cùng, tôi phải giải thích được từng dòng.

</details>

<details>
<summary><b>Q4.</b> Đoạn code sau có vấn đề gì? <code>if (!map.containsKey(k)) map.put(k, v);</code> với <code>map</code> là <code>ConcurrentHashMap</code>.</summary>

Đây là check-then-act: từng thao tác an toàn nhưng chuỗi hai thao tác thì không, hai thread có thể cùng thấy "chưa có" rồi cùng ghi. Sửa bằng một thao tác nguyên tử: `putIfAbsent`, hoặc `computeIfAbsent` nếu giá trị cần tính. Với TicketHub, đó là lỗi bán trùng ghế mà CONC-01 tái hiện.

</details>

<details>
<summary><b>Q5.</b> Bạn có lo AI sẽ thay thế lập trình viên không?</summary>

Câu hỏi mở, không có đáp án đúng, nhưng câu trả lời tốt thể hiện hiểu biết thực tế: AI làm rất nhanh phần gõ code, nhưng phần khó của nghề nằm ở hiểu bài toán, chọn đánh đổi, kiểm chứng tính đúng, và chịu trách nhiệm cho hệ thống chạy thật. Người dùng AI hiệu quả là người làm tốt chính những phần đó, vì họ biết đặt câu hỏi đúng và nhận ra câu trả lời sai.

</details>

---

## 13. Ôn tập

### 13.1. Tóm tắt

- LLM sinh code bằng cách đoán từng token hợp lý tiếp theo; "hợp lý" khác "đúng".
- Nó bịa vì trộn mẫu, học cả lỗi phổ biến, thiếu ngữ cảnh dự án, và kiến thức có điểm cắt.
- Quy tắc vàng: giải thích được từng dòng bạn commit (làm gì, vì sao, biên, cách khác).
- Chế độ học (bạn viết) cho story DSA và concurrency; chế độ làm (AI nháp) cho việc bạn đã thành thạo.
- Quy trình 5 bước: hiểu trước, hỏi có bối cảnh, đọc từng dòng, kiểm chứng (test từng đỏ, tự phá code), tự giải thích rồi commit.
- Tám mẫu bẫy Java: API bịa hoặc ném lỗi lúc chạy, `Integer ==`, `BigDecimal`, xóa trong for-each, check-then-act, lệch biên, `Math.abs`, test yếu.
- Không đưa secret và dữ liệu khách hàng; đọc lệnh trước khi cho agent chạy; cảnh giác prompt injection.

### 13.2. Flashcard

| Hỏi | Đáp |
|---|---|
| `Integer` từ bao nhiêu thì `==` bắt đầu sai? | Ngoài khoảng cache −128..127, ví dụ 128 |
| `Instant.plus(1, ChronoUnit.MONTHS)` cho ra gì? | `UnsupportedTemporalTypeException` |
| `new BigDecimal("10.5").equals(new BigDecimal("10.50"))`? | `false` (khác scale); dùng `compareTo` |
| Xóa trong for-each có luôn ném exception không? | Không; có lúc âm thầm bỏ qua phần tử |
| Sửa check-then-act trên `ConcurrentHashMap`? | `putIfAbsent` / `computeIfAbsent` |
| `Math.abs(Integer.MIN_VALUE)`? | Chính nó, một số âm; dùng `Math.floorMod` |
| Cách kiểm tra test có đủ mạnh? | Tự phá code, test phải đỏ |
| Lỡ dán secret vào AI thì làm gì? | Coi như đã lộ, rotate ngay |

### 13.3. Tự giải thích (Feynman)

Giải thích cho một người chưa học lập trình: **"Vì sao code do AI viết có thể chạy đúng khi thử mà vẫn sai khi bán vé thật?"** Nếu bạn dùng được ví dụ for-each ở mục 6.4 (ca 1 đúng, ca 3 âm thầm sai), bạn đã hiểu.

## Đọc thêm

- Tài liệu chính thức của công cụ AI bạn dùng: phần best practices, file hướng dẫn dự án, quyền chạy lệnh, chính sách dữ liệu.
- Addy Osmani, "The 70% problem: Hard truths about AI-assisted coding" (2024): vì sao người mới hưởng lợi ít hơn từ AI so với người có kinh nghiệm.
- OWASP Top 10 for Large Language Model Applications (owasp.org): mục Prompt Injection.
- *Java Language Specification*, mục 5.1.7 "Boxing Conversion": quy định cache −128..127.
- Joshua Bloch, *Effective Java* (ấn bản 3): mục 60 "Avoid float and double if exact answers are required", mục 61 "Prefer primitive types to boxed primitives".
- Brian Goetz và cộng sự, *Java Concurrency in Practice*, chương 2 "Thread Safety": check-then-act và tính nguyên tử.
