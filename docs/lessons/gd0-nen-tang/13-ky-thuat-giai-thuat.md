# G0.13 — Kỹ thuật giải thuật: two pointers, sliding window, đệ quy, quy hoạch động, tham lam

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (SEAT-05) |
| **Thời lượng** | Đọc 80–95 phút · Luyện tập 2 giờ · Áp dụng SEAT-05: 1 buổi |
| **Cần biết trước** | [G0.04 Big-O](04-big-o.md) · [G0.05 Mảng 2 chiều](05-mang-danh-sach.md) · [G0.12 Sắp xếp](12-sap-xep-tim-kiem.md) (bước trộn hai con trỏ) · [G0.11 Đồ thị](11-graph.md) (DFS đệ quy) |
| **Dùng cho** | **SEAT-05** gợi ý N ghế liền nhau tốt nhất (chính) · bài toán giá vé theo gói (ví dụ cho DOM-04) · xếp lịch hội trường · rate limiting kiểu sliding window ở M8 ([G9.04](../gd9-system-design/04-rate-limiting-resilience.md)) |
| **Roadmap** | GĐ0 — Giải thuật: two pointers, sliding window, recursion, DP cơ bản, greedy |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Nhận ra** từ đề bài nên thử kỹ thuật nào (bảng ở mục 7), và giải thích vì sao kỹ thuật đó bỏ được phần việc thừa.
2. **Mô phỏng bằng tay** two pointers và sliding window (cố định lẫn thay đổi kích thước), ghi trạng thái cửa sổ sau từng bước.
3. **Viết** thuật toán gợi ý ghế của SEAT-05 trong O(rows × cols), kèm một hàm chấm điểm rõ ràng theo khoảng cách tới tâm sân khấu.
4. **Vẽ** call stack của một hàm đệ quy, và nói được khi nào đệ quy sẽ tràn stack.
5. **Chuyển** một lời giải đệ quy bị lặp bài toán con thành quy hoạch động (có nhớ và điền bảng), và dựng lại lời giải từ bảng.
6. **Chứng minh** một thuật toán tham lam đúng bằng lập luận đổi chỗ, hoặc **bác bỏ** nó bằng một phản ví dụ nhỏ.

## Bản đồ bài học

```
 1. Bài toán SEAT-05 ──► 2. Two pointers ──► 3. Sliding window ──► (3.4 SEAT-05 chấm điểm)
                                                                          │
       6. Tham lam ◄── 5. Quy hoạch động ◄── 4. Đệ quy và quay lui ◄──────┘
           │
           ▼
 7. Chọn kỹ thuật nào ──► 8. Luyện tập ──► 9. Áp dụng SEAT-05 ──► 10. Sai lầm ──► 11. Phỏng vấn ──► 12. Ôn tập
```

---

## 1. Bài toán: gợi ý 3 ghế liền nhau tốt nhất

### 1.1. Tình huống

Một nhóm 3 người muốn ngồi cạnh nhau ở Rock Night. Họ không muốn tự dò sơ đồ, nên gõ:

```
seat suggest <eventId> --count 3
```

[SEAT-05](../../TicketHub-M0-Backlog.md) yêu cầu:

- Tìm N ghế trống **liền nhau trên cùng hàng** bằng **sliding window**, O(rows × cols).
- "Tốt nhất" = gần trung tâm sân khấu nhất (hàng gần đầu, ở giữa); có **hàm tính điểm rõ ràng**.
- Không có kết quả thì trả danh sách rỗng và thông báo.
- Test biên: N = 1, N = số cột, hàng kín, ghế trống nằm rải rác.

Sơ đồ ghế dùng cho cả bài (ký hiệu theo SEAT-02: `.` trống, `H` đang giữ, `X` đã bán). Sân khấu ở phía trên hàng A.

```
          ======== SÂN KHẤU ========
        1   2   3   4   5   6   7   8
   A    .   .   X   X   X   .   .   .
   B    .   .   H   .   .   .   .   .
   C    .   .   .   .   .   .   .   .
   D    X   X   .   .   .   .   X   X
```

Chỉ ghế `.` (`AVAILABLE`) mới được gợi ý. Ghế `H` đang có người giữ, không tính là trống.

### 1.2. Cách ngây thơ thứ nhất: thử mọi điểm bắt đầu, đếm lại từ đầu

Với mỗi hàng, với mỗi vị trí bắt đầu, kiểm tra N ghế tiếp theo có trống hết không, rồi cộng điểm của N ghế đó. Chi phí **O(rows × cols × N)**.

Vấn đề nằm ở chỗ lặp lại việc đã làm. Cửa sổ bắt đầu ở ghế 4 gồm ghế 4, 5, 6. Cửa sổ bắt đầu ở ghế 5 gồm 5, 6, 7. **Hai ghế 5, 6 được kiểm tra và cộng điểm hai lần.** Với N = 10, mỗi ghế bị xét tới 10 lần.

### 1.3. Cách ngây thơ thứ hai: tham lam theo hàng

"Hàng A gần sân khấu nhất. Hàng A còn 3 ghế liền nhau không? Còn: A6, A7, A8. Chọn luôn." Nhanh, nhưng **sai**: A6–A8 nằm sát mép phải. Hàng B có B4–B6 ngay giữa sân, mà B chỉ xa sân khấu hơn A một hàng. Mục 3.4 sẽ tính điểm cụ thể và cho thấy B4–B6 tốt hơn. Chọn theo một tiêu chí cục bộ rồi không bao giờ quay lại là đặc điểm của **thuật toán tham lam**, và mục 6 sẽ bàn khi nào nó đúng, khi nào sai.

### 1.4. Ý tưởng then chốt

Cửa sổ trượt sang phải một ghế thì chỉ có **một ghế vào** và **một ghế ra**. Thay vì đếm lại cả cửa sổ, ta **cập nhật** số ghế trống và tổng điểm: cộng ghế vào, trừ ghế ra. Mỗi bước O(1), cả hàng O(cols), cả sơ đồ **O(rows × cols)**, không phụ thuộc N.

Đây cũng là tinh thần chung của cả bài: **đừng làm lại việc đã làm** (two pointers, sliding window, quy hoạch động), hoặc **bỏ bớt khả năng không cần xét** (two pointers, tham lam).

> 💬 **Nói thật:** ở M0, sân có tối đa 26 hàng × 99 ghế. Cách ngây thơ với N = 10 tốn khoảng 26 × 99 × 10 ≈ 26 nghìn phép kiểm tra, vẫn chạy trong chớp mắt. Backlog yêu cầu sliding window để bạn học kỹ thuật này, và vì nó sẽ có ích khi hệ thống phải gợi ý ghế cho hàng nghìn yêu cầu mỗi giây ở M8. Hãy ghi đúng như vậy trong PR, thay vì viết "sliding window nhanh hơn" mà không có số liệu.

---

## 2. Two pointers (hai con trỏ)

### 2.1. Trực giác

Hai người đứng ở hai đầu một dãy ghế được đánh số theo giá vé tăng dần, và cùng đi vào giữa. Ở mỗi bước, **chỉ một người bước**, và việc ai bước được quyết định bởi một phép so sánh. Hai người gặp nhau là xong. Tổng cộng chỉ n bước.

**Two pointers** là dùng hai chỉ số di chuyển trên cùng một dãy (hoặc hai dãy), mỗi bước một chỉ số tiến lên, và **không bao giờ lùi lại**. Hai kiểu hay gặp:

- **Ngược chiều:** một con trỏ từ đầu, một từ cuối, đi vào giữa.
- **Cùng chiều:** cả hai đi từ trái sang phải với tốc độ khác nhau. Bước trộn của merge sort ([G0.12](12-sap-xep-tim-kiem.md)) chính là kiểu này.

### 2.2. Ví dụ ngược chiều: hai vé vừa khít ngân sách

Một khách có đúng 1.000 nghìn đồng và muốn mua **hai vé** (cho mình và bạn) tiêu hết số tiền đó. Bảng giá các hạng vé, **đã sắp tăng dần**:

```
chỉ số:   0    1    2    3    4    5    6
giá:     150  200  350  500  650  800  1200
```

**Cách ngây thơ:** thử mọi cặp, n(n − 1)/2 cặp, O(n²).

**Two pointers:** `i` ở đầu (rẻ nhất), `j` ở cuối (đắt nhất).

| Bước | i (giá) | j (giá) | Tổng | So với 1.000 | Hành động |
|---|---|---|---|---|---|
| 1 | 0 (150) | 6 (1200) | 1350 | lớn hơn | j-- |
| 2 | 0 (150) | 5 (800) | 950 | nhỏ hơn | i++ |
| 3 | 1 (200) | 5 (800) | **1000** | bằng | **tìm thấy: 200 + 800** |

```java
/** Trả cặp chỉ số {i, j} có prices[i] + prices[j] == budget, hoặc null. prices phải đã sắp tăng dần. */
static int[] pairWithSum(int[] prices, int budget) {
  int i = 0;
  int j = prices.length - 1;
  while (i < j) {
    long sum = (long) prices[i] + prices[j]; // long: tránh tràn số
    if (sum == budget) {
      return new int[] {i, j};
    }
    if (sum < budget) {
      i++; // cần tổng lớn hơn → đổi vé rẻ sang vé đắt hơn
    } else {
      j--; // cần tổng nhỏ hơn → đổi vé đắt sang vé rẻ hơn
    }
  }
  return null;
}
```

Muốn liệt kê **mọi** cặp thì khi tìm thấy, tăng `i` và giảm `j` cùng lúc rồi đi tiếp. Với bảng giá trên ta được hai cặp: 200 + 800 và 350 + 650.

### 2.3. Vì sao bỏ một con trỏ đi mà không sợ sót?

Đây là câu hỏi quan trọng nhất. Ở bước 1, tổng 150 + 1200 = 1350 > 1000. Ta bỏ hẳn vé 1200 (`j--`). Có chắc vé 1200 không đi cặp được với vé nào khác không?

Có. Vé 1200 đang được ghép với vé **rẻ nhất còn lại** (150) mà vẫn vượt ngân sách. Ghép với bất kỳ vé nào khác trong khoảng `[i, j)` thì còn đắt hơn. Vậy **mọi cặp chứa vé 1200 đều quá ngân sách**, bỏ nó đi là an toàn.

Lập luận ngược lại cho `i++`: vé ở `i` đang ghép với vé **đắt nhất còn lại** mà vẫn thiếu, nên ghép với vé nào khác cũng thiếu.

Mỗi bước loại được **một hàng hoặc một cột** khỏi "bảng mọi cặp", nên chỉ cần tối đa n − 1 bước: **O(n)**. Nếu mảng chưa sắp thì phải sắp trước, tổng **O(n log n)**, vẫn tốt hơn O(n²).

### 2.4. Ví dụ cùng chiều: gộp hai hàng chờ

Hai quầy bán vé có hai danh sách khách, mỗi danh sách đã sắp theo giờ đến. Cần gộp thành một danh sách theo giờ đến. Hai con trỏ, mỗi con trỏ trên một danh sách; mỗi bước lấy khách đến sớm hơn và tiến con trỏ đó. O(n + m). Đây đúng là bước trộn đã mô phỏng trong G0.12, mục 4.3.

✅ **Tự kiểm tra 2:** Với bảng giá trên, tìm cặp có tổng **1.450**. Ghi các bước.

<details><summary>Đáp án</summary>

(150, 1200) = 1350 < 1450 → i++. (200, 1200) = 1400 < → i++. (350, 1200) = 1550 > → j--. (350, 800) = 1150 < → i++. (500, 800) = 1300 < → i++. (650, 800) = 1450 → **tìm thấy 650 + 800**. 6 bước.

</details>

---

## 3. Sliding window (cửa sổ trượt)

### 3.1. Trực giác

Bạn ngồi trên tàu hỏa, nhìn qua một **khung cửa sổ** thấy đúng 3 ghế của dãy ghế dọc sân ga. Tàu chạy thêm một ghế: một ghế mới hiện ra bên phải, một ghế cũ khuất bên trái. Bạn không cần nhìn lại cả 3 ghế; chỉ cần để ý **ghế vào** và **ghế ra**.

**Sliding window** là two pointers cùng chiều đặc biệt: `left` và `right` giới hạn một **đoạn liên tiếp** (cửa sổ), và ta duy trì một vài con số tóm tắt của đoạn đó (số ghế trống, tổng điểm...) bằng cách **cộng phần tử vào, trừ phần tử ra**.

Hai loại:

- **Cửa sổ cố định** kích thước N: `left = right − N + 1`, cả hai cùng tiến. SEAT-05 dùng loại này.
- **Cửa sổ thay đổi:** `right` tiến đều; `left` chỉ tiến khi cửa sổ vi phạm điều kiện. Mục 3.5.

### 3.2. Cửa sổ cố định: đếm ghế trống

Câu hỏi đơn giản trước: trong một hàng, những đoạn 3 ghế nào **trống hết**? Một đoạn N ghế trống hết khi và chỉ khi **số ghế trống trong cửa sổ bằng N**.

```java
/** Chỉ số bắt đầu (từ 0) của mọi đoạn n ghế trống liên tiếp. O(free.length). */
static List<Integer> freeWindows(boolean[] free, int n) {
  List<Integer> starts = new ArrayList<>();
  int freeInWindow = 0;
  for (int right = 0; right < free.length; right++) {
    if (free[right]) {
      freeInWindow++;              // ghế vào
    }
    int left = right - n + 1;
    if (left < 0) {
      continue;                    // cửa sổ chưa đủ n ghế
    }
    if (freeInWindow == n) {
      starts.add(left);            // n ghế đều trống
    }
    if (free[left]) {
      freeInWindow--;              // ghế ra, chuẩn bị cho bước sau
    }
  }
  return starts;
}
```

**Bất biến:** ở đầu mỗi vòng lặp, `freeInWindow` là số ghế trống trong đoạn `[right − n + 1, right − 1]` (phần cửa sổ đã có, trừ ghế sắp vào). Cộng ghế `right` vào thì được đúng cửa sổ `[left, right]`; kiểm tra xong thì trừ ghế `left` ra để giữ bất biến cho vòng sau.

### 3.3. Hàm chấm điểm: "gần tâm sân khấu" là bao nhiêu?

Backlog chỉ nói "gần trung tâm sân khấu nhất (hàng gần đầu, ở giữa)". Biến câu đó thành một **con số** là một quyết định thiết kế. Một lựa chọn đơn giản và dễ giải thích:

> Điểm của một ghế = **khoảng cách Manhattan** (số hàng + số cột phải đi) từ ghế tới điểm chính giữa mép sân khấu. Điểm của một nhóm ghế = **tổng** điểm các ghế. **Điểm càng nhỏ càng tốt.**

Lấy tổng vì mỗi người trong nhóm đều quan tâm chỗ ngồi của mình.

Với hàng thứ `row` (A = 0) và cột `col` (cột 1 = 0) trong sân có `cols` cột, tâm ngang của hàng nằm ở `(cols − 1) / 2`. Với 8 cột, tâm là 3,5: nằm **giữa** ghế 4 và ghế 5. Để khỏi dùng số thực (so sánh `double` dễ dính sai số làm tròn), ta **nhân đôi mọi khoảng cách**:

```java
/** Khoảng cách (nhân đôi) từ ghế tới tâm mép sân khấu. Nhỏ hơn là tốt hơn. Luôn là số nguyên. */
static int distance(int row, int col, int cols) {
  return 2 * row + Math.abs(2 * col - (cols - 1));
}
```

Nhân đôi không đổi thứ tự so sánh, nên kết quả chọn ghế y hệt. Bảng điểm cho sơ đồ 8 cột:

```
        1   2   3   4   5   6   7   8
   A    7   5   3   1   1   3   5   7
   B    9   7   5   3   3   5   7   9
   C   11   9   7   5   5   7   9  11
   D   13  11   9   7   7   9  11  13
```

Ghế A4, A5 tốt nhất (điểm 1). Mỗi hàng lùi ra sau cộng thêm 2, mỗi ghế lệch khỏi tâm cộng thêm 2.

> **Đây là một lựa chọn, không phải chân lý.** Có người muốn hàng quan trọng hơn cột (nhân trọng số cho hàng), có người dùng khoảng cách Euclid, có sân khấu hình chữ T. Vì vậy hàm điểm nên nằm ở **một chỗ duy nhất**, có javadoc nói rõ công thức, để đổi được mà không đụng thuật toán (mục 9.2).

### 3.4. SEAT-05 từng bước: cửa sổ giữ cả số ghế trống lẫn tổng điểm

Ta mở rộng cửa sổ ở 3.2: ngoài `free` (số ghế trống), giữ thêm `sum` (tổng điểm các ghế **trống** trong cửa sổ). Khi `free == N`, `sum` chính là điểm của nhóm ghế đó.

Mô phỏng **hàng B** với N = 3. Hàng B: `. . H . . . . .`, điểm từng ghế: `9 7 5 3 3 5 7 9`. Cột "sau khi bỏ ghế trái" là trạng thái mang sang bước sau.

| right | Ghế vào | free, sum sau khi thêm | Cửa sổ | Kết luận | Ghế ra | free, sum sau khi bỏ |
|---|---|---|---|---|---|---|
| 1 | B1 `.` (9) | 1, 9 | chưa đủ 3 | | | 1, 9 |
| 2 | B2 `.` (7) | 2, 16 | chưa đủ 3 | | | 2, 16 |
| 3 | B3 `H` | 2, 16 | B1–B3 | 2 ghế trống < 3, loại | B1 (−9) | 1, 7 |
| 4 | B4 `.` (3) | 2, 10 | B2–B4 | loại | B2 (−7) | 1, 3 |
| 5 | B5 `.` (3) | 2, 6 | B3–B5 | loại (B3 đang giữ) | B3 (`H`, không trừ) | 2, 6 |
| 6 | B6 `.` (5) | 3, 11 | B4–B6 | **ứng viên, điểm 11** | B4 (−3) | 2, 8 |
| 7 | B7 `.` (7) | 3, 15 | B5–B7 | ứng viên, điểm 15 | B5 (−3) | 2, 12 |
| 8 | B8 `.` (9) | 3, 21 | B6–B8 | ứng viên, điểm 21 | B6 (−5) | 2, 16 |

Làm tương tự cho mọi hàng, ta có **tất cả** ứng viên:

| Hàng | Ứng viên (điểm) |
|---|---|
| A | A6–A8 (15). Bên trái chỉ có A1, A2 nên không đủ 3 ghế |
| B | **B4–B6 (11)**, B5–B7 (15), B6–B8 (21) |
| C | C1–C3 (27), C2–C4 (21), C3–C5 (17), C4–C6 (17), C5–C7 (21), C6–C8 (27) |
| D | D3–D5 (23), D4–D6 (23) |

**Gợi ý tốt nhất: B4, B5, B6 với điểm 11.** Cách tham lam "hàng gần nhất trước" ở mục 1.3 chọn A6–A8 với điểm 15, kém hơn.

**Phá hòa (tie-break):** C3–C5 và C4–C6 cùng 17. Thuật toán duyệt hàng từ trên xuống, trong hàng từ trái sang phải, và chỉ thay "tốt nhất" khi điểm **nhỏ hơn hẳn** (`<`, không phải `<=`). Vì vậy khi hòa, ứng viên **ở hàng trên hơn, rồi lệch trái hơn** được giữ. Quy tắc này phải ghi vào javadoc và có test, nếu không thì kết quả "đúng" sẽ phụ thuộc vào chi tiết cài đặt.

**Chi phí:** mỗi ghế vào cửa sổ đúng 1 lần và ra đúng 1 lần, mỗi lần O(1). Cả sơ đồ **O(rows × cols)**, không phụ thuộc N. Bộ nhớ O(1) ngoài sơ đồ.

Kết quả với các N khác trên cùng sơ đồ (mình chạy thật, dùng lại ở phần test):

| N | Gợi ý | Điểm | Ghi chú |
|---|---|---|---|
| 1 | A6 | 3 | Hòa với B4 (cũng 3); hàng A trên hơn nên thắng |
| 2 | B4–B5 | 6 | |
| 3 | B4–B6 | 11 | |
| 4 | B4–B7 | 18 | |
| 5 | B4–B8 | 27 | |
| 8 | C1–C8 | 64 | Chỉ hàng C còn trống cả hàng |

✅ **Tự kiểm tra 3:** Lượt giữ ghế B3 hết hạn, B3 trở về trống. Gợi ý cho N = 3 có đổi không?

<details><summary>Đáp án</summary>

Hàng B thành toàn ghế trống. Có thêm các ứng viên B1–B3 (9 + 7 + 5 = 21), B2–B4 (7 + 5 + 3 = 15), B3–B5 (5 + 3 + 3 = **11**). B3–B5 và B4–B6 hòa 11; B3–B5 lệch trái hơn nên được giữ theo quy tắc phá hòa. Kết quả đổi thành **B3, B4, B5**. Hai đoạn này "đẹp" như nhau (đối xứng quanh tâm), và chính vì vậy quy tắc phá hòa phải được ghi rõ.

</details>

### 3.5. Cửa sổ thay đổi kích thước

Đôi khi kích thước cửa sổ không cố định. Ví dụ: giá vé thay đổi theo vị trí trong hàng; một nhóm có ngân sách 600 nghìn và muốn **nhiều ghế liền nhau nhất** có tổng giá ≤ 600.

```
ghế (chỉ số):   0    1    2    3    4    5    6
giá:           300  200  200  500  100  100  400
```

Cách làm: `right` tiến từng bước, cộng giá vào `sum`. Khi `sum > 600` thì **co trái**: trừ giá ghế `left` và tiến `left`, tới khi hợp lệ trở lại. Sau mỗi bước, cửa sổ `[left, right]` là đoạn dài nhất **kết thúc tại `right`** thỏa điều kiện.

| right | Thêm | Co trái | Cửa sổ | Tổng | Dài | Tốt nhất |
|---|---|---|---|---|---|---|
| 0 | 300 | | [0..0] | 300 | 1 | 1 |
| 1 | 200 | | [0..1] | 500 | 2 | 2 |
| 2 | 200 | bỏ 300 | [1..2] | 400 | 2 | 2 |
| 3 | 500 | bỏ 200, bỏ 200 | [3..3] | 500 | 1 | 2 |
| 4 | 100 | | [3..4] | 600 | 2 | 2 |
| 5 | 100 | bỏ 500 | [4..5] | 200 | 2 | 2 |
| 6 | 400 | | [4..6] | 600 | **3** | **3** |

Kết quả: 3 ghế (chỉ số 4, 5, 6), tổng đúng 600.

```java
/** Độ dài đoạn liên tiếp dài nhất có tổng giá ≤ budget. Giá phải KHÔNG ÂM. O(n). */
static int longestWithinBudget(int[] prices, int budget) {
  int left = 0;
  int sum = 0;
  int best = 0;
  for (int right = 0; right < prices.length; right++) {
    sum += prices[right];
    while (sum > budget) {   // co trái tới khi hợp lệ
      sum -= prices[left];
      left++;
    }
    best = Math.max(best, right - left + 1);
  }
  return best;
}
```

**Vì sao vẫn O(n) dù có vòng `while` lồng trong `for`?** Vì `left` chỉ tiến, không bao giờ lùi, và tiến tối đa n lần **trong cả quá trình**, không phải mỗi vòng `for`. Tổng số bước của cả hai con trỏ ≤ 2n. Kiểu đếm "tổng trên cả quá trình" này gọi là phân tích **khấu hao** (amortized), như ở G0.09.

**Vì sao giá phải không âm?** Co trái được là nhờ tính **đơn điệu**: bỏ bớt ghế thì tổng chỉ giảm. Nếu có số âm (ví dụ một "voucher" −200 nằm giữa hàng), bỏ một phần tử có thể làm tổng **tăng**, và quy tắc "quá ngân sách thì co trái" không còn đúng.

---

## 4. Đệ quy (recursion) và quay lui (backtracking)

### 4.1. Trực giác: búp bê Nga

Mở một con búp bê Nga, bên trong có con nhỏ hơn giống hệt. Mở tiếp, lại có con nhỏ hơn. Tới con nhỏ nhất không mở được nữa thì dừng.

Một hàm **đệ quy** giải bài toán bằng cách gọi chính nó trên **bài toán nhỏ hơn cùng dạng**. Hai phần bắt buộc:

1. **Điều kiện dừng** (base case): bài toán đủ nhỏ để trả lời ngay.
2. **Bước thu nhỏ**: mỗi lời gọi phải tiến gần tới điều kiện dừng.

```java
/** Tổng 1 + 2 + ... + n. */
static long sumTo(long n) {
  if (n == 0) {
    return 0;              // điều kiện dừng
  }
  return n + sumTo(n - 1); // bước thu nhỏ: n → n − 1
}
```

### 4.2. Bên trong: call stack

Mỗi lời gọi hàm tạo một **khung** (frame) trên **call stack** của thread, giữ tham số, biến cục bộ và chỗ để quay về. Gọi `sumTo(3)`:

```
Gọi xuống                                   Trả về
─────────────────────────────────           ─────────────────────────────────
| sumTo(0) → trả 0              |  ← đỉnh
| sumTo(1): đợi sumTo(0)        |           sumTo(1) = 1 + 0 = 1
| sumTo(2): đợi sumTo(1)        |           sumTo(2) = 2 + 1 = 3
| sumTo(3): đợi sumTo(2)        |           sumTo(3) = 3 + 3 = 6
| main                          |
─────────────────────────────────
```

Mọi khung đều nằm chờ trên stack cho tới khi lời gọi bên dưới trả về. Đệ quy sâu n tầng thì tốn **O(n) bộ nhớ stack**, kể cả khi thuật toán "trông như" không dùng bộ nhớ.

Stack của mỗi thread có kích thước giới hạn (đổi bằng cờ `-Xss`, xem [G0.14](14-he-dieu-hanh.md)). Mình thử `sumTo(1_000_000)` với cấu hình mặc định: **`StackOverflowError`** ở độ sâu khoảng 10 nghìn tới 41 nghìn tầng, tùy lần chạy (JIT tối ưu khung hàm khác nhau). Java **không** tự tối ưu đệ quy đuôi (tail call) thành vòng lặp, nên với n lớn hãy viết vòng lặp.

### 4.3. Khi nào đệ quy là cách tự nhiên?

Khi **dữ liệu hoặc bài toán có cấu trúc tự lặp lại**:

- Cây: cây con của một cây cũng là cây (BST ở [G0.08](08-cay-bst.md), trie ở [G0.10](10-trie.md)).
- Chia để trị: merge sort sắp hai nửa bằng chính merge sort.
- Duyệt đồ thị: DFS ([G0.11](11-graph.md)).
- Liệt kê tổ hợp: quay lui (mục 4.4).

Với dữ liệu "phẳng" như tính tổng một danh sách, vòng lặp rõ hơn và không lo tràn stack.

### 4.4. Quay lui (backtracking): thử, đi tiếp, hoàn tác

Bài toán: một khách được tặng 3 vé mời, chọn tùy ý trong 5 ghế trống `A1, A2, A5, B3, B4` (không cần liền nhau). Liệt kê **mọi cách chọn**.

Ý tưởng: duyệt cây quyết định. Ở mỗi nút, thử thêm một ghế (chỉ những ghế **sau** ghế vừa chọn, để không lặp tổ hợp), đi sâu xuống, rồi **bỏ ghế đó ra** (hoàn tác) để thử ghế khác.

```
                         []
         ┌───────────┬───┴────┬─────────┐
       [A1]        [A2]      [A5]      (B3, B4: không đủ ghế phía sau để chọn 3 → cắt tỉa)
     ┌──┼───┐      ┌─┴──┐      │
 [A1,A2][A1,A5][A1,B3] ...    ...
   ┌─┼──┐
 [A1,A2,A5] [A1,A2,B3] [A1,A2,B4]  ← đủ 3 ghế: ghi nhận, quay lui
```

```java
/** Ghi vào out mọi cách chọn k ghế trong seats. */
static void choose(List<String> seats, int start, int k, Deque<String> picked, List<List<String>> out) {
  if (picked.size() == k) {
    out.add(List.copyOf(picked));   // đủ k ghế: ghi lại một BẢN SAO
    return;
  }
  for (int i = start; i < seats.size(); i++) {
    if (seats.size() - i < k - picked.size()) {
      break;                         // cắt tỉa: không còn đủ ghế để chọn
    }
    picked.addLast(seats.get(i));    // thử
    choose(seats, i + 1, k, picked, out);
    picked.removeLast();             // hoàn tác
  }
}
```

Kết quả: 10 cách, đúng bằng C(5, 3) = 10: `A1 A2 A5`, `A1 A2 B3`, `A1 A2 B4`, `A1 A5 B3`, `A1 A5 B4`, `A1 B3 B4`, `A2 A5 B3`, `A2 A5 B4`, `A2 B3 B4`, `A5 B3 B4`.

Hai lỗi hay gặp: quên **hoàn tác** (danh sách `picked` cứ dài mãi), và ghi `out.add(picked)` thay vì **bản sao** (mọi phần tử trong `out` cùng trỏ tới một danh sách, cuối cùng đều rỗng).

**Cái giá:** số tổ hợp tăng rất nhanh. Chọn 4 trong 99 ghế một hàng đã là C(99, 4) = 3.764.376 cách. Quay lui chỉ hợp với n nhỏ, hoặc khi cắt tỉa được rất nhiều nhánh. SEAT-05 không cần quay lui, vì "liền nhau" đã thu hẹp ứng viên còn **cols − N + 1** đoạn mỗi hàng.

---

## 5. Quy hoạch động (Dynamic Programming, DP)

### 5.1. Vấn đề: đệ quy tính đi tính lại

Dãy Fibonacci: `fib(0) = 0`, `fib(1) = 1`, `fib(n) = fib(n−1) + fib(n−2)`. Viết thẳng từ định nghĩa:

```java
static long fib(int n) {
  return n <= 1 ? n : fib(n - 1) + fib(n - 2);
}
```

Cây lời gọi của `fib(5)`:

```
                         fib(5)
                ┌──────────┴──────────┐
             fib(4)                 fib(3)
          ┌─────┴─────┐            ┌──┴──┐
       fib(3)       fib(2)      fib(2) fib(1)
       ┌──┴──┐      ┌──┴──┐     ┌──┴──┐
    fib(2) fib(1) fib(1) fib(0) fib(1) fib(0)
    ┌──┴──┐
 fib(1) fib(0)
```

`fib(3)` bị tính **2 lần**, `fib(2)` **3 lần**, `fib(1)` **5 lần**: 15 lời gọi cho một con số nhỏ. Mình đếm số lời gọi thật:

| n | fib(n) | Lời gọi (đệ quy thẳng) | Lời gọi (có nhớ) |
|---|---|---|---|
| 10 | 55 | 177 | |
| 20 | 6.765 | 21.891 | |
| 30 | 832.040 | **2.692.537** | **59** |
| 40 | 102.334.155 | **331.160.281** | |

Số lời gọi tăng theo hàm mũ, khoảng 1,6 lần mỗi khi n tăng 1. Nhưng thật ra chỉ có **n + 1 bài toán con khác nhau** (`fib(0)` tới `fib(n)`).

### 5.2. Ý tưởng: mỗi bài toán con chỉ tính một lần

**Quy hoạch động** = đệ quy + **nhớ kết quả bài toán con**. Hai cách viết:

**Top-down (có nhớ, memoization):** giữ nguyên đệ quy, thêm một bảng tra. Gặp bài toán con đã giải thì lấy kết quả ra.

```java
static long fibMemo(int n, long[] memo) {   // memo dài n + 1, khởi tạo toàn 0
  if (n <= 1) {
    return n;
  }
  if (memo[n] != 0) {
    return memo[n];                           // đã tính rồi
  }
  memo[n] = fibMemo(n - 1, memo) + fibMemo(n - 2, memo);
  return memo[n];
}
```

**Bottom-up (điền bảng, tabulation):** bỏ đệ quy, tính từ bài toán nhỏ nhất lên. Không lo tràn stack.

```java
static long fibTable(int n) {
  long prev = 0;   // fib(i)
  long cur = 1;    // fib(i + 1)
  for (int i = 0; i < n; i++) {
    long next = prev + cur;
    prev = cur;
    cur = next;
  }
  return prev;     // fib(n)
}
```

Cả hai đều O(n). Bản bottom-up còn chỉ cần O(1) bộ nhớ vì mỗi bước chỉ cần hai giá trị trước đó.

### 5.3. Khi nào dùng DP?

Hai dấu hiệu, cần **cả hai**:

1. **Bài toán con chồng lấn** (overlapping subproblems): cùng một bài toán con xuất hiện nhiều lần (như `fib(3)` ở trên). Merge sort cũng chia bài toán con, nhưng hai nửa **không** chồng lấn, nên nhớ kết quả chẳng được gì.
2. **Cấu trúc con tối ưu** (optimal substructure): lời giải tốt nhất của bài lớn được ghép từ lời giải tốt nhất của bài con.

Câu hỏi trong đề thường có dạng "**số cách** để...", "**nhỏ nhất / lớn nhất** là bao nhiêu...".

### 5.4. Ví dụ TicketHub: mua đúng N vé rẻ nhất

Giả sử khi làm chính sách giá (DOM-04), ban tổ chức bán vé theo **gói** (ví dụ giả định, chưa có trong backlog):

| Gói | Số vé | Giá (nghìn đồng) | Giá mỗi vé |
|---|---|---|---|
| Lẻ | 1 | 250 | 250 |
| Nhóm 3 | 3 | 540 | 180 |
| Nhóm 5 | 5 | 850 | 170 |

Một nhóm **6 người** cần mua **đúng 6 vé**. Mua thế nào rẻ nhất?

**Bước 1: định nghĩa trạng thái.** `best[x]` = số tiền ít nhất để mua đúng x vé.

**Bước 2: công thức chuyển.** Muốn mua x vé, gói **cuối cùng** mua là một trong ba gói. Nếu gói cuối có s vé, giá p, thì phần còn lại là x − s vé, và phải mua phần đó rẻ nhất:

```
best[x] = min( best[x − 1] + 250,   (nếu x ≥ 1)
               best[x − 3] + 540,   (nếu x ≥ 3)
               best[x − 5] + 850 )  (nếu x ≥ 5)
```

**Bước 3: điều kiện ban đầu.** `best[0] = 0` (không mua gì thì không tốn gì).

**Bước 4: thứ tự tính.** `best[x]` chỉ cần các ô nhỏ hơn x, nên điền từ 0 lên.

**Bước 5: dựng lại lời giải.** Lưu thêm `choice[x]` = gói cuối cùng đã chọn ở ô x. Đi ngược từ N như dựng đường đi bằng `parent` ở G0.11.

Điền bảng:

| x | Từ x−1 (+250) | Từ x−3 (+540) | Từ x−5 (+850) | **best[x]** | Gói cuối | Cách mua |
|---|---|---|---|---|---|---|
| 0 | | | | **0** | | |
| 1 | 0+250 = 250 | | | **250** | 1 | 1 |
| 2 | 250+250 = 500 | | | **500** | 1 | 1+1 |
| 3 | 500+250 = 750 | 0+540 = 540 | | **540** | 3 | 3 |
| 4 | 540+250 = 790 | 250+540 = 790 | | **790** | 1 | 3+1 |
| 5 | 790+250 = 1040 | 500+540 = 1040 | 0+850 = 850 | **850** | 5 | 5 |
| 6 | 850+250 = 1100 | 540+540 = **1080** | 250+850 = 1100 | **1080** | 3 | **3+3** |
| 7 | 1080+250 = 1330 | 790+540 = 1330 | 500+850 = 1350 | **1330** | 1 | 3+3+1 |
| 8 | 1330+250 = 1580 | 850+540 = 1390 | 540+850 = 1390 | **1390** | 3 | 5+3 |
| 9 | 1390+250 = 1640 | 1080+540 = **1620** | 790+850 = 1640 | **1620** | 3 | 3+3+3 |
| 10 | 1620+250 = 1870 | 1330+540 = 1870 | 850+850 = **1700** | **1700** | 5 | 5+5 |

Ở các hàng x = 4, 7, 8 có hai cách cùng giá nhỏ nhất; bảng ghi cách được xét trước (gói nhỏ hơn trước), đúng như code bên dưới làm. Cột "Cách mua" là kết quả đi ngược `choice`.

**Nhóm 6 người: mua hai gói 3 vé, 1.080 nghìn.** Để ý: gói 5 có giá mỗi vé rẻ nhất, vậy mà cách tốt nhất **không dùng** gói 5. Mục 6.3 quay lại chuyện này.

```java
/** Số tiền ít nhất để mua đúng n vé. sizes[k] vé giá prices[k]. Trả -1 nếu không mua đúng được. O(n · số gói). */
static long cheapest(int n, int[] sizes, long[] prices) {
  long[] best = new long[n + 1];
  Arrays.fill(best, Long.MAX_VALUE);   // MAX = "chưa mua được"
  best[0] = 0;
  for (int x = 1; x <= n; x++) {
    for (int k = 0; k < sizes.length; k++) {
      int rest = x - sizes[k];
      if (rest >= 0 && best[rest] != Long.MAX_VALUE) {
        best[x] = Math.min(best[x], best[rest] + prices[k]);
      }
    }
  }
  return best[n] == Long.MAX_VALUE ? -1 : best[n];
}
```

Dòng `best[rest] != Long.MAX_VALUE` không thừa: nếu bỏ đi, `Long.MAX_VALUE + prices[k]` **tràn số** thành số âm rất nhỏ và "thắng" mọi phép `min`.

**Về tiền:** ở đây tính bằng `long` theo đơn vị nghìn đồng cho gọn. Trong TicketHub, số tiền là `Money` dùng `BigDecimal` (glossary). Một cách làm hợp lý là chạy DP trên số nguyên (đơn vị nhỏ nhất) rồi đổi sang `Money` ở ranh giới, thay vì nhồi `BigDecimal` vào bảng DP.

✅ **Tự kiểm tra 5:** Viết lại bài toán dưới dạng "**số cách** mua đúng 10 vé bằng các gói 1, 3, 5 (không tính thứ tự)". Công thức chuyển có còn là `min` không?

<details><summary>Đáp án</summary>

Không. Đếm số cách thì **cộng** chứ không lấy min, và để không đếm trùng (3+1 và 1+3 là một cách) phải duyệt **từng loại gói ở vòng ngoài**:

```java
long[] ways = new long[n + 1];
ways[0] = 1;
for (int s : sizes) {
  for (int x = s; x <= n; x++) {
    ways[x] += ways[x - s];
  }
}
```

Với n = 10: **7 cách** (10 vé lẻ; 3 + 7 lẻ; 3 + 3 + 4 lẻ; 3 + 3 + 3 + 1; 5 + 5 lẻ; 5 + 3 + 2 lẻ; 5 + 5). Đổi thứ tự hai vòng lặp sẽ đếm **hoán vị** (3+1 khác 1+3) và ra số lớn hơn.

</details>

---

## 6. Tham lam (greedy)

### 6.1. Ý tưởng

Thuật toán **tham lam** ở mỗi bước chọn cái **trông tốt nhất ngay lúc đó**, và **không bao giờ quay lại** sửa lựa chọn. Nhanh và đơn giản. Nhưng "tốt nhất lúc này" không phải lúc nào cũng dẫn tới "tốt nhất cuối cùng". Vì vậy với mỗi thuật toán tham lam, phải **chứng minh** nó đúng, hoặc tìm **phản ví dụ**.

### 6.2. Khi tham lam đúng: xếp lịch một hội trường

Hội trường A nhận nhiều yêu cầu tổ chức sự kiện trong một ngày. Hai sự kiện không được trùng giờ (khung giờ là nửa mở `[bắt đầu, kết thúc)`, nên sự kiện kết thúc lúc 11h và sự kiện bắt đầu lúc 11h không trùng). Muốn nhận **nhiều sự kiện nhất**.

| Sự kiện | A | B | C | D | E | F |
|---|---|---|---|---|---|---|
| Giờ | 8–11 | 9–10 | 10–13 | 11–12 | 12–15 | 14–16 |

**Tham lam: luôn chọn sự kiện kết thúc sớm nhất mà không trùng với những gì đã chọn.** Sắp theo giờ kết thúc rồi duyệt:

| Thứ tự (theo giờ kết thúc) | Giờ | Hội trường rảnh từ | Quyết định |
|---|---|---|---|
| B | 9–10 | (đầu ngày) | **Nhận**, rảnh từ 10 |
| A | 8–11 | 10 | Bỏ: bắt đầu 8 < 10 |
| D | 11–12 | 10 | **Nhận**, rảnh từ 12 |
| C | 10–13 | 12 | Bỏ |
| E | 12–15 | 12 | **Nhận**, rảnh từ 15 |
| F | 14–16 | 15 | Bỏ |

Kết quả: **B, D, E**, 3 sự kiện. Mình kiểm tra bằng vét cạn cả 2⁶ = 64 tập con: không tập nào nhận được 4 sự kiện.

**Vì sao đúng? Lập luận đổi chỗ (exchange argument).** Lấy một lịch tối ưu bất kỳ. Gọi X là sự kiện kết thúc sớm nhất trong **mọi** sự kiện. Nếu lịch tối ưu không chứa X, hãy thay sự kiện đầu tiên của nó bằng X. X kết thúc không muộn hơn sự kiện bị thay, nên không đụng các sự kiện còn lại; số sự kiện giữ nguyên. Vậy **luôn có một lịch tối ưu chứa lựa chọn tham lam đầu tiên**. Bỏ X và mọi sự kiện trùng với nó, phần còn lại là bài toán cùng dạng nhỏ hơn; lặp lại lập luận. Chi phí: O(n log n) cho bước sắp xếp.

**Các kiểu tham lam khác cho cùng bài này đều SAI**, và phản ví dụ rất nhỏ:

- *"Chọn sự kiện bắt đầu sớm nhất":* `[8–20), [9–10), [11–12), [13–14)`. Chọn 8–20 rồi hết chỗ: 1 sự kiện. Tối ưu: 3.
- *"Chọn sự kiện ngắn nhất":* `[8–12), [11–13), [12–16)`. Chọn 11–13 (ngắn nhất, 2 giờ), nó trùng cả hai sự kiện kia: 1 sự kiện. Tối ưu: 8–12 và 12–16, 2 sự kiện.

Bài học: cùng là "tham lam", **chọn sai tiêu chí là sai cả thuật toán**.

### 6.3. Khi tham lam sai: gói vé

Quay lại mục 5.4. Tham lam tự nhiên: "**ưu tiên gói có giá mỗi vé rẻ nhất**", tức lấy càng nhiều gói 5 càng tốt, rồi gói 3, rồi vé lẻ.

| N | Tham lam | Giá | DP (tối ưu) | Giá |
|---|---|---|---|---|
| 5 | 5 | 850 | 5 | 850 |
| **6** | 5 + 1 | **1.100** | 3 + 3 | **1.080** |
| 7 | 5 + 1 + 1 | 1.350 | 3 + 3 + 1 | 1.330 |
| 8 | 5 + 3 | 1.390 | 5 + 3 | 1.390 |
| 9 | 5 + 3 + 1 | 1.640 | 3 + 3 + 3 | 1.620 |
| 10 | 5 + 5 | 1.700 | 5 + 5 | 1.700 |

Với N = 6, tham lam lấy gói 5 trước rồi bị buộc mua một vé lẻ đắt (250). Lựa chọn "tốt nhất lúc đó" chặn mất lựa chọn tốt hơn về sau. Đây đúng là lý do cần DP: DP xét **mọi** gói cuối cùng có thể, không cam kết sớm.

Ví dụ kinh điển cùng dạng: trả 6 đồng bằng mệnh giá {1, 3, 4}. Tham lam: 4 + 1 + 1 (3 đồng xu). Tối ưu: 3 + 3 (2 đồng xu).

**Nhưng với tiền Việt Nam, tham lam lại đúng.** Mình dùng DP kiểm tra mọi số tiền từ 1 nghìn tới 3 triệu với các mệnh giá 1, 2, 5, 10, 20, 50, 100, 200, 500 nghìn: cách "lấy tờ lớn nhất trước" luôn cho số tờ ít nhất. Các hệ mệnh giá có tính chất này gọi là hệ **chuẩn tắc** (canonical). Tham lam đúng hay sai phụ thuộc vào **dữ liệu cụ thể**, không chỉ vào dạng bài toán.

### 6.4. Khi tham lam sai: SEAT-05 theo kiểu "hàng gần nhất trước"

Mục 1.3 và 3.4: tham lam theo hàng chọn A6–A8 (điểm 15), trong khi B4–B6 có điểm 11. Lựa chọn "hàng A gần sân khấu nhất" trông tốt nhất lúc đó, nhưng hàm mục tiêu thật là **tổng khoảng cách**, gồm cả độ lệch ngang. Vì vậy SEAT-05 **chấm điểm mọi ứng viên** rồi mới chọn. Sliding window làm việc đó trong O(rows × cols), nên không cần đánh cược vào tham lam.

### 6.5. Kiểm tra tham lam bằng vét cạn

Cách thực dụng nhất để biết một ý tưởng tham lam có đúng không: viết thêm một lời giải **vét cạn** (chậm nhưng chắc đúng), chạy cả hai trên hàng nghìn bộ dữ liệu ngẫu nhiên **nhỏ**, so kết quả. Chỉ cần một bộ khác nhau là có phản ví dụ. Mình đã làm đúng như vậy với bảng giá gói vé và với tiền Việt Nam ở trên. Đây cũng là kiểu test bạn đã gặp ở G0.09 (so heap tự cài với `PriorityQueue`).

---

## 7. Chọn kỹ thuật nào?

| Dấu hiệu trong đề | Thử trước | Vì sao |
|---|---|---|
| Mảng **đã sắp**, tìm cặp hoặc bộ ba thỏa điều kiện tổng | Two pointers ngược chiều | Mỗi bước loại cả một hàng hoặc cột cặp |
| Gộp hoặc so hai dãy đã sắp | Two pointers cùng chiều | Mỗi phần tử xét một lần |
| "Đoạn **liên tiếp** dài N", "N ghế **liền nhau**" | Sliding window cố định | Cửa sổ kề nhau chồng lấn N − 1 phần tử |
| "Đoạn liên tiếp dài nhất / ngắn nhất thỏa..." với giá trị không âm | Sliding window thay đổi | Điều kiện đơn điệu khi co/giãn |
| Cấu trúc tự lặp lại (cây, thư mục, chia đôi) | Đệ quy | Lời giải tự nhiên theo cấu trúc |
| "Liệt kê **mọi**" tổ hợp, hoán vị, cách xếp | Quay lui | Duyệt cây quyết định, cắt tỉa |
| "**Số cách**", "ít nhất / nhiều nhất", bài toán con lặp lại | Quy hoạch động | Mỗi bài toán con giải một lần |
| Có tiêu chí cục bộ **chứng minh được** (lập luận đổi chỗ) | Tham lam | Nhanh, đơn giản; nhớ đối chiếu vét cạn |

Không chắc? Bắt đầu bằng **vét cạn** cho đúng, đo, rồi mới tối ưu. Lời giải vét cạn còn dùng làm "đáp án chuẩn" để test lời giải nhanh.

---

## 8. Luyện tập

Viết vào file nháp **ngoài repo** (ví dụ `TechniquePractice.java`), chạy bằng `java TechniquePractice.java`. Kẹt quá 20 phút thì mở gợi ý; đã mở lời giải thì xóa code, đợi 10 phút, viết lại.

### Bài 1: two pointers trên giấy

Bảng giá `[150, 200, 350, 500, 650, 800, 1200]`. Tìm **mọi** cặp có tổng 1.000 bằng two pointers. Ghi từng bước.

<details><summary>Đáp án Bài 1</summary>

| i (giá) | j (giá) | Tổng | Hành động |
|---|---|---|---|
| 150 | 1200 | 1350 | j-- |
| 150 | 800 | 950 | i++ |
| 200 | 800 | 1000 | **ghi nhận**, i++, j-- |
| 350 | 650 | 1000 | **ghi nhận**, i++, j-- |
| 500 | 500 | | i == j, dừng |

Hai cặp: 200 + 800, 350 + 650.

</details>

### Bài 2: `freeWindows` và các ca biên

Cài `freeWindows(boolean[] free, int n)` ở mục 3.2 và kiểm tra:

| Hàng (T = trống, F = không) | n | Mong đợi (chỉ số bắt đầu, từ 0) |
|---|---|---|
| `T T F T T T F T` | 3 | `[3]` |
| `T T F T T T F T` | 1 | `[0, 1, 3, 4, 5, 7]` |
| `T T F T T T F T` | 2 | `[0, 3, 4]` |
| `T T T T` | 4 (= số cột) | `[0]` |
| `F F F F` (hàng kín) | 1 | `[]` |
| `T F T F T` (rải rác) | 2 | `[]` |
| `T T T` | 5 (> số cột) | `[]` |

### Bài 3: cửa sổ thay đổi, đoạn ghế trống dài nhất

Viết `int longestFreeRun(boolean[] free)`: độ dài đoạn ghế trống liền nhau dài nhất. Với `T T F T T T F T` mong đợi 3; hàng kín: 0; hàng trống hết 8 ghế: 8.

Sau đó viết `longestWithinBudget` (mục 3.5) và kiểm tra: `[300, 200, 200, 500, 100, 100, 400]`, ngân sách 600 → 3; ngân sách 100 → 1; ngân sách 50 → 0.

### Bài 4: quay lui

Viết `choose` (mục 4.4). Kiểm tra: chọn 3 trong `A1, A2, A5, B3, B4` → 10 tổ hợp đúng thứ tự như mục 4.4; chọn 0 → một tổ hợp rỗng `[[]]`; chọn 6 → `[]`.

### Bài 5: quy hoạch động

(a) Cài `cheapest` (mục 5.4) và một hàm `packsFor(n)` trả danh sách gói đã mua (dựng lại từ `choice`). Mong đợi: n = 6 → 1.080, các gói `[3, 3]`; n = 9 → 1.620, `[3, 3, 3]`; n = 0 → 0, `[]`.

(b) Đổi bảng giá thành chỉ có gói 3 và gói 5 (bỏ vé lẻ). `cheapest(4)` phải trả −1 (không mua **đúng** 4 vé được), `cheapest(8)` = 1.390.

(c) Viết bản tham lam "gói to trước" và chạy so với DP cho mọi n từ 0 tới 30. Liệt kê các n mà tham lam đắt hơn.

### Bài 6: tham lam xếp lịch, đối chiếu vét cạn

Viết `List<String> maxEvents(List<Slot> slots)` với `record Slot(String name, int start, int end)`, chọn theo giờ kết thúc sớm nhất. Với bảng ở mục 6.2 phải ra `[B, D, E]`. Viết thêm bản vét cạn (thử mọi tập con, chỉ dùng cho n ≤ 15) và so **số lượng** sự kiện trên 1.000 bộ dữ liệu ngẫu nhiên, mỗi bộ 8 sự kiện.

<details><summary>💡 Gợi ý</summary>

- Bài 2: ca "n > số cột" tự nhiên ra rỗng vì `left` không bao giờ ≥ 0. Đừng thêm `if` riêng nếu không cần.
- Bài 3: `longestFreeRun` là cửa sổ thay đổi mà "co trái" là **nhảy thẳng** `left` tới sau ghế không trống; viết gọn bằng một biến đếm `run`.
- Bài 5(a): mảng `choice[x]` lưu chỉ số gói ở lần `best[x]` được cập nhật. Đi ngược: `x -= sizes[choice[x]]`.
- Bài 5(c): khác nhau ở n = 6, 7, 9, 11, 12, ...
- Bài 6: vét cạn dùng bitmask `for (int mask = 0; mask < (1 << n); mask++)`, kiểm tra tập con có trùng giờ không bằng cách sắp theo giờ bắt đầu rồi so từng cặp kề nhau.

</details>

<details><summary>🔑 Lời giải Bài 3, 5, 6</summary>

```java
static int longestFreeRun(boolean[] free) {
  int best = 0;
  int run = 0;
  for (boolean f : free) {
    run = f ? run + 1 : 0; // gặp ghế không trống: cửa sổ co về rỗng
    best = Math.max(best, run);
  }
  return best;
}

static List<Integer> packsFor(int n, int[] sizes, long[] prices) {
  long[] best = new long[n + 1];
  int[] choice = new int[n + 1];
  Arrays.fill(best, Long.MAX_VALUE);
  best[0] = 0;
  for (int x = 1; x <= n; x++) {
    for (int k = 0; k < sizes.length; k++) {
      int rest = x - sizes[k];
      if (rest >= 0 && best[rest] != Long.MAX_VALUE && best[rest] + prices[k] < best[x]) {
        best[x] = best[rest] + prices[k];
        choice[x] = k;
      }
    }
  }
  if (best[n] == Long.MAX_VALUE) {
    return List.of(); // không mua đúng n vé được
  }
  List<Integer> packs = new ArrayList<>();
  for (int x = n; x > 0; x -= sizes[choice[x]]) {
    packs.add(sizes[choice[x]]);
  }
  return packs;
}

record Slot(String name, int start, int end) {}

static List<String> maxEvents(List<Slot> slots) {
  List<Slot> byEnd = new ArrayList<>(slots);
  byEnd.sort(Comparator.comparingInt(Slot::end));
  List<String> chosen = new ArrayList<>();
  int freeFrom = Integer.MIN_VALUE;
  for (Slot s : byEnd) {
    if (s.start() >= freeFrom) { // nửa mở: kết thúc 11h, bắt đầu 11h là không trùng
      chosen.add(s.name());
      freeFrom = s.end();
    }
  }
  return chosen;
}
```

`packsFor(6, ...)` trả `[3, 3]`; `packsFor(9, ...)` trả `[3, 3, 3]`. Với bảng chỉ có gói 3 và 5, `packsFor(8, ...)` trả `[3, 5]` (gói mua cuối cùng đứng đầu, vì ta đi ngược từ n), còn `packsFor(4, ...)` trả `[]`.

Bài 5(c): trong khoảng 0–30, tham lam đắt hơn DP ở n = 6, 7, 9, 11, 12, 14, 16, 17, 19, 21, 22, 24, 26, 27, 29.

</details>

### Tự hỏi lại sau khi làm xong

1. `freeWindows` có còn O(cols) không nếu bạn thay biến đếm bằng việc gọi `Arrays.stream(free, left, right + 1).allMatch(...)` ở mỗi bước?
2. Vì sao DP gói vé không thể giải bằng sliding window, dù cả hai đều "dùng lại kết quả cũ"?
3. Bạn đổi hàm điểm SEAT-05 thành "hàng × 100 + độ lệch ngang". Thuật toán sliding window có phải sửa không?

<details><summary>Đáp án</summary>

1. Không. Mỗi bước lại duyệt N ghế, quay về O(cols × N). Gọn về chữ nhưng mất đúng cái lợi của sliding window.
2. Sliding window chỉ dùng được khi lời giải là một **đoạn liên tiếp** và cập nhật được bằng "một vào, một ra". Mua gói vé là chọn một **tổ hợp** gói, phần dùng lại là các bài toán con `best[x − s]` ở những vị trí cách xa nhau, không phải một cửa sổ trượt.
3. Không, miễn là điểm của nhóm vẫn là **tổng điểm từng ghế**: cửa sổ vẫn cộng ghế vào, trừ ghế ra. Chỉ phải sửa hàm `distance`. Nếu điểm nhóm không còn là tổng (ví dụ "ghế tệ nhất trong nhóm"), phải duy trì thứ khác trong cửa sổ (ví dụ deque giữ giá trị lớn nhất). Đây là lý do nên tách hàm điểm ra một chỗ.

</details>

---

## 9. Áp dụng vào TicketHub: SEAT-05

Nhắc lại acceptance criteria của [SEAT-05](../../TicketHub-M0-Backlog.md): sliding window O(rows × cols), hàm điểm rõ ràng, không có kết quả thì trả rỗng và thông báo, test biên N = 1, N = số cột, hàng kín, ghế rải rác.

Phần này đi qua **6 quyết định thiết kế**. Code hoàn chỉnh trong `<details>` cuối phần, chỉ mở sau khi tự làm.

### 9.1. Quyết định 1: method nằm ở đâu?

Gợi ý ghế chỉ **đọc** trạng thái ghế, không đổi gì. Dữ liệu nó cần nằm trong `SeatMap` (lưới ghế của một sự kiện, theo [class diagram](../../architecture/class-diagram-m0.md)). Vậy:

- `SeatMap.suggest(int count)`: thuật toán.
- `Event.suggest(int count)`: ủy quyền sang `SeatMap`, vì `Event` là aggregate root và là cửa duy nhất để bên ngoài chạm vào ghế.
- Use case `SuggestSeats` ở tầng `application` gọi `Event`, tầng `cli` in kết quả.

Gợi ý **không giữ ghế**. Nếu khách đồng ý thì gọi tiếp `seat hold` (SEAT-03); giữa hai lệnh, người khác có thể đã giữ mất. Ghi điều này vào thông báo cho người dùng, và nhớ rằng ở CONC-02 nó trở thành câu chuyện "kiểm tra rồi hành động" (check-then-act).

### 9.2. Quyết định 2: hàm điểm ở một chỗ, có javadoc

Hàm `distance(row, col, cols)` ở mục 3.3 là một **static method riêng**, javadoc ghi rõ công thức, đơn vị (khoảng cách nhân đôi), và "nhỏ hơn là tốt hơn".

Có nên làm hẳn một interface `SeatScoring` (Strategy, như `PricingPolicy` ở DOM-04) để thay hàm điểm lúc chạy? Lý lẽ ủng hộ: ban tổ chức có thể muốn kiểu sân khác. Lý lẽ phản đối: hiện chỉ có **một** cách chấm điểm, backlog không yêu cầu thay đổi; thêm interface lúc này là YAGNI ([G3.01](../gd3-thiet-ke/01-nguyen-ly.md)). Khuyến nghị cho M0: **một static method**, tách riêng để sau này nâng lên interface chỉ cần một bước refactor.

### 9.3. Quyết định 3: số nguyên, và quy tắc phá hòa xác định

- Dùng **khoảng cách nhân đôi** để mọi điểm là số nguyên. So sánh `double` để chọn "tốt nhất" có thể cho kết quả khác nhau chỉ vì sai số làm tròn.
- Phá hòa: **hàng trên hơn, rồi lệch trái hơn**. Cài bằng cách duyệt theo thứ tự đó và chỉ cập nhật khi điểm **nhỏ hơn hẳn**. Ghi vào javadoc, có test riêng (C3–C5 và C4–C6 hòa 17).

### 9.4. Quyết định 4: "trống" là gì?

Chỉ `AVAILABLE` (`seat.isAvailable()`, đã có sẵn trong `Seat`). `HELD` không trống, dù có thể hết hạn trong vài giây tới. Muốn chính xác hơn thì use case gọi `expireHolds(now)` (SEAT-03) **trước** khi gợi ý, đúng nguyên tắc "hết hạn khi truy cập" ở G0.09.

### 9.5. Quyết định 5: đầu vào sai và không có kết quả

| Tình huống | Xử lý | Lý do |
|---|---|---|
| `count <= 0` | `InvalidInputException` | Lỗi nhập liệu, như mọi lỗi định dạng khác trong `domain.error` |
| `count > số cột` | Trả `List.of()` | Hợp lệ về mặt nhập liệu, chỉ là không có kết quả (AC: "trả danh sách rỗng") |
| Không còn đoạn nào đủ N ghế | Trả `List.of()` | Như trên; `cli` in "Không tìm được N ghế liền nhau" |

Kiểu trả về: `List<SeatCode>` bất biến, sắp từ trái sang phải. `SeatCode` đã là value object có thứ tự tự nhiên, nên `cli` in thẳng được.

### 9.6. Quyết định 6: test những gì?

| # | Given (sơ đồ mục 1.1 trừ khi ghi khác) | When | Then |
|---|---|---|---|
| 1 | Sơ đồ mẫu | `suggest(3)` | `[B4, B5, B6]` |
| 2 | Sơ đồ mẫu | `suggest(1)` | `[A6]` (hòa điểm 3 với B4; hàng A thắng) |
| 3 | Sơ đồ mẫu | `suggest(8)` (= số cột) | `[C1..C8]`, hàng duy nhất trống hết |
| 4 | Sơ đồ mẫu | `suggest(9)` | `[]` |
| 5 | Mọi hàng kín | `suggest(1)` | `[]` |
| 6 | Ghế trống rải rác, không có 2 ghế nào kề nhau | `suggest(2)` | `[]` |
| 7 | Hàng C trống hết, các hàng khác kín | `suggest(3)` | `[C3, C4, C5]` (hòa 17 với C4–C6; lệch trái thắng) |
| 8 | Sơ đồ mẫu | `suggest(0)`, `suggest(-1)` | `InvalidInputException` |
| 9 | Ghế đang `HELD` nằm giữa một đoạn trống | `suggest(...)` | Không gợi ý đoạn chứa ghế đó |
| 10 | Sơ đồ mẫu | Gọi `suggest(3)` | Không ghế nào đổi trạng thái (chỉ đọc) |

### 9.7. Ghi chú Big-O cho PR

```markdown
### Cấu trúc dữ liệu và độ phức tạp
- `SeatMap.suggest(n)`: sliding window cửa sổ cố định n trên từng hàng, duy trì số ghế trống
  và tổng điểm (cộng ghế vào, trừ ghế ra). O(rows × cols) thời gian, O(1) bộ nhớ phụ, không phụ thuộc n.
- Điểm ghế = khoảng cách Manhattan (nhân đôi để là số nguyên) tới tâm mép sân khấu; điểm nhóm = tổng.
  Nhỏ hơn là tốt hơn. Hòa: hàng trên trước, rồi lệch trái trước.
- Đã cân nhắc: kiểm tra lại n ghế ở mỗi vị trí (O(rows × cols × n)); tham lam "hàng gần nhất trước"
  (sai: chọn A6–A8 điểm 15 thay vì B4–B6 điểm 11 trên sơ đồ test).
- Ở M0 (≤ 26 × 99 ghế) cả cách ngây thơ cũng đủ nhanh; chọn sliding window theo yêu cầu backlog
  và để chuẩn bị cho tải lớn ở M8.
```

### 9.8. Lời giải tham khảo

Chỉ mở khi đã tự code xong và test đã xanh.

<details>
<summary>🔑 Phần lõi của <code>SeatMap.suggest</code></summary>

Giả sử `SeatMap` (SEAT-01) lưu ghế trong mảng 2 chiều `Seat[][] grid`, hàng `r` ứng với chữ `'A' + r`, cột `c` ứng với số ghế `c + 1`.

```java
/**
 * Gợi ý {@code count} ghế trống liền nhau trên cùng hàng, gần tâm sân khấu nhất.
 *
 * <p>Điểm một ghế = {@link #distance}; điểm nhóm = tổng điểm các ghế; nhỏ hơn là tốt hơn. Hòa thì
 * chọn hàng trên hơn, rồi lệch trái hơn. Chỉ đọc, không đổi trạng thái ghế.
 *
 * <p>O(rows × cols): sliding window cố định, mỗi ghế vào và ra cửa sổ đúng một lần.
 *
 * @return các mã ghế từ trái sang phải, hoặc danh sách rỗng nếu không có đoạn nào đủ
 * @throws InvalidInputException nếu {@code count <= 0}
 */
public List<SeatCode> suggest(int count) {
  if (count <= 0) {
    throw new InvalidInputException("Số ghế cần gợi ý phải lớn hơn 0, nhận được " + count);
  }
  int rows = grid.length;
  int cols = grid[0].length;
  int bestScore = Integer.MAX_VALUE;
  int bestRow = -1;
  int bestStart = -1;
  for (int r = 0; r < rows; r++) {
    int free = 0;
    int sum = 0;
    for (int right = 0; right < cols; right++) {
      if (grid[r][right].isAvailable()) {
        free++;
        sum += distance(r, right, cols);
      }
      int left = right - count + 1;
      if (left < 0) {
        continue;
      }
      if (free == count && sum < bestScore) { // < (không phải <=): giữ ứng viên trên hơn, trái hơn
        bestScore = sum;
        bestRow = r;
        bestStart = left;
      }
      if (grid[r][left].isAvailable()) {
        free--;
        sum -= distance(r, left, cols);
      }
    }
  }
  if (bestRow < 0) {
    return List.of();
  }
  List<SeatCode> result = new ArrayList<>(count);
  for (int c = bestStart; c < bestStart + count; c++) {
    result.add(new SeatCode((char) (SeatCode.FIRST_ROW + bestRow), c + 1));
  }
  return List.copyOf(result);
}

/**
 * Khoảng cách Manhattan từ ghế tới tâm mép sân khấu, NHÂN ĐÔI để luôn là số nguyên
 * (tâm hàng có thể nằm giữa hai ghế khi số cột chẵn).
 */
static int distance(int row, int col, int cols) {
  return 2 * row + Math.abs(2 * col - (cols - 1));
}
```

Chạy với sơ đồ mẫu: `suggest(3)` → `[B4, B5, B6]`, `suggest(1)` → `[A6]`, `suggest(8)` → `[C1, ..., C8]`, `suggest(9)` → `[]`.

</details>

---

## 10. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Two pointers trên mảng **chưa sắp** | Lập luận "bỏ được cả hàng/cột" dựa vào thứ tự; không có thứ tự là bỏ sót cặp | Sắp trước, O(n log n) |
| Sliding window: quên trừ ghế ra, hoặc trừ ghế không trống | Số đếm hoặc tổng điểm lệch dần, gợi ý sai mà không báo lỗi | Trừ đúng điều kiện đã dùng lúc cộng (`isAvailable`) |
| Lệch một ở `left = right − n + 1` | Cửa sổ dài n − 1 hoặc n + 1 | Test n = 1 và n = số cột |
| Cửa sổ thay đổi với giá trị âm | Co trái không còn làm tổng giảm, thuật toán sai | Chỉ dùng khi giá trị không âm; nếu không, dùng prefix sum hoặc cách khác |
| Kiểm tra lại cả cửa sổ ở mỗi bước | Quay về O(n × N), mất lợi ích | Duy trì số liệu tóm tắt, cộng vào trừ ra |
| So điểm bằng `double` | Sai số làm tròn làm hai đoạn "bằng nhau" thành khác nhau, kết quả lúc này lúc khác | Nhân đôi để dùng số nguyên |
| Đệ quy thiếu điều kiện dừng, hoặc bước không thu nhỏ | Đệ quy vô hạn, `StackOverflowError` | Viết điều kiện dừng trước tiên |
| Đệ quy sâu theo kích thước dữ liệu | Tràn stack ở vài chục nghìn tầng | Vòng lặp, hoặc DP bottom-up |
| Quay lui quên hoàn tác, hoặc lưu tham chiếu thay vì bản sao | Kết quả lẫn lộn hoặc rỗng | `removeLast()` sau lời gọi; `List.copyOf(picked)` |
| DP cộng vào `Long.MAX_VALUE` | Tràn số thành số âm, "thắng" mọi `min` | Kiểm tra "chưa đạt được" trước khi cộng |
| Dùng tham lam mà không chứng minh | Sai ở các ca như gói vé N = 6 | Lập luận đổi chỗ, hoặc đối chiếu vét cạn trên dữ liệu nhỏ |
| Tie-break ngầm theo chi tiết cài đặt | Đổi thứ tự vòng lặp là đổi kết quả, test đỏ khó hiểu | Ghi quy tắc phá hòa vào javadoc và test |

---

## 11. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Tìm hai số trong mảng có tổng bằng target (LeetCode 1 và 167). Có những cách nào?</summary>

Mảng **đã sắp** (167): two pointers, O(n) thời gian, O(1) bộ nhớ. Mảng **chưa sắp** (1): hash map lưu "giá trị → chỉ số", với mỗi x tra `target − x`, O(n) thời gian, O(n) bộ nhớ ([G0.07](07-hash-map-set.md)). Hoặc sắp rồi two pointers, O(n log n), nhưng mất chỉ số gốc nếu không lưu kèm. Nên giải thích vì sao di chuyển con trỏ không bỏ sót cặp (mục 2.3).

</details>

<details>
<summary><b>Q2.</b> Chuỗi con dài nhất không lặp ký tự (LeetCode 3). Vì sao là O(n)?</summary>

Cửa sổ thay đổi: `right` tiến, thêm ký tự vào một set (hoặc map ký tự → vị trí cuối). Gặp ký tự đã có trong cửa sổ thì co `left` tới sau lần xuất hiện trước của nó. Mỗi ký tự vào và ra cửa sổ tối đa một lần, nên tổng số bước của hai con trỏ ≤ 2n: O(n) khấu hao, dù có vòng lặp lồng.

</details>

<details>
<summary><b>Q3.</b> Khác nhau giữa đệ quy có nhớ (top-down) và điền bảng (bottom-up)?</summary>

Cùng độ phức tạp thời gian. Top-down viết gần với định nghĩa đệ quy, chỉ tính các bài toán con thật sự cần, nhưng có chi phí gọi hàm và có thể tràn stack khi sâu. Bottom-up cần xác định thứ tự tính, nhưng không đệ quy, và thường tối ưu được bộ nhớ (Fibonacci chỉ cần 2 biến; nhiều bài 2 chiều chỉ cần giữ một hàng).

</details>

<details>
<summary><b>Q4.</b> Coin Change (LeetCode 322): vì sao tham lam không đủ? Độ phức tạp DP?</summary>

Với mệnh giá {1, 3, 4} và 6: tham lam cho 4 + 1 + 1 (3 đồng), tối ưu 3 + 3 (2 đồng). DP: `best[x] = min(best[x − c] + 1)` với mọi mệnh giá c, O(amount × số mệnh giá) thời gian, O(amount) bộ nhớ. Đáng nói thêm: với hệ mệnh giá "chuẩn tắc" như tiền Việt Nam, tham lam lại đúng; nhưng muốn khẳng định phải chứng minh hoặc kiểm tra, không giả định.

</details>

<details>
<summary><b>Q5.</b> Xếp được nhiều cuộc họp nhất vào một phòng (LeetCode 435 dạng ngược). Chứng minh tham lam đúng.</summary>

Chọn cuộc họp kết thúc sớm nhất, bỏ các cuộc trùng với nó, lặp lại. Chứng minh bằng đổi chỗ: lấy một lời giải tối ưu, thay cuộc họp đầu tiên của nó bằng cuộc kết thúc sớm nhất; vì kết thúc không muộn hơn nên không xung đột với phần còn lại, số cuộc không đổi. Quy nạp cho phần còn lại. Nên kể thêm phản ví dụ cho tiêu chí "bắt đầu sớm nhất" và "ngắn nhất" (mục 6.2).

</details>

<details>
<summary><b>Q6.</b> Gợi ý N ghế liền nhau tốt nhất trong sơ đồ R × C. Trình bày thiết kế.</summary>

Định nghĩa hàm điểm rõ ràng trước (ví dụ tổng khoảng cách tới tâm sân khấu, số nguyên). Với mỗi hàng, sliding window cố định N, duy trì số ghế trống và tổng điểm; cửa sổ có đủ N ghế trống là ứng viên. O(R × C), không phụ thuộc N. Nêu quy tắc phá hòa, ca biên (N > C, hàng kín), và vì sao không dùng tham lam theo hàng (có phản ví dụ). Mở rộng: ghép nhóm qua nhiều hàng (không còn là đoạn liên tiếp, cần cách khác), cập nhật gợi ý khi có nhiều yêu cầu đồng thời.

</details>

---

## 12. Ôn tập

### 12.1. Tóm tắt

- **Two pointers:** hai chỉ số chỉ tiến, mỗi bước loại được một phần không gian tìm kiếm. Ngược chiều trên mảng đã sắp (tìm cặp), cùng chiều để trộn. O(n).
- **Sliding window:** đoạn liên tiếp, duy trì số liệu tóm tắt bằng "cộng vào, trừ ra". Cố định N: SEAT-05, O(rows × cols). Thay đổi: co trái khi vi phạm, cần tính đơn điệu (giá trị không âm), O(n) khấu hao.
- **Đệ quy:** điều kiện dừng + bước thu nhỏ; mỗi lời gọi một khung trên call stack, sâu quá thì tràn. **Quay lui:** thử, đi sâu, hoàn tác; số tổ hợp bùng nổ.
- **Quy hoạch động:** bài toán con chồng lấn + cấu trúc con tối ưu → mỗi bài toán con giải một lần. Định nghĩa trạng thái, công thức chuyển, điều kiện ban đầu, thứ tự tính, dựng lại lời giải.
- **Tham lam:** chọn tốt nhất lúc này, không quay lại. Chứng minh bằng đổi chỗ hoặc bác bỏ bằng phản ví dụ; đối chiếu vét cạn.
- **SEAT-05:** hàm điểm số nguyên ở một chỗ, sliding window chấm **mọi** ứng viên, phá hòa xác định, chỉ đọc.

### 12.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Two pointers ngược chiều cần điều kiện gì? | Mảng đã sắp |
| Vì sao sliding window cố định là O(n) chứ không O(n × N)? | Mỗi phần tử vào và ra cửa sổ đúng một lần, cập nhật O(1) |
| Cửa sổ thay đổi cần điều kiện gì về dữ liệu? | Đơn điệu: co trái thì "tệ đi" không xảy ra (ví dụ giá trị không âm) |
| Hai phần bắt buộc của đệ quy? | Điều kiện dừng, bước thu nhỏ |
| Hai dấu hiệu để dùng DP? | Bài toán con chồng lấn, cấu trúc con tối ưu |
| fib(30) đệ quy thẳng gọi bao nhiêu lần? Có nhớ? | Khoảng 2,7 triệu; 59 |
| Tham lam xếp lịch chọn theo tiêu chí nào? | Kết thúc sớm nhất |
| Phản ví dụ tham lam cho gói vé {1:250, 3:540, 5:850}? | N = 6: tham lam 5+1 = 1.100, tối ưu 3+3 = 1.080 |
| Vì sao điểm SEAT-05 nhân đôi khoảng cách? | Để luôn là số nguyên khi tâm nằm giữa hai ghế |
| Gợi ý tốt nhất cho N = 3 trên sơ đồ mẫu? | B4–B6, điểm 11 |

### 12.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người bạn: **"Vì sao để tìm 3 ghế liền nhau đẹp nhất, máy không cần đếm lại từng nhóm 3 ghế?"** và **"Vì sao mua gói vé rẻ nhất tính theo từng vé lại không phải lúc nào cũng rẻ nhất cho cả nhóm?"** Nếu bạn dùng được hình ảnh "khung cửa sổ tàu hỏa" và ví dụ nhóm 6 người, là bạn đã hiểu bài.

### 12.4. Luyện thêm (LeetCode, từ dễ đến khó)

| Bài | Kỹ thuật | Liên hệ |
|---|---|---|
| 167 Two Sum II | Two pointers ngược chiều | Mục 2.2 |
| 88 Merge Sorted Array | Two pointers cùng chiều | Mục 2.4 |
| 643 Maximum Average Subarray I | Cửa sổ cố định | Mục 3.2 |
| 209 Minimum Size Subarray Sum | Cửa sổ thay đổi | Mục 3.5 |
| 3 Longest Substring Without Repeating Characters | Cửa sổ thay đổi + set | Q2 |
| 77 Combinations | Quay lui | Mục 4.4 |
| 70 Climbing Stairs | DP cơ bản (giống Fibonacci) | Mục 5.2 |
| 322 Coin Change | DP "ít nhất" | Mục 5.4, Q4 |
| 518 Coin Change II | DP "số cách" | Tự kiểm tra 5 |
| 435 Non-overlapping Intervals | Tham lam theo giờ kết thúc | Mục 6.2 |

## Đọc thêm

- *Introduction to Algorithms* (CLRS), bản thứ 3: chương 4 (chia để trị và đệ quy), chương 15 "Dynamic Programming", chương 16 "Greedy Algorithms" (mục 16.1 chính là bài xếp lịch ở mục 6.2, kèm chứng minh đầy đủ).
- *Grokking Algorithms* (Aditya Bhargava): chương 3 (đệ quy, call stack), chương 8 (tham lam), chương 9 (quy hoạch động). Nhiều hình vẽ, hợp để đọc lần đầu.
- *Algorithm Design* (Kleinberg & Tardos): chương 4 (tham lam, kỹ thuật "greedy stays ahead" và lập luận đổi chỗ), chương 6 (quy hoạch động).
- NeetCode roadmap (neetcode.io/roadmap): các nhóm Two Pointers, Sliding Window, Backtracking, 1-D Dynamic Programming, Greedy.
