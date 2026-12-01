# G0.09 — Heap và Priority Queue

> Mức: 🟢 · Đọc trong: 35 phút · Học trước: SEAT-03 · Roadmap: GĐ0 "Heap"

## Vì sao cần?

SEAT-03: khách giữ ghế 10 phút; hết 10 phút mà chưa thanh toán thì ghế phải tự trả lại. Có hàng nghìn lượt giữ. Mỗi lần kiểm tra, ta chỉ cần biết: **"lượt giữ nào hết hạn sớm nhất?"**

- Quét toàn bộ danh sách mỗi lần: O(n).
- Sắp xếp lại mỗi khi thêm: O(n log n).
- **Heap**: lấy phần tử nhỏ nhất O(1), thêm/bớt O(log n).

## 1. Ý tưởng

Hình dung: **phòng cấp cứu**. Bệnh nhân không được khám theo thứ tự đến, mà theo **độ nguy cấp**. Người nặng nhất luôn ở "đỉnh". Có người mới đến thì xếp họ vào đúng chỗ, không cần sắp lại cả phòng.

**Min-heap** là cây nhị phân thỏa:
1. **Luật heap**: cha **≤** mọi con → gốc luôn là phần tử **nhỏ nhất**.
2. **Đầy đủ**: lấp từng tầng từ trái sang phải.

```
         10:00
        /     \
     10:05    10:02
     /   \
  10:09  10:07
```

Lưu ý: heap **không** sắp xếp hoàn toàn. 10:05 nằm trên 10:02 vẫn hợp lệ; chỉ cần cha ≤ con.

## 2. Lưu cây trong mảng

Vì cây đầy đủ, có thể lưu liền trong một mảng, không cần con trỏ:

```
chỉ số:  0      1      2      3      4
giá trị: 10:00  10:05  10:02  10:09  10:07
```

Với nút ở chỉ số `i`: con trái `2i+1`, con phải `2i+2`, cha `(i-1)/2`.

## 3. Hai thao tác chính

**Thêm (offer) – "nổi lên":** đặt phần tử vào cuối mảng, rồi đổi chỗ với cha **khi còn nhỏ hơn cha**. Tối đa chiều cao lần → **O(log n)**.

**Lấy nhỏ nhất (poll) – "chìm xuống":** lấy gốc ra, đưa phần tử cuối lên gốc, rồi đổi chỗ với **con nhỏ hơn** khi còn lớn hơn con → **O(log n)**.

| Thao tác | Big-O |
|---|---|
| `peek()` xem nhỏ nhất | O(1) |
| `offer(x)` | O(log n) |
| `poll()` | O(log n) |
| `remove(x)` bất kỳ | O(n) (phải tìm) |
| Dựng heap từ n phần tử | O(n) |

## 4. `PriorityQueue` trong Java

```java
PriorityQueue<Hold> byExpiry =
    new PriorityQueue<>(Comparator.comparing(Hold::expiresAt));

byExpiry.offer(hold);
Hold soonest = byExpiry.peek();
```

- Mặc định là **min-heap** theo thứ tự tự nhiên hoặc `Comparator`.
- Max-heap: `Comparator.reverseOrder()` hoặc `.reversed()`.
- **Duyệt bằng `for` không ra thứ tự sắp xếp.** Muốn theo thứ tự phải `poll` lần lượt.

## Trong TicketHub: SEAT-03

```java
/** Giải phóng mọi hold đã hết hạn. O(k log n), k = số hold hết hạn. */
public List<Hold> expireHolds(Instant now) {
  List<Hold> expired = new ArrayList<>();
  while (!byExpiry.isEmpty() && !byExpiry.peek().expiresAt().isAfter(now)) {
    Hold h = byExpiry.poll();
    h.seats().forEach(seatMap::release);
    expired.add(h);
  }
  return expired;
}
```

Chỉ đụng tới các hold **đã hết hạn**; dừng ngay khi gặp hold còn hạn (vì mọi hold khác còn muộn hơn).

### Vấn đề: hold đã được xác nhận trước khi hết hạn
Khách thanh toán xong, hold không còn hiệu lực, nhưng vẫn nằm trong heap. `remove` là O(n). Cách phổ biến là **xóa lười (lazy deletion)**: đánh dấu hold là đã xong; khi `poll` ra thì bỏ qua nếu đã đánh dấu.

```java
Hold h = byExpiry.poll();
if (h.isFinished()) continue;   // đã confirm hoặc đã nhả, bỏ qua
```

### Thời gian là tham số
`now` được **truyền vào** (từ một `Clock`), không gọi `Instant.now()` bên trong. Nhờ vậy test có thể "tua nhanh" 10 phút ngay lập tức ([G5.01](../gd5-kiem-thu/01-unit-test.md)).

## Ứng dụng khác

- **Top-K**: 10 sự kiện bán chạy nhất trong 1 triệu sự kiện → min-heap cỡ 10, O(n log k).
- **Dijkstra** tìm đường ngắn nhất ([G0.11](11-graph.md)).
- **Bộ lập lịch** (scheduler) trong hệ điều hành và trong `ScheduledExecutorService`.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Duyệt `PriorityQueue` bằng `for` và nghĩ đã sắp xếp | `poll` lần lượt |
| Sửa trường dùng để so sánh sau khi đã `offer` | Heap không tự sắp lại; xóa rồi thêm lại, hoặc dùng đối tượng bất biến |
| Gọi `remove(obj)` thường xuyên | Lazy deletion |
| Gọi `Instant.now()` trong logic | Inject `Clock` / truyền `now` |

## Tóm tắt

- Heap: gốc luôn nhỏ nhất; thêm/lấy O(log n); xem nhỏ nhất O(1).
- Lưu trong mảng: con `2i+1`, `2i+2`; cha `(i-1)/2`.
- SEAT-03: min-heap theo `expiresAt`, `expireHolds(now)` O(k log n), xóa lười cho hold đã xong.

## Bài tập

1. Thêm lần lượt 5, 3, 8, 1 vào min-heap rỗng. Vẽ mảng sau mỗi bước.
2. Từ heap ở câu 1, `poll()` một lần. Mảng còn lại?
3. Tìm 3 giá vé **cao nhất** trong mảng 1 triệu phần tử, O(n log 3).
4. Vì sao `expireHolds` dừng ngay khi gặp hold còn hạn mà vẫn đúng?

<details>
<summary>Xem đáp án</summary>

1. `[5]` → `[3, 5]` → `[3, 5, 8]` → thêm 1 ở cuối `[3,5,8,1]`, nổi lên: đổi với 5 → `[3,1,8,5]`, đổi với 3 → `[1,3,8,5]`.
2. Lấy 1; đưa 5 lên gốc `[5,3,8]`; chìm: con nhỏ hơn là 3 → `[3,5,8]`.
3. ```java
   PriorityQueue<Long> top = new PriorityQueue<>();   // min-heap cỡ 3
   for (long p : prices) {
     top.offer(p);
     if (top.size() > 3) top.poll();   // bỏ cái nhỏ nhất
   }
   // top chứa 3 giá cao nhất
   ```
4. Gốc heap luôn là hold hết hạn sớm nhất. Nếu gốc còn hạn thì mọi hold khác (hết hạn muộn hơn hoặc bằng) cũng còn hạn.

</details>

## Đọc thêm

- visualgo.net/en/heap
- LeetCode: 215 Kth Largest Element, 23 Merge k Sorted Lists, 347 Top K Frequent Elements
