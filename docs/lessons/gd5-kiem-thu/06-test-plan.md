# G5.06 — Test plan, test case, Definition of Done

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M4); phần thiết kế test case dùng được ngay từ M0 |
| **Thời lượng** | Đọc 75–90 phút · Luyện tập 2 giờ · Áp dụng: viết test plan M4 (1 buổi) |
| **Cần biết trước** | [G5.01 Unit test](01-unit-test.md) · [G5.05 Chất lượng code](05-chat-luong-code.md) (coverage, mutation) · [G2.02 Scrum và Kanban](../gd2-quy-trinh/02-scrum-kanban.md) (DoR, DoD) · [G2.03 Yêu cầu](../gd2-quy-trinh/03-yeu-cau.md) (acceptance criteria) |
| **Dùng cho** | Mọi story M0 (thiết kế test case cho `SeatCode`, `Seat`, SEAT-03/04/05) · DOC-02 (DoD trong `CONTRIBUTING.md`) · **M4** (sản phẩm bắt buộc: test plan, coverage report, quality gate) |
| **Roadmap** | GĐ5 — Viết test plan, test case; Definition of Done |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** vì sao không thể "test hết", và dùng **kiểm thử theo rủi ro** để quyết định test gì trước, test sâu tới đâu.
2. **Viết** một test plan cho M4 gồm phạm vi, rủi ro, các mức test, môi trường, tiêu chí vào/ra, và **bảo vệ** từng tiêu chí bằng lý do.
3. **Áp dụng** bốn kỹ thuật thiết kế test case: phân lớp tương đương, giá trị biên, bảng quyết định, chuyển trạng thái, trên code thật của TicketHub.
4. **Phát hiện** test case còn thiếu trong bộ test hiện có của repo (có hai chỗ thiếu thật, mục 7).
5. **Phân biệt** acceptance criteria, Definition of Ready, Definition of Done, tiêu chí ra; và **viết** một DoD kiểm chứng được.
6. **Viết** một báo cáo bug đủ để người khác tái hiện được.

## Bản đồ bài học

```
 1. Bài toán: "đã test đủ chưa?"
        │
        ▼
 2. Không thể test hết ──► 3. Kiểm thử theo rủi ro ──► 4. Test plan M4 (ví dụ hoàn chỉnh)
                                                              │
        ┌─────────────────────────────────────────────────────┘
        ▼
 Thiết kế test case:
 5. Phân lớp tương đương ─► 6. Giá trị biên ─► 7. Chuyển trạng thái ─► 8. Bảng quyết định
        │
        ▼
 9. Kỹ thuật bổ trợ ─► 10. Regression ─► 11. Definition of Done ─► 12. Báo cáo bug
        │
        ▼
 13. Luyện tập ─► 14. Áp dụng ─► 15. Sai lầm ─► 16. Phỏng vấn ─► 17. Ôn tập
```

---

## 1. Bài toán: "đã test đủ chưa?"

Cuối M4, TicketHub có REST API, PostgreSQL, Redis giữ ghế 10 phút, và vài trăm test. Trước khi gắn tag phát hành, ai đó hỏi ba câu:

1. "Chúng ta đã test **đủ** chưa?"
2. "Cái gì **chưa** được test, và vì sao chấp nhận được?"
3. "Nếu phát hành hôm nay, **rủi ro còn lại** là gì?"

Câu trả lời ngây thơ thường gặp:

| Câu trả lời | Vì sao không trả lời được câu hỏi |
|---|---|
| "Có 300 test, tất cả xanh" | Số lượng test không nói test **cái gì**. 300 test cho `Money` và 0 test cho việc hai người cùng giữ một ghế thì vẫn nguy hiểm. |
| "Coverage 92%" | [G5.05](05-chat-luong-code.md) đã chứng minh: coverage 100% vẫn có thể sai, và coverage không đo được code còn thiếu. |
| "Em đã test kỹ rồi" | Không kiểm chứng được, không ai khác lặp lại được. |

Thứ trả lời được ba câu hỏi là một **kế hoạch** nói rõ: rủi ro nào quan trọng, mỗi rủi ro được kiểm bằng loại test nào, khi nào thì coi là xong. Đó là **test plan**. Và để mỗi story không bị gọi là "xong" khi chưa xong, team cần một **Definition of Done**.

---

## 2. Không thể test hết

Thử đếm số đầu vào của một thao tác đơn giản: "giữ ghế".

- `SeatCode` hợp lệ: 26 hàng × 99 số = **2.574** mã ghế.
- Một lần giữ được tối đa, giả sử, 8 ghế. Số cách chọn 8 ghế khác nhau từ 2.574 ghế là C(2574, 8), khoảng **4,7 × 10²²**.
- Mỗi ghế lại có 3 trạng thái, thời điểm giữ có thể là bất kỳ mili giây nào, có thể có 100 người cùng giữ...

Chỉ riêng việc chọn ghế, chạy mỗi tổ hợp mất 1 micro giây thì cũng cần khoảng 1,5 tỷ năm. **Kiểm thử toàn bộ là không thể.** Đây là một trong bảy nguyên tắc kiểm thử của giáo trình ISTQB ("exhaustive testing is impossible").

Hệ quả: câu hỏi đúng không phải "test hết chưa", mà là "**với thời gian có hạn, chọn những test nào để tìm được nhiều lỗi quan trọng nhất?**" Bài này trả lời bằng hai công cụ:

- **Chọn vùng** để test sâu: kiểm thử theo rủi ro (mục 3).
- **Chọn giá trị** để test trong mỗi vùng: các kỹ thuật thiết kế test case (mục 5–8).

---

## 3. Kiểm thử theo rủi ro (risk-based testing)

### 3.1. Ví dụ đời thường: kiểm tra xe trước chuyến đi xa

Trước khi lái xe về quê 300 km, bạn không kiểm tra mọi con ốc. Bạn kiểm tra **phanh**, **lốp**, **dầu**: những thứ nếu hỏng thì hậu quả nặng nhất, hoặc hay hỏng nhất. Còn đèn trần trong xe hỏng thì kệ nó.

### 3.2. Rủi ro = khả năng × ảnh hưởng

Với mỗi rủi ro, chấm hai điểm (thang 1–3 là đủ dùng):

- **Khả năng xảy ra**: code phức tạp? mới viết? có concurrency? phụ thuộc bên ngoài?
- **Ảnh hưởng nếu xảy ra**: mất tiền? mất dữ liệu? khách không mua được? hay chỉ sai chính tả?

**Mức rủi ro = khả năng × ảnh hưởng** (từ 1 đến 9). Rủi ro cao được test **sâu hơn** (nhiều mức test, nhiều kỹ thuật) và **sớm hơn**.

### 3.3. Chấm điểm rủi ro cho TicketHub M4

| # | Rủi ro | Khả năng | Ảnh hưởng | Mức | Vì sao chấm vậy |
|---|---|---|---|---|---|
| R1 | Một ghế bị bán cho hai người | 3 | 3 | **9** | Concurrency luôn dễ sai (CONC-01 đã tái hiện); bán trùng là mất tiền và uy tín |
| R2 | Hold không hết hạn, ghế bị "kẹt" | 2 | 3 | **6** | Logic thời gian + Redis TTL mới; ghế kẹt là mất doanh thu |
| R3 | Xác nhận hai lần tạo hai booking | 2 | 3 | **6** | Client hay thử lại khi mạng chậm ([G4.12](../gd4-backend/12-idempotency-retry.md)) |
| R4 | Migration làm mất/sai dữ liệu khi nâng cấp | 2 | 3 | **6** | Lần đầu có schema PostgreSQL |
| R5 | Tổng tiền tính sai | 1 | 3 | **3** | `Money` dùng `BigDecimal`, đã test kỹ ở M0 |
| R6 | API đổi làm hỏng client | 2 | 2 | **4** | Chưa có client ngoài ở M4, nhưng sắp có |
| R7 | Thông báo lỗi khó hiểu | 2 | 1 | **2** | Khó chịu nhưng không mất tiền |

Từ bảng này suy ra **độ sâu** test: R1 nhận unit + integration với PostgreSQL thật + test 100 luồng chạy lặp nhiều lần; R7 chỉ cần review và vài unit test thông báo.

> 💬 **Nói thật:** điểm số là **ước lượng có lý do**, không phải khoa học chính xác. Giá trị của bảng nằm ở chỗ nó buộc bạn **nói ra** vì sao test cái này kỹ hơn cái kia, và người khác có thể phản biện. Một rủi ro bị chấm thấp sai sẽ lộ ra khi ai đó hỏi "sao R3 chỉ là 2?".

---

## 4. Test plan cho M4: một ví dụ hoàn chỉnh

**Test plan** là tài liệu ngắn mô tả **chiến lược kiểm thử** cho một bản phát hành hoặc một mốc: kiểm cái gì, bằng cách nào, ở đâu, khi nào thì xong. Tiêu chuẩn quốc tế ISO/IEC/IEEE 29119-3 có mẫu rất đầy đủ; với một dự án như TicketHub, 1–2 trang là đủ, miễn trả lời được ba câu hỏi ở mục 1.

Dưới đây là test plan mẫu cho M4. Đọc kỹ cột "lý do": đó là phần làm test plan có giá trị, và là phần người phỏng vấn hay hỏi.

```markdown
# Test plan — TicketHub M4 (v0.4.0)

## 1. Mục tiêu
Chứng minh luồng giữ ghế → xác nhận → hủy chạy đúng trên PostgreSQL + Redis,
kể cả khi nhiều người tranh cùng một ghế; có coverage report và quality gate.

## 2. Phạm vi
Trong phạm vi:
- Domain (Seat, SeatCode, Money, Hold, Booking, Event) — mang từ M0 sang.
- REST API M3: tạo sự kiện, xem sơ đồ, giữ ghế, xác nhận, hủy.
- Lưu trữ PostgreSQL (migration, repository), hold TTL trên Redis.
- Concurrency: 100 người cùng giữ một ghế.
Ngoài phạm vi (và lý do):
- Thanh toán thật — chưa có tới M8; dùng bản giả.
- Đăng nhập/phân quyền — M7.
- Email/thông báo — M6.
- Load test ở quy mô flash sale — M8; M4 chỉ đo nhanh 50 req/s để có baseline.
- Web UI — chưa có.

## 3. Rủi ro và cách kiểm
| Rủi ro (mức)              | Unit | Integration | Concurrency | E2E API | Khác            |
| R1 bán trùng (9)          |  ✓   |  ✓ (PG thật) | ✓ 100 luồng × 100 lần | ✓ | Mutation trên domain |
| R2 hold kẹt (6)           |  ✓ Clock giả | ✓ Redis thật |  |  ✓ (tua đồng hồ) |   |
| R3 xác nhận đôi (6)       |  ✓   |  ✓          | ✓ 2 luồng   |  ✓      |                 |
| R4 migration (6)          |      |  ✓ chạy migration trên DB rỗng và DB có dữ liệu M3 | | |  |
| R6 đổi API (4)            |      |             |             |         | So OpenAPI trong CI |

## 4. Các mức test
- Unit (JUnit + AssertJ): domain, use case với repository giả. Chạy mỗi PR.
- Integration (Testcontainers: PostgreSQL, Redis): repository, migration, TTL. Mỗi PR.
- Concurrency: CountDownLatch + 100 luồng; lặp 100 lần. Mỗi PR (dưới 1 phút).
- E2E qua API: 3 luồng (mua vé, hold hết hạn, hủy vé). Mỗi PR.
- Mutation (PIT) trên domain: hằng đêm.

## 5. Môi trường và dữ liệu
- Máy dev và CI (GitHub Actions, ubuntu-latest, JDK 25), Docker cho Testcontainers.
- Mỗi test tự tạo dữ liệu riêng; không dùng dữ liệu dùng chung.
- Bộ dữ liệu lớn cho đo nhanh: 100 sự kiện × 600 ghế, sinh bằng script.

## 6. Tiêu chí vào (bắt đầu test chính thức khi)
- Mọi story M4 đạt Definition of Ready; build `main` xanh.
- Testcontainers chạy được trên CI.

## 7. Tiêu chí ra (M4 được coi là xong khi)
- 100% test case mức P0 đạt.
- 0 bug mức Critical/High còn mở; bug Medium còn mở có ghi trong release notes.
- Test concurrency R1: 100/100 lần chạy, mỗi lần đúng 1 người giữ được ghế.
- E2E: 3/3 xanh trong 10 lần chạy liên tiếp trên CI (không flaky).
- Quality gate xanh: branch coverage package domain ≥ 90%; Checkstyle/Spotless sạch.
- Mutation score domain ≥ 85%, mọi mutant sống đã được xem và ghi lý do.

## 8. Sản phẩm bàn giao
Báo cáo JaCoCo, báo cáo PIT, kết quả CI, danh sách bug đã biết, test plan này (cập nhật).

## 9. Lịch và trách nhiệm
Làm một mình: test viết cùng story (TDD); tuần cuối M4 dành cho E2E, chạy lặp, sửa flaky.
```

Giải thích các lựa chọn đáng bàn:

| Lựa chọn | Lý do | Phương án khác và vì sao không chọn |
|---|---|---|
| Ghi rõ **ngoài phạm vi kèm lý do** | Ai đọc cũng biết "không test thanh toán" là **quyết định**, không phải **quên** | Bỏ trống mục này: người đọc không phân biệt được |
| Concurrency **lặp 100 lần** | Race condition xuất hiện ngẫu nhiên; một lần xanh không chứng minh gì (CONC-01) | Chạy 1 lần: dễ "xanh may mắn" |
| E2E "**10 lần liên tiếp**" | Biến "không flaky" thành tiêu chí đo được | "E2E ổn định": không đo được |
| Coverage là **một** tiêu chí trong nhiều tiêu chí | Coverage không đủ (G5.05) nên đi kèm mutation và test case P0 | Chỉ dùng coverage: đẹp số mà rỗng |
| Bug Medium được phép mở **nếu ghi vào release notes** | Tiêu chí "0 bug" thường không thực tế; quan trọng là rủi ro còn lại được **biết** và **chấp nhận có chủ ý** | "0 bug mở": hoặc không bao giờ phát hành, hoặc team giấu bug |

**Tiêu chí vào/ra** (entry/exit criteria) là phần hay bị viết mơ hồ nhất. Một tiêu chí tốt phải **kiểm chứng được bằng có/không**: "100/100 lần", "≥ 90%", "0 bug Critical". "Hệ thống chạy ổn định" không phải tiêu chí.

---

## 5. Phân lớp tương đương (equivalence partitioning)

### 5.1. Ý tưởng

Chia tập đầu vào thành các **lớp** mà hệ thống **xử lý như nhau**. Nếu một giá trị trong lớp làm lộ lỗi, các giá trị khác trong lớp có lẽ cũng vậy; nếu một giá trị chạy đúng, các giá trị khác có lẽ cũng đúng. Vì vậy mỗi lớp chỉ cần **một** đại diện.

Ví dụ đời thường: kiểm tra máy bán nước nhận tiền. Không cần thử cả 1.000 tờ 10.000 đồng; thử **một** tờ 10.000, **một** tờ 20.000, **một** tờ rách, **một** tờ tiền giả, **một** đồng xu nước ngoài. Mỗi tờ đại diện cho một lớp mà máy xử lý theo một cách.

### 5.2. Áp dụng: `SeatCode.parse`

Đọc [`SeatCode.java`](../../../src/main/java/io/tickethub/domain/SeatCode.java): `parse` bỏ khoảng trắng hai đầu, đổi sang chữ hoa, rồi so với mẫu `([A-Z])([1-9][0-9]?)`. Từ code và [glossary](../../glossary.md) ("hàng A–Z, số 1–99"), các lớp là:

| # | Lớp | Hợp lệ? | Đại diện | Đã có trong `SeatCodeTest`? |
|---|---|---|---|---|
| V1 | Chữ hoa + số 1 chữ số | ✓ | `A1` | ✓ `acceptsValidCodes` |
| V2 | Chữ hoa + số 2 chữ số | ✓ | `B12` | ✓ |
| V3 | Chữ thường (được chuẩn hóa) | ✓ | `b12` | ✓ |
| V4 | Có khoảng trắng hai đầu | ✓ | `"  C3 "` | ✓ |
| I1 | `null` | ✗ | `null` | ✓ `@NullAndEmptySource` |
| I2 | Rỗng / chỉ khoảng trắng | ✗ | `""`, `" "` | ✓ |
| I3 | Thiếu số | ✗ | `A` | ✓ |
| I4 | Thiếu hàng | ✗ | `1` | ✓ |
| I5 | Số bắt đầu bằng 0 | ✗ | `A0`, `A01` | ✓ |
| I6 | Số quá 2 chữ số | ✗ | `A100` | ✓ |
| I7 | Hai chữ cái | ✗ | `AA1` | ✓ |
| I8 | Đảo thứ tự | ✗ | `1A` | ✓ |
| I9 | Ký tự đặc biệt / khoảng trắng giữa | ✗ | `A-1`, `A 1` | ✓ |
| I10 | Chữ ngoài A–Z (có dấu) | ✗ | `Ă1` | ✓ |

Bộ test hiện có của repo phủ đủ mọi lớp. Đây là lý do 28 test của `SeatCodeTest` có giá trị hơn 280 test chọn ngẫu nhiên: mỗi test đại diện cho **một cách xử lý khác nhau**.

Hai quy tắc khi thiết kế lớp **không hợp lệ**:

1. **Mỗi test chỉ sai một chỗ.** Nếu thử `"aa0"` (vừa hai chữ, vừa số 0) và nó bị từ chối, bạn không biết code từ chối vì lý do nào. Có thể đoạn kiểm tra số 0 bị hỏng mà test vẫn xanh nhờ đoạn kiểm tra hai chữ.
2. **Nghĩ theo cách code có thể sai, không chỉ theo đặc tả.** Lớp I10 (`Ă1`) không có trong đặc tả, nhưng `toUpperCase` có thể biến chữ có dấu thành thứ "giống" A–Z. Tên kỹ thuật cho kiểu nghĩ này là **đoán lỗi** (error guessing).

---

## 6. Giá trị biên (boundary value analysis)

### 6.1. Vì sao lỗi tụ ở biên?

Lập trình viên viết `<` thay vì `<=`, `> 99` thay vì `>= 99`, vòng lặp chạy thiếu hoặc thừa một lần (lỗi "off-by-one"). Những lỗi này chỉ lộ ra **ở đúng biên**: giá trị giữa khoảng như 50 thì `< 99` và `<= 99` cho cùng kết quả. [G5.05](05-chat-luong-code.md), mục 8.2, đã cho thấy một bug `>=` thay `>` sống sót qua 100% coverage chỉ vì không test nào dùng số 99.

### 6.2. Cách chọn giá trị

Với khoảng hợp lệ [min, max]:

- **Hai giá trị mỗi biên** (cách thường dùng): min − 1, min, max, max + 1.
- **Ba giá trị mỗi biên** (kỹ hơn): min − 1, min, min + 1, max − 1, max, max + 1.

Áp vào `SeatCode`, có **hai chiều**:

| Chiều | Khoảng | Ba giá trị mỗi biên |
|---|---|---|
| Hàng | `A`..`Z` | `@` (ký tự ngay trước `A`), `A`, `B`, `Y`, `Z`, `[` (ngay sau `Z`) |
| Số | 1..99 | 0, 1, 2, 98, 99, 100 |

### 6.3. Chạy thử trên `SeatCode` thật

Chương trình dưới đây gọi **constructor thật** của `SeatCode` với lưới 6 × 6 giá trị biên. Chạy sau khi `./mvnw compile`, từ thư mục gốc repo: `java -cp target/classes BoundaryDemo.java` (đặt file ở thư mục nháp thì sửa đường dẫn `-cp` cho đúng).

```java
import io.tickethub.domain.SeatCode;
import io.tickethub.domain.error.InvalidInputException;

/** Thử các giá trị biên của SeatCode thật. Chạy: java -cp target/classes BoundaryDemo.java */
public class BoundaryDemo {

  public static void main(String[] args) {
    char[] rows = {'@', 'A', 'B', 'Y', 'Z', '['};
    int[] numbers = {0, 1, 2, 98, 99, 100};

    System.out.print("hàng\\số");
    for (int n : numbers) {
      System.out.printf("%5d", n);
    }
    System.out.println();
    for (char r : rows) {
      System.out.printf("%7s", r);
      for (int n : numbers) {
        System.out.printf("%5s", accepts(r, n) ? "ok" : "x");
      }
      System.out.println();
    }
  }

  static boolean accepts(char row, int number) {
    try {
      new SeatCode(row, number);
      return true;
    } catch (InvalidInputException e) {
      return false;
    }
  }
}
```

Kết quả thật:

```
hàng\số    0    1    2   98   99  100
      @    x    x    x    x    x    x
      A    x   ok   ok   ok   ok    x
      B    x   ok   ok   ok   ok    x
      Y    x   ok   ok   ok   ok    x
      Z    x   ok   ok   ok   ok    x
      [    x    x    x    x    x    x
```

Vùng `ok` là hình chữ nhật khép kín, đúng đặc tả. Nếu có bug `>= MAX_NUMBER`, cột `99` sẽ toàn `x`; nếu có bug `row > 'Y'`, hàng `Z` sẽ toàn `x`. Bảng biên làm lỗi off-by-one **lộ ra bằng mắt**.

### 6.4. Đối chiếu với bộ test hiện có

| Giá trị biên | Được test ở đâu trong `SeatCodeTest` |
|---|---|
| Số 0, 100 (ngoài) | `rejectsNumberOutside1To99` (constructor: −1, 0, 100); `parse("A0")`, `parse("A100")` |
| Số 1, 99 (trong) | `parse("A1")`, `parse("Z99")` |
| Hàng `@`, `[` (ngoài) | `rejectsRowOutsideAtoZ` (`@`, `[`, cùng `a`, `1`) |
| Hàng `A`, `Z` (trong) | `parse("A1")`, `parse("Z99")` |
| Bốn góc A1, A99, Z1, Z99 | A1 và Z99 có; A99, Z1 chưa (không bắt buộc: hai chiều được kiểm tra độc lập trong code) |

Một chi tiết đáng để ý: `parse("A100")` bị từ chối bởi **mẫu regex** (tối đa 2 chữ số) chứ không phải bởi điều kiện `number > MAX_NUMBER`. Biên 100 của **constructor** chỉ được kiểm tra bởi test gọi thẳng `new SeatCode('A', 100)`. Cùng một biên nghiệp vụ, hai lớp phòng thủ, cần test ở cả hai lớp.

> ✅ **Tự kiểm tra 6:** SEAT-01 có lệnh `event create --rows 10 --cols 20`, và giả sử giới hạn là 1–26 hàng, 1–99 cột. Liệt kê giá trị biên cho `--rows`. Có giá trị nào **ngoài** phân tích biên mà bạn vẫn nên thử?
> <details><summary>Đáp án</summary>Biên: 0, 1, 2, 25, 26, 27. Ngoài biên, theo phân lớp tương đương và đoán lỗi: số âm (−1), không phải số (<code>abc</code>), thiếu tham số, số rất lớn vượt kiểu <code>int</code> (<code>99999999999</code>). Lý do chọn 26: hàng là chữ A–Z, hàng thứ 27 không có chữ để đặt tên.</details>

---

## 7. Chuyển trạng thái (state transition testing)

### 7.1. Khi nào dùng

Khi hành vi phụ thuộc **trạng thái hiện tại** chứ không chỉ đầu vào. Ví dụ đời thường: thẻ ATM. Rút tiền khi thẻ "đang hoạt động" thì được, khi "bị khóa" thì không; sai PIN 3 lần thì chuyển từ "hoạt động" sang "bị khóa". Cùng một hành động, kết quả khác nhau theo trạng thái.

`Seat` của TicketHub là máy trạng thái thật (DOM-03, [glossary](../../glossary.md) mục 3):

```
                hold()
   ┌───────────┐ ───────────► ┌──────┐  confirm()  ┌────────┐
   │ AVAILABLE │              │ HELD │ ──────────► │ BOOKED │
   └───────────┘ ◄─────────── └──────┘             └────────┘
        ▲          release()                            │
        └───────────────────────────────────────────────┘
                              cancel()
```

### 7.2. Bảng chuyển trạng thái: mọi trạng thái × mọi hành động

Sơ đồ chỉ vẽ 4 mũi tên **hợp lệ**. Nhưng lỗi hay nằm ở những mũi tên **không được vẽ**: chuyện gì xảy ra khi `confirm()` một ghế đang `AVAILABLE`? Bảng đầy đủ buộc bạn trả lời cho **mọi ô**:

| Từ \ Hành động | `hold` | `confirm` | `release` | `cancel` |
|---|---|---|---|---|
| `AVAILABLE` | → `HELD` | ✗ `InvalidSeatTransition` | ✗ `InvalidSeatTransition` | ✗ `InvalidSeatTransition` |
| `HELD` | ✗ `SeatNotAvailable` | → `BOOKED` | → `AVAILABLE` | ✗ `InvalidSeatTransition` |
| `BOOKED` | ✗ `SeatNotAvailable` | ✗ `InvalidSeatTransition` | ✗ `InvalidSeatTransition` | → `AVAILABLE` |

3 trạng thái × 4 hành động = **12 ô**: 4 ô hợp lệ, 8 ô lỗi. Đây đúng là ma trận trong [`SeatTransitionTest.java`](../../../src/test/java/io/tickethub/domain/SeatTransitionTest.java). Test đó còn có một mẹo đáng học: `matrixCoversEveryStatusAndAction()` kiểm tra bảng có **đủ 12 ô, không trùng**. Thêm trạng thái mới (ví dụ `BLOCKED` cho ghế hỏng) mà quên khai báo kết quả cho các ô mới, test đỏ ngay.

Với mỗi ô lỗi, test còn kiểm tra trạng thái **không đổi** sau lỗi (`"lỗi không được làm đổi trạng thái"`). Một bản cài đặt có thể ném lỗi **sau khi** đã lỡ đổi trạng thái; chỉ kiểm tra exception sẽ không bắt được.

### 7.3. Các mức phủ của chuyển trạng thái

| Mức phủ | Nghĩa | Số test cho `Seat` |
|---|---|---|
| Mọi trạng thái | Đi qua mỗi trạng thái ít nhất một lần | 3 |
| Mọi chuyển hợp lệ (0-switch) | Mỗi mũi tên hợp lệ được đi ít nhất một lần | 4 |
| Mọi chuyển không hợp lệ | Mỗi ô ✗ được thử | 8 |
| **Mọi cặp chuyển liên tiếp (1-switch)** | Mỗi **cặp** mũi tên nối đuôi nhau được đi ít nhất một lần | 5 (tính bên dưới) |

Vì sao cần mức 1-switch? Có những lỗi chỉ xuất hiện ở **chuyển thứ hai**: ví dụ `release()` đặt lại trạng thái nhưng quên xóa thông tin người giữ, nên lần `hold()` **tiếp theo** bị từ chối hoặc ghi nhầm chủ. Mỗi chuyển đơn lẻ đều đúng; chỉ chuỗi hai chuyển mới lộ lỗi.

Tính các cặp, từng bước. Đặt tên 4 chuyển hợp lệ: T1 `hold` (A→H), T2 `confirm` (H→B), T3 `release` (H→A), T4 `cancel` (B→A). Một cặp (X, Y) hợp lệ khi trạng thái **đích** của X bằng trạng thái **nguồn** của Y:

| Sau chuyển | Đang ở | Chuyển tiếp theo có thể | Cặp |
|---|---|---|---|
| T1 `hold` | `HELD` | T2, T3 | (hold, confirm), (hold, release) |
| T2 `confirm` | `BOOKED` | T4 | (confirm, cancel) |
| T3 `release` | `AVAILABLE` | T1 | (release, hold) |
| T4 `cancel` | `AVAILABLE` | T1 | (cancel, hold) |

**5 cặp.** Giờ đối chiếu với bộ test hiện có:

| Cặp | Test hiện có |
|---|---|
| (hold, confirm) | `SeatTest.confirmMakesHeldSeatBooked` |
| (hold, release) | `SeatTest.releaseMakesHeldSeatAvailableAgain` |
| (confirm, cancel) | `SeatTest.cancelMakesBookedSeatAvailableAgain` |
| (release, hold) | **Chưa có** |
| (cancel, hold) | **Chưa có** |

Hai cặp thiếu chính là hai câu hỏi nghiệp vụ quan trọng: "ghế **vừa được nhả** có giữ lại được không?" và "ghế **vừa bị hủy vé** có bán lại được không?". SEAT-07 (hàng chờ) phụ thuộc đúng hai cặp này: khi ghế trả lại, người đầu hàng chờ phải giữ được. Bạn sẽ viết hai test này ở bài 3, mục 13.

### 7.4. Máy trạng thái thứ hai: `Hold`

Ở SEAT-03/04, `Hold` cũng có máy trạng thái: `ACTIVE → CONFIRMED` hoặc `ACTIVE → EXPIRED` ([G0.09](../gd0-nen-tang/09-heap.md), mục 11). Áp dụng đúng quy trình trên: 3 trạng thái × các hành động (`confirm`, `expire`) → bảng đủ ô → test mọi ô → thêm các cặp 1-switch. Ô đáng chú ý: `confirm` trên hold đã `CONFIRMED` không phải lỗi mà là **trả lại booking cũ** (idempotent, SEAT-04). Mục 8 đi sâu chỗ này.

---

## 8. Bảng quyết định (decision table)

### 8.1. Khi nào dùng

Khi kết quả phụ thuộc vào **tổ hợp** nhiều điều kiện. Viết bằng `if` lồng nhau thì rất dễ sót một tổ hợp; bảng quyết định buộc bạn liệt kê **mọi** tổ hợp rồi gộp lại một cách có kiểm soát.

### 8.2. Ví dụ: xác nhận một hold (SEAT-04)

Acceptance criteria của [SEAT-04](../../TicketHub-M0-Backlog.md): xác nhận hold hết hạn thì báo lỗi `HoldExpired`; xác nhận hai lần cùng một hold không tạo hai booking. Các điều kiện ảnh hưởng tới kết quả:

| Điều kiện | Giá trị |
|---|---|
| C1. Hold có tồn tại? | Có / Không |
| C2. Hold thuộc khách đang xác nhận? (từ M7, khi có đăng nhập) | Có / Không |
| C3. Trạng thái hold | `ACTIVE` / `CONFIRMED` / `EXPIRED` |
| C4. `now` trước `expiresAt`? | Có / Không |

**Bước 1: đếm tổ hợp đầy đủ.** 2 × 2 × 3 × 2 = **24** tổ hợp.

**Bước 2: gộp các tổ hợp có cùng kết quả**, dùng "—" cho điều kiện không ảnh hưởng:

| Luật | C1 tồn tại | C2 đúng chủ | C3 trạng thái | C4 còn hạn | Kết quả | Số tổ hợp được gộp |
|---|---|---|---|---|---|---|
| L1 | Không | — | — | — | Lỗi "không tìm thấy hold" | 12 |
| L2 | Có | Không | — | — | Lỗi không có quyền (M7) | 6 |
| L3 | Có | Có | `ACTIVE` | Có | **Tạo booking**; hold → `CONFIRMED`; ghế → `BOOKED` | 1 |
| L4 | Có | Có | `ACTIVE` | Không | `HoldExpiredException` (đã quá hạn, dù chưa ai gọi `expireHolds`) | 1 |
| L5 | Có | Có | `CONFIRMED` | — | **Trả lại booking cũ**, không tạo booking mới | 2 |
| L6 | Có | Có | `EXPIRED` | — | `HoldExpiredException` | 2 |

**Bước 3: kiểm tra đã đủ.** 12 + 6 + 1 + 1 + 2 + 2 = **24**. Khớp bước 1, không sót, không trùng.

**Bước 4: mỗi luật thành ít nhất một test case.** 6 luật → 6 test. (L2 hoãn tới M7.)

Bảng làm lộ ra hai câu hỏi mà danh sách `if` dễ bỏ qua:

- **L4**: hold vẫn đang `ACTIVE` vì chưa ai gọi `expireHolds`, nhưng thời gian đã qua. Phải từ chối, nghĩa là `confirm` **tự kiểm tra thời gian**, không tin vào trạng thái. Đây chính là test số 8 trong [G0.09](../gd0-nen-tang/09-heap.md), mục 11.6.
- **L5 với C4 = Không**: khách xác nhận thành công lúc 20:03, mạng chập chờn, client gửi lại lúc 20:11 (sau `expiresAt`). Kết quả đúng là **trả booking cũ**, không phải `HoldExpired`. Nếu code kiểm tra hết hạn **trước** khi kiểm tra "đã xác nhận chưa", khách nhận lỗi dù đã mua thành công. Thứ tự các `if` trong code phải khớp với bảng.

"Không tìm thấy hold" hiện chưa có tên trong [glossary](../../glossary.md) mục 4. Đây là ví dụ bảng quyết định giúp **phát hiện thiếu sót trong đặc tả**: khi làm SEAT-04, thêm tên lỗi đó vào glossary trước khi đưa vào code.

> ✅ **Tự kiểm tra 8:** Nếu thêm điều kiện C5 "sự kiện đã bị hủy?" (Có/Không), bảng đầy đủ có bao nhiêu tổ hợp? Luật nào bị ảnh hưởng?
> <details><summary>Đáp án</summary>48 tổ hợp. Phải quyết định ưu tiên: nếu sự kiện đã hủy thì từ chối mọi xác nhận <b>mới</b> (L3 tách thành "sự kiện còn" → tạo booking, "sự kiện hủy" → lỗi). L5 (đã xác nhận) cần bàn với người làm nghiệp vụ: trả booking cũ (kèm trạng thái đã hoàn tiền) hay báo lỗi? Bảng quyết định biến câu hỏi mơ hồ thành câu hỏi cụ thể để hỏi đúng người.</details>

---

## 9. Các kỹ thuật bổ trợ

| Kỹ thuật | Ý tưởng | Ví dụ TicketHub |
|---|---|---|
| **Đoán lỗi** (error guessing) | Dựa vào kinh nghiệm về chỗ hay sai: null, rỗng, trùng lặp, Unicode, múi giờ, số rất lớn | `Ă1`; ngày diễn ra đúng nửa đêm theo giờ Việt Nam nhưng là ngày hôm trước theo UTC |
| **Kiểm thử khám phá** (exploratory testing) | Thử tự do nhưng **có mục tiêu và có thời hạn**, ghi lại phát hiện | Phiếu: "30 phút, cố làm một ghế bị bán hai lần qua CLI bằng mọi thứ tự lệnh có thể" |
| **Kiểm thử theo cặp** (pairwise) | Khi có nhiều tham số, mỗi cặp giá trị của hai tham số bất kỳ xuất hiện ít nhất một lần; số test giảm rất mạnh so với mọi tổ hợp | Cấu hình: hệ điều hành × JDK × locale × múi giờ cho bản CLI |
| **Kiểm thử tính chất** (property-based) | Mô tả **tính chất** luôn đúng, để thư viện sinh hàng trăm input ngẫu nhiên | "Với mọi mã ghế hợp lệ `c`, `SeatCode.parse(c.toString())` bằng `c`" |

Kiểm thử khám phá không phải "bấm lung tung". Nó có **phiếu nhiệm vụ** (charter): mục tiêu, phạm vi, thời gian; và kết thúc bằng ghi chép: đã thử gì, thấy gì, bug nào. Thứ nó tìm ra thường là thứ không ai nghĩ tới khi viết test case trước.

---

## 10. Regression testing

**Lỗi hồi quy** (regression) là thứ **đã từng chạy đúng** bị hỏng sau một thay đổi. Ví dụ: tối ưu `expireHolds` ở M3 làm hold vừa xác nhận bị nhả nhầm, dù M0 đã đúng.

- Bộ test tự động chạy trong CI ở mỗi PR **chính là** bộ test hồi quy của TicketHub. Mỗi lần CI xanh là một lần kiểm thử hồi quy toàn bộ.
- **Mỗi bug sửa xong để lại một test** tái hiện đúng bug đó ([G5.02](02-tdd.md)): viết test đỏ trước, sửa, test xanh. Bộ hồi quy nhờ vậy lớn dần đúng theo những chỗ **từng hỏng**, nơi khả năng hỏng lại cao nhất.
- Khi bộ test lớn và chậm (M8), có thể **chọn lọc**: chạy test liên quan tới phần thay đổi ở mỗi PR, chạy toàn bộ hằng đêm. Ở M0–M4, bộ test đủ nhanh để chạy hết mỗi lần; đừng tối ưu sớm.

---

## 11. Definition of Done

### 11.1. Bốn khái niệm hay bị lẫn

| Khái niệm | Áp dụng cho | Ai đặt ra | Ví dụ TicketHub |
|---|---|---|---|
| **Acceptance criteria** | **Một** story cụ thể | Người viết story (product owner) | SEAT-03: "giữ nhiều ghế là all-or-nothing" |
| **Definition of Ready** (DoR) | **Mọi** story, trước khi kéo vào sprint | Team | "Có acceptance criteria kiểm tra được; đã ước lượng" |
| **Definition of Done** (DoD) | **Mọi** story, trước khi đóng | Team | "Có unit test; CI xanh; lint sạch; merge qua PR" |
| **Tiêu chí ra** (exit criteria) | **Một** đợt test / bản phát hành | Test plan | "0 bug Critical; concurrency 100/100 lần" |

Acceptance criteria trả lời "story **này** làm đúng **việc** chưa?". DoD trả lời "story **này** được làm đúng **cách** chưa?". Một story có thể đạt mọi acceptance criteria mà vẫn chưa "Done" vì chưa có test hoặc chưa review.

### 11.2. DoD hiện tại của TicketHub

Từ [`TicketHub-M0-Backlog.md`](../../TicketHub-M0-Backlog.md), mục 3:

- [ ] Code nằm trên branch riêng, merge qua PR (kể cả làm một mình)
- [ ] Tự review PR theo checklist (mục 5, story INF-05)
- [ ] Có unit test; toàn bộ test pass trên CI
- [ ] Lint/format sạch
- [ ] Ghi Big-O cho thao tác chính (với story thuộc Epic DSA)
- [ ] Cập nhật README/CHANGELOG nếu có thay đổi với người dùng
- [ ] Commit theo Conventional Commits

### 11.3. DoD tốt là DoD kiểm chứng được

Một DoD "làm cho có" là danh sách đẹp mà không ai kiểm. Cách chữa: với **mỗi** mục, trả lời "**ai hoặc cái gì** kiểm tra mục này, và **khi nào**?" Mục nào máy kiểm được thì giao cho máy.

| Mục DoD | Kiểm bằng | Tự động? |
|---|---|---|
| Merge qua PR | Ruleset bảo vệ `main` trên GitHub (không push thẳng) | ✅ |
| Tên nhánh đúng quy ước | Hook `.githooks/pre-push` | ✅ (máy của bạn) |
| Commit theo Conventional Commits | Hook `.githooks/commit-msg` | ✅ (máy của bạn) |
| Toàn bộ test pass trên CI | `ci.yml` chạy `./mvnw verify`; bắt buộc xanh trước khi merge | ✅ |
| Lint/format sạch | Spotless + Checkstyle trong `verify` ([G5.05](05-chat-luong-code.md)) | ✅ |
| Có unit test cho hành vi **mới** | Review PR; từ M4: `jacoco:check` chống tụt coverage | Một phần |
| Tự review theo checklist | Checklist trong PR template, tick từng ô | ❌ (kỷ luật) |
| Ghi Big-O | Mục bắt buộc trong PR template của story DSA | ❌ |
| Cập nhật README/CHANGELOG | Checklist PR | ❌ |

Mục nào còn ❌ là mục dễ bị bỏ qua nhất khi vội. Đặt chúng vào PR template để ít nhất phải **chủ động** bỏ qua chứ không vô tình quên.

### 11.4. DoD lớn lên theo mốc

DoD không cố định. Mỗi mốc thêm năng lực thì thêm mục tương ứng, và **chỉ thêm khi có công cụ kiểm**:

| Mốc | Thêm vào DoD | Kiểm bằng |
|---|---|---|
| M3 | Có integration test nếu chạm database/Redis; OpenAPI được cập nhật nếu đổi API | Testcontainers trong CI; so OpenAPI trong CI |
| M4 | Không làm tụt coverage domain; không thêm mutant sống chưa giải thích | `jacoco:check`; báo cáo PIT hằng đêm |
| M6 | Có log/metric cho luồng mới | Review + dashboard |
| M7 | Không có lỗ hổng mức cao mới | Quét dependency, SAST trong CI |

Story DOC-02 yêu cầu ghi DoD vào `CONTRIBUTING.md`: đó là nơi DoD "sống", còn backlog chỉ là bản đầu tiên.

---

## 12. Báo cáo bug tốt

Repo có template issue cho bug. Một báo cáo bug tốt cho phép **người khác tái hiện** mà không phải hỏi lại:

```markdown
**Tóm tắt:** Xác nhận lại hold đã xác nhận, sau thời điểm hết hạn, trả lỗi HoldExpired thay vì booking cũ.

**Các bước tái hiện**
1. `event create --name "Rock Night" --date 2027-03-01 --rows 2 --cols 3`  → eventId = e1
2. `seat hold e1 A1 --ttl 60`  → holdId = h1
3. `booking confirm h1`  (trong vòng 60 giây)  → OK, bookingId = b1
4. Chờ hơn 60 giây, chạy lại `booking confirm h1`

**Mong đợi:** trả lại booking b1 (SEAT-04: xác nhận hai lần không tạo hai booking; luật L5 bảng quyết định).
**Thực tế:** `Lỗi: Lần giữ đã hết hạn` (exit code 1).

**Môi trường:** tickethub 0.1.0-SNAPSHOT (commit abc123), JDK 25, Windows 10.
**Mức độ nghiêm trọng:** High — khách đã mua thành công nhưng nhận thông báo lỗi.
**Ưu tiên:** P1.
```

**Severity** (mức độ nghiêm trọng) đo **hậu quả kỹ thuật/nghiệp vụ**; **priority** (ưu tiên) đo **sửa trước hay sau**. Thường đi cùng nhau nhưng không phải luôn luôn:

| Bug | Severity | Priority | Vì sao |
|---|---|---|---|
| Ghế bị bán cho hai người | Critical | P0 | Mất tiền, mất uy tín |
| Sai chính tả tên TicketHub trên trang chủ trước buổi ra mắt | Low | P0 | Hậu quả nhỏ nhưng ai cũng thấy, sửa ngay |
| Lệnh `seat path` (P2) sai khi sân có hơn 500 vật cản | Medium | P3 | Tính năng ít dùng, trường hợp hiếm |

---

## 13. Luyện tập

### Bài 1: Phân lớp và biên cho TTL

SEAT-03 có `seat hold <eventId> A1 A2 --ttl 600`. Giả sử TTL hợp lệ là 60–900 giây, mặc định 600 nếu không truyền. Thiết kế test case (phân lớp tương đương + giá trị biên). Mỗi test case ghi: đầu vào, mong đợi.

<details>
<summary>🔑 Lời giải</summary>

Lớp tương đương: thiếu tham số (dùng mặc định) · hợp lệ 60–900 · nhỏ hơn 60 · lớn hơn 900 · không phải số · số âm · số vượt kiểu `int`.

| # | Đầu vào `--ttl` | Mong đợi | Kỹ thuật |
|---|---|---|---|
| 1 | (không truyền) | TTL = 600 | Lớp "thiếu" |
| 2 | 59 | Lỗi dữ liệu không hợp lệ | Biên dưới − 1 |
| 3 | 60 | OK | Biên dưới |
| 4 | 61 | OK | Biên dưới + 1 |
| 5 | 500 | OK | Đại diện lớp hợp lệ |
| 6 | 899 | OK | Biên trên − 1 |
| 7 | 900 | OK | Biên trên |
| 8 | 901 | Lỗi | Biên trên + 1 |
| 9 | 0, −5 | Lỗi | Lớp số âm/0 |
| 10 | `abc` | Lỗi cú pháp tham số (picocli báo) | Lớp không phải số |
| 11 | `99999999999` | Lỗi, không tràn số | Đoán lỗi |

Kiểm tra thêm: với TTL 60, hold hết hạn **đúng** tại t0 + 60 s (biên thời gian, dùng `Clock` giả).

</details>

### Bài 2: Bảng quyết định cho "hủy booking"

Hủy booking (SEAT-04, mở rộng): chỉ chủ booking được hủy; booking đã hủy thì hủy lại không lỗi (idempotent); chỉ được hủy khi còn **ít nhất** 48 giờ trước giờ diễn; hủy thì ghế về `AVAILABLE`. Lập bảng đầy đủ, gộp, kiểm tra tổng, rồi liệt kê test case kèm giá trị biên cho điều kiện 48 giờ.

<details>
<summary>🔑 Lời giải</summary>

Điều kiện: C1 đúng chủ? (C/K) · C2 trạng thái booking (`CONFIRMED`/`CANCELLED`) · C3 còn ≥ 48 giờ? (C/K). Tổ hợp đầy đủ: 2 × 2 × 2 = **8**.

| Luật | C1 | C2 | C3 | Kết quả | Số tổ hợp |
|---|---|---|---|---|---|
| L1 | Không | — | — | Lỗi không có quyền | 4 |
| L2 | Có | `CANCELLED` | — | Trả kết quả hủy cũ (idempotent) | 2 |
| L3 | Có | `CONFIRMED` | Có | Hủy: booking `CANCELLED`, ghế `AVAILABLE` (hoàn tiền từ M8) | 1 |
| L4 | Có | `CONFIRMED` | Không | Từ chối theo chính sách | 1 |

Tổng 4 + 2 + 1 + 1 = 8 ✓.

Test case: 1 cho mỗi luật, cộng biên của C3 (giờ diễn 20:00 ngày 01/03): hủy lúc 19:59:59 ngày 27/02 (còn 48 giờ 1 giây → L3), **20:00:00 ngày 27/02 (còn đúng 48 giờ → L3 vì "ít nhất")**, 20:00:01 ngày 27/02 (→ L4). Câu chữ "ít nhất" là nơi bug `>` / `>=` ẩn nấp; nếu đặc tả không nói rõ, **hỏi lại** trước khi code.

</details>

### Bài 3: Viết hai test 1-switch còn thiếu

Mục 7.3 chỉ ra repo chưa test hai cặp (release, hold) và (cancel, hold). Viết chúng vào `SeatTest` (hoặc một class test mới trong `io.tickethub.domain`). Chạy `./mvnw verify`.

**Kết quả mong đợi:** test mới xanh ngay (code hiện tại đúng); `verify` xanh, gồm cả Spotless và Checkstyle.

Câu hỏi: test xanh ngay từ đầu thì có giá trị gì? (Gợi ý: nghĩ tới SEAT-07 và mutation testing.)

<details>
<summary>🔑 Lời giải</summary>

Đã chạy thật trên bản sao repo: 5 test xanh, Spotless và Checkstyle sạch.

```java
package io.tickethub.domain;

import static io.tickethub.domain.SeatStatus.AVAILABLE;
import static io.tickethub.domain.SeatStatus.BOOKED;
import static io.tickethub.domain.SeatStatus.HELD;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Phủ mọi cặp chuyển trạng thái liên tiếp hợp lệ (1-switch coverage) của {@link Seat}. */
class SeatTransitionPairsTest {

  private final Seat seat = new Seat(SeatCode.parse("A1"));

  @Test
  void holdThenConfirm() {
    seat.hold();
    seat.confirm();

    assertThat(seat.status()).isEqualTo(BOOKED);
  }

  @Test
  void holdThenRelease() {
    seat.hold();
    seat.release();

    assertThat(seat.status()).isEqualTo(AVAILABLE);
  }

  @Test
  void confirmThenCancel() {
    seat.hold();
    seat.confirm();
    seat.cancel();

    assertThat(seat.status()).isEqualTo(AVAILABLE);
  }

  @Test
  void releasedSeatCanBeHeldAgain() {
    seat.hold();
    seat.release();

    seat.hold();

    assertThat(seat.status()).isEqualTo(HELD);
  }

  @Test
  void cancelledSeatCanBeHeldAgain() {
    seat.hold();
    seat.confirm();
    seat.cancel();

    seat.hold();

    assertThat(seat.status()).isEqualTo(HELD);
  }
}
```

(Nếu thêm vào `SeatTest` thì chỉ cần hai test cuối; ba test đầu đã có ở đó.)

Giá trị của test xanh ngay: nó là **lưới an toàn cho tương lai**. Ở SEAT-03/07, `Seat` sẽ có thêm thông tin (ai đang giữ, hold nào). Ai đó thêm trường `heldBy` vào `hold()` mà quên xóa ở `release()`/`cancel()`, rồi thêm kiểm tra "`heldBy` phải rỗng" vào `hold()`: hai test này đỏ ngay, trước khi hàng chờ bị hỏng trên thực tế. Test không chỉ để bắt bug **hiện có**, mà để **chặn** bug sắp được viết ra.

</details>

### Bài 4: Test case cho SEAT-05

[SEAT-05](../../TicketHub-M0-Backlog.md) gợi ý N ghế liền nhau (sliding window), acceptance criteria có "test biên: N = 1, N = số cột, hàng kín, ghế trống nằm rải rác". Với sơ đồ 3 hàng × 6 cột, thiết kế ít nhất 8 test case dùng cả phân lớp, giá trị biên và đoán lỗi. Mỗi test case vẽ sơ đồ nhỏ và ghi kết quả mong đợi.

<details>
<summary>🔑 Lời giải mẫu</summary>

Ký hiệu: `.` trống, `X` đã bán. "Tốt nhất" = hàng gần sân khấu (A) và gần giữa nhất.

| # | Sơ đồ | N | Mong đợi | Kỹ thuật |
|---|---|---|---|---|
| 1 | Cả sơ đồ trống | 1 | A3 hoặc A4 (gần giữa nhất của hàng A; luật hòa phải được định nghĩa) | Biên dưới N |
| 2 | Cả sơ đồ trống | 6 | A1–A6 | Biên trên N = số cột |
| 3 | Cả sơ đồ trống | 7 | Rỗng + thông báo | Biên trên + 1 |
| 4 | Bất kỳ | 0, −1 | Lỗi dữ liệu không hợp lệ | Lớp không hợp lệ |
| 5 | Hàng A `XXXXXX`, B, C trống | 2 | Ở hàng B | Hàng kín |
| 6 | Mọi hàng `.X.X.X` | 2 | Rỗng (đủ ghế trống nhưng không liền nhau) | Rải rác: đoán lỗi kinh điển |
| 7 | A `XX..XX`, B trống | 2 | A3–A4 (hàng A ưu tiên hơn) | Cửa sổ nằm giữa |
| 8 | A `....XX` | 4 | A1–A4 (cửa sổ chạm biên trái) | Biên vị trí của cửa sổ |
| 9 | A `XX....` | 4 | A3–A6 (cửa sổ chạm biên phải) | Lỗi off-by-one ở cuối mảng |
| 10 | Có ghế `HELD` (`H`) | 2 | Ghế `H` coi như không trống | Phân lớp trạng thái ghế |

Test 8 và 9 bắt lỗi kinh điển của sliding window: vòng lặp dừng sớm một vị trí, bỏ sót cửa sổ cuối cùng.

</details>

### Bài 5: Kiểm DoD của chính bạn

Lấy PR gần nhất bạn đã merge. Đi qua từng mục DoD ở mục 11.2 và ghi: đạt / không đạt / không áp dụng, kèm **bằng chứng** (link CI, dòng trong PR...). Mục nào bạn không đưa ra được bằng chứng?

<details>
<summary>💡 Gợi ý</summary>

Thường là "tự review theo checklist" và "cập nhật README/CHANGELOG": không công cụ nào kiểm, nên dễ quên nhất. Cách chữa: thêm hai ô tick vào PR template ([G1.10](../gd1-cong-cu/10-code-review.md)), và từ nay coi "không có bằng chứng" là "chưa đạt".

</details>

---

## 14. Áp dụng vào TicketHub

### 14.1. Ở M0, ngay bây giờ

- Với mỗi story SEAT/DOM, trước khi viết test (TDD, [G5.02](02-tdd.md)), lập nhanh: **lớp tương đương + biên** cho mỗi đầu vào; **bảng trạng thái** nếu có máy trạng thái; **bảng quyết định** nếu có từ 3 điều kiện trở lên. Dán bảng đó vào mô tả PR: người review thấy ngay bạn đã nghĩ tới trường hợp nào.
- Viết hai test 1-switch còn thiếu của `Seat` (bài 3) trong một PR nhỏ `test/DOM-03-seat-transition-pairs`.
- Story DOC-02: chép DoD vào `CONTRIBUTING.md` kèm cột "kiểm bằng gì" (mục 11.3).

### 14.2. Ở M4: test plan là sản phẩm bắt buộc

Theo [SWE Roadmap](../../SWE-Roadmap.md), M4 phải có **test plan, coverage report, quality gate**. Các quyết định:

| Quyết định | Gợi ý | Phương án khác đã cân nhắc |
|---|---|---|
| Test plan để ở đâu? | `docs/testing/test-plan-m4.md`, cập nhật qua PR như code | Wiki ngoài repo: lệch phiên bản với code |
| Độ dài? | 1–2 trang theo mẫu mục 4 | Mẫu đầy đủ ISO 29119: quá nặng cho dự án một người |
| Truy vết yêu cầu → test? | Bảng "acceptance criteria → tên test" trong test plan | Công cụ quản lý test chuyên dụng: thừa ở quy mô này |
| Tiêu chí ra lấy số từ đâu? | Coverage hiện tại (chống tụt), mutation từ báo cáo PIT, concurrency theo CONC-02 (100/100 lần) | Số "đẹp" tự đặt (100% coverage): không có lý do |

### 14.3. Ghi chú cho PR

```markdown
### Thiết kế test case (SEAT-04)
- Bảng quyết định cho `confirm`: 4 điều kiện, 24 tổ hợp → 6 luật (L2 hoãn tới M7).
- Test cho L5 gồm cả trường hợp xác nhận lại SAU expiresAt → trả booking cũ.
- Phát hiện thiếu: tên lỗi "không tìm thấy hold" chưa có trong glossary → đã thêm.
- Biên thời gian: confirm tại expiresAt − 1 ms (OK) và đúng expiresAt (HoldExpired).
```

---

## 15. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Test mọi thứ với cùng một độ sâu | Thời gian có hạn bị chia đều cho cả chỗ ít rủi ro | Chấm rủi ro, test sâu chỗ rủi ro cao |
| Chỉ thử giá trị "đẹp" giữa khoảng (5, 50) | Lỗi `<`/`<=` chỉ lộ ở biên | Giá trị biên: min−1, min, max, max+1 |
| Một test invalid sai nhiều chỗ cùng lúc | Không biết code từ chối vì lý do nào | Mỗi test invalid chỉ sai một chỗ |
| Chỉ test các mũi tên **có** trên sơ đồ trạng thái | Lỗi nằm ở các ô không vẽ | Bảng đủ mọi trạng thái × mọi hành động |
| Không test chuỗi chuyển trạng thái | Lỗi ở chuyển thứ hai (thông tin cũ không được xóa) | Phủ 1-switch: mọi cặp chuyển liên tiếp |
| Viết `if` lồng nhau thay vì lập bảng quyết định | Sót tổ hợp, sai thứ tự kiểm tra (mục 8.2, L5) | Lập bảng, gộp, kiểm tra tổng số tổ hợp |
| Test plan không có mục "ngoài phạm vi" | Không phân biệt "quyết định không test" với "quên test" | Ghi rõ ngoài phạm vi kèm lý do |
| Tiêu chí ra mơ hồ ("chạy ổn định") | Không kiểm chứng được | Tiêu chí có/không: "10/10 lần xanh", "0 bug Critical" |
| "Xong" nhưng chưa có test, chưa merge | DoD chỉ nằm trên giấy | Mỗi mục DoD có công cụ hoặc người kiểm |
| Sửa bug mà không để lại test | Bug quay lại ở lần sửa sau | Test tái hiện bug trước, rồi mới sửa |
| Báo bug "không chạy được" | Không ai tái hiện được | Bước tái hiện + mong đợi/thực tế + môi trường |

---

## 16. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Bạn có một tuần để test trước khi phát hành, không đủ để test hết. Bạn làm gì?</summary>

Kiểm thử theo rủi ro: liệt kê rủi ro, chấm khả năng × ảnh hưởng, xếp hạng. Dồn công sức vào rủi ro cao nhất (ví dụ bán trùng ghế, tiền), dùng nhiều mức test cho chúng; rủi ro thấp chỉ kiểm cơ bản. Ghi rõ cái gì **không** test và vì sao, để người quyết định phát hành biết rủi ro còn lại. Trong mỗi vùng, dùng phân lớp tương đương và giá trị biên để chọn ít test mà tìm được nhiều lỗi. Đặt tiêu chí ra đo được từ đầu để biết khi nào dừng.

</details>

<details>
<summary><b>Q2.</b> Phân lớp tương đương và giá trị biên khác nhau thế nào? Dùng chung ra sao?</summary>

Phân lớp tương đương chia đầu vào thành các nhóm được xử lý như nhau và lấy một đại diện mỗi nhóm, để **giảm số test**. Giá trị biên chọn giá trị **ở rìa** mỗi lớp, vì lỗi `<`/`<=` và off-by-one tụ ở đó. Dùng chung: xác định lớp trước, rồi với mỗi lớp có thứ tự (khoảng số, độ dài chuỗi) thì lấy thêm các giá trị biên. Ví dụ `SeatCode`: lớp số hợp lệ 1–99 → biên 0, 1, 99, 100 (hoặc thêm 2, 98).

</details>

<details>
<summary><b>Q3.</b> Kiểm thử chuyển trạng thái là gì? 0-switch và 1-switch khác nhau ra sao?</summary>

Dùng cho hệ thống có hành vi phụ thuộc trạng thái. Lập bảng mọi trạng thái × mọi sự kiện, xác định kết quả mỗi ô (chuyển sang đâu hay lỗi), test cả ô hợp lệ lẫn không hợp lệ. 0-switch: mỗi chuyển hợp lệ được đi ít nhất một lần. 1-switch: mỗi **cặp** chuyển liên tiếp được đi ít nhất một lần; bắt được lỗi chỉ lộ ra ở chuyển thứ hai (ví dụ ghế vừa nhả không giữ lại được). Với `Seat` của TicketHub: 4 chuyển hợp lệ, 8 ô lỗi, 5 cặp 1-switch.

</details>

<details>
<summary><b>Q4.</b> Definition of Done khác acceptance criteria thế nào?</summary>

Acceptance criteria riêng cho **từng story**, mô tả hành vi nghiệp vụ cần đạt ("giữ nhiều ghế là all-or-nothing"). DoD chung cho **mọi story**, mô tả tiêu chuẩn chất lượng của việc làm ("có test, CI xanh, đã review, đã merge"). Story đạt hết acceptance criteria mà chưa có test thì vẫn chưa Done. DoD tốt phải kiểm chứng được, mỗi mục có công cụ hoặc người kiểm; và lớn dần theo năng lực của team.

</details>

<details>
<summary><b>Q5.</b> Severity và priority khác nhau thế nào? Cho ví dụ hai thứ ngược nhau.</summary>

Severity là mức độ nghiêm trọng của hậu quả; priority là thứ tự cần sửa. Thường đi cùng nhau, nhưng không phải luôn: lỗi chính tả tên công ty trên trang chủ trước buổi ra mắt là severity thấp, priority cao; lỗi làm sập một tính năng hiếm dùng trong trường hợp hiếm là severity cao, priority có thể thấp nếu có cách tránh.

</details>

---

## 17. Ôn tập

### 17.1. Tóm tắt

- Không thể test hết (2.574 mã ghế hợp lệ; ~4,7 × 10²² cách chọn 8 ghế). Chọn **vùng** theo rủi ro (khả năng × ảnh hưởng), chọn **giá trị** bằng kỹ thuật thiết kế test case.
- Test plan: mục tiêu, phạm vi (gồm **ngoài phạm vi có lý do**), rủi ro → mức test, môi trường, tiêu chí vào/ra **đo được**.
- Phân lớp tương đương: một đại diện mỗi lớp; mỗi test invalid sai một chỗ. Giá trị biên: min−1, min, max, max+1.
- Chuyển trạng thái: bảng đủ mọi trạng thái × hành động (12 ô cho `Seat`), thêm 1-switch (5 cặp; repo còn thiếu 2).
- Bảng quyết định: đếm đủ tổ hợp, gộp bằng "—", kiểm tra tổng; thứ tự `if` trong code phải khớp bảng.
- DoD áp dụng cho mọi story, mỗi mục phải có cách kiểm; acceptance criteria cho từng story; tiêu chí ra cho một bản phát hành.

### 17.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Mức rủi ro tính thế nào? | Khả năng × ảnh hưởng |
| Giá trị biên (2 giá trị mỗi biên) cho số ghế 1–99? | 0, 1, 99, 100 |
| Vì sao mỗi test invalid chỉ sai một chỗ? | Để biết code từ chối vì đúng lý do |
| Bảng chuyển trạng thái của `Seat` có bao nhiêu ô? | 12 (3 trạng thái × 4 hành động) |
| 1-switch coverage là gì? | Mọi cặp chuyển liên tiếp hợp lệ được đi ít nhất một lần |
| Hai cặp 1-switch repo còn thiếu? | (release, hold) và (cancel, hold) |
| Bảng quyết định `confirm` có bao nhiêu tổ hợp, bao nhiêu luật? | 24 tổ hợp, 6 luật |
| Xác nhận lại hold đã `CONFIRMED` sau `expiresAt` thì sao? | Trả booking cũ (L5), không phải HoldExpired |
| DoD khác acceptance criteria? | DoD cho mọi story (làm đúng cách); AC cho một story (làm đúng việc) |
| Một tiêu chí ra tốt trông thế nào? | Kiểm được bằng có/không, có con số |

### 17.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người bạn: **"Nếu chỉ được viết 10 test cho việc nhập mã ghế, bạn chọn 10 cái nào, và vì sao 10 cái đó tốt hơn 1.000 mã ghế ngẫu nhiên?"** Nếu bạn nói được ý "mỗi test đại diện cho một cách xử lý khác nhau, và các test ở biên bắt lỗi `<` với `<=`", bạn đã hiểu phần cốt lõi.

### 17.4. Luyện thêm

- Lập bảng chuyển trạng thái và 1-switch cho `Hold` (`ACTIVE`, `CONFIRMED`, `EXPIRED`) trước khi làm SEAT-03/04.
- Lập bảng quyết định cho `waitlist join` (SEAT-07): sự kiện còn ghế? khách đã trong hàng chờ? khách đang giữ ghế của sự kiện đó?

## Đọc thêm

- ISTQB Certified Tester Foundation Level Syllabus v4.0 (miễn phí trên istqb.org): chương 4 "Test Analysis and Design" (các kỹ thuật ở mục 5–9) và chương 5 "Managing the Test Activities" (test plan, tiêu chí vào/ra, rủi ro).
- Lee Copeland, *A Practitioner's Guide to Software Test Design*: từng kỹ thuật thiết kế test case, có nhiều ví dụ.
- Cem Kaner, James Bach, Bret Pettichord, *Lessons Learned in Software Testing*: kinh nghiệm thực tế về chiến lược test và báo cáo bug.
- Elisabeth Hendrickson, *Explore It!*: kiểm thử khám phá có phiếu nhiệm vụ.
- ISO/IEC/IEEE 29119-3: mẫu tài liệu kiểm thử (test plan) đầy đủ, để tham khảo khi làm ở tổ chức lớn.
