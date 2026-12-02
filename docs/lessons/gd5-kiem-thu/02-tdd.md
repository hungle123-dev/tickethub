# G5.02 — TDD: red → green → refactor

| | |
|---|---|
| **Mức** | 🟢 Cần ngay |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 2–3 giờ · Áp dụng SEAT-01: 1–2 buổi |
| **Cần biết trước** | [G5.01 Unit test](01-unit-test.md) (AAA, AssertJ, test tham số hóa) · [G1.09 Refactoring](../gd1-cong-cu/09-refactoring.md) · [G0.05 Mảng 2 chiều](../gd0-nen-tang/05-mang-danh-sach.md) |
| **Dùng cho** | **SEAT-01** (chính) · mọi story có logic domain · sửa bug (test tái hiện trước) |
| **Roadmap** | GĐ5 — TDD |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** vòng lặp red → green → refactor, và vì sao **phải thấy test đỏ** trước khi viết code.
2. **Lập danh sách test** (test list) cho một tính năng, và chọn test tiếp theo đủ nhỏ.
3. **Áp dụng** ba chiến lược đi từ đỏ sang xanh: *fake it*, *triangulate*, *obvious implementation*, và biết lúc nào dùng cái nào.
4. **Thực hiện** một phiên TDD hoàn chỉnh cho một lát cắt của SEAT-01, đọc đúng thông báo đỏ ở mỗi bước.
5. **Sửa bug theo kiểu TDD**: viết test tái hiện, thấy nó đỏ, sửa, giữ test làm test hồi quy.
6. **Đánh giá** khi nào TDD đáng làm, khi nào không, dựa trên bằng chứng chứ không theo cảm tính.

## Bản đồ bài học

```
 1. Bài toán: test viết sau ──► 2. Vòng lặp và danh sách test ──► 3. Ba chiến lược từ đỏ sang xanh
                                                                          │
                                                                          ▼
 6. Sửa bug kiểu TDD ◄── 5. Bên trong: đỏ "đúng lý do" ◄── 4. Phiên TDD đầy đủ: SeatMap (SEAT-01)
        │
        ▼
 7. Hai trường phái ──► 8. Khi nào hợp, khi nào không ──► 9. Luyện tập ──► 10. Áp dụng SEAT-01
                                                                                  │
                                 13. Ôn tập ◄── 12. Phỏng vấn ◄── 11. Sai lầm hay gặp
```

---

## 1. Bài toán: test viết sau thường chỉ là "chụp ảnh" code

### 1.1. Tình huống

Bạn bắt đầu SEAT-01: "sơ đồ ghế lưu bằng mảng 2 chiều, tra ghế theo mã trong O(1)". Bạn viết `SeatMap` một mạch trong 40 phút, chạy CLI thử vài lần thấy ổn, rồi mới viết test.

Lúc viết test, bạn nhìn vào code để biết nó làm gì, rồi viết test **khẳng định đúng những gì code đang làm**. Mọi test xanh ngay lần chạy đầu tiên. Cảm giác rất tốt. Nhưng có ba vấn đề âm thầm:

| Vấn đề | Ví dụ cụ thể |
|---|---|
| **Test chưa bao giờ đỏ**, nên không biết nó có bắt được lỗi không | Test "tra ghế D1 ngoài sơ đồ" xanh, nhưng có thể vì nó đang mong đợi `ArrayIndexOutOfBoundsException`, tức là bạn vừa "chụp ảnh" một bug thành đặc tả |
| **Test đi theo code, không theo yêu cầu** | Code quên kiểm tra cột, test cũng quên, vì bạn nhìn code mà viết |
| **Code khó test** vì lúc viết không nghĩ tới test | `SeatMap` tự đọc `Instant.now()`, hay tự in ra console, giờ muốn test phải sửa lại thiết kế |

### 1.2. Ý tưởng đảo ngược

**TDD (Test-Driven Development, phát triển hướng kiểm thử)** đảo thứ tự: **viết một test nhỏ trước, thấy nó đỏ, rồi mới viết code để nó xanh**. Kent Beck hệ thống hóa cách làm này trong sách *Test-Driven Development: By Example* (2002).

Nhờ đổi thứ tự, ba vấn đề trên biến mất:

- Mỗi test **đã từng đỏ**, nên bạn biết chắc nó phát hiện được việc thiếu hành vi đó.
- Test được viết từ **yêu cầu** (acceptance criteria), trước khi có code để mà nhìn theo.
- Bạn là **người dùng đầu tiên** của API mình viết. Nếu test khó viết, bạn biết ngay thiết kế có vấn đề, lúc sửa còn rẻ.

### 1.3. Ví dụ đời thường

Người leo núi đá đóng **chốt bảo hiểm** vào vách sau mỗi vài mét. Mỗi chốt là một điểm chắc chắn: nếu trượt chân, họ chỉ rơi tới chốt gần nhất, không rơi xuống chân núi.

Mỗi test xanh trong TDD là một chốt. Bạn chỉ đi tiếp vài dòng code trước khi đóng chốt mới. Viết code một mạch 40 phút rồi mới test giống leo 40 mét không đóng chốt nào: lỡ hỏng thì không biết hỏng từ đoạn nào.

---

## 2. Vòng lặp và danh sách test

### 2.1. Ba nhịp

```
         ┌──────────────────► 🔴 RED ─────────────────┐
         │      Viết MỘT test nhỏ cho hành vi tiếp      │
         │      theo. Chạy. Thấy đỏ, ĐÚNG LÝ DO.         │
         │                                              ▼
   🔵 REFACTOR                                     🟢 GREEN
   Dọn code và test cho sạch.    ◄──────────    Viết code ÍT NHẤT
   Chạy lại: vẫn xanh.                          để test xanh. Chạy.
```

1. **Red:** viết **một** test cho hành vi nhỏ tiếp theo. Chạy và **nhìn** thông báo đỏ. Đỏ phải đúng lý do: "chưa có hành vi này", không phải "test viết sai".
2. **Green:** viết code **đơn giản nhất** để test xanh. Lúc này được phép "xấu", được phép trả hằng số. Mục tiêu duy nhất là xanh nhanh.
3. **Refactor:** khi **mọi** test đều xanh, dọn trùng lặp, đặt lại tên, tách method, cả trong code lẫn trong test. Chạy lại sau mỗi thay đổi. Refactor **không thêm hành vi mới**.

Mỗi vòng chỉ vài phút. Nếu một vòng kéo dài hơn 15 phút, test đó quá lớn: lùi lại, chia nhỏ.

### 2.2. Bước 0: danh sách test

Trước khi viết test đầu tiên, Kent Beck khuyên **viết ra giấy danh sách các hành vi** cần có (bài viết "Canon TDD" của ông năm 2023 nhấn mạnh lại bước này). Danh sách không cần đầy đủ hay đúng thứ tự, nó sẽ thay đổi trong lúc làm: gạch bớt khi xong, thêm khi nghĩ ra trường hợp mới.

Danh sách giúp hai việc: không quên trường hợp nào, và **chọn được test tiếp theo** (thường là test nhỏ nhất, dạy bạn nhiều nhất).

### 2.3. Vì sao phải "thấy đỏ"?

Một test chưa bao giờ đỏ có thể là test **không kiểm tra gì**: quên phần kết của AssertJ, so sánh nhầm biến, hay chạy nhầm class. [G5.01](01-unit-test.md) mục 12 có ba test như vậy, cả ba đều xanh. Thấy đỏ một lần là bằng chứng test **có răng**.

---

## 3. Ba chiến lược đi từ đỏ sang xanh

| Chiến lược | Làm gì | Khi nào dùng |
|---|---|---|
| **Fake it** (giả vờ) | Trả đúng hằng số mà test mong đợi | Chưa chắc cài đặt đúng là gì; muốn xanh thật nhanh để kiểm tra test đã đúng chưa |
| **Triangulate** (tam giác hóa) | Thêm một ví dụ thứ hai buộc code phải tổng quát | Sau *fake it*: test thứ hai làm hằng số không còn đủ |
| **Obvious implementation** (cài đặt hiển nhiên) | Viết luôn code thật | Cài đặt rõ ràng, bạn chắc chắn. Nếu test bất ngờ đỏ, lùi về *fake it* |

Nghe *fake it* có vẻ vô lý: trả `6` thì có ích gì? Ích ở chỗ nó tách hai câu hỏi ra: "test đã viết đúng chưa?" (xanh với hằng số chứng minh test và API dùng được) và "thuật toán đúng chưa?" (test thứ hai sẽ hỏi). Người mới học TDD nên dùng *fake it* nhiều hơn mình nghĩ; người quen rồi thì bước dài hơn ở chỗ dễ và bước ngắn lại ở chỗ khó.

---

## 4. Phiên TDD đầy đủ: `SeatMap` cho SEAT-01

Phần này đi **từng bước** một phiên TDD thật cho **một lát cắt nhỏ** của SEAT-01: tạo sơ đồ ghế, đếm ghế trống, tra ghế theo mã, báo lỗi ghế ngoài sơ đồ. Mọi test, code và thông báo đỏ dưới đây đều là kết quả **chạy thật** với JUnit 6.1.3 và AssertJ 3.27.7 (đường dẫn trong thông báo đã được rút gọn).

Phần còn lại của SEAT-01 (giới hạn số hàng/cột, `Event`, ngày trong tương lai, kho sự kiện bằng hash map) **không** có ở đây: đó là việc của bạn ở mục 9 và 10.

> 💡 Muốn học hiệu quả nhất: đọc mục 4.1, rồi **tự làm** phiên này trên nhánh thử trước khi đọc tiếp. Sau đó mới so với từng bước dưới đây.

### 4.1. Bước 0: danh sách test

Đọc acceptance criteria của SEAT-01 và [glossary](../../glossary.md), mình viết ra:

```
Danh sách test: SeatMap
[ ] sơ đồ mới: mọi ghế đều trống (2 × 3 → 6 ghế trống)
[ ] tra ghế theo mã: C4 ra đúng ghế C4
[ ] giữ một ghế thì số ghế trống giảm 1
[ ] ghế ngoài sơ đồ (hàng hoặc cột) → SeatNotFoundException   (glossary mục 4)
[ ] 4 góc của sơ đồ đều tra được (biên)
[ ] (để sau) số hàng/cột không hợp lệ → InvalidInputException
```

Để ý dòng thứ tư: glossary đã có sẵn tên lỗi `SeatNotFoundException` cho "mã ghế nằm ngoài sơ đồ". Dùng đúng tên trong ngôn ngữ chung, đừng tự đặt.

### 4.2. Vòng 1, RED: test đầu tiên, khi chưa có `SeatMap`

Chọn test dễ nhất, đồng thời buộc ta **thiết kế API**: tạo sơ đồ bằng gì, đếm ghế bằng gì.

```java
package io.tickethub.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SeatMapTest {

  @Test
  void newMapHasEverySeatAvailable() {
    SeatMap map = SeatMap.of(2, 3);

    assertThat(map.availableCount()).isEqualTo(6);
  }
}
```

Chỉ với test này, ta đã quyết định ba điều thiết kế: factory method `SeatMap.of(rows, cols)` (đọc rõ hơn `new SeatMap(2, 3)`), tham số hàng trước cột sau, và method `availableCount()` trả `int`.

Chạy `./mvnw test -Dtest=SeatMapTest`:

```
[ERROR] COMPILATION ERROR :
[ERROR] .../SeatMapTest.java:[15,5] cannot find symbol
  symbol:   class SeatMap
  location: class io.tickethub.domain.SeatMapTest
```

**Không biên dịch được cũng là đỏ.** Nhưng đây chưa phải "đỏ đúng lý do" mà ta muốn thấy: ta muốn thấy **assertion** thất bại. Viết khung tối thiểu để biên dịch được:

```java
package io.tickethub.domain;

/** Sơ đồ ghế của một sự kiện. */
public final class SeatMap {

  public static SeatMap of(int rows, int cols) {
    return new SeatMap();
  }

  public int availableCount() {
    return 0;
  }
}
```

Chạy lại:

```
[ERROR] io.tickethub.domain.SeatMapTest.newMapHasEverySeatAvailable <<< FAILURE!
org.opentest4j.AssertionFailedError:
expected: 6
 but was: 0
```

Đây mới là đỏ đúng lý do: test chạy được, assertion hoạt động, và nó thất bại vì **chưa có hành vi**.

### 4.3. Vòng 1, GREEN: fake it

```java
  public int availableCount() {
    return 6;
  }
```

Xanh. Có thể bạn thấy kỳ cục. Nhưng ta vừa chứng minh được: test biên dịch, chạy, và **có thể** xanh. Bây giờ cần một ví dụ nữa để buộc code trung thực.

Danh sách test sau vòng 1: chưa gạch được dòng nào thật sự, vì `6` là giả. Thêm một dòng: `[ ] sơ đồ 3 × 4 → 12 ghế trống (tam giác hóa)`.

### 4.4. Vòng 2: tam giác hóa

**RED:**

```java
  @Test
  void availableCountIsRowsTimesCols() {
    SeatMap map = SeatMap.of(3, 4);

    assertThat(map.availableCount()).isEqualTo(12);
  }
```

```
[ERROR] io.tickethub.domain.SeatMapTest.availableCountIsRowsTimesCols <<< FAILURE!
expected: 12
 but was: 6
[ERROR] Tests run: 2, Failures: 1, Errors: 0, Skipped: 0
```

**GREEN:** code đơn giản nhất đúng cho cả hai test là gì? Chưa cần mảng nào cả:

```java
public final class SeatMap {

  private final int rows;
  private final int cols;

  private SeatMap(int rows, int cols) {
    this.rows = rows;
    this.cols = cols;
  }

  public static SeatMap of(int rows, int cols) {
    return new SeatMap(rows, cols);
  }

  public int availableCount() {
    return rows * cols;
  }
}
```

Xanh, 2/2. **REFACTOR:** chưa có gì để dọn. Gạch dòng đầu tiên của danh sách.

Để ý: đến giờ **chưa có ghế nào tồn tại**. TDD không cho phép bạn viết mảng 2 chiều chỉ vì "đằng nào chẳng cần". Test chưa đòi thì chưa viết.

### 4.5. Vòng 3: tra ghế theo mã

**RED:**

```java
  @Test
  void findsSeatByCode() {
    SeatMap map = SeatMap.of(3, 5);

    Seat seat = map.seat(SeatCode.parse("C4"));

    assertThat(seat.code()).isEqualTo(SeatCode.parse("C4"));
  }
```

Để biên dịch, thêm method trả `null`:

```java
  public Seat seat(SeatCode code) {
    return null;
  }
```

```
[ERROR] io.tickethub.domain.SeatMapTest.findsSeatByCode <<< ERROR!
java.lang.NullPointerException: Cannot invoke "io.tickethub.domain.Seat.code()" because "seat" is null
[ERROR] Tests run: 3, Failures: 0, Errors: 1, Skipped: 0
```

Lần này là **Error** (exception bay ra), không phải *Failure* (xem [G5.01](01-unit-test.md) mục 4.3). Vẫn là đỏ đúng lý do, vì nguyên nhân là "chưa có hành vi tra ghế". Chỉ cần đọc kỹ để chắc không phải NPE từ chỗ khác.

**GREEN:** giờ mới thật sự cần ghế. Cách hiển nhiên là mảng 2 chiều như backlog yêu cầu:

```java
public final class SeatMap {

  private final int rows;
  private final int cols;
  private final Seat[][] grid;

  private SeatMap(int rows, int cols) {
    this.rows = rows;
    this.cols = cols;
    this.grid = new Seat[rows][cols];
    for (int r = 0; r < rows; r++) {
      for (int c = 0; c < cols; c++) {
        grid[r][c] = new Seat(new SeatCode((char) ('A' + r), c + 1));
      }
    }
  }

  public static SeatMap of(int rows, int cols) {
    return new SeatMap(rows, cols);
  }

  public int availableCount() {
    return rows * cols;
  }

  public Seat seat(SeatCode code) {
    return grid[code.row() - 'A'][code.number() - 1];
  }
}
```

Xanh 3/3. Phép tra là hai phép trừ và một lần truy cập mảng: **O(1)**, đúng yêu cầu. Để ý `- 1` ở cột: ghế đánh số từ 1, mảng đánh số từ 0. Đây là chỗ lỗi lệch một (off-by-one) hay xảy ra nhất ([G0.05](../gd0-nen-tang/05-mang-danh-sach.md)), và test C4 trên sơ đồ 3 × 5 bắt được nó: nếu quên `- 1`, tra C4 sẽ ra ghế C5.

### 4.6. Vòng 4: giữ ghế làm giảm số ghế trống

`availableCount()` vẫn đang trả `rows * cols`, một kiểu "fake" còn sót lại. Test tiếp theo lật tẩy nó.

**RED:**

```java
  @Test
  void holdingASeatReducesAvailableCount() {
    SeatMap map = SeatMap.of(2, 3);

    map.seat(SeatCode.parse("A1")).hold();

    assertThat(map.availableCount()).isEqualTo(5);
  }
```

```
[ERROR] io.tickethub.domain.SeatMapTest.holdingASeatReducesAvailableCount <<< FAILURE!
expected: 5
 but was: 6
[ERROR] Tests run: 4, Failures: 1, Errors: 0, Skipped: 0
```

**GREEN:** đếm thật:

```java
  public int availableCount() {
    int count = 0;
    for (Seat[] row : grid) {
      for (Seat seat : row) {
        if (seat.isAvailable()) {
          count++;
        }
      }
    }
    return count;
  }
```

Xanh 4/4.

**REFACTOR:** bây giờ `rows` và `cols` thừa: kích thước đã nằm trong `grid`. Bỏ hai field, và chuyển việc dựng lưới vào factory method để constructor chỉ gán:

```java
public final class SeatMap {

  private final Seat[][] grid;

  private SeatMap(Seat[][] grid) {
    this.grid = grid;
  }

  public static SeatMap of(int rows, int cols) {
    Seat[][] grid = new Seat[rows][cols];
    for (int r = 0; r < rows; r++) {
      for (int c = 0; c < cols; c++) {
        grid[r][c] = new Seat(new SeatCode((char) ('A' + r), c + 1));
      }
    }
    return new SeatMap(grid);
  }

  // availableCount() và seat(...) giữ nguyên
}
```

Chạy lại: vẫn xanh 4/4. Refactor xong là phải chạy test, **không ngoại lệ**.

> 💬 **Quyết định nhỏ đáng ghi lại:** `availableCount()` là O(rows × cols) vì mỗi lần đều đếm. Có thể giữ một biến đếm để được O(1), nhưng hiện tại ai cũng gọi được `seat(...).hold()` trực tiếp, biến đếm sẽ lệch ngay. Khi `Event` trở thành cửa duy nhất đổi trạng thái ghế ([class diagram](../../architecture/class-diagram-m0.md) mục 3.2), mới nên cân nhắc. Với sơ đồ tối đa 26 × 99 = 2.574 ghế, mỗi lần đếm chỉ là vài nghìn phép so sánh: chưa đáng tối ưu.

### 4.7. Vòng 5: ghế ngoài sơ đồ

**RED:** một test tham số hóa cho hai kiểu "ngoài": ngoài hàng (D1 khi chỉ có A–C) và ngoài cột (A6 khi chỉ có 1–5).

```java
  @ParameterizedTest(name = "{0} nằm ngoài sơ đồ 3 × 5")
  @ValueSource(strings = {"D1", "A6"})
  void seatOutsideMapIsNotFound(String text) {
    SeatMap map = SeatMap.of(3, 5);
    SeatCode code = SeatCode.parse(text);

    assertThatThrownBy(() -> map.seat(code))
        .isInstanceOf(SeatNotFoundException.class)
        .hasMessageContaining(text);
  }
```

Để biên dịch, tạo class lỗi mới trong `domain/error`, theo đúng khuôn của các lỗi có sẵn:

```java
package io.tickethub.domain.error;

import io.tickethub.domain.SeatCode;

/** Mã ghế hợp lệ nhưng không có trong sơ đồ của sự kiện, ví dụ {@code D1} khi chỉ có hàng A–C. */
public final class SeatNotFoundException extends DomainException {

  private static final long serialVersionUID = 1L;

  private final transient SeatCode seat;

  /**
   * Tạo lỗi không tìm thấy ghế.
   *
   * @param seat mã ghế
   */
  public SeatNotFoundException(SeatCode seat) {
    super("Ghế %s không có trong sơ đồ".formatted(seat));
    this.seat = seat;
  }

  /** Mã ghế không tìm thấy. */
  public SeatCode seat() {
    return seat;
  }
}
```

Chạy:

```
[ERROR] io.tickethub.domain.SeatMapTest.seatOutsideMapIsNotFound(String)[1] <<< FAILURE!
Expecting actual throwable to be an instance of:
  io.tickethub.domain.error.SeatNotFoundException
but was:
  java.lang.ArrayIndexOutOfBoundsException: Index 3 out of bounds for length 3
	at io.tickethub.domain.SeatMap.seat(SeatMap.java:35)
[ERROR] io.tickethub.domain.SeatMapTest.seatOutsideMapIsNotFound(String)[2] <<< FAILURE!
but was:
  java.lang.ArrayIndexOutOfBoundsException: Index 5 out of bounds for length 5
[ERROR] Tests run: 6, Failures: 2, Errors: 0, Skipped: 0
```

Đây là ví dụ đẹp về giá trị của TDD: **hành vi hiện tại** là ném `ArrayIndexOutOfBoundsException`, một lỗi lập trình mà tầng CLI không biết in thông báo thân thiện. Nếu viết test sau, rất có thể bạn đã "chụp ảnh" hành vi này (mục 1.1).

**GREEN:**

```java
  public Seat seat(SeatCode code) {
    int row = code.row() - 'A';
    int col = code.number() - 1;
    if (row >= grid.length || col >= grid[0].length) {
      throw new SeatNotFoundException(code);
    }
    return grid[row][col];
  }
```

Xanh 6/6. Để ý ta **không cần** kiểm tra `row < 0` hay `col < 0`: `SeatCode` đã bảo đảm hàng là `A`–`Z` và số là 1–99 ngay trong constructor. Value object tốt làm code dùng nó ngắn đi.

### 4.8. Vòng 6: test xanh ngay từ đầu

Dòng tiếp theo trong danh sách: "4 góc của sơ đồ đều tra được".

```java
  @ParameterizedTest(name = "góc {0} có trong sơ đồ 3 × 5")
  @ValueSource(strings = {"A1", "A5", "C1", "C5"})
  void cornerSeatsExist(String text) {
    SeatMap map = SeatMap.of(3, 5);

    assertThat(map.seat(SeatCode.parse(text)).code()).hasToString(text);
  }
```

Chạy: **xanh ngay**, 10/10. Không có bước red!

Test xanh ngay không có nghĩa là test sai, nhưng có nghĩa là **bạn chưa thấy nó có răng**. Cách kiểm tra: **tạm thời làm hỏng code** theo đúng kiểu lỗi mà test này nhắm tới. Lỗi biên kinh điển là nghĩ "cột cuối là `cols - 1`" rồi viết:

```java
    if (row >= grid.length || col >= grid[0].length - 1) {   // ← tạm thời làm sai
```

```
[ERROR] io.tickethub.domain.SeatMapTest.cornerSeatsExist(String)[2] <<< ERROR!
io.tickethub.domain.error.SeatNotFoundException: Ghế A5 không có trong sơ đồ
[ERROR] io.tickethub.domain.SeatMapTest.cornerSeatsExist(String)[4] <<< ERROR!
io.tickethub.domain.error.SeatNotFoundException: Ghế C5 không có trong sơ đồ
[ERROR] Tests run: 10, Failures: 0, Errors: 2, Skipped: 0
```

Đúng hai góc ở cột 5 đỏ, và **không test nào khác** bắt được lỗi này (test A6 vẫn xanh vì A6 vẫn bị từ chối, test C4 vẫn xanh). Test góc có răng. Hoàn tác thay đổi tạm, chạy lại: xanh.

Đây là **mutation testing bằng tay**, cùng ý tưởng với bài 1 trong [G5.01](01-unit-test.md).

### 4.9. Vòng 7: refactor cuối

Mọi test xanh. Giờ dọn cả code lẫn test.

**Code:** đặt tên cho các phép tính chỉ số, dùng hằng `SeatCode.FIRST_ROW` thay cho `'A'` lặp lại nhiều lần, thêm Javadoc có Big-O (Definition of Done yêu cầu):

```java
package io.tickethub.domain;

import io.tickethub.domain.error.SeatNotFoundException;

/**
 * Sơ đồ ghế của một sự kiện: lưới {@code rows × cols}, hàng {@code A..}, số ghế {@code 1..}.
 *
 * <p>Lưu bằng mảng hai chiều nên tra ghế theo mã là O(1). Đếm ghế trống là O(rows × cols).
 */
public final class SeatMap {

  private final Seat[][] grid;

  private SeatMap(Seat[][] grid) {
    this.grid = grid;
  }

  /**
   * Tạo sơ đồ mà mọi ghế đều trống.
   *
   * @param rows số hàng
   * @param cols số ghế mỗi hàng
   * @return sơ đồ mới
   */
  public static SeatMap of(int rows, int cols) {
    Seat[][] grid = new Seat[rows][cols];
    for (int r = 0; r < rows; r++) {
      for (int c = 0; c < cols; c++) {
        grid[r][c] = new Seat(new SeatCode(rowLetter(r), c + 1));
      }
    }
    return new SeatMap(grid);
  }

  /**
   * Tra ghế theo mã, O(1).
   *
   * @param code mã ghế
   * @return ghế tương ứng
   * @throws SeatNotFoundException nếu mã ghế nằm ngoài sơ đồ
   */
  public Seat seat(SeatCode code) {
    if (!contains(code)) {
      throw new SeatNotFoundException(code);
    }
    return grid[rowIndex(code)][colIndex(code)];
  }

  /** Số ghế đang trống, O(rows × cols). */
  public int availableCount() {
    int count = 0;
    for (Seat[] row : grid) {
      for (Seat seat : row) {
        if (seat.isAvailable()) {
          count++;
        }
      }
    }
    return count;
  }

  private boolean contains(SeatCode code) {
    return rowIndex(code) < grid.length && colIndex(code) < grid[0].length;
  }

  private static char rowLetter(int rowIndex) {
    return (char) (SeatCode.FIRST_ROW + rowIndex);
  }

  private static int rowIndex(SeatCode code) {
    return code.row() - SeatCode.FIRST_ROW;
  }

  private static int colIndex(SeatCode code) {
    return code.number() - 1;
  }
}
```

`contains` được tách ra nhưng để **`private`**. Nếu muốn nó `public` (ví dụ để CLI hỏi trước), đó là **hành vi mới**, cần một vòng red-green riêng có test của nó. Refactor không được lén thêm API.

**Test:** gộp hai test đếm ghế đầu tiên thành một test tham số hóa, và dùng chung một sơ đồ 3 × 5 cho các test còn lại:

```java
class SeatMapTest {

  /** Sơ đồ dùng chung cho đa số test: hàng A–C, ghế 1–5. */
  private final SeatMap map = SeatMap.of(3, 5);

  @ParameterizedTest(name = "{0} × {1} = {2} ghế trống")
  @CsvSource({"2, 3, 6", "3, 4, 12", "1, 1, 1"})
  void newMapHasEverySeatAvailable(int rows, int cols, int expected) {
    assertThat(SeatMap.of(rows, cols).availableCount()).isEqualTo(expected);
  }

  @Test
  void findsSeatByCode() {
    Seat seat = map.seat(SeatCode.parse("C4"));

    assertThat(seat.code()).isEqualTo(SeatCode.parse("C4"));
  }

  @Test
  void holdingASeatReducesAvailableCount() {
    map.seat(SeatCode.parse("A1")).hold();

    assertThat(map.availableCount()).isEqualTo(14);
  }

  @ParameterizedTest(name = "góc {0} có trong sơ đồ 3 × 5")
  @ValueSource(strings = {"A1", "A5", "C1", "C5"})
  void cornerSeatsExist(String text) {
    assertThat(map.seat(SeatCode.parse(text)).code()).hasToString(text);
  }

  @ParameterizedTest(name = "{0} nằm ngoài sơ đồ 3 × 5")
  @ValueSource(strings = {"D1", "A6"})
  void seatOutsideMapIsNotFound(String text) {
    SeatCode code = SeatCode.parse(text);

    assertThatThrownBy(() -> map.seat(code))
        .isInstanceOf(SeatNotFoundException.class)
        .hasMessageContaining(text);
  }
}
```

Field `map` dùng chung an toàn vì JUnit tạo đối tượng test mới cho mỗi test ([G5.01](01-unit-test.md) mục 4.2). Test `holdingASeatReducesAvailableCount` giữ A1 trên sơ đồ của riêng nó, không ảnh hưởng ai. Chạy: xanh 11/11.

### 4.10. Nhìn lại cả phiên

| Vòng | Test mới | Đỏ thế nào | Chiến lược sang xanh | Số lần chạy test |
|---|---|---|---|---|
| 1 | 2 × 3 có 6 ghế | không biên dịch; rồi `expected 6 but was 0` | fake it: `return 6` | 1 |
| 2 | 3 × 4 có 12 ghế | `expected 12 but was 6` | triangulate: `rows * cols` | 2 |
| 3 | tra C4 | NPE (Error) | obvious: mảng 2 chiều | 3 |
| 4 | giữ A1 thì còn 5 | `expected 5 but was 6` | obvious: đếm; rồi refactor bỏ field thừa | 4 |
| 5 | D1, A6 ngoài sơ đồ | `ArrayIndexOutOfBoundsException` | thêm kiểm tra biên | 6 |
| 6 | 4 góc | **xanh ngay** → làm hỏng tạm để thấy đỏ | (không cần code) | 10 |
| 7 | (refactor) | luôn xanh | đặt tên, hằng số, gộp test | 11 |

Ba điều đáng nhớ:

1. **Mảng 2 chiều chỉ xuất hiện khi test đòi** (vòng 3). Hai vòng đầu chạy được mà không cần nó.
2. **Mọi dòng code đều có ít nhất một test buộc nó tồn tại.** Thử xóa bất kỳ dòng nào trong `SeatMap`, sẽ có test đỏ.
3. **Thông báo đỏ là thông tin.** Đọc nó ở mỗi bước: đôi khi nó cho thấy hành vi hiện tại tệ hơn bạn nghĩ (vòng 5).

---

## 5. Bên trong: "đỏ đúng lý do" nghĩa là gì?

Khi test đỏ, trước khi viết code, hãy trả lời: **đỏ có phải vì chưa có hành vi mà test mô tả không?**

| Thông báo đỏ | Đúng lý do? | Làm gì |
|---|---|---|
| `cannot find symbol: class SeatMap` | Một nửa: chưa có API | Viết khung tối thiểu cho biên dịch được, chạy lại |
| `expected: 6 but was: 0` từ khung rỗng | ✅ | Sang green |
| NPE ngay dòng gọi method mới trả `null` | ✅ (thường là vậy) | Sang green; nhưng đọc stack trace để chắc NPE từ đúng chỗ |
| NPE ở **bước Arrange** | ❌ test viết sai | Sửa test trước |
| `expected: 5 but was: 6` nhưng 5 là bạn tính nhầm | ❌ test sai | Sửa con số mong đợi, nghĩ lại yêu cầu |
| Xanh ngay | Chưa biết | Làm hỏng code tạm thời để thấy đỏ (mục 4.8) |

### 5.1. Nhịp commit

TDD cho bạn một điểm dừng an toàn sau **mỗi lần xanh**. Bạn có thể commit cục bộ ở những điểm đó (ví dụ sau mỗi vòng refactor) để có chỗ quay lại nếu bước sau đi sai hướng. Theo [ADR-0001](../../adr/0001-branching-strategy.md), PR được **squash merge**, nên các commit nhỏ trên nhánh không làm bẩn lịch sử `main`.

### 5.2. Spotless và Checkstyle trong vòng lặp

Repo có Spotless (định dạng) và Checkstyle (luật đặt tên, độ dài method...) chạy ở phase `verify`, kể cả trên test. Trong vòng lặp nhanh, chỉ cần `./mvnw test -Dtest=SeatMapTest`. Trước khi push, chạy `./mvnw spotless:apply` rồi `./mvnw verify` một lần.

---

## 6. Sửa bug kiểu TDD

### 6.1. Ba bước

1. **Viết test tái hiện bug.** Chạy, thấy **đỏ**. Bước này chứng minh hai điều: bug có thật, và test bắt được nó.
2. **Sửa code**, thấy xanh, và mọi test cũ vẫn xanh.
3. **Giữ test lại mãi mãi** làm **test hồi quy** (regression test): bug này không thể quay lại âm thầm.

### 6.2. Ví dụ thật trên `Money`

Giả sử người tổ chức gõ giá vé `5e5` và hệ thống nhận thành `500000 VND`. Product owner (PO) quyết định: **số tiền chỉ được viết bằng chữ số**, có thể có phần thập phân. Mình đã kiểm tra hành vi hiện tại của `Money.of`:

```
Money.of("5e5", "VND")   → 500000 VND     (BigDecimal hiểu ký hiệu khoa học)
Money.of("+7", "VND")    → 7 VND
Money.of("1e-2", "USD")  → 0.01 USD
```

**Bước 1, test tái hiện:**

```java
@ParameterizedTest(name = "\"{0}\" không phải số tiền viết thường")
@ValueSource(strings = {"5e5", "1E+3", "+7", "1_000", "٥٠٠"})
void rejectsNonPlainNumbers(String amount) {
  assertThatThrownBy(() -> Money.of(amount, "VND"))
      .isInstanceOf(InvalidInputException.class)
      .hasMessageContaining(amount);
}
```

Kết quả chạy trên code hiện tại: **4 trong 5 dòng đỏ**. Dòng `"1_000"` xanh ngay, vì `new BigDecimal("1_000")` đã ném `NumberFormatException` (dấu gạch dưới chỉ hợp lệ trong mã nguồn Java, không hợp lệ trong chuỗi). Dòng `"٥٠٠"` (chữ số Ả Rập – Ấn Độ) đỏ là một phát hiện bất ngờ: `BigDecimal` chấp nhận chữ số Unicode, nên `Money.of("٥٠٠", "VND")` hiện ra `500 VND`. Chưa viết test thì không ai biết chuyện này.

**Bước 2, sửa:** kiểm tra định dạng trước khi đưa cho `BigDecimal`. Lớp ký tự `[0-9]` chỉ khớp chữ số ASCII:

```java
private static final Pattern PLAIN_NUMBER = Pattern.compile("-?[0-9]+(\\.[0-9]+)?");

public static Money of(String amount, String currencyCode) {
  if (amount == null || currencyCode == null) {
    throw new InvalidInputException("Số tiền và đơn vị tiền không được để trống");
  }
  if (!PLAIN_NUMBER.matcher(amount.strip()).matches()) {
    throw new InvalidInputException("Số tiền '%s' không hợp lệ".formatted(amount));
  }
  // ... phần còn lại giữ nguyên
}
```

Dấu `-?` được giữ lại có chủ đích: để `"-1"` vẫn đi tiếp và nhận thông báo "Số tiền không được âm" như cũ, thay vì thông báo chung chung "không hợp lệ". Mình đã chạy: test mới xanh 5/5, và **17 test cũ của `MoneyTest` vẫn xanh**.

**Bước 3:** test ở lại trong `MoneyTest`. Nếu một ngày ai đó "đơn giản hóa" `of` bằng cách bỏ regex, test đỏ ngay.

### 6.3. "Bug" không tái hiện được

Một báo cáo khác: "`SeatCode.parse(" a1 ")` bị từ chối". Viết test tái hiện:

```java
@Test
void parseTrimsWhitespaceAndUppercases() {
  assertThat(SeatCode.parse(" a1 ")).isEqualTo(new SeatCode('A', 1));
}
```

Chạy: **xanh ngay**. Code đã `strip()` và `toUpperCase(Locale.ROOT)` từ trước (mình kiểm tra: `SeatCode.parse(" a1 ")` in ra `A1`). Nghĩa là bug không nằm ở `parse`. Có thể nằm ở tầng CLI (ví dụ shell hoặc picocli tách tham số theo khoảng trắng), hoặc người báo nhầm. Nếu bạn sửa code **trước** khi tái hiện, bạn sẽ "sửa" một chỗ không hỏng, còn bug thật vẫn ở đó. Luôn tái hiện trước.

---

## 7. Hai trường phái TDD

| | **Classic** (Detroit/Chicago) | **Mockist** (London, outside-in) |
|---|---|---|
| Bắt đầu từ | Lõi domain, đi ra ngoài | Lớp ngoài cùng (lệnh CLI, controller), đi vào trong |
| Cộng tác viên chưa có | Viết nó trước (từ trong ra) | Mock nó, để thiết kế interface trước |
| Kiểm tra | **Trạng thái** và kết quả | **Tương tác** giữa các đối tượng |
| Ưu | Test bền khi refactor, ít mock | Thiết kế API giữa các lớp sớm, thấy luồng tổng từ đầu |
| Nhược | Có thể xây lõi rồi mới thấy lớp ngoài cần thứ khác | Test gắn với cách các lớp gọi nhau, dễ vỡ khi refactor |
| Sách | Beck, *TDD by Example* | Freeman & Pryce, *Growing Object-Oriented Software, Guided by Tests* |

Phiên ở mục 4 là **classic**: bắt đầu từ `SeatMap` ở lõi. Với TicketHub M0, domain dày và rõ, nên classic hợp lý. Khi làm lệnh CLI `event create` (SEAT-01), bạn có thể đi **outside-in** một bước: viết test cho lệnh CLI trước (như `TicketHubAppTest` đang làm với `--help`), dùng `InMemoryEventRepository` thật thay vì mock, rồi đi vào use case và domain. Hai trường phái không loại trừ nhau.

---

## 8. Khi nào TDD hợp, khi nào không?

### 8.1. Bằng chứng, nói thật

- Nghiên cứu của Nagappan, Maximilien, Bhat và Williams (*Empirical Software Engineering*, 2008) trên bốn nhóm ở Microsoft và IBM ghi nhận mật độ lỗi trước phát hành **giảm 40–90%** so với các dự án tương tự không dùng TDD, đổi lại thời gian phát triển ban đầu **tăng khoảng 15–35%** (theo đánh giá chủ quan của các nhóm).
- Nghiên cứu của Fucci và cộng sự (*IEEE Transactions on Software Engineering*, 2017) cho thấy điều tạo ra khác biệt có vẻ là **nhịp làm việc nhỏ và đều** (chu kỳ ngắn, đồng đều), còn việc test viết **trước hay sau** trong mỗi chu kỳ ngắn không tạo khác biệt rõ.

Đọc hai kết quả cùng nhau: TDD không phải phép màu, và có chi phí thời gian. Phần lớn lợi ích đến từ **bước nhỏ + test liên tục + refactor thường xuyên**, mà TDD là một kỷ luật giúp bạn giữ được nhịp đó.

### 8.2. Bảng chọn

| Hợp | Kém hợp |
|---|---|
| Logic nghiệp vụ, thuật toán: domain TicketHub, DSA (heap, sliding window, trie) | **Khám phá** công nghệ mới chưa biết API ra sao: làm một **spike** (code thử, có giới hạn thời gian, xong thì **vứt đi**), rồi mới TDD bản thật |
| Sửa bug (test tái hiện trước) | Giao diện đổi liên tục theo cảm nhận (bố cục in sơ đồ ghế lúc đang thử) |
| Yêu cầu rõ, có acceptance criteria | Code "keo dán" mỏng, chỉ gọi framework, không có quyết định nào (test nó chủ yếu là test framework) |
| Code bạn sợ đụng vào | Hạ tầng (SQL, cấu hình): cần integration test, xem [G5.03](03-integration-test.md); TDD vẫn làm được nhưng vòng lặp chậm hơn |

> 💬 **Ở TicketHub:** toàn bộ Epic SEAT và DOM là vùng "hợp" của TDD. Hãy làm nghiêm túc ít nhất 3 story theo TDD trước khi kết luận nó có hợp với bạn không. Nhiều người bỏ TDD sau một ngày vì bước nhỏ thấy "chậm"; cảm giác đó thường giảm sau vài story, khi bạn nhận ra mình ít phải dùng debugger hơn hẳn.

### 8.3. BDD trong một đoạn

**BDD** (Behavior-Driven Development) mở rộng TDD theo hướng **ngôn ngữ nghiệp vụ**: đặc tả viết dạng *Given – When – Then* mà PO, QA và lập trình viên cùng đọc được, đôi khi chạy được bằng công cụ như Cucumber. Ở M0 không cần công cụ, nhưng tinh thần thì dùng ngay: tên test mô tả hành vi nghiệp vụ, và bảng test case trong PR viết dạng Given – When – Then ([G0.09](../gd0-nen-tang/09-heap.md) mục 11.6 là một ví dụ).

---

## 9. Luyện tập

Làm trên nhánh thử cục bộ (`git switch -c practice/g5-02`), đừng push. Chạy test bằng `./mvnw test -Dtest=TênClassTest`.

### Bài 1. Kata `SeatRanges`: đọc dải ghế `A1-A4`

CLI sau này có thể nhận `seat hold <eventId> A1-A4` thay cho `A1 A2 A3 A4`. Làm bằng TDD một hàm (bài tập, không phải story trong backlog):

```java
public static List<SeatCode> expand(String text)
```

Yêu cầu:
- `"B7"` → `[B7]` (một ghế cũng là một dải).
- `"A1-A4"` → `[A1, A2, A3, A4]`.
- `" a1 - a3 "` → `[A1, A2, A3]` (dựa vào `SeatCode.parse` đã xử lý khoảng trắng, chữ thường).
- `"C5-C5"` → `[C5]`.
- Từ chối bằng `InvalidInputException`: `null`, `""`, `"A4-A1"` (ngược), `"A1-B2"` (khác hàng), `"A1-"`, `"-A1"`, `"A1-A2-A3"`.

**Quy trình:** viết danh sách test ra giấy trước. Mỗi vòng **một** test. Ghi lại thứ tự test bạn đã viết và thông báo đỏ ở mỗi vòng.

**Kết quả mong đợi:** khoảng 5 method test (trong đó một test tham số hóa 7 dòng cho các đầu vào bị từ chối), tổng 11 lần chạy, tất cả xanh.

<details>
<summary>💡 Gợi ý</summary>

- Thứ tự gợi ý: một ghế → dải hai ghế (fake it được không?) → dải bốn ghế (tam giác hóa) → ngược → khác hàng → các định dạng hỏng.
- Có một cái bẫy của Java ở dòng `"A1-"`. Thử in `Arrays.toString("A1-".split("-"))` xem ra gì.

</details>

<details>
<summary>🔑 Lời giải (đã chạy: 11/11 xanh)</summary>

```java
public final class SeatRanges {

  private SeatRanges() {}

  public static List<SeatCode> expand(String text) {
    if (text == null) {
      throw new InvalidInputException("Dải ghế không được để trống");
    }
    String[] parts = text.split("-", -1);
    if (parts.length == 1) {
      return List.of(SeatCode.parse(parts[0]));
    }
    if (parts.length != 2) {
      throw new InvalidInputException("Dải ghế '%s' sai định dạng, ví dụ đúng: A1-A4".formatted(text));
    }
    SeatCode from = SeatCode.parse(parts[0]);
    SeatCode to = SeatCode.parse(parts[1]);
    if (from.row() != to.row()) {
      throw new InvalidInputException("Dải ghế '%s' phải nằm trên cùng một hàng".formatted(text));
    }
    if (from.number() > to.number()) {
      throw new InvalidInputException("Dải ghế '%s' bị ngược".formatted(text));
    }
    List<SeatCode> codes = new ArrayList<>();
    for (int n = from.number(); n <= to.number(); n++) {
      codes.add(new SeatCode(from.row(), n));
    }
    return List.copyOf(codes);
  }
}
```

```java
class SeatRangesTest {

  @Test
  void singleSeatIsARangeOfOne() {
    assertThat(SeatRanges.expand("B7")).containsExactly(SeatCode.parse("B7"));
  }

  @Test
  void expandsRangeOnSameRow() {
    assertThat(SeatRanges.expand("A1-A4"))
        .extracting(SeatCode::toString)
        .containsExactly("A1", "A2", "A3", "A4");
  }

  @Test
  void acceptsSpacesAndLowercase() {
    assertThat(SeatRanges.expand(" a1 - a3 "))
        .extracting(SeatCode::toString)
        .containsExactly("A1", "A2", "A3");
  }

  @Test
  void rangeOfSameSeatIsOneSeat() {
    assertThat(SeatRanges.expand("C5-C5")).containsExactly(SeatCode.parse("C5"));
  }

  @ParameterizedTest(name = "\"{0}\" bị từ chối")
  @NullSource
  @ValueSource(strings = {"A4-A1", "A1-B2", "A1-", "-A1", "A1-A2-A3", ""})
  void rejectsInvalidRanges(String text) {
    assertThatThrownBy(() -> SeatRanges.expand(text)).isInstanceOf(InvalidInputException.class);
  }
}
```

**Cái bẫy:** `"A1-".split("-")` trả `[A1]`, vì `String.split` với một tham số **bỏ các chuỗi rỗng ở cuối**. Nếu dùng `split("-")`, `"A1-"` bị hiểu thành ghế đơn `A1` và được chấp nhận. Mình đã thử: đúng một dòng của `rejectsInvalidRanges` đỏ. `split("-", -1)` giữ lại chuỗi rỗng cuối (`[A1, ]`), và `SeatCode.parse("")` ném lỗi đúng như mong đợi. Không viết test cho `"A1-"` thì bug này lọt.

</details>

### Bài 2. Sửa bug `Money` theo TDD

Làm lại mục 6.2 bằng tay trên nhánh thử: viết test trước, chạy, **ghi lại dòng nào đỏ, dòng nào xanh ngay và vì sao**, rồi mới sửa.

**Kết quả mong đợi:** trước khi sửa, 4/5 dòng đỏ (`1_000` xanh ngay); sau khi sửa, test mới xanh 5/5 và 17 test của `MoneyTest` vẫn xanh.

<details>
<summary>🔑 Đáp án</summary>

Code sửa ở mục 6.2. Câu hỏi đáng nghĩ thêm: thay đổi này làm `"+7"` bị từ chối, trước đây được chấp nhận. Đó là **thay đổi hành vi** với người dùng, nên phải ghi trong mô tả PR và CHANGELOG (Definition of Done: "Cập nhật README/CHANGELOG nếu có thay đổi với người dùng").

</details>

### Bài 3. Tiếp tục SEAT-01 bằng TDD (bài chính)

Dùng `SeatMap` từ mục 4 làm điểm xuất phát, làm tiếp phần còn lại của SEAT-01 hoàn toàn bằng TDD. Danh sách test khởi đầu (bạn sẽ thêm bớt):

```
SeatMap
[ ] số hàng 0 hoặc âm → InvalidInputException
[ ] số hàng 27 → InvalidInputException (chỉ có A–Z); 26 thì được
[ ] số cột 0 → lỗi; 99 được; 100 → lỗi (SeatCode chỉ tới 99)

Event
[ ] tạo sự kiện có tên, thời điểm, sơ đồ rows × cols
[ ] tên rỗng hoặc toàn khoảng trắng → InvalidInputException
[ ] thời điểm ở quá khứ (so với now truyền vào) → InvalidInputException
[ ] đúng bằng now? (bạn tự quyết, ghi lý do vào test)

Kho sự kiện (hash map eventId → Event)
[ ] lưu rồi tìm lại theo id
[ ] tìm id không tồn tại → EventNotFoundException (glossary mục 4)
```

**Kết quả mong đợi:** mỗi dòng trong danh sách có ít nhất một test đã từng đỏ; ghi lại thứ tự bạn đã làm; `./mvnw verify` xanh.

<details>
<summary>💡 Gợi ý</summary>

- Giới hạn 26 hàng và 99 cột không phải số tự đặt: chúng đến từ `SeatCode` (`FIRST_ROW`..`LAST_ROW`, `MAX_NUMBER`). Dùng lại hằng số của `SeatCode` thay vì viết `26`, `99` lần nữa.
- Kiểm tra kích thước trong `SeatMap.of` **trước** khi tạo mảng. Thử nghĩ: với `SeatMap.of(0, 5)`, mảng `new Seat[0][5]` không có hàng nào, vậy `grid[0].length` trong `contains` sẽ ra sao?
- "Quá khứ" so với `now`: domain nhận `Instant now` làm tham số (class diagram mục 3.4), nên test chỉ cần truyền hai `Instant`.

</details>

---

## 10. Áp dụng vào TicketHub: SEAT-01

Nhắc lại acceptance criteria của [SEAT-01](../../TicketHub-M0-Backlog.md):
- Sơ đồ ghế lưu bằng **mảng 2 chiều**; tra ghế theo mã trong O(1).
- Danh sách sự kiện lưu trong **hash map** `eventId → Event`.
- Validate: ngày trong tương lai, số hàng/cột trong giới hạn.

Phần `SeatMap` lõi đã được làm mẫu ở mục 4. Phần dưới là các **quyết định thiết kế** cho phần còn lại; code là việc của bạn (bài 3).

### 10.1. Quyết định 1: `seat(code)` trả về `Seat` đổi được trạng thái, có sao không?

Hiện tại ai có `SeatMap` cũng gọi được `map.seat(A1).hold()`. Theo [class diagram](../../architecture/class-diagram-m0.md) mục 3.2, `Event` mới là cửa duy nhất được đổi trạng thái ghế.

| Phương án | Ưu | Nhược |
|---|---|---|
| Giữ `seat()` public, quy ước chỉ `Event` gọi `hold()` | Đơn giản, đủ cho SEAT-01 | Quy ước, trình biên dịch không chặn |
| `seat()` để **package-private** (cùng package `domain` với `Event`) | Code ngoài `domain` không gọi được | Test của `SeatMap` phải cùng package (đã là vậy) |
| `SeatMap` trả bản chỉ đọc (một kiểu chỉ có `code()`, `status()`) | Chặt nhất | Thêm một kiểu, hơi sớm cho M0 |

Gợi ý: package-private là điểm cân bằng tốt. Ghi lựa chọn vào PR.

### 10.2. Quyết định 2: "ngày trong tương lai" tính theo đâu?

Backlog ghi "ngày", lệnh CLI nhận `--date 2027-03-01`, còn `Event` theo class diagram có `Instant startsAt`. Bạn cần quyết định: một `LocalDate` chuyển thành `Instant` theo múi giờ nào? So với `now` theo múi giờ nào? [G5.01](01-unit-test.md) mục 11.4 cho thấy cùng một `Instant` có thể là hai ngày khác nhau. Đề xuất: đổi sang `Instant` ở tầng CLI/application với một múi giờ cố định của địa điểm (ở M0, `Asia/Ho_Chi_Minh`), domain chỉ so sánh `Instant`. Viết test cho thời điểm sát nửa đêm.

### 10.3. Quyết định 3: validate kích thước ở đâu?

Trong `SeatMap.of`, vì đó là nơi duy nhất tạo sơ đồ (giống `SeatCode` validate trong constructor). Lỗi là `InvalidInputException` (dữ liệu người dùng nhập sai), không phải `IllegalArgumentException` (lỗi lập trình), để CLI in thông báo thân thiện.

### 10.4. Test case cần có trong PR

| # | Given | When | Then |
|---|---|---|---|
| 1 | — | `SeatMap.of(10, 20)` | 200 ghế trống |
| 2 | Sơ đồ 3 × 5 | tra `C4` | ghế `C4` |
| 3 | Sơ đồ 3 × 5 | tra `D1`, `A6` | `SeatNotFoundException` có mã ghế |
| 4 | — | `of(26, 99)` / `of(27, 1)` / `of(1, 100)` / `of(0, 5)` | được / lỗi / lỗi / lỗi |
| 5 | `now` = 01/03/2027 20:00 | tạo sự kiện lúc 01/03/2027 19:59 | `InvalidInputException` |
| 6 | Kho rỗng | tìm id bất kỳ | `EventNotFoundException` |
| 7 | Đã lưu Rock Night | tìm theo id | ra đúng Rock Night |

### 10.5. Ghi chú cho PR

```markdown
### Cách làm
- TDD: danh sách test và thứ tự ở cuối PR. Mọi test đều đã đỏ trước khi xanh,
  trừ test 4 góc (xanh ngay, đã kiểm tra bằng cách làm hỏng điều kiện biên).

### Cấu trúc dữ liệu và độ phức tạp
- SeatMap: mảng 2 chiều Seat[rows][cols]; tra ghế O(1); availableCount O(rows × cols).
- Kho sự kiện: HashMap<EventId, Event>; lưu và tìm trung bình O(1).
- Đã cân nhắc: biến đếm ghế trống O(1), hoãn tới khi Event là cửa duy nhất đổi trạng thái ghế.
```

---

## 11. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Viết 10 test rồi mới code | Mất nhịp; nhiều test đỏ cùng lúc không biết bắt đầu từ đâu | Danh sách test trên giấy, **một** test mỗi vòng |
| Không chạy test ở bước red | Không biết test có răng không | Luôn chạy và **đọc** thông báo đỏ |
| Bước green viết cả tính năng | Code thừa không có test buộc nó tồn tại | Code ít nhất để xanh; test sau sẽ đòi thêm |
| Bỏ bước refactor | "Code xấu tạm thời" thành vĩnh viễn | Refactor là một phần của vòng lặp, không phải việc "để sau" |
| Refactor thêm luôn method public mới | Hành vi mới không có test | Hành vi mới = vòng red-green mới |
| Test xanh ngay mà không nghi ngờ | Có thể test không kiểm tra gì | Làm hỏng code tạm thời để thấy đỏ |
| Sửa bug trước khi tái hiện | Có thể sửa nhầm chỗ, bug thật còn nguyên | Test tái hiện, thấy đỏ, rồi mới sửa |
| Test bám chi tiết cài đặt (`grid[2][3]`) | Refactor hợp lệ cũng làm test đỏ | Test qua API công khai |
| Một vòng kéo dài cả giờ | Test quá lớn | Lùi lại, chia nhỏ test |
| TDD cả khi đang khám phá công nghệ mới | Vòng lặp chậm, test bị viết lại liên tục | Spike có giới hạn thời gian, vứt đi, rồi TDD |

---

## 12. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> TDD là gì? Mô tả vòng lặp.</summary>

Viết một test nhỏ cho hành vi tiếp theo, chạy thấy đỏ (đúng lý do), viết code ít nhất để xanh, rồi refactor khi mọi test xanh. Mỗi vòng vài phút. Trước khi bắt đầu, lập danh sách test để biết cần làm gì và chọn test tiếp theo.

</details>

<details>
<summary><b>Q2.</b> Vì sao phải thấy test đỏ trước?</summary>

Để chứng minh test có khả năng phát hiện thiếu sót. Một test chưa từng đỏ có thể không kiểm tra gì (quên assertion, so nhầm biến, chạy nhầm class). Nếu test xanh ngay, tôi tạm làm hỏng code theo đúng kiểu lỗi test nhắm tới để thấy nó đỏ.

</details>

<details>
<summary><b>Q3.</b> "Fake it" và "triangulation" là gì? Không phải gian lận sao?</summary>

Fake it là trả hằng số mong đợi để xanh nhanh, xác nhận test và API đúng. Triangulation là thêm ví dụ thứ hai để hằng số không còn đủ, buộc code tổng quát. Không phải gian lận, vì code giả chỉ sống vài phút và test tiếp theo đã được lên kế hoạch để lật nó. Khi cài đặt hiển nhiên, có thể viết thẳng code thật.

</details>

<details>
<summary><b>Q4.</b> TDD có làm chậm phát triển không?</summary>

Ban đầu có. Nghiên cứu ở Microsoft và IBM (Nagappan và cộng sự, 2008) ghi nhận thời gian phát triển ban đầu tăng khoảng 15–35% nhưng mật độ lỗi trước phát hành giảm 40–90%. Bù lại là ít thời gian debug, dám refactor, và test có sẵn làm tài liệu. Với code khám phá hoặc keo dán mỏng, chi phí có thể không đáng.

</details>

<details>
<summary><b>Q5.</b> Bạn sửa một bug báo từ production thế nào?</summary>

Tái hiện bằng test tự động trước, ở tầng thấp nhất có thể (unit nếu được). Thấy đỏ thì bug có thật và test bắt được nó. Sửa, chạy toàn bộ test, giữ test làm hồi quy. Nếu test xanh ngay thì bug không nằm ở chỗ tôi nghĩ, phải tìm tiếp chứ không sửa mò.

</details>

<details>
<summary><b>Q6.</b> Classic TDD khác London (mockist) TDD thế nào?</summary>

Classic đi từ lõi ra, dùng đồ thật, kiểm tra trạng thái; test bền khi refactor. London đi từ ngoài vào, mock cộng tác viên chưa có, kiểm tra tương tác; giúp thiết kế interface sớm nhưng test gắn với cách cài đặt. Tôi chọn theo bối cảnh: domain dày thì classic, cần phác thảo luồng qua nhiều lớp thì outside-in một bước rồi chuyển sang classic.

</details>

---

## 13. Ôn tập

### 13.1. Tóm tắt (đọc lại sau 1 ngày)

- TDD: red → green → refactor, mỗi vòng vài phút, **một** test mỗi vòng, bắt đầu từ danh sách test trên giấy.
- Đỏ phải đúng lý do: chưa có hành vi. Không biên dịch được thì viết khung rồi chạy lại để thấy assertion thất bại.
- Ba chiến lược: fake it, triangulate, obvious implementation.
- Code chỉ xuất hiện khi test đòi (mảng 2 chiều của `SeatMap` xuất hiện ở vòng 3, không phải vòng 1).
- Refactor khi mọi test xanh, không thêm hành vi mới; chạy test sau mỗi thay đổi.
- Test xanh ngay: làm hỏng code tạm thời để thấy nó đỏ.
- Sửa bug: test tái hiện (đỏ) → sửa (xanh) → giữ làm test hồi quy. Không tái hiện được thì chưa sửa.
- Bằng chứng: ít lỗi hơn, tốn thêm thời gian ban đầu; lợi ích lớn đến từ nhịp bước nhỏ, đều.

### 13.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Ba nhịp của TDD? | Red, Green, Refactor |
| Bước 0 trước test đầu tiên? | Viết danh sách test |
| Fake it là gì? | Trả hằng số để xanh nhanh |
| Triangulation để làm gì? | Thêm ví dụ thứ hai buộc code tổng quát |
| Không biên dịch được có tính là đỏ? | Có, nhưng nên viết khung để thấy assertion đỏ đúng lý do |
| Test xanh ngay thì làm gì? | Tạm làm hỏng code để thấy nó đỏ |
| Refactor có được thêm method public? | Không; hành vi mới cần vòng red-green riêng |
| `"A1-".split("-")` trả gì? | `[A1]`, vì chuỗi rỗng cuối bị bỏ; dùng `split("-", -1)` |
| Bước đầu khi sửa bug? | Viết test tái hiện và thấy nó đỏ |
| Spike là gì? | Code thử có giới hạn thời gian để khám phá, xong thì vứt đi |

### 13.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho bạn bè chưa học lập trình: **"Vì sao viết bài kiểm tra trước khi viết chương trình lại giúp chương trình ít lỗi hơn?"** Nếu bạn dùng được hình ảnh "đóng chốt khi leo núi" và kể được chuyện `ArrayIndexOutOfBoundsException` ở vòng 5, là bạn đã hiểu bài.

### 13.4. Luyện thêm

- Kata "Bowling Game" của Robert C. Martin: kata TDD kinh điển, có nhiều bản hướng dẫn trên mạng; làm bằng Java với JUnit.
- Làm SEAT-05 (sliding window gợi ý ghế liền nhau) theo TDD khi tới Sprint 3, bắt đầu từ danh sách test có các biên trong backlog (N = 1, N = số cột, hàng kín, ghế trống rải rác).

## Đọc thêm

- Kent Beck, *Test-Driven Development: By Example* (Addison-Wesley, 2002): phần I làm từng bước một ví dụ tiền tệ, rất gần với `Money` của TicketHub.
- Kent Beck, "Canon TDD" (bản tin *Tidy First?*, 2023): mô tả ngắn gọn quy trình chuẩn, nhấn mạnh danh sách test.
- Steve Freeman, Nat Pryce, *Growing Object-Oriented Software, Guided by Tests* (Addison-Wesley, 2009): trường phái outside-in.
- Martin Fowler, "TestDrivenDevelopment" (martinfowler.com/bliki/TestDrivenDevelopment.html).
- N. Nagappan, E. M. Maximilien, T. Bhat, L. Williams, "Realizing quality improvement through test driven development: results and experiences of four industrial teams", *Empirical Software Engineering* 13 (2008).
- D. Fucci và cộng sự, "A Dissection of the Test-Driven Development Process: Does It Really Matter to Test-First or to Test-Last?", *IEEE Transactions on Software Engineering* (2017).
