# G0.04 — Độ phức tạp thuật toán (Big-O)

> Mức: 🟢 · Đọc trong: 30 phút · Học trước: SEAT-01 · Roadmap: GĐ0 "Big-O (thời gian và bộ nhớ)"

## Vì sao cần?

Code chạy đúng với 10 ghế chưa chắc chạy nổi với 50.000 ghế (sân vận động). Big-O giúp bạn **đoán trước** code sẽ chậm đi thế nào khi dữ liệu lớn lên, **trước khi** người dùng phàn nàn.

## 1. Ý tưởng chính

Big-O không đo số giây. Nó trả lời: **khi dữ liệu tăng gấp đôi, công việc tăng bao nhiêu?**

Ví dụ đời thường: tìm tên bạn trong danh sách lớp.
- Danh sách **chưa sắp xếp**: đọc từng tên một. 40 người → tối đa 40 lần. 80 người → 80 lần. Tăng **tỉ lệ thuận**: **O(n)**.
- Danh sách **đã sắp theo ABC**: mở giữa, xem tên mình nằm nửa trước hay nửa sau, lặp lại. 1.000 người chỉ cần khoảng 10 lần: **O(log n)**.
- Gọi bằng **số thứ tự** ("bạn số 17"): 1 bước dù lớp bao nhiêu người: **O(1)**.

## 2. Các mức phổ biến

| Big-O | Tên | n = 1.000 | n = 1.000.000 | Ví dụ |
|---|---|---|---|---|
| O(1) | hằng số | 1 | 1 | Lấy phần tử mảng theo chỉ số, tra `HashMap` |
| O(log n) | logarit | ~10 | ~20 | Tìm nhị phân, thao tác trên heap / cây cân bằng |
| O(n) | tuyến tính | 1.000 | 1.000.000 | Duyệt danh sách một lần |
| O(n log n) | | ~10.000 | ~20.000.000 | Sắp xếp tốt (merge sort, `List.sort`) |
| O(n²) | bình phương | 1.000.000 | 10¹² 💥 | Hai vòng lặp lồng nhau |
| O(2ⁿ) | mũ | ∞ | ∞ | Thử mọi tập con |

Quy tắc thực tế: máy tính làm khoảng **10⁸ phép tính đơn giản/giây**. O(n²) với n = 1.000.000 là 10¹² → khoảng **3 tiếng**.

## 3. Cách tính Big-O nhanh

1. **Đếm vòng lặp lồng nhau** theo kích thước dữ liệu.
   ```java
   for (Seat s : seats) { ... }                 // O(n)
   for (Seat a : seats) for (Seat b : seats)    // O(n²)
   ```
2. **Bỏ hằng số**: O(2n) = O(n). O(n + 100) = O(n).
3. **Giữ số hạng lớn nhất**: O(n² + n) = O(n²).
4. **Cẩn thận method "trông như 1 bước"**:
   ```java
   for (SeatCode c : requested) {
     if (list.contains(c)) { ... }   // contains trên ArrayList là O(n) → tổng O(n·m)!
   }
   ```
   Thay `list` bằng `HashSet` thì `contains` là O(1) → tổng O(m).

## 4. Bộ nhớ cũng có Big-O

- Tạo một mảng cỡ n → O(n) bộ nhớ.
- Chỉ dùng vài biến đếm → O(1) bộ nhớ.

Thường phải **đánh đổi**: dùng thêm bộ nhớ (một `HashMap`) để chạy nhanh hơn.

## 5. Trường hợp tốt, xấu, trung bình, và "khấu hao"

- **Xấu nhất (worst case)**: thường dùng nhất, vì phải chuẩn bị cho tình huống tệ.
- **Trung bình**: `HashMap.get` trung bình O(1), xấu nhất O(n) nếu mọi khóa trùng ô (xem [G0.07](07-hash-map-set.md)).
- **Khấu hao (amortized)**: `ArrayList.add` thỉnh thoảng phải chép toàn bộ sang mảng to hơn (O(n)), nhưng chia đều ra mỗi lần thêm vẫn là O(1).

## Trong TicketHub

| Tính năng | Cách ngây thơ | Cách tốt | Bài |
|---|---|---|---|
| Tìm ghế theo mã (SEAT-01) | Duyệt danh sách: O(n) | Mảng 2 chiều theo hàng/số: O(1) | [G0.05](05-mang-danh-sach.md) |
| Kiểm tra ghế đã chọn có trùng | So từng cặp: O(n²) | `HashSet`: O(n) | [G0.07](07-hash-map-set.md) |
| Hết hạn giữ ghế (SEAT-03) | Quét mọi hold mỗi lần: O(n) | Heap theo thời điểm hết hạn: O(log n) | [G0.09](09-heap.md) |
| Gợi ý N ghế liền nhau (SEAT-05) | Thử mọi đoạn: O(n·k) | Sliding window: O(n) | [G0.13](13-ky-thuat-giai-thuat.md) |

Mỗi story DSA trong backlog M0 yêu cầu ghi Big-O vào Javadoc của method chính.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| `list.contains` / `list.remove(obj)` trong vòng lặp | Dùng `HashSet` / `HashMap` |
| Nối chuỗi bằng `+` trong vòng lặp lớn | Dùng `StringBuilder` |
| Tối ưu sớm khi n chỉ là 10 | Ưu tiên code dễ đọc; tối ưu khi đo thấy chậm |
| Chỉ nhìn số vòng `for` mà quên method bên trong cũng có vòng lặp | Đọc tài liệu Big-O của các method thư viện |

## Tóm tắt

- Big-O = công việc tăng thế nào khi dữ liệu tăng.
- Thứ tự cần nhớ: O(1) < O(log n) < O(n) < O(n log n) < O(n²) < O(2ⁿ).
- Bỏ hằng số, giữ số hạng lớn nhất, cẩn thận method thư viện "ẩn" vòng lặp.

## Bài tập

1. Big-O của đoạn sau?
   ```java
   for (int i = 0; i < n; i++)
     for (int j = i; j < n; j++)
       count++;
   ```
2. Big-O của: duyệt `n` ghế, với mỗi ghế gọi `heldList.contains(seat)` (với `heldList` là `ArrayList` cỡ `m`)? Cải thiện thế nào?
3. Sân 50.000 ghế, mỗi giây 1.000 yêu cầu "tìm ghế A1". Duyệt danh sách O(n) có ổn không?
4. Vì sao O(n + n²) viết gọn thành O(n²)?

<details>
<summary>Xem đáp án</summary>

1. Số lần chạy n + (n−1) + ... + 1 = n(n+1)/2 → **O(n²)**.
2. **O(n·m)**. Đổi `heldList` thành `HashSet` → **O(n)** (mỗi `contains` O(1)).
3. 50.000 × 1.000 = 5×10⁷ phép so sánh mỗi giây, gần hết sức của một CPU chỉ cho một việc. Không ổn. Dùng tra cứu O(1) (mảng theo hàng/số hoặc `HashMap`).
4. Khi n lớn, n² lớn hơn n rất nhiều (n = 1.000: 1.000.000 so với 1.000), phần n không đáng kể.

</details>

## Đọc thêm

- bigocheatsheet.com
- *Grokking Algorithms* (Aditya Bhargava), chương 1
- NeetCode roadmap (neetcode.io/roadmap): luyện theo chủ đề
