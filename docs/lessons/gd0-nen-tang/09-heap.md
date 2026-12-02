# G0.09 — Heap và Priority Queue

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (Sprint 2) |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1–2 giờ · Áp dụng SEAT-03: 1 buổi |
| **Cần biết trước** | [G0.04 Big-O](04-big-o.md) (log n là gì) · [G0.05 Mảng](05-mang-danh-sach.md) (truy cập theo chỉ số) · `Comparator` trong [G0.01](01-java-hien-dai.md) |
| **Dùng cho** | **SEAT-03** giữ ghế có hạn (chính) · SEAT-09 Dijkstra · M3 so sánh với Redis TTL |
| **Roadmap** | GĐ0 — Cấu trúc dữ liệu: heap |

## Mục tiêu bài học

Học xong bài này, bạn **làm được** (không chỉ "biết"):

1. Giải thích heap bằng **hai bất biến**, và vì sao chỉ với hai luật đó thì gốc luôn là phần tử nhỏ nhất.
2. **Mô phỏng bằng tay** từng bước `offer` và `poll` trên cả cây lẫn mảng.
3. **Chứng minh** `offer`/`poll` là O(log n), và dựng heap từ n phần tử chỉ tốn O(n) (không phải O(n log n)).
4. **Tự cài** một `MinHeap<T>` tổng quát từ đầu, và tự kiểm tra được nó đúng.
5. Dùng `java.util.PriorityQueue` đúng cách, tránh được **7 cái bẫy** hay gặp.
6. **Thiết kế** `expireHolds` cho SEAT-03, và bảo vệ được lựa chọn của mình trước các phương án khác (TreeSet, DelayQueue, quét định kỳ, Redis TTL).

## Bản đồ bài học

```
 1. Bài toán ──► 2. Trực giác ──► 3. Định nghĩa ──► 4. Lưu trong mảng
                                                          │
 8. Bảng Big-O ◄── 7. Dựng heap O(n) ◄── 6. poll ◄── 5. offer
       │
       ▼
 9. PriorityQueue của Java ──► 10. Tự cài MinHeap ──► 11. Áp dụng SEAT-03
                                                          │
            14. Ôn tập ◄── 13. Phỏng vấn ◄── 12. Sai lầm hay gặp
```

---

## 1. Bài toán: ghế giữ quá hạn phải tự trả lại

### 1.1. Tình huống

Tối 01/03/2027, **Rock Night** mở bán lúc 20:00. Trong 10 phút đầu có 3.000 lượt giữ ghế. Mỗi lượt giữ có hạn **10 phút** (TTL): quá hạn mà khách chưa xác nhận thì ghế phải trở về `AVAILABLE` để người khác mua.

Trước khi xử lý **mỗi lệnh** (giữ ghế, xác nhận, xem sơ đồ), hệ thống phải nhả hết các lượt giữ đã quá hạn. Nếu không, một ghế hết hạn từ lâu vẫn hiện `H` và không ai mua được.

Vậy câu hỏi hệ thống phải trả lời liên tục là:

> **"Trong các lượt giữ còn hiệu lực, lượt nào hết hạn sớm nhất, và nó đã hết hạn chưa?"**

Hãy để ý: ta **không cần** biết toàn bộ thứ tự hết hạn. Ta chỉ cần biết **phần tử nhỏ nhất**, lấy nó ra, rồi lại hỏi phần tử nhỏ nhất tiếp theo. Đây là chìa khóa của cả bài.

### 1.2. Thử ba cách "ngây thơ"

Gọi n là số lượt giữ đang có, k là số lượt giữ hết hạn trong một lần kiểm tra.

**Cách A: danh sách thường, mỗi lần kiểm tra thì quét hết**

```java
List<Hold> holds = new ArrayList<>();
void add(Hold h) { holds.add(h); }                                  // O(1)
List<Hold> expire(Instant now) {                                    // O(n) MỖI LẦN
  List<Hold> out = new ArrayList<>();
  holds.removeIf(h -> { boolean e = h.isExpired(now); if (e) out.add(h); return e; });
  return out;
}
```

Vấn đề: kể cả khi **không có ai** hết hạn, vẫn phải quét đủ n phần tử.

**Cách B: luôn giữ danh sách đã sắp xếp theo `expiresAt`**

Kiểm tra rất rẻ, vì chỉ cần nhìn đầu danh sách. Nhưng **thêm** thì đắt: tìm vị trí bằng tìm kiếm nhị phân mất O(log n), còn **dịch chỗ** các phần tử phía sau để chèn vào mất O(n).

**Cách C: thêm vào cuối, đến lúc kiểm tra thì sắp xếp**

Mỗi lần kiểm tra tốn O(n log n). Còn tệ hơn cách A.

### 1.3. Đặt lên bàn cân

| Cách | Thêm một lượt giữ | Kiểm tra khi không ai hết hạn | Nhả k lượt hết hạn |
|---|---|---|---|
| A. Quét danh sách | O(1) | **O(n)** | O(n) |
| B. Danh sách luôn sắp xếp | **O(n)** | O(1) | O(k) |
| C. Sắp xếp khi cần | O(1) | **O(n log n)** | O(n log n) |
| **Heap** (bài này) | **O(log n)** | **O(1)** | **O(k log n)** |

Ước lượng cho mốc M8 (flash sale): 100.000 lượt giữ đang mở, 1.000 lệnh mỗi giây.

- Cách A: 100.000 × 1.000 = **10⁸ phép so sánh mỗi giây** chỉ để hỏi "có ai hết hạn không?".
- Heap: mỗi lệnh xem gốc 1 lần, tức **1.000 phép so sánh mỗi giây**, cộng thêm phần lấy ra các lượt thật sự hết hạn.

> 💬 **Nói thật:** ở M0, n chỉ vài nghìn nên cách nào cũng chạy nhanh. Ta vẫn dùng heap vì (1) nó **khớp đúng hình dạng bài toán** ("luôn lấy phần tử nhỏ nhất"), (2) backlog yêu cầu, và (3) để học. Một kỹ sư tốt **ghi rõ điều này trong PR** thay vì nói "heap nhanh hơn" mà không có số liệu.

### 1.4. Ý tưởng then chốt

Cách B tốn kém vì nó **duy trì thứ tự toàn phần**: mọi phần tử phải đứng đúng chỗ so với mọi phần tử khác. Trong khi đó ta chỉ cần biết ai nhỏ nhất.

Heap là một thỏa hiệp: **chỉ duy trì một thứ tự lỏng, vừa đủ để biết phần tử nhỏ nhất**. Nhờ bớt việc như vậy, mọi thao tác chỉ còn O(log n).

---

## 2. Trực giác: sơ đồ tổ chức của một công ty

Hình dung một công ty có quy định lạ: **mỗi sếp phải về hưu sớm hơn mọi nhân viên dưới quyền mình**.

```
                 Giám đốc (về hưu 2030)
                /                      \
      Trưởng phòng A (2034)      Trưởng phòng B (2031)
        /           \                   /
  NV (2040)      NV (2036)        NV (2033)
```

Từ một quy định **chỉ nói về sếp và nhân viên trực tiếp**, ta suy ra được điều mạnh hơn nhiều: **giám đốc là người về hưu sớm nhất công ty**. Lý do là đi từ bất kỳ ai ngược lên giám đốc, năm về hưu chỉ có thể giảm dần hoặc giữ nguyên.

Nhưng quy định **không nói gì** về hai người ngang hàng. Trưởng phòng A (2034) về hưu muộn hơn nhân viên của phòng B (2033), và điều đó vẫn hợp lệ. Đây chính là "thứ tự lỏng" ở mục 1.4.

| Sơ đồ công ty | Heap |
|---|---|
| Năm về hưu | Khóa so sánh (ở đây là `expiresAt`) |
| Sếp về hưu trước nhân viên trực tiếp | Luật heap: cha ≤ con |
| Giám đốc về hưu sớm nhất | Gốc là phần tử nhỏ nhất |
| Hai người ngang hàng không ràng buộc | Heap không sắp xếp toàn bộ |

---

## 3. Định nghĩa chính xác

**Binary min-heap** là một cây nhị phân thỏa **cả hai** bất biến sau:

**Bất biến 1, hình dạng (cây nhị phân đầy đủ):** mọi tầng đều đầy, trừ tầng cuối. Tầng cuối được lấp **từ trái sang phải**, không chừa lỗ.

**Bất biến 2, thứ tự heap:** với mọi nút, `khóa(cha) ≤ khóa(con)`.

Hệ quả: theo tính bắc cầu, gốc ≤ mọi nút, tức **gốc là phần tử nhỏ nhất**. (Max-heap thì ngược lại: cha ≥ con, gốc lớn nhất.)

### 3.1. Luyện mắt: cái nào là min-heap?

```
   (a)          (b)            (c)            (d)
    1            1              1              1
   / \          / \            / \            / \
  3   2        3   2          5   2          3   2
 /            /     \        / \            / \
4            4       5      3   6          4   0
```

<details>
<summary>Đáp án</summary>

- **(a) Hợp lệ.** Tầng cuối lấp từ trái, và 1 ≤ 3, 1 ≤ 2, 3 ≤ 4.
- **(b) Sai hình dạng.** Tầng cuối có lỗ: con trái của 2 trống nhưng con phải lại có.
- **(c) Sai thứ tự.** 5 là cha của 3, mà 5 > 3.
- **(d) Sai thứ tự.** 0 nằm dưới 3, mà 3 > 0. Nút nhỏ nhất (0) lại không ở gốc.

</details>

### 3.2. Heap khác cây nhị phân tìm kiếm (BST) thế nào?

Đây là chỗ hay nhầm nhất, vì cả hai đều là "cây nhị phân có thứ tự".

| | Heap | BST ([G0.08](08-cay-bst.md)) |
|---|---|---|
| Luật thứ tự | cha ≤ **cả hai** con | trái < cha < phải |
| Tìm phần tử nhỏ nhất | O(1), là gốc | O(log n), đi hết nhánh trái |
| Tìm một giá trị bất kỳ | **O(n)**, vì luật không cho biết nên rẽ trái hay phải | O(log n) nếu cây cân bằng |
| Duyệt theo thứ tự | Không làm được trực tiếp | Duyệt in-order cho ra dãy tăng dần |
| Hình dạng | Luôn đầy đủ, nên luôn cân bằng | Có thể lệch nếu không tự cân bằng |
| Lưu trữ | Một mảng liền | Các nút có con trỏ |

**Quy tắc chọn:** chỉ cần "lấy nhỏ nhất (hoặc lớn nhất) liên tục" thì dùng **heap**. Cần tìm, xóa phần tử bất kỳ, hoặc duyệt theo thứ tự thì dùng **cây cân bằng** (`TreeMap`/`TreeSet`).

---

## 4. Lưu cây trong mảng: không cần con trỏ

### 4.1. Đánh số theo tầng

Đánh số các nút từ trên xuống, trái sang phải, bắt đầu từ 0:

```
                 [0]
              /       \
          [1]           [2]
         /   \         /   \
      [3]     [4]   [5]     [6]
      / \
   [7]   [8]
```

Rồi đặt nút số `i` vào ô `i` của mảng. Vì cây **đầy đủ** (bất biến 1), mảng không bao giờ có lỗ.

### 4.2. Công thức cha – con

| Cần tìm | Công thức | Ví dụ với i = 4 |
|---|---|---|
| Con trái | `2i + 1` | 9 |
| Con phải | `2i + 2` | 10 |
| Cha | `(i − 1) / 2` (chia nguyên) | 1 |

**Vì sao đúng?** Tầng `d` có 2ᵈ nút và bắt đầu ở chỉ số 2ᵈ − 1 (tầng 0 bắt đầu ở 0, tầng 1 ở 1, tầng 2 ở 3, tầng 3 ở 7). Giả sử nút `i` là nút thứ `j` trong tầng `d`, tức `i = 2ᵈ − 1 + j`. Hai con của nó là nút thứ `2j` và `2j + 1` của tầng `d + 1`, nên chỉ số của con trái là:

```
2^(d+1) − 1 + 2j  =  2·(2ᵈ − 1 + j) + 1  =  2i + 1
```

Công thức cha chỉ là phép ngược lại: từ `c = 2i + 1` hoặc `c = 2i + 2` suy ra `i = (c − 1) / 2` khi chia nguyên.

### 4.3. Lá nằm ở đâu?

Với heap có n phần tử, các nút ở chỉ số **từ ⌊n/2⌋ đến n − 1 là lá** (không có con), còn từ 0 đến ⌊n/2⌋ − 1 là nút trong. Kiểm tra: nút `⌊n/2⌋` có con trái ở `2⌊n/2⌋ + 1 ≥ n`, tức nằm ngoài mảng. Ta sẽ dùng sự thật này ở mục 7.

### 4.4. Vì sao mảng tốt hơn nút có con trỏ?

- **Tiết kiệm bộ nhớ:** không có hai con trỏ trái/phải cho mỗi nút.
- **Thân thiện với cache CPU:** các phần tử nằm liền nhau trong bộ nhớ, nên CPU nạp một lần được nhiều phần tử.
- **Tìm "ô cuối cùng" trong O(1):** chính là `size − 1`. Thao tác `offer` và `poll` đều cần ô này.

> ✅ **Tự kiểm tra 4:** heap có 10 phần tử. (a) Cha của nút 9 là ai? (b) Nút 4 có mấy con? (c) Có bao nhiêu lá?
> <details><summary>Đáp án</summary>(a) (9−1)/2 = 4. (b) Con trái 9 nằm trong mảng, con phải 10 thì không (vì 10 ≥ 10), nên nút 4 có 1 con. (c) Lá là các nút 5..9, tức 5 lá (= n/2).</details>

---

## 5. `offer`: thêm vào rồi "nổi lên" (sift up)

### 5.1. Thuật toán

1. Đặt phần tử mới vào **ô trống đầu tiên**, tức cuối mảng. Bất biến 1 (hình dạng) vẫn giữ.
2. Bất biến 2 có thể bị phá, nhưng **chỉ trên đường đi từ nút mới lên gốc**. Sửa bằng cách: **khi còn nhỏ hơn cha thì đổi chỗ với cha**.

### 5.2. Mô phỏng từng bước

Lấy ví dụ các lượt giữ hết hạn vào phút thứ 10, 4, 8, 2, 7, 1 (tính từ 20:00). Thêm lần lượt:

```
offer 10:   [10]                       10

offer 4:    [10, 4]                    10          4 < 10 → đổi      4
            vị trí 1, cha là 0        /                              /
                                     4                              10
            → [4, 10]

offer 8:    [4, 10, 8]                 4           8 ≥ 4 → dừng
            vị trí 2, cha là 0        / \
                                    10   8

offer 2:    [4, 10, 8, 2]              4
            vị trí 3, cha là 1        / \
                                    10   8
                                    /
                                   2   ← 2 < 10 → đổi
            → [4, 2, 8, 10]            4
            vị trí 1, cha là 0        / \
                                     2   8   ← 2 < 4 → đổi
                                    /
                                  10
            → [2, 4, 8, 10]            2
                                      / \
                                     4   8
                                    /
                                  10

offer 7:    [2, 4, 8, 10, 7]           2
            vị trí 4, cha là 1        / \
                                     4   8
                                    / \
                                  10   7   ← 7 ≥ 4 → dừng ngay

offer 1:    [2, 4, 8, 10, 7, 1]
            vị trí 5, cha 2 (8):  1 < 8 → đổi  → [2, 4, 1, 10, 7, 8]
            vị trí 2, cha 0 (2):  1 < 2 → đổi  → [1, 4, 2, 10, 7, 8]
            vị trí 0: là gốc → dừng
                                       1
                                     /   \
                                    4     2
                                   / \   /
                                 10   7 8
```

Kết quả: `[1, 4, 2, 10, 7, 8]`. Ghi nhớ dãy này, mục 10 sẽ dùng lại để bạn tự kiểm tra code của mình.

### 5.3. Vì sao thuật toán đúng?

Trước khi thêm, cây là heap hợp lệ. Gọi nút mới là `x`, cha hiện tại của nó là `p`. Ở mỗi vòng lặp, **chỉ có đúng một cặp có thể sai luật: `x` và cha của nó**.

- Nếu `x ≥ p` thì cặp duy nhất có thể sai lại đang đúng, nên cả cây hợp lệ. Dừng.
- Nếu `x < p` thì đổi chỗ. Kiểm tra từng cặp bị ảnh hưởng:
  - **`p` xuống vị trí cũ của `x`.** Mọi phần tử đang nằm dưới vị trí đó vốn thuộc cây con của `p` từ trước (chúng chỉ di chuyển bên trong cây con này), nên theo luật heap ban đầu đều ≥ `p`. Đúng luật.
  - **`x` lên vị trí của `p`.** Hai con mới của `x` là `p` (mà `x < p`) và anh em cũ của `x` (≥ `p` > `x`). Đúng luật.
  - **Cặp còn lại: `x` và cha mới của nó.** Chưa biết, vẫn có thể sai. Đây đúng là tình huống ban đầu, chỉ ở tầng cao hơn một bậc.

Mỗi vòng lặp đẩy "chỗ có thể sai" lên một tầng. Đến gốc thì không còn cha, nên chắc chắn dừng và cả cây đúng. Kiểu lập luận "một điều luôn đúng ở đầu mỗi vòng lặp" này gọi là **bất biến vòng lặp** (loop invariant). Đây là công cụ chuẩn để chứng minh thuật toán đúng.

### 5.4. Vì sao O(log n)?

Số lần đổi chỗ tối đa bằng **chiều cao** của cây. Cây đầy đủ n nút có chiều cao ⌊log₂ n⌋, vì tầng `d` chứa tới 2ᵈ nút, nên muốn chứa n nút chỉ cần khoảng log₂ n tầng.

| n | Chiều cao ⌊log₂ n⌋ | Số lần đổi tối đa |
|---|---|---|
| 1.000 | 9 | 9 |
| 1.000.000 | 19 | 19 |
| 1.000.000.000 | 29 | 29 |

Một tỷ phần tử mà thêm vào chỉ tốn tối đa **29 lần đổi chỗ**. Đó là sức mạnh của log.

---

## 6. `poll`: lấy nhỏ nhất rồi "chìm xuống" (sift down)

### 6.1. Thuật toán

1. Lưu lại gốc (phần tử nhỏ nhất) để trả về.
2. Lấy **phần tử cuối mảng** đặt lên gốc, rồi giảm `size`. Bất biến 1 vẫn giữ.
3. Gốc mới có thể lớn hơn con. **Khi còn lớn hơn đứa con nhỏ hơn thì đổi chỗ với đứa con nhỏ hơn đó.**

### 6.2. Mô phỏng từng bước

Từ heap ở mục 5: `[1, 4, 2, 10, 7, 8]`.

```
poll lần 1:  lấy ra 1, đưa 8 (cuối mảng) lên gốc → [8, 4, 2, 10, 7]
                   8
                 /   \
                4     2        con nhỏ hơn là 2 (vị trí 2); 8 > 2 → đổi
               / \
             10   7
             → [2, 4, 8, 10, 7]
                   2
                 /   \
                4     8        8 ở vị trí 2: con 5, 6 nằm ngoài mảng (size 5) → dừng
               / \
             10   7

poll lần 2:  lấy ra 2, đưa 7 lên gốc → [7, 4, 8, 10]
             con nhỏ hơn là 4 (vị trí 1); 7 > 4 → đổi → [4, 7, 8, 10]
             7 ở vị trí 1: chỉ có con trái 10 (vị trí 3); 7 < 10 → dừng
                   4
                 /   \
                7     8
               /
             10
```

Các giá trị lần lượt ra là 1, 2, 4, 7, 8, 10, đúng thứ tự tăng dần. Lấy hết ra như vậy chính là **heap sort**.

### 6.3. Vì sao phải đổi với đứa con **nhỏ hơn**?

Thử đổi với đứa con **lớn hơn** trong bước đầu của `poll` lần 1:

```
      8                   4      ← 4 lên làm cha của 2?
    /   \     đổi 8↔4    / \
   4     2    ────►     8   2    ✗ 4 > 2: sai luật ngay tại gốc
```

Đứa con nào lên làm cha thì sẽ thành cha của đứa con còn lại. Vì vậy nó phải là **đứa nhỏ hơn**.

### 6.4. Chi phí

Tối đa chiều cao lần, nên **O(log n)**. Mỗi tầng tốn **2 phép so sánh** (so hai con với nhau, rồi so con nhỏ hơn với nút đang chìm), trong khi `offer` chỉ tốn 1 phép so sánh mỗi tầng.

### 6.5. Biên cần cẩn thận

Một nút có thể có **0, 1 hoặc 2 con**. Trong một heap chỉ có **tối đa một nút** có đúng 1 con (đó là nút cha của phần tử cuối cùng). Đây là chỗ bug hay xuất hiện nhất khi tự cài: quên kiểm tra `right < size`.

---

## 7. Dựng heap từ n phần tử: O(n), không phải O(n log n)

### 7.1. Hai cách

**Cách 1:** gọi `offer` n lần. Mỗi lần O(log n), tổng cộng **O(n log n)**.

**Cách 2 (thuật toán Floyd, 1964):** chép cả mảng vào, rồi gọi **sift down** cho từng nút trong, đi **từ nút trong cuối cùng ngược về gốc**:

```java
for (int i = n / 2 - 1; i >= 0; i--) siftDown(i);
```

Vì sao đi ngược? Khi xử lý nút `i`, hai cây con của nó **đã là heap** (do đã xử lý trước). Cho `i` chìm xuống là ghép hai heap con thành một heap lớn hơn. Còn các lá (từ n/2 trở đi) thì bản thân mỗi lá đã là một heap 1 phần tử, nên bỏ qua.

### 7.2. Mô phỏng

Mảng `[9, 7, 5, 3, 1, 8, 2]`, n = 7. Nút trong cuối cùng là 7/2 − 1 = 2.

```
Ban đầu:          9                 i = 2 (giá trị 5): con là 8, 2 → nhỏ hơn là 2; 5 > 2 → đổi
                /   \               → [9, 7, 2, 3, 1, 8, 5]
               7     5
              / \   / \             i = 1 (giá trị 7): con là 3, 1 → nhỏ hơn là 1; 7 > 1 → đổi
             3   1 8   2            → [9, 1, 2, 3, 7, 8, 5]

                                    i = 0 (giá trị 9): con là 1, 2 → nhỏ hơn là 1; đổi
                                    → [1, 9, 2, 3, 7, 8, 5]
                                    9 ở vị trí 1: con là 3, 7 → nhỏ hơn là 3; đổi
                                    → [1, 3, 2, 9, 7, 8, 5]

Kết quả:          1
                /   \
               3     2
              / \   / \
             9   7 8   5
```

### 7.3. Chứng minh O(n): đếm theo tầng

Trực giác: **hầu hết các nút nằm ở gần đáy**, và sift down của chúng rất ngắn.

Với một cây đầy đủ n nút:

| Độ cao của nút (khoảng cách tới đáy) | Số nút khoảng | Số lần chìm tối đa mỗi nút | Tổng |
|---|---|---|---|
| 0 (lá) | n/2 | 0 | 0 |
| 1 | n/4 | 1 | n/4 |
| 2 | n/8 | 2 | 2n/8 |
| 3 | n/16 | 3 | 3n/16 |
| … | … | … | … |

Tổng cộng: `n · (1/4 + 2/8 + 3/16 + …) = n · Σ h/2^(h+1) = n · 1 = n`.

(Dùng công thức quen thuộc Σ h/2ʰ = 2, chia đôi được 1.) Vậy tổng số lần đổi chỗ **≤ n**, tức **O(n)**.

**Đếm cụ thể số phép so sánh:**
- Mỗi lần chìm xuống một tầng tốn 2 phép so sánh, nên phần này tối đa **2n**.
- Mỗi lần gọi `siftDown` còn tốn tối đa 2 phép so sánh ở tầng nó dừng lại. Có n/2 lần gọi, nên thêm tối đa **n**.
- Tổng cộng **≤ 3n**. Với n = 100.000, Floyd dùng khoảng 300 nghìn phép so sánh, còn gọi `offer` n lần với dãy giảm dần tốn khoảng **1,5 triệu**.

### 7.4. Vì sao `offer` n lần lại chậm hơn?

Hai cách chi phí khác nhau vì **hướng di chuyển**. Sift up tốn công tỉ lệ với **độ sâu** (khoảng cách tới gốc). Nửa số nút là lá, và lá có độ sâu lớn nhất, khoảng log n. Sift down tốn công tỉ lệ với **độ cao** (khoảng cách tới đáy), và lá có độ cao bằng 0. Floyd khéo ở chỗ để số đông (các lá) làm ít việc nhất.

---

## 8. Bảng độ phức tạp tổng hợp

| Thao tác | Big-O | Ghi chú |
|---|---|---|
| `peek()` xem nhỏ nhất | **O(1)** | Là `items[0]` |
| `offer(x)` | **O(log n)** | Sift up; trung bình còn nhanh hơn, vì phần tử ngẫu nhiên thường dừng sớm |
| `poll()` | **O(log n)** | Sift down, 2 phép so sánh mỗi tầng |
| Dựng heap từ n phần tử | **O(n)** | Floyd |
| `contains(x)` / tìm x | **O(n)** | Luật heap không giúp tìm kiếm |
| `remove(x)` bất kỳ | **O(n)** | O(n) để tìm cộng O(log n) để sửa |
| Heap sort | O(n log n) | Sắp xếp tại chỗ, **không ổn định** |
| Bộ nhớ | O(n) | Một mảng |

**Ghi chú về `remove(x)` ở giữa heap:** tìm thấy x ở vị trí i, đưa phần tử cuối vào i. Phần tử thay thế có thể **nhỏ hơn cha** (cần nổi lên) **hoặc lớn hơn con** (cần chìm xuống). Mã nguồn `PriorityQueue.removeAt` của Java thử sift down trước, nếu phần tử không di chuyển thì mới sift up.

---

## 9. `PriorityQueue` trong Java: cách dùng và bên trong

### 9.1. API

```java
PriorityQueue<Hold> byExpiry = new PriorityQueue<>(Comparator.comparing(Hold::expiresAt));
```

| Mục đích | Trả giá trị đặc biệt | Ném exception | Ghi chú |
|---|---|---|---|
| Thêm | `offer(x)` → `true` | `add(x)` | Như nhau với `PriorityQueue` (không giới hạn sức chứa) |
| Xem nhỏ nhất | `peek()` → `null` nếu rỗng | `element()` → `NoSuchElementException` | |
| Lấy nhỏ nhất | `poll()` → `null` nếu rỗng | `remove()` → `NoSuchElementException` | |
| Xóa phần tử bất kỳ | `remove(Object o)` | | **O(n)**, so bằng `equals` |

- **Max-heap:** `new PriorityQueue<>(Comparator.reverseOrder())`, hoặc `comparator.reversed()`.
- **Không nhận `null`:** `offer(null)` ném `NullPointerException`.

### 9.2. Bên trong (OpenJDK)

Mở mã nguồn `java.util.PriorityQueue` (Ctrl+Click trong IDE, xem [G1.07](../gd1-cong-cu/07-ide-debugger.md)) bạn sẽ thấy **gần như y hệt** những gì bạn tự cài ở mục 10:

| Trong JDK | Tương ứng ở mục 10 |
|---|---|
| `transient Object[] queue` | `items` |
| `int size` | `size` |
| `siftUp`, `siftUpComparable`, `siftUpUsingComparator` | `siftUp` (Bài 1) |
| `siftDown…` | `siftDown` (Bài 2) |
| `heapify()`, chạy trong constructor nhận một `Collection` | `heapify` (Bài 4) |
| `removeAt(i)` | mục 8 |

Hai chi tiết đáng biết thêm:
- **Sức chứa ban đầu là 11.** Khi đầy: nếu đang nhỏ hơn 64 thì tăng gần gấp đôi (mới = 2 × cũ + 2), từ 64 trở lên thì tăng 50%. Đây là phân tích "khấu hao" (amortized): thỉnh thoảng mới tốn O(n) để chép mảng, nên tính trung bình `offer` vẫn là O(log n).
- **Không an toàn đa luồng.** Nhiều thread dùng chung thì phải khóa ([G0.15](15-concurrency.md)), hoặc dùng `PriorityBlockingQueue`.

### 9.3. Bảy cái bẫy

**Bẫy 1: duyệt hoặc in ra không theo thứ tự**

```java
PriorityQueue<Integer> pq = new PriorityQueue<>(List.of(5, 1, 4, 2, 3));
System.out.println(pq);             // [1, 2, 4, 5, 3]   ← KHÔNG phải [1, 2, 3, 4, 5]
for (int x : pq) { ... }            // cũng theo thứ tự trong mảng, không sắp xếp
```

`toString` và `iterator` chỉ đi theo thứ tự trong mảng. Muốn đúng thứ tự thì `poll` lần lượt, hoặc chép ra rồi sắp xếp.

**Bẫy 2: sửa khóa sau khi đã `offer`**

```java
pq.offer(hold);                     // hold đang đứng đúng chỗ theo expiresAt
hold.extendTo(later);               // giả sử có hàm gia hạn: đổi expiresAt
// Heap KHÔNG biết khóa đã đổi. Bất biến 2 bị phá âm thầm,
// peek()/poll() có thể trả sai mà không báo lỗi gì.
```

Sửa: khóa so sánh phải **bất biến** (`expiresAt` là `final`). Cần "gia hạn" thì đánh dấu lượt giữ cũ là rác, rồi `offer` một mục mới (xem mục 11.4).

**Bẫy 3: phần tử bằng nhau không ra theo thứ tự thêm vào**

Heap **không ổn định**: hai lượt giữ cùng `expiresAt` có thể ra theo thứ tự bất kỳ. Nếu cần thứ tự xác định (cho test, cho công bằng "ai giữ trước được xét trước"), hãy thêm **tiêu chí phụ**:

```java
Comparator.comparing(Hold::expiresAt).thenComparing(h -> h.id().value())
```

**Bẫy 4: `contains`/`remove(Object)` là O(n)**

Gọi chúng trong vòng lặp là âm thầm biến thuật toán thành O(n²). Kỹ thuật xóa lười ở mục 11.4 sinh ra để tránh chuyện này.

**Bẫy 5: comparator bằng phép trừ bị tràn số**

```java
Comparator<Integer> bad = (a, b) -> a - b;
bad.compare(2_000_000_000, -2_000_000_000);   // ra số ÂM → coi 2 tỷ < −2 tỷ!
```

2.000.000.000 − (−2.000.000.000) = 4 tỷ, vượt `Integer.MAX_VALUE` nên bị tràn thành −294.967.296. Luôn dùng `Integer.compare(a, b)` hoặc `Comparator.comparing(...)`.

**Bẫy 6: `remove(Object)` so bằng `equals`, không theo comparator**

Nếu `Hold` ghi đè `equals` theo vài trường (như mã khách hàng), `remove(h)` có thể xóa nhầm một lượt giữ khác "bằng" nó. `Hold` là entity nên **không** ghi đè `equals` ([G0.03](03-value-object-entity.md)), vì vậy `remove` xóa đúng đối tượng.

**Bẫy 7: giữ tham chiếu thừa sau khi `poll`**

Nếu `poll` chỉ giảm `size` mà không gán `items[size] = null`, mảng vẫn **giữ tham chiếu** tới đối tượng đã lấy ra. Garbage collector không thu hồi được nó (lỗi "loitering", *Effective Java* mục 7). Mã nguồn JDK có gán null, và bạn cũng sẽ làm vậy ở Bài 3, mục 10.

---

## 10. Luyện tập: tự cài `MinHeap<T>`

Đọc hiểu là một chuyện, tự viết được lại là chuyện khác. Phần này bạn tự cài một min-heap từ đầu. Viết vào một file nháp ngoài repo (ví dụ `HeapPractice.java`) và chạy bằng `java HeapPractice.java`, không cần Maven.

### 10.1. Khung có sẵn

```java
import java.util.*;

public class HeapPractice {

  static final class MinHeap<T> {
    private Object[] items = new Object[8];
    private int size;
    private final Comparator<? super T> cmp;

    MinHeap(Comparator<? super T> cmp) { this.cmp = cmp; }

    static int parent(int i) { return (i - 1) / 2; }
    static int left(int i)   { return 2 * i + 1; }
    static int right(int i)  { return 2 * i + 2; }

    int size() { return size; }
    boolean isEmpty() { return size == 0; }

    @SuppressWarnings("unchecked")
    T get(int i) { return (T) items[i]; }

    boolean less(int i, int j) { return cmp.compare(get(i), get(j)) < 0; }

    void swap(int i, int j) { Object t = items[i]; items[i] = items[j]; items[j] = t; }

    T peek() { return size == 0 ? null : get(0); }

    void offer(T x) {
      if (size == items.length) items = Arrays.copyOf(items, size * 2);
      items[size++] = x;
      siftUp(size - 1);
    }

    void siftUp(int i)   { /* Bài 1 */ }
    void siftDown(int i) { /* Bài 2 */ }
    T poll()             { /* Bài 3 */ return null; }

    /** In mảng bên trong, để đối chiếu với kết quả mong đợi. */
    @Override public String toString() { return Arrays.toString(Arrays.copyOf(items, size)); }
  }

  public static void main(String[] args) {
    MinHeap<Integer> h = new MinHeap<>(Comparator.naturalOrder());
    for (int v : new int[] {10, 4, 8, 2, 7, 1}) h.offer(v);
    System.out.println(h);   // mong đợi: [1, 4, 2, 10, 7, 8]
  }
}
```

### 10.2. Các bài

| Bài | Việc | Ôn lại mục | Tự kiểm tra bằng |
|---|---|---|---|
| 1 | `siftUp` | 5 | `offer` 5, 3, 8, 1 → in ra `[1, 3, 8, 5]`; `offer` 10, 4, 8, 2, 7, 1 → `[1, 4, 2, 10, 7, 8]` |
| 2 | `siftDown` | 6 | Mảng `[9, 3, 8, 5, 4]`, gọi `siftDown(0)` → `[3, 4, 8, 5, 9]`. Mảng `[5, 2]` → `[2, 5]` (nút chỉ có **một** con) |
| 3 | `poll` | 6, bẫy 7 | Từ `[1, 3, 8, 5]`, `poll` trả `1` và còn `[3, 5, 8]`. Heap rỗng thì `poll` trả `null`. `poll` hết heap ở Bài 1 phải ra 1, 2, 4, 7, 8, 10 |
| 4 | `static heapify(List<T>, cmp)` theo Floyd | 7 | `[9, 7, 5, 3, 1, 8, 2]` → `[1, 3, 2, 9, 7, 8, 5]` |
| 5 | `topK(List<Integer>, k)`: k số lớn nhất, giảm dần | ngay dưới đây | `[5, 1, 9, 3, 7, 9, 2]`, k = 3 → `[9, 9, 7]`; k = 0 → `[]`; k = 10 → cả dãy giảm dần |
| 6 | `expireUntil(now)` cho hàng đợi lượt giữ, có xóa lười | 11.4 | Xem đề bên dưới |

Để thử Bài 2 khi chưa có cách tạo heap "lộn xộn", thêm tạm vào `MinHeap` một hàm chỉ dùng để thử:

```java
static <T> MinHeap<T> raw(Comparator<? super T> cmp, List<T> values) {
  MinHeap<T> h = new MinHeap<>(cmp);
  h.items = Arrays.copyOf(values.toArray(), Math.max(values.size(), 8));
  h.size = values.size();
  return h;   // KHÔNG sắp lại gì cả
}
```

**Bài 5, top-K.** Tìm k số lớn nhất trong n số. Mẹo là dùng **min**-heap (không phải max-heap) có kích thước k. Gốc của nó là "số yếu nhất trong top hiện tại". Gặp số mới thì thêm vào; nếu heap vượt quá k phần tử thì vứt gốc đi. Chi phí O(n log k) thời gian, O(k) bộ nhớ, và không cần giữ cả n số trong bộ nhớ, nên chạy được cả trên **luồng dữ liệu không có điểm dừng**.

**Bài 6, nhả lượt giữ hết hạn.** Đây là bản thu nhỏ của SEAT-03, để bạn tập trước khi code thật:

```java
enum HoldStatus { ACTIVE, CONFIRMED, EXPIRED }

static final class LabHold {
  final String id;
  final long expiresAt;            // tính bằng phút cho dễ đọc
  HoldStatus status = HoldStatus.ACTIVE;
  LabHold(String id, long expiresAt) { this.id = id; this.expiresAt = expiresAt; }
  @Override public String toString() { return id + "@" + expiresAt + "(" + status + ")"; }
}

static final class ExpiryQueue {
  private final MinHeap<LabHold> heap = new MinHeap<>(
      Comparator.comparingLong((LabHold h) -> h.expiresAt).thenComparing(h -> h.id));

  void add(LabHold h) { heap.offer(h); }
  int pendingSize() { return heap.size(); }

  /** Nhả mọi lượt giữ có expiresAt <= now, theo thứ tự hết hạn. Lượt đã CONFIRMED thì dọn bỏ. */
  List<LabHold> expireUntil(long now) { /* Bài 6 */ return List.of(); }
}
```

Tự kiểm tra Bài 6:

| Tình huống | Kết quả mong đợi |
|---|---|
| Thêm h1@10, h2@5, h3@7; gọi `expireUntil(6)` | `[h2]`, h2 thành `EXPIRED`, `pendingSize()` = 2 |
| Gọi tiếp `expireUntil(100)`, rồi `expireUntil(200)` | `[h3, h1]`, sau đó `[]` |
| Thêm b@10, a@10; gọi `expireUntil(9)`, rồi `expireUntil(10)` | `[]`, sau đó `[a, b]` (đúng phút hết hạn là hết hạn; cùng giờ thì theo id) |
| Thêm paid@5, late@7; đặt `paid.status = CONFIRMED`; gọi `expireUntil(6)` | `[]`, paid vẫn `CONFIRMED`, `pendingSize()` = 1 (rác đã được dọn) |

**Kiểm tra thêm cho Bài 1–3 (nên làm):** sinh 20.000 thao tác ngẫu nhiên. Mỗi thao tác hoặc `offer` một số ngẫu nhiên, hoặc `poll`, làm đồng thời trên heap của bạn và trên `java.util.PriorityQueue`. So sánh kết quả mỗi lần `poll`. Nếu tất cả trùng nhau thì heap của bạn gần như chắc chắn đúng. Cách kiểm tra "so với một bản cài đặt đã biết là đúng" này rất hay dùng trong thực tế.

**Kiểm tra thêm cho Bài 4:** dùng một `Comparator` có đếm số lần được gọi, rồi dựng heap từ 100.000 số giảm dần. Floyd chỉ tốn khoảng **300 nghìn** phép so sánh (≤ 3n, xem mục 7.3). Nếu bạn lỡ gọi `offer` n lần, con số sẽ là khoảng **1,5 triệu**.

### 10.3. Quy tắc tự học

- Mắc kẹt quá 20 phút thì mở **gợi ý**. Vẫn kẹt thì mới mở **lời giải**.
- Đã mở lời giải thì **xóa code, đợi 10 phút, rồi tự viết lại** từ đầu.

<details>
<summary>💡 Gợi ý</summary>

- **Bài 1:** vòng `while (i > 0)`. Dừng khi `!less(i, p)`, tức con không nhỏ hơn cha.
- **Bài 2:** khởi tạo `smallest = i`, rồi lần lượt so với con trái và con phải (nhớ kiểm tra `< size`). Nếu `smallest` không đổi thì dừng.
- **Bài 3:** thứ tự đúng là: lưu gốc → `size--` → `items[0] = items[size]` → `items[size] = null` → `siftDown(0)` nếu còn phần tử. Thử chạy trong đầu với heap chỉ có 1 phần tử.
- **Bài 4:** `heapify` là `static` nhưng nằm trong `MinHeap`, nên truy cập được `h.items` và `h.size`. Vòng lặp đi **lùi** từ `size / 2 - 1` về 0.
- **Bài 6:** dùng `peek` để **nhìn trước**. Chỉ `poll` khi chắc chắn sẽ lấy ra (lượt giữ là rác, hoặc đã hết hạn).

</details>

<details>
<summary>🔑 Lời giải Bài 1–3</summary>

```java
void siftUp(int i) {
  while (i > 0) {
    int p = parent(i);
    if (!less(i, p)) {
      break;                 // con ≥ cha: đúng luật, dừng
    }
    swap(i, p);
    i = p;                   // chỗ có thể sai dời lên một tầng
  }
}

void siftDown(int i) {
  while (true) {
    int l = left(i);
    int r = right(i);
    int smallest = i;
    if (l < size && less(l, smallest)) {
      smallest = l;
    }
    if (r < size && less(r, smallest)) {
      smallest = r;
    }
    if (smallest == i) {
      return;                // nhỏ hơn hoặc bằng cả hai con (hoặc là lá)
    }
    swap(i, smallest);
    i = smallest;
  }
}

T poll() {
  if (size == 0) {
    return null;
  }
  T min = get(0);
  size--;
  items[0] = items[size];    // phần tử cuối lên gốc
  items[size] = null;        // bẫy 7: không giữ tham chiếu thừa
  if (size > 0) {
    siftDown(0);
  }
  return min;
}
```

</details>

<details>
<summary>🔑 Lời giải Bài 4–6</summary>

```java
static <T> MinHeap<T> heapify(List<T> values, Comparator<? super T> cmp) {
  MinHeap<T> h = new MinHeap<>(cmp);
  h.items = Arrays.copyOf(values.toArray(), Math.max(values.size(), 8));
  h.size = values.size();
  for (int i = h.size / 2 - 1; i >= 0; i--) {   // bỏ qua lá, đi ngược về gốc
    h.siftDown(i);
  }
  return h;
}

static List<Integer> topK(List<Integer> values, int k) {
  if (k <= 0) {
    return List.of();
  }
  MinHeap<Integer> heap = new MinHeap<>(Comparator.naturalOrder());
  for (int v : values) {
    heap.offer(v);
    if (heap.size() > k) {
      heap.poll();           // vứt "số yếu nhất" trong top
    }
  }
  List<Integer> result = new ArrayList<>();
  while (!heap.isEmpty()) {
    result.add(heap.poll()); // ra theo thứ tự tăng dần
  }
  Collections.reverse(result);
  return result;
}

List<LabHold> expireUntil(long now) {
  List<LabHold> expired = new ArrayList<>();
  while (!heap.isEmpty()) {
    LabHold next = heap.peek();
    if (next.status != HoldStatus.ACTIVE) {
      heap.poll();           // rác của xóa lười: dọn và đi tiếp
      continue;
    }
    if (next.expiresAt > now) {
      break;                 // gốc còn hạn, nên mọi phần tử khác cũng còn hạn
    }
    heap.poll();
    next.status = HoldStatus.EXPIRED;
    expired.add(next);
  }
  return expired;
}
```

**Cải tiến cho `topK`:** khi heap đã đủ k phần tử và `v <= heap.peek()` thì bỏ qua luôn, không cần `offer` rồi `poll`. Với dữ liệu lớn, đa số phần tử bị loại chỉ bằng 1 phép so sánh.

</details>

### 10.4. Làm xong thì tự hỏi lại

1. Trong `siftDown`, nếu đổi `less(l, smallest)` thành `!less(smallest, l)` thì có khác gì không? (Gợi ý: khi hai giá trị bằng nhau.)
2. Vì sao `heapify` đi từ `size/2 − 1` về 0 mà không đi từ 0 lên?
3. Nếu bỏ dòng `items[size] = null` trong `poll`, chương trình vẫn chạy đúng. Vậy hậu quả nằm ở đâu?

<details>
<summary>Đáp án</summary>

1. Kết quả vẫn là heap hợp lệ. Nhưng khi con **bằng** cha, cách mới vẫn đổi chỗ, nên tốn thêm thao tác vô ích. Đôi khi nó còn đi tới tận đáy dù không cần.
2. Đi từ 0 lên thì lúc xử lý gốc, hai cây con **chưa phải heap**, nên chìm gốc xuống không đảm bảo kết quả đúng. Thử với `[3, 4, 5, 1]`. Nút 0 (giá trị 3) nhỏ hơn cả 4 và 5 nên đứng yên. Sau đó nút 1 (giá trị 4) đổi với con 1, cho ra `[3, 1, 5, 4]`. Gốc 3 lớn hơn con 1, sai luật. Số 1 nằm sâu bên dưới, và sift down chỉ đẩy phần tử **xuống** chứ không bao giờ đưa nó **lên** gốc.
3. Ở bộ nhớ. Các `Hold` đã lấy ra vẫn bị mảng giữ tham chiếu, nên garbage collector không thu hồi được. Server chạy càng lâu bộ nhớ càng phình (memory leak). Lỗi này không làm sai kết quả, nên test chức năng không bắt được; phải hiểu cơ chế mới tránh được.

</details>

---

## 11. Áp dụng vào TicketHub: SEAT-03

Nhắc lại acceptance criteria của [SEAT-03](../../TicketHub-M0-Backlog.md#seat-03--giữ-ghế-có-thời-hạn-ttl--p0--5-sp):
- Giữ nhiều ghế là **tất cả hoặc không**.
- Các lượt giữ được lưu trong **min-heap theo thời điểm hết hạn**.
- `expireHolds(now)` nhả mọi lượt giữ hết hạn trong **O(k log n)**.
- Inject `Clock` để test mà không phải chờ thật.

Phần này **không đưa code hoàn chỉnh ngay**. Mình đi qua **6 quyết định thiết kế**, mỗi quyết định có lý do. Bạn tự code, rồi đối chiếu với lời giải tham khảo ở cuối.

### 11.1. Quyết định 1: heap đặt ở đâu?

Theo [class diagram M0](../../architecture/class-diagram-m0.md) (mục 3.2), **`Event` là aggregate root** của ghế và lượt giữ. Vì vậy mỗi `Event` có **heap riêng** của nó, và `expireHolds(now)` là method của `Event`.

Vì sao không dùng một heap chung cho mọi sự kiện? Vì nhả ghế là **đổi trạng thái ghế**. Việc đó phải đi qua aggregate root của sự kiện chứa ghế. Một heap chung sẽ phải chọc vào nhiều `Event` từ bên ngoài, phá vỡ ranh giới aggregate. Đến CONC-02, khóa theo từng `Event` cũng sẽ khó làm.

### 11.2. Quyết định 2: `Hold` trông thế nào?

```
Hold (entity)
├── HoldId id            final
├── CustomerId customer  final
├── Set<SeatCode> seats  final, bản sao bất biến (Set.copyOf)
├── Instant expiresAt    final  ← KHÓA CỦA HEAP, tuyệt đối không đổi (bẫy 2)
└── HoldStatus status    ACTIVE → CONFIRMED | EXPIRED (xem state diagram)
```

### 11.3. Quyết định 3: "hết hạn" chính xác là lúc nào?

Có hai cách định nghĩa: `now > expiresAt` hay `now >= expiresAt`? Chọn cách nào cũng được, nhưng **chỉ được định nghĩa ở MỘT chỗ**:

```java
/** Đúng thời điểm expiresAt là đã hết hạn. */
public boolean isExpired(Instant now) {
  return !now.isBefore(expiresAt);   // now >= expiresAt
}
```

Cả `expireHolds` lẫn `confirm` đều gọi `isExpired`. Nếu `confirm` dùng `>` mà `expireHolds` dùng `>=`, sẽ có đúng một khoảnh khắc mà lượt giữ vừa "còn hạn" để xác nhận, vừa "hết hạn" để nhả. Đó là bug ở biên, và chỉ test biên mới bắt được (xem 11.6).

### 11.4. Quyết định 4: lượt giữ đã xác nhận thì sao? Xóa lười (lazy deletion)

Khách xác nhận lúc 20:03 một lượt giữ hết hạn lúc 20:10. Lượt giữ đó vẫn nằm trong heap. Có ba lựa chọn:

| Cách | Chi phí khi confirm | Nhược điểm |
|---|---|---|
| `heap.remove(hold)` | O(n) | Bẫy 4 |
| **Xóa lười:** chỉ đổi `status = CONFIRMED`, để nguyên trong heap; khi nó nổi lên gốc thì `poll` bỏ đi | **O(1)** | Heap chứa thêm "rác" cho tới lúc rác được dọn |
| Dùng `TreeSet` thay heap | O(log n) | Xem 11.7 |

Chọn **xóa lười**. Phân tích **khấu hao**: mỗi lượt giữ được `offer` đúng 1 lần và `poll` **tối đa 1 lần** (dù là rác hay thật sự hết hạn). Vì vậy tính trung bình, mỗi lượt giữ chỉ tốn O(log n), bất kể bao nhiêu rác.

Rủi ro: nếu đa số lượt giữ được xác nhận sớm và TTL rất dài, rác chiếm bộ nhớ lâu. Cách khắc phục (chưa cần ở M0) là đếm số rác; khi rác vượt quá một nửa heap thì **dựng lại heap** chỉ với phần tử còn hiệu lực, tốn O(n) bằng Floyd (mục 7).

### 11.5. Quyết định 5: ai gọi `expireHolds`, và lúc nào?

Ở M0 chưa có thread chạy nền. Use case ở tầng `application` gọi `event.expireHolds(clock.instant())` **ở đầu mỗi lệnh** đụng tới ghế (giữ, xác nhận, xem sơ đồ). Cách này gọi là **hết hạn khi truy cập** (lazy expiration on access). Redis cũng dùng cách này, kết hợp thêm một tiến trình quét định kỳ. Bạn sẽ gặp lại ở M3.

`Clock` được inject vào use case. Domain chỉ nhận `Instant now` (class diagram, mục 3.4), nên test domain không cần `Clock`, chỉ cần truyền các `Instant` khác nhau.

### 11.6. Quyết định 6: test những gì?

Viết test **trước** (TDD, [G5.02](../gd5-kiem-thu/02-tdd.md)). Danh sách dưới đây dùng dạng Given–When–Then:

| # | Given | When | Then |
|---|---|---|---|
| 1 | Giữ A1 lúc t0, TTL 10 phút | `expireHolds(t0 + 9m59s)` | Không nhả gì, A1 vẫn `HELD` |
| 2 | Như trên | `expireHolds(t0 + 10m)` | **Biên:** A1 về `AVAILABLE`, hold là `EXPIRED` |
| 3 | 3 lượt giữ hết hạn lúc +5, +7, +10 phút | `expireHolds(t0 + 8m)` | Trả về đúng 2 lượt, **theo thứ tự hết hạn** |
| 4 | Giữ A1 rồi `confirm` lúc +3 phút | `expireHolds(t0 + 20m)` | Không nhả, A1 vẫn `BOOKED` |
| 5 | Một lượt giữ đã hết hạn | Gọi `expireHolds` hai lần | Lần hai trả về danh sách rỗng (idempotent) |
| 6 | Một lượt giữ 3 ghế A1 A2 A3 | Hết hạn | **Cả 3 ghế** về `AVAILABLE` |
| 7 | Hai lượt giữ cùng `expiresAt` | Hết hạn | Cả hai được nhả, thứ tự xác định (bẫy 3) |
| 8 | Lượt giữ đã hết hạn nhưng **chưa ai gọi** `expireHolds` | `confirm(holdId, t0 + 11m)` | Ném `HoldExpiredException` (SEAT-04) |

Cách tạo thời gian trong test:

```java
private static final Instant T0 = Instant.parse("2027-03-01T13:00:00Z");
private static final Duration TTL = Duration.ofMinutes(10);
// ... event.expireHolds(T0.plus(TTL));   ← "tua" 10 phút ngay lập tức
```

### 11.7. Phương án đã cân nhắc (đưa vào PR hoặc ADR)

| Phương án | Ưu | Nhược | Kết luận |
|---|---|---|---|
| Quét danh sách | Đơn giản nhất | O(n) mỗi lệnh | Loại, vì không mở rộng được |
| **Min-heap + xóa lười** | O(log n), O(1) xem gốc, có sẵn trong JDK | Có rác; không xóa giữa heap được | **Chọn** |
| `TreeSet` với comparator (`expiresAt`, `id`) | Xóa bất kỳ O(log n), không có rác | Mỗi phần tử là một nút cây đỏ–đen, tốn bộ nhớ và kém cache; **comparator phải phân biệt mọi phần tử**, nếu không thì hai lượt giữ "bằng nhau" sẽ bị nuốt mất một | Dự phòng, nếu sau này cần xóa ở giữa thường xuyên |
| `DelayQueue` | Thread-safe, có sẵn cơ chế chờ | `take()` **ngủ theo đồng hồ thật**, nên dù tự tính `getDelay` từ `Clock` thì test vẫn phải chờ thật; thiết kế cho thread tiêu thụ ngồi chờ, không hợp với kiểu "gọi khi truy cập" | Loại ở M0 |
| `ScheduledExecutorService`, mỗi lượt giữ một tác vụ hẹn giờ | Nhả đúng giờ, không cần ai gọi | Thêm thread và concurrency, khó test, nhiều tác vụ treo | Loại ở M0 |
| Timing wheel (Kafka, Netty) | Thêm/xóa O(1), cho hàng triệu bộ hẹn giờ | Phức tạp, độ chính xác theo "nấc" | Thừa cho M0; nhắc lại ở M8 |
| Redis key có TTL | Phân tán, sống sót khi app restart | Cần hạ tầng | **Đúng cho M3**, không phải M0 |

### 11.8. Ghi chú Big-O cho PR (Definition of Done)

```markdown
### Cấu trúc dữ liệu và độ phức tạp
- Lượt giữ được lưu trong `PriorityQueue<Hold>` (min-heap) theo `(expiresAt, id)`.
- `hold`: O(s + log n), s = số ghế trong yêu cầu (kiểm tra all-or-nothing O(s), offer O(log n)).
- `expireHolds(now)`: O((k + r) log n), k = số lượt hết hạn, r = số rác đã xác nhận được dọn.
  Khấu hao O(log n) mỗi lượt giữ, vì mỗi lượt giữ được offer 1 lần và poll tối đa 1 lần.
- `confirm`: O(s), chỉ đánh dấu CONFIRMED (xóa lười), không remove khỏi heap.
- Đã cân nhắc: TreeSet (xóa O(log n) nhưng tốn bộ nhớ), DelayQueue (không inject Clock được).
```

### 11.9. Lời giải tham khảo

Chỉ mở khi đã tự code xong và test đã xanh, để **so sánh** chứ không phải để chép.

<details>
<summary>🔑 Phần lõi của <code>Hold</code> và <code>Event.expireHolds</code></summary>

```java
public final class Hold {
  private final HoldId id;
  private final CustomerId customer;
  private final Set<SeatCode> seats;
  private final Instant expiresAt;
  private HoldStatus status = HoldStatus.ACTIVE;

  Hold(HoldId id, CustomerId customer, Set<SeatCode> seats, Instant expiresAt) {
    // ... kiểm tra null, seats không rỗng
    this.seats = Set.copyOf(seats);
    // ...
  }

  /** Đúng thời điểm expiresAt là đã hết hạn. Định nghĩa DUY NHẤT về "hết hạn". */
  public boolean isExpired(Instant now) {
    return !now.isBefore(expiresAt);
  }

  public boolean isActive() {
    return status == HoldStatus.ACTIVE;
  }

  void markConfirmed() { /* ACTIVE → CONFIRMED, sai trạng thái thì ném lỗi */ }

  void markExpired() { /* ACTIVE → EXPIRED */ }
}
```

```java
// Trong Event
private static final Comparator<Hold> BY_EXPIRY =
    Comparator.comparing(Hold::expiresAt).thenComparing(h -> h.id().value());

private final PriorityQueue<Hold> holdsByExpiry = new PriorityQueue<>(BY_EXPIRY);

/**
 * Nhả mọi lượt giữ đã hết hạn tại {@code now}.
 *
 * <p>O((k + r) log n): k lượt hết hạn, r lượt đã xác nhận được dọn (xóa lười).
 *
 * @return các lượt giữ vừa bị nhả, theo thứ tự hết hạn
 */
public List<Hold> expireHolds(Instant now) {
  List<Hold> expired = new ArrayList<>();
  while (!holdsByExpiry.isEmpty()) {
    Hold next = holdsByExpiry.peek();
    if (!next.isActive()) {
      holdsByExpiry.poll();          // rác: đã CONFIRMED trước hạn
      continue;
    }
    if (!next.isExpired(now)) {
      break;                         // gốc còn hạn → mọi lượt khác cũng còn hạn
    }
    holdsByExpiry.poll();
    next.seats().forEach(code -> seatMap.seat(code).release());
    next.markExpired();
    expired.add(next);
  }
  return expired;
}
```

</details>

---

## 12. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Nghĩ heap đã sắp xếp toàn bộ | Chỉ có cha ≤ con, anh em không ràng buộc (mục 2) | `poll` lần lượt nếu cần thứ tự |
| `siftDown` đổi với con **lớn hơn** | Con lớn lên làm cha của con nhỏ, sai luật (mục 6.3) | Luôn chọn con nhỏ hơn |
| Quên kiểm tra `right < size` | Nút có 1 con thì đọc ra ngoài mảng hoặc đọc `null` | Kiểm tra cả hai con (mục 6.5) |
| Dựng heap bằng `offer` n lần khi đã có sẵn cả danh sách | O(n log n) thay vì O(n) | `new PriorityQueue<>(collection)` hoặc Floyd |
| Đổi khóa sau khi `offer` | Heap không tự sắp lại (bẫy 2) | Khóa `final`; cần đổi thì đánh dấu rác rồi thêm mục mới |
| Comparator `a − b` | Tràn số (bẫy 5) | `Integer.compare`, `Comparator.comparing` |
| `remove(x)` trong vòng lặp | O(n) mỗi lần, cả vòng thành O(n²) | Xóa lười |
| Định nghĩa "hết hạn" ở hai chỗ khác nhau | Lệch ở biên (mục 11.3) | Một method `isExpired` duy nhất |
| Gọi `Instant.now()` trong domain | Không test được, kết quả phụ thuộc giờ chạy | Truyền `now` vào, `Clock` ở tầng application |

---

## 13. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Vì sao dựng heap là O(n) trong khi mỗi lần sift down là O(log n)?</summary>

Vì không phải nút nào cũng chìm log n tầng. Một nửa số nút là lá, chìm 0 tầng. Một phần tư chìm tối đa 1 tầng, và cứ thế. Tổng `Σ (n/2^(h+1)) · h ≤ n`. Chỉ có **gốc** mới chìm log n tầng. Nói ngắn gọn: O(log n) là cận trên cho **một** nút, còn tổng thực tế bị chi phối bởi số đông các nút nằm ở đáy.

</details>

<details>
<summary><b>Q2.</b> Tìm phần tử lớn thứ k trong mảng n phần tử. So sánh các cách.</summary>

| Cách | Thời gian | Bộ nhớ | Ghi chú |
|---|---|---|---|
| Sắp xếp rồi lấy | O(n log n) | O(1)–O(n) | Đơn giản |
| Min-heap kích thước k | **O(n log k)** | **O(k)** | Chạy được trên luồng dữ liệu (stream) |
| Max-heap của cả mảng, poll k lần | O(n + k log n) | O(n) | Dựng heap O(n) |
| Quickselect | O(n) trung bình, O(n²) tệ nhất | O(1) | Phải sửa mảng gốc |

Khi người phỏng vấn hỏi "nếu dữ liệu không vừa bộ nhớ thì sao?", câu trả lời là min-heap kích thước k (LeetCode 215).

</details>

<details>
<summary><b>Q3.</b> Tìm trung vị (median) của một luồng số liên tục.</summary>

Dùng **hai heap**: một **max-heap** chứa nửa nhỏ, một **min-heap** chứa nửa lớn, giữ kích thước hai bên chênh nhau tối đa 1. Trung vị là gốc của heap lớn hơn, hoặc trung bình hai gốc. Thêm một số tốn O(log n), lấy trung vị tốn O(1). (LeetCode 295)

</details>

<details>
<summary><b>Q4.</b> Gộp k danh sách đã sắp xếp, tổng N phần tử.</summary>

Đưa phần tử đầu của mỗi danh sách vào min-heap kích thước k. Mỗi lần `poll` phần tử nhỏ nhất thì `offer` phần tử kế tiếp của danh sách mà nó đến từ đó. Chi phí O(N log k). (LeetCode 23) Đây cũng là cách gộp các file đã sắp xếp khi sắp xếp dữ liệu lớn hơn RAM (external sort).

</details>

<details>
<summary><b>Q5.</b> Khi nào dùng heap, khi nào dùng TreeMap/TreeSet?</summary>

Chỉ cần lấy nhỏ nhất hoặc lớn nhất liên tục thì dùng **heap**: hằng số nhỏ hơn, một mảng liền, dựng O(n). Cần xóa hoặc tìm phần tử bất kỳ, lấy cả nhỏ nhất lẫn lớn nhất, hay tìm "phần tử lớn nhất mà ≤ x" (`floor`) thì dùng **cây cân bằng**. Ví dụ ở SEAT-03: bảng 11.7.

</details>

<details>
<summary><b>Q6.</b> Thiết kế bộ hẹn giờ cho 10 triệu lượt giữ ghế đồng thời.</summary>

Một máy: heap thì O(log n) mỗi thao tác (log₂ 10⁷ ≈ 23), còn **hierarchical timing wheel** thì O(1). Kafka dùng timing wheel cho các yêu cầu bị hoãn, Netty có `HashedWheelTimer`. Nhiều máy, hoặc cần sống sót khi restart: dùng Redis với TTL của key cộng keyspace notification, hoặc Redis sorted set (`ZADD` với score là `expiresAt`, quét bằng `ZRANGEBYSCORE`). Bạn sẽ làm phương án Redis ở M3 và đo tải ở M8.

</details>

---

## 14. Ôn tập

### 14.1. Tóm tắt (đọc lại sau 1 ngày)

- Heap = **cây đầy đủ** + **cha ≤ con**, nên gốc là nhỏ nhất. Nó chỉ giữ thứ tự lỏng, vừa đủ để biết ai nhỏ nhất.
- Lưu trong mảng: con là `2i+1`, `2i+2`; cha là `(i−1)/2`; lá là các nút từ `n/2` trở đi.
- `offer` = đặt cuối + nổi lên. `poll` = phần tử cuối lên gốc + chìm xuống, đổi với **con nhỏ hơn**. Cả hai O(log n).
- Dựng heap bằng Floyd: chìm từ `n/2 − 1` về 0, tốn **O(n)**.
- `PriorityQueue`: duyệt không theo thứ tự, không ổn định, `remove(Object)` O(n), không thread-safe, khóa không được đổi.
- SEAT-03: heap theo `(expiresAt, id)` cho mỗi `Event`, **xóa lười** khi confirm, một định nghĩa `isExpired` duy nhất, `now` truyền vào.

### 14.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Hai bất biến của heap? | Cây nhị phân đầy đủ; cha ≤ con |
| Cha của nút i? | `(i − 1) / 2` |
| Vì sao `siftDown` chọn con nhỏ hơn? | Con được đưa lên sẽ làm cha của con còn lại |
| Độ phức tạp dựng heap theo Floyd? | O(n) |
| Top-k lớn nhất dùng heap gì? | **Min**-heap kích thước k |
| `System.out.println(pq)` có in theo thứ tự không? | Không, chỉ in thứ tự trong mảng |
| Xóa lười là gì? | Đánh dấu phần tử là rác; khi nó nổi lên gốc thì `poll` bỏ đi |
| Vì sao `expireHolds` dừng ngay khi gặp lượt còn hạn mà vẫn đúng? | Gốc hết hạn sớm nhất; gốc còn hạn thì mọi lượt khác cũng còn hạn |
| Comparator `(a, b) -> a - b` sai ở đâu? | Tràn số với giá trị lớn |

### 14.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, hãy giải thích cho một người chưa học lập trình: **"Vì sao hệ thống bán vé biết ngay ghế nào cần trả lại mà không phải kiểm tra từng ghế?"** Nếu bạn nói trôi chảy được cả ý "sếp về hưu trước nhân viên", là bạn đã hiểu bài.

### 14.4. Luyện thêm (LeetCode, xếp từ dễ đến khó)

| Bài | Ý chính | Liên hệ |
|---|---|---|
| 1046 Last Stone Weight | Max-heap cơ bản | Mục 9.1 |
| 703 Kth Largest Element in a Stream | Min-heap kích thước k | Bài 5, mục 10 |
| 215 Kth Largest Element in an Array | Heap hoặc quickselect | Q2 |
| 973 K Closest Points to Origin | Heap với comparator tự viết | Bẫy 5 |
| 347 Top K Frequent Elements | HashMap kết hợp heap | [G0.07](07-hash-map-set.md) |
| 23 Merge k Sorted Lists | Heap k phần tử | Q4 |
| 295 Find Median from Data Stream | Hai heap | Q3 |

## Đọc thêm

- *Introduction to Algorithms* (CLRS), chương 6 "Heapsort": chứng minh đầy đủ của mục 7.
- *Algorithms* (Sedgewick & Wayne), mục 2.4 "Priority Queues": hình minh họa rất tốt.
- Mã nguồn OpenJDK `java.util.PriorityQueue`: đọc sau khi xong mục 10, khoảng 150 dòng là phần cốt lõi.
- visualgo.net/en/heap: xem `offer`/`poll`/heapify chạy dạng hoạt hình.
- *Effective Java* (Bloch), mục 7 "Eliminate obsolete object references": bẫy 7.
