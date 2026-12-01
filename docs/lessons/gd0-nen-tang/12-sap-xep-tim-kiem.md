# G0.12 — Sắp xếp và tìm kiếm nhị phân

> Mức: 🟢 · Đọc trong: 35 phút · Học trước: SEAT-06 · Roadmap: GĐ0 "Sorting, searching"

## Vì sao cần?

Danh sách sự kiện theo ngày, ghế theo hàng, giá từ thấp đến cao: sắp xếp có mặt khắp nơi. Trong thực tế bạn **gần như không bao giờ tự viết** thuật toán sắp xếp, nhưng phải biết:
- cách **định nghĩa thứ tự** đúng (`Comparator`);
- Big-O của sắp xếp;
- **tìm kiếm nhị phân**, kỹ thuật xuất hiện cả trong phỏng vấn lẫn đời thực (`git bisect`).

## 1. Các thuật toán sắp xếp chính

| Thuật toán | Ý tưởng | Trung bình | Xấu nhất | Ổn định? |
|---|---|---|---|---|
| Bubble / Insertion | Đổi chỗ cặp kề nhau / chèn từng phần tử vào phần đã sắp | O(n²) | O(n²) | Có |
| **Merge sort** | Chia đôi, sắp từng nửa, **trộn** lại | O(n log n) | O(n log n) | Có |
| **Quick sort** | Chọn chốt, chia nhỏ hơn/lớn hơn chốt, sắp từng phần | O(n log n) | O(n²) | Không |
| Heap sort | Dựng heap, lấy dần nhỏ nhất | O(n log n) | O(n log n) | Không |
| Counting sort | Đếm số lần xuất hiện (khi giá trị trong khoảng nhỏ) | O(n + k) | O(n + k) | Có |

**Insertion sort** giống xếp bài trên tay: rút từng lá, chèn vào đúng chỗ. Với dữ liệu **gần như đã sắp** nó rất nhanh.

**Merge sort** giống hai lớp đã xếp hàng theo chiều cao muốn gộp thành một hàng: so hai người đứng đầu, ai thấp hơn bước ra trước.

### Java dùng gì?
- `Arrays.sort(int[])` (kiểu nguyên thủy): Dual-Pivot Quicksort.
- `List.sort`, `Arrays.sort(Object[])`: **TimSort** (lai merge + insertion), **ổn định**, O(n log n).

## 2. Sắp xếp ổn định (stable)

Ổn định = các phần tử **bằng nhau** giữ nguyên thứ tự ban đầu.

Ví dụ: danh sách sự kiện đã sắp theo tên. Sắp tiếp theo **ngày**: với sắp xếp ổn định, các sự kiện cùng ngày vẫn theo thứ tự tên.

## 3. `Comparator`: định nghĩa thứ tự

```java
events.sort(Comparator.comparing(Event::date)
    .thenComparing(Event::name));          // ngày tăng dần, cùng ngày thì theo tên

seats.sort(Comparator.comparing(Seat::code).reversed());   // giảm dần
```

`SeatCode implements Comparable<SeatCode>` để có **thứ tự tự nhiên** (hàng rồi số), nên `sorted()` chạy được ngay.

**Hợp đồng `compareTo`:** trả âm/0/dương; phải **nhất quán** (a < b thì b > a) và **bắc cầu**. Đừng viết `return a.price - b.price` với `int` lớn vì có thể tràn số; dùng `Integer.compare` hoặc `Comparator.comparingInt`.

## 4. Tìm kiếm nhị phân

Điều kiện: dữ liệu **đã sắp xếp**.

Hình dung: trò "đoán số từ 1 đến 100", người kia chỉ nói "cao hơn" hay "thấp hơn". Đoán 50 → 25 hoặc 75 →... tối đa 7 lần. **O(log n)**.

```java
/** Trả vị trí của target, hoặc -1. */
static int binarySearch(int[] a, int target) {
  int lo = 0, hi = a.length - 1;
  while (lo <= hi) {
    int mid = lo + (hi - lo) / 2;       // tránh tràn số của (lo + hi) / 2
    if (a[mid] == target) return mid;
    if (a[mid] < target) lo = mid + 1;
    else hi = mid - 1;
  }
  return -1;
}
```

### Biến thể quan trọng: tìm biên
"Sự kiện **đầu tiên** diễn ra từ ngày X trở đi" = tìm vị trí đầu tiên có `date >= X` (lower bound).

```java
static int lowerBound(List<LocalDate> dates, LocalDate x) {
  int lo = 0, hi = dates.size();          // hi = size: có thể không có phần tử nào thỏa
  while (lo < hi) {
    int mid = lo + (hi - lo) / 2;
    if (dates.get(mid).isBefore(x)) lo = mid + 1;
    else hi = mid;
  }
  return lo;
}
```

### Tìm nhị phân trên "câu trả lời"
Không chỉ dùng cho mảng. Bất cứ khi nào câu hỏi có dạng "**giá trị nhỏ nhất thỏa điều kiện**" và điều kiện là **đơn điệu** (sai sai sai đúng đúng đúng), đều tìm nhị phân được.

Ví dụ đời thực: `git bisect` tìm commit đầu tiên gây lỗi trong 1.000 commit chỉ với ~10 lần test ([G1.02](../gd1-cong-cu/02-git-nang-cao.md)).

## Trong TicketHub

- SEAT-06: kết quả tìm kiếm sắp theo ngày diễn ra → `Comparator.comparing(Event::date)`.
- `SeatCode` có thứ tự tự nhiên → in sơ đồ, test dễ đọc.
- Big-O sắp xếp O(n log n) là chi phí cần ghi vào PR khi bạn sắp kết quả.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| `(lo + hi) / 2` tràn số với mảng rất lớn | `lo + (hi - lo) / 2` |
| Vòng lặp vô hạn do cập nhật `lo = mid` sai | Kiểm tra bằng mảng 1–2 phần tử |
| Tìm nhị phân trên dữ liệu chưa sắp | Kết quả sai mà không báo lỗi |
| `compareTo` bằng phép trừ | `Integer.compare` |
| Tự viết sort cho code thật | Dùng thư viện |

## Tóm tắt

- Sắp xếp tốt là O(n log n); Java dùng TimSort (ổn định) cho object.
- Định nghĩa thứ tự bằng `Comparator.comparing(...).thenComparing(...)`.
- Tìm nhị phân O(log n) trên dữ liệu đã sắp; biến thể "lower bound" và "tìm trên câu trả lời" rất hay dùng.

## Bài tập

1. Sắp danh sách sự kiện: ngày **giảm dần**, cùng ngày thì tên **tăng dần**.
2. Mảng `[1, 3, 3, 3, 5, 7]`: lower bound của 3 là chỉ số nào? Của 4?
3. Vì sao sắp xếp ổn định quan trọng khi sắp nhiều lần theo các tiêu chí khác nhau?
4. Có 1.024 commit, biết commit đầu tốt và commit cuối lỗi. Tối đa cần test bao nhiêu lần để tìm commit gây lỗi?

<details>
<summary>Xem đáp án</summary>

1. ```java
   events.sort(Comparator.comparing(Event::date).reversed()
       .thenComparing(Event::name));
   ```
2. Lower bound của 3: chỉ số **1**. Của 4: chỉ số **4** (phần tử 5).
3. Khi sắp theo tiêu chí phụ trước, rồi theo tiêu chí chính, sắp xếp ổn định giữ nguyên thứ tự tiêu chí phụ trong mỗi nhóm bằng nhau theo tiêu chí chính.
4. log₂(1024) = **10** lần.

</details>

## Đọc thêm

- visualgo.net/en/sorting: xem từng thuật toán chạy
- LeetCode: 704 Binary Search, 34 First and Last Position, 875 Koko Eating Bananas (tìm trên câu trả lời)
