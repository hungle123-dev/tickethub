# G5.01 — Test pyramid, unit test, AAA, test double

| | |
|---|---|
| **Mức** | 🟢 Cần ngay |
| **Thời lượng** | Đọc 75–90 phút · Luyện tập 2–3 giờ · Áp dụng: dùng cho mọi story từ nay |
| **Cần biết trước** | [G0.03 Value object, entity](../gd0-nen-tang/03-value-object-entity.md) · [G1.04 Maven](../gd1-cong-cu/04-maven.md) (phase `test`) · lambda và method reference trong [G0.01](../gd0-nen-tang/01-java-hien-dai.md) |
| **Dùng cho** | Definition of Done của **mọi story** ("Có unit test") · DOM-02, DOM-03 (đọc lại test đã có) · SEAT-03 (inject `Clock`) · DOM-05 (test use case không cần CLI) |
| **Roadmap** | GĐ5 — Test pyramid, unit test, AAA, mock/stub/fake/spy |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** unit test là gì, vì sao nó chạy trong mili giây, và **đặt nó lên kim tự tháp test** cùng các đánh đổi thật (có số đo trên chính TicketHub).
2. **Mô tả** chuyện gì xảy ra khi gõ `./mvnw test`: Surefire, JUnit Platform, vì sao mỗi test có một đối tượng test mới, khác nhau giữa *failure* và *error*.
3. **Mổ xẻ** bốn file test thật của repo (`SeatTest`, `SeatTransitionTest`, `MoneyTest`, `SeatCodeTest`), chỉ ra được điều gì làm chúng tốt, và **đoán trước** test nào sẽ đỏ khi code bị sửa sai.
4. **Viết** test theo AAA, đặt tên theo hành vi, dùng test tham số hóa của **JUnit 6.1.3** (`@ValueSource`, `@CsvSource`, `@EnumSource`, `@MethodSource`...) và AssertJ đúng cách.
5. **Test exception** mà không rơi vào các bẫy làm test "xanh mà vô dụng".
6. **Chọn đúng** loại test double (dummy, stub, fake, spy, mock) cho từng tình huống, và tự viết được chúng bằng tay.
7. **Test code phụ thuộc thời gian** bằng `Clock` được inject, không bao giờ phải `Thread.sleep`.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Unit test là gì ──► 3. Kim tự tháp test ──► 4. Bên trong ./mvnw test
                                                                        │
     8. AssertJ ◄── 7. Test tham số hóa ◄── 6. AAA, đặt tên ◄── 5. Mổ xẻ 4 file test thật
        │
        ▼
 9. Test exception ──► 10. Test double ──► 11. Thời gian và Clock ──► 12. Luyện tập
                                                                          │
        16. Ôn tập ◄── 15. Phỏng vấn ◄── 14. Sai lầm hay gặp ◄── 13. Áp dụng vào TicketHub
```

---

## 1. Bài toán: sửa một dòng, ai kiểm tra lại 12 trường hợp?

### 1.1. Tình huống

Ghế trong TicketHub có 3 trạng thái và 4 hành động, tức **3 × 4 = 12 tổ hợp** (bảng ở [glossary](../../glossary.md) mục 3). Chỉ 4 tổ hợp là hợp lệ, 8 tổ hợp còn lại phải ném đúng loại lỗi **và không được làm đổi trạng thái ghế**.

Một hôm bạn muốn "dọn" method `hold()` trong `Seat` cho gọn. Bạn viết lại thành thế này:

```java
public void hold() {
  SeatStatus old = status;
  status = HELD;                                   // đổi trước...
  if (old != AVAILABLE) {
    throw new SeatNotAvailableException(code, old); // ...kiểm tra sau
  }
}
```

Nhìn qua thì vẫn đúng: giữ ghế trống thì thành `HELD`, giữ ghế không trống thì ném `SeatNotAvailableException`. Nhưng có một lỗi: khi ném lỗi, **trạng thái đã bị đổi rồi**. Một ghế đã bán (`BOOKED`), ai đó bấm "giữ" thì nhận thông báo lỗi, nhưng ghế âm thầm chuyển thành `HELD`. Mười phút sau lượt giữ "hết hạn", ghế về `AVAILABLE` và **được bán lần thứ hai**.

### 1.2. Cách ngây thơ: kiểm tra bằng tay

Cách đầu tiên ai cũng nghĩ tới: viết một hàm `main` in ra rồi nhìn.

```java
public static void main(String[] args) {
  Seat seat = new Seat(SeatCode.parse("A1"));
  seat.hold();
  seat.confirm();
  System.out.println(seat.status());   // nhìn: BOOKED, ok
  seat.hold();                          // ném lỗi → chương trình dừng luôn ở đây
  System.out.println(seat.status());   // dòng quan trọng nhất thì không bao giờ chạy
}
```

Cách này hỏng ở bốn chỗ:

| Vấn đề | Hậu quả |
|---|---|
| **Phải có người đọc** kết quả và so trong đầu | Người mệt thì đọc sót. Không ai đọc lại 12 dòng mỗi lần sửa code |
| **Dừng ở exception đầu tiên** | Muốn kiểm tra tổ hợp lỗi thì phải bọc `try/catch` từng dòng, rồi lại phải đọc |
| **Không lặp lại tự động** | Sửa code tuần sau, không ai nhớ chạy lại `main` này |
| **Không chạy trong CI** | PR vẫn xanh dù bug ở trên đã vào code |

### 1.3. Cách có hệ thống: unit test

Repo TicketHub hiện có **75 unit test**. Mình đã chạy thử chúng với bản `hold()` lỗi ở trên: **2 test đỏ ngay**, và tên của chúng chỉ đúng chỗ hỏng:

```
[ERROR]   SeatTest.holdingABookedSeatFailsWithSeatNotAvailable
[ERROR]   SeatTransitionTest.transition:100 [lỗi không được làm đổi trạng thái]
[ERROR] Tests run: 75, Failures: 2, Errors: 0, Skipped: 0
```

Cả 75 test chạy hết **dưới 1 giây** (đo trên máy mình: tổng thời gian các test cộng lại khoảng 0,85 giây; phần lớn thời gian của lệnh Maven là khởi động JVM và biên dịch). Rẻ tới mức bạn có thể chạy sau mỗi lần sửa code.

Đó là lý do bài này tồn tại. Phần còn lại sẽ trả lời: **test tốt trông như thế nào, vì sao nó bắt được lỗi trên, và làm sao tự viết được như vậy.**

---

## 2. Unit test là gì?

### 2.1. Ví dụ đời thường

Một xưởng lắp xe máy kiểm tra **từng linh kiện** trước khi lắp: bugi đánh lửa được không, má phanh có đủ dày không. Mỗi phép thử mất vài giây, làm trên bàn, không cần nổ máy. Nếu bugi hỏng, họ biết ngay **chính là bugi**.

Sau đó họ mới **lái thử cả chiếc xe**. Lái thử chậm hơn nhiều, cần đường, cần xăng, và nếu xe khựng thì chưa biết do bugi, xăng hay bộ chế hòa khí.

Unit test là bước kiểm tra linh kiện. Lái thử là integration test và E2E test (bài [G5.03](03-integration-test.md), [G5.04](04-e2e-contract-load.md)).

### 2.2. Định nghĩa

**Unit test** là một đoạn code tự động kiểm tra **một đơn vị hành vi** nhỏ của hệ thống, chạy **nhanh** (mili giây), **cô lập** (không đụng tới database, mạng, file, đồng hồ thật), và **tự biết đúng sai** (không cần người đọc kết quả).

"Đơn vị" (unit) không nhất thiết là một class. Có hai trường phái:

| Trường phái | "Một unit" là | Phụ thuộc của unit thì sao? |
|---|---|---|
| **Classical** (còn gọi Detroit, Chicago) | Một **hành vi**, có thể đi qua vài class | Dùng đồ thật, chỉ thay thứ chậm hoặc dùng chung (DB, mạng, đồng hồ) |
| **London** (mockist) | Một **class** | Thay **mọi** cộng tác viên bằng mock |

TicketHub theo trường phái **classical**: `SeatTest` dùng `SeatCode` thật, không ai mock `SeatCode`. Mục 10 sẽ giải thích vì sao.

### 2.3. Ba tính chất làm unit test rẻ

Ba tính chất ở định nghĩa không phải để cho đẹp. Mỗi tính chất trả lời một câu hỏi thực tế:

| Tính chất | Câu hỏi | Mất tính chất này thì |
|---|---|---|
| **Nhanh** | Có dám chạy sau mỗi lần sửa không? | Test 5 phút thì người ta chỉ chạy trước khi push, lỗi bị phát hiện muộn |
| **Cô lập** | Đỏ thì lỗi nằm ở đâu? | Test đụng DB đỏ có thể do code, do DB chưa chạy, do dữ liệu test khác để lại |
| **Xác định** (deterministic) | Chạy lại có ra cùng kết quả không? | Test "lúc xanh lúc đỏ" (flaky): người ta quen bấm chạy lại, rồi bỏ qua cả lỗi thật |

Người ta hay tóm thành **FIRST**: **F**ast, **I**ndependent (test này không phụ thuộc test khác), **R**epeatable (máy nào, lúc nào cũng cùng kết quả), **S**elf-validating (tự xanh/đỏ), **T**imely (viết cùng lúc với code, hoặc trước code như [G5.02 TDD](02-tdd.md)).

---

## 3. Kim tự tháp test (test pyramid) và các đánh đổi thật

### 3.1. Hình dạng

Mike Cohn đưa ra hình kim tự tháp trong sách *Succeeding with Agile* (2009):

```
            /\          E2E: chạy cả hệ thống như người dùng thật
           /  \         ít test, chậm, dễ vỡ, nhưng gần thực tế nhất
          /────\
         /      \       Integration: vài thành phần + hạ tầng thật (PostgreSQL, Redis)
        /────────\      số lượng vừa, chạy theo giây
       /          \
      /            \    Unit: một hành vi, không I/O
     /______________\   rất nhiều test, chạy theo mili giây
```

### 3.2. Số đo thật, không phải cảm tính

Mình đã đo trên máy mình (Windows, Docker Desktop), cùng một bài toán "giữ ghế A1":

| Tầng | Ví dụ | Thời gian | Khi đỏ, biết lỗi ở đâu? |
|---|---|---|---|
| Unit | 75 test hiện có của TicketHub | **< 1 giây** cho cả 75 test | Rất rõ: tên test + dòng code |
| Integration | 6 test JDBC với PostgreSQL trong Testcontainers ([G5.03](03-integration-test.md)) | **9–18 giây**, phần lớn là khởi động container; mỗi test 0,05–1,6 giây | Khá rõ, nhưng có thể do SQL, cấu hình, Docker |
| E2E | Gọi API thật qua HTTP (M4 trở đi) | Thường tính bằng phút cho cả bộ | Mơ hồ: lỗi có thể ở bất kỳ tầng nào |

Từ bảng này thấy ngay vì sao hình dạng là kim tự tháp: muốn kiểm tra kỹ **logic** (12 tổ hợp trạng thái ghế, mọi biên của `SeatCode`) thì làm ở tầng rẻ nhất. Tầng trên chỉ cần kiểm tra **chỗ nối** mà tầng dưới không thấy được.

### 3.3. Phản mẫu: cây kem ốc quế

```
     ________________
     \              /   rất nhiều E2E, kiểm tra cả logic qua giao diện
      \            /
       \──────────/     vài integration
        \        /
         \──────/       gần như không có unit test
          \    /
           \  /
            \/
```

Bộ test kiểu này chạy hàng chục phút, hay đỏ vì lý do ngẫu nhiên (mạng chậm, timeout), và khi đỏ thì phải điều tra cả buổi. Người ta dần thôi tin vào nó.

### 3.4. Nói thật về kim tự tháp

- **Kim tự tháp là kinh nghiệm, không phải định luật.** Sách *Software Engineering at Google* (chương 11 "Testing Overview") chia test theo **kích thước**: *small* (một process, không I/O), *medium* (một máy, được dùng localhost), *large* (nhiều máy), và gợi ý tỉ lệ khoảng 80% / 15% / 5%. Đó là gợi ý cho một công ty cụ thể, không phải con số bắt buộc.
- **Có mô hình khác.** Frontend hay nói tới "testing trophy" (nhiều integration hơn unit). Hệ thống nhiều microservice mỏng (mỗi service chủ yếu gọi service khác) có khi dồn trọng tâm vào integration test, vì logic nằm ở chỗ nối. Mô hình đúng phụ thuộc **logic nằm ở đâu**.
- **Với TicketHub**, logic nằm dày đặc trong domain (trạng thái ghế, all-or-nothing, heap hết hạn, gợi ý ghế liền nhau). Vì vậy kim tự tháp hợp lý. Ở M3–M4, khi có PostgreSQL và Redis, tầng integration sẽ dày lên ([G5.03](03-integration-test.md)).
- **Ở M0 gần như chỉ có tầng unit.** `TicketHubAppTest` chạy picocli trong bộ nhớ (không mở process, không đụng file), nên vẫn là test nhỏ, dù nó đi qua nhiều class.

---

## 4. Bên trong: chuyện gì xảy ra khi gõ `./mvnw test`?

Biết cơ chế bên dưới giúp bạn đọc được báo cáo lỗi và tránh được những bug khó hiểu (ví dụ test chạy riêng thì xanh, chạy chung thì đỏ).

### 4.1. Từ Maven tới từng method test

```
./mvnw test
   │
   ▼
Maven chạy lifecycle tới phase "test":  compile → test-compile → test
   │                                     (G1.04)
   ▼
maven-surefire-plugin 3.6.1 (khai báo trong pom.xml)
   │  1. Tìm class test theo mẫu tên mặc định:
   │     **/Test*.java, **/*Test.java, **/*Tests.java, **/*TestCase.java
   │  2. Mở một JVM riêng (fork) để chạy test
   ▼
JUnit Platform (junit-platform-launcher 6.1.3)
   │  "Khám phá" (discovery): hỏi từng engine xem class nào là test
   ▼
JUnit Jupiter engine (junit-jupiter-engine 6.1.3)
   │  Với MỖI method có @Test / @ParameterizedTest:
   │    a. tạo MỘT ĐỐI TƯỢNG MỚI của class test (gọi constructor, khởi tạo field)
   │    b. chạy @BeforeEach (nếu có)
   │    c. chạy method test
   │    d. chạy @AfterEach (nếu có)
   ▼
Kết quả → console + target/surefire-reports/*.txt, *.xml
```

Mục `<dependency>` `junit-jupiter` trong `pom.xml` là một "aggregator": nó kéo theo `junit-jupiter-api` (các annotation bạn dùng), `junit-jupiter-params` (test tham số hóa) và `junit-jupiter-engine` (thứ chạy test). Phiên bản lấy từ `junit-bom` 6.1.3 ở `dependencyManagement`, nên không cần ghi version từng cái.

> 💬 **JUnit 5 hay 6?** Backlog M0 ghi "JUnit 5" vì lúc viết backlog JUnit 6 chưa ra. `pom.xml` hiện dùng **JUnit 6.1.3**. JUnit 6 giữ nguyên tên package `org.junit.jupiter.api` và gần như toàn bộ API của JUnit 5; thay đổi lớn là yêu cầu Java 17 trở lên và đánh số phiên bản chung cho Platform lẫn Jupiter. Mọi đoạn code trong bài này đã được chạy với 6.1.3. Tài liệu và bài hướng dẫn viết cho JUnit 5 hầu hết vẫn dùng được.

### 4.2. Mỗi test một đối tượng mới: vì sao `SeatTest` an toàn

Mở `SeatTest`, bạn sẽ thấy ghế được khai báo **một lần** ở field:

```java
class SeatTest {

  private final Seat seat = new Seat(SeatCode.parse("A1"));
  ...
  @Test
  void holdMakesSeatHeld() {
    seat.hold();          // đổi trạng thái ghế
    ...
  }

  @Test
  void confirmingAnAvailableSeatFails() {
    assertThatThrownBy(seat::confirm) ... // cần ghế đang AVAILABLE
  }
}
```

Nếu hai test dùng chung **một** ghế, `holdMakesSeatHeld` chạy trước sẽ để lại ghế `HELD`, và test sau sẽ đỏ một cách khó hiểu. Thực tế không có chuyện đó, vì JUnit tạo **đối tượng `SeatTest` mới cho từng test**, nên field `seat` được khởi tạo lại. Mình đã kiểm chứng bằng một class thử có hai test `first` (gọi `seat.hold()`) và `second`, in ra mã định danh của đối tượng test:

```
constructor: test instance 181252244
second -> seat A1(AVAILABLE) in 181252244
constructor: test instance 25936709
first  -> seat A1(AVAILABLE) in 25936709
```

Hai điều rút ra từ kết quả này:

1. Mỗi test chạy trên **một đối tượng khác** (hai số khác nhau), và ghế luôn bắt đầu từ `AVAILABLE`.
2. Method `second` chạy **trước** `first`. Thứ tự mặc định của JUnit là cố định giữa các lần chạy, nhưng **cố tình không theo thứ tự viết** trong file. Đừng bao giờ viết test phụ thuộc vào việc test khác đã chạy trước.

Cơ chế này gọi là **vòng đời mỗi method** (`PER_METHOD`, mặc định của JUnit Jupiter). Với `@Nested`, JUnit tạo mới cả đối tượng lớp ngoài lẫn lớp trong cho từng test, nên các test trong `SeatTest.ValidTransitions` cũng có ghế riêng.

> ⚠️ Field `static` thì **không** được tạo lại. Một `static List<...>` bị test này thêm phần tử sẽ còn nguyên khi test sau chạy. Đây là nguồn gốc của loại bug "chạy riêng thì xanh, chạy chung thì đỏ".

### 4.3. Failure khác Error thế nào?

Surefire phân biệt hai loại đỏ:

| Loại | Khi nào | Thường có nghĩa là |
|---|---|---|
| **Failure** | Một assertion sai: AssertJ hay JUnit ném `AssertionError` | Code chạy được nhưng **kết quả sai** |
| **Error** | Một exception khác bay ra khỏi method test (`NullPointerException`, exception nghiệp vụ không ai bắt...) | Code **nổ** ở chỗ test không lường trước |

Ví dụ thật: mình sửa `release()` thành `transition(BOOKED, AVAILABLE)` (sai, đúng phải là từ `HELD`). Kết quả:

```
[ERROR]   SeatTransitionTest.transition:97                        ← failure: ô BOOKED + RELEASE
                                                                     mong đợi lỗi nhưng không có lỗi nào
[ERROR]   SeatTest.releaseMakesHeldSeatAvailableAgain » InvalidSeatTransition
          Ghế A1 không thể chuyển từ HELD sang AVAILABLE           ← error: exception bay ra
[ERROR]   SeatTransitionTest.transition:93 » InvalidSeatTransition ...   ← error: ô HELD + RELEASE
[ERROR] Tests run: 75, Failures: 1, Errors: 2, Skipped: 0
```

Đọc báo cáo, bạn nên nhìn cả hai con số. Nhiều *Error* hơn *Failure* thường là dấu hiệu code ném exception ở chỗ không ai ngờ.

> ✅ **Tự kiểm tra 4.** (a) Một class tên `SeatMapTests.java` có được Surefire chạy không? `SeatMapSpec.java` thì sao? (b) Vì sao khai báo ghế ở field `private final` trong `SeatTest` không làm các test ảnh hưởng nhau? (c) Nếu đổi field đó thành `private static final Seat seat = ...` thì chuyện gì có thể xảy ra?
> <details><summary>Đáp án</summary>(a) <code>SeatMapTests</code> có (khớp mẫu <code>**/*Tests.java</code>). <code>SeatMapSpec</code> thì không, trừ khi cấu hình thêm <code>includes</code> cho Surefire. (b) Vì JUnit tạo đối tượng test mới cho từng test, field được khởi tạo lại. (c) Một ghế dùng chung cho cả class: test nào gọi <code>hold()</code> trước sẽ làm các test sau đỏ hoặc xanh tùy thứ tự chạy. Test trở nên phụ thuộc lẫn nhau.</details>

---

## 5. Mổ xẻ bốn file test thật trong repo

Cách học viết test nhanh nhất là **đọc test tốt** và hỏi "vì sao họ viết thế này". Mở bốn file trong `src/test/java/io/tickethub/domain/` song song với bài.

### 5.1. `SeatTest`: một ghế, mọi bước chuyển

**Cấu trúc tổng thể:**

```
SeatTest
├── newSeatIsAvailable                         ← trạng thái ban đầu
├── rejectsNullCode                            ← bất biến của constructor
├── seatsWithSameCodeAreDifferentEntities      ← ngữ nghĩa entity (G0.03)
├── ValidTransitions (@Nested)                 ← 4 bước chuyển hợp lệ
│   ├── holdMakesSeatHeld
│   ├── confirmMakesHeldSeatBooked
│   ├── releaseMakesHeldSeatAvailableAgain
│   └── cancelMakesBookedSeatAvailableAgain
└── InvalidTransitions (@Nested)               ← các bước chuyển bị cấm quan trọng nhất
    ├── holdingAHeldSeatFailsWithSeatNotAvailable
    ├── holdingABookedSeatFailsWithSeatNotAvailable
    ├── confirmingAnAvailableSeatFails
    ├── releasingAnAvailableSeatFails
    └── cancellingAHeldSeatFails
```

`@Nested` gom test theo nhóm, nên trong IDE và báo cáo bạn thấy một cây có nghĩa. Đọc tên nhóm và tên test là hiểu đặc tả của `Seat` mà không cần mở `Seat.java`.

**Điều tốt thứ nhất: mỗi test kiểm tra một hành vi, theo AAA.**

```java
@Test
void confirmMakesHeldSeatBooked() {
  seat.hold();                                  // Arrange: đưa ghế về HELD
  seat.confirm();                               // Act: đúng một hành động đang test

  assertThat(seat.status()).isEqualTo(BOOKED);  // Assert
}
```

(Trong repo, `hold()` và `confirm()` đứng liền nhau, không có dòng trống ở giữa, vì Arrange chỉ một dòng. Mục 6 nói kỹ về AAA.)

**Điều tốt thứ hai: test lỗi kiểm tra đủ ba thứ.** Hãy nhìn kỹ test này:

```java
@Test
void holdingAHeldSeatFailsWithSeatNotAvailable() {
  seat.hold();

  assertThatThrownBy(seat::hold)
      .isInstanceOfSatisfying(                                   // (1) đúng loại lỗi
          SeatNotAvailableException.class,
          e -> assertThat(e.status()).isEqualTo(HELD))           // (2) lỗi mang đúng dữ liệu
      .hasMessageContaining("A1");                               // (2) thông điệp có ích cho người dùng
  assertThat(seat.status()).isEqualTo(HELD);                     // (3) trạng thái KHÔNG đổi
}
```

Dòng (3) là loại assertion bắt được bug ở mục 1.1. Nhiều người viết test lỗi chỉ kiểm tra "có ném exception đúng loại", và bỏ qua câu hỏi quan trọng hơn: **sau khi lỗi, hệ thống có còn ở trạng thái đúng không?**

Nhưng hãy để ý một chi tiết tinh tế. Với bug ở mục 1.1, test **này** vẫn **xanh**: ghế đang `HELD`, bản lỗi gán `status = HELD` rồi mới ném lỗi, nên trạng thái sau vẫn là `HELD`. Test bắt được bug là test **anh em** của nó, `holdingABookedSeatFailsWithSeatNotAvailable`, vì ở đó ghế đang `BOOKED` mà bị đổi thành `HELD`. Đó là lý do cần kiểm tra **cả hai** trạng thái không trống, không chỉ một.

**Điều tốt thứ ba: test cả những điều "hiển nhiên".** `seatsWithSameCodeAreDifferentEntities` khẳng định hai `Seat` cùng mã `A1` là **khác nhau**. Nghe hiển nhiên, nhưng nếu một ngày ai đó "tiện tay" sinh `equals` cho `Seat`, ghế `A1` của Rock Night và `A1` của Jazz Day sẽ bằng nhau, và một `HashSet<Seat>` sẽ nuốt mất một ghế. Test này giữ quyết định thiết kế ở [G0.03](../gd0-nen-tang/03-value-object-entity.md) khỏi bị phá âm thầm.

### 5.2. `SeatTransitionTest`: biến đặc tả thành bảng

`SeatTest` kiểm tra 4 bước hợp lệ và 5 bước bị cấm. Vậy 3 ô còn lại thì sao? `SeatTransitionTest` trả lời bằng cách kiểm tra **cả 12 ô** dưới dạng bảng:

```java
private static final List<Case> MATRIX =
    List.of(
        ok(AVAILABLE, HOLD, HELD),
        fails(AVAILABLE, CONFIRM, InvalidSeatTransitionException.class),
        fails(AVAILABLE, RELEASE, InvalidSeatTransitionException.class),
        fails(AVAILABLE, CANCEL, InvalidSeatTransitionException.class),
        fails(HELD, HOLD, SeatNotAvailableException.class),
        ok(HELD, CONFIRM, BOOKED),
        ok(HELD, RELEASE, AVAILABLE),
        fails(HELD, CANCEL, InvalidSeatTransitionException.class),
        fails(BOOKED, HOLD, SeatNotAvailableException.class),
        fails(BOOKED, CONFIRM, InvalidSeatTransitionException.class),
        fails(BOOKED, RELEASE, InvalidSeatTransitionException.class),
        ok(BOOKED, CANCEL, AVAILABLE));
```

Đặt bảng này cạnh bảng chuyển trạng thái trong glossary, bạn so được từng ô bằng mắt. **Test đã trở thành đặc tả.**

Bốn kỹ thuật đáng học trong file này:

**(a) Một test tham số hóa chạy 12 lần.**

```java
@ParameterizedTest(name = "{0}")
@MethodSource("matrix")
void transition(Case testCase) { ... }
```

`@MethodSource("matrix")` gọi method `static Stream<Case> matrix()` để lấy dữ liệu. `name = "{0}"` dùng `toString()` của `Case` làm tên hiển thị, nên IDE hiện `AVAILABLE + HOLD -> HELD`, `HELD + CANCEL -> InvalidSeatTransitionException`... (File báo cáo XML của Surefire mặc định chỉ ghi `transition(Case)[1]`, `transition(Case)[2]`..., còn tên đẹp hiện trong IDE.)

**(b) Test kiểm tra chính cái bảng (meta-test).**

```java
@Test
void matrixCoversEveryStatusAndAction() {
  int expectedCells = SeatStatus.values().length * Action.values().length;

  assertThat(MATRIX)
      .extracting(c -> c.from() + "+" + c.action())
      .doesNotHaveDuplicates()
      .hasSize(expectedCells);
}
```

Giả sử sau này thêm trạng thái `BLOCKED` (ghế bị khóa, không bán). `SeatStatus.values().length` thành 4, `expectedCells` thành 16, bảng vẫn 12 dòng, test đỏ. Bạn **bị buộc** phải nghĩ về 4 ô mới. Đây là cách biến "đừng quên" thành "không thể quên".

**(c) Hàm chuẩn bị có tự kiểm tra.**

```java
private static Seat seatIn(SeatStatus status) {
  Seat seat = new Seat(SeatCode.parse("A1"));
  if (status == HELD || status == BOOKED) {
    seat.hold();
  }
  if (status == BOOKED) {
    seat.confirm();
  }
  assertThat(seat.status()).as("chuẩn bị ghế").isEqualTo(status);
  return seat;
}
```

Dòng `assertThat(...).as("chuẩn bị ghế")` bảo vệ phần **Arrange**. Nếu sau này `hold()` hỏng, test sẽ đỏ với nhãn "chuẩn bị ghế", và bạn biết ngay lỗi nằm ở bước chuẩn bị, không phải ở hành động đang kiểm tra.

**(d) `isExactlyInstanceOf` thay vì `isInstanceOf`.** `isInstanceOf(DomainException.class)` chấp nhận mọi lớp con. `isExactlyInstanceOf` đòi đúng lớp đó. Ở đây hai loại lỗi `SeatNotAvailableException` và `InvalidSeatTransitionException` là anh em, nên dùng chính xác là đúng tinh thần đặc tả: giữ một ghế đã bán là "ghế không còn trống", không phải "chuyển trạng thái sai".

> 💬 **Nói thật về logic trong test.** Lời khuyên phổ biến là "test không được có `if`/`for`", vì logic trong test có thể sai. Method `transition` lại có một `if (testCase.succeeds())`. Đây là thỏa hiệp có chủ ý: nhánh chỉ phụ thuộc vào **dữ liệu** của bảng, rất ngắn, và chính bảng được meta-test canh giữ. Đổi lại, 12 ô nằm gọn trên một màn hình. Nếu logic trong test dài hơn vài dòng, hãy tách thành các test riêng.

### 5.3. `MoneyTest`: tiền và những cái bẫy của `BigDecimal`

**`isEqualByComparingTo` thay vì `isEqualTo`:**

```java
assertThat(money.amount()).isEqualByComparingTo("500000");
```

Vì sao không `isEqualTo(new BigDecimal("500000"))`? Vì `BigDecimal.equals` so cả **giá trị lẫn số chữ số thập phân** (scale). Mình thử viết:

```java
assertThat(Money.of("10.5", "USD").amount()).isEqualTo(new BigDecimal("10.5"));
```

Kết quả đỏ, dù về mặt toán học hai số bằng nhau:

```
expected: 10.5
 but was: 10.50
```

`Money` đã chuẩn hóa USD về 2 chữ số thập phân, nên `amount()` là `10.50`. `isEqualByComparingTo` dùng `compareTo`, chỉ so giá trị. Còn khi so **hai `Money`** với nhau thì `isEqualTo` lại đúng, vì `Money` đã chuẩn hóa scale trong constructor (`sameValueWithDifferentScaleIsEqual` kiểm tra đúng điều này).

**Kiểm tra tính bất biến:**

```java
@Test
void operationsDoNotChangeOriginal() {
  Money original = Money.vnd(100);

  original.plus(Money.vnd(50));
  original.times(10);

  assertThat(original).isEqualTo(Money.vnd(100));
}
```

Value object phải bất biến ([G0.03](../gd0-nen-tang/03-value-object-entity.md)). Test này canh giữ điều đó: nếu ai đó "tối ưu" `plus` bằng cách sửa trực tiếp trường bên trong, test đỏ.

**Test lỗi số học dấu phẩy động:** `plusHasNoFloatingPointError` kiểm tra `0.10 + 0.20 = 0.30`. Với `double`, `0.1 + 0.2` ra `0.30000000000000004`. Test ghi lại **lý do tồn tại** của việc dùng `BigDecimal`.

**Một test, nhiều assert, nhưng một hành vi:** `rejectsNulls` có 3 dòng `assertThatThrownBy`. Điều này không vi phạm "mỗi test một hành vi", vì cả ba cùng kiểm tra **một** hành vi: "từ chối null". Quy tắc đúng là **một hành vi mỗi test**, không phải **một assert mỗi test**.

**`@CsvSource` với chuỗi rỗng:**

```java
@CsvSource({"abc, VND", "'', VND", "1000.5, VND", "10.123, USD", "100, XYZ"})
```

`''` (hai dấu nháy đơn) nghĩa là **chuỗi rỗng**. Nếu để trống hẳn (`", VND"`), JUnit hiểu là **null**. Mục 7 tóm tắt các luật này.

### 5.4. `SeatCodeTest`: nghệ thuật chọn giá trị biên

Mở `rejectsInvalidCodes` và đọc danh sách đầu vào:

```java
@NullAndEmptySource
@ValueSource(strings = {" ", "A", "1", "A0", "A01", "A100", "AA1", "1A", "A-1", "A 1", "Ă1"})
```

Không có giá trị nào được chọn ngẫu nhiên. Mỗi giá trị đại diện cho một **lớp lỗi**:

| Giá trị | Kiểm tra điều gì |
|---|---|
| `null`, `""`, `" "` | Rỗng theo ba nghĩa khác nhau |
| `"A"`, `"1"` | Thiếu một nửa |
| `"A0"`, `"A100"` | **Ngay ngoài biên** số ghế 1–99 |
| `"A01"` | Số 0 đứng đầu: về số thì bằng 1, về định dạng thì sai |
| `"AA1"`, `"1A"`, `"A-1"`, `"A 1"` | Sai cấu trúc |
| `"Ă1"` | Chữ cái tiếng Việt, ngoài A–Z |

Còn `acceptsValidCodes` kiểm tra **ngay trong biên**: `A1` (nhỏ nhất), `Z99` (lớn nhất), chữ thường `b12`, và `'  C3 '` (có khoảng trắng). Để ý dấu nháy đơn quanh `'  C3 '`: không có nháy, JUnit sẽ **tự cắt khoảng trắng** hai đầu và test mất ý nghĩa.

Đẹp nhất là test hàng ghế:

```java
@ValueSource(chars = {'a', '@', '[', '1'})
void rejectsRowOutsideAtoZ(char row) { ... }
```

Trong bảng mã ASCII, `'@'` (64) đứng **ngay trước** `'A'` (65), và `'['` (91) đứng **ngay sau** `'Z'` (90). Người viết test đã chọn đúng hai ký tự **sát biên** nhất. Nếu điều kiện kiểm tra hàng bị **nới** ra một đơn vị (ví dụ viết nhầm `row > LAST_ROW + 1`), chỉ ký tự sát biên như `'['` mới bắt được; còn nếu bị **siết** lại một đơn vị (viết nhầm `row >= LAST_ROW`), thì `Z99` trong `acceptsValidCodes` bắt được. Cặp test "ngay trong biên" và "ngay ngoài biên" luôn đi cùng nhau.

**Test thứ tự:** `ordersByRowThenNumberNotAlphabetically` sắp `B1, A10, A2` và mong đợi `A2, A10, B1`. So chuỗi thì `"A10" < "A2"` (vì ký tự `'1'` < `'2'`). Mình thử đổi comparator thành `Comparator.comparing(SeatCode::toString)`: đúng test này đỏ, và AssertJ chỉ rõ vị trí sai.

> ✅ **Tự kiểm tra 5.** (a) Vì sao `SeatTest` cần **cả** `holdingAHeldSeat...` lẫn `holdingABookedSeat...`, dù cả hai đều kiểm tra "giữ ghế không trống thì lỗi"? (b) Nếu ai đó đổi regex của `SeatCode` thành `([A-Z])([0-9]{1,2})`, test nào đỏ? (Gợi ý: `"A0"` vẫn bị từ chối, nhưng vì lý do khác.)
> <details><summary>Đáp án</summary>(a) Vì một bug có thể chỉ lộ ra ở một trong hai trạng thái. Bug "đổi trạng thái trước rồi mới kiểm tra" ở mục 1.1 không đổi gì với ghế đang <code>HELD</code> (gán <code>HELD</code> lên <code>HELD</code>), chỉ lộ ra với ghế <code>BOOKED</code>. (b) Chỉ ô <code>"A01"</code> của <code>rejectsInvalidCodes</code>. <code>"A0"</code> khớp regex mới nhưng constructor <code>SeatCode</code> vẫn từ chối số 0, nên ô đó vẫn xanh. <code>"A01"</code> thì khớp regex, <code>Integer.parseInt("01")</code> ra 1, hợp lệ, nên không có lỗi nào: test đỏ. Mình đã chạy thử, đúng 1 test đỏ.</details>

---

## 6. AAA và cách đặt tên

### 6.1. Arrange – Act – Assert

Mọi unit test đều có ba phần, theo thứ tự:

| Phần | Làm gì | Câu hỏi |
|---|---|---|
| **Arrange** | Dựng đối tượng, đưa về trạng thái cần thiết | "Bối cảnh là gì?" |
| **Act** | Gọi **một** hành động đang kiểm tra | "Chuyện gì xảy ra?" |
| **Assert** | Kiểm tra kết quả quan sát được | "Kết quả phải ra sao?" |

Cách viết khác là **Given – When – Then**, khớp với acceptance criteria trong backlog ([G2.03](../gd2-quy-trinh/03-yeu-cau.md)). Hai cách là một.

Các luật thực hành:

- **Act chỉ một dòng** (hoặc một câu lệnh). Hai hành động trong Act thường nghĩa là bạn đang kiểm tra hai hành vi.
- **Ngăn các phần bằng dòng trống**, không cần comment `// Arrange`. Repo TicketHub làm vậy.
- **Arrange dài là mùi thiết kế.** Phải dựng 20 dòng mới test được một method, có thể class đang phụ thuộc quá nhiều thứ. Dùng hàm hỗ trợ như `seatIn(status)` khi cần, nhưng đừng giấu thông tin quan trọng của test vào đó.
- **Khi Act ném lỗi**, Act và Assert gộp làm một: `assertThatThrownBy(() -> act()).isInstanceOf(...)`.

### 6.2. Đặt tên test là viết một câu

Khi test đỏ trên CI lúc nửa đêm, **tên test là thứ đầu tiên bạn đọc**. Nó phải trả lời "hành vi nào hỏng" mà chưa cần mở code.

| Tên | Đánh giá |
|---|---|
| `test1`, `testHold`, `seatTest` | ❌ Không nói được gì |
| `holdWorks` | ❌ "Works" là sao? |
| `holdMakesSeatHeld` | ✅ Hành vi + kết quả |
| `holdingABookedSeatFailsWithSeatNotAvailable` | ✅ Bối cảnh + hành động + kết quả |
| `ordersByRowThenNumberNotAlphabetically` | ✅ Nói cả điều **không** được làm |

Repo dùng kiểu **câu camelCase, không có tiền tố `test`** (từ JUnit 4 đã không cần tiền tố nữa). Có một lý do kỹ thuật bắt buộc kiểu này: Checkstyle của repo (`config/checkstyle/checkstyle.xml`) bật luật `MethodName` với mẫu mặc định `^[a-z][a-zA-Z0-9]*$` và **áp dụng cả cho test** (`includeTestSourceDirectory` trong `pom.xml`). Kiểu tên có gạch dưới như `hold_whenSeatBooked_throws` (rất phổ biến ở các dự án khác) sẽ làm `./mvnw verify` đỏ.

Nếu muốn tên tiếng Việt có dấu trong báo cáo, dùng `@DisplayName("giữ ghế đã bán thì báo ghế không còn trống")` trên method. Repo hiện chưa dùng, vì tên method đã đủ rõ.

### 6.3. Kiểm tra hành vi, không kiểm tra cài đặt

Test chỉ nên dựa vào những gì **quan sát được từ bên ngoài**: giá trị trả về, trạng thái qua method public, exception ném ra, tương tác với hệ thống bên ngoài (gửi email). Không kiểm tra method private, không kiểm tra cấu trúc dữ liệu bên trong.

Ví dụ: ở SEAT-01, `SeatMap` lưu ghế bằng mảng 2 chiều. Test nên hỏi "tra ghế C4 có ra ghế C4 không", **không** hỏi "phần tử `grid[2][3]` có phải C4 không". Nếu sau này đổi sang `HashMap`, test kiểu thứ nhất vẫn xanh (đúng, vì hành vi không đổi), test kiểu thứ hai đỏ (sai, vì đây là refactor hợp lệ). Test đỏ khi hành vi không đổi gọi là **false positive**, và nó làm người ta sợ refactor.

---

## 7. Test tham số hóa với JUnit 6.1.3

Khi nhiều trường hợp có **cùng một khuôn**, chỉ khác dữ liệu, đừng chép test. Dùng `@ParameterizedTest` cộng một **nguồn dữ liệu**.

### 7.1. Các nguồn dữ liệu

| Annotation | Dữ liệu | Ví dụ trong repo hoặc trong bài |
|---|---|---|
| `@ValueSource` | Một danh sách giá trị cùng kiểu (`strings`, `ints`, `chars`, `longs`...) | `SeatCodeTest.rejectsRowOutsideAtoZ` |
| `@NullSource`, `@EmptySource`, `@NullAndEmptySource` | `null` và/hoặc giá trị rỗng (`""`, list rỗng...) | `SeatCodeTest.rejectsInvalidCodes` |
| `@CsvSource` | Nhiều cột, mỗi dòng một trường hợp | `SeatCodeTest.acceptsValidCodes` |
| `@EnumSource` | Các hằng của một enum, lọc được theo tên | ví dụ ngay dưới |
| `@MethodSource` | Một method `static` trả `Stream`, `List`... (dữ liệu phức tạp) | `SeatTransitionTest.transition` |

Có thể **ghép nhiều nguồn** trên một test, như `@NullAndEmptySource` + `@ValueSource` ở `SeatCodeTest`.

Ví dụ `@EnumSource` (đã chạy với JUnit 6.1.3):

```java
@ParameterizedTest(name = "ghế đang {0} không giữ được")
@EnumSource(
    value = SeatStatus.class,
    names = {"HELD", "BOOKED"})
void cannotHoldSeatThatIsNotAvailable(SeatStatus status) {
  Seat seat = new Seat(SeatCode.parse("A1"));
  seat.hold();
  if (status == SeatStatus.BOOKED) {
    seat.confirm();
  }

  assertThatThrownBy(seat::hold).isInstanceOf(SeatNotAvailableException.class);
}
```

Muốn "mọi trạng thái trừ `AVAILABLE`" thì dùng `mode = EnumSource.Mode.EXCLUDE, names = {"AVAILABLE"}`. Lợi ích so với liệt kê tay: thêm trạng thái mới vào enum thì test tự chạy thêm trường hợp (khi đó bạn sẽ phải sửa phần Arrange, và đó là điều tốt: bạn bị buộc phải nghĩ về trạng thái mới).

### 7.2. Luật đọc `@CsvSource` hay gây nhầm

| Viết | JUnit hiểu là |
|---|---|
| `"A1, A, 1"` | Ba cột: `"A1"`, `"A"`, `"1"` (khoảng trắng hai đầu mỗi cột bị cắt) |
| `"'  C3 ', C, 3"` | Cột đầu giữ nguyên `"  C3 "`, vì nằm trong nháy đơn |
| `"'', VND"` | Cột đầu là **chuỗi rỗng** |
| `", VND"` | Cột đầu là **null** |
| `"'A, B', 2"` | Cột đầu là `"A, B"` (dấu phẩy trong nháy không tách cột) |

JUnit tự chuyển chuỗi sang kiểu của tham số: `"1"` thành `int`, `"A"` thành `char`, `"HELD"` thành `SeatStatus`. Đó là lý do `acceptsValidCodes(String text, char row, int number)` nhận được đúng kiểu.

### 7.3. Đặt tên cho từng lần chạy

`name` trong `@ParameterizedTest` dùng các chỗ giữ chỗ: `{0}`, `{1}`... (tham số thứ mấy), `{index}` (lần chạy thứ mấy), `{arguments}` (tất cả tham số). Ví dụ đã chạy:

```java
@ParameterizedTest(name = "{0} VND × {1} = {2} VND")
@CsvSource({"150000, 3, 450000", "150000, 1, 150000", "150000, 0, 0", "0, 5, 0"})
void timesMultipliesAmount(long amount, int quantity, long expected) {
  assertThat(Money.vnd(amount).times(quantity)).isEqualTo(Money.vnd(expected));
}
```

Trong IDE, bạn thấy bốn dòng như `150000 VND × 3 = 450000 VND`. Khi một dòng đỏ, tên đã nói đủ.

### 7.4. Khi nào **không** nên tham số hóa?

- Các trường hợp có **khuôn khác nhau** (khác Arrange, khác kiểu Assert). Ép vào một test sẽ sinh ra `if` lồng nhau.
- Khi tên từng trường hợp quan trọng hơn dữ liệu. `holdingABookedSeatFailsWithSeatNotAvailable` đọc rõ hơn "dòng thứ 9 của bảng".
- `SeatTest` và `SeatTransitionTest` cùng tồn tại vì lý do này: một bên là **câu chuyện** dễ đọc cho các trường hợp quan trọng, một bên là **bảng** đầy đủ chống bỏ sót.

---

## 8. AssertJ: assert đọc như câu, báo lỗi như bác sĩ

### 8.1. Vì sao không dùng `assertTrue`?

Cùng một test (ghế sau `hold()` phải là `BOOKED`, cố tình sai), ba cách viết cho ra ba thông điệp lỗi. Mình đã chạy thật:

```java
assertTrue(seat.status() == BOOKED);
// → expected: <true> but was: <false>                      ← sai cái gì? không biết

assertEquals(BOOKED, seat.status());
// → expected: <BOOKED> but was: <HELD>                     ← tốt hơn

assertThat(seat.status()).as("trạng thái ghế %s sau hold()", seat.code()).isEqualTo(BOOKED);
// → [trạng thái ghế A1 sau hold()]
//   expected: BOOKED
//    but was: HELD                                          ← biết cả ngữ cảnh
```

Với collection, khác biệt còn lớn hơn:

```java
assertThat(codes).extracting(SeatCode::toString).containsExactly("A2", "B1", "A10");
```

```
Expecting actual:
  ["A2", "A10", "B1"]
to contain exactly (and in same order):
  ["A2", "B1", "A10"]
but there were differences at these indexes:
  - element at index 1: expected "B1" but was "A10"
  - element at index 2: expected "A10" but was "B1"
```

Thông điệp này đủ để sửa lỗi mà không cần debugger. Đó là lý do repo dùng AssertJ 3.27.7 cho mọi assertion.

### 8.2. Những API dùng nhiều nhất

| Muốn kiểm tra | Viết | Ghi chú |
|---|---|---|
| Bằng nhau | `assertThat(x).isEqualTo(y)` | Dùng `equals` |
| `BigDecimal` cùng giá trị | `assertThat(bd).isEqualByComparingTo("10.5")` | Dùng `compareTo`, bỏ qua scale |
| `toString` | `assertThat(money).hasToString("500000 VND")` | |
| Đúng/sai, 0 | `isTrue()`, `isFalse()`, `isZero()` | |
| Collection đúng thứ tự | `containsExactly(a, b, c)` | |
| Collection không cần thứ tự | `containsExactlyInAnyOrder(a, b, c)` | Dùng khi duyệt `HashSet`/`HashMap` |
| Lấy một thuộc tính của từng phần tử | `extracting(SeatCode::toString)` | Rồi nối tiếp assert |
| Lọc | `filteredOn(Case::succeeds).hasSize(4)` | `SeatTransitionTest` |
| Không trùng | `doesNotHaveDuplicates()` | |
| Gắn nhãn cho thông điệp lỗi | `.as("chuẩn bị ghế")` | **Phải đặt trước** assertion |
| Ném lỗi | `assertThatThrownBy(() -> ...)` | Mục 9 |
| Không ném lỗi | `assertThatCode(() -> ...).doesNotThrowAnyException()` | |

### 8.3. Hai cái bẫy của AssertJ

**Bẫy 1: quên phần kết.** Đoạn sau **luôn xanh**:

```java
seat.hold();
assertThat(seat.status());          // quên .isEqualTo(...)
```

`assertThat(...)` chỉ **tạo** một đối tượng kiểm tra. Không gọi method kiểm tra nào thì không có gì được kiểm tra. Mình đã chạy thử: xanh. Một số IDE cảnh báo dòng này; đừng phớt lờ cảnh báo đó.

**Bẫy 2: `.as(...)` đặt sau assertion thì vô tác dụng**, vì assertion đã chạy (và có thể đã ném lỗi) trước khi nhãn được gắn.

---

## 9. Test exception mà không tự lừa mình

### 9.1. Ba cách viết

```java
// (1) AssertJ: cách repo dùng
assertThatThrownBy(seat::confirm)
    .isInstanceOf(InvalidSeatTransitionException.class)
    .hasMessageContaining("A1");

// (2) JUnit: trả về exception để kiểm tra tiếp
SeatNotAvailableException e = assertThrows(SeatNotAvailableException.class, seat::hold);
assertThat(e.status()).isEqualTo(SeatStatus.HELD);

// (3) Kiểu cũ với try/catch: ĐỪNG viết
try {
  seat.confirm();
} catch (InvalidSeatTransitionException e) {
  assertThat(e.from()).isEqualTo(AVAILABLE);
}
```

Cách (3) có lỗi chết người: nếu `confirm()` **không ném lỗi**, khối `catch` không chạy, không có assertion nào thất bại, và **test xanh**. Muốn sửa phải thêm `fail("...")` sau `seat.confirm()`, và người ta hay quên. Cách (1) và (2) tự đỏ khi không có lỗi. Thông điệp của AssertJ trong trường hợp đó:

```
Expecting code to raise a throwable.
```

Khi cần kiểm tra **dữ liệu** bên trong exception, dùng `isInstanceOfSatisfying` (như `SeatTest`) hoặc `assertThrows` rồi assert tiếp.

### 9.2. Một test lỗi tốt kiểm tra bốn điều

1. **Đúng loại** lỗi: tầng CLI dựa vào loại lỗi để in thông báo (`DomainException` thì in thân thiện, lỗi khác thì là bug).
2. **Đúng dữ liệu**: `e.from()`, `e.to()`, `e.seat()`. Đây là thông tin để tầng trên xử lý tiếp.
3. **Thông điệp có ích**: chứa mã ghế. Dùng `hasMessageContaining` với phần quan trọng, đừng so **nguyên văn** cả câu trừ khi câu chữ chính là yêu cầu, vì sửa một dấu phẩy cũng làm test đỏ.
4. **Trạng thái không đổi** sau lỗi: mục 5.1.

### 9.3. Bẫy: lambda ôm quá nhiều

Test sau muốn kiểm tra "giữ ghế không hợp lệ thì lỗi". Nó **xanh** (mình đã chạy), nhưng không kiểm tra được gì:

```java
@Test
void holdOnInvalidSeatFails() {
  assertThatThrownBy(() -> new Seat(SeatCode.parse("A0")).hold())
      .isInstanceOf(InvalidInputException.class);
}
```

Lỗi bay ra từ `SeatCode.parse("A0")` ở bước chuẩn bị, `hold()` **chưa bao giờ được gọi**. Luật: **trong lambda chỉ đặt đúng phần Act**. Arrange để bên ngoài, để nếu nó lỗi thì test báo *Error* rõ ràng.

---

## 10. Test double: đồ đóng thế cho phụ thuộc thật

### 10.1. Tình huống

Giả sử sau này TicketHub có tính năng **nhắc khách khi lượt giữ ghế sắp hết hạn** (không có trong backlog M0, mình đặt ra để học). Class `HoldReminder`:

- lấy danh sách lượt giữ còn hiệu lực từ một `HoldLookup` (sau này là repository),
- với lượt nào **còn hạn không quá 2 phút**, gửi lời nhắc qua một `Notifier` (email, SMS),
- lấy giờ hiện tại từ một `Clock`.

```java
public final class HoldReminder {

  public record ActiveHold(String holdId, String customerId, Instant expiresAt) {}

  public interface HoldLookup {
    List<ActiveHold> activeHolds();
  }

  public interface Notifier {
    void send(String customerId, String message);
  }

  static final Duration WINDOW = Duration.ofMinutes(2);

  private final HoldLookup holds;
  private final Notifier notifier;
  private final Clock clock;

  public HoldReminder(HoldLookup holds, Notifier notifier, Clock clock) {
    this.holds = holds;
    this.notifier = notifier;
    this.clock = clock;
  }

  /** Gửi lời nhắc cho mọi lượt giữ còn hạn không quá 2 phút; trả về số lời nhắc đã gửi. */
  public int remindExpiringSoon() {
    Instant now = clock.instant();
    int sent = 0;
    for (ActiveHold hold : holds.activeHolds()) {
      Duration left = Duration.between(now, hold.expiresAt());
      if (left.isPositive() && left.compareTo(WINDOW) <= 0) {
        notifier.send(
            hold.customerId(),
            "Lượt giữ %s còn %d giây".formatted(hold.holdId(), left.toSeconds()));
        sent++;
      }
    }
    return sent;
  }
}
```

Muốn test class này, ta **không** muốn: một database thật để có danh sách lượt giữ, một máy chủ email thật để gửi, và đồng hồ thật (vì kết quả phụ thuộc giờ chạy). Ta cần **đồ đóng thế**.

### 10.2. Ví dụ đời thường

Quay cảnh rơi từ tầng 5, đạo diễn không cho diễn viên chính nhảy. Họ dùng **diễn viên đóng thế** (stunt double). Trong test, thứ thay thế cho phụ thuộc thật gọi là **test double**. Thuật ngữ này của Gerard Meszaros (sách *xUnit Test Patterns*, 2007), và ông chia ra năm loại theo **việc mà đồ đóng thế làm**.

### 10.3. Năm loại, từng cái một

Tất cả code dưới đây đã chạy với JUnit 6.1.3 và AssertJ 3.27.7. Các test dùng chung phần khai báo này:

```java
private static final Instant T0 = Instant.parse("2027-03-01T13:00:00Z"); // 20:00 giờ Việt Nam
private final Clock clock = Clock.fixed(T0, ZoneOffset.UTC);
private final RecordingNotifier notifier = new RecordingNotifier();

private static ActiveHold holdExpiringIn(String id, Duration left) {
  return new ActiveHold(id, "u-" + id, T0.plus(left));
}
```

**Dummy: chỉ để điền chỗ trống.** Một tham số bắt buộc phải có, nhưng ở test này không được dùng tới.

```java
@Test
void noActiveHoldsSendsNothing() {
  Notifier dummy =
      (customer, message) -> {
        throw new AssertionError("Không được gửi gì khi không có lượt giữ");
      };

  int sent = new HoldReminder(List::of, dummy, clock).remindExpiringSoon();

  assertThat(sent).isZero();
}
```

Dummy ở đây còn "cảnh giới": nếu bị gọi thì làm test đỏ ngay. (`List::of` là một stub trả danh sách rỗng, xem ngay dưới.)

**Stub: trả lời soạn sẵn.** Cung cấp **dữ liệu đầu vào** cho class đang test.

```java
HoldLookup lookup = () -> List.of(holdExpiringIn("h1", Duration.ofSeconds(90)));
```

`HoldLookup` là interface một method, nên viết stub bằng lambda là đủ. Stub **không** được dùng để kiểm tra: ta không hỏi "stub có được gọi không".

**Fake: cài đặt thật nhưng đơn giản.** Có hành vi đúng, nhưng đi đường tắt không dùng được ở production. Ví dụ điển hình là repository trong bộ nhớ (một `HashMap` thay cho PostgreSQL) và đồng hồ chạy theo lệnh:

```java
/** Fake Clock cho test: đứng yên cho tới khi test gọi advance. */
final class MutableClock extends Clock {

  private Instant now;
  private final ZoneId zone;

  MutableClock(Instant start) {
    this(start, ZoneOffset.UTC);
  }

  private MutableClock(Instant start, ZoneId zone) {
    this.now = start;
    this.zone = zone;
  }

  /** Tua đồng hồ tới trước một khoảng. */
  void advance(Duration duration) {
    now = now.plus(duration);
  }

  @Override
  public Instant instant() {
    return now;
  }

  @Override
  public ZoneId getZone() {
    return zone;
  }

  @Override
  public Clock withZone(ZoneId newZone) {
    return new MutableClock(now, newZone);
  }
}
```

`Clock` là lớp trừu tượng của `java.time`, chỉ có ba method trừu tượng (`instant`, `getZone`, `withZone`), nên tự viết fake rất gọn. JDK không có sẵn đồng hồ "tua được".

**Spy: ghi lại để hỏi sau.** Ghi lại các lời gọi tới nó, để test kiểm tra **đầu ra** của class đang test (thứ đi ra ngoài hệ thống).

```java
/** Spy: ghi lại mọi lời nhắc "đã gửi" để test kiểm tra sau. */
final class RecordingNotifier implements HoldReminder.Notifier {

  record Sent(String customerId, String message) {}

  private final List<Sent> sent = new ArrayList<>();

  @Override
  public void send(String customerId, String message) {
    sent.add(new Sent(customerId, message));
  }

  List<Sent> sent() {
    return List.copyOf(sent);
  }
}
```

Test dùng stub + spy + `Clock.fixed`:

```java
@Test
void remindsHoldThatExpiresWithinTwoMinutes() {
  HoldLookup lookup = () -> List.of(holdExpiringIn("h1", Duration.ofSeconds(90)));
  HoldReminder reminder = new HoldReminder(lookup, notifier, clock);

  int sent = reminder.remindExpiringSoon();

  assertThat(sent).isEqualTo(1);
  assertThat(notifier.sent())
      .containsExactly(new RecordingNotifier.Sent("u-h1", "Lượt giữ h1 còn 90 giây"));
}
```

**Mock: được lập trình sẵn kỳ vọng.** Thường tạo bằng thư viện như Mockito. Mock vừa trả lời soạn sẵn (như stub), vừa **tự kiểm tra** đã được gọi đúng cách chưa.

```java
// Cần thêm dependency org.mockito:mockito-core (scope test). Repo HIỆN CHƯA có.
@Test
void sendsReminderToCustomer() {
  HoldLookup lookup = mock(HoldLookup.class);
  Notifier notifier = mock(Notifier.class);
  when(lookup.activeHolds()).thenReturn(List.of(new ActiveHold("h1", "u1", T0.plusSeconds(90))));

  new HoldReminder(lookup, notifier, Clock.fixed(T0, ZoneOffset.UTC)).remindExpiringSoon();

  verify(notifier).send("u1", "Lượt giữ h1 còn 90 giây");
}
```

Mình đã chạy đoạn này với Mockito 5.24.0: xanh, nhưng trên JDK 21 kèm một loạt cảnh báo kiểu *"Mockito is currently self-attaching to enable the inline-mock-maker..."* và *"A Java agent has been loaded dynamically"*, và lớp test đầu tiên dùng Mockito mất khoảng 2,5 giây, so với vài phần trăm giây của lớp test viết tay. Muốn hết cảnh báo phải cấu hình Mockito làm Java agent cho Surefire. Đó là chi phí thật của thư viện mock.

### 10.4. Bảng tổng hợp: dùng loại nào khi nào?

| Loại | Việc nó làm | Test kiểm tra qua nó? | Dùng khi | Ví dụ TicketHub |
|---|---|---|---|---|
| **Dummy** | Điền tham số | Không | Tham số bắt buộc nhưng không liên quan tới test | `Notifier` khi không có lượt giữ |
| **Stub** | Cấp dữ liệu vào | Không | Class cần **đọc** dữ liệu từ phụ thuộc | `PricingPolicy` luôn trả 500.000đ (DOM-04): `(seat, at) -> Money.vnd(500_000)` |
| **Fake** | Cài đặt thật, đơn giản | Gián tiếp (qua trạng thái) | Phụ thuộc có **trạng thái**: lưu rồi đọc lại, thời gian trôi | `InMemoryEventRepository`, `MutableClock` |
| **Spy** | Ghi lại lời gọi | **Có**, sau khi Act | Cần kiểm tra **đầu ra ra ngoài hệ thống**, viết tay | `RecordingNotifier` |
| **Mock** | Kỳ vọng lập trình sẵn | **Có**, qua `verify` | Như spy, khi interface lớn hoặc không muốn viết tay | Mockito cho cổng thanh toán (M3) |

### 10.5. Luật chọn, có lý do

1. **Dùng đồ thật khi nó nhanh và không có tác dụng phụ.** `SeatCode`, `Money`, `Seat` tạo bằng `new` trong chưa tới một micro giây. Mock chúng chỉ làm test dài hơn và phải "dạy" mock hành vi mà đồ thật đã có sẵn. **Không mock value object hay entity.**
2. **Ưu tiên fake cho phụ thuộc có trạng thái** (repository, đồng hồ). Test dùng fake kiểm tra **kết quả** ("sau khi giữ, repository có ghế HELD"), nên đổi cách cài đặt bên trong không làm test đỏ.
3. **Spy hoặc mock chỉ cho đầu ra ra ngoài hệ thống**: email đã gửi, lệnh thanh toán đã gọi, message đã đẩy lên queue. Đó là những tác dụng phụ **chính là** yêu cầu nghiệp vụ.
4. **Đừng kiểm tra tương tác với thứ ở bên trong hệ thống.** `verify(repository, times(2)).findById(id)` khóa chặt cách cài đặt: ai đó tối ưu để gọi `findById` một lần (hành vi y hệt), test đỏ. Đây là loại test làm người ta ghét mock.
5. **Đừng mock thứ bạn không sở hữu** (ví dụ client HTTP của thư viện ngoài). Hãy bọc nó sau một interface của mình (`PaymentGateway`), rồi thay interface đó trong unit test; còn adapter thật thì kiểm tra bằng integration test ([G5.03](03-integration-test.md)).

> 💬 **Ở M0 chưa cần Mockito.** Các phụ thuộc của TicketHub M0 (`Clock`, `EventRepository`, `PricingPolicy`) đều là interface nhỏ hoặc lớp trừu tượng nhỏ; viết fake hoặc stub bằng tay hay bằng lambda chỉ vài dòng, chạy nhanh hơn và không có cảnh báo. Bạn học mock ở đây để đọc được code của dự án khác và để dùng ở M3, khi có cổng thanh toán và message queue.

> ✅ **Tự kiểm tra 10.** Phân loại: (a) `InMemoryEventRepository` dùng trong test use case khi đã có cài đặt JDBC thật; (b) `(seat, at) -> Money.vnd(1)`; (c) `verify(mailer, times(1)).send(any())`; (d) `MutableClock`; (e) `new Seat(null)` được truyền vào một tham số mà test không dùng tới; (f) một `Notifier` lưu danh sách tin nhắn vào `List`.
> <details><summary>Đáp án</summary>(a) fake; (b) stub; (c) mock (kiểm tra tương tác qua <code>verify</code>); (d) fake; (e) định làm dummy nhưng hỏng: <code>new Seat(null)</code> ném <code>InvalidInputException</code> ngay khi tạo, nên test lỗi trước khi tới phần chính. Dùng <code>null</code> hoặc một đối tượng hợp lệ; (f) spy.</details>

---

## 11. Thời gian: inject `Clock`, đừng bao giờ `sleep`

### 11.1. Bài toán

SEAT-03 yêu cầu lượt giữ ghế hết hạn sau TTL (10 phút). Test "lượt giữ hết hạn thì ghế quay về `AVAILABLE`" viết thế nào?

**Cách ngây thơ 1:** chờ thật 10 phút. Không ai chạy nổi.

**Cách ngây thơ 2:** giảm TTL xuống 1 giây rồi ngủ (`service`, `seatStatus` là tên giả định):

```java
@Test
void holdExpires() throws Exception {
  service.hold(eventId, A1, Duration.ofSeconds(1));
  Thread.sleep(1100);
  service.expireHolds();                 // bên trong gọi Instant.now()
  assertThat(seatStatus(A1)).isEqualTo(AVAILABLE);
}
```

Vấn đề:

| Vấn đề | Giải thích |
|---|---|
| **Chậm** | 1,1 giây cho một test, lâu hơn cả bộ 75 test hiện có cộng lại. 50 test như vậy là gần 1 phút |
| **Flaky** | Máy CI chậm, garbage collector dừng JVM vài trăm mili giây đúng lúc: thời điểm thật lệch khỏi dự tính, test lúc xanh lúc đỏ |
| **Không test được biên** | Muốn kiểm tra "đúng 10 phút 0 giây thì hết hạn, 9 phút 59 giây thì chưa" là không thể với đồng hồ thật |

### 11.2. Giải pháp: thời gian là một **phụ thuộc**

Code không tự hỏi giờ (`Instant.now()`), mà **được đưa** cho một `java.time.Clock`. Ở production đưa `Clock.systemUTC()`, ở test đưa một đồng hồ do test điều khiển. Đây là dependency injection ([G3.02](../gd3-thiet-ke/02-dependency-injection.md)) áp dụng cho thời gian.

TicketHub còn đi thêm một bước ([class diagram](../../architecture/class-diagram-m0.md), mục 3.4): **domain thậm chí không nhận `Clock`**, chỉ nhận tham số `Instant now`. `Clock` nằm ở tầng `application`. Vì vậy test domain chỉ cần truyền các `Instant` khác nhau, không cần đồng hồ nào cả:

```java
event.expireHolds(T0.plus(Duration.ofMinutes(10)));   // "tua" 10 phút trong 0 giây
```

### 11.3. Các loại đồng hồ cho test

| Đồng hồ | Tạo bằng | Hành vi | Dùng khi |
|---|---|---|---|
| Đứng yên | `Clock.fixed(T0, ZoneOffset.UTC)` | Luôn trả `T0` | Một thời điểm là đủ |
| Lệch cố định | `Clock.offset(base, Duration.ofMinutes(10))` | Trả giờ của `base` cộng 10 phút; tạo **đồng hồ mới**, không đổi `base` | So sánh "trước" và "sau" bằng hai đồng hồ |
| Tua được | `MutableClock` tự viết (mục 10.3) | Đứng yên tới khi gọi `advance` | Một kịch bản có thời gian trôi giữa các bước |

Ví dụ `MutableClock` trong một kịch bản:

```java
@Test
void holdEntersWindowAfterTimePasses() {
  MutableClock movingClock = new MutableClock(T0);
  HoldLookup lookup = () -> List.of(holdExpiringIn("h1", Duration.ofMinutes(10)));
  HoldReminder reminder = new HoldReminder(lookup, notifier, movingClock);

  int before = reminder.remindExpiringSoon();
  movingClock.advance(Duration.ofMinutes(8));
  int after = reminder.remindExpiringSoon();

  assertThat(before).isZero();
  assertThat(after).isEqualTo(1);
  assertThat(notifier.sent())
      .extracting(RecordingNotifier.Sent::message)
      .containsExactly("Lượt giữ h1 còn 120 giây");
}
```

Với `Clock.fixed`, mình còn kiểm tra được **ba biên** của `HoldReminder` mà đồng hồ thật không bao giờ làm được (cả ba test đã chạy xanh):

| Còn lại | Mong đợi | Vì sao chọn |
|---|---|---|
| đúng 120 giây | được nhắc | Ngay trong biên (`<= 2 phút`) |
| 121 giây | không nhắc | Ngay ngoài biên |
| 0 giây | không nhắc | Đã hết hạn (`isPositive()` là `false` với 0) |

### 11.4. Bẫy múi giờ

`Instant` là một điểm trên trục thời gian, không có múi giờ. Nhưng **ngày** thì phụ thuộc múi giờ. SEAT-01 yêu cầu "ngày diễn ra trong tương lai", và nếu bạn viết `LocalDate.now(clock)` thì kết quả phụ thuộc **múi giờ của `clock`**:

```java
Instant instant = Instant.parse("2027-02-28T18:00:00Z");
LocalDate.now(Clock.fixed(instant, ZoneOffset.UTC));                    // 2027-02-28
LocalDate.now(Clock.fixed(instant, ZoneId.of("Asia/Ho_Chi_Minh")));    // 2027-03-01
```

Cùng một khoảnh khắc, ở Việt Nam đã sang ngày 01/03, còn theo UTC vẫn là 28/02 (đã chạy và kiểm tra). Quy tắc: **trong test luôn ghi rõ múi giờ của `Clock`**, và trong code quyết định rõ "ngày" tính theo múi giờ nào (của địa điểm tổ chức sự kiện là hợp lý nhất). Đừng để máy CI ở UTC và máy bạn ở UTC+7 cho ra hai kết quả khác nhau.

### 11.5. Bảng nguyên nhân test flaky

| Nguyên nhân | Cách chữa |
|---|---|
| `Instant.now()`, `LocalDate.now()` trong code | Inject `Clock`, hoặc truyền `Instant now` vào domain |
| `Random`, `UUID.randomUUID()` | Inject một generator; trong test dùng seed cố định hoặc giá trị định sẵn |
| Duyệt `HashMap`/`HashSet` rồi so đúng thứ tự | `containsExactlyInAnyOrder`, hoặc dùng cấu trúc có thứ tự |
| Field `static` bị test sửa | Mỗi test tự tạo dữ liệu (mục 4.2) |
| `Thread.sleep` chờ việc bất đồng bộ | Chờ theo điều kiện (thư viện Awaitility), hoặc thiết kế để test chạy đồng bộ |
| Múi giờ, ngôn ngữ của máy | Cố định `ZoneOffset.UTC` trong test; `toUpperCase(Locale.ROOT)` như `SeatCode.parse` |

---

## 12. Luyện tập

Các bài dưới đây làm trên repo TicketHub, trên **một nhánh thử chỉ để ở máy** (đừng push, đừng mở PR):

```bash
git switch -c practice/g5-01
# ... làm bài ...
./mvnw test -Dtest=SeatTest          # chạy riêng một class test
./mvnw test                          # chạy tất cả
git switch main && git branch -D practice/g5-01   # dọn khi xong
```

`-Dtest=...` là tham số của Surefire để chọn class (hoặc `Class#method`) cần chạy.

### Bài 1. Đoán test nào đỏ (làm trên giấy, rồi chạy để đối chiếu)

Với mỗi "đột biến" sau trong code chính, hãy **đoán trước** test nào trong repo sẽ đỏ, là *failure* hay *error*. Sau đó sửa code thật trên nhánh thử, chạy `./mvnw test`, đối chiếu, rồi hoàn tác (`git checkout -- src/main`).

| # | File | Sửa thành |
|---|---|---|
| M1 | `Seat.hold()` | Gán `status = HELD` trước, kiểm tra `old != AVAILABLE` sau (code ở mục 1.1) |
| M2 | `Seat.release()` | `transition(BOOKED, AVAILABLE)` |
| M3 | `SeatCode.ORDER` | `Comparator.comparing(SeatCode::toString)` |
| M4 | `SeatCode.FORMAT` | `Pattern.compile("([A-Z])([0-9]{1,2})")` |
| M5 | `Money.normalize` | `RoundingMode.HALF_UP` thay cho `RoundingMode.UNNECESSARY` |

<details>
<summary>🔑 Đáp án (đã chạy thật trên bản sao của repo)</summary>

| # | Test đỏ | Loại | Giải thích |
|---|---|---|---|
| M1 | `SeatTest.holdingABookedSeatFailsWithSeatNotAvailable`; `SeatTransitionTest.transition` ô `BOOKED + HOLD` (nhãn "lỗi không được làm đổi trạng thái") | 2 failure | Chỉ lộ ra với ghế `BOOKED`. Ô `HELD + HOLD` vẫn xanh vì gán `HELD` lên `HELD` không đổi gì (mục 5.1) |
| M2 | `SeatTest.releaseMakesHeldSeatAvailableAgain`; ô `HELD + RELEASE`; ô `BOOKED + RELEASE` | 2 error + 1 failure | Hai chỗ mong thành công thì nổ `InvalidSeatTransitionException` (error). Ô `BOOKED + RELEASE` mong có lỗi nhưng lại thành công (failure) |
| M3 | `SeatCodeTest.ordersByRowThenNumberNotAlphabetically` | 1 failure | So chuỗi: `"A10" < "A2"` |
| M4 | `SeatCodeTest.rejectsInvalidCodes` ô `"A01"` | 1 failure | `"A0"` vẫn bị constructor từ chối, chỉ `"A01"` lọt (Tự kiểm tra 5) |
| M5 | `MoneyTest.rejectsInvalidInput` ô `1000.5, VND` và `10.123, USD` | 2 failure | Làm tròn âm thầm thay vì từ chối số tiền có quá nhiều chữ số thập phân |

Bài này chính là ý tưởng của **mutation testing** (học kỹ ở [G5.05](05-chat-luong-code.md)): cố tình làm hỏng code để xem bộ test có bắt được không. Một đột biến mà không test nào đỏ là một lỗ hổng trong bộ test.

</details>

### Bài 2. Viết test tham số hóa cho `Money.times`

Viết **một** `@ParameterizedTest` dùng `@CsvSource` kiểm tra `Money.vnd(amount).times(quantity)` với ít nhất 4 dòng, có tên hiển thị dạng `150000 VND × 3 = 450000 VND`. Chọn dữ liệu có chủ đích.

**Kết quả mong đợi:** 4 lần chạy xanh; trong IDE thấy 4 tên hiển thị đúng dạng.

<details>
<summary>🔑 Lời giải</summary>

Xem code ở mục 7.3. Vì sao chọn các dòng đó: `× 3` là trường hợp thường; `× 1` là phần tử đơn vị (lỗi kiểu "cộng thêm một lần" sẽ lộ ra); `× 0` là biên dưới hợp lệ của số lượng; `0 VND × 5` kiểm tra tiền 0 không bị coi là lỗi. Số lượng âm **không** nên nhét vào bảng này, vì khuôn khác (mong đợi lỗi, không phải giá trị). Repo đã có test riêng `timesRejectsNegativeQuantity` cho nó.

</details>

### Bài 3. Sửa test dùng `sleep`

Cho đoạn test ở mục 11.1. Giả sử bạn được phép sửa `service` để nhận `Clock` qua constructor và `expireHolds()` dùng `clock.instant()`. Viết lại test sao cho chạy **dưới 10 mili giây** và kiểm tra được **cả hai biên**: 9 phút 59 giây (chưa hết hạn) và đúng 10 phút (đã hết hạn, nếu định nghĩa hết hạn là `now >= expiresAt` như [G0.09](../gd0-nen-tang/09-heap.md)).

<details>
<summary>💡 Gợi ý</summary>

Một `MutableClock` bắt đầu ở `T0`, giữ ghế với TTL 10 phút, `advance` 9 phút 59 giây, gọi `expireHolds`, kiểm tra; rồi `advance` thêm 1 giây, gọi lại, kiểm tra.

</details>

<details>
<summary>🔑 Lời giải</summary>

```java
@Test
void holdExpiresExactlyAtTtl() {
  MutableClock clock = new MutableClock(T0);
  HoldService service = new HoldService(repository, clock);
  service.hold(eventId, A1, Duration.ofMinutes(10));

  clock.advance(Duration.ofMinutes(9).plusSeconds(59));
  service.expireHolds();
  assertThat(seatStatus(A1)).as("còn 1 giây").isEqualTo(HELD);

  clock.advance(Duration.ofSeconds(1));
  service.expireHolds();
  assertThat(seatStatus(A1)).as("đúng 10 phút").isEqualTo(AVAILABLE);
}
```

`HoldService`, `repository`, `seatStatus` ở đây là tên giả định cho bài tập, không phải code có sẵn. Đây là trường hợp hiếm mà một test có hai cặp Act/Assert: kịch bản theo thời gian **là** hành vi đang test. Nếu muốn tách, hãy viết hai test `stillHeldOneSecondBeforeTtl` và `releasedExactlyAtTtl`.

</details>

### Bài 4. Ba test xanh mà vô dụng

Mỗi test sau đều **xanh**. Tìm lý do vì sao nó không kiểm tra được gì, và sửa lại.

```java
@Test
void holdChangesStatus() {
  Seat seat = new Seat(SeatCode.parse("A1"));
  seat.hold();
  assertThat(seat.status());
}

@Test
void confirmAvailableSeatFails() {
  Seat seat = new Seat(SeatCode.parse("A1"));
  try {
    seat.confirm();
  } catch (InvalidSeatTransitionException e) {
    assertThat(e.from()).isEqualTo(AVAILABLE);
  }
}

@Test
void holdOnInvalidSeatFails() {
  assertThatThrownBy(() -> new Seat(SeatCode.parse("A0")).hold())
      .isInstanceOf(InvalidInputException.class);
}
```

<details>
<summary>🔑 Đáp án</summary>

1. Quên phần kết của AssertJ (mục 8.3). Sửa: `assertThat(seat.status()).isEqualTo(HELD);`.
2. Nếu `confirm()` không ném lỗi, `catch` không chạy, test xanh (mục 9.1). Sửa:
   ```java
   assertThatThrownBy(seat::confirm)
       .isInstanceOfSatisfying(
           InvalidSeatTransitionException.class, e -> assertThat(e.from()).isEqualTo(AVAILABLE));
   ```
   Code hiện tại đúng nên bản sửa vẫn xanh, nhưng giờ nó sẽ đỏ nếu `confirm()` bị sửa sai.
3. Lỗi đến từ `SeatCode.parse("A0")`, `hold()` chưa bao giờ chạy (mục 9.3). Test này thực ra đang kiểm tra `SeatCode`, mà `SeatCodeTest` đã làm rồi. Nếu muốn kiểm tra `hold` thì phải tạo ghế hợp lệ bên ngoài lambda.

</details>

### Bài 5. Fake hay stub?

Viết **bằng tay** (không Mockito) một fake `InMemoryHoldLookup` có method `add(ActiveHold)` và cài `activeHolds()`. Dùng nó thay cho stub lambda trong test `remindsHoldThatExpiresWithinTwoMinutes`. Rồi trả lời: trong tình huống này, fake có lợi gì hơn stub, và tốn gì hơn?

<details>
<summary>🔑 Đáp án</summary>

```java
final class InMemoryHoldLookup implements HoldReminder.HoldLookup {

  private final List<HoldReminder.ActiveHold> holds = new ArrayList<>();

  void add(HoldReminder.ActiveHold hold) {
    holds.add(hold);
  }

  @Override
  public List<HoldReminder.ActiveHold> activeHolds() {
    return List.copyOf(holds);
  }
}
```

Với một interface chỉ có một method đọc, **stub lambda tốt hơn**: ngắn, đọc là thấy dữ liệu ngay trong test. Fake chỉ đáng viết khi phụ thuộc có **trạng thái thay đổi qua nhiều bước** (lưu rồi đọc lại, xóa, đếm) và được nhiều test dùng lại, như `EventRepository` ở DOM-05. Đổi lại, fake là code phải bảo trì, và có thể có bug riêng của nó.

</details>

---

## 13. Áp dụng vào TicketHub

Từ giờ, story nào cũng phải đạt dòng "Có unit test; toàn bộ test pass trên CI" trong Definition of Done ([backlog](../../TicketHub-M0-Backlog.md), mục 3). Phần này chốt các **quyết định về cách test** cho các story Sprint 2 (DOM-05, SEAT-01 đến SEAT-04), để bạn không phải nghĩ lại mỗi lần.

### 13.1. Quyết định 1: test domain bằng đồ thật, không double

`Event`, `SeatMap`, `Seat`, `Hold`, `Money` đều tạo được bằng `new` và không có I/O. Test chúng bằng đồ thật. Thời gian truyền vào dưới dạng `Instant` (mục 11.2).

**Phương án đã cân nhắc:** mock `Seat` khi test `SeatMap`. **Loại**, vì phải dạy mock hành vi chuyển trạng thái mà `Seat` thật đã có và đã được test kỹ; test sẽ dài hơn và kém tin cậy hơn.

### 13.2. Quyết định 2: test use case (`application`) với fake

Use case như `HoldSeats` (DOM-05, SEAT-03) phụ thuộc `EventRepository` và `Clock`.

| Phụ thuộc | Trong test dùng | Lý do |
|---|---|---|
| `EventRepository` | `InMemoryEventRepository` **thật** của tầng `infrastructure` | Ở M0 đây chính là cài đặt production, chạy trong bộ nhớ, nhanh. Dùng nó không phải "fake" mà là đồ thật |
| `Clock` | `Clock.fixed` hoặc `MutableClock` | Điều khiển được thời gian (mục 11) |
| `PricingPolicy` (DOM-04) | Stub lambda | Chỉ cấp dữ liệu vào |

Đến M3, `EventRepository` có thêm cài đặt JDBC. Lúc đó `InMemoryEventRepository` trở thành fake cho unit test, còn cài đặt JDBC được kiểm tra bằng integration test ([G5.03](03-integration-test.md)). Interface ở giữa giúp bạn đổi mà không phải viết lại test use case.

### 13.3. Quyết định 3: hàm hỗ trợ test đặt ở đâu?

`MutableClock` sẽ được nhiều class test dùng. Đặt nó trong **thư mục test**, ví dụ `src/test/java/io/tickethub/testsupport/MutableClock.java`, không bao giờ trong `src/main`. Lý do: code chỉ phục vụ test không được lọt vào file jar chạy thật. Lưu ý Checkstyle chạy cả trên test, nên class này vẫn phải `final`, đúng luật đặt tên, method không quá 40 dòng, không `catch (Exception e)` (luật `IllegalCatch`).

### 13.4. Quyết định 4: test case tối thiểu cho mỗi story

Mỗi PR nên có test cho đủ bốn nhóm:

| Nhóm | Câu hỏi | Ví dụ với SEAT-01 |
|---|---|---|
| Đường chính | Trường hợp bình thường có chạy đúng? | Tạo sự kiện 10 × 20 có 200 ghế trống |
| Biên | Ngay trong và ngay ngoài giới hạn? | 1 hàng, 26 hàng (Z), 27 hàng; cột 1, 99, 100 |
| Lỗi | Đúng loại lỗi, đúng dữ liệu, trạng thái không đổi? | Ngày ở quá khứ → `InvalidInputException`, không có sự kiện nào được lưu |
| Bất biến | Điều gì không bao giờ được xảy ra? | Hai sự kiện có ID khác nhau |

Đưa bảng này vào mô tả PR, phần "Cách test" của template ([INF-05](../../TicketHub-M0-Backlog.md)).

### 13.5. Checklist tự review test trước khi mở PR

- [ ] Tên mỗi test là một câu mô tả hành vi, không có gạch dưới.
- [ ] Mỗi test kiểm tra một hành vi; Act chỉ một câu lệnh.
- [ ] Test lỗi kiểm tra loại lỗi **và** trạng thái không đổi.
- [ ] Không có `Thread.sleep`, `Instant.now()`, `new Random()` không seed trong test hay trong code được test.
- [ ] Không phụ thuộc thứ tự chạy, không có field `static` bị sửa.
- [ ] Lambda trong `assertThatThrownBy` chỉ chứa phần Act.
- [ ] Đã thử làm hỏng code một chỗ và thấy test mới viết đỏ.

### 13.6. Code tham khảo

`MutableClock` hoàn chỉnh đã có ở mục 10.3. Chỉ chép vào repo khi bạn bắt đầu SEAT-03 và thật sự cần thời gian trôi trong test; nếu `Clock.fixed` đủ dùng thì đừng thêm (YAGNI).

---

## 14. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Test lỗi chỉ kiểm tra loại exception | Bỏ sót bug "báo lỗi nhưng đã đổi trạng thái" (mục 1.1) | Kiểm tra thêm trạng thái sau lỗi |
| `try { ... } catch (X e) { assert... }` | Không có lỗi thì test vẫn xanh | `assertThatThrownBy`, `assertThrows` |
| Lambda trong `assertThatThrownBy` chứa cả Arrange | Lỗi có thể đến từ bước chuẩn bị | Chỉ để Act trong lambda |
| `assertThat(x);` không có phần kết | Không kiểm tra gì cả | Luôn kết thúc bằng một method kiểm tra |
| So `BigDecimal` bằng `isEqualTo` | `10.5` khác `10.50` theo `equals` | `isEqualByComparingTo` |
| Field `static` có trạng thái trong class test | Test ảnh hưởng nhau, phụ thuộc thứ tự | Field thường (JUnit tạo lại mỗi test) |
| Mock value object, entity | Dài, dạy lại hành vi đã có, dễ sai | Dùng đồ thật |
| `verify` cả những lời gọi nội bộ | Refactor đúng cũng làm test đỏ | Chỉ kiểm tra tương tác ra ngoài hệ thống |
| `Thread.sleep` để chờ thời gian trôi | Chậm, flaky, không test được biên | Inject `Clock` |
| Tên test `test1`, `hold_whenBooked_throws` | Không nói được gì; vi phạm Checkstyle của repo | Câu camelCase mô tả hành vi |
| Một test kiểm tra năm hành vi | Đỏ thì không biết hành vi nào hỏng | Tách ra; dùng tham số hóa nếu cùng khuôn |
| Chỉ test đường chính | Bug nằm ở biên và đường lỗi | Bảng 4 nhóm ở mục 13.4 |
| `@Disabled` một test đỏ rồi quên | Test chết không bảo vệ gì | Sửa, hoặc xóa có lý do ghi trong PR |

---

## 15. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Unit test khác integration test thế nào? Bạn chia tỉ lệ ra sao?</summary>

Unit test kiểm tra một hành vi, không I/O, chạy mili giây, đỏ thì chỉ rõ chỗ hỏng. Integration test kiểm tra chỗ nối giữa code và hạ tầng thật (database, message queue), chạy giây, bắt được lỗi mà unit test không thấy (SQL sai, mapping sai, migration thiếu). Tỉ lệ phụ thuộc logic nằm ở đâu: với hệ thống có domain dày (như bán vé), phần lớn là unit test cho logic, integration test cho từng adapter, vài E2E cho luồng chính. Nên nêu số đo cụ thể nếu có, ví dụ: 75 unit test chạy dưới 1 giây, còn 6 integration test với PostgreSQL mất 9–18 giây, phần lớn là khởi động container.

</details>

<details>
<summary><b>Q2.</b> Stub khác mock thế nào?</summary>

Stub cấp **dữ liệu vào** cho đối tượng đang test, test không kiểm tra stub. Mock được lập trình **kỳ vọng** và test kiểm tra mock đã được gọi đúng (`verify`). Nói cách khác, stub phục vụ kiểm tra trạng thái, mock phục vụ kiểm tra tương tác. Lỗi phổ biến là `verify` cả lời gọi lấy dữ liệu (lời gọi tới stub), làm test khóa chặt cách cài đặt. Bài viết kinh điển là "Mocks Aren't Stubs" của Martin Fowler.

</details>

<details>
<summary><b>Q3.</b> Làm sao test code có dùng thời gian hiện tại?</summary>

Không để code tự gọi `Instant.now()`. Inject `java.time.Clock` (hoặc truyền thẳng `Instant now` vào domain). Ở production dùng `Clock.systemUTC()`, ở test dùng `Clock.fixed` hoặc một clock tua được tự viết. Nhờ vậy test chạy tức thì, lặp lại được, và kiểm tra được đúng biên (ví dụ đúng 10 phút 0 giây). Cẩn thận múi giờ khi suy ra ngày (`LocalDate.now(clock)`).

</details>

<details>
<summary><b>Q4.</b> Một test lúc xanh lúc đỏ trên CI. Bạn xử lý thế nào?</summary>

Không bấm chạy lại cho qua. Tìm nguyên nhân không xác định: thời gian thật, số ngẫu nhiên, thứ tự duyệt `HashMap`, trạng thái `static` dùng chung, thứ tự chạy test, `sleep` chờ việc bất đồng bộ, múi giờ của máy CI. Tái hiện bằng cách chạy test đó nhiều lần hoặc đổi thứ tự. Nếu chưa sửa được ngay, cách ly nó (đánh dấu và ghi issue) để không làm người khác mất niềm tin vào CI, nhưng phải có hạn sửa.

</details>

<details>
<summary><b>Q5.</b> Code coverage 100% có nghĩa là không có bug không?</summary>

Không. Coverage chỉ cho biết dòng nào **đã chạy** khi test, không cho biết **kết quả có được kiểm tra** không. Một test gọi `seat.hold()` rồi `assertThat(seat.status());` (quên phần kết) vẫn tăng coverage. Mutation testing đo tốt hơn: cố tình làm hỏng code và xem test có đỏ không. Xem thêm [G5.05](05-chat-luong-code.md).

</details>

<details>
<summary><b>Q6.</b> Khi nào bạn dùng test tham số hóa, khi nào không?</summary>

Dùng khi nhiều trường hợp cùng khuôn Arrange/Act/Assert, chỉ khác dữ liệu, như danh sách mã ghế không hợp lệ hay ma trận chuyển trạng thái. Không dùng khi các trường hợp khác khuôn (sẽ phải thêm `if` trong test), hoặc khi tên riêng của từng trường hợp mang nhiều ý nghĩa hơn dữ liệu. Tham số hóa tốt thì kèm tên hiển thị rõ ràng cho từng lần chạy.

</details>

---

## 16. Ôn tập

### 16.1. Tóm tắt (đọc lại sau 1 ngày)

- Unit test: một hành vi, nhanh, cô lập, xác định (FIRST). 75 test của TicketHub chạy dưới 1 giây.
- Kim tự tháp: logic kiểm tra ở tầng rẻ nhất; tầng trên chỉ kiểm tra chỗ nối. Là kinh nghiệm, không phải định luật.
- JUnit tạo **đối tượng test mới cho mỗi test**; thứ tự chạy không theo thứ tự viết. *Failure* là assertion sai, *Error* là exception bất ngờ.
- AAA, Act một dòng, tên test là một câu camelCase (Checkstyle của repo cấm gạch dưới).
- Test lỗi: đúng loại, đúng dữ liệu, thông điệp có ích, **trạng thái không đổi**. Lambda chỉ chứa Act.
- Chọn giá trị biên: ngay trong và ngay ngoài giới hạn (`A1`/`Z99`, `A0`/`A100`, `'@'`/`'['`).
- Test double: dummy điền chỗ, stub cấp dữ liệu, fake cài đặt đơn giản, spy ghi lại, mock kỳ vọng. Đồ thật trước, fake cho thứ có trạng thái, spy/mock chỉ cho đầu ra ra ngoài hệ thống.
- Thời gian là phụ thuộc: inject `Clock`, domain nhận `Instant now`, không bao giờ `sleep`.

### 16.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| FIRST là gì? | Fast, Independent, Repeatable, Self-validating, Timely |
| Vì sao field `private final Seat seat` trong `SeatTest` không làm các test ảnh hưởng nhau? | JUnit tạo đối tượng test mới cho mỗi test (vòng đời `PER_METHOD`) |
| Failure khác Error? | Failure: assertion sai. Error: exception khác bay ra khỏi test |
| `@CsvSource` viết `''` nghĩa là gì? Để trống thì sao? | `''` là chuỗi rỗng; để trống là `null` |
| Vì sao dùng `isEqualByComparingTo` với `BigDecimal`? | `equals` so cả scale: `10.5` khác `10.50` |
| Bẫy của `try/catch` trong test exception? | Không có lỗi thì test vẫn xanh |
| Stub khác spy? | Stub cấp dữ liệu vào; spy ghi lại lời gọi để kiểm tra đầu ra |
| Khi nào dùng fake? | Phụ thuộc có trạng thái qua nhiều bước: repository, đồng hồ |
| Ba method trừu tượng của `Clock`? | `instant()`, `getZone()`, `withZone(ZoneId)` |
| Vì sao `'@'` và `'['` có trong `rejectsRowOutsideAtoZ`? | Là hai ký tự sát ngay trước `A` và sau `Z` trong bảng mã |
| Meta-test `matrixCoversEveryStatusAndAction` bảo vệ điều gì? | Thêm trạng thái hoặc hành động mới mà quên khai báo ô trong bảng thì test đỏ |

### 16.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người chưa học lập trình: **"Vì sao khi tôi sửa code bán vé, máy tự biết tôi vừa làm hỏng chuyện bán trùng ghế?"** Nếu bạn kể được câu chuyện "báo lỗi nhưng ghế đã bị đổi trạng thái" và vì sao chỉ một trong hai test giữ ghế bắt được nó, là bạn đã hiểu bài.

### 16.4. Luyện thêm

- Đọc lại `TicketHubAppTest`: nó làm gì để test một CLI mà không mở process, không gọi `System.exit`? (Gợi ý: `newCommandLine()` được tách riêng khỏi `main`; `StringWriter` thay cho console và được đọc lại sau khi chạy, đóng vai trò gần với fake cộng spy.)
- Viết thêm test cho `Money.zero` với đơn vị USD, kiểm tra `hasToString("0.00 USD")`.

## Đọc thêm

- Vladimir Khorikov, *Unit Testing: Principles, Practices, and Patterns* (Manning, 2020): chương 2 (unit test là gì, hai trường phái), chương 3 (cấu trúc AAA), chương 5 (mock và độ giòn của test). Cuốn nên đọc nhất về chủ đề này.
- Gerard Meszaros, *xUnit Test Patterns* (2007): nguồn gốc các thuật ngữ test double.
- Martin Fowler, "Mocks Aren't Stubs" (martinfowler.com/articles/mocksArentStubs.html) và "TestPyramid" (martinfowler.com/bliki/TestPyramid.html).
- Ham Vocke, "The Practical Test Pyramid" (martinfowler.com/articles/practical-test-pyramid.html).
- *Software Engineering at Google* (Winters, Manshreck, Wright, 2020), chương 11 "Testing Overview" và chương 13 "Test Doubles".
- JUnit User Guide (docs.junit.org), các mục "Writing Tests", "Test Instance Lifecycle", "Parameterized Tests".
- AssertJ documentation (assertj.github.io/doc).
