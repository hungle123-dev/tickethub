# G0.04 — Độ phức tạp thuật toán (Big-O)

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (Sprint 2) |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1–2 giờ |
| **Cần biết trước** | Vòng lặp, mảng, `List`/`Map` cơ bản trong [G0.01](01-java-hien-dai.md) |
| **Dùng cho** | **Mọi story SEAT** (PR phải ghi Big-O), bắt đầu từ **SEAT-01** · M8 đo tải |
| **Roadmap** | GĐ0 — Độ phức tạp thuật toán: Big-O về thời gian và bộ nhớ |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Đếm số bước** của một đoạn Java thật (vòng lặp đơn, lồng nhau, chia đôi) và rút ra Big-O của nó.
2. Giải thích Big-O **nói gì và không nói gì**: vì sao được bỏ hằng số, và khi nào hằng số lại quan trọng.
3. Phân biệt **tốt nhất / trung bình / xấu nhất / khấu hao**, và chứng minh `ArrayList.add` là O(1) khấu hao bằng cách đếm số lần chép.
4. Tính **độ phức tạp bộ nhớ**, kể cả bộ nhớ ngăn xếp (call stack) mà đệ quy dùng ngầm.
5. **Ước lượng** một thuật toán có chạy kịp không, chỉ từ n, bằng quy tắc xấp xỉ "khoảng 10⁸ bước đơn giản mỗi giây".
6. **Phát hiện vòng lặp ẩn** trong method thư viện (`contains`, `remove(0)`, `+=` trên `String`...).
7. Viết mục **"Thuật toán & độ phức tạp"** trong PR TicketHub sao cho người review kiểm tra được.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Trực giác ──► 3. Đếm bước ──► 4. Định nghĩa
                                                       │
 8. Khấu hao ◄── 7. Tốt/TB/xấu ◄── 6. Ước lượng ◄── 5. Bảng tăng trưởng
     │
     ▼
 9. Bộ nhớ ──► 10. Vòng lặp ẩn ──► 11. Big-O không nói hết ──► 12. Luyện tập
                                                                    │
         16. Ôn tập ◄── 15. Phỏng vấn ◄── 14. Sai lầm ◄── 13. Áp dụng TicketHub
```

---

## 1. Bài toán: cùng một chức năng, chạy tốt hôm nay, sập ngày mai

### 1.1. Tình huống

Bạn đang làm SEAT-01. Lệnh `seat hold <eventId> A1 A2` cần tìm ghế theo mã. Cách đầu tiên ai cũng nghĩ ra là lưu ghế trong một danh sách và duyệt tìm:

```java
Seat find(List<Seat> seats, SeatCode code) {
  for (Seat s : seats) {
    if (s.code().equals(code)) {
      return s;
    }
  }
  return null;
}
```

Bạn chạy thử với **Rock Night**: 10 hàng × 20 ghế = 200 ghế. Kết quả hiện ra tức thì. Test xanh. Mọi thứ ổn.

Giờ hình dung mốc M8: TicketHub bán vé cho một **sân vận động 50.000 ghế**, giờ mở bán có **1.000 lệnh tra ghế mỗi giây**. Đoạn code trên còn ổn không?

### 1.2. Thử trả lời bằng đồng hồ: vì sao không đủ

Cách "ngây thơ" là bấm giờ: "trên máy mình mất 0,002 ms, vậy là nhanh". Câu trả lời này có ba lỗ hổng:

- **Nó phụ thuộc máy.** Laptop của bạn, máy CI, và server thật cho ra ba con số khác nhau.
- **Nó phụ thuộc dữ liệu.** Ghế `A1` nằm đầu danh sách, tìm thấy ngay. Ghế cuối cùng thì phải đi hết danh sách.
- **Nó chỉ nói về n = 200.** Con số đo ở 200 ghế **không cho biết gì** về 50.000 ghế, trừ khi bạn biết thời gian tăng **theo quy luật nào** khi n tăng.

Thứ ta thật sự cần là một câu trả lời không phụ thuộc máy:

> **"Khi dữ liệu tăng gấp đôi, khối lượng công việc tăng bao nhiêu lần?"**

Big-O là ngôn ngữ để trả lời câu hỏi đó.

---

## 2. Trực giác: ba cách tìm một người

Bạn cần tìm bạn Minh trong một lớp học.

| Cách tìm | Lớp 40 người | Lớp 80 người | Khi lớp gấp đôi |
|---|---|---|---|
| **Sổ điểm danh chưa sắp xếp:** đọc từng tên từ trên xuống | tối đa 40 lần nhìn | tối đa 80 lần | việc **gấp đôi** |
| **Danh sách theo ABC:** mở giữa, xem "Minh" nằm nửa trước hay nửa sau, lặp lại với nửa đó | tối đa 6 lần | tối đa 7 lần | việc **thêm 1 bước** |
| **Biết số thứ tự** ("Minh là số 17"): đi thẳng tới chỗ ngồi số 17 | 1 lần | 1 lần | việc **không đổi** |

Ba cách này là ba "hình dạng tăng trưởng" bạn sẽ gặp nhiều nhất:

- Cách 1 là **O(n)**, tuyến tính: việc tỉ lệ thuận với số người.
- Cách 2 là **O(log n)**, logarit: mỗi bước loại được một nửa, nên gấp đôi dữ liệu chỉ thêm một bước.
- Cách 3 là **O(1)**, hằng số: không phụ thuộc số người.

Hàm `find` ở mục 1 chính là cách 1. Với 50.000 ghế nó có thể phải nhìn 50.000 lần cho **một** lệnh. Ở [G0.05](05-mang-danh-sach.md) bạn sẽ biến nó thành cách 3 bằng mảng 2 chiều.

---

## 3. Đếm bước trên code thật

Trước khi học định nghĩa, hãy tự tay đếm. Big-O chỉ là cách viết gọn kết quả của việc đếm này.

### 3.1. "Một bước" là gì?

Một **bước** là một thao tác tốn thời gian **cố định, không phụ thuộc n**: một phép so sánh, một phép gán, một lần đọc `a[i]`, một lần gọi `s.code()`. Ta không cần biết mỗi bước tốn bao nhiêu nano giây. Ta chỉ đếm **số bước thay đổi thế nào theo n**.

Thường ta chỉ đếm **thao tác chủ đạo** (thao tác lặp nhiều nhất, ví dụ phép so sánh trong vòng tìm kiếm), vì các thao tác khác tỉ lệ với nó.

### 3.2. Ví dụ A: tìm ghế trong danh sách

```java
for (Seat s : seats) {               // lặp tối đa n lần
  if (s.code().equals(code)) {       // 1 phép so sánh mỗi vòng  ← thao tác chủ đạo
    return s;
  }
}
```

Đếm số phép so sánh (đã chạy thử bằng bộ đếm):

| Tình huống | n = 200 | n = 50.000 |
|---|---|---|
| Ghế cần tìm đứng **đầu** danh sách | 1 | 1 |
| Ghế cần tìm đứng **cuối** | 200 | 50.000 |
| Ghế **không có** trong danh sách | 200 | 50.000 |

Trường hợp xấu nhất tốn đúng n phép so sánh. Ta nói hàm này **O(n)**.

### 3.3. Ví dụ B: đếm ghế trống trên lưới

```java
int countAvailable(Seat[][] grid) {
  int count = 0;
  for (Seat[] row : grid) {          // r hàng
    for (Seat seat : row) {          // c ghế mỗi hàng
      if (seat.isAvailable()) {      // r × c lần
        count++;
      }
    }
  }
  return count;
}
```

Vòng ngoài chạy r lần, mỗi lần vòng trong chạy c lần, tổng **r × c** lần kiểm tra. Rock Night: 10 × 20 = 200.

Viết là **O(r·c)**. Đừng vội viết O(n²): r và c là **hai đại lượng khác nhau**. Một sân 2 hàng × 25.000 ghế và một sân 25.000 hàng × 2 ghế đều có r·c = 50.000. Nếu đặt n = r·c là tổng số ghế thì hàm này là O(n), tức tuyến tính theo số ghế, không phải bình phương.

### 3.4. Ví dụ C: kiểm tra trùng mã ghế bằng cách so từng cặp

Khách gõ `seat hold E1 A1 A2 A1`. Trước khi giữ ghế, ta muốn biết danh sách có mã nào lặp lại không.

```java
boolean hasDuplicate(List<SeatCode> codes) {
  int n = codes.size();
  for (int i = 0; i < n; i++) {
    for (int j = i + 1; j < n; j++) {               // chỉ so với các phần tử SAU i
      if (codes.get(i).equals(codes.get(j))) {
        return true;
      }
    }
  }
  return false;
}
```

Đếm số phép so sánh khi không có mã trùng (xấu nhất), với n = 4:

```
i = 0: so với j = 1, 2, 3   → 3 phép
i = 1: so với j = 2, 3      → 2 phép
i = 2: so với j = 3         → 1 phép
i = 3: không còn j          → 0 phép
                        tổng: 6 = 4·3/2
```

Tổng quát: (n−1) + (n−2) + … + 1 + 0 = **n(n−1)/2**. Kết quả đếm thật:

| n | Số phép so sánh n(n−1)/2 |
|---|---|
| 4 | 6 |
| 10 | 45 |
| 200 | 19.900 |
| 50.000 | 1.249.975.000 |

n(n−1)/2 = 0,5n² − 0,5n. Số hạng lớn nhất là n², nên đây là **O(n²)**. Chú ý: dù vòng trong "chỉ chạy một nửa", nó vẫn là O(n²). Một nửa của n² vẫn tăng **gấp 4** khi n gấp đôi.

> 💬 Với yêu cầu giữ ghế ở M0, n là số ghế trong **một** lệnh (vài ghế), nên O(n²) ở đây không gây hại gì. Đây là lý do Big-O luôn phải đi kèm câu hỏi **"n là gì, và lớn cỡ nào?"**. [G0.07](07-hash-map-set.md) sẽ làm việc này trong O(n) bằng `HashSet`.

### 3.5. Ví dụ D: mỗi bước chia đôi

```java
/** Tìm target trong mảng ĐÃ SẮP XẾP tăng dần. Trả về chỉ số, hoặc -1. */
int binarySearch(int[] a, int target) {
  int lo = 0;
  int hi = a.length - 1;
  while (lo <= hi) {
    int mid = (lo + hi) >>> 1;       // điểm giữa
    if (a[mid] == target) {
      return mid;
    } else if (a[mid] < target) {
      lo = mid + 1;                  // bỏ nửa trái
    } else {
      hi = mid - 1;                  // bỏ nửa phải
    }
  }
  return -1;
}
```

Mỗi vòng loại đi **một nửa** vùng tìm kiếm. Với n = 8 trong trường hợp xấu nhất:

```
vùng còn lại:  8 phần tử → 4 → 2 → 1 → hết
số vòng:            1     2   3   4
```

Câu hỏi "chia đôi bao nhiêu lần thì còn 1?" có đáp án là **log₂ n**. Đó là toàn bộ ý nghĩa của "log" trong Big-O. Số vòng tối đa đếm thật là ⌊log₂ n⌋ + 1:

| n | Số vòng tối đa |
|---|---|
| 8 | 4 |
| 1.000 | 10 |
| 1.000.000 | 20 |

Một triệu phần tử mà chỉ cần 20 lần so sánh. Hàm này là **O(log n)**. Cơ số của log không quan trọng trong Big-O, vì log₂ n và log₁₀ n chỉ khác nhau một **hằng số nhân** (log₂ n ≈ 3,32 × log₁₀ n), mà hằng số thì bị bỏ (mục 4).

Cùng hình dạng đó, một vòng lặp mà biến chạy **nhân đôi** cũng là O(log n):

```java
int steps = 0;
for (int i = 1; i < n; i *= 2) {   // i = 1, 2, 4, 8, ...
  steps++;
}
// n = 1.000 → 10 vòng; n = 1.000.000 → 20 vòng; n = 1.000.000.000 → 30 vòng
```

> ✅ **Tự kiểm tra 3:** đoạn sau tốn bao nhiêu lần `count++` khi n = 4? Big-O là gì?
> ```java
> for (int i = 0; i < n; i++)
>   for (int j = i; j < n; j++)
>     count++;
> ```
> <details><summary>Đáp án</summary>Khác ví dụ C ở chỗ j bắt đầu từ i (không phải i + 1). Với n = 4: 4 + 3 + 2 + 1 = 10 lần. Tổng quát n(n+1)/2, nên vẫn là <b>O(n²)</b>. (Kiểm chứng: n = 100 cho 5.050 lần.)</details>

---

## 4. Định nghĩa chính xác

### 4.1. Big-O là một **cận trên**

Gọi f(n) là số bước thuật toán chạy với dữ liệu kích thước n. Ta viết

> **f(n) = O(g(n))** nếu tồn tại một hằng số c > 0 và một ngưỡng n₀ sao cho **f(n) ≤ c · g(n) với mọi n ≥ n₀**.

Dịch ra lời: "khi n đủ lớn, f không tăng nhanh hơn g, sai khác tối đa một hằng số nhân".

Ví dụ: một hàm tốn f(n) = 3n + 5 bước. Chọn c = 4, n₀ = 5: với n ≥ 5 thì 3n + 5 ≤ 3n + n = 4n. Vậy **3n + 5 = O(n)**.

Hai chi tiết trong định nghĩa giải thích luôn hai quy tắc bạn sẽ dùng hằng ngày:

- **"Tồn tại hằng số c"** cho phép **bỏ hằng số nhân**: 3n, 100n hay n/2 đều là O(n).
- **"Với mọi n ≥ n₀"** nghĩa là chỉ quan tâm khi n **lớn**: số hạng nhỏ (như +5) bị nuốt mất.

### 4.2. Vì sao được bỏ số hạng nhỏ: nhìn bằng số

Giả sử một thuật toán tốn 3n² + 100n + 500 bước. Phần 3n² chiếm bao nhiêu trong tổng?

| n | Tổng số bước | Phần 3n² chiếm |
|---|---|---|
| 10 | 1.800 | 16,7% |
| 100 | 40.500 | 74,1% |
| 1.000 | 3.100.500 | 96,8% |
| 10.000 | 301.000.500 | 99,7% |

Khi n nhỏ, số hạng 100n và 500 còn đáng kể. Khi n lớn, n² **lấn át** tất cả. Big-O mô tả hành vi khi n lớn, nên viết gọn là **O(n²)**.

> 💬 **Nói thật:** khi n nhỏ (như số ghế trong một lệnh giữ), chính những số hạng bị bỏ lại quyết định tốc độ. Big-O là công cụ cho câu hỏi "khi dữ liệu lớn lên thì sao", không phải công cụ so tốc độ ở n = 10 (xem mục 11).

### 4.3. Năm quy tắc tính nhanh

| # | Quy tắc | Ví dụ |
|---|---|---|
| 1 | **Tuần tự thì cộng**, rồi giữ số hạng lớn nhất | Một vòng O(n) rồi một vòng O(n²): O(n + n²) = O(n²) |
| 2 | **Lồng nhau thì nhân** | Vòng n lần, bên trong làm việc O(m): O(n·m) |
| 3 | **Bỏ hằng số** | O(2n) = O(n); O(n/2) = O(n) |
| 4 | **Hai đầu vào khác nhau thì giữ hai biến** | Duyệt r hàng × c cột: O(r·c), không phải O(n²) |
| 5 | **Gọi method thì cộng chi phí của method đó** | Gọi `list.contains(x)` (O(m)) trong vòng n lần: O(n·m) |

Quy tắc 5 là chỗ người mới hay sót nhất. Mục 10 dành riêng cho nó.

### 4.4. O, Ω, Θ: ba ký hiệu anh em

| Ký hiệu | Nghĩa | Ví dụ với tìm kiếm tuyến tính |
|---|---|---|
| **O(g)** (Big-O) | Cận **trên**: không tăng nhanh hơn g | O(n) đúng. O(n²) cũng **đúng về toán**, nhưng vô dụng |
| **Ω(g)** (Big-Omega) | Cận **dưới**: không tăng chậm hơn g | Trường hợp xấu nhất là Ω(n) |
| **Θ(g)** (Big-Theta) | **Chặt**: vừa O vừa Ω | Trường hợp xấu nhất là Θ(n) |

Trong công việc hằng ngày (PR, phỏng vấn, tài liệu), người ta nói "Big-O" nhưng thường **ngầm hiểu là cận chặt**: "tìm kiếm tuyến tính là O(n)" nghĩa là đúng cỡ n, không ít hơn. Khi viết PR, hãy ghi cận chặt nhất bạn biết. Ghi O(n²) cho một hàm O(n) thì không sai về toán, nhưng làm người review hiểu nhầm.

---

## 5. Bảng tăng trưởng: cảm giác về con số

Bảng dưới đây là số bước (làm tròn) của từng lớp độ phức tạp. Các con số đã được tính lại bằng chương trình.

| Big-O | Tên gọi | n = 10 | n = 100 | n = 1.000 | n = 1.000.000 | Ví dụ |
|---|---|---|---|---|---|---|
| O(1) | hằng số | 1 | 1 | 1 | 1 | `a[i]`, `HashMap.get` (trung bình) |
| O(log n) | logarit | ~3 | ~7 | ~10 | ~20 | Tìm nhị phân, `PriorityQueue.offer` |
| O(n) | tuyến tính | 10 | 100 | 1.000 | 10⁶ | Duyệt danh sách một lần |
| O(n log n) | "n log n" | ~33 | ~664 | ~10⁴ | ~2·10⁷ | `List.sort`, merge sort |
| O(n²) | bình phương | 100 | 10⁴ | 10⁶ | 10¹² | So từng cặp |
| O(2ⁿ) | mũ | 1.024 | ~1,3·10³⁰ | ~10³⁰¹ | (không viết nổi) | Thử mọi tập con |
| O(n!) | giai thừa | 3.628.800 | (khổng lồ) | | | Thử mọi hoán vị |

Hai điều cần thấy từ bảng:

- **Giữa O(n log n) và O(n²) là một vực thẳm.** Ở n = 10⁶, một bên là 2·10⁷ bước (dưới 1 giây), bên kia là 10¹² bước (hàng giờ, xem mục 6).
- **O(log n) gần như O(1)** trong thực tế: từ một nghìn lên một triệu phần tử, log chỉ tăng từ 10 lên 20.

Thứ tự cần thuộc lòng:

```
O(1) < O(log n) < O(n) < O(n log n) < O(n²) < O(n³) < O(2ⁿ) < O(n!)
```

---

## 6. Ước lượng thời gian chạy chỉ từ n

### 6.1. Quy tắc xấp xỉ: khoảng 10⁸ bước đơn giản mỗi giây

Một quy tắc ngón tay cái hay dùng: **một luồng CPU làm được cỡ 10⁸ "bước đơn giản" mỗi giây**. Đây là con số **xấp xỉ, sai được tới 10 lần mỗi phía**, vì "một bước" có thể rẻ hoặc đắt rất khác nhau. Mình đo thử trên máy mình (JDK 21, chạy lặp nhiều lần, lấy kết quả tốt nhất):

| Loại bước | Đo được (xấp xỉ) |
|---|---|
| So sánh hai `int` trong vòng lặp chặt | khoảng 10⁹ lần/giây |
| So sánh hai `record` bằng `equals` khi duyệt `List` | khoảng 2·10⁸ lần/giây |
| `HashMap.get` với khóa là `record` | khoảng 2·10⁷ đến 5·10⁷ lần/giây |

Máy bạn sẽ cho số khác. Điều quan trọng là **cỡ** (bậc lũy thừa của 10), và 10⁸ nằm giữa khoảng đó. Dùng nó để trả lời nhanh câu hỏi "**có kịp không**", không phải để hứa hẹn số mili giây.

### 6.2. Bảng tra: n tối đa để chạy trong khoảng 1 giây

Từ quy tắc 10⁸, suy ra kích thước n lớn nhất mà mỗi lớp còn chạy được trong cỡ 1 giây:

| Big-O | n tối đa (xấp xỉ) | Kiểm tra |
|---|---|---|
| O(n) | ~10⁸ | 10⁸ bước |
| O(n log n) | ~5·10⁶ | 5·10⁶ × 22 ≈ 1,1·10⁸ |
| O(n²) | ~10⁴ | 10⁸ bước |
| O(n³) | ~500 | 1,25·10⁸ |
| O(2ⁿ) | ~27 | 2²⁷ ≈ 1,3·10⁸ |
| O(n!) | ~11 | 11! ≈ 4·10⁷; 12! ≈ 4,8·10⁸ |

Bảng này dùng **theo chiều ngược lại** cũng rất hay: nhìn n là đoán được thuật toán cần phải tốt cỡ nào. n = 50.000 thì O(n²) (2,5·10⁹ bước) đã quá chậm cho một thao tác cần trả lời ngay.

### 6.3. Áp dụng vào câu hỏi ở mục 1

Sân 50.000 ghế, 1.000 lệnh tra ghế mỗi giây:

- **Duyệt danh sách O(n):** xấu nhất 50.000 × 1.000 = **5·10⁷ phép so sánh mỗi giây**. Với tốc độ đo được ở trên (cỡ 2·10⁸/giây) là khoảng một phần tư thời gian của một lõi CPU, **chỉ để tìm ghế**, chưa làm gì khác. Lượng truy cập tăng gấp 4 là hết một lõi.
- **Tra theo chỉ số O(1):** 1.000 bước mỗi giây. Không đáng kể.
- **Kiểm tra trùng bằng so từng cặp O(n²)** trên toàn bộ 50.000 ghế: 1,25·10⁹ phép so sánh, khoảng **12 giây** theo quy tắc 10⁸. Không chấp nhận được.

> 💬 **Nói thật:** ở M0, Rock Night chỉ có 200 ghế. Duyệt danh sách vẫn chạy tức thì. Ta vẫn chọn O(1) cho SEAT-01 vì (1) backlog yêu cầu, (2) cách O(1) ở đây **không khó hơn** cách O(n), và (3) đến M8 bạn sẽ đo tải thật. Khi cách nhanh hơn không làm code khó đọc hơn, không có lý do gì để chọn cách chậm.

### 6.4. Thí nghiệm nhân đôi: tự kiểm chứng Big-O bằng đồng hồ

Đồng hồ không cho biết Big-O, nhưng **tỉ số** giữa hai lần đo thì có. Nếu n gấp đôi mà thời gian:

- gấp **~2** lần → O(n),
- gấp **~4** lần → O(n²),
- gấp **~8** lần → O(n³),
- chỉ tăng **một chút** → O(log n) hoặc O(1).

Đây là kết quả một lần chạy chương trình ở Bài 5 (mục 12) trên máy mình. Máy bạn sẽ ra số mili giây khác, nhưng **tỉ số** sẽ tương tự:

```
O(n²) countDuplicatePairs:
  n = 10,000       13.3 ms
  n = 20,000       62.6 ms   x4.7
  n = 40,000      273.3 ms   x4.4
  n = 80,000     1249.5 ms   x4.6
O(n) countEqual:
  n = 10,000,000        3.2 ms
  n = 20,000,000        7.5 ms   x2.3
  n = 40,000,000       12.9 ms   x1.7
  n = 80,000,000       33.6 ms   x2.6
```

Tỉ số không tròn trịa 2 và 4. Lý do: JIT (trình biên dịch lúc chạy của JVM) tối ưu code dần dần, bộ nhớ đệm CPU, garbage collector (bộ dọn rác của JVM, thỉnh thoảng tạm dừng chương trình để thu hồi bộ nhớ), và các chương trình khác trên máy. Đo thật thì luôn nhiễu. Vì vậy: chạy nhiều lần, lấy giá trị tốt nhất, và nhìn **xu hướng** chứ không nhìn từng con số. Khi cần đo nghiêm túc (M8), người ta dùng công cụ chuyên dụng như **JMH**.

---

## 7. Tốt nhất, trung bình, xấu nhất

Ví dụ A (mục 3.2) cho thấy cùng một hàm, số bước phụ thuộc **dữ liệu cụ thể**:

| Trường hợp | Khi nào | Số phép so sánh |
|---|---|---|
| **Tốt nhất** (best case) | Ghế cần tìm đứng đầu | 1 |
| **Trung bình** (average case) | Ghế nằm ở vị trí ngẫu nhiên, mọi vị trí như nhau | (n + 1)/2, vẫn là O(n) |
| **Xấu nhất** (worst case) | Ghế đứng cuối, hoặc không có | n |

Nên ghi trường hợp nào?

- **Mặc định là xấu nhất.** Nó là một **lời hứa**: "không bao giờ chậm hơn mức này". Hệ thống bán vé phải chịu được giờ cao điểm, không phải giờ vắng.
- **Trung bình** chỉ có ý nghĩa khi bạn **nói rõ giả định** về dữ liệu. Ví dụ kinh điển: `HashMap.get` là O(1) **trung bình**, với giả định hàm băm rải đều. Nếu kẻ xấu cố tình gửi các khóa va chạm, nó có thể tệ hơn nhiều ([G0.07](07-hash-map-set.md) giải thích Java đã phòng chuyện này thế nào).
- **Tốt nhất** gần như vô dụng: thuật toán nào cũng có một đầu vào "may mắn". Đừng ghi best case vào PR.

> ✅ **Tự kiểm tra 7:** "Tìm kiếm tuyến tính trung bình tốn n/2 bước, nên nó là O(n/2), nhanh gấp đôi O(n)." Câu này sai ở đâu?
> <details><summary>Đáp án</summary>O(n/2) = O(n), vì Big-O bỏ hằng số nhân. "Trung bình nhanh gấp đôi xấu nhất" là đúng về <b>số bước</b>, nhưng cả hai vẫn cùng <b>hình dạng tăng trưởng</b>: n gấp đôi thì việc gấp đôi.</details>

---

## 8. Phân tích khấu hao: vì sao `ArrayList.add` là O(1)

### 8.1. Vấn đề

Mảng Java có **kích thước cố định** ([G0.05](05-mang-danh-sach.md)). Vậy `ArrayList` "tự giãn" bằng cách nào? Khi mảng bên trong đầy, nó tạo **mảng mới lớn hơn** rồi **chép toàn bộ** phần tử cũ sang. Lần `add` đó tốn O(n).

Vậy tại sao tài liệu Java lại nói `add` "chạy trong thời gian hằng số khấu hao" (*amortized constant time*)?

### 8.2. Xem thật: sức chứa tăng thế nào

Trong mã nguồn OpenJDK 21, `ArrayList.grow` tính sức chứa mới bằng `oldCapacity + (oldCapacity >> 1)`, tức **tăng 50%** (`>> 1` là chia đôi lấy phần nguyên). Mảng ban đầu rỗng, đến lần `add` đầu tiên mới cấp 10 ô.

Mình đã đọc sức chứa thật của một `ArrayList` qua reflection (cơ chế của Java cho phép đọc cả trường `private` lúc chạy, chỉ dùng để quan sát) trong khi `add` lần lượt 200 phần tử:

```
add #1   → sức chứa 10
add #11  → 15     (chép 10 phần tử)
add #16  → 22     (chép 15)
add #23  → 33     (chép 22)
add #34  → 49     (chép 33)
add #50  → 73     (chép 49)
add #74  → 109    (chép 73)
add #110 → 163    (chép 109)
add #164 → 244    (chép 163)
```

Hầu hết các lần `add` chỉ ghi vào một ô trống: O(1). Thỉnh thoảng mới có một lần đắt.

### 8.3. Đếm tổng số lần chép

Câu hỏi đúng không phải "một lần `add` tốn bao nhiêu" mà là "**n lần `add` tốn tổng cộng bao nhiêu**". Mình mô phỏng ba chiến lược tăng sức chứa và đếm tổng số phần tử bị chép:

| Số lần `add` (n) | Tăng 50% (như JDK) | Tăng gấp đôi | Mỗi lần thêm 10 ô |
|---|---|---|---|
| 25 | 47 | 30 | 30 |
| 1.000 | 2.456 | 1.270 | 49.500 |
| 1.000.000 | 2.430.972 | 1.310.710 | **49.999.500.000** |

Với tăng 50%, một triệu lần `add` chỉ tốn khoảng 2,4 triệu lần chép, tức **khoảng 2,4 lần chép cho mỗi `add`**, một hằng số. Còn chiến lược "mỗi lần thêm 10 ô" tốn gần 5·10¹⁰ lần chép, tức **O(n²)** tổng cộng.

### 8.4. Vì sao tăng theo **tỉ lệ** thì tổng chỉ là O(n)?

Nhìn ngược từ lần giãn cuối. Với n = 1.000.000, lần giãn cuối chép 810.325 phần tử (sức chứa cũ). Các lần trước đó, mỗi lần chép khoảng **2/3** lần sau:

```
tổng chép ≈ 810.325 × (1 + 2/3 + 4/9 + 8/27 + ...)
          = 810.325 × 3          (tổng cấp số nhân 1/(1 − 2/3) = 3)
          ≈ 2.430.975
```

Khớp với con số đếm được (2.430.972). Vì sức chứa cũ luôn nhỏ hơn n, tổng số lần chép **luôn dưới 3n**. Chia đều cho n lần `add`, mỗi lần gánh **không quá 3 lần chép**, tức O(1).

Còn "mỗi lần thêm 10 ô" thì các lần chép là 10, 20, 30, …, n, tổng cỡ n²/20. Cộng thêm một **lượng cố định** thì không đủ; phải **nhân** theo tỉ lệ.

### 8.5. Ví dụ đời thường: trả góp

Hình dung mỗi lần `add` bạn bỏ **3 xu** vào một con heo đất: 1 xu trả cho việc ghi phần tử, 2 xu để dành. Khi mảng đầy và phải chép, tiền để dành từ các lần `add` kể từ lần giãn trước **luôn đủ** trả cho việc chép. Không bao giờ phải "vay". Đó là ý tưởng của **phân tích khấu hao** (amortized analysis): xét tổng chi phí của **cả một dãy** thao tác, rồi chia đều.

### 8.6. Khấu hao **không phải** trung bình

Hai khái niệm này hay bị nhầm:

| | Trung bình (average) | Khấu hao (amortized) |
|---|---|---|
| Dựa vào | Giả định về **phân bố dữ liệu** (xác suất) | **Không** giả định gì |
| Đảm bảo | "Thường thì nhanh" | "Bất kỳ dãy n thao tác nào cũng tốn tổng ≤ c·n" |
| Một thao tác lẻ có thể chậm? | Có | Có, nhưng hiếm và được "trả trước" |

Hệ quả thực tế: **một lần `add` riêng lẻ vẫn có thể tốn O(n)**. Với danh sách 10 triệu phần tử, lần giãn đó chép hàng triệu tham chiếu. Nếu bạn biết trước kích thước, cấp luôn sức chứa: `new ArrayList<>(expectedSize)`. Ví dụ, khi dựng sơ đồ ghế bạn biết chính xác r·c.

Bạn sẽ gặp lại khấu hao ở [G0.09](09-heap.md) (xóa lười trong heap) và [G0.06](06-stack-queue.md) (hàng đợi làm từ hai stack).

---

## 9. Độ phức tạp bộ nhớ

Big-O dùng được cho **bộ nhớ** y như cho thời gian: bộ nhớ **thêm** tăng thế nào khi n tăng. Thường ta chỉ tính **bộ nhớ phụ** (auxiliary space), không tính dữ liệu đầu vào.

| Đoạn code | Bộ nhớ phụ | Vì sao |
|---|---|---|
| Tính tổng một mảng bằng một biến `sum` | O(1) | Vài biến, không phụ thuộc n |
| `new ArrayList<>(seats)` (sao chép) | O(n) | Một mảng mới n ô |
| Kiểm tra trùng bằng `HashSet` | O(n) | Tập hợp có thể chứa tới n phần tử |
| Sơ đồ ghế `Seat[r][c]` | O(r·c) | Mỗi ghế một ô và một đối tượng `Seat` |

### 9.1. Đánh đổi thời gian lấy bộ nhớ

Kiểm tra trùng mã ghế có hai cách:

| Cách | Thời gian | Bộ nhớ phụ |
|---|---|---|
| So từng cặp (ví dụ C) | O(n²) | O(1) |
| Bỏ từng mã vào `HashSet`, gặp mã đã có là trùng | O(n) trung bình | O(n) |

Đây là đánh đổi phổ biến nhất trong nghề: **dùng thêm bộ nhớ để chạy nhanh hơn**. Ở TicketHub, bộ nhớ rẻ hơn thời gian chờ của khách, nên ta thường chọn cách thứ hai. Nhưng hãy **nói ra** đánh đổi đó trong PR.

### 9.2. Bộ nhớ ẩn: ngăn xếp lời gọi (call stack)

Mỗi lần gọi method, JVM cấp một **khung** (frame) trên ngăn xếp lời gọi để chứa tham số và biến cục bộ. Khung được thu hồi khi method trả về. Đệ quy thì các khung **chồng lên nhau**:

```java
static long sum(int n) {
  return n == 0 ? 0 : n + sum(n - 1);   // n khung chồng lên nhau trước khi trả về
}
```

```
sum(3)
 └─ sum(2)          ← 4 khung cùng tồn tại ở đây
     └─ sum(1)
         └─ sum(0)  → trả 0, rồi lần lượt trả 1, 3, 6
```

Hàm này **không** tạo mảng nào, nhưng vẫn dùng **O(n) bộ nhớ** trên ngăn xếp. Ngăn xếp có giới hạn. Mình chạy thử `sum(1_000_000)` trên JDK 21 với cấu hình mặc định: nó ném `StackOverflowError` sau khoảng **15.000 đến 41.000 tầng** (con số khác nhau giữa các lần chạy, tùy JIT đã biên dịch method hay chưa). Viết lại bằng vòng lặp thì chỉ cần O(1) bộ nhớ và chạy được với n bao nhiêu cũng được.

> Đây là lý do khi làm BFS cho SEAT-09 ([G0.11](11-graph.md)) ta dùng hàng đợi tường minh, và khi DFS trên lưới lớn ta cân nhắc dùng stack tường minh thay vì đệ quy.

---

## 10. Vòng lặp ẩn trong thư viện Java

### 10.1. Bẫy kinh điển

```java
// requested: s mã ghế khách gõ; held: List<SeatCode> có m ghế đang được giữ
for (SeatCode code : requested) {          // s lần
  if (held.contains(code)) {               // contains trên List: duyệt m phần tử!
    throw new SeatNotAvailableException(code, SeatStatus.HELD);
  }
}
```

Nhìn chỉ thấy **một** vòng `for`, nên dễ tưởng O(s). Nhưng `List.contains` bên trong là một vòng lặp so sánh từng phần tử. Tổng là **O(s·m)**. Đổi `held` thành `HashSet` thì mỗi `contains` là O(1) trung bình, tổng còn O(s).

**Quy tắc:** mỗi khi gọi method của thư viện bên trong vòng lặp, hãy hỏi "method này tốn bao nhiêu?".

### 10.2. Bảng tra nhanh các thao tác hay dùng

| Thao tác | Chi phí | Ghi chú |
|---|---|---|
| `array[i]`, `list.get(i)` trên `ArrayList` | O(1) | Tính địa chỉ trực tiếp |
| `ArrayList.add(x)` (thêm cuối) | O(1) khấu hao | Mục 8 |
| `ArrayList.add(i, x)`, `remove(i)` | O(n − i) | Dời các phần tử phía sau; `remove(0)` là O(n) |
| `List.contains`, `indexOf`, `remove(Object)` | O(n) | So từng phần tử bằng `equals` |
| `listA.removeAll(listB)` | O(n·m) | Với mỗi phần tử của A, gọi `B.contains` |
| `LinkedList.get(i)` | O(n) | Phải đi từ đầu hoặc cuối tới ([G0.05](05-mang-danh-sach.md)) |
| `HashMap.get/put`, `HashSet.contains/add` | O(1) trung bình | [G0.07](07-hash-map-set.md) |
| `TreeMap`/`TreeSet` get/put/contains | O(log n) | [G0.08](08-cay-bst.md) |
| `PriorityQueue.offer/poll` · `peek` | O(log n) · O(1) | [G0.09](09-heap.md) |
| `ArrayDeque` push/pop/offer/poll | O(1) khấu hao | [G0.06](06-stack-queue.md) |
| `List.sort`, `Collections.sort`, `stream().sorted()` | O(n log n) | |
| `new ArrayList<>(collection)`, `List.copyOf` | O(n) | Sao chép |
| `str.equals`, `str.contains`, `str.substring` | O(độ dài chuỗi) | Chuỗi cũng là mảng ký tự |
| `s += x` trên `String` trong vòng lặp | O(n²) tổng cộng | Xem dưới |

**Vì sao `+=` trên `String` trong vòng lặp là O(n²)?** `String` bất biến, nên mỗi lần `s += x` tạo một chuỗi **mới** và chép toàn bộ chuỗi cũ sang. Nối n mẩu một ký tự: chép 1 + 2 + … + n = n(n+1)/2 ký tự. `StringBuilder` giữ một mảng ký tự tự giãn (giống `ArrayList`, mục 8), nên nối n lần chỉ tốn O(n) khấu hao. Đây là lý do khi in sơ đồ ghế ở SEAT-02 bạn dùng `StringBuilder`.

---

## 11. Big-O không nói hết mọi chuyện

Big-O là công cụ thô **có chủ đích**: nó bỏ hằng số để so sánh hình dạng tăng trưởng. Cái giá là:

**1. Hằng số có thể rất lớn.** Duyệt `ArrayList` và duyệt `LinkedList` đều là O(n). Nhưng ở [G0.05](05-mang-danh-sach.md) bạn sẽ thấy số đo thật: duyệt 1 triệu phần tử trên `LinkedList` chậm hơn khoảng 3 lần, vì dữ liệu nằm rải rác trong bộ nhớ và CPU không đọc trước được.

**2. Với n nhỏ, thuật toán "tệ hơn" có thể nhanh hơn.** Chính thư viện Java dựa vào điều này: thuật toán sắp xếp TimSort (dùng cho `List.sort`) khi gặp mảng **dưới 32 phần tử** thì chuyển sang **insertion sort** (sắp xếp chèn, O(n²)), vì với n nhỏ nó có hằng số thấp hơn.

**3. Tối ưu sớm là phí công.** Một hàm O(n²) với n luôn ≤ 10 thì chạy mất vài trăm nano giây. Viết lại cho "đẹp Big-O" mà code khó đọc hơn là lỗ. Thứ tự đúng: **viết rõ ràng → đo → tối ưu chỗ thật sự chậm**.

**4. Nhưng đừng lấy (3) làm cớ.** Khi cách tốt hơn không khó hơn (như dùng `HashSet` thay `List` cho `contains`, hay mảng 2 chiều cho tra ghế), hãy chọn nó ngay. Tối ưu sớm là dùng mẹo phức tạp khi chưa cần; chọn đúng cấu trúc dữ liệu thì không phải tối ưu sớm.

---

## 12. Luyện tập

Viết code nháp vào một file ngoài repo (ví dụ `BigOPractice.java`) và chạy bằng `java BigOPractice.java`, không cần Maven.

### 12.1. Các bài

| Bài | Việc | Ôn lại mục |
|---|---|---|
| 1 | Đếm bước bằng tay cho 4 đoạn code | 3 |
| 2 | Xác định Big-O (thời gian và bộ nhớ) của 6 đoạn code | 4, 9, 10 |
| 3 | Ước lượng: cách nào chạy kịp? | 6 |
| 4 | Mô phỏng sức chứa `ArrayList` bằng tay | 8 |
| 5 | Thí nghiệm nhân đôi trên máy bạn | 6.4 |
| 6 | Viết ghi chú Big-O cho một method | 13 |

**Bài 1. Đếm bước.** Với mỗi đoạn, ghi số lần dòng `count++` chạy theo n, rồi điền giá trị khi n = 8.

```java
// (a)
for (int i = 0; i < n; i++) count++;
for (int j = 0; j < n; j++) count++;

// (b)
for (int i = 0; i < n; i++)
  for (int j = 0; j < 3; j++) count++;

// (c)
for (int i = n; i > 1; i /= 2) count++;

// (d)
for (int i = 0; i < n; i++)
  for (int j = 1; j < n; j *= 2) count++;
```

Kết quả mong đợi để đối chiếu (n = 8): (a) 16 · (b) 24 · (c) 3 · (d) 24.

**Bài 2. Xác định Big-O.** Ghi cả thời gian và bộ nhớ phụ. Định nghĩa rõ biến bạn dùng.

```java
// (a) seats: List<Seat> có n ghế
List<Seat> available = new ArrayList<>();
for (Seat s : seats) {
  if (s.isAvailable()) available.add(s);
}

// (b) codes: List<SeatCode> có n mã
while (!codes.isEmpty()) {
  SeatCode first = codes.remove(0);
  System.out.println(first);
}

// (c) grid: Seat[r][c]; wanted: List<SeatCode> có s mã
for (SeatCode code : wanted) {
  for (Seat[] row : grid) {
    for (Seat seat : row) {
      if (seat.code().equals(code)) System.out.println(seat);
    }
  }
}

// (d) names: List<String> có n tên
String report = "";
for (String name : names) report += name + "\n";

// (e)
static int countDigits(int n) {
  return n < 10 ? 1 : 1 + countDigits(n / 10);
}

// (f) events: List<Event> có n sự kiện
List<Event> sorted = new ArrayList<>(events);
sorted.sort(Comparator.comparing(Event::startsAt));
Event first = sorted.get(0);
```

**Bài 3. Có kịp không?** Dùng quy tắc 10⁸ bước mỗi giây. Với mỗi tình huống, ước lượng số bước và kết luận "ổn" hay "không ổn".

| # | Tình huống |
|---|---|
| (a) | M0: Rock Night 200 ghế. Mỗi lệnh `seat map` duyệt hết sơ đồ một lần. Một người dùng gõ 1 lệnh mỗi vài giây |
| (b) | M8: sân 50.000 ghế. 2.000 khách mỗi giây cùng xem `seat map` |
| (c) | Gợi ý 4 ghế liền nhau (SEAT-05) bằng cách thử **mọi** tổ hợp 4 ghế trong sân 50.000 ghế |
| (d) | Tìm sự kiện theo tên trong 10⁶ sự kiện, bằng cách duyệt hết, 100 lần mỗi giây |

**Bài 4. Mô phỏng `ArrayList`.** Một `ArrayList` mới tạo bằng `new ArrayList<>()`. Bạn gọi `add` 40 lần. Hỏi: (a) danh sách các sức chứa nó đi qua, (b) giãn ở những lần `add` thứ mấy, (c) tổng số phần tử bị chép. Làm bằng tay theo công thức `old + (old >> 1)`, rồi đối chiếu với bảng ở mục 8.2.

**Bài 5. Thí nghiệm nhân đôi.** Chạy chương trình dưới đây ít nhất hai lần. Tỉ số của bạn có gần 4 (cho O(n²)) và gần 2 (cho O(n)) không? Thử bỏ đoạn "khởi động JIT" xem số liệu dòng đầu thay đổi thế nào.

```java
import java.util.Random;

public class Doubling {

  /** O(n): đếm số phần tử bằng target. */
  static int countEqual(int[] a, int target) {
    int c = 0;
    for (int x : a) {
      if (x == target) c++;
    }
    return c;
  }

  /** O(n²): đếm số cặp trùng nhau. */
  static long countDuplicatePairs(int[] a) {
    long c = 0;
    for (int i = 0; i < a.length; i++) {
      for (int j = i + 1; j < a.length; j++) {
        if (a[i] == a[j]) c++;
      }
    }
    return c;
  }

  static int[] randomArray(int n, Random rnd) {
    int[] a = new int[n];
    for (int i = 0; i < n; i++) a[i] = rnd.nextInt(1000);
    return a;
  }

  public static void main(String[] args) {
    Random rnd = new Random(42);
    long sink = 0; // dùng kết quả, để JIT không xóa phép tính "vô ích"
    // khởi động JIT
    for (int i = 0; i < 10; i++) sink += countDuplicatePairs(randomArray(20_000, rnd));
    for (int i = 0; i < 50; i++) sink += countEqual(randomArray(1_000_000, rnd), 7);

    System.out.println("O(n²) countDuplicatePairs:");
    double prev = 0;
    for (int n = 10_000; n <= 80_000; n *= 2) {
      int[] a = randomArray(n, rnd);
      double ms = Double.MAX_VALUE;
      for (int r = 0; r < 5; r++) { // chạy 5 lần, lấy lần nhanh nhất
        long t0 = System.nanoTime();
        sink += countDuplicatePairs(a);
        ms = Math.min(ms, (System.nanoTime() - t0) / 1e6);
      }
      System.out.printf("  n = %,6d   %8.1f ms   %s%n", n, ms,
          prev == 0 ? "" : String.format("x%.1f", ms / prev));
      prev = ms;
    }
    System.out.println("O(n) countEqual:");
    prev = 0;
    for (int n = 10_000_000; n <= 80_000_000; n *= 2) {
      int[] a = randomArray(n, rnd);
      double ms = Double.MAX_VALUE;
      for (int r = 0; r < 5; r++) {
        long t0 = System.nanoTime();
        sink += countEqual(a, 7);
        ms = Math.min(ms, (System.nanoTime() - t0) / 1e6);
      }
      System.out.printf("  n = %,10d   %8.1f ms   %s%n", n, ms,
          prev == 0 ? "" : String.format("x%.1f", ms / prev));
      prev = ms;
    }
    System.out.println("(bỏ qua) " + sink);
  }
}
```

Nếu Windows in tiếng Việt bị lỗi font, chạy bằng `java -Dstdout.encoding=UTF-8 Doubling.java`.

**Bài 6. Ghi chú Big-O.** Giả sử bạn viết thêm method `Map<Character, Integer> availableByRow()` trong `SeatMap`: trả về số ghế trống của từng hàng, duyệt lưới `Seat[r][c]` một lần và đếm vào một `HashMap`. Viết mục "Thuật toán & độ phức tạp" cho PR theo mẫu ở mục 13.

### 12.2. Quy tắc tự học

- Làm trên giấy trước, chạy code sau. Mắc kẹt quá 20 phút thì mở gợi ý, vẫn kẹt mới mở lời giải.
- Đã mở lời giải thì đóng lại, đợi 10 phút, rồi tự làm lại từ đầu.

<details>
<summary>💡 Gợi ý</summary>

- **Bài 1 (c):** viết ra các giá trị của i: 8, 4, 2, rồi dừng vì 1 không > 1.
- **Bài 1 (d):** vòng trong không phụ thuộc i. Nó chạy bao nhiêu lần với n = 8?
- **Bài 2 (b):** `remove(0)` trên `ArrayList` phải dời những phần tử nào?
- **Bài 2 (e):** n mất một chữ số sau mỗi lần gọi. Có bao nhiêu chữ số? Đừng quên ngăn xếp lời gọi.
- **Bài 3 (c):** số cách chọn 4 trong N là N(N−1)(N−2)(N−3)/24.
- **Bài 4:** lần `add` thứ k gây giãn khi trước đó danh sách đang có k − 1 phần tử và k − 1 bằng sức chứa.

</details>

<details>
<summary>🔑 Lời giải Bài 1–2</summary>

**Bài 1**

| | Công thức | n = 8 | Big-O |
|---|---|---|---|
| (a) | n + n = 2n | 16 | O(n): tuần tự thì **cộng**, không nhân |
| (b) | 3n | 24 | O(n): vòng trong chạy hằng số 3 lần |
| (c) | ⌊log₂ n⌋ (n ≥ 2) | 3 (i = 8, 4, 2) | O(log n) |
| (d) | n × ⌈log₂ n⌉ | 8 × 3 = 24 (j = 1, 2, 4) | O(n log n) |

**Bài 2**

| | Thời gian | Bộ nhớ phụ | Giải thích |
|---|---|---|---|
| (a) | O(n) | O(n) | Một vòng; `add` O(1) khấu hao; danh sách kết quả tới n phần tử |
| (b) | **O(n²)** | O(1) | Mỗi `remove(0)` dời toàn bộ phần còn lại: (n−1) + (n−2) + … = n(n−1)/2. Dùng `ArrayDeque.poll()` thì O(n) |
| (c) | O(s·r·c) | O(1) | Ba vòng lồng nhau trên ba đại lượng. Tra theo chỉ số ([G0.05](05-mang-danh-sach.md)) thì còn O(s) |
| (d) | **O(L²)**, L = tổng độ dài các tên | O(L) | `+=` chép lại chuỗi cũ mỗi lần (mục 10.2). Dùng `StringBuilder` hoặc `String.join("\n", names)` thì O(L) |
| (e) | O(d), d = số chữ số = O(log n) | O(log n) | Mỗi lần gọi chia n cho 10. Đệ quy tốn một khung ngăn xếp mỗi tầng |
| (f) | O(n log n) | O(n) | Sao chép O(n) + sắp xếp O(n log n). Chỉ cần sự kiện sớm nhất thì một vòng tìm min là O(n) và O(1) bộ nhớ, hoặc `Collections.min(events, comparator)` |

</details>

<details>
<summary>🔑 Lời giải Bài 3–4</summary>

**Bài 3**

| # | Ước lượng | Kết luận |
|---|---|---|
| (a) | 200 bước mỗi lệnh | Ổn tuyệt đối. Không cần tối ưu |
| (b) | 50.000 × 2.000 = 10⁸ bước mỗi giây, cộng thêm chi phí in ấn (tạo chuỗi lớn) | **Không ổn trên một luồng**: cỡ 1 giây CPU cho mỗi giây thực. Ở M8 sẽ phải cache sơ đồ đã dựng sẵn, hoặc gửi thay đổi thay vì gửi cả sơ đồ |
| (c) | 50.000⁴/24 ≈ 2,6·10¹⁷ bước | **Không bao giờ xong** (cỡ 80 năm theo quy tắc 10⁸). SEAT-05 dùng sliding window O(r·c) ([G0.13](13-ky-thuat-giai-thuat.md)), và chỉ xét ghế **liền nhau trên cùng hàng** |
| (d) | 10⁶ × 100 = 10⁸ so sánh chuỗi mỗi giây | Không ổn. SEAT-06 dùng trie ([G0.10](10-trie.md)): chi phí theo độ dài tiền tố, không theo số sự kiện |

**Bài 4**

Sức chứa: 0 → **10** (add #1) → **15** (add #11, chép 10) → **22** (add #16, chép 15) → **33** (add #23, chép 22) → **49** (add #34, chép 33).

Tổng số phần tử bị chép: 10 + 15 + 22 + 33 = **80** cho 40 lần `add`, tức 2 lần chép mỗi `add`, dưới mức 3 của mục 8.4.

</details>

<details>
<summary>🔑 Lời giải Bài 6</summary>

```markdown
## Thuật toán & độ phức tạp

r = số hàng, c = số ghế mỗi hàng (sơ đồ có r·c ghế).

| Thao tác | CTDL / thuật toán | Thời gian | Bộ nhớ |
|---|---|---|---|
| `availableByRow()` | Duyệt lưới `Seat[r][c]` một lần, đếm vào `HashMap<Character, Integer>` | O(r·c) | O(r) cho map kết quả |

Phương án khác đã cân nhắc:
- Giữ sẵn bộ đếm ghế trống theo hàng, cập nhật mỗi khi ghế đổi trạng thái: đọc O(1) nhưng
  mọi chỗ đổi trạng thái phải nhớ cập nhật, dễ lệch. Với r·c ≤ 26 × 99 = 2.574 ghế,
  duyệt lại mỗi lần chỉ tốn vài micro giây, nên chưa đáng.
- Mảng `int[r]` thay cho `HashMap`: nhanh hơn chút và chỉ số hàng đã có sẵn; chọn map chỉ vì
  kiểu trả về dễ dùng ở tầng CLI. (Đổi sang mảng cũng hợp lý.)
```

Điểm cần có: định nghĩa biến **bằng ý nghĩa nghiệp vụ**, cả thời gian lẫn bộ nhớ, ít nhất một phương án thay thế **kèm lý do bằng số**.

</details>

---

## 13. Áp dụng vào TicketHub: viết ghi chú Big-O cho PR

### 13.1. Ở đâu yêu cầu?

- **Definition of Done** trong [backlog M0](../../TicketHub-M0-Backlog.md): "Ghi Big-O cho thao tác chính (với story thuộc Epic DSA)".
- Đầu Epic SEAT: "Với mỗi story: ghi trong PR **CTDL đã chọn, Big-O, và phương án thay thế đã cân nhắc**".
- Template PR (`.github/pull_request_template.md`) có sẵn mục **"Thuật toán & độ phức tạp"** với bảng `Thao tác | CTDL / thuật toán | Thời gian | Bộ nhớ` và dòng "Phương án khác đã cân nhắc".
- Nên ghi thêm Big-O vào **Javadoc** của method chính, như cách [G0.09](09-heap.md) làm với `expireHolds`. Ghi chú trong PR giúp người review lúc này; Javadoc giúp người đọc code sau này.

### 13.2. Năm quy tắc của một ghi chú Big-O tốt

**1. Định nghĩa mọi biến bằng ý nghĩa nghiệp vụ.** "O(n)" mà không nói n là gì thì vô nghĩa. Bộ biến gợi ý cho TicketHub:

| Biến | Ý nghĩa |
|---|---|
| r, c | số hàng, số ghế mỗi hàng của sơ đồ |
| s | số ghế trong **một** yêu cầu (ví dụ `seat hold E1 A1 A2 A3` có s = 3) |
| h | số lượt giữ (hold) đang có trong một sự kiện |
| k | số lượt giữ hết hạn trong một lần `expireHolds` |
| e | số sự kiện |
| L | độ dài chuỗi (tên sự kiện, tiền tố tìm kiếm) |

**2. Nói rõ loại phân tích.** Xấu nhất là mặc định. Nếu là "trung bình" (HashMap) hay "khấu hao" (`ArrayList.add`, `ArrayDeque`, xóa lười) thì **ghi chữ đó ra**.

**3. Ghi cả bộ nhớ.** Kể cả khi là O(1).

**4. Phương án thay thế phải có lý do, tốt nhất là có số.** "Đã cân nhắc TreeMap" là chưa đủ. "TreeMap cho tra cứu O(log n) và giữ thứ tự, nhưng ở đây không cần thứ tự, nên HashMap O(1) đơn giản hơn" mới là lý do.

**5. Nói thật về quy mô.** Nếu ở M0 cách nào cũng nhanh, ghi rõ: "Với tối đa 2.574 ghế (26 hàng × 99 ghế, giới hạn của `SeatCode`), cả hai cách đều dưới 1 ms; chọn cách X vì đơn giản hơn / vì backlog yêu cầu / vì cần ở M8."

### 13.3. Ví dụ: ghi chú tồi và ghi chú tốt

Một method giả định (không thuộc story nào): `List<SeatCode> heldBy(CustomerId customer)` trả về mọi ghế một khách đang giữ.

❌ **Tồi:**

```markdown
| heldBy | HashMap | O(1) | O(n) |
```

Không biết map khóa gì, trả về gì, n là gì. Và O(1) gần như chắc chắn sai, vì phải **tạo danh sách kết quả**.

✅ **Tốt:**

```markdown
h = số lượt giữ đang có trong sự kiện, s = số ghế của khách đó.

| Thao tác | CTDL / thuật toán | Thời gian | Bộ nhớ |
|---|---|---|---|
| `heldBy(customer)` | `HashMap<CustomerId, List<Hold>>` tra theo khách, rồi gom ghế | O(s) trung bình | O(s) cho danh sách trả về |
| Cập nhật index khi giữ/nhả | `computeIfAbsent(...).add(hold)` / `remove` | O(1) trung bình / O(số hold của khách) | O(h) cho cả index |

Phương án khác: duyệt toàn bộ h lượt giữ rồi lọc theo khách, O(h) mỗi lần gọi, không cần
index. Ở M0 (h vài chục) cách này đủ nhanh và đơn giản hơn; chọn index vì lệnh này được gọi
mỗi lần in sơ đồ cho khách. Nếu thấy index khó giữ đồng bộ, quay về cách duyệt.
```

### 13.4. Định hướng độ phức tạp cho các story SEAT

Bảng dưới lấy từ acceptance criteria của [backlog M0](../../TicketHub-M0-Backlog.md) và các bài học tương ứng. Dùng nó để **tự kiểm tra** thiết kế của bạn có đúng hướng không:

| Story | Thao tác chính | Mục tiêu | Bài |
|---|---|---|---|
| SEAT-01 | Tra ghế theo mã | O(1) | [G0.05](05-mang-danh-sach.md) |
| SEAT-01 | Tra sự kiện theo id | O(1) trung bình | [G0.07](07-hash-map-set.md) |
| SEAT-02 | In sơ đồ | O(r·c) | [G0.05](05-mang-danh-sach.md) |
| SEAT-03 | Nhả các lượt giữ hết hạn | O(k log h) | [G0.09](09-heap.md) |
| SEAT-05 | Gợi ý N ghế liền nhau | O(r·c) | [G0.13](13-ky-thuat-giai-thuat.md) |
| SEAT-06 | Tìm sự kiện theo tiền tố | Theo độ dài tiền tố, không theo e | [G0.10](10-trie.md) |
| SEAT-07 | Vào hàng chờ, kiểm tra trùng, lấy người đầu hàng | O(1) | [G0.06](06-stack-queue.md) |
| SEAT-08 | Ghi lịch sử, hoàn tác | O(1) | [G0.06](06-stack-queue.md) |
| SEAT-09 | Tìm đường ngắn nhất trên lưới | O(r·c) với BFS | [G0.11](11-graph.md) |

### 13.5. Ghi chú mẫu cho SEAT-01

Chỉ mở **sau khi** bạn đã tự viết ghi chú cho PR SEAT-01 của mình, để so sánh.

<details>
<summary>🔑 Ghi chú tham khảo cho SEAT-01 (chỉ mở sau khi tự làm)</summary>

```markdown
## Thuật toán & độ phức tạp

r = số hàng (1..26), c = số ghế mỗi hàng (1..99), e = số sự kiện.

| Thao tác | CTDL / thuật toán | Thời gian | Bộ nhớ |
|---|---|---|---|
| Tạo sơ đồ ghế | Mảng 2 chiều `Seat[r][c]`, tạo đủ r·c đối tượng `Seat` | O(r·c) | O(r·c) |
| `SeatMap.seat(code)` | Đổi mã → chỉ số `[row - 'A'][number - 1]`, kiểm tra biên | O(1) | O(1) |
| Lưu / tra sự kiện | `HashMap<EventId, Event>` | O(1) trung bình | O(e) |

Phương án khác đã cân nhắc:
- `List<Seat>` + duyệt tìm: O(r·c) mỗi lần tra. Với 2.574 ghế tối đa vẫn nhanh ở M0,
  nhưng backlog yêu cầu O(1) và cách mảng không phức tạp hơn.
- `HashMap<SeatCode, Seat>`: cũng O(1) trung bình, nhưng mất thứ tự hàng/cột tự nhiên mà
  SEAT-02 (in sơ đồ) và SEAT-05 (tìm ghế liền nhau) cần; tốn bộ nhớ hơn (mỗi mục một node).
- Mảng một chiều `Seat[r*c]` với chỉ số `row*c + col`: nhanh tương đương, nhưng kém dễ đọc
  hơn `grid[row][col]` và phải tự giữ c.
```

</details>

---

## 14. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Chỉ đếm vòng `for` nhìn thấy | `contains`, `remove(0)`, `+=` chuỗi có vòng lặp bên trong (mục 10) | Hỏi "method này tốn bao nhiêu?" cho mọi lời gọi trong vòng lặp |
| Viết O(n) mà không nói n là gì | Người đọc không kiểm tra được; n có thể là số ghế, số hold, hay số ký tự | Định nghĩa biến bằng ý nghĩa nghiệp vụ (mục 13.2) |
| Gộp hai đại lượng khác nhau thành n² | O(r·c) với r = 2 khác hẳn O(n²) | Giữ nhiều biến: O(r·c), O(s·m) |
| Nghĩ "vòng trong chỉ chạy nửa" thì không còn O(n²) | n²/2 vẫn tăng gấp 4 khi n gấp đôi | Bỏ hằng số, nhìn hình dạng (mục 3.4) |
| Nhầm khấu hao với trung bình | Khấu hao không cần giả định xác suất, nhưng thao tác lẻ vẫn có thể chậm | Ghi rõ "khấu hao"; cấp trước sức chứa nếu cần độ trễ đều (mục 8.6) |
| Quên bộ nhớ của đệ quy | Mỗi tầng một khung trên ngăn xếp; quá sâu thì `StackOverflowError` | Tính O(độ sâu) vào bộ nhớ; đổi sang vòng lặp khi độ sâu tỉ lệ với n |
| So hai thuật toán bằng một lần đo ở n nhỏ | Đo ở n nhỏ chỉ thấy hằng số, không thấy hình dạng | Thí nghiệm nhân đôi, nhiều lần chạy (mục 6.4) |
| Tối ưu khi n chỉ là 10 và làm code khó đọc | Tiết kiệm vài nano giây, tốn thời gian người đọc | Viết rõ ràng, đo, rồi mới tối ưu (mục 11) |
| Lấy "tránh tối ưu sớm" làm cớ chọn cấu trúc sai | Đổi `List` thành `HashSet` không làm code khó hơn | Chọn đúng cấu trúc ngay từ đầu khi nó không tốn thêm độ phức tạp |
| Ghi best case vào PR | Thuật toán nào cũng có đầu vào may mắn | Ghi xấu nhất; nếu ghi trung bình/khấu hao thì nói rõ |

---

## 15. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Big-O, Big-Omega, Big-Theta khác nhau thế nào?</summary>

Big-O là cận trên (không tăng nhanh hơn), Big-Omega là cận dưới (không tăng chậm hơn), Big-Theta là cận chặt (cả hai). Ví dụ tìm kiếm tuyến tính trường hợp xấu nhất là Θ(n); nói nó là O(n²) cũng đúng về toán nhưng không có ích. Trong thực tế người ta nói "Big-O" và ngầm hiểu là cận chặt. Điểm cộng nếu bạn nói thêm: O/Ω/Θ là về **hàm tăng trưởng**, còn best/average/worst là về **đầu vào nào**; hai trục này độc lập (có thể nói "worst case là Θ(n)").

</details>

<details>
<summary><b>Q2.</b> Vì sao <code>ArrayList.add</code> là O(1) trong khi thỉnh thoảng phải chép cả mảng?</summary>

Vì sức chứa tăng **theo tỉ lệ** (OpenJDK tăng 50%), nên các lần chép tạo thành cấp số nhân: tổng số phần tử bị chép sau n lần `add` luôn dưới 3n. Chia đều, mỗi `add` tốn O(1) **khấu hao**. Nếu tăng một lượng cố định (ví dụ +10) thì tổng là O(n²). Nên nói thêm: khấu hao khác trung bình, vì không dựa vào xác suất; và một lần `add` riêng lẻ vẫn có thể tốn O(n), nên khi biết trước kích thước thì dùng `new ArrayList<>(n)`.

</details>

<details>
<summary><b>Q3.</b> Vì sao trong Big-O không cần ghi cơ số của log?</summary>

Vì log_a n = log_b n / log_b a, tức các log khác cơ số chỉ khác nhau một hằng số nhân, mà Big-O bỏ hằng số nhân. Vì vậy O(log₂ n) = O(log₁₀ n) = O(log n).

</details>

<details>
<summary><b>Q4.</b> Thuật toán O(n log n) có bao giờ chậm hơn thuật toán O(n²) không?</summary>

Có, khi n nhỏ hoặc hằng số của thuật toán O(n log n) lớn. Big-O chỉ nói về hình dạng khi n đủ lớn (từ n₀ trở đi). Ví dụ thật: TimSort trong Java chuyển sang insertion sort (O(n²)) cho đoạn dưới 32 phần tử, vì ở kích thước đó insertion sort nhanh hơn. Kết luận: Big-O để chọn hướng, đo đạc để quyết định cuối cùng.

</details>

<details>
<summary><b>Q5.</b> Cho mảng n số nguyên, kiểm tra có hai số nào cộng lại bằng target không. Phân tích các cách.</summary>

| Cách | Thời gian | Bộ nhớ phụ |
|---|---|---|
| Thử mọi cặp | O(n²) | O(1) |
| Sắp xếp rồi hai con trỏ từ hai đầu ([G0.13](13-ky-thuat-giai-thuat.md)) | O(n log n) | O(1) đến O(n) tùy thuật toán sắp xếp |
| Duyệt một lần, `HashSet` lưu các số đã gặp, kiểm tra `target − x` | O(n) trung bình | O(n) |

Câu trả lời hay là nêu cả ba, chỉ ra đánh đổi thời gian–bộ nhớ, và hỏi lại người phỏng vấn ràng buộc (n cỡ nào, bộ nhớ có hạn không, mảng có được sửa không). (LeetCode 1)

</details>

<details>
<summary><b>Q6.</b> Hàm đệ quy tính tổng 1..n có độ phức tạp bộ nhớ bao nhiêu?</summary>

O(n), dù không tạo mảng nào: mỗi tầng đệ quy giữ một khung trên ngăn xếp lời gọi cho tới khi tầng dưới trả về. Với n lớn sẽ `StackOverflowError`. Bản vòng lặp dùng O(1). Java (HotSpot) không tự tối ưu đệ quy đuôi (tail call), nên viết lại kiểu đệ quy đuôi cũng không giúp gì.

</details>

---

## 16. Ôn tập

### 16.1. Tóm tắt (đọc lại sau 1 ngày)

- Big-O trả lời: **khi n gấp đôi, việc tăng bao nhiêu?** Nó không đo giây, nó đo hình dạng tăng trưởng.
- Đếm bước: tuần tự thì cộng, lồng nhau thì nhân, chia đôi mỗi bước là log n. Bỏ hằng số, giữ số hạng lớn nhất, **giữ riêng các biến khác nhau**.
- Thứ tự: O(1) < O(log n) < O(n) < O(n log n) < O(n²) < O(2ⁿ) < O(n!).
- Ước lượng: khoảng 10⁸ bước đơn giản mỗi giây (xấp xỉ, sai được 10 lần). O(n²) chỉ chịu được n cỡ 10⁴.
- Mặc định ghi **xấu nhất**. "Trung bình" cần giả định dữ liệu; "khấu hao" là tổng của cả dãy chia đều, không cần xác suất.
- `ArrayList.add` là O(1) khấu hao vì sức chứa tăng **theo tỉ lệ** (×1,5): tổng số lần chép < 3n.
- Bộ nhớ cũng có Big-O; đệ quy tốn O(độ sâu) trên ngăn xếp lời gọi.
- Hỏi chi phí của mọi method gọi trong vòng lặp. Ghi chú Big-O trong PR phải định nghĩa biến, ghi cả bộ nhớ, và có phương án thay thế kèm lý do.

### 16.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Định nghĩa f(n) = O(g(n))? | Có c > 0, n₀ sao cho f(n) ≤ c·g(n) với mọi n ≥ n₀ |
| Chia đôi bao nhiêu lần thì từ n còn 1? | log₂ n |
| n(n−1)/2 là Big-O gì? | O(n²) |
| Duyệt `Seat[r][c]` là O(n²)? | Không, là O(r·c), tức O(số ghế) |
| O(n²) chạy kịp 1 giây với n tối đa cỡ? | 10⁴ |
| `ArrayList` tăng sức chứa thế nào (OpenJDK)? | old + old/2, bắt đầu 10 ở lần `add` đầu |
| Vì sao tăng +10 mỗi lần là tệ? | Tổng chép O(n²), không còn O(1) khấu hao |
| Khấu hao khác trung bình ở đâu? | Không dựa vào xác suất; đảm bảo cho mọi dãy thao tác |
| `list.contains` trong vòng n lần, list có m phần tử? | O(n·m) |
| `s += x` trong vòng lặp n lần? | O(n²) ký tự bị chép; dùng `StringBuilder` |
| Bộ nhớ của đệ quy sâu n tầng? | O(n) trên ngăn xếp lời gọi |

### 16.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, hãy giải thích cho một người chưa học lập trình: **"Vì sao một chương trình chạy nhanh với 200 ghế lại có thể chậm không chịu nổi với 50.000 ghế, trong khi chương trình khác thì không?"** Nếu bạn dùng được ví dụ "tìm bạn Minh trong lớp" và ví dụ "con heo đất" cho `ArrayList`, là bạn đã hiểu bài.

### 16.4. Luyện thêm (LeetCode)

| Bài | Ý chính | Liên hệ |
|---|---|---|
| 704 Binary Search | O(log n), viết đúng biên | Mục 3.5 |
| 217 Contains Duplicate | O(n²) → O(n) bằng `HashSet` | Mục 9.1 |
| 1 Two Sum | Ba cách, ba độ phức tạp | Q5 |
| 268 Missing Number | Tìm cách O(n) thời gian, O(1) bộ nhớ | Mục 9 |

## Đọc thêm

- *Grokking Algorithms* (Aditya Bhargava), chương 1: giới thiệu Big-O và tìm nhị phân bằng hình vẽ, rất dễ đọc.
- *Algorithms* (Sedgewick & Wayne, bản 4), mục 1.4 "Analysis of Algorithms": thí nghiệm nhân đôi (doubling test) và mô hình chi phí bộ nhớ của Java.
- *The Algorithm Design Manual* (Skiena), chương 2 "Algorithm Analysis": Big-O, các lớp tăng trưởng, kèm nhiều ví dụ đếm bước.
- *Introduction to Algorithms* (CLRS): chương 3 cho định nghĩa hình thức O/Ω/Θ; chương "Amortized Analysis" (chương 17 ở bản 3) cho phương pháp kế toán (con heo đất ở mục 8.5).
- Mã nguồn OpenJDK `java.util.ArrayList`: đọc method `grow`, khoảng 10 dòng, để thấy công thức ở mục 8.2.
- bigocheatsheet.com: bảng tra Big-O của các cấu trúc dữ liệu và thuật toán sắp xếp phổ biến.
