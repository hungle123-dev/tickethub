# G0.01 — Java hiện đại cho project

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (Sprint 1–2) |
| **Thời lượng** | Đọc 90–120 phút (nên chia 2 buổi: mục 1–5 và mục 6–12) · Luyện tập 2 giờ · Áp dụng DOM-05: 1 buổi |
| **Cần biết trước** | Java cơ bản: biến, `if`, vòng lặp, method, class. Chưa vững thì học phần "Getting Started" và "Language Basics" trên dev.java/learn trước |
| **Dùng cho** | Đọc hiểu code DOM-02 (`SeatCode`, `Money`, `Seat`) · **DOM-05** tách domain khỏi CLI (chính) · mọi story SEAT |
| **Roadmap** | GĐ0 — "Chọn 1 ngôn ngữ chính và học sâu" |

## Mục tiêu bài học

Bài này **không** dạy Java từ số 0. Nó dạy những phần Java mà code TicketHub đang dùng, và những chỗ người mới hay hiểu sai. Học xong, bạn **làm được**:

1. **Vẽ** sơ đồ stack/heap cho một đoạn code có tham chiếu, và **dự đoán** đúng kết quả của `==` và `equals`.
2. **Phát biểu** hợp đồng `equals`/`hashCode`, và **giải thích** `HashSet` hỏng thế nào khi vi phạm (có ví dụ chạy thật).
3. **Đọc hiểu từng dòng** của `SeatCode` và `Money`: `record`, compact constructor, `Comparable`, `Comparator`, static factory.
4. **Viết** `sealed interface` + `switch` pattern matching, và để trình biên dịch tự kiểm tra bạn đã xử lý đủ mọi trường hợp.
5. **Đọc và viết** chữ ký generic như `<T extends Comparable<? super T>>`, **chọn** đúng collection, và tránh 6 cái bẫy collection.
6. **Dùng** `Optional` đúng chỗ và tránh các bẫy hay gặp.
7. **Phân biệt** tính năng nào có từ Java 21 (chạy được trên JDK 21) và tính năng nào chỉ có từ Java 22–25.

> **Cách chạy ví dụ trong bài.** Mọi đoạn code có ghi kết quả đều đã chạy thật trên **JDK 21**. Project biên dịch cho Java 25 (`maven.compiler.release=25`), nhưng mọi tính năng ở mục 1–11 đều có từ Java 21 nên chạy được trên cả hai. Mục 12 nói riêng về Java 22–25. Viết ví dụ vào **file nháp ngoài repo**, chạy bằng `java TenFile.java` (không cần Maven). Muốn dùng class thật của TicketHub trong file nháp:
>
> ```bash
> # Chạy ở thư mục gốc repo. /tmp/th là thư mục nháp, đổi tùy máy.
> javac -encoding UTF-8 -d /tmp/th $(find src/main/java/io/tickethub/domain -name "*.java")
> java -cp /tmp/th TenFile.java      # trong TenFile.java: import io.tickethub.domain.*;
> ```

## Bản đồ bài học

```
 1. Bài toán ──► 2. Tham chiếu và bộ nhớ ──► 3. equals/hashCode ──► 4. record
                                                                       │
 8. Collections ◄── 7. Generics ◄── 6. sealed + pattern ◄── 5. enum + switch
       │
       ▼
 9. Optional ──► 10. Lambda, stream ──► 11. Exception ──► 12. Java 22–25
                                                              │
 17. Ôn tập ◄── 16. Phỏng vấn ◄── 15. Sai lầm ◄── 13. Luyện tập ──► 14. Áp dụng DOM-05
```

---

## 1. Bài toán: A1 bị giữ hai lần

### 1.1. Tình huống

Giả sử trước khi có `record`, bạn viết `SeatCode` kiểu "cổ điển" và một đoạn code nhớ các ghế đang được giữ:

```java
final class OldSeatCode {
  private final char row;
  private final int number;

  OldSeatCode(char row, int number) {
    this.row = row;
    this.number = number;
  }

  @Override
  public boolean equals(Object o) {
    return o instanceof OldSeatCode other && row == other.row && number == other.number;
  }
  // Quên viết hashCode()
}

Set<OldSeatCode> heldSeats = new HashSet<>();
heldSeats.add(new OldSeatCode('A', 1));                          // khách u1 giữ A1

boolean taken = heldSeats.contains(new OldSeatCode('A', 1));     // khách u2 hỏi: A1 có ai giữ chưa?
```

Chạy thật trên JDK 21:

```
heldSeats.contains(A1)  → false      ← hệ thống nói "A1 còn trống"
heldSeats.add(A1) lần 2 → size = 2   ← A1 nằm trong tập HAI lần
```

Khách u2 giữ được A1. Rock Night bán trùng ghế. Code có `equals` đúng, test bằng `List` thì chạy đúng (`ArrayList.contains` chỉ dùng `equals`), chỉ hỏng khi bỏ vào `HashSet`. Đây là loại bug rất khó tìm vì **không có exception nào**.

### 1.2. Vì sao hỏng?

Để hiểu, bạn cần ba thứ mà bài này sẽ dạy theo thứ tự:

1. Biến kiểu object chứa gì, `==` so sánh gì (mục 2).
2. `HashSet` dùng `hashCode` và `equals` thế nào, và hai method đó phải tuân theo **hợp đồng** gì (mục 3).
3. Vì sao `record SeatCode(char row, int number)` không bao giờ mắc lỗi này (mục 4).

Sau đó bài đi tiếp qua các tính năng Java hiện đại mà TicketHub dùng: `enum`, `switch`, `sealed`, generics, collections, `Optional`, lambda, exception.

---

## 2. Biến, tham chiếu và bộ nhớ

### 2.1. Ví dụ đời thường: phiếu gửi đồ

Bạn gửi balo ở siêu thị và nhận một **phiếu ghi số tủ 17**. Phiếu không phải là cái balo; nó chỉ cho biết balo nằm ở đâu.

- Photo phiếu thành hai bản, đưa tôi một bản. Giờ có **hai phiếu, một balo**.
- Bạn mở tủ 17, lấy đi chai nước. Tôi cầm phiếu của tôi mở tủ 17, cũng thấy chai nước đã mất.

Trong Java, **biến kiểu object giống tờ phiếu**: nó chứa **tham chiếu** (reference) tới đối tượng, không chứa đối tượng. Còn biến kiểu **nguyên thủy** (primitive: `int`, `long`, `char`, `boolean`, `double`...) chứa **chính giá trị**.

### 2.2. Stack và heap, từng bước

JVM (máy ảo Java) chia bộ nhớ làm nhiều vùng. Hai vùng bạn cần biết:

- **Stack**: mỗi lần gọi method, JVM tạo một **khung** (frame) chứa các biến cục bộ của method đó. Method kết thúc thì khung bị bỏ.
- **Heap**: nơi mọi đối tượng tạo bằng `new` nằm. Đối tượng sống tới khi không còn ai tham chiếu tới nó, rồi bị **garbage collector** (bộ thu gom rác, viết tắt GC) dọn.

Xem đoạn code dùng `Seat` thật:

```java
int count = 3;
Seat a = new Seat(SeatCode.parse("A1"));
Seat b = a;
b.hold();
System.out.println(a.status());
```

**Sau dòng 1** (`int count = 3`):

```
STACK (khung main)          HEAP
┌───────┬──────┐
│ count │  3   │            (trống)
└───────┴──────┘
```

**Sau dòng 2** (`new Seat(...)`): JVM tạo một `SeatCode` và một `Seat` trên heap, rồi ghi **tham chiếu** tới `Seat` vào `a`. Ký hiệu `#1`, `#2` chỉ để minh họa; Java không cho bạn xem địa chỉ thật.

```
STACK                       HEAP
┌───────┬──────┐            ┌──────────────────────┐      ┌──────────────────┐
│ count │  3   │            │ #1 Seat              │      │ #2 SeatCode      │
│ a     │  #1 ─┼──────────► │  code   = #2 ────────┼────► │  row = 'A'       │
└───────┴──────┘            │  status = AVAILABLE  │      │  number = 1      │
                            └──────────────────────┘      └──────────────────┘
```

**Sau dòng 3** (`Seat b = a`): **chỉ chép tờ phiếu**. Không có `Seat` mới nào được tạo.

```
STACK                       HEAP
┌───────┬──────┐            ┌──────────────────────┐
│ count │  3   │            │ #1 Seat              │
│ a     │  #1 ─┼──────────► │  code   = #2         │
│ b     │  #1 ─┼──────────► │  status = AVAILABLE  │
└───────┴──────┘            └──────────────────────┘
```

**Sau dòng 4** (`b.hold()`): đi theo phiếu `b` tới đối tượng `#1`, đổi `status`.

```
│ a     │  #1 ─┼──────────► │ #1 Seat  status = HELD │
│ b     │  #1 ─┼──────────► │                        │
```

**Dòng 5** in ra `HELD`, vì `a` và `b` là hai tờ phiếu của **cùng một** ghế.

> Đây là gốc của cả một họ bug gọi là **aliasing** (hai tên cùng chỉ một đối tượng). [G0.03](03-value-object-entity.md) dành hẳn một phần cho nó.

### 2.3. Java luôn truyền theo giá trị

Câu hỏi phỏng vấn kinh điển: "Java truyền tham số theo giá trị hay theo tham chiếu?" Câu trả lời đúng: **luôn theo giá trị** (pass-by-value). Với biến object, "giá trị" được chép chính là **tờ phiếu**.

```java
static void rename(Seat s) { s = new Seat(SeatCode.parse("B2")); }   // đổi tờ phiếu của riêng method
static void holdIt(Seat s) { s.hold(); }                             // đi theo phiếu, sửa đối tượng
static void inc(int x)     { x++; }                                  // sửa bản sao của số

Seat c = new Seat(SeatCode.parse("A1"));
rename(c);   System.out.println(c);   // A1(AVAILABLE)  ← c không đổi
holdIt(c);   System.out.println(c);   // A1(HELD)       ← đối tượng bị sửa
int n = 5;   inc(n);   System.out.println(n);   // 5
```

Từng bước của `rename(c)`:

```
Trước khi gọi:     c ──► #1 Seat A1
Vào rename:        c ──► #1        s ──► #1          (s là BẢN SAO của phiếu c)
s = new Seat(B2):  c ──► #1        s ──► #9 Seat B2  (chỉ phiếu s đổi)
Ra khỏi rename:    c ──► #1        (khung của rename bị bỏ, #9 thành rác)
```

Nếu Java truyền theo tham chiếu thật (như `ref` của C#), sau `rename` thì `c` sẽ chỉ tới B2. Nó không như vậy.

### 2.4. `==` và `equals`

- `==` với object: **hai tờ phiếu có chỉ cùng một tủ không?** (cùng một đối tượng).
- `equals`: **hai đối tượng có "bằng nhau" theo nghĩa nghiệp vụ không?** Nghĩa đó do class định nghĩa. Nếu class không ghi đè, `equals` của `Object` dùng luôn `==`.

Kết quả chạy thật:

| Code | Kết quả | Vì sao |
|---|---|---|
| `"A1" == "A1"` (hai chuỗi literal) | `true` | Các chuỗi literal giống nhau được JVM gộp vào **string pool** (intern), nên hai literal là một đối tượng |
| `"A1" == new String("A1")` | `false` | `new` luôn tạo đối tượng mới |
| `Integer a = 127, b = 127; a == b` | `true` | `Integer.valueOf` có **cache** sẵn các số từ −128 đến 127 |
| `Integer a = 128, b = 128; a == b` | `false` | Ngoài cache, mỗi lần đóng hộp (autoboxing) tạo đối tượng mới |
| `SeatCode.parse("A1") == SeatCode.parse("a1")` | `false` | `parse` tạo hai đối tượng |
| `SeatCode.parse("A1").equals(SeatCode.parse("a1"))` | `true` | `record` so theo giá trị các trường |

Hai dòng `Integer` là cái bẫy nguy hiểm nhất: test với số nhỏ thì "chạy đúng", lên production với mã đơn hàng 128 thì sai.

**Quy tắc:** so sánh object luôn dùng `equals`. Chỉ dùng `==` cho primitive, cho `enum` (mục 5), hoặc khi bạn **thật sự** muốn hỏi "có phải cùng một đối tượng không".

> ✅ **Tự kiểm tra 2:** đoạn sau in gì?
> ```java
> Seat x = new Seat(SeatCode.parse("A1"));
> Seat y = new Seat(SeatCode.parse("A1"));
> x.hold();
> System.out.println(y.status() + " " + (x == y) + " " + x.equals(y) + " " + x.code().equals(y.code()));
> ```
> <details><summary>Đáp án</summary><code>AVAILABLE false false true</code>. Hai lần <code>new Seat</code> là hai đối tượng nên giữ <code>x</code> không ảnh hưởng <code>y</code>. <code>Seat</code> không ghi đè <code>equals</code> (cố ý, xem G0.03) nên <code>equals</code> chính là <code>==</code>, ra <code>false</code>. Còn hai <code>SeatCode</code> là record nên bằng nhau theo giá trị.</details>

---

## 3. `equals` và `hashCode`: hợp đồng mà `HashSet` tin tưởng

### 3.1. `HashSet` tìm một phần tử thế nào

`HashSet` bên trong là một `HashMap`. `HashMap` là một **mảng các "ngăn"** (bucket). Khi bạn gọi `set.contains(x)`:

```
Bước 1. h = x.hashCode()                    ← một số int "đại diện" cho x
Bước 2. Trộn bit rồi lấy chỉ số ngăn:
        i = (h ^ (h >>> 16)) & (soNgan - 1)  ← soNgan luôn là lũy thừa của 2
Bước 3. Đi qua các phần tử trong ngăn i. Với mỗi phần tử e:
        nếu hash của e bằng hash của x VÀ (e == x HOẶC x.equals(e)) → tìm thấy
Bước 4. Hết ngăn mà không thấy → false
```

Chi tiết về va chạm, resize và cây đỏ–đen trong ngăn nằm ở [G0.07](07-hash-map-set.md). Ở đây chỉ cần nắm: **`hashCode` quyết định tìm ở ngăn nào; `equals` chỉ được gọi với các phần tử trong ngăn đó.**

### 3.2. Mổ xẻ bug ở mục 1

`OldSeatCode` không ghi đè `hashCode`, nên dùng `hashCode` của `Object`: một số gắn với **từng đối tượng** (identity hash), gần như luôn khác nhau giữa hai đối tượng.

```
add(new OldSeatCode('A',1))       → đối tượng #1, identity hash ví dụ 0x1b6d3586 → ngăn 6
contains(new OldSeatCode('A',1))  → đối tượng #2, identity hash ví dụ 0x4554617c → ngăn 12
                                     ngăn 12 rỗng → false
                                     equals() KHÔNG BAO GIỜ được gọi
```

(Số hash và số ngăn ở trên là ví dụ; mỗi lần chạy sẽ khác.) `equals` của bạn đúng, nhưng không ai gọi tới nó. Đó là lý do quy tắc vàng: **ghi đè `equals` thì bắt buộc ghi đè `hashCode`**.

### 3.3. Hợp đồng (contract) đầy đủ

Javadoc của `Object.equals` yêu cầu, với mọi tham chiếu khác `null` `x`, `y`, `z`:

| Tính chất | Phát biểu | Ví dụ vi phạm và hậu quả |
|---|---|---|
| Phản xạ | `x.equals(x)` là `true` | Hiếm gặp. Nếu sai, `list.contains(x)` ngay sau `list.add(x)` trả `false` |
| Đối xứng | `x.equals(y)` ⇔ `y.equals(x)` | `SeatCode.equals` chấp nhận cả `String "A1"`, nhưng `String.equals` không chấp nhận `SeatCode`. Kết quả `contains` phụ thuộc vào ai gọi ai |
| Bắc cầu | `x=y` và `y=z` thì `x=z` | So "gần bằng" (chênh nhau dưới 1.000đ là bằng): 0 = 600, 600 = 1.200, nhưng 0 ≠ 1.200 |
| Nhất quán | Gọi nhiều lần cho cùng kết quả, nếu các trường dùng để so không đổi | `equals` đọc giờ hệ thống hoặc gọi mạng |
| Khác null | `x.equals(null)` là `false`, không ném exception | `equals` gọi `o.getClass()` mà không kiểm tra null |

Và `hashCode`:

1. Trong một lần chạy chương trình, gọi nhiều lần trên cùng đối tượng (không đổi trường) phải ra **cùng một số**.
2. **`x.equals(y)` thì `x.hashCode() == y.hashCode()`.** Đây là điều `OldSeatCode` vi phạm.
3. Chiều ngược lại **không** bắt buộc: hai đối tượng khác nhau có thể trùng hash (va chạm). Va chạm chỉ làm chậm, không làm sai.

### 3.4. Bẫy: sửa đối tượng sau khi đã bỏ vào `HashSet`

Kể cả `equals`/`hashCode` viết đúng, vẫn hỏng nếu **các trường dùng để tính hash bị đổi** sau khi đối tượng đã nằm trong set:

```java
final class MutableCode {
  char row; int number;                       // KHÔNG final, sửa được
  // equals/hashCode viết đúng theo row và number
}

Set<MutableCode> set = new HashSet<>();
MutableCode k = new MutableCode('A', 1);
set.add(k);                     // nằm ở ngăn tính theo hash(A,1)
k.number = 2;                   // hash giờ là hash(A,2), nhưng k vẫn nằm ở ngăn cũ
set.contains(k);                // false  ← chính nó mà không tìm thấy!
set.contains(new MutableCode('A', 2));   // false
set.size();                     // 1      ← nó vẫn ở đó, chỉ là "lạc"
k.number = 1;
set.contains(k);                // true   ← đổi lại thì tìm thấy
```

Kết quả trên là chạy thật. Cách chữa triệt để: **khóa của `HashMap` và phần tử của `HashSet` phải bất biến**. `record` với các trường primitive hoặc bất biến cho bạn điều đó miễn phí.

### 3.5. Bẫy: `BigDecimal` coi `10.5` và `10.50` là khác nhau

Đây là lý do `Money` có hàm `normalize`. Chạy thật:

```java
new BigDecimal("10.5").equals(new BigDecimal("10.50"));     // false: equals so cả SCALE (số chữ số thập phân)
new BigDecimal("10.5").compareTo(new BigDecimal("10.50"));  // 0: compareTo chỉ so giá trị

new HashSet<>(List.of(d105, d1050)).size();   // 2  (HashSet dùng equals/hashCode)
new TreeSet<>(List.of(d105, d1050)).size();   // 1  (TreeSet dùng compareTo)
```

Một class mà `compareTo` trả 0 nhưng `equals` trả `false` được gọi là **"compareTo không nhất quán với equals"**. Javadoc của `Comparable` khuyên tránh điều này, vì `HashSet` và `TreeSet` sẽ cho kết quả khác nhau với cùng dữ liệu.

`Money` giải quyết bằng cách **đưa mọi số tiền về một dạng chuẩn** ngay khi tạo: VND luôn 0 chữ số thập phân, USD luôn 2. Vì vậy `Money.of("10.5", "USD").equals(Money.of("10.50", "USD"))` là `true` (có test `sameValueWithDifferentScaleIsEqual` trong `MoneyTest`). Kỹ thuật "chuẩn hóa khi tạo để `equals` đơn giản" sẽ gặp lại ở [G0.03](03-value-object-entity.md).

### 3.6. Nếu phải tự viết

Với value object, gần như luôn dùng `record` (mục 4). Nếu vì lý do nào đó phải viết tay:

```java
@Override
public boolean equals(Object o) {
  if (this == o) {
    return true;                       // nhanh, và bảo đảm phản xạ
  }
  return o instanceof SeatKey other    // instanceof trả false cho null → bảo đảm "khác null"
      && row == other.row
      && number == other.number;
}

@Override
public int hashCode() {
  return 31 * Character.hashCode(row) + Integer.hashCode(number);   // dùng ĐÚNG các trường của equals
}
```

Hai quy tắc khi viết tay: `hashCode` chỉ dùng **những trường mà `equals` dùng**; và class nên `final` (nếu cho kế thừa, lớp con thêm trường sẽ rất khó giữ được tính đối xứng, xem *Effective Java* mục 10).

> ✅ **Tự kiểm tra 3:** một bạn viết `hashCode() { return 42; }` cho mọi đối tượng. Code có **sai** không? Có **chậm** không?
> <details><summary>Đáp án</summary>Không sai: đối tượng bằng nhau vẫn có hash bằng nhau, nên hợp đồng được giữ. Nhưng rất chậm: mọi phần tử rơi vào cùng một ngăn, <code>contains</code> phải đi qua cả ngăn. Với khóa không <code>Comparable</code>, mỗi lần tra tốn O(n) thay vì O(1) trung bình.</details>

---

## 4. `record`: class chỉ để mang dữ liệu

### 4.1. Trước và sau

Muốn `OldSeatCode` ở mục 1 đúng, bạn phải viết: 2 trường `private final`, constructor, 2 method truy cập, `equals`, `hashCode`, `toString`. Khoảng 40 dòng, và quên một method là có bug. Từ **Java 16** (JEP 395):

```java
public record SeatCode(char row, int number) {}
```

Phần trong ngoặc tròn gọi là **các thành phần** (components) của record.

### 4.2. Trình biên dịch sinh ra những gì?

Đừng tin lời ai, kể cả bài này. Hãy tự xem: biên dịch một record rồi dùng `javap` (công cụ đi kèm JDK, in cấu trúc file `.class`).

```bash
echo 'public record Point(char row, int number) {}' > Point.java
javac Point.java && javap -p Point.class
```

Kết quả chạy thật trên JDK 21:

```
public final class Point extends java.lang.Record {
  private final char row;
  private final int number;
  public Point(char, int);
  public final java.lang.String toString();
  public final int hashCode();
  public final boolean equals(java.lang.Object);
  public char row();
  public int number();
}
```

Đọc từng dòng:

| Dòng | Ý nghĩa |
|---|---|
| `final class ... extends java.lang.Record` | Record **luôn `final`** (không ai kế thừa được) và đã kế thừa `Record`, nên **không `extends` được class nào khác**. Vẫn `implements` interface được |
| `private final char row` | Mỗi thành phần thành một trường `private final` |
| `public Point(char, int)` | **Constructor chính tắc** (canonical constructor) nhận đủ các thành phần, theo đúng thứ tự |
| `row()`, `number()` | Method truy cập (accessor), **không có chữ `get`** |
| `equals`, `hashCode`, `toString` | So sánh, băm, in theo **tất cả** các thành phần |

**Bên trong một tầng nữa:** chạy `javap -c -p Point.class` bạn sẽ thấy thân của `equals`, `hashCode`, `toString` chỉ có một lệnh `invokedynamic` trỏ tới `java.lang.runtime.ObjectMethods.bootstrap`. Nghĩa là JVM **dựng code so sánh lúc chạy**, không phải trình biên dịch viết sẵn từng phép so. Hệ quả thực tế: javadoc của `Record.hashCode` nói rõ thuật toán băm **không được đặc tả và có thể thay đổi**, nên đừng bao giờ lưu giá trị `hashCode` xuống file hay database để so lại sau.

### 4.3. Compact constructor: kiểm tra và chuẩn hóa

Record mà không kiểm tra dữ liệu thì `new SeatCode('@', 0)` vẫn tạo được. TicketHub dùng **compact constructor** (constructor rút gọn):

```java
public record SeatCode(char row, int number) implements Comparable<SeatCode> {

  public SeatCode {                              // không có (char row, int number)
    if (row < FIRST_ROW || row > LAST_ROW) {
      throw new InvalidInputException("Hàng ghế ...");
    }
    if (number < 1 || number > MAX_NUMBER) {
      throw new InvalidInputException("Số ghế ...");
    }
  }                                              // ← tới đây Java tự gán this.row = row; this.number = number;
}
```

Compact constructor chạy **trước** phép gán tự động. Trong thân của nó, `row` và `number` là **tham số**, và bạn được phép gán lại tham số. `Money` dùng đúng điều này để chuẩn hóa:

```java
public Money {
  // ... kiểm tra null, kiểm tra âm
  amount = normalize(amount, currency);   // gán lại THAM SỐ; Java gán giá trị mới này vào trường
}
```

Ba điều trình biên dịch cấm (hai dòng đầu đã thử, đều báo lỗi):

| Viết | Lỗi biên dịch | Vì sao |
|---|---|---|
| `this.x = x;` trong compact constructor | `cannot assign a value to final variable x` | Phép gán trường là việc của Java, chạy sau thân constructor |
| `private int cache;` trong thân record | `field declaration must be static` | Trạng thái của record chỉ gồm các thành phần; trường `static` thì được (như `SeatCode.FORMAT`, `SeatCode.ORDER`) |
| `record A(int x) extends Something` | lỗi cú pháp | Record đã kế thừa `java.lang.Record` |

**Mọi đường tạo record đều đi qua constructor chính tắc**, kể cả `SeatCode.parse` (gọi `new SeatCode(...)` ở dòng cuối). Vì vậy chỉ cần kiểm tra ở một chỗ là không thể tồn tại một `SeatCode` sai. [G0.03](03-value-object-entity.md) gọi ý tưởng này là "make invalid states unrepresentable".

### 4.4. Đọc `SeatCode` từng dòng

| Dòng trong `SeatCode.java` | Ý nghĩa |
|---|---|
| `record SeatCode(char row, int number)` | Value object hai thành phần, bằng nhau theo giá trị |
| `implements Comparable<SeatCode>` | Có **thứ tự tự nhiên**, nên `Collections.sort`, `TreeSet` dùng được |
| `public static final char FIRST_ROW = 'A'` | Hằng số, thuộc về kiểu chứ không thuộc từng đối tượng |
| `private static final Pattern FORMAT = Pattern.compile(...)` | Biên dịch biểu thức chính quy **một lần** khi nạp class, dùng lại mãi |
| `Comparator.comparingInt(SeatCode::row).thenComparingInt(SeatCode::number)` | So theo hàng trước, bằng nhau thì so theo số. `SeatCode::row` là method reference (mục 10) |
| `public SeatCode { ... }` | Compact constructor kiểm tra bất biến |
| `public static SeatCode parse(String text)` | **Static factory**: một cách tạo có tên, nhận chuỗi người dùng gõ, `strip()` bỏ khoảng trắng, `toUpperCase(Locale.ROOT)` đổi hoa |
| `compareTo` trả `ORDER.compare(this, other)` | Thứ tự `A2 < A10 < B1`, khác thứ tự chuỗi `"A10" < "A2"` |
| `toString()` trả `"A1"` | Ghi đè dạng mặc định `SeatCode[row=A, number=1]` để in đẹp trên CLI |

Vì sao dùng `Locale.ROOT` khi đổi chữ hoa? Vì `toUpperCase()` không tham số dùng ngôn ngữ của máy. Với ngôn ngữ Thổ Nhĩ Kỳ, `"i".toUpperCase()` ra `"İ"` (chữ I có chấm), và mã ghế `i1` sẽ bị từ chối trên máy đó. `Locale.ROOT` cho kết quả giống nhau trên mọi máy.

### 4.5. Record chỉ bất biến "nông"

Record bảo đảm **trường** không gán lại được. Nhưng nếu trường là một `List` sửa được, nội dung list vẫn sửa được:

```java
record HoldNaive(String id, List<SeatCode> seats) {}

List<SeatCode> req = new ArrayList<>(List.of(A1, A2));
HoldNaive h = new HoldNaive("h1", req);
req.add(A3);                       // người gọi sửa list của họ...
System.out.println(h.seats());     // [A1, A2, A3]  ← lượt giữ tự nhiên có thêm ghế!
```

Chữa bằng **bản sao phòng thủ** (defensive copy) trong compact constructor: `seats = List.copyOf(seats);`. Chi tiết, kèm sơ đồ bộ nhớ, ở [G0.03](03-value-object-entity.md).

### 4.6. Khi nào **không** dùng record

- Đối tượng **đổi trạng thái** theo thời gian: `Seat` (status đổi từ `AVAILABLE` sang `HELD`...). Record không có trường sửa được.
- Hai đối tượng **cùng dữ liệu vẫn phải coi là khác nhau**: ghế A1 của Rock Night và ghế A1 của Jazz Day. Record luôn so theo giá trị.

Cả hai lý do đều là dấu hiệu của **entity**, xem [G0.03](03-value-object-entity.md).

---

## 5. `enum` và `switch`

### 5.1. `enum` là một class có số đối tượng cố định

```java
public enum SeatStatus { AVAILABLE, HELD, BOOKED }
```

Trình biên dịch biến dòng này thành một class kế thừa `java.lang.Enum`, với đúng **ba đối tượng** được tạo khi nạp class: `SeatStatus.AVAILABLE`, `SeatStatus.HELD`, `SeatStatus.BOOKED`. Không ai tạo thêm được. Hệ quả:

- **So sánh bằng `==` là an toàn và đúng**, vì mỗi giá trị chỉ có một đối tượng. `Seat` dùng `status == AVAILABLE`.
- `SeatStatus.values()` trả mảng mọi giá trị theo thứ tự khai báo: `[AVAILABLE, HELD, BOOKED]`.
- `SeatStatus.valueOf("HELD")` đổi chuỗi thành enum. **Phân biệt hoa thường**: `valueOf("held")` ném `IllegalArgumentException: No enum constant ...held`. Đọc từ người dùng thì chuẩn hóa trước.
- `HELD.ordinal()` là 1 (vị trí khai báo). **Đừng lưu `ordinal` xuống file hay database**: ai đó chèn `BLOCKED` vào giữa là mọi dữ liệu cũ lệch nghĩa. Lưu `name()`.

Enum có thể có trường, constructor, method. Ví dụ thật trong `SeatTransitionTest`:

```java
enum Action {
  HOLD(Seat::hold),
  CONFIRM(Seat::confirm),
  RELEASE(Seat::release),
  CANCEL(Seat::cancel);

  private final Consumer<Seat> operation;          // mỗi hằng số mang theo một hành động

  Action(Consumer<Seat> operation) { this.operation = operation; }

  void applyTo(Seat seat) { operation.accept(seat); }
}
```

Hai collection chuyên cho enum: `EnumSet` (bên trong là một dãy bit) và `EnumMap` (bên trong là một mảng đánh chỉ số theo `ordinal`). Chúng nhanh và gọn hơn `HashSet`/`HashMap` khi khóa là enum. Ví dụ đếm ghế theo trạng thái: `new EnumMap<SeatStatus, Integer>(SeatStatus.class)`.

### 5.2. `switch` cũ: rơi xuống case dưới

```java
String status = "HELD";
switch (status) {
  case "AVAILABLE":
    System.out.println(".");
  case "HELD":
    System.out.println("H");
  case "BOOKED":
    System.out.println("X");
}
```

Chạy thật in ra **hai dòng: `H` rồi `X`**. Thiếu `break`, chương trình "rơi" (fall through) sang case kế tiếp. Repo bật luật Checkstyle `FallThrough` chính vì lỗi này.

### 5.3. `switch` mới: mũi tên và biểu thức (Java 14, JEP 361)

```java
static String symbol(SeatStatus status) {
  return switch (status) {
    case AVAILABLE -> ".";
    case HELD -> "H";
    case BOOKED -> "X";
  };
}
```

Ba điểm khác:

1. `->` không bao giờ rơi xuống case dưới, không cần `break`.
2. `switch` là **biểu thức**: nó trả về một giá trị.
3. **Phải phủ hết**: switch biểu thức trên enum phải có case cho mọi giá trị. Thêm `BLOCKED` vào `SeatStatus` mà quên sửa, trình biên dịch báo lỗi (đã thử trên JDK 21):

```
error: the switch expression does not cover all possible input values
    return switch (s) {
           ^
```

Đây là trình biên dịch làm thay việc "tìm mọi chỗ cần sửa" cho bạn.

**Hai cái bẫy làm mất sự bảo vệ này:**

- **Thêm `default ->`** vào switch biểu thức trên enum. Lúc thêm `BLOCKED`, code vẫn biên dịch, và `BLOCKED` lặng lẽ rơi vào nhánh `default`. Với enum của chính mình, **không viết `default`**.
- **Dùng switch dạng câu lệnh** (statement, không trả giá trị). Với enum, câu lệnh switch không bắt buộc phủ hết, nên thiếu case vẫn biên dịch. Ngoài ra luật Checkstyle `MissingSwitchDefault` trong repo báo lỗi câu lệnh switch thiếu `default` (đã chạy thử Checkstyle 14.5.0, đúng phiên bản trong `pom.xml`: báo lỗi câu lệnh, không báo biểu thức). Nên ưu tiên **switch biểu thức**.

> ✅ **Tự kiểm tra 5:** `SeatStatus.valueOf(" HELD")` (có dấu cách) trả gì?
> <details><summary>Đáp án</summary>Ném <code>IllegalArgumentException</code>. <code>valueOf</code> so chính xác từng ký tự với tên hằng số. Muốn nhận từ người dùng thì <code>strip()</code> và <code>toUpperCase(Locale.ROOT)</code> trước, và bắt lỗi để đổi thành <code>InvalidInputException</code> có thông báo dễ hiểu.</details>

---

## 6. `interface`, `sealed` và pattern matching

### 6.1. Interface là hợp đồng

```java
public interface EventRepository {
  Optional<Event> findById(EventId id);
  void save(Event event);
}
```

Interface nói **làm được gì**, không nói **làm thế nào**. Ở M0, `InMemoryEventRepository` cài bằng `HashMap`; ở M3, một cài đặt khác dùng database. Tầng `application` chỉ biết interface, nên đổi cách lưu không phải sửa use case. Đây là nền của đa hình ([G0.02](02-oop.md)) và dependency inversion ([G3.02](../gd3-thiet-ke/02-dependency-injection.md)). Repo đã chuẩn bị chỗ cho các interface này: package `io.tickethub.application.port`.

### 6.2. Bài toán: một kết quả có nhiều dạng

Lệnh `seat hold` trên CLI có thể kết thúc theo vài cách: giữ được, bị từ chối, lỗi cú pháp. Cách ngây thơ:

```java
final class HoldOutcome {
  boolean ok;
  String holdId;        // chỉ có nghĩa khi ok
  String reason;        // chỉ có nghĩa khi !ok
}
```

Cách này cho phép những trạng thái vô nghĩa: `ok = true` mà `holdId = null`, hay `ok = false` mà cả `holdId` lẫn `reason` đều có giá trị. Mỗi nơi dùng phải tự nhớ trường nào có nghĩa khi nào.

### 6.3. `sealed interface`: danh sách con được khóa (Java 17, JEP 409)

```java
sealed interface HoldResult permits Held, Rejected {}
record Held(String holdId, List<SeatCode> seats) implements HoldResult {}
record Rejected(SeatCode seat, String reason) implements HoldResult {}
```

`sealed ... permits` nghĩa là: **chỉ** `Held` và `Rejected` được cài đặt `HoldResult`. Một class thứ ba `implements HoldResult` sẽ bị từ chối (đã thử):

```
error: class is not allowed to extend sealed class: HoldResult (as it is not listed in its 'permits' clause)
```

Mỗi dạng kết quả chỉ mang **đúng các trường có nghĩa với nó**. Không còn `holdId = null` khi thành công.

Ràng buộc: các class trong `permits` phải nằm cùng **module**; nếu project không dùng module (như TicketHub), chúng phải nằm cùng **package**. Mỗi class con phải tự khai báo là `final` (record thì luôn `final`), `sealed`, hoặc `non-sealed`.

### 6.4. `switch` với pattern (Java 21, JEP 441 và JEP 440)

```java
static String render(HoldResult r) {
  return switch (r) {
    case Held(String id, List<SeatCode> seats) when seats.size() == 1 ->
        "Đã giữ ghế " + seats.get(0) + " (mã " + id + ")";
    case Held(var id, var seats) -> "Đã giữ " + seats.size() + " ghế (mã " + id + ")";
    case Rejected(SeatCode seat, String reason) -> "Không giữ được " + seat + ": " + reason;
  };
}
```

Đọc từng phần:

- `case Held(String id, List<SeatCode> seats)` là **record pattern**: kiểm tra `r` có phải `Held` không, nếu phải thì **tách** (deconstruct) luôn hai thành phần ra hai biến.
- `var` trong pattern: để trình biên dịch tự suy kiểu.
- `when ...` là **guard**: điều kiện thêm.
- **Không có `default`**, vì `HoldResult` là sealed nên trình biên dịch biết chỉ có hai kiểu con. Xóa case `Rejected` đi, bạn nhận lỗi `the switch expression does not cover all possible input values` (đã thử).

Kết quả chạy thật:

```
Đã giữ ghế A1 (mã h-1)
Đã giữ 2 ghế (mã h-2)
Không giữ được A2: đã bán
```

Dạng nhỏ hơn có từ Java 16 (JEP 394) là **pattern cho `instanceof`**, bạn đã thấy trong `equals` ở mục 3.6:

```java
if (o instanceof Held h && h.seats().size() > 1) { ... h.holdId() ... }   // không cần ép kiểu
```

### 6.5. Khi nào dùng sealed + switch, khi nào dùng đa hình?

Đây là câu hỏi thiết kế thật, gặp lại ở [G0.02](02-oop.md):

| | Đa hình (method trong từng class) | Sealed + switch |
|---|---|---|
| Thêm **kiểu mới** (chính sách giá thứ ba) | Dễ: thêm một class, không sửa code cũ | Khó: phải sửa mọi `switch` (nhưng trình biên dịch chỉ ra hết chỗ) |
| Thêm **thao tác mới** (in ra, chuyển JSON, ghi log) | Khó: thêm method vào mọi class | Dễ: viết thêm một `switch` ở nơi cần |
| Hợp với | Hành vi nghiệp vụ có thể mở rộng: `PricingPolicy` (DOM-04) | Dữ liệu có số dạng cố định: kết quả lệnh, sự kiện domain |

Backlog M0 gợi ý dùng sealed + switch cho **kết quả lệnh**. TicketHub hiện báo lỗi nghiệp vụ bằng exception (`DomainException`, mục 11), nên sealed hợp nhất cho **đầu ra** của CLI, không cần thay hết exception bằng kết quả.

> ✅ **Tự kiểm tra 6:** đổi thứ tự hai case `Held` (đưa case không có `when` lên trước) thì sao?
> <details><summary>Đáp án</summary>Lỗi biên dịch <code>this case label is dominated by a preceding case label</code> (đã thử). Case <code>Held(var id, var seats)</code> đã bắt mọi <code>Held</code>, nên case có <code>when</code> đứng sau nó không bao giờ tới được. Java bắt lỗi này thay vì để bạn có một nhánh chết.</details>

---

## 7. Generics: kiểu có tham số

### 7.1. Không có generics thì sao?

Trước Java 5, collection chứa `Object`. Code kiểu đó vẫn viết được hôm nay (gọi là **raw type**):

```java
List codes = new ArrayList();      // raw type: không nói chứa gì
codes.add("A1");
codes.add(42);                     // trình biên dịch không phản đối
List<String> typed = codes;        // chỉ có warning
for (String s : typed) { ... }     // ClassCastException lúc chạy, tại phần tử 42
```

Chạy thật: phần tử đầu xử lý bình thường, tới số `42` thì ném `ClassCastException`. Lỗi lộ ra **xa** chỗ gây lỗi, và chỉ khi chạy tới đó.

Với generics, `List<SeatCode> codes` làm `codes.add("A1")` **không biên dịch được**. Trong TicketHub còn chặt hơn: `pom.xml` bật `-Xlint:all` và `failOnWarning`, nên chỉ cần một raw type là **build đỏ**.

### 7.2. Đọc chữ ký generic

```java
static <T extends Comparable<? super T>> T maxOf(Collection<? extends T> items)
```

Đọc từ trái sang phải:

| Phần | Nghĩa |
|---|---|
| `<T ...>` trước kiểu trả về | Method này có **tham số kiểu** `T`, được suy ra từ đối số lúc gọi |
| `T extends Comparable<...>` | **Ràng buộc** (bound): `T` phải so sánh được, để gọi `compareTo` |
| `Comparable<? super T>` | `T` so sánh được với `T` **hoặc một kiểu cha của `T`**. Cần khi lớp cha cài `Comparable` cho cả họ |
| `Collection<? extends T>` | Nhận collection của `T` **hoặc kiểu con của `T`** |

Quy tắc nhớ **PECS**: *Producer Extends, Consumer Super*. Collection mà bạn **lấy ra** (nó "sản xuất" phần tử cho bạn) thì dùng `? extends T`. Thứ mà bạn **đưa `T` vào** (nó "tiêu thụ" `T`, như `Comparator<? super T>` nhận `T` để so) thì dùng `? super T`. Bạn đã gặp `Comparator<? super T>` trong `MinHeap` ở [G0.09](09-heap.md).

Vì sao cần wildcard? Vì generics **bất biến** (invariant): `List<Integer>` **không phải** là `List<Number>`, dù `Integer` là `Number`. Nếu được, bạn có thể làm thế này:

```java
List<Integer> ints = new ArrayList<>();
List<Number> nums = ints;          // giả sử được phép (thật ra KHÔNG biên dịch)
nums.add(3.14);                    // thêm double vào list Integer!
```

Mảng thì ngược lại, mảng **hiệp biến** (covariant): `Object[] arr = new String[1]` biên dịch được, và `arr[0] = 1` ném `ArrayStoreException` **lúc chạy** (đã thử). Generics chọn bắt lỗi lúc biên dịch.

### 7.3. Bên trong: type erasure

Generics chỉ tồn tại **lúc biên dịch**. Trình biên dịch kiểm tra kiểu, chèn phép ép kiểu cần thiết, rồi **xóa** thông tin kiểu (type erasure). Lúc chạy:

```java
new ArrayList<String>().getClass() == new ArrayList<Integer>().getClass();   // true (đã chạy)
```

Hệ quả bạn sẽ gặp:

- Không viết được `new T[]` hay `new T()`, vì lúc chạy không biết `T` là gì. Đó là lý do `MinHeap<T>` ở [G0.09](09-heap.md) lưu `Object[]` rồi ép kiểu có `@SuppressWarnings("unchecked")`.
- Không viết được `x instanceof List<String>` với kiểu tham số cụ thể; chỉ hỏi được `x instanceof List<?>`.
- Hai method `void f(List<String>)` và `void f(List<Integer>)` không cùng tồn tại được trong một class, vì sau khi xóa kiểu chúng giống hệt nhau.

---

## 8. Collections: chọn đúng "hộp đựng"

### 8.1. Bản đồ

```
Iterable
└── Collection
    ├── List      (có thứ tự, có chỉ số, cho trùng)   ArrayList, LinkedList
    ├── Set       (không trùng)                        HashSet, LinkedHashSet, TreeSet, EnumSet
    └── Queue                                          PriorityQueue
        └── Deque (hai đầu)                            ArrayDeque, LinkedList

Map (không phải Collection)                            HashMap, LinkedHashMap, TreeMap, EnumMap
```

Java 21 thêm **sequenced collections** (JEP 431): các collection có thứ tự rõ ràng (`List`, `Deque`, `LinkedHashSet`, `TreeSet`...) có `getFirst()`, `getLast()`, `reversed()`; các map có thứ tự (`LinkedHashMap`, `TreeMap`) có `firstEntry()`, `lastEntry()`, `reversed()`. Ví dụ (đã chạy) `new ArrayList<>(List.of("A1", "A2", "A3")).reversed()` là `[A3, A2, A1]`.

### 8.2. Bảng chọn

| Cần | Dùng | Thao tác chính | Thứ tự duyệt | Bài |
|---|---|---|---|---|
| Danh sách, truy cập theo vị trí | `ArrayList` | `get(i)` O(1), thêm cuối O(1) khấu hao, chèn giữa O(n), `contains` O(n) | Thứ tự thêm | [G0.05](05-mang-danh-sach.md) |
| Tra theo khóa | `HashMap` | `get`/`put` O(1) trung bình | **Không xác định** | [G0.07](07-hash-map-set.md) |
| Tra theo khóa, giữ thứ tự thêm | `LinkedHashMap` | như `HashMap` | Thứ tự thêm | [G0.07](07-hash-map-set.md) |
| Tập không trùng | `HashSet` | `add`/`contains` O(1) trung bình | Không xác định | [G0.07](07-hash-map-set.md) |
| Khóa luôn sắp xếp, tìm "gần nhất" | `TreeMap`/`TreeSet` | O(log n), có `floor`, `ceiling` | Theo `compareTo` | [G0.08](08-cay-bst.md) |
| Stack, queue | `ArrayDeque` | `push`/`pop`/`offer`/`poll` O(1) khấu hao | Thứ tự thêm | [G0.06](06-stack-queue.md) |
| Luôn lấy nhỏ nhất | `PriorityQueue` | `offer`/`poll` O(log n), `peek` O(1) | Không theo thứ tự | [G0.09](09-heap.md) |
| Khóa là enum | `EnumMap`/`EnumSet` | O(1), rất gọn | Theo thứ tự khai báo enum | mục 5 |

Ví dụ chạy thật: thêm lần lượt `C3, A10, B1, A2` vào ba loại map, rồi in `keySet()`:

```
HashMap       [C3, A10, A2, B1]     ← phụ thuộc hash, đổi JDK hoặc đổi dữ liệu có thể khác
LinkedHashMap [C3, A10, B1, A2]     ← đúng thứ tự thêm
TreeMap       [A10, A2, B1, C3]     ← thứ tự CHUỖI (khóa là String), không phải thứ tự ghế
```

Dòng `TreeMap` nhắc lại bài học ở mục 4.4: khóa là `String` thì `"A10" < "A2"`. Dùng `SeatCode` làm khóa thì thứ tự mới đúng là `A2 < A10`.

### 8.3. Sáu cái bẫy (đều đã chạy thử)

**Bẫy 1: `List.of` không sửa được và không nhận `null`.** `List.of("A1").add("A2")` ném `UnsupportedOperationException`. `List.of("A1", null)` ném `NullPointerException`.

**Bẫy 2: `Collections.unmodifiableList` chỉ là "cửa kính", không phải bản sao.**

```java
List<String> backing = new ArrayList<>(List.of("A1"));
List<String> view = Collections.unmodifiableList(backing);
List<String> copy = List.copyOf(backing);
backing.add("A2");
// view = [A1, A2]   ← qua cửa kính vẫn thấy thay đổi bên trong
// copy = [A1]       ← bản sao độc lập
```

Trả dữ liệu nội bộ ra ngoài thì dùng `List.copyOf` nếu muốn "chụp ảnh" lúc đó.

**Bẫy 3: `Arrays.asList` cỡ cố định.** `set(0, "B1")` được (và ghi xuyên vào mảng gốc), nhưng `add` ném `UnsupportedOperationException`.

**Bẫy 4: xóa phần tử trong vòng for-each.** Có hai kết cục, cái sau còn tệ hơn:

```java
List<String> seats = new ArrayList<>(List.of("A1", "A2", "A3"));
for (String s : seats) { if (s.equals("A1")) seats.remove(s); }
// → ConcurrentModificationException ở vòng lặp kế tiếp

List<String> s2 = new ArrayList<>(List.of("A1", "A2", "A3"));
for (String s : s2) { System.out.println("xét " + s); if (s.equals("A2")) s2.remove(s); }
// in "xét A1", "xét A2" rồi DỪNG, không lỗi. A3 KHÔNG BAO GIỜ được xét.
```

Vì sao? Iterator của `ArrayList` giữ một con trỏ `cursor` (vị trí sẽ đọc tiếp) và đếm số lần list bị sửa (`modCount`). `next()` mới kiểm tra số lần sửa; `hasNext()` chỉ kiểm tra `cursor != size`.

```
Trường hợp xóa A1:  sau next() đọc A1 → cursor = 1. Xóa → size = 2.
                    hasNext(): 1 != 2 → true. next() thấy list đã bị sửa → CME.
Trường hợp xóa A2:  sau next() đọc A2 → cursor = 2. Xóa → size = 2.
                    hasNext(): 2 != 2 → false. Vòng lặp kết thúc êm, bỏ sót A3.
```

Cách đúng: `seats.removeIf(s -> s.equals("A2"))`, hoặc dùng `Iterator.remove()`.

**Bẫy 5: dựa vào thứ tự của `HashMap`/`HashSet`.** Test in sơ đồ ghế "đúng thứ tự" trên máy bạn có thể sai khi dữ liệu đổi. Cần thứ tự thì chọn `LinkedHashMap` hoặc `TreeMap` một cách có chủ ý.

**Bẫy 6: `stream().toList()` không sửa được.** `Stream.toList()` (Java 16) trả list không sửa được; `add` ném `UnsupportedOperationException`. `Collectors.toList()` thì javadoc **không hứa** gì về khả năng sửa. Cần list sửa được thì nói rõ: `new ArrayList<>(stream.toList())`.

Và bẫy thứ bảy bạn đã gặp ở mục 3.4: **sửa khóa sau khi đã bỏ vào `HashMap`/`HashSet`**.

---

## 9. `Optional`: "có thể không có"

### 9.1. Vấn đề

```java
Event findById(EventId id) { return events.get(id); }     // trả null nếu không có

Event e = repo.findById(id);
System.out.println(e.name());   // NullPointerException, cách xa chỗ gây ra
```

Chữ ký `Event findById(...)` không nói gì về khả năng "không có". Người gọi phải đọc code hoặc javadoc mới biết.

`Optional<Event>` đưa khả năng đó **vào kiểu trả về**. Người gọi không lấy được `Event` ra mà không quyết định trường hợp rỗng:

```java
Event event = repo.findById(id).orElseThrow(() -> new EventNotFoundException(id));
String name = repo.findById(id).map(Event::name).orElse("(không rõ)");
```

Javadoc của `Optional` nói nó được thiết kế **chủ yếu làm kiểu trả về của method**, ở chỗ cần diễn đạt "không có kết quả" và trả `null` dễ gây lỗi. Ngoài chỗ đó, dùng nó thường hại nhiều hơn lợi.

### 9.2. Các bẫy

Các bẫy chạy được đều đã chạy thử.

| Bẫy | Chuyện gì xảy ra | Cách đúng |
|---|---|---|
| `opt.get()` khi rỗng | `NoSuchElementException: No value present`, chẳng khác gì NPE | `orElseThrow(() -> new XxxNotFoundException(...))` với lỗi có nghĩa |
| `Optional.of(x)` với `x` có thể null | `NullPointerException` ngay lúc tạo | `Optional.ofNullable(x)` |
| `opt.orElse(taoMacDinh())` | `taoMacDinh()` **luôn chạy**, kể cả khi có giá trị (đã thử: hàm in log dù `Optional` có giá trị) | `orElseGet(() -> taoMacDinh())`: chỉ chạy khi rỗng |
| Method khai báo trả `Optional` lại `return null` | Người gọi tin tưởng, gọi `.map(...)`, nhận NPE | Không bao giờ trả `null` cho kiểu `Optional`; trả `Optional.empty()` |
| `Optional` làm **trường** của class | `Optional` không `Serializable`, tốn thêm một đối tượng, và trường đó vẫn có thể bị gán `null` | Để trường có thể null bên trong, getter trả `Optional.ofNullable(field)` |
| `Optional` làm **tham số** | Người gọi phải gói, và vẫn truyền được `null` cho chính tham số Optional | Hai method (overload), hoặc tham số có thể null có ghi chú rõ |
| `Optional<List<Seat>>` | Hai cách nói "không có gì": rỗng và list rỗng | Trả `List.of()` |
| `if (opt.isPresent()) { x = opt.get(); }` | Không sai, nhưng mất lợi ích, dễ quên `isPresent` ở chỗ khác | `map`, `orElseThrow`, `ifPresentOrElse` |
| So sánh `Optional` bằng `==` | `Optional` là **value-based class**: javadoc cấm dựa vào `==` | `equals` |

Lưu ý về dòng cuối: `Optional.empty() == Optional.empty()` hiện trả `true` (đã chạy) vì JDK dùng chung một đối tượng rỗng. Đó là chi tiết cài đặt, không phải lời hứa.

---

## 10. Lambda, method reference, stream

### 10.1. Lambda là gì

Một **functional interface** là interface có đúng **một** method trừu tượng. Lambda là cách viết gọn một đối tượng cài interface đó:

| Interface | Method | Ví dụ trong TicketHub |
|---|---|---|
| `Consumer<T>` | `void accept(T)` | `Action` trong `SeatTransitionTest` giữ `Consumer<Seat>` |
| `Function<T, R>` | `R apply(T)` | `Seat::code` biến `Seat` thành `SeatCode` |
| `Predicate<T>` | `boolean test(T)` | `Seat::isAvailable` |
| `Supplier<T>` | `T get()` | `() -> new EventNotFoundException(id)` trong `orElseThrow` |
| `Comparator<T>` | `int compare(T, T)` | `SeatCode.ORDER` |

**Method reference** là lambda viết gọn hơn nữa khi lambda chỉ gọi một method: `Seat::isAvailable` tương đương `seat -> seat.isAvailable()`; `Seat::hold` tương đương `seat -> seat.hold()`.

Lambda chỉ được dùng biến cục bộ bên ngoài nếu biến đó **effectively final** (không bị gán lại sau khi khởi tạo). Lý do: lambda chép giá trị biến vào lúc tạo; nếu biến được đổi sau đó, người đọc sẽ không biết lambda thấy giá trị nào.

### 10.2. `Comparator` ghép được

```java
Comparator<SeatCode> order =
    Comparator.comparingInt(SeatCode::row)          // so theo hàng
              .thenComparingInt(SeatCode::number);  // bằng nhau thì so theo số
```

Không bao giờ viết comparator bằng phép trừ `(a, b) -> a - b`: tràn số với giá trị lớn. Ví dụ chạy được nằm ở bẫy 5 của [G0.09](09-heap.md).

### 10.3. Stream: một đường ống xử lý

```java
List<SeatCode> held = seats.stream()
    .filter(s -> s.status() == SeatStatus.HELD)   // giữ ghế đang HELD
    .map(Seat::code)                               // Seat → SeatCode
    .sorted()                                      // theo compareTo của SeatCode
    .toList();                                     // gom lại, list không sửa được
```

Bên trong: `filter`, `map`, `sorted` là thao tác **trung gian**, chúng chỉ **mô tả** đường ống và **chưa chạy gì**. Chỉ khi gặp thao tác **kết thúc** (`toList`, `count`, `forEach`...) đường ống mới chạy, các phần tử chảy qua từng bước. Vì vậy một stream chỉ dùng được một lần.

Stream hợp với biến đổi dữ liệu kiểu "lọc, đổi, gom". Với thuật toán có trạng thái (sliding window ở SEAT-05, heap ở SEAT-03), vòng `for` thường dễ đọc và dễ debug hơn. Đừng sửa collection nguồn từ bên trong stream.

---

## 11. Exception: checked, unchecked, và cây lỗi của TicketHub

### 11.1. Cây kế thừa

```
Throwable
├── Error                        lỗi của JVM (OutOfMemoryError...). Không bắt.
└── Exception                    CHECKED: bắt buộc khai báo throws hoặc bắt
    ├── IOException ...
    └── RuntimeException         UNCHECKED: không bắt buộc
        ├── NullPointerException, IllegalArgumentException, ...
        └── DomainException  (abstract, của TicketHub)
            ├── InvalidInputException
            ├── InvalidSeatTransitionException
            └── SeatNotAvailableException
```

| | Checked | Unchecked |
|---|---|---|
| Trình biên dịch bắt buộc xử lý | Có | Không |
| Dùng cho | Lỗi môi trường mà người gọi có thể làm gì đó (file không tồn tại) | Lỗi lập trình (null, sai trạng thái nội bộ) và, trong TicketHub, lỗi nghiệp vụ |
| Ví dụ | `IOException` khi đọc file JSON (DOC-03) | `SeatNotAvailableException` |

TicketHub chọn **unchecked** cho lỗi nghiệp vụ để chữ ký method gọn, và có một gốc chung `DomainException` để tầng CLI chỉ cần `catch (DomainException e)` rồi in `e.getMessage()` cho người dùng.

### 11.2. Hai loại lỗi trong cùng một code base

Để ý code thật dùng **cả hai** cách báo lỗi, và có lý do:

- `new Seat(null)` ném `InvalidInputException`: mã ghế có thể đến từ dữ liệu người dùng, nên đây là lỗi nghiệp vụ, cần thông báo thân thiện.
- `Money.plus(null)` ném `NullPointerException` (qua `Objects.requireNonNull(other, "other")`): không người dùng nào gõ ra được tình huống này. Nó chỉ xảy ra khi **lập trình viên** gọi sai, nên báo lỗi lập trình.

### 11.3. Hai dòng lạ trong exception của TicketHub

```java
public final class SeatNotAvailableException extends DomainException {
  private static final long serialVersionUID = 1L;
  private final transient SeatCode seat;
  ...
}
```

- `Throwable` cài `Serializable` (có thể chuyển thành dãy byte để gửi qua mạng hoặc lưu file). Mọi class serialize được nên khai báo `serialVersionUID`, là "số phiên bản" để kiểm tra hai bên dùng cùng định nghĩa class.
- `SeatCode` **không** `Serializable`. Một trường không serialize được trong class serialize được sẽ sinh cảnh báo. Đã thử với `javac -Xlint:serial`:

```
warning: [serial] non-transient instance field of a serializable class declared with a non-serializable type
```

Mà `pom.xml` bật `-Xlint:all` cùng `failOnWarning`, nên cảnh báo này làm **build thất bại**. `transient` báo "bỏ qua trường này khi serialize". Đánh đổi: nếu exception từng bị serialize rồi đọc lại, `seat()` sẽ trả `null`. Ở M0 không ai serialize exception, nên đánh đổi này chấp nhận được.

### 11.4. Quy tắc dùng exception

- Bắt **đúng loại** bạn xử lý được. `catch (Exception e) {}` để trống là nuốt lỗi.
- Ném lại thì **giữ nguyên nhân**: `throw new XxxException("...", e)`. (`DomainException` hiện chỉ có constructor nhận message; khi cần bọc nguyên nhân, thêm một constructor nhận `cause`.)
- Thông điệp lỗi nói **cái gì sai và vì sao**: `"Số ghế 100 không hợp lệ, phải từ 1 đến 99"` tốt hơn `"Invalid"`.
- Lỗi không làm đổi trạng thái: `SeatTransitionTest` kiểm tra rằng sau mỗi lần chuyển trạng thái thất bại, ghế vẫn giữ trạng thái cũ.

---

## 12. Java 22–25: những gì JDK 21 chưa chạy được

Project nhắm **Java 25 LTS** (`pom.xml`: `maven.compiler.release=25`, enforcer yêu cầu JDK ≥ 25). Một số tính năng mới được chốt sau Java 21. Các ví dụ dưới đây **chưa được chạy** khi viết bài (máy viết bài dùng JDK 21); hãy tự chạy khi đã có JDK 25.

| Tính năng | JEP, phiên bản chính thức | Dùng thế nào trong TicketHub |
|---|---|---|
| Biến và pattern không tên `_` | JEP 456, **Java 22** | Bỏ qua thành phần không cần: `case Held(var id, _) -> ...` |
| Stream gatherers | JEP 485, **Java 24** | Thao tác trung gian tự viết, ví dụ cửa sổ trượt trên stream. M0 chưa cần |
| Module import | JEP 511, **Java 25** | `import module java.base;`. Tiện cho file nháp, không dùng trong code chính |
| Compact source file và `main` không cần class | JEP 512, **Java 25** | File nháp ngắn hơn: `void main() { IO.println("Hi"); }` |
| Flexible constructor body | JEP 513, **Java 25** | Viết lệnh **trước** `super(...)`, miễn không đụng tới `this` |
| Primitive trong pattern | JEP 507 | **Vẫn là preview ở Java 25**, đừng dùng trong code chính |

Về `_`: Java 21 có nó dưới dạng **preview** (JEP 443). Đã thử: chạy thẳng thì JDK 21 báo `unnamed variables are a preview feature and are disabled by default`; thêm `--enable-preview --source 21` thì chạy được. Code chính của repo không bật preview.

Ví dụ flexible constructor body, áp dụng được cho exception của TicketHub (chưa chạy, cần JDK 25):

```java
public InvalidSeatTransitionException(SeatCode seat, SeatStatus from, SeatStatus to) {
  Objects.requireNonNull(seat, "seat");          // Java 25: được phép đứng trước super(...)
  super("Ghế %s không thể chuyển từ %s sang %s".formatted(seat, from, to));
  this.seat = seat;
  this.from = from;
  this.to = to;
}
```

Trước Java 25, `super(...)` bắt buộc là **lệnh đầu tiên**, nên muốn kiểm tra tham số trước đó phải nhét vào một static method gọi bên trong đối số của `super`.

---

## 13. Luyện tập

Viết vào file nháp ngoài repo. Bài 1 và bài 6 cần class thật của TicketHub (xem cách biên dịch ở đầu bài). Mắc quá 20 phút thì mở gợi ý, vẫn kẹt mới mở lời giải. Mở lời giải rồi thì xóa code, đợi 10 phút, viết lại.

| Bài | Việc | Ôn mục | Tự kiểm tra bằng |
|---|---|---|---|
| 1 | Dự đoán kết quả 6 dòng in, **rồi mới chạy** | 2, 3 | So với lời giải |
| 2 | Viết `SeatKey` bằng class thường với `equals`/`hashCode` đúng | 3 | `add` A1 hai lần → `add` lần hai trả `false`, `size()` là 1; `contains(new SeatKey('A', 1))` là `true` |
| 3 | `symbol(SeatStatus)` bằng switch biểu thức; thêm `BLOCKED` vào một bản sao enum trong file nháp | 5 | Lỗi biên dịch "does not cover all possible input values" |
| 4 | `sealed interface CommandResult` với `Success(String message)`, `Failure(String error, int exitCode)`, `Help(List<String> commands)`; viết `render` | 6 | Bảng bên dưới |
| 5 | `static <T extends Comparable<? super T>> T maxOf(Collection<? extends T>)` | 7 | `maxOf([A2, A10, B1])` (các `SeatCode`) → `B1`; `maxOf(Set.of(3, 9, 4))` → `9`; collection rỗng → `IllegalArgumentException` |
| 6 | Sửa hàm "lấy các ghế không bị giữ" bị lỗi (code bên dưới) | 8 | 4 ghế A1–A4, giữ A2 và A3 → `[A1(AVAILABLE), A4(AVAILABLE)]`, list gốc vẫn 4 phần tử |
| 7 | `findEvent(String id)` trả `Optional<Event>`; `describe(id)` trả tên hoặc `"Không có sự kiện <id>"`, không gọi `get()` | 9 | `describe("e1")` → `Rock Night`; `describe("e9")` → `Không có sự kiện e9` |

**Bài 1.** Không chạy, viết ra giấy kết quả từng dòng:

```java
Seat a = new Seat(SeatCode.parse("A1"));
Seat b = a;
b.hold();
System.out.println(a.status());                                                // (1)
Integer i1 = 127, i2 = 127, i3 = 128, i4 = 128;
System.out.println((i1 == i2) + " " + (i3 == i4));                             // (2)
System.out.println(SeatCode.parse("A1") == SeatCode.parse("a1"));              // (3)
System.out.println(new BigDecimal("10.5").equals(new BigDecimal("10.50")));    // (4)
System.out.println(Money.of("10.5", "USD").equals(Money.of("10.50", "USD")));  // (5)
System.out.println(0.1 + 0.2);                                                 // (6)
```

**Bài 4.** `render` phải cho:

| Đầu vào | Kết quả |
|---|---|
| `new Success("Đã giữ A1")` | `OK: Đã giữ A1` |
| `new Failure("thiếu mã ghế", 2)` | `Sai cú pháp: thiếu mã ghế` (exitCode 2 là lỗi cú pháp) |
| `new Failure("ghế A1 đã bán", 1)` | `Lỗi (1): ghế A1 đã bán` |
| `new Help(List.of("event", "seat", "booking"))` | `Lệnh: event, seat, booking` |

**Bài 6.** Code lỗi cần sửa:

```java
static List<Seat> withoutHeld(List<Seat> seats) {
  for (Seat s : seats) {
    if (s.status() == SeatStatus.HELD) {
      seats.remove(s);
    }
  }
  return seats;
}
```

Ngoài lỗi vòng lặp, hàm này còn một vấn đề thiết kế. Tìm cả hai.

<details>
<summary>💡 Gợi ý</summary>

- **Bài 1:** (2) nhớ cache của `Integer`. (4) và (5) xem mục 3.5.
- **Bài 2:** `hashCode` dùng đúng hai trường của `equals`. Thử `31 * Character.hashCode(row) + Integer.hashCode(number)`.
- **Bài 4:** case có `when` phải đứng trước case `Failure` không có `when`. Nhớ `List.copyOf` trong compact constructor của `Help`.
- **Bài 5:** dùng `Iterator` để lấy phần tử đầu làm "ứng viên", rồi so với phần còn lại.
- **Bài 6:** vấn đề thiết kế nằm ở chỗ hàm **sửa list của người gọi**.

</details>

<details>
<summary>🔑 Lời giải bài 1</summary>

```
(1) HELD                   a và b cùng một đối tượng
(2) true false             Integer cache −128..127
(3) false                  hai lần parse là hai đối tượng
(4) false                  BigDecimal.equals so cả scale
(5) true                   Money chuẩn hóa scale theo đơn vị tiền
(6) 0.30000000000000004    double là số nhị phân, 0.1 không biểu diễn chính xác được
```

Dòng (6) là lý do `Money` dùng `BigDecimal`.

</details>

<details>
<summary>🔑 Lời giải bài 2–7 (đã chạy, kết quả khớp bảng)</summary>

```java
// Bài 2
static final class SeatKey {
  private final char row;
  private final int number;

  SeatKey(char row, int number) {
    this.row = row;
    this.number = number;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    return o instanceof SeatKey other && row == other.row && number == other.number;
  }

  @Override
  public int hashCode() {
    return 31 * Character.hashCode(row) + Integer.hashCode(number);
  }
}
// Viết xong, so với: record SeatKey(char row, int number) {}  ← một dòng làm đúng mọi thứ trên.

// Bài 3
static String symbol(SeatStatus status) {
  return switch (status) {
    case AVAILABLE -> ".";
    case HELD -> "H";
    case BOOKED -> "X";
  };
}

// Bài 4
sealed interface CommandResult permits Success, Failure, Help {}

record Success(String message) implements CommandResult {}

record Failure(String error, int exitCode) implements CommandResult {}

record Help(List<String> commands) implements CommandResult {
  Help {
    commands = List.copyOf(commands);
  }
}

static String render(CommandResult result) {
  return switch (result) {
    case Success(String message) -> "OK: " + message;
    case Failure(String error, int code) when code == 2 -> "Sai cú pháp: " + error;
    case Failure(String error, int code) -> "Lỗi (" + code + "): " + error;
    case Help(List<String> commands) -> "Lệnh: " + String.join(", ", commands);
  };
}

// Bài 5
static <T extends Comparable<? super T>> T maxOf(Collection<? extends T> items) {
  if (items.isEmpty()) {
    throw new IllegalArgumentException("Danh sách rỗng");
  }
  Iterator<? extends T> it = items.iterator();
  T best = it.next();
  while (it.hasNext()) {
    T next = it.next();
    if (next.compareTo(best) > 0) {
      best = next;
    }
  }
  return best;
}

// Bài 6
static List<Seat> withoutHeld(List<Seat> seats) {
  List<Seat> copy = new ArrayList<>(seats);              // không sửa list của người gọi
  copy.removeIf(s -> s.status() == SeatStatus.HELD);     // không lỗi khi xóa trong lúc duyệt
  return copy;
}

// Bài 7
record Event(String id, String name) {}

static final Map<String, Event> EVENTS = new HashMap<>(Map.of("e1", new Event("e1", "Rock Night")));

static Optional<Event> findEvent(String id) {
  return Optional.ofNullable(EVENTS.get(id));
}

static String describe(String id) {
  return findEvent(id).map(Event::name).orElseGet(() -> "Không có sự kiện " + id);
}
```

**Giải thích bài 6:** bản gốc có hai lỗi.

(1) Xóa trong for-each. Đã chạy bản gốc với ba bộ dữ liệu (4 ghế A1–A4):

| Ghế đang giữ | Kết quả bản gốc | Vì sao |
|---|---|---|
| A2, A3 | `ConcurrentModificationException` | Đọc A2 (cursor = 2), xóa A2 (size = 3). `hasNext()`: `2 != 3` → `true`; `next()` phát hiện list bị sửa |
| A3 | `[A1, A2, A4]`, **trông như đúng** | A3 là phần tử áp chót: xóa xong cursor = 3 = size, vòng lặp dừng. A4 không bị xét, nhưng A4 không giữ nên kết quả vẫn đúng |
| A3, A4 | `[A1, A2, A4(HELD)]`, **sai mà không báo lỗi** | Như trên, vòng lặp dừng trước khi xét A4, nên A4 đang giữ vẫn còn |

Dòng giữa là lý do bug này sống sót qua test: một test với "chỉ A3 đang giữ" sẽ xanh.

(2) Hàm có nghĩa "lấy danh sách" nhưng lại **xóa trong list của người gọi**, nên ai đang dùng list đó (ví dụ sơ đồ ghế) cũng mất ghế. Một hàm "hỏi" không nên "sửa".

**Giải thích bài 7:** dùng `orElseGet` chứ không `orElse`, vì chuỗi mặc định chỉ cần tạo khi không tìm thấy.

</details>

### 13.1. Làm xong thì tự hỏi lại

1. Vì sao `Seat` không cần viết `hashCode` mà vẫn bỏ vào `HashSet` an toàn?
2. `record Hold(String id, List<SeatCode> seats)` có bất biến không? Sửa thế nào?
3. Nếu `SeatCode.ORDER` so theo `number` trước rồi mới tới `row`, thứ tự `[B1, A10, A2]` sau khi sắp là gì?

<details>
<summary>Đáp án</summary>

1. `Seat` không ghi đè `equals` lẫn `hashCode`, nên dùng cặp mặc định của `Object` (theo danh tính). Cặp mặc định luôn nhất quán với nhau. Hợp đồng chỉ bị phá khi ghi đè **một trong hai**. Và vì hash theo danh tính không phụ thuộc `status`, đổi trạng thái ghế không làm nó "lạc" trong set.
2. Không, chỉ bất biến nông: list bên trong vẫn sửa được từ bên ngoài. Thêm compact constructor `Hold { seats = List.copyOf(seats); }`.
3. `[B1, A2, A10]`: so số trước (1 < 2 < 10). Kết quả này sai với nghiệp vụ "đi hết hàng A rồi tới hàng B".

</details>

---

## 14. Áp dụng vào TicketHub: DOM-05

### 14.1. Nhắc lại story

[DOM-05](../../TicketHub-M0-Backlog.md#dom-05--tách-domain-khỏi-cli--p0--3-sp): chia code ít nhất 3 tầng `domain` (không import gì từ CLI hay I/O), `application` (use case), `cli` (đọc lệnh, in kết quả); test được mọi use case mà không chạy CLI; ghi lý do vào ADR-0002.

Phần kiến trúc (vì sao chia tầng, quy tắc phụ thuộc) nằm ở [G3.07](../gd3-thiet-ke/07-kien-truc-phan-tang.md) và [G3.02](../gd3-thiet-ke/02-dependency-injection.md). Ở đây chỉ bàn **dùng tính năng Java nào cho từng chỗ**, mỗi quyết định có lý do và phương án thay thế. Bạn tự code; lời giải tham khảo ở cuối.

### 14.2. Quyết định 1: port là `interface`

`EventRepository` đặt trong `io.tickethub.application.port`, cài đặt `InMemoryEventRepository` đặt trong `io.tickethub.infrastructure`. Use case nhận `EventRepository` qua constructor.

- **Phương án khác:** use case dùng thẳng `HashMap<EventId, Event>`. Nhanh hơn để viết, nhưng M3 đổi sang database thì phải sửa mọi use case, và test không thay được cách lưu.
- **Chọn interface** vì đổi cách lưu không đụng tới use case, và test có thể đưa vào một repository giả.

### 14.3. Quyết định 2: `findById` trả `Optional<Event>`

| Phương án | Ưu | Nhược |
|---|---|---|
| Trả `Event`, `null` nếu không có | Ngắn | Người gọi dễ quên kiểm tra (mục 9.1) |
| Ném `EventNotFoundException` ngay trong repository | Người gọi khỏi lo | Repository quyết định thay use case; có use case chỉ muốn hỏi "có tồn tại không" |
| **Trả `Optional<Event>`** | Kiểu nói rõ "có thể không có"; use case tự chọn `orElseThrow` | Thêm một lớp gói |

`EventNotFoundException` đã có trong [glossary](../../glossary.md) mục 4. Nó nên kế thừa `DomainException` để CLI bắt chung.

### 14.4. Quyết định 3: `EventId` là `record`, và là khóa của `HashMap`

Khóa `HashMap` phải có `equals`/`hashCode` theo giá trị và **bất biến** (mục 3.4). `record EventId(String value)` cho cả hai. Thêm compact constructor từ chối `null` và chuỗi rỗng. Vì sao không dùng `String`? Xem [G0.03](03-value-object-entity.md) (ID có kiểu riêng).

### 14.5. Quyết định 4: đầu vào và đầu ra của use case

- **Đầu vào:** một `record` lệnh, ví dụ `HoldSeatsCommand(EventId eventId, CustomerId customer, Set<SeatCode> seats)`, có `Set.copyOf(seats)` trong compact constructor để không bị người gọi sửa sau (mục 4.5).
- **Đầu ra khi thành công:** record hoặc chính đối tượng domain (`Hold`).
- **Lỗi nghiệp vụ:** giữ cách code đang làm, **ném `DomainException`**. Phương án thay thế là trả `sealed interface Result permits Ok, Err`. Cách đó buộc người gọi xử lý lỗi qua kiểu, nhưng sẽ là cách làm thứ hai song song với exception đang có ở `Seat` và `Money`. Hai cách cho cùng một việc làm code khó đoán. Nếu muốn đổi, đó là quyết định cho một ADR riêng.
- **Hiển thị ở CLI:** chỗ hợp với `sealed` + `switch` là định dạng đầu ra (mục 6), không bắt buộc ở M0.

### 14.6. Quyết định 5: thời gian là tham số

Use case nhận `java.time.Clock` qua constructor, gọi `clock.instant()` rồi truyền `Instant now` xuống domain ([class diagram](../../architecture/class-diagram-m0.md) mục 3.4). `TicketHubApp` (composition root) tạo `Clock.systemDefaultZone()`; test tạo `Clock.fixed(Instant.parse("2027-03-01T13:00:00Z"), ZoneOffset.UTC)`.

### 14.7. Test case nên viết

| # | Given | When | Then |
|---|---|---|---|
| 1 | Repository rỗng | `findById(new EventId("rock-night"))` | `Optional.empty()` |
| 2 | Đã `save` sự kiện `rock-night` | `findById(new EventId("rock-night"))` với một **đối tượng `EventId` mới** | Tìm thấy: chứng minh `equals`/`hashCode` của `EventId` đúng |
| 3 | | `new EventId(" ")` hoặc `new EventId(null)` | `InvalidInputException` |
| 4 | Use case tra một sự kiện không có | Gọi use case | `EventNotFoundException`, là một `DomainException` |
| 5 | `HoldSeatsCommand` tạo từ một `HashSet` | Sửa `HashSet` gốc sau khi tạo lệnh | `command.seats()` không đổi |
| 6 | Test chạy use case | Không tạo CLI, không gọi `System.exit` | Chạy được, đúng tinh thần DOM-05 |

### 14.8. Lời giải tham khảo

Chỉ mở sau khi tự làm. Đây là **trích đoạn**: `Event` thật chưa tồn tại lúc viết bài, nên khi thử đã dùng một class `Event` giả có `id()` và `name()`.

<details>
<summary>🔑 <code>EventId</code>, <code>EventRepository</code>, <code>InMemoryEventRepository</code> (đã biên dịch và chạy với <code>Event</code> giả)</summary>

```java
/** Mã sự kiện. */
public record EventId(String value) {
  public EventId {
    if (value == null || value.isBlank()) {
      throw new InvalidInputException("Mã sự kiện không được để trống");
    }
  }
}
```

```java
/** Cổng lưu trữ sự kiện. Tầng application chỉ biết interface này. */
public interface EventRepository {
  Optional<Event> findById(EventId id);

  void save(Event event);
}
```

```java
/** Cài đặt trong bộ nhớ cho M0. */
public final class InMemoryEventRepository implements EventRepository {
  private final Map<EventId, Event> events = new HashMap<>();

  @Override
  public Optional<Event> findById(EventId id) {
    return Optional.ofNullable(events.get(id));
  }

  @Override
  public void save(Event event) {
    events.put(event.id(), event);
  }
}
```

Trong use case:

```java
Event event = events.findById(command.eventId())
    .orElseThrow(() -> new EventNotFoundException(command.eventId()));
```

Chạy thử: `save` rồi `findById(new EventId("rock-night"))` trả đúng sự kiện; `findById(new EventId("jazz"))` rồi `orElseThrow` ném lỗi với thông điệp `Không tìm thấy sự kiện jazz`.

</details>

---

## 15. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| So sánh chuỗi hoặc `Integer` bằng `==` | Đúng với literal và số nhỏ, sai với dữ liệu thật (mục 2.4) | `equals` |
| Ghi đè `equals` mà không ghi đè `hashCode` | `HashSet`/`HashMap` tìm sai ngăn (mục 3.2) | Dùng `record`, hoặc viết cả hai từ cùng các trường |
| Sửa trường của đối tượng đang làm khóa `HashMap` | Phần tử "lạc" ở ngăn cũ (mục 3.4) | Khóa bất biến |
| Dùng `double` cho tiền | `0.1 + 0.2 = 0.30000000000000004` | `BigDecimal`, như `Money` |
| So `BigDecimal` bằng `equals` mà không chuẩn hóa scale | `10.5 ≠ 10.50` (mục 3.5) | Chuẩn hóa khi tạo, hoặc `compareTo` |
| Record chứa `List` mà không sao chép | Bất biến nông (mục 4.5) | `List.copyOf` trong compact constructor |
| `default` trong switch biểu thức trên enum của mình | Mất kiểm tra phủ hết (mục 5.3) | Liệt kê đủ case, không `default` |
| Lưu `ordinal()` của enum | Chèn hằng số mới làm lệch dữ liệu cũ | Lưu `name()` |
| Raw type `List` | Lỗi kiểu lộ ra lúc chạy; trong repo còn làm build đỏ | `List<SeatCode>` |
| Xóa phần tử trong for-each | CME, hoặc lặng lẽ bỏ sót phần tử (mục 8.3) | `removeIf` |
| `Optional.get()` không kiểm tra; `orElse(hàmTốnKém())` | NoSuchElementException; hàm luôn chạy | `orElseThrow(...)`; `orElseGet(...)` |
| `catch (Exception e) {}` để trống | Lỗi bị nuốt, chương trình sai âm thầm | Bắt đúng loại, xử lý hoặc ném lại kèm nguyên nhân |
| Dùng tính năng Java 25 rồi chạy bằng JDK 21 | Lỗi biên dịch khó hiểu | Kiểm tra `java -version`; repo yêu cầu JDK 25 |

---

## 16. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Java truyền tham số theo giá trị hay theo tham chiếu?</summary>

Luôn theo giá trị. Với biến object, giá trị được chép là **tham chiếu**, nên method sửa được **đối tượng** mà tham chiếu chỉ tới (`holdIt`), nhưng gán tham số sang đối tượng khác thì không ảnh hưởng biến của người gọi (`rename`). Vẽ sơ đồ stack/heap như mục 2.3 khi trả lời.

</details>

<details>
<summary><b>Q2.</b> Hợp đồng equals/hashCode là gì? Vi phạm thì sao?</summary>

`equals` phải phản xạ, đối xứng, bắc cầu, nhất quán, và `x.equals(null)` là `false`. Hai đối tượng `equals` nhau phải có cùng `hashCode`; ngược lại không bắt buộc. Vi phạm vế hash thì `HashMap`/`HashSet` tìm ở sai ngăn: `contains` trả `false` cho phần tử đang có, `add` cho phép phần tử trùng. Thêm điểm: khóa phải bất biến, nếu không phần tử sẽ "lạc" sau khi sửa.

</details>

<details>
<summary><b>Q3.</b> Record khác class thường thế nào? Khi nào không nên dùng?</summary>

Record là class `final`, kế thừa `java.lang.Record`, có các trường `private final` tương ứng các thành phần, constructor chính tắc, accessor, và `equals`/`hashCode`/`toString` theo mọi thành phần (dựng lúc chạy qua `invokedynamic` và `ObjectMethods`). Không thêm được trường instance, không `extends` được. Chỉ bất biến nông. Không dùng cho đối tượng có trạng thái đổi theo thời gian hoặc có danh tính riêng (entity).

</details>

<details>
<summary><b>Q4.</b> Sealed interface giải quyết vấn đề gì? So với enum?</summary>

Sealed giới hạn tập kiểu con, nên trình biên dịch kiểm tra được `switch` đã phủ hết, không cần `default`. Khác enum: mỗi kiểu con của sealed là một class riêng **mang dữ liệu riêng** (`Held` có `holdId`, `Rejected` có `reason`), còn mọi hằng số của một enum có cùng tập trường. Enum hợp với tập giá trị cố định không mang dữ liệu khác nhau (`SeatStatus`).

</details>

<details>
<summary><b>Q5.</b> Type erasure là gì? Hệ quả?</summary>

Thông tin tham số kiểu bị xóa sau khi biên dịch; lúc chạy `List<String>` và `List<Integer>` cùng class. Hệ quả: không `new T[]`, không `instanceof List<String>`, không overload chỉ khác tham số kiểu, và raw type có thể làm lỗi kiểu lộ ra lúc chạy.

</details>

<details>
<summary><b>Q6.</b> Nên dùng Optional ở đâu, không nên ở đâu?</summary>

Nên: kiểu trả về của method có thể không có kết quả. Không nên: trường, tham số, bọc collection (trả collection rỗng), và không bao giờ trả `null` cho kiểu `Optional`. Bẫy hay gặp: `get()` không kiểm tra, `orElse` với hàm tốn kém (luôn chạy), so sánh bằng `==`.

</details>

---

## 17. Ôn tập

### 17.1. Tóm tắt (đọc lại sau 1 ngày)

- Biến object chứa **tham chiếu**; Java luôn truyền theo giá trị (giá trị là tham chiếu). `==` hỏi "cùng đối tượng", `equals` hỏi "bằng nhau theo nghiệp vụ".
- `HashSet` tìm ngăn bằng `hashCode`, rồi mới so bằng `equals`. Ghi đè cái này phải ghi đè cái kia; khóa phải bất biến.
- `record` = class `final` bất biến nông, `equals`/`hashCode`/`toString` theo giá trị. Compact constructor kiểm tra và chuẩn hóa; mọi đường tạo đều đi qua nó.
- `enum` so bằng `==`; switch **biểu thức** không `default` để trình biên dịch kiểm tra phủ hết.
- `sealed` + record pattern + `switch`: mỗi dạng kết quả mang đúng dữ liệu của nó, trình biên dịch kiểm tra phủ hết.
- Generics bắt lỗi kiểu lúc biên dịch rồi bị xóa lúc chạy. PECS: lấy ra thì `extends`, đưa vào thì `super`.
- Chọn collection theo thao tác chính; cẩn thận `List.of`, view, `Arrays.asList`, xóa trong for-each, thứ tự `HashMap`.
- `Optional` chỉ cho kiểu trả về; `orElseThrow`, `orElseGet`, `map` thay cho `get`.

### 17.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| `Integer a = 128, b = 128; a == b`? | `false` (cache chỉ −128..127) |
| Thiếu `hashCode` thì `HashSet.contains` sai vì sao? | Tìm ở ngăn khác, `equals` không được gọi |
| `new BigDecimal("10.5").equals(new BigDecimal("10.50"))`? | `false`, vì so cả scale |
| Compact constructor có gán `this.x` được không? | Không; gán lại **tham số**, Java tự gán trường |
| Record kế thừa class khác được không? | Không, đã kế thừa `java.lang.Record`; vẫn `implements` được |
| Vì sao không `default` trong switch trên enum của mình? | Để thêm hằng số mới thì trình biên dịch báo chỗ cần sửa |
| PECS là gì? | Producer `extends`, Consumer `super` |
| `orElse` khác `orElseGet`? | `orElse` luôn tính đối số; `orElseGet` chỉ gọi khi rỗng |
| Vì sao exception của TicketHub có `transient SeatCode`? | `SeatCode` không `Serializable`; thiếu `transient` thì `-Xlint:all` cảnh báo và build đỏ |
| `_` trong pattern có từ Java nào? | Chính thức Java 22 (JEP 456); Java 21 chỉ là preview |

### 17.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người mới học: **"Vì sao hai mã ghế A1 giống hệt nhau mà `HashSet` lại coi là hai phần tử khác nhau, và `record` sửa điều đó thế nào?"** Nếu bạn kể được chuyện "phiếu gửi đồ" và "tìm sai ngăn tủ", bạn đã hiểu bài.

### 17.4. Luyện thêm

- Đọc lại `SeatCode.java`, `Money.java`, `SeatTransitionTest.java` trong repo, giải thích từng dòng thành tiếng.
- dev.java/learn, các mục về records, pattern matching, sealed classes, collections framework.
- LeetCode 1 Two Sum và 217 Contains Duplicate: luyện `HashMap`/`HashSet`; viết lại với khóa là một record tự định nghĩa.

## Đọc thêm

- *Effective Java* (Joshua Bloch), bản 3: mục 10 "Obey the general contract when overriding equals", mục 11 "Always override hashCode when you override equals", mục 17 "Minimize mutability", mục 31 "Use bounded wildcards to increase API flexibility" (PECS), mục 55 "Return optionals judiciously".
- JEP 395 (Records), JEP 409 (Sealed Classes), JEP 361 (Switch Expressions), JEP 394 (Pattern Matching for instanceof), JEP 440 (Record Patterns), JEP 441 (Pattern Matching for switch), JEP 431 (Sequenced Collections), JEP 456 (Unnamed Variables & Patterns), JEP 513 (Flexible Constructor Bodies): openjdk.org/jeps/<số>.
- Javadoc của `java.lang.Object` (phần `equals`, `hashCode`), `java.lang.Record`, `java.util.Optional`.
- dev.java/learn: tài liệu chính thức của Oracle cho Java hiện đại.
