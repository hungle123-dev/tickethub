# G0.07 — Hash map và Hash set

> Mức: 🟢 · Đọc trong: 35 phút · Học trước: SEAT-01, SEAT-07 · Roadmap: GĐ0 "Hash table"

## Vì sao cần?

Hash map là cấu trúc dữ liệu được dùng **nhiều nhất** trong phần mềm thực tế: tra sự kiện theo ID, tra booking theo mã, đếm, chống trùng, cache. Hiểu nó chạy thế nào giúp bạn tránh một loại lỗi rất khó tìm: **"bỏ vào map rồi mà lấy ra không thấy"**.

## 1. Ý tưởng

Hình dung: **tủ gửi đồ siêu thị có 100 ngăn**. Thay vì nhét bừa rồi lục tìm, bạn có một **công thức** biến tên món đồ thành số ngăn:

```
"Rock Night" → hàm băm → 4.817.263 → % 100 → ngăn 63
```

Cất và lấy đều đi thẳng tới ngăn 63: **O(1)**.

- **Hàm băm** (`hashCode()`): biến đối tượng thành một số.
- **Bucket** (ngăn): mảng bên trong; vị trí = `hash % số ngăn`.

## 2. Va chạm (collision)

Hai khóa khác nhau có thể rơi cùng ngăn. Java xử lý bằng cách cho mỗi ngăn chứa **một danh sách** nhỏ (từ Java 8, danh sách dài thì đổi thành cây). Khi tra, Java:
1. tính `hashCode()` → tìm ngăn;
2. trong ngăn, so từng phần tử bằng **`equals()`**.

→ Đây là lý do **`hashCode` và `equals` phải đi đôi**.

## 3. Hợp đồng `equals`/`hashCode`

> Nếu `a.equals(b)` thì **bắt buộc** `a.hashCode() == b.hashCode()`.

Vi phạm → Java tìm sai ngăn → không thấy phần tử dù nó đang nằm trong map.

```java
class BadCode {               // ghi đè equals nhưng QUÊN hashCode
  final String v;
  public boolean equals(Object o) { return o instanceof BadCode b && b.v.equals(v); }
}
Set<BadCode> set = new HashSet<>();
set.add(new BadCode("A1"));
set.contains(new BadCode("A1"));   // false! hashCode khác nhau → khác ngăn
```

✅ `record` tự sinh cả hai cho đúng. Đây là một lý do nữa TicketHub dùng `record` cho value object.

## 4. Khóa phải bất biến

Nếu khóa **thay đổi** sau khi bỏ vào map, `hashCode` đổi → nó "lạc" ở ngăn cũ, không bao giờ tìm lại được. Vì vậy khóa nên là value object bất biến như `SeatCode`, `EventId` ([G0.03](03-value-object-entity.md)).

## 5. Load factor và rehash

Ngăn càng đầy, va chạm càng nhiều, càng chậm. `HashMap` tự **gấp đôi số ngăn** khi số phần tử vượt 75% số ngăn (load factor 0,75) và chia lại mọi phần tử. Việc này O(n) nhưng hiếm, nên khấu hao vẫn O(1).

## 6. Bộ công cụ Java

| Class | Đặc điểm |
|---|---|
| `HashMap<K,V>` | Nhanh nhất, **không** giữ thứ tự |
| `LinkedHashMap<K,V>` | Giữ thứ tự chèn (hoặc thứ tự truy cập → làm LRU cache) |
| `TreeMap<K,V>` | Sắp theo khóa, O(log n) ([G0.08](08-cay-bst.md)) |
| `HashSet<T>` | Tập không trùng (thực chất là `HashMap` chỉ dùng khóa) |
| `ConcurrentHashMap<K,V>` | An toàn khi nhiều thread ([G0.15](15-concurrency.md)) |

Các method rất hay dùng:
```java
map.getOrDefault(k, 0);
map.merge(zone, 1, Integer::sum);          // đếm
map.computeIfAbsent(eventId, id -> new ArrayList<>()).add(booking);   // nhóm
set.add(x);                                // trả false nếu đã có → phát hiện trùng
```

## Trong TicketHub

| Chỗ dùng | Cấu trúc |
|---|---|
| Danh sách sự kiện (SEAT-01) | `Map<EventId, Event>` |
| Tra booking theo mã (SEAT-04) | `Map<BookingId, Booking>` |
| SEAT-07: một user không vào hàng chờ hai lần | `Set<UserId>` |
| SEAT-03: chặn chọn trùng ghế trong một lệnh giữ | `Set<SeatCode>` |
| Thống kê số ghế đã bán theo khu | `Map<Zone, Integer>` với `merge` |

Ví dụ SEAT-03 (`seat hold A1 A2 A1` phải bị từ chối):
```java
Set<SeatCode> seen = new HashSet<>();
for (SeatCode code : requested) {
  if (!seen.add(code)) {
    throw new InvalidInputException("Ghế " + code + " bị chọn hai lần");
  }
}
```

## Lỗi hay gặp

| Lỗi | Hậu quả |
|---|---|
| Ghi đè `equals` mà không ghi đè `hashCode` | Không tìm thấy phần tử đã bỏ vào |
| Khóa thay đổi được | Phần tử "lạc" trong map |
| Dựa vào thứ tự duyệt `HashMap` | Thứ tự có thể đổi giữa các lần chạy → test lúc xanh lúc đỏ |
| Dùng `HashMap` từ nhiều thread | Mất dữ liệu; dùng `ConcurrentHashMap` |

## Tóm tắt

- Hash map: hàm băm → ngăn → tra O(1) trung bình.
- `equals` và `hashCode` phải đi đôi; `record` làm sẵn cho bạn.
- Khóa phải bất biến. Không dựa vào thứ tự của `HashMap`.

## Bài tập

1. Vì sao `HashMap.get` là O(1) **trung bình** mà không phải luôn luôn?
2. Viết code đếm số ghế đã bán theo hàng từ `List<SeatCode> sold`, kết quả `Map<Character, Integer>`.
3. Hai chuỗi `"Aa"` và `"BB"` có cùng `hashCode` trong Java. Bỏ cả hai vào `HashSet` có bị mất phần tử không?
4. Bài kinh điển *Two Sum*: cho mảng giá vé và một ngân sách, tìm hai vé có tổng **đúng** bằng ngân sách, O(n).

<details>
<summary>Xem đáp án</summary>

1. Nếu nhiều khóa rơi cùng ngăn (hàm băm kém hoặc bị tấn công cố ý), phải so từng phần tử trong ngăn. Xấu nhất O(n) (Java 8+ giảm còn O(log n) nhờ đổi thành cây).
2. ```java
   Map<Character, Integer> perRow = new HashMap<>();
   for (SeatCode c : sold) perRow.merge(c.row(), 1, Integer::sum);
   ```
3. Không. Cùng ngăn nhưng `equals` khác nhau, nên cả hai đều được giữ (chỉ hơi chậm hơn).
4. ```java
   static int[] twoSum(long[] prices, long budget) {
     Map<Long, Integer> seen = new HashMap<>();
     for (int i = 0; i < prices.length; i++) {
       Integer j = seen.get(budget - prices[i]);
       if (j != null) return new int[] {j, i};
       seen.put(prices[i], i);
     }
     return new int[0];
   }
   ```

</details>

## Đọc thêm

- *Effective Java*, mục 10–11 (`equals`, `hashCode`)
- LeetCode: 1 Two Sum, 49 Group Anagrams, 217 Contains Duplicate
- visualgo.net/en/hashtable
