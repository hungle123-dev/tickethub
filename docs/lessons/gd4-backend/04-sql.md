# G4.04 — SQL nâng cao: JOIN, subquery, window function, CTE

> Mức: 🟡 · Đọc trong: 50 phút · Học trước: M3 · Roadmap: GĐ4 "SQL nâng cao: JOIN, subquery, window function, CTE"

## Vì sao cần?

ORM viết hộ SQL cho các thao tác đơn giản, nhưng báo cáo doanh thu, tìm ghế, xử lý tranh chấp thì bạn phải tự viết SQL. SQL tốt có thể làm trong **một truy vấn 10ms** điều mà code Java phải tải 100.000 dòng về rồi lặp.

Nền tảng: bảng, khóa, chuẩn hóa ([G0.17](../gd0-nen-tang/17-ly-thuyet-csdl.md)).

## Dữ liệu mẫu

```sql
events(id, name, starts_at, venue_id)
seats(id, event_id, code, zone, status, version)
customers(id, email, name)
bookings(id, event_id, customer_id, total_amount, status, created_at)
booking_seats(booking_id, seat_id)
```

## 1. Thứ tự thực thi logic

Viết theo thứ tự `SELECT ... FROM ... WHERE ... GROUP BY ... HAVING ... ORDER BY ... LIMIT`, nhưng database **xử lý** theo:

```
FROM/JOIN → WHERE → GROUP BY → HAVING → SELECT → ORDER BY → LIMIT
```

Vì vậy không dùng được alias của `SELECT` trong `WHERE`, và `WHERE` lọc **dòng** còn `HAVING` lọc **nhóm**.

## 2. JOIN

```sql
-- Danh sách booking kèm tên khách và tên sự kiện
SELECT b.id, c.email, e.name, b.total_amount
FROM bookings b
JOIN customers c ON c.id = b.customer_id
JOIN events e    ON e.id = b.event_id
WHERE b.status = 'CONFIRMED';
```

| Loại | Kết quả |
|---|---|
| `INNER JOIN` | Chỉ dòng **khớp ở cả hai** bảng |
| `LEFT JOIN` | Mọi dòng bên trái; bên phải không khớp thì `NULL` |
| `RIGHT JOIN` | Ngược lại (ít dùng, viết lại thành LEFT) |
| `FULL JOIN` | Mọi dòng của cả hai |
| `CROSS JOIN` | Mọi tổ hợp (tích Descartes) |

```sql
-- Sự kiện chưa bán được vé nào: LEFT JOIN + IS NULL ("anti-join")
SELECT e.name
FROM events e
LEFT JOIN bookings b ON b.event_id = e.id
WHERE b.id IS NULL;
```

⚠️ Điều kiện lọc bảng bên phải của `LEFT JOIN` đặt ở `WHERE` sẽ biến nó thành `INNER JOIN`. Đặt trong `ON` nếu muốn giữ dòng bên trái.

## 3. GROUP BY và hàm tổng hợp

```sql
-- Doanh thu và số booking theo sự kiện, chỉ sự kiện doanh thu > 100 triệu
SELECT e.name, COUNT(*) AS bookings, SUM(b.total_amount) AS revenue
FROM bookings b
JOIN events e ON e.id = b.event_id
WHERE b.status = 'CONFIRMED'
GROUP BY e.id, e.name
HAVING SUM(b.total_amount) > 100000000
ORDER BY revenue DESC;
```

`COUNT(*)` đếm dòng; `COUNT(col)` bỏ qua `NULL`; `COUNT(DISTINCT col)` đếm giá trị khác nhau.

## 4. Subquery

```sql
-- Khách đã đặt vé cho sự kiện 42
SELECT email FROM customers
WHERE id IN (SELECT customer_id FROM bookings WHERE event_id = 42);

-- EXISTS: thường hiệu quả hơn khi chỉ cần biết "có hay không"
SELECT e.name FROM events e
WHERE EXISTS (SELECT 1 FROM seats s WHERE s.event_id = e.id AND s.status = 'AVAILABLE');
```

⚠️ `NOT IN` với subquery có `NULL` trả về **rỗng** một cách bất ngờ. Dùng `NOT EXISTS`.

## 5. CTE (`WITH`): chia truy vấn thành bước có tên

```sql
WITH revenue AS (
  SELECT event_id, SUM(total_amount) AS total
  FROM bookings WHERE status = 'CONFIRMED'
  GROUP BY event_id
),
capacity AS (
  SELECT event_id, COUNT(*) AS seats FROM seats GROUP BY event_id
)
SELECT e.name, r.total, c.seats
FROM events e
JOIN capacity c ON c.event_id = e.id
LEFT JOIN revenue r ON r.event_id = e.id;
```

Đọc như các biến trung gian trong code. `WITH RECURSIVE` xử lý dữ liệu dạng cây (khu → khu con).

## 6. Window function: tính toán "nhìn sang hàng xóm" mà không gộp dòng

`GROUP BY` gộp nhiều dòng thành một. **Window function** giữ nguyên mọi dòng và thêm một cột tính trên một "cửa sổ" các dòng liên quan.

```sql
-- Xếp hạng sự kiện theo doanh thu trong từng tháng
SELECT name, month, revenue,
       RANK() OVER (PARTITION BY month ORDER BY revenue DESC) AS rank_in_month
FROM monthly_revenue;

-- Doanh thu cộng dồn theo ngày
SELECT day, revenue,
       SUM(revenue) OVER (ORDER BY day) AS running_total
FROM daily_revenue;

-- So với ngày hôm trước
SELECT day, revenue, revenue - LAG(revenue) OVER (ORDER BY day) AS change
FROM daily_revenue;
```

| Hàm | Dùng cho |
|---|---|
| `ROW_NUMBER()` | Đánh số; lấy "top-N mỗi nhóm" |
| `RANK()`, `DENSE_RANK()` | Xếp hạng có đồng hạng |
| `LAG()`, `LEAD()` | Giá trị dòng trước/sau |
| `SUM/AVG ... OVER` | Cộng dồn, trung bình trượt |

### Ví dụ TicketHub: tìm đoạn ghế trống liền nhau bằng SQL
Kỹ thuật "gaps and islands": ghế trống liên tiếp có `number - ROW_NUMBER()` **bằng nhau**.
```sql
WITH free AS (
  SELECT row_letter, number,
         number - ROW_NUMBER() OVER (PARTITION BY row_letter ORDER BY number) AS grp
  FROM seats
  WHERE event_id = 42 AND status = 'AVAILABLE'
)
SELECT row_letter, MIN(number) AS from_seat, MAX(number) AS to_seat, COUNT(*) AS len
FROM free
GROUP BY row_letter, grp
HAVING COUNT(*) >= 4
ORDER BY row_letter, from_seat;
```
(Giả sử bảng `seats` có cột `row_letter` và `number` riêng.) So với sliding window bằng Java ở SEAT-05 ([G0.13](../gd0-nen-tang/13-ky-thuat-giai-thuat.md)): cùng ý tưởng, làm ngay trong database.

## 7. Hiệu năng và an toàn

- **Prepared statement / tham số hóa**: không bao giờ nối chuỗi người dùng nhập vào SQL → chống **SQL injection** ([G8.01](../gd8-bao-mat/01-owasp.md)).
  ```java
  jdbc.sql("SELECT * FROM events WHERE name ILIKE :q").param("q", query + "%")...
  ```
- **N+1 query**: tải 100 booking rồi mỗi booking một truy vấn lấy khách = 101 truy vấn. Dùng `JOIN` hoặc `IN (...)`.
- Chỉ `SELECT` cột cần dùng, tránh `SELECT *` trong code.
- **Connection pool** (HikariCP): mở kết nối DB rất tốn ([G0.16](../gd0-nen-tang/16-mang-may-tinh.md)); pool tái sử dụng kết nối.
- Đo bằng `EXPLAIN ANALYZE` ([G4.05](05-index.md)).

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Nối chuỗi vào SQL | Tham số hóa |
| `NOT IN` với subquery có NULL | `NOT EXISTS` |
| Lọc bảng phải của LEFT JOIN trong WHERE | Đặt vào ON |
| N+1 query | JOIN / batch |
| Tải hết về Java rồi lọc/đếm | Để database làm |
| `= NULL` | `IS NULL` |

## Tóm tắt

- Thứ tự logic: FROM → WHERE → GROUP BY → HAVING → SELECT → ORDER BY → LIMIT.
- JOIN (INNER/LEFT, anti-join), GROUP BY + HAVING, EXISTS.
- CTE chia truy vấn thành bước; window function tính trên cửa sổ mà không gộp dòng.
- Tham số hóa, tránh N+1, dùng connection pool.

## Bài tập

1. Viết truy vấn: 5 khách chi tiêu nhiều nhất (tổng `total_amount` của booking CONFIRMED).
2. Viết truy vấn: với mỗi sự kiện, tỉ lệ ghế đã bán (BOOKED / tổng ghế).
3. Dùng `ROW_NUMBER()` để lấy **booking mới nhất** của mỗi khách.
4. Vì sao `SELECT name FROM events WHERE id NOT IN (SELECT event_id FROM bookings)` có thể trả rỗng dù có sự kiện chưa bán?

<details>
<summary>Xem đáp án</summary>

1. ```sql
   SELECT c.email, SUM(b.total_amount) AS spent
   FROM bookings b JOIN customers c ON c.id = b.customer_id
   WHERE b.status = 'CONFIRMED'
   GROUP BY c.id, c.email
   ORDER BY spent DESC
   LIMIT 5;
   ```
2. ```sql
   SELECT event_id,
          COUNT(*) FILTER (WHERE status = 'BOOKED')::numeric / COUNT(*) AS sold_ratio
   FROM seats GROUP BY event_id;
   ```
3. ```sql
   SELECT * FROM (
     SELECT b.*, ROW_NUMBER() OVER (PARTITION BY customer_id ORDER BY created_at DESC) AS rn
     FROM bookings b
   ) t WHERE rn = 1;
   ```
4. Nếu có một dòng `bookings.event_id` là `NULL`, `x NOT IN (..., NULL)` luôn là `UNKNOWN` → không dòng nào thỏa. Dùng `NOT EXISTS`.

</details>

## Đọc thêm

- *SQL Performance Explained* / use-the-index-luke.com (Markus Winand)
- pgexercises.com: luyện SQL trên PostgreSQL
- PostgreSQL docs: "Window Functions", "WITH Queries"
