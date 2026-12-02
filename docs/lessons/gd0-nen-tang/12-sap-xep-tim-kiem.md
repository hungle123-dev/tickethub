# G0.12 — Sắp xếp và tìm kiếm nhị phân

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (SEAT-06) |
| **Thời lượng** | Đọc 70–85 phút · Luyện tập 2 giờ · Áp dụng SEAT-06 (phần sắp xếp): nửa buổi |
| **Cần biết trước** | [G0.04 Big-O](04-big-o.md) (n log n) · [G0.05 Mảng](05-mang-danh-sach.md) · `Comparator` trong [G0.01](01-java-hien-dai.md) · [G0.09 Heap](09-heap.md) (heap sort, comparator tràn số) |
| **Dùng cho** | **SEAT-06** kết quả tìm kiếm sắp theo ngày diễn ra (chính) · thứ tự tự nhiên của `SeatCode` · lọc sự kiện theo khoảng ngày · `git bisect` ([G1.02](../gd1-cong-cu/02-git-nang-cao.md)) |
| **Roadmap** | GĐ0 — Giải thuật: sorting, binary search |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Mô phỏng bằng tay** insertion sort, merge sort và quick sort trên một mảng nhỏ, ghi trạng thái mảng sau từng bước.
2. **Giải thích** vì sao merge sort luôn O(n log n), vì sao quick sort có thể rơi xuống O(n²), và vì sao insertion sort O(n²) vẫn được thư viện chuẩn dùng.
3. **Phát hiện** khi nào cần sắp xếp **ổn định** (stable), và chứng minh bằng ví dụ một thuật toán không ổn định làm đảo thứ tự.
4. **Nói đúng** Java thực sự dùng thuật toán gì cho `Arrays.sort(int[])`, `Arrays.sort(Object[])`, `List.sort`, và vì sao lại khác nhau.
5. **Viết** `Comparator` đúng hợp đồng, đúng chiều (`reversed()` đặt sai chỗ là sai), và sắp tên tiếng Việt đúng thứ tự.
6. **Viết** tìm kiếm nhị phân không lỗi biên, biến thể **lower bound / upper bound**, và tìm nhị phân "trên câu trả lời".
7. **Thiết kế** phần sắp xếp kết quả của SEAT-06 và giải thích lựa chọn trong PR.

## Bản đồ bài học

```
 1. Bài toán SEAT-06 ──► 2. Trực giác ──► 3. Insertion sort ──► 4. Merge sort ──► 5. Quick sort
                                                                                        │
     8. Java dùng gì ◄── 7. Ổn định (stable) ◄── 6. Bàn cân + giới hạn n log n ◄────────┘
           │
           ▼
     9. Comparator ──► 10. Tìm kiếm nhị phân ──► 11. Tìm trên câu trả lời ──► 12. Luyện tập
                                                                                    │
           16. Ôn tập ◄── 15. Phỏng vấn ◄── 14. Sai lầm hay gặp ◄── 13. Áp dụng SEAT-06
```

---

## 1. Bài toán: kết quả tìm kiếm phải theo ngày diễn ra

### 1.1. Tình huống

[SEAT-06](../../TicketHub-M0-Backlog.md): khách gõ `event search "ro"`, hệ thống trả về "Rock Night", "Romance Show"... và **kết quả phải sắp xếp theo ngày diễn ra**. Trie ([G0.10](10-trie.md)) trả về các sự kiện theo thứ tự của cây chữ, không theo ngày. Vậy phải sắp lại.

Một nhu cầu liền kề (chưa có trong backlog M0 nhưng sẽ đến): `event list --from 2027-03-01`, tức "liệt kê các sự kiện từ ngày X trở đi". Nếu danh sách đã sắp theo ngày, ta **không cần** duyệt từ đầu: tìm nhị phân vị trí đầu tiên có ngày ≥ X, rồi đọc tiếp từ đó.

### 1.2. Cách ngây thơ: tự viết một vòng lặp sắp xếp

Nhiều người mới tự viết bubble sort hoặc insertion sort: hai vòng lặp lồng nhau, O(n²). Mình đếm số phép so sánh trên **dữ liệu ngẫu nhiên** (code ở mục 3 và 4):

| n | Insertion sort | Merge sort |
|---|---|---|
| 1.000 | 253.081 | 8.688 |
| 10.000 | **24.980.785** | **120.549** |

Ở n = 10.000, insertion sort tốn gấp khoảng **200 lần**. Lên 1 triệu sự kiện, khoảng cách này còn lớn hơn rất nhiều, vì n² tăng nhanh hơn n log n.

Cách ngây thơ cho câu hỏi "từ ngày X" cũng tương tự: duyệt từ đầu danh sách là O(n), trong khi tìm nhị phân chỉ cần O(log n), tức khoảng **20 bước cho 1 triệu phần tử**.

### 1.3. Vậy bài này học gì, khi thực tế ta chỉ gọi `list.sort(...)`?

Đúng là trong code thật bạn **gần như không bao giờ tự viết** thuật toán sắp xếp. Nhưng bạn vẫn phải biết:

- **Định nghĩa thứ tự cho đúng** (`Comparator`): sai chỗ này là lỗi nghiệp vụ thật, và có loại lỗi làm `sort` ném exception.
- **Ổn định** nghĩa là gì, và thư viện nào bảo đảm nó.
- **Chi phí**: ghi Big-O vào PR là yêu cầu của mọi story SEAT.
- **Tìm kiếm nhị phân**: kỹ thuật này bạn sẽ tự viết thường xuyên, và nó nổi tiếng là **dễ sai ở biên**.
- Ba thuật toán merge sort, quick sort, insertion sort là ba cách tư duy (chia để trị, phân hoạch, tăng dần) dùng lại ở rất nhiều chỗ khác.

---

## 2. Trực giác: ba cách xếp một bộ bài

Bạn đang cầm một xấp bài lộn xộn và muốn xếp từ nhỏ tới lớn.

- **Insertion sort (sắp xếp chèn):** rút từng lá, **chèn** vào đúng chỗ trong phần bài đã xếp trên tay trái. Đây là cách hầu hết mọi người làm khi chơi bài.
- **Merge sort (sắp xếp trộn):** chia xấp bài cho hai người, mỗi người tự xếp nửa của mình. Sau đó **trộn** hai xấp đã xếp: nhìn hai lá trên cùng, lá nào nhỏ hơn thì đặt xuống trước.
- **Quick sort (sắp xếp nhanh):** chọn một lá làm **chốt** (pivot), ví dụ lá 7. Chia bài thành hai đống: nhỏ hơn hoặc bằng 7 bên trái, lớn hơn 7 bên phải. Lá 7 đã đứng đúng chỗ. Làm lại với từng đống.

Ba cách này đại diện cho ba ý tưởng: **tăng dần** (insertion), **chia để trị với phần việc nằm ở bước gộp** (merge), **chia để trị với phần việc nằm ở bước chia** (quick).

---

## 3. Insertion sort

### 3.1. Thuật toán

Giữ một phần đầu mảng **đã sắp xếp**, ban đầu chỉ có phần tử 0. Với mỗi phần tử tiếp theo (gọi là `key`): dịch các phần tử lớn hơn `key` trong phần đã sắp sang phải một ô, rồi đặt `key` vào chỗ trống.

### 3.2. Mô phỏng từng bước

Mảng `[5, 2, 4, 6, 1, 3]`. Dấu `|` ngăn phần đã sắp (bên trái) với phần chưa sắp.

```
Ban đầu:       [5 | 2, 4, 6, 1, 3]
i=1, key=2:    5 > 2 → dịch 5 sang phải; đặt 2 vào ô 0
               [2, 5 | 4, 6, 1, 3]                     (1 lần dịch)
i=2, key=4:    5 > 4 → dịch; 2 ≤ 4 → dừng; đặt 4 vào ô 1
               [2, 4, 5 | 6, 1, 3]                     (1 lần dịch)
i=3, key=6:    5 ≤ 6 → dừng ngay, 6 đứng yên
               [2, 4, 5, 6 | 1, 3]                     (0 lần dịch)
i=4, key=1:    6, 5, 4, 2 đều > 1 → dịch cả 4; đặt 1 vào ô 0
               [1, 2, 4, 5, 6 | 3]                     (4 lần dịch)
i=5, key=3:    6, 5, 4 > 3 → dịch 3 phần tử; 2 ≤ 3 → dừng; đặt 3 vào ô 2
               [1, 2, 3, 4, 5, 6]                      (3 lần dịch)

Tổng: 9 lần dịch
```

### 3.3. Code

```java
static void insertionSort(int[] a) {
  for (int i = 1; i < a.length; i++) {
    int key = a[i];
    int j = i - 1;
    while (j >= 0 && a[j] > key) { // dùng > (không phải >=) để giữ ổn định
      a[j + 1] = a[j];              // dịch sang phải
      j--;
    }
    a[j + 1] = key;
  }
}
```

### 3.4. Bao nhiêu lần dịch? Đếm "cặp ngược"

Một **nghịch thế** (inversion) là một cặp vị trí `i < j` mà `a[i] > a[j]`, tức hai phần tử đứng sai thứ tự so với nhau. Mảng `[5, 2, 4, 6, 1, 3]` có các cặp ngược (5,2) (5,4) (5,1) (5,3) (2,1) (4,1) (4,3) (6,1) (6,3): đúng **9 cặp**, bằng đúng số lần dịch ở trên.

Không phải trùng hợp: mỗi lần dịch hoán đổi đúng một cặp phần tử kề nhau đang ngược, nên sửa đúng một nghịch thế. Từ đó:

| Dữ liệu vào | Số nghịch thế | Chi phí |
|---|---|---|
| Đã sắp sẵn | 0 | **O(n)**: chỉ n − 1 phép so sánh (mình đo: 9.999 với n = 10.000) |
| Gần như đã sắp (vài phần tử lệch chỗ) | Ít | Gần O(n) |
| Ngẫu nhiên | Khoảng n²/4 | O(n²) |
| Sắp ngược | n(n − 1)/2 | O(n²), xấu nhất |

### 3.5. Vì sao thư viện chuẩn vẫn dùng insertion sort?

Với mảng **nhỏ** (vài chục phần tử), insertion sort thắng các thuật toán O(n log n): không đệ quy, không cấp phát bộ nhớ phụ, truy cập bộ nhớ liền nhau. Vì vậy cả hai thuật toán sắp xếp của JDK đều chuyển sang insertion sort cho các đoạn nhỏ (mục 8). Nó còn rất nhanh với dữ liệu **gần như đã sắp**, một tình huống thường gặp ngoài đời: danh sách sự kiện đã sắp, thêm vài sự kiện mới vào cuối, rồi sắp lại.

---

## 4. Merge sort: chia đôi, sắp từng nửa, trộn lại

### 4.1. Thuật toán

1. Mảng có 0 hoặc 1 phần tử: đã sắp, dừng (base case).
2. Chia đôi.
3. Sắp từng nửa (đệ quy).
4. **Trộn** hai nửa đã sắp thành một.

Toàn bộ công việc thật nằm ở bước 4.

### 4.2. Mô phỏng: cây chia và trộn

Mảng `[38, 27, 43, 3, 9, 82, 10]`:

```
Chia:
                    [38, 27, 43, 3, 9, 82, 10]
                   /                          \
           [38, 27, 43]                  [3, 9, 82, 10]
           /         \                   /            \
        [38]      [27, 43]           [3, 9]        [82, 10]
                  /     \            /    \        /     \
               [27]    [43]        [3]    [9]    [82]   [10]

Trộn (theo đúng thứ tự đệ quy chạy):
  [27] + [43]               → [27, 43]
  [38] + [27, 43]           → [27, 38, 43]
  [3] + [9]                 → [3, 9]
  [82] + [10]               → [10, 82]
  [3, 9] + [10, 82]         → [3, 9, 10, 82]
  [27, 38, 43] + [3, 9, 10, 82] → [3, 9, 10, 27, 38, 43, 82]
```

### 4.3. Bước trộn, từng bước

Trộn `L = [27, 38, 43]` và `R = [3, 9, 10, 82]`. Hai con trỏ `i` (trên L) và `j` (trên R) bắt đầu ở đầu mỗi bên. Mỗi bước so hai phần tử đang được trỏ, lấy cái **nhỏ hơn** (bằng nhau thì lấy bên **trái**).

| Bước | L[i] | R[j] | Lấy | Kết quả |
|---|---|---|---|---|
| 1 | 27 | 3 | 3 (R) | [3] |
| 2 | 27 | 9 | 9 (R) | [3, 9] |
| 3 | 27 | 10 | 10 (R) | [3, 9, 10] |
| 4 | 27 | 82 | 27 (L) | [3, 9, 10, 27] |
| 5 | 38 | 82 | 38 (L) | [3, 9, 10, 27, 38] |
| 6 | 43 | 82 | 43 (L) | [3, 9, 10, 27, 38, 43] |
| 7 | (hết) | 82 | chép phần còn lại của R | [3, 9, 10, 27, 38, 43, 82] |

Mỗi bước đưa đúng một phần tử vào kết quả, nên trộn hai nửa tổng cộng n phần tử tốn **O(n)**. Kỹ thuật "hai con trỏ chạy cùng chiều" này sẽ gặp lại ở [G0.13](13-ky-thuat-giai-thuat.md).

### 4.4. Code

```java
static void mergeSort(int[] a) {
  if (a.length > 1) {
    mergeSort(a, new int[a.length], 0, a.length);
  }
}

/** Sắp đoạn [lo, hi). tmp là mảng phụ dùng chung, cấp phát một lần. */
private static void mergeSort(int[] a, int[] tmp, int lo, int hi) {
  if (hi - lo <= 1) {
    return; // 0 hoặc 1 phần tử: đã sắp
  }
  int mid = (lo + hi) >>> 1;
  mergeSort(a, tmp, lo, mid);
  mergeSort(a, tmp, mid, hi);
  // trộn a[lo, mid) và a[mid, hi) vào tmp, rồi chép lại
  int i = lo;
  int j = mid;
  int k = lo;
  while (i < mid && j < hi) {
    tmp[k++] = (a[i] <= a[j]) ? a[i++] : a[j++]; // <= : bằng nhau thì lấy bên trái → ổn định
  }
  while (i < mid) {
    tmp[k++] = a[i++];
  }
  while (j < hi) {
    tmp[k++] = a[j++];
  }
  System.arraycopy(tmp, lo, a, lo, hi - lo);
}
```

### 4.5. Vì sao luôn O(n log n)?

Đếm theo **tầng** của cây chia:

```
Tầng 0:  1 đoạn  dài n       → trộn tốn n
Tầng 1:  2 đoạn  dài n/2     → tổng n
Tầng 2:  4 đoạn  dài n/4     → tổng n
...
Tầng k:  2^k đoạn dài n/2^k  → tổng n
```

Mỗi tầng tốn tổng cộng O(n). Chia đôi liên tục tới khi đoạn dài 1 thì cần log₂ n tầng. Tổng: **O(n log n)**, và con số này **không phụ thuộc dữ liệu vào**: đã sắp, ngẫu nhiên hay ngược đều vậy.

Cái giá: **O(n) bộ nhớ phụ** cho mảng `tmp`.

✅ **Tự kiểm tra 4:** Trong bước trộn, nếu đổi `a[i] <= a[j]` thành `a[i] < a[j]` thì mảng vẫn được sắp đúng không? Mất gì?

<details><summary>Đáp án</summary>

Vẫn sắp đúng thứ tự giá trị. Nhưng khi hai phần tử **bằng nhau**, cách mới lấy phần tử bên **phải** trước, tức phần tử vốn đứng sau lại được đưa lên trước. Merge sort mất tính **ổn định** (mục 7). Với `int` thì không ai nhận ra, nhưng với danh sách sự kiện sắp theo ngày, các sự kiện cùng ngày sẽ bị đảo thứ tự.

</details>

---

## 5. Quick sort: chọn chốt, phân hoạch

### 5.1. Thuật toán

1. Chọn một phần tử làm **chốt** (pivot). Bản đơn giản nhất (Lomuto) chọn phần tử **cuối đoạn**.
2. **Phân hoạch** (partition): sắp lại đoạn sao cho mọi phần tử ≤ chốt nằm bên trái, chốt ở giữa, phần tử > chốt bên phải. Chốt lúc này đã **đứng đúng chỗ cuối cùng**.
3. Đệ quy cho đoạn trái và đoạn phải. Không cần bước gộp.

### 5.2. Mô phỏng phân hoạch Lomuto

Mảng `[7, 2, 1, 6, 8, 5, 3, 4]`, chốt = **4** (phần tử cuối). Biến `i` đánh dấu cuối vùng "≤ chốt", ban đầu `i = -1` (vùng rỗng). Con trỏ `j` đi từ trái qua phải.

| j | a[j] | So với 4 | Hành động | Mảng sau bước |
|---|---|---|---|---|
| 0 | 7 | > | bỏ qua | [7, 2, 1, 6, 8, 5, 3, **4**] |
| 1 | 2 | ≤ | i = 0, đổi a[0]↔a[1] | [**2**, 7, 1, 6, 8, 5, 3, 4] |
| 2 | 1 | ≤ | i = 1, đổi a[1]↔a[2] | [2, **1**, 7, 6, 8, 5, 3, 4] |
| 3 | 6 | > | bỏ qua | [2, 1, 7, 6, 8, 5, 3, 4] |
| 4 | 8 | > | bỏ qua | [2, 1, 7, 6, 8, 5, 3, 4] |
| 5 | 5 | > | bỏ qua | [2, 1, 7, 6, 8, 5, 3, 4] |
| 6 | 3 | ≤ | i = 2, đổi a[2]↔a[6] | [2, 1, **3**, 6, 8, 5, 7, 4] |
| cuối | | | đặt chốt: đổi a[3]↔a[7] | [2, 1, 3, **4**, 8, 5, 7, 6] |

Chốt 4 nằm ở vị trí 3 và **sẽ không bao giờ di chuyển nữa**. Đệ quy tiếp:

```
[2, 1, 3]  chốt 3 → [2, 1, 3]  → đệ quy [2, 1] chốt 1 → [1, 2]
[8, 5, 7, 6]  chốt 6 → [5, 6, 7, 8] → đệ quy [7, 8] chốt 8 → [7, 8]
Kết quả: [1, 2, 3, 4, 5, 6, 7, 8]
```

### 5.3. Code

```java
static void quickSort(int[] a, int lo, int hi) { // sắp đoạn [lo, hi], gồm cả hi
  if (lo >= hi) {
    return;
  }
  int p = partition(a, lo, hi);
  quickSort(a, lo, p - 1);
  quickSort(a, p + 1, hi);
}

/** Lomuto: chốt là a[hi]. Trả vị trí cuối cùng của chốt. */
static int partition(int[] a, int lo, int hi) {
  int pivot = a[hi];
  int i = lo - 1; // a[lo..i] là vùng ≤ pivot
  for (int j = lo; j < hi; j++) {
    if (a[j] <= pivot) {
      i++;
      swap(a, i, j);
    }
  }
  swap(a, i + 1, hi);
  return i + 1;
}

static void swap(int[] a, int i, int j) {
  int t = a[i];
  a[i] = a[j];
  a[j] = t;
}
```

### 5.4. Trường hợp tốt và trường hợp thảm họa

- **Chốt chia đôi đều** (chốt gần trung vị): giống merge sort, log₂ n tầng, mỗi tầng O(n), tổng **O(n log n)**.
- **Chốt luôn là phần tử lớn nhất hoặc nhỏ nhất**: mỗi lần chỉ gạt được đúng một phần tử (chốt), đoạn còn lại dài n − 1. Có n tầng, tổng n + (n−1) + ... + 1 = **n(n−1)/2, tức O(n²)**.

Với chốt là phần tử cuối, trường hợp thảm họa xảy ra chính khi **mảng đã sắp sẵn**, một loại dữ liệu rất hay gặp. Mình đo bản Lomuto ở trên:

| n | Dữ liệu ngẫu nhiên | Dữ liệu đã sắp sẵn |
|---|---|---|
| 1.000 | 10.860 phép so sánh, đệ quy sâu 18 | **499.500** phép so sánh, sâu **998** |
| 10.000 | 153.212, sâu 32 | **49.995.000**, sâu **9.998** |
| 100.000 | | **`StackOverflowError`** (đệ quy sâu khoảng 20.000 thì tràn) |

Cách phòng trong thực tế:

- Chọn chốt tốt hơn: phần tử ngẫu nhiên, hoặc **trung vị của 3** (đầu, giữa, cuối).
- Đệ quy vào đoạn **ngắn hơn** trước, đoạn dài hơn xử lý bằng vòng lặp: độ sâu stack tối đa O(log n).
- **Introsort**: đếm độ sâu đệ quy, sâu quá ngưỡng thì chuyển sang heap sort (luôn O(n log n)). JDK làm đúng như vậy cho mảng kiểu nguyên thủy (mục 8).

### 5.5. Quick sort không ổn định

Phép đổi chỗ "nhảy xa" (như đổi a[2]↔a[6] ở trên) có thể đưa một phần tử vượt qua phần tử bằng nó. Vì vậy quick sort **không ổn định**. Bù lại, nó sắp **tại chỗ** (chỉ tốn stack đệ quy), và trên mảng số nguyên trong bộ nhớ, thường nhanh hơn merge sort nhờ truy cập bộ nhớ liền nhau.

✅ **Tự kiểm tra 5:** Mảng có 10.000 phần tử **giống hệt nhau** (ví dụ toàn số 5). Bản Lomuto ở trên chạy thế nào?

<details><summary>Đáp án</summary>

Thảm họa O(n²). Mọi phần tử đều `<= pivot`, nên chốt luôn rơi vào cuối đoạn, đoạn trái dài n − 1. Đây là lý do các bản quick sort thực tế dùng phân hoạch **ba đường** (nhỏ hơn / bằng / lớn hơn chốt, "Dutch national flag"), để mọi phần tử bằng chốt được gạt ra một lần. Dual-Pivot Quicksort của JDK cũng có xử lý riêng cho trường hợp nhiều phần tử bằng nhau.

</details>

---

## 6. Đặt lên bàn cân

| Thuật toán | Tốt nhất | Trung bình | Xấu nhất | Bộ nhớ phụ | Ổn định? | Ghi chú |
|---|---|---|---|---|---|---|
| Insertion sort | O(n) | O(n²) | O(n²) | O(1) | **Có** | Rất nhanh với mảng nhỏ hoặc gần đã sắp |
| Selection sort | O(n²) | O(n²) | O(n²) | O(1) | Không | Ít phép ghi; chủ yếu để học |
| Merge sort | O(n log n) | O(n log n) | O(n log n) | O(n) | **Có** | Ổn định, dự đoán được |
| Quick sort | O(n log n) | O(n log n) | O(n²) | O(log n) stack | Không | Tại chỗ, nhanh trong thực tế |
| Heap sort ([G0.09](09-heap.md)) | O(n log n) | O(n log n) | O(n log n) | O(1) | Không | Tại chỗ, đảm bảo n log n |
| Counting sort | O(n + k) | O(n + k) | O(n + k) | O(n + k) | **Có** | Chỉ khi giá trị là số nguyên trong khoảng nhỏ k |

### 6.1. Có thuật toán nào nhanh hơn O(n log n) không?

Với các thuật toán **chỉ biết so sánh hai phần tử** (như mọi thuật toán dùng `Comparator`): **không**. Lập luận ngắn gọn: n phần tử có n! cách sắp xếp. Mỗi phép so sánh chỉ trả lời "có/không", nên sau k phép so sánh ta phân biệt được tối đa 2ᵏ trường hợp. Muốn phân biệt đủ n! trường hợp cần 2ᵏ ≥ n!, tức k ≥ log₂(n!), mà log₂(n!) xấp xỉ n log₂ n. Vậy mọi thuật toán sắp xếp bằng so sánh đều cần **Ω(n log n)** phép so sánh trong trường hợp xấu nhất.

Counting sort "phá" được giới hạn này vì nó **không so sánh**: nó dùng chính giá trị làm chỉ số mảng. Ví dụ: đếm số ghế theo 26 chữ hàng A–Z rồi xếp theo hàng là O(n + 26).

---

## 7. Sắp xếp ổn định (stable)

### 7.1. Định nghĩa

Một thuật toán sắp xếp **ổn định** nếu các phần tử **bằng nhau theo tiêu chí sắp** giữ nguyên thứ tự tương đối như trước khi sắp.

### 7.2. Ví dụ thấy tận mắt

Danh sách sự kiện đang sắp theo **tên**:

```
Blues Night (08/03), Choir Live (08/03), Jazz Day (01/03)
```

Giờ sắp theo **ngày**. Blues Night và Choir Live cùng ngày 08/03, nên "bằng nhau" theo tiêu chí này.

**Thuật toán ổn định** (`List.sort` của Java):

```
Jazz Day (01/03), Blues Night (08/03), Choir Live (08/03)
                  └── vẫn đúng thứ tự tên ──┘
```

**Selection sort** (không ổn định): mỗi lượt tìm phần tử nhỏ nhất trong phần còn lại rồi **đổi chỗ** với phần tử đầu phần đó.

```
i=0: nhỏ nhất là Jazz Day (ô 2) → đổi ô 0 ↔ ô 2
     [Jazz Day, Choir Live, Blues Night]     ← Blues Night bị đổi ra sau Choir Live
i=1: nhỏ nhất từ ô 1 là Choir Live (ô 1)     → giữ nguyên
i=2: xong
Kết quả: Jazz Day, Choir Live, Blues Night   ← thứ tự tên bị đảo
```

Một phép đổi chỗ "nhảy xa" đã đưa Blues Night vượt qua Choir Live. Mình chạy cả hai bản và thấy đúng kết quả như trên.

### 7.3. Vì sao ổn định quan trọng?

1. **Sắp theo nhiều tiêu chí bằng nhiều lần sắp.** Trên giao diện, người dùng bấm cột "Tên" rồi bấm cột "Ngày". Họ mong các sự kiện cùng ngày vẫn theo tên. Chỉ đúng nếu lần sắp thứ hai ổn định.
2. **Kết quả xác định.** Với thuật toán không ổn định, hai phần tử bằng nhau có thể ra theo thứ tự khác nhau tùy dữ liệu vào. Test so sánh danh sách sẽ lúc xanh lúc đỏ.
3. **Giữ ý nghĩa của thứ tự sẵn có.** Ví dụ hàng chờ (SEAT-07) theo thứ tự đến; sắp lại theo số vé cần mua mà không ổn định thì phá luôn "ai đến trước".

Cách khác để có kết quả xác định: thêm **tiêu chí phụ** để không còn hai phần tử "bằng nhau", ví dụ `thenComparing(name).thenComparing(id)`. Đây là cách SEAT-06 sẽ dùng (mục 13), vì nó không phụ thuộc thứ tự đầu vào.

---

## 8. Java thực sự dùng gì?

Đây là chỗ nhiều tài liệu nói sai. Bảng dưới đây đối chiếu với mã nguồn và Javadoc của JDK 21 (`java.util.Arrays`, `DualPivotQuicksort`, `TimSort`, `List`, `ArrayList`).

| Lời gọi | Thuật toán | Ổn định? | Ghi chú |
|---|---|---|---|
| `Arrays.sort(int[])` (và `long[]`, `double[]`...) | **Dual-Pivot Quicksort** (Yaroslavskiy, Bentley, Bloch), có từ JDK 7 | Không (nhưng với số nguyên thì không phân biệt được) | Từ JDK 14 được viết lại: đoạn nhỏ (dưới 44 phần tử) dùng insertion sort, mảng gần như đã sắp thì trộn các "run", đệ quy quá sâu thì **chuyển sang heap sort**. Javadoc: "O(n log(n)) performance on all data sets" |
| `Arrays.sort(byte[])`, `char[]`, `short[]` | Như trên, nhưng mảng đủ lớn thì dùng **counting sort** | | Vì miền giá trị nhỏ (256 hoặc 65.536) |
| `Arrays.sort(Object[])`, `Arrays.sort(T[], Comparator)` | **TimSort** (không có comparator thì là `ComparableTimSort`) | **Có**, Javadoc bảo đảm | Merge sort lai, thích nghi: tận dụng các đoạn đã sắp sẵn (run), dữ liệu gần sắp chỉ cần khoảng n phép so sánh. Đoạn dưới 32 phần tử dùng binary insertion sort. Bộ nhớ phụ tối đa khoảng n/2 tham chiếu |
| `List.sort(c)` (mặc định trong interface) | Chép ra mảng (`toArray`), gọi `Arrays.sort(a, c)`, rồi ghi ngược lại qua `ListIterator` | **Có** | Nên `LinkedList.sort` vẫn O(n log n), không bị chậm vì truy cập theo chỉ số |
| `ArrayList.sort(c)` | Ghi đè: sắp **thẳng mảng bên trong** bằng `Arrays.sort` | **Có** | Không chép ra mảng mới |
| `Collections.sort(list)` | Chỉ gọi `list.sort(null)` | **Có** | |
| `stream.sorted()` | | **Có** với stream có thứ tự (Javadoc: "For ordered streams, the sort is stable") | |
| `Arrays.parallelSort(...)` | Chia mảng, sắp song song bằng ForkJoin, rồi trộn | Với mảng object: có | Chỉ đáng dùng với mảng rất lớn |

**Vì sao số nguyên dùng quicksort còn object dùng merge sort?**

- Với số nguyên, ổn định là vô nghĩa: hai số 5 không phân biệt được. Quicksort tại chỗ, không tốn bộ nhớ phụ, và nhanh trên mảng liền bộ nhớ.
- Với object, ổn định **có ý nghĩa** (mục 7), và người dùng hay sắp dữ liệu **gần như đã sắp**, nơi TimSort cực nhanh. Thêm nữa, so sánh object (gọi `compareTo`/`compare`) đắt hơn so sánh số, mà TimSort cố gắng dùng ít phép so sánh.

### 8.1. Khi comparator sai, TimSort ném exception

TimSort kiểm tra một số điều kiện trong lúc chạy. Nếu `Comparator` vi phạm hợp đồng, nó có thể ném:

```
java.lang.IllegalArgumentException: Comparison method violates its general contract!
```

Mình tái hiện được ổn định với comparator **không bao giờ trả 0**:

```java
Integer[] xs = new Integer[2000];
// ... điền số ngẫu nhiên từ 0 đến 9 (rất nhiều phần tử bằng nhau)
Arrays.sort(xs, (p, q) -> p > q ? 1 : -1); // SAI: compare(5, 5) trả -1, và compare(a, b), compare(b, a) cùng âm
```

Chạy 200 lần, cả 200 lần đều ném exception trên. Lỗi kiểu này rất khó chịu vì nó **phụ thuộc dữ liệu**: test với 10 phần tử thì qua (TimSort chỉ dùng insertion sort cho mảng nhỏ, không kiểm tra), lên production với vài nghìn phần tử mới nổ. Cách sửa: viết comparator đúng hợp đồng (mục 9.2), không phải tìm cách tắt kiểm tra.

---

## 9. `Comparator`: định nghĩa thứ tự cho đúng

### 9.1. `Comparable` và `Comparator`

- **`Comparable<T>`**: thứ tự **tự nhiên**, cài trong chính class qua `compareTo`. Mỗi class chỉ có một.
- **`Comparator<T>`**: thứ tự **bên ngoài**, tạo bao nhiêu cũng được: theo ngày, theo tên, theo giá...

TicketHub có sẵn một ví dụ thật: `SeatCode` cài `Comparable` với thứ tự "hàng rồi số":

```java
// src/main/java/io/tickethub/domain/SeatCode.java
private static final Comparator<SeatCode> ORDER =
    Comparator.comparingInt(SeatCode::row).thenComparingInt(SeatCode::number);

@Override
public int compareTo(SeatCode other) {
  return ORDER.compare(this, other);
}
```

Vì sao không so sánh chuỗi `toString()`? Vì chuỗi so từng ký tự: sắp `["A10", "A2", "B1", "A1"]` theo chuỗi cho ra `[A1, A10, A2, B1]`, vì ký tự `'1'` < `'2'`. Ghế A10 lại đứng trước A2. Javadoc của `SeatCode` ghi rõ điều này.

### 9.2. Hợp đồng của `compare`

`compare(a, b)` trả số **âm** nếu a đứng trước b, **0** nếu bằng nhau, **dương** nếu a đứng sau b. Ba điều kiện bắt buộc:

1. **Đối xứng dấu:** `sgn(compare(a, b)) == -sgn(compare(b, a))`. Hệ quả: `compare(a, a) == 0`.
2. **Bắc cầu:** `a > b` và `b > c` thì `a > c`.
3. **Nhất quán khi bằng:** `compare(a, b) == 0` thì a và b so với mọi c cho cùng dấu.

Comparator ở mục 8.1 vi phạm điều 1. Comparator bằng phép trừ `(a, b) -> a - b` vi phạm khi **tràn số**: `compare(2_000_000_000, -2_000_000_000)` trả −294.967.296, tức coi 2 tỷ nhỏ hơn −2 tỷ (bẫy 5 của G0.09). Luôn dùng `Integer.compare`, `Comparator.comparingInt`, `Comparator.comparing`.

### 9.3. Ghép comparator, và cái bẫy của `reversed()`

Dữ liệu (đang sắp theo tên):

```
Jazz Day 08/03, Opera Gala 01/03, Rock Night 01/03, Romance Show 02/04, Swing Party 08/03
```

Yêu cầu: **ngày giảm dần, cùng ngày thì tên tăng dần**. Ba cách viết, mình chạy thật cả ba:

```java
// (1) ĐÚNG: reversed() chỉ áp lên phần đã ghép tới lúc đó (là ngày)
Comparator.comparing(EventRow::date).reversed().thenComparing(EventRow::name)
// → Romance Show 02/04, Jazz Day 08/03, Swing Party 08/03, Opera Gala 01/03, Rock Night 01/03

// (2) SAI: reversed() ở cuối đảo CẢ chuỗi, kể cả tên
Comparator.comparing(EventRow::date).thenComparing(EventRow::name).reversed()
// → Romance Show 02/04, Swing Party 08/03, Jazz Day 08/03, Rock Night 01/03, Opera Gala 01/03

// (3) ĐÚNG và dễ đọc nhất: nói rõ chiều của từng khóa
Comparator.comparing(EventRow::date, Comparator.reverseOrder()).thenComparing(EventRow::name)
// → giống (1)
```

Quy tắc: `reversed()` đảo **toàn bộ** comparator đứng trước nó. Muốn đảo một khóa thì truyền comparator thứ hai vào `comparing(key, Comparator.reverseOrder())`. Cách (3) ít bất ngờ nhất.

Vài công cụ khác hay dùng:

| Cần | Viết |
|---|---|
| Khóa kiểu số, tránh boxing | `comparingInt`, `comparingLong`, `comparingDouble` |
| Khóa có thể `null` | `comparing(Event::endsAt, Comparator.nullsLast(Comparator.naturalOrder()))` |
| Thứ tự tự nhiên / ngược | `Comparator.naturalOrder()`, `Comparator.reverseOrder()` |

### 9.4. Tên tiếng Việt: `String.compareTo` không đủ

`String.compareTo` so **mã ký tự UTF-16**. Chữ hoa đứng trước chữ thường, và mọi chữ có dấu (Á, Đ...) có mã lớn hơn `z`. Mình chạy thử:

```java
List<String> names = new ArrayList<>(List.of("Zumba Night", "Đêm nhạc Trịnh", "Ánh sáng", "Dạ tiệc", "Bolero"));

Collections.sort(names);
// [Bolero, Dạ tiệc, Zumba Night, Ánh sáng, Đêm nhạc Trịnh]     ← Á và Đ bị đẩy ra sau Z

names.sort(Collator.getInstance(Locale.forLanguageTag("vi-VN")));
// [Ánh sáng, Bolero, Dạ tiệc, Đêm nhạc Trịnh, Zumba Night]     ← đúng thứ tự tiếng Việt
```

`java.text.Collator` so sánh theo quy tắc của một ngôn ngữ. Nó là một `Comparator<Object>`, nên ghép được với `thenComparing(Event::name, collator)`.

### 9.5. Comparator và `equals`: chuyện của `TreeSet`/`TreeMap`

`List.sort` không quan tâm hai phần tử có `equals` hay không. Nhưng `TreeSet` và `TreeMap` coi `compare(a, b) == 0` nghĩa là **cùng một phần tử**, và sẽ **nuốt mất** phần tử thứ hai. Nếu bạn bỏ sự kiện vào `TreeSet` với comparator chỉ theo ngày, hai sự kiện cùng ngày chỉ còn lại một (G0.09, mục 11.7 đã cảnh báo điều này với `TreeSet<Hold>`). Comparator dùng cho cấu trúc sắp xếp phải **phân biệt được mọi phần tử khác nhau**, thường bằng cách thêm `thenComparing(id)` ở cuối.

---

## 10. Tìm kiếm nhị phân

### 10.1. Trực giác: đoán số

Bạn nghĩ một số từ 1 tới 100. Mình đoán, bạn chỉ trả lời "cao hơn" hoặc "thấp hơn". Cách thông minh: luôn đoán **ở giữa** khoảng còn lại. Mỗi lần đoán loại được **một nửa**. Sau 7 lần, khoảng còn lại chỉ còn 1 số (vì 2⁷ = 128 ≥ 100).

Tìm kiếm nhị phân là trò này, trên một **mảng đã sắp xếp**. Điều kiện "đã sắp" là bắt buộc: chính nó cho phép nhìn một phần tử ở giữa mà loại được cả một nửa.

| n | Tìm tuần tự (xấu nhất) | Tìm nhị phân (xấu nhất) |
|---|---|---|
| 1.000 | 1.000 | 10 |
| 1.000.000 | 1.000.000 | 20 |
| 1.000.000.000 | 1.000.000.000 | 30 |

### 10.2. Bản cổ điển: có x trong mảng không?

Giá vé (nghìn đồng) đã sắp: `p = [150, 200, 200, 350, 500, 500, 500, 800, 1200]`, chỉ số 0..8.

```java
/** Trả một vị trí có giá trị x, hoặc -1. */
static int indexOf(int[] a, int x) {
  int lo = 0;
  int hi = a.length - 1;          // [lo, hi] là khoảng ĐÓNG còn có thể chứa x
  while (lo <= hi) {              // khoảng còn ít nhất 1 phần tử
    int mid = lo + (hi - lo) / 2; // không viết (lo + hi) / 2, xem 10.4
    if (a[mid] == x) {
      return mid;
    }
    if (a[mid] < x) {
      lo = mid + 1;               // x chỉ có thể ở bên phải mid
    } else {
      hi = mid - 1;               // x chỉ có thể ở bên trái mid
    }
  }
  return -1;
}
```

**Bất biến:** nếu x có trong mảng thì nó nằm trong `a[lo..hi]`. Mỗi vòng thu hẹp khoảng ít nhất 1 (vì bỏ luôn `mid`), nên vòng lặp chắc chắn dừng.

Tìm **350**:

| Vòng | lo | hi | mid | a[mid] | Quyết định |
|---|---|---|---|---|---|
| 1 | 0 | 8 | 4 | 500 | 500 > 350 → hi = 3 |
| 2 | 0 | 3 | 1 | 200 | 200 < 350 → lo = 2 |
| 3 | 2 | 3 | 2 | 200 | 200 < 350 → lo = 3 |
| 4 | 3 | 3 | 3 | 350 | **tìm thấy, trả 3** |

Tìm **600** (không có):

| Vòng | lo | hi | mid | a[mid] | Quyết định |
|---|---|---|---|---|---|
| 1 | 0 | 8 | 4 | 500 | < 600 → lo = 5 |
| 2 | 5 | 8 | 6 | 500 | < 600 → lo = 7 |
| 3 | 7 | 8 | 7 | 800 | > 600 → hi = 6 |
| | 7 | 6 | | | lo > hi → dừng, trả −1 |

Để ý: khi dừng, `lo = 7` chính là **vị trí mà 600 sẽ được chèn vào** để mảng vẫn sắp. Thông tin này quý, mục 10.3 khai thác nó.

### 10.3. Biến thể quan trọng nhất: lower bound

Câu hỏi thực tế hiếm khi là "có x không", mà thường là:

- "Sự kiện **đầu tiên** diễn ra từ ngày X trở đi?"
- "Có **bao nhiêu** vé giá 500?" (mảng có ba số 500, bản cổ điển trả về một vị trí bất kỳ trong ba)

Cả hai quy về: **tìm vị trí đầu tiên có `a[i] >= x`**, gọi là **lower bound**.

Cách nghĩ giúp không bao giờ sai: tưởng tượng mỗi ô có nhãn **F** (sai: `a[i] < x`) hoặc **T** (đúng: `a[i] >= x`). Vì mảng đã sắp, nhãn luôn có dạng `F F F ... F T T ... T`. Ta tìm **chữ T đầu tiên**.

```
x = 500:   a = [150, 200, 200, 350, 500, 500, 500, 800, 1200]
         nhãn:   F    F    F    F    T    T    T    T     T
                                     ↑ T đầu tiên: chỉ số 4
```

```java
/** Vị trí đầu tiên có a[i] >= x. Trả a.length nếu không có phần tử nào như vậy. */
static int lowerBound(int[] a, int x) {
  int lo = 0;
  int hi = a.length;              // [lo, hi) là khoảng NỬA MỞ; hi = a.length nghĩa là "có thể không có T nào"
  while (lo < hi) {               // khoảng còn ít nhất 1 phần tử chưa biết nhãn
    int mid = lo + (hi - lo) / 2;
    if (a[mid] < x) {
      lo = mid + 1;               // mid là F → T đầu tiên nằm sau mid
    } else {
      hi = mid;                   // mid là T → T đầu tiên là mid hoặc trước nó; KHÔNG bỏ mid
    }
  }
  return lo;                      // lo == hi: ranh giới F|T
}
```

**Bất biến:** mọi ô trước `lo` là F, mọi ô từ `hi` trở đi là T. Khi `lo == hi`, đó chính là ranh giới.

Mô phỏng `lowerBound(p, 500)`:

| Vòng | lo | hi | mid | a[mid] | Nhãn | Quyết định |
|---|---|---|---|---|---|---|
| 1 | 0 | 9 | 4 | 500 | T | hi = 4 |
| 2 | 0 | 4 | 2 | 200 | F | lo = 3 |
| 3 | 3 | 4 | 3 | 350 | F | lo = 4 |
| | 4 | 4 | | | | dừng, trả **4** |

Mô phỏng `lowerBound(p, 600)`:

| Vòng | lo | hi | mid | a[mid] | Nhãn | Quyết định |
|---|---|---|---|---|---|---|
| 1 | 0 | 9 | 4 | 500 | F | lo = 5 |
| 2 | 5 | 9 | 7 | 800 | T | hi = 7 |
| 3 | 5 | 7 | 6 | 500 | F | lo = 7 |
| | 7 | 7 | | | | dừng, trả **7** (vé 800) |

Biên: `lowerBound(p, 100)` = 0 (mọi ô là T), `lowerBound(p, 2000)` = 9 = `a.length` (không có T nào).

**Upper bound** = vị trí đầu tiên có `a[i] > x`. Chỉ đổi `<` thành `<=` ở dòng so sánh. `upperBound(p, 500)` = 7.

Từ hai hàm này:

- **Số lần x xuất hiện** = `upperBound(x) − lowerBound(x)`. Với 500: 7 − 4 = **3**. Với 200: 3 − 1 = 2.
- **Số phần tử trong khoảng [lo, hi]** = `upperBound(hi) − lowerBound(lo)`. Số vé giá từ 300 tới 800: `upperBound(800) − lowerBound(300)` = 8 − 3 = **5**.
- **"Sự kiện từ ngày X trở đi"** = mọi phần tử từ `lowerBound(X)` tới cuối.

### 10.4. Ba lỗi kinh điển

**Lỗi 1: tràn số ở `(lo + hi) / 2`.**

```java
int lo = 1_500_000_000, hi = 2_000_000_000;
(lo + hi) / 2         // = -397.483.648   ← tổng vượt Integer.MAX_VALUE, tràn thành số âm
lo + (hi - lo) / 2    // = 1.750.000.000  ← đúng
(lo + hi) >>> 1       // = 1.750.000.000  ← đúng: dịch phải không dấu, JDK viết kiểu này
```

Không phải chuyện lý thuyết: lỗi này nằm trong `java.util.Arrays.binarySearch` của JDK nhiều năm, tới năm 2006 Joshua Bloch mới công bố trong bài "Nearly All Binary Searches and Mergesorts are Broken". Nó chỉ lộ ra khi mảng có trên khoảng 1 tỷ phần tử.

**Lỗi 2: lẫn khoảng đóng và khoảng nửa mở.** Hai bản ở trên dùng hai quy ước khác nhau, và mỗi quy ước đi kèm một bộ điều kiện:

| | Khoảng đóng `[lo, hi]` | Khoảng nửa mở `[lo, hi)` |
|---|---|---|
| Khởi tạo `hi` | `a.length - 1` | `a.length` |
| Điều kiện lặp | `lo <= hi` | `lo < hi` |
| Thu hẹp bên phải | `hi = mid - 1` | `hi = mid` |

Trộn một nửa của cột này với một nửa của cột kia là lỗi off-by-one (lệch một). Ví dụ `lo < hi` với `hi = a.length - 1` sẽ **không bao giờ xét phần tử cuối**. Chọn **một** quy ước và dùng nhất quán. Bài này khuyên dùng nửa mở cho mọi biến thể "tìm ranh giới".

**Lỗi 3: vòng lặp vô hạn khi viết `lo = mid`.** Thử tìm "vị trí **cuối cùng** có `a[i] <= x`" mà viết:

```java
while (lo < hi) {
  int mid = (lo + hi) / 2;    // làm tròn XUỐNG
  if (a[mid] <= x) lo = mid;  // ← nguy hiểm
  else hi = mid - 1;
}
```

Với `a = [1, 2]`, `x = 2`: `lo = 0, hi = 1, mid = 0`, `a[0] <= 2` nên `lo = 0`. Không có gì thay đổi, lặp mãi (mình chạy thử với giới hạn 10 vòng: sau 10 vòng vẫn `lo = 0, hi = 1`). Khi khoảng còn 2 phần tử, `mid` làm tròn xuống luôn bằng `lo`, nên `lo = mid` không tiến được. Sửa: làm tròn **lên**, `mid = lo + (hi - lo + 1) / 2`. Cách tốt hơn: đừng viết biến thể này, hãy dùng `upperBound(x) - 1`.

**Cách tự kiểm tra mọi bản tìm nhị phân:** chạy tay với mảng **0, 1 và 2 phần tử**, và với x nhỏ hơn mọi phần tử, lớn hơn mọi phần tử, bằng phần tử đầu, bằng phần tử cuối. Gần như mọi lỗi biên lộ ra ở đây.

### 10.5. Trong thư viện Java

```java
int[] a = {1, 3, 3, 3, 5, 7};
Arrays.binarySearch(a, 3);   // 2   ← MỘT trong các vị trí có 3, KHÔNG chắc là vị trí đầu
Arrays.binarySearch(a, 4);   // -5  ← không có: trả -(điểm chèn) - 1 = -(4) - 1
Arrays.binarySearch(a, 0);   // -1  ← điểm chèn 0
Arrays.binarySearch(a, 9);   // -7  ← điểm chèn 6 = a.length
```

Javadoc nói rõ: mảng có nhiều phần tử bằng x thì "there is no guarantee which one will be found"; và mảng chưa sắp thì kết quả "undefined" (không báo lỗi, chỉ trả sai). Khi không tìm thấy, điểm chèn lấy lại bằng `-(result) - 1`. Bản cho danh sách là `Collections.binarySearch(list, key, comparator)`.

Muốn lower bound thật sự thì tự viết (như trên), hoặc dùng cấu trúc đã sắp sẵn: `TreeMap.ceilingKey(x)` (khóa nhỏ nhất ≥ x), `TreeMap.tailMap(x)` (mọi khóa ≥ x), cùng O(log n).

✅ **Tự kiểm tra 10:** `lowerBound` trên mảng rỗng trả gì? Có lỗi `ArrayIndexOutOfBounds` không?

<details><summary>Đáp án</summary>

Trả 0. `lo = 0, hi = 0`, điều kiện `lo < hi` sai ngay từ đầu, không bao giờ đọc `a[mid]`. Đó là một lợi thế của khoảng nửa mở: mảng rỗng không cần xử lý riêng.

</details>

---

## 11. Tìm nhị phân trên câu trả lời

Tìm nhị phân không chỉ dùng cho mảng. Điều kiện thật sự là: có một câu hỏi "có/không" mà câu trả lời **đơn điệu**, tức có dạng `F F F ... T T T` khi giá trị tăng dần. Khi đó, tìm chữ T đầu tiên bằng đúng khuôn lower bound.

### 11.1. Ví dụ: sức chứa tối thiểu mỗi đợt mở cổng

Tối Rock Night, 7 nhóm khách đến theo thứ tự, số người lần lượt `[4, 2, 7, 3, 5, 1, 6]`. Ban tổ chức mở cổng theo **đợt**; mỗi đợt cho vào tối đa C người, nhóm **không được tách**, và phải đúng thứ tự đến. Muốn xong trong **3 đợt**, C nhỏ nhất là bao nhiêu?

**Câu hỏi có/không:** "Với sức chứa C, có xong trong 3 đợt không?" Kiểm tra bằng cách xếp tham lam: nhồi nhóm vào đợt hiện tại tới khi không vừa thì mở đợt mới. O(n).

**Đơn điệu?** Có: nếu C xong được trong 3 đợt thì C + 1 cũng xong. Nhãn có dạng `F F ... F T T ...`.

**Khoảng tìm:** C nhỏ nhất có nghĩa là 7 (nhóm lớn nhất, không tách được); C = 28 (tổng) chắc chắn xong trong 1 đợt.

| Vòng | lo | hi | mid | Xong trong 3 đợt? | Quyết định |
|---|---|---|---|---|---|
| 1 | 7 | 28 | 17 | Có | hi = 17 |
| 2 | 7 | 17 | 12 | Có: [4,2] [7,3] [5,1,6] | hi = 12 |
| 3 | 7 | 12 | 9 | Không | lo = 10 |
| 4 | 10 | 12 | 11 | Không: [4,2] [7,3] [5,1] [6] là 4 đợt | lo = 12 |
| | 12 | 12 | | | Trả **12** |

4 lần kiểm tra thay vì thử lần lượt C = 7, 8, 9, ... Chi phí: O(n · log(tổng)).

### 11.2. Ví dụ ngoài đời: `git bisect`

Bạn biết commit cũ chạy đúng, commit mới bị lỗi, giữa chúng có 1.024 commit. "Commit này đã có lỗi chưa?" là câu hỏi đơn điệu (giả định lỗi xuất hiện từ một commit và không tự biến mất). `git bisect` tìm nhị phân trên lịch sử commit: tối đa **10 lần** build và test thay vì 1.024 lần ([G1.02](../gd1-cong-cu/02-git-nang-cao.md)).

---

## 12. Luyện tập

Viết vào file nháp **ngoài repo** (ví dụ `SortPractice.java`), chạy bằng `java SortPractice.java`. Kẹt quá 20 phút thì mở gợi ý; đã mở lời giải thì xóa code, đợi 10 phút, viết lại.

Dùng record sau cho các bài về sự kiện (ở TicketHub thật, `Event` có `Instant startsAt`; ở đây dùng `LocalDate` cho dễ đọc):

```java
record EventRow(String name, LocalDate date) {}
```

### Bài 1: chạy tay

(a) Insertion sort trên `[4, 1, 3, 9, 7]`: ghi mảng sau mỗi vòng `i` và số lần dịch. Đếm số nghịch thế để đối chiếu.

(b) Phân hoạch Lomuto trên `[3, 8, 2, 5, 1, 4, 7, 6]` (chốt là 6): ghi mảng sau mỗi bước `j` và vị trí cuối cùng của chốt.

<details><summary>Đáp án Bài 1</summary>

(a)
```
i=1, key=1: [1, 4, 3, 9, 7]   (1 lần dịch)
i=2, key=3: [1, 3, 4, 9, 7]   (1)
i=3, key=9: [1, 3, 4, 9, 7]   (0)
i=4, key=7: [1, 3, 4, 7, 9]   (1)
```
Tổng 3 lần dịch = 3 nghịch thế: (4,1), (4,3), (9,7).

(b)
```
j=0: 3 ≤ 6 → i=0, đổi a[0]↔a[0]   [3, 8, 2, 5, 1, 4, 7, 6]
j=1: 8 > 6 → bỏ qua               [3, 8, 2, 5, 1, 4, 7, 6]
j=2: 2 ≤ 6 → i=1, đổi a[1]↔a[2]   [3, 2, 8, 5, 1, 4, 7, 6]
j=3: 5 ≤ 6 → i=2, đổi a[2]↔a[3]   [3, 2, 5, 8, 1, 4, 7, 6]
j=4: 1 ≤ 6 → i=3, đổi a[3]↔a[4]   [3, 2, 5, 1, 8, 4, 7, 6]
j=5: 4 ≤ 6 → i=4, đổi a[4]↔a[5]   [3, 2, 5, 1, 4, 8, 7, 6]
j=6: 7 > 6 → bỏ qua               [3, 2, 5, 1, 4, 8, 7, 6]
đặt chốt: đổi a[5]↔a[7]           [3, 2, 5, 1, 4, 6, 7, 8]
```
Chốt 6 nằm ở vị trí 5. Để ý số 8 bị đẩy dần sang phải qua nhiều lần đổi.

</details>

### Bài 2: merge sort tổng quát, ổn định

Viết `static <T> void mergeSort(List<T> list, Comparator<? super T> cmp)`. Kiểm tra:

- `[38, 27, 43, 3, 9, 82, 10]` → `[3, 9, 10, 27, 38, 43, 82]`.
- Danh sách `Blues Night 08/03, Choir Live 08/03, Jazz Day 01/03`, sắp theo ngày → `Jazz Day, Blues Night, Choir Live` (Blues vẫn trước Choir).
- Danh sách rỗng, một phần tử: không lỗi.
- Kiểm tra ngẫu nhiên: 1.000 lần, mỗi lần sinh 50 `EventRow` với ngày ngẫu nhiên trong 5 ngày; kết quả phải **giống hệt** `List.sort` (vì cả hai đều ổn định).

### Bài 3: lower bound, upper bound, đếm trong khoảng

Viết `lowerBound`, `upperBound` (bản `int[]`) và `countInRange(int[] a, int from, int to)` (số phần tử trong `[from, to]`). Với `p = [150, 200, 200, 350, 500, 500, 500, 800, 1200]`:

| Lời gọi | Mong đợi |
|---|---|
| `lowerBound(p, 500)`, `upperBound(p, 500)` | 4, 7 |
| `lowerBound(p, 600)` | 7 |
| `lowerBound(p, 100)`, `lowerBound(p, 2000)` | 0, 9 |
| `countInRange(p, 300, 800)` | 5 |
| `countInRange(p, 200, 200)` | 2 |
| `lowerBound(new int[0], 5)` | 0 |

Sau đó viết bản cho sự kiện: `List<EventRow> from(List<EventRow> sortedByDate, LocalDate day)` trả mọi sự kiện có ngày ≥ `day`.

### Bài 4: comparator

Với dữ liệu ở mục 9.3, viết comparator "ngày **giảm dần**, cùng ngày thì tên **tăng dần** theo thứ tự tiếng Việt". Thêm `Đêm nhạc Trịnh 08/03` vào danh sách. Mong đợi:

```
Romance Show 02/04, Đêm nhạc Trịnh 08/03, Jazz Day 08/03, Swing Party 08/03, Opera Gala 01/03, Rock Night 01/03
```

Rồi thử bỏ `Collator` (dùng `thenComparing(EventRow::name)`): `Đêm nhạc Trịnh` nhảy xuống đâu trong nhóm 08/03?

<details><summary>Đáp án Bài 4</summary>

```java
Collator vi = Collator.getInstance(Locale.forLanguageTag("vi-VN"));
events.sort(Comparator.comparing(EventRow::date, Comparator.reverseOrder())
    .thenComparing(EventRow::name, vi));
```

Bỏ `Collator` thì `Đêm nhạc Trịnh` xuống **cuối** nhóm 08/03 (sau `Swing Party`), vì mã của `Đ` lớn hơn mọi chữ cái không dấu.

</details>

### Bài 5: tìm nhị phân trên câu trả lời

Viết `int minCapacity(int[] groups, int rounds)` theo mục 11.1. Mong đợi với `[4, 2, 7, 3, 5, 1, 6]`:

| rounds | 1 | 2 | 3 | 4 | 7 |
|---|---|---|---|---|---|
| C nhỏ nhất | 28 | 15 | 12 | 8 | 7 |

Kiểm tra chéo: viết thêm bản "thử lần lượt C = max, max + 1, ..." và so kết quả.

### Bài 6: giả lập `git bisect`

Viết `int firstBad(int n, IntPredicate isBad)`: các commit đánh số `0..n-1`, `isBad` đơn điệu, trả commit lỗi đầu tiên (hoặc n nếu không có). Đếm số lần gọi `isBad`. Với n = 1.024 và commit lỗi đầu tiên là 700, số lần gọi phải ≤ 10.

<details><summary>💡 Gợi ý</summary>

- Bài 2: chép list ra mảng `Object[]` hoặc hai `ArrayList` con để trộn. Điều kiện ổn định nằm ở **một ký tự**: `cmp.compare(left, right) <= 0` thì lấy bên trái.
- Bài 3: `upperBound` giống `lowerBound`, chỉ đổi `<` thành `<=`. `countInRange` = `upperBound(to) − lowerBound(from)`.
- Bài 3 bản sự kiện: so sánh `date().isBefore(day)` đóng vai `a[mid] < x`.
- Bài 4: `Comparator.comparing(EventRow::date, Comparator.reverseOrder()).thenComparing(EventRow::name, collator)`.
- Bài 5: `lo` = nhóm lớn nhất, `hi` = tổng; khuôn lower bound với điều kiện "xong trong `rounds` đợt".
- Bài 6: chính là lower bound trên khoảng `[0, n)` với nhãn T là "bad".

</details>

<details><summary>🔑 Lời giải Bài 2, 3, 5, 6</summary>

```java
static <T> void mergeSort(List<T> list, Comparator<? super T> cmp) {
  if (list.size() <= 1) {
    return;
  }
  int mid = list.size() / 2;
  List<T> left = new ArrayList<>(list.subList(0, mid));
  List<T> right = new ArrayList<>(list.subList(mid, list.size()));
  mergeSort(left, cmp);
  mergeSort(right, cmp);
  int i = 0;
  int j = 0;
  int k = 0;
  while (i < left.size() && j < right.size()) {
    if (cmp.compare(left.get(i), right.get(j)) <= 0) { // <= : ổn định
      list.set(k++, left.get(i++));
    } else {
      list.set(k++, right.get(j++));
    }
  }
  while (i < left.size()) {
    list.set(k++, left.get(i++));
  }
  while (j < right.size()) {
    list.set(k++, right.get(j++));
  }
}

static int upperBound(int[] a, int x) {
  int lo = 0;
  int hi = a.length;
  while (lo < hi) {
    int mid = lo + (hi - lo) / 2;
    if (a[mid] <= x) {
      lo = mid + 1;
    } else {
      hi = mid;
    }
  }
  return lo;
}

static int countInRange(int[] a, int from, int to) {
  return upperBound(a, to) - lowerBound(a, from);
}

static List<EventRow> from(List<EventRow> sortedByDate, LocalDate day) {
  int lo = 0;
  int hi = sortedByDate.size();
  while (lo < hi) {
    int mid = lo + (hi - lo) / 2;
    if (sortedByDate.get(mid).date().isBefore(day)) {
      lo = mid + 1;
    } else {
      hi = mid;
    }
  }
  return sortedByDate.subList(lo, sortedByDate.size());
}

static int minCapacity(int[] groups, int rounds) {
  int lo = Arrays.stream(groups).max().orElse(0);
  int hi = Arrays.stream(groups).sum();
  while (lo < hi) {
    int mid = lo + (hi - lo) / 2;
    if (fits(groups, mid, rounds)) {
      hi = mid;
    } else {
      lo = mid + 1;
    }
  }
  return lo;
}

/** Xếp tham lam: nhồi nhóm vào đợt hiện tại, không vừa thì mở đợt mới. */
static boolean fits(int[] groups, int capacity, int rounds) {
  int used = 1;
  int load = 0;
  for (int g : groups) {
    if (g > capacity) {
      return false;
    }
    if (load + g > capacity) {
      used++;
      load = 0;
    }
    load += g;
  }
  return used <= rounds;
}

static int firstBad(int n, IntPredicate isBad) {
  int lo = 0;
  int hi = n;
  while (lo < hi) {
    int mid = lo + (hi - lo) / 2;
    if (isBad.test(mid)) {
      hi = mid;
    } else {
      lo = mid + 1;
    }
  }
  return lo;
}
```

`from` trả về `subList`, là một **view** trên danh sách gốc (không chép). Nếu danh sách gốc bị sửa sau đó, view sẽ hỏng; muốn an toàn thì bọc `List.copyOf(...)`.

</details>

### Tự hỏi lại sau khi làm xong

1. Vì sao `Arrays.sort(int[])` không cần ổn định, còn `Arrays.sort(Object[])` thì cần?
2. Nếu danh sách sự kiện đã sắp theo ngày, và mỗi ngày bạn thêm 5 sự kiện mới vào cuối rồi gọi `list.sort(...)`, TimSort tốn khoảng bao nhiêu?
3. Trong `minCapacity`, nếu đặt `lo = 0` thay vì nhóm lớn nhất thì sao?

<details><summary>Đáp án</summary>

1. Hai số `int` bằng nhau không phân biệt được, nên "giữ thứ tự của các phần tử bằng nhau" không có ý nghĩa gì. Hai object bằng nhau theo comparator vẫn có thể khác nhau ở các trường khác (hai sự kiện cùng ngày, khác tên), nên thứ tự của chúng có ý nghĩa.
2. Gần O(n). TimSort phát hiện phần đầu là một "run" dài đã sắp, chỉ sắp 5 phần tử cuối rồi trộn: Javadoc nói dữ liệu gần như đã sắp cần "approximately n comparisons".
3. Vẫn đúng nhờ `fits` trả `false` khi có nhóm lớn hơn sức chứa, chỉ tốn thêm vài vòng. Đặt `lo` = nhóm lớn nhất là thu hẹp khoảng tìm bằng hiểu biết về bài toán.

</details>

---

## 13. Áp dụng vào TicketHub: SEAT-06 (phần sắp xếp)

SEAT-06 có hai nửa: **trie** để tìm theo tiền tố ([G0.10](10-trie.md)) và **sắp kết quả theo ngày diễn ra** (bài này). Phần dưới chỉ bàn nửa thứ hai.

### 13.1. Quyết định 1: sắp ở đâu, lúc nào?

Trie trả về k sự kiện khớp tiền tố, k thường nhỏ hơn nhiều so với tổng số sự kiện n. Ba phương án:

| Phương án | Chi phí mỗi lần tìm | Nhược điểm |
|---|---|---|
| **A. Sắp k kết quả sau khi trie trả về** | O(k log k) | Sắp lại mỗi lần tìm |
| B. Mỗi nút trie giữ sẵn danh sách đã sắp theo ngày | Vẫn phải trộn danh sách của nhiều nút con (k-way merge bằng heap, G0.09 Q4) | Thêm sự kiện phải chèn đúng chỗ ở nhiều nút; code phức tạp |
| C. Bỏ trie, giữ mọi sự kiện trong `TreeMap` theo ngày, lọc theo tiền tố | O(n) | Mất hẳn lợi ích của trie |

Chọn **A**. Với k vài chục kết quả, sắp tốn vài trăm phép so sánh. Đặt việc sắp ở **use case** tầng `application` (ví dụ `SearchEvents`): trie lo "tìm", use case lo "trình bày theo thứ tự nào". Domain không cần biết người dùng muốn thứ tự gì.

### 13.2. Quyết định 2: comparator

```java
private static final Collator VI = Collator.getInstance(Locale.forLanguageTag("vi-VN"));

static final Comparator<Event> BY_START_THEN_NAME =
    Comparator.comparing(Event::startsAt)                // tiêu chí chính: ngày diễn ra (Instant)
        .thenComparing(Event::name, VI)                  // cùng giờ: theo tên, đúng thứ tự tiếng Việt
        .thenComparing(e -> e.id().value());             // cùng tên: theo id → thứ tự luôn xác định
```

- Tiêu chí cuối theo `id` làm thứ tự **toàn phần**: không còn hai sự kiện "bằng nhau", nên kết quả không phụ thuộc thứ tự trie trả về hay tính ổn định của thuật toán. Test dễ viết.
- Theo class diagram, `Event` có `Instant startsAt`. `Instant` cài `Comparable`, nên `comparing(Event::startsAt)` dùng được ngay. Cẩn thận: so `Instant` là so **thời điểm tuyệt đối**; hai sự kiện "cùng ngày" theo giờ Việt Nam có thể khác ngày theo UTC. Ở đây ta sắp theo thời điểm nên không sao, nhưng nếu muốn **nhóm theo ngày** thì phải đổi sang `LocalDate` với đúng múi giờ.
- Tên sự kiện theo [glossary](../../glossary.md) là "event" (không dùng "show", "concert").

### 13.3. Quyết định 3: kết quả trả về

Trả `List<Event>` **bất biến** (`List.copyOf` sau khi sắp, hoặc `stream().sorted(...).toList()`), để tầng `cli` không lỡ sửa danh sách. Danh sách rỗng khi không có kết quả, không trả `null`.

### 13.4. Test case cần viết

| # | Given | When | Then |
|---|---|---|---|
| 1 | "Rock Night" 01/03, "Romance Show" 02/04, "Rock Fest" 15/02 | `search("ro")` | Rock Fest, Rock Night, Romance Show (theo ngày, **không** theo tên hay thứ tự thêm vào) |
| 2 | Hai sự kiện cùng `startsAt`, tên "Rock B" và "Rock A" | `search("rock")` | Rock A trước Rock B |
| 3 | Hai sự kiện cùng `startsAt`, cùng tên | `search(...)` | Thứ tự theo id, chạy 100 lần vẫn y nguyên |
| 4 | Sự kiện tên "Đêm Rock" và "Dạ Rock", cùng giờ | `search("d")` (sau khi bỏ dấu) | Dạ Rock trước Đêm Rock (Collator) |
| 5 | Không sự kiện nào khớp | `search("zz")` | Danh sách rỗng, không ném lỗi |
| 6 | Kết quả trả về | Gọi `add` trên danh sách | `UnsupportedOperationException` (bất biến) |

### 13.5. Ghi chú cho PR

```markdown
### Sắp xếp kết quả
- Trie trả k sự kiện khớp tiền tố; use case `SearchEvents` sắp k kết quả: O(k log k)
  (List.sort, TimSort, ổn định). Tổng chi phí tìm kiếm: O(P + K + k log k), P = độ dài tiền tố.
- Thứ tự: startsAt tăng dần → tên (Collator vi-VN) → id. Thứ tự toàn phần nên kết quả xác định.
- Đã cân nhắc: giữ danh sách đã sắp trong từng nút trie (phức tạp khi thêm sự kiện, vẫn phải trộn),
  TreeMap theo ngày (mất lợi ích của trie).
```

### 13.6. Chỗ khác trong TicketHub dùng bài này

- **`SeatCode`** đã có thứ tự tự nhiên đúng (hàng rồi số), nên `seat hold ... A10 A2` có thể in lại danh sách ghế đã sắp bằng `sorted()` mà không cần comparator riêng.
- **Lọc theo khoảng ngày** (`event list --from ... --to ...`) khi có: nếu đã giữ một danh sách sắp theo `startsAt`, dùng lower bound / upper bound (Bài 3) để lấy đoạn trong O(log n + số kết quả). Hoặc dùng `TreeMap<Instant, ...>.subMap(from, true, to, true)`.

---

## 14. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Tự viết sort O(n²) cho code thật | Chậm gấp hàng trăm lần ở n = 10.000 (mục 1.2), dễ sai | `List.sort` / `Arrays.sort` |
| Comparator bằng phép trừ `a - b` | Tràn số với giá trị lớn, thứ tự sai âm thầm | `Integer.compare`, `comparingInt` |
| Comparator không bao giờ trả 0, hoặc không bắc cầu | TimSort ném "Comparison method violates its general contract!", thường chỉ với dữ liệu lớn | Viết theo hợp đồng ở 9.2; dùng `Comparator.comparing` |
| `comparing(a).thenComparing(b).reversed()` khi chỉ muốn đảo `a` | `reversed()` đảo cả chuỗi | `comparing(a, reverseOrder()).thenComparing(b)` |
| Sắp tên tiếng Việt bằng `String.compareTo` | Á, Đ... bị đẩy ra sau Z | `Collator.getInstance(Locale.forLanguageTag("vi-VN"))` |
| Dựa vào thứ tự của các phần tử "bằng nhau" khi thuật toán không ổn định | Thứ tự đổi tùy dữ liệu vào | Dùng sort ổn định, hoặc thêm tiêu chí phụ tới khi thứ tự là toàn phần |
| Dùng comparator "chưa toàn phần" cho `TreeSet`/`TreeMap` | Phần tử "bằng nhau" bị nuốt mất | Thêm `thenComparing(id)` |
| `(lo + hi) / 2` | Tràn số khi chỉ số lớn | `lo + (hi - lo) / 2` hoặc `(lo + hi) >>> 1` |
| Trộn quy ước khoảng đóng và nửa mở | Lệch một: bỏ sót phần tử cuối, hoặc đọc ra ngoài mảng | Chọn một quy ước (bảng 10.4), dùng nhất quán |
| `lo = mid` với `mid` làm tròn xuống | Vòng lặp vô hạn khi khoảng còn 2 phần tử | Làm tròn lên, hoặc dùng khuôn lower bound |
| Tìm nhị phân trên dữ liệu chưa sắp | Kết quả sai, không báo lỗi | Sắp trước, hoặc giữ cấu trúc luôn sắp (`TreeMap`) |
| Dùng `Arrays.binarySearch` để tìm vị trí **đầu tiên** | Với phần tử lặp, nó trả một vị trí bất kỳ | Tự viết lower bound |

---

## 15. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> So sánh merge sort và quick sort. Khi nào chọn cái nào?</summary>

Merge sort: luôn O(n log n), ổn định, nhưng tốn O(n) bộ nhớ phụ; hợp với object (cần ổn định), danh sách liên kết, dữ liệu không vừa RAM (external sort). Quick sort: trung bình O(n log n), xấu nhất O(n²) nếu chọn chốt kém, không ổn định, nhưng tại chỗ và thường nhanh hơn trên mảng số nhờ thân thiện cache. Java dùng đúng logic này: quicksort (dual-pivot, có lùi về heap sort) cho kiểu nguyên thủy, TimSort cho object.

</details>

<details>
<summary><b>Q2.</b> Sắp xếp ổn định là gì? Cho ví dụ cần nó.</summary>

Các phần tử bằng nhau theo tiêu chí sắp giữ nguyên thứ tự ban đầu. Ví dụ: danh sách sự kiện đang theo tên, sắp lại theo ngày; sắp ổn định giữ các sự kiện cùng ngày theo tên. Đây là nền tảng của việc "bấm nhiều cột" trên bảng dữ liệu. Insertion, merge, TimSort, counting sort ổn định; quick, heap, selection sort không.

</details>

<details>
<summary><b>Q3.</b> Vì sao không có thuật toán sắp xếp bằng so sánh nào nhanh hơn O(n log n)?</summary>

n phần tử có n! hoán vị; mỗi phép so sánh chia không gian khả năng làm tối đa hai. Cần ít nhất log₂(n!) phép so sánh để phân biệt mọi hoán vị, và log₂(n!) ≈ n log₂ n. Counting sort và radix sort vượt được giới hạn này vì không so sánh mà dùng giá trị làm chỉ số, đổi lại chỉ áp dụng cho khóa số nguyên trong miền nhỏ (hoặc chia được thành chữ số).

</details>

<details>
<summary><b>Q4.</b> Tìm vị trí đầu tiên và cuối cùng của x trong mảng đã sắp (LeetCode 34).</summary>

Đầu tiên = `lowerBound(x)`; nếu bằng `a.length` hoặc `a[i] != x` thì không có. Cuối cùng = `upperBound(x) − 1`. Hai lần tìm nhị phân, O(log n). Cần nhắc tới quy ước khoảng nửa mở và cách tránh tràn số khi tính `mid`.

</details>

<details>
<summary><b>Q5.</b> "Tìm nhị phân trên câu trả lời" là gì? Cho ví dụ.</summary>

Khi đề hỏi "giá trị nhỏ nhất (hoặc lớn nhất) sao cho điều kiện P đúng", và P đơn điệu theo giá trị đó, ta tìm nhị phân trên miền giá trị, mỗi bước kiểm tra P. Ví dụ: sức chứa tối thiểu để xong trong D đợt (LeetCode 1011), tốc độ ăn chuối tối thiểu (LeetCode 875), `git bisect`. Chi phí O(log(miền) × chi phí kiểm tra P).

</details>

<details>
<summary><b>Q6.</b> `Arrays.sort(int[])` và `Collections.sort(list)` khác nhau ở đâu?</summary>

`Arrays.sort(int[])` dùng Dual-Pivot Quicksort (từ JDK 14 có lùi về heap sort khi đệ quy quá sâu, nên O(n log n) với mọi dữ liệu), không ổn định nhưng với số nguyên không cần. `Collections.sort(list)` gọi `list.sort(null)`; với `ArrayList` nó sắp thẳng mảng bên trong bằng TimSort, ổn định, thích nghi với dữ liệu gần sắp. Comparator sai hợp đồng có thể làm TimSort ném `IllegalArgumentException`.

</details>

---

## 16. Ôn tập

### 16.1. Tóm tắt

- Insertion sort: chèn từng phần tử; chi phí bằng số nghịch thế; O(n) với dữ liệu gần sắp, O(n²) xấu nhất. Thư viện dùng nó cho đoạn nhỏ.
- Merge sort: chia đôi, trộn bằng hai con trỏ; luôn O(n log n), ổn định nhờ `<=`, tốn O(n) bộ nhớ.
- Quick sort: phân hoạch quanh chốt; trung bình O(n log n), xấu nhất O(n²) (chốt kém, dữ liệu đã sắp); tại chỗ, không ổn định.
- Sắp bằng so sánh không nhanh hơn Ω(n log n).
- Java: số nguyên dùng Dual-Pivot Quicksort (lùi về heap sort khi cần); object và `List.sort` dùng TimSort, **ổn định**.
- Comparator: theo hợp đồng (đối xứng dấu, bắc cầu), không dùng phép trừ, `reversed()` đảo cả chuỗi trước nó, tiếng Việt dùng `Collator`.
- Tìm nhị phân: chọn một quy ước khoảng; lower bound = "T đầu tiên" trong `F...FT...T`; `mid = lo + (hi - lo) / 2`; tìm được cả "trên câu trả lời".

### 16.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Số lần dịch của insertion sort bằng gì? | Số nghịch thế (cặp đứng sai thứ tự) |
| Merge sort ổn định nhờ đâu? | Khi bằng nhau thì lấy bên trái (`<=`) |
| Khi nào quick sort (chốt cuối) thành O(n²)? | Mảng đã sắp, hoặc mọi phần tử bằng nhau |
| `Arrays.sort(int[])` dùng gì? `List.sort` dùng gì? | Dual-Pivot Quicksort; TimSort (ổn định) |
| "Comparison method violates its general contract!" nghĩa là gì? | Comparator sai hợp đồng, TimSort phát hiện ra |
| `comparing(a).thenComparing(b).reversed()` đảo cái gì? | Cả a lẫn b |
| Lower bound là gì? | Vị trí đầu tiên có `a[i] >= x` |
| Đếm số lần x xuất hiện trong mảng đã sắp? | `upperBound(x) − lowerBound(x)` |
| Vì sao không viết `(lo + hi) / 2`? | Tràn số khi lo + hi > `Integer.MAX_VALUE` |
| Điều kiện để tìm nhị phân trên câu trả lời? | Điều kiện có/không đơn điệu theo giá trị |

### 16.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người không học lập trình: **"Vì sao tra một từ trong từ điển giấy nhanh hơn đọc từng trang, và vì sao muốn làm được vậy thì từ điển phải xếp theo ABC?"** Rồi giải thích tiếp: **"Nếu hai sự kiện cùng ngày, vì sao thứ tự của chúng trên màn hình lại có thể thay đổi giữa hai lần tìm, và làm sao để nó không đổi?"**

### 16.4. Luyện thêm (LeetCode)

| Bài | Ý chính | Liên hệ |
|---|---|---|
| 704 Binary Search | Bản cổ điển | Mục 10.2 |
| 35 Search Insert Position | Lower bound | Mục 10.3 |
| 34 Find First and Last Position | Lower + upper bound | Q4 |
| 278 First Bad Version | Tìm T đầu tiên | Bài 6 |
| 912 Sort an Array | Tự cài merge/quick sort | Mục 4, 5 |
| 75 Sort Colors | Phân hoạch ba đường | Tự kiểm tra 5 |
| 1011 Capacity To Ship Packages Within D Days | Tìm trên câu trả lời | Mục 11.1 |
| 875 Koko Eating Bananas | Tìm trên câu trả lời | Q5 |

## Đọc thêm

- *Introduction to Algorithms* (CLRS), bản thứ 3: chương 2 (insertion sort, merge sort, bất biến vòng lặp), chương 7 (quicksort), chương 8 (giới hạn Ω(n log n), counting sort).
- *Algorithms* (Sedgewick & Wayne), chương 2 "Sorting": 2.1 sắp xếp cơ bản, 2.2 mergesort, 2.3 quicksort (có phân hoạch ba đường); mục 3.1 có tìm nhị phân trên bảng ký hiệu đã sắp.
- Javadoc `java.util.Arrays` (phần "Implementation Note" của `sort`), `java.util.List.sort`, `java.util.Comparator`, `java.text.Collator`.
- Joshua Bloch, "Extra, Extra - Read All About It: Nearly All Binary Searches and Mergesorts are Broken" (Google Research Blog, 2006): câu chuyện lỗi tràn số ở mục 10.4.
- Tim Peters, `listsort.txt` trong mã nguồn CPython: mô tả TimSort do chính tác giả viết.
- visualgo.net/en/sorting: xem các thuật toán sắp xếp chạy dạng hoạt hình.
