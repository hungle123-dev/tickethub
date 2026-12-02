# G0.05 — Mảng, mảng 2 chiều, ArrayList và danh sách liên kết

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (Sprint 2) |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1,5–2 giờ · Áp dụng SEAT-01 + SEAT-02: 1–2 buổi |
| **Cần biết trước** | [G0.04 Big-O](04-big-o.md) (O(1), O(n), khấu hao) · `record`, `List` trong [G0.01](01-java-hien-dai.md) · entity và value object trong [G0.03](03-value-object-entity.md) |
| **Dùng cho** | **SEAT-01** sơ đồ ghế (chính) · **SEAT-02** in sơ đồ · SEAT-05 tìm ghế liền nhau · SEAT-09 lưới đường đi · heap ở [G0.09](09-heap.md) |
| **Roadmap** | GĐ0 — Cấu trúc dữ liệu: array, linked list |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Giải thích vì sao `a[i]` là O(1) bằng **công thức địa chỉ**, và vẽ được mảng `int[]`, `Seat[]` nằm trong bộ nhớ thế nào.
2. Đổi **mã ghế ↔ chỉ số `[hàng][cột]`** không lệch một, và giải thích vì sao `Seat[][]` thực chất là "mảng của các mảng".
3. **Mô phỏng từng bước** `ArrayList` khi thêm, chèn, xóa và giãn sức chứa, đối chiếu được với mã nguồn JDK.
4. Cài và đảo ngược một danh sách liên kết đơn, rồi **giải thích bằng số liệu đo** vì sao `LinkedList` của Java hiếm khi nhanh hơn `ArrayList`.
5. Tránh được 6 cái bẫy hay gặp: lệch một, `remove(int)` và `remove(Object)`, `ConcurrentModificationException`, `Arrays.asList`, lộ mảng nội bộ, `clone()` nông.
6. **Thiết kế** `SeatMap` cho SEAT-01 và phần in sơ đồ cho SEAT-02, bảo vệ được lựa chọn trước các phương án khác.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Trực giác ──► 3. Mảng trong bộ nhớ ──► 4. Mảng 2 chiều
                                                                │
 7. Luyện tập ◄── 6. Danh sách liên kết ◄── 5. ArrayList bên trong
     │
     ▼
 8. Áp dụng SEAT-01, SEAT-02 ──► 9. Sai lầm ──► 10. Phỏng vấn ──► 11. Ôn tập
```

---

## 1. Bài toán: sơ đồ ghế của Rock Night

### 1.1. Tình huống

Người tổ chức gõ:

```
event create --name "Rock Night" --date 2027-03-01 --rows 10 --cols 20
```

TicketHub phải tạo 200 ghế, từ `A1` đến `J20`. Sau đó có hai việc diễn ra liên tục:

- **Tra ghế theo mã** (SEAT-01, SEAT-03): `seat hold E1 C7 C8` cần tìm ghế `C7`, `C8` để đổi trạng thái.
- **In sơ đồ theo đúng thứ tự hàng, cột** (SEAT-02):

```
    1 2 3 4 5 6
A   . . X X . .
B   . H H . . .
```

Acceptance criteria của SEAT-01 ghi rõ: **"Sơ đồ ghế lưu bằng mảng 2 chiều; tra ghế theo mã trong O(1)"**.

### 1.2. Cách ngây thơ: một danh sách ghế

```java
List<Seat> seats = new ArrayList<>();
// ... thêm 200 ghế

Seat find(SeatCode code) {
  for (Seat s : seats) {
    if (s.code().equals(code)) {
      return s;
    }
  }
  return null;
}
```

Ở [G0.04](04-big-o.md) bạn đã đếm: tra một ghế tốn tới n phép so sánh, tức O(n). Với 200 ghế thì không sao, nhưng có thêm hai vấn đề:

- **Thứ tự dễ vỡ.** Để in sơ đồ, danh sách phải được thêm đúng thứ tự `A1, A2, …, A20, B1, …`. Ai đó lỡ sắp xếp lại, hoặc thêm sai thứ tự, thì sơ đồ in ra sai mà không có lỗi nào báo.
- **"Ghế bên cạnh" khó tìm.** SEAT-05 cần biết ghế `C8` nằm ngay cạnh `C7`. Trong một danh sách phẳng, bạn phải tự tính lại vị trí.

### 1.3. Cái ta thật sự muốn

Một cấu trúc mà **vị trí của ghế suy ra được từ chính mã ghế**: biết `C7` là đi thẳng tới, không phải tìm. Đó là mảng, và với lưới hàng × cột, là **mảng 2 chiều**.

---

## 2. Trực giác: một con phố có lô đất bằng nhau

Hình dung một con phố mới quy hoạch: mọi lô đất **rộng đúng 4 mét**, đánh số 0, 1, 2, … liền nhau, bắt đầu từ cột mốc ở mét 1.000.

Muốn tới lô số 7, bạn **không cần đi dọc phố đếm từng nhà**. Bạn tính:

```
vị trí lô 7 = 1.000 + 7 × 4 = mét 1.028
```

Một phép nhân, một phép cộng. Lô số 7 hay lô số 7.000 đều tốn công như nhau. Đó là O(1).

Phép tính này chỉ đúng nhờ **ba điều kiện**:

1. Các lô **liền nhau**, không có khoảng trống.
2. Các lô **rộng bằng nhau**.
3. Biết **điểm bắt đầu** của con phố.

Mảng trong bộ nhớ máy tính thỏa đúng ba điều kiện đó.

---

## 3. Mảng trong bộ nhớ

### 3.1. Mảng `int[]` trông thế nào

```java
int[] prices = new int[4];   // 4 ô, mặc định đều là 0
prices[2] = 500;
```

Trên HotSpot 64-bit (JVM phổ biến nhất) với cấu hình mặc định, mảng này nằm trong bộ nhớ heap như sau:

```
 địa chỉ:  base       base+16   base+20   base+24   base+28
           ┌──────────┬─────────┬─────────┬─────────┬─────────┐
           │  header  │ [0] = 0 │ [1] = 0 │[2] = 500│ [3] = 0 │
           │ 16 byte  │ 4 byte  │ 4 byte  │ 4 byte  │ 4 byte  │
           └──────────┴─────────┴─────────┴─────────┴─────────┘
             ↑ chứa thông tin kiểu, khóa, và length = 4
```

Địa chỉ của `prices[i]` được tính bằng:

```
địa chỉ(prices[i]) = base + 16 + i × 4
```

Đây chính là "con phố" ở mục 2: **điểm bắt đầu** (base + 16), **độ rộng mỗi lô** (4 byte cho `int`), **liền nhau**.

Mình đã đo trên JDK 21 (đo lượng heap dùng khi tạo 1 triệu mảng): `new int[0]` chiếm 16 byte (chỉ có header), `new int[1]` chiếm 24 byte (16 + 4, rồi làm tròn lên bội số của 8), `new int[4]` chiếm 32 byte, và một mảng 10 triệu `int` tốn đúng khoảng 4 byte mỗi phần tử. Con số cụ thể có thể khác ở JVM khác hoặc cấu hình khác; điều không đổi là **phần tử nằm liền nhau và rộng bằng nhau**.

### 3.2. Mảng đối tượng chứa **tham chiếu**, không chứa đối tượng

```java
Seat[] row = new Seat[3];
row[0] = new Seat(SeatCode.parse("A1"));
```

```
 row (Seat[])                          ở chỗ khác trong heap:
 ┌────────┬──────┬──────┬──────┐
 │ header │ ref ─┼──┐   │ null │       ┌──────────────────────┐
 └────────┴──────┴──┼───┴──────┘       │ Seat                 │
                    └─────────────────►│ code = A1            │
                                       │ status = AVAILABLE   │
                                       └──────────────────────┘
```

- Mỗi ô của `Seat[]` là một **tham chiếu** (giống địa chỉ nhà), thường 4 byte trên HotSpot 64-bit khi heap dưới 32 GB (kỹ thuật *compressed oops*). Ô vẫn rộng bằng nhau, nên `row[i]` vẫn là O(1).
- Bản thân các đối tượng `Seat` nằm **rải rác** ở chỗ khác. Tới được ô là O(1), nhưng đọc `row[i].status()` còn phải "đi theo địa chỉ" thêm một bước.
- Ô chưa gán thì là **`null`**. Gọi `row[1].status()` sẽ ném `NullPointerException`.

Giá trị mặc định khi tạo mảng: `0` cho số, `false` cho `boolean`, `'\u0000'` cho `char`, `null` cho đối tượng.

### 3.3. Java kiểm tra biên giúp bạn

```java
int[] a = new int[3];
a[3] = 1;   // ArrayIndexOutOfBoundsException: Index 3 out of bounds for length 3
```

Trong C, câu lệnh tương tự **ghi đè lên vùng nhớ bên cạnh** mà không báo gì. Đó là nguồn gốc của rất nhiều lỗ hổng bảo mật (buffer overflow). Java đổi một chút tốc độ lấy sự an toàn: mỗi lần truy cập đều so chỉ số với `length` (JIT, trình biên dịch lúc chạy của JVM, thường loại bỏ được phép so sánh này trong vòng lặp đơn giản).

Nhưng **đừng để lỗi này lọt tới người dùng**. Thông báo "Index 26 out of bounds for length 10" không có nghĩa gì với người mua vé. Mục 8 sẽ đổi nó thành lỗi nghiệp vụ.

### 3.4. Vì sao duyệt mảng tuần tự lại nhanh: bộ nhớ đệm CPU

CPU không đọc RAM từng byte. Nó nạp cả một **dòng cache** (cache line, thường 64 byte trên CPU x86 phổ biến) vào bộ nhớ đệm rất nhanh nằm ngay trong chip. Khi bạn đọc `prices[0]`, các phần tử `prices[1]`, `prices[2]`, … nằm cùng dòng cache đã được nạp sẵn. CPU còn **đoán trước** bạn sẽ đọc tiếp và nạp sẵn dòng sau.

Vì vậy duyệt mảng **theo thứ tự** nhanh hơn rất nhiều so với nhảy lung tung, dù Big-O như nhau. Bạn sẽ thấy số đo ở mục 4.3 và mục 6.5.

### 3.5. Các thao tác trên mảng

| Thao tác | Big-O | Vì sao |
|---|---|---|
| Đọc/ghi `a[i]` | O(1) | Công thức địa chỉ |
| Tìm theo giá trị | O(n) | Không biết nó ở đâu, phải xem từng ô |
| Tìm trong mảng **đã sắp xếp** | O(log n) | Tìm nhị phân ([G0.04](04-big-o.md)) |
| Chèn/xóa ở vị trí i | O(n − i) | Phải dời các phần tử phía sau |
| Đổi kích thước | Không làm được | Tạo mảng mới và chép sang: O(n) |

**Chèn vào giữa trông thế nào?** Chèn `B1` vào vị trí 1 của mảng `[A1, A2, A3, _]` (còn một ô trống cuối):

```
Ban đầu:          [A1, A2, A3, _ ]
Dời A3 sang phải: [A1, A2, A3, A3]     ← chép từ cuối về, để không ghi đè
Dời A2 sang phải: [A1, A2, A2, A3]
Ghi B1 vào ô 1:   [A1, B1, A2, A3]
```

Chèn ở vị trí i phải dời n − i phần tử. Chèn ở đầu là tệ nhất: dời cả n.

> ✅ **Tự kiểm tra 3:** (a) `long[] a = new long[1000]` có `a[999]` ở địa chỉ nào, nếu header 16 byte và `long` 8 byte? (b) Vì sao Java không cho mảng "tự dài ra" như `ArrayList`?
> <details><summary>Đáp án</summary>(a) base + 16 + 999 × 8 = base + 8.008. (b) Các ô phải liền nhau. Ngay sau ô cuối có thể là một đối tượng khác, nên không thể "nối thêm" tại chỗ. Muốn dài hơn chỉ có cách xin một vùng mới đủ lớn và chép sang. <code>ArrayList</code> làm đúng việc đó, chỉ là giấu nó đi (mục 5).</details>

---

## 4. Mảng 2 chiều: lưới ghế

### 4.1. `Seat[][]` là **mảng của các mảng**

```java
Seat[][] grid = new Seat[3][4];   // 3 hàng (A, B, C), mỗi hàng 4 ghế
```

Java không có mảng 2 chiều "thật" (một khối liền r × c ô như trong C). `new Seat[3][4]` tạo ra **4 đối tượng mảng**: một mảng ngoài 3 ô, mỗi ô trỏ tới một mảng hàng 4 ô.

```
 grid (Seat[][])
 ┌────────┬──────┬──────┬──────┐
 │ header │  ●   │  ●   │  ●   │      mảng ngoài: 3 tham chiếu tới 3 hàng
 └────────┴──┼───┴──┼───┴──┼───┘
             │      │      └───────► [ null, null, null, null ]   hàng C (grid[2])
             │      └──────────────► [ null, null, null, null ]   hàng B (grid[1])
             └─────────────────────► [ null, null, null, null ]   hàng A (grid[0])
```

Ba điều quan trọng rút ra từ hình:

- **`grid[r][c]` là hai bước O(1)**: lấy hàng `grid[r]`, rồi lấy ô `[c]` trong hàng đó. Vẫn là O(1).
- **Mọi ô ban đầu là `null`.** In thử `Arrays.deepToString(new String[3][4])` ra đúng `[[null, null, null, null], [null, null, null, null], [null, null, null, null]]`. Tạo lưới xong, bạn **phải tự tạo từng `Seat`** và đặt vào. Quên bước này là `NullPointerException` ngay lần tra đầu tiên.
- `grid.length` là **số hàng** (3), `grid[0].length` là **số ghế mỗi hàng** (4).

### 4.2. Đổi mã ghế ↔ chỉ số

`SeatCode` gồm `char row` và `int number`. Trong Java, `char` thực chất là một con số (mã Unicode): `'A'` là 65, `'C'` là 67. Nên `'C' - 'A'` cho ra 2.

| Mã ghế | Hàng → chỉ số | Số → chỉ số | Ô trong mảng |
|---|---|---|---|
| `A1` | `'A' - 'A'` = 0 | 1 − 1 = 0 | `grid[0][0]` |
| `C7` | `'C' - 'A'` = 2 | 7 − 1 = 6 | `grid[2][6]` |
| `J20` | `'J' - 'A'` = 9 | 20 − 1 = 19 | `grid[9][19]` |

Chiều ngược lại, từ chỉ số ra mã ghế: `(char) ('A' + r)` và `c + 1`. Ví dụ `r = 2` cho `(char) 67` = `'C'`. Phép ép kiểu `(char)` là bắt buộc, vì `'A' + r` có kiểu `int`.

**Lệch một (off-by-one)** là lỗi kinh điển nhất ở đây: ghế số 1 nằm ở chỉ số 0, ghế số 20 nằm ở chỉ số 19. Quy tắc phòng tránh: **chỉ đổi mã ↔ chỉ số ở đúng một chỗ** (một method private), và test cả hai biên (ghế đầu và ghế cuối).

### 4.3. Duyệt theo hàng nhanh hơn duyệt theo cột rất nhiều

Vì mỗi hàng là một mảng liền, còn các hàng nằm ở những chỗ khác nhau, **thứ tự duyệt** ảnh hưởng mạnh tới tốc độ:

```java
// Theo hàng: đi hết một hàng rồi mới sang hàng sau → đọc liền nhau
for (int r = 0; r < N; r++)
  for (int c = 0; c < N; c++)
    sum += g[r][c];

// Theo cột: mỗi bước nhảy sang một hàng (một mảng) khác → không tận dụng được cache
for (int c = 0; c < N; c++)
  for (int r = 0; r < N; r++)
    sum += g[r][c];
```

Mình đo trên máy mình với `int[4000][4000]`: duyệt theo hàng mất khoảng **5–17 ms**, duyệt theo cột mất khoảng **320–440 ms**, chậm hơn **hàng chục lần**, dù cả hai đều là O(N²) và cộng đúng những con số giống nhau. Lý do là mục 3.4: duyệt theo cột thì gần như mỗi phép đọc lại phải nạp một dòng cache mới.

Với Rock Night 200 ghế, khác biệt này không đáng kể. Nhưng thói quen **duyệt theo hàng** (hàng ở vòng ngoài) nên có từ bây giờ. In sơ đồ SEAT-02 cũng tự nhiên đi theo hàng.

### 4.4. Hàng có thể dài khác nhau (mảng răng cưa)

Vì mỗi hàng là một mảng riêng, các hàng không bắt buộc dài bằng nhau:

```java
int[][] fan = new int[3][];   // chỉ tạo mảng ngoài, các hàng chưa có
fan[0] = new int[2];
fan[1] = new int[4];
fan[2] = new int[3];
// Arrays.deepToString(fan) → [[0, 0], [0, 0, 0, 0], [0, 0, 0]]
```

Mảng như vậy gọi là **mảng răng cưa** (jagged array), hợp với khán phòng hình quạt, hàng sau dài hơn hàng trước. Ở M0, lệnh `--rows --cols` luôn tạo lưới chữ nhật, nên ta chưa cần. Nhưng nhờ biết điều này, bạn sẽ hiểu vì sao kiểm tra biên nên dùng `grid[r].length` chứ không phải một biến `cols` chung.

### 4.5. Phương án khác: mảng phẳng một chiều

Thay vì `Seat[r][c]`, có thể dùng `Seat[r * c]` và tự tính chỉ số:

```
chỉ số(hàng r, cột col) = r × c + col
```

Đây chính là cách C lưu mảng 2 chiều. Ưu điểm: một khối liền duy nhất, thân thiện cache hơn chút. Nhược điểm: phải tự nhân, tự giữ c, dễ sai hơn và khó đọc hơn `grid[r][col]`. Với 2.574 ghế tối đa (26 hàng × 99 ghế, giới hạn của `SeatCode`), khác biệt tốc độ không đo được bằng mắt thường. Ở M0, chọn cách **dễ đọc**.

### 4.6. Bẫy: `clone()` chỉ sao chép **một tầng**

```java
int[][] copy = grid.clone();
copy[0] == grid[0];   // true! hai mảng ngoài khác nhau, nhưng DÙNG CHUNG các hàng
```

`clone()` trên mảng 2 chiều chỉ chép **mảng ngoài** (các tham chiếu tới hàng). Sửa `copy[0][0]` là sửa luôn `grid[0][0]`. Tương tự, nếu bạn gán cùng một mảng hàng cho hai ô:

```java
int[][] shared = new int[2][];
int[] row = {1, 2, 3};
shared[0] = row;
shared[1] = row;
shared[0][0] = 99;
// Arrays.deepToString(shared) → [[99, 2, 3], [99, 2, 3]]   ← cả "hai hàng" cùng đổi
```

> ✅ **Tự kiểm tra 4:** sơ đồ 3 hàng (A–C), mỗi hàng 5 ghế. (a) `B4` nằm ở ô nào? (b) Ô `grid[2][0]` là ghế nào? (c) `new Seat[3][5]` tạo ra bao nhiêu đối tượng mảng và bao nhiêu đối tượng `Seat`?
> <details><summary>Đáp án</summary>(a) <code>grid[1][3]</code>, vì 'B' − 'A' = 1 và 4 − 1 = 3. (b) <code>C1</code>. (c) 4 đối tượng mảng (1 mảng ngoài + 3 mảng hàng) và <b>0</b> đối tượng <code>Seat</code>: 15 ô đều là <code>null</code> cho tới khi bạn tự tạo ghế.</details>

---

## 5. `ArrayList` bên trong: một mảng biết tự giãn

### 5.1. Hai con số: sức chứa và kích thước

Mở mã nguồn `java.util.ArrayList` (Ctrl+Click trong IDE, xem [G1.07](../gd1-cong-cu/07-ide-debugger.md)), bạn sẽ thấy phần lõi chỉ có hai trường:

```java
transient Object[] elementData;   // mảng thật bên dưới
private int size;                 // số phần tử đang dùng
```

- **Sức chứa** (capacity) = `elementData.length`: số ô đã cấp.
- **Kích thước** (size) = số ô đang chứa phần tử. Các ô từ `size` trở đi là `null`, người dùng không thấy.

`list.size()` trả về `size`, không phải sức chứa.

### 5.2. Mô phỏng từng bước (đã kiểm chứng bằng reflection)

Mình chạy đoạn sau và in `elementData` sau mỗi bước bằng reflection (cách đọc trường private, chỉ để quan sát, không dùng trong code thật):

```java
List<String> list = new ArrayList<>(5);    // cấp sẵn sức chứa 5
list.add("A1"); list.add("A2"); list.add("A3");
list.add(1, "B1");
list.remove(0);
list.add("C1"); list.add("C2"); list.add("C3");
```

```
Bước                       elementData                          size
─────────────────────────  ───────────────────────────────────  ────
new ArrayList<>(5)         [null, null, null, null, null]       0
add A1, A2, A3             [A1, A2, A3, null, null]             3
add(1, "B1")               [A1, B1, A2, A3, null]               4
    → System.arraycopy dời A2, A3 sang phải một ô, rồi ghi B1 vào ô 1
remove(0)                  [B1, A2, A3, null, null]             3
    → arraycopy dời B1, A2, A3 sang trái một ô,
      rồi gán ô cuối cũ = null (để garbage collector thu hồi được)
add C1, C2                 [B1, A2, A3, C1, C2]                 5   ← đầy
add C3                     [B1, A2, A3, C1, C2, C3, null]       6
    → hết chỗ: tạo mảng mới 5 + 5/2 = 7 ô, chép 5 phần tử sang, rồi ghi C3
```

Hai chi tiết đáng để ý:

- `remove` **gán `null` vào ô vừa bỏ trống**. Nếu không, mảng vẫn giữ tham chiếu tới đối tượng đã xóa và garbage collector không thu hồi được nó. Đây chính là bẫy 7 ở [G0.09](09-heap.md).
- Mảng cũ (5 ô) sau khi giãn trở thành rác, chờ garbage collector dọn.

### 5.3. Quy tắc giãn

Trong OpenJDK 21, method `grow` tính `newCapacity = oldCapacity + (oldCapacity >> 1)`, tức **tăng 50%**. `new ArrayList<>()` ban đầu dùng một mảng rỗng dùng chung, và chỉ cấp **10 ô** ở lần `add` đầu tiên. Dãy sức chứa thật mình đo được: 10 → 15 → 22 → 33 → 49 → 73 → 109 → 163 → 244 → …

Ở [G0.04](04-big-o.md) mục 8, bạn đã chứng minh vì sao tăng **theo tỉ lệ** làm cho `add` là **O(1) khấu hao**: một triệu lần `add` chỉ chép tổng cộng khoảng 2,4 triệu phần tử.

Ba method liên quan đến sức chứa:

| Method | Dùng khi |
|---|---|
| `new ArrayList<>(n)` | Biết trước sẽ có khoảng n phần tử: không phải giãn lần nào |
| `ensureCapacity(n)` | Sắp thêm một loạt lớn vào danh sách đã có |
| `trimToSize()` | Danh sách đã xong, muốn trả lại các ô thừa (hiếm khi cần) |

### 5.4. Bảng độ phức tạp của `ArrayList`

| Thao tác | Big-O | Vì sao |
|---|---|---|
| `get(i)`, `set(i, x)` | O(1) | Đọc thẳng `elementData[i]` |
| `add(x)` (thêm cuối) | O(1) khấu hao | Thỉnh thoảng giãn O(n) |
| `add(i, x)` | O(n − i) | Dời phần đuôi sang phải |
| `remove(i)` | O(n − i) | Dời phần đuôi sang trái. `remove(size() - 1)` là O(1), `remove(0)` là O(n) |
| `contains(x)`, `indexOf(x)`, `remove(Object)` | O(n) | So từng phần tử bằng `equals` |
| `size()`, `isEmpty()` | O(1) | Đọc trường `size` |
| Duyệt toàn bộ | O(n) | Liền nhau, thân thiện cache |

👉 Trong Java hiện đại, **`ArrayList` là lựa chọn mặc định** khi cần một danh sách. Muốn chọn thứ khác thì phải có lý do cụ thể.

### 5.5. Năm cái bẫy khi dùng `List`

**Bẫy 1: `remove(int)` hay `remove(Object)`?**

```java
List<Integer> nums = new ArrayList<>(List.of(10, 20, 30, 1));
nums.remove(1);                   // xóa phần tử Ở VỊ TRÍ 1 → [10, 30, 1]
nums.remove(Integer.valueOf(1));  // xóa phần tử CÓ GIÁ TRỊ 1 → [10, 30]
```

Với `List<Integer>`, `remove(1)` gọi bản nhận `int` (chỉ số), vì Java ưu tiên khớp kiểu nguyên thủy trước khi tự đóng hộp (autoboxing). Muốn xóa theo giá trị phải đóng hộp tường minh.

**Bẫy 2: xóa trong lúc duyệt bằng for-each**

```java
List<String> seats = new ArrayList<>(List.of("A1", "A2", "A3", "A4"));
for (String s : seats) {
  if (s.equals("A2")) seats.remove(s);   // ConcurrentModificationException
}
```

For-each dùng một `Iterator`. Iterator ghi nhớ số lần danh sách bị sửa (`modCount`); thấy danh sách bị sửa sau lưng mình thì ném lỗi. Tệ hơn, lỗi này **không phải lúc nào cũng xảy ra**: mình chạy thử, xóa đúng phần tử **áp chót** (`A3`) thì vòng lặp kết thúc êm, không ném gì, vì `hasNext()` thấy đã "hết" danh sách. Code sai nhưng test có thể vẫn xanh.

Cách đúng: `seats.removeIf(s -> s.equals("A2"))`, hoặc dùng `Iterator` tường minh và gọi `it.remove()`.

**Bẫy 3: `Arrays.asList` có kích thước cố định và dùng chung mảng**

```java
String[] arr = {"A1", "A2", "A3"};
List<String> view = Arrays.asList(arr);
view.set(0, "B1");    // OK, và arr[0] cũng thành "B1" (dùng chung mảng)
view.add("A4");       // UnsupportedOperationException
```

`Arrays.asList` không tạo `ArrayList` của `java.util`, mà tạo một "cửa sổ" nhìn vào mảng gốc. Còn `List.of(...)` thì **bất biến hoàn toàn**: `add`, `set`, `remove` đều ném `UnsupportedOperationException`, và nó **không nhận `null`** (`List.of("A1", null)` ném `NullPointerException`).

**Bẫy 4: trả thẳng danh sách hoặc mảng nội bộ ra ngoài**

```java
public List<Hold> holds() { return holds; }   // bên ngoài gọi holds().clear() là xóa sạch!
```

Đây là phá vỡ đóng gói ([G0.02](02-oop.md)). Trả `List.copyOf(holds)` (bản sao bất biến, O(n)) hoặc `Collections.unmodifiableList(holds)` (cửa sổ chỉ đọc, O(1), nhưng vẫn thấy thay đổi về sau). Với mảng thì không có "cửa sổ chỉ đọc", nên **đừng bao giờ trả mảng nội bộ** ra ngoài.

**Bẫy 5: lẫn lộn `size()` và sức chứa**

`new ArrayList<>(100)` có `size()` là **0**. Gọi `list.set(5, x)` ngay sau đó ném `IndexOutOfBoundsException`, dù đã "cấp 100 ô". Sức chứa là chuyện bên trong; bên ngoài chỉ thấy `size`.

---

## 6. Danh sách liên kết (linked list)

### 6.1. Trực giác: trò truy tìm kho báu

Mỗi tờ giấy ghi **một món đồ** và **chỗ giấu tờ tiếp theo**. Bạn chỉ cần biết tờ đầu tiên. Các tờ có thể giấu ở bất cứ đâu, không cần liền nhau.

- Muốn tới tờ thứ 50: phải đi qua 49 tờ trước. **Không có công thức địa chỉ.**
- Muốn chèn một tờ mới vào giữa tờ 3 và tờ 4: chỉ cần sửa dòng "tờ tiếp theo" trên tờ 3. **Không phải dời ai.**

### 6.2. Danh sách liên kết đơn

```java
final class Node<T> {
  T value;
  Node<T> next;   // null nếu là nút cuối

  Node(T value, Node<T> next) {
    this.value = value;
    this.next = next;
  }
}
```

```
 head
  │
  ▼
 ┌────┬───┐    ┌────┬───┐    ┌────┬───┐
 │ A1 │ ●─┼───►│ A2 │ ●─┼───►│ A3 │ ●─┼───► null
 └────┴───┘    └────┴───┘    └────┴───┘
```

**Chèn vào đầu**: O(1).

```
Bước 1: tạo nút mới, cho next trỏ vào head cũ     [B1]─► A1 ─► A2 ─► A3 ─► null
Bước 2: head = nút mới                             head ─► B1 ─► A1 ─► ...
```

```java
head = new Node<>("B1", head);
```

**Chèn sau một nút `p` đã biết**: O(1). Thứ tự hai bước rất quan trọng:

```
Muốn chèn X sau A1:   A1 ─► A2 ─► A3

Bước 1: x.next = p.next        X ─► A2         (X trỏ tới A2 trước)
Bước 2: p.next = x             A1 ─► X ─► A2 ─► A3
```

Nếu làm bước 2 trước, `p.next` đã bị ghi đè thành X, và bạn **mất dấu** A2 cùng toàn bộ phần đuôi.

**Xóa nút sau `p`**: O(1), chỉ cần `p.next = p.next.next`. Nút bị bỏ qua không còn ai trỏ tới, garbage collector sẽ thu hồi.

**Nhưng để có `p`, bạn phải đi tìm nó**, và việc đi tìm là O(n). Đây là chỗ hay bị bỏ qua khi người ta nói "linked list chèn O(1)".

### 6.3. `java.util.LinkedList`: danh sách liên kết **đôi**

`LinkedList` của Java mỗi nút có **hai** con trỏ, `next` và `prev`, và danh sách giữ cả `first` lẫn `last`:

```
 first                                          last
   │                                              │
   ▼                                              ▼
 ┌──────┬────┬──────┐   ┌──────┬────┬──────┐   ┌──────┬────┬──────┐
 │ null │ A1 │  ●───┼──►│      │ A2 │  ●───┼──►│      │ A3 │ null │
 │      │    │      │◄──┼───●  │    │      │◄──┼───●  │    │      │
 └──────┴────┴──────┘   └──────┴────┴──────┘   └──────┴────┴──────┘
   prev  item  next
```

Nhờ vậy thêm/xóa ở **cả hai đầu** là O(1). Còn `get(i)` thì sao? Mã nguồn method `node(index)` trong OpenJDK cho thấy: nếu `index < size/2` thì đi từ `first` tới, ngược lại đi từ `last` lùi về. Vẫn là **O(n)**, chỉ đỡ được một nửa.

### 6.4. So sánh trên lý thuyết

| Thao tác | `ArrayList` | `LinkedList` |
|---|---|---|
| `get(i)` | **O(1)** | O(n) |
| Thêm cuối | O(1) khấu hao | O(1) |
| Thêm/xóa đầu | O(n) | **O(1)** |
| Thêm/xóa ở giữa, **theo chỉ số** | O(n): dời phần tử | O(n): đi tìm vị trí |
| Thêm/xóa ở giữa, **đang đứng sẵn ở đó** (qua `ListIterator`) | O(n) | **O(1)** |
| Bộ nhớ mỗi phần tử (ngoài bản thân đối tượng) | ~4 byte (một tham chiếu) | ~24 byte (một đối tượng `Node`) |

Nhìn bảng, có vẻ mỗi bên thắng vài dòng. Thực tế thì khác.

### 6.5. Đo thật: vì sao `LinkedList` hiếm khi nhanh hơn

Mình chạy so sánh trên JDK 21 (mỗi phép đo chạy vài lần, lấy lần nhanh nhất). Con số cụ thể sẽ khác trên máy bạn, nhưng **tỉ lệ** thì tương tự:

| Thí nghiệm | `ArrayList` | `LinkedList` | Ghi chú |
|---|---|---|---|
| Duyệt 1 triệu phần tử bằng for-each | 1,8 ms | 5,7 ms | Cùng O(n), chậm hơn ~3 lần |
| `for (i…) list.get(i)` với 50.000 phần tử | 0,15 ms | **1.285 ms** | O(n) thành **O(n²)** |
| Chèn 20.000 lần vào **giữa** (theo chỉ số), danh sách 100.000 | 156 ms | **3.497 ms** | Cùng O(n) mỗi lần, nhưng "đi tìm" chậm hơn "dời" |
| Xóa đầu 20.000 lần, danh sách 100.000 | 227 ms | 2,6 ms | Đây là chỗ `LinkedList` thắng... |
| ... cùng việc đó với `ArrayDeque.pollFirst()` | | | **0,78 ms**: còn nhanh hơn `LinkedList` |
| Bộ nhớ thêm cho mỗi phần tử | ~4 byte | ~24 byte | Đo bằng lượng heap tăng thêm |

Giải thích từng dòng:

1. **Duyệt:** mỗi bước trên `LinkedList` phải "đi theo con trỏ" tới một nút nằm ở đâu đó trong heap, CPU không đoán trước được (mục 3.4). Trong thí nghiệm này các nút được tạo liên tiếp nên còn nằm khá gần nhau; trong chương trình thật, nút nằm rải rác hơn và khoảng cách còn lớn hơn.
2. **`get(i)` trong vòng lặp:** mỗi `get(i)` đi từ đầu (hoặc cuối) tới vị trí i. Cả vòng là 1 + 2 + … + n/2 + … tức O(n²). Đây là bẫy chết người: code trông vô hại.
3. **Chèn giữa theo chỉ số:** `ArrayList` dời phần tử bằng `System.arraycopy`, một lệnh chép khối bộ nhớ liền nhau cực nhanh. `LinkedList` phải nhảy qua 50.000 nút để tới giữa. Cùng O(n), nhưng hằng số chênh hơn 20 lần.
4. **Xóa đầu:** đúng là chỗ `LinkedList` mạnh. Nhưng nếu bạn cần "thêm cuối, lấy đầu" thì đó là **hàng đợi**, và `ArrayDeque` ([G0.06](06-stack-queue.md)) làm việc này nhanh hơn cả `LinkedList`, mà vẫn dùng mảng liền.
5. **Bộ nhớ:** mỗi nút là một đối tượng riêng (header 12 byte + 3 tham chiếu 4 byte = 24 byte), gấp khoảng 6 lần một ô tham chiếu của mảng.

Joshua Bloch, người viết `LinkedList` cho Java, từng đăng trên Twitter năm 2015: *"Does anyone actually use LinkedList? I wrote it, and I never use it."*

### 6.6. Vậy học danh sách liên kết để làm gì?

- **Ý tưởng "nút + con trỏ" là nền móng** của cây ([G0.08](08-cay-bst.md)), trie ([G0.10](10-trie.md)), đồ thị ([G0.11](11-graph.md)) và bảng băm xử lý va chạm bằng chuỗi ([G0.07](07-hash-map-set.md)).
- **`LinkedHashMap`** dùng một danh sách liên kết đôi để nhớ thứ tự thêm vào hoặc thứ tự truy cập. Đó là cách làm LRU cache trong vài dòng ([G4.10](../gd4-backend/10-caching-redis.md)).
- **Xóa trong lúc duyệt bằng `ListIterator`** (đang đứng ở đúng nút) là trường hợp hiếm hoi `LinkedList` thật sự O(1) còn `ArrayList` thì không.
- **Phỏng vấn** rất thích linked list: đảo ngược, tìm điểm giữa, phát hiện vòng lặp. Chúng luyện khả năng thao tác con trỏ cẩn thận.

> ✅ **Tự kiểm tra 6:** đồng nghiệp đề xuất: "Hàng chờ SEAT-07 thêm cuối và lấy đầu liên tục, nên dùng `LinkedList` cho nhanh." Bạn trả lời thế nào?
> <details><summary>Đáp án</summary>Đúng là cần O(1) cho thêm cuối và lấy đầu, và <code>ArrayList</code> (<code>remove(0)</code> là O(n)) không hợp. Nhưng <code>ArrayDeque</code> cũng O(1) cho cả hai việc, dùng mảng vòng liền nhau nên nhanh hơn và tốn ít bộ nhớ hơn <code>LinkedList</code> (đo ở mục 6.5: 0,78 ms so với 2,6 ms). Chọn <code>ArrayDeque</code>. Chi tiết ở <a href="06-stack-queue.md">G0.06</a>.</details>

---

## 7. Luyện tập

Viết vào một file nháp **ngoài repo** (ví dụ `ArrayPractice.java`) và chạy bằng `java ArrayPractice.java`.

### 7.1. Các bài

| Bài | Việc | Ôn lại mục | Tự kiểm tra bằng |
|---|---|---|---|
| 1 | Đổi mã ↔ chỉ số trên giấy | 4.2 | Bảng đáp án |
| 2 | Mô phỏng `ArrayList` trên giấy | 5.2 | Bảng trạng thái mong đợi |
| 3 | Tự cài `IntList` (mảng động) | 3.5, 5 | Kết quả in mong đợi bên dưới |
| 4 | Danh sách liên kết: đảo ngược, xóa, tìm giữa | 6.2 | Kết quả in mong đợi bên dưới |
| 5 | Đo `ArrayList` và `LinkedList` trên máy bạn | 6.5 | So tỉ lệ với bảng 6.5 |

**Bài 1.** Sơ đồ 4 hàng (A–D), mỗi hàng 12 ghế.
(a) Ô của `A1`, `B12`, `D7`?
(b) Ghế ở `grid[2][9]`, `grid[3][0]`?
(c) Mã `E1` và `A13` có hợp lệ với `SeatCode` không? Có nằm trong sơ đồ này không?

**Bài 2.** Vẽ `elementData` và `size` sau mỗi bước. Dùng quy tắc giãn `old + old/2`.

```java
List<String> l = new ArrayList<>(3);
l.add("A1");
l.add("A2");
l.add(0, "B1");
l.add("C1");
l.remove(1);
l.remove("C1");
```

**Bài 3. `IntList`.** Cài một mảng động chứa `int`, giống `ArrayList` thu nhỏ. Đây là **khung**: các thân method chỉ có chú thích, bạn điền vào thì mới biên dịch được.

```java
static final class IntList {
  private int[] data = new int[2];
  private int size;

  int size() { return size; }
  int capacity() { return data.length; }
  int get(int index)              { /* kiểm tra biên, trả data[index] */ }
  void add(int value)             { /* thêm cuối, giãn nếu đầy */ }
  void add(int index, int value)  { /* chèn: dời phần đuôi sang phải; cho phép index == size */ }
  int removeAt(int index)         { /* xóa: dời phần đuôi sang trái, trả giá trị bị xóa */ }
  // Gợi ý quy tắc giãn: max(needed, old + old/2 + 1)
  @Override public String toString() { return Arrays.toString(Arrays.copyOf(data, size)); }
}
```

Chạy thử đoạn này:

```java
IntList list = new IntList();
for (int v = 1; v <= 5; v++) {
  list.add(v * 10);
  System.out.println("add " + v * 10 + " → " + list + " capacity=" + list.capacity());
}
list.add(0, 5);
System.out.println("add(0, 5) → " + list);
list.add(list.size(), 99);
System.out.println("add(size, 99) → " + list);
System.out.println("removeAt(2) = " + list.removeAt(2) + " → " + list);
System.out.println("get(3) = " + list.get(3));
```

Kết quả mong đợi (nếu dùng đúng quy tắc giãn gợi ý):

```
add 10 → [10] capacity=2
add 20 → [10, 20] capacity=2
add 30 → [10, 20, 30] capacity=4
add 40 → [10, 20, 30, 40] capacity=4
add 50 → [10, 20, 30, 40, 50] capacity=7
add(0, 5) → [5, 10, 20, 30, 40, 50]
add(size, 99) → [5, 10, 20, 30, 40, 50, 99]
removeAt(2) = 20 → [5, 10, 30, 40, 50, 99]
get(3) = 40
```

Thêm: `get(7)` trên danh sách 6 phần tử và `add(-1, 1)` phải ném `IndexOutOfBoundsException`. Thêm một bộ đếm số phần tử bị chép khi giãn; sau 1 triệu lần `add`, con số phải cỡ **2 triệu** (O(1) khấu hao, xem [G0.04](04-big-o.md)).

**Bài 4. Danh sách liên kết.** Dùng `Node<T>` ở mục 6.2, viết:
- `reverse(head)`: đảo ngược danh sách, trả head mới. O(n) thời gian, **O(1) bộ nhớ** (không tạo nút mới, không dùng đệ quy).
- `removeFirstOccurrence(head, target)`: xóa nút đầu tiên có giá trị bằng `target`, trả head mới.
- `middle(head)`: trả giá trị ở giữa, **chỉ duyệt một lần**. Với số phần tử chẵn, trả phần tử giữa thứ hai.

| Gọi | Kết quả mong đợi |
|---|---|
| `reverse(A1 → A2 → A3 → A4)` | `A4 → A3 → A2 → A1 → null` |
| `reverse(null)`, `reverse(A1)` | `null`, `A1 → null` |
| `removeFirstOccurrence(A1 → A2 → A3, "A1")` | `A2 → A3 → null` (xóa head) |
| `removeFirstOccurrence(A1 → A2 → A3, "A3")` | `A1 → A2 → null` (xóa đuôi) |
| `removeFirstOccurrence(A1 → A2 → A3, "Z9")` | `A1 → A2 → A3 → null` (không có, giữ nguyên) |
| `middle(1..5)`, `middle(1..4)`, `middle(rỗng)` | `3`, `3`, `null` |

**Bài 5. Đo trên máy bạn.** Viết một chương trình đo ba thí nghiệm đầu của bảng 6.5 (duyệt for-each, `get(i)` trong vòng lặp, chèn giữa). Nhớ: chạy mỗi phép đo vài lần và lấy lần nhanh nhất, cộng dồn kết quả vào một biến rồi in ra (để JIT không xóa vòng lặp "vô ích"). Số của bạn có cùng **tỉ lệ** với bảng 6.5 không?

### 7.2. Quy tắc tự học

Mắc kẹt quá 20 phút thì mở gợi ý. Vẫn kẹt mới mở lời giải. Đã mở lời giải thì xóa code, đợi 10 phút, tự viết lại.

<details>
<summary>💡 Gợi ý</summary>

- **Bài 2:** `add(0, x)` dời **mọi** phần tử. Sau `remove(1)`, ô cuối cũ phải thành `null`. Sức chứa 3 đầy khi thêm phần tử thứ 4: `3 + 3/2 = 4`.
- **Bài 3:** `System.arraycopy(src, srcPos, dest, destPos, length)` xử lý đúng cả khi vùng nguồn và đích chồng lên nhau, nên dùng được để dời tại chỗ. Khi chèn ở `index`, số phần tử phải dời là `size - index`; khi xóa là `size - index - 1`.
- **Bài 4, `reverse`:** cần ba biến `prev`, `cur`, `next`. Mỗi vòng: nhớ `next`, quay mũi tên của `cur` về `prev`, rồi tiến cả hai.
- **Bài 4, `removeFirstOccurrence`:** xóa head là trường hợp đặc biệt. Mẹo: tạo một **nút giả** (dummy) đứng trước head, thì head cũng chỉ là "nút sau một nút khác".
- **Bài 4, `middle`:** hai con trỏ, `slow` đi 1 bước, `fast` đi 2 bước. Khi `fast` tới cuối, `slow` ở giữa.

</details>

<details>
<summary>🔑 Lời giải Bài 1–2</summary>

**Bài 1.** (a) `A1` → `grid[0][0]`; `B12` → `grid[1][11]`; `D7` → `grid[3][6]`. (b) `grid[2][9]` → `C10`; `grid[3][0]` → `D1`. (c) `E1` hợp lệ với `SeatCode` (hàng A–Z) nhưng **ngoài sơ đồ** (chỉ có A–D, 'E' − 'A' = 4 ≥ 4). `A13` hợp lệ với `SeatCode` (số 1–99) nhưng **ngoài sơ đồ** (13 − 1 = 12 ≥ 12). Đây chính là hai test case biên của SEAT-01.

**Bài 2.**

```
Bước              elementData                 size
new (3)           [null, null, null]          0
add A1            [A1, null, null]            1
add A2            [A1, A2, null]              2
add(0, B1)        [B1, A1, A2]                3   ← dời A1, A2 sang phải
add C1            [B1, A1, A2, C1]            4   ← đầy: giãn 3 → 4, chép 3 phần tử
remove(1)         [B1, A2, C1, null]          3   ← xóa A1, dời A2, C1 sang trái
remove("C1")      [B1, A2, null, null]        2   ← tìm C1 (O(n)), xóa ở vị trí 2
```

Chú ý dòng `add C1`: với sức chứa nhỏ, `3 + (3 >> 1) = 4` chỉ tăng thêm 1 ô. Đó là lý do JDK cấp hẳn 10 ô cho `new ArrayList<>()`, và `IntList` ở Bài 3 cộng thêm `+ 1`.

</details>

<details>
<summary>🔑 Lời giải Bài 3</summary>

```java
static final class IntList {
  private int[] data = new int[2];
  private int size;

  int size() {
    return size;
  }

  int capacity() {
    return data.length;
  }

  int get(int index) {
    checkIndex(index, size);
    return data[index];
  }

  void add(int value) {
    ensureCapacity(size + 1);
    data[size++] = value;
  }

  void add(int index, int value) {
    checkIndex(index, size + 1); // được phép chèn ở cuối (index == size)
    ensureCapacity(size + 1);
    System.arraycopy(data, index, data, index + 1, size - index); // dời sang phải
    data[index] = value;
    size++;
  }

  int removeAt(int index) {
    checkIndex(index, size);
    int removed = data[index];
    System.arraycopy(data, index + 1, data, index, size - index - 1); // dời sang trái
    size--;
    return removed;
  }

  private void ensureCapacity(int needed) {
    if (needed > data.length) {
      int newCapacity = Math.max(needed, data.length + (data.length >> 1) + 1);
      data = Arrays.copyOf(data, newCapacity);
    }
  }

  private static void checkIndex(int index, int bound) {
    if (index < 0 || index >= bound) {
      throw new IndexOutOfBoundsException("Index " + index + " out of bounds for length " + bound);
    }
  }

  @Override
  public String toString() {
    return Arrays.toString(Arrays.copyOf(data, size));
  }
}
```

Vì sao `removeAt` không cần gán ô cuối về 0? Vì mảng chứa `int`, không có tham chiếu nào bị giữ lại. Nếu là mảng đối tượng (như `ArrayList`), bạn **phải** gán `data[size] = null` sau khi giảm `size` (mục 5.2).

Với bộ đếm chép (cộng `size` vào bộ đếm mỗi lần giãn), 1 triệu lần `add` cho khoảng 2,1 triệu lần chép, sức chứa cuối 1.049.867.

</details>

<details>
<summary>🔑 Lời giải Bài 4</summary>

```java
static <T> Node<T> reverse(Node<T> head) {
  Node<T> prev = null;
  Node<T> cur = head;
  while (cur != null) {
    Node<T> next = cur.next; // 1. nhớ nút sau, vì sắp ghi đè cur.next
    cur.next = prev;         // 2. quay ngược mũi tên
    prev = cur;              // 3. tiến prev
    cur = next;              // 4. tiến cur
  }
  return prev;               // cur == null, prev là nút cuối cũ = head mới
}

static <T> Node<T> removeFirstOccurrence(Node<T> head, T target) {
  Node<T> dummy = new Node<>(null, head); // nút giả đứng trước head
  Node<T> prev = dummy;
  while (prev.next != null) {
    if (Objects.equals(prev.next.value, target)) {
      prev.next = prev.next.next;         // bỏ qua nút cần xóa
      break;
    }
    prev = prev.next;
  }
  return dummy.next;                      // head mới (có thể đã đổi)
}

static <T> T middle(Node<T> head) {
  Node<T> slow = head;
  Node<T> fast = head;
  while (fast != null && fast.next != null) {
    slow = slow.next;
    fast = fast.next.next;
  }
  return slow == null ? null : slow.value;
}
```

Mô phỏng `reverse(A1 → A2 → A3)`:

```
          prev   cur   danh sách sau vòng
Đầu       null   A1    A1 → A2 → A3 → null
Vòng 1    A1     A2    null ← A1     A2 → A3 → null
Vòng 2    A2     A3    null ← A1 ← A2     A3 → null
Vòng 3    A3     null  null ← A1 ← A2 ← A3        → trả A3
```

</details>

---

## 8. Áp dụng vào TicketHub: SEAT-01 và SEAT-02

Nhắc lại acceptance criteria trong [backlog M0](../../TicketHub-M0-Backlog.md):

- **SEAT-01:** sơ đồ ghế lưu bằng **mảng 2 chiều**; tra ghế theo mã trong **O(1)**; danh sách sự kiện lưu trong hash map `eventId → Event` (phần này ở [G0.07](07-hash-map-set.md)); validate số hàng/cột trong giới hạn.
- **SEAT-02:** in lưới ghế, `.` trống, `H` đang giữ, `X` đã đặt; có số cột và chữ hàng ở viền.

Phần này **không đưa code hoàn chỉnh ngay**. Mình đi qua các quyết định thiết kế; bạn tự code, rồi đối chiếu với lời giải tham khảo ở cuối.

### 8.1. Quyết định 1: `Seat[][]`, `List<Seat>`, `Map<SeatCode, Seat>`, hay mảng phẳng?

| Phương án | Tra theo mã | Giữ thứ tự hàng/cột | Tìm ghế bên cạnh | Ghi chú |
|---|---|---|---|---|
| `List<Seat>` + duyệt | O(r·c) | Phụ thuộc thứ tự thêm | Phải tự tính | Không đạt AC |
| `Map<SeatCode, Seat>` | O(1) trung bình | Không (trừ khi dùng `TreeMap`, O(log n)) | Tạo mã mới rồi tra | Tốn một node cho mỗi ghế |
| **`Seat[r][c]`** | **O(1)** | **Tự nhiên** | `grid[r][c + 1]` | Đúng AC, dễ đọc |
| `Seat[r * c]` phẳng | O(1) | Có | `r * c + col + 1` | Khó đọc hơn, không nhanh hơn đáng kể ở M0 |

Chọn **`Seat[][]`**. Lưu ý: [class diagram M0](../../architecture/class-diagram-m0.md) vẽ `SeatMap` với trường `-List~Seat~ seats`. Đó là mô hình **khái niệm** viết trước khi chốt CTDL ("tên method là dự kiến"). Backlog yêu cầu mảng 2 chiều, nên khi làm SEAT-01 bạn ghi lại quyết định này trong PR, và cập nhật class diagram nếu muốn nó khớp với code.

### 8.2. Quyết định 2: ai tạo các `Seat`, và khi nào?

Mục 4.1: `new Seat[r][c]` chỉ toàn `null`. Có hai lựa chọn:

- **Tạo đủ r·c ghế ngay trong constructor của `SeatMap`.** Sau constructor, **không ô nào là `null`**. Đây là một **bất biến** của lớp.
- Tạo lười: ô nào được tra lần đầu mới tạo `Seat`. Tiết kiệm bộ nhớ với sân khổng lồ ít người mua, nhưng mọi chỗ đọc lưới đều phải xử lý `null`.

Chọn **tạo đủ ngay**. Với tối đa 2.574 ghế, tốn vài chục KB. Đổi lại, phần còn lại của code không bao giờ phải nghĩ đến `null`.

### 8.3. Quyết định 3: đổi mã ↔ chỉ số ở **một** chỗ, và kiểm tra biên ra sao

`SeatCode` đã đảm bảo `row` trong `'A'..'Z'` và `number` trong `1..99` (constructor gọn của record kiểm tra). Vì vậy sau khi đổi:

```
r = code.row() - SeatCode.FIRST_ROW     // luôn ≥ 0
c = code.number() - 1                   // luôn ≥ 0
```

chỉ số **không bao giờ âm**. Bạn chỉ cần kiểm tra **cận trên**: `r >= grid.length` hoặc `c >= grid[r].length`. Đây là lợi ích cụ thể của value object có bất biến ([G0.03](03-value-object-entity.md)): một nửa số phép kiểm tra biến mất.

Khi vượt biên thì ném lỗi gì? `ArrayIndexOutOfBoundsException` là lỗi lập trình, không phải lỗi người dùng. [Bảng thuật ngữ](../../glossary.md) (mục 4) đã định nghĩa sẵn **`SeatNotFoundException`**: "Mã ghế nằm ngoài sơ đồ". Class này chưa có trong `domain/error`, bạn tạo nó (kế thừa `DomainException`, giống `SeatNotAvailableException`).

Dùng hằng số `SeatCode.FIRST_ROW` thay vì gõ `'A'` khắp nơi: nếu sau này đổi quy ước hàng, chỉ sửa một chỗ.

### 8.4. Quyết định 4: validate kích thước sơ đồ

Số hàng tối đa là 26 (`'Z' - 'A' + 1`), số ghế mỗi hàng tối đa là 99 (`SeatCode.MAX_NUMBER`). Nếu cho tạo sơ đồ 30 hàng, ghế ở hàng thứ 27 **không có mã hợp lệ**. Vì vậy:

- `rows` ngoài `1..26` hoặc `cols` ngoài `1..99` → `InvalidInputException`, thông báo rõ giới hạn.
- **Suy giới hạn từ hằng số của `SeatCode`**, đừng gõ cứng 26 và 99.

### 8.5. Quyết định 5: không để lộ lưới, và không để CLI tự đổi trạng thái ghế

Theo class diagram (mục 3.2), mọi thay đổi trạng thái ghế phải **đi qua `Event`**. Nếu `SeatMap` có `public Seat[][] grid()`, tầng CLI có thể gọi `grid()[0][0].hold()` và vượt mặt mọi luật nghiệp vụ.

Vậy SEAT-02 lấy dữ liệu để in bằng cách nào? Ba lựa chọn:

| Cách | Ưu | Nhược |
|---|---|---|
| Trả `Seat[][]` | Đơn giản | Lộ mảng nội bộ (bẫy 4), CLI gọi được `hold()` |
| Trả `Seat seat(SeatCode)` cho CLI | Không cần API mới | CLI vẫn cầm được `Seat` có thể đổi trạng thái |
| **Trả chỉ trạng thái**: `SeatStatus statusOf(SeatCode)`, cùng `rows()`, `seatsPerRow()` | CLI chỉ đọc được, không sửa được | Thêm vài method nhỏ |

Cách thứ ba khớp với nguyên tắc "một cửa duy nhất" của aggregate. Một biến thể khác cũng tốt: trả một **bản chụp** `SeatStatus[][]` mới tạo (O(r·c), CLI sửa bản chụp cũng không ảnh hưởng gì).

### 8.6. Quyết định 6: in sơ đồ (SEAT-02) thuộc tầng nào, và căn lề thế nào?

- **Tầng nào:** ký hiệu `.`, `H`, `X` là chuyện **hiển thị**. Domain không nên biết chúng. Đặt phần dựng chuỗi ở package `cli`, dùng `switch` trên `SeatStatus`. Thêm trạng thái mới vào enum thì `switch` dạng biểu thức (không có `default`) sẽ báo lỗi biên dịch chỗ chưa xử lý: một lợi ích nhỏ nhưng thật.
- **Dựng chuỗi bằng `StringBuilder`**, không dùng `+=` trong vòng lặp ([G0.04](04-big-o.md), mục 10.2). Độ phức tạp O(r·c).
- **Căn lề khi có từ 10 cột trở lên.** Ví dụ trong backlog chỉ có 6 cột, mỗi số một chữ số. Với 20 cột, tiêu đề `10 11 12…` rộng 2 ký tự, các ký hiệu phải căn theo. Cách đơn giản: độ rộng mỗi ô = số chữ số của số cột lớn nhất, căn phải.
- **Không để khoảng trắng thừa cuối dòng.** Test so sánh chuỗi sẽ khó đọc và dễ vỡ nếu có.

### 8.7. Test cần viết

**SEAT-01 (`SeatMap`):**

| # | Given | When | Then |
|---|---|---|---|
| 1 | Sơ đồ 10 × 20 | `seat(A1)` | Ghế có mã `A1`, trạng thái `AVAILABLE` |
| 2 | Sơ đồ 10 × 20 | `seat(J20)` | **Biên trên:** ghế `J20` |
| 3 | Sơ đồ 10 × 20 | `seat(K1)` | `SeatNotFoundException` (hàng ngoài sơ đồ) |
| 4 | Sơ đồ 10 × 20 | `seat(A21)` | `SeatNotFoundException` (số ngoài sơ đồ) |
| 5 | | Tạo sơ đồ 0 × 5, 27 × 5, 5 × 0, 5 × 100 | `InvalidInputException` |
| 6 | | Tạo sơ đồ 1 × 1 và 26 × 99 | Tạo được; tra được `A1` và `Z99` |
| 7 | Sơ đồ 3 × 4 | Duyệt mọi mã từ `A1` đến `C4` | Không ô nào `null`, mã của mỗi ghế khớp vị trí |
| 8 | Sơ đồ bất kỳ | `seat(C7)` hai lần | Trả **cùng một đối tượng** (`isSameAs`): ghế là entity |

**SEAT-02 (in sơ đồ):**

| # | Given | Then |
|---|---|---|
| 1 | 2 × 6; `A3`, `A4` đã đặt; `B2`, `B3` đang giữ | Đúng y chuỗi trong backlog (dưới đây) |
| 2 | 2 × 12; `A10` đang giữ | Cột căn đều, `H` nằm đúng dưới số `10` |
| 3 | 1 × 1 | In được, không lỗi |
| 4 | Mọi trường hợp | Không có khoảng trắng cuối dòng |

Chuỗi mong đợi cho test 1 (lấy từ backlog):

```
    1 2 3 4 5 6
A   . . X X . .
B   . H H . . .
```

### 8.8. Ghi chú cho PR

Theo template PR, mục "Thuật toán & độ phức tạp" cần bảng thao tác, CTDL, Big-O thời gian và bộ nhớ, cùng phương án thay thế. [G0.04](04-big-o.md) (mục 13) hướng dẫn cách viết và có ghi chú mẫu cho SEAT-01. Phần lý do chọn `Seat[][]` bạn lấy từ bảng 8.1.

### 8.9. Lời giải tham khảo

Chỉ mở khi đã tự code xong và test đã xanh, để **so sánh** chứ không phải để chép.

<details>
<summary>🔑 Phần lõi của <code>SeatMap</code> (chỉ mở sau khi tự làm)</summary>

```java
package io.tickethub.domain;

import io.tickethub.domain.error.InvalidInputException;
import io.tickethub.domain.error.SeatNotFoundException;

/**
 * Sơ đồ ghế của một sự kiện: lưới {@code rows × seatsPerRow}, hàng {@code A} ở chỉ số 0.
 *
 * <p>Bất biến: mọi ô đều có ghế (không có {@code null}) ngay sau khi tạo.
 */
public final class SeatMap {

  private static final int MAX_ROWS = SeatCode.LAST_ROW - SeatCode.FIRST_ROW + 1;

  private final Seat[][] grid;

  /**
   * Tạo sơ đồ với toàn bộ ghế ở trạng thái trống. O(rows × seatsPerRow).
   *
   * @throws InvalidInputException nếu kích thước ngoài giới hạn của {@link SeatCode}
   */
  public SeatMap(int rows, int seatsPerRow) {
    if (rows < 1 || rows > MAX_ROWS) {
      throw new InvalidInputException("Số hàng phải từ 1 đến %d".formatted(MAX_ROWS));
    }
    if (seatsPerRow < 1 || seatsPerRow > SeatCode.MAX_NUMBER) {
      throw new InvalidInputException(
          "Số ghế mỗi hàng phải từ 1 đến %d".formatted(SeatCode.MAX_NUMBER));
    }
    grid = new Seat[rows][seatsPerRow];
    for (int r = 0; r < rows; r++) {
      for (int c = 0; c < seatsPerRow; c++) {
        grid[r][c] = new Seat(new SeatCode((char) (SeatCode.FIRST_ROW + r), c + 1));
      }
    }
  }

  /**
   * Tra ghế theo mã. O(1).
   *
   * @throws SeatNotFoundException nếu mã nằm ngoài sơ đồ
   */
  Seat seat(SeatCode code) {
    // SeatCode đảm bảo row >= 'A' và number >= 1, nên r và c không bao giờ âm
    int r = code.row() - SeatCode.FIRST_ROW;
    int c = code.number() - 1;
    if (r >= grid.length || c >= grid[r].length) {
      throw new SeatNotFoundException(code);
    }
    return grid[r][c];
  }

  /** Trạng thái của một ghế, cho tầng hiển thị. O(1). */
  public SeatStatus statusOf(SeatCode code) {
    return seat(code).status();
  }

  /** Số hàng. */
  public int rows() {
    return grid.length;
  }

  /** Số ghế mỗi hàng (sơ đồ M0 luôn là hình chữ nhật). */
  public int seatsPerRow() {
    return grid[0].length;
  }
}
```

`seat(SeatCode)` để **package-private**: chỉ `Event` (cùng package `domain`) gọi được để đổi trạng thái ghế. Bên ngoài chỉ thấy `statusOf`.

</details>

<details>
<summary>🔑 Phần dựng chuỗi sơ đồ cho SEAT-02 (chỉ mở sau khi tự làm)</summary>

```java
// Trong package io.tickethub.cli
static String render(SeatMap map) {
  int cols = map.seatsPerRow();
  int width = String.valueOf(cols).length(); // 1 chữ số nếu < 10 cột, 2 nếu >= 10
  StringBuilder sb = new StringBuilder("   ");
  for (int n = 1; n <= cols; n++) {
    sb.append(' ').append(padLeft(String.valueOf(n), width));
  }
  sb.append('\n');
  for (int r = 0; r < map.rows(); r++) {
    char row = (char) (SeatCode.FIRST_ROW + r);
    sb.append(row).append("  ");
    for (int n = 1; n <= cols; n++) {
      sb.append(' ').append(padLeft(symbol(map.statusOf(new SeatCode(row, n))), width));
    }
    sb.append('\n');
  }
  return sb.toString();
}

private static String padLeft(String s, int width) {
  return " ".repeat(width - s.length()) + s;
}

private static String symbol(SeatStatus status) {
  return switch (status) {
    case AVAILABLE -> ".";
    case HELD -> "H";
    case BOOKED -> "X";
  };
}
```

Kết quả với 2 × 12, `A10` đang giữ:

```
     1  2  3  4  5  6  7  8  9 10 11 12
A    .  .  .  .  .  .  .  .  .  H  .  .
B    .  .  .  .  .  .  .  .  .  .  .  .
```

</details>

---

## 9. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Quên trừ 1 (ghế số 1 ↔ chỉ số 0) | Lấy nhầm ghế bên cạnh, hoặc `ArrayIndexOutOfBoundsException` ở ghế cuối | Đổi mã ↔ chỉ số ở **một** method, test cả ghế đầu và ghế cuối |
| Tạo `new Seat[r][c]` rồi dùng luôn | Mọi ô là `null` (mục 4.1) | Tạo đủ `Seat` trong constructor; giữ bất biến "không có `null`" |
| Để `ArrayIndexOutOfBoundsException` lọt ra ngoài | Người dùng thấy thông báo kỹ thuật vô nghĩa | Kiểm tra biên, ném `SeatNotFoundException` |
| Trả mảng hoặc danh sách nội bộ ra ngoài | Bên ngoài sửa được trạng thái, vượt mặt `Event` | Trả bản sao, view chỉ đọc, hoặc chỉ trả `SeatStatus` |
| `list.remove(1)` trên `List<Integer>` để xóa giá trị 1 | Gọi nhầm bản theo chỉ số | `remove(Integer.valueOf(1))` |
| Xóa phần tử trong for-each | `ConcurrentModificationException`, hoặc tệ hơn: im lặng bỏ sót | `removeIf` hoặc `Iterator.remove()` |
| `list.get(i)` trong vòng lặp trên `LinkedList` | O(n²) âm thầm (đo: 1,3 giây cho 50.000 phần tử) | Dùng for-each, hoặc dùng `ArrayList` |
| Chọn `LinkedList` vì "chèn xóa nhanh" | Phải đi tìm vị trí O(n), tốn bộ nhớ gấp ~6 lần, chậm vì cache | `ArrayList` mặc định; hàng đợi thì `ArrayDeque` |
| `ArrayList.remove(0)` để làm hàng đợi | O(n) mỗi lần | `ArrayDeque.poll()` |
| `Arrays.asList(...)` rồi `add` | `UnsupportedOperationException` | `new ArrayList<>(Arrays.asList(...))` nếu cần thêm |
| `grid.clone()` để có bản sao độc lập | Chỉ chép mảng ngoài, các hàng vẫn dùng chung | Chép từng hàng: `grid[r].clone()` |
| Duyệt lưới lớn theo cột | Chậm hàng chục lần vì cache (mục 4.3) | Hàng ở vòng ngoài, cột ở vòng trong |

---

## 10. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Vì sao truy cập phần tử mảng theo chỉ số là O(1)?</summary>

Vì các phần tử nằm **liền nhau** và **rộng bằng nhau**, nên địa chỉ của phần tử i tính được bằng một công thức: `địa chỉ đầu + i × kích thước phần tử`. Không cần duyệt. Nên nói thêm: với mảng đối tượng trong Java, ô chứa **tham chiếu** cùng kích thước, nên công thức vẫn đúng; đối tượng thật nằm chỗ khác.

</details>

<details>
<summary><b>Q2.</b> So sánh <code>ArrayList</code> và <code>LinkedList</code>. Khi nào dùng cái nào?</summary>

`ArrayList`: mảng tự giãn, `get(i)` O(1), thêm cuối O(1) khấu hao, chèn/xóa giữa O(n) do dời phần tử (nhưng dời bằng `arraycopy` rất nhanh). `LinkedList`: danh sách liên kết đôi, thêm/xóa hai đầu O(1), `get(i)` O(n), mỗi phần tử tốn thêm một đối tượng nút (~24 byte).

Trong thực tế gần như luôn chọn `ArrayList`, vì dữ liệu liền nhau tận dụng được cache CPU. Cần hàng đợi hai đầu thì `ArrayDeque`. `LinkedList` chỉ đáng khi bạn thật sự chèn/xóa nhiều ở giữa **trong lúc đang duyệt** bằng `ListIterator`. Điểm cộng: nêu bẫy `get(i)` trong vòng lặp biến thành O(n²).

</details>

<details>
<summary><b>Q3.</b> Đảo ngược một danh sách liên kết đơn. (LeetCode 206)</summary>

Ba con trỏ `prev`, `cur`, `next`; mỗi vòng quay `cur.next` về `prev` rồi tiến lên. O(n) thời gian, O(1) bộ nhớ. Bản đệ quy cũng được nhưng tốn O(n) bộ nhớ ngăn xếp, và có thể `StackOverflowError` với danh sách dài ([G0.04](04-big-o.md), mục 9.2). Lời giải ở Bài 4, mục 7.

</details>

<details>
<summary><b>Q4.</b> Làm sao biết một danh sách liên kết có vòng (nút cuối trỏ ngược về một nút trước đó)? (LeetCode 141)</summary>

Thuật toán **rùa và thỏ** (Floyd): con trỏ chậm đi 1 bước, con trỏ nhanh đi 2 bước. Nếu có vòng, con nhanh sẽ đuổi kịp con chậm bên trong vòng; nếu không, con nhanh gặp `null`. O(n) thời gian, O(1) bộ nhớ. Cách đơn giản hơn là lưu các nút đã thăm vào `HashSet` (O(n) bộ nhớ). Cùng kỹ thuật hai con trỏ với `middle` ở Bài 4.

</details>

<details>
<summary><b>Q5.</b> Duyệt ma trận theo hàng và theo cột cho cùng kết quả. Vì sao tốc độ khác nhau?</summary>

Vì bộ nhớ đệm CPU. Trong Java mỗi hàng là một mảng liền; duyệt theo hàng đọc các ô liền nhau nên mỗi dòng cache nạp vào được dùng hết, và CPU đoán trước được để nạp sẵn. Duyệt theo cột nhảy qua mảng của hàng khác ở mỗi bước, gần như mỗi lần đọc phải nạp một dòng cache mới. Trên máy mình, với `int[4000][4000]`, chênh lệch là hàng chục lần dù Big-O như nhau.

</details>

---

## 11. Ôn tập

### 11.1. Tóm tắt (đọc lại sau 1 ngày)

- Mảng: phần tử **liền nhau, rộng bằng nhau** → `a[i]` là O(1) nhờ công thức địa chỉ. Kích thước cố định; chèn/xóa giữa O(n).
- Mảng đối tượng chứa **tham chiếu**; ô chưa gán là `null`.
- `Seat[][]` là **mảng của các mảng**. `new Seat[r][c]` chỉ toàn `null`. Duyệt theo hàng nhanh hơn theo cột nhờ cache.
- Mã ghế ↔ chỉ số: `row - 'A'`, `number - 1`; ngược lại `(char) ('A' + r)`, `c + 1`. Đổi ở **một** chỗ.
- `ArrayList` = mảng + `size`; giãn ×1,5 (OpenJDK), `add` O(1) khấu hao; `remove(0)` O(n); xóa xong gán `null`.
- `LinkedList`: O(1) ở hai đầu nhưng `get(i)` O(n), ~24 byte mỗi nút, chậm vì cache. Mặc định dùng `ArrayList`; hàng đợi dùng `ArrayDeque`.
- SEAT-01: `Seat[][]` tạo đủ ghế trong constructor, kiểm tra cận trên, ném `SeatNotFoundException`, không lộ lưới. SEAT-02: in ở tầng `cli`, `StringBuilder`, căn lề theo số chữ số.

### 11.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Công thức địa chỉ của `a[i]`? | đầu mảng + i × kích thước phần tử |
| `new Seat[3][4]` tạo bao nhiêu mảng, bao nhiêu `Seat`? | 4 mảng, 0 `Seat` |
| `grid.length` và `grid[0].length` là gì? | Số hàng; số ghế mỗi hàng |
| Ghế `C7` ở ô nào? | `grid[2][6]` |
| `ArrayList` giãn thế nào? | old + old/2; lần `add` đầu cấp 10 |
| Vì sao `remove` của `ArrayList` gán `null` vào ô cuối? | Để garbage collector thu hồi được đối tượng đã xóa |
| `list.remove(1)` trên `List<Integer>` xóa gì? | Phần tử ở **vị trí** 1 |
| `LinkedList.get(i)` tốn bao nhiêu? | O(n), đi từ đầu gần hơn |
| Hàng đợi FIFO nên dùng gì? | `ArrayDeque` |
| SEAT-01 vượt biên thì ném gì? | `SeatNotFoundException` |

### 11.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, hãy giải thích cho một người chưa học lập trình: **"Vì sao máy tính tìm ra ghế C7 ngay lập tức mà không phải xem từng ghế, và vì sao cách đó không dùng được cho trò truy tìm kho báu?"** Nếu bạn dùng được ví dụ "con phố có lô đất bằng nhau", là bạn đã hiểu bài.

### 11.4. Luyện thêm (LeetCode, xếp từ dễ đến khó)

| Bài | Ý chính | Liên hệ |
|---|---|---|
| 283 Move Zeroes | Dời phần tử tại chỗ trong mảng | Mục 3.5 |
| 206 Reverse Linked List | Ba con trỏ | Bài 4 |
| 876 Middle of the Linked List | Hai con trỏ nhanh/chậm | Bài 4 |
| 141 Linked List Cycle | Rùa và thỏ | Q4 |
| 36 Valid Sudoku | Lưới 2 chiều, đổi chỉ số | Mục 4.2 |
| 54 Spiral Matrix | Duyệt lưới, quản lý biên | Mục 4 |
| 48 Rotate Image | Biến đổi lưới tại chỗ | Mục 4 |

## Đọc thêm

- *Grokking Algorithms* (Aditya Bhargava), chương 2: so sánh mảng và danh sách liên kết bằng hình vẽ.
- *Algorithms* (Sedgewick & Wayne, bản 4), mục 1.3 (danh sách liên kết, mảng tự giãn) và mục 1.4 (mô hình bộ nhớ của đối tượng Java).
- *Introduction to Algorithms* (CLRS), chương 10 "Elementary Data Structures": danh sách liên kết, cài stack và queue bằng mảng.
- Mã nguồn OpenJDK `java.util.ArrayList` (các method `grow`, `add(int, E)`, `fastRemove`) và `java.util.LinkedList` (method `node(int)`): đọc sau mục 5 và 6.
- Ulrich Drepper, *What Every Programmer Should Know About Memory* (2007): tài liệu kinh điển về cache CPU, đọc phần 3 và 6 nếu muốn hiểu sâu mục 3.4 và 4.3.
- visualgo.net/en/list: xem danh sách liên kết chạy dạng hoạt hình.
