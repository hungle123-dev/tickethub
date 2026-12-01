# G0.05 — Mảng, mảng 2 chiều và danh sách liên kết

> Mức: 🟢 · Đọc trong: 30 phút · Học trước: SEAT-01 · Roadmap: GĐ0 "Array, linked list"

## Vì sao cần?

Sơ đồ ghế là một **lưới hàng × số**. Chọn cấu trúc đúng thì tìm ghế "C7" mất 1 bước; chọn sai thì phải duyệt hết 50.000 ghế.

## 1. Mảng (array)

Hình dung: một **dãy tủ khóa đánh số liên tiếp** ở phòng gym. Biết số tủ là đi thẳng tới, không cần mở từng tủ.

```java
Seat[] row = new Seat[20];   // 20 ô liên tiếp trong bộ nhớ
row[6] = seatC7;             // O(1)
Seat s = row[6];             // O(1)
```

| Thao tác | Big-O | Vì sao |
|---|---|---|
| Đọc/ghi theo chỉ số | O(1) | Địa chỉ = đầu mảng + chỉ số × kích thước ô |
| Tìm theo giá trị | O(n) | Phải xem từng ô |
| Chèn/xóa ở giữa | O(n) | Phải dời các phần tử phía sau |
| Đổi kích thước | Không được | Mảng Java có kích thước cố định |

**Chỉ số bắt đầu từ 0.** Ghế số 1 nằm ở `row[0]`. Đây là nguồn gốc của lỗi "lệch một" (off-by-one) kinh điển.

## 2. Mảng 2 chiều: lưới ghế

```java
Seat[][] grid = new Seat[rows][seatsPerRow];
// Ghế "C7": hàng C → chỉ số 2, số 7 → chỉ số 6
Seat c7 = grid['C' - 'A'][7 - 1];    // O(1)
```

`'C' - 'A'` = 2 vì `char` thực chất là số (mã Unicode): `'A'` = 65, `'C'` = 67.

Thực chất `Seat[][]` là **mảng của các mảng**: mỗi hàng là một mảng riêng. Nhờ vậy các hàng có thể dài khác nhau (sân khấu hình quạt).

## 3. `ArrayList`: mảng tự giãn

```java
List<Seat> seats = new ArrayList<>();
seats.add(seat);       // O(1) khấu hao
seats.get(5);          // O(1)
seats.remove(0);       // O(n): dời mọi phần tử
seats.contains(seat);  // O(n)
```

Bên trong là một mảng. Khi đầy, nó tạo mảng mới lớn hơn khoảng 1,5 lần và chép sang.

👉 Trong Java hiện đại, **`ArrayList` là lựa chọn mặc định** cho danh sách.

## 4. Danh sách liên kết (linked list)

Hình dung: **trò chơi truy tìm kho báu**. Mỗi tờ giấy ghi một món đồ và chỗ giấu tờ tiếp theo.

```
[A1] → [A2] → [A3] → null
```

```java
final class Node<T> {
  T value;
  Node<T> next;
}
```

| Thao tác | Mảng | Danh sách liên kết |
|---|---|---|
| Truy cập phần tử thứ k | O(1) | O(k): phải đi từ đầu |
| Chèn/xóa ở đầu | O(n) | O(1) |
| Chèn/xóa ở giữa (đã có con trỏ tới nút) | O(n) | O(1) |
| Bộ nhớ | Gọn, liền mạch | Mỗi nút tốn thêm con trỏ |
| Tốc độ thực tế | Nhanh (CPU cache thích dữ liệu liền nhau) | Chậm hơn |

Thực tế: `LinkedList` của Java **hiếm khi** nhanh hơn `ArrayList`. Nhưng ý tưởng nút + con trỏ là nền tảng của cây, đồ thị, và `LinkedHashMap` (dùng cho LRU cache ở [G4.10](../gd4-backend/10-caching-redis.md)).

## Trong TicketHub

SEAT-01 dựng `SeatMap`:

```java
public final class SeatMap {
  private final Seat[][] grid;

  /** Tìm ghế theo mã. O(1). */
  public Seat seat(SeatCode code) {
    int r = code.row() - 'A';
    int n = code.number() - 1;
    if (r >= grid.length || n >= grid[r].length) {
      throw new InvalidInputException("Ghế " + code + " không có trong sơ đồ");
    }
    return grid[r][n];
  }
}
```

So sánh: lưu `List<Seat>` rồi duyệt tìm là O(n). `Map<SeatCode, Seat>` cũng O(1), nhưng mảng 2 chiều còn giữ được **thứ tự hàng/số**, rất tiện để in sơ đồ (SEAT-02) và tìm ghế liền nhau (SEAT-05).

## Lỗi hay gặp

| Lỗi | Hậu quả | Sửa |
|---|---|---|
| Quên trừ 1 (ghế số 1 ↔ chỉ số 0) | `ArrayIndexOutOfBoundsException` hoặc lấy nhầm ghế | Viết một method đổi mã → chỉ số, test kỹ biên |
| Không kiểm tra chỉ số trước khi truy cập | Lỗi kỹ thuật lộ ra người dùng | Ném lỗi nghiệp vụ rõ ràng |
| Trả thẳng mảng nội bộ ra ngoài | Bên ngoài sửa được sơ đồ | Trả bản sao hoặc view không sửa được |
| Dùng `LinkedList` vì "chèn nhanh" | Thường chậm hơn `ArrayList` | Đo trước khi chọn |

## Tóm tắt

- Mảng: truy cập theo chỉ số O(1), chèn/xóa giữa O(n), kích thước cố định.
- Mảng 2 chiều = lưới; đổi mã ghế thành `[hàng][số]` để tra O(1).
- `ArrayList` là mặc định; danh sách liên kết chủ yếu quan trọng về mặt ý tưởng.

## Bài tập

1. Sơ đồ 3 hàng (A–C), mỗi hàng 5 ghế. Ghế "B4" nằm ở `grid[?][?]`?
2. Viết method `static int[] toIndex(SeatCode code)` trả `{row, col}`.
3. Vì sao `ArrayList.remove(0)` là O(n) còn `remove(size-1)` là O(1)?
4. Đảo ngược một danh sách liên kết đơn (viết code với `Node<T>`).

<details>
<summary>Xem đáp án</summary>

1. `grid[1][3]` ('B' − 'A' = 1, 4 − 1 = 3).
2. ```java
   static int[] toIndex(SeatCode code) {
     return new int[] {code.row() - 'A', code.number() - 1};
   }
   ```
3. Xóa đầu phải dời n−1 phần tử lên một ô; xóa cuối không phải dời gì.
4. ```java
   static <T> Node<T> reverse(Node<T> head) {
     Node<T> prev = null;
     Node<T> cur = head;
     while (cur != null) {
       Node<T> next = cur.next;  // nhớ nút sau
       cur.next = prev;          // quay ngược mũi tên
       prev = cur;
       cur = next;
     }
     return prev;
   }
   ```
   O(n) thời gian, O(1) bộ nhớ.

</details>

## Đọc thêm

- *Grokking Algorithms*, chương 2
- visualgo.net/en/list: mô phỏng trực quan
- LeetCode: 206 Reverse Linked List, 36 Valid Sudoku (lưới 2 chiều)
